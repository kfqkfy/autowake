# AutoWake

定时点亮屏幕 -> 自动关闭锁屏 -> 拉起钉钉 -> 靠极速打卡完成打卡。

## 前提

- 手机不设锁屏密码（有密码时 requestDismissKeyguard 会弹密码键盘，自动化失败）
- 钉钉已登录，考勤组允许极速打卡
- 已授予：悬浮窗权限、忽略电池优化（App 内按钮 1 和 2）
- 华为/鸿蒙：应用启动管理 → 本应用 → 手动管理，三项全开

## 构建

推到 GitHub 后自动编译，见 .github/workflows/build-apk.yml。
产物在 Actions 页面底部 Artifacts -> autowake-debug -> 解压得到 app-debug.apk。
debug 包自带调试签名，可直接安装。

## 原理

| 步骤 | 实现 |
|---|---|
| 定时 | AlarmManager.setAlarmClock，Doze 下不推迟 |
| 亮屏 | Activity.setTurnScreenOn(true) |
| 浮于锁屏 | setShowWhenLocked(true) |
| 关锁屏 | KeyguardManager.requestDismissKeyguard()（无密码时静默成功） |
| 拉钉钉 | getLaunchIntentForPackage("com.alibaba.android.rimet") |
| 次日重排 | onDestroy + 开机广播里重新 apply() |

## 注意

普通 App 无法注入触摸事件（需要系统签名的 INJECT_EVENTS），所以不能模拟上滑，只能走上面的官方 API。

## 随机延迟

勾选「随机延迟最多」并填分钟数（默认 5），每次排程会在基准时间上叠加 0 到 N 分钟的随机偏移，
避免每天打卡时间完全一致。界面上的「上班(含随机)」显示的是本次真实触发时间。

## 华为/鸿蒙必开的一项（关键）

设置 -> 应用和服务 -> 应用管理 -> AutoWake -> 权限 -> 其他：

- 后台弹窗：必须打开（这才是 ROM 层真正放行"后台启动界面"的开关）
- 悬浮窗：打开
- 在锁定的设备上以全屏活动的形式显示通知：打开

无障碍服务、悬浮窗权限都不是决定性的；这一项不开，锁屏时永远拉不起界面。

## 装机清单

1. 安装 APK
2. 打开"后台弹窗"等上面三项权限
3. App 内：授权悬浮窗、忽略电池优化
4. 设置上班/下班时间，勾选"启用定时唤醒"，保存并排程
5. 状态栏确认"系统下一个闹钟"有值
6. 关闭锁屏密码，屏幕休眠设为"永不"更稳
