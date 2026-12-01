package com.example.xtv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONObject;
import org.json.JSONTokener;

/**
 * Mi Box (Android TV) için x.com sarmalayıcısı.
 * Kumanda yön tuşları bir fare imlecini hareket ettirir, OK tuşu tıklar.
 * Videolar ve canlı yayınlar tam ekran oynatılır; OK = oynat/duraklat, sol/sağ = ±10 sn.
 */
public class MainActivity extends Activity {

    private static final String HOME_URL = "https://x.com/home";
    // Mobil görünüm hafiftir (Mi Box için varsayılan); masaüstü görünüm menüden seçilir.
    private static final String UA_MOBILE =
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    private static final String UA_DESKTOP =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final long BACK_EXIT_WINDOW_MS = 2000;

    private final Handler ui = new Handler(Looper.getMainLooper());

    private FrameLayout root;
    private WebView web;
    private CursorView cursor;
    private SharedPreferences prefs;

    private WebChromeClient chromeClient;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;

    private float cx, cy;
    private float zoom = 1f;
    private long lastBack;
    private boolean menuOpen;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("xtv", Context.MODE_PRIVATE);
        zoom = prefs.getFloat("zoom", 1f);

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        web = new WebView(this) {
            @Override
            public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
                // Sanal klavye WebView'a bağlanmaz; yazma işini yerel metin kutusu yapar.
                return null;
            }
        };
        setupWebView();
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        cursor = new CursorView(this);
        root.addView(cursor, new FrameLayout.LayoutParams(cursor.sizePx(), cursor.sizePx()));

        setContentView(root);
        hideSystemUi();

        root.post(() -> {
            cx = root.getWidth() / 2f;
            cy = root.getHeight() / 2f;
            cursor.setPosition(cx, cy);
        });

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl(HOME_URL);
        }
    }

    private void setupWebView() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString(prefs.getBoolean("desktop", false) ? UA_DESKTOP : UA_MOBILE);
        WebView.setWebContentsDebuggingEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(false);
        s.setSupportZoom(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.setBackgroundColor(Color.BLACK);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                String scheme = req.getUrl().getScheme();
                // intent:, twitter:, market: gibi uygulama yönlendirmelerini yok say.
                return scheme == null || !(scheme.equals("http") || scheme.equals("https"));
            }

            @Override
            public void onPageStarted(WebView v, String url, Bitmap favicon) {
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (zoom != 1f) applyZoom();
                CookieManager.getInstance().flush();
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                // Render süreci çökerse (bellek azlığı) uygulamayı temiz yeniden başlat.
                recreate();
                return true;
            }
        });

        chromeClient = new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback cb) {
                if (customView != null) {
                    cb.onCustomViewHidden();
                    return;
                }
                customView = view;
                customCallback = cb;
                view.setBackgroundColor(Color.BLACK);
                root.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                cursor.setVisibility(View.GONE);
            }

            @Override
            public void onHideCustomView() {
                if (customView == null) return;
                root.removeView(customView);
                customView = null;
                if (customCallback != null) customCallback.onCustomViewHidden();
                customCallback = null;
                cursor.setVisibility(View.VISIBLE);
            }
        };
        web.setWebChromeClient(chromeClient);
    }

    // ---------------------------------------------------------------- tuş yönetimi

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (menuOpen) {
            releaseKeys();
            return super.dispatchKeyEvent(e);
        }

        int code = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;

        if (code == KeyEvent.KEYCODE_BACK) {
            if (!down) return true;
            handleBack();
            return true;
        }

        if (code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_SETTINGS
                || code == KeyEvent.KEYCODE_TV_CONTENTS_MENU) {
            if (down && e.getRepeatCount() == 0) showMenu();
            return true;
        }

        if (code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || code == KeyEvent.KEYCODE_MEDIA_PLAY
                || code == KeyEvent.KEYCODE_MEDIA_PAUSE) {
            if (down) togglePlayback();
            return true;
        }
        if (code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) {
            if (down) seek(10);
            return true;
        }
        if (code == KeyEvent.KEYCODE_MEDIA_REWIND) {
            if (down) seek(-10);
            return true;
        }

        if (customView != null) return handleFullscreenKey(e, code, down);
        return handleCursorKey(e, code, down);
    }

    private void handleBack() {
        if (customView != null) {
            web.evaluateJavascript(
                    "if(document.fullscreenElement){document.exitFullscreen();}", null);
            // Bazı sayfalar exitFullscreen'e yanıt vermez; garanti için doğrudan kapat.
            ui.postDelayed(() -> {
                if (customView != null) {
                    chromeClient.onHideCustomView();
                }
            }, 300);
            return;
        }
        if (web.canGoBack()) {
            web.goBack();
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastBack < BACK_EXIT_WINDOW_MS) {
            finish();
        } else {
            lastBack = now;
            Toast.makeText(this, "Çıkmak için tekrar Geri'ye basın", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean handleFullscreenKey(KeyEvent e, int code, boolean down) {
        if (!down) return true;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                togglePlayback();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                seek(-10);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                seek(10);
                return true;
            default:
                return true;
        }
    }

    private boolean handleCursorKey(KeyEvent e, int code, boolean down) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                setHeld(code, down);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (down && e.getRepeatCount() == 0) click();
                return true;
            case KeyEvent.KEYCODE_PAGE_UP:
            case KeyEvent.KEYCODE_CHANNEL_UP:
                if (down) scrollAtCursor(-600);
                return true;
            case KeyEvent.KEYCODE_PAGE_DOWN:
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
                if (down) scrollAtCursor(600);
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
    }

    // ---------------------------------------------------------------- imleç

    private boolean heldL, heldR, heldU, heldD, ticking;
    private long heldSince;
    private int tickCount;
    private float scrollAcc;

    private void setHeld(int code, boolean down) {
        if (code == KeyEvent.KEYCODE_DPAD_LEFT) heldL = down;
        else if (code == KeyEvent.KEYCODE_DPAD_RIGHT) heldR = down;
        else if (code == KeyEvent.KEYCODE_DPAD_UP) heldU = down;
        else if (code == KeyEvent.KEYCODE_DPAD_DOWN) heldD = down;
        if ((heldL || heldR || heldU || heldD) && !ticking) {
            ticking = true;
            heldSince = SystemClock.uptimeMillis();
            tickCount = 0;
            ui.post(tick);
        }
    }

    private void releaseKeys() {
        heldL = heldR = heldU = heldD = false;
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!(heldL || heldR || heldU || heldD)) {
                ticking = false;
                return;
            }
            float el = (SystemClock.uptimeMillis() - heldSince) / 1000f;
            float sp = Math.min(5f + el * 30f, 26f);
            float dx = (heldR ? sp : 0f) - (heldL ? sp : 0f);
            float dy = (heldD ? sp : 0f) - (heldU ? sp : 0f);
            moveCursor(dx, dy);
            ui.postDelayed(this, 16);
        }
    };

    private void moveCursor(float dx, float dy) {
        float maxX = root.getWidth() - 2f, maxY = root.getHeight() - 2f;

        // İmleç ekran kenarındayken aynı yöne basmaya devam etmek sayfayı kaydırır.
        if ((dy < 0 && cy <= 0f) || (dy > 0 && cy >= maxY)) {
            scrollAcc += dy * 3f;
            if (++tickCount % 3 == 0) {
                scrollAtCursor(scrollAcc);
                scrollAcc = 0f;
            }
        }

        cx = Math.max(0f, Math.min(maxX, cx + dx));
        cy = Math.max(0f, Math.min(maxY, cy + dy));
        cursor.setPosition(cx, cy);
    }

    private void click() {
        final long downTime = SystemClock.uptimeMillis();
        final float x = cx, y = cy;
        web.requestFocus();
        MotionEvent down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0);
        down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        web.dispatchTouchEvent(down);
        down.recycle();

        ui.postDelayed(() -> {
            MotionEvent up = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(),
                    MotionEvent.ACTION_UP, x, y, 0);
            up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            web.dispatchTouchEvent(up);
            up.recycle();
            ui.postDelayed(() -> checkEditable(false), 350);
        }, 70);
    }

    // ---------------------------------------------------------------- metin girişi

    /** Odaktaki alan düzenlenebilirse yerel metin kutusunu açar. */
    private void checkEditable(final boolean manual) {
        String js = "(function(){var e=document.activeElement;if(!e)return null;"
                + "if(e.isContentEditable)return JSON.stringify({k:'rich',v:'',m:true});"
                + "var g=e.tagName;"
                + "if(g=='TEXTAREA')return JSON.stringify({k:'text',v:e.value,m:true});"
                + "if(g=='INPUT'){var t=(e.type||'text').toLowerCase();"
                + "if(['text','email','password','search','tel','url','number',''].indexOf(t)<0)return null;"
                + "return JSON.stringify({k:t,v:e.value});}return null;})()";
        web.evaluateJavascript(js, result -> {
            try {
                if (result == null || result.equals("null")) {
                    if (manual) {
                        Toast.makeText(this, "Önce bir yazı alanına tıklayın", Toast.LENGTH_SHORT).show();
                    }
                    return;
                }
                Object v = new JSONTokener(result).nextValue();
                JSONObject o = new JSONObject((String) v);
                showTextDialog(o.optString("k"), o.optString("v"), o.optBoolean("m"));
            } catch (Exception ex) {
                if (manual) Toast.makeText(this, "Alan okunamadı", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showTextDialog(String kind, String current, boolean multiline) {
        if (menuOpen) return;
        final EditText input = new EditText(this);
        int type;
        switch (kind) {
            case "password":
                type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
                break;
            case "email":
                type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
                break;
            case "tel":
            case "number":
                type = InputType.TYPE_CLASS_PHONE;
                break;
            default:
                type = InputType.TYPE_CLASS_TEXT;
        }
        if (multiline) type |= InputType.TYPE_TEXT_FLAG_MULTI_LINE;
        input.setInputType(type);
        input.setText(current);
        input.setSelection(input.getText().length());
        input.setTextColor(Color.WHITE);

        menuOpen = true;
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(kind.equals("password") ? "Şifre" : "Metin yaz")
                .setView(input)
                .setPositiveButton("Tamam", (d, w) -> injectText(input.getText().toString(), false))
                .setNeutralButton("Tamam ↵", (d, w) -> injectText(input.getText().toString(), true))
                .setNegativeButton("İptal", null)
                .setOnDismissListener(d -> menuOpen = false)
                .create();
        dlg.getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dlg.show();
        input.requestFocus();
    }

    private void injectText(String text, final boolean pressEnter) {
        String q = JSONObject.quote(text);
        String js = "(function(t){var e=document.activeElement;if(!e)return;e.focus();"
                + "if(e.isContentEditable){document.execCommand('selectAll',false,null);"
                + "document.execCommand('insertText',false,t);return;}"
                + "var p=e.tagName=='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;"
                + "Object.getOwnPropertyDescriptor(p,'value').set.call(e,t);"
                + "e.dispatchEvent(new Event('input',{bubbles:true}));"
                + "e.dispatchEvent(new Event('change',{bubbles:true}));})(" + q + ")";
        web.evaluateJavascript(js, null);
        if (pressEnter) {
            web.requestFocus();
            ui.postDelayed(() -> {
                long t = SystemClock.uptimeMillis();
                web.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0));
                web.dispatchKeyEvent(new KeyEvent(t, t + 40, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER, 0));
            }, 250);
        }
    }

    /** İmlecin altındaki kaydırılabilir kutuyu (yoksa sayfayı) kaydırır. */
    private void scrollAtCursor(float deltaPx) {
        float d = getResources().getDisplayMetrics().density;
        String js = "(function(x,y,dy){var e=document.elementFromPoint(x,y);"
                + "while(e&&e!==document.body&&e!==document.documentElement){"
                + "var s=getComputedStyle(e);"
                + "if((s.overflowY=='auto'||s.overflowY=='scroll')&&e.scrollHeight>e.clientHeight){"
                + "e.scrollTop+=dy;return;}e=e.parentElement;}"
                + "window.scrollBy(0,dy);})(" + (cx / d) + "," + (cy / d) + "," + (deltaPx / d) + ")";
        web.evaluateJavascript(js, null);
    }

    // ---------------------------------------------------------------- video denetimi

    private void togglePlayback() {
        web.evaluateJavascript(
                "(function(){var v=document.fullscreenElement&&document.fullscreenElement.querySelector"
                        + "?document.fullscreenElement.querySelector('video'):null;"
                        + "if(!v){var a=document.querySelectorAll('video');"
                        + "for(var i=0;i<a.length;i++){if(!a[i].paused){v=a[i];break;}}"
                        + "if(!v)v=a[0];}"
                        + "if(v){if(v.paused){v.play();}else{v.pause();}}})()", null);
    }

    private void seek(int seconds) {
        web.evaluateJavascript(
                "(function(){var v=document.fullscreenElement&&document.fullscreenElement.querySelector"
                        + "?document.fullscreenElement.querySelector('video'):null;"
                        + "if(!v){var a=document.querySelectorAll('video');"
                        + "for(var i=0;i<a.length;i++){if(!a[i].paused){v=a[i];break;}}}"
                        + "if(v&&isFinite(v.duration)){v.currentTime=Math.max(0,v.currentTime+(" + seconds + "));}"
                        + "})()", null);
    }

    // ---------------------------------------------------------------- menü

    private void showMenu() {
        final String[] items = {
                "Metin yaz (seçili alana)",
                "Ana sayfa", "Keşfet", "Bildirimler", "Adrese git…",
                "Yakınlaştır (+)", "Uzaklaştır (−)", "Yenile",
                prefs.getBoolean("desktop", false) ? "Mobil görünüme geç (hafif)" : "Masaüstü görünüme geç",
                "Çıkış"
        };
        menuOpen = true;
        new AlertDialog.Builder(this)
                .setTitle("X TV  (yakınlaştırma %" + Math.round(zoom * 100) + ")")
                .setItems(items, (dlg, which) -> {
                    switch (which) {
                        case 0: ui.postDelayed(() -> checkEditable(true), 200); break;
                        case 1: web.loadUrl(HOME_URL); break;
                        case 2: web.loadUrl("https://x.com/explore"); break;
                        case 3: web.loadUrl("https://x.com/notifications"); break;
                        case 4: askUrl(); break;
                        case 5: setZoom(zoom + 0.1f); break;
                        case 6: setZoom(zoom - 0.1f); break;
                        case 7: web.reload(); break;
                        case 8: toggleDesktop(); break;
                        case 9: finish(); break;
                        default: break;
                    }
                })
                .setOnDismissListener(d -> menuOpen = false)
                .show();
    }

    private void toggleDesktop() {
        boolean desktop = !prefs.getBoolean("desktop", false);
        prefs.edit().putBoolean("desktop", desktop).apply();
        web.getSettings().setUserAgentString(desktop ? UA_DESKTOP : UA_MOBILE);
        web.reload();
        Toast.makeText(this, desktop ? "Masaüstü görünüm" : "Mobil görünüm", Toast.LENGTH_SHORT).show();
    }

    private void askUrl() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("https://x.com/i/broadcasts/…");
        menuOpen = true;
        new AlertDialog.Builder(this)
                .setTitle("Adrese git")
                .setView(input)
                .setPositiveButton("Git", (d, w) -> {
                    String u = input.getText().toString().trim();
                    if (u.isEmpty()) return;
                    if (!u.startsWith("http")) u = "https://" + u;
                    Uri uri = Uri.parse(u);
                    String host = uri.getHost();
                    if (host != null && (host.equals("x.com") || host.endsWith(".x.com")
                            || host.equals("twitter.com") || host.endsWith(".twitter.com"))) {
                        web.loadUrl(u);
                    } else {
                        Toast.makeText(this, "Yalnızca x.com adresleri açılır", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("İptal", null)
                .setOnDismissListener(d -> menuOpen = false)
                .show();
    }

    private void setZoom(float z) {
        zoom = Math.max(0.5f, Math.min(2f, z));
        prefs.edit().putFloat("zoom", zoom).apply();
        applyZoom();
        Toast.makeText(this, "Yakınlaştırma %" + Math.round(zoom * 100), Toast.LENGTH_SHORT).show();
    }

    private void applyZoom() {
        web.evaluateJavascript(
                "document.documentElement.style.zoom='" + (zoom == 1f ? "" : String.valueOf(zoom)) + "';", null);
    }

    // ---------------------------------------------------------------- yaşam döngüsü

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onPause() {
        super.onPause();
        releaseKeys();
        CookieManager.getInstance().flush();
        // Arka plana geçince ses/video durur (canlı yayın sesi arkada çalmasın).
        web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            root.removeView(web);
            web.destroy();
        }
        super.onDestroy();
    }
}
