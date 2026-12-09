package dev.frost.hud;

/** Text helper: shorten with ".." so it fits a pixel width. */
public final class Fit {
    private Fit() {}
    public static String fit(Renderer r, String s, int maxW, boolean bold) {
        if ((bold ? r.textWidthBold(s) : r.textWidth(s)) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && (bold ? r.textWidthBold(t + "..") : r.textWidth(t + "..")) > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }
}
