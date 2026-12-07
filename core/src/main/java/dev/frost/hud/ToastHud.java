package dev.frost.hud;

import dev.frost.core.Amounts;
import dev.frost.core.PaymentEvent;
import dev.frost.core.Settings;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Slide-in payment toasts, stacked from the top-right corner. */
public final class ToastHud extends HudElement {
    private record Toast(PaymentEvent e, long start) {}
    private static final int W = 170, H = 34, GAP = 4;
    private final Settings s;
    private final List<Toast> active = new ArrayList<>();

    public ToastHud(Settings s) { super("toasts", 0, 0); this.s = s; }

    public synchronized void push(PaymentEvent e, long nowMillis) { active.add(new Toast(e, nowMillis)); }
    public synchronized int activeCount() { return active.size(); }

    @Override public int width(Renderer r) { return 0; }    // positioned by offsets, not draggable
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
            int w = Math.round(W * s.toastScale), h = Math.round(H * s.toastScale);
            int x = Math.round(r.width() - s.toastOffsetX - w * p);
            int y = s.toastOffsetY + row * (h + GAP);
            r.fill(x, y, x + w, y + h, s.toastBackground);
            r.fill(x, y, x + 2, y + h, s.toastAccent);
            r.item(t.e().itemId(), x + 8, y + (h - 16) / 2);
            r.text(t.e().player(), x + 30, y + 6, s.toastText, true);
            r.text(Amounts.format(t.e().amount()) + " - " + t.e().category(), x + 30, y + 18, s.toastAccent, true);
            row++;
        }
    }
}
