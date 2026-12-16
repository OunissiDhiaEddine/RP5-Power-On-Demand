package com.rp5.powerondemand;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Applies a profile when an app comes to the front. All work runs on one low-priority background
 * thread and only when the foreground app changes; nothing polls, unless a profile explicitly
 * asks for its clock limits to be kept enforced.
 *
 * Order of an apply:
 * Apps without a profile (and no default profile) change nothing: the last profile simply stays.
 *
 *  1. hand back the stock CPU/GPU limits the previous profile changed (saved before changing them);
 *  2. write performance_mode if it differs, then let the firmware settle (it resets the fan);
 *  3. write the fan mode (and custom speed) if it differs;
 *  4. apply this app's CPU/GPU limits, saving the stock values first;
 *  5. one check a moment later, re-writing anything the firmware put back.
 */
final class Applier {
    private static final long DEBOUNCE_MS = 300;
    private static final long PERF_SETTLE_MS = 800;
    private static final long VERIFY_MS = 2500;
    private static final long ENFORCE_MS = 15000;
    private static final Object SWITCH = new Object();
    private static final Object TIMED = new Object();
    private static final String K_ORIGINALS = "clock_originals";
    private static final String K_BOOT = "clock_originals_boot";

    private static final String TAG = "PowerOnDemand";

    private static Applier instance;

    private final Context ctx;
    private final ContentResolver cr;
    private final Handler worker;
    private final AtomicInteger gen = new AtomicInteger();
    private volatile String currentPkg;

    // Worker-thread state.
    /** Sysfs node -> stock value to write back, in the order they must be restored. */
    private final LinkedHashMap<String, String> originals = new LinkedHashMap<>();
    /** Sysfs node -> value this app's profile wants there. */
    private final LinkedHashMap<String, String> targets = new LinkedHashMap<>();

    static synchronized Applier get(Context c) {
        if (instance == null) instance = new Applier(c.getApplicationContext());
        return instance;
    }

    private Applier(Context c) {
        ctx = c;
        cr = c.getContentResolver();
        HandlerThread t = new HandlerThread("pod-worker", Process.THREAD_PRIORITY_BACKGROUND);
        t.start();
        worker = new Handler(t.getLooper());
        worker.post(this::loadOriginals);
    }

    String currentPackage() {
        return currentPkg;
    }

    /** An app came to the front (main thread). Debounced so quick hops only apply the last one. */
    void onForeground(String pkg) {
        currentPkg = pkg;
        final int g = cancelPending();
        worker.postAtTime(() -> applyFor(pkg, g), SWITCH, SystemClock.uptimeMillis() + DEBOUNCE_MS);
    }

    /** Re-apply whatever belongs to the app in front (after a profile edit or resume). */
    void reapply() {
        String pkg = currentPkg;
        if (pkg != null) onForeground(pkg);
    }

    /** "Test now" from the editor. */
    void applyNow(Profile p) {
        final int g = cancelPending();
        worker.post(() -> apply(p, g));
    }

    /** Paused or service stopping: give back stock CPU/GPU limits, leave the rest as it is. */
    void release() {
        cancelPending();
        worker.post(this::restoreClocks);
    }

    private int cancelPending() {
        int g = gen.incrementAndGet();
        worker.removeCallbacksAndMessages(SWITCH);
        worker.removeCallbacksAndMessages(TIMED);
        return g;
    }

    private boolean stale(int g) {
        return gen.get() != g;
    }

    private void applyFor(String pkg, int g) {
        if (!Store.enabled(ctx)) return;
        Profile p = Store.get(ctx, pkg);
        if (p == null && Store.defaultOn(ctx)) p = Store.defaultProfile(ctx);
        apply(p, g);
    }

