package dev.frost.gui;

import dev.frost.core.*;
import dev.frost.hud.HudEditor;
import dev.frost.hud.HudElement;
import dev.frost.hud.Renderer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The Frost menu. All layout, drawing and input handling lives here, driven only through
 * Renderer + plain mouse/key events, so it is testable without Minecraft.
 */
public final class FrostMenu {
    public enum KeyResult { NONE, CLOSE }

    static final int PW = 340, PH = 240;
    static final int DIM = 0xA0060B16, PANEL = 0xF0101C33, EDGE = 0xFF2B4A7A, ACCENT = 0xFF7FD6FF,
        TEXT = 0xFFE8F6FF, MUTED = 0xFF8FA6C4, OFF = 0xFF2A3550, TAB_ON = 0xFF1B3358;
    private static final String[] TABS = {"HUD", "Payments", "Stats", "About"};

    private int tab = 0;
    private boolean editing = false;
    private List<Widget> widgets;
    private Widget dragging;
    private Renderer lastR;
    private final HudEditor editor = new HudEditor(FrostCore.hud);
    private int px, py;

    public FrostMenu() { widgets = build(0); }

    // ------------------------------------------------------------------ widgets
    abstract static class Widget {
        final String label; int x, y, w, h = 20;
        Widget(String label) { this.label = label; }
        abstract void render(Renderer r);
        void press(int mx) {}
        void drag(int mx) {}
        boolean contains(int mx, int my) { return mx >= x && my >= y && mx <= x + w && my < y + h; }
    }

    static final class Toggle extends Widget {
        final Supplier<Boolean> get; final Consumer<Boolean> set;
        Toggle(String l, Supplier<Boolean> g, Consumer<Boolean> s) { super(l); get = g; set = s; }
        void render(Renderer r) {
            boolean on = get.get();
            r.text(label, x + 2, y + 6, TEXT, true);
            r.fill(x + w - 34, y + 3, x + w, y + 17, on ? ACCENT : OFF);
            String t = on ? "ON" : "OFF";
            r.text(t, x + w - 17 - r.textWidth(t) / 2, y + 6, on ? 0xFF0B1B33 : MUTED, false);
        }
        void press(int mx) { set.accept(!get.get()); }
    }

    static final class Slider extends Widget {
        final double min, max, step; final Supplier<Double> get; final Consumer<Double> set;
        Slider(String l, double min, double max, double step, Supplier<Double> g, Consumer<Double> s) {
            super(l); this.min = min; this.max = max; this.step = step; get = g; set = s; h = 24;
        }
        private String fmt(double v) { return step >= 1 ? String.valueOf(Math.round(v)) : String.format("%.1f", v); }
        void render(Renderer r) {
            double v = get.get();
            r.text(label, x + 2, y + 1, TEXT, true);
            String vs = fmt(v);
            r.text(vs, x + w - r.textWidth(vs) - 2, y + 1, ACCENT, true);
            r.fill(x, y + 14, x + w, y + 18, OFF);
            int fw = (int) Math.round(w * (v - min) / (max - min));
            r.fill(x, y + 14, x + Math.max(0, Math.min(w, fw)), y + 18, ACCENT);
            int hx = x + Math.max(0, Math.min(w, fw));
            r.fill(hx - 2, y + 11, hx + 2, y + 21, TEXT);
        }
        void press(int mx) { drag(mx); }
        void drag(int mx) {
            double f = Math.max(0, Math.min(1, (mx - x) / (double) w));
            double v = min + f * (max - min);
            v = Math.round(v / step) * step;
            set.accept(Math.max(min, Math.min(max, v)));
        }
    }

    static final class Button extends Widget {
        final Runnable action;
        Button(String l, Runnable a) { super(l); action = a; }
        void render(Renderer r) {
            r.fill(x, y, x + w, y + h, TAB_ON);
            r.fill(x, y, x + 2, y + h, ACCENT);
            r.text(label, x + w / 2 - r.textWidth(label) / 2, y + 6, TEXT, true);
        }
        void press(int mx) { action.run(); }
    }

