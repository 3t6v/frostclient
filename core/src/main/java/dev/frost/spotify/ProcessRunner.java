package dev.frost.spotify;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Runs a short command and returns its output. A fake replaces this in tests. */
public interface ProcessRunner {
    record Result(int exit, String out) {}

    /** @throws IOException if the program cannot be started (for example it is not installed). */
    Result run(List<String> command, long timeoutMillis) throws IOException;

    /** Real implementation: UTF-8 output, hard timeout, process killed if it hangs. */
    ProcessRunner SYSTEM = (cmd, timeout) -> {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(false).start();
        try {
            p.getOutputStream().close();
            Thread drain = new Thread(() -> { try (InputStream e = p.getErrorStream()) { e.readAllBytes(); } catch (IOException ignored) {} });
            drain.setDaemon(true); drain.start();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Thread read = new Thread(() -> { try (InputStream in = p.getInputStream()) { in.transferTo(out); } catch (IOException ignored) {} });
            read.setDaemon(true); read.start();
            if (!p.waitFor(timeout, TimeUnit.MILLISECONDS)) { p.destroyForcibly(); throw new IOException("timed out"); }
            read.join(500);
            return new Result(p.exitValue(), out.toString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) { p.destroyForcibly(); Thread.currentThread().interrupt(); throw new IOException("interrupted"); }
    };
}