    private void apply(Profile p, int g) {
        Log.i(TAG, "apply " + currentPkg + " -> " + (p == null ? "no profile, nothing changes" : p.summary()));
        if (p == null) return; // app without a profile: change nothing, the last profile stays as it is
        if (!PServer.available()) {
            Log.w(TAG, "PServerBinder not available, nothing applied");
            return;
        }
        restoreClocks();
        if (stale(g)) return;

        int[] live = Sys.readLive(cr);
        if (p.perf != Profile.KEEP && live[0] != p.perf) {
            Sys.putSetting(Sys.KEY_PERF, p.perf);
            SystemClock.sleep(PERF_SETTLE_MS);
            if (stale(g)) return;
            live = Sys.readLive(cr);
        }
        applyFan(p, live);
        if (stale(g)) return;
        applyClocks(p);
        worker.postAtTime(() -> verify(p, g), TIMED, SystemClock.uptimeMillis() + VERIFY_MS);
    }

    private void applyFan(Profile p, int[] live) {
        if (p.fan == Profile.KEEP) return;
        if (p.fan == Profile.FAN_CUSTOM) {
            if (live[1] == Profile.FAN_CUSTOM && live[2] == p.fanSpeed) return;
            String speed = "settings put system fan_speed " + p.fanSpeed + ";settings put system fan_mode 6";
            // Already Custom with another speed: step through Smart so the firmware re-reads the speed.
            PServer.exec(live[1] == Profile.FAN_CUSTOM ? "settings put system fan_mode 4;" + speed : speed);
        } else if (live[1] != p.fan) {
            Sys.putSetting(Sys.KEY_FAN, p.fan);
        }
    }

    /** One follow-up check: the firmware sometimes re-asserts its own fan or clocks after a switch. */
    private void verify(Profile p, int g) {
        if (stale(g)) return;
        int[] live = Sys.readLive(cr);
        if (p.perf != Profile.KEEP && live[0] != p.perf) {
            Sys.putSetting(Sys.KEY_PERF, p.perf);
            SystemClock.sleep(PERF_SETTLE_MS);
            if (stale(g)) return;
            live = Sys.readLive(cr);
        }
        applyFan(p, live);
        reassertClocks(false);
        if (p.enforce && !targets.isEmpty()) {
            worker.postAtTime(() -> enforce(g), TIMED, SystemClock.uptimeMillis() + ENFORCE_MS);
        }
    }

    /** Optional per-profile clock hold: a plain file read every 15 s while that app stays in front. */
    private void enforce(int g) {
        if (stale(g) || targets.isEmpty()) return;
        reassertClocks(true);
        worker.postAtTime(() -> enforce(g), TIMED, SystemClock.uptimeMillis() + ENFORCE_MS);
    }

    // ---------------------------------------------------------------- CPU / GPU clock limits

    private void applyClocks(Profile p) {
        if (!p.hasClockLimits()) return;
        List<String> cmds = new ArrayList<>();
        for (Map.Entry<String, Integer> e : p.cpuMaxKhz.entrySet()) {
            String base = Device.CPUFREQ + "/" + e.getKey() + "/";
            String maxPath = base + "scaling_max_freq";
            String minPath = base + "scaling_min_freq";
            String curMax = Sys.read(maxPath);
            if (Sys.parseInt(curMax) == Sys.UNKNOWN) continue;
            int want = e.getValue();
            int curMin = Sys.parseInt(Sys.read(minPath));
            StringBuilder cmd = new StringBuilder("cd " + base + ";");
            originals.put(maxPath, curMax);
            if (curMin != Sys.UNKNOWN && want < curMin) {
                // The kernel won't take a ceiling under the floor: lower the floor to the cap first.
                originals.put(minPath, String.valueOf(curMin));
                targets.put(minPath, String.valueOf(want));
                cmd.append("echo ").append(want).append(" > scaling_min_freq;");
            }
            targets.put(maxPath, String.valueOf(want));
            cmd.append("echo ").append(want).append(" > scaling_max_freq");
            cmds.add(cmd.toString());
        }
        if (p.gpuMaxHz > 0) {
            int[] freqs = Device.get().gpuFreqsHz;
            String maxPath = Device.KGSL + "/max_pwrlevel";
            String minPath = Device.KGSL + "/min_pwrlevel";
            String curMax = Sys.read(maxPath);
            int curMin = Sys.parseInt(Sys.read(minPath));
            if (freqs.length > 0 && Sys.parseInt(curMax) != Sys.UNKNOWN) {
                int level = nearestLevel(freqs, p.gpuMaxHz);
                StringBuilder cmd = new StringBuilder("cd " + Device.KGSL + ";");
                originals.put(maxPath, curMax);
                if (curMin != Sys.UNKNOWN && level > curMin) { // higher index = slower
                    originals.put(minPath, String.valueOf(curMin));
                    targets.put(minPath, String.valueOf(level));
                    cmd.append("echo ").append(level).append(" > min_pwrlevel;");
                }
                targets.put(maxPath, String.valueOf(level));
                cmd.append("echo ").append(level).append(" > max_pwrlevel");
                cmds.add(cmd.toString());
            }
        }
        saveOriginals();
        for (String c : cmds) PServer.exec(c);
    }

