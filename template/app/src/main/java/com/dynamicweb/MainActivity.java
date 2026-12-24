package com.dynamicweb;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.net.http.SslError;
import android.webkit.SslErrorHandler;
import android.webkit.WebResourceError;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import java.nio.charset.StandardCharsets;

public class MainActivity extends AppCompatActivity {
    private static final int REQ_NOTIF_PERM = 101;
    private static final int REQ_FILE_CHOOSER = 102;

    private WebView webView;
    private String homeUrl;
    private ValueCallback<Uri[]> filePathCallback;
    private boolean barExpanded = false;
    private LinearLayout controlBar;
    private TextView togglePill;

    private final BroadcastReceiver mediaCmdReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String cmd = intent.getStringExtra(MediaPlaybackService.EXTRA_CMD);
            long posMs = intent.getLongExtra(MediaPlaybackService.EXTRA_POS_MS, 0L);
            if (cmd == null || webView == null) return;
            String js;
            switch (cmd) {
                case "play":
                    js = "document.querySelectorAll('audio,video').forEach(m=>{try{m.play();}catch(e){}});";
                    break;
                case "pause":
                    js = "document.querySelectorAll('audio,video').forEach(m=>{try{m.pause();}catch(e){}});";
                    break;
                case "seek":
                    double sec = posMs / 1000.0;
                    js = "document.querySelectorAll('audio,video').forEach(m=>{try{if(!m.paused||m.readyState>0){m.currentTime=" + sec + ";}}catch(e){}});";
                    break;
                case "rewind":
                    js = "document.querySelectorAll('audio,video').forEach(m=>{try{m.currentTime=Math.max(0,(m.currentTime||0)-10);}catch(e){}});";
                    break;
                case "forward":
                    js = "document.querySelectorAll('audio,video').forEach(m=>{try{const d=isFinite(m.duration)?m.duration:1e9;m.currentTime=Math.min(d,(m.currentTime||0)+10);}catch(e){}});";
                    break;
                case "stop":
                    js = "document.querySelectorAll('audio,video').forEach(m=>{try{m.pause();m.currentTime=0;}catch(e){}});";
                    break;
                default:
                    return;
            }
            webView.post(() -> webView.evaluateJavascript(js, null));
        }
    };

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppNotificationHelper.createChannels(this);

        homeUrl = new String(Base64.decode(BuildConfig.TARGET_URL_B64, Base64.DEFAULT), StandardCharsets.UTF_8).trim();

        FrameLayout root = new FrameLayout(this);
        root.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        webView = new WebView(this) {
            @Override
            protected void onWindowVisibilityChanged(int visibility) {
                if (BuildConfig.ENABLE_AUDIO && visibility != View.VISIBLE) {
                    // Keep WebView audio alive when minimized / screen locked
                    super.onWindowVisibilityChanged(View.VISIBLE);
                } else {
                    super.onWindowVisibilityChanged(visibility);
                }
            }
        };
        webView.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(webView);

        if (BuildConfig.ENABLE_COLLAPSE_BTN) {
            addCollapsibleControlBar(root);
        }

        setContentView(root);
        configureWebView();

        if (BuildConfig.ENABLE_NOTIFICATIONS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF_PERM);
            }
        }

        IntentFilter filter = new IntentFilter(MediaPlaybackService.BROADCAST_MEDIA_CMD);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(mediaCmdReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(mediaCmdReceiver, filter);
        }

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack();
                } else {
                    finish();
                }
            }
        });

        webView.loadUrl(homeUrl);
    }

    private void addCollapsibleControlBar(FrameLayout root) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.START;
        lp.setMargins(28, 28, 28, 40);
        container.setLayoutParams(lp);

        int darkCol = ContextCompat.getColor(this, R.color.brand_dark);
        int accentCol = ContextCompat.getColor(this, R.color.brand_accent);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor((0xE6 << 24) | (darkCol & 0x00FFFFFF));
        bg.setCornerRadius(60f);
        bg.setStroke(2, (0x66 << 24) | (accentCol & 0x00FFFFFF));
        container.setBackground(bg);
        container.setPadding(12, 8, 12, 8);

        togglePill = makeBarButton("⋮");
        togglePill.setOnClickListener(v -> {
            barExpanded = !barExpanded;
            controlBar.setVisibility(barExpanded ? View.VISIBLE : View.GONE);
            togglePill.setText(barExpanded ? "✕" : "⋮");
        });

        controlBar = new LinearLayout(this);
        controlBar.setOrientation(LinearLayout.HORIZONTAL);
        controlBar.setVisibility(View.GONE);

        TextView btnBack = makeBarButton("→");
        btnBack.setOnClickListener(v -> { if (webView.canGoBack()) webView.goBack(); });

        TextView btnReload = makeBarButton("↻");
        btnReload.setOnClickListener(v -> webView.reload());

        TextView btnHome = makeBarButton("⌂");
        btnHome.setOnClickListener(v -> webView.loadUrl(homeUrl));

        controlBar.addView(btnBack);
        controlBar.addView(btnReload);
        controlBar.addView(btnHome);

        container.addView(togglePill);
        container.addView(controlBar);
        root.addView(container);
    }

    private TextView makeBarButton(String label) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(18f);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(24, 12, 24, 12);
        return tv;
    }

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    private void configureWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        // Remove "; wv" marker so websites/CDNs do not block WebView or strip CSS
        String ua = settings.getUserAgentString();
        if (ua != null) {
            settings.setUserAgentString(ua.replace("; wv", "").replace(" wv)", ")"));
        }

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme();
                if ("http".equals(scheme) || "https".equals(scheme)) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                } catch (Exception e) {
                    return true;
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                injectBridgeScript();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request != null && request.isForMainFrame()) {
                    String desc = (error != null && error.getDescription() != null) ? error.getDescription().toString() : "שגיאת חיבור";
                    String safeUrl = homeUrl.replace("'", "");
                    String html = "<!DOCTYPE html><html lang='he' dir='rtl'><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width,initial-scale=1'>"
                            + "<style>body{font-family:system-ui,sans-serif;background:#0f172a;color:#f1f5f9;display:flex;flex-direction:column;align-items:center;justify-content:center;min-height:100vh;margin:0;padding:24px;text-align:center;}"
                            + ".box{background:#1e293b;border-radius:16px;padding:24px;max-width:340px;width:100%;}"
                            + "h2{margin:0 0 8px;font-size:1.2rem;}p{color:#94a3b8;font-size:0.9rem;word-break:break-all;}"
                            + "button{margin-top:14px;background:#38bdf8;color:#0f172a;border:none;border-radius:10px;padding:10px 22px;font-size:1rem;font-weight:700;cursor:pointer;}</style></head>"
                            + "<body><div class='box'><h2>לא ניתן לטעון את האתר</h2><p>" + desc + "</p><p dir='ltr'>" + safeUrl + "</p>"
                            + "<button onclick=\"location.href='" + safeUrl + "'\">נסה שוב</button></div></body></html>";
                    view.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                request.grant(request.getResources());
            }

            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), REQ_FILE_CHOOSER);
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }
        });
    }

    private void injectBridgeScript() {
        String js = "(function(){"
                + "if(window.__androidBridgeInjected) return; window.__androidBridgeInjected = true;"
                + (BuildConfig.ENABLE_NOTIFICATIONS
                    ? "try{ const OrigNotif = window.Notification; "
                      + "window.Notification = function(title, opts){ "
                      + "  try{ AndroidBridge.showNotification(String(title||''), String((opts&&opts.body)||'')); }catch(e){} "
                      + "  return OrigNotif ? new OrigNotif(title, opts) : {close:function(){}}; "
                      + "}; window.Notification.permission = 'granted'; "
                      + "window.Notification.requestPermission = function(){ return Promise.resolve('granted'); }; }catch(e){}"
                    : "")
                + (BuildConfig.ENABLE_AUDIO
                    ? "let __lastPosReport = 0;"
                      + "function reportMedia(el, state){"
                      + "  let t = document.title || '';"
                      + "  let a = '';"
                      + "  if(navigator.mediaSession && navigator.mediaSession.metadata){"
                      + "    t = navigator.mediaSession.metadata.title || t;"
                      + "    a = navigator.mediaSession.metadata.artist || '';"
                      + "  }"
                      + "  let posMs = (el && isFinite(el.currentTime)) ? Math.round(el.currentTime * 1000) : 0;"
                      + "  let durMs = (el && isFinite(el.duration) && el.duration > 0) ? Math.round(el.duration * 1000) : -1;"
                      + "  try{ AndroidBridge.updateMediaState(t, a, state, posMs, durMs); }catch(e){}"
                      + "}"
                      + "function isMedia(el){ return el && (el.tagName==='AUDIO' || el.tagName==='VIDEO'); }"
                      + "document.addEventListener('play', function(e){ if(isMedia(e.target)) reportMedia(e.target, true); }, true);"
                      + "document.addEventListener('pause', function(e){ if(isMedia(e.target)) reportMedia(e.target, false); }, true);"
                      + "document.addEventListener('ended', function(e){ if(isMedia(e.target)) reportMedia(e.target, false); }, true);"
                      + "document.addEventListener('loadedmetadata', function(e){ if(isMedia(e.target) && !e.target.paused) reportMedia(e.target, true); }, true);"
                      + "document.addEventListener('durationchange', function(e){ if(isMedia(e.target) && !e.target.paused) reportMedia(e.target, true); }, true);"
                      + "document.addEventListener('seeked', function(e){ if(isMedia(e.target)) reportMedia(e.target, !e.target.paused); }, true);"
                      + "document.addEventListener('timeupdate', function(e){ if(isMedia(e.target) && !e.target.paused){ const now = Date.now(); if(now - __lastPosReport > 1500){ __lastPosReport = now; reportMedia(e.target, true); } } }, true);"
                    : "")
                + "})();";
        webView.evaluateJavascript(js, null);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER && filePathCallback != null) {
            Uri[] results = (resultCode == RESULT_OK && data != null && data.getData() != null)
                    ? new Uri[]{data.getData()} : null;
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(mediaCmdReceiver); } catch (Exception ignored) {}
        if (BuildConfig.ENABLE_AUDIO) {
            stopService(new Intent(this, MediaPlaybackService.class));
        }
        if (webView != null) webView.destroy();
        super.onDestroy();
    }

    public class AndroidBridge {
        @JavascriptInterface
        public void showNotification(String title, String body) {
            runOnUiThread(() -> AppNotificationHelper.showWebNotification(MainActivity.this, title, body));
        }

        @JavascriptInterface
        public void updateMediaState(String title, String artist, boolean isPlaying, long posMs, long durationMs) {
            if (!BuildConfig.ENABLE_AUDIO) return;
            Intent serviceIntent = new Intent(MainActivity.this, MediaPlaybackService.class);
            serviceIntent.setAction(MediaPlaybackService.ACTION_UPDATE);
            serviceIntent.putExtra(MediaPlaybackService.EXTRA_TITLE, title);
            serviceIntent.putExtra(MediaPlaybackService.EXTRA_ARTIST, artist);
            serviceIntent.putExtra(MediaPlaybackService.EXTRA_IS_PLAYING, isPlaying);
            serviceIntent.putExtra(MediaPlaybackService.EXTRA_POS_MS, posMs);
            serviceIntent.putExtra(MediaPlaybackService.EXTRA_DURATION_MS, durationMs);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(MainActivity.this, serviceIntent);
            } else {
                startService(serviceIntent);
            }
        }
    }
}
