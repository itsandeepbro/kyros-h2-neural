package com.sandeep.kyros;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import org.json.JSONObject;

public class KyrosBridge {
    private final Context context;
    private final WebView webView;
    private final KyrosMemory memory;
    private final KyrosAutonomousAgent agent;

    public KyrosBridge(Context ctx, WebView webView) {
        this.context = ctx.getApplicationContext();
        this.webView = webView;
        this.memory = new KyrosMemory(this.context);
        this.agent = new KyrosAutonomousAgent(this.context, this.memory);
    }

    @JavascriptInterface
    public boolean isAccessibilityEnabled() {
        return KyrosAccessibilityService.isConnected();
    }

    @JavascriptInterface
    public void openAccessibilitySettings() {
        Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    @JavascriptInterface
    public void runTask(String prompt) {
        agent.execute(prompt, new KyrosAutonomousAgent.Listener() {
            @Override
            public void onStep(String status) {
                emitJs("window.onKyrosStep(" + JSONObject.quote(status) + ");");
            }

            @Override
            public void onComplete(String finalReply) {
                emitJs("window.onKyrosDone(" + JSONObject.quote(finalReply) + ");");
            }
        });
    }

    @JavascriptInterface
    public void stopTask() {
        agent.stop();
    }

    @JavascriptInterface
    public String getMemoryJson() {
        return memory.getItemsArray().toString();
    }

    @JavascriptInterface
    public void clearMemory() {
        memory.clearAll();
    }

    @JavascriptInterface
    public void saveApiKey(String key) {
        memory.setGeminiKey(key);
    }

    @JavascriptInterface
    public String getApiKey() {
        return memory.getGeminiKey();
    }

    private void emitJs(String js) {
        webView.post(() -> webView.evaluateJavascript(js, null));
    }

    public void shutdown() {
        agent.stop();
    }
}
