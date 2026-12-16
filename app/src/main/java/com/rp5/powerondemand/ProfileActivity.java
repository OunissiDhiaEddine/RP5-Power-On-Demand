package com.rp5.powerondemand;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Edit one app's profile (or the default profile). */
public class ProfileActivity extends Activity {
    static final String EXTRA_PKG = "pkg";

    private String pkg;
    private boolean isDefault;
    private Profile p;

    private RadioGroup perfGroup;
    private RadioGroup fanGroup;
    private LinearLayout speedBox;
    private TextView speedLabel;
    private SeekBar speedBar;
    private LinearLayout clocksBox;
    private CheckBox enforce;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        pkg = getIntent().getStringExtra(EXTRA_PKG);
        if (pkg == null) { finish(); return; }
        isDefault = Store.DEFAULT_KEY.equals(pkg);
        Profile saved = Store.get(this, pkg);
        p = saved != null ? saved : newProfile();
        setTitle(isDefault ? "Default profile" : Ui.appLabel(this, pkg));

        ScrollView sv = new ScrollView(this);
        LinearLayout root = Ui.column(this);
        int pad = Ui.dp(this, 16);
        root.setPadding(pad, pad / 2, pad, pad);
        sv.addView(root);
        setContentView(sv);

        if (isDefault) {
            root.addView(Ui.hint(this, "Optional. When on, it's used for every app that has no profile of its own."));
            Switch on = new Switch(this);
            on.setText("Use the default profile");
            on.setTextColor(getColor(android.R.color.white));
            on.setTextSize(16);
            on.setChecked(Store.defaultOn(this));
            on.setOnCheckedChangeListener((v, c) -> Store.setDefaultOn(this, c));
            root.addView(on);
            root.addView(Ui.hint(this, "Off (the default) = apps without a profile change nothing: the last profile stays."));
        } else {
            root.addView(Ui.row(this, Ui.appIcon(this, pkg), Ui.appLabel(this, pkg), pkg, null));
        }

        LinearLayout[] cols = Ui.columns(this, root);
        LinearLayout left = cols[0], right = cols[1];

        // ---- performance
        left.addView(Ui.header(this, "Performance mode"));
        perfGroup = new RadioGroup(this);
        left.addView(perfGroup);

