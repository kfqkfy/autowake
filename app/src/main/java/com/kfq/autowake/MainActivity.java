package com.kfq.autowake;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.text.InputType;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private TimePicker inPicker, outPicker;
    private CheckBox cbOut, cbWeekdays, cbEnabled, cbJitter;
    private EditText jitterEdit;
    private TextView status;
    private TextView logView;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(buildUi());
        loadPrefs();
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        refreshLog();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private TextView title(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(16);
        t.setPadding(0, dp(14), 0, dp(6));
        return t;
    }

    private TimePicker picker() {
        TimePicker tp = new TimePicker(this);
        tp.setIs24HourView(true);
        return tp;
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(20));

        inPicker = picker();
        outPicker = picker();

        cbOut = new CheckBox(this);
        cbOut.setText("打下班卡");

        cbWeekdays = new CheckBox(this);
        cbWeekdays.setText("仅周一至周五");
        cbWeekdays.setChecked(true);

        cbEnabled = new CheckBox(this);
        cbEnabled.setText("启用定时唤醒");

        cbJitter = new CheckBox(this);
        cbJitter.setText("随机延迟最多");

        jitterEdit = new EditText(this);
        jitterEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
        jitterEdit.setText("5");
        jitterEdit.setSingleLine(true);

        status = new TextView(this);
        status.setTextSize(13);
        status.setPadding(0, dp(12), 0, dp(12));

        logView = new TextView(this);
        logView.setTextSize(11);
        logView.setPadding(0, dp(8), 0, dp(8));

        root.addView(title("上班打卡时间"));
        root.addView(inPicker);

        root.addView(cbOut);
        root.addView(title("下班打卡时间"));
        root.addView(outPicker);

        root.addView(cbWeekdays);
        root.addView(cbEnabled);

        LinearLayout jitterRow = new LinearLayout(this);
        jitterRow.setOrientation(LinearLayout.HORIZONTAL);
        jitterRow.setGravity(Gravity.CENTER_VERTICAL);
        jitterRow.addView(cbJitter);
        jitterRow.addView(jitterEdit, new LinearLayout.LayoutParams(dp(70),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView unit = new TextView(this);
        unit.setText("分钟");
        jitterRow.addView(unit);
        root.addView(jitterRow);

        root.addView(button("保存并排程", new View.OnClickListener() {
            @Override public void onClick(View v) { savePrefs(); }
        }));

        root.addView(button("1. 授予悬浮窗权限", new View.OnClickListener() {
            @Override public void onClick(View v) { overlaySettings(); }
        }));

        root.addView(button("开启无障碍服务(关键)", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    Toast.makeText(MainActivity.this, "找到 AutoWake 并打开", Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "请手动到无障碍设置里开启", Toast.LENGTH_LONG).show();
                }
            }
        }));

        root.addView(button("2. 忽略电池优化", new View.OnClickListener() {
            @Override public void onClick(View v) { batterySettings(); }
        }));

        root.addView(button("3. 立即测试一次", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Diag.log(MainActivity.this, "--- 手动测试 ---");
                startActivity(new Intent(MainActivity.this, WakeActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        }));

        root.addView(status);
        root.addView(button("60秒后测试(走真实闹钟通道)", new View.OnClickListener() {
            @Override public void onClick(View v) {
                AlarmScheduler.scheduleTest(MainActivity.this, 60);
                Diag.log(MainActivity.this, "--- 已登记 60 秒测试闹钟 ---");
                refreshLog();
                Toast.makeText(MainActivity.this, "60 秒后触发，现在可以熄屏了", Toast.LENGTH_LONG).show();
            }
        }));

        root.addView(button("延时10秒测试(留出熄屏时间)", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Diag.log(MainActivity.this, "--- 延时测试 10s ---");
                Toast.makeText(MainActivity.this, "10 秒后执行，现在按电源键熄屏", Toast.LENGTH_LONG).show();
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                    @Override public void run() {
                        startActivity(new Intent(MainActivity.this, WakeActivity.class)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    }
                }, 10000);
            }
        }));

        root.addView(button("刷新执行日志", new View.OnClickListener() {
            @Override public void onClick(View v) { refreshLog(); }
        }));
        root.addView(button("清空执行日志", new View.OnClickListener() {
            @Override public void onClick(View v) { Diag.clear(MainActivity.this); refreshLog(); }
        }));
        root.addView(logView);

        TextView tip = new TextView(this);
        tip.setTextSize(12);
        tip.setText("装机后必须做的三件事:\n"
                + "1. 点上面 1 和 2 两个按钮, 把悬浮窗和电池优化都放开;\n"
                + "2. 系统设置里把锁屏密码关掉(有密码时无法自动关锁屏);\n"
                + "3. 华为机还要在应用启动管理里把本应用设为手动管理, 三项全开。");
        root.addView(tip);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        return sv;
    }

    private Button button(String text, View.OnClickListener l) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        btn.setLayoutParams(lp);
        btn.setOnClickListener(l);
        return btn;
    }

    private void loadPrefs() {
        SharedPreferences sp = AlarmScheduler.prefs(this);
        inPicker.setHour(sp.getInt("in_h", 8));
        inPicker.setMinute(sp.getInt("in_m", 0));
        outPicker.setHour(sp.getInt("out_h", 18));
        outPicker.setMinute(sp.getInt("out_m", 0));
        cbOut.setChecked(sp.getBoolean("out_enabled", true));
        cbWeekdays.setChecked(sp.getBoolean("weekdays", true));
        cbEnabled.setChecked(sp.getBoolean("enabled", false));
        cbJitter.setChecked(sp.getBoolean("jitter", true));
        jitterEdit.setText(String.valueOf(sp.getInt("jitter_min", 5)));
    }

    private void savePrefs() {
        SharedPreferences.Editor e = AlarmScheduler.prefs(this).edit();
        e.putInt("in_h", inPicker.getHour());
        e.putInt("in_m", inPicker.getMinute());
        e.putInt("out_h", outPicker.getHour());
        e.putInt("out_m", outPicker.getMinute());
        e.putBoolean("out_enabled", cbOut.isChecked());
        e.putBoolean("weekdays", cbWeekdays.isChecked());
        e.putBoolean("enabled", cbEnabled.isChecked());
        e.putBoolean("jitter", cbJitter.isChecked());
        int jm;
        try {
            jm = Integer.parseInt(jitterEdit.getText().toString().trim());
        } catch (Exception ex) {
            jm = 5;
        }
        e.putInt("jitter_min", Math.max(0, Math.min(60, jm)));
        e.apply();

        AlarmScheduler.apply(this);
        refreshStatus();
        Toast.makeText(this, "已保存并排程", Toast.LENGTH_SHORT).show();
    }

    private void refreshStatus() {
        SharedPreferences sp = AlarmScheduler.prefs(this);
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);

        StringBuilder sb = new StringBuilder();
        try {
            sb.append("版本 ").append(getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName).append('\n');
        } catch (Exception ignored) {
        }
        if (!sp.getBoolean("enabled", false)) {
            sb.append("当前状态: 未启用\n");
        } else {
            long in = sp.getLong("plan_in", 0L);
            sb.append("上班(含随机): ")
                    .append(in > 0 ? f.format(new Date(in)) : "未排程").append('\n');
            if (sp.getBoolean("out_enabled", true)) {
                long out = sp.getLong("plan_out", 0L);
                sb.append("下班(含随机): ")
                        .append(out > 0 ? f.format(new Date(out)) : "未排程").append('\n');
            }
        }
        android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
        android.app.AlarmManager.AlarmClockInfo info = am == null ? null : am.getNextAlarmClock();
        sb.append("系统下一个闹钟: ")
                .append(info == null ? "无(说明没排程成功)" : new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                        .format(new Date(info.getTriggerTime())))
                .append('\n');
        sb.append("悬浮窗: ").append(canDrawOverlays() ? "已授权" : "未授权(建议开)").append('\n');
        sb.append("无障碍: ").append(WakeAccessibilityService.isConnected() ? "已开启" : "未开启(必须开)");
        status.setText(sb.toString());
    }

    private void refreshLog() {
        logView.setText(Diag.dump(this));
    }

    private boolean canDrawOverlays() {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
    }

    private void overlaySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            Toast.makeText(this, "请手动到设置里授予悬浮窗权限", Toast.LENGTH_LONG).show();
        }
    }

    private void batterySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            Toast.makeText(this, "请手动到电池设置里关闭限制", Toast.LENGTH_LONG).show();
        }
    }
}
