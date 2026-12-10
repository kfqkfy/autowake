package com.kfq.autowake;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

/**
 * 闹钟先到这里，再由「全屏通知」把界面推出来。
 * 锁屏时普通 startActivity 会被挡，但系统代发的 fullScreenIntent 不会。
 */
public class AlarmReceiver extends BroadcastReceiver {

    public static final String CHANNEL = "autowake_trigger";
    public static final int NOTI_ID = 2001;

    @Override
    public void onReceive(Context ctx, Intent intent) {
        int slot = intent == null ? 0 : intent.getIntExtra("slot", 0);
        Diag.log(ctx, "闹钟广播已触发 slot=" + slot);

        // 记下这个时段今天已经触发过，避免重复排程导致连环触发
        if (slot == AlarmScheduler.REQ_IN || slot == AlarmScheduler.REQ_OUT) {
            SharedPreferences sp = AlarmScheduler.prefs(ctx);
            sp.edit().putString("fired_" + slot, AlarmScheduler.dayKey(System.currentTimeMillis())).apply();
        }

        // 路线一：直接拉起（屏幕亮着时通常就能成）
        try {
            Intent wake = new Intent(ctx, WakeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(wake);
            Diag.log(ctx, "直接 startActivity 已发出");
        } catch (Throwable t) {
            Diag.log(ctx, "直接 startActivity 失败: " + t);
        }

        // 路线二：全屏通知，由系统在锁屏上弹出（关键）
        try {
            postFullScreen(ctx);
            Diag.log(ctx, "全屏通知已发送");
        } catch (Throwable t) {
            Diag.log(ctx, "全屏通知失败: " + t);
        }

        // 先把下一次排上（同一天同槽位不会再排，避免连环触发）
        AlarmScheduler.apply(ctx);
    }

    private void postFullScreen(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, "打卡唤醒", NotificationManager.IMPORTANCE_HIGH);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            ch.setBypassDnd(true);
            nm.createNotificationChannel(ch);
        }

        Intent i = new Intent(ctx, WakeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent fs = PendingIntent.getActivity(ctx, NOTI_ID, i, flags);

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            b = new Notification.Builder(ctx, CHANNEL);
        } else {
            b = new Notification.Builder(ctx);
        }
        b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("AutoWake")
                .setContentText("正在打开钉钉")
                .setCategory(Notification.CATEGORY_ALARM)
                .setPriority(Notification.PRIORITY_MAX)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setFullScreenIntent(fs, true)
                .setAutoCancel(true)
                .setOngoing(true);

        nm.notify(NOTI_ID, b.build());
    }
}
