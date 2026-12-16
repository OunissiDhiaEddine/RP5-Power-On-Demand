package com.rp5.powerondemand;

import org.json.JSONObject;

import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;

/** What to apply while one app is in front. KEEP / 0 mean "leave the system value alone". */
final class Profile {
    static final int KEEP = -1;

    static final int PERF_STANDARD = 0, PERF_PERFORMANCE = 1, PERF_HIGH = 2;
    static final int FAN_OFF = 0, FAN_SILENT = 1, FAN_SMART = 4, FAN_SPORT = 5, FAN_CUSTOM = 6;
    /** Retroid's own top value for the custom fan speed (fan_speed raw units). */
    static final int FAN_SPEED_MAX = 35000;

    int perf = KEEP;
    int fan = KEEP;
    int fanSpeed = FAN_SPEED_MAX;          // raw, used only with FAN_CUSTOM
    final TreeMap<String, Integer> cpuMaxKhz = new TreeMap<>(); // policy -> kHz
    int gpuMaxHz = 0;                       // 0 = stock
    boolean enforce = false;                // re-check clock limits while the app stays in front

    boolean hasClockLimits() {
        return !cpuMaxKhz.isEmpty() || gpuMaxHz > 0;
    }

    /** Fan choices the RP5 offers in the dropdown for a given performance mode. */
    static int[] fansFor(int perf) {
        switch (perf) {
            case PERF_STANDARD: return new int[]{FAN_OFF, FAN_SILENT};
            case PERF_PERFORMANCE: return new int[]{FAN_SILENT, FAN_SMART, FAN_SPORT};
            case PERF_HIGH: return new int[]{FAN_SILENT, FAN_SMART, FAN_SPORT, FAN_CUSTOM};
            default: return new int[]{FAN_OFF, FAN_SILENT, FAN_SMART, FAN_SPORT, FAN_CUSTOM};
        }
    }

    static String perfName(int v) {
        switch (v) {
            case KEEP: return "Don't change";
            case PERF_STANDARD: return "Standard";
            case PERF_PERFORMANCE: return "Performance";
            case PERF_HIGH: return "High Performance";
            default: return "Mode " + v;
        }
    }

    static String fanName(int v) {
        switch (v) {
            case KEEP: return "Don't change";
            case FAN_OFF: return "Off";
            case FAN_SILENT: return "Silent";
            case FAN_SMART: return "Smart";
            case FAN_SPORT: return "Sport";
            case FAN_CUSTOM: return "Custom";
            default: return "Fan mode " + v;
        }
    }

    static int speedPercent(int raw) {
        return Math.max(0, Math.min(100, Math.round(raw * 100f / FAN_SPEED_MAX)));
    }

    String summary() {
        StringBuilder sb = new StringBuilder();
        sb.append(perfName(perf)).append(" · Fan ").append(fanName(fan));
        if (fan == FAN_CUSTOM) sb.append(' ').append(speedPercent(fanSpeed)).append('%');
        if (!cpuMaxKhz.isEmpty()) {
            sb.append(" · CPU");
            for (int khz : cpuMaxKhz.values()) sb.append(' ').append(khz / 1000);
            sb.append(" MHz");
        }
        if (gpuMaxHz > 0) sb.append(" · GPU ").append(gpuMaxHz / 1_000_000).append(" MHz");
        return sb.toString();
    }

    String toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("perf", perf).put("fan", fan).put("fanSpeed", fanSpeed)
                    .put("gpuMaxHz", gpuMaxHz).put("enforce", enforce);
            JSONObject cpu = new JSONObject();
            for (Map.Entry<String, Integer> e : cpuMaxKhz.entrySet()) cpu.put(e.getKey(), e.getValue());
            o.put("cpuMaxKhz", cpu);
            return o.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static Profile fromJson(String s) {
        Profile p = new Profile();
        if (s == null) return p;
        try {
            JSONObject o = new JSONObject(s);
            p.perf = o.optInt("perf", KEEP);
            p.fan = o.optInt("fan", KEEP);
            p.fanSpeed = o.optInt("fanSpeed", FAN_SPEED_MAX);
            p.gpuMaxHz = o.optInt("gpuMaxHz", 0);
            p.enforce = o.optBoolean("enforce", false);
            JSONObject cpu = o.optJSONObject("cpuMaxKhz");
            if (cpu != null) {
                for (Iterator<String> it = cpu.keys(); it.hasNext(); ) {
                    String k = it.next();
                    int v = cpu.optInt(k, 0);
                    if (v > 0 && k.matches("policy[0-9]+")) p.cpuMaxKhz.put(k, v);
                }
            }
        } catch (Exception ignored) {
        }
        return p;
    }
}
