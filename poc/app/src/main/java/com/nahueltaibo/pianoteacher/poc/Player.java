package com.nahueltaibo.pianoteacher.poc;

import java.util.Set;
import java.util.TreeSet;

/** Moves a song past the hit line and judges what is played. Learn mode waits; perform mode doesn't. */
final class Player {
    static final int AHEAD = 0, GOOD = 1, FIXED = 2, WRONG = 3, MISSED = 4;
    private static final double WINDOW = 0.35; // seconds either side of the line in perform mode

    final Song song;
    final boolean learn;
    final double bpm;
    final int[] state;
    double pos = -4; // beats; a four-beat run-up
    boolean waiting;
    String message = "";
    private final int[] slips;
    private final double[] error;
    private final java.util.List<Set<Integer>> got = new java.util.ArrayList<Set<Integer>>();

    Player(Song song, boolean learn, double bpm) {
        this.song = song;
        this.learn = learn;
        this.bpm = bpm;
        int n = song.steps.size();
        state = new int[n];
        slips = new int[n];
        error = new double[n];
        for (int i = 0; i < n; i++) got.add(new TreeSet<Integer>());
    }

    private boolean open(int i) { return state[i] == AHEAD || state[i] == WRONG; }

    /** Next step still to be played, or -1. */
    int target() {
        for (int i = 0; i < state.length; i++) if (open(i)) return i;
        return -1;
    }

    boolean done() { return target() < 0 && pos > song.beats + 1; }

    int[] expected() {
        int t = target();
        return t < 0 ? new int[0] : song.steps.get(t).notes;
    }

    void advance(double seconds) {
        double next = pos + seconds * bpm / 60;
        waiting = false;
        int t = target();
        if (learn) {
            if (t >= 0 && next >= song.steps.get(t).beat) {
                next = song.steps.get(t).beat;
                waiting = true;
            }
        } else {
            while (t >= 0 && next > song.steps.get(t).beat + WINDOW * bpm / 60) {
                state[t] = MISSED;
                t = target();
            }
        }
        pos = next;
    }

    /** @param ago seconds since the keys were struck. */
    void played(int[] notes, double ago) {
        if (notes.length == 0) return;
        double at = waiting ? pos : pos - ago * bpm / 60;
        int pick = -1;
        if (learn) {
            pick = target();
            if (pick >= 0 && song.steps.get(pick).beat - at > 1.05) pick = -1; // far too early: ignore
        } else {
            double bestDistance = WINDOW * bpm / 60;
            for (int i = 0; i < state.length; i++) {
                double d = Math.abs(song.steps.get(i).beat - at);
                if (open(i) && d <= bestDistance && matches(i, notes)) { bestDistance = d; pick = i; }
            }
        }
        if (pick < 0) { if (!learn) message = "Extra: " + Notes.join(notes); return; }
        int[] want = song.steps.get(pick).notes;
        if (!matches(pick, notes)) {
            slips[pick]++;
            state[pick] = WRONG;
            message = "You played " + Notes.join(notes) + ". Find " + Notes.join(want) + ".";
            return;
        }
        for (int n : notes) if (Notes.contains(want, n)) got.get(pick).add(n);
        if (got.get(pick).size() == want.length) {
            state[pick] = slips[pick] == 0 ? GOOD : FIXED;
            error[pick] = (at - song.steps.get(pick).beat) * 60 / bpm;
            message = "";
        } else {
            StringBuilder b = new StringBuilder("Still missing");
            for (int n : want) if (!got.get(pick).contains(n)) b.append(' ').append(Notes.name(n));
            message = b.toString();
        }
    }

    private boolean matches(int step, int[] notes) {
        for (int n : notes) if (Notes.contains(song.steps.get(step).notes, n)) return true;
        return false;
    }

    int count(int s) { int n = 0; for (int x : state) if (x == s) n++; return n; }

    String result() {
        int pct = Math.round(100f * count(GOOD) / state.length);
        if (learn) return pct + "% right first time (" + count(FIXED) + " corrected)";
        double sum = 0;
        for (int i = 0; i < state.length; i++) if (state[i] == GOOD) sum += Math.abs(error[i]);
        int hits = count(GOOD);
        return pct + "% of notes hit" + (hits == 0 ? "" : ", on average " + Math.round(1000 * sum / hits) + " ms off the beat");
    }
}
