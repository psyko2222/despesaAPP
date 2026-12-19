package pt.despesas.app;

import android.os.Bundle;
import android.webkit.WebView;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        attachWidgetBridge();
    }

    @Override
    public void onStart() {
        super.onStart();
        attachWidgetBridge();
    }

    @Override
    public void onPause() {
        super.onPause();
        // Atualiza silenciosamente os widgets ao sair da app
        if (WidgetRepository.hasToken(this)) {
            WidgetRepository.refreshAsync(getApplicationContext());
        }
    }

    private void attachWidgetBridge() {
        try {
            if (this.bridge != null && this.bridge.getWebView() != null) {
                WebView webView = this.bridge.getWebView();
                webView.addJavascriptInterface(new WidgetBridge(getApplicationContext()), "AndroidWidget");
            }
        } catch (Exception ignored) {
        }
    }
}
