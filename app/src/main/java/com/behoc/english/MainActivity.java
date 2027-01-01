package com.behoc.english;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private WebView web;
    private TextToSpeech tts;
    private boolean ttsReady;
    private SpeechRecognizer recognizer;
    private String pendingLang;
    private volatile float rate = 0.9f;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.addJavascriptInterface(new Bridge(), "Android");
        setContentView(web);
        tts = new TextToSpeech(this, status -> ttsReady = status == TextToSpeech.SUCCESS);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(installResult, new IntentFilter(ACTION), Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(installResult, new IntentFilter(ACTION));
        }
        web.loadUrl("file:///android_asset/index.html");
    }

    private class Bridge {
        @JavascriptInterface
        public void speak(String text, String lang) {
            runOnUiThread(() -> {
                if (!ttsReady) return;
                int r = tts.setLanguage(Locale.forLanguageTag(lang));
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    call("onError", "Máy chưa có giọng đọc " + lang);
                    return;
                }
                String want = "vi".equals(lang.substring(0, 2)) ? viVoice : enVoice;
                Voice chosen = null;
                for (Voice v : voicesFor(lang)) {
                    if (v.getName().equals(want)) { chosen = v; break; }
                }
                if (chosen == null) chosen = femaleVoice(lang);
                if (chosen != null) tts.setVoice(chosen);
                tts.setPitch(1.0f);
                tts.setSpeechRate(rate);
                tts.speak(text, TextToSpeech.QUEUE_ADD, null, "u" + System.nanoTime());
            });
        }

        @JavascriptInterface
        public void checkUpdate() {
            new Thread(MainActivity.this::doCheck).start();
        }

        @JavascriptInterface
        public void installUpdate() {
            runOnUiThread(MainActivity.this::startUpdate);
        }

        @JavascriptInterface
        public void setRate(float value) {
            rate = value;
        }

        @JavascriptInterface
        public void setVoice(String lang, String name) {
            if (lang.startsWith("vi")) viVoice = name; else enVoice = name;
        }

        @JavascriptInterface
        public String voices(String lang) {
            JSONArray list = new JSONArray();
            if (!ttsReady) return list.toString();
            Voice female = femaleVoice(lang);
            for (Voice v : voicesFor(lang)) {
                if (female != null && v.getName().equals(female.getName())) list.put("*" + v.getName());
                else list.put(v.getName());
            }
            return list.toString();
        }

        @JavascriptInterface
        public void stop() {
            runOnUiThread(() -> { if (ttsReady) tts.stop(); });
        }

        @JavascriptInterface
        public void listen(String lang) {
            runOnUiThread(() -> {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    pendingLang = lang;
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
                } else {
                    startListening(lang);
                }
            });
        }
    }

    private static final String BASE =
            "https://raw.githubusercontent.com/quangha1234/ha-dai-ca/be-hoc-tieng-anh/";
    private static final String ACTION = "com.behoc.english.INSTALL";
    private volatile boolean updating;

    private final BroadcastReceiver installResult = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) startActivity(confirm);
            } else if (status != PackageInstaller.STATUS_SUCCESS) {
                call("onUpdate", "Chưa cập nhật được (mã " + status + "). Bấm lại nhé.");
            }
        }
    };

    private InputStream open(String file) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + file + "?t=" + System.currentTimeMillis()).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
        return c.getInputStream();
    }

    private void report(String message) {
        runOnUiThread(() -> call("onUpdate", message));
    }

    private void doCheck() {
        try (InputStream in = open("update.json")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            JSONObject info = new JSONObject(out.toString("UTF-8"));
            int current = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
            if (info.getInt("code") > current) report("NEW:" + info.getString("name"));
            else report("Bạn đang dùng bản mới nhất");
        } catch (Exception e) {
            report("Không kiểm tra được, hãy xem lại mạng");
        }
    }

    private void startUpdate() {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            call("onUpdate", "Bật \"Cho phép từ nguồn này\", quay lại rồi bấm Cập nhật");
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        if (updating) return;
        updating = true;
        call("onUpdate", "Đang tải bản mới…");
        new Thread(() -> {
            try {
                PackageInstaller installer = getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams params =
                        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(getPackageName());
                if (Build.VERSION.SDK_INT >= 31) {
                    params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
                }
                int id = installer.createSession(params);
                try (PackageInstaller.Session session = installer.openSession(id)) {
                    try (InputStream in = open("BeHocTiengAnh.apk");
                         OutputStream out = session.openWrite("app.apk", 0, -1)) {
                        byte[] buf = new byte[65536];
                        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                        session.fsync(out);
                    }
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT
                            | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                    PendingIntent done = PendingIntent.getBroadcast(this, id,
                            new Intent(ACTION).setPackage(getPackageName()), flags);
                    session.commit(done.getIntentSender());
                }
            } catch (Exception e) {
                report("Tải lỗi, bấm Cập nhật để thử lại");
            } finally {
                updating = false;
            }
        }).start();
    }

    private volatile String enVoice = "";
    private volatile String viVoice = "";

    private List<Voice> voicesFor(String lang) {
        Locale want = Locale.forLanguageTag(lang);
        List<Voice> out = new ArrayList<>();
        try {
            for (Voice v : tts.getVoices()) {
                if (v.getLocale().getLanguage().equals(want.getLanguage())
                        && v.getLocale().getCountry().equalsIgnoreCase(want.getCountry())
                        && !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) {
                    out.add(v);
                }
            }
        } catch (Exception e) {
            // một số bộ đọc không trả về danh sách giọng
        }
        Collections.sort(out, (a, b) -> a.getName().compareTo(b.getName()));
        return out;
    }

    // Android không cho biết giới tính giọng, nên ưu tiên theo mã giọng nữ của Google
    private Voice femaleVoice(String lang) {
        String[] codes = lang.startsWith("vi")
                ? new String[]{"-x-gft", "-x-vic", "-x-vie"}
                : new String[]{"-x-sfg", "-x-tpf", "-x-tpc", "-x-iob", "-x-iog"};
        List<Voice> all = voicesFor(lang);
        for (String code : codes) {
            for (Voice v : all) {
                if (v.getName().contains(code) && v.getName().endsWith("-local")) return v;
            }
        }
        return null;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED && pendingLang != null) {
            startListening(pendingLang);
        } else {
            call("onError", "Bố mẹ cần cho phép dùng micro nhé");
        }
    }

    private void startListening(String lang) {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            call("onError", "Máy chưa có nhận dạng giọng nói (cần ứng dụng Google)");
            return;
        }
        if (recognizer != null) recognizer.destroy();
        if (ttsReady) tts.stop();
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            public void onResults(Bundle b) {
                ArrayList<String> list = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (list == null || list.isEmpty()) call("onError", "Chưa nghe rõ, bé nói lại nhé");
                else call("onSpeech", String.join("|", list));
            }
            public void onError(int error) { call("onError", "Chưa nghe rõ, bé nói lại nhé (mã " + error + ")"); }
            public void onReadyForSpeech(Bundle p) {}
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float v) {}
            public void onBufferReceived(byte[] buf) {}
            public void onEndOfSpeech() {}
            public void onPartialResults(Bundle p) {}
            public void onEvent(int type, Bundle p) {}
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        recognizer.startListening(i);
    }

    private void call(String fn, String arg) {
        web.evaluateJavascript("window." + fn + "(" + JSONObject.quote(arg) + ")", null);
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(installResult);
        if (tts != null) tts.shutdown();
        if (recognizer != null) recognizer.destroy();
        super.onDestroy();
    }
}
