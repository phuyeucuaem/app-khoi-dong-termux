package com.tienich.termuxmonitor;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        boolean updated = Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);
        boolean booted = Intent.ACTION_BOOT_COMPLETED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action)
                || "com.htc.intent.action.QUICKBOOT_POWERON".equals(action);
        if (!updated && !booted) {
            return;
        }
        SharedPreferences prefs = Prefs.get(context);
        if (booted && !prefs.getBoolean(Prefs.AUTO_START, true)) {
            return;
        }
        if (updated && !prefs.getBoolean(Prefs.RUNNING, false)) {
            return;
        }
        if (!Settings.canDrawOverlays(context)) {
            return;
        }
        Intent service = new Intent(context, OverlayService.class)
                .putExtra(OverlayService.EXTRA_FROM_BOOT, booted);
        context.startForegroundService(service);
    }
}
