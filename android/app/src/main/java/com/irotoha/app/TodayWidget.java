package com.irotoha.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import java.time.LocalDate;
import java.time.ZoneId;
import org.json.JSONObject;

/** ホーム画面のウィジェット「今日の色」。通信はしない。押すと「今日の運勢」がひらく */
public class TodayWidget extends AppWidgetProvider {

    private static final int WIDE_DP = 230;

    static void refresh(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, TodayWidget.class));
        if (ids.length > 0) draw(context, manager, ids);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        draw(context, manager, ids);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        draw(context, manager, new int[] { id });
    }

    private static void draw(Context context, AppWidgetManager manager, int[] ids) {
        JSONObject today = TodayStore.today(context);
        for (int id : ids) {
            boolean wide = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) >= WIDE_DP;
            manager.updateAppWidget(id, views(context, today, wide));
        }
        nextDay(context);
    }

    private static RemoteViews views(Context context, JSONObject today, boolean wide) {
        RemoteViews views = new RemoteViews(context.getPackageName(), wide ? R.layout.widget_wide : R.layout.widget_small);
        views.setViewVisibility(R.id.w_body, today == null ? View.GONE : View.VISIBLE);
        views.setViewVisibility(R.id.w_empty, today == null ? View.VISIBLE : View.GONE);
        if (today != null) {
            String word = today.optString("word");
            views.setTextViewText(R.id.w_date, today.optString("date"));
            views.setTextViewText(R.id.w_color, today.optString("color"));
            views.setTextViewText(R.id.w_name, today.optString("name"));
            views.setTextViewText(R.id.w_line, wide || word.isEmpty() ? today.optString("line") : "今日のことば「" + word + "」");
            views.setImageViewBitmap(R.id.w_dot, dot(context, today.optString("hex")));
        }
        Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse("irotoha://today"), context, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        views.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(context, 1, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return views;
    }

    /** ラッキーカラーの丸（金の細い輪つき） */
    private static Bitmap dot(Context context, String hex) {
        int size = Math.round(56 * context.getResources().getDisplayMetrics().density);
        float line = size / 28f, half = size / 2f;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.parseColor(hex));
        canvas.drawCircle(half, half, half - line, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(line);
        paint.setColor(0xB3FFFFFF);
        canvas.drawCircle(half, half, half - line * 2, paint);
        paint.setColor(0xFFB9974A);
        canvas.drawCircle(half, half, half - line, paint);
        return bitmap;
    }

    /** 日付が変わったら書き直す（ちょうどの時刻でなくてよい） */
    private static void nextDay(Context context) {
        AlarmManager alarm = context.getSystemService(AlarmManager.class);
        if (alarm == null) return;
        Intent update = new Intent(context, TodayWidget.class).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        update.putExtra(
            AppWidgetManager.EXTRA_APPWIDGET_IDS,
            AppWidgetManager.getInstance(context).getAppWidgetIds(new ComponentName(context, TodayWidget.class))
        );
        long at = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 2000;
        alarm.set(AlarmManager.RTC, at, PendingIntent.getBroadcast(context, 2, update, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    }
}
