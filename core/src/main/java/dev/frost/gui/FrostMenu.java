package dev.frost.gui;

import dev.frost.core.*;
import dev.frost.hud.HudEditor;
import dev.frost.hud.HudElement;
import dev.frost.hud.Renderer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The Frost menu: sidebar, greeting header, search, home dashboard, module grid, stats and HUD editor.
 * All layout, drawing and input is driven through Renderer + plain mouse/key events (testable).
 */
public final class FrostMenu {
    public enum KeyResult { NONE, CLOSE }

    // ---- frost palette (glass over the game, icy blue accent)
    static final int DIM = 0xA8040810, PANEL = 0xF40B1220, SIDEBAR = 0xF006101C, CARD = 0xB0111B2E, CARD_HI = 0xB8182640,
        BORDER = 0x40A9C9F0, ACCENT = 0xFF7CC4FF, ACCENT_ON = 0xFF5CA8FF, ACCENT_DIM = 0xFF3F7DB5,
        SEL_FILL = 0xB8182E52, SEL_BORDER = 0xFF5C9DE0, TEXT = 0xFFEFF6FF, MUTED = 0xFF8497B5, OFF = 0xFF303B52,
        ON_TEXT = 0xFF08121F, GREEN = 0xFF7CFFB2, RED = 0xFFFF6B6B, WELL = 0xFF0A1222, PILL = 0x30FFFFFF;
    static final int SIDE = 104, MAX_W = 470, MAX_H = 272;

    enum Page {
        HOME("Home", "home", "Everything at a glance"),
        COMBAT("Combat", "combat", "Aim, track and read the fight"),
        HUD("HUD", "hud", "Overlays you can move and resize"),
        APPS("Apps", "apps", "Spotify, lyrics and Discord"),
        PAYMENTS("Payments", "payments", "Popups for payments in your chat"),
        STATS("Stats", "stats", "Your observed gambling results"),
        ABOUT("About", "about", "About Frost Client");
        final String title, icon, sub;
        Page(String t, String i, String s) { title = t; icon = i; sub = s; }
    }

    /** Sidebar rows: pages and section labels, in order. */
    private static final Object[] NAV = {Page.HOME, "MODULES", Page.COMBAT, Page.HUD, Page.APPS, Page.PAYMENTS, "CLIENT", Page.STATS, Page.ABOUT};
    private static final String[] HOME_ACTIVE = {"FPS Counter", "Keystrokes", "Crosshair", "Payment Popups"};

    static int ty(int y, int h) { return y + (h - 9) / 2; }   // top of a 9px text line centered in a row

