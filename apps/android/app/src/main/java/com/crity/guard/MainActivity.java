package com.crity.guard;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private static final int INK = Color.rgb(20, 37, 43);
    private static final int MUTED = Color.rgb(98, 114, 113);
    private static final int PAPER = Color.rgb(243, 245, 239);
    private static final int LIME = Color.rgb(217, 247, 123);
    private static final int CARD = Color.WHITE;
    private static final String PLAY_PROTECT_HELP = "https://support.google.com/googleplay/answer/2812853?hl=en";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(INK);
        getWindow().setNavigationBarColor(INK);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(PAPER);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(28), dp(24), dp(32));
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        addText(page, "CRITY GUARD  /  ANDROID", 12, Color.rgb(83, 111, 55), true, 0, 0);
        addText(page, "Run your Android security check.", 30, INK, true, 12, 0);
        addText(page,
                "Use Google Play Protect, the built-in scanner for supported Android devices. Android does not let an ordinary app scan every other installed app, so Crity Guard does not claim to do that.",
                15, MUTED, false, 12, 22);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        card.setBackground(rounded(CARD, dp(18)));
        addView(page, card, 0, 0, 0, 0);
        addText(card, "PLAY PROTECT IS BUILT IN", 11, Color.rgb(83, 111, 55), true, 0, 0);
        addText(card, "Open Google Play → tap your profile picture → Play Protect → Scan.",
                18, INK, true, 10, 0);
        addText(card,
                "Play Protect performs the device scan. This companion requests no file, accessibility, device-admin, or broad app-list permissions and sends no scan report.",
                13, MUTED, false, 9, 0);

        Button playStore = makeButton("Open Google Play Store", true);
        playStore.setOnClickListener(view -> openPlayStore());
        addView(card, playStore, 0, 18, 0, 0);

        Button securitySettings = makeButton("Open Android security settings", false);
        securitySettings.setOnClickListener(view -> openSecuritySettings());
        addView(card, securitySettings, 0, 10, 0, 0);

        Button help = makeButton("Play Protect instructions", false);
        help.setOnClickListener(view -> openHelp());
        addView(page, help, 0, 16, 0, 0);

        addText(page, "What this app can and cannot do", 18, INK, true, 28, 0);
        addText(page,
                "Crity Guard can guide you to Play Protect. It cannot read other apps' private data, inspect their files, or verify that Android is malware-free. If your device does not include Google Play, use its manufacturer's official security tools.",
                13, MUTED, false, 8, 0);
        addText(page, "No sign-in · no analytics · no permissions requested", 11,
                Color.rgb(105, 121, 105), true, 22, 0);

        setContentView(scroll);
    }

    private void openPlayStore() {
        Intent launch = getPackageManager().getLaunchIntentForPackage("com.android.vending");
        if (launch != null) {
            try {
                startActivity(launch);
                return;
            } catch (ActivityNotFoundException ignored) {
                // Fall through to the official Play Protect help page.
            }
        }
        openHelp();
        Toast.makeText(this, "Follow the Play Protect steps in the official guide.", Toast.LENGTH_LONG).show();
    }

    private void openSecuritySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(this, "Open Android Settings and search for Security.", Toast.LENGTH_LONG).show();
        }
    }

    private void openHelp() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_PROTECT_HELP)));
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(this, PLAY_PROTECT_HELP, Toast.LENGTH_LONG).show();
        }
    }

    private TextView addText(LinearLayout parent, String value, int sizeSp, int color,
                             boolean bold, int topMarginDp, int bottomMarginDp) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(sizeSp);
        text.setTextColor(color);
        text.setLineSpacing(dp(3), 1.02f);
        text.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        addView(parent, text, 0, topMarginDp, 0, bottomMarginDp);
        return text;
    }

    private Button makeButton(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setTextColor(INK);
        button.setMinHeight(dp(48));
        button.setPadding(dp(14), dp(8), dp(14), dp(8));
        button.setBackground(rounded(primary ? LIME : Color.rgb(239, 243, 234), dp(14)));
        return button;
    }

    private GradientDrawable rounded(int color, int radiusPx) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radiusPx);
        return drawable;
    }

    private void addView(LinearLayout parent, View child, int horizontalMarginDp,
                         int topMarginDp, int endMarginDp, int bottomMarginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(dp(horizontalMarginDp), dp(topMarginDp), dp(endMarginDp), dp(bottomMarginDp));
        parent.addView(child, params);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
