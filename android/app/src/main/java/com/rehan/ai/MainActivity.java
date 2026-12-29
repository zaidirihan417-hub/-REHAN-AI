package com.rehan.ai;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.SpeechRecognizer;
import android.speech.tts.UtteranceProgressListener;
import android.view.WindowManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private static final String SITE = "https://zaidirihan417-hub.github.io/-REHAN-AI/";
    private static final int MIC = 1;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable resume = this::startEar;
    private SpeechRecognizer ear;
    private boolean visible;
    private boolean handsFree = true;
    private String pendingUser;
    private String pendingName;
    private String pendingText;
    private WebView web;
    private TextToSpeech tts;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.addJavascriptInterface(new Phone(), "Android");
        // Only our own site may load here, because it can use the phone commands.
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (url.startsWith(SITE)) return false;
                open(new Intent(Intent.ACTION_VIEW, request.getUrl()));
                return true;
            }
        });
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("hi", "IN"));
        });
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { later(500); }
            @Override public void onError(String id) { later(500); }
        });
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(web);
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, MIC);
        }
        web.loadUrl(SITE);
    }

    @Override
    protected void onDestroy() {
        tts.shutdown();
        web.destroy();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        later(1000);
    }

    @Override
    protected void onPause() {
        visible = false;
        stopEar();
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        later(500);
    }

    /** Listen again after the given delay, replacing any earlier schedule. */
    private void later(long delay) {
        handler.removeCallbacks(resume);
        if (visible && handsFree) handler.postDelayed(resume, delay);
    }

    private void hint(String text) {
        web.evaluateJavascript("document.getElementById('hint').textContent=" + JSONObject.quote(text) + ";", null);
    }

    private void stopEar() {
        handler.removeCallbacks(resume);
        if (ear != null) {
            ear.destroy();
            ear = null;
        }
    }

    private void startEar() {
        stopEar();
        if (!visible || !handsFree) return;
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            hint("माइक की अनुमति दो।");
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            hint("इस फ़ोन में voice input नहीं मिला।");
            return;
        }
        ear = SpeechRecognizer.createSpeechRecognizer(this);
        ear.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) { hint("सुन रहा हूँ... बस बोलो"); }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float level) { }
            @Override public void onBufferReceived(byte[] buffer) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onPartialResults(Bundle partial) { }
            @Override public void onEvent(int type, Bundle params) { }
            @Override public void onError(int error) {
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) hint("माइक की अनुमति दो।");
                else later(800);
            }
            @Override public void onResults(Bundle results) {
                ArrayList<String> words = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (words == null || words.isEmpty()) {
                    later(500);
                    return;
                }
                String said = words.get(0);
                if (has(said, "सुनना बंद|चुप हो|stop listening")) {
                    handsFree = false;
                    stopEar();
                    hint("सुनना बंद है। माइक दबाओ।");
                    return;
                }
                // Wait for the reply; speak() brings listening back sooner.
                later(20000);
                web.evaluateJavascript("document.getElementById('message').value="
                        + JSONObject.quote(said) + ";send();", null);
            }
        });
        ear.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN"));
    }

    private boolean open(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean has(String text, String regex) {
        return Pattern.compile(regex).matcher(text).find();
    }

    private String launch(String pkg, String name) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null || !open(intent)) return name + " फ़ोन में नहीं मिला।";
        return name + " खोल रहा हूँ।";
    }

    private boolean senderOn() {
        String on = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return on != null && on.contains(getPackageName() + "/");
    }

    /** Saving a contact, preparing a message, and confirming it. "" means not a chat command. */
    private String chat(String text) {
        SharedPreferences contacts = getSharedPreferences("contacts", MODE_PRIVATE);
        Matcher save = Pattern.compile("^(?:save|सेव)\\s+(.+?)\\s+@?([A-Za-z0-9._]+)$", Pattern.CASE_INSENSITIVE).matcher(text);
        if (save.find()) {
            String name = save.group(1).trim().toLowerCase(Locale.ROOT);
            contacts.edit().putString(name, save.group(2).toLowerCase(Locale.ROOT)).apply();
            return name + " सेव हो गया।";
        }
        if (pendingText != null) {
            String answer = text.toLowerCase(Locale.ROOT).replaceAll("[।.!]", "").trim();
            if (answer.matches("हाँ|हां|हा|haan|han|ha|yes|भेज दो|भेजो|हाँ भेज दो|हां भेज दो")) {
                if (!senderOn()) {
                    open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    return "पहले REHAN AI की Accessibility चालू करो, फिर वापस आकर हाँ बोलो।";
                }
                SenderService.arm(pendingUser, pendingText);
                String name = pendingName;
                pendingText = null;
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://ig.me/m/" + pendingUser))
                        .setPackage("com.instagram.android");
                if (!open(intent)) {
                    SenderService.arm(null, null);
                    return "Instagram नहीं खुल पाया।";
                }
                return name + " को भेज रहा हूँ।";
            }
            pendingText = null;
            if (answer.matches("ना|नहीं|नही|nahi|no|रहने दो|cancel|कैंसल")) return "ठीक है, नहीं भेजा।";
        }
        String plain = text.replaceFirst("(?i)^(इंस्टाग्राम|इंस्टा|instagram|insta)\\s+(पर|पे|par|pe)\\s+", "");
        Matcher send = Pattern.compile("^(.+?)\\s+(?:को|ko)\\s+(?:मैसेज|मेसेज|message|msg)\\s*"
                + "(?:(?:कर दो|करो|कर|भेज दो|भेजो|भेज|karo|kar do|bhejo)\\s*)?(?:(?:कि|की|ki)\\s+)?(.*)$",
                Pattern.CASE_INSENSITIVE).matcher(plain);
        if (!send.find()) return "";
        String name = send.group(1).trim().toLowerCase(Locale.ROOT);
        String body = send.group(2).trim();
        String user = contacts.getString(name, null);
        if (user == null) return name + " सेव नहीं है। टाइप करो: save " + name + " और उसकी Instagram ID।";
        if (body.isEmpty()) return "क्या भेजना है? ऐसे बोलो: " + name + " को मैसेज करो कि मैं आ रहा हूँ।";
        pendingName = name;
        pendingUser = user;
        pendingText = body;
        return name + " को ये भेजूँ: " + body + "। हाँ या ना बोलो।";
    }

    private String insta(String link, String name) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage("com.instagram.android");
        if (!open(intent)) return name + " नहीं खुल पाया।";
        return name + " खोल रहा हूँ।";
    }

    private String torch(boolean on) {
        try {
            CameraManager cameras = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            for (String id : cameras.getCameraIdList()) {
                Boolean flash = cameras.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) {
                    cameras.setTorchMode(id, on);
                    return on ? "टॉर्च जला दी।" : "टॉर्च बंद कर दी।";
                }
            }
        } catch (Exception e) {
            return "टॉर्च नहीं चल पाई।";
        }
        return "इस फ़ोन में टॉर्च नहीं मिली।";
    }

    private String volume(int direction) {
        AudioManager audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        for (int i = 0; i < 2; i++) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI);
        }
        return direction == AudioManager.ADJUST_RAISE ? "आवाज़ बढ़ा दी।" : "आवाज़ कम कर दी।";
    }

    private String alarm(String t) {
        Matcher m = Pattern.compile("(\\d{1,2})(?:[:.](\\d{2}))?").matcher(t);
        if (!m.find()) return "कितने बजे का अलार्म? जैसे: 7 बजे का अलार्म लगाओ।";
        int hour = Integer.parseInt(m.group(1));
        int minute = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        if (hour > 23 || minute > 59) return "ये समय सही नहीं है।";
        if (hour < 12 && has(t, "शाम|रात|दोपहर|\\bpm\\b|p\\.m")) hour += 12;
        Intent intent = new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute);
        if (!open(intent)) return "अलार्म ऐप नहीं खुल पाया।";
        return String.format(Locale.US, "%02d:%02d का अलार्म लगा रहा हूँ।", hour, minute);
    }

    /** Returns a reply when the text is a phone command, or "" so the AI answers it. */
    private String run(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        String chat = chat(text.trim());
        if (!chat.isEmpty()) return chat;
        if (has(t, "टॉर्च|टार्च|torch|flash|फ्लैश|फ़्लैश|फ्लेश")) {
            if (has(t, "बंद|बुझा|ऑफ|आफ|\\boff\\b|band")) return torch(false);
            if (has(t, "जला|चालू|ऑन|\\bon\\b|jala|chalu")) return torch(true);
        }
        if (has(t, "आवा|वॉल्यूम|volume|awaz|aawaz")) {
            if (has(t, "बढ़|बढ|\\bup\\b|badha")) return volume(AudioManager.ADJUST_RAISE);
            if (has(t, "कम|घटा|\\bdown\\b|kam")) return volume(AudioManager.ADJUST_LOWER);
        }
        if (has(t, "instagram|insta|इंस्टा")) {
            if (has(t, "रील|reel")) return insta("https://www.instagram.com/reels/", "Instagram Reels");
            if (has(t, "मैसेज|मेसेज|message|\\bdm\\b")) return insta("https://www.instagram.com/direct/inbox/", "Instagram मैसेज");
            if (has(t, "कैमरा|camera")) return insta("instagram://camera", "Instagram कैमरा");
            if (has(t, "खोल|ओपन|open|khol|चालू")) return launch("com.instagram.android", "Instagram");
        }
        if (has(t, "खोल|ओपन|open|khol")) {
            if (has(t, "youtube|you tube|यूट्यूब")) return launch("com.google.android.youtube", "YouTube");
            if (has(t, "whatsapp|whats app|व्हाट्स|वॉट्स|व्हॉट्स")) return launch("com.whatsapp", "WhatsApp");
        }
        if (has(t, "अलार्म|alarm") && has(t, "लगा|सेट|set|laga|बजे|baje")) return alarm(t);
        if (has(t, "कॉल|call|फोन लगा|फ़ोन लगा")) {
            String number = t.replaceAll("[^0-9+]", "");
            if (number.length() >= 3) {
                if (!open(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number)))) return "डायलर नहीं खुल पाया।";
                return "डायलर में नंबर डाल दिया है, कॉल बटन दबाओ।";
            }
        }
        return "";
    }

    private class Phone {
        @JavascriptInterface
        public String command(String text) {
            return run(text);
        }

        @JavascriptInterface
        public void speak(String text) {
            runOnUiThread(() -> {
                // Stop listening while talking, so the app does not hear itself.
                stopEar();
                if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "reply") != TextToSpeech.SUCCESS) later(500);
            });
        }

        @JavascriptInterface
        public void listen() {
            runOnUiThread(() -> {
                handsFree = true;
                startEar();
            });
        }
    }
}
