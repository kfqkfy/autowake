package com.kfq.autowake;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public final class AlarmScheduler {

    public static final String PREF = "autowake";
    public static final int REQ_IN = 1001;
    public static final int REQ_OUT = 1002;
    public static final int REQ_TEST = 1003;

    private AlarmScheduler() {
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    static String fmt(long t) {
        return new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date(t));
    }

    public static void apply(Context ctx) {
        try {
            SharedPreferences sp = prefs(ctx);
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                Diag.log(ctx, "排程失败: AlarmManager 为空");
                return;
            }
            boolean enabled = sp.getBoolean("enabled", false);
            boolean weekdays = sp.getBoolean("weekdays", true);

            am.cancel(pending(ctx, REQ_IN));
            am.cancel(pending(ctx, REQ_OUT));

            Diag.log(ctx, "排程 enabled=" + enabled + " weekdays=" + weekdays);
            if (!enabled) {
                Diag.log(ctx, "未启用 -> 已取消全部闹钟");
                return;
            }

            long inAt = next(sp.getInt("in_h", 8), sp.getInt("in_m", 0), weekdays);
            Diag.log(ctx, "上班闹钟 -> " + fmt(inAt));
            set(am, ctx, REQ_IN, inAt);

            if (sp.getBoolean("out_enabled", true)) {
                long outAt = next(sp.getInt("out_h", 18), sp.getInt("out_m", 0), weekdays);
                Diag.log(ctx, "下班闹钟 -> " + fmt(outAt));
                set(am, ctx, REQ_OUT, outAt);
            }

            AlarmManager.AlarmClockInfo info = am.getNextAlarmClock();
            if (info == null) {
                Diag.log(ctx, "!! 系统里查不到已登记的下一个闹钟");
            } else {
                Diag.log(ctx, "系统下一个闹钟 = " + fmt(info.getTriggerTime()));
            }
        } catch (Throwable t) {
            Diag.log(ctx, "排程异常: " + t);
        }
    }

    public static void scheduleTest(Context ctx, int seconds) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            long at = System.currentTimeMillis() + seconds * 1000L;
            PendingIntent p = pending(ctx, REQ_TEST);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, p), p);
            Diag.log(ctx, "测试闹钟已登记 -> " + fmt(at));
        } catch (Throwable t) {
            Diag.log(ctx, "测试闹钟登记失败: " + t);
        }
    }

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

    /** 闹钟先发给广播接收器，再由它发全屏通知（锁屏也能弹） */
    static PendingIntent pending(Context ctx, int req) {
        Intent i = new Intent(ctx, AlarmReceiver.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(ctx, req, i, flags);
    }

    static void set(AlarmManager am, Context ctx, int req, long at) {
        PendingIntent p = pending(ctx, req);
        try {
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, p), p);
            Diag.log(ctx, "闹钟已登记 req=" + req);
        } catch (Throwable t) {
            Diag.log(ctx, "setAlarmClock 失败(req=" + req + "): " + t);
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
                Diag.log(ctx, "改用 setExactAndAllowWhileIdle 成功");
            } catch (Throwable t2) {
                Diag.log(ctx, "setExact 也失败: " + t2);
            }
        }
    }
}
