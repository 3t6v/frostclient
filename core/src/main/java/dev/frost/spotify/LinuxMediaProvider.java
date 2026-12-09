package dev.frost.spotify;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/** Linux: reads Spotify over MPRIS using the common "playerctl" tool. */
public final class LinuxMediaProvider implements LocalMediaService.Provider {
    static final char SEP = 31;
    private final ProcessRunner runner;

    public LinuxMediaProvider(ProcessRunner runner) { this.runner = runner; }

    @Override public long intervalMillis() { return 1500; }

    public static List<String> command() {
        String fmt = String.join(String.valueOf(SEP), "{{status}}", "{{xesam:title}}", "{{xesam:artist}}", "{{xesam:album}}",
            "{{mpris:length}}", "{{position}}", "{{mpris:artUrl}}", "{{mpris:trackid}}");
        return List.of("playerctl", "-p", "spotify", "metadata", "--format", fmt);
    }

    @Override public Optional<NowPlaying> poll(long now) throws IOException {
        ProcessRunner.Result r;
        try { r = runner.run(command(), 3000); }
        catch (IOException e) { throw new IOException("Install 'playerctl' so Frost Client can see Spotify on Linux"); }
        if (r.exit() != 0) return Optional.empty();                 // Spotify not running
        return parse(r.out(), now);
    }

    public static Optional<NowPlaying> parse(String out, long now) {
        String t = out == null ? "" : out.strip();
        if (t.isEmpty()) return Optional.empty();
        String[] f = t.split(String.valueOf(SEP), -1);
        if (f.length < 6) return Optional.empty();
        try {
            String status = f[0].trim().toLowerCase();
            if (status.equals("stopped")) return Optional.empty();
            long durationMs = Long.parseLong(f[4].trim()) / 1000, progressMs = Long.parseLong(f[5].trim()) / 1000;   // microseconds
            String cover = f.length > 6 && f[6].trim().startsWith("http") ? f[6].trim() : null;
            String id = f.length > 7 ? f[7].trim() : f[1] + "|" + f[2];
            return Optional.of(new NowPlaying(id, f[1], f[2], f[3], cover, durationMs, progressMs, status.equals("playing"), now));
        } catch (NumberFormatException e) { return Optional.empty(); }
    }
}