    // ------------------------------------------------------------------ widgets
    abstract static class Widget {
        final String label; int x, y, w, h = 20; int span = 1;
        Widget(String label) { this.label = label; }
        abstract void render(Renderer r, boolean hover, float dt);
        void press(int mx, int my) {}
        void drag(int mx) {}
        boolean contains(int mx, int my) { return w > 0 && mx >= x && my >= y && mx <= x + w && my < y + h; }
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
            if (hover) r.roundRect(x, y, w, h, 5, 0x18FFFFFF);
            r.text(label, x + 6, ty(y, h), TEXT, false);
            Draw.sw(r, x + w - 28, y + (h - 12) / 2, anim.step(get.get(), dt), OFF, ACCENT_ON);
        }
        void press(int mx, int my) { set.accept(!get.get()); }
        int[] toggleRegion() { return new int[]{x, y, w, h}; }
    }

    static final class Slider extends Widget {
        final double min, max, step; final Supplier<Double> get; final Consumer<Double> set;
        Slider(String l, double min, double max, double step, Supplier<Double> g, Consumer<Double> s) {
            super(l); this.min = min; this.max = max; this.step = step; get = g; set = s; h = 26;
        }
        private String fmt(double v) { return step >= 1 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v); }
        void render(Renderer r, boolean hover, float dt) {
            double v = get.get();
            r.text(label, x + 6, y + 1, TEXT, false);
            String vs = fmt(v);
            r.text(vs, x + w - r.textWidth(vs) - 6, y + 1, ACCENT, false);
            int tw = w - 12;
            r.roundRect(x + 6, y + 16, tw, 4, 2, OFF);
            int fw = Math.max(0, Math.min(tw, (int) Math.round(tw * (v - min) / (max - min))));
            if (fw > 0) r.roundRect(x + 6, y + 16, fw, 4, 2, ACCENT_ON);
            r.dot(x + 6 + fw, y + 18, 4.5f, TEXT);
        }
        void press(int mx, int my) { drag(mx); }
        void drag(int mx) {
            double f = Math.max(0, Math.min(1, (mx - (x + 6)) / (double) Math.max(1, w - 12)));
            double v = Math.round((min + f * (max - min)) / step) * step;
            set.accept(Math.max(min, Math.min(max, v)));
        }
    }

    static final class Button extends Widget {
        final Runnable action;
        Button(String l, Runnable a) { super(l); action = a; }
        void render(Renderer r, boolean hover, float dt) {
            Draw.card(r, x, y, w, h, 6, hover ? CARD_HI : CARD, hover ? ACCENT_DIM : BORDER);
            r.textBold(label, x + w / 2 - r.textWidthBold(label) / 2, ty(y, h), TEXT, false);
        }
        void press(int mx, int my) { action.run(); }
    }

    /** Small accent text link with a chevron, e.g. "View >" or "< Back". */
    static final class Link extends Widget {
        final Runnable action; final boolean left;
        Link(String l, Runnable a) { this(l, a, false); }
        Link(String l, Runnable a, boolean left) { super(l); action = a; this.left = left; h = 14; }
        void render(Renderer r, boolean hover, float dt) {
            int c = hover ? TEXT : ACCENT;
            if (left) {
                r.line(x + 3, y + 5, x, y + 8, 1.2f, c); r.line(x, y + 8, x + 3, y + 11, 1.2f, c);
                r.text(label, x + 8, y + 2, c, false);
            } else {
                r.text(label, x, y + 2, c, false);
                int ax = x + r.textWidth(label) + 6;
                r.line(ax, y + 5, ax + 3, y + 8, 1.2f, c); r.line(ax + 3, y + 8, ax, y + 11, 1.2f, c);
            }
        }
        void press(int mx, int my) { action.run(); }
    }

    /** Live crosshair preview on a dark well. */
    static final class CrosshairPreview extends Widget {
        CrosshairPreview() { super("preview"); h = 56; }
        void render(Renderer r, boolean hover, float dt) {
            r.roundRect(x, y, w, h, 7, WELL);
            r.text("Preview", x + 8, y + 5, MUTED, false);
            r.pushScale(2f);                                           // drawn 2x so details are easy to judge
            try { dev.frost.hud.CrosshairHud.draw(r, (x + w / 2) / 2, (y + h / 2 + 3) / 2, FrostCore.settings, 0f, 0f); }
            finally { r.popScale(); }
        }
        boolean contains(int mx, int my) { return false; }
    }

    /** Four preset buttons in a 2x2 grid. */
    static final class PresetPanel extends Widget {
        final String[] names; final Runnable[] actions;
        PresetPanel(String[] names, Runnable[] actions) { super("presets"); this.names = names; this.actions = actions; h = 56; }
        private int[] cell(int i) { int cw2 = (w - 4) / 2; return new int[]{x + (i % 2) * (cw2 + 4), y + (i / 2) * 30, cw2, 26}; }
        void render(Renderer r, boolean hover, float dt) {
            for (int i = 0; i < names.length; i++) {
                int[] c = cell(i);
                Draw.card(r, c[0], c[1], c[2], c[3], 6, CARD, BORDER);
                r.textBold(names[i], c[0] + c[2] / 2 - r.textWidthBold(names[i]) / 2, ty(c[1], c[3]), TEXT, false);
            }
        }
        void press(int mx, int my) {
            for (int i = 0; i < names.length; i++) { int[] c = cell(i); if (mx >= c[0] && mx <= c[0] + c[2] && my >= c[1] && my < c[1] + c[3]) { actions[i].run(); return; } }
        }
    }

    /** Single-line text box: click to focus, type, Backspace, Ctrl+V to paste. Spans the full width. */
    static final class TextField extends Widget {
        final String caption; final Supplier<String> get; final Consumer<String> set; final int maxLen; boolean focused; boolean noSpaces;
        TextField(String key, String caption, Supplier<String> g, Consumer<String> s, int maxLen) {
            super(key); this.caption = caption; get = g; set = s; this.maxLen = maxLen; h = 22; span = 2;
        }
        void render(Renderer r, boolean hover, float dt) {
            Draw.card(r, x, y, w, h, 6, WELL, focused ? ACCENT : (hover ? ACCENT_DIM : BORDER));
            r.text(caption, x + 8, ty(y, h), MUTED, false);
            int vx = x + 8 + r.textWidth(caption) + 8;
            String v = get.get();
            String shown = v + (focused && (System.currentTimeMillis() / 500) % 2 == 0 ? "|" : "");
            if (v.isEmpty() && !focused) r.text("not set", vx, ty(y, h), 0xFF4D5C78, false);
            else r.text(Draw.fit(r, shown, x + w - 8 - vx), vx, ty(y, h), TEXT, false);
        }
    }

    static final class Label extends Widget {
        final Supplier<String> text; final int color;
        Label(String key, Supplier<String> t, int color) { super(key); text = t; this.color = color; h = 12; span = 2; }
        void render(Renderer r, boolean hover, float dt) { r.text(Draw.fit(r, text.get(), w - 4), x + 2, y + 1, color, false); }
        boolean contains(int mx, int my) { return false; }
    }

    /** A module card: bold title, truncated description, chevron, switch. Click body = select, click switch = toggle. */
    static final class Card extends Widget {
        final String desc; final Supplier<Boolean> get; final Consumer<Boolean> set;
        final Supplier<Boolean> selected; final Runnable onSelect; final Anim anim = new Anim();
        Card(String title, String desc, Supplier<Boolean> g, Consumer<Boolean> s, Supplier<Boolean> sel, Runnable onSelect) {
            super(title); this.desc = desc; get = g; set = s; selected = sel; this.onSelect = onSelect; h = 36;
        }
        void render(Renderer r, boolean hover, float dt) {
            boolean sel = selected.get();
            Draw.card(r, x, y, w, h, 7, sel ? SEL_FILL : (hover ? CARD_HI : CARD), sel ? SEL_BORDER : BORDER);
            r.textBold(label, x + 12, y + 6, TEXT, false);
            r.text(Draw.fit(r, desc, w - 72), x + 12, y + 19, MUTED, false);
            int cx = x + w - 48, cy = y + h / 2;
            r.line(cx - 3, cy - 1, cx, cy + 2, 1.2f, MUTED); r.line(cx, cy + 2, cx + 3, cy - 1, 1.2f, MUTED);
            if (get != null) Draw.sw(r, x + w - 34, y + h / 2 - 6, anim.step(get.get(), dt), OFF, ACCENT_ON);
        }
        void press(int mx, int my) {
            if (get != null && mx >= x + w - 42) set.accept(!get.get()); else onSelect.run();
        }
        int[] toggleRegion() { return get == null ? null : new int[]{x + w - 42, y, 42, h}; }
    }

    static final class Segmented extends Widget {
        final String[] opts; final Supplier<Integer> get; final Consumer<Integer> set;
        Segmented(String l, String[] o, Supplier<Integer> g, Consumer<Integer> s) { super(l); opts = o; get = g; set = s; h = 18; }
        void render(Renderer r, boolean hover, float dt) {
            r.roundRect(x, y, w, h, 6, OFF);
            int n = opts.length;
            for (int i = 0; i < n; i++) {
                int x0 = x + i * w / n, x1 = x + (i + 1) * w / n;
                boolean on = i == get.get();
                if (on) r.roundRect(x0 + 1, y + 1, x1 - x0 - 2, h - 2, 5, ACCENT_ON);
                r.text(opts[i], (x0 + x1) / 2 - r.textWidth(opts[i]) / 2, ty(y, h), on ? ON_TEXT : MUTED, false);
            }
        }
        void press(int mx, int my) { set.accept(Math.max(0, Math.min(opts.length - 1, (mx - x) * opts.length / Math.max(1, w)))); }
    }

    /** NET / IN / OUT cards for the selected window. */
    static final class StatCards extends Widget {
        final Supplier<StatsStore.Window> win;
        StatCards(String l, Supplier<StatsStore.Window> win) { super(l); this.win = win; h = 36; }
        void render(Renderer r, boolean hover, float dt) {
            var sm = FrostCore.stats.summary(win.get(), LocalDate.now());
            String[] caps = {"NET", "IN", "OUT"};
            String[] vals = {signed(sm.net()), Amounts.format(sm.received()), Amounts.format(sm.sent())};
            int[] cols = {sm.net().signum() >= 0 ? GREEN : RED, GREEN, RED};
            int cw3 = (w - 12) / 3;
            for (int i = 0; i < 3; i++) {
                int bx = x + i * (cw3 + 6);
                Draw.card(r, bx, y, cw3, h, 7, CARD, BORDER);
                r.text(caps[i], bx + 10, y + 5, MUTED, false);
                Draw.bigText(r, Draw.fit(r, vals[i], (int) ((cw3 - 16) / 1.3f)), bx + 10, y + 16, cols[i], 1.3f, true);
            }
        }
        boolean contains(int mx, int my) { return false; }
    }

    /** Profit (green, up) and loss (red, down) per time bucket. */
    static final class BarChart extends Widget {
        final Supplier<StatsStore.Window> win;
        BarChart(String l, Supplier<StatsStore.Window> win) { super(l); this.win = win; h = 52; }
        void render(Renderer r, boolean hover, float dt) {
            int ch = h - 11;
            r.roundRect(x, y, w, ch, 6, WELL);
            List<StatsStore.Bucket> b = FrostCore.stats.series(win.get(), LocalDate.now());
            BigDecimal maxAbs = BigDecimal.ZERO;
            for (StatsStore.Bucket k : b) maxAbs = maxAbs.max(k.net().abs());
            if (maxAbs.signum() == 0) {
                String t = "No payments in this period";
                r.text(t, x + w / 2 - r.textWidth(t) / 2, ty(y, ch), MUTED, false);
                return;
            }
            int n = b.size(), base = y + ch / 2, half = ch / 2 - 3;
            for (int i = 0; i < n; i++) {
                BigDecimal net = b.get(i).net();
                if (net.signum() == 0) continue;
                int bx = x + 4 + i * (w - 8) / n, bw = Math.max(1, (w - 8) / n - (n <= 31 ? 1 : 0));
                int bh = Math.max(1, net.abs().multiply(BigDecimal.valueOf(half)).divide(maxAbs, 0, java.math.RoundingMode.HALF_UP).intValue());
                if (net.signum() > 0) r.roundRect(bx, base - bh, bw, bh, Math.min(2, bw / 2), GREEN);
                else r.roundRect(bx, base, bw, bh, Math.min(2, bw / 2), RED);
            }
            r.fill(x + 4, base, x + w - 4, base + 1, BORDER);
            r.text("+" + Amounts.format(maxAbs), x + 6, y + 2, MUTED, false);
            r.text(b.get(0).label(), x + 2, y + ch + 1, MUTED, false);
            String last = b.get(n - 1).label();
            r.text(last, x + w - r.textWidth(last) - 2, y + ch + 1, MUTED, false);
        }
        boolean contains(int mx, int my) { return false; }
    }

    /** Per-player totals from YOUR chat (never server-wide). */
    static final class Leaderboard extends Widget {
        static final int ROWS = 3;
        final Supplier<StatsStore.SortMode> sort; final Supplier<StatsStore.Window> win;
        Leaderboard(String l, Supplier<StatsStore.SortMode> s, Supplier<StatsStore.Window> w) { super(l); sort = s; win = w; h = 12 + ROWS * 12; }
        void render(Renderer r, boolean hover, float dt) {
            r.text("Players you traded with (your chat only)", x + 2, y, MUTED, false);
            var rows = FrostCore.stats.leaderboard(sort.get(), win.get(), LocalDate.now());
            if (rows.isEmpty()) { r.text("No data yet", x + 2, y + 13, MUTED, false); return; }
            for (int i = 0; i < Math.min(ROWS, rows.size()); i++) {
                var row = rows.get(i);
                int ry = y + 13 + i * 12;
                r.text((i + 1) + ". " + row.player(), x + 2, ry, TEXT, false);
                String net = signed(row.net());
                r.textBold(net, x + w - 44 - r.textWidthBold(net), ry, row.net().signum() >= 0 ? GREEN : RED, false);
                String cnt = "x" + row.count();
                r.text(cnt, x + w - 2 - r.textWidth(cnt), ry, MUTED, false);
            }
        }
        boolean contains(int mx, int my) { return false; }
    }

    /** Non-interactive dashboard cards for the Home page (hero, modules ring, active card, bottom cards). */
    static final class HomeCards extends Widget {
        final FrostMenu m;
        HomeCards(FrostMenu m) { super("home"); this.m = m; }

        private void chip(Renderer r, int x, int y, String icon, String text) {
            int w = r.textWidth(text) + 26;
            r.roundRect(x, y, w, 14, 7, PILL);
            Icons.draw(r, icon, x + 9, y + 7, 3.6f, ACCENT);
            r.text(text, x + 17, ty(y, 14), TEXT, false);
        }

        void render(Renderer r, boolean hover, float dt) {
            LocalDate d = LocalDate.now();
            // ---- hero (56 high)
            Draw.card(r, x, y, w, 56, 8, 0xB8142340, BORDER);
            r.roundRect(x + 9, y + 8, 40, 40, 9, CARD_HI);
            r.pushScale(2f); r.item("minecraft:blue_ice", Math.round((x + 13) / 2f), Math.round((y + 12) / 2f)); r.popScale();
            r.dot(x + 46, y + 45, 4.5f, 0xFF0B1220); r.dot(x + 46, y + 45, 3.2f, GREEN);
            Draw.bigText(r, "Frost Client", x + 58, y + 7, TEXT, 1.25f, true);
            r.text(d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)), x + 58, y + 22, MUTED, false);
            var today = FrostCore.stats.summary(StatsStore.Window.DAILY, d);
            int cx0 = x + 58;
            String c1 = "Session " + FrostCore.sessionMinutes() + "m", c2 = "Today " + signed(today.net());
            chip(r, cx0, y + 34, "clock", c1); cx0 += r.textWidth(c1) + 30;
            chip(r, cx0, y + 34, "stats", c2);
            String fps = String.valueOf(Math.round(FrostCore.fps.current()));
            int fw = Draw.bigWidth(r, fps, 1.9f, true);
            Draw.bigText(r, fps, x + w - 14 - fw - r.textWidth("FPS") - 3, y + 6, TEXT, 1.9f, true);
            r.text("FPS", x + w - 14 - r.textWidth("FPS"), y + 13, MUTED, false);
            sparkline(r, x + w - 108, y + 28, 94, 18);

            // ---- modules (ring) + active (84 high)
            int my = y + 62, wl = (int) ((w - 6) * 0.57), wr = w - 6 - wl;
            Draw.card(r, x, my, wl, 84, 8, CARD, BORDER);
            r.text("MODULES", x + 12, my + 7, MUTED, false);
            int on = 0, total = m.modules.size();
            for (Module mod : m.modules) if (mod.get.get()) on++;
            Draw.ring(r, x + 42, my + 50, 24, 3.4f, total == 0 ? 0 : on / (float) total, ACCENT, 0xFF28354F);
            String big = String.valueOf(on);
            Draw.bigText(r, big, x + 42 - Draw.bigWidth(r, big, 1.6f, true) / 2, my + 36, TEXT, 1.6f, true);
            String of = "of " + total + " active";
            Draw.bigText(r, of, x + 42 - Draw.bigWidth(r, of, 0.72f, false) / 2, my + 53, MUTED, 0.72f, false);
            int ry = my + 20;
            for (Page pg : new Page[]{Page.COMBAT, Page.HUD, Page.PAYMENTS}) {
                int cnt = 0, tot = 0;
                for (Module mod : m.modules) if (mod.page == pg) { tot++; if (mod.get.get()) cnt++; }
                r.roundRect(x + 82, ry, 18, 18, 5, PILL);
                Icons.draw(r, pg.icon, x + 91, ry + 9, 4.2f, ACCENT);
                r.text(pg.title, x + 106, ry, TEXT, false);
                int bw = wl - 106 - 14;
                r.roundRect(x + 106, ry + 13, bw, 3, 1, OFF);
                if (cnt > 0) r.roundRect(x + 106, ry + 13, Math.max(3, bw * cnt / Math.max(1, tot)), 3, 1, ACCENT_ON);
                String frac = cnt + "/" + tot;
                r.text(frac, x + wl - 12 - r.textWidth(frac), ry, MUTED, false);
                ry += 21;
            }
            Draw.card(r, x + wl + 6, my, wr, 84, 8, CARD, BORDER);
            r.text("ACTIVE", x + wl + 18, my + 7, MUTED, false);

            // ---- bottom row (52 high)
            int by = my + 90, bw = (w - 12) / 3;
            String[] titles = {"TODAY", "PAYMENTS", "HUD"};
            for (int i = 0; i < 3; i++) {
                int bx = x + i * (bw + 6);
                Draw.card(r, bx, by, bw, 52, 8, CARD, BORDER);
                r.text(titles[i], bx + 12, by + 7, MUTED, false);
            }
            Draw.bigText(r, signed(today.net()), x + 12, by + 19, today.net().signum() >= 0 ? GREEN : RED, 1.4f, true);
            var wk = FrostCore.stats.summary(StatsStore.Window.WEEKLY, d);
            r.text("7 days " + signed(wk.net()), x + 12, by + 36, MUTED, false);
            Draw.bigText(r, String.valueOf(FrostCore.stats.size()), x + bw + 18, by + 19, TEXT, 1.4f, true);
            r.text("seen in your chat", x + bw + 18, by + 36, MUTED, false);
            int n = m.hudElementCount();
            Draw.bigText(r, n + (n == 1 ? " element" : " elements"), x + 2 * (bw + 6) + 12, by + 19, TEXT, 1.4f, true);
            r.text("Drag them anywhere", x + 2 * (bw + 6) + 12, by + 36, MUTED, false);
        }

        private void sparkline(Renderer r, int sx, int sy, int sw, int sh) {
            int n = FrostCore.fpsHistoryCount;
            if (n < 2) return;
            double max = 1; for (int i = 60 - n; i < 60; i++) max = Math.max(max, FrostCore.fpsHistory[i]);
            float px = 0, py = 0;
            for (int i = 0; i < n; i++) {
                float fx = sx + sw * (i + (60 - n)) / 59f;
                float fy = (float) (sy + sh - sh * FrostCore.fpsHistory[60 - n + i] / max);
                if (i > 0) r.line(px, py, fx, fy, 1.3f, ACCENT);
                px = fx; py = fy;
            }
            r.dot(px, py, 2.2f, 0xFFFFFFFF);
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
    private Module detail;                  // module whose settings page is open (null = card grid)
    private String query = "";
    private boolean searchFocus = false;
    private TextField field;                // focused text field on a settings page, if any
    private boolean editing = false;
    private final boolean animate;
    private final long openedAt = System.currentTimeMillis();
    private long lastFrame = openedAt;
    private int statWin = 1, lbSort = 0;
    private List<Section> sections = new ArrayList<>();
    private HomeCards homeCards;
    private final List<Widget> homeWidgets = new ArrayList<>();
    private Widget dragging;
    private Renderer lastR;
    private int mouseX, mouseY;
    private int px, py, pw, ph, cx, cy, cw;
    private final HudEditor editor = new HudEditor(FrostCore.hud);

    public FrostMenu() { this(true); }

    private void toggleElement(String id, boolean v) { HudElement e = FrostCore.element(id); if (e != null) e.enabled = v; }

    public FrostMenu(boolean animate) {
        this.animate = animate;
        Settings s = FrostCore.settings;
        modules.add(new Module("Crosshair", "Style your aim", Page.COMBAT,
            () -> s.crosshairEnabled, v -> { s.crosshairEnabled = v; toggleElement("crosshair", v); },
            () -> {
                int[] colors = {0xFF7CC4FF, 0xFFFFFFFF, 0xFF7CFFB2, 0xFFFF6B6B, 0xFFFF9FD2};
                Runnable[] presets = {
                    () -> preset(s, 0, 6, 1, 2, true, false, 0xFFFFFFFF),
                    () -> preset(s, 1, 4, 2, 0, true, false, 0xFFFFFFFF),
                    () -> preset(s, 0, 5, 1, 3, true, true, 0xFF7CC4FF),
                    () -> preset(s, 2, 6, 1, 2, true, true, 0xFF7CFFB2)};
                return List.of(
                    new CrosshairPreview(),
                    new PresetPanel(new String[]{"Classic", "Dot", "Frost", "Ring"}, presets),
                    new Segmented("Style", new String[]{"Cross", "Dot", "Ring", "T"}, () -> s.crosshairStyle, v -> s.crosshairStyle = v),
                    new Segmented("Color", new String[]{"Ice", "White", "Green", "Red", "Pink"},
                        () -> { for (int i = 0; i < colors.length; i++) if (colors[i] == s.crosshairColor) return i; return -1; }, v -> s.crosshairColor = colors[v]),
                    new Slider("Size", 2, 20, 1, () -> (double) s.crosshairSize, v -> s.crosshairSize = (int) Math.round(v)),
                    new Slider("Thickness", 1, 4, 1, () -> (double) s.crosshairThickness, v -> s.crosshairThickness = (int) Math.round(v)),
                    new Slider("Gap", 0, 10, 1, () -> (double) s.crosshairGap, v -> s.crosshairGap = (int) Math.round(v)),
                    new Slider("Opacity", 0.2, 1.0, 0.1, () -> (double) s.crosshairOpacity, v -> s.crosshairOpacity = v.floatValue()),
                    new Toggle("Outline", () -> s.crosshairOutline, v -> s.crosshairOutline = v),
                    new Toggle("Center dot", () -> s.crosshairDot, v -> s.crosshairDot = v),
                    new Toggle("Dynamic gap", () -> s.crosshairDynamic, v -> s.crosshairDynamic = v),
                    new Toggle("Click marker", () -> s.crosshairHitMarker, v -> s.crosshairHitMarker = v));
            }));
        modules.add(new Module("Keystrokes", "WASD and mouse keys", Page.COMBAT,
            () -> s.keysEnabled, v -> { s.keysEnabled = v; toggleElement("keystrokes", v); },
            () -> List.of(
                new Toggle("Show CPS on mouse keys", () -> s.keysShowCps, v -> s.keysShowCps = v),
                new Toggle("Show space bar", () -> s.keysShowSpace, v -> s.keysShowSpace = v),
                new Slider("Size", 0.5, 3.0, 0.1, () -> (double) s.keysScale, v -> s.keysScale = v.floatValue()))));
        modules.add(new Module("CPS Counter", "Clicks per second", Page.COMBAT,
            () -> s.cpsEnabled, v -> { s.cpsEnabled = v; toggleElement("cps", v); },
            () -> List.of(new Slider("Size", 0.5, 3.0, 0.1, () -> (double) s.cpsScale, v -> s.cpsScale = v.floatValue()))));
        modules.add(new Module("Armor Status", "Durability tracker", Page.COMBAT,
            () -> s.armorEnabled, v -> { s.armorEnabled = v; toggleElement("armor", v); },
            () -> List.of(
                new Toggle("Horizontal layout", () -> s.armorHorizontal, v -> s.armorHorizontal = v),
                new Toggle("Show percentage", () -> s.armorShowPercent, v -> s.armorShowPercent = v),
                new Slider("Warn below (%)", 5, 50, 5, () -> (double) s.armorWarnPercent, v -> s.armorWarnPercent = (int) Math.round(v)),
                new Slider("Size", 0.5, 3.0, 0.1, () -> (double) s.armorScale, v -> s.armorScale = v.floatValue()))));
        modules.add(new Module("FPS Counter", "FPS and 1% low", Page.HUD,
            () -> s.fpsEnabled, v -> { s.fpsEnabled = v; toggleElement("fps", v); },
            () -> List.of(
                new Toggle("Show average FPS", () -> s.fpsShowAverage, v -> s.fpsShowAverage = v),
                new Toggle("Show 1% low", () -> s.fpsShowOnePercentLow, v -> s.fpsShowOnePercentLow = v),
                new Toggle("Color by FPS", () -> s.fpsColorByValue, v -> s.fpsColorByValue = v),
                new Slider("Size", 0.5, 3.0, 0.1, () -> (double) s.fpsScale, v -> s.fpsScale = v.floatValue()))));
        modules.add(new Module("Frame Time", "Time per frame", Page.HUD,
            () -> s.frameTimeEnabled, v -> { s.frameTimeEnabled = v; toggleElement("frametime", v); },
            () -> List.of(new Slider("Size", 0.5, 3.0, 0.1, () -> (double) s.frameTimeScale, v -> s.frameTimeScale = v.floatValue()))));
        modules.add(new Module("Clock", "Time, top-right", Page.HUD,
            () -> s.clockEnabled, v -> { s.clockEnabled = v; toggleElement("clock", v); },
            () -> List.of(
                new Toggle("24-hour time", () -> s.clock24h, v -> s.clock24h = v),
                new Slider("Size", 0.5, 3.0, 0.1, () -> (double) s.clockScale, v -> s.clockScale = v.floatValue()))));
        modules.add(new Module("Coordinates", "Your X, Y, Z", Page.HUD,
            () -> s.coordsEnabled, v -> { s.coordsEnabled = v; toggleElement("coords", v); },
            () -> List.of(new Slider("Size", 0.5, 3.0, 0.1, () -> (double) s.coordsScale, v -> s.coordsScale = v.floatValue()))));
        modules.add(new Module("Ping", "Server latency", Page.HUD,
            () -> s.pingEnabled, v -> { s.pingEnabled = v; toggleElement("ping", v); },
            () -> List.of(new Slider("Size", 0.5, 3.0, 0.1, () -> (double) s.pingScale, v -> s.pingScale = v.floatValue()))));
        modules.add(new Module("Spotify HUD", "Now-playing card", Page.APPS,
            () -> s.spotifyEnabled, v -> { s.spotifyEnabled = v; toggleElement("spotify", v); },
            () -> {
                List<Widget> w = new ArrayList<>();
                w.add(new Label("spotify-status", () -> "Status: " + FrostCore.music().message(), TEXT));
                w.add(new Segmented("Source", new String[]{"Automatic", "Web API"}, () -> s.spotifySource, v -> { s.spotifySource = v; rebuild(); }));
                w.add(new Segmented("Layout", new String[]{"Expanded", "Minimal"}, () -> s.spotifyExpanded ? 0 : 1, v -> s.spotifyExpanded = v == 0));
                w.add(new Slider("Size", 0.5, 3.0, 0.1, () -> (double) s.spotifyScale, v -> s.spotifyScale = v.floatValue()));
                if (s.spotifySource == 0) {
                    w.add(new Label("spotify-auto-1", () -> "Automatic: reads the Spotify app on this PC. No login needed.", MUTED));
                    w.add(new Label("spotify-auto-2", () -> "Just open Spotify and play a song.", MUTED));
                } else {
                    w.add(idField(new TextField("spotify-id", "Client ID", () -> s.spotifyClientId, v -> s.spotifyClientId = v.trim(), 64)));
                    w.add(new Button("Connect Spotify", () -> FrostCore.spotify.startAuth(FrostCore.urlOpener)));
                    w.add(new Button("Disconnect", () -> FrostCore.spotify.disconnect()));
                    w.add(new Label("spotify-1", () -> "1. developer.spotify.com/dashboard: create an app.", MUTED));
                    w.add(new Label("spotify-2", () -> "2. Redirect URI: " + dev.frost.spotify.SpotifyService.REDIRECT, MUTED));
                    w.add(new Label("spotify-3", () -> "3. Add your account under User management.", MUTED));
                    w.add(new Label("spotify-4", () -> "4. Paste the Client ID above, then press Connect.", MUTED));
                }
                return w;
            }));
        modules.add(new Module("Lyrics", "Synced lyrics", Page.APPS,
            () -> s.lyricsEnabled, v -> { s.lyricsEnabled = v; toggleElement("lyrics", v); },
            () -> List.of(
                new Label("lyrics-status", () -> "Status: " + (FrostCore.lyrics == null ? "-" : FrostCore.lyrics.current().status()), TEXT),
                new Segmented("Style", new String[]{"Stack", "Orbit"}, () -> s.lyricsStyle, v -> s.lyricsStyle = v),
                new Segmented("Lines", new String[]{"1 line", "3 lines"}, () -> s.lyricsLines <= 1 ? 0 : 1, v -> s.lyricsLines = v == 0 ? 1 : 3),
                new Slider("Size", 0.5, 3.0, 0.1, () -> (double) s.lyricsScale, v -> s.lyricsScale = v.floatValue()),
                new Slider("Orbit speed (deg/s)", 0, 90, 5, () -> (double) s.lyricsOrbitSpeed, v -> s.lyricsOrbitSpeed = (int) Math.round(v)),
                new Slider("Sync offset (ms)", -2000, 2000, 100, () -> (double) s.lyricsOffsetMs, v -> s.lyricsOffsetMs = (int) Math.round(v)),
                new Label("lyrics-1", () -> "Uses the song from the Spotify HUD. Lyrics come from LRCLIB.", MUTED))));
        modules.add(new Module("Discord Presence", "Rich Presence", Page.APPS,
            () -> s.discordEnabled, v -> s.discordEnabled = v,
            () -> List.of(
                new Label("discord-status", () -> "Status: " + FrostCore.discord.status(), TEXT),
                idField(new TextField("discord-id", "Application ID", () -> s.discordClientId, v -> s.discordClientId = v.trim(), 32)),
                new TextField("discord-details", "Top line", () -> s.discordDetails, v -> s.discordDetails = v, 60),
                new TextField("discord-state", "Bottom line", () -> s.discordState, v -> s.discordState = v, 60),
                new TextField("discord-image", "Image key or URL", () -> s.discordImage, v -> s.discordImage = v, 120),
                new Toggle("Show server address", () -> s.discordShowServer, v -> s.discordShowServer = v),
                new Toggle("Show current song", () -> s.discordShowSong, v -> s.discordShowSong = v),
                new Label("discord-1", () -> "Variables: {status} {mode} {song}. Hidden unless enabled above.", MUTED),
                new Label("discord-2", () -> "Create an app at discord.com/developers and paste its ID.", MUTED))));
        modules.add(new Module("Payment Popups", "Name, amount, game", Page.PAYMENTS,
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

    private static TextField idField(TextField f) { f.noSpaces = true; return f; }

    private static void preset(Settings s, int style, int size, int thick, int gap, boolean outline, boolean dot, int color) {
        s.crosshairStyle = style; s.crosshairSize = size; s.crosshairThickness = thick; s.crosshairGap = gap;
        s.crosshairOutline = outline; s.crosshairDot = dot; s.crosshairColor = color; s.crosshairOpacity = 0.9f;
    }

    private void setEditing(boolean on) { editing = on; FrostCore.editing = on; }

    private Module module(String name) {
        for (Module m : modules) if (m.name.equals(name)) return m;
        return null;
    }

    int hudElementCount() {
        int n = 0;
        for (HudElement e : FrostCore.hud) if (e.enabled && !e.id.equals("toasts") && !e.id.equals("crosshair")) n++;
        return n;
    }

    private Card cardFor(Module m) {
        return new Card(m.name, m.desc, m.get, m.set, () -> m == detail, () -> {
            detail = m; page = m.page; query = ""; searchFocus = false;
            rebuild();
        });
    }

    private void rebuild() {
        sections = new ArrayList<>();
        homeCards = null; homeWidgets.clear(); dragging = null; field = null;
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
                homeCards = new HomeCards(this);
                for (String n : HOME_ACTIVE) { Module m = module(n); Toggle t = new Toggle(m.name, m.get, m.set); t.h = 15; homeWidgets.add(t); }
                homeWidgets.add(new Link("View", () -> { page = Page.STATS; detail = null; rebuild(); }));
                homeWidgets.add(new Link("Customize", () -> setEditing(true)));
            }
            case COMBAT, HUD, APPS, PAYMENTS -> {
                if (detail != null && detail.page == page) {
                    final Module d = detail;
                    sections.add(new Section(List.of(new Link("Back", () -> { detail = null; rebuild(); }, true)), 1));
                    sections.add(new Section(d.settings.get(), 2));
                } else {
                    detail = null;
                    if (page == Page.HUD) sections.add(new Section(List.of(new Button("Edit HUD positions", () -> setEditing(true))), 1));
                    List<Widget> cards = new ArrayList<>();
                    for (Module m : modules) if (m.page == page) cards.add(cardFor(m));
                    sections.add(new Section(cards, 2));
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
                w.add(new StatCards("cards", () -> wins[statWin]));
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
        if (homeCards != null) { all.add(homeCards); all.addAll(homeWidgets); }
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
        ph = Math.min(MAX_H, r.height() - 10);
        px = (r.width() - pw) / 2;
        py = (r.height() - ph) / 2 + Math.round((1f - openProgress()) * 10);
        cx = px + SIDE + 8; cy = py + 40; cw = pw - SIDE - 16;
        if (homeCards != null) {
            homeCards.x = cx; homeCards.y = cy; homeCards.w = cw; homeCards.h = 204;
            int wl = (int) ((cw - 6) * 0.57), wr = cw - 6 - wl, my = cy + 62, by = my + 90, bw = (cw - 12) / 3;
            int i = 0;
            for (Widget w : homeWidgets) {
                if (w instanceof Toggle) { w.x = cx + wl + 12; w.y = my + 18 + i * 15; w.w = wr - 12; w.h = 15; i++; }
                if (w.label.equals("View")) { w.w = r.textWidth("View") + 14; w.h = 14; w.x = cx + 2 * (bw + 6) - (bw + 6) + bw - 10 - w.w; w.y = by + 5; }
                if (w.label.equals("Customize")) { w.w = r.textWidth("Customize") + 14; w.h = 14; w.x = cx + 2 * (bw + 6) + bw - 10 - w.w; w.y = by + 5; }
            }
        }
        int y = cy;
        for (Section s : sections) {
            int cols = s.cols, gap = 6, colW = (cw - gap * (cols - 1)) / cols, i = 0;
            while (i < s.ws.size()) {
                Widget first = s.ws.get(i);
                if (cols == 1 || first.span >= cols) { first.x = cx; first.y = y; first.w = cw; y += first.h + 4; i++; continue; }
                int rowH = 0, c = 0;
                while (c < cols && i < s.ws.size() && s.ws.get(i).span < cols) {
                    Widget w = s.ws.get(i);
                    w.x = cx + c * (colW + gap); w.y = y; w.w = colW;
                    rowH = Math.max(rowH, w.h); c++; i++;
                }
                y += rowH + 4;
            }
            y += 4;
        }
    }

    // ------------------------------------------------------------------ drawing
    private String greeting() {
        int h = LocalTime.now().getHour();
        return h < 12 ? "Good morning" : h < 18 ? "Good afternoon" : "Good evening";
    }

    public void render(Renderer r, int mx, int my) {
        lastR = r; mouseX = mx; mouseY = my;
        long now = System.currentTimeMillis();
        float dt = Math.min(100, now - lastFrame); lastFrame = now;
        layout(r);
        if (editing) { renderEditor(r); return; }

        float p = openProgress();
        r.fill(0, 0, r.width(), r.height(), Draw.lerp(0x00040810, DIM, p));
        snow(r, now);
        r.roundRect(px - 1, py - 1, pw + 2, ph + 2, 11, BORDER);
        r.roundRect(px, py, pw, ph, 10, PANEL);
        r.roundRect(px, py, SIDE, ph, 10, SIDEBAR);
        r.fill(px + SIDE - 10, py, px + SIDE, py + ph, SIDEBAR);
        r.fill(px + SIDE, py + 8, px + SIDE + 1, py + ph - 8, 0x22A9C9F0);

        // ---- sidebar: logo, nav
        r.roundRect(px + 10, py + 10, 24, 24, 7, ACCENT_DIM);
        Icons.draw(r, "snow", px + 22, py + 22, 7f, 0xFFFFFFFF);
        r.textBold("Frost Client", px + 40, py + 10, TEXT, false);
        r.text("Version 0.4", px + 40, py + 22, MUTED, false);
        int ny = py + 44;
        for (Object e : NAV) {
            if (e instanceof String label) { r.text(label, px + 14, ny + 4, MUTED, false); ny += 16; continue; }
            Page pg = (Page) e;
            boolean on = query.isEmpty() && pg == page;
            boolean hv = mx >= px + 6 && mx < px + SIDE - 6 && my >= ny && my < ny + 20;
            if (on) r.roundRect(px + 6, ny, SIDE - 12, 20, 6, PILL);
            else if (hv) r.roundRect(px + 6, ny, SIDE - 12, 20, 6, 0x14FFFFFF);
            Icons.draw(r, pg.icon, px + 18, ny + 10, 4.4f, on ? TEXT : MUTED);
            r.text(pg.title, px + 30, ty(ny, 20), on ? TEXT : MUTED, false);
            if (pg == Page.HUD) {
                int n = hudElementCount();
                r.text(String.valueOf(n), px + SIDE - 14 - r.textWidth(String.valueOf(n)) / 2, ty(ny, 20), MUTED, false);
            }
            ny += 22;
        }
        r.text("Right Shift to close", px + 14, py + ph - 16, MUTED, false);

        // ---- header: greeting/title + search pill
        boolean home = query.isEmpty() && page == Page.HOME;
        String title = !query.isEmpty() ? "Search" : home ? greeting() : page.title;
        String sub = !query.isEmpty() ? "Results for \"" + query + "\"" : detail != null ? detail.name + " settings" : page.sub;
        Draw.bigText(r, title, cx, py + 8, TEXT, 1.25f, true);
        r.text(sub, cx, py + 23, MUTED, false);
        int[] sb = searchBox();
        Draw.card(r, sb[0], sb[1], sb[2], sb[3], 7, WELL, searchFocus ? ACCENT : BORDER);
        Icons.draw(r, "search", sb[0] + 10, sb[1] + 9, 3.6f, MUTED);
        boolean placeholder = query.isEmpty() && !searchFocus;
        String shown = placeholder ? "Search for a module" : query + (searchFocus && (now / 500) % 2 == 0 ? "|" : "");
        r.text(Draw.fit(r, shown, sb[2] - 28), sb[0] + 20, ty(sb[1], sb[3]), placeholder ? MUTED : TEXT, false);

        for (Widget w : allWidgets()) { if (w instanceof TextField tf) tf.focused = tf == field; w.render(r, w.contains(mx, my), dt); }
    }

    private int[] searchBox() { return new int[]{px + pw - 10 - 128, py + 10, 128, 20}; }

    /** Subtle falling snow behind the panel. Cheap: 36 small dots, no state. */
    private static void snow(Renderer r, long t) {
        for (int i = 0; i < 36; i++) {
            float x = (float) ((i * 97L) % Math.max(1, r.width()) + 4 * Math.sin(t / 900.0 + i));
            float y = (float) (((t / 35) + i * 53L) % Math.max(1, r.height()));
            r.dot(x, y, i % 3 == 0 ? 1.2f : 0.8f, 0x66FFFFFF);
        }
    }

    private void renderEditor(Renderer r) {
        int W = r.width(), H = r.height();
        r.fill(0, 0, W, H, 0x90050A14);
        for (int gx = 8; gx < W; gx += 16) for (int gy = 8; gy < H; gy += 16) r.fill(gx, gy, gx + 1, gy + 1, 0x30FFFFFF);
        int guideX = editor.snappedX() ? ACCENT : 0x609FB6D6, guideY = editor.snappedY() ? ACCENT : 0x609FB6D6;
        Draw.dashedV(r, W / 2, 0, H, guideX);
        Draw.dashedH(r, 0, W, H / 2, guideY);
        String hint = "Drag the boxes to move them  -  ESC to finish";
        Draw.card(r, W / 2 - r.textWidth(hint) / 2 - 10, 10, r.textWidth(hint) + 20, 20, 7, CARD, BORDER);
        r.text(hint, W / 2 - r.textWidth(hint) / 2, ty(10, 20), TEXT, false);
        long now = System.currentTimeMillis();
        for (HudElement e : FrostCore.hud) {
            if (!e.enabled || e.width(r) == 0) continue;
            e.render(r, now);                                         // draw the real element bright, above the dim layer
            int x = e.x, y = e.y, w = e.width(r), h = e.height(r);
            boolean active = editor.dragging() == e;
            int c = active ? ACCENT : ACCENT_DIM;
            float t = 1.4f;
            r.line(x - 3 + 4, y - 3, x + w + 3 - 4, y - 3, t, c); r.line(x - 3 + 4, y + h + 3, x + w + 3 - 4, y + h + 3, t, c);
            r.line(x - 3, y - 3 + 4, x - 3, y + h + 3 - 4, t, c); r.line(x + w + 3, y - 3 + 4, x + w + 3, y + h + 3 - 4, t, c);
            r.line(x - 3, y - 3 + 4, x - 3 + 4, y - 3, t, c); r.line(x + w + 3, y - 3 + 4, x + w + 3 - 4, y - 3, t, c);
            r.line(x - 3, y + h + 3 - 4, x - 3 + 4, y + h + 3, t, c); r.line(x + w + 3, y + h + 3 - 4, x + w + 3 - 4, y + h + 3, t, c);
            if (active || e.contains(r, mouseX, mouseY)) r.text(e.name, x, y + h + 6, active ? ACCENT : TEXT, false);
        }
    }

    // ------------------------------------------------------------------ input
    public boolean mousePressed(int mx, int my, int button) {
        if (lastR == null || button != 0) return false;
        layout(lastR);
        if (editing) return editor.press(lastR, mx, my);
        field = null;
        int[] sb = searchBox();
        searchFocus = mx >= sb[0] && mx <= sb[0] + sb[2] && my >= sb[1] && my < sb[1] + sb[3];
        if (searchFocus) return true;
        int ny = py + 44;
        for (Object e : NAV) {
            if (e instanceof String) { ny += 16; continue; }
            if (mx >= px + 6 && mx < px + SIDE - 6 && my >= ny && my < ny + 20) {
                query = ""; page = (Page) e; detail = null; rebuild();
                return true;
            }
            ny += 22;
        }
        List<Widget> all = allWidgets();
        for (int i = all.size() - 1; i >= 0; i--) {
            Widget w = all.get(i);
            if (w.contains(mx, my)) { dragging = w; w.press(mx, my); if (w instanceof TextField tf) field = tf; return true; }
        }
        return false;
    }

    public void mouseDragged(int mx, int my) {
        if (lastR == null) return;
        layout(lastR);
        if (editing) editor.drag(lastR, mx, my);
        else if (dragging != null) dragging.drag(mx);
    }

    public void mouseReleased() {
        if (editing) editor.release();
        dragging = null;
    }

    /** US-layout character for a GLFW key code (0 if it is not a printable key). mods: 1 = Shift. */
    public static char charFor(int code, int mods) {
        boolean shift = (mods & 1) != 0;
        if (code >= 65 && code <= 90) return (char) (shift ? code : code + 32);
        if (code >= 48 && code <= 57) return shift ? ")!@#$%^&*(".charAt(code - 48) : (char) code;
        switch (code) {
            case 32: return ' ';
            case 45: return shift ? '_' : '-';   case 61: return shift ? '+' : '=';
            case 46: return shift ? '>' : '.';   case 44: return shift ? '<' : ',';
            case 47: return shift ? '?' : '/';   case 59: return shift ? ':' : ';';
            case 39: return shift ? '"' : '\'';  case 91: return shift ? '{' : '[';
            case 93: return shift ? '}' : ']';   case 92: return shift ? '|' : '\\';
            default: return 0;
        }
    }

    private static String clean(String pasted, int max) {
        if (pasted == null) return "";
        String t = pasted.replaceAll("[\\p{Cntrl}]", "").trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    public KeyResult key(int code) { return key(code, 0); }

    /** GLFW key code + modifier bits (1 Shift, 2 Ctrl, 8 Super). Typing goes to the focused text field or the search box. */
    public KeyResult key(int code, int mods) {
        if (editing) {
            if (code == 256) setEditing(false);
            return KeyResult.NONE;
        }
        boolean paste = code == 86 && ((mods & 2) != 0 || (mods & 8) != 0);
        if (field != null) {
            if (code == 256 || code == 257 || code == 335) { field = null; return KeyResult.NONE; }
            String v = field.get.get();
            if (code == 259) { if (!v.isEmpty()) field.set.accept(v.substring(0, v.length() - 1)); return KeyResult.NONE; }
            if (paste) { String add = FrostCore.clipboard.get(); if (field.noSpaces && add != null) add = add.replaceAll("\\s+", ""); field.set.accept(clean(v + add, field.maxLen)); return KeyResult.NONE; }
            char c = charFor(code, mods);
            if (c == ' ' && field.noSpaces) c = 0;
            if (c != 0 && v.length() < field.maxLen) field.set.accept(v + c);
            return KeyResult.NONE;
        }
        if (searchFocus) {
            if (code == 256) { if (!query.isEmpty()) { query = ""; rebuild(); } else searchFocus = false; return KeyResult.NONE; }
            if (code == 257) { searchFocus = false; return KeyResult.NONE; }
            if (code == 259) { if (!query.isEmpty()) { query = query.substring(0, query.length() - 1); rebuild(); } return KeyResult.NONE; }
            if (paste) { query = clean(query + FrostCore.clipboard.get(), 24); rebuild(); return KeyResult.NONE; }
            char c = charFor(code, mods);
            if (c != 0 && query.length() < 24) { query += c; rebuild(); }
            return KeyResult.NONE;
        }
        return code == 256 ? KeyResult.CLOSE : KeyResult.NONE;
    }

    public void onClose() { FrostCore.editing = false; FrostCore.saveAll(); }

    // ------------------------------------------------------------------ test helpers
    public boolean isEditing() { return editing; }
    public String pageName() { return page.title; }
    public String query() { return query; }
    public boolean isSearchFocused() { return searchFocus; }
    public String selectedModule() { return detail == null ? "" : detail.name; }
    public int[] searchBounds() { return searchBox(); }
    public int[] panelBounds() { return new int[]{px, py, pw, ph}; }

    /** {x, y, w, h} of a widget by label on the current page; null if absent. */
    public int[] bounds(String label) {
        if (lastR != null) layout(lastR);
        for (Widget w : allWidgets()) if (w.label.equals(label)) return new int[]{w.x, w.y, w.w, w.h};
        return null;
    }

    /** The clickable switch region of a card or toggle, by label. */
    public int[] toggleBounds(String label) {
        if (lastR != null) layout(lastR);
        for (Widget w : allWidgets()) if (w.label.equals(label)) return w.toggleRegion();
        return null;
    }

    public int[] tabBounds(String name) {
        int ny = py + 44;
        for (Object e : NAV) {
            if (e instanceof String) { ny += 16; continue; }
            if (((Page) e).title.equals(name)) return new int[]{px + 6, ny, SIDE - 12, 20};
            ny += 22;
        }
        return null;
    }

    public int contentBottom() {
        int b = 0;
        for (Widget w : allWidgets()) b = Math.max(b, w.y + w.h);
        return b;
    }
}
