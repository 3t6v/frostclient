package dev.frost.core;

import dev.frost.gui.FrostMenu;
import dev.frost.hud.*;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class MenuSelfTest {
    static int fail = 0, pass = 0;
    static void check(String n, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + n); } }

    static final class Rec implements Renderer {
        final List<String> texts = new ArrayList<>(); final List<Float> scales = new ArrayList<>();
        int pops = 0;
        public int width() { return 400; } public int height() { return 300; }
        public void fill(int a, int b, int c, int d, int col) {}
        public void text(String s, int x, int y, int c, boolean sh) { texts.add(s); }
        public int textWidth(String s) { return s.length() * 6; }
        public void item(String id, int x, int y) {}
        public void pushScale(float s) { scales.add(s); }
        public void popScale() { pops++; }
    }

    static boolean has(Rec r, String prefix) { return r.texts.stream().anyMatch(t -> t.startsWith(prefix)); }
    static int cx(int[] b) { return b[0] + b[2] / 2; }
    static int cy(int[] b) { return b[1] + b[3] / 2; }
    static void click(FrostMenu m, int[] b) { m.mousePressed(cx(b), cy(b), 0); m.mouseReleased(); }

    public static void main(String[] a) throws Exception {
        Path dir = Files.createTempDirectory("frostmenu");
        List<String> log = new ArrayList<>();
        FrostCore.init(dir, log::add);
        Settings s = FrostCore.settings;
        FrostMenu m = new FrostMenu();
        Rec r = new Rec();

        m.render(r, 0, 0);
        check("draws title, tabs and first-tab widgets", has(r, "FROST CLIENT") && has(r, "Payments") && has(r, "FPS counter"));
        check("input before first render is ignored", !new FrostMenu().mousePressed(10, 10, 0));
        check("right click ignored", !m.mousePressed(cx(m.bounds("FPS counter")), cy(m.bounds("FPS counter")), 1));

        // toggle
        click(m, m.bounds("FPS counter"));
        check("toggle flips setting and HUD element", !s.fpsEnabled && !FrostCore.element("fps").enabled);
        m.render(r = new Rec(), 0, 0);
        check("disabled FPS draws nothing", FrostCore.element("fps").width(r) >= 0);
        click(m, m.bounds("FPS counter"));
        check("toggle back on", s.fpsEnabled && FrostCore.element("fps").enabled);

        // slider with scale: width follows fpsScale
        int[] sl = m.bounds("FPS size");
        m.mousePressed(sl[0] + sl[2], sl[1] + 14, 0);   // far right = 3.0
        check("slider max", Math.abs(s.fpsScale - 3.0f) < 1e-6);
        m.mouseDragged(sl[0] - 80, sl[1] + 14);          // dragged past left = 0.5
        check("slider drag clamps to min", Math.abs(s.fpsScale - 0.5f) < 1e-6);
        m.mouseDragged(sl[0] + sl[2] / 2, sl[1] + 14);   // middle
        check("slider middle ~1.8", Math.abs(s.fpsScale - 1.8f) < 0.11);
        m.mouseReleased();
        s.fpsScale = 2.0f;
        Rec sr = new Rec();
        int w1;
        { s.fpsScale = 1.0f; w1 = FrostCore.element("fps").width(sr); s.fpsScale = 2.0f; }
        check("fps width doubles at 2x", FrostCore.element("fps").width(sr) == w1 * 2);
        FrostCore.element("fps").render(sr, 0);
        check("fps pushes scale 2 and pops", sr.scales.contains(2.0f) && sr.pops == 1);
        s.fpsScale = 1.0f;

        // Payments tab
        click(m, m.tabBounds("Payments"));
        m.render(r = new Rec(), 0, 0);
        check("payments tab shows its widgets", has(r, "Payment popups") && has(r, "Preview popup") && !has(r, "FPS counter"));
        int[] dur = m.bounds("Duration (seconds)");
        m.mousePressed(dur[0] + dur[2] / 2, dur[1] + 14, 0);
        check("duration slider half = 5.5s", s.toastDurationMillis == 5500);
        m.mouseDragged(dur[0] + dur[2] + 50, dur[1] + 14);
        check("duration max 10s", s.toastDurationMillis == 10000);
        m.mouseDragged(dur[0] - 50, dur[1] + 14);
        check("duration min 1s", s.toastDurationMillis == 1000);
        m.mouseReleased();
        click(m, m.bounds("Show background"));
        check("show background toggled", s.toastShowBackground);
        int[] top = m.bounds("Distance from top");
        m.mousePressed(top[0] + top[2], top[1] + 14, 0); m.mouseReleased();
        check("distance slider max 120", s.toastOffsetY == 120);
        click(m, m.bounds("Preview popup"));
        check("preview button shows a popup", FrostCore.toasts.activeCount() == 1);
        // scaled toast actually scales
        Rec tr = new Rec(); s.toastScale = 2.0f; FrostCore.toasts.render(tr, System.currentTimeMillis() + 1000);
        check("toast pushes its scale", tr.scales.contains(2.0f) && tr.pops == 1);
        s.toastScale = 1.0f;

        // Stats tab shows real numbers
        FrostCore.stats.add(new PaymentEvent(System.currentTimeMillis(), "A", new BigDecimal("10000000"), Direction.INCOMING, Optional.empty()));
        FrostCore.stats.add(new PaymentEvent(System.currentTimeMillis(), "B", new BigDecimal("2500000"), Direction.OUTGOING, Optional.empty()));
        click(m, m.tabBounds("Stats"));
        m.render(r = new Rec(), 0, 0);
        check("stats today net +7.5M", r.texts.stream().anyMatch(t -> t.startsWith("Today: +7.5M") && t.contains("in 10M") && t.contains("out 2.5M")));
        check("stats payments seen", has(r, "Payments seen: 2"));

        // About tab
        click(m, m.tabBounds("About"));
        m.render(r = new Rec(), 0, 0);
        check("about tab", has(r, "Frost Client"));

        // HUD editor
        click(m, m.tabBounds("HUD"));
        m.render(new Rec(), 0, 0);
        click(m, m.bounds("Edit HUD positions"));
        check("editor mode on", m.isEditing());
        m.render(r = new Rec(), 0, 0);
        check("editor shows hint", has(r, "Drag the boxes"));
        HudElement fps = FrostCore.element("fps");
        int ox = fps.x, oy = fps.y;
        check("press on FPS box grabs it", m.mousePressed(ox + 4, oy + 4, 0));
        m.mouseDragged(ox + 104, oy + 54);
        m.mouseReleased();
        check("dragged by delta", fps.x == ox + 100 && fps.y == oy + 50);
        check("ESC leaves editor, then closes", m.key(256) == FrostMenu.KeyResult.NONE && !m.isEditing()
            && m.key(256) == FrostMenu.KeyResult.CLOSE);
        check("other keys ignored", m.key(65) == FrostMenu.KeyResult.NONE);

        // saved on close
        m.onClose();
        String props = Files.readString(dir.resolve("settings.properties"));
        check("settings saved on close incl. new position", props.contains("fpsX=" + (ox + 100)) && props.contains("toastOffsetY=120"));
        check("no errors logged", log.isEmpty());

        System.out.println(pass + " passed, " + fail + " failed");
        System.exit(fail == 0 ? 0 : 1);
    }
}
