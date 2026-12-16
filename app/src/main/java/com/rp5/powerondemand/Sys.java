package com.rp5.powerondemand;

import android.content.ContentResolver;
import android.provider.Settings;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Arrays;

/** Small helpers for sysfs and the vendor Settings.System keys. Reads avoid PServer when possible. */
final class Sys {
    static final String KEY_PERF = "performance_mode";
    static final String KEY_FAN = "fan_mode";
    static final String KEY_FAN_SPEED = "fan_speed";
    static final int UNKNOWN = Integer.MIN_VALUE;

    private Sys() {}

    /** First line of a (sysfs) file: direct read, else through PServer. Null if unreadable. */
    static String read(String path) {
        try (BufferedReader r = new BufferedReader(new FileReader(path))) {
            String line = r.readLine();
            if (line != null) return line.trim();
        } catch (Throwable ignored) {
        }
        String out = PServer.exec("cat " + path);
        return out == null || out.isEmpty() ? null : firstLine(out);
    }

    /** Direct read only (no PServer): used by the optional "keep enforced" check so it stays free. */
    static String readDirect(String path) {
        try (BufferedReader r = new BufferedReader(new FileReader(path))) {
            String line = r.readLine();
            return line == null ? null : line.trim();
        } catch (Throwable t) {
            return null;
        }
    }

    static String[] list(String dir) {
        String[] names = new File(dir).list();
        if (names == null || names.length == 0) {
            String out = PServer.exec("echo $(ls " + dir + ")");
            names = out == null || out.isEmpty() ? new String[0] : out.split("\\s+");
        }
        Arrays.sort(names);
        return names;
    }

    static int parseInt(String s) {
        if (s == null) return UNKNOWN;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return UNKNOWN;
        }
    }

    static String firstLine(String s) {
        int i = s.indexOf('\n');
        return (i < 0 ? s : s.substring(0, i)).trim();
    }

    /** Current vendor values: {performance_mode, fan_mode, fan_speed}; UNKNOWN where unset/unreadable. */
    static int[] readLive(ContentResolver cr) {
        try {
            return new int[]{
                    parseInt(Settings.System.getString(cr, KEY_PERF)),
                    parseInt(Settings.System.getString(cr, KEY_FAN)),
                    parseInt(Settings.System.getString(cr, KEY_FAN_SPEED))};
        } catch (Throwable restricted) {
            // Not readable directly on this build: one PServer call, one line.
            String out = PServer.exec("echo $(settings get system " + KEY_PERF + ") $(settings get system "
                    + KEY_FAN + ") $(settings get system " + KEY_FAN_SPEED + ")");
            int[] v = {UNKNOWN, UNKNOWN, UNKNOWN};
            if (out != null) {
                String[] p = firstLine(out).split("\\s+");
                for (int i = 0; i < Math.min(3, p.length); i++) v[i] = parseInt(p[i]);
            }
            return v;
        }
    }

    static boolean putSetting(String key, int value) {
        return PServer.exec("settings put system " + key + " " + value) != null;
    }
}
