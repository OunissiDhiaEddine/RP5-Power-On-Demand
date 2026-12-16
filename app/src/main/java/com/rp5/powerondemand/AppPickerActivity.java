package com.rp5.powerondemand;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Lists launchable apps plus home-screen launchers, so the launcher can get a profile too. */
public class AppPickerActivity extends Activity {

    private static final class AppItem {
        String pkg;
        String label;
        Drawable icon;
    }

    private final List<AppItem> allApps = new ArrayList<>();
    private final List<AppItem> shown = new ArrayList<>();
    private BaseAdapter adapter;
    private TextView loading;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout col = Ui.column(this);
        int p = Ui.dp(this, 12);
        col.setPadding(p, p, p, 0);

        EditText search = new EditText(this);
        search.setHint("Search");
        search.setSingleLine(true);
        col.addView(search);

        loading = Ui.hint(this, "Loading apps…");
        col.addView(loading);

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(Ui.dp(this, 6));
        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View convert, ViewGroup parent) {
                AppItem a = shown.get(i);
                View row = Ui.row(AppPickerActivity.this, a.icon, a.label, a.pkg, null);
                row.setFocusable(false); // ListView handles focus/selection itself
                row.setClickable(false);
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, pos, id) -> {
            startActivity(new Intent(this, ProfileActivity.class)
                    .putExtra(ProfileActivity.EXTRA_PKG, shown.get(pos).pkg));
            finish();
        });
        col.addView(list, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(col);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b2, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b2, int c) {}
            @Override public void afterTextChanged(Editable s) { filter(s.toString()); }
        });

        new Thread(this::load).start();
    }

    private void load() {
        PackageManager pm = getPackageManager();
        Set<String> configured = Store.all(this).keySet();
        Set<String> seen = new HashSet<>();
        List<AppItem> items = new ArrayList<>();
        for (String cat : new String[]{Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_HOME}) {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || configured.contains(pkg) || !seen.add(pkg)) continue;
                AppItem a = new AppItem();
                a.pkg = pkg;
                a.label = String.valueOf(ri.activityInfo.applicationInfo.loadLabel(pm));
                if (Intent.CATEGORY_HOME.equals(cat)) a.label += "  (home screen)";
                a.icon = ri.activityInfo.applicationInfo.loadIcon(pm);
                items.add(a);
            }
        }
        items.sort((x, y) -> x.label.compareToIgnoreCase(y.label));
        runOnUiThread(() -> {
            allApps.clear();
            allApps.addAll(items);
            loading.setVisibility(View.GONE);
            filter("");
        });
    }

    private void filter(String q) {
        String needle = q.trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (AppItem a : allApps) {
            if (needle.isEmpty() || a.label.toLowerCase(Locale.ROOT).contains(needle)
                    || a.pkg.toLowerCase(Locale.ROOT).contains(needle)) {
                shown.add(a);
            }
        }
        adapter.notifyDataSetChanged();
    }
}
