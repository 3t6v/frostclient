package dev.frost.spotify;

/** What Spotify says is playing, plus when we learned it (so progress can be interpolated between polls). */
public record NowPlaying(String id, String title, String artist, String album, String coverUrl,
                         long durationMs, long progressMs, boolean playing, long fetchedAtMillis) {
    /** Estimated playback position at {@code now}. Frozen while paused; never past the end. */
    public long positionAt(long now) {
        if (!playing) return Math.max(0, Math.min(progressMs, durationMs));
        return Math.max(0, Math.min(durationMs, progressMs + Math.max(0, now - fetchedAtMillis)));
    }

    public static String clock(long ms) {
        long s = Math.max(0, ms) / 1000;
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }
}
