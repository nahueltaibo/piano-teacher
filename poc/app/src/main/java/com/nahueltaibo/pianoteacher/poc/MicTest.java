package com.nahueltaibo.pianoteacher.poc;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Asks for known notes and counts how often the mic agrees. In "trap" prompts the detector is told to
 * expect a different note from the one shown, to see whether it would wrongly approve a mistake.
 */
final class MicTest {
    static final class Prompt {
        final String group;
        final int[] show, hint;
        int[] heard; // null until played
        boolean skipped;
        Prompt(String group, int[] show, int[] hint) { this.group = group; this.show = show; this.hint = hint; }
        boolean trap() { return show != hint; }
        boolean pass() {
            if (skipped) return false;
            if (trap()) return !Notes.contains(heard, hint[0]);
            for (int n : show) if (!Notes.contains(heard, n)) return false;
            return true;
        }
    }

    static final String SINGLE = "Middle notes", LOW = "Low notes", HIGH = "High notes",
        REPEAT = "Same note again", TRAP = "Mistakes caught", TWO = "Two notes", CHORD = "Three-note chords";

    final List<Prompt> prompts = new ArrayList<Prompt>();
    int at;

    MicTest() {
        for (int n : new int[]{60, 64, 67, 62, 65, 71}) ask(SINGLE, n);
        for (int n : new int[]{62, 65, 60, 72, 69}) trap(n, new int[]{60, 64, 72, 60, 67}[prompts.size() - 6]);
        for (int n : new int[]{48, 52, 55, 41}) ask(LOW, n);
        for (int n : new int[]{74, 79, 84, 77}) ask(HIGH, n);
        for (int n : new int[]{64, 64, 64, 64}) ask(REPEAT, n);
        ask(TWO, 60, 64); ask(TWO, 60, 67); ask(TWO, 65, 69); ask(TWO, 48, 60); ask(TWO, 60, 72);
        ask(CHORD, 60, 64, 67); ask(CHORD, 60, 65, 69); ask(CHORD, 62, 67, 71); ask(CHORD, 57, 60, 64);
    }

    private void ask(String group, int... n) { prompts.add(new Prompt(group, n, n)); }
    private void trap(int show, int hint) { prompts.add(new Prompt(TRAP, new int[]{show}, new int[]{hint})); }

    Prompt current() { return at < prompts.size() ? prompts.get(at) : null; }

    private double lastAt = -10;

    /** Sounds within half a second belong to the same prompt: a chord is rarely struck all at once. */
    void heard(int[] notes, double now) {
        if (notes.length == 0) return;
        if (at > 0 && now - lastAt < 0.5) {
            Prompt was = prompts.get(at - 1);
            TreeSet<Integer> all = new TreeSet<Integer>();
            for (int n : was.heard) all.add(n);
            for (int n : notes) all.add(n);
            was.heard = new int[all.size()];
            int i = 0;
            for (int n : all) was.heard[i++] = n;
            return;
        }
        Prompt p = current();
        if (p != null) { p.heard = notes; at++; lastAt = now; }
    }
    void nothingHeard() { Prompt p = current(); if (p != null) { p.skipped = true; p.heard = new int[0]; at++; } }
    void redo() { lastAt = -10; if (at > 0) { at--; Prompt p = prompts.get(at); p.heard = null; p.skipped = false; } }

    /** {passed, total} */
    int[] tally(String group) {
        int[] r = new int[2];
        for (Prompt p : prompts) if (p.heard != null && p.group.equals(group)) { r[1]++; if (p.pass()) r[0]++; }
        return r;
    }

    static final String[] GROUPS = {SINGLE, TRAP, LOW, HIGH, REPEAT, TWO, CHORD};

    String report() {
        StringBuilder b = new StringBuilder("Mic test\n");
        for (String g : GROUPS) { int[] t = tally(g); b.append(g).append(": ").append(t[0]).append('/').append(t[1]).append('\n'); }
        for (Prompt p : prompts) if (p.heard != null && !p.pass())
            b.append("  ").append(p.group).append(": asked ").append(Notes.join(p.show))
             .append(p.trap() ? " (expecting " + Notes.join(p.hint) + ")" : "")
             .append(", heard ").append(Notes.join(p.heard)).append('\n');
        return b.toString();
    }
}
