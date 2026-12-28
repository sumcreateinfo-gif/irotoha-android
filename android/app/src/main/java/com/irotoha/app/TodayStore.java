package com.irotoha.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.time.LocalDate;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** ウィジェットと電波なしの札に出す、この先の日々の文。端末の中だけに置き、どこにも送らない */
final class TodayStore {

    private static final String[] KEYS = { "name", "color", "hex", "word", "line" };
    private static final String WEEK = "月火水木金土日";

    private TodayStore() {}

    private static SharedPreferences box(Context context) {
        return context.getSharedPreferences("irotoha.today", Context.MODE_PRIVATE);
    }

    /** days は [{ d: "2026-12-25", name, color, hex, word, line }] を31日ぶんまで。空なら消す */
    static void save(Context context, JSONArray days) throws JSONException {
        JSONArray out = new JSONArray();
        for (int i = 0; i < Math.min(days.length(), 31); i++) {
            JSONObject row = days.optJSONObject(i);
            if (row == null || !row.optString("d").matches("\\d{4}-\\d{2}-\\d{2}") || !row.optString("hex").matches("#[0-9A-Fa-f]{6}")) continue;
            JSONObject day = new JSONObject().put("d", row.optString("d"));
            for (String key : KEYS) {
                String text = row.optString(key);
                day.put(key, text.substring(0, Math.min(text.length(), 120)));
            }
            out.put(day);
        }
        SharedPreferences.Editor edit = box(context).edit();
        if (out.length() == 0) edit.remove("days");
        else edit.putString("days", out.toString());
        edit.apply();
    }

    /** 今日の分。無ければ null（前の日の分を今日として出さない） */
    static JSONObject today(Context context) {
        LocalDate now = LocalDate.now();
        try {
            JSONArray days = new JSONArray(box(context).getString("days", "[]"));
            for (int i = 0; i < days.length(); i++) {
                JSONObject day = days.getJSONObject(i);
                if (day.getString("d").equals(now.toString())) return day.put("date", dateText(now));
            }
        } catch (JSONException e) {
            return null;
        }
        return null;
    }

    private static String dateText(LocalDate day) {
        return day.getMonthValue() + "月" + day.getDayOfMonth() + "日（" + WEEK.charAt(day.getDayOfWeek().getValue() - 1) + "）";
    }
}
