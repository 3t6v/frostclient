package dev.frost.hud;

import dev.frost.core.Amounts;
import dev.frost.core.PaymentEvent;
import dev.frost.core.Settings;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Payment toasts: slide down from the top middle. Icon, sender name, and amount + game name. */
public final class ToastHud extends HudElement {
    private record Toast(PaymentEvent e, long start) {}
    static final int H = 30, ICON = 16, PAD = 8, GAP = 6;
    private final Settings s;
    private final List<Toast> active = new ArrayList<>();

    public ToastHud(Settings s) { super("toasts", 0, 0); this.s = s; }

    public synchronized void push(PaymentEvent e, long nowMillis) { active.add(new Toast(e, nowMillis)); }
    public synchronized int activeCount() { return active.size(); }

    @Override public int width(Renderer r) { return 0; }    // positioned automatically, not draggable
    @Override public int height(Renderer r) { return 0; }

    static float ease(float t) { float u = 1f - t; return 1f - u * u * u; }

    @Override public synchronized void render(Renderer r, long now) {
        if (active.isEmpty()) return;
        float sc = Math.max(0.25f, s.toastScale);
        r.pushScale(sc);
        try { renderScaled(r, now, sc); } finally { r.popScale(); }
    }

    private void renderScaled(Renderer r, long now, float sc) {
        int vw = Math.round(r.width() / sc);
        int offY = Math.round(s.toastOffsetY / sc);
        int row = 0;
        for (Iterator<Toast> it = active.iterator(); it.hasNext(); ) {
            Toast t = it.next();
            long age = now - t.start();
            if (age >= s.toastDurationMillis) { it.remove(); continue; }
            float in = Math.min(1f, age / (float) Math.max(1, s.toastSlideMillis));
            float out = Math.min(1f, (s.toastDurationMillis - age) / (float) Math.max(1, s.toastSlideMillis));
            float p = ease(Math.min(in, out));

            String name = t.e().player();
            String detail = Amounts.format(t.e().amount()) + " - " + t.e().category();
            int textW = s.toastShowDetails ? Math.max(r.textWidth(name), r.textWidth(detail)) : r.textWidth(name);
            int inner = s.toastShowBackground ? PAD : 0;
            int boxW = inner * 2 + ICON + PAD + textW;
            int x = (vw - boxW) / 2;
            int restY = offY + row * (H + GAP);
            int y = Math.round(restY - (1f - p) * (restY + H));   // starts fully above the screen

            if (s.toastShowBackground) r.fill(x, y, x + boxW, y + H, s.toastBackground);
            r.item(t.e().itemId(), x + inner, y + (H - ICON) / 2);
            int tx = x + inner + ICON + PAD;
            if (s.toastShowDetails) {
                r.text(name, tx, y + 6, s.toastText, true);
                r.text(detail, tx, y + 17, s.toastAccent, true);
            } else {
                r.text(name, tx, y + (H - 8) / 2, s.toastText, true);
            }
            row++;
        }
    }
}
