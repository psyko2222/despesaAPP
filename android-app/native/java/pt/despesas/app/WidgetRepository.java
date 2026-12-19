package pt.despesas.app;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class WidgetRepository {
    public static final String PREFS_NAME = "despesas_widget_prefs";
    public static final String KEY_TOKEN = "jwt_token";
    public static final String KEY_CACHE_JSON = "summary_json";
    public static final String KEY_LAST_FETCH_MS = "last_fetch_ms";
    public static final String KEY_LAST_ERROR = "last_error";
    public static final String KEY_ACTIVE_TAB = "daily_active_tab";

    public static final String TAB_PREV = "prev";
    public static final String TAB_TODAY = "today";
    public static final String TAB_NEXT = "next";

    private static final String SUMMARY_URL = "https://despesa-app.vercel.app/api/widget/summary";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final AtomicBoolean IS_FETCHING = new AtomicBoolean(false);

    public static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String getToken(Context context) {
        return prefs(context).getString(KEY_TOKEN, null);
    }

    public static boolean hasToken(Context context) {
        String token = getToken(context);
        return token != null && !token.trim().isEmpty();
    }

    public static void saveToken(Context context, String token) {
        prefs(context).edit()
                .putString(KEY_TOKEN, token)
                .remove(KEY_LAST_ERROR)
                .apply();
    }

    public static void clearToken(Context context) {
        prefs(context).edit()
                .remove(KEY_TOKEN)
                .remove(KEY_CACHE_JSON)
                .remove(KEY_LAST_FETCH_MS)
                .remove(KEY_LAST_ERROR)
                .apply();
        redrawAllWidgets(context);
    }

    public static String getActiveTab(Context context) {
        String tab = prefs(context).getString(KEY_ACTIVE_TAB, TAB_TODAY);
        if (TAB_PREV.equals(tab) || TAB_NEXT.equals(tab)) {
            return tab;
        }
        return TAB_TODAY;
    }

    public static void setActiveTab(Context context, String tab) {
        String normalized = (TAB_PREV.equals(tab) || TAB_NEXT.equals(tab)) ? tab : TAB_TODAY;
        prefs(context).edit().putString(KEY_ACTIVE_TAB, normalized).apply();
    }

    public static JSONObject getCachedSummary(Context context) {
        String raw = prefs(context).getString(KEY_CACHE_JSON, null);
        if (raw == null || raw.isEmpty()) return null;
        try {
            return new JSONObject(raw);
        } catch (Exception e) {
            return null;
        }
    }

    public static String getLastError(Context context) {
        return prefs(context).getString(KEY_LAST_ERROR, null);
    }

    public static boolean isCacheStale(Context context, long maxAgeMs) {
        long last = prefs(context).getLong(KEY_LAST_FETCH_MS, 0L);
        return last == 0L || (System.currentTimeMillis() - last) > maxAgeMs;
    }

    public static void refreshAsync(final Context context) {
        final Context appCtx = context.getApplicationContext();
        final String token = getToken(appCtx);
        if (token == null || token.trim().isEmpty()) {
            redrawAllWidgets(appCtx);
            return;
        }
        if (!IS_FETCHING.compareAndSet(false, true)) {
            return;
        }
        EXECUTOR.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(SUMMARY_URL);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(12000);
                conn.setReadTimeout(12000);
                conn.setUseCaches(false);
                conn.setRequestProperty("Authorization", "Bearer " + token);
                conn.setRequestProperty("Accept", "application/json");

                int code = conn.getResponseCode();
                if (code == 200) {
                    String body = readStream(conn.getInputStream());
                    // Validar JSON antes de gravar
                    new JSONObject(body);
                    prefs(appCtx).edit()
                            .putString(KEY_CACHE_JSON, body)
                            .putLong(KEY_LAST_FETCH_MS, System.currentTimeMillis())
                            .remove(KEY_LAST_ERROR)
                            .apply();
                } else if (code == 401) {
                    prefs(appCtx).edit()
                            .remove(KEY_TOKEN)
                            .remove(KEY_CACHE_JSON)
                            .putString(KEY_LAST_ERROR, "Sessão expirada. Abra a app para entrar.")
                            .apply();
                } else {
                    prefs(appCtx).edit()
                            .putString(KEY_LAST_ERROR, "Erro ao atualizar (" + code + ")")
                            .apply();
                }
            } catch (Exception e) {
                prefs(appCtx).edit()
                        .putString(KEY_LAST_ERROR, "Sem ligação ao servidor")
                        .apply();
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
                IS_FETCHING.set(false);
                redrawAllWidgets(appCtx);
            }
        });
    }

    public static void redrawAllWidgets(Context context) {
        Context appCtx = context.getApplicationContext();
        AppWidgetManager manager = AppWidgetManager.getInstance(appCtx);

        int[] dailyIds = manager.getAppWidgetIds(new ComponentName(appCtx, DailyExpensesWidgetProvider.class));
        if (dailyIds != null && dailyIds.length > 0) {
            DailyExpensesWidgetProvider.updateWidgets(appCtx, manager, dailyIds);
        }

        int[] cycleIds = manager.getAppWidgetIds(new ComponentName(appCtx, CycleSummaryWidgetProvider.class));
        if (cycleIds != null && cycleIds.length > 0) {
            CycleSummaryWidgetProvider.updateWidgets(appCtx, manager, cycleIds);
        }
    }

    public static String formatEuro(long cents) {
        double euros = cents / 100.0;
        NumberFormat nf = NumberFormat.getNumberInstance(new Locale("pt", "PT"));
        nf.setMinimumFractionDigits(2);
        nf.setMaximumFractionDigits(2);
        return nf.format(euros) + " €";
    }

    private static String readStream(InputStream is) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            sb.append(line);
        }
        reader.close();
        return sb.toString();
    }
}
