package dev.frost.hud;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Lyrics that float around the player. Each new line spawns in front of the camera, then stays pinned at a fixed
 * angle around you while slowly orbiting, so it slides across the screen as you turn and disappears behind you.
 * Pure math: camera yaw/pitch in, screen positions out (no world rendering needed).
 */
public final class OrbitLyrics {
    public record Item(String text, float x, float y, float scale, float alpha, boolean current) {}

    static final long LIFE = 9000, FLY_IN = 350;
    static final int MAX = 5;
    private record Floater(String text, double spawnYaw, double pitchDeg, long spawnAt, int dir) {}

    private final List<Floater> floaters = new ArrayList<>();
    private String track = "";
    private int lastIdx = -2;

    public void reset() { floaters.clear(); lastIdx = -2; }
    public int count() { return floaters.size(); }

    /** Call every frame with the current lyric index; a new floating line spawns whenever the index changes. */
    public void update(String trackId, String lineText, int idx, double camYaw, long now) {
        if (!trackId.equals(track)) { track = trackId; reset(); }
        if (idx == lastIdx) return;
        lastIdx = idx;
        if (idx < 0 || lineText == null || lineText.isBlank()) return;
        double pitch = -(6 + Math.floorMod(idx * 5, 4) * 7);             // 6, 13, 20 or 27 degrees above the horizon, varied per line so they don't overlap
        floaters.add(new Floater(lineText, camYaw, pitch, now, Math.floorMod(idx, 2) == 0 ? 1 : -1));   // even lines drift right, odd lines left: a halo
        while (floaters.size() > MAX) floaters.remove(0);
    }

    public static double wrap(double d) { d %= 360; if (d > 180) d -= 360; if (d <= -180) d += 360; return d; }
    static double ease(double t) { double u = 1 - Math.max(0, Math.min(1, t)); return 1 - u * u * u; }

    /** Screen layout for this frame. vfovDeg is the vertical field of view (Minecraft default 70). */
    public List<Item> layout(int w, int h, double camYaw, double camPitch, long now, double speedDegPerSec, double vfovDeg) {
        floaters.removeIf(f -> now - f.spawnAt() > LIFE);
        double tv = Math.tan(Math.toRadians(vfovDeg / 2)), th = tv * w / (double) h;
        List<Item> out = new ArrayList<>();
        Floater newest = floaters.isEmpty() ? null : floaters.get(floaters.size() - 1);
        for (Floater f : floaters) {
            long age = now - f.spawnAt();
            double rel = wrap(f.spawnYaw() + f.dir() * speedDegPerSec * age / 1000.0 - camYaw);       // + = to the right of where you look
            if (Math.abs(rel) > 80) continue;                                                // behind you or far to the side
            double relPitch = f.pitchDeg() - camPitch;
            if (Math.abs(relPitch) > 70) continue;
            double fly = ease(age / (double) FLY_IN);
            float x = (float) (w / 2.0 + Math.tan(Math.toRadians(rel)) / th * w / 2.0);
            float y = (float) (h / 2.0 + Math.tan(Math.toRadians(relPitch)) / tv * h / 2.0)
                + (float) (Math.sin(age / 1000.0 * 2 + (f.spawnAt() % 7)) * 2) + (float) ((1 - fly) * 14);
            float scale = (float) ((1.35 - 0.7 * Math.abs(rel) / 90.0) * (0.55 + 0.45 * fly));
            float alpha = (float) (Math.min(1.0, age / 250.0) * Math.min(1.0, (LIFE - age) / 2000.0) * (1.0 - Math.abs(rel) / 100.0));
            out.add(new Item(f.text(), x, y, scale, Math.max(0f, alpha), f == newest));
        }
        out.sort(Comparator.comparingDouble(Item::scale));                                  // far first, near last
        return out;
    }
}
