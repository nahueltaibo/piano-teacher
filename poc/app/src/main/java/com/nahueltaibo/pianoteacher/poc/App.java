package com.nahueltaibo.pianoteacher.poc;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/** All screens and their state. Knows nothing about Android. */
final class App {
    interface Host { void share(String text); void expect(int[] midi); void askForMic(); void connectPiano(); }

    static final int HOME = 0, TEST = 1, COMPARE = 2, SONGS = 3, PLAY = 4;
    private static final int PAPER = 0xFFFFFFFF, WASH = 0xFFEEF1F5, INK = 0xFF18222F, SOFT = 0xFF5B6775, FAINT = 0xFFC9D0D8,
        BLUE = 0xFF2358D1, GREEN = 0xFF16804A, AMBER = 0xFFB46A00, RED = 0xFFC92F2F;

    private static final class Heard { int[] notes; boolean cable; double struck, at; }
    private static final class Button { float x, y, w, h; Runnable action; }

    final ConcurrentLinkedQueue<Heard> inbox = new ConcurrentLinkedQueue<Heard>();
    private final Host host;
    private List<Button> buttons = new ArrayList<Button>();
    int screen = HOME;
    volatile String micStatus = "Microphone is off", cableStatus = "";
    volatile boolean micOn, cableOn, cableRetry;
    volatile float level;
    private double now, last;
    private String heardText = "";
    private int[] heardNotes = new int[0];
    private double heardAt = -10;
    MicTest test = new MicTest();
    Compare compare = new Compare();
    Player player;
    private Song song = Song.ALL[0];
    private boolean learn = true, useCable;
    private int bpm = 60;
    private int frames, slowFrames;
    String deviceInfo = "";

    App(Host host) { this.host = host; }

    void heard(int[] notes, boolean cable, double struck, double at) {
        Heard h = new Heard();
        h.notes = notes; h.cable = cable; h.struck = struck; h.at = at;
        inbox.add(h);
    }

    void tap(float x, float y) {
        for (Button b : buttons) if (x >= b.x && x <= b.x + b.w && y >= b.y && y <= b.y + b.h) { b.action.run(); return; }
    }

    /** @return false when there is nothing to go back to. */
    boolean back() {
        if (screen == HOME) return false;
        go(screen == PLAY ? SONGS : HOME);
        return true;
    }

    private void go(int s) { screen = s; heardAt = -10; }

    void frame(Pen p, double time) {
        double dt = last == 0 ? 0 : time - last;
        last = now = time;
        buttons = new ArrayList<Button>();
        for (Heard h; (h = inbox.poll()) != null; ) route(h);
        compare.tick(now);
        if (cableOn && !micOn) useCable = true;
        if (screen == PLAY && player != null) {
            frames++;
            if (dt > 0.025) slowFrames++;
            player.advance(Math.min(dt, 0.1));
        }
        host.expect(screen == TEST && test.current() != null ? test.current().hint
            : screen == PLAY && player != null ? player.expected() : new int[0]);

        p.rect(0, 0, p.width(), 360, 0, PAPER);
        if (screen == HOME) home(p);
        else if (screen == TEST) test(p);
        else if (screen == COMPARE) compare(p);
        else if (screen == SONGS) songs(p);
        else play(p);
    }

    private void route(Heard h) {
        if (h.notes.length > 0) { heardNotes = h.notes; heardAt = now; heardText = Notes.join(h.notes) + (h.cable ? "  (cable)" : "  (mic)"); }
        if (screen == TEST && !h.cable) test.heard(h.notes, now);
        if (screen == COMPARE) {
            if (h.cable) compare.cable(h.notes[0], h.struck);
            else compare.mic(h.notes, h.struck, h.at);
        }
        if (screen == PLAY && player != null && h.cable == useCable) player.played(h.notes, now - h.struck);
    }

    // ---- screens ----

    private void home(Pen p) {
        float w = p.width();
        p.text("Piano teacher: listening test", 24, 40, 20, Pen.LEFT, true, INK);
        status(p, 24, 70, micOn, micStatus);
        status(p, 24, 92, cableOn, cableStatus);
        if (cableRetry) button(p, w - 174, 58, 150, 40, "Connect piano", true, new Runnable() { public void run() { host.connectPiano(); } });
        else if (!micOn) button(p, w - 174, 58, 150, 40, "Turn on mic", true, new Runnable() { public void run() { host.askForMic(); } });
        else meter(p, w - 174, 66, 150);

        float gap = 14, cw = (w - 48 - 2 * gap) / 3;
        card(p, 24, cw, "1  Mic test", "Play 32 notes and", "chords as asked", true, new Runnable() {
            public void run() { test = new MicTest(); go(TEST); } });
        card(p, 24 + cw + gap, cw, "2  Mic or cable", cableOn ? "Play anything, see" : "Connect a USB", cableOn ? "what the mic misses" : "cable to use this", cableOn, new Runnable() {
            public void run() { compare = new Compare(); go(COMPARE); } });
        card(p, 24 + 2 * (cw + gap), cw, "3  Moving staff", "Play a song in", "learn or perform", true, new Runnable() {
            public void run() { useCable = cableOn; go(SONGS); } });

        boolean fresh = now - heardAt < 2;
        p.text(fresh ? heardText : heardNotes.length > 0 ? "Last note: " + heardText : "Play a key to check that it's heard", 24, 262, 16, Pen.LEFT, fresh, fresh ? INK : SOFT);
        keyboard(p, 24, 276, w - 48, 66, fresh ? heardNotes : new int[0], BLUE);
    }

