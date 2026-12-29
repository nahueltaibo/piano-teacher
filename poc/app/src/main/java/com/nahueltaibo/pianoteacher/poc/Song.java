package com.nahueltaibo.pianoteacher.poc;

import java.util.ArrayList;
import java.util.List;

/** Each entry is "notes:beats"; several MIDI numbers joined by "+" are played together. */
final class Song {
    static final class Step {
        final double beat, length;
        final int[] notes;
        Step(double beat, double length, int[] notes) { this.beat = beat; this.length = length; this.notes = notes; }
    }

    final String title;
    final List<Step> steps = new ArrayList<Step>();
    final double beats;

    private Song(String title, String body) {
        this.title = title;
        double at = 0;
        for (String s : body.trim().split("\\s+")) {
            String[] p = s.split(":");
            String[] n = p[0].split("\\+");
            int[] notes = new int[n.length];
            for (int i = 0; i < n.length; i++) notes[i] = Integer.parseInt(n[i]);
            double len = Double.parseDouble(p[1]);
            steps.add(new Step(at, len, notes));
            at += len;
        }
        beats = at;
    }

    static final Song[] ALL = {
        new Song("First notes: C D E",
            "60:1 60:1 62:1 62:1 64:1 64:1 62:2 60:1 62:1 64:1 62:1 60:1 64:1 60:2"),
        new Song("Ode to Joy",
            "64:1 64:1 65:1 67:1 67:1 65:1 64:1 62:1 60:1 60:1 62:1 64:1 64:1.5 62:0.5 62:2 "
          + "64:1 64:1 65:1 67:1 67:1 65:1 64:1 62:1 60:1 60:1 62:1 64:1 62:1.5 60:0.5 60:2"),
        new Song("Chords",
            "60+64:2 60+67:2 60+64+67:2 60+65+69:2 62+67+71:2 60+64+67:2 60+65+69:2 60+64+67:4"),
    };
}
