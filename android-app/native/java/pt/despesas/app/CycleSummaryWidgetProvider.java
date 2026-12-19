package pt.despesas.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

public class CycleSummaryWidgetProvider extends AppWidgetProvider {
    public static final String ACTION_REFRESH = "pt.despesas.app.WIDGET_CYCLE_REFRESH";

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
        if (intent != null && ACTION_REFRESH.equals(intent.getAction())) {
            WidgetRepository.refreshAsync(context);
        }
    }

    public static void updateWidgets(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        boolean hasToken = WidgetRepository.hasToken(context);
        JSONObject summary = WidgetRepository.getCachedSummary(context);
        String error = WidgetRepository.getLastError(context);

        for (int widgetId : appWidgetIds) {
            Bundle opts = manager.getAppWidgetOptions(widgetId);
            int minW = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) : 250;
            int minH = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110) : 110;
            if (minW <= 0) minW = 250;
            if (minH <= 0) minH = 110;

            boolean useStacked = minW < 210;
            boolean isShort = minH < 95;
            boolean isLarge = minW >= 300 && minH >= 150;
            boolean isExtraTall = minH >= 210;

            int layoutId = useStacked ? R.layout.widget_cycle_summary_stacked : R.layout.widget_cycle_summary;
            RemoteViews views = new RemoteViews(context.getPackageName(), layoutId);

            int rootPadPx = dp(context, isShort ? 7 : (isLarge ? 16 : 12));
            int cardPadPx = dp(context, isShort ? 6 : (isLarge ? 14 : 10));
            int refreshPadPx = dp(context, isShort ? 8 : (isLarge ? 3 : 6));

            float titleSp = useStacked ? 12f : (isShort ? 12f : (isLarge ? 17f : 14f));
            float periodSp = isLarge ? 12.5f : 11f;
            float labelSp = (isShort || useStacked) ? 9f : (isLarge ? 11.5f : 10f);
            float valueSp;
            if (useStacked) {
                valueSp = minW < 150 ? 13.5f : (minH >= 190 ? 19f : 16f);
            } else if (isShort) {
                valueSp = 15f;
            } else if (isExtraTall && minW >= 300) {
                valueSp = 25f;
            } else if (isLarge) {
                valueSp = 22f;
            } else {
                valueSp = 18f;
            }
            float countSp = isLarge ? 12f : (useStacked ? 9f : 10f);
            float footerSp = isLarge ? 11.5f : (useStacked ? 9f : 10f);

            views.setViewPadding(R.id.cycle_root, rootPadPx, rootPadPx, rootPadPx, rootPadPx);
            views.setViewPadding(R.id.cycle_unpaid_card, cardPadPx, cardPadPx, cardPadPx, cardPadPx);
            views.setViewPadding(R.id.cycle_paid_card, cardPadPx, cardPadPx, cardPadPx, cardPadPx);
            views.setViewPadding(R.id.cycle_refresh_btn, refreshPadPx, refreshPadPx, refreshPadPx, refreshPadPx);

            views.setTextViewText(R.id.cycle_title, useStacked ? "Ciclo" : "Resumo do Ciclo");
            views.setTextViewTextSize(R.id.cycle_title, TypedValue.COMPLEX_UNIT_SP, titleSp);
            views.setTextViewTextSize(R.id.cycle_period_label, TypedValue.COMPLEX_UNIT_SP, periodSp);
            views.setViewVisibility(R.id.cycle_period_label, (useStacked || isShort) ? View.GONE : View.VISIBLE);

            views.setTextViewTextSize(R.id.cycle_unpaid_label, TypedValue.COMPLEX_UNIT_SP, labelSp);
            views.setTextViewTextSize(R.id.cycle_paid_label, TypedValue.COMPLEX_UNIT_SP, labelSp);
            views.setTextViewTextSize(R.id.cycle_unpaid_value, TypedValue.COMPLEX_UNIT_SP, valueSp);
            views.setTextViewTextSize(R.id.cycle_paid_value, TypedValue.COMPLEX_UNIT_SP, valueSp);
            views.setTextViewTextSize(R.id.cycle_unpaid_count, TypedValue.COMPLEX_UNIT_SP, countSp);
            views.setTextViewTextSize(R.id.cycle_paid_count, TypedValue.COMPLEX_UNIT_SP, countSp);
            views.setViewVisibility(R.id.cycle_unpaid_count, isShort ? View.GONE : View.VISIBLE);
            views.setViewVisibility(R.id.cycle_paid_count, isShort ? View.GONE : View.VISIBLE);

            views.setTextViewTextSize(R.id.cycle_progress_text, TypedValue.COMPLEX_UNIT_SP, footerSp);
            views.setTextViewTextSize(R.id.cycle_updated_text, TypedValue.COMPLEX_UNIT_SP, footerSp);
            views.setViewVisibility(R.id.cycle_updated_text, (useStacked || isShort) ? View.GONE : View.VISIBLE);

            // Clicar em qualquer zona do widget (fora do botão ↻) abre a app
            Intent openApp = new Intent(context, MainActivity.class);
            openApp.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openAppPi = PendingIntent.getActivity(
                    context, 200, openApp, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.cycle_root, openAppPi);
            views.setOnClickPendingIntent(R.id.cycle_header_container, openAppPi);
            views.setOnClickPendingIntent(R.id.cycle_title, openAppPi);
            views.setOnClickPendingIntent(R.id.cycle_cards_container, openAppPi);
            views.setOnClickPendingIntent(R.id.cycle_unpaid_card, openAppPi);
            views.setOnClickPendingIntent(R.id.cycle_paid_card, openAppPi);
            views.setOnClickPendingIntent(R.id.cycle_progress_container, openAppPi);
            views.setOnClickPendingIntent(R.id.cycle_empty_text, openAppPi);

            // Botão atualizar
            Intent refreshIntent = new Intent(context, CycleSummaryWidgetProvider.class);
            refreshIntent.setAction(ACTION_REFRESH);
            PendingIntent refreshPi = PendingIntent.getBroadcast(
                    context, 201, refreshIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.cycle_refresh_btn, refreshPi);

            if (!hasToken) {
                views.setTextViewText(R.id.cycle_period_label, "");
                views.setViewVisibility(R.id.cycle_cards_container, View.GONE);
                views.setViewVisibility(R.id.cycle_progress_container, View.GONE);
                views.setViewVisibility(R.id.cycle_empty_text, View.VISIBLE);
                views.setTextViewText(R.id.cycle_empty_text, error != null ? error : "Toque aqui para iniciar sessão na app");
                views.setTextViewText(R.id.cycle_updated_text, "");
                manager.updateAppWidget(widgetId, views);
                continue;
            }

            if (summary == null) {
                views.setTextViewText(R.id.cycle_period_label, "");
                views.setViewVisibility(R.id.cycle_cards_container, View.GONE);
                views.setViewVisibility(R.id.cycle_progress_container, View.GONE);
                views.setViewVisibility(R.id.cycle_empty_text, View.VISIBLE);
                views.setTextViewText(R.id.cycle_empty_text, error != null ? error : "Toque em ↻ para carregar o resumo");
                views.setTextViewText(R.id.cycle_updated_text, "");
                manager.updateAppWidget(widgetId, views);
                continue;
            }

            try {
                JSONObject cycle = summary.optJSONObject("cycle");
                String updatedLabel = summary.optString("updatedTimeLabel", "");

                if (cycle == null) {
                    views.setViewVisibility(R.id.cycle_cards_container, View.GONE);
                    views.setViewVisibility(R.id.cycle_progress_container, View.GONE);
                    views.setViewVisibility(R.id.cycle_empty_text, View.VISIBLE);
                    views.setTextViewText(R.id.cycle_empty_text, "Sem dados disponíveis");
                    manager.updateAppWidget(widgetId, views);
                    continue;
                }

                views.setViewVisibility(R.id.cycle_empty_text, View.GONE);
                views.setViewVisibility(R.id.cycle_cards_container, View.VISIBLE);
                views.setViewVisibility(R.id.cycle_progress_container, View.VISIBLE);

                String periodLabel = cycle.optString("periodLabel", "");
                String todayLabel = cycle.optString("todayLabel", "");
                long paidCents = cycle.optLong("paidTotalCents", 0L);
                int paidCount = cycle.optInt("paidCount", 0);
                long unpaidCents = cycle.optLong("unpaidTotalCents", 0L);
                int unpaidCount = cycle.optInt("unpaidCount", 0);
                int noValueCount = cycle.optInt("noValueCount", 0);
                int paidPercent = cycle.optInt("paidPercent", 0);

                views.setTextViewText(R.id.cycle_period_label, periodLabel);
                views.setTextViewText(R.id.cycle_unpaid_value, WidgetRepository.formatEuro(unpaidCents));
                String unpaidMeta = unpaidCount + (unpaidCount == 1 ? " despesa" : " despesas");
                if (noValueCount > 0) {
                    unpaidMeta += useStacked ? " (" + noValueCount + " s/v)" : " (" + noValueCount + " s/ valor)";
                }
                views.setTextViewText(R.id.cycle_unpaid_count, unpaidMeta);

                views.setTextViewText(R.id.cycle_paid_value, WidgetRepository.formatEuro(paidCents));
                views.setTextViewText(R.id.cycle_paid_count, paidCount + (paidCount == 1 ? " despesa" : " despesas"));

                views.setProgressBar(R.id.cycle_progress_bar, 100, Math.max(0, Math.min(100, paidPercent)), false);
                views.setTextViewText(
                        R.id.cycle_progress_text,
                        useStacked
                                ? paidPercent + "% pago"
                                : paidPercent + "% pago até hoje" + (todayLabel.isEmpty() ? "" : " (" + todayLabel + ")")
                );
                views.setTextViewText(
                        R.id.cycle_updated_text,
                        error != null ? error : (updatedLabel.isEmpty() ? "" : "Atual. " + updatedLabel)
                );
            } catch (Exception e) {
                views.setViewVisibility(R.id.cycle_cards_container, View.GONE);
                views.setViewVisibility(R.id.cycle_progress_container, View.GONE);
                views.setViewVisibility(R.id.cycle_empty_text, View.VISIBLE);
                views.setTextViewText(R.id.cycle_empty_text, "Erro ao ler resumo");
            }

            manager.updateAppWidget(widgetId, views);
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()
        ));
    }
}
