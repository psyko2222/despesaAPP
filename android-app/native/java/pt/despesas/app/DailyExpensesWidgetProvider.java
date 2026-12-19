package pt.despesas.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

public class DailyExpensesWidgetProvider extends AppWidgetProvider {
    public static final String ACTION_SWITCH_TAB = "pt.despesas.app.WIDGET_SWITCH_TAB";
    public static final String ACTION_REFRESH = "pt.despesas.app.WIDGET_DAILY_REFRESH";
    public static final String EXTRA_TAB = "extra_tab";

    private static final int[] ROW_IDS = {
            R.id.daily_row_0, R.id.daily_row_1, R.id.daily_row_2, R.id.daily_row_3
    };
    private static final int[] DOT_IDS = {
            R.id.daily_dot_0, R.id.daily_dot_1, R.id.daily_dot_2, R.id.daily_dot_3
    };
    private static final int[] DESC_IDS = {
            R.id.daily_desc_0, R.id.daily_desc_1, R.id.daily_desc_2, R.id.daily_desc_3
    };
    private static final int[] AMT_IDS = {
            R.id.daily_amt_0, R.id.daily_amt_1, R.id.daily_amt_2, R.id.daily_amt_3
    };

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        updateWidgets(context, appWidgetManager, appWidgetIds);
        if (WidgetRepository.hasToken(context)) {
            WidgetRepository.refreshAsync(context);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent == null || intent.getAction() == null) return;

