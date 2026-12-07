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
 * The Frost menu: sidebar, search, home dashboard, module cards, stats and the HUD layout editor.
 * All layout, drawing and input is driven through Renderer + plain mouse/key events (testable).
 */
public final class FrostMenu {
    public enum KeyResult { NONE, CLOSE }

    // ---- frost palette
    static final int DIM = 0xB0050A14, PANEL = 0xEC0B1424, SIDEBAR = 0xF0091020, CARD = 0xCC121D33, CARD_HI = 0xCC1A2A47,
        BORDER = 0xFF22344F, ACCENT = 0xFF7FD6FF, ACCENT_DIM = 0xFF3C7FA8, TEXT = 0xFFEAF6FF, MUTED = 0xFF7F93B0,
        OFF = 0xFF2A3550, ON_TEXT = 0xFF08121F, GREEN = 0xFF7CFFB2, RED = 0xFFFF6B6B, WELL = 0xFF0B1426;
    static final int SIDE = 96, MAX_W = 460, MAX_H = 270;

    enum Page {
        HOME("Home", "minecraft:snowball", "Everything at a glance"),
        HUD("HUD", "minecraft:compass", "Overlays you can move and resize"),
        PAYMENTS("Payments", "minecraft:paper", "Popups for payments in your chat"),
        STATS("Stats", "minecraft:clock", "Your observed gambling results"),
        ABOUT("About", "minecraft:book", "About Frost Client");
        final String title, icon, sub;
        Page(String t, String i, String s) { title = t; icon = i; sub = s; }
    }

    // ------------------------------------------------------------------ widgets
    abstract static class Widget {
        final String label; int x, y, w, h = 20;
        Widget(String label) { this.label = label; }
        abstract void render(Renderer r, boolean hover, float dt);
        void press(int mx, int my) {}
        void drag(int mx) {}
        boolean contains(int mx, int my) { return mx >= x && my >= y && mx <= x + w && my < y + h; }
        int[] toggleRegion() { return null; }
    }

    private static final class Anim {
        float v = -1;
        float step(boolean on, float dt) {
            float target = on ? 1f : 0f;
            if (v < 0) v = target;
            v += (target - v) * Math.min(1f, dt / 90f);
            if (Math.abs(target - v) < 0.01f) v = target;
            return v;
        }
    }

    static final class Toggle extends Widget {
        final Supplier<Boolean> get; final Consumer<Boolean> set; final Anim anim = new Anim();
        Toggle(String l, Supplier<Boolean> g, Consumer<Boolean> s) { super(l); get = g; set = s; }
        void render(Renderer r, boolean hover, float dt) {
            if (hover) Draw.roundRect(r, x, y, w, h, 3, 0x30FFFFFF);
            r.text(label, x + 4, y + 6, TEXT, true);
            Draw.sw(r, x + w - 28, y + 4, anim.step(get.get(), dt), OFF, ACCENT);
        }
        void press(int mx, int my) { set.accept(!get.get()); }
        int[] toggleRegion() { return new int[]{x, y, w, h}; }
    }

    static final class Slider extends Widget {
        final double min, max, step; final Supplier<Double> get; final Consumer<Double> set;
        Slider(String l, double min, double max, double step, Supplier<Double> g, Consumer<Double> s) {
            super(l); this.min = min; this.max = max; this.step = step; get = g; set = s; h = 24;
        }
        private String fmt(double v) { return step >= 1 ? String.valueOf(Math.round(v)) : String.format("%.1f", v); }
        void render(Renderer r, boolean hover, float dt) {
            double v = get.get();
            r.text(label, x + 4, y + 1, TEXT, true);
            String vs = fmt(v);
            r.text(vs, x + w - r.textWidth(vs) - 4, y + 1, ACCENT, true);
            Draw.roundRect(r, x + 4, y + 14, w - 8, 4, 2, OFF);
            int fw = (int) Math.round((w - 8) * (v - min) / (max - min));
            fw = Math.max(0, Math.min(w - 8, fw));
            if (fw > 0) Draw.roundRect(r, x + 4, y + 14, fw, 4, 2, ACCENT);
            Draw.roundRect(r, x + 4 + fw - 2, y + 11, 5, 10, 2, TEXT);
        }
        void press(int mx, int my) { drag(mx); }
        void drag(int mx) {
            double f = Math.max(0, Math.min(1, (mx - (x + 4)) / (double) Math.max(1, w - 8)));
            double v = Math.round((min + f * (max - min)) / step) * step;
            set.accept(Math.max(min, Math.min(max, v)));
        }
    }