    private void test(Pen p) {
        float w = p.width();
        final MicTest.Prompt q = test.current();
        header(p, q == null ? "Mic test: results" : "Mic test   " + (test.at + 1) + " of " + test.prompts.size());
        if (q == null) {
            for (int i = 0; i < MicTest.GROUPS.length; i++) {
                int[] t = test.tally(MicTest.GROUPS[i]);
                float y = 84 + i * 32;
                p.text(MicTest.GROUPS[i], 24, y, 16, Pen.LEFT, false, INK);
                p.text(t[0] + " of " + t[1], 260, y, 16, Pen.RIGHT, true, t[0] == t[1] ? GREEN : t[0] * 2 >= t[1] ? AMBER : RED);
            }
            p.text("“Mistakes caught”: the app secretly", 300, 84, 14, Pen.LEFT, false, SOFT);
            p.text("expected another note. It should", 300, 104, 14, Pen.LEFT, false, SOFT);
            p.text("not approve what you played.", 300, 124, 14, Pen.LEFT, false, SOFT);
            button(p, 300, 150, 200, 44, "Share results", true, new Runnable() { public void run() { host.share(deviceInfo + "\n" + test.report()); } });
            button(p, 300, 206, 200, 44, "Run it again", false, new Runnable() { public void run() { test = new MicTest(); } });
            return;
        }
        if (!micOn) {
            p.text("The test is paused: the microphone isn't working", w / 2, 120, 18, Pen.CENTER, true, RED);
            p.text(micStatus, w / 2, 150, 14, Pen.CENTER, false, INK);
            button(p, w / 2 - 80, 180, 160, 44, "Try mic again", true, new Runnable() { public void run() { host.askForMic(); } });
            return;
        }
        p.text(q.show.length == 1 ? "Play this note once" : "Play these together", w / 2, 84, 16, Pen.CENTER, false, SOFT);
        p.text(Notes.join(q.show), w / 2, 140, 48, Pen.CENTER, true, INK);
        if (test.at > 0) {
            MicTest.Prompt was = test.prompts.get(test.at - 1);
            p.text("Last one: heard " + Notes.join(was.heard), w / 2, 172, 14, Pen.CENTER, false, SOFT);
        }
        meter(p, w / 2 - 75, 186, 150);
        keyboard(p, 24, 204, w - 48, 84, q.show, BLUE);
        button(p, 24, 304, 190, 42, "It didn't hear me", false, new Runnable() { public void run() { test.nothingHeard(); } });
        if (test.at > 0) button(p, 226, 304, 190, 42, "I slipped, go back", false, new Runnable() { public void run() { test.redo(); } });
    }

    private void compare(Pen p) {
        float w = p.width();
        header(p, "Mic against cable");
        p.text(!cableOn ? cableStatus : micOn ? "Play anything with the piano's speakers on. The cable knows exactly what you pressed."
            : "The mic is off, so this shows the cable only.", 24, 78, 14, Pen.LEFT, false, SOFT);
        int keys = compare.hit + compare.missed;
        figure(p, 24, "Heard by mic", keys == 0 || !micOn ? "–" : Math.round(100f * compare.hit / keys) + "%", GREEN);
        figure(p, 174, "Keys pressed", "" + keys, INK);
        figure(p, 324, "Not played", micOn ? "" + compare.extra : "–", compare.extra > 0 ? RED : INK);
        figure(p, 474, "Mic delay", compare.hit == 0 ? "–" : compare.delayMs() + " ms", INK);
        keyboard(p, 24, 186, w - 48, 90, now - heardAt < 1 ? heardNotes : new int[0], BLUE);
        if (heardNotes.length > 0) p.text("Last note: " + heardText, 24, 295, 14, Pen.LEFT, false, INK);
        button(p, 24, 304, 170, 42, "Share results", true, new Runnable() { public void run() { host.share(deviceInfo + "\n" + compare.report()); } });
        button(p, 206, 304, 120, 42, "Start over", false, new Runnable() { public void run() { compare = new Compare(); } });
    }

