package com.nahueltaibo.pianoteacher.listen;

/** Reads key presses out of raw USB-MIDI transfers, which carry 4-byte event packets. */
final class UsbMidiParser {
    interface Listener { void onKey(int midi, int velocity); void onRelease(int midi); }

    private final Listener listener;

    UsbMidiParser(Listener listener) { this.listener = listener; }

    void feed(byte[] b, int count) {
        for (int i = 0; i + 4 <= count; i += 4) {
            int kind = b[i] & 0x0F, status = b[i + 1] & 0xF0, note = b[i + 2] & 0xFF, velocity = b[i + 3] & 0xFF;
            // Kind and status must agree; that also skips zero padding, clock and active sensing.
            if (kind != status >> 4 || note > 127 || velocity > 127) continue;
            if (kind == 9 && velocity > 0) listener.onKey(note, velocity);
            else if (kind == 9 || kind == 8) listener.onRelease(note);
        }
    }
}
