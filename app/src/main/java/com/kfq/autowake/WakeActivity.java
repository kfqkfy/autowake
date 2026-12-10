package com.kfq.autowake;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * 定时被拉起：亮屏 -> 关锁屏 -> 启动钉钉 -> 退出
 * 每一步都写进 Diag 日志，界面上可直接查看
 */
public class WakeActivity extends Activity {

    private static final String TARGET = "com.alibaba.android.rimet";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean launched = false;

    private final Runnable launchRunnable = new Runnable() {
        @Override public void run() { launchTarget(); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Diag.log(this, "WakeActivity 启动");
        try {
            android.app.NotificationManager nm =
                    (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(AlarmReceiver.NOTI_ID);
        } catch (Throwable ignored) {
        }

        // 1. 亮屏 + 显示在锁屏之上（两种写法都上，兼容不同 ROM）
        try {
            setTurnScreenOn(true);
            setShowWhenLocked(true);
        } catch (Throwable t) {
            Diag.log(this, "setTurnScreenOn 异常: " + t);
        }
        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        Diag.log(this, "已请求亮屏");

        // 2. 判断当前锁屏状态
        KeyguardManager km = getSystemService(KeyguardManager.class);
        boolean locked = km != null && km.isKeyguardLocked();
        boolean secure = km != null && km.isKeyguardSecure();
        Diag.log(this, "keyguard locked=" + locked + " secure=" + secure);

        if (km != null && locked) {
            if (secure) {
                Diag.log(this, "检测到锁屏密码，无法自动解锁");
                toast("有锁屏密码，App 无法自动解锁");
            }
            km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() {
                    Diag.log(WakeActivity.this, "锁屏已关闭");
                    launchTarget();
                }
                @Override public void onDismissError() {
                    Diag.log(WakeActivity.this, "关闭锁屏失败");
                    launchTarget();
                }
                @Override public void onDismissCancelled() {
                    Diag.log(WakeActivity.this, "关闭锁屏被取消");
                }
            });
            handler.postDelayed(launchRunnable, 1800);
        } else {
            Diag.log(this, "当前未锁屏，直接启动");
            handler.postDelayed(launchRunnable, 300);
        }

        handler.postDelayed(new Runnable() {
            @Override public void run() { finishAndRemoveTask(); }
        }, 8000);
    }

    private void launchTarget() {
        if (launched) return;
        launched = true;

        PowerManager pm = getSystemService(PowerManager.class);
        if (pm != null) {
            Diag.log(this, "屏幕状态 interactive=" + pm.isInteractive());
        }

        PackageManager pkg = getPackageManager();
        Intent i = pkg.getLaunchIntentForPackage(TARGET);
        if (i == null) {
            Diag.log(this, "找不到钉钉 " + TARGET + "（未安装或包名不符）");
            toast("找不到钉钉");
            return;
        }
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
            Diag.log(this, "已启动钉钉 OK");
        } catch (Throwable t) {
            Diag.log(this, "启动钉钉失败: " + t);
            try {
                Intent alt = new Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                        .setPackage(TARGET)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(alt);
                Diag.log(this, "备用方式启动钉钉 OK");
            } catch (Throwable t2) {
                Diag.log(this, "备用方式也失败: " + t2);
            }
        }
    }

    private void toast(String s) {
        try {
            Toast.makeText(this, s, Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        AlarmScheduler.apply(this);
        super.onDestroy();
    }
}
