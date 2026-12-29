package com.nahueltaibo.pianoteacher.listen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Hears piano notes in a mono 44.1 kHz stream. No Android classes, so it can be tested off the phone.
 *
 * 1. Spectral flux spots the moment something is struck.
 * 2. The spectrum just after the strike, minus the spectrum just before it, leaves only the new notes
 *    (notes still ringing cancel out).
 * 3. That difference is explained as a mix of per-note harmonic templates (non-negative fit).
 *
 * The notes the player is meant to play get a lower bar, because we only have to confirm them.
 */
final class NoteDetector {
    static final int RATE = 44100;
    static final int LOW = 36, HIGH = 96; // C2..C7

    interface Listener {
        /** @param onsetSample stream position of the strike; @param heardSample position when we decided. */
        void onNotes(int[] midi, float[] strength, long onsetSample, long heardSample);
    }

    private static final int HOP = 512, FLUX_N = 1024, WIN = 4096, FFT_N = 8192, RING = 1 << 15;
    private static final float BIN_HZ = (float) RATE / FFT_N;
    private static final int B0 = (int) (90 / BIN_HZ), B1 = (int) (5000 / BIN_HZ);

    // Tunable
    float minLevel = 0.0025f;      // RMS below this is treated as silence
    float fluxMargin = 6f;         // how far a strike must stand out
    float openThreshold = 0.35f;   // share of the strongest note needed for an unexpected note
    float expectedThreshold = 0.14f;

    private final Listener listener;
    private final float[] ring = new float[RING];
    private long total;
    private int sinceHop;
    private final Fft fluxFft = new Fft(FLUX_N), fft = new Fft(FFT_N);
    private final float[] fluxWin = hann(FLUX_N), win = hann(WIN);
    private final float[] prevMag = new float[FLUX_N / 2];
    private final float[] fr = new float[FLUX_N], fi = new float[FLUX_N];
    private final float[] re = new float[FFT_N], im = new float[FFT_N];
    private final float[] fluxHist = new float[20];
    private final float[] floor = new float[FLUX_N / 2];
    private int fluxPos;
    private float lastFlux, lastLastFlux;
    private int[] reported = new int[0];
    private long reportedAt = -RATE;
    private long lastOnset = -RATE;
    private final List<Long> pending = new ArrayList<Long>();
    private final float[][] templates = new float[HIGH - LOW + 1][];
    private volatile int[] expected = new int[0];
    private volatile float level;

    NoteDetector(Listener listener) {
        this.listener = listener;
        for (int m = LOW; m <= HIGH; m++) templates[m - LOW] = template(m);
    }

    void setExpected(int... midi) { expected = midi.clone(); }

    float level() { return level; }

    void feed(float[] x, int n) {
        for (int i = 0; i < n; i++) {
            ring[(int) (total++ & (RING - 1))] = x[i];
            if (++sinceHop == HOP) { sinceHop = 0; hop(); }
        }
    }

    private void hop() {
        if (total < WIN * 2) return;
        double sum = 0;
        for (int i = 0; i < FLUX_N; i++) {
            float v = ring[(int) ((total - FLUX_N + i) & (RING - 1))];
            sum += v * v;
            fr[i] = v * fluxWin[i];
            fi[i] = 0;
        }
        level = (float) Math.sqrt(sum / FLUX_N);
        fluxFft.run(fr, fi);
        float flux = 0;
        for (int k = 3; k < 140; k++) {
            float a = (float) Math.hypot(fr[k], fi[k]) / (FLUX_N / 4);
            // The room's steady noise in each band is learned, so a hiss or hum doesn't mask a strike.
            floor[k] = a < floor[k] ? 0.8f * floor[k] + 0.2f * a : floor[k] * 1.004f + 1e-8f;
            float mag = (float) Math.log1p(a / (4 * floor[k] + 3e-4f));
            float d = mag - prevMag[k];
            if (d > 0) flux += d;
            prevMag[k] = mag;
        }
        float[] sorted = fluxHist.clone();
        Arrays.sort(sorted);
        float threshold = sorted[sorted.length / 2] * 1.5f + fluxMargin;
        // Peak-pick one hop late so that the strike itself is chosen, not its shoulder.
        long at = total - HOP - FLUX_N / 2;
        if (lastFlux > threshold && lastFlux >= flux && lastFlux >= lastLastFlux
                && at - lastOnset > RATE * 0.05 && level > minLevel) {
            lastOnset = at;
            pending.add(at);
        }
        fluxHist[fluxPos++ % fluxHist.length] = flux;
        lastLastFlux = lastFlux;
        lastFlux = flux;

        while (!pending.isEmpty() && total >= pending.get(0) + WIN + HOP) analyse(pending.remove(0));
    }

