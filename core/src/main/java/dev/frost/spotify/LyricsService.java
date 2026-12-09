package dev.frost.spotify;

import dev.frost.core.LrcParser;
import dev.frost.net.HttpTransport;
import dev.frost.util.Json;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Fetches synced lyrics for the current track from LRCLIB (free, public lyrics API; no key needed). */
public final class LyricsService {
    public record Lyrics(String trackId, List<LrcParser.Line> lines, String status) {
        public boolean synced() { return !lines.isEmpty(); }
    }

    private static final String BASE = "https://lrclib.net/api/get";
    private final HttpTransport http;
    private volatile Lyrics current = new Lyrics("", List.of(), "No track");

    public LyricsService(HttpTransport http) { this.http = http; }

    public Lyrics current() { return current; }

    public static String url(NowPlaying np) {
        String artist = np.artist().split(",")[0].trim();
        StringBuilder b = new StringBuilder(BASE).append("?track_name=").append(SpotifyAuth.enc(np.title()))
            .append("&artist_name=").append(SpotifyAuth.enc(artist));
        if (!np.album().isEmpty()) b.append("&album_name=").append(SpotifyAuth.enc(np.album()));
        if (np.durationMs() > 0) b.append("&duration=").append(Math.round(np.durationMs() / 1000.0));
        return b.toString();
    }

    /** Starts a background fetch unless we already have (or are fetching) this track. */
    public void request(NowPlaying np) {
        if (np == null || np.id().isEmpty() || np.id().equals(current.trackId())) return;
        current = new Lyrics(np.id(), List.of(), "Searching lyrics...");
        Thread t = new Thread(() -> fetch(np), "frost-lyrics");
        t.setDaemon(true); t.start();
    }

    /** Synchronous fetch (used by the thread above and by tests). */
    public void fetch(NowPlaying np) {
        Lyrics result;
        try {
            HttpTransport.Response r = http.request("GET", url(np), Map.of("Accept", "application/json"), null);
            if (r.status() == 404) result = new Lyrics(np.id(), List.of(), "No lyrics found for this track");
            else if (r.status() != 200) result = new Lyrics(np.id(), List.of(), "Lyrics service error (HTTP " + r.status() + ")");
            else {
                Map<String, Object> m = Json.obj(Json.parse(r.body()));
                String synced = Json.str(m, "syncedLyrics");
                List<LrcParser.Line> lines = synced == null ? List.of() : LrcParser.parse(synced);
                result = new Lyrics(np.id(), lines, lines.isEmpty()
                    ? (Json.str(m, "plainLyrics") != null ? "Only unsynced lyrics exist for this track" : "No lyrics found for this track") : "Synced lyrics");
            }
        } catch (IOException e) { result = new Lyrics(np.id(), List.of(), "Lyrics unavailable (network)");
        } catch (RuntimeException e) { result = new Lyrics(np.id(), List.of(), "Lyrics response was not understood"); }
        if (np.id().equals(current.trackId())) current = result;      // ignore if the track already changed
    }
}
