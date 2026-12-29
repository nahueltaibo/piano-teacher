package com.nahueltaibo.pianoteacher.listen;

/** Picks key presses out of a MIDI byte stream. */
final class MidiParser {
    interface Listener { void onKey(int midi); }

    private final Listener listener;
    private int status, first = -1;

    MidiParser(Listener listener) { this.listener = listener; }

    void feed(byte[] b, int offset, int count) {
        for (int i = offset; i < offset + count; i++) {
            int v = b[i] & 0xFF;
            if (v >= 0xF8) continue;                      // clock and "still here" messages, may appear anywhere
            if (v >= 0x80) { status = v; first = -1; continue; }
            int kind = status & 0xF0;
            if (kind == 0xC0 || kind == 0xD0 || kind == 0xF0 || status == 0) continue;
            if (first < 0) { first = v; continue; }
            if (kind == 0x90 && v > 0) listener.onKey(first);
            first = -1;                                   // the next pair may reuse this status byte
        }
    }
}
