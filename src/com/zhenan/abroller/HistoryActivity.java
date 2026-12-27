package com.zhenan.abroller;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 历史记录：按天分组列出每一组（第几组、几点、多少次、用时），今天在最上面、组内按先后顺序。
 * 长按某一组可删除误记。
 */
public class HistoryActivity extends Activity {

    private TextView tvSub;
    private LinearLayout list;
    private ScrollView scroll;
    private View confirmOverlay;
    private OnBackInvokedCallback backCb;
    private final SimpleDateFormat fmtHM = new SimpleDateFormat("HH:mm", Locale.US);

    private int dp(float v) { return Sw.dp(this, v); }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setBackgroundDrawableResource(android.R.color.black);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(22), dp(14), dp(22), dp(12));
        root.setBackgroundColor(0xFF000000);

        TextView title = Sw.text(this, "历史记录", 14f, Sw.LABEL, 700);
        root.addView(title, lp(-2, 0, 0));

        tvSub = Sw.digits(this, "", 10f, Sw.LABEL2, 500);
        root.addView(tvSub, lp(-2, 2, 0));

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        slp.topMargin = dp(6);
        root.addView(scroll, slp);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setGravity(Gravity.CENTER_HORIZONTAL);
        scroll.addView(list, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        TextView back = Sw.text(this, "返回", 12.5f, Sw.LABEL, 600);
        back.setPadding(dp(22), dp(6), dp(22), dp(6));
        back.setBackground(Sw.capsule(this, Sw.FILL));
        Sw.tappable(back);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        LinearLayout.LayoutParams blp = lp(-2, -2, 0);
        blp.topMargin = dp(6);
        root.addView(back, blp);

        setContentView(root);
        reload();
    }

    private LinearLayout.LayoutParams lp(int w, int top, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(top);
        p.bottomMargin = dp(bottom);
        return p;
    }

    private void reload() {
        list.removeAllViews();
        List<SessionStore.Rec> all = SessionStore.load(this);
        if (all.isEmpty()) {
            tvSub.setText("共 0 组");
            TextView empty = Sw.text(this, "还没有记录\n\n做完一组后点「结束并保存」\n就会出现在这里", 11.5f, Sw.LABEL2, 400);
            empty.setLineSpacing(dp(2), 1f);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            p.topMargin = dp(22);
            list.addView(empty, p);
            return;
        }

        // 按天分组（升序），总次数
        int totalReps = 0;
        Map<String, List<SessionStore.Rec>> byDay = new LinkedHashMap<>();
        for (SessionStore.Rec r : all) {
            totalReps += r.reps;
            byDay.computeIfAbsent(dayKey(r.start), k -> new ArrayList<SessionStore.Rec>()).add(r);
        }
        tvSub.setText("共 " + all.size() + " 组 · " + totalReps + " 次");

        // 天：新的在上；天内：早的在上（第 1 组在最前）
        List<String> keys = new ArrayList<>(byDay.keySet());
        for (int ki = keys.size() - 1; ki >= 0; ki--) {
            List<SessionStore.Rec> day = byDay.get(keys.get(ki));
            int dayReps = 0;
            for (SessionStore.Rec r : day) dayReps += r.reps;

            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(dp(6), 0, dp(6), 0);
            TextView hl = Sw.text(this, dayLabel(day.get(0).start), 11.5f, Sw.LABEL, 600);
            hl.setGravity(Gravity.START);
            head.addView(hl, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView hr = Sw.digits(this, day.size() + " 组 · " + dayReps + " 次", 10f, Sw.LABEL2, 500);
            hr.setGravity(Gravity.END);
            head.addView(hr, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            hlp.topMargin = dp(ki == keys.size() - 1 ? 0 : 8);
            hlp.bottomMargin = dp(4);
            list.addView(head, hlp);

            for (int i = 0; i < day.size(); i++) {
                list.addView(buildRow(day.get(i), i + 1));
            }
        }

        TextView hint = Sw.text(this, "长按某一组可删除", 9f, Sw.LABEL3, 400);
        LinearLayout.LayoutParams hintLp = lp(-2, 8, 0);
        list.addView(hint, hintLp);

        scroll.post(new Runnable() {
            @Override public void run() { scroll.scrollTo(0, 0); }
        });
    }

    private View buildRow(final SessionStore.Rec r, int index) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Sw.fill(this, Sw.CARD, 12));
        row.setPadding(dp(11), dp(6), dp(11), dp(6));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_VERTICAL);

        TextView t1 = Sw.text(this, "第 " + index + " 组", 12.5f, Sw.LABEL, 600);
        t1.setGravity(Gravity.START);
        left.addView(t1, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        String detail = fmtHM.format(new Date(r.start)) + " · 用时 " + fmtDur(r.durSec);
        TextView t2 = Sw.digits(this, detail, 9.5f, Sw.LABEL3, 400);
        t2.setGravity(Gravity.START);
        LinearLayout.LayoutParams t2lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        t2lp.topMargin = dp(2);
        left.addView(t2, t2lp);

        row.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tr = Sw.digits(this, r.reps + " 次", 15f, Sw.GREEN, 700);
        tr.setGravity(Gravity.END);
        row.addView(tr, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        Sw.tappable(row);
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                confirmDelete(r);
                return true;
            }
        });

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(4);
        row.setLayoutParams(rlp);
        return row;
    }

    /** 删除确认：自绘遮罩卡片（系统 AlertDialog 在手表上按钮会挤在左下角、没有按钮底色）。 */
    private void confirmDelete(final SessionStore.Rec r) {
        dismissConfirm();

        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(0xCC000000);
        box.setClickable(true);
        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dismissConfirm(); }
        });

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(12));
        GradientDrawable cardBg = Sw.fill(this, Sw.CARD, 20);
        cardBg.setStroke(Math.max(1, dp(0.5f)), 0x33FFFFFF);
        card.setBackground(cardBg);
        card.setClickable(true);

        TextView title = Sw.text(this, "删除这组记录？", 12.5f, Sw.LABEL, 600);
        card.addView(title);

        TextView detail = Sw.digits(this, fmtHM.format(new Date(r.start)) + " · " + r.reps + " 次 · " + fmtDur(r.durSec),
                9.5f, Sw.LABEL2, 400);
        card.addView(detail, lp(-2, 4, 0));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(12);
        card.addView(row, rowLp);

        TextView cancel = Sw.text(this, "取消", 11.5f, Sw.LABEL, 600);
        cancel.setPadding(dp(8), 0, dp(8), 0);
        cancel.setBackground(Sw.capsule(this, Sw.CARD2));
        Sw.tappable(cancel);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dismissConfirm(); }
        });
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        row.addView(cancel, cancelLp);

        TextView del = Sw.text(this, "删除", 11.5f, Sw.LABEL, 600);
        del.setPadding(dp(8), 0, dp(8), 0);
        del.setBackground(Sw.capsule(this, 0xFFE5484D));
        Sw.tappable(del);
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dismissConfirm();
                SessionStore.remove(HistoryActivity.this, r);
                reload();
            }
        });
        LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        delLp.leftMargin = dp(8);
        row.addView(del, delLp);

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        cardLp.leftMargin = dp(18);
        cardLp.rightMargin = dp(18);
        box.addView(card, cardLp);

        ViewGroup content = (ViewGroup) findViewById(android.R.id.content);
        content.addView(box, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        confirmOverlay = box;
        if (Build.VERSION.SDK_INT >= 33) {
            backCb = new OnBackInvokedCallback() {
                @Override public void onBackInvoked() { dismissConfirm(); }
            };
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCb);
        }
    }

    private void dismissConfirm() {
        if (backCb != null && Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCb);
            backCb = null;
        }
        if (confirmOverlay == null) return;
        ViewGroup p = (ViewGroup) confirmOverlay.getParent();
        if (p != null) p.removeView(confirmOverlay);
        confirmOverlay = null;
    }

    @Override
    public void onBackPressed() {
        if (confirmOverlay != null) { dismissConfirm(); return; }
        super.onBackPressed();
    }

    private static String dayKey(long ts) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ts);
        return String.format(Locale.US, "%04d-%03d", c.get(Calendar.YEAR), c.get(Calendar.DAY_OF_YEAR));
    }

    private String dayLabel(long ts) {
        Calendar now = Calendar.getInstance();
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ts);
        String week = "周" + "日一二三四五六".charAt(c.get(Calendar.DAY_OF_WEEK) - 1);
        long d0 = midnight(now), d1 = midnight(c);
        long days = Math.round((d0 - d1) / 86400000.0);
        if (days == 0) return "今天 · " + week;
        if (days == 1) return "昨天 · " + week;
        if (c.get(Calendar.YEAR) == now.get(Calendar.YEAR)) {
            return (c.get(Calendar.MONTH) + 1) + "月" + c.get(Calendar.DAY_OF_MONTH) + "日 " + week;
        }
        return c.get(Calendar.YEAR) + "年" + (c.get(Calendar.MONTH) + 1) + "月" + c.get(Calendar.DAY_OF_MONTH) + "日 " + week;
    }

    private static long midnight(Calendar src) {
        Calendar c = (Calendar) src.clone();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    static String fmtDur(int sec) {
        if (sec < 0) sec = 0;
        int h = sec / 3600, m = (sec % 3600) / 60, s = sec % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%02d:%02d", m, s);
    }
}
