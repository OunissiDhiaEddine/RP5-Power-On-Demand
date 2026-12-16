package com.rp5.powerondemand;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.view.accessibility.AccessibilityEvent;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;

/**
 * Tells the Applier which app is in front. Subscribes only to TYPE_WINDOW_STATE_CHANGED and never
 * reads window content, so it costs nothing between app switches. No overlay, no notification.
 */
public class WatcherService extends AccessibilityService {
    private static volatile boolean running;

    /** System pop-ups that sit on top of an app: switching to them must not change the profile. */
    private static final HashSet<String> IGNORED = new HashSet<>(Arrays.asList(
            "android",                                  // app chooser / resolver
            "com.android.systemui",                     // shade, recents, volume, power menu
            "com.android.intentresolver",               // share sheet
            "com.android.permissioncontroller",         // permission prompts
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller"));

    /** Window class -> "is a real activity". Filters out the notification shade, dialogs, keyboards. */
    private final HashMap<String, Boolean> activityCache = new HashMap<>();
    private String lastPkg;
    private Applier applier;

    static boolean isRunning() {
        return running;
    }

    @Override
    protected void onServiceConnected() {
        running = true;
        applier = Applier.get(this);
        Watcher.setWanted(this, true); // remembered so the boot safety net can bring it back
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkgCs = e.getPackageName();
        CharSequence clsCs = e.getClassName();
        if (pkgCs == null || clsCs == null) return;
        String pkg = pkgCs.toString();
        if (pkg.equals(lastPkg) || IGNORED.contains(pkg) || applier == null) return;
        if (pkg.equals(getPackageName())) { // editing profiles keeps the current state;
            lastPkg = pkg;                  // going back to the game re-applies its profile
            return;
        }
        if (!isActivity(pkg, clsCs.toString())) return;
        lastPkg = pkg;
        applier.onForeground(pkg);
    }

    private boolean isActivity(String pkg, String cls) {
        String key = pkg + '/' + cls;
        Boolean cached = activityCache.get(key);
        if (cached != null) return cached;
        boolean is;
        try {
            getPackageManager().getActivityInfo(new ComponentName(pkg, cls), 0);
            is = true;
        } catch (PackageManager.NameNotFoundException ex) {
            is = false;
        }
        if (activityCache.size() > 256) activityCache.clear();
        activityCache.put(key, is);
        return is;
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(Intent intent) {
        stopped("unbind");
        if (applier != null) applier.release();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        stopped("destroy");
        super.onDestroy();
    }

    /**
     * The system only stops the watcher this way when it was switched off (a shutdown just ends the
     * process). If it's no longer enabled, remember that, so the boot safety net won't bring it back.
     */
    private void stopped(String how) {
        running = false;
        boolean stillEnabled = Watcher.enabledInSettings(this);
        if (!stillEnabled) Watcher.setWanted(this, false);
        android.util.Log.i("PowerOnDemand", "watcher " + how + ", still enabled=" + stillEnabled);
    }
}
