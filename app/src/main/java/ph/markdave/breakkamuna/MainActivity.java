package ph.markdave.breakkamuna;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.view.WindowManager;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import androidx.webkit.WebViewAssetLoader;

import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

public class MainActivity extends Activity {
    static final String CHANNEL = "breaks";
    static final String HOST = "appassets.androidplatform.net";

    private WebView web;
    private static final int PICK_FILE = 4201;
    private ValueCallback<Uri[]> fileCb;   // NEON DECK tab: "Replace MP3 / Audio" file picker
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean askedNotify = false;
    private BuzzServer buzz;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        makeChannel(this);

        tts = new TextToSpeech(this, status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            if (ttsReady) tts.setSpeechRate(0.85f);
        });

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebChromeClient(new WebChromeClient() {
            // Lets <input type="file"> open the phone's file picker (used by the NEON DECK tab).
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("audio/*");
                try {
                    startActivityForResult(Intent.createChooser(i, "Pick a sound"), PICK_FILE);
                } catch (Exception e) {
                    fileCb = null;
                    return false;
                }
                return true;
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                return loader.shouldInterceptRequest(req.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;
            }
        });
        setContentView(web);
        if (savedInstanceState == null) web.loadUrl("https://" + HOST + "/assets/index.html");
        else web.restoreState(savedInstanceState);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        if (buzz != null) buzz.stop();
        super.onDestroy();
    }

    static void makeChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Break reminders", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Tells you when it is time for a break");
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }
    }

    private PendingIntent alarmIntent() {
        Intent i = new Intent(this, BreakAlarm.class);
        return PendingIntent.getBroadcast(this, 1, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void joinMsg(String text) {
        web.post(() -> web.evaluateJavascript("window.onJoinMsg&&onJoinMsg(" + org.json.JSONObject.quote(text) + ")", null));
    }

    private void openPlayer(String raw) {
        String url = BuzzServer.joinUrl(raw);
        if (url == null) { joinMsg("That isn't a buzzer code. Scan the QR code on the host's phone."); return; }
        startActivity(new Intent(this, PlayerActivity.class).putExtra("url", url));
    }

    /** Methods the page can call as window.Android.* */
    class Bridge {
        @JavascriptInterface
        public void vibrate(long ms) {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) v.vibrate(VibrationEffect.createOneShot(Math.max(1, ms), VibrationEffect.DEFAULT_AMPLITUDE));
        }

        @JavascriptInterface
        public void speak(String text) {
            if (ttsReady) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "guide");
        }

        @JavascriptInterface
        public void stopSpeak() {
            if (ttsReady) tts.stop();
        }

        @JavascriptInterface
        public void copy(String text) {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Break ka muna", text));
        }

        @JavascriptInterface
        public void requestNotify() {
            if (Build.VERSION.SDK_INT < 33 || askedNotify) return;
            askedNotify = true;
            runOnUiThread(() -> {
                if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7);
            });
        }

        @JavascriptInterface
        public void scheduleBreak(double atMs, String body) {
            getSharedPreferences("alarm", MODE_PRIVATE).edit().putString("body", body).apply();
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            long at = (long) atMs;
            PendingIntent pi = alarmIntent();
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms())
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }

        @JavascriptInterface
        public void setDarkBars(boolean dark) {
            runOnUiThread(() -> {
                int c = dark ? 0xFF15122A : 0xFFE8E2FF;
                getWindow().setStatusBarColor(c);
                getWindow().setNavigationBarColor(c);
                int f = dark ? 0 : (android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
                getWindow().getDecorView().setSystemUiVisibility(f);
            });
        }

        // ---- Wi-Fi buzzer player ----
        @JavascriptInterface
        public void scanJoin() {
            runOnUiThread(() -> {
                GmsBarcodeScannerOptions opts = new GmsBarcodeScannerOptions.Builder()
                        .setBarcodeFormats(Barcode.FORMAT_QR_CODE).build();
                GmsBarcodeScanning.getClient(MainActivity.this, opts).startScan()
                        .addOnSuccessListener(code -> openPlayer(code.getRawValue()))
                        .addOnFailureListener(e -> joinMsg("The scanner could not start. Type the address instead."));
            });
        }

        @JavascriptInterface
        public void joinUrl(String raw) {
            runOnUiThread(() -> openPlayer(raw));
        }

        // ---- Wi-Fi buzzer host ----
        @JavascriptInterface
        public String hostStart() {
            try {
                if (buzz == null) {
                    InputStream in = getAssets().open("buzz.html");
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] b = new byte[8192]; int n;
                    while ((n = in.read(b)) > 0) out.write(b, 0, n);
                    in.close();
                    buzz = new BuzzServer(out.toByteArray());
                }
                String ip = BuzzServer.findIp();
                if (ip == null) return "";
                int port = buzz.start();
                if (port < 0) return "";
                runOnUiThread(() -> getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
                return "http://" + ip + ":" + port + "/";
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public void hostStop() {
            if (buzz != null) buzz.stop();
            runOnUiThread(() -> getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
        }

        @JavascriptInterface
        public String hostState() { return buzz == null ? "" : buzz.hostJson(); }

        @JavascriptInterface
        public void hostNext() { if (buzz != null) buzz.next(); }

        @JavascriptInterface
        public void hostLock(boolean b) { if (buzz != null) buzz.lock(b); }

        @JavascriptInterface
        public void hostScore(String id, int d) { if (buzz != null) buzz.score(id, d); }

        @JavascriptInterface
        public void hostWrong() { if (buzz != null) buzz.wrong(); }

        @JavascriptInterface
        public void cancelBreak() {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            am.cancel(alarmIntent());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == PICK_FILE) {
            if (fileCb != null) fileCb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            fileCb = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }
}
