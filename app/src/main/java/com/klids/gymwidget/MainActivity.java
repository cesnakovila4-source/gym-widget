package com.klids.gymwidget;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final int FILE_CHOOSER_REQ = 1001;
    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window window = getWindow();
        window.setStatusBarColor(Color.parseColor("#FCF9F2"));
        window.setNavigationBarColor(Color.parseColor("#F0E6D6"));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#FCF9F2"));
        setContentView(webView);

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setAllowContentAccess(true);

        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                startActivityForResult(Intent.createChooser(intent, "Выбери фото"), FILE_CHOOSER_REQ);
                return true;
            }
        });

        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILE_CHOOSER_REQ) {
            if (filePathCallback != null) {
                Uri[] results = null;
                if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
                filePathCallback.onReceiveValue(results);
                filePathCallback = null;
            }
        } else {
            super.onActivityResult(requestCode, resultCode, data);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        syncPrefsAndWidget();
    }

    private void syncPrefsAndWidget() {
        if (webView == null) return;
        webView.evaluateJavascript(
            "(function(){ return localStorage.getItem('gym_android_widget_v4') || ''; })()",
            value -> {
                try {
                    if (value != null && value.length() > 2) {
                        String unescaped = new JSONObject("{\"v\":" + value + "}").getString("v");
                        if (!unescaped.isEmpty()) {
                            JSONObject obj = new JSONObject(unescaped);
                            SharedPreferences prefs = getSharedPreferences("GymPrefs", MODE_PRIVATE);
                            prefs.edit()
                                .putInt("startMin", obj.optInt("startMin", 990))
                                .putInt("durationMin", obj.optInt("durationMin", 150))
                                .putInt("thirdDay", obj.optInt("thirdDay", 5))
                                .apply();
                        }
                    }
                } catch (Exception ignored) {}
                GymAppWidget.updateAllWidgets(MainActivity.this);
            }
        );
    }
}
