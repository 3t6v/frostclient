package dev.frost.spotify;

import dev.frost.net.HttpTransport;

import java.io.ByteArrayInputStream;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Album cover as a small pixel mosaic (N x N colors) that the HUD can draw with plain fills.
 * This avoids registering Minecraft textures; it looks like pixel art. Falls back to null (the HUD draws a tile).
 */
public final class CoverArt {
    public static final int N = 24;
    private final HttpTransport http;
    private final Map<String, int[]> cache = new LinkedHashMap<>(8, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, int[]> e) { return size() > 6; }
    };
    private final Set<String> pending = new HashSet<>();

    public CoverArt(HttpTransport http) { this.http = http; }

    /** Returns the mosaic if ready; otherwise starts a background download and returns null. */
    public synchronized int[] get(String url) {
        if (url == null) return null;
        int[] hit = cache.get(url);
        if (hit != null) return hit;
        if (url.startsWith("local:")) return null;          // handed over by the local media provider, never downloaded
        if (pending.add(url)) {
            Thread t = new Thread(() -> load(url), "frost-cover");
            t.setDaemon(true); t.start();
        }
        return null;
    }

    /** Stores cover art that arrived as raw image bytes (Windows). */
    public void putBytes(String key, byte[] image) {
        int[] grid = mosaic(image);
        if (grid != null) synchronized (this) { cache.put(key, grid); }
    }

    void load(String url) {
        int[] grid = null;
        try {
            HttpTransport.Response r = http.request("GET", url, Map.of(), null);
            if (r.status() == 200) grid = mosaic(r.bytes());
        } catch (Exception ignored) {}
        synchronized (this) { pending.remove(url); if (grid != null) cache.put(url, grid); }
    }

    /** Average color of each cell, opaque ARGB. Returns null if the image cannot be decoded here. */
    public static int[] mosaic(byte[] image) {
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new ByteArrayInputStream(image));
            if (img == null) return null;
            int w = img.getWidth(), h = img.getHeight();
            int[] out = new int[N * N];
            for (int cy = 0; cy < N; cy++) for (int cx = 0; cx < N; cx++) {
                int x0 = cx * w / N, x1 = Math.max(x0 + 1, (cx + 1) * w / N), y0 = cy * h / N, y1 = Math.max(y0 + 1, (cy + 1) * h / N);
                long r = 0, g = 0, b = 0; int n = 0;
                for (int y = y0; y < y1 && y < h; y++) for (int x = x0; x < x1 && x < w; x++) {
                    int p = img.getRGB(x, y); r += (p >> 16) & 255; g += (p >> 8) & 255; b += p & 255; n++;
                }
                n = Math.max(1, n);
                out[cy * N + cx] = 0xFF000000 | ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n);
            }
            return out;
        } catch (Throwable t) { return null; }          // includes NoClassDefFoundError when java.desktop is absent
    }
}
