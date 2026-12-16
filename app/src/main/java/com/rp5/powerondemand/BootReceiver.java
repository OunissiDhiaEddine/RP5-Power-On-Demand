package com.rp5.powerondemand;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Safety net at startup (and after an app update). Android already starts the app watcher by itself at
 * boot; this only steps in if Android dropped it (e.g. after a crash), re-enabling it through PServer.
 * It never overrides the user switching the watcher off.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String a = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
        Context app = context.getApplicationContext();
        if (!Watcher.wanted(app) || Watcher.enabledInSettings(app)) return;
        PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                boolean ok = Watcher.enable();
                Log.i("PowerOnDemand", "boot: app watcher was off, re-enabled=" + ok);
            } finally {
                pending.finish();
            }
        }).start();
    }
}
