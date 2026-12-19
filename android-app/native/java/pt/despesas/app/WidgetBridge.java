package pt.despesas.app;

import android.content.Context;
import android.webkit.JavascriptInterface;

public class WidgetBridge {
    private final Context appContext;

    public WidgetBridge(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @JavascriptInterface
    public void setToken(String token) {
        if (token == null || token.trim().isEmpty()) {
            WidgetRepository.clearToken(appContext);
            return;
        }
        String previous = WidgetRepository.getToken(appContext);
        WidgetRepository.saveToken(appContext, token.trim());
        // Evita chamadas redundantes se o token for igual e os dados estiverem recentes (< 3 min)
        if (!token.trim().equals(previous) || WidgetRepository.isCacheStale(appContext, 3 * 60 * 1000L)) {
            WidgetRepository.refreshAsync(appContext);
        }
    }

    @JavascriptInterface
    public void clearToken() {
        WidgetRepository.clearToken(appContext);
    }

    @JavascriptInterface
    public void refreshWidgets() {
        if (WidgetRepository.hasToken(appContext)) {
            WidgetRepository.refreshAsync(appContext);
        }
    }
}
