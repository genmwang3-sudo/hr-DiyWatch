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

public class AppleModularUltraGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2;

    // Apple Modular Ultra cockpit palette
    static final Color PURE_BLACK = Color.BLACK;
    static final Color PURE_WHITE = new Color(0xFF, 0xFF, 0xFF);
    static final Color TITAN_GRAY = new Color(0x9A, 0xA2, 0xB1);
    static final Color CARD_BG = new Color(0x12, 0x15, 0x1B);
    static final Color CARD_BORDER = new Color(0x2B, 0x31, 0x3D);
    static final Color TRACK_DARK = new Color(0x26, 0x2A, 0x33);

    static final Color ULTRA_ORANGE = new Color(0xFF, 0x5A, 0x1F);
    static final Color ICE_BLUE = new Color(0x38, 0xBD, 0xF8);
    static final Color GREEN_OK = new Color(0x30, 0xD1, 0x58);
    static final Color CORAL_RED = new Color(0xFF, 0x2D, 0x55);
    static final Color ELECTRIC_BLUE = new Color(0x0A, 0x84, 0xFF);
    static final Color PURPLE_STRESS = new Color(0xA8, 0x55, 0xF7);
    static final Color SUN_YELLOW = new Color(0xFF, 0xD4, 0x3B);
    static final Color MOON_BLUE = new Color(0xC8, 0xDC, 0xFF);
    static final Color NIGHT_RED = new Color(0xC8, 0x29, 0x1E);
    static final Color NIGHT_RED_DIM = new Color(0x9A, 0x24, 0x1B);

    static Font fontNumBold;
    static Font fontNumSemi;
    static Font fontNumLight;
    static Font fontDisplayRound;
    static Font fontCnBold;
    static Font fontCnReg;
    static Font fontCnLight;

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

    static Font loadFontOrFallback(File[] dirs, String[] candidates, int fallbackStyle) {
        for (String name : candidates) {
            for (File dir : dirs) {
                if (dir == null) continue;
                File f = new File(dir, name);
                if (f.exists() && f.canRead()) {
                    try {
                        return Font.createFont(Font.TRUETYPE_FONT, f);
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return new Font(Font.SANS_SERIF, fallbackStyle, 20);
    }

    static void loadFonts(File fontDir, File extraFontDir) {
        File[] dirs = new File[]{extraFontDir, fontDir};
        fontNumBold = loadFontOrFallback(dirs, new String[]{"HONORSansCN-Medium.ttf", "calibrib.ttf", "arialbd.ttf"}, Font.BOLD);
        fontNumSemi = loadFontOrFallback(dirs, new String[]{"HONORSansCN-Regular.ttf", "calibri.ttf", "arial.ttf"}, Font.PLAIN);
        fontNumLight = loadFontOrFallback(dirs, new String[]{"HONORSansCN-Light.ttf", "calibril.ttf", "segoeuil.ttf"}, Font.PLAIN);
        fontDisplayRound = loadFontOrFallback(dirs, new String[]{"calibrib.ttf", "HONORSansCN-Medium.ttf", "arialbd.ttf"}, Font.BOLD);
        fontCnBold = loadFontOrFallback(dirs, new String[]{"HONORSansCN-Medium.ttf", "calibrib.ttf", "msyhbd.ttc"}, Font.BOLD);
        fontCnReg = loadFontOrFallback(dirs, new String[]{"HONORSansCN-Regular.ttf", "calibri.ttf", "msyh.ttc"}, Font.PLAIN);
        fontCnLight = loadFontOrFallback(dirs, new String[]{"HONORSansCN-Light.ttf", "calibril.ttf", "msyhl.ttc"}, Font.PLAIN);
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

    // SF Compact Rounded style digits rendered via real GlyphVector outlines + rounded stroke softening.
    // All digits 0..9 share the exact same scale computed from reference glyph "0" for uniform cap height & weight.
    static BufferedImage renderRoundedDisplayDigit(int d, int w, int h, float aspectX, float roundStroke, Color color, boolean hollowOnly) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        Font base = fontDisplayRound.deriveFont(Font.BOLD, 120f);
        java.awt.font.FontRenderContext frc = g.getFontRenderContext();
        Shape refZero = base.createGlyphVector(frc, "0").getOutline();
        Rectangle2D refB = refZero.getBounds2D();

        float pad = roundStroke * 0.65f + 3.0f;
        float scaleY = (float) ((h - 2.0 * pad) / refB.getHeight());
        float scaleX = scaleY * aspectX;

        Shape raw = base.createGlyphVector(frc, String.valueOf(d)).getOutline();
        Rectangle2D rb = raw.getBounds2D();

        // Align all digits to the shared vertical cap/baseline box of "0", centered horizontally
        AffineTransform at = new AffineTransform();
        double scaledW = rb.getWidth() * scaleX;
        double tx = (w - scaledW) / 2.0 - rb.getX() * scaleX;
        double ty = pad - refB.getY() * scaleY;
        at.translate(tx, ty);
        at.scale(scaleX, scaleY);
        Shape s = at.createTransformedShape(raw);

        g.setColor(color);
        if (hollowOnly) {
            g.setStroke(new BasicStroke(roundStroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(s);
        } else {
            g.fill(s);
            if (roundStroke > 0.2f) {
                g.setStroke(new BasicStroke(roundStroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(s);
            }
        }
        g.dispose();
        return img;
    }

    static BufferedImage renderColon(int w, int h, float dotD, Color color) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        g.setColor(color);
        g.fill(new Ellipse2D.Double((w - dotD) / 2.0, h * 0.30 - dotD / 2.0, dotD, dotD));
        g.fill(new Ellipse2D.Double((w - dotD) / 2.0, h * 0.70 - dotD / 2.0, dotD, dotD));
        g.dispose();
        return img;
    }

    // Minimalist 28-state weather icons (36x36)
    static BufferedImage renderWeatherIcon(int idx) {
        BufferedImage img = blank(36, 36, true);
        Graphics2D g = g2(img);
        boolean night = (idx == 1 || idx == 2 || idx == 15 || idx == 20 || idx == 27);
        boolean sunny = (idx == 0 || idx == 3 || idx == 4 || idx == 26);
        boolean cloud = (idx >= 5 && idx <= 8) || idx == 16 || idx == 17 || idx == 18 || idx == 23 || idx == 24 || idx == 25;
        boolean rain = (idx >= 9 && idx <= 14) || idx == 21 || idx == 22;
        boolean snow = (idx == 19 || idx == 20 || idx == 21 || idx == 22);
        boolean thunder = (idx == 11 || idx == 12);

        if (sunny || idx == 5 || idx == 6) {
            float sx = sunny ? 18f : 13f, sy = sunny ? 18f : 13f, sr = sunny ? 7.5f : 5.5f;
            g.setColor(SUN_YELLOW);
            g.fill(new Ellipse2D.Double(sx - sr, sy - sr, sr * 2, sr * 2));
            g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(i * 45);
                g.draw(new Line2D.Double(sx + Math.cos(a) * (sr + 2.8), sy + Math.sin(a) * (sr + 2.8), sx + Math.cos(a) * (sr + 5.8), sy + Math.sin(a) * (sr + 5.8)));
            }
        } else if (night && !rain && !snow) {
            Area m = new Area(new Ellipse2D.Double(10, 9, 17, 17));
            m.subtract(new Area(new Ellipse2D.Double(16, 6, 17, 17)));
            g.setColor(MOON_BLUE);
            g.fill(m);
        }
        if (cloud || rain || snow || thunder) {
            float cy = (rain || snow || thunder) ? 16f : 20f;
            g.setColor(new Color(0xE6, 0xEC, 0xF5));
            g.fill(new Ellipse2D.Double(7, cy - 3, 12, 11));
            g.fill(new Ellipse2D.Double(13, cy - 8, 13, 13));
            g.fill(new Ellipse2D.Double(20, cy - 2, 10, 10));
            g.fill(new RoundRectangle2D.Float(10, cy + 2, 18, 6.5f, 4, 4));
        }
        if (rain) {
            g.setColor(ICE_BLUE);
            g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(12, 26, 10, 31));
            g.draw(new Line2D.Double(19, 26, 17, 31));
            g.draw(new Line2D.Double(26, 26, 24, 31));
        }
        if (snow) {
            g.setColor(PURE_WHITE);
            g.fill(new Ellipse2D.Double(11, 26, 3.5, 3.5));
            g.fill(new Ellipse2D.Double(18, 28, 3.5, 3.5));
            g.fill(new Ellipse2D.Double(24, 26, 3.5, 3.5));
        }
        if (thunder) {
            g.setColor(SUN_YELLOW);
            GeneralPath z = new GeneralPath();
            z.moveTo(19, 23); z.lineTo(15, 29); z.lineTo(19, 29); z.lineTo(16, 35); z.lineTo(23, 27); z.lineTo(19, 27); z.closePath();
            g.fill(z);
        }
        g.dispose();
        return img;
    }

    static BufferedImage renderDaySun() {
        BufferedImage img = blank(34, 34, true);
        Graphics2D g = g2(img);
        g.setColor(SUN_YELLOW);
        g.fill(new Ellipse2D.Double(11, 11, 12, 12));
        g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 8; i++) {
            double rad = Math.toRadians(i * 45);
            g.draw(new Line2D.Double(17 + Math.cos(rad) * 8.5, 17 + Math.sin(rad) * 8.5, 17 + Math.cos(rad) * 12.2, 17 + Math.sin(rad) * 12.2));
        }
        g.dispose();
        return img;
    }

    static BufferedImage renderNightMoon() {
        BufferedImage img = blank(34, 34, true);
        Graphics2D g = g2(img);
        Area m = new Area(new Ellipse2D.Double(8, 8, 18, 18));
        m.subtract(new Area(new Ellipse2D.Double(15, 5, 18, 18)));
        g.setColor(MOON_BLUE);
        g.fill(m);
        g.setColor(SUN_YELLOW);
        g.fill(new Ellipse2D.Double(24, 9, 2.8, 2.8));
        g.dispose();
        return img;
    }

    static void drawHeart(Graphics2D g, float cx, float cy, float s, Color color) {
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

    static void drawMountain(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        GeneralPath p = new GeneralPath();
        p.moveTo(cx - 9f * s, cy + 5.5f * s);
        p.lineTo(cx - 2.5f * s, cy - 6f * s);
        p.lineTo(cx + 2f * s, cy + 2f * s);
        p.lineTo(cx + 4.8f * s, cy - 2f * s);
        p.lineTo(cx + 9f * s, cy + 5.5f * s);
        p.closePath();
        g.fill(p);
    }

    static void drawBarometer(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(cx - 6.5, cy - 6.5, 13, 13));
        g.draw(new Line2D.Double(cx, cy, cx + 3.8, cy - 3.3));
        g.fill(new Ellipse2D.Double(cx - 1.3, cy - 1.3, 2.6, 2.6));
    }

    static void drawBatteryGlyph(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.fill(new RoundRectangle2D.Float(cx - 7.5f, cy - 4.0f, 13.5f, 8.0f, 2.4f, 2.4f));
        g.fill(new RoundRectangle2D.Float(cx + 6.5f, cy - 2.0f, 2.2f, 4.0f, 1.0f, 1.0f));
    }

    static void drawFlame(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        GeneralPath p = new GeneralPath();
        p.moveTo(cx, cy + 7.5f * s);
        p.curveTo(cx - 6.2f * s, cy + 6.2f * s, cx - 6.2f * s, cy - 0.5f * s, cx - 2.2f * s, cy - 4.4f * s);
        p.curveTo(cx - 1.6f * s, cy - 1.6f * s, cx - 0.3f * s, cy - 1.0f * s, cx + 0.5f * s, cy - 7.5f * s);
        p.curveTo(cx + 5.4f * s, cy - 3.0f * s, cx + 6.4f * s, cy + 5.2f * s, cx, cy + 7.5f * s);
        p.closePath();
        g.fill(p);
    }

    static void drawRunner(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx + 1.8 * s, cy - 12.5 * s, 6.2 * s, 6.2 * s));
        g.setStroke(new BasicStroke(3.2f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx + 2.0 * s, cy - 5.2 * s, cx - 2.0 * s, cy + 2.5 * s));
        g.draw(new Line2D.Double(cx + 1.6 * s, cy - 4.0 * s, cx + 7.2 * s, cy - 0.6 * s));
        g.draw(new Line2D.Double(cx + 1.4 * s, cy - 4.0 * s, cx - 5.8 * s, cy - 4.2 * s));
        g.draw(new Line2D.Double(cx - 2.0 * s, cy + 2.5 * s, cx + 4.0 * s, cy + 7.2 * s));
        g.draw(new Line2D.Double(cx + 4.0 * s, cy + 7.2 * s, cx + 2.0 * s, cy + 13.0 * s));
        g.draw(new Line2D.Double(cx - 2.0 * s, cy + 2.5 * s, cx - 6.0 * s, cy + 8.5 * s));
        g.draw(new Line2D.Double(cx - 6.0 * s, cy + 8.5 * s, cx - 10.5 * s, cy + 9.5 * s));
    }

    static void drawWalkIcon(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx + 0.6 * s, cy - 10.5 * s, 4.8 * s, 4.8 * s));
        g.setStroke(new BasicStroke(2.5f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx + 1.0 * s, cy - 4.4 * s, cx - 1.2 * s, cy + 1.8 * s));
        g.draw(new Line2D.Double(cx + 0.6 * s, cy - 3.2 * s, cx + 5.2 * s, cy + 0.4 * s));
        g.draw(new Line2D.Double(cx + 0.4 * s, cy - 3.2 * s, cx - 4.2 * s, cy + 0.2 * s));
        g.draw(new Line2D.Double(cx - 1.2 * s, cy + 1.8 * s, cx + 4.0 * s, cy + 8.5 * s));
        g.draw(new Line2D.Double(cx - 1.2 * s, cy + 1.8 * s, cx - 4.6 * s, cy + 8.8 * s));
    }

    static BufferedImage renderActiveBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // 1. Left & right Ultra bezel gauge tracks (pulled inside Fit 6 rounded bezel safety zone)
        g.setColor(TRACK_DARK);
        g.fill(new RoundRectangle2D.Float(18, 76, 5, 338, 5, 5));
        g.fill(new RoundRectangle2D.Float(387, 76, 5, 338, 5, 5));
        for (int y = 76; y <= 414; y += 13) {
            boolean major = ((y - 76) % 65 == 0);
            g.setColor(major ? new Color(0x70, 0x78, 0x86) : new Color(0x36, 0x3C, 0x48));
            g.setStroke(new BasicStroke(major ? 1.6f : 1.0f));
            g.draw(new Line2D.Double(25, y, major ? 31 : 28, y));
            g.draw(new Line2D.Double(major ? 379 : 382, y, 385, y));
        }
        drawCenteredText(g, "ALT", fontNumBold.deriveFont(Font.BOLD, 9.5f), ULTRA_ORANGE, 28, 428);
        drawCenteredText(g, "hPa", fontNumBold.deriveFont(Font.BOLD, 9.5f), ICE_BLUE, 382, 428);

        // 2. Top-right battery ring dark track (326, 66, r=31, lw=6)
        g.setColor(TRACK_DARK);
        g.setStroke(new BasicStroke(6.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(326 - 31, 66 - 31, 62, 62));
        drawBatteryGlyph(g, 326, 82, GREEN_OK);

        // 3. Top separator subtle line
        g.setColor(new Color(0x1E, 0x22, 0x2B));
        g.fillRect(36, 108, 338, 1);

        // 4. Center full-width telemetry card (34, 248, 342, 96)
        g.setColor(CARD_BG);
        g.fill(new RoundRectangle2D.Float(34, 248, 342, 96, 20, 20));
        g.setColor(CARD_BORDER);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new RoundRectangle2D.Float(34, 248, 342, 96, 20, 20));
        // Subtle vertical divider
        g.setColor(new Color(0x25, 0x2B, 0x36));
        g.draw(new Line2D.Double(196, 262, 196, 330));

        // Left cabin: Heart icon + BPM + range dash
        drawHeart(g, 60, 282, 10.5f, CORAL_RED);
        drawCenteredText(g, "BPM", fontNumSemi.deriveFont(Font.PLAIN, 12f), TITAN_GRAY, 162, 286);
        drawCenteredText(g, "范围", fontCnReg.deriveFont(Font.PLAIN, 11.5f), TITAN_GRAY, 62, 321);
        drawCenteredText(g, "–", fontNumSemi.deriveFont(Font.PLAIN, 13f), TITAN_GRAY, 128, 321);

        // Right cabin: Altitude (m) + Barometer (hPa)
        drawMountain(g, 220, 276, 0.95f, ULTRA_ORANGE);
        drawCenteredText(g, "m", fontNumSemi.deriveFont(Font.PLAIN, 13f), TITAN_GRAY, 353, 276);
        drawBarometer(g, 220, 316, ICE_BLUE);
        drawCenteredText(g, "hPa", fontNumSemi.deriveFont(Font.PLAIN, 12f), TITAN_GRAY, 354, 316);

        // 5. Bottom two fixed ring dark tracks: Cal (92,415), Steps (205,415)
        g.setColor(TRACK_DARK);
        g.setStroke(new BasicStroke(7.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(92 - 38, 415 - 38, 76, 76));
        g.draw(new Ellipse2D.Double(205 - 38, 415 - 38, 76, 76));
        drawFlame(g, 92, 396, 0.92f, CORAL_RED);
        drawWalkIcon(g, 205, 396, 0.92f, ELECTRIC_BLUE);

        g.dispose();
        return img;
    }

    static BufferedImage renderAodBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);
        // Subtle night-mode red frame ticks
        g.setColor(NIGHT_RED_DIM);
        g.fill(new RoundRectangle2D.Float(36, 304, 338, 2, 2, 2));
        g.dispose();
        return img;
    }

    // Native customizable bottom-right slot (92x92) option sprites
    static BufferedImage renderOptBase() {
        BufferedImage img = blank(92, 92, true);
        Graphics2D g = g2(img);
        g.setColor(SUB_BG_ALPHA);
        g.fill(new Ellipse2D.Double(4, 4, 84, 84));
        g.setColor(TRACK_DARK);
        g.setStroke(new BasicStroke(7.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(8, 8, 76, 76));
        g.dispose();
        return img;
    }
    static final Color SUB_BG_ALPHA = new Color(0x10, 0x13, 0x19, 235);

    static BufferedImage renderOpt0ModHigh() {
        BufferedImage img = renderOptBase();
        Graphics2D g = g2(img);
        // Lightning bolt icon
        g.setColor(GREEN_OK);
        GeneralPath p = new GeneralPath();
        p.moveTo(49, 17); p.lineTo(41, 28); p.lineTo(46, 28); p.lineTo(43, 37); p.lineTo(52, 25); p.lineTo(47, 25); p.closePath();
        g.fill(p);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt1Stress() {
        BufferedImage img = renderOptBase();
        Graphics2D g = g2(img);
        g.setColor(PURPLE_STRESS);
        g.setStroke(new BasicStroke(7.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(8, 8, 76, 76, 90, -240, Arc2D.OPEN));
        drawCenteredText(g, "压力", fontCnBold.deriveFont(Font.BOLD, 12f), PURPLE_STRESS, 46, 30);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt2Workout() {
        BufferedImage img = blank(92, 92, true);
        Graphics2D g = g2(img);
        g.setColor(new Color(0x14, 0x26, 0x18));
        g.fill(new Ellipse2D.Double(4, 4, 84, 84));
        g.setColor(GREEN_OK);
        g.setStroke(new BasicStroke(2.0f));
        g.draw(new Ellipse2D.Double(6, 6, 80, 80));
        drawRunner(g, 46, 46, 1.35f, GREEN_OK);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt3Stopwatch() {
        BufferedImage img = blank(92, 92, true);
        Graphics2D g = g2(img);
        g.setColor(new Color(0x28, 0x16, 0x0F));
        g.fill(new Ellipse2D.Double(4, 4, 84, 84));
        g.setColor(ULTRA_ORANGE);
        g.setStroke(new BasicStroke(2.0f));
        g.draw(new Ellipse2D.Double(6, 6, 80, 80));
        // Stopwatch glyph
        g.fill(new RoundRectangle2D.Float(40, 24, 12, 4.5f, 3, 3));
        g.setStroke(new BasicStroke(3.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(30, 32, 32, 32));
        g.draw(new Line2D.Double(46, 48, 54, 40));
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt4Alipay() {
        BufferedImage img = blank(92, 92, true);
        Graphics2D g = g2(img);
        g.setColor(ELECTRIC_BLUE);
        g.fill(new Ellipse2D.Double(4, 4, 84, 84));
        drawCenteredText(g, "支", fontCnBold.deriveFont(Font.BOLD, 40f), PURE_WHITE, 46, 46);
        g.dispose();
        return img;
    }

    static BufferedImage renderBorderCircle() {
        BufferedImage img = blank(92, 92, true);
        Graphics2D g = g2(img);
        g.setColor(ULTRA_ORANGE);
        g.setStroke(new BasicStroke(3.0f));
        g.draw(new Ellipse2D.Double(2, 2, 88, 88));
        g.dispose();
        return img;
    }

    static BufferedImage renderPreviewActive(BufferedImage bg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Side gauge live fills
        g.setColor(ULTRA_ORANGE);
        g.fill(new RoundRectangle2D.Float(18, 210, 5, 204, 5, 5));
        g.setColor(ICE_BLUE);
        g.fill(new RoundRectangle2D.Float(387, 168, 5, 246, 5, 5));

        // Top-left weekday & date + unread dot
        drawCenteredText(g, "周六", fontCnBold.deriveFont(Font.BOLD, 20f), ULTRA_ORANGE, 80, 42);
        drawCenteredText(g, "26", fontNumBold.deriveFont(Font.BOLD, 34f), PURE_WHITE, 80, 78);
        g.setColor(CORAL_RED);
        g.fill(new Ellipse2D.Double(120, 34, 9, 9));

        // Top-center weather + temp
        g.drawImage(renderWeatherIcon(5), 156, 30, null);
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 26f));
        g.setColor(PURE_WHITE);
        FontMetrics fm = g.getFontMetrics();
        g.drawString("22", 242 - fm.stringWidth("22"), 32 + fm.getAscent());
        g.drawString("°", 244, 32 + fm.getAscent());
        g.setFont(fontNumSemi.deriveFont(Font.PLAIN, 14f));
        g.setColor(TITAN_GRAY);
        fm = g.getFontMetrics();
        g.drawString("16", 196 - fm.stringWidth("16"), 72 + fm.getAscent());
        g.drawString("/", 202, 72 + fm.getAscent());
        g.drawString("26", 210, 72 + fm.getAscent());

        // Top-right battery ring
        g.setColor(GREEN_OK);
        g.setStroke(new BasicStroke(6.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(326 - 31, 66 - 31, 62, 62, 90, -295, Arc2D.OPEN));
        drawCenteredText(g, "82", fontNumBold.deriveFont(Font.BOLD, 22f), PURE_WHITE, 326, 60);

        // Hero clock 10:09 + Day/Night + Orange seconds 42
        g.drawImage(renderRoundedDisplayDigit(1, 62, 112, 0.90f, 4.6f, PURE_WHITE, false), 38, 122, null);
        g.drawImage(renderRoundedDisplayDigit(0, 62, 112, 0.90f, 4.6f, PURE_WHITE, false), 106, 122, null);
        g.drawImage(renderColon(20, 112, 12.5f, ULTRA_ORANGE), 170, 122, null);
        g.drawImage(renderRoundedDisplayDigit(0, 62, 112, 0.90f, 4.6f, PURE_WHITE, false), 192, 122, null);
        g.drawImage(renderRoundedDisplayDigit(9, 62, 112, 0.90f, 4.6f, PURE_WHITE, false), 260, 122, null);
        g.drawImage(renderDaySun(), 334, 130, null);
        g.drawImage(renderRoundedDisplayDigit(4, 24, 46, 0.88f, 1.6f, ULTRA_ORANGE, false), 326, 186, null);
        g.drawImage(renderRoundedDisplayDigit(2, 24, 46, 0.88f, 1.6f, ULTRA_ORANGE, false), 352, 186, null);

        // Center card live values
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 34f));
        g.setColor(PURE_WHITE);
        fm = g.getFontMetrics();
        g.drawString("74", 82, 258 + fm.getAscent());
        g.setFont(fontNumSemi.deriveFont(Font.PLAIN, 14f));
        g.setColor(TITAN_GRAY);
        fm = g.getFontMetrics();
        g.drawString("56", 118 - fm.stringWidth("56"), 312 + fm.getAscent());
        g.drawString("118", 138, 312 + fm.getAscent());

        g.setFont(fontNumBold.deriveFont(Font.BOLD, 24f));
        g.setColor(PURE_WHITE);
        fm = g.getFontMetrics();
        g.drawString("428", 336 - fm.stringWidth("428"), 258 + fm.getAscent());
        g.drawString("1013", 336 - fm.stringWidth("1013"), 298 + fm.getAscent());

        // Bottom rings
        g.setStroke(new BasicStroke(7.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(CORAL_RED);
        g.draw(new Arc2D.Double(92 - 38, 415 - 38, 76, 76, 90, -210, Arc2D.OPEN));
        drawCenteredText(g, "386", fontNumBold.deriveFont(Font.BOLD, 18f), PURE_WHITE, 92, 424);

        g.setColor(ELECTRIC_BLUE);
        g.draw(new Arc2D.Double(205 - 38, 415 - 38, 76, 76, 90, -270, Arc2D.OPEN));
        drawCenteredText(g, "8420", fontNumBold.deriveFont(Font.BOLD, 17f), PURE_WHITE, 205, 424);

        // Bottom-right default slot 0: Mod-High
        g.drawImage(renderOpt0ModHigh(), 272, 369, null);
        g.setColor(GREEN_OK);
        g.draw(new Arc2D.Double(318 - 38, 415 - 38, 76, 76, 90, -180, Arc2D.OPEN));
        drawCenteredText(g, "21", fontNumBold.deriveFont(Font.BOLD, 18f), PURE_WHITE, 318, 424);

        g.dispose();
        return p;
    }

    static BufferedImage renderPreviewAod(BufferedImage aodBg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(aodBg, 0, 0, null);
        g.drawImage(renderRoundedDisplayDigit(1, 68, 120, 0.88f, 2.0f, NIGHT_RED, true), 48, 162, null);
        g.drawImage(renderRoundedDisplayDigit(0, 68, 120, 0.88f, 2.0f, NIGHT_RED, true), 120, 162, null);
        g.drawImage(renderColon(20, 120, 8.0f, NIGHT_RED), 192, 162, null);
        g.drawImage(renderRoundedDisplayDigit(0, 68, 120, 0.88f, 2.0f, NIGHT_RED, true), 216, 162, null);
        g.drawImage(renderRoundedDisplayDigit(9, 68, 120, 0.88f, 2.0f, NIGHT_RED, true), 288, 162, null);
        drawCenteredText(g, "周六 12/26", fontCnLight.deriveFont(Font.PLAIN, 18f), NIGHT_RED_DIM, CX, 336);
        g.dispose();
        return p;
    }

    static double calcNonBlackRatio(BufferedImage img) {
        int nonBlack = 0;
        int total = img.getWidth() * img.getHeight();
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if ((img.getRGB(x, y) & 0xFFFFFF) != 0) nonBlack++;
            }
        }
        return (nonBlack * 100.0) / total;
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

    static String widgetFixed(int idx, int x, int y, int w, int h, int dataType, String hitRes) {
        return "    <container index=\"" + idx + "\" ambient_mode=\"0\" is_support_option=\"false\" rect=\"" + x + "," + y + "," + w + "," + h + "\" data_type=\"" + dataType + "\">\n" +
               "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + hitRes + "\" res_name=\"" + hitRes + "\" ambient_mode=\"0\" res_position=\"" + x + "," + y + "\" res_position_relative=\"0,0\" />\n" +
               "    </container>\n";
    }

    public static void main(String[] args) throws Exception {
        projDir = new File(args[0]);
        File fontDir = new File(args[1]);
        File verifyActiveOut = args.length > 2 ? new File(args[2]) : null;
        File verifyAodOut = args.length > 3 ? new File(args[3]) : null;
        File extraFontDir = args.length > 4 ? new File(args[4]) : null;
        resDir = new File(projDir, "watchface/res");
        previewDir = new File(projDir, "preview");
        resDir.mkdirs();
        previewDir.mkdirs();
        loadFonts(fontDir, extraFontDir);

        BufferedImage activeBg = renderActiveBackground();
        String bgName = saveRes("bg", activeBg);
        BufferedImage aodBg = renderAodBackground();
        String aodBgName = saveRes("bg_aod", aodBg);

        // Hero clock digits (SF Compact Rounded style) + colon + orange seconds
        for (int i = 0; i < 10; i++) saveRes("hw_" + i, renderRoundedDisplayDigit(i, 62, 112, 0.90f, 4.6f, PURE_WHITE, false));
        String hColon = saveRes("h_colon", renderColon(20, 112, 12.5f, ULTRA_ORANGE));
        for (int i = 0; i < 10; i++) saveRes("ss_" + i, renderRoundedDisplayDigit(i, 24, 46, 0.88f, 1.6f, ULTRA_ORANGE, false));

        // AOD night-red hollow outline digits + colon
        for (int i = 0; i < 10; i++) saveRes("ah_" + i, renderRoundedDisplayDigit(i, 68, 120, 0.88f, 2.0f, NIGHT_RED, true));
        String aColon = saveRes("a_colon", renderColon(20, 120, 8.0f, NIGHT_RED));

        // Top-left weekday & date + unread dot
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        for (int i = 0; i < 7; i++) saveRes("wk_" + i, renderTextSprite(weeks[i], fontCnBold.deriveFont(Font.BOLD, 20f), ULTRA_ORANGE, 50, 26));
        for (int i = 0; i < 10; i++) saveRes("dt_" + i, renderTextSprite(String.valueOf(i), fontNumBold.deriveFont(Font.BOLD, 34f), PURE_WHITE, 21, 38));
        String msg0 = saveRes("msg_0", blank(10, 10, true));
        BufferedImage m1 = blank(10, 10, true);
        Graphics2D mg = g2(m1); mg.setColor(CORAL_RED); mg.fill(new Ellipse2D.Double(0.5, 0.5, 9, 9)); mg.dispose();
        String msg1 = saveRes("msg_1", m1);

        // AOD date row (Light)
        for (int i = 0; i < 7; i++) saveRes("awk_" + i, renderTextSprite(weeks[i], fontCnLight.deriveFont(Font.PLAIN, 18f), NIGHT_RED_DIM, 44, 24));
        for (int i = 0; i < 12; i++) saveRes("amon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), fontNumLight.deriveFont(Font.PLAIN, 18f), NIGHT_RED_DIM, 26, 24));
        String aSlash = saveRes("adt_slash", renderTextSprite("/", fontNumLight.deriveFont(Font.PLAIN, 18f), NIGHT_RED_DIM, 10, 24));
        for (int i = 0; i < 10; i++) saveRes("add_" + i, renderTextSprite(String.valueOf(i), fontNumLight.deriveFont(Font.PLAIN, 18f), NIGHT_RED_DIM, 12, 24));

        // Weather 28-state + temp (26px) + min/max (14px)
        for (int i = 0; i < 28; i++) saveRes("wea_" + i, renderWeatherIcon(i));
        Font tFont = fontNumBold.deriveFont(Font.BOLD, 26f);
        for (int i = 0; i < 10; i++) saveRes("tp_" + i, renderTextSprite(String.valueOf(i), tFont, PURE_WHITE, 16, 30));
        String tpMinus = saveRes("tp_minus", renderTextSprite("-", tFont, PURE_WHITE, 10, 30));
        String tpDef = saveRes("tp_def", renderTextSprite("-", tFont, PURE_WHITE, 14, 30));
        String tpDeg = saveRes("tp_deg", renderTextSprite("°", tFont, PURE_WHITE, 12, 30));
        Font mmFont = fontNumSemi.deriveFont(Font.PLAIN, 14f);
        for (int i = 0; i < 10; i++) saveRes("mm_" + i, renderTextSprite(String.valueOf(i), mmFont, TITAN_GRAY, 9, 18));
        String mmMinus = saveRes("mm_minus", renderTextSprite("-", mmFont, TITAN_GRAY, 7, 18));
        String mmSlash = saveRes("mm_slash", renderTextSprite("/", mmFont, TITAN_GRAY, 8, 18));

        // Battery (22px)
        Font batFont = fontNumBold.deriveFont(Font.BOLD, 22f);
        for (int i = 0; i < 10; i++) saveRes("bat_" + i, renderTextSprite(String.valueOf(i), batFont, PURE_WHITE, 14, 26));

        // Day/night 12-shichen (2 sprites reused)
        String sun = saveRes("sun", renderDaySun());
        String moon = saveRes("moon", renderNightMoon());
        String dnFrames = String.join(",", moon, moon, moon, moon, sun, sun, sun, sun, sun, sun, moon, moon);

        // Center card HR (34px), HR min/max (14px), Alt/Baro (24px)
        Font hrFont = fontNumBold.deriveFont(Font.BOLD, 34f);
        for (int i = 0; i < 10; i++) saveRes("hr_" + i, renderTextSprite(String.valueOf(i), hrFont, PURE_WHITE, 21, 38));
        String hrDef = saveRes("hr_def", renderTextSprite("-", hrFont, PURE_WHITE, 18, 38));
        for (int i = 0; i < 10; i++) saveRes("hm_" + i, renderTextSprite(String.valueOf(i), mmFont, TITAN_GRAY, 9, 18));
        String hmDef = saveRes("hm_def", renderTextSprite("-", mmFont, TITAN_GRAY, 8, 18));
        Font abFont = fontNumBold.deriveFont(Font.BOLD, 24f);
        for (int i = 0; i < 10; i++) saveRes("ab_" + i, renderTextSprite(String.valueOf(i), abFont, PURE_WHITE, 15, 28));
        String abMinus = saveRes("ab_minus", renderTextSprite("-", abFont, PURE_WHITE, 10, 28));
        String abDef = saveRes("ab_def", renderTextSprite("-", abFont, PURE_WHITE, 14, 28));

        // Bottom ring digits (18px & 17px)
        Font r18 = fontNumBold.deriveFont(Font.BOLD, 18f);
        for (int i = 0; i < 10; i++) saveRes("r18_" + i, renderTextSprite(String.valueOf(i), r18, PURE_WHITE, 12, 22));
        Font r17 = fontNumBold.deriveFont(Font.BOLD, 17f);
        for (int i = 0; i < 10; i++) saveRes("r17_" + i, renderTextSprite(String.valueOf(i), r17, PURE_WHITE, 10, 22));

        // Native customizable slot sprites
        String opt0 = saveRes("opt0", renderOpt0ModHigh());
        String opt1 = saveRes("opt1", renderOpt1Stress());
        String opt2 = saveRes("opt2", renderOpt2Workout());
        String opt3 = saveRes("opt3", renderOpt3Stopwatch());
        String opt4 = saveRes("opt4", renderOpt4Alipay());
        String border = saveRes("border", renderBorderCircle());
        String hit = saveRes("hit", blank(32, 32, true));

        BufferedImage prevActive = renderPreviewActive(activeBg);
        BufferedImage prevAod = renderPreviewAod(aodBg);
        System.out.printf(Locale.ROOT, "AppleModularUltra AOD non-black pixel ratio: %.2f%% (limit < 10%%)%n", calcNonBlackRatio(prevAod));

        savePngScaled(prevActive, 226, 276, new File(previewDir, "res.png"));
        saveJpeg(prevActive, 820, 1004, new File(previewDir, "cover.jpg"), 0.88f);
        saveJpeg(prevActive, 328, 402, new File(previewDir, "icon.jpg"), 0.88f);
        saveJpeg(prevAod, 820, 1004, new File(previewDir, "aod.jpg"), 0.88f);
        if (verifyActiveOut != null) { verifyActiveOut.getParentFile().mkdirs(); ImageIO.write(prevActive, "PNG", verifyActiveOut); }
        if (verifyAodOut != null) { verifyAodOut.getParentFile().mkdirs(); ImageIO.write(prevAod, "PNG", verifyAodOut); }

        String descXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Apple Modular Ultra</title>\n" +
            "  <title-cn>苹果模块 Ultra</title-cn>\n" +
            "  <author>Meraki</author>\n" +
            "  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <version>1.1.0</version>\n" +
            "  <briefInfo>面向荣耀 Fit 6 方屏打造的 Ultra 数据驾驶舱（v2 圆润光学数字 + HONOR Sans 字体）：双边海拔/气压动态轨、昼夜图标、心率范围卡片、长按自定义槽位与暗夜红空心 AOD。</briefInfo>\n" +
            "  <font>Default</font>\n" +
            "  <font-cn>默认</font-cn>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "description.xml"), descXml);

        String infoXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Apple Modular Ultra</title>\n" +
            "  <title-cn>苹果模块 Ultra</title-cn>\n" +
            "  <version>1.1.0</version>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"苹果模块 Ultra\"},\"en\":{\"title\":\"Apple Modular Ultra\"}}</extra>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "watchface/watch_face_info.xml"), infoXml);

        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<watchface>\n");
        sb.append("  <element label=\"BACKGROUND\" index=\"0\">\n");
        sb.append("    <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(bgName).append("\" res_name=\"").append(bgName).append("\" ambient_mode=\"0\" res_position=\"0,0\" res_position_relative=\"0,0\" />\n");
        sb.append("    <layer index=\"1\" draw_type=\"SINGLE_RES\" res_active=\"").append(aodBgName).append("\" res_name=\"").append(aodBgName).append("\" ambient_mode=\"1\" res_position=\"0,0\" res_position_relative=\"0,0\" />\n");
        sb.append("  </element>\n");

        int di = 0;
        sb.append("  <element label=\"DATE\" index=\"1\">\n");
        // Side vertical live gauge bars: Left Altitude (170), Right Barometer (169)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"LINE_RES\" ambient_mode=\"0\" res_name=\"\" res_primary=\"\" rect=\"18,76,5,338\" rect_relative=\"18,76,5,338\" line_color=\"#FFFF5A1F\" line_direction=\"3\" cap_type=\"round\" has_cap_type=\"1\" value_type=\"170\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"LINE_RES\" ambient_mode=\"0\" res_name=\"\" res_primary=\"\" rect=\"387,76,5,338\" rect_relative=\"387,76,5,338\" line_color=\"#FF38BDF8\" line_direction=\"3\" cap_type=\"round\" has_cap_type=\"1\" value_type=\"169\" unused_data_type=\"0\" />\n");
        // Top-left weekday (52) + date (17) + unread dot (72)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wk_", 7)).append("\" res_name=\"").append(resList("wk_", 7)).append("\" ambient_mode=\"0\" res_position=\"55,29\" res_position_relative=\"55,29\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("dt_", 10)).append("\" res_name=\"").append(resList("dt_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"80,78\" res_position_relative=\"80,78\" value_type=\"17\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(msg0).append(",").append(msg1).append("\" res_name=\"").append(msg0).append(",").append(msg1).append("\" ambient_mode=\"0\" res_position=\"120,34\" res_position_relative=\"120,34\" value_type=\"72\" unused_data_type=\"0\" />\n");
        // Top-center weather (248) + temp (4) + ° + min (21) / max (20)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wea_", 28)).append("\" res_name=\"").append(resList("wea_", 28)).append("\" ambient_mode=\"0\" res_position=\"156,30\" res_position_relative=\"156,30\" value_type=\"248\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("tp_", 10)).append("\" res_name=\"").append(resList("tp_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"242,32\" res_position_relative=\"242,32\" value_type=\"4\" unused_data_type=\"0\" res_sign=\"").append(tpMinus).append("\" res_default=\"").append(tpDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(tpDeg).append("\" res_name=\"").append(tpDeg).append("\" ambient_mode=\"0\" res_position=\"244,32\" res_position_relative=\"244,32\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("mm_", 10)).append("\" res_name=\"").append(resList("mm_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"196,72\" res_position_relative=\"196,72\" value_type=\"21\" unused_data_type=\"0\" res_sign=\"").append(mmMinus).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(mmSlash).append("\" res_name=\"").append(mmSlash).append("\" ambient_mode=\"0\" res_position=\"202,72\" res_position_relative=\"202,72\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("mm_", 10)).append("\" res_name=\"").append(resList("mm_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"210,72\" res_position_relative=\"210,72\" value_type=\"20\" unused_data_type=\"0\" res_sign=\"").append(mmMinus).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Top-right battery ring (163) + digits (9)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"290,30,72,72\" rect_relative=\"290,30,72,72\" center_point=\"36,36\" center_point_relative=\"36,36\" radius=\"31\" line_width=\"6\" start_angle=\"0\" end_angle=\"360\" value_type=\"163\" unused_data_type=\"0\" arc_color=\"#FF30D158\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("bat_", 10)).append("\" res_name=\"").append(resList("bat_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"326,60\" res_position_relative=\"326,60\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Day/night icon beside clock (99)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(dnFrames).append("\" res_name=\"").append(dnFrames).append("\" ambient_mode=\"0\" res_position=\"334,130\" res_position_relative=\"334,130\" value_type=\"99\" unused_data_type=\"0\" />\n");
        // Center card left: HR (2), min (19), max (18)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("hr_", 10)).append("\" res_name=\"").append(resList("hr_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"82,258\" res_position_relative=\"82,258\" value_type=\"2\" unused_data_type=\"0\" res_default=\"").append(hrDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("hm_", 10)).append("\" res_name=\"").append(resList("hm_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"118,312\" res_position_relative=\"118,312\" value_type=\"19\" unused_data_type=\"0\" res_default=\"").append(hmDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("hm_", 10)).append("\" res_name=\"").append(resList("hm_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"138,312\" res_position_relative=\"138,312\" value_type=\"18\" unused_data_type=\"0\" res_default=\"").append(hmDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Center card right: Altitude (8) + Barometer (7)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("ab_", 10)).append("\" res_name=\"").append(resList("ab_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"336,258\" res_position_relative=\"336,258\" value_type=\"8\" unused_data_type=\"0\" res_sign=\"").append(abMinus).append("\" res_default=\"").append(abDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("ab_", 10)).append("\" res_name=\"").append(resList("ab_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"336,298\" res_position_relative=\"336,298\" value_type=\"7\" unused_data_type=\"0\" res_default=\"").append(abDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Bottom-left Calories (158, 1) & Bottom-center Steps (161, 0)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"46,369,92,92\" rect_relative=\"46,369,92,92\" center_point=\"46,46\" center_point_relative=\"46,46\" radius=\"38\" line_width=\"7\" start_angle=\"0\" end_angle=\"360\" value_type=\"158\" unused_data_type=\"0\" arc_color=\"#FFFF2D55\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("r18_", 10)).append("\" res_name=\"").append(resList("r18_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"92,424\" res_position_relative=\"92,424\" value_type=\"1\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"159,369,92,92\" rect_relative=\"159,369,92,92\" center_point=\"46,46\" center_point_relative=\"46,46\" radius=\"38\" line_width=\"7\" start_angle=\"0\" end_angle=\"360\" value_type=\"161\" unused_data_type=\"0\" arc_color=\"#FF0A84FF\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("r17_", 10)).append("\" res_name=\"").append(resList("r17_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"205,424\" res_position_relative=\"205,424\" value_type=\"0\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // AOD date row
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("awk_", 7)).append("\" res_name=\"").append(resList("awk_", 7)).append("\" ambient_mode=\"1\" res_position=\"146,324\" res_position_relative=\"146,324\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("amon_", 12)).append("\" res_name=\"").append(resList("amon_", 12)).append("\" ambient_mode=\"1\" res_position=\"198,324\" res_position_relative=\"198,324\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aSlash).append("\" res_name=\"").append(aSlash).append("\" ambient_mode=\"1\" res_position=\"226,324\" res_position_relative=\"226,324\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"238,324\" res_position_relative=\"238,324\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"251,324\" res_position_relative=\"251,324\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // TIME: Active HH:MM + SS, AOD HH:MM (NO seconds)
        int ti = 0;
        sb.append("  <element label=\"TIME\" index=\"2\">\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hw_", 10)).append("\" res_name=\"").append(resList("hw_", 10)).append("\" ambient_mode=\"0\" res_position=\"38,122\" res_position_relative=\"38,122\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hw_", 10)).append("\" res_name=\"").append(resList("hw_", 10)).append("\" ambient_mode=\"0\" res_position=\"106,122\" res_position_relative=\"106,122\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(hColon).append("\" res_name=\"").append(hColon).append("\" ambient_mode=\"0\" res_position=\"170,122\" res_position_relative=\"170,122\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hw_", 10)).append("\" res_name=\"").append(resList("hw_", 10)).append("\" ambient_mode=\"0\" res_position=\"192,122\" res_position_relative=\"192,122\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hw_", 10)).append("\" res_name=\"").append(resList("hw_", 10)).append("\" ambient_mode=\"0\" res_position=\"260,122\" res_position_relative=\"260,122\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ss_", 10)).append("\" res_name=\"").append(resList("ss_", 10)).append("\" ambient_mode=\"0\" res_position=\"326,186\" res_position_relative=\"326,186\" value_type=\"63\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ss_", 10)).append("\" res_name=\"").append(resList("ss_", 10)).append("\" ambient_mode=\"0\" res_position=\"352,186\" res_position_relative=\"352,186\" value_type=\"64\" unused_data_type=\"0\" />\n");
        // AOD HH:MM
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ah_", 10)).append("\" res_name=\"").append(resList("ah_", 10)).append("\" ambient_mode=\"1\" res_position=\"48,162\" res_position_relative=\"48,162\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ah_", 10)).append("\" res_name=\"").append(resList("ah_", 10)).append("\" ambient_mode=\"1\" res_position=\"120,162\" res_position_relative=\"120,162\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aColon).append("\" res_name=\"").append(aColon).append("\" ambient_mode=\"1\" res_position=\"192,162\" res_position_relative=\"192,162\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ah_", 10)).append("\" res_name=\"").append(resList("ah_", 10)).append("\" ambient_mode=\"1\" res_position=\"216,162\" res_position_relative=\"216,162\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ah_", 10)).append("\" res_name=\"").append(resList("ah_", 10)).append("\" ambient_mode=\"1\" res_position=\"288,162\" res_position_relative=\"288,162\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // WIDGET: 9 fixed jumps + 1 native customizable bottom-right slot (5 options)
        sb.append("  <element label=\"WIDGET\" index=\"3\" is_support_option=\"true\">\n");
        sb.append("    <container index=\"0\" ambient_mode=\"0\" is_support_option=\"true\" is_move_layer=\"true\" available_option=\"0,1,2,3,4\" selected_option=\"0\" rect=\"272,369,92,92\" res_preview_border=\"").append(border).append("\" />\n");
        sb.append(widgetFixed(1, 38, 24, 78, 78, 28, hit));    // 日期 -> 闹钟
        sb.append(widgetFixed(2, 114, 24, 34, 36, 18, hit));   // 未读消息
        sb.append(widgetFixed(3, 150, 24, 118, 78, 21, hit));  // 天气
        sb.append(widgetFixed(4, 38, 120, 338, 116, 30, hit)); // 时钟 -> 计时器
        sb.append(widgetFixed(5, 36, 250, 156, 92, 11, hit));  // 心率卡片
        sb.append(widgetFixed(6, 200, 250, 174, 46, 22, hit)); // 海拔
        sb.append(widgetFixed(7, 200, 296, 174, 46, 23, hit)); // 气压
        sb.append(widgetFixed(8, 46, 369, 92, 92, 12, hit));   // 卡路里
        sb.append(widgetFixed(9, 159, 369, 92, 92, 10, hit));  // 步数
        // Options for slot 0 (272,369,92,92) — both absolute & relative coords
        sb.append("    <option index=\"0\" data_type=\"13\" res_preview=\"").append(opt0).append("\">\n");
        sb.append("      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(opt0).append("\" res_name=\"").append(opt0).append("\" ambient_mode=\"0\" res_position=\"272,369\" res_position_relative=\"0,0\" />\n");
        sb.append("      <layer index=\"1\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"272,369,92,92\" rect_relative=\"0,0,92,92\" center_point=\"46,46\" center_point_relative=\"46,46\" radius=\"38\" line_width=\"7\" start_angle=\"0\" end_angle=\"360\" value_type=\"160\" unused_data_type=\"0\" arc_color=\"#FF30D158\" />\n");
        sb.append("      <layer index=\"2\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("r18_", 10)).append("\" res_name=\"").append(resList("r18_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"318,424\" res_position_relative=\"46,55\" value_type=\"3\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    </option>\n");
        sb.append("    <option index=\"1\" data_type=\"16\" res_preview=\"").append(opt1).append("\">\n");
        sb.append("      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(opt1).append("\" res_name=\"").append(opt1).append("\" ambient_mode=\"0\" res_position=\"272,369\" res_position_relative=\"0,0\" />\n");
        sb.append("      <layer index=\"1\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("r18_", 10)).append("\" res_name=\"").append(resList("r18_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"318,424\" res_position_relative=\"46,55\" value_type=\"26\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    </option>\n");
        sb.append("    <option index=\"2\" data_type=\"26\" res_preview=\"").append(opt2).append("\">\n");
        sb.append("      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(opt2).append("\" res_name=\"").append(opt2).append("\" ambient_mode=\"0\" res_position=\"272,369\" res_position_relative=\"0,0\" />\n");
        sb.append("    </option>\n");
        sb.append("    <option index=\"3\" data_type=\"29\" res_preview=\"").append(opt3).append("\">\n");
        sb.append("      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(opt3).append("\" res_name=\"").append(opt3).append("\" ambient_mode=\"0\" res_position=\"272,369\" res_position_relative=\"0,0\" />\n");
        sb.append("    </option>\n");
        sb.append("    <option index=\"4\" data_type=\"27\" res_preview=\"").append(opt4).append("\">\n");
        sb.append("      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(opt4).append("\" res_name=\"").append(opt4).append("\" ambient_mode=\"0\" res_position=\"272,369\" res_position_relative=\"0,0\" />\n");
        sb.append("    </option>\n");
        sb.append("  </element>\n</watchface>\n");

        writeText(new File(projDir, "watchface/watch_face_config.xml"), sb.toString());
        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
