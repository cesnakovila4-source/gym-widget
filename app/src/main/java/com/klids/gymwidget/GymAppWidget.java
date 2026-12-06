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
            boolean cur = prefs.getBoolean("showMealsTab", false);
            prefs.edit().putBoolean("showMealsTab", !cur).apply();
            updateAllWidgets(context);
        } else if (ACTION_CLICK_ROW.equals(action)) {
            int rowIdx = intent.getIntExtra("row_index", -1);
            if (rowIdx >= 0 && rowIdx < 5) {
                handleRowClick(context, prefs, rowIdx);
                updateAllWidgets(context);
            }
        }
    }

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

    private static String getTodayDateKey() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    private static void handleRowClick(Context context, SharedPreferences prefs, int rowIdx) {
        boolean showMeals = prefs.getBoolean("showMealsTab", false);
        String todayKey = getTodayDateKey();
        int thirdDayPref = prefs.getInt("thirdDay", 5);
        int thirdCalDay = (thirdDayPref == 6) ? Calendar.SATURDAY : Calendar.FRIDAY;
        Calendar now = Calendar.getInstance();
        int todayDow = now.get(Calendar.DAY_OF_WEEK);
        boolean isTrainToday = isTrainingDay(todayDow, thirdCalDay);

        if (!showMeals) {
            int targetDow = isTrainToday ? todayDow : getNextTrainingDow(now, thirdCalDay);
            String[][] exList = getExercisesForDow(targetDow, thirdCalDay);
            if (rowIdx < exList.length) {
                String exId = exList[rowIdx][0];
                int maxSets = Integer.parseInt(exList[rowIdx][2]);
                String prefKey = "set_" + todayKey + "_" + exId;
                int cur = prefs.getInt(prefKey, 0);
                prefs.edit().putInt(prefKey, cur >= maxSets ? 0 : cur + 1).apply();
            }
        } else {
            int startMin = prefs.getInt("startMin", 990);
            int durationMin = prefs.getInt("durationMin", 150);
            List<MealSlot> meals = buildVisibleMeals(now, isTrainToday, startMin, durationMin);
            if (rowIdx < meals.size()) {
                MealSlot m = meals.get(rowIdx);
                String prefKey = "pill_" + todayKey + "_" + m.slot;
                boolean taken = prefs.getBoolean(prefKey, false);
                prefs.edit().putBoolean(prefKey, !taken).apply();
            }
        }
    }

    private static void updateAppWidget(Context context, AppWidgetManager manager, int widgetId) {
        SharedPreferences prefs = context.getSharedPreferences("GymPrefs", Context.MODE_PRIVATE);
        int startMin = prefs.getInt("startMin", 16 * 60 + 30);
        int durationMin = prefs.getInt("durationMin", 150);
        int thirdDayPref = prefs.getInt("thirdDay", 5);
        int thirdCalDay = (thirdDayPref == 6) ? Calendar.SATURDAY : Calendar.FRIDAY;
        boolean showMeals = prefs.getBoolean("showMealsTab", false);

        String theme = prefs.getString("theme", "ivory");
        String accentHex = prefs.getString("accent", "#B07B46");
        int accentColor = safeParseColor(accentHex, Color.parseColor("#B07B46"));
        int activeColor = Color.parseColor("#4D8252");

        int textMain = theme.equals("nightCream") ? Color.parseColor("#FAF3E8") : Color.parseColor("#1F1A15");
        int textSub = theme.equals("nightCream") ? Color.parseColor("#C2B4A3") : Color.parseColor("#695D50");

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

        int nextTrainDow = todayDow;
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

        String windowText = formatMin(startMin) + "–" + formatMin(startMin + durationMin);
        String sleepText = (todayDow == Calendar.SUNDAY)
            ? "☀️ 08:30  🌙 23:00"
            : "☀️ 07:00  🌙 22:30";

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
        String mealHeaderText = "🍽 " + (tomorrowMeal ? "Завтра " : "") + formatMin(nextMeal.min) + " • " + nextMeal.shortTitle;

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_gym);

        Bitmap bgBmp = renderCardBackground(context, prefs, theme, accentColor);
        if (bgBmp != null) {
            views.setImageViewBitmap(R.id.widget_bg_image, bgBmp);
        }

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
        views.setTextViewText(R.id.widget_window, windowText);
        views.setTextViewText(R.id.widget_split, splitTitle);
        views.setTextViewText(R.id.widget_sleep, sleepText);
        views.setTextViewText(R.id.widget_meal, mealHeaderText);

        long diff = Math.max(0L, targetMillis - nowMillis);
        long base = SystemClock.elapsedRealtime() + diff;
        views.setChronometer(R.id.widget_chronometer, base, null, true);
        views.setChronometerCountDown(R.id.widget_chronometer, true);

        String todayKey = getTodayDateKey();
        if (!showMeals) {
            int planDow = isTrainToday ? todayDow : nextTrainDow;
            String planName = getSplitName(planDow, thirdCalDay);
            views.setTextViewText(R.id.widget_list_title, isTrainToday ? planName : "СЛЕД.: " + planName);
            views.setTextViewText(R.id.widget_btn_tab, "Еда ▸");

            String[][] exList = getExercisesForDow(planDow, thirdCalDay);
            for (int i = 0; i < 5; i++) {
                String exId = exList[i][0];
                String exName = exList[i][1];
                int maxSets = Integer.parseInt(exList[i][2]);
                String reps = exList[i][3];
                int done = prefs.getInt("set_" + todayKey + "_" + exId, 0);
                boolean isDone = done >= maxSets;

                String leftStr = (isDone ? "✓ " : "• ") + exName;
                String rightStr = (done > 0 ? done + "/" : "") + maxSets + " подх. · " + reps;

                views.setTextViewText(ROW_LEFT_IDS[i], leftStr);
                views.setTextViewText(ROW_RIGHT_IDS[i], rightStr);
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
                    String pillsLabel = getPillsSummaryForSlot(suppsJson, m.slot);
                    boolean taken = prefs.getBoolean("pill_" + todayKey + "_" + m.slot, false);

                    String leftStr = formatMin(m.min) + "  " + m.fullTitle;
                    String rightStr = pillsLabel.isEmpty()
                        ? (taken ? "✓ Съедено" : "• Приём")
                        : (taken ? "✓ " + pillsLabel : "💊 " + pillsLabel);

                    views.setTextViewText(ROW_LEFT_IDS[i], leftStr);
                    views.setTextViewText(ROW_RIGHT_IDS[i], rightStr);
                    views.setTextColor(ROW_LEFT_IDS[i], taken ? textSub : textMain);
                    views.setTextColor(ROW_RIGHT_IDS[i], taken ? activeColor : accentColor);
                } else {
                    views.setTextViewText(ROW_LEFT_IDS[i], "");
                    views.setTextViewText(ROW_RIGHT_IDS[i], "");
                }
            }
        }

        Intent openAppIntent = new Intent(context, MainActivity.class);
        PendingIntent openAppPi = PendingIntent.getActivity(
            context, 0, openAppIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.widget_header_area, openAppPi);

        Intent toggleIntent = new Intent(context, GymAppWidget.class);
        toggleIntent.setAction(ACTION_TOGGLE_TAB);
        PendingIntent togglePi = PendingIntent.getBroadcast(
            context, 100, toggleIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(R.id.widget_btn_tab, togglePi);

        for (int i = 0; i < 5; i++) {
            Intent rowIntent = new Intent(context, GymAppWidget.class);
            rowIntent.setAction(ACTION_CLICK_ROW);
            rowIntent.putExtra("row_index", i);
            PendingIntent rowPi = PendingIntent.getBroadcast(
                context, 200 + i, rowIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(ROW_IDS[i], rowPi);
        }

        manager.updateAppWidget(widgetId, views);
    }

    private static Bitmap renderCardBackground(Context context, SharedPreferences prefs, String theme, int accentColor) {
        try {
            int w = 720;
            int h = 720;
            float radiusPx = prefs.getInt("radius", 22) * 2.1f;

            int c1, c2, border;
            if ("cream".equals(theme)) {
                c1 = Color.parseColor("#F7EFE1"); c2 = Color.parseColor("#E9D9C2"); border = Color.parseColor("#C6B296");
            } else if ("glass".equals(theme)) {
                c1 = Color.parseColor("#DDFCF8F2"); c2 = Color.parseColor("#CCEED9C5"); border = Color.parseColor("#E6FFFFFF");
            } else if ("pastel".equals(theme)) {
                c1 = Color.parseColor("#FAF4EE"); c2 = Color.parseColor("#F0E1D9"); border = Color.parseColor("#DAC4B9");
            } else if ("nightCream".equals(theme)) {
                c1 = Color.parseColor("#211D19"); c2 = Color.parseColor("#161310"); border = Color.parseColor("#4D3E32");
            } else {
                c1 = Color.parseColor("#FCF9F2"); c2 = Color.parseColor("#F0E6D6"); border = Color.parseColor("#D0BFA8");
            }

            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            RectF rect = new RectF(2f, 2f, w - 2f, h - 2f);

            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            paint.setShader(new LinearGradient(0, 0, w, h, c1, c2, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, radiusPx, radiusPx, paint);

            boolean hasPhoto = prefs.getBoolean("hasPhoto", false);
            File photoFile = new File(context.getFilesDir(), "widget_photo.jpg");
            if (hasPhoto && photoFile.exists()) {
                Bitmap raw = BitmapFactory.decodeFile(photoFile.getAbsolutePath());
                if (raw != null) {
                    int blur = prefs.getInt("photoBlur", 0);
                    if (blur > 0) {
                        int scaleDiv = Math.max(2, blur * 2);
                        Bitmap small = Bitmap.createScaledBitmap(raw, Math.max(16, w / scaleDiv), Math.max(16, h / scaleDiv), true);
                        raw = Bitmap.createScaledBitmap(small, w, h, true);
                    }

                    BitmapShader shader = new BitmapShader(raw, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    Matrix matrix = new Matrix();
                    float scale = Math.max((float) w / raw.getWidth(), (float) h / raw.getHeight());
                    float dx = (w - raw.getWidth() * scale) * 0.5f;
                    float dy = (h - raw.getHeight() * scale) * 0.5f;
                    matrix.setScale(scale, scale);
                    matrix.postTranslate(dx, dy);
                    shader.setLocalMatrix(matrix);

                    Paint photoPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                    photoPaint.setShader(shader);
                    canvas.drawRoundRect(rect, radiusPx, radiusPx, photoPaint);

                    int veilPct = prefs.getInt("photoVeil", 45);
                    int veilAlpha = Math.round(255f * (veilPct / 100f));
                    int veilColor = Color.argb(veilAlpha, Color.red(c1), Color.green(c1), Color.blue(c1));
                    Paint veilPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    veilPaint.setColor(veilColor);
                    canvas.drawRoundRect(rect, radiusPx, radiusPx, veilPaint);
                }
            }

            Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(3f);
            borderPaint.setColor(border);
            canvas.drawRoundRect(rect, radiusPx, radiusPx, borderPaint);

            return out;
        } catch (Exception e) {
            return null;
        }
    }

    private static int safeParseColor(String hex, int fallback) {
        try { return Color.parseColor(hex); } catch (Exception e) { return fallback; }
    }

    private static boolean isTrainingDay(int dow, int thirdCalDay) {
        return dow == Calendar.MONDAY || dow == Calendar.WEDNESDAY || dow == thirdCalDay;
    }

    private static int getNextTrainingDow(Calendar now, int thirdCalDay) {
        for (int offset = 1; offset <= 7; offset++) {
            Calendar cand = (Calendar) now.clone();
            cand.add(Calendar.DAY_OF_YEAR, offset);
            int cDow = cand.get(Calendar.DAY_OF_WEEK);
            if (isTrainingDay(cDow, thirdCalDay)) return cDow;
        }
        return Calendar.MONDAY;
    }

    private static String getSplitName(int dow, int thirdCalDay) {
        if (dow == Calendar.MONDAY) return "ГРУДЬ • ТРИЦЕПС";
        if (dow == Calendar.WEDNESDAY) return "СПИНА • БИЦЕПС";
        if (dow == thirdCalDay) return "НОГИ • ПЛЕЧИ • КОР";
        return "ВОССТАНОВЛЕНИЕ";
    }

    private static String[][] getExercisesForDow(int dow, int thirdCalDay) {
        if (dow == Calendar.MONDAY) {
            return new String[][]{
                {"w1_1", "Жим штанги лёжа", "4", "6–8"},
                {"w1_2", "Жим гант. наклон", "3", "10"},
                {"w1_3", "Кроссовер / бабочка", "3", "12"},
                {"w1_4", "Брусья / фр. жим", "3", "10"},
                {"w1_5", "Блок трицепс + планка", "3", "15"}
            };
        }
        if (dow == Calendar.WEDNESDAY) {
            return new String[][]{
                {"w3_1", "Подтягивания шир.", "4", "макс"},
                {"w3_2", "Тяга верх. блока", "4", "10"},
                {"w3_3", "Тяга гориз. блока", "3", "10"},
                {"w3_4", "Махи в наклоне", "3", "15"},
                {"w3_5", "Штанга бицепс + молот", "3", "12"}
            };
        }
        if (dow == thirdCalDay) {
            return new String[][]{
                {"wt_1", "Становая сумо", "4", "5–6"},
                {"wt_2", "Жим ногами", "4", "10–12"},
                {"wt_3", "Сгиб. ног / выпады", "3", "12"},
                {"wt_4", "Жим + махи гант.", "4", "12"},
                {"wt_5", "Подъём ног в висе", "3", "15"}
            };
        }
        return new String[][]{
            {"wr_1", "Лёгкая пробежка", "1", "25 мин"},
            {"wr_2", "Растяжка спины/ног", "2", "5 мин"},
            {"wr_3", "Вода за день", "3", "по 1 л"},
            {"wr_4", "Норма белка", "4", "приёма"},
            {"wr_5", "Без экранов до сна", "1", "30 мин"}
        };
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

    private static class MealSlot {
        int min;
        String slot;
        String shortTitle;
        String fullTitle;

        MealSlot(int min, String slot, String shortTitle, String fullTitle) {
            this.min = min;
            this.slot = slot;
            this.shortTitle = shortTitle;
            this.fullTitle = fullTitle;
        }
    }

    private static List<MealSlot> buildAllMeals(Calendar now, boolean isTrainDay, int startMin, int durationMin) {
        List<MealSlot> list = new ArrayList<>();
        if (isTrainDay) {
            int endMin = startMin + durationMin;
            int dinnerMin = Math.min(endMin + 70, 21 * 60 + 15);
            list.add(new MealSlot(450, "breakfast", "Завтрак", "Завтрак • каша + яйца"));
            list.add(new MealSlot(705, "lunch", "Обед", "Обед • белок + крупа"));
            list.add(new MealSlot(startMin - 120, "pre_food", "До зала", "До зала • слож. углеводы"));
            list.add(new MealSlot(startMin - 25, "pre", "Перекус", "Перекус • банан + вода"));
            list.add(new MealSlot(endMin + 10, "post", "После зала", "После зала • протеин"));
            list.add(new MealSlot(dinnerMin, "dinner", "Ужин", "Ужин • белок + овощи"));
            list.add(new MealSlot(1320, "bed", "Отбой", "Отбой • восстановление"));
        } else {
            int bf = (now.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) ? 540 : 450;
            list.add(new MealSlot(bf, "breakfast", "Завтрак", "Завтрак • творог / яйца"));
            list.add(new MealSlot(750, "lunch", "Обед", "Обед • белок + крупа"));
            list.add(new MealSlot(960, "post", "Перекус", "Перекус • фрукт / орехи"));
            list.add(new MealSlot(1170, "dinner", "Ужин", "Ужин • белок + овощи"));
            list.add(new MealSlot(1320, "bed", "Отбой", "Отбой • режим сна"));
        }
        return list;
    }

    private static List<MealSlot> buildVisibleMeals(Calendar now, boolean isTrainDay, int startMin, int durationMin) {
        List<MealSlot> all = buildAllMeals(now, isTrainDay, startMin, durationMin);
        if (all.size() <= 5) return all;
        int nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.getMinutes();
        int startIdx = 0;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).min >= nowMin - 30) {
                startIdx = i;
                break;
            }
        }
        if (startIdx + 5 > all.size()) {
            startIdx = all.size() - 5;
        }
        return all.subList(startIdx, startIdx + 5);
    }

    private static String getPillsSummaryForSlot(String suppsJson, String slot) {
        if (suppsJson != null && !suppsJson.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(suppsJson);
                List<String> names = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    if (o.optBoolean("enabled", true) && slot.equals(o.optString("slot"))) {
                        names.add(o.optString("name"));
                    }
                }
                if (!names.isEmpty()) {
                    return String.join(", ", names);
                }
                return "";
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
