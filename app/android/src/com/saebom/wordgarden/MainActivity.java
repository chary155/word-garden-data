package com.saebom.wordgarden;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.webkit.JsResult;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** A small shell around the word garden page: it shows the page, keeps its saved data, and fetches newer versions of the page from GitHub. */
public class MainActivity extends Activity {
    static final String BASE = "https://saebom.wordgarden/";
    static final String UPDATE_URL = "https://api.github.com/repos/chary155/word-garden-data/contents/app/web/app.html?ref=main";
    static final int FILE_REQ = 7;

    WebView web;
    ValueCallback<Uri[]> fileCb;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                if (url.startsWith(BASE)) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception e) { }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onJsAlert(WebView v, String url, String msg, final JsResult r) {
                new AlertDialog.Builder(MainActivity.this).setMessage(msg).setCancelable(false)
                    .setPositiveButton("확인", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { r.confirm(); } }).show();
                return true;
            }
            @Override
            public boolean onJsConfirm(WebView v, String url, String msg, final JsResult r) {
                new AlertDialog.Builder(MainActivity.this).setMessage(msg).setCancelable(false)
                    .setPositiveButton("네", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { r.confirm(); } })
                    .setNegativeButton("아니요", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { r.cancel(); } }).show();
                return true;
            }
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    startActivityForResult(Intent.createChooser(i, "파일 선택"), FILE_REQ);
                } catch (Exception e) {
                    fileCb = null;
                    return false;
                }
                return true;
            }
        });
        loadApp();
        checkUpdate(false);
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        if (req == FILE_REQ && fileCb != null) {
            Uri[] r = null;
            if (result == RESULT_OK && data != null && data.getData() != null) r = new Uri[]{data.getData()};
            fileCb.onReceiveValue(r);
            fileCb = null;
            return;
        }
        super.onActivityResult(req, result, data);
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        if (req == 2 && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED)
            web.evaluateJavascript("window.onBackupPerm&&window.onBackupPerm()", null);
    }

    static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }

    /** The version string written in the page's app-version meta tag. */
    static String ver(String h) {
        String key = "name=\"app-version\" content=\"";
        int i = h.indexOf(key);
        if (i < 0) return "";
        i += key.length();
        int j = h.indexOf('"', i);
        return j > i ? h.substring(i, j) : "";
    }

    /** The newer of the page bundled in the app and the page downloaded later. */
    String currentHtml() {
        try {
            String asset = readAll(getAssets().open("app.html"));
            File f = new File(getFilesDir(), "app.html");
            if (f.exists()) {
                String dl = readAll(new FileInputStream(f));
                if (ver(dl).compareTo(ver(asset)) > 0) return dl;
            }
            return asset;
        } catch (Exception e) {
            return "<!DOCTYPE html><html><body><p>앱을 불러오지 못했어요.</p></body></html>";
        }
    }

    void loadApp() {
        web.loadDataWithBaseURL(BASE, currentHtml(), "text/html", "UTF-8", null);
    }

    void checkUpdate(final boolean manual) {
        new Thread(new Runnable() {
            public void run() {
                String msg = null;
                boolean got = false;
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(UPDATE_URL + "&t=" + System.currentTimeMillis()).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(20000);
                    c.setRequestProperty("Accept", "application/vnd.github.raw");
                    c.setRequestProperty("User-Agent", "saebom-word-garden");
                    if (c.getResponseCode() == 200) {
                        String h = readAll(c.getInputStream());
                        String nv = ver(h);
                        if (nv.length() > 0 && nv.compareTo(ver(currentHtml())) > 0 && h.contains("</html>")) {
                            FileOutputStream o = new FileOutputStream(new File(getFilesDir(), "app.html"));
                            o.write(h.getBytes("UTF-8"));
                            o.close();
                            got = true;
                        }
                    } else if (manual) {
                        msg = "업데이트를 확인하지 못했어요. 잠시 뒤에 다시 해 주세요.";
                    }
                } catch (Exception e) {
                    if (manual) msg = "인터넷 연결을 확인해 주세요.";
                }
                final boolean g = got;
                final String m = msg;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (g) {
                            Toast.makeText(MainActivity.this, "프로그램 업데이트를 받았어요. 바로 적용할게요.", Toast.LENGTH_LONG).show();
                            loadApp();
                        } else if (manual) {
                            Toast.makeText(MainActivity.this, m != null ? m : "이미 최신 버전이에요.", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }).start();
    }

    class Bridge {
        @JavascriptInterface
        public boolean saveText(String name, String text) {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                    v.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                    Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    OutputStream o = getContentResolver().openOutputStream(u);
                    o.write(text.getBytes("UTF-8"));
                    o.close();
                } else {
                    if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
                        return false;
                    }
                    File d = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    d.mkdirs();
                    FileOutputStream o = new FileOutputStream(new File(d, name));
                    o.write(text.getBytes("UTF-8"));
                    o.close();
                }
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        /** Text of the newest saebom-backup file in the Download folder, or PERM / NONE / ERR. */
        @JavascriptInterface
        public String latestBackup() {
            try {
                if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                    runOnUiThread(new Runnable() { public void run() { requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE}, 2); } });
                    return "PERM";
                }
                File best = null;
                File[] dirs = { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), new File(Environment.getExternalStorageDirectory(), "Download") };
                for (File d : dirs) {
                    File[] fs = d.listFiles();
                    if (fs == null) continue;
                    for (File f : fs) {
                        String n = f.getName().toLowerCase();
                        if (f.isFile() && n.startsWith("saebom-backup") && (best == null || f.lastModified() > best.lastModified())) best = f;
                    }
                }
                if (best == null) return "NONE";
                return readAll(new FileInputStream(best));
            } catch (Exception e) {
                return "ERR " + e;
            }
        }

        @JavascriptInterface
        public void reload() {
            runOnUiThread(new Runnable() { public void run() { loadApp(); } });
        }

        @JavascriptInterface
        public void checkUpdate() {
            MainActivity.this.checkUpdate(true);
        }

        @JavascriptInterface
        public String version() {
            return ver(currentHtml());
        }
    }
}
