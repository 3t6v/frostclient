package dev.frost.hud;

import dev.frost.core.Amounts;
import dev.frost.core.PaymentEvent;
import dev.frost.core.Settings;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Payment toasts: slide down from the top middle of the screen, icon + player name. */
public final class ToastHud extends HudElement {
    private record Toast(PaymentEvent e, long start) {}
    private static final int H = 20, ICON = 16, PAD = 6, GAP = 4;
    private final Settings s;
    private final List<Toast> active = new ArrayList<>();

    public ToastHud(Settings s) { super("toasts", 0, 0); this.s = s; }

    public synchronized void push(PaymentEvent e, long nowMillis) { active.add(new Toast(e, nowMillis)); }
    public synchronized int activeCount() { return active.size(); }

    @Override public int width(Renderer r) { return 0; }    // positioned automatically, not draggable
    @Override public int height(Renderer r) { return 0; }

    static float ease(float t) { float u = 1f - t; return 1f - u * u * u; }

    @Override public synchronized void render(Renderer r, long now) {
        int row = 0;
        for (Iterator<Toast> it = active.iterator(); it.hasNext(); ) {
            Toast t = it.next();
            long age = now - t.start();
            if (age >= s.toastDurationMillis) { it.remove(); continue; }
            float in = Math.min(1f, age / (float) Math.max(1, s.toastSlideMillis));
            float out = Math.min(1f, (s.toastDurationMillis - age) / (float) Math.max(1, s.toastSlideMillis));
            float p = ease(Math.min(in, out));

            String label = t.e().player();
            if (s.toastShowAmount) label += "  " + Amounts.format(t.e().amount());
            int inner = s.toastShowBackground ? PAD : 0;
            int boxW = inner * 2 + ICON + PAD + r.textWidth(label);
            int x = (r.width() - boxW) / 2;
            int restY = s.toastOffsetY + row * (H + GAP);
            int y = Math.round(restY - (1f - p) * (restY + H));   // starts fully above the screen

            if (s.toastShowBackground) r.fill(x, y, x + boxW, y + H, s.toastBackground);
            r.item(t.e().itemId(), x + inner, y + (H - ICON) / 2);
            r.text(label, x + inner + ICON + PAD, y + (H - 8) / 2, s.toastText, true);
            row++;
        }
    }
}
