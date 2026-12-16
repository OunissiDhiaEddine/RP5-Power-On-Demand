package com.rp5.powerondemand;

import android.content.Context;
import android.provider.Settings;

/** Turning the app watcher (accessibility service) on, and remembering that the user wants it on. */
final class Watcher {
    static final String SERVICE = "com.rp5.powerondemand/com.rp5.powerondemand.WatcherService";
    private static final String K_WANTED = "watcher_wanted";

    private Watcher() {}

    /** True while the service is switched on in Android's accessibility settings. */
    static boolean enabledInSettings(Context c) {
        String list = Settings.Secure.getString(c.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return list != null && (":" + list + ":").contains(":" + SERVICE + ":");
    }

    /** Set when the service connects, cleared when the user switches it off. */
    static boolean wanted(Context c) {
        return Store.prefs(c).getBoolean(K_WANTED, false);
    }

    static void setWanted(Context c, boolean on) {
        Store.prefs(c).edit().putBoolean(K_WANTED, on).commit();
    }

    /** Adds the service to the enabled list through PServer, keeping the others. Blocking. */
    static boolean enable() {
        String cur = PServer.exec("settings get secure enabled_accessibility_services");
        if (cur == null) return false;
        String list = cur.isEmpty() || "null".equals(cur) ? "" : Sys.firstLine(cur);
        if (!(":" + list + ":").contains(":" + SERVICE + ":")) list = list.isEmpty() ? SERVICE : list + ":" + SERVICE;
        String cmd = "settings put secure enabled_accessibility_services '" + list
                + "';settings put secure accessibility_enabled 1";
        return cmd.length() <= 240 && !list.contains("'") && PServer.exec(cmd) != null;
    }
}