    static final class Button extends Widget {
        final Runnable action;
        Button(String l, Runnable a) { super(l); action = a; }
        void render(Renderer r, boolean hover, float dt) {
            Draw.card(r, x, y, w, h, hover ? CARD_HI : CARD, hover ? ACCENT_DIM : BORDER);
            r.text(label, x + w / 2 - r.textWidth(label) / 2, y + 6, TEXT, true);
        }
        void press(int mx, int my) { action.run(); }
    }

    static final class Label extends Widget {
        final Supplier<String> text; final int color;
        Label(String key, Supplier<String> t, int color) { super(key); text = t; this.color = color; h = 12; }
        void render(Renderer r, boolean hover, float dt) { r.text(Draw.fit(r, text.get(), w - 4), x + 2, y + 2, color, true); }
        boolean contains(int mx, int my) { return false; }
    }

    /** A module card: title, description, optional on/off switch. Click body = select, click switch = toggle. */
    static final class Card extends Widget {
        final String desc; final Supplier<Boolean> get; final Consumer<Boolean> set;
        final Supplier<Boolean> selected; final Runnable onSelect; final Anim anim = new Anim();
        Card(String title, String desc, Supplier<Boolean> g, Consumer<Boolean> s, Supplier<Boolean> sel, Runnable onSelect) {
            super(title); this.desc = desc; get = g; set = s; selected = sel; this.onSelect = onSelect; h = 40;
        }
        void render(Renderer r, boolean hover, float dt) {
            Draw.card(r, x, y, w, h, hover ? CARD_HI : CARD, selected.get() ? ACCENT : BORDER);
            r.text(label, x + 10, y + 9, TEXT, true);
            r.text(Draw.fit(r, desc, w - 56), x + 10, y + 23, MUTED, false);
            if (get != null) Draw.sw(r, x + w - 34, y + h / 2 - 6, anim.step(get.get(), dt), OFF, ACCENT);
        }
        void press(int mx, int my) {
            if (get != null && mx >= x + w - 42) set.accept(!get.get()); else onSelect.run();
        }
        int[] toggleRegion() { return get == null ? null : new int[]{x + w - 42, y, 42, h}; }
    }

    static final class Segmented extends Widget {
        final String[] opts; final Supplier<Integer> get; final Consumer<Integer> set;
        Segmented(String l, String[] o, Supplier<Integer> g, Consumer<Integer> s) { super(l); opts = o; get = g; set = s; h = 16; }
        void render(Renderer r, boolean hover, float dt) {
            Draw.roundRect(r, x, y, w, h, 4, OFF);
            int n = opts.length;
            for (int i = 0; i < n; i++) {
                int x0 = x + i * w / n, x1 = x + (i + 1) * w / n;
                boolean on = i == get.get();
                if (on) Draw.roundRect(r, x0 + 1, y + 1, x1 - x0 - 2, h - 2, 3, ACCENT);
                r.text(opts[i], (x0 + x1) / 2 - r.textWidth(opts[i]) / 2, y + 4, on ? ON_TEXT : MUTED, false);
            }
        }
        void press(int mx, int my) { set.accept(Math.max(0, Math.min(opts.length - 1, (mx - x) * opts.length / Math.max(1, w)))); }
    }

