package com.kfq.autowake;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 把每一步执行结果记在本地，界面上能直接看到卡在哪一环 */
public final class Diag {

    private static final String PREF = "diag";
    private static final int MAX_LINES = 80;

    private Diag() {
    }

    public static synchronized void log(Context c, String msg) {
        SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String old = sp.getString("lines", "");
        String ts = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date());
        String merged = ts + "  " + msg + "\n" + old;

        String[] arr = merged.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(arr.length, MAX_LINES); i++) {
            sb.append(arr[i]).append('\n');
        }
        sp.edit().putString("lines", sb.toString()).apply();
    }

    public static String dump(Context c) {
        String s = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("lines", "");
        return s.isEmpty() ? "(还没有记录)" : s;
    }

    public static void clear(Context c) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply();
    }
}
