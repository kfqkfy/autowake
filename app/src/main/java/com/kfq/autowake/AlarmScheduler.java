package com.kfq.autowake;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.Calendar;

public final class AlarmScheduler {

    public static final String PREF = "autowake";
    public static final int REQ_IN = 1001;
    public static final int REQ_OUT = 1002;

    private AlarmScheduler() {
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 重新计算并登记两个闹钟（幂等，可随时调用） */
    public static void apply(Context ctx) {
        SharedPreferences sp = prefs(ctx);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        am.cancel(pending(ctx, REQ_IN));
        am.cancel(pending(ctx, REQ_OUT));

        if (!sp.getBoolean("enabled", false)) return;

        boolean weekdays = sp.getBoolean("weekdays", true);
        long inAt = next(sp.getInt("in_h", 8), sp.getInt("in_m", 0), weekdays);
        set(am, ctx, REQ_IN, inAt);

        if (sp.getBoolean("out_enabled", true)) {
            long outAt = next(sp.getInt("out_h", 18), sp.getInt("out_m", 0), weekdays);
            set(am, ctx, REQ_OUT, outAt);
        }
    }

    /** 下一次触发的时间戳；weekdays=true 时跳过周六周日 */
    public static long next(int h, int m, boolean weekdays) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, h);
        c.set(Calendar.MINUTE, m);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= System.currentTimeMillis() + 3000L) {
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        if (weekdays) {
            while (c.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY
                    || c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
                c.add(Calendar.DAY_OF_YEAR, 1);
            }
        }
        return c.getTimeInMillis();
    }

    static PendingIntent pending(Context ctx, int req) {
        Intent i = new Intent(ctx, WakeActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(ctx, req, i, flags);
    }

    static void set(AlarmManager am, Context ctx, int req, long at) {
        PendingIntent p = pending(ctx, req);
        try {
            // setAlarmClock：Doze 下不推迟，且在通知栏有闹钟图标
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, p), p);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
        }
    }
}