    private void analyse(long onset) {
        float[] post = spectrum(onset + HOP / 2);
        float[] pre = spectrum(onset - WIN - HOP / 2);
        float max = 0, maxPost = 0, sumPost = 0, sumPre = 0;
        float[] x = new float[post.length];
        for (int k = 0; k < x.length; k++) {
            x[k] = Math.max(0, post[k] - pre[k]);
            max = Math.max(max, x[k]);
            maxPost = Math.max(maxPost, post[k]);
            sumPost += post[k];
            sumPre += pre[k];
        }
        // A note struck again before it faded leaves almost no difference: use the full sound instead.
        // But if the sound only got quieter, that was a key being released.
        boolean faint = max < 0.3f * maxPost;
        if (faint) {
            if (sumPost < releaseRatio * sumPre) return;
            x = post;
            max = maxPost;
        }
        if (max <= 0) return;
        // Square root compression keeps one loud harmonic from dominating the fit.
        for (int k = 0; k < x.length; k++) x[k] = (float) Math.sqrt(Math.max(0, x[k] / max - 0.004f));

        float[] g = fit(x);
        float top = 0;
        for (float v : g) top = Math.max(top, v);
        if (top < 0.05f) return;

        boolean[] wanted = new boolean[g.length];
        for (int w : expected) if (w >= LOW && w <= HIGH) wanted[w - LOW] = true;
        // Strongest first; each further note must bring sound the accepted ones can't explain.
        boolean[] tried = new boolean[g.length], on = new boolean[g.length];
        int count = 0;
        while (count < 6) {
            int best = -1;
            for (int i = 0; i < g.length; i++) if (!tried[i] && (best < 0 || g[i] > g[best])) best = i;
            if (best < 0 || g[best] < top * expectedThreshold) break;
            tried[best] = true;
            float need = wanted[best] && !crowded(best, g, wanted) ? expectedThreshold : openThreshold;
            if (g[best] < top * need) continue;
            if (count > 0 && !hasOwnSound(best, on, x, g[best] / top, wanted[best])) continue;
            on[best] = true;
            count++;
        }
        int[] notes = new int[count];
        float[] str = new float[count];
        int n = 0;
        for (int i = 0; i < g.length; i++) if (on[i]) { notes[n] = i + LOW; str[n++] = g[i] / top; }
        // A faint change is either a repeated note or a key release. Only believe it if a repeat is due.
        if (faint && expected.length > 0) {
            boolean due = false;
            for (int m : notes) due |= contains(expected, m);
            if (!due) return;
        }
        // One strike can trip the onset detector twice. Nobody repeats a key this fast.
        boolean echo = n > 0 && onset - reportedAt < RATE * 0.12;
        for (int m : notes) echo &= contains(reported, m);
        if (echo) return;
        reported = notes;
        reportedAt = onset;
        listener.onNotes(notes, str, onset, total);
    }

    /** A louder, unexpected note a semitone or tone away means this one is probably just its shadow. */
    private static boolean crowded(int i, float[] g, boolean[] wanted) {
        for (int d = -2; d <= 2; d++) {
            int j = i + d;
            if (d != 0 && j >= 0 && j < g.length && !wanted[j] && g[j] > g[i]) return true;
        }
        return false;
    }

