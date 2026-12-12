package com.tienich.termuxmonitor;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private LinearLayout root;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        addText("Termux Monitor", 22);
        status = addText("", 15);

        addButton("1. Cho phép hiện trên ứng dụng khác", v ->
                openSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
        addButton("2. Bỏ giới hạn pin (chạy nền)", v -> {
            if (ignoringBattery()) {
                toast("Đã bỏ giới hạn pin rồi");
            } else {
                openSettings(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            }
        });
        addButton("3. Cho phép thông báo", v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsAllowed()) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            } else {
                toast("Đã được phép hoặc máy không cần cấp");
            }
        });
        addButton("4. Cài đặt ứng dụng (tự khởi chạy / quyền bị hạn chế)", v ->
                openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS));

        addCheckBox("Tự chạy khi bật máy", Prefs.AUTO_START);
        addCheckBox("Tự mở Termux khi bật máy", Prefs.OPEN_TERMUX);
        addCheckBox("Giữ màn hình luôn sáng (chặn tự tắt màn hình)", Prefs.KEEP_AWAKE);

        addButton("BẬT ô nổi CPU / RAM", v -> {
            if (!Settings.canDrawOverlays(this)) {
                toast("Hãy làm bước 1 trước");
                return;
            }
            startForegroundService(new Intent(this, OverlayService.class));
        });
        addButton("TẮT ô nổi", v -> {
            Prefs.get(this).edit().putBoolean(Prefs.RUNNING, false).apply();
            stopService(new Intent(this, OverlayService.class));
        });
        addButton("Mở thử Termux", v -> Termux.open(this));

        addText("Ô nổi: kéo để di chuyển, chạm để mở Termux, giữ lâu để mở màn hình này.\n"
                + "Dấu ~ trước số CPU là ước lượng theo xung nhịp (Android chặn đọc CPU thật).\n"
                + "Giữ màn hình sáng chỉ hoạt động khi ô nổi đang chạy; có thể bật/tắt nhanh ở thông báo.\n"
                + "Máy đặt khóa màn hình (PIN, vân tay) thì app chỉ tự chạy sau khi bạn mở khóa lần đầu sau khi bật máy.", 13);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        refreshStatus();
    }

    private void refreshStatus() {
        status.setText("Hiện trên ứng dụng khác: " + mark(Settings.canDrawOverlays(this))
                + "\nBỏ giới hạn pin: " + mark(ignoringBattery())
                + "\nThông báo: " + mark(notificationsAllowed()));
    }

    private static String mark(boolean ok) {
        return ok ? "✅" : "❌ chưa cấp";
    }

    private boolean ignoringBattery() {
        return ((PowerManager) getSystemService(POWER_SERVICE))
                .isIgnoringBatteryOptimizations(getPackageName());
    }

    private boolean notificationsAllowed() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void openSettings(String action) {
        try {
            startActivity(new Intent(action, Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) {
            toast("Máy không mở được mục này, hãy vào Cài đặt > Ứng dụng");
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private TextView addText(String text, int size) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setPadding(0, 12, 0, 12);
        root.addView(view);
        return view;
    }

    private void addButton(String text, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setOnClickListener(listener);
        root.addView(button);
    }

    private void addCheckBox(String text, String key) {
        CheckBox box = new CheckBox(this);
        box.setText(text);
        box.setChecked(Prefs.get(this).getBoolean(key, true));
        box.setOnCheckedChangeListener((view, checked) ->
                Prefs.get(this).edit().putBoolean(key, checked).apply());
        root.addView(box);
    }
}
