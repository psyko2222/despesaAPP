package pt.despesas.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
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
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_cycle_summary);

            // Abertura da app
            Intent openApp = new Intent(context, MainActivity.class);
            openApp.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openAppPi = PendingIntent.getActivity(
                    context, 200, openApp, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.cycle_root, openAppPi);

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
                    unpaidMeta += " (" + noValueCount + " s/ valor)";
                }
                views.setTextViewText(R.id.cycle_unpaid_count, unpaidMeta);

                views.setTextViewText(R.id.cycle_paid_value, WidgetRepository.formatEuro(paidCents));
                views.setTextViewText(R.id.cycle_paid_count, paidCount + (paidCount == 1 ? " despesa" : " despesas"));

                views.setProgressBar(R.id.cycle_progress_bar, 100, Math.max(0, Math.min(100, paidPercent)), false);
                views.setTextViewText(
                        R.id.cycle_progress_text,
                        paidPercent + "% pago até hoje" + (todayLabel.isEmpty() ? "" : " (" + todayLabel + ")")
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
}
