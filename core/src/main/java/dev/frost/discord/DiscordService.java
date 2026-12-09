package dev.frost.discord;

import dev.frost.core.Settings;
import dev.frost.util.Json;

import java.io.IOException;
import java.util.Map;
import java.util.function.Supplier;

/** Keeps Discord Rich Presence up to date in the background. Discord allows roughly one update per 15 seconds. */
public final class DiscordService {
    public interface Connector { DiscordIpc connect(String clientId) throws IOException; }

    private final Settings s;
    private final Supplier<Map<String, Object>> presence;
    private final Connector connector;
    private volatile String status = "Off";
    private DiscordIpc ipc;
    private String lastSent;
    private long lastSendAt = 0, nextConnectAt = 0, retryDelay = 10_000;
    private volatile boolean running;
    private Thread thread;

    public DiscordService(Settings s, Supplier<Map<String, Object>> presence, Connector connector) {
        this.s = s; this.presence = presence; this.connector = connector;
    }

    public String status() { return status; }

    /** One step of the loop. Returns how long to wait before the next step, in milliseconds. */
    public synchronized long tick(long now) {
        String id = s.discordClientId == null ? "" : s.discordClientId.trim();
        if (!s.discordEnabled || id.isEmpty()) {
            if (ipc != null) disconnect(true);
            status = !s.discordEnabled ? "Off" : "Paste your Discord Application ID";
            return 2_000;
        }
        if (ipc == null) {
            if (now < nextConnectAt) return Math.min(2_000, nextConnectAt - now);
            try {
                ipc = connector.connect(id); lastSent = null; retryDelay = 10_000; status = "Connected";
            } catch (IOException e) {
                status = e.getMessage() != null && e.getMessage().startsWith("Discord refused") ? e.getMessage() : "Discord is not running";
                nextConnectAt = now + retryDelay; retryDelay = Math.min(60_000, retryDelay * 2); return 2_000;
            }
        }
        try {
            Map<String, Object> a = presence.get();
            String json = Json.write(a);
            if (!json.equals(lastSent) && now - lastSendAt >= 15_000 || lastSent == null) {
                String err = ipc.setActivity(ProcessHandle.current().pid(), a);
                lastSent = json; lastSendAt = now;
                status = err == null ? "Connected - presence shown" : "Discord said: " + err;
            }
        } catch (IOException e) { disconnect(false); status = "Lost connection to Discord - retrying"; nextConnectAt = now + 5_000; }
        return 1_000;
    }

    private void disconnect(boolean clear) {
        if (ipc != null) {
            try { if (clear) ipc.setActivity(ProcessHandle.current().pid(), null); } catch (IOException ignored) {}
            try { ipc.close(); } catch (IOException ignored) {}
        }
        ipc = null; lastSent = null;
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        thread = new Thread(() -> {
            while (running) {
                long wait = 2_000;
                try { wait = tick(System.currentTimeMillis()); } catch (RuntimeException e) { status = "Discord error: " + e.getMessage(); }
                try { Thread.sleep(wait); } catch (InterruptedException e) { return; }
            }
        }, "frost-discord");
        thread.setDaemon(true); thread.start();
    }

    public synchronized void stop() { running = false; if (thread != null) thread.interrupt(); disconnect(true); }
}
