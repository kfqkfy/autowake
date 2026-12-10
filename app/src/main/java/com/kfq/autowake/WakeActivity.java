package com.kfq.autowake;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * 定时被闹钟拉起：点亮屏幕 -> 关闭锁屏（无密码场景）-> 启动钉钉 -> 自我结束
 */
public class WakeActivity extends Activity {

    private static final String TAG = "AutoWake";
    private static final String TARGET = "com.alibaba.android.rimet";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean launched = false;

    private final Runnable launchRunnable = new Runnable() {
        @Override public void run() { launchTarget(); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        // 让屏幕亮起来，并且允许显示在锁屏之上
        setTurnScreenOn(true);
        setShowWhenLocked(true);

        KeyguardManager km = getSystemService(KeyguardManager.class);
        if (km != null && km.isKeyguardLocked()) {
            km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() { launchTarget(); }
                @Override public void onDismissError() { launchTarget(); }
                @Override public void onDismissCancelled() { }
            });
            // 兜底：某些 ROM 不回调，1.5 秒后硬拉一次
            handler.postDelayed(launchRunnable, 1500);
        } else {
            handler.postDelayed(launchRunnable, 300);
        }

        // 6 秒后自己退出，把前台还给钉钉
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                finishAndRemoveTask();
            }
        }, 6000);
    }

    private void launchTarget() {
        if (launched) return;
        launched = true;
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage(TARGET);
            if (i == null) {
                Log.w(TAG, "target app not found: " + TARGET);
                return;
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
            Log.i(TAG, "launched " + TARGET);
        } catch (Exception e) {
            Log.e(TAG, "launch failed", e);
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        // 不管成功与否，都把明天的闹钟排上
        AlarmScheduler.apply(this);
        super.onDestroy();
    }
}