    /** Profit (green, up) and loss (red, down) per time bucket. */
    static final class BarChart extends Widget {
        final Supplier<StatsStore.Window> win;
        BarChart(String l, Supplier<StatsStore.Window> win) { super(l); this.win = win; h = 60; }
        void render(Renderer r, boolean hover, float dt) {
            int ch = h - 10;
            Draw.roundRect(r, x, y, w, ch, 4, WELL);
            List<StatsStore.Bucket> b = FrostCore.stats.series(win.get(), LocalDate.now());
            BigDecimal maxAbs = BigDecimal.ZERO;
            for (StatsStore.Bucket k : b) maxAbs = maxAbs.max(k.net().abs());
            if (maxAbs.signum() == 0) {
                String t = "No payments in this period";
                r.text(t, x + w / 2 - r.textWidth(t) / 2, y + ch / 2 - 4, MUTED, false);
                return;
            }
            int n = b.size(), base = y + ch / 2, half = ch / 2 - 2;
            for (int i = 0; i < n; i++) {
                BigDecimal net = b.get(i).net();
                if (net.signum() == 0) continue;
                int bx = x + 2 + i * (w - 4) / n, bw = Math.max(1, (w - 4) / n - (n <= 31 ? 1 : 0));
                int bh = Math.max(1, net.abs().multiply(BigDecimal.valueOf(half)).divide(maxAbs, 0, java.math.RoundingMode.HALF_UP).intValue());
                if (net.signum() > 0) r.fill(bx, base - bh, bx + bw, base, GREEN);
                else r.fill(bx, base, bx + bw, base + bh, RED);
            }
            r.fill(x + 2, base, x + w - 2, base + 1, BORDER);
            r.text("+" + Amounts.format(maxAbs), x + 4, y + 2, MUTED, false);
            r.text(b.get(0).label(), x + 2, y + ch + 1, MUTED, false);
            String last = b.get(n - 1).label();
            r.text(last, x + w - r.textWidth(last) - 2, y + ch + 1, MUTED, false);
        }
        boolean contains(int mx, int my) { return false; }
    }

    /** Per-player totals from YOUR chat (never server-wide). */
    static final class Leaderboard extends Widget {
        static final int ROWS = 4;
        final Supplier<StatsStore.SortMode> sort; final Supplier<StatsStore.Window> win;
        Leaderboard(String l, Supplier<StatsStore.SortMode> s, Supplier<StatsStore.Window> w) { super(l); sort = s; win = w; h = 10 + ROWS * 11 + 1; }
        void render(Renderer r, boolean hover, float dt) {
            r.text("Players you traded with (your chat only)", x + 2, y, MUTED, false);
            var rows = FrostCore.stats.leaderboard(sort.get(), win.get(), LocalDate.now());
            if (rows.isEmpty()) { r.text("No data yet", x + 2, y + 12, MUTED, false); return; }
            for (int i = 0; i < Math.min(ROWS, rows.size()); i++) {
                var row = rows.get(i);
                int ry = y + 11 + i * 11;
                r.text((i + 1) + ". " + row.player(), x + 2, ry, TEXT, true);
                String net = signed(row.net());
                r.text(net, x + w - 44 - r.textWidth(net), ry, row.net().signum() >= 0 ? GREEN : RED, true);
                String cnt = "x" + row.count();
                r.text(cnt, x + w - 2 - r.textWidth(cnt), ry, MUTED, false);
            }
        }
        boolean contains(int mx, int my) { return false; }
    }

