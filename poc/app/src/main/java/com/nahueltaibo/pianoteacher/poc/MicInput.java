package com.nahueltaibo.pianoteacher.poc;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.SystemClock;
import android.util.Log;

/** Streams the microphone into the detector on its own thread. */
final class MicInput {
    private static final String TAG = "PianoMic";
    private static final int[] RATES = {44100, 48000, 16000};
    private static final String REFUSED = "the device refused to start it";
    private static final long GAP_MS = 150, SILENT_MS = 1500;

    private final Context context;
    private final App app;
    private volatile Thread current; // the only thread allowed to use the mic
    private volatile NoteDetector detector;

    MicInput(Context context, App app) { this.context = context; this.app = app; }

    void expect(int[] midi) { NoteDetector d = detector; if (d != null) d.setExpected(midi); }

    void start() {
        final Thread before = current;
        if (before != null && before.isAlive()) return;
        Thread thread = new Thread(new Runnable() { public void run() { listen(); } }, "mic");
        current = thread;
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.start();
    }

    void stop() {
        current = null; // the thread notices and ends by itself, so a stuck driver can't freeze the screen
        app.micOn = false;
        app.micStatus = "Microphone is off";
        app.level = 0;
    }

    private boolean running() { return current == Thread.currentThread(); }

    private synchronized void listen() { // waits here until an earlier thread has let go of the mic
        // Prefer a source without voice clean-up: noise suppression eats sustained piano notes.
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        boolean raw = "true".equals(am.getProperty("android.media.property.SUPPORT_AUDIO_SOURCE_UNPROCESSED"));
        int[] sources = raw
            ? new int[]{9 /* UNPROCESSED */, MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.CAMCORDER}
            : new int[]{MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.CAMCORDER};
        app.micStatus = "Starting the microphone…";
        String error = "";
        for (int rate : RATES) {
            boolean refused = true;
            for (int source : sources) {
                if (!running()) return;
                error = attempt(source, rate);
                if (!running()) return;
                app.micOn = false;
                app.level = 0;
                refused &= error == REFUSED;
                Log.w(TAG, name(source) + " " + rate + " Hz: " + error);
                SystemClock.sleep(GAP_MS);
            }
            // The driver itself is failing. More rates won't help, and hammering it might hurt.
            if (refused) break;
        }
        if (!running()) return;
        app.micStatus = "Mic failed: " + error;
        Log.e(TAG, "gave up: " + error);
    }

    /** Listens until stopped or broken. @return what went wrong. */
    private String attempt(int source, int rate) {
        AudioRecord rec = null;
        try {
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) return "rate not supported (" + min + ")";
            rec = new AudioRecord(source, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, rate / 5));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) return "couldn't open it";
            // A driver refusal doesn't throw: it only shows in the recording state.
            rec.startRecording();
            if (rec.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) return REFUSED;
            return pump(rec, source, rate);
        } catch (RuntimeException e) {
            return e.getClass().getSimpleName() + ": " + e.getMessage();
        } finally {
            if (rec != null) rec.release();
        }
    }

    private String pump(AudioRecord rec, int source, int rate) {
        final long[] clock = new long[2]; // {samples fed, nanoTime of the last read}
        NoteDetector d = new NoteDetector(new NoteDetector.Listener() {
            public void onNotes(int[] midi, float[] strength, long onset, long heard) {
                double at = clock[1] / 1e9;
                app.heard(midi, false, at - (clock[0] - onset) / (double) NoteDetector.RATE, System.nanoTime() / 1e9);
            }
        });
        detector = d;
        Resampler resampler = rate == NoteDetector.RATE ? null : new Resampler(rate, NoteDetector.RATE);
        short[] in = new short[441];
        float[] x = new float[441], y = new float[Resampler.capacity(441, rate, NoteDetector.RATE)];
        long began = SystemClock.elapsedRealtime(), lastData = began;
        boolean sound = false;
        while (running()) {
            int n = rec.read(in, 0, in.length, AudioRecord.READ_NON_BLOCKING);
            long now = SystemClock.elapsedRealtime();
            if (n < 0) return "it stopped (error " + n + ")";
            if (n == 0) {
                if (now - lastData > SILENT_MS) return "no sound data arrives";
                SystemClock.sleep(5);
                continue;
            }
            lastData = now;
            for (int i = 0; i < n; i++) { x[i] = in[i] / 32768f; sound |= in[i] != 0; }
            if (!sound) {
                if (now - began > SILENT_MS) return "it only delivers silence";
                continue;
            }
            if (!app.micOn) {
                app.micStatus = "Microphone is on (" + (source == 9 ? "raw sound" : "may be filtered") + ", " + rate / 1000 + " kHz)";
                app.micOn = true;
                Log.i(TAG, name(source) + " " + rate + " Hz: sound data arriving");
            }
            float[] fed = x;
            if (resampler != null) { n = resampler.run(x, n, y); fed = y; }
            clock[0] += n;
            clock[1] = System.nanoTime();
            d.feed(fed, n);
            app.level = d.level();
        }
        return "stopped";
    }

    private static String name(int source) {
        return source == 9 ? "UNPROCESSED" : source == MediaRecorder.AudioSource.MIC ? "MIC"
            : source == MediaRecorder.AudioSource.CAMCORDER ? "CAMCORDER" : "VOICE_RECOGNITION";
    }
}
