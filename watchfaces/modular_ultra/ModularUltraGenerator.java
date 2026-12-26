import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

public class ModularUltraGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2; // 205

    // Palette matching "超级模块·精准"
    static final Color PURE_BLACK = Color.BLACK;
    static final Color PURE_WHITE = new Color(0xFF, 0xFF, 0xFF);
    static final Color SOFT_WHITE = new Color(0xD0, 0xD2, 0xD6);
    static final Color DIM_TICK = new Color(0x68, 0x6B, 0x72);
    static final Color DARK_TRACK = new Color(0x2C, 0x2E, 0x33);
    static final Color DISC_FILL = new Color(0x1C, 0x1E, 0x22);
    static final Color DISC_RING_TOP = new Color(0x34, 0x37, 0x3E);
    static final Color DISC_RING_BOT = new Color(0x12, 0x13, 0x16);

    static final Color ORANGE_RED = new Color(0xF2, 0x58, 0x26);
    static final Color BLUE_SW = new Color(0x55, 0xA3, 0xFF);
    static final Color RED_HR = new Color(0xF2, 0x49, 0x49);
    static final Color GREEN_NEON = new Color(0x5C, 0xE6, 0x69);
    static final Color MIN_GREEN = new Color(0x8F, 0xE3, 0x65);
    static final Color MAX_RED = new Color(0xF2, 0x5A, 0x55);
    static final Color YELLOW_SUN = new Color(0xFF, 0xD4, 0x3B);
    static final Color MOON_BLUE = new Color(0xD8, 0xE6, 0xFF);

    static Font fontNumBold;
    static Font fontNumSemi;
    static Font fontCnBold;
    static Font fontCnReg;

    static File resDir;
    static File previewDir;
    static File projDir;
    static int nextResId = 1;
    static final Map<String, String> resMap = new LinkedHashMap<>();

    static String allocRes() {
        return String.format(Locale.ROOT, "A100_%03d.png", nextResId++);
    }

    static String saveRes(String key, BufferedImage img) throws IOException {
        String name = allocRes();
        ImageIO.write(img, "PNG", new File(resDir, name));
        if (key != null) resMap.put(key, name);
        return name;
    }

    static Graphics2D g2(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        return g;
    }

    static BufferedImage blank(int w, int h, boolean alpha) {
        return new BufferedImage(w, h, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
    }

    static Font loadFontOrFallback(File dir, String[] candidates, int fallbackStyle) {
        for (String name : candidates) {
            File f = new File(dir, name);
            if (f.exists() && f.canRead()) {
                try {
                    return Font.createFont(Font.TRUETYPE_FONT, f);
                } catch (Exception ignored) {
                }
            }
        }
        return new Font(Font.SANS_SERIF, fallbackStyle, 20);
    }

    static void loadFonts(File fontDir) {
        fontNumBold = loadFontOrFallback(fontDir, new String[]{"segoeuib.ttf", "arialbd.ttf"}, Font.BOLD);
        fontNumSemi = loadFontOrFallback(fontDir, new String[]{"seguisb.ttf", "segoeui.ttf", "arial.ttf"}, Font.PLAIN);
        fontCnBold = loadFontOrFallback(fontDir, new String[]{"msyhbd.ttc", "msyhbd.ttf", "simhei.ttf"}, Font.BOLD);
        fontCnReg = loadFontOrFallback(fontDir, new String[]{"msyh.ttc", "msyh.ttf", "simhei.ttf"}, Font.PLAIN);
    }

    static void drawCenteredText(Graphics2D g, String text, Font font, Color color, float cx, float cy) {
        g.setFont(font);
        g.setColor(color);
        FontMetrics fm = g.getFontMetrics();
        float x = cx - fm.stringWidth(text) / 2f;
        float y = cy + (fm.getAscent() - fm.getDescent()) / 2f;
        g.drawString(text, x, y);
    }

    static BufferedImage renderTextSprite(String text, Font font, Color color, int w, int h) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        drawCenteredText(g, text, font, color, w / 2f, h / 2f);
        g.dispose();
        return img;
    }

    // Ultra-tall condensed vector digits (46x120, uniform 7.2px stroke)
    static BufferedImage renderTallDigit(int digit, Color color) {
        int w = 46, h = 120;
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        g.setColor(color);
        float sw = 7.2f;
        g.setStroke(new BasicStroke(sw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

        float l = 7.5f, r = 38.5f, t = 8.0f, m = 60.0f, b = 112.0f;
        float cr = 13.0f; // vertical pill radius

        switch (digit) {
            case 0:
                g.draw(new RoundRectangle2D.Float(l, t, r - l, b - t, cr * 2, cr * 2));
                break;
            case 1:
                g.draw(new Line2D.Float(25f, t, 25f, b));
                g.draw(new Line2D.Float(13f, t + 14f, 25f, t));
                break;
            case 2: {
                GeneralPath p = new GeneralPath();
                p.moveTo(l, t + cr);
                p.quadTo(l, t, l + cr, t);
                p.lineTo(r - cr, t);
                p.quadTo(r, t, r, t + cr);
                p.lineTo(r, m - 14f);
                p.curveTo(r, m + 4f, l, m + 16f, l, b - 18f);
                p.lineTo(l, b);
                p.lineTo(r, b);
                g.draw(p);
                break;
            }
            case 3: {
                GeneralPath p = new GeneralPath();
                p.moveTo(l, t + cr);
                p.quadTo(l, t, l + cr, t);
                p.lineTo(r - cr, t);
                p.quadTo(r, t, r, t + cr);
                p.lineTo(r, m - cr);
                p.quadTo(r, m, r - cr, m);
                p.lineTo(16f, m);
                p.moveTo(r - cr, m);
                p.quadTo(r, m, r, m + cr);
                p.lineTo(r, b - cr);
                p.quadTo(r, b, r - cr, b);
                p.lineTo(l + cr, b);
                p.quadTo(l, b, l, b - cr);
                g.draw(p);
                break;
            }
            case 4: {
                GeneralPath p = new GeneralPath();
                p.moveTo(31f, b);
                p.lineTo(31f, t);
                p.lineTo(l, 80f);
                p.lineTo(r + 1.5f, 80f);
                g.draw(p);
                break;
            }
            case 5: {
                GeneralPath p = new GeneralPath();
                p.moveTo(r, t);
                p.lineTo(l + 1f, t);
                p.lineTo(l + 1f, m - 2f);
                p.lineTo(r - cr, m - 2f);
                p.quadTo(r, m - 2f, r, m + cr - 2f);
                p.lineTo(r, b - cr);
                p.quadTo(r, b, r - cr, b);
                p.lineTo(l + cr, b);
                p.quadTo(l, b, l, b - cr);
                g.draw(p);
                break;
            }
            case 6: {
                GeneralPath p = new GeneralPath();
                p.moveTo(r - 1f, t + cr);
                p.quadTo(r - 1f, t, r - cr, t);
                p.lineTo(l + cr, t);
                p.quadTo(l, t, l, t + cr);
                p.lineTo(l, b - cr);
                p.quadTo(l, b, l + cr, b);
                p.lineTo(r - cr, b);
                p.quadTo(r, b, r, b - cr);
                p.lineTo(r, m + cr - 2f);
                p.quadTo(r, m - 2f, r - cr, m - 2f);
                p.lineTo(l + 1f, m - 2f);
                g.draw(p);
                break;
            }
            case 7: {
                GeneralPath p = new GeneralPath();
                p.moveTo(l, t);
                p.lineTo(r, t);
                p.lineTo(19f, b);
                g.draw(p);
                break;
            }
            case 8:
                g.draw(new RoundRectangle2D.Float(l + 1f, t, r - l - 2f, m - t, 12f * 2, 12f * 2));
                g.draw(new RoundRectangle2D.Float(l, m, r - l, b - m, cr * 2, cr * 2));
                break;
            case 9: {
                GeneralPath p = new GeneralPath();
                p.moveTo(l + 1f, b - cr);
                p.quadTo(l + 1f, b, l + cr, b);
                p.lineTo(r - cr, b);
                p.quadTo(r, b, r, b - cr);
                p.lineTo(r, t + cr);
                p.quadTo(r, t, r - cr, t);
                p.lineTo(l + cr, t);
                p.quadTo(l, t, l, t + cr);
                p.lineTo(l, m - cr + 2f);
                p.quadTo(l, m + 2f, l + cr, m + 2f);
                p.lineTo(r - 1f, m + 2f);
                g.draw(p);
                break;
            }
        }
        g.dispose();
        return img;
    }

    static BufferedImage renderTallColon(Color color) {
        int w = 16, h = 120;
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        g.setColor(color);
        g.fill(new Ellipse2D.Double(4.0, 38.0, 8.0, 8.0));
        g.fill(new Ellipse2D.Double(4.0, 74.0, 8.0, 8.0));
        g.dispose();
        return img;
    }

    static void drawFrostedDisc(Graphics2D g, float cx, float cy, float r) {
        g.setPaint(new GradientPaint(cx, cy - r, DISC_RING_TOP, cx, cy + r, DISC_RING_BOT));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        float innerR = r - 3.5f;
        g.setColor(DISC_FILL);
        g.fill(new Ellipse2D.Double(cx - innerR, cy - innerR, innerR * 2, innerR * 2));
        // Subtle radial highlight inside
        g.setPaint(new RadialGradientPaint(
            new Point2D.Float(cx, cy - innerR * 0.25f), innerR,
            new float[]{0f, 1f},
            new Color[]{new Color(255, 255, 255, 16), new Color(255, 255, 255, 0)}
        ));
        g.fill(new Ellipse2D.Double(cx - innerR, cy - innerR, innerR * 2, innerR * 2));
    }

    static void drawBlueStopwatch(Graphics2D g, float cx, float cy) {
        g.setColor(BLUE_SW);
        // Crown stem & cap
        g.fill(new RoundRectangle2D.Float(cx - 5f, cy - 23f, 10f, 4.5f, 3f, 3f));
        g.fill(new Rectangle2D.Float(cx - 2.2f, cy - 19f, 4.4f, 4f));
        // Side pusher
        AffineTransform old = g.getTransform();
        g.translate(cx + 13.5f, cy - 13.5f);
        g.rotate(Math.toRadians(45));
        g.fill(new RoundRectangle2D.Float(-3f, -2.5f, 6f, 5f, 2f, 2f));
        g.setTransform(old);
        // Body circle
        g.fill(new Ellipse2D.Double(cx - 17f, cy - 15f, 34f, 34f));
        // Dark hand
        g.setColor(new Color(0x10, 0x18, 0x26));
        g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx, cy + 2f, cx + 6.5f, cy - 6.5f));
        g.fill(new Ellipse2D.Double(cx - 2.5f, cy - 0.5f, 5f, 5f));
    }

    static void drawRunningPerson(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx + 2.5f * s, cy - 15.5f * s, 7.2f * s, 7.2f * s));
        g.setStroke(new BasicStroke(4.2f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        // Torso
        g.draw(new Line2D.Double(cx + 3.0f * s, cy - 6.5f * s, cx - 2.5f * s, cy + 3.0f * s));
        // Front arm
        g.draw(new Line2D.Double(cx + 2.2f * s, cy - 5.0f * s, cx + 8.5f * s, cy - 1.0f * s));
        g.draw(new Line2D.Double(cx + 8.5f * s, cy - 1.0f * s, cx + 11.5f * s, cy - 4.5f * s));
        // Back arm
        g.draw(new Line2D.Double(cx + 2.0f * s, cy - 5.0f * s, cx - 6.5f * s, cy - 6.0f * s));
        g.draw(new Line2D.Double(cx - 6.5f * s, cy - 6.0f * s, cx - 10.5f * s, cy - 1.5f * s));
        // Front leg
        g.draw(new Line2D.Double(cx - 2.5f * s, cy + 3.0f * s, cx + 4.5f * s, cy + 7.5f * s));
        g.draw(new Line2D.Double(cx + 4.5f * s, cy + 7.5f * s, cx + 2.5f * s, cy + 16.0f * s));
        // Back leg
        g.draw(new Line2D.Double(cx - 2.5f * s, cy + 3.0f * s, cx - 7.5f * s, cy + 10.0f * s));
        g.draw(new Line2D.Double(cx - 7.5f * s, cy + 10.0f * s, cx - 13.5f * s, cy + 11.5f * s));
    }

    static void drawBarometerIcon(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(cx - 7.5f, cy - 7.5f, 15f, 15f));
        // Gauge needle pointing upper-right
        g.draw(new Line2D.Double(cx, cy, cx + 4.5f, cy - 4.0f));
        g.fill(new Ellipse2D.Double(cx - 1.7f, cy - 1.7f, 3.4f, 3.4f));
        // Bottom tick mark
        g.draw(new Line2D.Double(cx - 4.0f, cy + 4.2f, cx + 4.0f, cy + 4.2f));
    }

    static void drawMountainIcon(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        GeneralPath p = new GeneralPath();
        // Left higher peak
        p.moveTo(cx - 10.0f, cy + 6.5f);
        p.lineTo(cx - 3.0f, cy - 6.5f);
        p.lineTo(cx + 2.5f, cy + 2.5f);
        p.lineTo(cx + 5.2f, cy - 2.0f);
        p.lineTo(cx + 10.0f, cy + 6.5f);
        p.closePath();
        g.fill(p);
    }

    static void drawHeartFilled(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        GeneralPath h = new GeneralPath();
        h.moveTo(cx, cy + 0.85f * s);
        h.curveTo(cx - 1.08f * s, cy + 0.15f * s, cx - 1.15f * s, cy - 0.72f * s, cx - 0.52f * s, cy - 0.85f * s);
        h.curveTo(cx - 0.15f * s, cy - 0.90f * s, cx - 0.04f * s, cy - 0.62f * s, cx, cy - 0.44f * s);
        h.curveTo(cx + 0.04f * s, cy - 0.62f * s, cx + 0.15f * s, cy - 0.90f * s, cx + 0.52f * s, cy - 0.85f * s);
        h.curveTo(cx + 1.15f * s, cy - 0.72f * s, cx + 1.08f * s, cy + 0.15f * s, cx, cy + 0.85f * s);
        h.closePath();
        g.fill(h);
    }

    static void drawBatteryIcon(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.fill(new RoundRectangle2D.Float(cx - 9.5f, cy - 5.2f, 17f, 10.4f, 3f, 3f));
        g.fill(new RoundRectangle2D.Float(cx + 8.5f, cy - 2.6f, 2.8f, 5.2f, 1.5f, 1.5f));
    }

    static Color lerpColor(Color a, Color b, double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        int r = (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t);
        int gr = (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t);
        int bl = (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t);
        return new Color(r, gr, bl);
    }

    static void drawTempGradientHorseshoe(Graphics2D g, double cx, double cy, double r, float lw) {
        Color c0 = new Color(0x9A, 0xE6, 0x55);
        Color c1 = new Color(0xF5, 0xC2, 0x31);
        Color c2 = new Color(0xF2, 0x7A, 0x26);
        Color c3 = new Color(0xF2, 0x49, 0x49);
        g.setStroke(new BasicStroke(lw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        // Clock angles: 225 -> 360 -> 135 (270 degrees total, open bottom gap 135..225)
        int steps = 135;
        for (int i = 0; i < steps; i++) {
            double t = i / (double) steps;
            Color c;
            if (t < 0.35) c = lerpColor(c0, c1, t / 0.35);
            else if (t < 0.70) c = lerpColor(c1, c2, (t - 0.35) / 0.35);
            else c = lerpColor(c2, c3, (t - 0.70) / 0.30);
            double clockDeg = 225.0 + i * (270.0 / steps);
            double javaStart = 90.0 - clockDeg;
            g.setColor(c);
            g.draw(new Arc2D.Double(cx - r, cy - r, r * 2, r * 2, javaStart, -2.6, Arc2D.OPEN));
        }
    }

    // Time-based Day/Night icons (64x64 ARGB, driven by 12时辰 value_type=99)
    static void drawSun(Graphics2D g, float cx, float cy, float r, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        g.setStroke(new BasicStroke(Math.max(2.0f, r * 0.28f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 12; i++) {
            double rad = Math.toRadians(i * 30.0);
            float r1 = r * 1.38f, r2 = r * 1.88f;
            g.draw(new Line2D.Double(
                cx + r1 * Math.cos(rad), cy + r1 * Math.sin(rad),
                cx + r2 * Math.cos(rad), cy + r2 * Math.sin(rad)
            ));
        }
    }

    static void drawMoon(Graphics2D g, float cx, float cy, float r, Color color) {
        Area m = new Area(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        m.subtract(new Area(new Ellipse2D.Double(cx - r * 0.15f, cy - r * 1.1f, r * 1.75f, r * 1.75f)));
        g.setColor(color);
        g.fill(m);
    }

    static BufferedImage renderDaySunIcon() {
        BufferedImage img = blank(64, 64, true);
        Graphics2D g = g2(img);
        drawSun(g, 32, 32, 10.5f, YELLOW_SUN);
        g.dispose();
        return img;
    }

    static BufferedImage renderNightMoonIcon() {
        BufferedImage img = blank(64, 64, true);
        Graphics2D g = g2(img);
        drawMoon(g, 31, 33, 13.5f, MOON_BLUE);
        g.setColor(YELLOW_SUN);
        g.fill(new Ellipse2D.Double(43, 19, 3.8, 3.8));
        g.fill(new Ellipse2D.Double(47, 29, 2.8, 2.8));
        g.dispose();
        return img;
    }

    static BufferedImage renderBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // 1. Left & right vertical gauge tracks + tactical tick rails (y = 150..350)
        g.setColor(DARK_TRACK);
        g.fill(new RoundRectangle2D.Float(8, 150, 4, 200, 4, 4));
        g.fill(new RoundRectangle2D.Float(398, 150, 4, 200, 4, 4));
        for (int y = 150; y <= 350; y += 5) {
            boolean major = ((y - 150) % 25 == 0);
            g.setColor(major ? SOFT_WHITE : DIM_TICK);
            g.setStroke(new BasicStroke(major ? 2.0f : 1.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(major ? 15 : 16, y, major ? 26 : 23, y));
            g.draw(new Line2D.Double(major ? 384 : 387, y, major ? 395 : 394, y));
        }

        // 2. Top-left frosted disc + blue stopwatch (80, 92)
        drawFrostedDisc(g, 80, 92, 44);
        drawBlueStopwatch(g, 80, 92);

        // 3. Top-center HR dark track ring (205, 80, r=39, lw=7)
        g.setColor(DARK_TRACK);
        g.setStroke(new BasicStroke(7.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(205 - 39, 80 - 39, 78, 78));

        // 4. Top-right frosted disc + neon green workout runner (330, 92)
        drawFrostedDisc(g, 330, 92, 44);
        drawRunningPerson(g, 330, 92, 1.35f, GREEN_NEON);

        // 5. Under-clock telemetry labels (y = 330): barometer + 百帕 | dot | mountain + 米
        drawBarometerIcon(g, 54, 330, BLUE_SW);
        drawCenteredText(g, "百帕", fontCnReg.deriveFont(Font.PLAIN, 14f), SOFT_WHITE, 170, 330);
        g.setColor(DIM_TICK);
        g.fill(new Ellipse2D.Double(CX - 2.0, 328.0, 4.0, 4.0));
        drawMountainIcon(g, 232, 330, ORANGE_RED);
        drawCenteredText(g, "米", fontCnReg.deriveFont(Font.PLAIN, 14f), SOFT_WHITE, 358, 330);

        // 6. Bottom-left temperature gradient horseshoe arc (80, 410, r=39, lw=7)
        drawTempGradientHorseshoe(g, 80, 410, 39.0, 7.0f);

        // 7. Bottom-center frosted disc for time-based Day/Night icon (205, 422)
        drawFrostedDisc(g, 205, 422, 44);

        // 8. Bottom-right battery dark track ring (330, 410, r=39, lw=7)
        g.setColor(DARK_TRACK);
        g.setStroke(new BasicStroke(7.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(330 - 39, 410 - 39, 78, 78));

        g.dispose();
        return img;
    }

    // Drawn ON TOP of HR ARC_RES to create 5-segment horseshoe + bottom red heart
    static BufferedImage renderHrMask() {
        BufferedImage img = blank(88, 88, true);
        Graphics2D g = g2(img);
        // Cut bottom gap
        g.setColor(PURE_BLACK);
        g.fillRect(24, 66, 40, 22);
        // 4 black radial divider ticks separating upper arc into 5 segments
        g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        for (double clockDeg : new double[]{279, 333, 27, 81}) {
            double rad = Math.toRadians(clockDeg - 90.0);
            g.draw(new Line2D.Double(
                44 + 31 * Math.cos(rad), 44 + 31 * Math.sin(rad),
                44 + 46 * Math.cos(rad), 44 + 46 * Math.sin(rad)
            ));
        }
        drawHeartFilled(g, 44, 77, 9.2f, RED_HR);
        g.dispose();
        return img;
    }

    // Drawn ON TOP of Battery ARC_RES to create open bottom gap + green battery icon
    static BufferedImage renderBatMask() {
        BufferedImage img = blank(88, 88, true);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(24, 66, 40, 22);
        drawBatteryIcon(g, 43.5f, 78f, GREEN_NEON);
        g.dispose();
        return img;
    }

    static BufferedImage renderPreview(BufferedImage bg, BufferedImage hrMask, BufferedImage batMask) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Date: 周五 03/06
        drawCenteredText(g, "周五 03/06", fontCnReg.deriveFont(Font.PLAIN, 20f), PURE_WHITE, CX, 163);

        // Giant condensed clock: 10:08:36
        g.drawImage(renderTallDigit(1, PURE_WHITE), 45, 184, null);
        g.drawImage(renderTallDigit(0, PURE_WHITE), 93, 184, null);
        g.drawImage(renderTallColon(PURE_WHITE), 141, 184, null);
        g.drawImage(renderTallDigit(0, PURE_WHITE), 159, 184, null);
        g.drawImage(renderTallDigit(8, PURE_WHITE), 207, 184, null);
        g.drawImage(renderTallColon(ORANGE_RED), 255, 184, null);
        g.drawImage(renderTallDigit(3, ORANGE_RED), 273, 184, null);
        g.drawImage(renderTallDigit(6, ORANGE_RED), 321, 184, null);

        // Top-center HR sample arc + mask + 89
        g.setColor(RED_HR);
        g.setStroke(new BasicStroke(7.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(205 - 39, 80 - 39, 78, 78, 90, -180, Arc2D.OPEN));
        g.drawImage(hrMask, 161, 36, null);
        drawCenteredText(g, "89", fontNumBold.deriveFont(Font.PLAIN, 24f), PURE_WHITE, 205, 80);

        // Simulated live vertical side gauges (bottom-to-top)
        g.setColor(PURE_WHITE);
        g.fill(new RoundRectangle2D.Float(8, 230, 4, 120, 4, 4));
        g.fill(new RoundRectangle2D.Float(398, 200, 4, 150, 4, 4));

        // Under-clock sample telemetry: Barometer & Altitude
        drawCenteredText(g, "1013", fontNumSemi.deriveFont(Font.PLAIN, 18f), PURE_WHITE, 126, 330);
        drawCenteredText(g, "8000", fontNumSemi.deriveFont(Font.PLAIN, 18f), PURE_WHITE, 316, 330);

        // Bottom-left Temp sample: 20 / 15 30
        drawCenteredText(g, "20", fontNumBold.deriveFont(Font.PLAIN, 24f), PURE_WHITE, 80, 409);
        drawCenteredText(g, "15", fontNumBold.deriveFont(Font.PLAIN, 14f), MIN_GREEN, 63, 445);
        drawCenteredText(g, "30", fontNumBold.deriveFont(Font.PLAIN, 14f), MAX_RED, 97, 445);

        // Bottom-center Day/Night sample: daytime sun
        g.drawImage(renderDaySunIcon(), 173, 390, null);

        // Bottom-right Battery sample arc + mask + 80
        g.setColor(GREEN_NEON);
        g.setStroke(new BasicStroke(7.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(330 - 39, 410 - 39, 78, 78, 90, -240, Arc2D.OPEN));
        g.drawImage(batMask, 286, 366, null);
        drawCenteredText(g, "80", fontNumBold.deriveFont(Font.PLAIN, 24f), PURE_WHITE, 330, 409);

        g.dispose();
        return p;
    }

    static void saveJpeg(BufferedImage src, int tw, int th, File out, float quality) throws IOException {
        BufferedImage scaled = new BufferedImage(tw, th, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = g2(scaled);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(src, 0, 0, tw, th, null);
        g.dispose();
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
        ImageWriter writer = writers.next();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            writer.write(null, new IIOImage(scaled, null, null), param);
        } finally {
            writer.dispose();
        }
    }

    static void savePngScaled(BufferedImage src, int tw, int th, File out) throws IOException {
        BufferedImage scaled = new BufferedImage(tw, th, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = g2(scaled);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(src, 0, 0, tw, th, null);
        g.dispose();
        ImageIO.write(scaled, "PNG", out);
    }

    static void writeText(File file, String content) throws IOException {
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            w.write(content);
        }
    }

    static String resList(String prefix, int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) sb.append(",");
            sb.append(resMap.get(prefix + i));
        }
        return sb.toString();
    }

    public static void main(String[] args) throws Exception {
        projDir = new File(args[0]);
        File fontDir = new File(args[1]);
        File verifyPreviewOut = args.length > 2 ? new File(args[2]) : null;
        resDir = new File(projDir, "watchface/res");
        previewDir = new File(projDir, "preview");
        resDir.mkdirs();
        previewDir.mkdirs();
        loadFonts(fontDir);

        // 1. Background + arc overlay masks
        BufferedImage bg = renderBackground();
        String bgName = saveRes("bg", bg);
        BufferedImage hrMask = renderHrMask();
        String hrMaskName = saveRes("hr_mask", hrMask);
        BufferedImage batMask = renderBatMask();
        String batMaskName = saveRes("bat_mask", batMask);

        // 2. Giant condensed clock digits (white HH:MM, orange-red SS)
        for (int i = 0; i < 10; i++) {
            saveRes("tw_" + i, renderTallDigit(i, PURE_WHITE));
        }
        String colonW = saveRes("colon_w", renderTallColon(PURE_WHITE));
        for (int i = 0; i < 10; i++) {
            saveRes("to_" + i, renderTallDigit(i, ORANGE_RED));
        }
        String colonO = saveRes("colon_o", renderTallColon(ORANGE_RED));

        // 3. Date line: Weekday (Mon..Sun for DATA_WEEK=52), Month (01..12), slash, Day digits
        Font dateFont = fontCnReg.deriveFont(Font.PLAIN, 20f);
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        for (int i = 0; i < 7; i++) {
            saveRes("week_" + i, renderTextSprite(weeks[i], dateFont, PURE_WHITE, 54, 26));
        }
        Font dateNumFont = fontNumSemi.deriveFont(Font.PLAIN, 20f);
        for (int i = 0; i < 12; i++) {
            saveRes("month_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), dateNumFont, PURE_WHITE, 32, 26));
        }
        String dateSlash = saveRes("date_slash", renderTextSprite("/", dateNumFont, SOFT_WHITE, 12, 26));
        for (int i = 0; i < 10; i++) {
            saveRes("dd_" + i, renderTextSprite(String.valueOf(i), dateNumFont, PURE_WHITE, 16, 26));
        }

        // 4. Shared big ring digits (HR / Temp / Battery, white bold 15x28)
        Font ringFont = fontNumBold.deriveFont(Font.PLAIN, 24f);
        for (int i = 0; i < 10; i++) {
            saveRes("ring_" + i, renderTextSprite(String.valueOf(i), ringFont, PURE_WHITE, 15, 28));
        }
        String ringMinus = saveRes("ring_minus", renderTextSprite("-", ringFont, PURE_WHITE, 10, 28));
        String ringDef = saveRes("ring_def", renderTextSprite("-", ringFont, PURE_WHITE, 14, 28));

        // 5. Min / Max small temperature digits (9x18)
        Font mmFont = fontNumBold.deriveFont(Font.PLAIN, 14f);
        for (int i = 0; i < 10; i++) {
            saveRes("min_" + i, renderTextSprite(String.valueOf(i), mmFont, MIN_GREEN, 9, 18));
        }
        String minMinus = saveRes("min_minus", renderTextSprite("-", mmFont, MIN_GREEN, 7, 18));
        for (int i = 0; i < 10; i++) {
            saveRes("max_" + i, renderTextSprite(String.valueOf(i), mmFont, MAX_RED, 9, 18));
        }
        String maxMinus = saveRes("max_minus", renderTextSprite("-", mmFont, MAX_RED, 7, 18));

        // 6. Under-clock telemetry digits (Barometer & Altitude, white semi 12x26)
        Font telFont = fontNumSemi.deriveFont(Font.PLAIN, 18f);
        for (int i = 0; i < 10; i++) {
            saveRes("tel_" + i, renderTextSprite(String.valueOf(i), telFont, PURE_WHITE, 12, 26));
        }
        String telMinus = saveRes("tel_minus", renderTextSprite("-", telFont, PURE_WHITE, 8, 26));
        String telDef = saveRes("tel_def", renderTextSprite("-", telFont, PURE_WHITE, 12, 26));

        // 7. Time-based Day/Night icons (12时辰 value_type=99, 2 sprites reused across 12 frames)
        String daySun = saveRes("day_sun", renderDaySunIcon());
        String nightMoon = saveRes("night_moon", renderNightMoonIcon());
        // 0=子(23-01), 1=丑(01-03), 2=寅(03-05), 3=卯(05-07) -> moon
        // 4=辰(07-09), 5=巳(09-11), 6=午(11-13), 7=未(13-15), 8=申(15-17), 9=酉(17-19) -> sun
        // 10=戌(19-21), 11=亥(21-23) -> moon
        String dayNightFrames = String.join(",",
            nightMoon, nightMoon, nightMoon, nightMoon,
            daySun, daySun, daySun, daySun, daySun, daySun,
            nightMoon, nightMoon
        );

        // 8. Transparent hitbox for clickable WIDGET containers
        String hitSq = saveRes("hit_sq", blank(80, 80, true));
        String hitBar = saveRes("hit_bar", blank(140, 30, true));

        // 9. Preview images
        BufferedImage prevFull = renderPreview(bg, hrMask, batMask);
        savePngScaled(prevFull, 226, 276, new File(previewDir, "res.png"));
        saveJpeg(prevFull, 820, 1004, new File(previewDir, "cover.jpg"), 0.88f);
        saveJpeg(prevFull, 328, 402, new File(previewDir, "icon.jpg"), 0.88f);
        if (verifyPreviewOut != null) {
            verifyPreviewOut.getParentFile().mkdirs();
            ImageIO.write(prevFull, "PNG", verifyPreviewOut);
        }

        // 10. description.xml
        String descXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Modular Ultra</title>\n" +
            "  <title-cn>超级模块精准</title-cn>\n" +
            "  <author>Meraki</author>\n" +
            "  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <version>1.1.0</version>\n" +
            "  <briefInfo>复刻超级模块精准风格，适配荣耀手表 Fit 6 方屏，支持实时气压/海拔及侧边刻度与昼夜图标显示。</briefInfo>\n" +
            "  <font>Default</font>\n" +
            "  <font-cn>默认</font-cn>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "description.xml"), descXml);

        // 11. watchface/watch_face_info.xml
        String infoXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Modular Ultra</title>\n" +
            "  <title-cn>超级模块精准</title-cn>\n" +
            "  <version>1.1.0</version>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"超级模块精准\"},\"en\":{\"title\":\"Modular Ultra\"}}</extra>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "watchface/watch_face_info.xml"), infoXml);

        // 12. watchface/watch_face_config.xml
        String cfgXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<watchface>\n" +
            "  <element label=\"BACKGROUND\" index=\"0\">\n" +
            "    <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + bgName + "\" res_name=\"" + bgName + "\" ambient_mode=\"0\" res_position=\"0,0\" res_position_relative=\"0,0\" />\n" +
            "  </element>\n" +
            "  <element label=\"DATE\" index=\"1\">\n" +
            // Date row: 周五 03/06
            "    <layer index=\"0\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("week_", 7) + "\" res_name=\"" + resList("week_", 7) + "\" ambient_mode=\"0\" res_position=\"133,150\" res_position_relative=\"133,150\" value_type=\"52\" unused_data_type=\"0\" />\n" +
            "    <layer index=\"1\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("month_", 12) + "\" res_name=\"" + resList("month_", 12) + "\" ambient_mode=\"0\" res_position=\"193,150\" res_position_relative=\"193,150\" value_type=\"51\" unused_data_type=\"0\" />\n" +
            "    <layer index=\"2\" draw_type=\"SINGLE_RES\" res_active=\"" + dateSlash + "\" res_name=\"" + dateSlash + "\" ambient_mode=\"0\" res_position=\"225,150\" res_position_relative=\"225,150\" />\n" +
            "    <layer index=\"3\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("dd_", 10) + "\" res_name=\"" + resList("dd_", 10) + "\" ambient_mode=\"0\" res_position=\"237,150\" res_position_relative=\"237,150\" value_type=\"70\" unused_data_type=\"0\" />\n" +
            "    <layer index=\"4\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("dd_", 10) + "\" res_name=\"" + resList("dd_", 10) + "\" ambient_mode=\"0\" res_position=\"253,150\" res_position_relative=\"253,150\" value_type=\"71\" unused_data_type=\"0\" />\n" +
            // Top-center Heart Rate ring (157) + segment/heart mask + digits (2)
            "    <layer index=\"5\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"161,36,88,88\" rect_relative=\"161,36,88,88\" center_point=\"44,44\" center_point_relative=\"44,44\" radius=\"39\" line_width=\"7\" start_angle=\"0\" end_angle=\"360\" value_type=\"157\" unused_data_type=\"0\" arc_color=\"#FFF24949\" />\n" +
            "    <layer index=\"6\" draw_type=\"SINGLE_RES\" res_active=\"" + hrMaskName + "\" res_name=\"" + hrMaskName + "\" ambient_mode=\"0\" res_position=\"161,36\" res_position_relative=\"161,36\" />\n" +
            "    <layer index=\"7\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("ring_", 10) + "\" res_name=\"" + resList("ring_", 10) + "\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"205,66\" res_position_relative=\"205,66\" value_type=\"2\" unused_data_type=\"0\" res_default=\"" + ringDef + "\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            // Under-clock live Barometer (7) & Altitude (8)
            "    <layer index=\"8\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("tel_", 10) + "\" res_name=\"" + resList("tel_", 10) + "\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"150,317\" res_position_relative=\"150,317\" value_type=\"7\" unused_data_type=\"0\" res_default=\"" + telDef + "\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    <layer index=\"9\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("tel_", 10) + "\" res_name=\"" + resList("tel_", 10) + "\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"344,317\" res_position_relative=\"344,317\" value_type=\"8\" unused_data_type=\"0\" res_sign=\"" + telMinus + "\" res_default=\"" + telDef + "\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            // Bottom-left Temperature (4) + Min (21) + Max (20)
            "    <layer index=\"10\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("ring_", 10) + "\" res_name=\"" + resList("ring_", 10) + "\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"80,395\" res_position_relative=\"80,395\" value_type=\"4\" unused_data_type=\"0\" res_sign=\"" + ringMinus + "\" res_default=\"" + ringDef + "\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    <layer index=\"11\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("min_", 10) + "\" res_name=\"" + resList("min_", 10) + "\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"74,436\" res_position_relative=\"74,436\" value_type=\"21\" unused_data_type=\"0\" res_sign=\"" + minMinus + "\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    <layer index=\"12\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("max_", 10) + "\" res_name=\"" + resList("max_", 10) + "\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"86,436\" res_position_relative=\"86,436\" value_type=\"20\" unused_data_type=\"0\" res_sign=\"" + maxMinus + "\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            // Bottom-center time-based Day/Night icon (99, 12时辰, 2 sprites reused)
            "    <layer index=\"13\" draw_type=\"SELECTED_RES\" res_active=\"" + dayNightFrames + "\" res_name=\"" + dayNightFrames + "\" ambient_mode=\"0\" res_position=\"173,390\" res_position_relative=\"173,390\" value_type=\"99\" unused_data_type=\"0\" />\n" +
            // Bottom-right Battery ring (163) + gap/battery mask + digits (9)
            "    <layer index=\"14\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"286,366,88,88\" rect_relative=\"286,366,88,88\" center_point=\"44,44\" center_point_relative=\"44,44\" radius=\"39\" line_width=\"7\" start_angle=\"0\" end_angle=\"360\" value_type=\"163\" unused_data_type=\"0\" arc_color=\"#FF5CE669\" />\n" +
            "    <layer index=\"15\" draw_type=\"SINGLE_RES\" res_active=\"" + batMaskName + "\" res_name=\"" + batMaskName + "\" ambient_mode=\"0\" res_position=\"286,366\" res_position_relative=\"286,366\" />\n" +
            "    <layer index=\"16\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("ring_", 10) + "\" res_name=\"" + resList("ring_", 10) + "\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"330,395\" res_position_relative=\"330,395\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            // Side vertical live gauge bars: Left Barometer ratio (169), Right Altitude ratio (170)
            "    <layer index=\"17\" draw_type=\"LINE_RES\" ambient_mode=\"0\" res_name=\"\" res_primary=\"\" rect=\"8,150,4,200\" rect_relative=\"8,150,4,200\" line_color=\"#FFFFFFFF\" line_direction=\"3\" cap_type=\"round\" has_cap_type=\"1\" value_type=\"169\" unused_data_type=\"0\" />\n" +
            "    <layer index=\"18\" draw_type=\"LINE_RES\" ambient_mode=\"0\" res_name=\"\" res_primary=\"\" rect=\"398,150,4,200\" rect_relative=\"398,150,4,200\" line_color=\"#FFFFFFFF\" line_direction=\"3\" cap_type=\"round\" has_cap_type=\"1\" value_type=\"170\" unused_data_type=\"0\" />\n" +
            "  </element>\n" +
            // Giant condensed HH:MM:SS in TIME
            "  <element label=\"TIME\" index=\"2\">\n" +
            "    <layer index=\"0\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("tw_", 10) + "\" res_name=\"" + resList("tw_", 10) + "\" ambient_mode=\"0\" res_position=\"45,184\" res_position_relative=\"45,184\" value_type=\"59\" unused_data_type=\"0\" />\n" +
            "    <layer index=\"1\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("tw_", 10) + "\" res_name=\"" + resList("tw_", 10) + "\" ambient_mode=\"0\" res_position=\"93,184\" res_position_relative=\"93,184\" value_type=\"60\" unused_data_type=\"0\" />\n" +
            "    <layer index=\"2\" draw_type=\"SINGLE_RES\" res_active=\"" + colonW + "\" res_name=\"" + colonW + "\" ambient_mode=\"0\" res_position=\"141,184\" res_position_relative=\"141,184\" />\n" +
            "    <layer index=\"3\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("tw_", 10) + "\" res_name=\"" + resList("tw_", 10) + "\" ambient_mode=\"0\" res_position=\"159,184\" res_position_relative=\"159,184\" value_type=\"61\" unused_data_type=\"0\" />\n" +
            "    <layer index=\"4\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("tw_", 10) + "\" res_name=\"" + resList("tw_", 10) + "\" ambient_mode=\"0\" res_position=\"207,184\" res_position_relative=\"207,184\" value_type=\"62\" unused_data_type=\"0\" />\n" +
            "    <layer index=\"5\" draw_type=\"SINGLE_RES\" res_active=\"" + colonO + "\" res_name=\"" + colonO + "\" ambient_mode=\"0\" res_position=\"255,184\" res_position_relative=\"255,184\" />\n" +
            "    <layer index=\"6\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("to_", 10) + "\" res_name=\"" + resList("to_", 10) + "\" ambient_mode=\"0\" res_position=\"273,184\" res_position_relative=\"273,184\" value_type=\"63\" unused_data_type=\"0\" />\n" +
            "    <layer index=\"7\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("to_", 10) + "\" res_name=\"" + resList("to_", 10) + "\" ambient_mode=\"0\" res_position=\"321,184\" res_position_relative=\"321,184\" value_type=\"64\" unused_data_type=\"0\" />\n" +
            "  </element>\n" +
            // 6 fixed click-to-jump app shortcuts in WIDGET
            "  <element label=\"WIDGET\" index=\"3\">\n" +
            "    <container index=\"0\" ambient_mode=\"0\" is_support_option=\"false\" rect=\"34,46,92,92\" data_type=\"29\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + hitSq + "\" res_name=\"" + hitSq + "\" ambient_mode=\"0\" res_position=\"40,52\" res_position_relative=\"6,6\" />\n" +
            "    </container>\n" +
            "    <container index=\"1\" ambient_mode=\"0\" is_support_option=\"false\" rect=\"159,34,92,92\" data_type=\"11\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + hitSq + "\" res_name=\"" + hitSq + "\" ambient_mode=\"0\" res_position=\"165,40\" res_position_relative=\"6,6\" />\n" +
            "    </container>\n" +
            "    <container index=\"2\" ambient_mode=\"0\" is_support_option=\"false\" rect=\"284,46,92,92\" data_type=\"26\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + hitSq + "\" res_name=\"" + hitSq + "\" ambient_mode=\"0\" res_position=\"290,52\" res_position_relative=\"6,6\" />\n" +
            "    </container>\n" +
            "    <container index=\"3\" ambient_mode=\"0\" is_support_option=\"false\" rect=\"36,312,162,36\" data_type=\"23\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + hitBar + "\" res_name=\"" + hitBar + "\" ambient_mode=\"0\" res_position=\"47,315\" res_position_relative=\"11,3\" />\n" +
            "    </container>\n" +
            "    <container index=\"4\" ambient_mode=\"0\" is_support_option=\"false\" rect=\"212,312,162,36\" data_type=\"22\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + hitBar + "\" res_name=\"" + hitBar + "\" ambient_mode=\"0\" res_position=\"223,315\" res_position_relative=\"11,3\" />\n" +
            "    </container>\n" +
            "    <container index=\"5\" ambient_mode=\"0\" is_support_option=\"false\" rect=\"34,364,92,92\" data_type=\"21\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + hitSq + "\" res_name=\"" + hitSq + "\" ambient_mode=\"0\" res_position=\"40,370\" res_position_relative=\"6,6\" />\n" +
            "    </container>\n" +
            "  </element>\n" +
            "</watchface>\n";
        writeText(new File(projDir, "watchface/watch_face_config.xml"), cfgXml);

        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