    /** Non-interactive dashboard cards for the Home page. */
    static final class HomeCards extends Widget {
        HomeCards() { super("home"); }
        void render(Renderer r, boolean hover, float dt) {
            Draw.card(r, x, y, w, 64, CARD, BORDER);
            r.text("Welcome back", x + 12, y + 12, TEXT, true);
            r.text("Frost Client 0.4", x + 12, y + 26, MUTED, false);
            r.text("Right Shift opens this menu", x + 12, y + 40, MUTED, false);
            String fps = String.valueOf(Math.round(FrostCore.fps.current()));
            int fx = x + w - 16 - Math.round(r.textWidth(fps) * 2.5f);
            Draw.bigText(r, fps, fx, y + 14, ACCENT, 2.5f);
            r.text("FPS", x + w - 16 - r.textWidth("FPS"), y + 42, MUTED, false);

            LocalDate d = LocalDate.now();
            int cw = (w - 12) / 3, sy = y + 72;
            String[] names = {"Today", "7 days", "Payments seen"};
            for (int i = 0; i < 3; i++) {
                int cx = x + i * (cw + 6);
                Draw.card(r, cx, sy, cw, 44, CARD, BORDER);
                r.text(names[i], cx + 10, sy + 8, MUTED, false);
                String v; int col = TEXT;
                if (i == 2) { v = String.valueOf(FrostCore.stats.size()); col = ACCENT; }
                else {
                    BigDecimal net = FrostCore.stats.summary(i == 0 ? StatsStore.Window.DAILY : StatsStore.Window.WEEKLY, d).net();
                    v = signed(net); col = net.signum() >= 0 ? GREEN : RED;
                }
                Draw.bigText(r, Draw.fit(r, v, (int) ((cw - 16) / 1.5f)), cx + 10, sy + 22, col, 1.5f);
            }
            Draw.card(r, x, y + 124, w, 66, CARD, BORDER);
            r.text("ACTIVE", x + 12, y + 130, MUTED, false);
        }
        boolean contains(int mx, int my) { return false; }
    }

    // ------------------------------------------------------------------ modules + pages
    private static final class Module {
        final String name, desc; final Page page;
        final Supplier<Boolean> get; final Consumer<Boolean> set; final Supplier<List<Widget>> settings;
        Module(String n, String d, Page p, Supplier<Boolean> g, Consumer<Boolean> s, Supplier<List<Widget>> st) {
            name = n; desc = d; page = p; get = g; set = s; settings = st;
        }
    }

    private static final class Section {
        final List<Widget> ws; final int cols;
        Section(List<Widget> ws, int cols) { this.ws = ws; this.cols = cols; }
    }

    private final List<Module> modules = new ArrayList<>();
    private Page page = Page.HOME;
    private String selected = "FPS Counter";
    private String query = "";
    private boolean searchFocus = false;
    private boolean editing = false;
    private final boolean animate;
    private final long openedAt = System.currentTimeMillis();
    private long lastFrame = openedAt;
    private int statWin = 1, lbSort = 0;
    private List<Section> sections = new ArrayList<>();
    private HomeCards homeCards;
    private Toggle homeFps, homePay;
    private Widget dragging;
    private Renderer lastR;
    private int mouseX, mouseY;
    private int px, py, pw, ph, cx, cy, cw;
    private final HudEditor editor = new HudEditor(FrostCore.hud);

    public FrostMenu() { this(true); }

    public FrostMenu(boolean animate) {
        this.animate = animate;
        Settings s = FrostCore.settings;
        modules.add(new Module("FPS Counter", "Live FPS with average and 1% low", Page.HUD,
            () -> s.fpsEnabled, v -> { s.fpsEnabled = v; HudElement e = FrostCore.element("fps"); if (e != null) e.enabled = v; },
            () -> List.of(
                new Toggle("Show average FPS", () -> s.fpsShowAverage, v -> s.fpsShowAverage = v),
                new Toggle("Show 1% low", () -> s.fpsShowOnePercentLow, v -> s.fpsShowOnePercentLow = v),
                new Toggle("Color by FPS", () -> s.fpsColorByValue, v -> s.fpsColorByValue = v),
                new Slider("Size", 0.5, 3.0, 0.1, () -> (double) s.fpsScale, v -> s.fpsScale = v.floatValue()))));
        modules.add(new Module("Payment Popups", "Icon, name, amount and game for each payment", Page.PAYMENTS,
            () -> s.notificationsEnabled, v -> s.notificationsEnabled = v,
            () -> List.of(
                new Toggle("Show amount + game", () -> s.toastShowDetails, v -> s.toastShowDetails = v),
                new Toggle("Show background", () -> s.toastShowBackground, v -> s.toastShowBackground = v),
                new Slider("Popup size", 0.5, 3.0, 0.1, () -> (double) s.toastScale, v -> s.toastScale = v.floatValue()),
                new Slider("Duration (seconds)", 1, 10, 0.5, () -> s.toastDurationMillis / 1000.0, v -> s.toastDurationMillis = (int) Math.round(v * 1000)),
                new Slider("Distance from top", 0, 120, 2, () -> (double) s.toastOffsetY, v -> s.toastOffsetY = (int) Math.round(v)),
                new Button("Preview popup", () -> {
                    if (FrostCore.toasts == null) return;
                    long now = System.currentTimeMillis();
                    FrostCore.toasts.push(new PaymentEvent(now, "Preview", new BigDecimal("10000000"), Direction.INCOMING,
                        Optional.of(PaymentRule.exact("paper", "Paper", "minecraft:paper", "10M"))), now);
                }))));
        rebuild();
    }

