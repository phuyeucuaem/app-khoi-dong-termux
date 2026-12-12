package com.tienich.termuxmonitor;

import android.app.ActivityManager;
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
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.TextView;

import java.io.File;
import java.util.Locale;

public class OverlayService extends Service {
    static final String EXTRA_FROM_BOOT = "from_boot";
    private static final String ACTION_STOP = "com.tienich.termuxmonitor.STOP";
    private static final String ACTION_TOGGLE_AWAKE = "com.tienich.termuxmonitor.TOGGLE_AWAKE";
    private static final String CHANNEL = "monitor";
    private static final int NOTIFICATION_ID = 1;
    private static final long REFRESH_MS = 2000;       // chu ky cap nhat
    private static final long TERMUX_DELAY_MS = 10000; // cho may khoi dong xong roi mo Termux

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SystemStats stats = new SystemStats(
            new File("/proc/stat"), new File("/sys/devices/system/cpu"));

    private WindowManager windowManager;
    private WindowManager.LayoutParams params;
    private TextView bubble;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            update();
            handler.postDelayed(this, REFRESH_MS);
        }
    };

    private final Runnable launchTermux = () -> Termux.open(OverlayService.this);

    // Doi cai dat "giu man hinh sang" (tu app hoac tu thong bao) thi ap dung ngay
    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener =
            (prefs, key) -> {
                if (Prefs.KEEP_AWAKE.equals(key)) {
                    applyKeepAwake();
                    refreshNotification();
                }
            };

    // Tat man hinh thi ngung do de do ton pin
    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            handler.removeCallbacks(tick);
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction()) && bubble != null) {
                handler.post(tick);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        startInForeground();
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screenReceiver, filter);
        Prefs.get(this).registerOnSharedPreferenceChangeListener(prefListener);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            Prefs.get(this).edit().putBoolean(Prefs.RUNNING, false).apply();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_TOGGLE_AWAKE.equals(intent.getAction())) {
            SharedPreferences prefs = Prefs.get(this);
            prefs.edit().putBoolean(Prefs.KEEP_AWAKE, !keepAwake()).apply();
            return START_STICKY;
        }
        if (!Settings.canDrawOverlays(this) || (bubble == null && !showBubble())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        Prefs.get(this).edit().putBoolean(Prefs.RUNNING, true).apply();
        if (intent != null && intent.getBooleanExtra(EXTRA_FROM_BOOT, false)
                && Prefs.get(this).getBoolean(Prefs.OPEN_TERMUX, true)) {
            handler.removeCallbacks(launchTermux);
            handler.postDelayed(launchTermux, TERMUX_DELAY_MS);
        }
        return START_STICKY; // he thong tat thi tu chay lai
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        Prefs.get(this).unregisterOnSharedPreferenceChangeListener(prefListener);
        unregisterReceiver(screenReceiver);
        if (bubble != null) {
            windowManager.removeView(bubble);
            bubble = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startInForeground() {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        manager.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Theo dõi CPU/RAM", NotificationManager.IMPORTANCE_LOW));
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private Notification buildNotification() {
        boolean awake = keepAwake();
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent toggle = PendingIntent.getService(this, 2,
                new Intent(this, OverlayService.class).setAction(ACTION_TOGGLE_AWAKE),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, OverlayService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE);

        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Termux Monitor đang chạy")
                .setContentText(awake ? "Đang giữ màn hình luôn sáng" : "Màn hình tự tắt theo cài đặt máy")
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(R.drawable.ic_stat,
                        awake ? "Cho phép tắt màn hình" : "Giữ màn hình sáng", toggle).build())
                .addAction(new Notification.Action.Builder(R.drawable.ic_stat, "Tắt app", stop).build())
                .build();
    }

    private void refreshNotification() {
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE))
                .notify(NOTIFICATION_ID, buildNotification());
    }

    private boolean keepAwake() {
        return Prefs.get(this).getBoolean(Prefs.KEEP_AWAKE, true);
    }

    /** Cam co KEEP_SCREEN_ON vao o noi: o noi dang hien thi thi man hinh khong tu tat. */
    private void applyKeepAwake() {
        if (bubble == null || params == null) {
            return;
        }
        if (keepAwake()) {
            params.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        } else {
            params.flags &= ~WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        }
        windowManager.updateViewLayout(bubble, params);
    }

    private boolean showBubble() {
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        TextView view = new TextView(this);
        view.setTextColor(Color.WHITE);
        view.setTextSize(12);
        view.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        view.setPadding(dp(8), dp(5), dp(8), dp(5));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xCC111111);
        background.setCornerRadius(dp(10));
        view.setBackground(background);
        view.setText("CPU   --%\nRAM   --%");

        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | (keepAwake() ? WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON : 0),
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = Prefs.get(this).getInt(Prefs.X, 0);
        params.y = Prefs.get(this).getInt(Prefs.Y, dp(100));
        view.setOnTouchListener(new DragListener());

        try {
            windowManager.addView(view, params);
        } catch (RuntimeException e) {
            return false;
        }
        bubble = view;
        handler.post(tick);
        return true;
    }

    private void update() {
        SystemStats.Cpu cpu = stats.readCpu();
        ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
        ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(memory);
        int ram = SystemStats.percent(memory.totalMem - memory.availMem, memory.totalMem);
        String cpuText = cpu.percent < 0 ? "--" : (cpu.estimated ? "~" : "") + cpu.percent;
        bubble.setText(String.format(Locale.US, "CPU %4s%%\nRAM %4d%%", cpuText, ram));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** Keo de di chuyen, cham de mo Termux, giu lau de mo cai dat. */
    private class DragListener implements View.OnTouchListener {
        private int startX;
        private int startY;
        private float touchX;
        private float touchY;
        private boolean dragging;

        @Override
        public boolean onTouch(View view, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startX = params.x;
                    startY = params.y;
                    touchX = event.getRawX();
                    touchY = event.getRawY();
                    dragging = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - touchX;
                    float dy = event.getRawY() - touchY;
                    int slop = ViewConfiguration.get(OverlayService.this).getScaledTouchSlop();
                    if (dragging || Math.hypot(dx, dy) > slop) {
                        dragging = true;
                        params.x = startX + Math.round(dx);
                        params.y = startY + Math.round(dy);
                        windowManager.updateViewLayout(view, params);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (dragging) {
                        Prefs.get(OverlayService.this).edit()
                                .putInt(Prefs.X, params.x).putInt(Prefs.Y, params.y).apply();
                    } else if (event.getEventTime() - event.getDownTime()
                            >= ViewConfiguration.getLongPressTimeout()) {
                        startActivity(new Intent(OverlayService.this, MainActivity.class)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } else {
                        Termux.open(OverlayService.this);
                    }
                    return true;
                default:
                    return false;
            }
        }
    }
}
