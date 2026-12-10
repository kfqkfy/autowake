package com.kfq.autowake;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;

/**
 * 闹钟先到这里，再由「全屏通知」把界面推出来。
 */
public class AlarmReceiver extends BroadcastReceiver {

    public static final String CHANNEL = "autowake_trigger";
    public static final int NOTI_ID = 2001;

    @Override
    public void onReceive(Context ctx, Intent intent) {
        int slot = intent == null ? 0 : intent.getIntExtra("slot", 0);
        Diag.log(ctx, "闹钟广播已触发 slot=" + slot);

        if (slot == AlarmScheduler.REQ_IN || slot == AlarmScheduler.REQ_OUT) {
            SharedPreferences sp = AlarmScheduler.prefs(ctx);
            sp.edit().putString("fired_" + slot,
                    AlarmScheduler.dayKey(System.currentTimeMillis())).apply();
        }

        logState(ctx);

        try {
            Intent wake = new Intent(ctx, WakeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(wake);
            Diag.log(ctx, "直接 startActivity 已发出");
        } catch (Throwable t) {
            Diag.log(ctx, "直接 startActivity 失败: " + t);
        }

        try {
            postFullScreen(ctx);
        } catch (Throwable t) {
            Diag.log(ctx, "全屏通知失败: " + t);
        }

        AlarmScheduler.apply(ctx);
    }

    private void logState(Context ctx) {
        try {
            KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            boolean notiOk = Build.VERSION.SDK_INT < 24 || nm == null || nm.areNotificationsEnabled();
            Diag.log(ctx, "状态 锁屏=" + (km != null && km.isKeyguardLocked())
                    + " 亮屏=" + (pm != null && pm.isInteractive())
                    + " 通知开启=" + notiOk
                    + " 无障碍=" + WakeAccessibilityService.isConnected());
        } catch (Throwable t) {
            Diag.log(ctx, "读取状态失败: " + t);
        }
    }

    private void postFullScreen(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            Diag.log(ctx, "NotificationManager 为空");
            return;
        }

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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = nm.getNotificationChannel(CHANNEL);
            Diag.log(ctx, "全屏通知已发送 importance="
                    + (ch == null ? "null" : ch.getImportance()));
        } else {
            Diag.log(ctx, "全屏通知已发送");
        }
    }
}