    /** Rejects octave and fifth ghosts: checks the harmonics that no accepted note shares. */
    private boolean hasOwnSound(int i, boolean[] on, float[] x, float share, boolean wanted) {
        double f0 = hz(i + LOW), sum = 0;
        int free = 0;
        for (int h = 1; h <= 6; h++) {
            double f = f0 * h;
            if (f < 180 || f > 4900) continue;
            boolean shared = false;
            for (int j = 0; j < on.length && !shared; j++) {
                if (!on[j]) continue;
                double r = hz(j + LOW), m = Math.rint(f / r);
                shared = m >= 1 && Math.abs(f - m * r) < 22;
            }
            if (shared) continue;
            int k = (int) Math.round(f / BIN_HZ) - B0;
            float peak = 0;
            for (int q = Math.max(0, k - 1); q <= Math.min(x.length - 1, k + 2); q++) peak = Math.max(peak, x[q]);
            sum += peak;
            free++;
        }
        if (free == 0) return share > (wanted ? octaveWanted : octaveOpen);
        return sum / free > (wanted ? ownWanted : ownOpen);
    }

    float releaseRatio = 0.7f;
    float ownWanted = 0.12f, ownOpen = 0.22f, octaveWanted = 0.25f, octaveOpen = 0.6f;

    private static boolean contains(int[] a, int v) {
        for (int x : a) if (x == v) return true;
        return false;
    }

    private static double hz(int midi) { return 440 * Math.pow(2, (midi - 69) / 12.0); }

    private float[] spectrum(long start) {
        Arrays.fill(re, 0);
        Arrays.fill(im, 0);
        for (int i = 0; i < WIN; i++) re[i] = ring[(int) ((start + i) & (RING - 1))] * win[i];
        fft.run(re, im);
        float[] out = new float[B1 - B0];
        for (int k = B0; k < B1; k++) out[k - B0] = (float) Math.hypot(re[k], im[k]);
        return out;
    }

    /** Multiplicative-update non-negative fit: x ~= sum g[i] * templates[i]. */
    private float[] fit(float[] x) {
        int notes = templates.length;
        float[] g = new float[notes];
        Arrays.fill(g, 0.1f);
        float[] y = new float[x.length];
        for (int it = 0; it < 60; it++) {
            Arrays.fill(y, 1e-6f);
            for (int i = 0; i < notes; i++) {
                float gi = g[i];
                if (gi < 1e-5f) continue;
                float[] t = templates[i];
                for (int k = 0; k < y.length; k++) y[k] += gi * t[k];
            }
            for (int i = 0; i < notes; i++) {
                if (g[i] < 1e-5f) continue;
                float[] t = templates[i];
                float num = 0, den = 0.02f * x.length / 100f; // small sparsity penalty
                for (int k = 0; k < y.length; k++) { num += t[k] * x[k]; den += t[k] * y[k]; }
                g[i] *= num / den;
            }
        }
        return g;
    }

    private static float[] template(int midi) {
        double f0 = 440 * Math.pow(2, (midi - 69) / 12.0);
        double b = 0.0002 * Math.pow(2, (midi - 60) / 12.0); // strings run sharp in high harmonics
        float[] t = new float[B1 - B0];
        double width = 1.7 * RATE / WIN;
        for (int h = 1; h <= 20; h++) {
            double f = f0 * h * Math.sqrt(1 + b * h * h);
            if (f > 5000) break;
            double amp = Math.sqrt(Math.pow(h, -1.1) * Math.pow(0.93, h));
            for (int k = B0; k < B1; k++) {
                double d = Math.abs(k * BIN_HZ - f) / width;
                if (d < 1) t[k - B0] = (float) Math.max(t[k - B0], amp * Math.cos(d * Math.PI / 2));
            }
        }
        double norm = 0;
        for (float v : t) norm += v * v;
        norm = Math.sqrt(norm);
        for (int k = 0; k < t.length; k++) t[k] /= norm;
        return t;
    }

    private static float[] hann(int n) {
        float[] w = new float[n];
        for (int i = 0; i < n; i++) w[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / n));
        return w;
    }
}
