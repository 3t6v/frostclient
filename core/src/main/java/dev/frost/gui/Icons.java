package dev.frost.gui;

import dev.frost.hud.Renderer;

/** Small vector icons drawn from lines, dots and rounded rects. s = half-size in GUI pixels. */
public final class Icons {
    private Icons() {}

    public static void draw(Renderer r, String name, float cx, float cy, float s, int c) {
        float t = 1.3f;
        switch (name) {
            case "snow" -> {
                for (int k = 0; k < 3; k++) {
                    double a = Math.PI / 3 * k + Math.PI / 2;
                    float dx = (float) (Math.cos(a) * s), dy = (float) (Math.sin(a) * s);
                    r.line(cx - dx, cy - dy, cx + dx, cy + dy, t, c);
                    for (int e = -1; e <= 1; e += 2) {          // little V at each arm tip
                        float bx = cx + e * dx, by = cy + e * dy;
                        for (int side = -1; side <= 1; side += 2) {
                            double b = Math.atan2(-e * dy, -e * dx) + side * 0.6;
                            r.line(bx, by, bx + (float) Math.cos(b) * s * 0.4f, by + (float) Math.sin(b) * s * 0.4f, t * 0.8f, c);
                        }
                    }
                }
            }
            case "home" -> {
                r.line(cx - s, cy, cx, cy - s, t, c); r.line(cx, cy - s, cx + s, cy, t, c);
                r.line(cx - s * 0.7f, cy, cx - s * 0.7f, cy + s * 0.9f, t, c);
                r.line(cx + s * 0.7f, cy, cx + s * 0.7f, cy + s * 0.9f, t, c);
                r.line(cx - s * 0.7f, cy + s * 0.9f, cx + s * 0.7f, cy + s * 0.9f, t, c);
            }
            case "hud" -> {
                r.line(cx - s, cy - s * 0.7f, cx + s, cy - s * 0.7f, t, c); r.line(cx - s, cy + s * 0.7f, cx + s, cy + s * 0.7f, t, c);
                r.line(cx - s, cy - s * 0.7f, cx - s, cy + s * 0.7f, t, c); r.line(cx + s, cy - s * 0.7f, cx + s, cy + s * 0.7f, t, c);
                r.line(cx - s * 0.5f, cy - s * 0.1f, cx + s * 0.1f, cy - s * 0.1f, t, c);
                r.line(cx - s * 0.5f, cy + s * 0.3f, cx + s * 0.5f, cy + s * 0.3f, t, c);
            }
            case "payments", "about", "clock", "search" -> {
                circle(r, cx, cy, name.equals("search") ? s * 0.75f : s, t, c);
                switch (name) {
                    case "payments" -> { r.line(cx, cy - s * 0.5f, cx, cy + s * 0.5f, t, c); r.line(cx - s * 0.3f, cy - s * 0.3f, cx + s * 0.3f, cy - s * 0.3f, t, c); r.line(cx - s * 0.3f, cy + s * 0.3f, cx + s * 0.3f, cy + s * 0.3f, t, c); }
                    case "about" -> { r.dot(cx, cy - s * 0.45f, 0.9f, c); r.line(cx, cy - s * 0.1f, cx, cy + s * 0.5f, t, c); }
                    case "clock" -> { r.line(cx, cy, cx, cy - s * 0.6f, t, c); r.line(cx, cy, cx + s * 0.45f, cy + s * 0.2f, t, c); }
                    default -> r.line(cx + s * 0.55f, cy + s * 0.55f, cx + s, cy + s, t + 0.4f, c);
                }
            }
            case "stats" -> {
                r.roundRect(Math.round(cx - s), Math.round(cy), 3, Math.round(s), 1, c);
                r.roundRect(Math.round(cx - 1), Math.round(cy - s * 0.6f), 3, Math.round(s * 1.6f), 1, c);
                r.roundRect(Math.round(cx + s - 3), Math.round(cy - s), 3, Math.round(s * 2f), 1, c);
            }
            case "gauge" -> {
                circle(r, cx, cy, s, t, c);
                r.line(cx, cy + s * 0.15f, cx + s * 0.55f, cy - s * 0.45f, t, c);
                r.dot(cx, cy + s * 0.15f, 1f, c);
            }
            case "music" -> {
                r.line(cx + s * 0.35f, cy - s * 0.8f, cx + s * 0.35f, cy + s * 0.45f, t, c);
                r.line(cx + s * 0.35f, cy - s * 0.8f, cx - s * 0.55f, cy - s * 0.55f, t, c);
                r.line(cx - s * 0.55f, cy - s * 0.55f, cx - s * 0.55f, cy + s * 0.65f, t, c);
                r.dot(cx - s * 0.8f, cy + s * 0.65f, s * 0.38f, c); r.dot(cx + s * 0.1f, cy + s * 0.5f, s * 0.38f, c);
            }
            case "play" -> {
                r.line(cx - s * 0.5f, cy - s * 0.7f, cx - s * 0.5f, cy + s * 0.7f, t, c);
                r.line(cx - s * 0.5f, cy - s * 0.7f, cx + s * 0.7f, cy, t, c);
                r.line(cx - s * 0.5f, cy + s * 0.7f, cx + s * 0.7f, cy, t, c);
            }
            case "pause" -> {
                r.roundRect(Math.round(cx - s * 0.6f), Math.round(cy - s * 0.7f), 2, Math.round(s * 1.4f), 1, c);
                r.roundRect(Math.round(cx + s * 0.35f), Math.round(cy - s * 0.7f), 2, Math.round(s * 1.4f), 1, c);
            }
            case "apps" -> {
                r.roundRect(Math.round(cx - s), Math.round(cy - s), Math.round(s * 0.85f), Math.round(s * 0.85f), 2, c);
                r.roundRect(Math.round(cx + s * 0.15f), Math.round(cy - s), Math.round(s * 0.85f), Math.round(s * 0.85f), 2, c);
                r.roundRect(Math.round(cx - s), Math.round(cy + s * 0.15f), Math.round(s * 0.85f), Math.round(s * 0.85f), 2, c);
                r.roundRect(Math.round(cx + s * 0.15f), Math.round(cy + s * 0.15f), Math.round(s * 0.85f), Math.round(s * 0.85f), 2, c);
            }
            case "cursor" -> {
                r.line(cx - s * 0.6f, cy - s * 0.8f, cx - s * 0.6f, cy + s * 0.6f, t, c);
                r.line(cx - s * 0.6f, cy - s * 0.8f, cx + s * 0.7f, cy + s * 0.1f, t, c);
                r.line(cx - s * 0.6f, cy + s * 0.6f, cx - s * 0.2f, cy + s * 0.25f, t, c);
                r.line(cx - s * 0.2f, cy + s * 0.25f, cx + s * 0.7f, cy + s * 0.1f, t, c);
            }
            case "pin" -> {
                circle(r, cx, cy - s * 0.25f, s * 0.6f, t, c);
                r.line(cx - s * 0.5f, cy + s * 0.1f, cx, cy + s * 0.95f, t, c);
                r.line(cx + s * 0.5f, cy + s * 0.1f, cx, cy + s * 0.95f, t, c);
                r.dot(cx, cy - s * 0.25f, 1f, c);
            }
            case "signal" -> {
                r.roundRect(Math.round(cx - s), Math.round(cy + s * 0.3f), 2, Math.round(s * 0.7f), 1, c);
                r.roundRect(Math.round(cx - s * 0.35f), Math.round(cy - s * 0.2f), 2, Math.round(s * 1.2f), 1, c);
                r.roundRect(Math.round(cx + s * 0.3f), Math.round(cy - s * 0.7f), 2, Math.round(s * 1.7f), 1, c);
            }
            case "combat" -> {
                circle(r, cx, cy, s * 0.7f, t, c);
                r.line(cx, cy - s, cx, cy - s * 0.35f, t, c); r.line(cx, cy + s * 0.35f, cx, cy + s, t, c);
                r.line(cx - s, cy, cx - s * 0.35f, cy, t, c); r.line(cx + s * 0.35f, cy, cx + s, cy, t, c);
            }
            case "pulse" -> {
                float[][] p = {{-1, 0}, {-0.45f, 0}, {-0.2f, -0.85f}, {0.2f, 0.85f}, {0.45f, 0}, {1, 0}};
                for (int i = 0; i + 1 < p.length; i++) r.line(cx + p[i][0] * s, cy + p[i][1] * s, cx + p[i + 1][0] * s, cy + p[i + 1][1] * s, t, c);
            }
            default -> r.dot(cx, cy, s * 0.5f, c);
        }
    }

    public static void circle(Renderer r, float cx, float cy, float radius, float thick, int c) {
        int n = Math.max(16, Math.round(radius * 6));
        for (int i = 0; i < n; i++) {
            double a0 = 2 * Math.PI * i / n, a1 = 2 * Math.PI * (i + 1) / n;
            r.line((float) (cx + radius * Math.cos(a0)), (float) (cy + radius * Math.sin(a0)),
                   (float) (cx + radius * Math.cos(a1)), (float) (cy + radius * Math.sin(a1)), thick, c);
        }
    }
}
