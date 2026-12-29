package com.nahueltaibo.pianoteacher.poc;

/** The few drawing calls the screens need. The screen is always 360 units high. */
interface Pen {
    int LEFT = 0, CENTER = 1, RIGHT = 2;
    float width();
    void rect(float x, float y, float w, float h, float radius, int color);
    /** Note head: a tilted oval. thickness 0 means filled. */
    void oval(float cx, float cy, float rx, float ry, float degrees, float thickness, int color);
    void line(float x1, float y1, float x2, float y2, float thickness, int color);
    void text(String s, float x, float baseline, float size, int align, boolean bold, int color);
}
