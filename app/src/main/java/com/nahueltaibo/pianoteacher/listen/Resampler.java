package com.nahueltaibo.pianoteacher.listen;

/** Streaming linear resampler, so mics that only run at another rate can still feed the 44.1 kHz detector. */
final class Resampler {
    private final double step; // input samples per output sample
    private double pos = 1;    // next output position, where 0 is the previous block's last sample
    private float prev;

    Resampler(int from, int to) { step = (double) from / to; }

    static int capacity(int n, int from, int to) { return (int) Math.ceil((double) n * to / from) + 2; }

    /** @return samples written to out, which must hold capacity(n, from, to). */
    int run(float[] in, int n, float[] out) {
        if (n == 0) return 0;
        int made = 0;
        for (; pos <= n; pos += step) {
            int i = (int) pos;
            float a = i == 0 ? prev : in[i - 1], b = i < n ? in[i] : a;
            out[made++] = (float) (a + (b - a) * (pos - i));
        }
        pos -= n;
        prev = in[n - 1];
        return made;
    }
}
