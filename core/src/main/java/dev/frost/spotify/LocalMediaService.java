package dev.frost.spotify;

import dev.frost.core.Settings;

import java.io.IOException;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;

/**
 * Detects the Spotify desktop app on this computer, with no login. The operating-system specific part is a
 * Provider (Windows media controls, macOS AppleScript, Linux playerctl). Only runs while something needs the song.
 */
public final class LocalMediaService implements MusicSource {
    public interface Provider {
        /** @return the track, or empty when Spotify is not running / has nothing loaded. @throws IOException for real failures (message is shown to the user). */
        Optional<NowPlaying> poll(long nowMillis) throws IOException;
        long intervalMillis();
        default void close() {}
        /** Providers that find cover art as raw bytes (Windows) hand it over here as (key, image bytes). */
        default void setCoverSink(BiConsumer<String, byte[]> sink) {}
    }

    private final Settings s;
    private final Provider provider;
    private final LongSupplier clock;
    private volatile NowPlaying now;
    private volatile String message = "Looking for the Spotify app...";
    private volatile boolean running;
    private Thread thread;

    public LocalMediaService(Settings s, Provider provider, LongSupplier clock) { this.s = s; this.provider = provider; this.clock = clock; }

    @Override public NowPlaying nowPlaying() { return now; }
    @Override public String message() { return message; }

    /** Only look while something on screen (or Discord) actually wants the song. */
    boolean wanted() { return s.spotifySource == 0 && (s.spotifyEnabled || s.lyricsEnabled || (s.discordEnabled && s.discordShowSong)); }

    /** One look at the system. Safe to call from tests. */
    public synchronized void pollOnce() {
        try {
            Optional<NowPlaying> p = provider.poll(clock.getAsLong());
            now = p.orElse(null);
            message = p.isEmpty() ? "Open the Spotify app on this PC and play a song" : p.get().playing() ? "Spotify detected - playing" : "Spotify detected - paused";
        } catch (IOException e) { now = null; message = e.getMessage() == null ? "Could not read Spotify" : e.getMessage(); }
        catch (RuntimeException e) { now = null; message = "Could not read Spotify: " + e.getMessage(); }
    }

    @Override public synchronized void start() {
        if (running) return;
        running = true;
        thread = new Thread(() -> {
            boolean wasWanted = false;
            while (running) {
                boolean w = wanted();
                if (w) pollOnce();
                else { if (wasWanted) { provider.close(); now = null; } message = "Off - turn on the Spotify HUD or Lyrics to start"; }
                wasWanted = w;
                try { Thread.sleep(w ? provider.intervalMillis() : 2000); } catch (InterruptedException e) { return; }
            }
        }, "frost-local-media");
        thread.setDaemon(true); thread.start();
    }

    @Override public synchronized void stop() { running = false; if (thread != null) thread.interrupt(); provider.close(); }

    // ------------------------------------------------------------------ choosing the provider
    public static Provider forOs(String osName, ProcessRunner runner) {
        String os = osName == null ? "" : osName.toLowerCase();
        if (os.contains("win")) return new WindowsMediaProvider();
        if (os.contains("mac") || os.contains("darwin")) return new MacMediaProvider(runner);
        return new LinuxMediaProvider(runner);
    }
}
