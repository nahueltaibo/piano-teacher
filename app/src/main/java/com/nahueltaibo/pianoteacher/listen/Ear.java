package com.nahueltaibo.pianoteacher.listen;

/** Where the microphone and the cable report to. Called from any thread. */
public interface Ear {
    /** @param at seconds, on System.nanoTime's clock, when the keys were struck. */
    void heard(int[] midi, boolean cable, double at, double now);
    void mic(MicState state);
    void cableOn(boolean on);
    void cableStatus(String status);
}
