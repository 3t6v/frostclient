package dev.frost.core;

import dev.frost.hud.Renderer;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;

/** Draws the UI with Java2D (anti-aliased, Poppins) to approximate what the Minecraft adapter will draw. */
public final class PreviewRenderer implements Renderer {
    final BufferedImage img; final Graphics2D g; final int W, H, S;
    private Font medium, bold;
    private final ArrayDeque<AffineTransform> stack = new ArrayDeque<>();

    public PreviewRenderer(int w, int h, int scale) {
        W = w; H = h; S = scale;
        img = new BufferedImage(w * scale, h * scale, BufferedImage.TYPE_INT_ARGB);
        g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        try {
            medium = Font.createFont(Font.TRUETYPE_FONT, new File("/usr/share/fonts/truetype/google-fonts/Poppins-Medium.ttf")).deriveFont(9f);
            bold = Font.createFont(Font.TRUETYPE_FONT, new File("/usr/share/fonts/truetype/google-fonts/Poppins-Bold.ttf")).deriveFont(9f);
        } catch (Exception e) { throw new RuntimeException(e); }
        backdrop();
        g.scale(scale, scale);
    }

    /** A moody "game" backdrop so translucency is visible. */
    private void backdrop() {
        g.setPaint(new GradientPaint(0, 0, new Color(0x6B5A55), 0, H * S, new Color(0x2B1E1A)));
        g.fillRect(0, 0, W * S, H * S);
        g.setPaint(new GradientPaint(0, 0, new Color(0x8FA3B8), 0, H * S / 2f, new Color(0x00000000, true)));
        g.fillRect(0, 0, W * S, H * S / 2);
    }

    private static Color c(int argb) { return new Color(argb, true); }

    public int width() { return W; }
    public int height() { return H; }
    public void fill(int x1, int y1, int x2, int y2, int argb) { g.setColor(c(argb)); g.fill(new Rectangle2D.Float(x1, y1, x2 - x1, y2 - y1)); }
    public void roundRect(int x, int y, int w, int h, int radius, int argb) {
        if (w <= 0 || h <= 0) return;
        radius = Math.min(radius, Math.min(w, h) / 2);
        g.setColor(c(argb)); g.fill(new RoundRectangle2D.Float(x, y, w, h, radius * 2f, radius * 2f));
    }
    public void dot(float cx, float cy, float radius, int argb) { g.setColor(c(argb)); g.fill(new Ellipse2D.Float(cx - radius, cy - radius, radius * 2, radius * 2)); }
    public void line(float x1, float y1, float x2, float y2, float t, int argb) {
        g.setColor(c(argb)); g.setStroke(new BasicStroke(t, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(new Line2D.Float(x1, y1, x2, y2));
    }
    public void text(String s, int x, int y, int argb, boolean shadow) { draw(medium, s, x, y, argb, shadow); }
    public void textBold(String s, int x, int y, int argb, boolean shadow) { draw(bold, s, x, y, argb, shadow); }
    private void draw(Font f, String s, int x, int y, int argb, boolean shadow) {
        g.setFont(f);
        if (shadow) { g.setColor(new Color(0, 0, 0, 90)); g.drawString(s, x + 0.6f, y + 7.6f); }
        g.setColor(c(argb)); g.drawString(s, x, y + 7);               // Minecraft puts the baseline ~7px below the top
    }
    public int textWidth(String s) { return (int) Math.ceil(g.getFontMetrics(medium).getStringBounds(s, g).getWidth()); }
    public int textWidthBold(String s) { return (int) Math.ceil(g.getFontMetrics(bold).getStringBounds(s, g).getWidth()); }

    public void item(String id, int x, int y) {
        Color base = id.contains("ice") ? new Color(0x8FD3FF) : id.contains("paper") ? new Color(0xEDE6D0) : new Color(0xB9C4D8);
        g.setColor(base); g.fill(new RoundRectangle2D.Float(x + 1, y + 1, 14, 14, 3, 3));
        g.setColor(new Color(255, 255, 255, 120)); g.fill(new RoundRectangle2D.Float(x + 3, y + 3, 5, 3, 2, 2));
    }

    public void pushScale(float s) { stack.push(g.getTransform()); g.scale(s, s); }
    public void popScale() { g.setTransform(stack.pop()); }

    public void save(String path) throws Exception { javax.imageio.ImageIO.write(img, "png", new File(path)); }
}
