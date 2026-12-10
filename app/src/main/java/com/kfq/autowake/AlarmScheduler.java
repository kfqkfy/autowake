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
import java.util.Random;

public final class AlarmScheduler {

    public static final String PREF = "autowake";
    public static final int REQ_IN = 1001;
    public static final int REQ_OUT = 1002;
    public static final int REQ_TEST = 1003;

    private static final Random RND = new Random();

    private AlarmScheduler() {
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    static String fmt(long t) {
        return new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date(t));
    }

    /** 基准时间：今天或下一个符合条件的日子（含 jitter 窗口判断） */
    public static long plan(int h, int m, boolean weekdays, long jitterMs) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, h);
        c.set(Calendar.MINUTE, m);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long now = System.currentTimeMillis();
        while (true) {
            boolean passed = c.getTimeInMillis() + jitterMs <= now;
            boolean weekend = weekdays
                    && (c.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY
                    || c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY);
            if (!passed && !weekend) break;
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        return c.getTimeInMillis();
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
            int jitterMin = sp.getBoolean("jitter", true) ? sp.getInt("jitter_min", 5) : 0;
            long jitterMs = Math.max(0, Math.min(60, jitterMin)) * 60_000L;

            am.cancel(pending(ctx, REQ_IN));
            am.cancel(pending(ctx, REQ_OUT));

            Diag.log(ctx, "排程 enabled=" + enabled + " weekdays=" + weekdays
                    + " 随机延迟<=" + (jitterMs / 60000) + "分");
            if (!enabled) {
                Diag.log(ctx, "未启用 -> 已取消全部闹钟");
                return;
            }

            SharedPreferences.Editor ed = sp.edit();

            long inAt = fireAt(sp.getInt("in_h", 8), sp.getInt("in_m", 0), weekdays, jitterMs, ctx, "上班");
            set(am, ctx, REQ_IN, inAt);
            ed.putLong("plan_in", inAt);

            if (sp.getBoolean("out_enabled", true)) {
                long outAt = fireAt(sp.getInt("out_h", 18), sp.getInt("out_m", 0), weekdays, jitterMs, ctx, "下班");
                set(am, ctx, REQ_OUT, outAt);
                ed.putLong("plan_out", outAt);
            } else {
                ed.remove("plan_out");
            }
            ed.apply();

            AlarmManager.AlarmClockInfo info = am.getNextAlarmClock();
            Diag.log(ctx, info == null ? "!! 系统里查不到已登记的下一个闹钟"
                    : "系统下一个闹钟 = " + fmt(info.getTriggerTime()));
        } catch (Throwable t) {
            Diag.log(ctx, "排程异常: " + t);
        }
    }

    /** 基准时间 + 0..jitterMs 的随机偏移 */
    private static long fireAt(int h, int m, boolean weekdays, long jitterMs, Context ctx, String tag) {
        long base = plan(h, m, weekdays, jitterMs);
        long offset = jitterMs > 0 ? (long) (RND.nextDouble() * jitterMs) : 0L;
        long at = base + offset;
        long now = System.currentTimeMillis();
        if (at < now + 1000L) at = now + 1000L;
        Diag.log(ctx, tag + "基准 " + fmt(base) + " + 随机 "
                + (offset / 60000) + "分" + ((offset / 1000) % 60) + "秒"
                + " -> " + fmt(at));
        return at;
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

    /** 兼容旧调用：基准时间（不含随机偏移） */
    public static long next(int h, int m, boolean weekdays) {
        return plan(h, m, weekdays, 0L);
    }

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