    private Module module(String name) {
        for (Module m : modules) if (m.name.equals(name)) return m;
        return null;
    }

    private Card cardFor(Module m) {
        return new Card(m.name, m.desc, m.get, m.set, () -> m.name.equals(selected), () -> {
            selected = m.name;
            if (!query.isEmpty()) { query = ""; searchFocus = false; page = m.page; }
            rebuild();
        });
    }

    private void rebuild() {
        sections = new ArrayList<>();
        homeCards = null; homeFps = homePay = null; dragging = null;
        if (!query.isEmpty()) {
            List<Widget> hits = new ArrayList<>();
            String q = query.toLowerCase();
            for (Module m : modules)
                if (m.name.toLowerCase().contains(q) || m.desc.toLowerCase().contains(q)) hits.add(cardFor(m));
            if (hits.isEmpty()) sections.add(new Section(List.of(new Label("none", () -> "No modules match \"" + query + "\"", MUTED)), 1));
            else sections.add(new Section(hits, 2));
            return;
        }
        switch (page) {
            case HOME -> {
                homeCards = new HomeCards();
                homeFps = new Toggle("FPS counter", () -> FrostCore.settings.fpsEnabled, v -> module("FPS Counter").set.accept(v));
                homePay = new Toggle("Payment popups", () -> FrostCore.settings.notificationsEnabled, v -> module("Payment Popups").set.accept(v));
            }
            case HUD, PAYMENTS -> {
                if (page == Page.HUD) sections.add(new Section(List.of(new Button("Edit HUD positions", () -> editing = true)), 1));
                List<Widget> cards = new ArrayList<>();
                Module sel = null;
                for (Module m : modules) if (m.page == page) { cards.add(cardFor(m)); if (m.name.equals(selected)) sel = m; }
                if (sel == null) for (Module m : modules) if (m.page == page) { sel = m; selected = m.name; break; }
                sections.add(new Section(cards, 2));
                if (sel != null) {
                    final String title = sel.name + " settings";
                    sections.add(new Section(List.of(new Label("header", () -> title, ACCENT)), 1));
                    sections.add(new Section(sel.settings.get(), 2));
                }
            }
            case STATS -> {
                StatsStore.Window[] wins = {StatsStore.Window.DAILY, StatsStore.Window.WEEKLY, StatsStore.Window.MONTHLY, StatsStore.Window.ALL_TIME};
                String[] winNames = {"Today", "7 days", "30 days", "All time"};
                StatsStore.SortMode[] sorts = {StatsStore.SortMode.RICHEST, StatsStore.SortMode.BIGGEST_WINNERS,
                    StatsStore.SortMode.BIGGEST_LOSERS, StatsStore.SortMode.MOST_ACTIVE};
                String[] sortNames = {"Richest", "Winners", "Losers", "Active"};
                List<Widget> w = new ArrayList<>();
                w.add(new Segmented("window", winNames, () -> statWin, v -> statWin = v));
                w.add(new Label("quick", () -> {
                    LocalDate d = LocalDate.now();
                    return "1d " + signed(FrostCore.stats.summary(wins[0], d).net()) + "  7d " + signed(FrostCore.stats.summary(wins[1], d).net())
                        + "  30d " + signed(FrostCore.stats.summary(wins[2], d).net()) + "  All " + signed(FrostCore.stats.summary(wins[3], d).net());
                }, TEXT));
                w.add(new Label("summary", () -> {
                    var sm = FrostCore.stats.summary(wins[statWin], LocalDate.now());
                    return winNames[statWin] + ": net " + signed(sm.net()) + "  in " + Amounts.format(sm.received()) + "  out " + Amounts.format(sm.sent());
                }, ACCENT));
                w.add(new Label("ratio", () -> {
                    var sm = FrostCore.stats.summary(wins[statWin], LocalDate.now());
                    return "Sent " + sm.paymentsSent() + "  Got " + sm.paymentsReceived() + "  ratio "
                        + Math.round(sm.payoutRatio() * 100) + "% (not a win rate)";
                }, MUTED));
                w.add(new BarChart("chart", () -> wins[statWin]));
                w.add(new Segmented("sort", sortNames, () -> lbSort, v -> lbSort = v));
                w.add(new Leaderboard("board", () -> sorts[lbSort], () -> wins[statWin]));
                sections.add(new Section(w, 1));
            }
            default -> sections.add(new Section(List.of(
                new Label("a1", () -> "Frost Client 0.4", ACCENT),
                new Label("a2", () -> "Open this menu: Right Shift (change it in Options > Controls).", TEXT),
                new Label("a3", () -> "Payment popups read system messages only, never player chat.", MUTED),
                new Label("a4", () -> "Stats only count payments shown in YOUR chat.", MUTED),
                new Label("a5", () -> "Settings save when you close this menu.", MUTED)), 1));
        }
    }

