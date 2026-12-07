package com.ahmed.floatingvolume;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.Toast;

/** Foreground service that owns the floating slider and the bottom-center dismiss target. */
public class VolumeOverlayService extends Service implements SliderView.Listener {

    public static final String ACTION_STOP = "com.ahmed.floatingvolume.STOP";
    private static final String CHANNEL_ID = "overlay";
    private static final int NOTIFICATION_ID = 1;
    private static final String PREFS = "pos";
    private static final int STREAM = AudioManager.STREAM_MUSIC;
    private static final int EDGE_MARGIN_DP = 12;
    private static final int TARGET_BOTTOM_MARGIN_DP = 56;
    private static final int HIT_RADIUS_DP = 64;

    private Context uiContext;
    private WindowManager wm;
    private AudioManager am;
    private VolumeControl volume;
    private SliderView slider;
    private WindowManager.LayoutParams sliderParams;
    private DismissTargetView target;
    private boolean targetShown;
    private boolean shown;
    private float density;

    private float downRawX, downRawY;
    private int downX, downY;
    private boolean dragging;
    private int touchSlop;
    private int lastLevel = -1;

    private final Handler main = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver volumeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) { refresh(); }
    };

    private final ContentObserver settingsObserver = new ContentObserver(main) {
        @Override
        public void onChange(boolean selfChange) { refresh(); }
    };

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        // Android 11+ wants overlay windows created from a window context, not the service itself.
        uiContext = this;
        if (Build.VERSION.SDK_INT >= 30) {
            Display display = getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            if (display != null) {
                uiContext = createDisplayContext(display).createWindowContext(
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
            }
        }
        wm = uiContext.getSystemService(WindowManager.class);
        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        volume = new VolumeControl(am, STREAM);
        density = uiContext.getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(uiContext).getScaledTouchSlop();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            shutdown();
            return START_NOT_STICKY;
        }
        // When the system restarts us in the background (START_STICKY), Android 14 only allows
        // going foreground once our overlay is visible, so retry after showing it.
        boolean foreground = tryForeground();
        if (!shown) {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, R.string.need_overlay, Toast.LENGTH_LONG).show();
                shutdown();
                return START_NOT_STICKY;
            }
            showSlider();
            if (!shown) return START_NOT_STICKY;
        }
        if (!foreground) tryForeground();
        return START_STICKY;
    }

    private boolean tryForeground() {
        try {
            goForeground();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ---------- notification ----------

    private void goForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_MIN);
        ch.setShowBadge(false);
        ch.setSound(null, null);
        nm.createNotificationChannel(ch);

        Intent stop = new Intent(this, VolumeOverlayService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 0, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification n = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_volume)
                .setContentTitle(getString(R.string.notif_title))
                .setContentText(getString(R.string.notif_text))
                .setSubText(getString(R.string.notif_steps, versionName(), volume.max()))
                .setOngoing(true)
                .setShowWhen(false)
                .addAction(new Notification.Action.Builder(null, getString(R.string.close), stopPi).build())
                .build();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, n);
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    // ---------- windows ----------

    private static int overlayFlags(boolean touchable) {
        int f = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        if (!touchable) f |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        return f;
    }

    private void showSlider() {
        slider = new SliderView(uiContext);
        slider.setListener(this);
        sliderParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, overlayFlags(true),
                PixelFormat.TRANSLUCENT);
        sliderParams.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= 28) {
            sliderParams.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }

        int[] screen = screenSize();
        int w = sliderW(), h = sliderH();
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        int defX = screen[0] - w - dp(EDGE_MARGIN_DP);
        int defY = (screen[1] - h) / 2;
        sliderParams.x = p.getInt("x", defX);
        sliderParams.y = p.getInt("y", defY);
        clampSlider(screen);

        try {
            wm.addView(slider, sliderParams);
        } catch (RuntimeException e) {
            Toast.makeText(this, R.string.need_overlay, Toast.LENGTH_LONG).show();
            slider = null;
            shutdown();
            return;
        }
        shown = true;

        IntentFilter f = new IntentFilter("android.media.VOLUME_CHANGED_ACTION");
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(volumeReceiver, f, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(volumeReceiver, f);
        }
        getContentResolver().registerContentObserver(Settings.System.CONTENT_URI, true, settingsObserver);
        refresh();
    }

    private void showTarget() {
        if (targetShown) return;
        if (target == null) target = new DismissTargetView(uiContext);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, overlayFlags(false),
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        int[] c = targetCenter();
        int s = dp(DismissTargetView.SIZE_DP);
        lp.x = c[0] - s / 2;
        lp.y = c[1] - s / 2;
        target.setHot(false);
        target.setAlpha(0f);
        try {
            wm.addView(target, lp);
            targetShown = true;
            target.animate().alpha(1f).setDuration(150).start();
        } catch (RuntimeException ignored) {
            // dragging still works without the target; releasing just won't dismiss
        }
    }

    private void hideTarget() {
        if (!targetShown) return;
        try { wm.removeViewImmediate(target); } catch (RuntimeException ignored) { }
        targetShown = false;
    }

    /** Dismiss target centre in screen coordinates (same space as the slider's x/y). */
    private int[] targetCenter() {
        int[] screen = screenSize();
        int s = dp(DismissTargetView.SIZE_DP);
        return new int[] {screen[0] / 2, screen[1] - dp(TARGET_BOTTOM_MARGIN_DP) - s / 2};
    }

    // ---------- volume ----------

    private void refresh() {
        if (slider == null) return;
        int max = volume.max();
        int level = volume.get();
        lastLevel = level;
        slider.setLevel(VolumeMath.fractionFromLevel(level, max), VolumeMath.iconState(level, max));
    }

    @Override
    public void onLevelPicked(float fraction) {
        int max = volume.max();
        int level = VolumeMath.levelFromFraction(fraction, max);
        slider.setIconState(VolumeMath.iconState(level, max));
        if (level != lastLevel) {
            try {
                volume.set(level);
            } catch (SecurityException ignored) {
                // e.g. Do Not Disturb policy; the receiver will resync the real level
            }
            if (lastLevel < 0 || VolumeMath.tickIndex(level, max) != VolumeMath.tickIndex(lastLevel, max)) {
                slider.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }
            lastLevel = level;
        }
    }

    @Override
    public void onTrackReleased() { refresh(); }

    // ---------- dragging ----------

    @Override
    public void onHandleDown(float rawX, float rawY) {
        downRawX = rawX;
        downRawY = rawY;
        downX = sliderParams.x;
        downY = sliderParams.y;
        dragging = false;
    }

    @Override
    public void onHandleDrag(float rawX, float rawY) {
        float dx = rawX - downRawX, dy = rawY - downRawY;
        if (!dragging) {
            if (dx * dx + dy * dy < touchSlop * touchSlop) return;
            dragging = true;
            showTarget();
        }
        sliderParams.x = downX + Math.round(dx);
        sliderParams.y = downY + Math.round(dy);
        clampSlider(screenSize());
        safeUpdate();

        if (targetShown) {
            int[] c = targetCenter();
            boolean hot = Geometry.inCircle(rawX, rawY, c[0], c[1], dp(HIT_RADIUS_DP));
            if (hot && !target.isHot()) target.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            target.setHot(hot);
        }
    }

    @Override
    public void onHandleRelease(float rawX, float rawY) {
        boolean dismiss = dragging && targetShown && target.isHot();
        hideTarget();
        if (!dragging) return;
        dragging = false;
        if (dismiss) {
            savePosition(downX, downY); // reopen where it was before being dragged away
            shutdown();
        } else {
            savePosition(sliderParams.x, sliderParams.y);
        }
    }

    private void savePosition(int x, int y) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt("x", x).putInt("y", y).apply();
    }

    private void clampSlider(int[] screen) {
        sliderParams.x = Geometry.clamp(sliderParams.x, 0, screen[0] - sliderW());
        sliderParams.y = Geometry.clamp(sliderParams.y, 0, screen[1] - sliderH());
    }

    private void safeUpdate() {
        if (!shown) return;
        try { wm.updateViewLayout(slider, sliderParams); } catch (RuntimeException ignored) { }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (!shown) return;
        hideTarget();
        clampSlider(screenSize());
        safeUpdate();
    }

    // ---------- helpers ----------

    private int dp(int v) { return Math.round(v * density); }
    private int sliderW() { return dp(SliderView.WIDTH_DP); }
    private int sliderH() { return dp(SliderView.HEIGHT_DP); }

    @SuppressWarnings("deprecation")
    private int[] screenSize() {
        if (Build.VERSION.SDK_INT >= 30) {
            Rect b = wm.getCurrentWindowMetrics().getBounds();
            return new int[] {b.width(), b.height()};
        }
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        return new int[] {m.widthPixels, m.heightPixels};
    }

    private void removeWindows() {
        hideTarget();
        if (!shown) return;
        try { unregisterReceiver(volumeReceiver); } catch (RuntimeException ignored) { }
        getContentResolver().unregisterContentObserver(settingsObserver);
        try { wm.removeViewImmediate(slider); } catch (RuntimeException ignored) { }
        shown = false;
        slider = null;
    }

    private void shutdown() {
        removeWindows();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        removeWindows();
        super.onDestroy();
    }
}
