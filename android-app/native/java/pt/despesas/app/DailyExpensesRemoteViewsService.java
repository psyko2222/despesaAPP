package pt.despesas.app;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.util.TypedValue;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class DailyExpensesRemoteViewsService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new DailyExpensesFactory(getApplicationContext(), intent);
    }

    private static class ExpenseItem {
        final long id;
        final String description;
        final long amountCents;
        final boolean paid;

        ExpenseItem(long id, String description, long amountCents, boolean paid) {
            this.id = id;
            this.description = description;
            this.amountCents = amountCents;
            this.paid = paid;
        }
    }

    private static class DailyExpensesFactory implements RemoteViewsFactory {
        private final Context context;
        private final int appWidgetId;
        private final List<ExpenseItem> items = new ArrayList<>();
        private boolean isNarrow = false;
        private float rowSp = 12f;
        private int padHPx = 8;
        private int padVPx = 5;

        DailyExpensesFactory(Context context, Intent intent) {
            this.context = context;
            this.appWidgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID
            );
        }

        @Override
        public void onCreate() {
            loadItems();
        }

        @Override
        public void onDataSetChanged() {
            loadItems();
        }

        private void loadItems() {
            items.clear();

            int minW = WidgetRepository.getSavedWidth(context, appWidgetId, 250);
            int minH = WidgetRepository.getSavedHeight(context, appWidgetId, 160);
            isNarrow = minW < 210;
            boolean isWide = minW >= 300;
            boolean isShort = minH < 130;
            boolean isTall = minH >= 230;

            rowSp = isNarrow ? 10.5f : (isWide ? 13.5f : 12f);
            padHPx = dp(isNarrow ? 6 : (isWide ? 10 : 8));
            padVPx = dp(isShort ? 4 : (isTall ? 8 : 6));

            if (!WidgetRepository.hasToken(context)) return;

            JSONObject summary = WidgetRepository.getCachedSummary(context);
            if (summary == null) return;

            int slide = WidgetRepository.getUnifiedSlide(context);
            if (slide == WidgetRepository.SLIDE_CYCLE) return;

            String dayKey = WidgetRepository.slideToDayKey(slide);
            JSONObject daysObj = summary.optJSONObject("days");
            JSONObject bucket = daysObj != null ? daysObj.optJSONObject(dayKey) : null;
            if (bucket == null) return;

            JSONArray arr = bucket.optJSONArray("items");
            if (arr == null) return;

            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) continue;
                items.add(new ExpenseItem(
                        obj.optLong("id", i),
                        obj.optString("description", "Despesa"),
                        obj.optLong("amountCents", 0L),
                        obj.optBoolean("paid", false)
                ));
            }
        }

        @Override
        public void onDestroy() {
            items.clear();
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public RemoteViews getViewAt(int position) {
            RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_expense_list_item);
            if (position < 0 || position >= items.size()) {
                return rv;
            }

            ExpenseItem item = items.get(position);
            rv.setViewPadding(R.id.item_root, padHPx, padVPx, padHPx, padVPx);
            rv.setTextViewText(R.id.item_desc, item.description);
            rv.setTextViewTextSize(R.id.item_desc, TypedValue.COMPLEX_UNIT_SP, rowSp);
            rv.setTextViewTextSize(R.id.item_amt, TypedValue.COMPLEX_UNIT_SP, rowSp);

            if (item.amountCents == 0L) {
                rv.setTextViewText(R.id.item_amt, isNarrow ? "s/ val." : "Sem valor");
                rv.setTextColor(R.id.item_amt, Color.parseColor("#F87171"));
                rv.setImageViewResource(R.id.item_dot, R.drawable.widget_dot_novalue);
            } else if (item.paid) {
                rv.setTextViewText(R.id.item_amt, WidgetRepository.formatEuro(item.amountCents));
                rv.setTextColor(R.id.item_amt, Color.parseColor("#34D399"));
                rv.setImageViewResource(R.id.item_dot, R.drawable.widget_dot_paid);
            } else {
                rv.setTextViewText(R.id.item_amt, WidgetRepository.formatEuro(item.amountCents));
                rv.setTextColor(R.id.item_amt, Color.parseColor("#FBBF24"));
                rv.setImageViewResource(R.id.item_dot, R.drawable.widget_dot_unpaid);
            }

            // Sem click fill-in intent: o scroll/toque nas despesas NÃO abre a app (só o botão ↗ abre)
            return rv;
        }

        @Override
        public RemoteViews getLoadingView() {
            return null;
        }

        @Override
        public int getViewTypeCount() {
            return 1;
        }

        @Override
        public long getItemId(int position) {
            if (position >= 0 && position < items.size()) {
                return items.get(position).id;
            }
            return position;
        }

        @Override
        public boolean hasStableIds() {
            return false;
        }

        private int dp(int value) {
            return Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()
            ));
        }
    }
}