    static String signed(BigDecimal v) { return (v.signum() >= 0 ? "+" : "-") + Amounts.format(v.abs()); }

    private List<Widget> allWidgets() {
        List<Widget> all = new ArrayList<>();
        if (homeCards != null) { all.add(homeCards); all.add(homeFps); all.add(homePay); }
        for (Section s : sections) all.addAll(s.ws);
        return all;
    }

    // ------------------------------------------------------------------ layout
    private float openProgress() {
        if (!animate) return 1f;
        float t = Math.min(1f, (System.currentTimeMillis() - openedAt) / 220f);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    private void layout(Renderer r) {
        pw = Math.min(MAX_W, r.width() - 16);
        ph = Math.min(MAX_H, r.height() - 12);
        px = (r.width() - pw) / 2;
        py = (r.height() - ph) / 2 + Math.round((1f - openProgress()) * 10);
        cx = px + SIDE + 4; cy = py + 34; cw = pw - SIDE - 12;
        if (homeCards != null) {
            homeCards.x = cx; homeCards.y = cy; homeCards.w = cw; homeCards.h = 190;
            homeFps.x = cx + 8; homeFps.y = cy + 142; homeFps.w = cw - 16;
            homePay.x = cx + 8; homePay.y = cy + 164; homePay.w = cw - 16;
        }
        int y = cy;
        for (Section s : sections) {
            int cols = s.cols, gap = 6, colW = (cw - gap * (cols - 1)) / cols, i = 0;
            while (i < s.ws.size()) {
                int rowH = 0;
                for (int c = 0; c < cols && i + c < s.ws.size(); c++) {
                    Widget w = s.ws.get(i + c);
                    w.x = cx + c * (colW + gap); w.y = y; w.w = colW;
                    rowH = Math.max(rowH, w.h);
                }
                y += rowH + 4;
                i += cols;
            }
            y += 4;
        }
    }

    // ------------------------------------------------------------------ drawing
    public void render(Renderer r, int mx, int my) {
        lastR = r; mouseX = mx; mouseY = my;
        long now = System.currentTimeMillis();
        float dt = Math.min(100, now - lastFrame); lastFrame = now;
        layout(r);
        if (editing) { renderEditor(r); return; }

        float p = openProgress();
        r.fill(0, 0, r.width(), r.height(), Draw.lerp(0x00050A14, DIM, p));
        snow(r, now);
        Draw.roundRect(r, px - 1, py - 1, pw + 2, ph + 2, 7, BORDER);
        Draw.roundRect(r, px, py, pw, ph, 6, PANEL);
        Draw.roundRect(r, px, py, SIDE, ph, 6, SIDEBAR);
        r.fill(px + SIDE - 6, py, px + SIDE, py + ph, SIDEBAR);

        // sidebar
        r.item("minecraft:blue_ice", px + 8, py + 8);
        r.text("FROST", px + 28, py + 10, ACCENT, true);
        r.text("CLIENT", px + 28, py + 20, MUTED, false);
        Page[] pages = Page.values();
        for (int i = 0; i < pages.length; i++) {
            int ny = py + 40 + i * 25;
            boolean on = query.isEmpty() && pages[i] == page;
            boolean hv = mx >= px + 6 && mx < px + SIDE - 6 && my >= ny && my < ny + 23;
            if (on) { Draw.roundRect(r, px + 6, ny, SIDE - 12, 23, 4, CARD_HI); Draw.roundRect(r, px + 6, ny + 5, 2, 13, 1, ACCENT); }
            else if (hv) Draw.roundRect(r, px + 6, ny, SIDE - 12, 23, 4, 0x30FFFFFF);
            r.item(pages[i].icon, px + 12, ny + 4);
            r.text(pages[i].title, px + 32, ny + 8, on ? TEXT : MUTED, true);
        }
        r.text("v0.4", px + 12, py + ph - 14, MUTED, false);

        // header: title + search
        String title = query.isEmpty() ? page.title : "Search";
        String sub = query.isEmpty() ? page.sub : "Results for \"" + query + "\"";
        r.text(title, cx, py + 8, TEXT, true);
        r.text(sub, cx, py + 20, MUTED, false);
        int[] sb = searchBox();
        Draw.card(r, sb[0], sb[1], sb[2], sb[3], WELL, searchFocus ? ACCENT : BORDER);
        String shown = query.isEmpty() && !searchFocus ? "Search modules" : query + (searchFocus && (now / 500) % 2 == 0 ? "_" : "");
        r.text(Draw.fit(r, shown, sb[2] - 10), sb[0] + 5, sb[1] + 5, query.isEmpty() && !searchFocus ? MUTED : TEXT, false);

        for (Widget w : allWidgets()) w.render(r, w.contains(mx, my), dt);
    }

    private int[] searchBox() { return new int[]{px + pw - 8 - 120, py + 8, 120, 16}; }

    /** Subtle falling snow behind the panel. Cheap: 36 small squares, no state. */
    private static void snow(Renderer r, long t) {
        for (int i = 0; i < 36; i++) {
            int x = (int) ((i * 97L) % Math.max(1, r.width())) + (int) (4 * Math.sin(t / 900.0 + i));
            int y = (int) (((t / 35) + i * 53L) % Math.max(1, r.height()));
            int size = 1 + (i % 3 == 0 ? 1 : 0);
            r.fill(x, y, x + size, y + size, 0x66FFFFFF);
        }
    }

    private void renderEditor(Renderer r) {
        int W = r.width(), H = r.height();
        r.fill(0, 0, W, H, 0xC0050A14);
        for (int gx = 8; gx < W; gx += 16) for (int gy = 8; gy < H; gy += 16) r.fill(gx, gy, gx + 1, gy + 1, 0x30FFFFFF);
        int guideX = editor.snappedX() ? ACCENT : 0x609FB6D6, guideY = editor.snappedY() ? ACCENT : 0x609FB6D6;
        Draw.dashedV(r, W / 2, 0, H, guideX);
        Draw.dashedH(r, 0, W, H / 2, guideY);
        String hint = "Drag the boxes to move them  -  ESC to finish";
        Draw.card(r, W / 2 - r.textWidth(hint) / 2 - 8, 8, r.textWidth(hint) + 16, 18, CARD, BORDER);
        r.text(hint, W / 2 - r.textWidth(hint) / 2, 13, TEXT, true);
        for (HudElement e : FrostCore.hud) {
            if (!e.enabled || e.width(r) == 0) continue;
            int x = e.x, y = e.y, w = e.width(r), h = e.height(r);
            boolean active = editor.dragging() == e;
            Draw.roundRect(r, x - 3, y - 3, w + 6, h + 6, 5, active ? ACCENT : ACCENT_DIM);
            Draw.roundRect(r, x - 2, y - 2, w + 4, h + 4, 4, 0x80050A14);
            r.text(e.name, x, y - 13, active ? ACCENT : MUTED, true);
        }
    }

    // ------------------------------------------------------------------ input
    public boolean mousePressed(int mx, int my, int button) {
        if (lastR == null || button != 0) return false;
        if (editing) return editor.press(lastR, mx, my);
        int[] sb = searchBox();
        searchFocus = mx >= sb[0] && mx <= sb[0] + sb[2] && my >= sb[1] && my < sb[1] + sb[3];
        if (searchFocus) return true;
        Page[] pages = Page.values();
        for (int i = 0; i < pages.length; i++) {
            int ny = py + 40 + i * 25;
            if (mx >= px + 6 && mx < px + SIDE - 6 && my >= ny && my < ny + 23) {
                query = ""; page = pages[i]; rebuild();
                return true;
            }
        }
        List<Widget> all = allWidgets();
        for (int i = all.size() - 1; i >= 0; i--) {
            Widget w = all.get(i);
            if (w.contains(mx, my)) { dragging = w; w.press(mx, my); return true; }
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

    /** GLFW key code in; letters/digits/space/backspace type into the search box when it is focused. */
    public KeyResult key(int code) {
        if (editing) {
            if (code == 256) editing = false;
            return KeyResult.NONE;
        }
        if (searchFocus) {
            if (code == 256) { if (!query.isEmpty()) { query = ""; rebuild(); } else searchFocus = false; return KeyResult.NONE; }
            if (code == 257) { searchFocus = false; return KeyResult.NONE; }
            if (code == 259) { if (!query.isEmpty()) { query = query.substring(0, query.length() - 1); rebuild(); } return KeyResult.NONE; }
            char c = 0;
            if (code >= 65 && code <= 90) c = (char) (code + 32);
            else if ((code >= 48 && code <= 57) || code == 32) c = (char) code;
            if (c != 0 && query.length() < 24) { query += c; rebuild(); }
            return KeyResult.NONE;
        }
        return code == 256 ? KeyResult.CLOSE : KeyResult.NONE;
    }

    public void onClose() { FrostCore.saveAll(); }

    // ------------------------------------------------------------------ test helpers
    public boolean isEditing() { return editing; }
    public String pageName() { return page.title; }
    public String query() { return query; }
    public boolean isSearchFocused() { return searchFocus; }
    public String selectedModule() { return selected; }
    public int[] searchBounds() { return searchBox(); }
    public int[] panelBounds() { return new int[]{px, py, pw, ph}; }

    /** {x, y, w, h} of a widget by label on the current page; null if absent. */
    public int[] bounds(String label) {
        for (Widget w : allWidgets()) if (w.label.equals(label)) return new int[]{w.x, w.y, w.w, w.h};
        return null;
    }

    /** The clickable switch region of a card or toggle, by label. */
    public int[] toggleBounds(String label) {
        for (Widget w : allWidgets()) if (w.label.equals(label)) return w.toggleRegion();
        return null;
    }

    public int[] tabBounds(String name) {
        Page[] pages = Page.values();
        for (int i = 0; i < pages.length; i++)
            if (pages[i].title.equals(name)) return new int[]{px + 6, py + 40 + i * 25, SIDE - 12, 23};
        return null;
    }

    public int contentBottom() {
        int b = 0;
        for (Widget w : allWidgets()) b = Math.max(b, w.y + w.h);
        return b;
    }
}
