package com.tienich.termuxmonitor;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    static final String AUTO_START = "auto_start";
    static final String OPEN_TERMUX = "open_termux";
    static final String RUNNING = "running";
    static final String KEEP_AWAKE = "keep_awake";
    static final String X = "x";
    static final String Y = "y";

    static SharedPreferences get(Context context) {
        return context.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }
}