    private void songs(Pen p) {
        header(p, "Moving staff");
        String[] titles = new String[Song.ALL.length];
        for (int i = 0; i < titles.length; i++) titles[i] = Song.ALL[i].title;
        choice(p, 72, "Song", titles, indexOf(song), new Pick() { public void at(int i) { song = Song.ALL[i]; } });
        choice(p, 128, "Mode", new String[]{"Learn (waits)", "Perform (keeps going)"}, learn ? 0 : 1, new Pick() { public void at(int i) { learn = i == 0; } });
        final int[] speeds = {40, 60, 80, 100};
        int s = 0;
        while (speeds[s] != bpm) s++;
        choice(p, 184, "Speed", new String[]{"40", "60", "80", "100"}, s, new Pick() { public void at(int i) { bpm = speeds[i]; } });
        choice(p, 240, "Listen by", cableOn ? new String[]{micOn ? "Mic" : "Mic (off)", "Cable"} : new String[]{micOn ? "Mic" : "Mic (off)"}, useCable && cableOn ? 1 : 0, new Pick() { public void at(int i) { useCable = i == 1; } });
        if (!micOn && !cableOn) p.text("Connect the piano or turn on the mic first", 290, 328, 14, Pen.LEFT, false, RED);
        button(p, 114, 300, 160, 46, "Start", true, new Runnable() { public void run() { start(); } });
    }

    private void start() {
        if (!cableOn) useCable = false;
        player = new Player(song, learn, bpm);
        frames = slowFrames = 0;
        go(PLAY);
    }

    private void play(Pen p) {
        float w = p.width(), hit = w / 3, sp = 18, bottom = 196, beat = 84;
        header(p, song.title);
        // staff
        for (int i = 0; i < 5; i++) p.line(0, bottom - i * sp, w, bottom - i * sp, 1.2f, SOFT);
        // letter lane
        p.rect(0, 252, w, 40, 0, WASH);
        // hit line
        boolean stuck = player.waiting && player.target() >= 0;
        int lineColor = stuck && player.state[player.target()] == Player.WRONG ? RED : BLUE;
        p.rect(hit - 15, 84, 30, 208, 8, (lineColor & 0xFFFFFF) | 0x22000000);
        p.line(hit, 84, hit, 292, 2, lineColor);

        for (int i = 0; i < player.state.length; i++) {
            Song.Step s = song.steps.get(i);
            float x = hit + (float) (s.beat - player.pos) * beat;
            if (x < -30 || x > w + 30) continue;
            int st = player.state[i];
            int c = st == Player.GOOD ? GREEN : st == Player.FIXED ? AMBER : st == Player.AHEAD ? INK : RED;
            StringBuilder letters = new StringBuilder();
            float lowY = -1000, highY = 1000;
            for (int n : s.notes) {
                int step = Notes.staffStep(n) - 30;
                float y = bottom - step * sp / 2;
                for (int l = -2; l >= step; l -= 2) p.line(x - 16, bottom - l * sp / 2, x + 16, bottom - l * sp / 2, 1.4f, SOFT);
                p.oval(x, y, 10.5f, 7.5f, -20, s.length >= 2 ? 3 : 0, c);
                lowY = Math.max(lowY, y);
                highY = Math.min(highY, y);
                letters.append(letters.length() > 0 ? " " : "").append(Notes.letter(n));
            }
            if (s.length < 4) {
                boolean up = lowY > bottom - 2 * sp;
                float sx = x + (up ? 9.6f : -9.6f);
                p.line(sx, up ? lowY - 3 : highY + 3, sx, up ? highY - 52 : lowY + 52, 2, c);
                if (s.length < 1) p.line(sx, up ? highY - 52 : lowY + 52, sx + 11, up ? highY - 34 : lowY + 34, 2.6f, c);
            }
            if (s.length == 1.5) p.oval(x + 17, highY - 3, 2.4f, 2.4f, 0, 0, c);
            p.text(letters.toString(), x, 279, s.notes.length > 1 ? 16 : 20, Pen.CENTER, true, c);
        }

        if (player.done()) {
            p.rect(w / 2 - 230, 96, 460, 150, 12, PAPER);
            p.rect(w / 2 - 230, 96, 460, 150, 12, 0x142358D1);
            p.text("Done", w / 2, 132, 22, Pen.CENTER, true, INK);
            p.text(player.result(), w / 2, 160, 15, Pen.CENTER, false, INK);
            button(p, w / 2 - 170, 184, 160, 44, "Play again", true, new Runnable() { public void run() { start(); } });
            button(p, w / 2 + 10, 184, 160, 44, "Share result", false, new Runnable() { public void run() {
                host.share(deviceInfo + "\n" + song.title + ", " + (learn ? "learn" : "perform") + ", " + bpm + " bpm, " + (useCable ? "cable" : "mic")
                    + "\n" + player.result() + "\nslow frames: " + slowFrames + " of " + frames + "\n"); } });
        }
        String m = player.message.length() > 0 ? player.message : stuck ? "Waiting for " + Notes.join(player.expected()) : "";
        boolean bad = stuck && player.state[player.target()] == Player.WRONG;
        p.text(m, 24, 326, 16, Pen.LEFT, bad, bad ? RED : SOFT);
        p.text("Smoothness: " + slowFrames + " slow frames of " + frames, w - 24, 326, 12, Pen.RIGHT, false, SOFT);
        if (useCable ? !cableOn : !micOn) p.text(useCable ? cableStatus : micStatus, w - 24, 346, 13, Pen.RIGHT, true, RED);
        else if (!useCable) meter(p, w - 174, 338, 150);
    }

