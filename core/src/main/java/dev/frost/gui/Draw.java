package dev.frost.gui;

import dev.frost.hud.Renderer;

/** Small drawing helpers built only on Renderer.fill/text: rounded boxes, dashes, big text. */
final class Draw {
    private Draw() {}

    static void roundRect(Renderer r, int x, int y, int w, int h, int rad, int argb) {
        if (w <= 0 || h <= 0) return;
        rad = Math.min(rad, Math.min(w, h) / 2);
        if (rad <= 0) { r.fill(x, y, x + w, y + h, argb); return; }
        r.fill(x, y + rad, x + w, y + h - rad, argb);
        for (int i = 0; i < rad; i++) {
            double dy = rad - i - 0.5;
            int inset = (int) Math.round(rad - Math.sqrt(rad * rad - dy * dy));
            r.fill(x + inset, y + i, x + w - inset, y + i + 1, argb);
            r.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, argb);
        }
    }

    /** Filled rounded box with a 1px rounded border. */
    static void card(Renderer r, int x, int y, int w, int h, int fill, int border) {
        roundRect(r, x, y, w, h, 4, border);
        roundRect(r, x + 1, y + 1, w - 2, h - 2, 3, fill);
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

    /** Animated switch: anim 0 = off, 1 = on. 24x12. */
    static void sw(Renderer r, int x, int y, float anim, int offColor, int onColor) {
        roundRect(r, x, y, 24, 12, 6, lerp(offColor, onColor, anim));
        roundRect(r, x + 2 + Math.round(12 * anim), y + 2, 8, 8, 4, 0xFFFFFFFF);
    }

    static void dashedH(Renderer r, int x1, int x2, int y, int argb) {
        for (int x = x1; x < x2; x += 8) r.fill(x, y, Math.min(x + 4, x2), y + 1, argb);
    }

    static void dashedV(Renderer r, int x, int y1, int y2, int argb) {
        for (int y = y1; y < y2; y += 8) r.fill(x, y, x + 1, Math.min(y + 4, y2), argb);
    }

    static void bigText(Renderer r, String s, int x, int y, int argb, float scale) {
        r.pushScale(scale);
        try { r.text(s, Math.round(x / scale), Math.round(y / scale), argb, true); } finally { r.popScale(); }
    }

    static String fit(Renderer r, String s, int maxW) {
        if (r.textWidth(s) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && r.textWidth(t + "..") > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }
}
