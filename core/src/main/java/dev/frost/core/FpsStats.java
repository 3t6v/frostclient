package dev.frost.core;

/** Rolling frame statistics over the last N frames. No allocation per frame. */
public final class FpsStats {
    private final long[] deltas;   // nanoseconds
    private int count, head;
    private long lastNanos = -1;

    public FpsStats(int window) { deltas = new long[window]; }

    public void onFrame(long nowNanos) {
        if (lastNanos >= 0) {
            long d = nowNanos - lastNanos;
            if (d > 0) { deltas[head] = d; head = (head + 1) % deltas.length; if (count < deltas.length) count++; }
        }
        lastNanos = nowNanos;
    }

    public int frames() { return count; }

    /** FPS of the most recent frame. */
    public double current() {
        if (count == 0) return 0;
        return 1e9 / deltas[(head - 1 + deltas.length) % deltas.length];
    }

    public double average() {
        if (count == 0) return 0;
        long sum = 0;
        for (int i = 0; i < count; i++) sum += deltas[i];
        return 1e9 * count / sum;
    }

    /** "1% low": FPS corresponding to the slowest 1% of frames (average of them). */
    public double onePercentLow() {
        if (count == 0) return 0;
        long[] copy = java.util.Arrays.copyOf(deltas, count);
        java.util.Arrays.sort(copy);
        int n = Math.max(1, count / 100);
        long sum = 0;
        for (int i = count - n; i < count; i++) sum += copy[i];
        return 1e9 * n / sum;
    }
}
