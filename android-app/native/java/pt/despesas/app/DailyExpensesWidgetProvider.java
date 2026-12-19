package pt.despesas.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

public class DailyExpensesWidgetProvider extends AppWidgetProvider {
    public static final String ACTION_SWITCH_TAB = "pt.despesas.app.WIDGET_SWITCH_TAB";
    public static final String ACTION_REFRESH = "pt.despesas.app.WIDGET_DAILY_REFRESH";
    public static final String EXTRA_TAB = "extra_tab";

    private static final int[] ROW_IDS = {
            R.id.daily_row_0, R.id.daily_row_1, R.id.daily_row_2, R.id.daily_row_3,
            R.id.daily_row_4, R.id.daily_row_5, R.id.daily_row_6, R.id.daily_row_7
    };
    private static final int[] DOT_IDS = {
            R.id.daily_dot_0, R.id.daily_dot_1, R.id.daily_dot_2, R.id.daily_dot_3,
            R.id.daily_dot_4, R.id.daily_dot_5, R.id.daily_dot_6, R.id.daily_dot_7
    };
    private static final int[] DESC_IDS = {
            R.id.daily_desc_0, R.id.daily_desc_1, R.id.daily_desc_2, R.id.daily_desc_3,
            R.id.daily_desc_4, R.id.daily_desc_5, R.id.daily_desc_6, R.id.daily_desc_7
    };
    private static final int[] AMT_IDS = {
            R.id.daily_amt_0, R.id.daily_amt_1, R.id.daily_amt_2, R.id.daily_amt_3,
            R.id.daily_amt_4, R.id.daily_amt_5, R.id.daily_amt_6, R.id.daily_amt_7
    };

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        updateWidgets(context, appWidgetManager, appWidgetIds);
        if (WidgetRepository.hasToken(context)) {
            WidgetRepository.refreshAsync(context);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager, int appWidgetId, Bundle newOptions) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions);
        updateWidgets(context, appWidgetManager, new int[]{appWidgetId});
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
            Bundle opts = manager.getAppWidgetOptions(widgetId);
            int minW = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) : 250;
            int minH = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 170) : 170;
            if (minW <= 0) minW = 250;
            if (minH <= 0) minH = 170;

            boolean isNarrow = minW < 210;
            boolean isVeryNarrow = minW < 155;
            boolean isWide = minW >= 300;
            boolean isShort = minH < 135;
            boolean isTall = minH >= 240;

            int rootPadPx = dp(context, (isNarrow || isShort) ? 8 : (isWide && isTall ? 15 : 12));
            int tabPadVPx = dp(context, isShort ? 4 : (isTall ? 9 : 6));
            int tabPadHPx = dp(context, isNarrow ? 1 : 3);
            int rowPadVPx = dp(context, isShort ? 3 : (isTall ? 7 : 5));
            int rowPadHPx = dp(context, isNarrow ? 6 : (isWide ? 10 : 8));
            int refreshPadPx = dp(context, isShort ? 8 : (isWide && isTall ? 3 : 6));

            float titleSp = isNarrow ? 12f : (isWide ? 17f : 15f);
            float dateSp = isNarrow ? 10f : (isWide ? 13f : 12f);
            float tabSp = isNarrow ? 10f : (isWide ? 12.5f : 11f);
            float summarySp = isNarrow ? 10f : (isWide ? 12.5f : 11f);
            float rowSp = isNarrow ? 10.5f : (isWide ? 13.5f : 12f);
            float footerSp = isNarrow ? 9f : (isWide ? 11f : 10f);

            int overheadDp = isShort ? 84 : (isTall ? 132 : 110);
            int rowHeightDp = isShort ? 23 : (isTall ? 36 : 29);
            int maxRows = Math.max(1, Math.min(ROW_IDS.length, (minH - overheadDp) / rowHeightDp));

            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_daily_expenses);

            // Adaptação visual ao tamanho atual do widget
            views.setViewPadding(R.id.daily_root, rootPadPx, rootPadPx, rootPadPx, rootPadPx);
            views.setViewPadding(R.id.daily_refresh_btn, refreshPadPx, refreshPadPx, refreshPadPx, refreshPadPx);
            views.setTextViewTextSize(R.id.daily_header_title, TypedValue.COMPLEX_UNIT_SP, titleSp);
            views.setTextViewTextSize(R.id.daily_date_badge, TypedValue.COMPLEX_UNIT_SP, dateSp);
            views.setViewVisibility(R.id.daily_date_badge, isVeryNarrow ? View.GONE : View.VISIBLE);
            views.setTextViewTextSize(R.id.daily_summary_text, TypedValue.COMPLEX_UNIT_SP, summarySp);
            views.setViewVisibility(R.id.daily_summary_text, minH < 105 ? View.GONE : View.VISIBLE);
            views.setTextViewTextSize(R.id.daily_empty_text, TypedValue.COMPLEX_UNIT_SP, rowSp);
            views.setTextViewTextSize(R.id.daily_more_text, TypedValue.COMPLEX_UNIT_SP, footerSp);
            views.setTextViewTextSize(R.id.daily_updated_text, TypedValue.COMPLEX_UNIT_SP, footerSp);
            views.setViewVisibility(R.id.daily_updated_text, isNarrow && minH < 150 ? View.GONE : View.VISIBLE);

            // Etiquetas das abas (abreviadas se o widget ficar estreito)
            views.setTextViewText(R.id.daily_tab_prev, isNarrow ? "Ant." : "Anterior");
            views.setTextViewText(R.id.daily_tab_today, "Hoje");
            views.setTextViewText(R.id.daily_tab_next, isNarrow ? "Próx." : "Próximo");

            // Clicar em qualquer zona do widget (fora das abas e do ↻) abre a app
            Intent openApp = new Intent(context, MainActivity.class);
            openApp.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openAppPi = PendingIntent.getActivity(
                    context, 100, openApp, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.daily_root, openAppPi);
            views.setOnClickPendingIntent(R.id.daily_header_container, openAppPi);
            views.setOnClickPendingIntent(R.id.daily_header_title, openAppPi);
            views.setOnClickPendingIntent(R.id.daily_date_badge, openAppPi);
            views.setOnClickPendingIntent(R.id.daily_summary_text, openAppPi);
            views.setOnClickPendingIntent(R.id.daily_list_container, openAppPi);
            views.setOnClickPendingIntent(R.id.daily_empty_text, openAppPi);
            views.setOnClickPendingIntent(R.id.daily_footer_container, openAppPi);

            // Botão atualizar
            Intent refreshIntent = new Intent(context, DailyExpensesWidgetProvider.class);
            refreshIntent.setAction(ACTION_REFRESH);
            PendingIntent refreshPi = PendingIntent.getBroadcast(
                    context, 101, refreshIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.daily_refresh_btn, refreshPi);

            // Abas clicáveis com altura e letra adaptáveis
            bindTab(context, views, R.id.daily_tab_prev, WidgetRepository.TAB_PREV, activeTab, 110, tabSp, tabPadHPx, tabPadVPx);
            bindTab(context, views, R.id.daily_tab_today, WidgetRepository.TAB_TODAY, activeTab, 111, tabSp, tabPadHPx, tabPadVPx);
            bindTab(context, views, R.id.daily_tab_next, WidgetRepository.TAB_NEXT, activeTab, 112, tabSp, tabPadHPx, tabPadVPx);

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
                        error != null ? error : (updatedLabel.isEmpty() ? "" : (isNarrow ? updatedLabel : "Atual. " + updatedLabel))
                );

                if (count == 0 || items == null || items.length() == 0) {
                    views.setTextViewText(R.id.daily_summary_text, "0 despesas • 0,00 €");
                    views.setViewVisibility(R.id.daily_empty_text, View.VISIBLE);
                    views.setTextViewText(R.id.daily_empty_text, "Sem despesas cobradas neste dia");
                } else {
                    String countWord = count == 1 ? "despesa" : "despesas";
                    views.setTextViewText(
                            R.id.daily_summary_text,
                            isNarrow
                                    ? count + " • " + WidgetRepository.formatEuro(totalCents)
                                    : count + " " + countWord + " • " + WidgetRepository.formatEuro(totalCents)
                    );
                    views.setViewVisibility(R.id.daily_empty_text, View.GONE);

                    int visibleCount = Math.min(items.length(), maxRows);
                    for (int i = 0; i < visibleCount; i++) {
                        JSONObject item = items.getJSONObject(i);
                        String desc = item.optString("description", "Despesa");
                        long amountCents = item.optLong("amountCents", 0L);
                        boolean paid = item.optBoolean("paid", false);

                        views.setViewVisibility(ROW_IDS[i], View.VISIBLE);
                        views.setViewPadding(ROW_IDS[i], rowPadHPx, rowPadVPx, rowPadHPx, rowPadVPx);
                        views.setOnClickPendingIntent(ROW_IDS[i], openAppPi);
                        views.setTextViewText(DESC_IDS[i], desc);
                        views.setTextViewTextSize(DESC_IDS[i], TypedValue.COMPLEX_UNIT_SP, rowSp);
                        views.setTextViewTextSize(AMT_IDS[i], TypedValue.COMPLEX_UNIT_SP, rowSp);

                        if (amountCents == 0L) {
                            views.setTextViewText(AMT_IDS[i], isNarrow ? "s/ val." : "Sem valor");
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

                    if (count > visibleCount) {
                        int extra = count - visibleCount;
                        views.setViewVisibility(R.id.daily_more_text, View.VISIBLE);
                        views.setTextViewText(
                                R.id.daily_more_text,
                                isNarrow
                                        ? "+" + extra + " mais"
                                        : "+" + extra + (extra == 1 ? " despesa" : " despesas") + " • toque para abrir"
                        );
                    }
                }
            } catch (Exception e) {
                views.setViewVisibility(R.id.daily_empty_text, View.VISIBLE);
                views.setTextViewText(R.id.daily_empty_text, "Erro ao ler dados");
            }

            manager.updateAppWidget(widgetId, views);
        }
    }

    private static void bindTab(
            Context context,
            RemoteViews views,
            int viewId,
            String tabKey,
            String activeTab,
            int requestCode,
            float textSp,
            int padHPx,
            int padVPx
    ) {
        boolean isActive = tabKey.equals(activeTab);
        views.setInt(viewId, "setBackgroundResource", isActive ? R.drawable.widget_tab_active : R.drawable.widget_tab_inactive);
        views.setTextColor(viewId, isActive ? Color.WHITE : Color.parseColor("#94A3B8"));
        views.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, textSp);
        views.setViewPadding(viewId, padHPx, padVPx, padHPx, padVPx);

        Intent intent = new Intent(context, DailyExpensesWidgetProvider.class);
        intent.setAction(ACTION_SWITCH_TAB);
        intent.putExtra(EXTRA_TAB, tabKey);
        PendingIntent pi = PendingIntent.getBroadcast(
                context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(viewId, pi);
    }

    private static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()
        ));
    }
}
