package com.zhenan.abroller;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * 健腹轮每组的记录：每次「结束并保存」追加一条 {t: 开始时间ms, r: 次数, d: 用时秒}。
 * 存在 SharedPreferences 的 JSON 数组里，按开始时间升序，最多保留 500 条。
 * 旧版本只存了一句「MM-dd HH:mm · N 次 · mm:ss」（last_session），首次读取时搬进历史。
 */
final class SessionStore {

    static final String PREFS = "ab_roller";
    private static final String KEY_HIST = "history_v1";
    private static final String KEY_MIGRATED = "history_migrated";
    private static final String KEY_OLD_LAST = "last_session";
    private static final int MAX = 500;

    static final class Rec {
        final long start;
        final int reps;
        final int durSec;

        Rec(long start, int reps, int durSec) {
            this.start = start;
            this.reps = reps;
            this.durSec = durSec;
        }
    }

    private SessionStore() { }

    static synchronized List<Rec> load(Context c) {
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<Rec> out = new ArrayList<>();
        String raw = sp.getString(KEY_HIST, "");
        if (raw != null && !raw.isEmpty()) {
            try {
                JSONArray a = new JSONArray(raw);
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.optJSONObject(i);
                    if (o == null) continue;
                    long st = o.optLong("t", 0);
                    int reps = o.optInt("r", 0);
                    int dur = o.optInt("d", 0);
                    if (st > 0 && reps > 0) out.add(new Rec(st, reps, dur));
                }
            } catch (Exception ignored) { }
        }
        if (!sp.getBoolean(KEY_MIGRATED, false)) {
            boolean changed = false;
            if (out.isEmpty()) {
                Rec legacy = parseLegacy(sp.getString(KEY_OLD_LAST, ""));
                if (legacy != null) { out.add(legacy); changed = true; }
            }
            SharedPreferences.Editor e = sp.edit().putBoolean(KEY_MIGRATED, true);
            if (changed) e.putString(KEY_HIST, toJson(out));
            e.apply();
        }
        sortAsc(out);
        return out;
    }

    static synchronized void add(Context c, long start, int reps, int durSec) {
        if (reps <= 0) return;
        List<Rec> all = load(c);
        all.add(new Rec(start, reps, Math.max(0, durSec)));
        sortAsc(all);
        while (all.size() > MAX) all.remove(0);
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        sp.edit().putString(KEY_HIST, toJson(all)).commit();
    }

    static synchronized boolean remove(Context c, Rec r) {
        List<Rec> all = load(c);
        boolean ok = false;
        for (int i = all.size() - 1; i >= 0; i--) {
            Rec x = all.get(i);
            if (x.start == r.start && x.reps == r.reps && x.durSec == r.durSec) {
                all.remove(i);
                ok = true;
                break;
            }
        }
        if (ok) {
            SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            sp.edit().putString(KEY_HIST, toJson(all)).commit();
        }
        return ok;
    }

    /** 返回 {今天组数, 今天总次数}。 */
    static synchronized int[] todayStats(Context c) {
        List<Rec> all = load(c);
        Calendar now = Calendar.getInstance();
        int sets = 0, reps = 0;
        for (Rec r : all) {
            if (sameDay(r.start, now)) { sets++; reps += r.reps; }
        }
        return new int[]{sets, reps};
    }

    static boolean sameDay(long ts, Calendar ref) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(ts);
        return cal.get(Calendar.YEAR) == ref.get(Calendar.YEAR)
                && cal.get(Calendar.DAY_OF_YEAR) == ref.get(Calendar.DAY_OF_YEAR);
    }

    private static void sortAsc(List<Rec> l) {
        java.util.Collections.sort(l, (a, b) -> Long.compare(a.start, b.start));
    }

    private static String toJson(List<Rec> all) {
        JSONArray a = new JSONArray();
        try {
            for (Rec r : all) {
                JSONObject o = new JSONObject();
                o.put("t", r.start);
                o.put("r", r.reps);
                o.put("d", r.durSec);
                a.put(o);
            }
        } catch (Exception ignored) { }
        return a.toString();
    }

    /** 旧版 last_session："12-27 17:20 · 30 次 · 01:12"（月份比现在大按去年算）。 */
    private static Rec parseLegacy(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        try {
            String[] parts = s.split("·");
            if (parts.length < 3) return null;
            String[] left = parts[0].trim().split("\\s+");
            String[] md = left[0].split("-");
            String[] hm = left[1].split(":");
            int reps = Integer.parseInt(parts[1].replace("次", "").trim());
            int dur = parseDur(parts[2].trim());
            int mon = Integer.parseInt(md[0]), day = Integer.parseInt(md[1]);
            Calendar now = Calendar.getInstance();
            int year = now.get(Calendar.YEAR);
            if (mon > now.get(Calendar.MONTH) + 1) year -= 1;
            Calendar cal = Calendar.getInstance();
            cal.clear();
            cal.set(year, mon - 1, day, Integer.parseInt(hm[0]), Integer.parseInt(hm[1]));
            if (reps <= 0) return null;
            return new Rec(cal.getTimeInMillis(), reps, dur);
        } catch (Exception e) {
            return null;
        }
    }

    private static int parseDur(String t) {
        try {
            String[] p = t.split(":");
            if (p.length == 2) return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
            if (p.length == 3) return Integer.parseInt(p[0]) * 3600 + Integer.parseInt(p[1]) * 60 + Integer.parseInt(p[2]);
        } catch (Exception ignored) { }
        return 0;
    }
}
