package io.github.adityays1997.toolbox;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.MimeTypeMap;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Personal ToolBox for Android.
 *
 * The web app is bundled in assets/www and served to a WebView under a private https origin,
 * so it behaves exactly like the website (absolute paths, ES modules, wasm, IndexedDB) while
 * never touching the network. The app has no INTERNET permission.
 */
public class MainActivity extends Activity {

    static final String HOST = "appassets.androidplatform.net";
    static final String ORIGIN = "https://" + HOST;
    private static final int FILE_CHOOSER_REQUEST = 41;

    private WebView webView;
    private ValueCallback<Uri[]> pendingFileCallback;
    private String bridgeScript = "";

    private static final Map<String, String> MIME = new HashMap<>();
    static {
        MIME.put("html", "text/html");
        MIME.put("js", "text/javascript");
        MIME.put("mjs", "text/javascript");
        MIME.put("css", "text/css");
        MIME.put("json", "application/json");
        MIME.put("webmanifest", "application/manifest+json");
        MIME.put("wasm", "application/wasm");
        MIME.put("svg", "image/svg+xml");
        MIME.put("png", "image/png");
        MIME.put("jpg", "image/jpeg");
        MIME.put("ico", "image/x-icon");
        MIME.put("woff2", "font/woff2");
        MIME.put("woff", "font/woff");
        MIME.put("ttf", "font/ttf");
        MIME.put("otf", "font/otf");
        MIME.put("gz", "application/gzip");
        MIME.put("txt", "text/plain");
        MIME.put("xml", "application/xml");
        MIME.put("bcmap", "application/octet-stream");
        MIME.put("pfb", "application/octet-stream");
        MIME.put("data", "application/octet-stream");
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        bridgeScript = readAssetText("bridge.js");

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#F4F0FB"));
        setContentView(webView);
        applySystemBarInsets(webView);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setOffscreenPreRaster(true);

        webView.addJavascriptInterface(new DownloadBridge(), "PersonalToolBoxAndroid");
        webView.setWebViewClient(new LocalClient());
        webView.setWebChromeClient(new ChromeClient());

        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(ORIGIN + "/");
        }
    }

    private void applySystemBarInsets(View view) {
        view.setOnApplyWindowInsetsListener((v, insets) -> {
            int types = WindowInsets.Type.systemBars() | WindowInsets.Type.ime() | WindowInsets.Type.displayCutout();
            android.graphics.Insets i = insets.getInsets(types);
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return WindowInsets.CONSUMED;
        });
    }

    private void handleBack() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            finish();
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        handleBack();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) webView.saveState(outState);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    // ---------------------------------------------------------------- local "server"

    private final class LocalClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri url = request.getUrl();
            if (!HOST.equals(url.getHost())) {
                // Nothing outside the bundled app is ever fetched.
                return notFound();
            }
            return serveAsset(url.getPath());
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            Uri url = request.getUrl();
            if (HOST.equals(url.getHost())) return false;
            // mailto:, tel: and outside links open in the matching app, if there is one.
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, url));
            } catch (ActivityNotFoundException ignored) {
                // No app can handle it: ignore.
            }
            return true;
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            if (!bridgeScript.isEmpty()) view.evaluateJavascript(bridgeScript, null);
        }
    }

    private WebResourceResponse serveAsset(String rawPath) {
        String path = rawPath == null ? "" : rawPath;
        while (path.startsWith("/")) path = path.substring(1);
        if (path.equals("sw.js")) return notFound(); // the APK already holds every file
        if (path.isEmpty() || path.endsWith("/")) path = path + "index.html";

        InputStream in = openAsset(path);
        if (in == null) {
            String ext = extension(path);
            // Single-page app: any route without a file extension gets the app shell.
            if (ext.isEmpty() || ext.equals("html")) {
                path = "index.html";
                in = openAsset(path);
            }
        }
        if (in == null) return notFound();

        Map<String, String> headers = new HashMap<>();
        headers.put("Access-Control-Allow-Origin", "*");
        headers.put("Cross-Origin-Resource-Policy", "cross-origin");
        headers.put("Cache-Control", "no-cache");
        String mime = mimeFor(path);
        String encoding = mime.startsWith("text/") || mime.endsWith("json") || mime.endsWith("javascript") ? "utf-8" : null;
        return new WebResourceResponse(mime, encoding, 200, "OK", headers, in);
    }

    private InputStream openAsset(String path) {
        try {
            return getAssets().open("www/" + path, android.content.res.AssetManager.ACCESS_STREAMING);
        } catch (IOException e) {
            return null;
        }
    }

    private static WebResourceResponse notFound() {
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
                new HashMap<>(), new ByteArrayInputStream(new byte[0]));
    }

    private static String extension(String path) {
        int slash = path.lastIndexOf('/');
        int dot = path.lastIndexOf('.');
        return dot > slash ? path.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    private static String mimeFor(String path) {
        String ext = extension(path);
        String m = MIME.get(ext);
        if (m != null) return m;
        m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return m != null ? m : "application/octet-stream";
    }

    private String readAssetText(String name) {
        try (InputStream in = getAssets().open(name)) {
            byte[] buf = new byte[in.available()];
            int off = 0;
            while (off < buf.length) {
                int r = in.read(buf, off, buf.length - off);
                if (r < 0) break;
                off += r;
            }
            return new String(buf, 0, off, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    // ---------------------------------------------------------------- file picker

    private final class ChromeClient extends WebChromeClient {
        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
            if (pendingFileCallback != null) pendingFileCallback.onReceiveValue(null);
            pendingFileCallback = callback;
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            String[] accept = params.getAcceptTypes();
            String[] mimes = toMimeTypes(accept);
            if (mimes.length == 1) {
                intent.setType(mimes[0]);
            } else {
                intent.setType("*/*");
                if (mimes.length > 1) intent.putExtra(Intent.EXTRA_MIME_TYPES, mimes);
            }
            if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            }
            try {
                startActivityForResult(intent, FILE_CHOOSER_REQUEST);
            } catch (ActivityNotFoundException e) {
                pendingFileCallback = null;
                return false;
            }
            return true;
        }

        @Override
        public void onPermissionRequest(PermissionRequest request) {
            // Camera and microphone are not used by the offline app.
            request.deny();
        }
    }

    /** Turns an accept list like ".pdf,image/*" into MIME types; unknown extensions widen to any file. */
    private static String[] toMimeTypes(String[] accept) {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        if (accept != null) {
            for (String group : accept) {
                if (group == null) continue;
                for (String raw : group.split(",")) {
                    String a = raw.trim().toLowerCase(Locale.ROOT);
                    if (a.isEmpty()) continue;
                    if (a.contains("/")) {
                        out.add(a);
                    } else if (a.startsWith(".")) {
                        String m = MIME.get(a.substring(1));
                        if (m == null) m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(a.substring(1));
                        if (m == null) return new String[0];
                        out.add(m);
                    }
                }
            }
        }
        return out.toArray(new String[0]);
    }

    @SuppressWarnings("deprecation")
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != FILE_CHOOSER_REQUEST || pendingFileCallback == null) return;
        Uri[] result = null;
        if (resultCode == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                int n = data.getClipData().getItemCount();
                result = new Uri[n];
                for (int i = 0; i < n; i++) result[i] = data.getClipData().getItemAt(i).getUri();
            } else if (data.getData() != null) {
                result = new Uri[] { data.getData() };
            }
        }
        pendingFileCallback.onReceiveValue(result);
        pendingFileCallback = null;
    }

    // ---------------------------------------------------------------- downloads

    /** Receives files the web app "downloads" (in base64 chunks) and saves them to Downloads. */
    final class DownloadBridge {
        private final Map<String, OutputStream> open = new HashMap<>();
        private final Map<String, Uri> uris = new HashMap<>();
        private final Map<String, String> names = new HashMap<>();

        @JavascriptInterface
        public boolean begin(String id, String fileName, String mime) {
            try {
                String name = safeName(fileName);
                String type = (mime == null || mime.isEmpty()) ? mimeFor(name) : mime.split(";")[0].trim();
                ContentValues v = new ContentValues();
                v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                v.put(MediaStore.Downloads.MIME_TYPE, type);
                v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Personal ToolBox");
                v.put(MediaStore.Downloads.IS_PENDING, 1);
                ContentResolver cr = getContentResolver();
                Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (uri == null) return false;
                OutputStream os = cr.openOutputStream(uri);
                if (os == null) return false;
                open.put(id, os);
                uris.put(id, uri);
                names.put(id, name);
                return true;
            } catch (Exception e) {
                toast("Could not save the file");
                return false;
            }
        }

        @JavascriptInterface
        public boolean chunk(String id, String base64) {
            OutputStream os = open.get(id);
            if (os == null) return false;
            try {
                os.write(Base64.decode(base64, Base64.DEFAULT));
                return true;
            } catch (Exception e) {
                abort(id);
                toast("Could not save the file");
                return false;
            }
        }

        @JavascriptInterface
        public boolean end(String id) {
            OutputStream os = open.remove(id);
            Uri uri = uris.remove(id);
            String name = names.remove(id);
            if (os == null || uri == null) return false;
            try {
                os.close();
                ContentValues v = new ContentValues();
                v.put(MediaStore.Downloads.IS_PENDING, 0);
                getContentResolver().update(uri, v, null, null);
                toast("Saved to Downloads/Personal ToolBox/" + name);
                return true;
            } catch (Exception e) {
                toast("Could not save the file");
                return false;
            }
        }

        @JavascriptInterface
        public void abort(String id) {
            OutputStream os = open.remove(id);
            Uri uri = uris.remove(id);
            names.remove(id);
            try { if (os != null) os.close(); } catch (IOException ignored) { }
            if (uri != null) getContentResolver().delete(uri, null, null);
        }
    }

    private static String safeName(String name) {
        String n = name == null ? "" : name.replaceAll("[\\\\/:*?\"<>|\\u0000-\\u001f]", "_").trim();
        if (n.isEmpty() || n.equals(".") || n.equals("..")) n = "download";
        return n.length() > 150 ? n.substring(n.length() - 150) : n;
    }

    private void toast(String msg) {
        runOnUiThread(() -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
    }
}
