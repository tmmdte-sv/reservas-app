package com.textilesmm.reservas;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Message;
import android.util.Base64;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;

public class MainActivity extends Activity {

    static final String URL = "https://tmmdte-sv.github.io/reservas/";
    static final int REQ_ARCHIVO = 1, REQ_CAMARA = 2;

    WebView w;
    ValueCallback<Uri[]> pendiente;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.parseColor("#4f6bed"));
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMARA);
        }

        w = new WebView(this);
        setContentView(w);

        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setAllowFileAccess(false);
        s.setUserAgentString(s.getUserAgentString() + " ReservasMMApp");

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(w, true);

        w.addJavascriptInterface(new Puente(), "TMMAPP");

        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String h = u.getHost() == null ? "" : u.getHost();
                if (h.endsWith("github.io") || h.endsWith("google.com") || h.endsWith("googleusercontent.com")) {
                    return false;
                }
                abrirFuera(u);
                return true;
            }
        });

        w.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onCreateWindow(WebView v, boolean dialog, boolean gesto, Message m) {
                WebView t = new WebView(MainActivity.this);
                t.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView x, WebResourceRequest r) {
                        abrirFuera(r.getUrl());
                        return true;
                    }
                    @Override
                    public void onPageStarted(WebView x, String url, android.graphics.Bitmap f) {
                        if (url != null && !url.equals("about:blank")) {
                            x.stopLoading();
                            abrirFuera(Uri.parse(url));
                        }
                    }
                });
                WebView.WebViewTransport tr = (WebView.WebViewTransport) m.obj;
                tr.setWebView(t);
                m.sendToTarget();
                return true;
            }

            @Override
            public void onPermissionRequest(final PermissionRequest r) {
                runOnUiThread(new Runnable() {
                    public void run() { r.grant(r.getResources()); }
                });
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (pendiente != null) pendiente.onReceiveValue(null);
                pendiente = cb;
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("image/*");
                    if (p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    }
                    startActivityForResult(Intent.createChooser(i, "Elegir fotos"), REQ_ARCHIVO);
                } catch (Exception e) {
                    pendiente = null;
                    cb.onReceiveValue(null);
                    Toast.makeText(MainActivity.this, "No se pudo abrir la galería: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
                return true;
            }
        });

        if (b == null) w.loadUrl(URL);
        else w.restoreState(b);
    }

    @Override
    protected void onSaveInstanceState(Bundle o) {
        super.onSaveInstanceState(o);
        w.saveState(o);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent d) {
        super.onActivityResult(req, res, d);
        if (req == REQ_ARCHIVO && pendiente != null) {
            Uri[] r = null;
            try {
                r = WebChromeClient.FileChooserParams.parseResult(res, d);
                if (r == null && res == RESULT_OK && d != null) {
                    if (d.getClipData() != null) {
                        r = new Uri[d.getClipData().getItemCount()];
                        for (int k = 0; k < r.length; k++) r[k] = d.getClipData().getItemAt(k).getUri();
                    } else if (d.getData() != null) {
                        r = new Uri[]{d.getData()};
                    }
                }
            } catch (Exception e) {
                Toast.makeText(this, "No se pudieron leer las fotos: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
            pendiente.onReceiveValue(r);
            pendiente = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (w.canGoBack()) w.goBack();
        else super.onBackPressed();
    }

    void abrirFuera(Uri u) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, u));
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo abrir el enlace", Toast.LENGTH_SHORT).show();
        }
    }

    /** Lo que la pagina puede llamar: TMMAPP.compartir(json) */
    class Puente {
        @JavascriptInterface
        public void compartir(final String json) {
            new Thread(new Runnable() {
                public void run() { compartirFotos(json); }
            }).start();
        }
    }

    void compartirFotos(String json) {
        try {
            JSONObject o = new JSONObject(json);
            String texto = o.optString("text", "");
            JSONArray fs = o.getJSONArray("files");
            File dir = new File(getCacheDir(), "share");
            dir.mkdirs();
            File[] viejos = dir.listFiles();
            if (viejos != null) for (File f : viejos) f.delete();

            ArrayList<Uri> uris = new ArrayList<Uri>();
            for (int i = 0; i < fs.length(); i++) {
                JSONObject f = fs.getJSONObject(i);
                String n = f.optString("n", "foto.jpg").replaceAll("[^A-Za-z0-9._-]", "_");
                File t = new File(dir, (i + 1) + "_" + n);
                FileOutputStream os = new FileOutputStream(t);
                os.write(Base64.decode(f.getString("b"), Base64.DEFAULT));
                os.close();
                uris.add(Uri.parse("content://" + getPackageName() + ".fotos/" + Uri.encode(t.getName())));
            }
            if (uris.isEmpty()) return;

            final Intent it = new Intent(Intent.ACTION_SEND_MULTIPLE);
            it.setType("image/*");
            it.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            it.putExtra(Intent.EXTRA_TEXT, texto);
            it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ClipData cd = ClipData.newRawUri("fotos", uris.get(0));
            for (int i = 1; i < uris.size(); i++) cd.addItem(new ClipData.Item(uris.get(i)));
            it.setClipData(cd);

            runOnUiThread(new Runnable() {
                public void run() {
                    startActivity(Intent.createChooser(it, "Enviar catálogo"));
                }
            });
        } catch (final Exception e) {
            runOnUiThread(new Runnable() {
                public void run() {
                    Toast.makeText(MainActivity.this, "No se pudo compartir: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        }
    }
}
