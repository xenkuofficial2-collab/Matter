package com.ryn.keyflaw.plugins;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Clean native plugin list. Newton is the first and only built-in entry. */
public final class PluginsActivity extends Activity {
    public static void launch(Context context) {
        Intent intent = new Intent(context, PluginsActivity.class);
        if (!(context instanceof Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(12, 16, 22));
        getWindow().setNavigationBarColor(Color.rgb(12, 16, 22));
        getWindow().getDecorView().setSystemUiVisibility(0);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(26), dp(22), dp(24));
        page.setBackgroundColor(Color.rgb(12, 16, 22));

        TextView title = text("Plugins", 30, 0xfff4f1ed, true);
        page.addView(title, matchWrap());
        TextView subtitle = text("Tools for your Keyflow project", 15, 0xffaeb8c4, false);
        LinearLayout.LayoutParams sub = matchWrap(); sub.topMargin = dp(5);
        page.addView(subtitle, sub);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(panel());
        LinearLayout.LayoutParams cp = matchWrap(); cp.topMargin = dp(26);
        page.addView(card, cp);

        TextView mark = text("N", 27, 0xff82cbd5, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(round(0xff202e3b, 0xff536d7e));
        card.addView(mark, new LinearLayout.LayoutParams(dp(54), dp(54)));

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(0, -2, 1);
        dp.leftMargin = dp(14);
        card.addView(details, dp);
        details.addView(text("Newton", 20, 0xfff4f1ed, true));
        TextView desc = text("2D Physics Studio", 13, 0xffaeb8c4, false);
        LinearLayout.LayoutParams descP = matchWrap(); descP.topMargin = dp(3);
        details.addView(desc, descP);
        TextView status = text("Ready for Newton source integration", 11, 0xff8caeb4, false);
        LinearLayout.LayoutParams statusP = matchWrap(); statusP.topMargin = dp(7);
        details.addView(status, statusP);

        TextView arrow = text("›", 28, 0xffd7e0e8, false);
        card.addView(arrow, new LinearLayout.LayoutParams(dp(28), -2));
        card.setOnClickListener(v -> openNewtonShell());

        TextView note = text("Newton will be rebuilt here from its source files. The previous experimental interface and engine are not loaded.", 13, 0xff8995a3, false);
        LinearLayout.LayoutParams noteP = matchWrap(); noteP.topMargin = dp(18);
        page.addView(note, noteP);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(page);
        setContentView(scroll);
    }

    private void openNewtonShell() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(28), dp(22), dp(24));
        page.setBackgroundColor(Color.rgb(12, 16, 22));
        page.addView(text("Newton", 30, 0xfff4f1ed, true), matchWrap());
        TextView info = text("The clean Newton entry is in place. Its engine, controls and workspace will be built from the Newton files you provide; the old experimental implementation is intentionally not reused.", 15, 0xffb5bfca, false);
        LinearLayout.LayoutParams ip = matchWrap(); ip.topMargin = dp(14);
        page.addView(info, ip);
        TextView back = text("Back to Plugins", 14, 0xfff4f1ed, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(panel());
        LinearLayout.LayoutParams bp = matchWrap(); bp.topMargin = dp(28); bp.height = dp(52);
        page.addView(back, bp);
        back.setOnClickListener(v -> onBackPressed());
        setContentView(page);
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value); v.setTextSize(size); v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return v;
    }
    private GradientDrawable panel() { return round(0xff191f28, 0xff303b49); }
    private GradientDrawable round(int fill, int stroke) {
        GradientDrawable d = new GradientDrawable(); d.setColor(fill);
        d.setCornerRadius(dp(18)); d.setStroke(dp(1), stroke); return d;
    }
    private LinearLayout.LayoutParams matchWrap() { return new LinearLayout.LayoutParams(-1, -2); }
    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }
}
