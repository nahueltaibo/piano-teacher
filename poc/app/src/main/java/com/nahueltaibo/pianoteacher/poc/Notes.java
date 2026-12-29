package com.nahueltaibo.pianoteacher.poc;

final class Notes {
    private static final String[] NAMES = {"C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B"};
    private static final int[] DIATONIC = {0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6};

    static String letter(int midi) { return NAMES[midi % 12]; }
    static String name(int midi) { return letter(midi) + (midi / 12 - 1); }
    static boolean black(int midi) { return letter(midi).length() > 1; }
    /** Staff position counted in lines and spaces. E4, the bottom treble line, is 30. */
    static int staffStep(int midi) { return (midi / 12 - 1) * 7 + DIATONIC[midi % 12]; }

    static String join(int[] midi) {
        StringBuilder b = new StringBuilder();
        for (int m : midi) b.append(b.length() > 0 ? " + " : "").append(name(m));
        return b.length() == 0 ? "nothing" : b.toString();
    }

    static boolean contains(int[] a, int v) {
        for (int x : a) if (x == v) return true;
        return false;
    }
}
