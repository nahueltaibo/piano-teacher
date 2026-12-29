package com.nahueltaibo.pianoteacher.poc;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Uses the cable as the truth and scores the mic against it while you play freely. */
final class Compare {
    private static final double MATCH = 0.25; // seconds between key press and the mic's estimate of it

    private static final class Key { int midi; double at; }

    int hit, missed, extra;
    private double delaySum;
    private final List<Key> keys = new ArrayList<Key>(), sounds = new ArrayList<Key>();

    void cable(int midi, double now) { add(keys, midi, now); }

    /** @param struck when the mic thinks it was struck; @param now when it told us. */
    void mic(int[] notes, double struck, double now) {
        for (int n : notes) {
            Key k = take(keys, n, struck);
            if (k != null) { hit++; delaySum += now - k.at; } else add(sounds, n, struck);
        }
    }

    void tick(double now) {
        missed += expire(keys, now);
        extra += expire(sounds, now);
    }

    private static int expire(List<Key> list, double now) {
        int n = 0;
        for (Iterator<Key> i = list.iterator(); i.hasNext(); ) if (now - i.next().at > 1) { i.remove(); n++; }
        return n;
    }

    private static void add(List<Key> list, int midi, double at) { Key k = new Key(); k.midi = midi; k.at = at; list.add(k); }

    private static Key take(List<Key> list, int midi, double at) {
        for (Iterator<Key> i = list.iterator(); i.hasNext(); ) {
            Key k = i.next();
            if (k.midi == midi && Math.abs(k.at - at) < MATCH) { i.remove(); return k; }
        }
        return null;
    }

    int delayMs() { return hit == 0 ? 0 : (int) Math.round(1000 * delaySum / hit); }

    String report() {
        return "Mic against cable\nkeys pressed: " + (hit + missed) + "\nheard by mic: " + hit + "\nmissed: " + missed
            + "\nheard but not played: " + extra + "\nmic is " + delayMs() + " ms behind the cable\n";
    }
}
