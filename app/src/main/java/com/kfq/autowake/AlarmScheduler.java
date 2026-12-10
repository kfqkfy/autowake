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

    static String dayKey(long t) {
        return new SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(new Date(t));
    }

    /** 基准时间：已经过去的时段直接滚到下一个符合条件的日子 */
    public static long plan(int h, int m, boolean weekdays) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, h);
        c.set(Calendar.MINUTE, m);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long now = System.currentTimeMillis();
        while (c.getTimeInMillis() <= now || (weekdays && isWeekend(c))) {
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        return c.getTimeInMillis();
    }

    private static boolean isWeekend(Calendar c) {
        int d = c.get(Calendar.DAY_OF_WEEK);
        return d == Calendar.SATURDAY || d == Calendar.SUNDAY;
    }

    private static long nextDay(long ts, boolean weekdays) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ts);
        do {
            c.add(Calendar.DAY_OF_YEAR, 1);
        } while (weekdays && isWeekend(c));
        return c.getTimeInMillis();
    }

    /** 这一槽位今天是否已经触发过（防止同一时段的重复触发） */
    private static boolean firedToday(Context ctx, int slot, long ts) {
        String key = prefs(ctx).getString("fired_" + slot, "");
        return !key.isEmpty() && key.equals(dayKey(ts));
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

            long inAt = fireAt(sp.getInt("in_h", 8), sp.getInt("in_m", 0), weekdays, jitterMs, ctx, "上班", REQ_IN);
            set(am, ctx, REQ_IN, inAt);
            ed.putLong("plan_in", inAt);

            if (sp.getBoolean("out_enabled", true)) {
                long outAt = fireAt(sp.getInt("out_h", 18), sp.getInt("out_m", 0), weekdays, jitterMs, ctx, "下班", REQ_OUT);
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

    /** 基准日 + 0..jitterMs 随机偏移；今天已触发过的槽位顺延一天 */
    private static long fireAt(int h, int m, boolean weekdays, long jitterMs,
                               Context ctx, String tag, int slot) {
        long base = plan(h, m, weekdays);
        if (firedToday(ctx, slot, base)) {
            base = nextDay(base, weekdays);
            Diag.log(ctx, tag + "今天已触发过，顺延到 " + fmt(base));
        }
        long offset = jitterMs > 0 ? (long) (RND.nextDouble() * jitterMs) : 0L;
        long at = base + offset;
        Diag.log(ctx, tag + "基准 " + fmt(base) + " + 随机 "
                + (offset / 60000) + "分" + ((offset / 1000) % 60) + "秒 -> " + fmt(at));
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

    /** 兼容旧调用：不含随机偏移的基准时间 */
    public static long next(int h, int m, boolean weekdays) {
        return plan(h, m, weekdays);
    }

    static PendingIntent pending(Context ctx, int req) {
        Intent i = new Intent(ctx, AlarmReceiver.class);
        i.putExtra("slot", req);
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
            Diag.log(ctx, "闹钟已登记 req=" + req + " -> " + fmt(at));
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
