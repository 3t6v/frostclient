package dev.frost.hud;

import dev.frost.core.FrostCore;
import dev.frost.core.Settings;
import dev.frost.gui.Icons;
import dev.frost.spotify.CoverArt;
import dev.frost.spotify.NowPlaying;

/** Now-playing card: cover mosaic, title, artist, time, progress bar and play/pause state. Hidden when nothing plays. */
public final class SpotifyHud extends HudElement {
    static final int W = 176, EXPANDED_H = 52, MINIMAL_H = 24;
    static final int TEXT = 0xFFEFF6FF, MUTED = 0xFF8497B5, ACCENT = 0xFF7CC4FF, EDGE = 0x33A9C9F0, TRACK = 0xFF28354F, TILE = 0xFF182640;
    private final Settings s;

    public SpotifyHud(Settings s) { super("spotify", s.spotifyX, s.spotifyY); this.s = s; enabled = s.spotifyEnabled; name = "Spotify"; }

    private float sc() { return Math.max(0.25f, s.spotifyScale); }
    private int baseH() { return s.spotifyExpanded ? EXPANDED_H : MINIMAL_H; }
    @Override public void saveTo(Settings st) { st.spotifyX = x; st.spotifyY = y; st.spotifyEnabled = enabled; }

    /** The real track, or a sample while the HUD editor is open. */
    NowPlaying track(long now) {
        NowPlaying np = FrostCore.nowPlaying();
        if (np == null && FrostCore.editing) return new NowPlaying("sample", "Frost Song", "Frost Band", "", null, 215_000, 83_000, true, now);
        return np;
    }

    @Override public int width(Renderer r) { return track(System.currentTimeMillis()) == null ? 0 : Math.round(W * sc()); }
    @Override public int height(Renderer r) { return track(System.currentTimeMillis()) == null ? 0 : Math.round(baseH() * sc()); }

    @Override public void render(Renderer r, long now) {
        if (!enabled) return;
        NowPlaying np = track(now);
        if (np == null) return;
        resolveAutoBottom(r);
        float sc = sc();
        int vx = Math.round(x / sc), vy = Math.round(y / sc), h = baseH();
        long pos = np.positionAt(now);
        float frac = np.durationMs() <= 0 ? 0 : Math.min(1f, pos / (float) np.durationMs());
        r.pushScale(sc);
        try {
            r.roundRect(vx, vy, W, h, 8, EDGE);
            r.roundRect(vx + 1, vy + 1, W - 2, h - 2, 7, s.hudBackground);
            if (s.spotifyExpanded) {
                cover(r, vx + 6, vy + 6, 40, np);
                int tx = vx + 52, tw = W - 52 - 22;
                r.textBold(Fit.fit(r, np.title(), tw, true), tx, vy + 6, TEXT, false);
                r.text(Fit.fit(r, np.artist(), tw, false), tx, vy + 18, MUTED, false);
                Icons.draw(r, np.playing() ? "pause" : "play", vx + W - 13, vy + 12, 4f, ACCENT);
                int bw = W - 52 - 10;
                r.roundRect(tx, vy + 33, bw, 3, 1, TRACK);
                if (frac > 0) r.roundRect(tx, vy + 33, Math.max(3, Math.round(bw * frac)), 3, 1, ACCENT);
                r.text(NowPlaying.clock(pos), tx, vy + 38, MUTED, false);
                String total = NowPlaying.clock(np.durationMs());
                r.text(total, tx + bw - r.textWidth(total), vy + 38, MUTED, false);
            } else {
                Icons.draw(r, np.playing() ? "music" : "pause", vx + 11, vy + 11, 4.2f, ACCENT);
                r.text(Fit.fit(r, np.title() + " - " + np.artist(), W - 30, false), vx + 22, vy + 6, TEXT, false);
                r.roundRect(vx + 8, vy + h - 4, W - 16, 2, 1, TRACK);
                if (frac > 0) r.roundRect(vx + 8, vy + h - 4, Math.max(2, Math.round((W - 16) * frac)), 2, 1, ACCENT);
            }
        } finally { r.popScale(); }
    }

    private void cover(Renderer r, int cx, int cy, int size, NowPlaying np) {
        int[] grid = FrostCore.cover == null ? null : FrostCore.cover.get(np.coverUrl());
        if (grid == null) {
            r.roundRect(cx, cy, size, size, 6, TILE);
            Icons.draw(r, "music", cx + size / 2f, cy + size / 2f, 9f, ACCENT);
            return;
        }
        int n = CoverArt.N;
        for (int gy = 0; gy < n; gy++) for (int gx = 0; gx < n; gx++) {
            int x0 = cx + gx * size / n, x1 = cx + (gx + 1) * size / n, y0 = cy + gy * size / n, y1 = cy + (gy + 1) * size / n;
            r.fill(x0, y0, x1, y1, grid[gy * n + gx]);
        }
    }
}
