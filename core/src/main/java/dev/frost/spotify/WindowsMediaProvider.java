package dev.frost.spotify;

import dev.frost.util.Json;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * Windows 10/11: reads the Spotify app through the system media controls (the same data the volume flyout shows).
 * One hidden PowerShell process stays alive and prints a JSON line per second; it exits by itself if Minecraft dies.
 */
public final class WindowsMediaProvider implements LocalMediaService.Provider {
    private Process proc;
    private Thread reader;
    private volatile String lastLine;
    private int restarts = 0;
    private BiConsumer<String, byte[]> coverSink;
    private String artFor = "";

    @Override public long intervalMillis() { return 1000; }
    @Override public void setCoverSink(BiConsumer<String, byte[]> sink) { coverSink = sink; }

    public static final String SCRIPT = """
        $ErrorActionPreference = 'Stop'
        [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
        function Emit($o) { [Console]::Out.WriteLine(($o | ConvertTo-Json -Compress)); [Console]::Out.Flush() }
        try {
          Add-Type -AssemblyName System.Runtime.WindowsRuntime
          $asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
          function Await($op, $type) { $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op)); $t.Wait(-1) | Out-Null; $t.Result }
          [void][Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
          [void][Windows.Storage.Streams.DataReader, Windows.Storage.Streams, ContentType = WindowsRuntime]
          $mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
        } catch { Emit @{ error = $_.Exception.Message }; exit 1 }
        $mcPid = %PID%
        $artKey = ''; $artTries = 0; $artDone = $false
        while ($true) {
          if (-not (Get-Process -Id $mcPid -ErrorAction SilentlyContinue)) { exit 0 }
          $out = @{ running = $false }
          try {
            $session = $null
            foreach ($s in $mgr.GetSessions()) { if ($s.SourceAppUserModelId -like '*Spotify*') { $session = $s; break } }
            if ($session -ne $null) {
              $props = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
              $pb = $session.GetPlaybackInfo(); $tl = $session.GetTimelineProperties()
              $out = @{ running = $true; title = [string]$props.Title; artist = [string]$props.Artist; album = [string]$props.AlbumTitle
                        status = [string]$pb.PlaybackStatus; pos = [math]::Round($tl.Position.TotalMilliseconds)
                        dur = [math]::Round(($tl.EndTime - $tl.StartTime).TotalMilliseconds); upd = $tl.LastUpdatedTime.ToUnixTimeMilliseconds() }
              $key = $out.title + '|' + $out.artist
              if ($key -ne $artKey) { $artKey = $key; $artTries = 0; $artDone = $false }
              if (-not $artDone -and $artTries -lt 6 -and $props.Thumbnail -ne $null) {
                $artTries++
                try {
                  $stream = Await ($props.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
                  $dr = [Windows.Storage.Streams.DataReader]::new($stream)
                  [void](Await ($dr.LoadAsync([uint32]$stream.Size)) ([uint32]))
                  $bytes = New-Object byte[] ([int]$stream.Size); $dr.ReadBytes($bytes)
                  $out.art = [Convert]::ToBase64String($bytes); $artDone = $true
                  $dr.Dispose(); $stream.Dispose()
                } catch { }
              }
            }
          } catch { $out = @{ running = $false } }
          Emit $out
          Start-Sleep -Milliseconds 1000
        }
        """;

    /** Turns one JSON line from the script into a track. Package-visible for tests. */
    public Optional<NowPlaying> ingest(String line, long nowMillis) throws IOException {
        String t = line.replace("\uFEFF", "").strip();
        if (t.isEmpty()) return Optional.empty();
        Map<String, Object> m;
        try { m = Json.obj(Json.parse(t)); } catch (RuntimeException e) { return Optional.empty(); }
        if (m == null) return Optional.empty();
        String err = Json.str(m, "error");
        if (err != null) throw new IOException("Windows media controls are unavailable: " + err);
        if (!Json.bool(m, "running", false)) return Optional.empty();
        String title = Json.str(m, "title") == null ? "" : Json.str(m, "title"), artist = Json.str(m, "artist") == null ? "" : Json.str(m, "artist");
        String status = Json.str(m, "status") == null ? "" : Json.str(m, "status");
        if (title.isEmpty() || status.equals("Stopped") || status.equals("Closed")) return Optional.empty();
        String id = title + "\u0001" + artist, key = "local:" + id;
        String art = Json.str(m, "art");
        if (art != null && coverSink != null) {
            try { coverSink.accept(key, Base64.getDecoder().decode(art)); artFor = id; } catch (IllegalArgumentException ignored) {}
        }
        boolean playing = status.equals("Playing");
        long dur = Math.max(0, Json.num(m, "dur", 0)), pos = Math.max(0, Json.num(m, "pos", 0)), upd = Json.num(m, "upd", 0);
        long drift = playing && upd > 0 ? Math.max(0, Math.min(12L * 3600_000L, nowMillis - upd)) : 0;      // position was true at 'upd'
        pos = dur > 0 ? Math.min(dur, pos + drift) : pos + drift;
        return Optional.of(new NowPlaying(id, title, artist, Json.str(m, "album") == null ? "" : Json.str(m, "album"),
            artFor.equals(id) ? key : null, dur, pos, playing, nowMillis));
    }

    @Override public synchronized Optional<NowPlaying> poll(long now) throws IOException {
        ensureStarted();
        String line = lastLine;
        return line == null ? Optional.empty() : ingest(line, now);
    }

    private void ensureStarted() throws IOException {
        if (proc != null && proc.isAlive()) return;
        if (restarts > 3 && lastLine == null) throw new IOException("Could not start PowerShell to read Spotify");
        restarts++;
        String script = SCRIPT.replace("%PID%", String.valueOf(ProcessHandle.current().pid()));
        String enc = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
        List<String> cmd = List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-EncodedCommand", enc);
        try { proc = new ProcessBuilder(cmd).redirectErrorStream(true).start(); }
        catch (IOException e) { throw new IOException("PowerShell is not available, so Spotify cannot be detected"); }
        final Process p = proc;
        reader = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String l; while ((l = r.readLine()) != null) { lastLine = l; restarts = 0; }
            } catch (IOException ignored) {}
        }, "frost-spotify-powershell");
        reader.setDaemon(true); reader.start();
    }

    @Override public synchronized void close() {
        if (proc != null) { proc.destroyForcibly(); proc = null; }
        lastLine = null; restarts = 0;
    }
}
