package dev.frost.spotify;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** macOS: asks the Spotify app through AppleScript. Checks it is running first so Spotify is never launched by us. */
public final class MacMediaProvider implements LocalMediaService.Provider {
    static final char SEP = 31;
    private final ProcessRunner runner;

    public MacMediaProvider(ProcessRunner runner) { this.runner = runner; }

    @Override public long intervalMillis() { return 1500; }

    public static List<String> command() {
        String[] lines = {
            "tell application \"System Events\" to set isRunning to (name of processes) contains \"Spotify\"",
            "if isRunning then",
            "tell application \"Spotify\"",
            "set sep to (ASCII character 31)",
            "set st to player state as string",
            "set tn to name of current track",
            "set ar to artist of current track",
            "set al to album of current track",
            "set du to duration of current track",
            "set po to player position",
            "set tid to id of current track",
            "set art to \"\"",
            "try",
            "set art to artwork url of current track",
            "end try",
            "return st & sep & tn & sep & ar & sep & al & sep & du & sep & po & sep & tid & sep & art",
            "end tell",
            "else",
            "return \"NOTRUNNING\"",
            "end if"};
        List<String> cmd = new ArrayList<>(); cmd.add("osascript");
        for (String l : lines) { cmd.add("-e"); cmd.add(l); }
        return cmd;
    }

    @Override public Optional<NowPlaying> poll(long now) throws IOException {
        ProcessRunner.Result r;
        try { r = runner.run(command(), 3000); } catch (IOException e) { throw new IOException("Could not talk to Spotify (osascript failed)"); }
        if (r.exit() != 0) return Optional.empty();                 // Spotify running but no track loaded
        return parse(r.out(), now);
    }

    static double number(String s) {
        double d = Double.parseDouble(s.trim().replace(',', '.'));
        if (Double.isNaN(d) || Double.isInfinite(d)) throw new NumberFormatException(s);
        return d;
    }

    public static Optional<NowPlaying> parse(String out, long now) {
        String t = out == null ? "" : out.strip();
        if (t.isEmpty() || t.equals("NOTRUNNING")) return Optional.empty();
        String[] f = t.split(String.valueOf(SEP), -1);
        if (f.length < 7) return Optional.empty();
        try {
            String state = f[0].trim().toLowerCase();
            if (state.equals("stopped")) return Optional.empty();
            long duration = Math.round(number(f[4])), progress = Math.round(number(f[5]) * 1000);
            String cover = f.length > 7 && f[7].trim().startsWith("http") ? f[7].trim() : null;
            return Optional.of(new NowPlaying(f[6].trim(), f[1], f[2], f[3], cover, duration, progress, state.equals("playing"), now));
        } catch (NumberFormatException e) { return Optional.empty(); }
    }
}