    private void reassertClocks(boolean directOnly) {
        List<String> fix = new ArrayList<>();
        for (Map.Entry<String, String> e : targets.entrySet()) {
            String now = directOnly ? Sys.readDirect(e.getKey()) : Sys.read(e.getKey());
            if (now != null && !now.equals(e.getValue())) fix.add("echo " + e.getValue() + " > " + e.getKey());
        }
        runPacked(fix);
    }

    /** Write back every stock value we changed (ceilings before floors, the order they were saved). */
    private void restoreClocks() {
        targets.clear();
        if (originals.isEmpty()) return;
        List<String> cmds = new ArrayList<>();
        for (Map.Entry<String, String> e : originals.entrySet()) {
            cmds.add("echo " + e.getValue() + " > " + e.getKey());
        }
        runPacked(cmds);
        originals.clear();
        saveOriginals();
    }

    /** Joins statements into as few PServer calls as fit its command-length limit. */
    private static void runPacked(List<String> statements) {
        StringBuilder sb = new StringBuilder();
        for (String s : statements) {
            if (sb.length() > 0 && sb.length() + 1 + s.length() > 240) {
                PServer.exec(sb.toString());
                sb.setLength(0);
            }
            if (sb.length() > 0) sb.append(';');
            sb.append(s);
        }
        if (sb.length() > 0) PServer.exec(sb.toString());
    }

    static int nearestLevel(int[] freqsByLevel, int hz) {
        int best = 0;
        for (int i = 1; i < freqsByLevel.length; i++) {
            if (Math.abs(freqsByLevel[i] - hz) < Math.abs(freqsByLevel[best] - hz)) best = i;
        }
        return best;
    }

    // ---------------------------------------------------------------- crash safety

    /** Stock values are persisted so a killed process can still hand them back (same boot only). */
    private void saveOriginals() {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<String, String> e : originals.entrySet()) o.put(e.getKey(), e.getValue());
        } catch (Exception ignored) {
        }
        Store.prefs(ctx).edit().putString(K_ORIGINALS, o.toString()).putLong(K_BOOT, bootTime()).apply();
    }

    private void loadOriginals() {
        SharedPreferences p = Store.prefs(ctx);
        if (Math.abs(p.getLong(K_BOOT, 0) - bootTime()) > 60_000) return; // rebooted: sysfs is stock again
        try {
            JSONObject o = new JSONObject(p.getString(K_ORIGINALS, "{}"));
            for (Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next();
                originals.put(k, o.getString(k));
            }
        } catch (Exception ignored) {
        }
    }

    private static long bootTime() {
        return System.currentTimeMillis() - SystemClock.elapsedRealtime();
    }
}
