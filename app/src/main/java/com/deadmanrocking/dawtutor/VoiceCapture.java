package com.deadmanrocking.dawtutor;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder;

import java.io.ByteArrayOutputStream;
import java.util.List;

/**
 * Records one spoken turn from the mic with a simple energy-based end-of-speech detector.
 * Runs on its own thread; reports back through Listener (called on that thread).
 */
final class VoiceCapture {

    interface Listener {
        void onLevel(float level01);
        void onSpeechCaptured(byte[] wav);
        void onNoSpeech();
        /** Another app (usually the DAW recording) holds the mic; we only get silence. */
        void onMicTaken();
        void onError(String msg);
    }

    static final int RATE = 16000;
    private static final int FRAME = RATE / 50;            // 20 ms
    private static final int END_SILENCE_MS = 1100;
    private static final int MAX_TURN_MS = 25000;
    private static final int MIN_SPEECH_MS = 250;

    private final AudioManager am;
    private volatile boolean running;
    private volatile boolean stopRequested;
    private Thread thread;

    VoiceCapture(AudioManager am) { this.am = am; }

    boolean isRunning() { return running; }

    /** Ends the turn now; whatever speech was captured is sent. */
    void finishNow() { stopRequested = true; }

    /** Abandons the turn without reporting. */
    void cancel() {
        stopRequested = true;
        Thread t = thread;
        if (t != null) t.interrupt();
        running = false;
    }

    /**
     * @param waitForSpeechMs how long to wait for the user to start talking before giving up.
     */
    void start(int waitForSpeechMs, Listener l) {
        if (running) return;
        running = true;
        stopRequested = false;
        thread = new Thread(() -> {
            try {
                loop(waitForSpeechMs, l);
            } catch (Throwable t) {
                if (running) l.onError("Mic error: " + t.getMessage());
            } finally {
                running = false;
            }
        }, "voice-capture");
        thread.start();
    }

