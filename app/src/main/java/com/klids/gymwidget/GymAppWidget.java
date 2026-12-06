package com.klids.gymwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.widget.RemoteViews;
import java.util.Calendar;
import java.util.Locale;

public class GymAppWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    public static void updateAllWidgets(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        ComponentName widget = new ComponentName(context, GymAppWidget.class);
        int[] ids = manager.getAppWidgetIds(widget);
        for (int id : ids) {
            updateAppWidget(context, manager, id);
        }
    }

    private static void updateAppWidget(Context context, AppWidgetManager manager, int widgetId) {
        SharedPreferences prefs = context.getSharedPreferences("GymPrefs", Context.MODE_PRIVATE);
        int startMin = prefs.getInt("startMin", 16 * 60 + 30);
        int durationMin = prefs.getInt("durationMin", 150);
        int thirdDayPref = prefs.getInt("thirdDay", 5);
        int thirdCalDay = (thirdDayPref == 6) ? Calendar.SATURDAY : Calendar.FRIDAY;

        Calendar now = Calendar.getInstance();
        long nowMillis = now.getTimeInMillis();
        int todayDow = now.get(Calendar.DAY_OF_WEEK);
        boolean isTrainToday = isTrainingDay(todayDow, thirdCalDay);

        int startH = startMin / 60;
        int startM = startMin % 60;

        String statusText;
        String captionText;
        String splitTitle;
        long targetMillis = nowMillis;

        boolean activeNow = false;
        if (isTrainToday) {
            Calendar startCal = (Calendar) now.clone();
            startCal.set(Calendar.HOUR_OF_DAY, startH);
            startCal.set(Calendar.MINUTE, startM);
            startCal.set(Calendar.SECOND, 0);
            Calendar endCal = (Calendar) startCal.clone();
            endCal.add(Calendar.MINUTE, durationMin);

            if (nowMillis >= startCal.getTimeInMillis() && nowMillis < endCal.getTimeInMillis()) {
                activeNow = true;
                statusText = "● ИДЁТ ТРЕНИРОВКА";
                captionText = "ДО КОНЦА";
                splitTitle = getSplitName(todayDow, thirdCalDay);
                targetMillis = endCal.getTimeInMillis();
            } else {
                statusText = getDayShort(todayDow) + " • ЗАЛ В " + formatMin(startMin);
                captionText = "ДО ЗАЛА";
                splitTitle = getSplitName(todayDow, thirdCalDay);
            }
        } else {
            statusText = getDayShort(todayDow) + " • ОТДЫХ";
            captionText = "ДО ЗАЛА";
            splitTitle = "ВОССТАНОВЛЕНИЕ";
        }

        if (!activeNow) {
            for (int offset = 0; offset <= 7; offset++) {
                Calendar cand = (Calendar) now.clone();
                cand.add(Calendar.DAY_OF_YEAR, offset);
                cand.set(Calendar.HOUR_OF_DAY, startH);
                cand.set(Calendar.MINUTE, startM);
                cand.set(Calendar.SECOND, 0);
                int cDow = cand.get(Calendar.DAY_OF_WEEK);

                if (isTrainingDay(cDow, thirdCalDay) && cand.getTimeInMillis() > nowMillis) {
                    targetMillis = cand.getTimeInMillis();
                    if (offset == 0) {
                        statusText = getDayShort(todayDow) + " • ЗАЛ В " + formatMin(startMin);
                        captionText = "ДО ЗАЛА";
                        splitTitle = getSplitName(cDow, thirdCalDay);
                    } else {
                        statusText = getDayShort(todayDow) + " • ЗАЛ В " + getDayShort(cDow);
                        captionText = "ДО ЗАЛА (" + getDayShort(cDow) + ")";
                        splitTitle = "СЛЕД.: " + getSplitName(cDow, thirdCalDay);
                    }
                    break;
                }
            }
        }

        String windowText = formatMin(startMin) + "–" + formatMin(startMin + durationMin);
        String sleepText = (todayDow == Calendar.SUNDAY)
            ? "☀️ 08:30   🌙 23:00"
            : "☀️ 07:00   🌙 22:30";
        String mealText = getNextMealText(now, isTrainToday, startMin, durationMin);

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_gym);
        views.setTextViewText(R.id.widget_status, statusText);
        views.setTextViewText(R.id.widget_caption, captionText);
        views.setTextViewText(R.id.widget_window, windowText);
        views.setTextViewText(R.id.widget_split, splitTitle);
        views.setTextViewText(R.id.widget_sleep, sleepText);
        views.setTextViewText(R.id.widget_meal, mealText);

        long diff = Math.max(0L, targetMillis - nowMillis);
        long base = SystemClock.elapsedRealtime() + diff;
        views.setChronometer(R.id.widget_chronometer, base, null, true);
        views.setChronometerCountDown(R.id.widget_chronometer, true);

        Intent intent = new Intent(context, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.widget_root, pendingIntent);

        manager.updateAppWidget(widgetId, views);
    }

    private static boolean isTrainingDay(int dow, int thirdCalDay) {
        return dow == Calendar.MONDAY || dow == Calendar.WEDNESDAY || dow == thirdCalDay;
    }

    private static String getSplitName(int dow, int thirdCalDay) {
        if (dow == Calendar.MONDAY) return "ГРУДЬ • ТРИЦЕПС";
        if (dow == Calendar.WEDNESDAY) return "СПИНА • БИЦЕПС";
        if (dow == thirdCalDay) return "НОГИ • ПЛЕЧИ • КОР";
        return "ВОССТАНОВЛЕНИЕ";
    }

    private static String getDayShort(int dow) {
        switch (dow) {
            case Calendar.SUNDAY: return "ВС";
            case Calendar.MONDAY: return "ПН";
            case Calendar.TUESDAY: return "ВТ";
            case Calendar.WEDNESDAY: return "СР";
            case Calendar.THURSDAY: return "ЧТ";
            case Calendar.FRIDAY: return "ПТ";
            case Calendar.SATURDAY: return "СБ";
            default: return "";
        }
    }

    private static String formatMin(int total) {
        int m = ((total % 1440) + 1440) % 1440;
        return String.format(Locale.US, "%02d:%02d", m / 60, m % 60);
    }

    private static String getNextMealText(Calendar now, boolean isTrainDay, int startMin, int durationMin) {
        int nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int[] times;
        String[] names;

        if (isTrainDay) {
            int endMin = startMin + durationMin;
            int dinnerMin = Math.min(endMin + 70, 21 * 60 + 15);
            times = new int[]{450, 705, startMin - 120, startMin - 25, endMin + 10, dinnerMin, 1320};
            names = new String[]{"Завтрак + D3", "Обед", "До зала (углев.)", "Банан + вода", "Протеин + креатин", "Ужин + Омега-3", "ZMA / магний"};
        } else {
            int bf = (now.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) ? 540 : 450;
            times = new int[]{bf, 750, 960, 1170, 1320};
            names = new String[]{"Завтрак + D3", "Обед + креатин", "Перекус", "Ужин + Омега-3", "ZMA / магний"};
        }

        for (int i = 0; i < times.length; i++) {
            if (times[i] >= nowMin - 15) {
                return "🍽 " + formatMin(times[i]) + " • " + names[i];
            }
        }
        return "🍽 Завтра " + formatMin(times[0]) + " • " + names[0];
    }
}
