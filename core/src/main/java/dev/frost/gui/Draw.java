package dev.frost.gui;

import dev.frost.hud.Renderer;

/** Drawing helpers on top of Renderer: cards, switches, rings, dashes, big text. */
final class Draw {
    private Draw() {}

    static void roundRect(Renderer r, int x, int y, int w, int h, int rad, int argb) { r.roundRect(x, y, w, h, rad, argb); }

    /** Filled rounded box with a 1px rounded border. */
    static void card(Renderer r, int x, int y, int w, int h, int fill, int border) { card(r, x, y, w, h, 5, fill, border); }

    static void card(Renderer r, int x, int y, int w, int h, int rad, int fill, int border) {
        r.roundRect(x, y, w, h, rad, border);
        r.roundRect(x + 1, y + 1, w - 2, h - 2, Math.max(1, rad - 1), fill);
    }

    static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int out = 0;
        for (int shift = 24; shift >= 0; shift -= 8) {
            int ca = (a >>> shift) & 255, cb = (b >>> shift) & 255;
            out |= (Math.round(ca + (cb - ca) * t) & 255) << shift;
        }
        return out;
    }

    static int alpha(int argb, float a) { return (Math.round(((argb >>> 24) & 255) * a) << 24) | (argb & 0xFFFFFF); }

    /** Animated switch: anim 0 = off, 1 = on. 22x12, round knob. */
    static void sw(Renderer r, int x, int y, float anim, int offColor, int onColor) {
        r.roundRect(x, y, 22, 12, 6, lerp(offColor, onColor, anim));
        r.dot(x + 6 + 10 * anim, y + 6, 4f, 0xFFFFFFFF);
    }

    /** Circular progress ring starting at the top, clockwise. Opaque colors so overlaps never look beaded. */
    static void ring(Renderer r, float cx, float cy, float radius, float thick, float frac, int color, int track) {
        int n = 96;
        int lit = Math.round(Math.max(0, Math.min(1, frac)) * n);
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < n; i++) {
                boolean on = i < lit;
                if ((pass == 0) == on) continue;                       // track first, then progress on top
                double a0 = -Math.PI / 2 + 2 * Math.PI * i / n, a1 = -Math.PI / 2 + 2 * Math.PI * (i + 1.15) / n;
                r.line((float) (cx + radius * Math.cos(a0)), (float) (cy + radius * Math.sin(a0)),
                       (float) (cx + radius * Math.cos(a1)), (float) (cy + radius * Math.sin(a1)), thick, on ? color : track);
            }
        }
    }

    static void dashedH(Renderer r, int x1, int x2, int y, int argb) {
        for (int x = x1; x < x2; x += 8) r.fill(x, y, Math.min(x + 4, x2), y + 1, argb);
    }

    static void dashedV(Renderer r, int x, int y1, int y2, int argb) {
        for (int y = y1; y < y2; y += 8) r.fill(x, y, x + 1, Math.min(y + 4, y2), argb);
    }

    static void bigText(Renderer r, String s, int x, int y, int argb, float scale, boolean bold) {
        r.pushScale(scale);
        try {
            int sx = Math.round(x / scale), sy = Math.round(y / scale);
            if (bold) r.textBold(s, sx, sy, argb, false); else r.text(s, sx, sy, argb, false);
        } finally { r.popScale(); }
    }

    static int bigWidth(Renderer r, String s, float scale, boolean bold) {
        return Math.round((bold ? r.textWidthBold(s) : r.textWidth(s)) * scale);
    }

    static String fit(Renderer r, String s, int maxW) {
        if (r.textWidth(s) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && r.textWidth(t + "..") > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }
}
