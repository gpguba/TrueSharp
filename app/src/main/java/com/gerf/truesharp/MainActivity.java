package com.gerf.truesharp;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * TrueSharp: the whole app is assets/index.html (restoration engine + UI).
 * This activity serves it from a private https origin (so its background worker
 * and storage behave as in a browser) and adds native file picking, saving,
 * sharing, and "Share to / Open with TrueSharp".
 */
public class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String BASE = "https://" + HOST + "/";
    private static final int REQ_PICK = 1, REQ_SAVE = 2;

    private WebView web;
    private ValueCallback<Uri[]> pickCallback;
    private volatile Uri sharedUri;
    private volatile String sharedType = "";
    private int sharedSeq = 0;
    private boolean pageReady = false;
    private byte[] pendingSave;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(0xFF00463C);
        getWindow().setNavigationBarColor(0xFF00463C);

        web = new WebView(this);
        web.setBackgroundColor(0xFF00463C);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        web.addJavascriptInterface(new Bridge(), "TrueSharpAndroid");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (!HOST.equals(u.getHost())) return null;
                String path = u.getPath() == null ? "/" : u.getPath();
                try {
                    if (path.startsWith("/shared/")) {
                        Uri src = sharedUri;
                        if (src == null) return notFound();
                        InputStream in = getContentResolver().openInputStream(src);
                        return ok(sharedType.isEmpty() ? "application/octet-stream" : sharedType, null, in);
                    }
                    String asset = path.equals("/") ? "index.html" : path.substring(1);
                    return ok(mimeOf(asset), asset.endsWith(".html") ? "utf-8" : null, getAssets().open(asset));
                } catch (Exception e) {
                    return notFound();
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pageReady = true;
                deliverShared();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (pickCallback != null) pickCallback.onReceiveValue(null);
                pickCallback = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
                try {
                    startActivityForResult(Intent.createChooser(i, "Open photo or video"), REQ_PICK);
                } catch (Exception e) {
                    pickCallback = null;
                    cb.onReceiveValue(null);
                }
                return true;
            }
        });

        setContentView(web);
        handleIntent(getIntent());
        web.loadUrl(BASE + "index.html");
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @SuppressWarnings("deprecation")
    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        Uri u = null;
        if (Intent.ACTION_SEND.equals(action)) {
            Object o = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (o instanceof Uri) u = (Uri) o;
        } else if (Intent.ACTION_VIEW.equals(action)) {
            u = intent.getData();
        }
        if (u == null) return;
        String type = intent.getType();
        if (type == null || type.endsWith("/*")) type = getContentResolver().getType(u);
        sharedType = type == null ? "" : type;
        sharedUri = u;
        sharedSeq++;
        deliverShared();
    }

    private void deliverShared() {
        if (!pageReady || sharedUri == null) return;
        String js = "window.TrueSharpOpenUrl && window.TrueSharpOpenUrl('" + BASE + "shared/" + sharedSeq
                + "','" + sharedType.replace("'", "") + "','shared')";
        web.evaluateJavascript(js, null);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK) {
            if (pickCallback != null) {
                pickCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
                pickCallback = null;
            }
        } else if (requestCode == REQ_SAVE) {
            byte[] bytes = pendingSave;
            pendingSave = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null && bytes != null) {
                try (OutputStream os = getContentResolver().openOutputStream(data.getData())) {
                    os.write(bytes);
                    toast("Saved.");
                } catch (Exception e) {
                    toast("Could not save the image.");
                }
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    // ---------- native helpers ----------

    /** Saves a PNG into Pictures/TrueSharp (Android 10+). Returns its content Uri. */
    private Uri savePicture(byte[] bytes, String name) throws IOException {
        ContentResolver cr = getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        v.put(MediaStore.MediaColumns.MIME_TYPE, "image/png");
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/TrueSharp");
        v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        if (uri == null) throw new IOException("insert failed");
        try (OutputStream os = cr.openOutputStream(uri)) {
            if (os == null) throw new IOException("no stream");
            os.write(bytes);
        }
        v.clear();
        v.put(MediaStore.MediaColumns.IS_PENDING, 0);
        cr.update(uri, v, null, null);
        return uri;
    }

    private class Bridge {
        @JavascriptInterface
        public String saveImage(String b64, String name) {
            byte[] bytes;
            try { bytes = Base64.decode(b64, Base64.DEFAULT); } catch (Exception e) { return "Could not read the image."; }
            if (Build.VERSION.SDK_INT >= 29) {
                try {
                    savePicture(bytes, name);
                    return "Saved to Pictures/TrueSharp as " + name + ".";
                } catch (Exception e) {
                    return "Could not save the image.";
                }
            }
            // Older Android: let the person pick where to save it
            pendingSave = bytes;
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/png");
                i.putExtra(Intent.EXTRA_TITLE, name);
                try { startActivityForResult(i, REQ_SAVE); } catch (Exception e) { toast("Could not open the save dialog."); }
            });
            return "Choose where to save the image.";
        }

        @JavascriptInterface
        public boolean canShare() {
            return Build.VERSION.SDK_INT >= 29;
        }

        @JavascriptInterface
        public void shareImage(String b64, String name) {
            if (Build.VERSION.SDK_INT < 29) return;
            try {
                Uri uri = savePicture(Base64.decode(b64, Base64.DEFAULT), name);
                Intent s = new Intent(Intent.ACTION_SEND);
                s.setType("image/png");
                s.putExtra(Intent.EXTRA_STREAM, uri);
                s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                runOnUiThread(() -> startActivity(Intent.createChooser(s, "Share sharpened image")));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Could not share the image."));
            }
        }
    }

    private void toast(String m) {
        Toast.makeText(this, m, Toast.LENGTH_SHORT).show();
    }

    private static WebResourceResponse ok(String mime, String enc, InputStream in) {
        Map<String, String> h = new HashMap<>();
        h.put("Cache-Control", "no-store");
        return new WebResourceResponse(mime, enc, 200, "OK", h, in);
    }

    private static WebResourceResponse notFound() {
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", new HashMap<>(),
                new ByteArrayInputStream(new byte[0]));
    }

    private static String mimeOf(String f) {
        if (f.endsWith(".html")) return "text/html";
        if (f.endsWith(".js") || f.endsWith(".mjs")) return "text/javascript";
        if (f.endsWith(".wasm")) return "application/wasm";
        if (f.endsWith(".css")) return "text/css";
        if (f.endsWith(".json")) return "application/json";
        if (f.endsWith(".png")) return "image/png";
        if (f.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }
}
