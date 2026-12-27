package com.zhenan.abroller;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 健腹轮计数器 · watchOS SwiftUI 风格。
 * 结构：状态胶囊 → 大号圆润数字（.system(size: 62, weight: .bold, design: .rounded)）
 *       → 用时/频率脚注 → 调试脚注 → 上次记录 → borderedProminent 主按钮（胶囊）→ 三枚 bordered 小胶囊。
 */
public class MainActivity extends Activity implements RepDetector.Listener {

    private static final String PREFS = "ab_roller";
    private static final String KEY_LEVEL = "level";
    private static final String KEY_LAST = "last_session";
    private static final String KEY_DEBUG = "debug";
    private static final String[] LEVEL_NAMES = {"低", "中", "高"};

    private SensorManager sm;
    private Sensor accel, gyro;
    private RepDetector detector;
    private Vibrator vibrator;

    private LinearLayout pill;
    private View dot;
    private TextView tvPill, tvCount, tvStats, tvDebug, tvLast, btnMain, btnReset, btnLevel, btnPlus;
    private LinearLayout root;

    private boolean running = false;
    private long startTs = 0;
    private int level = 1;
    private boolean debug = true;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat fmtTime = new SimpleDateFormat("mm:ss", Locale.US);
    private final SimpleDateFormat fmtDate = new SimpleDateFormat("MM-dd HH:mm", Locale.US);

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (running) {
                updateStats();
                handler.postDelayed(this, 250);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setBackgroundDrawableResource(android.R.color.black);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        detector = new RepDetector(this);

        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        level = sp.getInt(KEY_LEVEL, 1);
        debug = sp.getBoolean(KEY_DEBUG, true);
        detector.setLevel(level);

        buildUi();
        updateIdleUi();
    }

    private int dp(float v) { return Sw.dp(this, v); }

    /** 小胶囊按钮（.buttonStyle(.bordered) + .buttonBorderShape(.capsule) + .controlSize(.small)） */
    private TextView chip(String label) {
        TextView t = Sw.text(this, label, 10.5f, Sw.LABEL2, 500);
        t.setPadding(dp(9), dp(4), dp(9), dp(4));
        t.setBackground(Sw.capsule(this, Sw.FILL));
        Sw.tappable(t);
        return t;
    }

