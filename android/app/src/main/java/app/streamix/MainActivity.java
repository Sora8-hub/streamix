package app.streamix;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private static final int PICK = 1, REQ_PERM = 2;
    private PermissionRequest pendingPerm;
    private WebView w;
    private ValueCallback<Uri[]> filePicker;
    private String siteUrl, siteHost;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        siteUrl = getString(R.string.site_url);
        siteHost = Uri.parse(siteUrl).getHost();
        getWindow().setStatusBarColor(Color.parseColor("#14101F"));
        getWindow().setNavigationBarColor(Color.parseColor("#14101F"));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        w = new WebView(this);
        w.setBackgroundColor(Color.parseColor("#14101F"));
        setContentView(w);

        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString(s.getUserAgentString() + " StreaMixApp/1.0");
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(w, true);

        w.addJavascriptInterface(new Object() {
            @JavascriptInterface public void retry() { runOnUiThread(() -> w.loadUrl(siteUrl)); }
        }, "Android");

        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String sc = u.getScheme() == null ? "" : u.getScheme();
                String h = u.getHost() == null ? "" : u.getHost();
                if (sc.equals("file") || sc.equals("about") || h.equals(siteHost)
                        || h.endsWith("base44.app") || h.endsWith("base44.com")) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) {}
                return true;
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) v.loadUrl("file:///android_asset/offline.html");
            }
        });

        w.setWebChromeClient(new WebChromeClient() {
            // Камера и микрофон для эфира: только для нашего сайта
            @Override
            public void onPermissionRequest(final PermissionRequest req) {
                runOnUiThread(() -> {
                    String h = req.getOrigin() == null || req.getOrigin().getHost() == null ? "" : req.getOrigin().getHost();
                    if (!h.equals(siteHost)) { req.deny(); return; }
                    java.util.ArrayList<String> need = new java.util.ArrayList<>();
                    for (String r : req.getResources()) {
                        if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)
                                && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
                            need.add(Manifest.permission.CAMERA);
                        if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)
                                && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                            need.add(Manifest.permission.RECORD_AUDIO);
                    }
                    if (need.isEmpty()) { req.grant(req.getResources()); return; }
                    pendingPerm = req;
                    requestPermissions(need.toArray(new String[0]), REQ_PERM);
                });
            }

            @Override
            public void onPermissionRequestCanceled(PermissionRequest r) { if (pendingPerm == r) pendingPerm = null; }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (filePicker != null) filePicker.onReceiveValue(null);
                filePicker = cb;
                try { startActivityForResult(p.createIntent(), PICK); }
                catch (Exception e) { filePicker = null; return false; }
                return true;
            }
        });

        if (b != null) w.restoreState(b); else w.loadUrl(siteUrl);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == PICK && filePicker != null) {
            filePicker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            filePicker = null;
        } else super.onActivityResult(req, res, data);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code == REQ_PERM && pendingPerm != null) {
            boolean all = res.length > 0;
            for (int r : res) if (r != PackageManager.PERMISSION_GRANTED) all = false;
            if (all) pendingPerm.grant(pendingPerm.getResources()); else pendingPerm.deny();
            pendingPerm = null;
        } else super.onRequestPermissionsResult(code, perms, res);
    }

    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); w.saveState(out); }
    @Override public void onBackPressed() { if (w.canGoBack()) w.goBack(); else super.onBackPressed(); }
    @Override protected void onPause() { super.onPause(); w.onPause(); }
    @Override protected void onResume() { super.onResume(); w.onResume(); }
}