        if (ACTION_SWITCH_TAB.equals(intent.getAction())) {
            String tab = intent.getStringExtra(EXTRA_TAB);
            WidgetRepository.setActiveTab(context, tab);
            WidgetRepository.redrawAllWidgets(context);
            if (WidgetRepository.hasToken(context) && WidgetRepository.isCacheStale(context, 15 * 60 * 1000L)) {
                WidgetRepository.refreshAsync(context);
            }
        } else if (ACTION_REFRESH.equals(intent.getAction())) {
            WidgetRepository.refreshAsync(context);
        }
    }

    public static void updateWidgets(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        String activeTab = WidgetRepository.getActiveTab(context);
        boolean hasToken = WidgetRepository.hasToken(context);
        JSONObject summary = WidgetRepository.getCachedSummary(context);
        String error = WidgetRepository.getLastError(context);

        for (int widgetId : appWidgetIds) {
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_daily_expenses);

            // Ações de clique: abrir app
            Intent openApp = new Intent(context, MainActivity.class);
            openApp.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openAppPi = PendingIntent.getActivity(
                    context, 100, openApp, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.daily_header_title, openAppPi);
            views.setOnClickPendingIntent(R.id.daily_empty_text, openAppPi);
            views.setOnClickPendingIntent(R.id.daily_list_container, openAppPi);

            // Botão atualizar
            Intent refreshIntent = new Intent(context, DailyExpensesWidgetProvider.class);
            refreshIntent.setAction(ACTION_REFRESH);
            PendingIntent refreshPi = PendingIntent.getBroadcast(
                    context, 101, refreshIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.daily_refresh_btn, refreshPi);

            // Abas clicáveis
            bindTab(context, views, R.id.daily_tab_prev, WidgetRepository.TAB_PREV, activeTab, 110);
            bindTab(context, views, R.id.daily_tab_today, WidgetRepository.TAB_TODAY, activeTab, 111);
            bindTab(context, views, R.id.daily_tab_next, WidgetRepository.TAB_NEXT, activeTab, 112);

            // Limpar linhas
            for (int rowId : ROW_IDS) {
                views.setViewVisibility(rowId, View.GONE);
            }
            views.setViewVisibility(R.id.daily_more_text, View.GONE);

            if (!hasToken) {
                views.setTextViewText(R.id.daily_date_badge, "");
                views.setTextViewText(R.id.daily_summary_text, "Sessão não iniciada");
                views.setViewVisibility(R.id.daily_empty_text, View.VISIBLE);
                views.setTextViewText(R.id.daily_empty_text, error != null ? error : "Toque aqui para iniciar sessão na app");
                views.setTextViewText(R.id.daily_updated_text, "");
                manager.updateAppWidget(widgetId, views);
                continue;
            }

            if (summary == null) {
                views.setTextViewText(R.id.daily_date_badge, "");
                views.setTextViewText(R.id.daily_summary_text, "A carregar...");
                views.setViewVisibility(R.id.daily_empty_text, View.VISIBLE);
                views.setTextViewText(R.id.daily_empty_text, error != null ? error : "Toque em ↻ para carregar despesas");
                views.setTextViewText(R.id.daily_updated_text, "");
                manager.updateAppWidget(widgetId, views);
                continue;
            }

            try {
                JSONObject daysObj = summary.optJSONObject("days");
                JSONObject bucket = daysObj != null ? daysObj.optJSONObject(activeTab) : null;
                String updatedLabel = summary.optString("updatedTimeLabel", "");

                if (bucket == null) {
                    views.setViewVisibility(R.id.daily_empty_text, View.VISIBLE);
                    views.setTextViewText(R.id.daily_empty_text, "Sem dados para este dia");
                    manager.updateAppWidget(widgetId, views);
                    continue;
                }

                String weekday = bucket.optString("weekday", "");
                String dateLabel = bucket.optString("label", "");
                int count = bucket.optInt("count", 0);
                long totalCents = bucket.optLong("totalCents", 0L);
                JSONArray items = bucket.optJSONArray("items");

                views.setTextViewText(R.id.daily_date_badge, weekday + " " + dateLabel);
                views.setTextViewText(
                        R.id.daily_updated_text,
                        error != null ? error : (updatedLabel.isEmpty() ? "" : "Atual. " + updatedLabel)
                );

                if (count == 0 || items == null || items.length() == 0) {
                    views.setTextViewText(R.id.daily_summary_text, "0 despesas • 0,00 €");
                    views.setViewVisibility(R.id.daily_empty_text, View.VISIBLE);
                    views.setTextViewText(R.id.daily_empty_text, "Sem despesas cobradas neste dia");
                } else {
                    String countWord = count == 1 ? "despesa" : "despesas";
                    views.setTextViewText(
                            R.id.daily_summary_text,
                            count + " " + countWord + " • " + WidgetRepository.formatEuro(totalCents)
                    );
                    views.setViewVisibility(R.id.daily_empty_text, View.GONE);

                    int visibleCount = Math.min(items.length(), ROW_IDS.length);
                    for (int i = 0; i < visibleCount; i++) {
                        JSONObject item = items.getJSONObject(i);
                        String desc = item.optString("description", "Despesa");
                        long amountCents = item.optLong("amountCents", 0L);
                        boolean paid = item.optBoolean("paid", false);

                        views.setViewVisibility(ROW_IDS[i], View.VISIBLE);
                        views.setTextViewText(DESC_IDS[i], desc);

                        if (amountCents == 0L) {
                            views.setTextViewText(AMT_IDS[i], "Sem valor");
                            views.setTextColor(AMT_IDS[i], Color.parseColor("#F87171"));
                            views.setImageViewResource(DOT_IDS[i], R.drawable.widget_dot_novalue);
                        } else if (paid) {
                            views.setTextViewText(AMT_IDS[i], WidgetRepository.formatEuro(amountCents));
                            views.setTextColor(AMT_IDS[i], Color.parseColor("#34D399"));
                            views.setImageViewResource(DOT_IDS[i], R.drawable.widget_dot_paid);
                        } else {
                            views.setTextViewText(AMT_IDS[i], WidgetRepository.formatEuro(amountCents));
                            views.setTextColor(AMT_IDS[i], Color.parseColor("#FBBF24"));
                            views.setImageViewResource(DOT_IDS[i], R.drawable.widget_dot_unpaid);
                        }
                    }

                    if (count > ROW_IDS.length) {
                        int extra = count - ROW_IDS.length;
                        views.setViewVisibility(R.id.daily_more_text, View.VISIBLE);
                        views.setTextViewText(R.id.daily_more_text, "+" + extra + (extra == 1 ? " despesa" : " despesas") + " • toque para ver");
                    }
                }
            } catch (Exception e) {
                views.setViewVisibility(R.id.daily_empty_text, View.VISIBLE);
                views.setTextViewText(R.id.daily_empty_text, "Erro ao ler dados");
            }

            manager.updateAppWidget(widgetId, views);
        }
    }

    private static void bindTab(Context context, RemoteViews views, int viewId, String tabKey, String activeTab, int requestCode) {
        boolean isActive = tabKey.equals(activeTab);
        views.setInt(viewId, "setBackgroundResource", isActive ? R.drawable.widget_tab_active : R.drawable.widget_tab_inactive);
        views.setTextColor(viewId, isActive ? Color.WHITE : Color.parseColor("#94A3B8"));

        Intent intent = new Intent(context, DailyExpensesWidgetProvider.class);
        intent.setAction(ACTION_SWITCH_TAB);
        intent.putExtra(EXTRA_TAB, tabKey);
        PendingIntent pi = PendingIntent.getBroadcast(
                context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(viewId, pi);
    }
}