    static final class Label extends Widget {
        final Supplier<String> text; final int color;
        Label(String key, Supplier<String> t, int color) { super(key); text = t; this.color = color; h = 12; }
        void render(Renderer r) { r.text(text.get(), x + 2, y + 2, color, true); }
        boolean contains(int mx, int my) { return false; }
    }

    // ------------------------------------------------------------------ tabs
    private List<Widget> build(int t) {
        Settings s = FrostCore.settings;
        List<Widget> w = new ArrayList<>();
        switch (t) {
            case 0 -> {
                w.add(new Toggle("FPS counter", () -> s.fpsEnabled, v -> {
                    s.fpsEnabled = v; HudElement e = FrostCore.element("fps"); if (e != null) e.enabled = v; }));
                w.add(new Toggle("Show average FPS", () -> s.fpsShowAverage, v -> s.fpsShowAverage = v));
                w.add(new Toggle("Show 1% low", () -> s.fpsShowOnePercentLow, v -> s.fpsShowOnePercentLow = v));
                w.add(new Toggle("Color by FPS", () -> s.fpsColorByValue, v -> s.fpsColorByValue = v));
                w.add(new Slider("FPS size", 0.5, 3.0, 0.1, () -> (double) s.fpsScale, v -> s.fpsScale = v.floatValue()));
                w.add(new Button("Edit HUD positions", () -> editing = true));
            }
            case 1 -> {
                w.add(new Toggle("Payment popups", () -> s.notificationsEnabled, v -> s.notificationsEnabled = v));
                w.add(new Toggle("Show amount + game", () -> s.toastShowDetails, v -> s.toastShowDetails = v));
                w.add(new Toggle("Show background", () -> s.toastShowBackground, v -> s.toastShowBackground = v));
                w.add(new Slider("Popup size", 0.5, 3.0, 0.1, () -> (double) s.toastScale, v -> s.toastScale = v.floatValue()));
                w.add(new Slider("Duration (seconds)", 1, 10, 0.5, () -> s.toastDurationMillis / 1000.0,
                    v -> s.toastDurationMillis = (int) Math.round(v * 1000)));
                w.add(new Slider("Distance from top", 0, 120, 2, () -> (double) s.toastOffsetY, v -> s.toastOffsetY = (int) Math.round(v)));
                w.add(new Button("Preview popup", () -> {
                    if (FrostCore.toasts == null) return;
                    long now = System.currentTimeMillis();
                    FrostCore.toasts.push(new PaymentEvent(now, "Preview", new BigDecimal("10000000"), Direction.INCOMING,
                        Optional.of(PaymentRule.exact("paper", "Paper", "minecraft:paper", "10M"))), now);
                }));
            }
            case 2 -> {
                LocalDate today = LocalDate.now();
                for (var win : new Object[][]{{"Today", StatsStore.Window.DAILY}, {"Last 7 days", StatsStore.Window.WEEKLY},
                        {"Last 30 days", StatsStore.Window.MONTHLY}, {"All time", StatsStore.Window.ALL_TIME}}) {
                    String name = (String) win[0]; StatsStore.Window wn = (StatsStore.Window) win[1];
                    w.add(new Label(name, () -> {
                        var sm = FrostCore.stats.summary(wn, today);
                        return name + ": " + signed(sm.net()) + "  (in " + Amounts.format(sm.received())
                            + " / out " + Amounts.format(sm.sent()) + ")";
                    }, TEXT));
                }
                w.add(new Label("count", () -> "Payments seen: " + FrostCore.stats.size(), ACCENT));
                w.add(new Label("n1", () -> "Counts only payments shown in YOUR chat.", MUTED));
                w.add(new Label("n2", () -> "Charts and leaderboard: coming next.", MUTED));
            }
            default -> {
                w.add(new Label("a1", () -> "Frost Client 0.3", ACCENT));
                w.add(new Label("a2", () -> "Open this menu: Right Shift (change it in", TEXT));
                w.add(new Label("a3", () -> "Options > Controls > Key Binds).", TEXT));
                w.add(new Label("a4", () -> "Settings save when you close this menu.", MUTED));
            }
        }
        return w;
    }

