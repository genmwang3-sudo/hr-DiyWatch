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

public class AuroraSecondsGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2;
    static final int CY = H / 2;

    // Rounded racetrack geometry (outer 382x474, inner 314x406, track width = 34px)
    static final double OUT_X = 14, OUT_Y = 14, OUT_W = 382, OUT_H = 474, OUT_R = 66;
    static final double IN_X = 48, IN_Y = 48, IN_W = 314, IN_H = 406, IN_R = 49;

    // Palette
    static final Color PURE_BLACK = Color.BLACK;
    static final Color TRACK_BG = new Color(0x14, 0x1E, 0x18);
    static final Color AURORA_GREEN = new Color(0x5F, 0xF2, 0x90);
    static final Color AURORA_MINT = new Color(0x8E, 0xFF, 0xB8);
    static final Color AURORA_AOD = new Color(0x45, 0xC4, 0x72);
    static final Color PURE_WHITE = new Color(0xFF, 0xFF, 0xFF);
    static final Color SOFT_GRAY = new Color(0xB8, 0xC2, 0xBC);
    static final Color DIM_GRAY = new Color(0x78, 0x82, 0x7C);
    static final Color PILL_BG = new Color(0x16, 0x1B, 0x18);
    static final Color PILL_BORDER = new Color(0x2A, 0x35, 0x2F);
    static final Color HR_CORAL = new Color(0xFF, 0x5C, 0x6C);
    static final Color SUN_YELLOW = new Color(0xFF, 0xD4, 0x3B);
    static final Color ICE_BLUE = new Color(0x5A, 0xC8, 0xFA);
    static final Color MOON_BLUE = new Color(0xC8, 0xDC, 0xFF);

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

    // Soft sculpted rounded display digits via real GlyphVector outlines
    static BufferedImage renderRoundedDigit(int d, int w, int h, float aspectX, float roundStroke, Color color, boolean hollowOnly) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        Font base = fontDisplayRound.deriveFont(Font.BOLD, 120f);
        java.awt.font.FontRenderContext frc = g.getFontRenderContext();
        Rectangle2D refB = base.createGlyphVector(frc, "0").getOutline().getBounds2D();

        float pad = roundStroke * 0.65f + 2.5f;
        float scaleY = (float) ((h - 2.0 * pad) / refB.getHeight());
        float scaleX = scaleY * aspectX;

        Shape raw = base.createGlyphVector(frc, String.valueOf(d)).getOutline();
        Rectangle2D rb = raw.getBounds2D();
        double scaledW = rb.getWidth() * scaleX;
        double tx = (w - scaledW) / 2.0 - rb.getX() * scaleX;
        double ty = pad - refB.getY() * scaleY;

        AffineTransform at = new AffineTransform();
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

    // Cast a ray from center (CX, CY) along clockwise angle deg (0 = 12 o'clock) to intersect a centered rounded rect
    static double rayRoundedRectDist(double clockDeg, double halfW, double halfH, double cornerR) {
        double rad = Math.toRadians(clockDeg - 90.0);
        double dx = Math.cos(rad);
        double dy = Math.sin(rad);
        double lo = 10.0, hi = 400.0;
        double rx = halfW - cornerR;
        double ry = halfH - cornerR;
        for (int it = 0; it < 28; it++) {
            double mid = (lo + hi) * 0.5;
            double ax = Math.abs(mid * dx);
            double ay = Math.abs(mid * dy);
            double qx = Math.max(ax - rx, 0.0);
            double qy = Math.max(ay - ry, 0.0);
            double sdf = Math.hypot(qx, qy) - cornerR;
            if (sdf <= 0.0) lo = mid; else hi = mid;
        }
        return (lo + hi) * 0.5;
    }

    // Outlined text so ticks/labels remain razor-sharp over BOTH dark track and bright aurora green
    static void drawOutlinedCentered(Graphics2D g, String text, Font font, Color fill, Color outline, float outlineW, float cx, float cy) {
        java.awt.font.GlyphVector gv = font.createGlyphVector(g.getFontRenderContext(), text);
        Shape s = gv.getOutline();
        Rectangle2D b = s.getBounds2D();
        AffineTransform old = g.getTransform();
        g.translate(cx - b.getCenterX(), cy - b.getCenterY());
        g.setColor(outline);
        g.setStroke(new BasicStroke(outlineW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(s);
        g.setColor(fill);
        g.fill(s);
        g.setTransform(old);
    }

    static BufferedImage renderWeatherIcon(int idx) {
        BufferedImage img = blank(34, 34, true);
        Graphics2D g = g2(img);
        boolean night = (idx == 1 || idx == 2 || idx == 15 || idx == 20 || idx == 27);
        boolean sunny = (idx == 0 || idx == 3 || idx == 4 || idx == 26);
        boolean cloud = (idx >= 5 && idx <= 8) || idx == 16 || idx == 17 || idx == 18 || idx == 23 || idx == 24 || idx == 25;
        boolean rain = (idx >= 9 && idx <= 14) || idx == 21 || idx == 22;
        boolean snow = (idx == 19 || idx == 20 || idx == 21 || idx == 22);
        boolean thunder = (idx == 11 || idx == 12);

        if (sunny || idx == 5 || idx == 6) {
            float sx = sunny ? 17f : 12f, sy = sunny ? 17f : 12f, sr = sunny ? 7f : 5.2f;
            g.setColor(SUN_YELLOW);
            g.fill(new Ellipse2D.Double(sx - sr, sy - sr, sr * 2, sr * 2));
            g.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(i * 45);
                g.draw(new Line2D.Double(sx + Math.cos(a) * (sr + 2.5), sy + Math.sin(a) * (sr + 2.5), sx + Math.cos(a) * (sr + 5.2), sy + Math.sin(a) * (sr + 5.2)));
            }
        } else if (night && !rain && !snow) {
            Area m = new Area(new Ellipse2D.Double(9, 8, 16, 16));
            m.subtract(new Area(new Ellipse2D.Double(15, 5, 16, 16)));
            g.setColor(MOON_BLUE);
            g.fill(m);
        }
        if (cloud || rain || snow || thunder) {
            float cy = (rain || snow || thunder) ? 15f : 19f;
            g.setColor(new Color(0xEB, 0xF0, 0xF5));
            g.fill(new Ellipse2D.Double(6, cy - 3, 11, 10));
            g.fill(new Ellipse2D.Double(12, cy - 7, 12, 12));
            g.fill(new Ellipse2D.Double(19, cy - 2, 9, 9));
            g.fill(new RoundRectangle2D.Float(9, cy + 2, 17, 6f, 4, 4));
        }
        if (rain) {
            g.setColor(ICE_BLUE);
            g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(11, 24, 9, 29));
            g.draw(new Line2D.Double(17, 24, 15, 29));
            g.draw(new Line2D.Double(23, 24, 21, 29));
        }
        if (snow) {
            g.setColor(PURE_WHITE);
            g.fill(new Ellipse2D.Double(10, 24, 3.2, 3.2));
            g.fill(new Ellipse2D.Double(16, 26, 3.2, 3.2));
            g.fill(new Ellipse2D.Double(22, 24, 3.2, 3.2));
        }
        if (thunder) {
            g.setColor(SUN_YELLOW);
            GeneralPath z = new GeneralPath();
            z.moveTo(18, 21); z.lineTo(14, 27); z.lineTo(18, 27); z.lineTo(15, 33); z.lineTo(22, 25); z.lineTo(18, 25); z.closePath();
            g.fill(z);
        }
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

    static void drawFootprint(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx - 5.5, cy - 5.5, 5.0, 7.0));
        g.fill(new Ellipse2D.Double(cx - 4.5, cy + 2.5, 3.6, 3.0));
        g.fill(new Ellipse2D.Double(cx + 1.0, cy - 2.5, 5.0, 7.0));
        g.fill(new Ellipse2D.Double(cx + 1.5, cy + 5.2, 3.6, 2.8));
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

    static void drawBatteryGlyph(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(1.6f));
        g.draw(new RoundRectangle2D.Float(cx - 8.5f, cy - 4.8f, 15.0f, 9.6f, 2.8f, 2.8f));
        g.fill(new RoundRectangle2D.Float(cx - 6.0f, cy - 2.6f, 9.5f, 5.2f, 1.4f, 1.4f));
        g.fill(new RoundRectangle2D.Float(cx + 7.2f, cy - 2.2f, 2.2f, 4.4f, 1.0f, 1.0f));
    }

    static void drawShortcutBadge(Graphics2D g, float cx, float cy, int kind) {
        g.setColor(new Color(0x16, 0x26, 0x1D));
        g.fill(new Ellipse2D.Double(cx - 18, cy - 18, 36, 36));
        g.setColor(new Color(0x2F, 0x62, 0x42));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new Ellipse2D.Double(cx - 18, cy - 18, 36, 36));

        g.setColor(AURORA_GREEN);
        g.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (kind) {
            case 0: // Alarm
                g.draw(new Ellipse2D.Double(cx - 7.5, cy - 6.5, 15, 15));
                g.draw(new Line2D.Double(cx - 9, cy - 8, cx - 5, cy - 10));
                g.draw(new Line2D.Double(cx + 9, cy - 8, cx + 5, cy - 10));
                g.draw(new Line2D.Double(cx, cy - 2, cx, cy + 1));
                g.draw(new Line2D.Double(cx, cy + 1, cx + 3.5, cy + 3));
                break;
            case 1: // Alipay
                drawCenteredText(g, "支", fontCnBold.deriveFont(Font.BOLD, 16f), AURORA_GREEN, cx, cy);
                break;
            case 2: // Sleep moon
                Area m = new Area(new Ellipse2D.Double(cx - 7.5, cy - 7.5, 15, 15));
                m.subtract(new Area(new Ellipse2D.Double(cx - 2.5, cy - 10.5, 15, 15)));
                g.fill(m);
                break;
            case 3: // Compass
                g.draw(new Ellipse2D.Double(cx - 8, cy - 8, 16, 16));
                GeneralPath n = new GeneralPath();
                n.moveTo(cx + 4.5, cy - 4.5);
                n.lineTo(cx + 1.5, cy + 1.5);
                n.lineTo(cx - 4.5, cy + 4.5);
                n.lineTo(cx - 1.5, cy - 1.5);
                n.closePath();
                g.fill(n);
                break;
        }
    }

    static BufferedImage renderActiveBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);
        // Dark emerald unlit racetrack base beneath ARC_RES(154)
        Area ring = new Area(new RoundRectangle2D.Double(OUT_X, OUT_Y, OUT_W, OUT_H, OUT_R * 2, OUT_R * 2));
        ring.subtract(new Area(new RoundRectangle2D.Double(IN_X, IN_Y, IN_W, IN_H, IN_R * 2, IN_R * 2)));
        g.setColor(TRACK_BG);
        g.fill(ring);
        g.dispose();
        return img;
    }

    // Full-screen ARGB mask ABOVE ARC_RES(154) & BELOW inner dynamic widgets
    static BufferedImage renderTrackOverlayMask() {
        BufferedImage img = blank(W, H, true);
        Graphics2D g = g2(img);

        Shape outerShape = new RoundRectangle2D.Double(OUT_X, OUT_Y, OUT_W, OUT_H, OUT_R * 2, OUT_R * 2);
        Shape innerShape = new RoundRectangle2D.Double(IN_X, IN_Y, IN_W, IN_H, IN_R * 2, IN_R * 2);

        // 1. Pure black cutout outside outer rounded rect & inside inner screen area
        Area outside = new Area(new Rectangle2D.Double(0, 0, W, H));
        outside.subtract(new Area(outerShape));
        g.setColor(PURE_BLACK);
        g.fill(outside);
        g.fill(innerShape);

        // 2. Subtle aurora sheen inside the track window
        Area trackWin = new Area(outerShape);
        trackWin.subtract(new Area(innerShape));
        g.setClip(trackWin);
        g.setPaint(new GradientPaint(0, 0, new Color(0x8E, 0xFF, 0xC8, 38), W, H, new Color(0x10, 0x38, 0x22, 42)));
        g.fillRect(0, 0, W, H);
        g.setClip(null);

        // 3. Crisp subtle inner & outer bevel borders on the track
        g.setColor(new Color(0x3B, 0x62, 0x4A, 150));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(outerShape);
        g.draw(innerShape);

        // 4. 60 second ticks + 12 bold outlined labels along the rounded racetrack
        Font fLbl = fontNumBold.deriveFont(Font.BOLD, 12.5f);
        Color outlineCol = new Color(0x09, 0x15, 0x0E, 235);
        for (int s = 0; s < 60; s++) {
            double deg = s * 6.0;
            double rad = Math.toRadians(deg - 90.0);
            double rOut = rayRoundedRectDist(deg, OUT_W / 2.0, OUT_H / 2.0, OUT_R);
            double rIn = rayRoundedRectDist(deg, IN_W / 2.0, IN_H / 2.0, IN_R);
            boolean major = (s % 5 == 0);
            if (major) {
                double rMid = (rOut + rIn) * 0.5;
                String lbl = (s == 0) ? "60" : String.format(Locale.ROOT, "%02d", s);
                float lx = (float) (CX + rMid * Math.cos(rad));
                float ly = (float) (CY + rMid * Math.sin(rad));
                drawOutlinedCentered(g, lbl, fLbl, PURE_WHITE, outlineCol, 3.0f, lx, ly);
            } else {
                double t1 = rOut - 2.0;
                double t2 = rOut - 8.5;
                g.setColor(new Color(0x0A, 0x1A, 0x10, 175));
                g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(CX + t1 * Math.cos(rad), CY + t1 * Math.sin(rad), CX + t2 * Math.cos(rad), CY + t2 * Math.sin(rad)));
                g.setColor(new Color(0xE8, 0xF5, 0xEC, 200));
                g.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(CX + t1 * Math.cos(rad), CY + t1 * Math.sin(rad), CX + t2 * Math.cos(rad), CY + t2 * Math.sin(rad)));
            }
        }

        // 5. Inner static UI chrome: date capsule, dividers, metric icons & labels, 4 shortcuts, battery glyph
        g.setColor(PILL_BG);
        g.fill(new RoundRectangle2D.Float(62, 140, 286, 30, 15, 15));
        g.setColor(PILL_BORDER);
        g.setStroke(new BasicStroke(1.0f));
        g.draw(new RoundRectangle2D.Float(62, 140, 286, 30, 15, 15));
        // Capsule thin separators
        g.draw(new Line2D.Double(162, 147, 162, 163));
        g.draw(new Line2D.Double(252, 147, 252, 163));

        // 3 metric headers (y=295)
        Font fLabel = fontCnReg.deriveFont(Font.PLAIN, 12.5f);
        drawHeart(g, 83, 295, 5.6f, HR_CORAL);
        drawCenteredText(g, "心率", fLabel, SOFT_GRAY, 108, 295);
        drawFootprint(g, 180, 295, AURORA_GREEN);
        drawCenteredText(g, "步数", fLabel, SOFT_GRAY, 208, 295);
        drawFlame(g, 280, 295, 0.72f, new Color(0xFF, 0x8A, 0x3D));
        drawCenteredText(g, "热量", fLabel, SOFT_GRAY, 305, 295);

        // Thin divider above shortcuts
        g.setColor(new Color(0x22, 0x2B, 0x26));
        g.fillRect(74, 344, 262, 1);

        // 4 shortcut badges (y=372)
        drawShortcutBadge(g, 100, 372, 0);
        drawShortcutBadge(g, 170, 372, 1);
        drawShortcutBadge(g, 240, 372, 2);
        drawShortcutBadge(g, 310, 372, 3);

        // Bottom battery glyph
        drawBatteryGlyph(g, 180, 416, AURORA_GREEN);

        g.dispose();
        return img;
    }

    static BufferedImage renderAodBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);
        // Very subtle thin aurora outline echoing the racetrack
        g.setColor(new Color(0x1E, 0x56, 0x34));
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new RoundRectangle2D.Double(28, 28, 354, 446, 108, 108));
        g.dispose();
        return img;
    }

    static BufferedImage renderPreviewActive(BufferedImage bg, BufferedImage overlay) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Simulate ARC_RES(154) sweeping clockwise to 38 seconds (~228 degrees)
        g.setColor(AURORA_GREEN);
        g.setStroke(new BasicStroke(220f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(CX - 210, CY - 210, 420, 420, 90, -228, Arc2D.OPEN));

        // Mask into rounded racetrack + draw ticks & inner chrome
        g.drawImage(overlay, 0, 0, null);

        // Top weather
        g.drawImage(renderWeatherIcon(0), 108, 66, null);
        drawCenteredText(g, "今日晴", fontCnReg.deriveFont(Font.PLAIN, 14f), SOFT_GRAY, 125, 114);
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 28f));
        g.setColor(PURE_WHITE);
        FontMetrics fm = g.getFontMetrics();
        g.drawString("24", 252 - fm.stringWidth("24"), 67 + fm.getAscent());
        g.drawString("°C", 254, 67 + fm.getAscent());
        g.setFont(fontNumSemi.deriveFont(Font.PLAIN, 15f));
        g.setColor(SOFT_GRAY);
        fm = g.getFontMetrics();
        g.drawString("10", 242 - fm.stringWidth("10"), 105 + fm.getAscent());
        g.drawString("/", 246, 105 + fm.getAscent());
        g.drawString("36", 256, 105 + fm.getAscent());

        // Date capsule
        drawCenteredText(g, "十月十八", fontCnReg.deriveFont(Font.PLAIN, 14f), PURE_WHITE, 114, 155);
        drawCenteredText(g, "10-18", fontNumSemi.deriveFont(Font.PLAIN, 14.5f), AURORA_MINT, 207, 155);
        drawCenteredText(g, "周五", fontCnBold.deriveFont(Font.BOLD, 14f), PURE_WHITE, 294, 155);

        // Sculpted rounded hero clock 10:08
        g.drawImage(renderRoundedDigit(1, 56, 86, 0.90f, 3.8f, PURE_WHITE, false), 80, 188, null);
        g.drawImage(renderRoundedDigit(0, 56, 86, 0.90f, 3.8f, PURE_WHITE, false), 138, 188, null);
        g.drawImage(renderColon(18, 86, 10.5f, AURORA_GREEN), 196, 188, null);
        g.drawImage(renderRoundedDigit(0, 56, 86, 0.90f, 3.8f, PURE_WHITE, false), 216, 188, null);
        g.drawImage(renderRoundedDigit(8, 56, 86, 0.90f, 3.8f, PURE_WHITE, false), 274, 188, null);

        // 3 metrics values
        drawCenteredText(g, "97", fontNumBold.deriveFont(Font.BOLD, 21f), PURE_WHITE, 106, 322);
        drawCenteredText(g, "7645", fontNumBold.deriveFont(Font.BOLD, 21f), PURE_WHITE, 205, 322);
        drawCenteredText(g, "328", fontNumBold.deriveFont(Font.BOLD, 21f), PURE_WHITE, 304, 322);

        // Bottom battery value
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 18f));
        g.setColor(PURE_WHITE);
        fm = g.getFontMetrics();
        g.drawString("80", 224 - fm.stringWidth("80"), 405 + fm.getAscent());
        g.drawString("%", 225, 405 + fm.getAscent());

        g.dispose();
        return p;
    }

    static BufferedImage renderPreviewAod(BufferedImage aodBg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(aodBg, 0, 0, null);
        g.drawImage(renderRoundedDigit(1, 60, 96, 0.88f, 1.8f, AURORA_AOD, true), 72, 190, null);
        g.drawImage(renderRoundedDigit(0, 60, 96, 0.88f, 1.8f, AURORA_AOD, true), 134, 190, null);
        g.drawImage(renderColon(18, 96, 7.0f, AURORA_AOD), 196, 190, null);
        g.drawImage(renderRoundedDigit(0, 60, 96, 0.88f, 1.8f, AURORA_AOD, true), 216, 190, null);
        g.drawImage(renderRoundedDigit(8, 60, 96, 0.88f, 1.8f, AURORA_AOD, true), 278, 190, null);
        drawCenteredText(g, "10-18 周五", fontCnLight.deriveFont(Font.PLAIN, 18f), DIM_GRAY, CX, 318);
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
        BufferedImage overlay = renderTrackOverlayMask();
        String overlayName = saveRes("overlay", overlay);

        // Weather 28-state icons & text
        String[] weaLabels = {
            "未知天气", "今日晴", "今夜晴", "今日多云", "今夜多云", "今日阴", "今日寒冷", "今日炎热",
            "今日有雨", "今日小雨", "今日中雨", "中到大雨", "今日大雨", "今日暴雨", "今日阵雨",
            "雷阵雨", "雷雨冰雹", "雨夹雪", "今日有雪", "今日小雪", "今日中雪", "今日大雪", "今日暴雪",
            "沙尘暴", "今日浮尘", "今日有风", "今日有雾", "今日有霾"
        };
        Font wf = fontCnReg.deriveFont(Font.PLAIN, 14f);
        for (int i = 0; i < 28; i++) {
            saveRes("weai_" + i, renderWeatherIcon(i));
            saveRes("weat_" + i, renderTextSprite(weaLabels[i], wf, SOFT_GRAY, 76, 22));
        }

        // Temp (28px bold) + °C + min/max (15px)
        Font tpFont = fontNumBold.deriveFont(Font.BOLD, 28f);
        for (int i = 0; i < 10; i++) saveRes("tp_" + i, renderTextSprite(String.valueOf(i), tpFont, PURE_WHITE, 17, 32));
        String tpMinus = saveRes("tp_minus", renderTextSprite("-", tpFont, PURE_WHITE, 10, 32));
        String tpDef = saveRes("tp_def", renderTextSprite("-", tpFont, PURE_WHITE, 14, 32));
        String tpDegC = saveRes("tp_degc", renderTextSprite("°C", tpFont, PURE_WHITE, 30, 32));

        Font mmFont = fontNumSemi.deriveFont(Font.PLAIN, 15f);
        for (int i = 0; i < 10; i++) saveRes("mm_" + i, renderTextSprite(String.valueOf(i), mmFont, SOFT_GRAY, 9, 20));
        String mmMinus = saveRes("mm_minus", renderTextSprite("-", mmFont, SOFT_GRAY, 7, 20));
        String mmSlash = saveRes("mm_slash", renderTextSprite("/", mmFont, DIM_GRAY, 8, 20));

        // Lunar (92, 93, 94) + Gregorian (51, -, 70, 71) + Weekday (52)
        Font capCn = fontCnReg.deriveFont(Font.PLAIN, 14f);
        String[] lMonths = {"正月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "冬月", "腊月"};
        for (int i = 0; i < 12; i++) saveRes("lm_" + i, renderTextSprite(lMonths[i], capCn, PURE_WHITE, 38, 22));
        String[] lHi = {"初", "十", "廿", "三", "二"};
        for (int i = 0; i < 5; i++) saveRes("lh_" + i, renderTextSprite(lHi[i], capCn, PURE_WHITE, 17, 22));
        String[] lLo = {"十", "一", "二", "三", "四", "五", "六", "七", "八", "九"};
        for (int i = 0; i < 10; i++) saveRes("ll_" + i, renderTextSprite(lLo[i], capCn, PURE_WHITE, 17, 22));

        Font capNum = fontNumSemi.deriveFont(Font.PLAIN, 14.5f);
        for (int i = 0; i < 12; i++) saveRes("mon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), capNum, AURORA_MINT, 22, 22));
        String capDash = saveRes("cap_dash", renderTextSprite("-", capNum, AURORA_MINT, 8, 22));
        for (int i = 0; i < 10; i++) saveRes("dd_" + i, renderTextSprite(String.valueOf(i), capNum, AURORA_MINT, 10, 22));

        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        Font wkFont = fontCnBold.deriveFont(Font.BOLD, 14f);
        for (int i = 0; i < 7; i++) saveRes("wk_" + i, renderTextSprite(weeks[i], wkFont, PURE_WHITE, 40, 22));

        // Hero rounded clock HH:MM + aurora colon (Active) + hollow outline AOD
        for (int i = 0; i < 10; i++) saveRes("td_" + i, renderRoundedDigit(i, 56, 86, 0.90f, 3.8f, PURE_WHITE, false));
        String tColon = saveRes("t_colon", renderColon(18, 86, 10.5f, AURORA_GREEN));
        for (int i = 0; i < 10; i++) saveRes("ad_" + i, renderRoundedDigit(i, 60, 96, 0.88f, 1.8f, AURORA_AOD, true));
        String aColon = saveRes("a_colon", renderColon(18, 96, 7.0f, AURORA_AOD));

        // AOD date row (Light)
        Font aDtFont = fontNumLight.deriveFont(Font.PLAIN, 18f);
        Font aWkFont = fontCnLight.deriveFont(Font.PLAIN, 18f);
        for (int i = 0; i < 12; i++) saveRes("amon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), aDtFont, DIM_GRAY, 26, 24));
        String aDash = saveRes("a_dash", renderTextSprite("-", aDtFont, DIM_GRAY, 10, 24));
        for (int i = 0; i < 10; i++) saveRes("add_" + i, renderTextSprite(String.valueOf(i), aDtFont, DIM_GRAY, 12, 24));
        for (int i = 0; i < 7; i++) saveRes("awk_" + i, renderTextSprite(weeks[i], aWkFont, DIM_GRAY, 44, 24));

        // 3 metrics digits (21px bold) + Battery (18px bold) + %
        Font mFont = fontNumBold.deriveFont(Font.BOLD, 21f);
        for (int i = 0; i < 10; i++) saveRes("m21_" + i, renderTextSprite(String.valueOf(i), mFont, PURE_WHITE, 13, 26));
        String m21Def = saveRes("m21_def", renderTextSprite("-", mFont, PURE_WHITE, 12, 26));

        Font bFont = fontNumBold.deriveFont(Font.BOLD, 18f);
        for (int i = 0; i < 10; i++) saveRes("b18_" + i, renderTextSprite(String.valueOf(i), bFont, PURE_WHITE, 11, 22));
        String bPct = saveRes("b_pct", renderTextSprite("%", bFont, PURE_WHITE, 18, 22));

        String hit = saveRes("hit", blank(32, 32, true));

        BufferedImage prevActive = renderPreviewActive(activeBg, overlay);
        BufferedImage prevAod = renderPreviewAod(aodBg);
        System.out.printf(Locale.ROOT, "AuroraSeconds AOD non-black pixel ratio: %.2f%% (limit < 10%%)%n", calcNonBlackRatio(prevAod));

        savePngScaled(prevActive, 226, 276, new File(previewDir, "res.png"));
        saveJpeg(prevActive, 820, 1004, new File(previewDir, "cover.jpg"), 0.88f);
        saveJpeg(prevActive, 328, 402, new File(previewDir, "icon.jpg"), 0.88f);
        saveJpeg(prevAod, 820, 1004, new File(previewDir, "aod.jpg"), 0.88f);
        if (verifyActiveOut != null) { verifyActiveOut.getParentFile().mkdirs(); ImageIO.write(prevActive, "PNG", verifyActiveOut); }
        if (verifyAodOut != null) { verifyAodOut.getParentFile().mkdirs(); ImageIO.write(prevAod, "PNG", verifyAodOut); }

        String descXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Aurora Seconds</title>\n" +
            "  <title-cn>极光跑秒数字</title-cn>\n" +
            "  <author>Meraki</author>\n" +
            "  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <version>1.0.0</version>\n" +
            "  <briefInfo>硬件级顺滑极光绿外环跑秒动效表盘，配天气/农历/日期/星期胶囊、雕塑圆润大字、心率/步数/热量、4 快捷入口与极光空心 AOD。</briefInfo>\n" +
            "  <font>Default</font>\n" +
            "  <font-cn>默认</font-cn>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "description.xml"), descXml);

        String infoXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Aurora Seconds</title>\n" +
            "  <title-cn>极光跑秒数字</title-cn>\n" +
            "  <version>1.0.0</version>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"极光跑秒数字\"},\"en\":{\"title\":\"Aurora Seconds\"}}</extra>\n" +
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
        // Smooth hardware ARC_RES sweep for seconds (ONLY value_type=154 layer)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"square\" has_cap_type=\"0\" res_secondary=\"\" rect=\"0,0,410,502\" rect_relative=\"0,0,410,502\" center_point=\"205,251\" center_point_relative=\"205,251\" radius=\"210\" line_width=\"220\" start_angle=\"0\" end_angle=\"360\" value_type=\"154\" unused_data_type=\"0\" arc_color=\"#FF5FF290\" />\n");
        // Rounded racetrack cutout mask + outlined 60 ticks + inner chrome
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(overlayName).append("\" res_name=\"").append(overlayName).append("\" ambient_mode=\"0\" res_position=\"0,0\" res_position_relative=\"0,0\" />\n");
        // Top weather icon (248) + label (248) + temp (4) + °C + min/max (21/20)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("weai_", 28)).append("\" res_name=\"").append(resList("weai_", 28)).append("\" ambient_mode=\"0\" res_position=\"108,66\" res_position_relative=\"108,66\" value_type=\"248\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("weat_", 28)).append("\" res_name=\"").append(resList("weat_", 28)).append("\" ambient_mode=\"0\" res_position=\"87,103\" res_position_relative=\"87,103\" value_type=\"248\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("tp_", 10)).append("\" res_name=\"").append(resList("tp_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"252,67\" res_position_relative=\"252,67\" value_type=\"4\" unused_data_type=\"0\" res_sign=\"").append(tpMinus).append("\" res_default=\"").append(tpDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(tpDegC).append("\" res_name=\"").append(tpDegC).append("\" ambient_mode=\"0\" res_position=\"254,67\" res_position_relative=\"254,67\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("mm_", 10)).append("\" res_name=\"").append(resList("mm_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"242,105\" res_position_relative=\"242,105\" value_type=\"21\" unused_data_type=\"0\" res_sign=\"").append(mmMinus).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(mmSlash).append("\" res_name=\"").append(mmSlash).append("\" ambient_mode=\"0\" res_position=\"246,105\" res_position_relative=\"246,105\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("mm_", 10)).append("\" res_name=\"").append(resList("mm_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"256,105\" res_position_relative=\"256,105\" value_type=\"20\" unused_data_type=\"0\" res_sign=\"").append(mmMinus).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Capsule: Lunar (92,93,94) | MM-DD (51,-,70,71) | Weekday (52)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("lm_", 12)).append("\" res_name=\"").append(resList("lm_", 12)).append("\" ambient_mode=\"0\" res_position=\"74,144\" res_position_relative=\"74,144\" value_type=\"92\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("lh_", 5)).append("\" res_name=\"").append(resList("lh_", 5)).append("\" ambient_mode=\"0\" res_position=\"112,144\" res_position_relative=\"112,144\" value_type=\"93\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ll_", 10)).append("\" res_name=\"").append(resList("ll_", 10)).append("\" ambient_mode=\"0\" res_position=\"129,144\" res_position_relative=\"129,144\" value_type=\"94\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mon_", 12)).append("\" res_name=\"").append(resList("mon_", 12)).append("\" ambient_mode=\"0\" res_position=\"179,144\" res_position_relative=\"179,144\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(capDash).append("\" res_name=\"").append(capDash).append("\" ambient_mode=\"0\" res_position=\"201,144\" res_position_relative=\"201,144\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"209,144\" res_position_relative=\"209,144\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"219,144\" res_position_relative=\"219,144\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wk_", 7)).append("\" res_name=\"").append(resList("wk_", 7)).append("\" ambient_mode=\"0\" res_position=\"274,144\" res_position_relative=\"274,144\" value_type=\"52\" unused_data_type=\"0\" />\n");
        // 3 metrics values (HR 2, Steps 0, Calories 1)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("m21_", 10)).append("\" res_name=\"").append(resList("m21_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"106,322\" res_position_relative=\"106,322\" value_type=\"2\" unused_data_type=\"0\" res_default=\"").append(m21Def).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("m21_", 10)).append("\" res_name=\"").append(resList("m21_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"205,322\" res_position_relative=\"205,322\" value_type=\"0\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("m21_", 10)).append("\" res_name=\"").append(resList("m21_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"304,322\" res_position_relative=\"304,322\" value_type=\"1\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Bottom battery (9) + %
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("b18_", 10)).append("\" res_name=\"").append(resList("b18_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"224,405\" res_position_relative=\"224,405\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(bPct).append("\" res_name=\"").append(bPct).append("\" ambient_mode=\"0\" res_position=\"225,405\" res_position_relative=\"225,405\" />\n");
        // AOD date row (10-18 周五)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("amon_", 12)).append("\" res_name=\"").append(resList("amon_", 12)).append("\" ambient_mode=\"1\" res_position=\"150,306\" res_position_relative=\"150,306\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aDash).append("\" res_name=\"").append(aDash).append("\" ambient_mode=\"1\" res_position=\"176,306\" res_position_relative=\"176,306\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"186,306\" res_position_relative=\"186,306\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"198,306\" res_position_relative=\"198,306\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("awk_", 7)).append("\" res_name=\"").append(resList("awk_", 7)).append("\" ambient_mode=\"1\" res_position=\"216,306\" res_position_relative=\"216,306\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // TIME: Active rounded HH:MM + AOD hollow outline HH:MM (NO seconds in AOD)
        int ti = 0;
        sb.append("  <element label=\"TIME\" index=\"2\">\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("td_", 10)).append("\" res_name=\"").append(resList("td_", 10)).append("\" ambient_mode=\"0\" res_position=\"80,188\" res_position_relative=\"80,188\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("td_", 10)).append("\" res_name=\"").append(resList("td_", 10)).append("\" ambient_mode=\"0\" res_position=\"138,188\" res_position_relative=\"138,188\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(tColon).append("\" res_name=\"").append(tColon).append("\" ambient_mode=\"0\" res_position=\"196,188\" res_position_relative=\"196,188\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("td_", 10)).append("\" res_name=\"").append(resList("td_", 10)).append("\" ambient_mode=\"0\" res_position=\"216,188\" res_position_relative=\"216,188\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("td_", 10)).append("\" res_name=\"").append(resList("td_", 10)).append("\" ambient_mode=\"0\" res_position=\"274,188\" res_position_relative=\"274,188\" value_type=\"62\" unused_data_type=\"0\" />\n");
        // AOD
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"72,190\" res_position_relative=\"72,190\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"134,190\" res_position_relative=\"134,190\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aColon).append("\" res_name=\"").append(aColon).append("\" ambient_mode=\"1\" res_position=\"196,190\" res_position_relative=\"196,190\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"216,190\" res_position_relative=\"216,190\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"278,190\" res_position_relative=\"278,190\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // 9 fixed WIDGET jumps
        sb.append("  <element label=\"WIDGET\" index=\"3\">\n");
        sb.append(widgetFixed(0, 80, 62, 250, 72, 21, hit));   // 天气
        sb.append(widgetFixed(1, 78, 184, 254, 92, 30, hit));  // 时钟 -> 计时器
        sb.append(widgetFixed(2, 68, 286, 78, 52, 11, hit));   // 心率
        sb.append(widgetFixed(3, 166, 286, 78, 52, 10, hit));  // 步数
        sb.append(widgetFixed(4, 264, 286, 78, 52, 12, hit));  // 热量
        sb.append(widgetFixed(5, 76, 350, 48, 44, 28, hit));   // 闹钟
        sb.append(widgetFixed(6, 146, 350, 48, 44, 27, hit));  // 支付宝
        sb.append(widgetFixed(7, 216, 350, 48, 44, 25, hit));  // 睡眠
        sb.append(widgetFixed(8, 286, 350, 48, 44, 37, hit));  // 指南针
        sb.append("  </element>\n</watchface>\n");

        writeText(new File(projDir, "watchface/watch_face_config.xml"), sb.toString());
        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