    @SuppressLint("MissingPermission")
    private void loop(int waitForSpeechMs, Listener l) {
        int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                Math.max(min, FRAME * 2 * 10));
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
            rec.release();
            l.onError("Could not open the microphone.");
            return;
        }
        ByteArrayOutputStream pcm = new ByteArrayOutputStream(RATE * 2 * 8);
        short[] buf = new short[FRAME];
        byte[] bytes = new byte[FRAME * 2];

        try {
            rec.startRecording();
            long startMs = System.currentTimeMillis();
            long lastVoiceMs = 0;
            long speechMs = 0;
            boolean inSpeech = false;
            double floor = 0;
            int calibFrames = 0;
            int zeroFrames = 0;
            long lastSilenceCheck = 0;
            int preRollFrames = 0;

            while (!stopRequested && !Thread.currentThread().isInterrupted()) {
                int n = rec.read(buf, 0, FRAME);
                if (n <= 0) continue;
                long now = System.currentTimeMillis();
                long elapsed = now - startMs;

                double sum = 0;
                boolean allZero = true;
                for (int i = 0; i < n; i++) {
                    sum += (double) buf[i] * buf[i];
                    if (buf[i] != 0) allZero = false;
                }
                double rms = Math.sqrt(sum / n);
                zeroFrames = allZero ? zeroFrames + 1 : 0;

                // Mic taken by a higher-priority app: Android feeds us pure zeros.
                if (now - lastSilenceCheck > 500) {
                    lastSilenceCheck = now;
                    if (isSilencedBySystem(rec) || zeroFrames > 60) {
                        l.onMicTaken();
                        return;
                    }
                }

                if (calibFrames < 12) {               // first ~240 ms = noise floor
                    floor += rms;
                    calibFrames++;
                    if (calibFrames == 12) floor /= 12;
                }
                double threshold = Math.max(450, Math.min(floor * 2.8, 2500));
                boolean voiced = calibFrames >= 12 && rms > threshold;
                l.onLevel((float) Math.min(1.0, rms / 6000.0));

                for (int i = 0; i < n; i++) {
                    bytes[i * 2] = (byte) (buf[i] & 0xff);
                    bytes[i * 2 + 1] = (byte) ((buf[i] >> 8) & 0xff);
                }

                if (!inSpeech) {
                    // keep ~400 ms of pre-roll so the first syllable is not clipped
                    pcm.write(bytes, 0, n * 2);
                    preRollFrames++;
                    if (preRollFrames > 20) {
                        byte[] all = pcm.toByteArray();
                        pcm.reset();
                        pcm.write(all, all.length - 20 * FRAME * 2, 20 * FRAME * 2);
                        preRollFrames = 20;
                    }
                    if (voiced) {
                        inSpeech = true;
                        lastVoiceMs = now;
                    } else if (elapsed > waitForSpeechMs) {
                        l.onNoSpeech();
                        return;
                    }
                } else {
                    pcm.write(bytes, 0, n * 2);
                    if (voiced) {
                        lastVoiceMs = now;
                        speechMs += 20;
                    }
                    if (now - lastVoiceMs > END_SILENCE_MS) break;
                    if (elapsed > MAX_TURN_MS) break;
                }
            }

            if (Thread.currentThread().isInterrupted() || !running) return;
            if (!inSpeech || speechMs < MIN_SPEECH_MS) {
                // A manual stop with any captured audio is still sent: the user may have
                // spoken softly. Otherwise report no speech.
                if (stopRequested && pcm.size() > RATE) {
                    l.onSpeechCaptured(toWav(pcm.toByteArray()));
                } else {
                    l.onNoSpeech();
                }
                return;
            }
            l.onSpeechCaptured(toWav(pcm.toByteArray()));
        } finally {
            try { rec.stop(); } catch (Throwable ignored) { }
            rec.release();
        }
    }

    private boolean isSilencedBySystem(AudioRecord rec) {
        try {
            List<AudioRecordingConfiguration> cfgs = am.getActiveRecordingConfigurations();
            for (AudioRecordingConfiguration c : cfgs) {
                if (c.getClientAudioSessionId() == rec.getAudioSessionId()) {
                    return c.isClientSilenced();
                }
            }
        } catch (Throwable ignored) { }
        return false;
    }

    /** True if any app other than us is capturing audio right now (e.g. the DAW recording a take). */
    static boolean someoneElseRecording(AudioManager am, int ourSessionId) {
        try {
            for (AudioRecordingConfiguration c : am.getActiveRecordingConfigurations()) {
                if (c.getClientAudioSessionId() == ourSessionId) continue;
                int src = c.getClientAudioSource();
                // Ignore assistant hotword listeners and speech recognizers ("Hey Google" etc.);
                // count only real recording sources such as a DAW take.
                if (src == MediaRecorder.AudioSource.VOICE_RECOGNITION || src == 1999 /* HOTWORD */) {
                    continue;
                }
                return true;
            }
        } catch (Throwable ignored) { }
        return false;
    }

    static byte[] toWav(byte[] pcm) {
        int dataLen = pcm.length;
        int byteRate = RATE * 2;
        byte[] h = new byte[44];
        writeStr(h, 0, "RIFF");
        writeInt(h, 4, 36 + dataLen);
        writeStr(h, 8, "WAVE");
        writeStr(h, 12, "fmt ");
        writeInt(h, 16, 16);
        writeShort(h, 20, 1);          // PCM
        writeShort(h, 22, 1);          // mono
        writeInt(h, 24, RATE);
        writeInt(h, 28, byteRate);
        writeShort(h, 32, 2);          // block align
        writeShort(h, 34, 16);         // bits
        writeStr(h, 36, "data");
        writeInt(h, 40, dataLen);
        byte[] out = new byte[44 + dataLen];
        System.arraycopy(h, 0, out, 0, 44);
        System.arraycopy(pcm, 0, out, 44, dataLen);
        return out;
    }

    private static void writeStr(byte[] b, int off, String s) {
        for (int i = 0; i < s.length(); i++) b[off + i] = (byte) s.charAt(i);
    }

    private static void writeInt(byte[] b, int off, int v) {
        b[off] = (byte) v; b[off + 1] = (byte) (v >> 8);
        b[off + 2] = (byte) (v >> 16); b[off + 3] = (byte) (v >> 24);
    }

    private static void writeShort(byte[] b, int off, int v) {
        b[off] = (byte) v; b[off + 1] = (byte) (v >> 8);
    }
}
