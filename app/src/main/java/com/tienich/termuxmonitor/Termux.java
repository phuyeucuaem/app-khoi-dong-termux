package com.tienich.termuxmonitor;

import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

final class Termux {
    private static final String PACKAGE = "com.termux";

    static void open(Context context) {
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(PACKAGE);
        if (intent == null) {
            Toast.makeText(context, "Chưa cài Termux trên máy", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            Toast.makeText(context, "Không mở được Termux: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
