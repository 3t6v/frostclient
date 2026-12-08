package dev.frost.core;

import dev.frost.hud.*;
import dev.frost.util.PropsMapper;

import java.nio.file.Path;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Single entry point the per-version adapters call. Holds all shared state. */
public final class FrostCore {
    public static final Settings settings = new Settings();
    public static final FpsStats fps = new FpsStats(600);
    public static final CpsCounter cps = new CpsCounter();
    public static final CpsCounter cpsLeft = new CpsCounter(), cpsRight = new CpsCounter();
    public static final PlayerState state = new PlayerState();
    public static volatile long lastClickMillis = 0;
    /** True while the HUD editor is open (lets elements show sample content). */
    public static volatile boolean editing = false;
    public static final List<HudElement> hud = new ArrayList<>();
    public static StatsStore stats;
    public static PaymentService payments;
    public static ToastHud toasts;
    public static final double[] fpsHistory = new double[60];
    public static int fpsHistoryCount = 0;
    public static final long startedAt = System.currentTimeMillis();
    private static long lastSample = 0;
    private static Path dir;
    private static Consumer<String> logger = s -> {};

    public static void init(Path configDir, Consumer<String> log) {
        dir = configDir; logger = log;
        try { int bad = PropsMapper.load(settings, dir.resolve("settings.properties")); if (bad > 0) log.accept("Ignored " + bad + " invalid settings"); }
        catch (Exception e) { log.accept("Could not read settings, using defaults: " + e); }
        stats = new StatsStore(ZoneId.systemDefault());
        try { int bad = stats.load(dir.resolve("payments.tsv")); if (bad > 0) log.accept("Skipped " + bad + " corrupt payment lines"); }
        catch (Exception e) { log.accept("Could not read payment history: " + e); }
        payments = new PaymentService(
            new PaymentParser(PaymentParser.defaultPatterns(), PaymentParser.defaultRules()),
            new DedupCache(settings.dedupWindowMillis), stats);
        toasts = new ToastHud(settings);
        hud.clear();
        hud.add(new FpsHud(settings, fps));
        hud.add(new FrameTimeHud(settings, fps));
        hud.add(new ClockHud(settings));
        hud.add(new CpsHud(settings));
        hud.add(new CoordsHud(settings));
        hud.add(new PingHud(settings));
        hud.add(new KeystrokesHud(settings));
        hud.add(new ArmorHud(settings));
        hud.add(new CrosshairHud(settings));
        hud.add(toasts);
    }

    /** Call with SYSTEM messages only; player chat is spoofable. */
    public static void onSystemMessage(String text) {
        if (!settings.notificationsEnabled || payments == null) return;
        try { payments.onChatLine(text, System.currentTimeMillis()).ifPresent(e -> toasts.push(e, System.currentTimeMillis())); }
        catch (RuntimeException e) { logger.accept("Payment handling failed: " + e); }
    }

    public static HudElement element(String id) {
        for (HudElement e : hud) if (e.id.equals(id)) return e;
        return null;
    }

    public static void onFrame(long nanos) {
        fps.onFrame(nanos);
        long now = nanos / 1_000_000L;
        if (now - lastSample >= 500 && fps.frames() > 0) {          // one sample every half second for the sparkline
            lastSample = now;
            System.arraycopy(fpsHistory, 1, fpsHistory, 0, fpsHistory.length - 1);
            fpsHistory[fpsHistory.length - 1] = fps.current();
            fpsHistoryCount = Math.min(fpsHistory.length, fpsHistoryCount + 1);
        }
    }

    /** Called every frame with the raw mouse buttons; counts presses (rising edges) for CPS and the click marker. */
    public static void pollMouse(boolean left, boolean right, long nowMillis) {
        if (left && !state.leftDown) { cpsLeft.click(nowMillis); cps.click(nowMillis); lastClickMillis = nowMillis; }
        if (right && !state.rightDown) cpsRight.click(nowMillis);
        state.leftDown = left; state.rightDown = right;
    }

    public static long sessionMinutes() { return (System.currentTimeMillis() - startedAt) / 60_000L; }

    public static void render(Renderer r) {
        long now = System.currentTimeMillis();
        for (HudElement e : hud) { try { e.render(r, now); } catch (RuntimeException ex) { logger.accept("HUD " + e.id + " failed: " + ex); e.enabled = false; } }
    }

    public static void saveAll() {
        if (dir == null) return;
        try {
            for (HudElement e : hud) e.saveTo(settings);
            PropsMapper.save(settings, dir.resolve("settings.properties"));
            stats.save(dir.resolve("payments.tsv"));
        } catch (Exception e) { logger.accept("Save failed: " + e); }
    }
}
