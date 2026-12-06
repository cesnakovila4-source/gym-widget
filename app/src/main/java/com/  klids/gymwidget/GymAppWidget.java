package com.klids.gymwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.widget.RemoteViews;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

public class GymAppWidget extends AppWidgetProvider {

    public static final String ACTION_TOGGLE_TAB = "com.klids.gymwidget.ACTION_TOGGLE_TAB";
    public static final String ACTION_CLICK_ROW = "com.klids.gymwidget.ACTION_CLICK_ROW";

    private static final int[] ROW_IDS = {
        R.id.widget_row_0, R.id.widget_row_1, R.id.widget_row_2, R.id.widget_row_3, R.id.widget_row_4
    };
    private static final int[] ROW_LEFT_IDS = {
        R.id.widget_row_0_left, R.id.widget_row_1_left, R.id.widget_row_2_left, R.id.widget_row_3_left, R.id.widget_row_4_left
    };
    private static final int[] ROW_RIGHT_IDS = {
        R.id.widget_row_0_right, R.id.widget_row_1_right, R.id.widget_row_2_right, R.id.widget_row_3_right, R.id.widget_row_4_right
    };

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent == null || intent.getAction() == null) return;
        String action = intent.getAction();
        SharedPreferences prefs = context.getSharedPreferences("GymPrefs", Context.MODE_PRIVATE);

        if (ACTION_TOGGLE_TAB.equals(action)) {
            prefs.edit().putBoolean("showMealsTab", !prefs.getBoolean("showMealsTab", false)).apply();
            updateAllWidgets(context);
        } else if (ACTION_CLICK_ROW.equals(action)) {
            int rowIdx = intent.getIntExtra("row_index", -1);
            if (rowIdx >= 0 && rowIdx < 5) {
                handleRowClick(prefs, rowIdx);
                updateAllWidgets(context);
            }
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) updateAppWidget(context, manager, id);
    }

    public static void updateAllWidgets(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, GymAppWidget.class));
        for (int id : ids) updateAppWidget(context, manager, id);
    }

    private static String getTodayKey() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    private static void handleRowClick(SharedPreferences prefs, int rowIdx) {
        boolean showMeals = prefs.getBoolean("showMealsTab", false);
        String todayKey = getTodayKey();
        int thirdCalDay = (prefs.getInt("thirdDay", 5) == 6) ? Calendar.SATURDAY : Calendar.FRIDAY;
        Calendar now = Calendar.getInstance();
        int todayDow = now.get(Calendar.DAY_OF_WEEK);
        boolean isTrainToday = isTrainingDay(todayDow, thirdCalDay);

        if (!showMeals) {
            int targetDow = isTrainToday ? todayDow : getNextTrainingDow(now, thirdCalDay);
            String[][] exList = getExercisesForDow(targetDow, thirdCalDay);
            if (rowIdx < exList.length) {
                int maxSets = Integer.parseInt(exList[rowIdx][2]);
                String key = "set_" + todayKey + "_" + exList[rowIdx][0];
                int cur = prefs.getInt(key, 0);
                prefs.edit().putInt(key, cur >= maxSets ? 0 : cur + 1).apply();
            }
        } else {
            List<MealSlot> meals = buildVisibleMeals(now, isTrainToday, prefs.getInt("startMin", 990), prefs.getInt("durationMin", 150));
            if (rowIdx < meals.size()) {
                String key = "pill_" + todayKey + "_" + meals.get(rowIdx).slot;
                prefs.edit().putBoolean(key, !prefs.getBoolean(key, false)).apply();
            }
        }
    }

    private static void updateAppWidget(Context context, AppWidgetManager manager, int widgetId) {
        SharedPreferences prefs = context.getSharedPreferences("GymPrefs", Context.MODE_PRIVATE);
        int startMin = prefs.getInt("startMin", 990);
        int durationMin = prefs.getInt("durationMin", 150);
        int thirdCalDay = (prefs.getInt("thirdDay", 5) == 6) ? Calendar.SATURDAY : Calendar.FRIDAY;
        boolean showMeals = prefs.getBoolean("showMealsTab", false);

        String theme = prefs.getString("theme", "ivory");
        int accentColor = safeColor(prefs.getString("accent", "#B07B46"), Color.parseColor("#B07B46"));
        int activeColor = Color.parseColor("#4D8252");
        int textMain = "nightCream".equals(theme) ? Color.parseColor("#FAF3E8") : Color.parseColor("#1F1A15");
        int textSub = "nightCream".equals(theme) ? Color.parseColor("#C2B4A3") : Color.parseColor("#695D50");

        Calendar now = Calendar.getInstance();
        long nowMs = now.getTimeInMillis();
        int todayDow = now.get(Calendar.DAY_OF_WEEK);
        boolean isTrainToday = isTrainingDay(todayDow, thirdCalDay);
        int startH = startMin / 60;
        int startM = startMin % 60;

        String statusText = getDayShort(todayDow) + " • ОТДЫХ";
        String captionText = "ДО ЗАЛА";
        String splitTitle = "ВОССТАНОВЛЕНИЕ";
        long targetMs = nowMs;
        boolean activeNow = false;

        if (isTrainToday) {
            Calendar sCal = (Calendar) now.clone();
            sCal.set(Calendar.HOUR_OF_DAY, startH);
            sCal.set(Calendar.MINUTE, startM);
            sCal.set(Calendar.SECOND, 0);
            Calendar eCal = (Calendar) sCal.clone();
            eCal.add(Calendar.MINUTE, durationMin);

            if (nowMs >= sCal.getTimeInMillis() && nowMs < eCal.getTimeInMillis()) {
                activeNow = true;
                statusText = "● ИДЁТ ТРЕНИРОВКА";
                captionText = "ДО КОНЦА";
                splitTitle = getSplitName(todayDow, thirdCalDay);
                targetMs = eCal.getTimeInMillis();
            }
        }

        int nextTrainDow = todayDow;
        if (!activeNow) {
            for (int offset = 0; offset <= 7; offset++) {
                Calendar cand = (Calendar) now.clone();
                cand.add(Calendar.DAY_OF_YEAR, offset);
                cand.set(Calendar.HOUR_OF_DAY, startH);
                cand.set(Calendar.MINUTE, startM);
                cand.set(Calendar.SECOND, 0);
                int cDow = cand.get(Calendar.DAY_OF_WEEK);
                if (isTrainingDay(cDow, thirdCalDay) && cand.getTimeInMillis() > nowMs) {
                    targetMs = cand.getTimeInMillis();
                    nextTrainDow = cDow;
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

        List<MealSlot> allMeals = buildAllMeals(now, isTrainToday, startMin, durationMin);
        int nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        MealSlot nextMeal = allMeals.get(0);
        boolean tomorrowMeal = true;
        for (MealSlot ms : allMeals) {
            if (ms.min >= nowMin - 15) {
                nextMeal = ms;
                tomorrowMeal = false;
                break;
            }
        }

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_gym);
        Bitmap bgBmp = renderBg(context, prefs, theme);
        if (bgBmp != null) views.setImageViewBitmap(R.id.widget_bg_image, bgBmp);

        int headAccent = activeNow ? activeColor : accentColor;
        views.setTextColor(R.id.widget_status, headAccent);
        views.setTextColor(R.id.widget_split, textMain);
        views.setTextColor(R.id.widget_caption, textSub);
        views.setTextColor(R.id.widget_chronometer, textMain);
        views.setTextColor(R.id.widget_window, textMain);
        views.setTextColor(R.id.widget_sleep, textSub);
        views.setTextColor(R.id.widget_meal, accentColor);
        views.setTextColor(R.id.widget_list_title, headAccent);
        views.setTextColor(R.id.widget_btn_tab, textMain);

        views.setTextViewText(R.id.widget_status, statusText);
        views.setTextViewText(R.id.widget_caption, captionText);
        views.setTextViewText(R.id.widget_window, formatMin(startMin) + "–" + formatMin(startMin + durationMin));
        views.setTextViewText(R.id.widget_split, splitTitle);
        views.setTextViewText(R.id.widget_sleep, todayDow == Calendar.SUNDAY ? "☀️ 08:30  🌙 23:00" : "☀️ 07:00  🌙 22:30");
        views.setTextViewText(R.id.widget_meal, "🍽 " + (tomorrowMeal ? "Завтра " : "") + formatMin(nextMeal.min) + " • " + nextMeal.shortTitle);

        long base = SystemClock.elapsedRealtime() + Math.max(0L, targetMs - nowMs);
        views.setChronometer(R.id.widget_chronometer, base, null, true);
        views.setChronometerCountDown(R.id.widget_chronometer, true);

        String todayKey = getTodayKey();
        if (!showMeals) {
            int planDow = isTrainToday ? todayDow : nextTrainDow;
            String planName = getSplitName(planDow, thirdCalDay);
            views.setTextViewText(R.id.widget_list_title, isTrainToday ? planName : "СЛЕД.: " + planName);
            views.setTextViewText(R.id.widget_btn_tab, "Еда ▸");

            String[][] exList = getExercisesForDow(planDow, thirdCalDay);
            for (int i = 0; i < 5; i++) {
                int maxSets = Integer.parseInt(exList[i][2]);
                int done = prefs.getInt("set_" + todayKey + "_" + exList[i][0], 0);
                boolean isDone = done >= maxSets;
                views.setTextViewText(ROW_LEFT_IDS[i], (isDone ? "✓ " : "• ") + exList[i][1]);
                views.setTextViewText(ROW_RIGHT_IDS[i], (done > 0 ? done + "/" : "") + maxSets + " подх. · " + exList[i][3]);
                views.setTextColor(ROW_LEFT_IDS[i], isDone ? textSub : textMain);
                views.setTextColor(ROW_RIGHT_IDS[i], isDone ? activeColor : accentColor);
            }
        } else {
            views.setTextViewText(R.id.widget_list_title, "ЕДА • ТАБЛЕТКИ");
            views.setTextViewText(R.id.widget_btn_tab, "Зал ▸");
            List<MealSlot> visibleMeals = buildVisibleMeals(now, isTrainToday, startMin, durationMin);
            String suppsJson = prefs.getString("supplements_json", "");

            for (int i = 0; i < 5; i++) {
                if (i < visibleMeals.size()) {
                    MealSlot m = visibleMeals.get(i);
                    String pills = getPillsSummary(suppsJson, m.slot);
                    boolean taken = prefs.getBoolean("pill_" + todayKey + "_" + m.slot, false);
                    views.setTextViewText(ROW_LEFT_IDS[i], formatMin(m.min) + "  " + m.fullTitle);
                    views.setTextViewText(ROW_RIGHT_IDS[i], pills.isEmpty() ? (taken ? "✓ Съедено" : "• Приём") : (taken ? "✓ " + pills : "💊 " + pills));
                    views.setTextColor(ROW_LEFT_IDS[i], taken ? textSub : textMain);
                    views.setTextColor(ROW_RIGHT_IDS[i], taken ? activeColor : accentColor);
                } else {
                    views.setTextViewText(ROW_LEFT_IDS[i], "");
                    views.setTextViewText(ROW_RIGHT_IDS[i], "");
                }
            }
        }

        PendingIntent openPi = PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_header_area, openPi);

        Intent toggleIntent = new Intent(context, GymAppWidget.class);
        toggleIntent.setAction(ACTION_TOGGLE_TAB);
        views.setOnClickPendingIntent(R.id.widget_btn_tab, PendingIntent.getBroadcast(context, 100, toggleIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        for (int i = 0; i < 5; i++) {
            Intent rowIntent = new Intent(context, GymAppWidget.class);
            rowIntent.setAction(ACTION_CLICK_ROW);
            rowIntent.putExtra("row_index", i);
            views.setOnClickPendingIntent(ROW_IDS[i], PendingIntent.getBroadcast(context, 200 + i, rowIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        }

        manager.updateAppWidget(widgetId, views);
    }

    private static Bitmap renderBg(Context context, SharedPreferences prefs, String theme) {
        try {
            int w = 720, h = 720;
            float rPx = prefs.getInt("radius", 22) * 2.1f;
            int c1 = Color.parseColor("#FCF9F2"), c2 = Color.parseColor("#F0E6D6"), border = Color.parseColor("#D0BFA8");
            if ("cream".equals(theme)) { c1 = Color.parseColor("#F7EFE1"); c2 = Color.parseColor("#E9D9C2"); border = Color.parseColor("#C6B296"); }
            else if ("glass".equals(theme)) { c1 = Color.parseColor("#DDFCF8F2"); c2 = Color.parseColor("#CCEED9C5"); border = Color.parseColor("#E6FFFFFF"); }
            else if ("pastel".equals(theme)) { c1 = Color.parseColor("#FAF4EE"); c2 = Color.parseColor("#F0E1D9"); border = Color.parseColor("#DAC4B9"); }
            else if ("nightCream".equals(theme)) { c1 = Color.parseColor("#211D19"); c2 = Color.parseColor("#161310"); border = Color.parseColor("#4D3E32"); }

            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            RectF rect = new RectF(2f, 2f, w - 2f, h - 2f);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            paint.setShader(new LinearGradient(0, 0, w, h, c1, c2, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, rPx, rPx, paint);

            File photoFile = new File(context.getFilesDir(), "widget_photo.jpg");
            if (prefs.getBoolean("hasPhoto", false) && photoFile.exists()) {
                Bitmap raw = BitmapFactory.decodeFile(photoFile.getAbsolutePath());
                if (raw != null) {
                    int blur = prefs.getInt("photoBlur", 0);
                    if (blur > 0) {
                        int div = Math.max(2, blur * 2);
                        raw = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(raw, Math.max(16, w / div), Math.max(16, h / div), true), w, h, true);
                    }
                    BitmapShader shader = new BitmapShader(raw, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    Matrix m = new Matrix();
                    float sc = Math.max((float) w / raw.getWidth(), (float) h / raw.getHeight());
                    m.setScale(sc, sc);
                    m.postTranslate((w - raw.getWidth() * sc) * 0.5f, (h - raw.getHeight() * sc) * 0.5f);
                    shader.setLocalMatrix(m);
                    Paint pPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                    pPaint.setShader(shader);
                    canvas.drawRoundRect(rect, rPx, rPx, pPaint);

                    int alpha = Math.round(255f * (prefs.getInt("photoVeil", 45) / 100f));
                    Paint vPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    vPaint.setColor(Color.argb(alpha, Color.red(c1), Color.green(c1), Color.blue(c1)));
                    canvas.drawRoundRect(rect, rPx, rPx, vPaint);
                }
            }

            Paint bPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bPaint.setStyle(Paint.Style.STROKE);
            bPaint.setStrokeWidth(3f);
            bPaint.setColor(border);
            canvas.drawRoundRect(rect, rPx, rPx, bPaint);
            return out;
        } catch (Exception e) { return null; }
    }

    private static int safeColor(String hex, int fb) {
        try { return Color.parseColor(hex); } catch (Exception e) { return fb; }
    }

    private static boolean isTrainingDay(int dow, int third) {
        return dow == Calendar.MONDAY || dow == Calendar.WEDNESDAY || dow == third;
    }

    private static int getNextTrainingDow(Calendar now, int third) {
        for (int i = 1; i <= 7; i++) {
            Calendar c = (Calendar) now.clone();
            c.add(Calendar.DAY_OF_YEAR, i);
            if (isTrainingDay(c.get(Calendar.DAY_OF_WEEK), third)) return c.get(Calendar.DAY_OF_WEEK);
        }
        return Calendar.MONDAY;
    }

    private static String getSplitName(int dow, int third) {
        if (dow == Calendar.MONDAY) return "ГРУДЬ • ТРИЦЕПС";
        if (dow == Calendar.WEDNESDAY) return "СПИНА • БИЦЕПС";
        if (dow == third) return "НОГИ • ПЛЕЧИ • КОР";
        return "ВОССТАНОВЛЕНИЕ";
    }

    private static String[][] getExercisesForDow(int dow, int third) {
        if (dow == Calendar.MONDAY) return new String[][]{
            {"w1_1", "Жим штанги лёжа", "4", "6–8"}, {"w1_2", "Жим гант. наклон", "3", "10"},
            {"w1_3", "Кроссовер / бабочка", "3", "12"}, {"w1_4", "Брусья / фр. жим", "3", "10"}, {"w1_5", "Блок трицепс + планка", "3", "15"}
        };
        if (dow == Calendar.WEDNESDAY) return new String[][]{
            {"w3_1", "Подтягивания шир.", "4", "макс"}, {"w3_2", "Тяга верх. блока", "4", "10"},
            {"w3_3", "Тяга гориз. блока", "3", "10"}, {"w3_4", "Махи в наклоне", "3", "15"}, {"w3_5", "Штанга бицепс + молот", "3", "12"}
        };
        if (dow == third) return new String[][]{
            {"wt_1", "Становая сумо", "4", "5–6"}, {"wt_2", "Жим ногами", "4", "10–12"},
            {"wt_3", "Сгиб. ног / выпады", "3", "12"}, {"wt_4", "Жим + махи гант.", "4", "12"}, {"wt_5", "Подъём ног в висе", "3", "15"}
        };
        return new String[][]{
            {"wr_1", "Лёгкая пробежка", "1", "25 мин"}, {"wr_2", "Растяжка спины/ног", "2", "5 мин"},
            {"wr_3", "Вода за день", "3", "по 1 л"}, {"wr_4", "Норма белка", "4", "приёма"}, {"wr_5", "Без экранов до сна", "1", "30 мин"}
        };
    }

    private static String getDayShort(int dow) {
        String[] d = {"", "ВС", "ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ"};
        return (dow >= 1 && dow <= 7) ? d[dow] : "";
    }

    private static String formatMin(int total) {
        int m = ((total % 1440) + 1440) % 1440;
        return String.format(Locale.US, "%02d:%02d", m / 60, m % 60);
    }

    private static class MealSlot {
        int min; String slot, shortTitle, fullTitle;
        MealSlot(int m, String s, String sh, String f) { min = m; slot = s; shortTitle = sh; fullTitle = f; }
    }

    private static List<MealSlot> buildAllMeals(Calendar now, boolean isTrain, int sMin, int dMin) {
        List<MealSlot> list = new ArrayList<>();
        if (isTrain) {
            int eMin = sMin + dMin;
            list.add(new MealSlot(450, "breakfast", "Завтрак", "Завтрак • каша + яйца"));
            list.add(new MealSlot(705, "lunch", "Обед", "Обед • белок + крупа"));
            list.add(new MealSlot(sMin - 120, "pre_food", "До зала", "До зала • слож. углеводы"));
            list.add(new MealSlot(sMin - 25, "pre", "Перекус", "Перекус • банан + вода"));
            list.add(new MealSlot(eMin + 10, "post", "После зала", "После зала • протеин"));
            list.add(new MealSlot(Math.min(eMin + 70, 1275), "dinner", "Ужин", "Ужин • белок + овощи"));
            list.add(new MealSlot(1320, "bed", "Отбой", "Отбой • восстановление"));
        } else {
            list.add(new MealSlot(now.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY ? 540 : 450, "breakfast", "Завтрак", "Завтрак • творог / яйца"));
            list.add(new MealSlot(750, "lunch", "Обед", "Обед • белок + крупа"));
            list.add(new MealSlot(960, "post", "Перекус", "Перекус • фрукт / орехи"));
            list.add(new MealSlot(1170, "dinner", "Ужин", "Ужин • белок + овощи"));
            list.add(new MealSlot(1320, "bed", "Отбой", "Отбой • режим сна"));
        }
        return list;
    }

    private static List<MealSlot> buildVisibleMeals(Calendar now, boolean isTrain, int sMin, int dMin) {
        List<MealSlot> all = buildAllMeals(now, isTrain, sMin, dMin);
        if (all.size() <= 5) return all;
        int nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.getMinutes();
        int idx = 0;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).min >= nowMin - 30) { idx = i; break; }
        }
        if (idx + 5 > all.size()) idx = all.size() - 5;
        return all.subList(idx, idx + 5);
    }

    private static String getPillsSummary(String json, String slot) {
        if (json != null && !json.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(json);
                List<String> names = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    if (o.optBoolean("enabled", true) && slot.equals(o.optString("slot"))) names.add(o.optString("name"));
                }
                return names.isEmpty() ? "" : String.join(", ", names);
            } catch (Exception ignored) {}
        }
        if ("breakfast".equals(slot)) return "Витамин D3, Омега-3";
        if ("lunch".equals(slot)) return "Витамины B";
        if ("post".equals(slot)) return "Креатин 5 г";
        if ("dinner".equals(slot)) return "Омега-3";
        if ("bed".equals(slot)) return "ZMA / Магний";
        return "";
    }
}
