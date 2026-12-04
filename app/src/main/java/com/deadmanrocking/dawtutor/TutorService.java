package com.deadmanrocking.dawtutor;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.DisplayMetrics;
import android.view.Display;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The live tutor: foreground service that owns the overlay, mic, screen capture, Gemini calls
 * and text-to-speech. Everything except network/screen work runs on the main thread.
 */
public class TutorService extends Service implements Overlay.Actions {

    static final String ACTION_START = "start";
    static final String ACTION_SWITCH = "switch";
    static final String ACTION_STOP = "stop";
    static final String EXTRA_RESULT_CODE = "resultCode";
    static final String EXTRA_RESULT_DATA = "resultData";
    static final String EXTRA_DAW = "daw";

    private static final String CHANNEL = "tutor";
    private static final int NOTIF_ID = 7;

    static volatile boolean running;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newSingleThreadExecutor();

    private Prefs prefs;
    private AudioManager am;
    private Overlay overlay;
    private VoiceCapture voice;
    private ScreenGrabber grabber;
    private GeminiClient gemini;
    private GroqClient groq;
    private TextToSpeech tts;
    private boolean ttsReady;
    private AudioFocusRequest focusReq;

    private int fgsTypes;
    private boolean handsFree;
    private boolean busy;
    private int turnId;
    private Daws.Profile daw;
    private String lastSay = "";

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_SWITCH.equals(action) && running) {
            String newDaw = intent.getStringExtra(EXTRA_DAW);
            if (newDaw != null && !newDaw.equals(daw.id)) {
                daw = Daws.byId(newDaw);
                gemini.clearHistory();
                if (groq != null) groq.clearHistory();
                updateNotification();
                main.postDelayed(() -> sendTurn(null, false, "The learner switched to " + daw.name
                        + ". Say in one short sentence that you're ready to help in " + daw.name + "."), 2500);
            }
            return START_NOT_STICKY;
        }
        if (running) {
            // A repeated startForegroundService() must still be answered with startForeground().
            try { startForeground(NOTIF_ID, buildNotification(), fgsTypes); } catch (Throwable ignored) { }
            return START_NOT_STICKY;
        }
        start(intent);
        return START_NOT_STICKY;
    }

    private void start(Intent intent) {
        prefs = new Prefs(this);
        am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        handsFree = prefs.handsFree();
        daw = Daws.byId(intent != null && intent.getStringExtra(EXTRA_DAW) != null
                ? intent.getStringExtra(EXTRA_DAW) : prefs.dawId());
        gemini = new GeminiClient(prefs.apiKey(), prefs.model());
        groq = prefs.groqKey().isEmpty() ? null : new GroqClient(prefs.groqKey());
        voice = new VoiceCapture(am);

        Intent data = intent != null ? intent.getParcelableExtra(EXTRA_RESULT_DATA) : null;
        int resultCode = intent != null ? intent.getIntExtra(EXTRA_RESULT_CODE, 0) : 0;

        int types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        if (data != null) types |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
        createChannel();
        fgsTypes = types;
        try {
            startForeground(NOTIF_ID, buildNotification(), types);
        } catch (Throwable t) {
            // Without the foreground service we can't use the mic in the background.
            stopSelf();
            return;
        }
        running = true;

        if (data != null) {
            try {
                MediaProjectionManager mpm =
                        (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
                MediaProjection mp = mpm.getMediaProjection(resultCode, data);
                if (mp != null) {
                    grabber = new ScreenGrabber(mp);
                    grabber.start(realMetrics(), () -> main.post(() -> {
                        if (overlay != null) overlay.showCaption("Screen sharing ended. I can still "
                                + "hear you but can't see your screen. Reopen DAW Tutor to share again.", 9000);
                    }));
                }
            } catch (Throwable t) {
                grabber = null;
            }
        }

        overlay = new Overlay(this, this);
        overlay.show(handsFree);

        AudioAttributes speechAttrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build();
        focusReq = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(speechAttrs).build();
        tts = new TextToSpeech(this, status -> main.post(() -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            if (ttsReady) {
                tts.setAudioAttributes(speechAttrs);
                tts.setSpeechRate(prefs.speechRate());
                tts.setOnUtteranceProgressListener(new SpeechDone());
            }
        }));

        // Give the DAW a moment to come to the front, then the tutor opens the session.
        main.postDelayed(this::kickoff, 3500);
    }

    private void kickoff() {
        String controls = handsFree
                ? "after you speak they can just talk back; they can also tap the bubble any time"
                : "they tap the bubble to talk";
        sendTurn(null, false, "SESSION START. In one or two short sentences: say hi, say you can see "
                + "their screen, that " + controls + ", and ask what they want to do in " + daw.name
                + ". Don't start teaching anything yet.");
    }

    // ---------------------------------------------------------------- overlay actions

    @Override public void onBubbleTap() {
        switch (overlay.state()) {
            case LISTENING:
                voice.finishNow();
                break;
            case THINKING:
                overlay.showCaption("Thinking…", 2000);
                break;
            case SPEAKING:
                stopSpeaking();
                startListening(false);
                break;
            default:
                startListening(false);
        }
    }

    @Override public void onDonePressed() {
        if (busy) { overlay.showCaption("Thinking\u2026", 2000); return; }
        cancelListening();
        stopSpeaking();
        sendTurn(null, false, "The learner pressed CHECK MY SCREEN (no voice). Look at the "
                + "screenshot and continue whatever you were helping with.");
    }

    @Override public void onWhatsThis() {
        if (busy) { overlay.showCaption("Thinking\u2026", 2000); return; }
        cancelListening();
        stopSpeaking();
        sendTurn(null, false, "The learner pressed WHAT'S THIS (no voice). Briefly explain what is "
                + "on the screen.");
    }

    private void cancelListening() {
        if (voice.isRunning()) {
            turnId++;          // orphan the capture callbacks
            voice.cancel();
        }
    }

    @Override public void onRepeat() {
        if (!lastSay.isEmpty()) speak(lastSay, false);
    }

    @Override public void onToggleHandsFree() {
        handsFree = !handsFree;
        prefs.handsFree(handsFree);
        overlay.setHandsFreeLabel(handsFree);
    }

    @Override public void onEnd() { stopSelf(); }

    // ---------------------------------------------------------------- listening

    private void startListening(boolean auto) { startListening(auto, 0); }

    private void startListening(boolean auto, int attempt) {
        if (busy || voice.isRunning()) return;
        if (VoiceCapture.someoneElseRecording(am, -1)) {
            overlay.setState(Overlay.State.QUIET);
            if (!auto) overlay.showCaption(daw.name + " is using the mic. Stop recording, or "
                    + "long-press me and tap Done to have me check your screen.", 6000);
            return;
        }
        if (auto && am.isMusicActive()) {
            // Our own speech may still be draining; if music keeps playing (DAW playback),
            // give up so music isn't sent as speech. The learner can still tap the bubble.
            overlay.setState(Overlay.State.IDLE);
            if (attempt < 4) {
                main.postDelayed(() -> {
                    if (running && overlay.state() == Overlay.State.IDLE) startListening(true, attempt + 1);
                }, 350);
            }
            return;
        }
        stopSpeaking();
        overlay.setState(Overlay.State.LISTENING);
        final int myTurn = ++turnId;
        voice.start(auto ? 7000 : 9000, new VoiceCapture.Listener() {
            @Override public void onLevel(float level01) {
                main.post(() -> { if (myTurn == turnId) overlay.setLevel(level01); });
            }
            @Override public void onSpeechCaptured(byte[] wav) {
                main.post(() -> { if (myTurn == turnId) sendTurn(wav, auto, null); });
            }
            @Override public void onNoSpeech() {
                main.post(() -> {
                    if (myTurn != turnId) return;
                    overlay.setState(Overlay.State.IDLE);
                    if (!auto) overlay.showCaption("I didn't hear anything. Tap me and talk.", 3500);
                });
            }
            @Override public void onMicTaken() {
                main.post(() -> {
                    if (myTurn != turnId) return;
                    overlay.setState(Overlay.State.QUIET);
                    overlay.showCaption(daw.name + " has the mic right now. Stop recording, or "
                            + "long-press me and tap Done to have me check your screen.", 7000);
                });
            }
            @Override public void onError(String msg) {
                main.post(() -> {
                    if (myTurn != turnId) return;
                    overlay.setState(Overlay.State.IDLE);
                    overlay.showCaption(msg, 5000);
                });
            }
        });
    }

    // ---------------------------------------------------------------- model turn

    private void sendTurn(byte[] wav, boolean auto, String noteOverride) {
        if (busy || !running) return;
        if (gemini == null) return;
        busy = true;
        overlay.setState(Overlay.State.THINKING);
        final int myTurn = ++turnId;
        final String baseNote = noteOverride != null ? noteOverride
                : "Voice turn."
                  + (auto ? " This was an automatic listen after you spoke; if there is no clear "
                  + "speech addressed to you (music, noise, silence), set heard to \"\"." : "");

        net.execute(() -> {
            byte[] jpeg = grabber != null ? grabber.grabJpeg() : null;
            String note = jpeg == null ? baseNote + " (No screenshot is available this turn.)"
                    : baseNote + " Screenshot attached.";
            GeminiClient.Reply r = null;
            String err = null;
            try {
                r = askWithModelFallback(note, wav, jpeg);
            } catch (GeminiClient.ApiException e) {
                err = friendlyError(e.code, e.getMessage());
            } catch (Throwable t) {
                err = "I couldn't reach Gemini. Check your internet connection and tap me to try again.";
            }
            final GeminiClient.Reply reply = r;
            final String error = err;
            main.post(() -> {
                busy = false;
                if (!running || myTurn != turnId) return;
                if (error != null) {
                    overlay.setState(Overlay.State.IDLE);
                    overlay.showCaption(error, 9000);
                    speak(error, true);
                    return;
                }
                boolean heardNothing = reply.heard == null || reply.heard.trim().isEmpty();
                if (auto && heardNothing) {      // hands-free picked up noise: stay quiet
                    overlay.setState(Overlay.State.IDLE);
                    return;
                }
                speak(reply.say, false);
            });
        });
    }

    private GeminiClient.Reply askWithModelFallback(String note, byte[] wav, byte[] jpeg)
            throws Exception {
        String sys = Daws.systemPrompt(daw);
        if (prefs.apiKey().isEmpty() && groq != null) return groq.ask(sys, note, wav, jpeg);
        try {
            return askGemini(sys, note, wav, jpeg);
        } catch (GeminiClient.ApiException e) {
            // Gemini out of quota or down: use the Groq backup if a key was entered.
            if (groq != null && (e.code == 429 || e.code >= 500)) {
                return groq.ask(sys, note, wav, jpeg);
            }
            throw e;
        }
    }

    private GeminiClient.Reply askGemini(String sys, String note, byte[] wav, byte[] jpeg)
            throws Exception {
        try {
            return gemini.ask(sys, note, wav, jpeg);
        } catch (GeminiClient.ApiException e) {
            if (e.code == 429) {
                // Free quota for this model is used up (each model has its own quota):
                // try the Flash-Lite models, which allow far more free requests.
                List<String> lites = GeminiClient.liteCandidates(gemini.listModels());
                String current = gemini.model();
                for (String m : lites) {
                    if (m.equals(current)) continue;
                    gemini.model(m);
                    try {
                        GeminiClient.Reply r = gemini.ask(sys, note, wav, jpeg);
                        prefs.model(m);
                        return r;
                    } catch (GeminiClient.ApiException e2) {
                        if (e2.code != 429 && e2.code != 404) throw e2;
                    }
                }
                gemini.model(current);
                throw e;
            }
            if (e.code != 404) throw e;
            // Model ID retired or renamed: pick the best available model and retry once.
            List<String> models = gemini.listModels();
            List<String> lites = GeminiClient.liteCandidates(models);
            String pick = lites.isEmpty() ? GeminiClient.pickFlash(models) : lites.get(0);
            if (pick == null || pick.equals(gemini.model())) throw e;
            gemini.model(pick);
            prefs.model(pick);
            return gemini.ask(sys, note, wav, jpeg);
        }
    }

    private static String friendlyError(int code, String msg) {
        String m = msg == null ? "" : msg.toLowerCase();
        if (code == 429) {
            if (m.contains("perday") || m.contains("per day"))
                return "Your free quota for today is used up on every model I tried. "
                        + "It resets at midnight Pacific, or turn on billing for your key.";
            return "The free rate limit was hit. Wait about a minute, then tap me.";
        }
        if (code == 400 && m.contains("api key")) return "Gemini rejected the API key. Open DAW Tutor and check it.";
        if (code == 403) return "Gemini refused the request. Check the API key and that the Gemini API is enabled.";
        if (code >= 500) return "Gemini is having trouble right now. Tap me to try again.";
        return "Gemini error " + code + ". Tap me to try again.";
    }

    // ---------------------------------------------------------------- speaking

    private void speak(String text, boolean isError) {
        if (text == null || text.trim().isEmpty()) {
            overlay.setState(Overlay.State.IDLE);
            return;
        }
        if (!isError) lastSay = text;
        if (VoiceCapture.someoneElseRecording(am, -1) && !headphonesConnected()) {
            // The DAW is capturing and we'd play through the speaker into its mic: captions only.
            overlay.setState(Overlay.State.QUIET);
            overlay.showCaption(text, 20000);
            return;
        }
        overlay.showCaption(text, 0);
        if (!ttsReady) {
            overlay.showCaption(text, 15000);
            overlay.setState(Overlay.State.IDLE);
            return;
        }
        am.requestAudioFocus(focusReq);
        overlay.setState(Overlay.State.SPEAKING);
        Bundle params = new Bundle();
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, (isError ? "err-" : "say-") + turnId);
    }

    private void stopSpeaking() {
        if (tts != null && ttsReady) tts.stop();
        if (am != null && focusReq != null) am.abandonAudioFocusRequest(focusReq);
    }

    private final class SpeechDone extends UtteranceProgressListener {
        @Override public void onStart(String id) { }
        @Override public void onDone(String id) { main.post(() -> finished(id)); }
        @Override public void onError(String id) { main.post(() -> finished(id)); }
        @Override public void onStop(String id, boolean interrupted) {
            main.post(() -> am.abandonAudioFocusRequest(focusReq));
        }
    }

    private void finished(String id) {
        if (!running) return;
        am.abandonAudioFocusRequest(focusReq);
        if (overlay.state() != Overlay.State.SPEAKING) return;
        overlay.setState(Overlay.State.IDLE);
        overlay.showCaption(lastSay, 7000);
        if (handsFree && id != null && id.startsWith("say-")) {
            main.postDelayed(() -> {
                if (running && overlay.state() == Overlay.State.IDLE) startListening(true);
            }, 300);
        }
    }

    // ---------------------------------------------------------------- notification

    private void createChannel() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "DAW Tutor session",
                NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent stop = new Intent(this, TutorService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String progress = daw == null ? "" : "Helping in " + daw.name + ". Tap the bubble to talk.";
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("DAW Tutor is on")
                .setContentText(progress.isEmpty() ? "Tap the bubble to talk" : progress)
                .setContentIntent(openPi)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "End tutor", stopPi).build())
                .build();
    }

    private void updateNotification() {
        if (!running) return;
        getSystemService(NotificationManager.class).notify(NOTIF_ID, buildNotification());
    }

    private boolean headphonesConnected() {
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            switch (d.getType()) {
                case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                case AudioDeviceInfo.TYPE_USB_HEADSET:
                case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
                case AudioDeviceInfo.TYPE_BLE_HEADSET:
                    return true;
                default:
            }
        }
        return false;
    }

    private DisplayMetrics realMetrics() {
        DisplayMetrics dm = new DisplayMetrics();
        DisplayManager dmg = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        Display d = dmg.getDisplay(Display.DEFAULT_DISPLAY);
        d.getRealMetrics(dm);
        return dm;
    }

    // ---------------------------------------------------------------- teardown

    @Override
    public void onDestroy() {
        running = false;
        main.removeCallbacksAndMessages(null);
        if (voice != null) voice.cancel();
        if (tts != null) { try { tts.stop(); tts.shutdown(); } catch (Throwable ignored) { } }
        if (am != null && focusReq != null) am.abandonAudioFocusRequest(focusReq);
        if (overlay != null) overlay.remove();
        if (grabber != null) grabber.stop();
        net.shutdownNow();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
