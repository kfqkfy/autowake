package com.kfq.autowake;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;

/**
 * 这个服务本身不做事，它的作用是让本应用拥有一个「由系统绑定的服务」。
 * 这属于 Android 后台启动 Activity 的官方豁免项，锁屏时也能把界面拉起来。
 */
public class WakeAccessibilityService extends AccessibilityService {

    private static volatile boolean connected = false;

    public static boolean isConnected() {
        return connected;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        connected = true;
        Diag.log(this, "无障碍服务已连接");
    }

    @Override
    public boolean onUnbind(Intent intent) {
        connected = false;
        Diag.log(this, "无障碍服务已断开");
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // 不做任何事
    }

    @Override
    public void onInterrupt() {
    }
}
