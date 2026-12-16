package com.rp5.powerondemand;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Tiny view helpers: the UI is built in code to keep the app small and dependency-free. */
final class Ui {
    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static TextView text(Context c, CharSequence s, float sp, int colorRes, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(c.getColor(colorRes));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    static TextView header(Context c, CharSequence s) {
        TextView t = text(c, s, 13, R.color.accent, true);
        t.setAllCaps(true);
        t.setPadding(dp(c, 4), dp(c, 18), 0, dp(c, 6));
        return t;
    }

    static TextView hint(Context c, CharSequence s) {
        TextView t = text(c, s, 13, R.color.dim, false);
        t.setPadding(dp(c, 4), dp(c, 2), dp(c, 4), dp(c, 6));
        return t;
    }

    static Button button(Context c, CharSequence s, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    /** A focusable card row: optional icon, title, subtitle. */
    static LinearLayout row(Context c, Drawable icon, CharSequence title, CharSequence sub, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.row_bg);
        int p = dp(c, 12);
        row.setPadding(p, p, p, p);
        row.setFocusable(true);
        row.setClickable(true);
        row.setOnClickListener(l);
        if (icon != null) {
            ImageView iv = new ImageView(c);
            iv.setImageDrawable(icon);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, 40), dp(c, 40));
            lp.rightMargin = dp(c, 12);
            row.addView(iv, lp);
        }
        LinearLayout texts = column(c);
        texts.addView(text(c, title, 16, android.R.color.white, true));
        if (sub != null) texts.addView(text(c, sub, 13, R.color.dim, false));
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        return row;
    }

    /**
     * Two side-by-side columns on a wide (landscape handheld) screen, stacked on a narrow one.
     * Returns {left, right}, already added to the parent.
     */
    static LinearLayout[] columns(Context c, LinearLayout parent) {
        boolean wide = c.getResources().getConfiguration().screenWidthDp >= 720;
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        LinearLayout left = column(c), right = column(c);
        if (wide) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            lp.rightMargin = dp(c, 24);
            row.addView(left, lp);
            row.addView(right, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        } else {
            row.addView(left);
            row.addView(right);
        }
        parent.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return new LinearLayout[]{left, right};
    }

    static LinearLayout.LayoutParams spaced(Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, 8);
        return lp;
    }

    static CharSequence appLabel(Context c, String pkg) {
        try {
            return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0));
        } catch (Exception e) {
            return pkg;
        }
    }

    static Drawable appIcon(Context c, String pkg) {
        try {
            return c.getPackageManager().getApplicationIcon(pkg);
        } catch (Exception e) {
            return null;
        }
    }
}
