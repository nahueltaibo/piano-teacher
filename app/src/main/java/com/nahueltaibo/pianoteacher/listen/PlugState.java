package com.nahueltaibo.pianoteacher.listen;

/** Decides when a USB piano may be opened: once its plug has settled and the last connection is fully closed. */
final class PlugState {
    static final double SETTLE = 1.5, CLOSING_CHECK = 0.2;

    private double since = -1;
    private boolean reading, closing;

    void attached(double now) { since = now; }
    void detached() { since = -1; }
    void opened() { reading = true; }
    void closing() { reading = false; closing = true; }
    void closed() { reading = closing = false; }

    /** @return seconds to wait before trying to open it, or -1 when there is nothing to open. */
    double delay(double now) {
        if (since < 0 || reading) return -1;
        return Math.max(closing ? CLOSING_CHECK : 0, since + SETTLE - now);
    }
}
