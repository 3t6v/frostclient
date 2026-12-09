package dev.frost.hud;

import dev.frost.core.FrostCore;
import dev.frost.core.LrcParser;
import dev.frost.core.Settings;
import dev.frost.spotify.LyricsService;
import dev.frost.spotify.NowPlaying;

import java.util.List;

/** Synced lyrics: the current line is highlighted, neighbors are dimmed, and lines glide up when the line changes. */
public final class LyricsHud extends HudElement {
    static final int BLOCK_W = 240, LINE = 15;
    static final int MUTED = 0xFF8497B5, CURRENT = 0xFFFFFFFF, ACCENT = 0xFF7CC4FF;
    private final Settings s;
    private final OrbitLyrics orbit = new OrbitLyrics();
    private int lastIndex = -2;
    private long changedAt = 0;

    public LyricsHud(Settings s) { super("lyrics", s.lyricsX, s.lyricsY); this.s = s; enabled = s.lyricsEnabled; name = "Lyrics"; }

    private float sc() { return Math.max(0.25f, s.lyricsScale); }
    private int rows() { return s.lyricsLines <= 1 ? 1 : 3; }
    @Override public void saveTo(Settings st) { st.lyricsX = x; st.lyricsY = y; st.lyricsEnabled = enabled; }

    private static final List<LrcParser.Line> SAMPLE = List.of(
        new LrcParser.Line(0, "Here is the line before"), new LrcParser.Line(5000, "This line is the current lyric"), new LrcParser.Line(10000, "And here comes the next one"));

    private boolean hasSomething() {
        if (FrostCore.editing) return true;
        NowPlaying np = FrostCore.nowPlaying();
        return np != null && FrostCore.lyrics != null && FrostCore.lyrics.current().synced() && FrostCore.lyrics.current().trackId().equals(np.id());
    }

    private boolean orbitMode() { return s.lyricsStyle == 1; }
    @Override public int width(Renderer r) { return hasSomething() && !orbitMode() ? Math.round(BLOCK_W * sc()) : 0; }     // orbiting lyrics are not draggable
    @Override public int height(Renderer r) { return hasSomething() && !orbitMode() ? Math.round((rows() * LINE + 6) * sc()) : 0; }

    static float ease(float t) { float u = 1f - Math.max(0f, Math.min(1f, t)); return 1f - u * u * u; }

    static int mix(int a, int b, float t) {
        int out = 0xFF000000;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int ca = (a >> shift) & 255, cb = (b >> shift) & 255;
            out |= (Math.round(ca + (cb - ca) * t) & 255) << shift;
        }
        return out;
    }

    @Override public void render(Renderer r, long now) {
        if (!enabled) return;
        NowPlaying np = FrostCore.nowPlaying();
        if (np != null && FrostCore.lyrics != null) FrostCore.lyrics.request(np);       // fetch lazily; no-op if already known
        if (!hasSomething()) return;
        List<LrcParser.Line> lines; long pos;
        if (np != null && FrostCore.lyrics.current().synced() && FrostCore.lyrics.current().trackId().equals(np.id())) {
            lines = FrostCore.lyrics.current().lines(); pos = np.positionAt(now) + s.lyricsOffsetMs;
        } else { lines = SAMPLE; pos = 6000; }
        int idx = LrcParser.currentIndex(lines, pos);
        if (orbitMode()) { renderOrbit(r, now, lines, idx, np != null && lines != SAMPLE ? np.id() : "sample"); return; }
        if (idx != lastIndex) { lastIndex = idx; changedAt = now; }
        float t = ease((now - changedAt) / 240f);

        float sc = sc();
        if (x < 0) x = Math.max(0, (r.width() - width(r)) / 2);
        if (y < 0) y = Math.max(0, r.height() - height(r) - 66);
        int vx = Math.round(x / sc), vy = Math.round(y / sc), rows = rows();
        r.pushScale(sc);
        try {
            int shift = Math.round((1f - t) * LINE);                                    // new lines glide up into place
            for (int row = 0; row < rows; row++) {
                int li = rows == 1 ? idx : idx - 1 + row;
                if (li < 0 || li >= lines.size()) continue;
                boolean cur = li == idx;
                String text = Fit.fit(r, lines.get(li).text().isEmpty() ? "..." : lines.get(li).text(), BLOCK_W - 8, cur);
                int ty = vy + 3 + row * LINE + shift;
                int color = cur ? mix(MUTED, CURRENT, t) : MUTED;
                int w = cur ? r.textWidthBold(text) : r.textWidth(text);
                int tx = vx + (BLOCK_W - w) / 2;
                if (cur) r.textBold(text, tx, ty, color, true); else r.text(text, tx, ty, color, true);
            }
        } finally { r.popScale(); }
    }

    /** Lyrics flying around the player: positions come from the camera angles, drawn with the normal text calls. */
    private void renderOrbit(Renderer r, long now, List<LrcParser.Line> lines, int idx, String trackId) {
        if (lines == SAMPLE) idx = (int) ((now / 2500) % lines.size());                    // editor preview: cycle the sample lines
        orbit.update(trackId, idx >= 0 && idx < lines.size() ? lines.get(idx).text() : null, idx, FrostCore.state.yaw, now);
        for (OrbitLyrics.Item it : orbit.layout(r.width(), r.height(), FrostCore.state.yaw, FrostCore.state.pitch, now, s.lyricsOrbitSpeed, 70)) {
            int a = Math.round(255 * Math.min(1f, it.alpha()));
            if (a < 8) continue;
            float sc = it.scale() * sc();
            int base = it.current() ? CURRENT : MUTED;
            int color = (a << 24) | (base & 0xFFFFFF);
            r.pushScale(sc);
            try {
                String text = Fit.fit(r, it.text(), Math.round(r.width() * 0.5f / sc), it.current());
                int w = it.current() ? r.textWidthBold(text) : r.textWidth(text);
                int tx = Math.round(it.x() / sc - w / 2f), ty = Math.round(it.y() / sc - 4f);
                if (it.current()) r.textBold(text, tx, ty, color, true); else r.text(text, tx, ty, color, true);
            } finally { r.popScale(); }
        }
    }
}
