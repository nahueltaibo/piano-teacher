package com.nahueltaibo.pianoteacher.listen;

import java.io.File;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/**
 * Measures the note detector on the recordings from make.py. For playing:
 * heard: the notes the player was meant to play and did; wrong ok: a wrong key taken for the right one.
 * For voices, with the app waiting for one note after another: how many a minute it was given, and how many notes it reported.
 */
public final class Bench {
    private static final int[] OFF = {-12, -2, -1, 1, 2, 12};

    public static void main(String[] a) throws Exception {
        Map<String, double[]> sums = new TreeMap<>();
        try (Stream<Path> files = Files.list(Paths.get(a[0]))) {
            files.filter(p -> p.toString().endsWith(".wav")).collect(Collectors.toList()).parallelStream().forEach(p -> {
                String[] n = p.getFileName().toString().replace(".wav", "").split("-");
                double[] r = measure(p.toFile());
                synchronized (sums) { double[] s = sums.computeIfAbsent(n[0] + " " + n[1] + " " + n[n.length - 1], k -> new double[6]); for (int i = 0; i < 6; i++) s[i] += r[i]; }
            });
        }
        System.out.printf("%-26s %7s %9s %9s %12s%n", "playing", "strikes", "heard %", "wrong ok%", "delay ms");
        sums.forEach((k, s) -> { if (s[0] > 0) System.out.printf("%-26s %7.0f %9.1f %9.1f %12.0f%n", k, s[0], 100 * s[1] / s[0], 100 * s[2] / s[0], s[3] / Math.max(1, s[4])); });
        System.out.printf("%-26s %7s %9s %9s%n", "voices", "minutes", "given/min", "notes/min");
        sums.forEach((k, s) -> { if (s[0] == 0) System.out.printf("%-26s %7.1f %9.1f %9.1f%n", k, s[5], s[1] / s[5], s[2] / s[5]); });
    }

    private static double[] measure(File f) {
        try {
            byte[] raw = Files.readAllBytes(f.toPath());
            ShortBuffer sb = ByteBuffer.wrap(raw, 44, raw.length - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            float[] x = new float[sb.remaining()];
            for (int i = 0; i < x.length; i++) x[i] = sb.get() / 32768f;
            List<double[]> truth = new ArrayList<>();
            for (String l : Files.readAllLines(Paths.get(f.getPath().replace(".wav", ".txt")))) truth.add(Arrays.stream(l.split(" ")).mapToDouble(Double::parseDouble).toArray());
            double[] r = new double[6];
            r[5] = x.length / 44100.0 / 60;
            if (truth.isEmpty()) { voice(x, r); return r; }
            List<Object[]> right = play(x, truth, false), wrong = play(x, truth, true);
            for (int i = 0; i < truth.size(); i++) {
                Set<Integer> played = notes(truth.get(i));
                r[0]++;
                if (near(right, truth.get(i)[0]).containsAll(played)) r[1]++;
                Set<Integer> bad = near(wrong, truth.get(i)[0]);
                for (int m : played) if (!played.contains(m + OFF[i % 6]) && bad.contains(m + OFF[i % 6])) { r[2]++; break; }
            }
            for (Object[] e : right) { r[3] += 1000 * (Double) e[2]; r[4]++; }
            return r;
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    private static void voice(float[] x, double[] r) {
        Random random = new Random(3);
        int[] want = {60};
        NoteDetector[] d = new NoteDetector[1];
        d[0] = new NoteDetector((m, s, o, h) -> {
            r[2]++;
            for (int v : m) if (v == want[0]) { r[1]++; want[0] = 60 + random.nextInt(13); d[0].setExpected(want); break; }
        });
        d[0].setExpected(want);
        feed(d[0], x, i -> { });
    }

    private static List<Object[]> play(float[] x, List<double[]> truth, boolean wrong) {
        List<Object[]> out = new ArrayList<>();
        NoteDetector d = new NoteDetector((m, s, o, h) -> out.add(new Object[]{o / 44100.0, m, (h - o) / 44100.0}));
        int[] at = {-1};
        feed(d, x, i -> {
            int t = Math.max(0, at[0]);
            while (t + 1 < truth.size() && truth.get(t)[0] + .22 <= i / 44100.0) t++; // the strike before has been judged by now
            if (t == at[0]) return;
            at[0] = t;
            int off = wrong ? OFF[t % 6] : 0;
            d.setExpected(notes(truth.get(t)).stream().mapToInt(m -> m + off).toArray());
        });
        return out;
    }

    private static void feed(NoteDetector d, float[] x, java.util.function.IntConsumer before) {
        float[] b = new float[441];
        for (int i = 0; i + 441 <= x.length; i += 441) { before.accept(i); System.arraycopy(x, i, b, 0, 441); d.feed(b, 441); }
    }

    private static Set<Integer> notes(double[] t) { Set<Integer> s = new TreeSet<>(); for (int i = 1; i < t.length; i++) s.add((int) t[i]); return s; }

    private static Set<Integer> near(List<Object[]> heard, double t) {
        Set<Integer> s = new TreeSet<>();
        for (Object[] e : heard) if ((Double) e[0] > t - .05 && (Double) e[0] < t + .1) for (int m : (int[]) e[1]) s.add(m);
        return s;
    }
}
