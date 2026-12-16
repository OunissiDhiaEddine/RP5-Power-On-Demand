package com.rp5.powerondemand;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Map;

public class MainActivity extends Activity {
    private static final String SERVICE = "com.rp5.powerondemand/com.rp5.powerondemand.WatcherService";
    private LinearLayout root;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        root = Ui.column(this);
        int p = Ui.dp(this, 16);
        root.setPadding(p, p / 2, p, p);
        sv.addView(root);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
    }

    private void build() {
        root.removeAllViews();
        boolean pserver = PServer.available() || Demo.on();
        boolean watcher = WatcherService.isRunning();

        LinearLayout[] cols = Ui.columns(this, root);
        LinearLayout left = cols[0], right = cols[1];

        // ---- status
        left.addView(Ui.header(this, "Status"));
        left.addView(statusLine(pserver, pserver ? "Retroid system helper found"
                : "Retroid system helper (PServer) not found: this firmware can't be controlled"));
        left.addView(statusLine(watcher, watcher ? "App watcher is on" : "App watcher is off"));
        if (!watcher) {
            if (pserver) {
                left.addView(Ui.button(this, "Turn on app watcher (one tap)", v -> enableWatcher()), Ui.spaced(this));
            }
            left.addView(Ui.button(this, "Open Accessibility settings", v ->
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))), Ui.spaced(this));
            left.addView(Ui.hint(this, "Manual way: Accessibility → Downloaded apps → " + getString(R.string.a11y_label)
                    + ". If Android says it's a restricted setting: App info → ⋮ → Allow restricted settings."));
        }

        Switch master = new Switch(this);
        master.setText("Automatic switching");
        master.setTextColor(getColor(android.R.color.white));
        master.setTextSize(16);
        master.setChecked(Store.enabled(this));
        master.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 4));
        master.setOnCheckedChangeListener((btn, on) -> {
            Store.setEnabled(this, on);
            if (on) Applier.get(this).reapply(); else Applier.get(this).release();
        });
        left.addView(master);
        left.addView(Ui.hint(this, "Also available as the \"" + getString(R.string.tile_label)
                + "\" tile in the Android dropdown (edit tiles → drag it in)."));

        // ---- default
        left.addView(Ui.header(this, "Apps without a profile"));
        Profile def = Store.defaultProfile(this);
        left.addView(Ui.row(this, null, "Default profile",
                Store.defaultOn(this) ? def.summary() : "Off · apps without a profile change nothing",
                v -> openProfile(Store.DEFAULT_KEY)), Ui.spaced(this));

        // ---- per app
        right.addView(Ui.header(this, "App profiles"));
        Map<String, Profile> all = Store.all(this);
        if (all.isEmpty()) {
            right.addView(Ui.hint(this, "No app profiles yet. Add DroidDeck, your emulators, your launcher…"));
        }
        for (Map.Entry<String, Profile> e : all.entrySet()) {
            String pkg = e.getKey();
            right.addView(Ui.row(this, Ui.appIcon(this, pkg), Ui.appLabel(this, pkg), e.getValue().summary(),
                    v -> openProfile(pkg)), Ui.spaced(this));
        }
        View add = Ui.button(this, "+ Add app", v -> startActivity(new Intent(this, AppPickerActivity.class)));
        right.addView(add, Ui.spaced(this));
        right.addView(Ui.hint(this, "Profiles apply when an app comes to the front (opening it or going back to it). Apps without a profile change nothing. "
                + "Changes you make in the dropdown while an app is open are left alone until you switch apps."));
    }

    private TextView statusLine(boolean ok, String s) {
        TextView t = Ui.text(this, (ok ? "●  " : "○  ") + s, 15, ok ? R.color.ok : R.color.bad, false);
        t.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), 0, Ui.dp(this, 4));
        return t;
    }

    private void openProfile(String pkg) {
        startActivity(new Intent(this, ProfileActivity.class).putExtra(ProfileActivity.EXTRA_PKG, pkg));
    }

    /** Adds our service to the enabled accessibility services through PServer (keeps the others). */
    private void enableWatcher() {
        new Thread(() -> {
            String cur = PServer.exec("settings get secure enabled_accessibility_services");
            String list = cur == null || cur.isEmpty() || "null".equals(cur) ? "" : Sys.firstLine(cur);
            if (!(":" + list + ":").contains(":" + SERVICE + ":")) list = list.isEmpty() ? SERVICE : list + ":" + SERVICE;
            String cmd = "settings put secure enabled_accessibility_services '" + list
                    + "';settings put secure accessibility_enabled 1";
            boolean ok = cmd.length() <= 240 && !list.contains("'") && PServer.exec(cmd) != null;
            runOnUiThread(() -> {
                if (!ok) {
                    Toast.makeText(this, "Couldn't switch it on automatically, please use Accessibility settings",
                            Toast.LENGTH_LONG).show();
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                } else {
                    root.postDelayed(this::build, 800);
                }
            });
        }).start();
    }
}