    // ---- parts ----

    private interface Pick { void at(int i); }

    private static int indexOf(Song s) { for (int i = 0; i < Song.ALL.length; i++) if (Song.ALL[i] == s) return i; return 0; }

    private void header(Pen p, String title) {
        button(p, 24, 14, 72, 36, "Back", false, new Runnable() { public void run() { back(); } });
        p.text(title, 112, 38, 18, Pen.LEFT, true, INK);
    }

    private void choice(Pen p, float y, String label, String[] options, int chosen, final Pick pick) {
        p.text(label, 24, y + 25, 15, Pen.LEFT, false, SOFT);
        float x = 114;
        for (int i = 0; i < options.length; i++) {
            final int k = i;
            float w = 34 + options[i].length() * 8.2f;
            button(p, x, y, w, 40, options[i], i == chosen, new Runnable() { public void run() { pick.at(k); } });
            x += w + 8;
        }
    }

    private void button(Pen p, float x, float y, float w, float h, String label, boolean strong, Runnable action) {
        p.rect(x, y, w, h, 8, strong ? BLUE : WASH);
        p.text(label, x + w / 2, y + h / 2 + 5.5f, 15, Pen.CENTER, true, strong ? PAPER : INK);
        add(x, y, w, h, action);
    }

    private void card(Pen p, float x, float w, String title, String a, String b, boolean on, Runnable action) {
        p.rect(x, 116, w, 112, 10, on ? BLUE : WASH);
        p.text(title, x + 16, 148, 18, Pen.LEFT, true, on ? PAPER : SOFT);
        p.text(a, x + 16, 180, 14, Pen.LEFT, false, on ? PAPER : SOFT);
        p.text(b, x + 16, 200, 14, Pen.LEFT, false, on ? PAPER : SOFT);
        if (on) add(x, 116, w, 112, action);
    }

    private void add(float x, float y, float w, float h, Runnable action) {
        Button b = new Button();
        b.x = x; b.y = y; b.w = w; b.h = h; b.action = action;
        buttons.add(b);
    }

    private void figure(Pen p, float x, String label, String value, int color) {
        p.text(value, x, 136, 32, Pen.LEFT, true, color);
        p.text(label, x, 160, 14, Pen.LEFT, false, SOFT);
    }

    private void status(Pen p, float x, float y, boolean on, String text) {
        p.oval(x + 5, y - 5, 5, 5, 0, on ? 0 : 1.6f, on ? GREEN : SOFT);
        p.text(text, x + 18, y, 14, Pen.LEFT, false, INK);
    }

    private void meter(Pen p, float x, float y, float w) {
        float db = (float) (20 * Math.log10(level + 1e-6)); // -60..-6 dB
        float v = Math.max(0, Math.min(1, (db + 60) / 54));
        p.rect(x, y, w, 8, 4, WASH);
        if (v > 0.03f) p.rect(x, y, w * v, 8, 4, GREEN);
    }

    private void keyboard(Pen p, float x, float y, float w, float h, int[] lit, int color) {
        int lo = 36, hi = 84, whites = 29;
        float kw = w / whites;
        int i = 0;
        for (int m = lo; m <= hi; m++) {
            if (Notes.black(m)) continue;
            boolean on = Notes.contains(lit, m);
            p.rect(x + i * kw, y, kw - 1.5f, h, 3, on ? color : WASH);
            if (m % 12 == 0) p.text(Notes.name(m), x + i * kw + (kw - 1.5f) / 2, y + h - 7, 10, Pen.CENTER, false, on ? PAPER : SOFT);
            i++;
        }
        i = 0;
        for (int m = lo; m <= hi; m++) {
            if (!Notes.black(m)) { i++; continue; }
            p.rect(x + i * kw - kw * 0.32f, y, kw * 0.6f, h * 0.6f, 2, Notes.contains(lit, m) ? color : INK);
        }
    }
}