    private void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(12), dp(4), dp(12), dp(4));

        // 状态胶囊
        pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(7), dp(3), dp(10), dp(3));
        pill.setBackground(Sw.capsule(this, Sw.CARD2));
        dot = Sw.dot(this, 5.5f, Sw.GRAY);
        pill.addView(dot, new LinearLayout.LayoutParams(dp(5.5f), dp(5.5f)));
        tvPill = Sw.text(this, "待机", 10.5f, Sw.LABEL2, 600);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, -2);
        plp.leftMargin = dp(4);
        pill.addView(tvPill, plp);
        root.addView(pill, lpWrap(0));

        // 大号次数（SF Rounded bold + monospacedDigit）
        tvCount = Sw.digits(this, "0", 52, Sw.LABEL, 700);
        tvCount.setLetterSpacing(-0.02f);
        root.addView(tvCount, lpWrap(0));

        // 用时 · 频率（.footnote .secondary）
        tvStats = Sw.digits(this, "用时 00:00 · 0 次/分", 12.5f, Sw.LABEL2, 400);
        root.addView(tvStats, lpWrap(2));

        // 调试信息（.caption2 .tertiary）
        tvDebug = Sw.digits(this, "", 9, Sw.LABEL3, 400);
        root.addView(tvDebug, lpWrap(1));

        // 今日组数 / 上次记录：胶囊按钮，点进去看全部历史
        tvLast = Sw.text(this, "历史记录 ›", 10.5f, Sw.LABEL2, 500);
        tvLast.setSingleLine(true);
        tvLast.setPadding(dp(11), dp(5), dp(11), dp(5));
        tvLast.setBackground(Sw.capsule(this, Sw.FILL));
        Sw.tappable(tvLast);
        tvLast.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openHistory(); }
        });
        root.addView(tvLast, lpWrap(3));

        // 主按钮：borderedProminent + Capsule
        btnMain = Sw.text(this, "开始计数", 16.5f, Sw.LABEL, 600);
        btnMain.setBackground(Sw.capsule(this, Sw.GREEN));
        Sw.tappable(btnMain);
        btnMain.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (running) stopSession(true); else startSession(); }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(144), dp(40));
        blp.topMargin = dp(5);
        root.addView(btnMain, blp);

        // 底部小胶囊行
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);

        btnReset = chip("清零");
        btnReset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!running) { detector.start(); detector.stop(); tvCount.setText("0"); updateStats(); }
            }
        });
        row.addView(btnReset);

        btnLevel = chip("灵敏度 " + LEVEL_NAMES[level]);
        btnLevel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                level = (level + 1) % 3;
                detector.setLevel(level);
                btnLevel.setText("灵敏度 " + LEVEL_NAMES[level]);
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt(KEY_LEVEL, level).apply();
            }
        });
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-2, -2);
        llp.leftMargin = dp(4);
        row.addView(btnLevel, llp);

        btnPlus = chip("+1");
        btnPlus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (running) {
                    detector.addManual();
                }
            }
        });
        LinearLayout.LayoutParams rplp = new LinearLayout.LayoutParams(-2, -2);
        rplp.leftMargin = dp(4);
        row.addView(btnPlus, rplp);

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(4);
        root.addView(row, rlp);

        setContentView(root);
    }

    private LinearLayout.LayoutParams lpWrap(int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(topDp);
        return p;
    }

    private void startSession() {
        if (running) return;
        running = true;
        startTs = System.currentTimeMillis();
        detector.start();
        if (accel != null) sm.registerListener(detector, accel, SensorManager.SENSOR_DELAY_GAME);
        if (gyro != null) sm.registerListener(detector, gyro, SensorManager.SENSOR_DELAY_GAME);
        pill.setBackground(Sw.capsule(this, 0x2630D158));
        Sw.recolorDot(dot, Sw.GREEN);
        int todaySets = SessionStore.todayStats(this)[0];
        tvPill.setText("计数中 · 今日第 " + (todaySets + 1) + " 组");
        tvPill.setTextColor(Sw.GREEN);
        tvCount.setText("0");
        tvCount.setTextColor(Sw.LABEL);
        btnMain.setText("结束并保存");
        btnMain.setTextColor(Sw.LABEL);
        btnMain.setBackground(Sw.capsule(this, Sw.RED));
        tvLast.setVisibility(View.GONE);
        tvDebug.setVisibility(debug ? View.VISIBLE : View.GONE);
        btnReset.setAlpha(0.35f);
        btnPlus.setAlpha(1f);
        updateStats();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    private void stopSession(boolean save) {
        if (!running) return;
        running = false;
        handler.removeCallbacks(ticker);
        sm.unregisterListener(detector);
        detector.stop();
        int reps = detector.getCount();
        long secs = Math.max(0, (System.currentTimeMillis() - startTs) / 1000);
        if (save && reps > 0) {
            // 模糊分钟/秒显示仍按旧格式留着（兼容旧版本页面/脚本），完整记录进历史
            String last = fmtDate.format(new Date(startTs)) + " · " + reps + " 次 · " + HistoryActivity.fmtDur((int) secs);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_LAST, last).apply();
            SessionStore.add(this, startTs, reps, (int) secs);
        }
        updateIdleUi();
    }

    private void updateIdleUi() {
        pill.setBackground(Sw.capsule(this, Sw.CARD2));
        Sw.recolorDot(dot, Sw.GRAY);
        dot.setAlpha(1f);
        tvPill.setText("待机");
        tvPill.setTextColor(Sw.LABEL2);
        tvCount.setTextColor(Sw.LABEL);
        btnMain.setText("开始计数");
        btnMain.setTextColor(Sw.LABEL);
        btnMain.setBackground(Sw.capsule(this, Sw.GREEN));
        tvDebug.setVisibility(View.GONE);
        tvLast.setVisibility(View.VISIBLE);
        btnReset.setAlpha(1f);
        btnPlus.setAlpha(0.35f);
        refreshLast();
        updateStats();
    }

    /** 待机时胶囊：今天做过就显示「今天 N 组 · 共 M 次」，否则显示上次一组。 */
    private void refreshLast() {
        java.util.List<SessionStore.Rec> all = SessionStore.load(this);
        if (all.isEmpty()) {
            tvLast.setText("历史记录 · 暂无记录 ›");
            return;
        }
        int[] today = SessionStore.todayStats(this);
        if (today[0] > 0) {
            tvLast.setText("今天 " + today[0] + " 组 · " + today[1] + " 次 ›");
        } else {
            SessionStore.Rec r = all.get(all.size() - 1);
            tvLast.setText("上次 " + fmtDate.format(new Date(r.start)) + " · " + r.reps + " 次 · " + HistoryActivity.fmtDur(r.durSec) + " ›");
        }
    }

    private void openHistory() {
        try {
            startActivity(new Intent(this, HistoryActivity.class));
        } catch (Exception ignored) { }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!running) refreshLast();
    }

    private void updateStats() {
        long secs = running ? Math.max(0, (System.currentTimeMillis() - startTs) / 1000) : 0;
        int reps = detector.getCount();
        int perMin = secs > 0 ? Math.round(reps * 60f / secs) : 0;
        tvStats.setText("用时 " + fmtTime.format(new Date(secs * 1000)) + " · " + perMin + " 次/分");
        if (running && debug) {
            tvDebug.setText(String.format(Locale.US, "s %+.2f  T %.2f  轴 %.2f,%.2f", detector.getLastSignal(), detector.getThreshold(), detector.getAxisX(), detector.getAxisY()));
        }
        if (running) {
            float a = 0.35f + 0.65f * Math.abs(((System.currentTimeMillis() / 450) % 2) - 1f);
            dot.setAlpha(a);
        }
    }

    @Override
    public void onRep(int count) {
        tvCount.setText(String.valueOf(count));
        if (vibrator != null && vibrator.hasVibrator()) {
            try {
                if (Build.VERSION.SDK_INT >= 26) {
                    vibrator.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    vibrator.vibrate(45);
                }
            } catch (Exception ignored) { }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (running) stopSession(true);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(ticker);
        if (sm != null) sm.unregisterListener(detector);
    }
}
