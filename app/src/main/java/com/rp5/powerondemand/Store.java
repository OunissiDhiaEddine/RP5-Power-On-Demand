package com.rp5.powerondemand;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Map;
import java.util.TreeMap;

/** Saved profiles (one per package, plus the default) and the on/off switch. */
final class Store {
    static final String DEFAULT_KEY = "__default__";
    private static final String PROFILES = "profiles";
    private static final String PREFS = "prefs";
    private static final String K_ENABLED = "enabled";
    private static final String K_DEFAULT_ON = "default_on";

    private Store() {}

    static SharedPreferences profiles(Context c) {
        return c.getApplicationContext().getSharedPreferences(PROFILES, Context.MODE_PRIVATE);
    }

    static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) {
        return prefs(c).getBoolean(K_ENABLED, true);
    }

    static void setEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean(K_ENABLED, on).apply();
    }

    static boolean defaultOn(Context c) {
        return prefs(c).getBoolean(K_DEFAULT_ON, false);
    }

    static void setDefaultOn(Context c, boolean on) {
        prefs(c).edit().putBoolean(K_DEFAULT_ON, on).apply();
    }

    /** The optional default profile (off unless enabled): Standard + fan Off unless the user changed it. */
    static Profile defaultProfile(Context c) {
        String s = profiles(c).getString(DEFAULT_KEY, null);
        if (s != null) return Profile.fromJson(s);
        Profile p = new Profile();
        p.perf = Profile.PERF_STANDARD;
        p.fan = Profile.FAN_OFF;
        return p;
    }

    static Profile get(Context c, String pkg) {
        if (DEFAULT_KEY.equals(pkg)) return defaultProfile(c);
        String s = profiles(c).getString(pkg, null);
        return s == null ? null : Profile.fromJson(s);
    }

    static void put(Context c, String pkg, Profile p) {
        profiles(c).edit().putString(pkg, p.toJson()).apply();
    }

    static void remove(Context c, String pkg) {
        profiles(c).edit().remove(pkg).apply();
    }

    /** All per-app profiles (excluding the default), sorted by package. */
    static Map<String, Profile> all(Context c) {
        TreeMap<String, Profile> out = new TreeMap<>();
        for (Map.Entry<String, ?> e : profiles(c).getAll().entrySet()) {
            if (DEFAULT_KEY.equals(e.getKey()) || !(e.getValue() instanceof String)) continue;
            out.put(e.getKey(), Profile.fromJson((String) e.getValue()));
        }
        return out;
    }
}
