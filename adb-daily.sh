#!/bin/bash
# 用 adb 定时点亮屏幕 -> 上滑解锁 -> 打开钉钉
# 由 launchd/cron 调用；手机需保持 USB 连接且已授权调试

ADB="$HOME/Library/Android/sdk/platform-tools/adb"
PKG="com.alibaba.android.rimet"
LOG="$HOME/Library/Logs/autowake.log"

# 0~5 分钟随机延迟
jitter=$(( RANDOM % 300 ))
echo "$(date '+%F %T') sleep ${jitter}s" >> "$LOG"
sleep "$jitter"

"$ADB" shell input keyevent KEYCODE_WAKEUP
sleep 1
# 上滑解锁（无锁屏密码时有效）
"$ADB" shell input swipe 540 1800 540 600 200
sleep 1
"$ADB" shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >> "$LOG" 2>&1
echo "$(date '+%F %T') done" >> "$LOG"
