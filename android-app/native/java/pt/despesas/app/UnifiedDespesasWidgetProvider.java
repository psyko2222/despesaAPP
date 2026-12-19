package pt.despesas.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

public class UnifiedDespesasWidgetProvider extends AppWidgetProvider {
    public static final String ACTION_PREV_SLIDE = "pt.despesas.app.UNIFIED_PREV_SLIDE";
    public static final String ACTION_NEXT_SLIDE = "pt.despesas.app.UNIFIED_NEXT_SLIDE";
    public static final String ACTION_SET_SLIDE = "pt.despesas.app.UNIFIED_SET_SLIDE";
    public static final String ACTION_REFRESH = "pt.despesas.app.UNIFIED_REFRESH";
    public static final String EXTRA_SLIDE = "extra_slide";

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

        String action = intent.getAction();
        if (ACTION_PREV_SLIDE.equals(action)) {
            WidgetRepository.setUnifiedSlide(context, WidgetRepository.getUnifiedSlide(context) - 1);
            WidgetRepository.redrawAllWidgets(context);
            refreshIfStale(context);
        } else if (ACTION_NEXT_SLIDE.equals(action)) {
            WidgetRepository.setUnifiedSlide(context, WidgetRepository.getUnifiedSlide(context) + 1);
            WidgetRepository.redrawAllWidgets(context);
            refreshIfStale(context);
        } else if (ACTION_SET_SLIDE.equals(action)) {
            int target = intent.getIntExtra(EXTRA_SLIDE, WidgetRepository.SLIDE_TODAY);
            WidgetRepository.setUnifiedSlide(context, target);
            WidgetRepository.redrawAllWidgets(context);
            refreshIfStale(context);
        } else if (ACTION_REFRESH.equals(action)) {
            WidgetRepository.refreshAsync(context);
        }
    }

    private void refreshIfStale(Context context) {
        if (WidgetRepository.hasToken(context) && WidgetRepository.isCacheStale(context, 15 * 60 * 1000L)) {
            WidgetRepository.refreshAsync(context);
        }
    }

    public static void updateWidgets(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        int slide = WidgetRepository.getUnifiedSlide(context);
        boolean hasToken = WidgetRepository.hasToken(context);
        JSONObject summary = WidgetRepository.getCachedSummary(context);
        String error = WidgetRepository.getLastError(context);

        for (int widgetId : appWidgetIds) {
            Bundle opts = manager.getAppWidgetOptions(widgetId);
            int minW = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) : 250;
            int minH = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140) : 140;
            if (minW <= 0) minW = 250;
            if (minH <= 0) minH = 140;

            WidgetRepository.saveWidgetSize(context, widgetId, minW, minH);

            boolean isNarrow = minW < 210;
            boolean isVeryNarrow = minW < 155;
            boolean isWide = minW >= 300;
            boolean isShort = minH < 120;
            boolean isVeryShort = minH < 95;
            boolean isTall = minH >= 220;

            int layoutId;
            if (slide == WidgetRepository.SLIDE_CYCLE) {
                layoutId = isNarrow ? R.layout.widget_unified_cycle_stacked : R.layout.widget_unified_cycle;
            } else {
                layoutId = R.layout.widget_unified_daily;
            }

            RemoteViews views = new RemoteViews(context.getPackageName(), layoutId);

            // Padding e tamanhos adaptativos
            int rootPadPx = dp(context, (isNarrow || isShort) ? 7 : (isWide && isTall ? 14 : 10));
            int btnPadPx = dp(context, isShort ? 5 : (isWide && isTall ? 4 : 5));
            int navPadVPx = dp(context, isShort ? 3 : (isTall ? 7 : 5));

            float titleSp = isNarrow ? 11.5f : (isWide ? 16f : 14f);
            float navSp = isNarrow ? 9.5f : (isWide ? 11.5f : 10.5f);
            float arrowSp = isNarrow ? 13f : (isWide ? 17f : 15f);
            float metaSp = isNarrow ? 9.5f : (isWide ? 11.5f : 10.5f);
            float openSp = isNarrow ? 9.5f : (isWide ? 11.5f : 10.5f);

            views.setViewPadding(R.id.unified_root, rootPadPx, rootPadPx, rootPadPx, rootPadPx);
            views.setTextViewTextSize(R.id.unified_title, TypedValue.COMPLEX_UNIT_SP, titleSp);
            views.setTextViewTextSize(R.id.unified_date_badge, TypedValue.COMPLEX_UNIT_SP, metaSp);
            views.setViewVisibility(R.id.unified_date_badge, isVeryNarrow ? View.GONE : View.VISIBLE);
            views.setViewPadding(R.id.unified_refresh_btn, btnPadPx, btnPadPx, btnPadPx, btnPadPx);
            views.setTextViewTextSize(R.id.unified_open_btn, TypedValue.COMPLEX_UNIT_SP, openSp);
            views.setTextViewText(R.id.unified_open_btn, isNarrow ? "↗" : "Abrir ↗");

            // APENAS o botão "Abrir ↗" abre a aplicação (clicar no resto do widget NÃO abre)
            Intent openApp = new Intent(context, MainActivity.class);
            openApp.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openAppPi = PendingIntent.getActivity(
                    context, 300, openApp, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.unified_open_btn, openAppPi);

            // Botão atualizar
            Intent refreshIntent = new Intent(context, UnifiedDespesasWidgetProvider.class);
            refreshIntent.setAction(ACTION_REFRESH);
            PendingIntent refreshPi = PendingIntent.getBroadcast(
                    context, 301, refreshIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            views.setOnClickPendingIntent(R.id.unified_refresh_btn, refreshPi);

            // Navegação estilo carrossel: ‹  Ant. | Hoje | Próx. | Resumo  ›
            bindArrow(context, views, R.id.unified_prev_btn, ACTION_PREV_SLIDE, 310, arrowSp, navPadVPx);
            bindArrow(context, views, R.id.unified_next_btn, ACTION_NEXT_SLIDE, 311, arrowSp, navPadVPx);

            bindSlideTab(context, views, R.id.unified_tab_0, WidgetRepository.SLIDE_PREV, slide, isNarrow ? "A" : "Ant.", 320, navSp, navPadVPx);
            bindSlideTab(context, views, R.id.unified_tab_1, WidgetRepository.SLIDE_TODAY, slide, isNarrow ? "H" : "Hoje", 321, navSp, navPadVPx);
            bindSlideTab(context, views, R.id.unified_tab_2, WidgetRepository.SLIDE_NEXT, slide, isNarrow ? "P" : "Próx.", 322, navSp, navPadVPx);
            bindSlideTab(context, views, R.id.unified_tab_3, WidgetRepository.SLIDE_CYCLE, slide, isNarrow ? "R" : "Resumo", 323, navSp, navPadVPx);

            if (slide == WidgetRepository.SLIDE_CYCLE) {
                populateCycleView(context, views, hasToken, summary, error, isNarrow, isShort, isVeryShort, isWide, isTall, metaSp);
            } else {
                populateDailyView(context, manager, widgetId, views, slide, hasToken, summary, error, isNarrow, isShort, isVeryShort, metaSp);
            }

            manager.updateAppWidget(widgetId, views);

            if (slide != WidgetRepository.SLIDE_CYCLE && hasToken && summary != null) {
                manager.notifyAppWidgetViewDataChanged(widgetId, R.id.unified_listview);
            }
        }
    }

    private static void populateDailyView(
            Context context,
            AppWidgetManager manager,
            int widgetId,
            RemoteViews views,
            int slide,
            boolean hasToken,
            JSONObject summary,
            String error,
            boolean isNarrow,
            boolean isShort,
            boolean isVeryShort,
            float metaSp
    ) {
        String slideTitle = slide == WidgetRepository.SLIDE_PREV
                ? (isNarrow ? "Anterior" : "Dia Anterior")
                : (slide == WidgetRepository.SLIDE_NEXT ? (isNarrow ? "Próximo" : "Próximo Dia") : "Hoje");
        views.setTextViewText(R.id.unified_title, slideTitle);
        views.setTextViewTextSize(R.id.unified_summary_text, TypedValue.COMPLEX_UNIT_SP, metaSp);
        views.setTextViewTextSize(R.id.unified_empty_text, TypedValue.COMPLEX_UNIT_SP, isNarrow ? 10.5f : 12f);

        // Ligar ListView com scroll nativo ao RemoteViewsService
        Intent serviceIntent = new Intent(context, DailyExpensesRemoteViewsService.class);
        serviceIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        serviceIntent.setData(Uri.parse(serviceIntent.toUri(Intent.URI_INTENT_SCHEME)));
        views.setRemoteAdapter(R.id.unified_listview, serviceIntent);
        views.setEmptyView(R.id.unified_listview, R.id.unified_empty_text);

        if (!hasToken) {
            views.setTextViewText(R.id.unified_date_badge, "");
            views.setViewVisibility(R.id.unified_summary_text, View.GONE);
            views.setViewVisibility(R.id.unified_listview, View.GONE);
            views.setViewVisibility(R.id.unified_empty_text, View.VISIBLE);
            views.setTextViewText(R.id.unified_empty_text, error != null ? error : "Toque em \"Abrir ↗\" para entrar");
            return;
        }

        if (summary == null) {
            views.setTextViewText(R.id.unified_date_badge, "");
            views.setViewVisibility(R.id.unified_summary_text, View.GONE);
            views.setViewVisibility(R.id.unified_listview, View.GONE);
            views.setViewVisibility(R.id.unified_empty_text, View.VISIBLE);
            views.setTextViewText(R.id.unified_empty_text, error != null ? error : "Toque em ↻ para carregar");
            return;
        }

        String dayKey = WidgetRepository.slideToDayKey(slide);
        JSONObject daysObj = summary.optJSONObject("days");
        JSONObject bucket = daysObj != null ? daysObj.optJSONObject(dayKey) : null;

        if (bucket == null) {
            views.setTextViewText(R.id.unified_date_badge, "");
            views.setViewVisibility(R.id.unified_summary_text, View.GONE);
            views.setViewVisibility(R.id.unified_listview, View.GONE);
            views.setViewVisibility(R.id.unified_empty_text, View.VISIBLE);
            views.setTextViewText(R.id.unified_empty_text, "Sem dados para este dia");
            return;
        }

        String weekday = bucket.optString("weekday", "");
        String dateLabel = bucket.optString("label", "");
        int count = bucket.optInt("count", 0);
        long totalCents = bucket.optLong("totalCents", 0L);
        JSONArray items = bucket.optJSONArray("items");
        String updatedLabel = summary.optString("updatedTimeLabel", "");

        views.setTextViewText(R.id.unified_date_badge, isNarrow ? dateLabel : weekday + " " + dateLabel);

        if (count == 0 || items == null || items.length() == 0) {
            views.setViewVisibility(R.id.unified_summary_text, isVeryShort ? View.GONE : View.VISIBLE);
            views.setTextViewText(R.id.unified_summary_text, "0 despesas • 0,00 €");
            views.setViewVisibility(R.id.unified_listview, View.GONE);
            views.setViewVisibility(R.id.unified_empty_text, View.VISIBLE);
            views.setTextViewText(R.id.unified_empty_text, "Sem despesas neste dia");
        } else {
            views.setViewVisibility(R.id.unified_summary_text, isVeryShort ? View.GONE : View.VISIBLE);
            String countWord = count == 1 ? "despesa" : "despesas";
            String sumStr = isNarrow
                    ? count + " • " + WidgetRepository.formatEuro(totalCents)
                    : count + " " + countWord + " • " + WidgetRepository.formatEuro(totalCents) + (updatedLabel.isEmpty() ? "" : "  (" + updatedLabel + ")");
            views.setTextViewText(R.id.unified_summary_text, error != null ? error : sumStr);
            views.setViewVisibility(R.id.unified_empty_text, View.GONE);
            views.setViewVisibility(R.id.unified_listview, View.VISIBLE);
        }
    }

    private static void populateCycleView(
            Context context,
            RemoteViews views,
            boolean hasToken,
            JSONObject summary,
            String error,
            boolean isNarrow,
            boolean isShort,
            boolean isVeryShort,
            boolean isWide,
            boolean isTall,
            float metaSp
    ) {
        views.setTextViewText(R.id.unified_title, isNarrow ? "Resumo" : "Resumo do Ciclo");

        int cardPadPx = dp(context, isShort ? 5 : (isWide && isTall ? 12 : 8));
        views.setViewPadding(R.id.unified_unpaid_card, cardPadPx, cardPadPx, cardPadPx, cardPadPx);
        views.setViewPadding(R.id.unified_paid_card, cardPadPx, cardPadPx, cardPadPx, cardPadPx);

        float labelSp = (isShort || isNarrow) ? 8.5f : (isWide ? 11f : 9.5f);
        float valueSp = isNarrow
                ? (isTall ? 17f : 14f)
                : (isVeryShort ? 13f : (isWide && isTall ? 23f : (isWide ? 20f : 17f)));
        float countSp = isWide ? 11.5f : (isNarrow ? 8.5f : 9.5f);

        views.setTextViewTextSize(R.id.unified_unpaid_label, TypedValue.COMPLEX_UNIT_SP, labelSp);
        views.setTextViewTextSize(R.id.unified_paid_label, TypedValue.COMPLEX_UNIT_SP, labelSp);
        views.setTextViewTextSize(R.id.unified_unpaid_value, TypedValue.COMPLEX_UNIT_SP, valueSp);
        views.setTextViewTextSize(R.id.unified_paid_value, TypedValue.COMPLEX_UNIT_SP, valueSp);
        views.setTextViewTextSize(R.id.unified_unpaid_count, TypedValue.COMPLEX_UNIT_SP, countSp);
        views.setTextViewTextSize(R.id.unified_paid_count, TypedValue.COMPLEX_UNIT_SP, countSp);
        views.setViewVisibility(R.id.unified_unpaid_count, isVeryShort ? View.GONE : View.VISIBLE);
        views.setViewVisibility(R.id.unified_paid_count, isVeryShort ? View.GONE : View.VISIBLE);
        views.setTextViewTextSize(R.id.unified_progress_text, TypedValue.COMPLEX_UNIT_SP, metaSp);
        views.setTextViewTextSize(R.id.unified_updated_text, TypedValue.COMPLEX_UNIT_SP, metaSp);
        views.setViewVisibility(R.id.unified_updated_text, (isNarrow || isShort) ? View.GONE : View.VISIBLE);

        if (!hasToken) {
            views.setTextViewText(R.id.unified_date_badge, "");
            views.setViewVisibility(R.id.unified_cards_container, View.GONE);
            views.setViewVisibility(R.id.unified_progress_container, View.GONE);
            views.setViewVisibility(R.id.unified_empty_text, View.VISIBLE);
            views.setTextViewText(R.id.unified_empty_text, error != null ? error : "Toque em \"Abrir ↗\" para entrar");
            return;
        }

        if (summary == null) {
            views.setTextViewText(R.id.unified_date_badge, "");
            views.setViewVisibility(R.id.unified_cards_container, View.GONE);
            views.setViewVisibility(R.id.unified_progress_container, View.GONE);
            views.setViewVisibility(R.id.unified_empty_text, View.VISIBLE);
            views.setTextViewText(R.id.unified_empty_text, error != null ? error : "Toque em ↻ para carregar");
            return;
        }

        JSONObject cycle = summary.optJSONObject("cycle");
        if (cycle == null) {
            views.setViewVisibility(R.id.unified_cards_container, View.GONE);
            views.setViewVisibility(R.id.unified_progress_container, View.GONE);
            views.setViewVisibility(R.id.unified_empty_text, View.VISIBLE);
            views.setTextViewText(R.id.unified_empty_text, "Sem dados do ciclo");
            return;
        }

        views.setViewVisibility(R.id.unified_empty_text, View.GONE);
        views.setViewVisibility(R.id.unified_cards_container, View.VISIBLE);
        views.setViewVisibility(R.id.unified_progress_container, isVeryShort ? View.GONE : View.VISIBLE);

        String periodLabel = cycle.optString("periodLabel", "");
        String todayLabel = cycle.optString("todayLabel", "");
        String updatedLabel = summary.optString("updatedTimeLabel", "");
        long paidCents = cycle.optLong("paidTotalCents", 0L);
        int paidCount = cycle.optInt("paidCount", 0);
        long unpaidCents = cycle.optLong("unpaidTotalCents", 0L);
        int unpaidCount = cycle.optInt("unpaidCount", 0);
        int noValueCount = cycle.optInt("noValueCount", 0);
        int paidPercent = cycle.optInt("paidPercent", 0);

        views.setTextViewText(R.id.unified_date_badge, isNarrow ? "" : periodLabel);
        views.setTextViewText(R.id.unified_unpaid_value, WidgetRepository.formatEuro(unpaidCents));
        String unpaidMeta = unpaidCount + (unpaidCount == 1 ? " despesa" : " despesas");
        if (noValueCount > 0) {
            unpaidMeta += isNarrow ? " (" + noValueCount + " s/v)" : " (" + noValueCount + " s/ valor)";
        }
        views.setTextViewText(R.id.unified_unpaid_count, unpaidMeta);

        views.setTextViewText(R.id.unified_paid_value, WidgetRepository.formatEuro(paidCents));
        views.setTextViewText(R.id.unified_paid_count, paidCount + (paidCount == 1 ? " despesa" : " despesas"));

        views.setProgressBar(R.id.unified_progress_bar, 100, Math.max(0, Math.min(100, paidPercent)), false);
        views.setTextViewText(
                R.id.unified_progress_text,
                isNarrow
                        ? paidPercent + "% pago"
                        : paidPercent + "% pago até hoje" + (todayLabel.isEmpty() ? "" : " (" + todayLabel + ")")
        );
        views.setTextViewText(
                R.id.unified_updated_text,
                error != null ? error : (updatedLabel.isEmpty() ? "" : "Atual. " + updatedLabel)
        );
    }

    private static void bindArrow(
            Context context,
            RemoteViews views,
            int viewId,
            String action,
            int requestCode,
            float textSp,
            int padVPx
    ) {
        views.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, textSp);
        views.setViewPadding(viewId, dp(context, 6), padVPx, dp(context, 6), padVPx);
        Intent intent = new Intent(context, UnifiedDespesasWidgetProvider.class);
        intent.setAction(action);
        PendingIntent pi = PendingIntent.getBroadcast(
                context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        views.setOnClickPendingIntent(viewId, pi);
    }

    private static void bindSlideTab(
            Context context,
            RemoteViews views,
            int viewId,
            int slideIndex,
            int activeSlide,
            String label,
            int requestCode,
            float textSp,
            int padVPx
    ) {
        boolean isActive = slideIndex == activeSlide;
        views.setTextViewText(viewId, label);
        views.setInt(viewId, "setBackgroundResource", isActive ? R.drawable.widget_tab_active : R.drawable.widget_tab_inactive);
        views.setTextColor(viewId, isActive ? Color.WHITE : Color.parseColor("#94A3B8"));
        views.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, textSp);
        views.setViewPadding(viewId, dp(context, 2), padVPx, dp(context, 2), padVPx);

        Intent intent = new Intent(context, UnifiedDespesasWidgetProvider.class);
        intent.setAction(ACTION_SET_SLIDE);
        intent.putExtra(EXTRA_SLIDE, slideIndex);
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