    static String signed(BigDecimal v) { return (v.signum() >= 0 ? "+" : "-") + Amounts.format(v.abs()); }

    private void layout(Renderer r) {
        px = (r.width() - PW) / 2;
        py = Math.max(46, (r.height() - PH) / 2);
        int y = py + 32;
        for (Widget w : widgets) { w.x = px + 90; w.y = y; w.w = PW - 100; y += w.h + 4; }
    }

    // ------------------------------------------------------------------ drawing
    public void render(Renderer r, int mx, int my) {
        lastR = r;
        if (editing) { renderEditor(r); return; }
        layout(r);
        r.fill(0, 0, r.width(), r.height(), DIM);
        r.fill(px - 1, py - 1, px + PW + 1, py + PH + 1, EDGE);
        r.fill(px, py, px + PW, py + PH, PANEL);
        r.text("FROST CLIENT", px + 10, py + 10, ACCENT, true);
        r.fill(px + 8, py + 24, px + PW - 8, py + 25, EDGE);
        for (int i = 0; i < TABS.length; i++) {
            int ty = py + 32 + i * 24;
            if (i == tab) { r.fill(px + 8, ty, px + 78, ty + 22, TAB_ON); r.fill(px + 8, ty, px + 10, ty + 22, ACCENT); }
            r.text(TABS[i], px + 18, ty + 7, i == tab ? TEXT : MUTED, true);
        }
        for (Widget w : widgets) w.render(r);
    }

    private void renderEditor(Renderer r) {
        r.fill(0, 0, r.width(), r.height(), 0x70060B16);
        String hint = "Drag the boxes to move them. Press ESC when done.";
        r.text(hint, (r.width() - r.textWidth(hint)) / 2, r.height() / 2, TEXT, true);
        for (HudElement e : FrostCore.hud) {
            if (!e.enabled || e.width(r) == 0) continue;
            int x = e.x, y = e.y, w = e.width(r), h = e.height(r);
            r.fill(x - 1, y - 1, x + w + 1, y, ACCENT);
            r.fill(x - 1, y + h, x + w + 1, y + h + 1, ACCENT);
            r.fill(x - 1, y, x, y + h, ACCENT);
            r.fill(x + w, y, x + w + 1, y + h, ACCENT);
        }
    }

    // ------------------------------------------------------------------ input
    public boolean mousePressed(int mx, int my, int button) {
        if (lastR == null || button != 0) return false;
        if (editing) return editor.press(lastR, mx, my);
        for (int i = 0; i < TABS.length; i++) {
            int ty = py + 32 + i * 24;
            if (mx >= px + 8 && mx < px + 78 && my >= ty && my < ty + 22) {
                if (i != tab) { tab = i; widgets = build(i); dragging = null; }
                return true;
            }
        }
        for (Widget w : widgets) {
            if (w.contains(mx, my)) { dragging = w; w.press(mx); return true; }
        }
        return false;
    }

    public void mouseDragged(int mx, int my) {
        if (lastR == null) return;
        if (editing) editor.drag(lastR, mx, my);
        else if (dragging != null) dragging.drag(mx);
    }

    public void mouseReleased() {
        if (editing) editor.release();
        dragging = null;
    }

    /** ESC: leaves the HUD editor first, then closes the menu. */
    public KeyResult key(int glfwKeyCode) {
        if (glfwKeyCode == 256) {
            if (editing) { editing = false; return KeyResult.NONE; }
            return KeyResult.CLOSE;
        }
        return KeyResult.NONE;
    }

    public void onClose() { FrostCore.saveAll(); }

    // ------------------------------------------------------------------ test helpers
    public boolean isEditing() { return editing; }

    /** {x, y, w, h} of a widget by label, valid after render(); null if absent. */
    public int[] bounds(String label) {
        for (Widget w : widgets) if (w.label.equals(label)) return new int[]{w.x, w.y, w.w, w.h};
        return null;
    }

    public int[] tabBounds(String name) {
        for (int i = 0; i < TABS.length; i++)
            if (TABS[i].equals(name)) return new int[]{px + 8, py + 32 + i * 24, 70, 22};
        return null;
    }
}