        // ---- fan
        left.addView(Ui.header(this, "Fan"));
        fanGroup = new RadioGroup(this);
        left.addView(fanGroup);
        speedBox = Ui.column(this);
        speedLabel = Ui.text(this, "", 15, android.R.color.white, false);
        speedLabel.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), 0, 0);
        speedBar = new SeekBar(this);
        speedBar.setMax(20); // 5 % steps
        speedBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean fromUser) {
                if (fromUser) p.fanSpeed = Math.round(v * 5 / 100f * Profile.FAN_SPEED_MAX);
                updateSpeedLabel();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        speedBox.addView(speedLabel);
        speedBox.addView(speedBar);
        left.addView(speedBox);

        // ---- clocks
        right.addView(Ui.header(this, "CPU / GPU max clock"));
        right.addView(Ui.hint(this, "\"Stock\" leaves the clock to the performance mode. Lower = cooler and longer battery. "
                + "Stock values come back when another profile is applied or POD is paused."));
        clocksBox = Ui.column(this);
        clocksBox.addView(Ui.hint(this, "Reading the clock tables…"));
        right.addView(clocksBox);
        enforce = new CheckBox(this);
        enforce.setText("Keep the clock limits enforced (re-checks every 15 s while this app is open; off = zero background work)");
        enforce.setTextColor(getColor(R.color.dim));
        enforce.setOnCheckedChangeListener((v, c) -> p.enforce = c);
        right.addView(enforce);

        // ---- actions
        right.addView(Ui.header(this, "Actions"));
        right.addView(Ui.button(this, "Copy what's set in the dropdown right now", v -> capture()), Ui.spaced(this));
        right.addView(Ui.button(this, "Test now", v -> {
            Applier.get(this).applyNow(Profile.fromJson(p.toJson()));
            Toast.makeText(this, "Applied, pull down the dropdown to check", Toast.LENGTH_SHORT).show();
        }), Ui.spaced(this));
        right.addView(Ui.button(this, "Save", v -> {
            Store.put(this, pkg, p);
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
            finish();
        }), Ui.spaced(this));
        if (!isDefault && saved != null) {
            right.addView(Ui.button(this, "Delete profile", v -> {
                Store.remove(this, pkg);
                finish();
            }), Ui.spaced(this));
        }

        refreshModes();
        new Thread(() -> {
            Device d = Device.get();
            runOnUiThread(() -> buildClocks(d));
        }).start();
    }

    private static Profile newProfile() {
        Profile n = new Profile();
        n.perf = Profile.PERF_HIGH;
        n.fan = Profile.FAN_SMART;
        return n;
    }

    // ---------------------------------------------------------------- performance + fan

    private void refreshModes() {
        perfGroup.setOnCheckedChangeListener(null);
        perfGroup.removeAllViews();
        int[] perfs = {Profile.KEEP, Profile.PERF_STANDARD, Profile.PERF_PERFORMANCE, Profile.PERF_HIGH};
        boolean known = false;
        for (int v : perfs) {
            addRadio(perfGroup, Profile.perfName(v), v, p.perf == v);
            known |= p.perf == v;
        }
        if (!known) addRadio(perfGroup, Profile.perfName(p.perf), p.perf, true);
        perfGroup.setOnCheckedChangeListener((g, id) -> {
            p.perf = (int) g.findViewById(id).getTag();
            buildFans();
        });
        buildFans();
        enforce.setChecked(p.enforce);
    }

    private void buildFans() {
        int[] allowed = Profile.fansFor(p.perf);
        if (isStockFan(p.fan) && !contains(allowed, p.fan)) {
            p.fan = contains(allowed, Profile.FAN_SMART) ? Profile.FAN_SMART : allowed[0];
        }
        fanGroup.setOnCheckedChangeListener(null);
        fanGroup.removeAllViews();
        addRadio(fanGroup, Profile.fanName(Profile.KEEP), Profile.KEEP, p.fan == Profile.KEEP);
        for (int f : allowed) addRadio(fanGroup, Profile.fanName(f), f, p.fan == f);
        if (p.fan != Profile.KEEP && !isStockFan(p.fan)) addRadio(fanGroup, Profile.fanName(p.fan), p.fan, true);
        fanGroup.setOnCheckedChangeListener((g, id) -> {
            p.fan = (int) g.findViewById(id).getTag();
            updateSpeedVisibility();
        });
        speedBar.setProgress(Math.round(Profile.speedPercent(p.fanSpeed) / 5f));
        updateSpeedVisibility();
    }

    private void updateSpeedVisibility() {
        speedBox.setVisibility(p.fan == Profile.FAN_CUSTOM ? View.VISIBLE : View.GONE);
        updateSpeedLabel();
    }

    private void updateSpeedLabel() {
        speedLabel.setText("Custom fan speed: " + Profile.speedPercent(p.fanSpeed) + "%   (fan_speed " + p.fanSpeed + ")");
    }

    private static boolean isStockFan(int f) {
        return f == Profile.FAN_OFF || f == Profile.FAN_SILENT || f == Profile.FAN_SMART
                || f == Profile.FAN_SPORT || f == Profile.FAN_CUSTOM;
    }

    private static boolean contains(int[] a, int v) {
        for (int x : a) if (x == v) return true;
        return false;
    }

    private void addRadio(RadioGroup g, String label, int value, boolean checked) {
        RadioButton rb = new RadioButton(this);
        rb.setId(View.generateViewId());
        rb.setText(label);
        rb.setTextSize(16);
        rb.setTextColor(getColor(android.R.color.white));
        rb.setTag(value);
        g.addView(rb);
        if (checked) g.check(rb.getId());
    }

    /** Fill the editor from the live dropdown state, so exact values can be reused. */
    private void capture() {
        new Thread(() -> {
            int[] live = Sys.readLive(getContentResolver());
            runOnUiThread(() -> {
                if (live[0] == Sys.UNKNOWN && live[1] == Sys.UNKNOWN) {
                    Toast.makeText(this, "Couldn't read the current settings", Toast.LENGTH_LONG).show();
                    return;
                }
                if (live[0] != Sys.UNKNOWN) p.perf = live[0];
                if (live[1] != Sys.UNKNOWN) p.fan = live[1];
                if (live[2] != Sys.UNKNOWN && live[2] > 0) p.fanSpeed = live[2];
                refreshModes();
                Toast.makeText(this, "Copied: " + Profile.perfName(p.perf) + ", fan " + Profile.fanName(p.fan),
                        Toast.LENGTH_SHORT).show();
            });
        }).start();
    }

    // ---------------------------------------------------------------- clocks

    private void buildClocks(Device d) {
        clocksBox.removeAllViews();
        if (d.clusters.isEmpty() && d.gpuFreqsHz.length == 0) {
            clocksBox.addView(Ui.hint(this, "Clock tables couldn't be read on this device."));
            return;
        }
        for (Device.Cluster c : d.clusters) {
            int[] desc = reversed(c.freqsKhz);
            Integer cur = p.cpuMaxKhz.get(c.policy);
            addClockSpinner(c.label, desc, 1000, cur == null ? 0 : cur, v -> {
                if (v == 0) p.cpuMaxKhz.remove(c.policy); else p.cpuMaxKhz.put(c.policy, v);
            });
        }
        if (d.gpuFreqsHz.length > 0) {
            int[] desc = d.gpuFreqsHz.clone();
            java.util.Arrays.sort(desc);
            addClockSpinner("GPU (Adreno)", reversed(desc), 1_000_000, p.gpuMaxHz, v -> p.gpuMaxHz = v);
        }
    }

    private interface IntSetter { void set(int v); }

    /** Spinner of "Stock" + frequencies (descending). unit converts raw → MHz for display. */
    private void addClockSpinner(String label, int[] freqsDesc, int unit, int current, IntSetter setter) {
        List<Integer> values = new ArrayList<>();
        List<String> names = new ArrayList<>();
        values.add(0);
        names.add("Stock");
        for (int f : freqsDesc) {
            values.add(f);
            names.add(f / unit + " MHz");
        }
        if (current > 0 && !values.contains(current)) {
            values.add(current);
            names.add(current / unit + " MHz (saved)");
        }
        TextView t = Ui.text(this, label, 15, android.R.color.white, false);
        t.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), 0, 0);
        clocksBox.addView(t);
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(ad);
        sp.setSelection(Math.max(0, values.indexOf(current)));
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                setter.set(values.get(pos));
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        clocksBox.addView(sp);
    }

    private static int[] reversed(int[] ascending) {
        int[] out = new int[ascending.length];
        for (int i = 0; i < ascending.length; i++) out[i] = ascending[ascending.length - 1 - i];
        return out;
    }
}
