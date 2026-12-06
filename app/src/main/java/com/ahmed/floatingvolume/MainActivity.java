package com.ahmed.floatingvolume;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Launcher. If setup is done and the overlay permission is granted, starts the slider and closes.
 * Otherwise shows a small setup screen (overlay permission, battery optimization, start).
 */
public class MainActivity extends Activity {

    private static final String PREFS = "setup";
    private static final String KEY_DONE = "done";

    private Button grantButton, batteryButton, startButton;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (setupDone() && Settings.canDrawOverlays(this)) {
            startSlider();
            return;
        }
        buildSetupScreen();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (status != null) updateSetupScreen();
    }

    private boolean setupDone() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_DONE, false);
    }

    private void startSlider() {
        SharedPreferences.Editor e = getSharedPreferences(PREFS, MODE_PRIVATE).edit();
        e.putBoolean(KEY_DONE, true).apply();
        startForegroundService(new Intent(this, VolumeOverlayService.class));
        finish();
        overridePendingTransition(0, 0);
    }

    private boolean batteryUnrestricted() {
        PowerManager pm = getSystemService(PowerManager.class);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void buildSetupScreen() {
        getWindow().setBackgroundDrawable(new ColorDrawable(0xFF121212));
        int pad = dp(24);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(pad, dp(64), pad, pad);

        TextView title = text(getString(R.string.app_name), 26, Color.WHITE);
        root.addView(title);

        TextView body = text(getString(R.string.setup_body), 15, 0xFFBDBDBD);
        body.setPadding(0, dp(12), 0, dp(24));
        root.addView(body);

        grantButton = button(getString(R.string.grant_overlay));
        grantButton.setOnClickListener(v -> startActivity(new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        root.addView(grantButton);

        batteryButton = button(getString(R.string.battery));
        batteryButton.setOnClickListener(v -> openBatterySettings());
        root.addView(batteryButton);

        startButton = button(getString(R.string.start));
        startButton.setOnClickListener(v -> startSlider());
        root.addView(startButton);

        status = text("", 14, 0xFF9E9E9E);
        status.setPadding(0, dp(16), 0, 0);
        root.addView(status);

        setContentView(root);
        updateSetupScreen();
    }

    private void updateSetupScreen() {
        boolean overlay = Settings.canDrawOverlays(this);
        boolean battery = batteryUnrestricted();
        grantButton.setEnabled(!overlay);
        grantButton.setText(overlay ? getString(R.string.overlay_ok) : getString(R.string.grant_overlay));
        batteryButton.setEnabled(!battery);
        batteryButton.setText(battery ? getString(R.string.battery_ok) : getString(R.string.battery));
        startButton.setEnabled(overlay);
        status.setText(overlay ? getString(R.string.ready) : getString(R.string.need_overlay));
    }

    private void openBatterySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        return t;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
