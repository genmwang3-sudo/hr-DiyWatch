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

public class RollingSecondsGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2;

    // Leica M / Cinema Film Counter / Mechanical Odometer palette
    static final Color PURE_BLACK = Color.BLACK;
    static final Color CHASSIS_BG = new Color(0x0E, 0x10, 0x15);
    static final Color CHASSIS_BORDER = new Color(0x25, 0x29, 0x33);
    static final Color TRACK_DARK = new Color(0x22, 0x26, 0x30);
    static final Color IVORY = new Color(0xF4, 0xF0, 0xE8);
    static final Color SILVER_MID = new Color(0xC2, 0xC8, 0xD4);
    static final Color TITAN_DIM = new Color(0x70, 0x77, 0x86);
    static final Color LABEL_GRAY = new Color(0x88, 0x90, 0x9E);

    static final Color LEICA_RED = new Color(0xE8, 0x3E, 0x30);
    static final Color AMBER_BRIGHT = new Color(0xFF, 0x92, 0x33);
    static final Color AMBER_FRAME = new Color(0xFF, 0x7D, 0x22);
    static final Color AMBER_AOD = new Color(0xD9, 0x6A, 0x1C);
    static final Color AMBER_AOD_DIM = new Color(0x7A, 0x3D, 0x14);
    static final Color AOD_WIRE = new Color(0x4E, 0x2A, 0x12);
    static final Color AOD_DATE = new Color(0x9A, 0x8B, 0x7E);

    static final Color GREEN_OK = new Color(0x5C, 0xE6, 0x69);
    static final Color HR_CORAL = new Color(0xFF, 0x45, 0x55);
    static final Color STEP_BLUE = new Color(0x4D, 0xA6, 0xFF);
    static final Color KCAL_AMBER = new Color(0xFF, 0x8A, 0x2B);
    static final Color SUN_YELLOW = new Color(0xFF, 0xD4, 0x3B);
    static final Color MOON_BLUE = new Color(0xC8, 0xDC, 0xFF);
    static final Color ICE_BLUE = new Color(0x38, 0xBD, 0xF8);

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

    // Soft sculpted rounded display digits built from real Calibri Bold GlyphVector outlines.
    // Scaled uniformly from reference "0" height so all digits 0..9 share identical cap/baseline.
    static BufferedImage renderRoundedDigit(int d, int w, int h, float aspectX, float roundStroke, Color topColor, Color botColor, boolean hollowDouble) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        Font base = fontDisplayRound.deriveFont(Font.BOLD, 140f);
        java.awt.font.FontRenderContext frc = g.getFontRenderContext();
        Rectangle2D refB = base.createGlyphVector(frc, "0").getOutline().getBounds2D();

        float pad = roundStroke * 0.72f + 2.5f;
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

        if (hollowDouble) {
            // Double-wall hollow outline for AOD (low pixel count, refined architectural feel)
            g.setColor(botColor);
            g.setStroke(new BasicStroke(roundStroke + 1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(s);
            g.setComposite(AlphaComposite.Clear);
            g.setStroke(new BasicStroke(Math.max(1.2f, roundStroke - 0.9f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(s);
            g.setComposite(AlphaComposite.SrcOver);
            g.setColor(topColor);
            g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(s);
        } else {
            Paint paint = topColor.equals(botColor)
                ? topColor
                : new GradientPaint(0, pad, topColor, 0, h - pad, botColor);
            g.setPaint(paint);
            g.fill(s);
            if (roundStroke > 0.15f) {
                g.setStroke(new BasicStroke(roundStroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(s);
            }
        }
        g.dispose();
        return img;
    }

    static BufferedImage renderWeekBadge(String text) {
        BufferedImage img = blank(54, 26, true);
        Graphics2D g = g2(img);
        g.setColor(LEICA_RED);
        g.fill(new RoundRectangle2D.Float(1, 1, 52, 24, 8, 8));
        g.setColor(new Color(0xFF, 0x7A, 0x6E, 100));
        g.setStroke(new BasicStroke(0.9f));
        g.draw(new RoundRectangle2D.Float(1.5f, 1.5f, 51, 23, 8, 8));
        drawCenteredText(g, text, fontCnBold.deriveFont(Font.BOLD, 15.5f), Color.WHITE, 27, 13.5f);
        g.dispose();
        return img;
    }

    static BufferedImage renderWeatherIcon(int idx) {
        BufferedImage img = blank(32, 32, true);
        Graphics2D g = g2(img);
        boolean night = (idx == 1 || idx == 2 || idx == 15 || idx == 20 || idx == 27);
        boolean sunny = (idx == 0 || idx == 3 || idx == 4 || idx == 26);
        boolean cloud = (idx >= 5 && idx <= 8) || idx == 16 || idx == 17 || idx == 18 || idx == 23 || idx == 24 || idx == 25;
        boolean rain = (idx >= 9 && idx <= 14) || idx == 21 || idx == 22;
        boolean snow = (idx == 19 || idx == 20 || idx == 21 || idx == 22);
        boolean thunder = (idx == 11 || idx == 12);

        if (sunny || idx == 5 || idx == 6) {
            float sx = sunny ? 16f : 12f, sy = sunny ? 16f : 11.5f, sr = sunny ? 6.5f : 4.8f;
            g.setColor(SUN_YELLOW);
            g.fill(new Ellipse2D.Double(sx - sr, sy - sr, sr * 2, sr * 2));
            g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(i * 45);
                g.draw(new Line2D.Double(sx + Math.cos(a) * (sr + 2.4), sy + Math.sin(a) * (sr + 2.4), sx + Math.cos(a) * (sr + 5.0), sy + Math.sin(a) * (sr + 5.0)));
            }
        } else if (night && !rain && !snow) {
            Area m = new Area(new Ellipse2D.Double(9, 8, 15, 15));
            m.subtract(new Area(new Ellipse2D.Double(14, 5, 15, 15)));
            g.setColor(MOON_BLUE);
            g.fill(m);
        }
        if (cloud || rain || snow || thunder) {
            float cy = (rain || snow || thunder) ? 14f : 18f;
            g.setColor(new Color(0xE6, 0xEC, 0xF5));
            g.fill(new Ellipse2D.Double(6, cy - 3, 11, 10));
            g.fill(new Ellipse2D.Double(11.5, cy - 7, 11.5, 11.5));
            g.fill(new Ellipse2D.Double(18, cy - 2, 9, 9));
            g.fill(new RoundRectangle2D.Float(9, cy + 1.5f, 16, 6f, 3.5f, 3.5f));
        }
        if (rain) {
            g.setColor(ICE_BLUE);
            g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(11, 23, 9, 28));
            g.draw(new Line2D.Double(17, 23, 15, 28));
            g.draw(new Line2D.Double(23, 23, 21, 28));
        }
        if (snow) {
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(10, 23, 3.0, 3.0));
            g.fill(new Ellipse2D.Double(16, 25, 3.0, 3.0));
            g.fill(new Ellipse2D.Double(22, 23, 3.0, 3.0));
        }
        if (thunder) {
            g.setColor(SUN_YELLOW);
            GeneralPath z = new GeneralPath();
            z.moveTo(17, 20); z.lineTo(13, 25.5); z.lineTo(16.8, 25.5); z.lineTo(14.5, 31); z.lineTo(20.5, 24); z.lineTo(16.8, 24); z.closePath();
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

    static void drawWalkIcon(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx + 0.5 * s, cy - 9.8 * s, 4.4 * s, 4.4 * s));
        g.setStroke(new BasicStroke(2.3f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx + 0.9 * s, cy - 4.0 * s, cx - 1.0 * s, cy + 1.6 * s));
        g.draw(new Line2D.Double(cx + 0.5 * s, cy - 2.9 * s, cx + 4.8 * s, cy + 0.3 * s));
        g.draw(new Line2D.Double(cx + 0.4 * s, cy - 2.9 * s, cx - 3.9 * s, cy + 0.2 * s));
        g.draw(new Line2D.Double(cx - 1.0 * s, cy + 1.6 * s, cx + 3.6 * s, cy + 7.8 * s));
        g.draw(new Line2D.Double(cx - 1.0 * s, cy + 1.6 * s, cx - 4.2 * s, cy + 8.0 * s));
    }

    static void drawFlame(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        GeneralPath p = new GeneralPath();
        p.moveTo(cx, cy + 7.5f * s);
        p.curveTo(cx - 6.0f * s, cy + 6.0f * s, cx - 6.0f * s, cy - 0.5f * s, cx - 2.1f * s, cy - 4.2f * s);
        p.curveTo(cx - 1.5f * s, cy - 1.5f * s, cx - 0.3f * s, cy - 1.0f * s, cx + 0.5f * s, cy - 7.3f * s);
        p.curveTo(cx + 5.2f * s, cy - 2.8f * s, cx + 6.2f * s, cy + 5.0f * s, cx, cy + 7.5f * s);
        p.closePath();
        g.fill(p);
    }

    static void drawBatteryGlyph(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new RoundRectangle2D.Float(cx - 8.5f, cy - 4.2f, 15.0f, 8.4f, 2.2f, 2.2f));
        g.fill(new RoundRectangle2D.Float(cx + 7.2f, cy - 2.0f, 2.0f, 4.0f, 0.8f, 0.8f));
        g.fill(new RoundRectangle2D.Float(cx - 6.5f, cy - 2.3f, 8.8f, 4.6f, 1.2f, 1.2f));
    }

    static void drawPointerTriangle(Graphics2D g, float x, float y, boolean pointingRight, Color color) {
        GeneralPath p = new GeneralPath();
        if (pointingRight) {
            p.moveTo(x, y - 5.0f);
            p.lineTo(x + 5.5f, y);
            p.lineTo(x, y + 5.0f);
        } else {
            p.moveTo(x, y - 5.0f);
            p.lineTo(x - 5.5f, y);
            p.lineTo(x, y + 5.0f);
        }
        p.closePath();
        g.setColor(color);
        g.fill(p);
    }

    static BufferedImage renderActiveBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // 1. Subtle 35mm cinema film sprocket perforations on left & right rails (inside Fit 6 bezel)
        g.setColor(new Color(0x16, 0x18, 0x1F));
        for (int y = 96; y <= 440; y += 26) {
            g.fill(new RoundRectangle2D.Float(14, y, 7, 13, 2.5f, 2.5f));
            g.fill(new RoundRectangle2D.Float(389, y, 7, 13, 2.5f, 2.5f));
        }

        // 2. Top status bar hairline + battery progress track
        g.setColor(new Color(0x23, 0x27, 0x31));
        g.fillRect(36, 70, 338, 1);
        g.setColor(TRACK_DARK);
        g.fill(new RoundRectangle2D.Float(292, 51, 78, 5, 5, 5));
        drawBatteryGlyph(g, 300, 38, GREEN_OK);

        // 3. Left cabin: Stacked HH / MM recessed chassis (36,88,200,244)
        g.setColor(CHASSIS_BG);
        g.fill(new RoundRectangle2D.Float(36, 88, 200, 244, 22, 22));
        g.setColor(CHASSIS_BORDER);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new RoundRectangle2D.Float(36, 88, 200, 244, 22, 22));

        // Subtle horizontal mechanical split groove between HH and MM with Leica red dot
        g.setColor(new Color(0x1E, 0x22, 0x2B));
        g.fillRect(50, 207, 172, 2);
        g.setColor(LEICA_RED);
        g.fill(new Ellipse2D.Double(133, 205, 6, 6));

        // Micro subtle frame labels on left cabin
        drawCenteredText(g, "HR", fontNumBold.deriveFont(Font.BOLD, 9.0f), new Color(0x55, 0x5D, 0x6B), 221, 99);
        drawCenteredText(g, "MIN", fontNumBold.deriveFont(Font.BOLD, 9.0f), new Color(0x55, 0x5D, 0x6B), 219, 217);

        // 4. Right cabin: Cylindrical Rolling Seconds Drum (250,88,124,244)
        RoundRectangle2D drumBox = new RoundRectangle2D.Float(250, 88, 124, 244, 22, 22);
        // Cylindrical metallic shading (dark top/bottom curvature, subtly brighter center-lower reading band)
        GradientPaint drumGrad = new GradientPaint(
            250, 88, new Color(0x09, 0x0A, 0x0D),
            250, 210, new Color(0x18, 0x1B, 0x23),
            false
        );
        g.setPaint(drumGrad);
        g.fill(drumBox);
        // Darken very bottom under active window
        Shape oldClip = g.getClip();
        g.setClip(drumBox);
        GradientPaint botShade = new GradientPaint(
            250, 290, new Color(0, 0, 0, 0),
            250, 332, new Color(0, 0, 0, 210)
        );
        g.setPaint(botShade);
        g.fillRect(250, 290, 124, 44);
        // Subtle vertical side bevel glints for drum curvature
        g.setPaint(new GradientPaint(250, 0, new Color(255, 255, 255, 28), 266, 0, new Color(255, 255, 255, 0)));
        g.fillRect(250, 88, 16, 244);
        g.setPaint(new GradientPaint(358, 0, new Color(255, 255, 255, 0), 374, 0, new Color(255, 255, 255, 24)));
        g.fillRect(358, 88, 16, 244);
        // Row separator grooves between T-2, T-1, and NOW
        g.setColor(new Color(0x23, 0x28, 0x33));
        g.fillRect(262, 152, 100, 1);
        g.fillRect(262, 210, 100, 1);
        g.setClip(oldClip);

        // Outer drum rim
        g.setColor(new Color(0x2E, 0x33, 0x40));
        g.setStroke(new BasicStroke(1.3f));
        g.draw(drumBox);

        // Drum micro title + subtle side ruler ticks
        drawCenteredText(g, "SEC", fontNumBold.deriveFont(Font.BOLD, 10f), AMBER_BRIGHT, 312, 101);
        g.setColor(new Color(0x3A, 0x40, 0x4F));
        g.setStroke(new BasicStroke(1.0f));
        for (int y = 116; y <= 204; y += 8) {
            g.draw(new Line2D.Double(255, y, 259, y));
            g.draw(new Line2D.Double(365, y, 369, y));
        }

        // Active bottom magnifier window frame (255,212,114,92)
        RoundRectangle2D winBox = new RoundRectangle2D.Float(255, 212, 114, 92, 14, 14);
        g.setColor(new Color(0x1C, 0x15, 0x10));
        g.fill(winBox);
        // Subtle top glass sheen inside aperture
        g.setPaint(new GradientPaint(255, 212, new Color(0xFF, 0xB8, 0x6C, 30), 255, 252, new Color(0xFF, 0xB8, 0x6C, 0)));
        g.fill(new RoundRectangle2D.Float(256, 213, 112, 42, 12, 12));
        // Double border highlight (amber inner + red corner pointers)
        g.setColor(AMBER_FRAME);
        g.setStroke(new BasicStroke(1.8f));
        g.draw(winBox);
        drawPointerTriangle(g, 255, 258, true, LEICA_RED);
        drawPointerTriangle(g, 369, 258, false, LEICA_RED);

        // Subtle footer caption inside drum base
        drawCenteredText(g, "35MM · 60F", fontNumBold.deriveFont(Font.BOLD, 9.5f), LABEL_GRAY, 312, 318);

        // 5. Bottom 3 Telemetry Cabins (y = 358..466)
        int[] cardXs = {34, 151, 268};
        for (int cx : cardXs) {
            g.setColor(CHASSIS_BG);
            g.fill(new RoundRectangle2D.Float(cx, 358, 108, 108, 18, 18));
            g.setColor(CHASSIS_BORDER);
            g.setStroke(new BasicStroke(1.1f));
            g.draw(new RoundRectangle2D.Float(cx, 358, 108, 108, 18, 18));
        }

        // Card 1: Heart Rate (centered around x=88)
        drawHeart(g, 67, 381, 8.2f, HR_CORAL);
        drawCenteredText(g, "心率", fontCnReg.deriveFont(Font.PLAIN, 12.5f), LABEL_GRAY, 99, 381);
        drawCenteredText(g, "BPM", fontNumBold.deriveFont(Font.BOLD, 10f), new Color(0x64, 0x6B, 0x78), 88, 444);

        // Card 2: Steps + progress track (centered around x=205)
        drawWalkIcon(g, 184, 381, 0.90f, STEP_BLUE);
        drawCenteredText(g, "步数", fontCnReg.deriveFont(Font.PLAIN, 12.5f), LABEL_GRAY, 217, 381);
        g.setColor(TRACK_DARK);
        g.fill(new RoundRectangle2D.Float(167, 444, 76, 5, 5, 5));

        // Card 3: Calories + progress track (centered around x=322)
        drawFlame(g, 301, 381, 0.95f, KCAL_AMBER);
        drawCenteredText(g, "热量", fontCnReg.deriveFont(Font.PLAIN, 12.5f), LABEL_GRAY, 333, 381);
        g.setColor(TRACK_DARK);
        g.fill(new RoundRectangle2D.Float(284, 444, 76, 5, 5, 5));

        g.dispose();
        return img;
    }

    static BufferedImage renderAodBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // Minimal dim wireframe of the rolling drum & magnifier slot (very low pixel count)
        g.setColor(AOD_WIRE);
        g.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new RoundRectangle2D.Float(250, 88, 124, 244, 22, 22));
        drawCenteredText(g, "SEC", fontNumBold.deriveFont(Font.BOLD, 10f), AMBER_AOD_DIM, 312, 103);
        g.setColor(AMBER_AOD_DIM);
        g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new RoundRectangle2D.Float(256, 212, 112, 92, 14, 14));
        drawPointerTriangle(g, 256, 258, true, AMBER_AOD_DIM);
        drawPointerTriangle(g, 368, 258, false, AMBER_AOD_DIM);

        g.setColor(AOD_WIRE);
        g.fillRect(52, 207, 170, 1);

        g.dispose();
        return img;
    }

    static BufferedImage renderPreviewActive(BufferedImage bg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Top bar sample values
        g.drawImage(renderWeekBadge("周日"), 38, 26, null);
        drawCenteredText(g, "12-27", fontNumBold.deriveFont(Font.BOLD, 17f), IVORY, 128, 39);
        g.drawImage(renderWeatherIcon(0), 176, 24, null);
        drawCenteredText(g, "16°", fontNumBold.deriveFont(Font.BOLD, 21f), IVORY, 232, 39);
        drawCenteredText(g, "84%", fontNumBold.deriveFont(Font.BOLD, 19f), IVORY, 344, 38);
        g.setColor(GREEN_OK);
        g.fill(new RoundRectangle2D.Float(292, 51, 65, 5, 5, 5));

        // Left cabin hero HH / MM (10 / 09)
        g.drawImage(renderRoundedDigit(1, 86, 100, 0.90f, 3.2f, Color.WHITE, IVORY, false), 46, 100, null);
        g.drawImage(renderRoundedDigit(0, 86, 100, 0.90f, 3.2f, Color.WHITE, IVORY, false), 138, 100, null);
        g.drawImage(renderRoundedDigit(0, 86, 100, 0.90f, 3.2f, Color.WHITE, IVORY, false), 46, 216, null);
        g.drawImage(renderRoundedDigit(9, 86, 100, 0.90f, 3.2f, Color.WHITE, IVORY, false), 138, 216, null);

        // Right drum rolling seconds sample: T-2=35, T-1=36, NOW=37 (tightened optical kerning)
        g.drawImage(renderRoundedDigit(3, 30, 34, 0.90f, 0.8f, TITAN_DIM, TITAN_DIM, false), 284, 113, null);
        g.drawImage(renderRoundedDigit(5, 30, 34, 0.90f, 0.8f, TITAN_DIM, TITAN_DIM, false), 310, 113, null);

        g.drawImage(renderRoundedDigit(3, 38, 48, 0.90f, 1.2f, SILVER_MID, SILVER_MID, false), 276, 157, null);
        g.drawImage(renderRoundedDigit(6, 38, 48, 0.90f, 1.2f, SILVER_MID, SILVER_MID, false), 310, 157, null);

        g.drawImage(renderRoundedDigit(3, 44, 64, 0.90f, 2.0f, new Color(0xFF, 0xC6, 0x7A), AMBER_BRIGHT, false), 268, 226, null);
        g.drawImage(renderRoundedDigit(7, 44, 64, 0.90f, 2.0f, new Color(0xFF, 0xC6, 0x7A), AMBER_BRIGHT, false), 312, 226, null);

        // Bottom 3 telemetry cabins
        drawCenteredText(g, "76", fontNumBold.deriveFont(Font.BOLD, 28f), IVORY, 88, 412);
        drawCenteredText(g, "8420", fontNumBold.deriveFont(Font.BOLD, 24f), IVORY, 205, 412);
        g.setColor(STEP_BLUE);
        g.fill(new RoundRectangle2D.Float(167, 444, 58, 5, 5, 5));
        drawCenteredText(g, "386", fontNumBold.deriveFont(Font.BOLD, 26f), IVORY, 322, 412);
        g.setColor(KCAL_AMBER);
        g.fill(new RoundRectangle2D.Float(284, 444, 46, 5, 5, 5));

        g.dispose();
        return p;
    }

    static BufferedImage renderPreviewAod(BufferedImage aodBg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(aodBg, 0, 0, null);
        g.drawImage(renderRoundedDigit(1, 86, 100, 0.90f, 2.4f, AMBER_AOD, AMBER_AOD_DIM, true), 46, 100, null);
        g.drawImage(renderRoundedDigit(0, 86, 100, 0.90f, 2.4f, AMBER_AOD, AMBER_AOD_DIM, true), 138, 100, null);
        g.drawImage(renderRoundedDigit(0, 86, 100, 0.90f, 2.4f, AMBER_AOD, AMBER_AOD_DIM, true), 46, 216, null);
        g.drawImage(renderRoundedDigit(9, 86, 100, 0.90f, 2.4f, AMBER_AOD, AMBER_AOD_DIM, true), 138, 216, null);
        drawCenteredText(g, "周日 12-27", fontCnLight.deriveFont(Font.PLAIN, 18f), AOD_DATE, CX, 376);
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

        // Hero HH / MM sculpted digits (86x100)
        for (int i = 0; i < 10; i++) {
            saveRes("hh_" + i, renderRoundedDigit(i, 86, 100, 0.90f, 3.2f, Color.WHITE, IVORY, false));
        }
        // Rolling seconds drum digits: T-2 (30x34), T-1 (38x48), NOW (44x64)
        for (int i = 0; i < 10; i++) {
            saveRes("s2_" + i, renderRoundedDigit(i, 30, 34, 0.90f, 0.8f, TITAN_DIM, TITAN_DIM, false));
            saveRes("s1_" + i, renderRoundedDigit(i, 38, 48, 0.90f, 1.2f, SILVER_MID, SILVER_MID, false));
            saveRes("s0_" + i, renderRoundedDigit(i, 44, 64, 0.90f, 2.0f, new Color(0xFF, 0xC6, 0x7A), AMBER_BRIGHT, false));
        }
        // AOD double-wall hollow sculpted digits (86x100)
        for (int i = 0; i < 10; i++) {
            saveRes("ah_" + i, renderRoundedDigit(i, 86, 100, 0.90f, 2.4f, AMBER_AOD, AMBER_AOD_DIM, true));
        }

        // Top bar weekday badges + month/day
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        for (int i = 0; i < 7; i++) saveRes("wk_" + i, renderWeekBadge(weeks[i]));
        Font dtFont = fontNumBold.deriveFont(Font.BOLD, 17f);
        for (int i = 0; i < 12; i++) saveRes("mon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), dtFont, IVORY, 26, 26));
        String dtDash = saveRes("dt_dash", renderTextSprite("-", dtFont, LABEL_GRAY, 10, 26));
        for (int i = 0; i < 10; i++) saveRes("dd_" + i, renderTextSprite(String.valueOf(i), dtFont, IVORY, 12, 26));

        // AOD date row
        for (int i = 0; i < 7; i++) saveRes("awk_" + i, renderTextSprite(weeks[i], fontCnLight.deriveFont(Font.PLAIN, 18f), AOD_DATE, 44, 26));
        for (int i = 0; i < 12; i++) saveRes("amon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), fontNumLight.deriveFont(Font.PLAIN, 18f), AOD_DATE, 26, 26));
        String aDash = saveRes("adt_dash", renderTextSprite("-", fontNumLight.deriveFont(Font.PLAIN, 18f), AOD_DATE, 10, 26));
        for (int i = 0; i < 10; i++) saveRes("add_" + i, renderTextSprite(String.valueOf(i), fontNumLight.deriveFont(Font.PLAIN, 18f), AOD_DATE, 12, 26));

        // Weather 28-state + temperature (21px)
        for (int i = 0; i < 28; i++) saveRes("wea_" + i, renderWeatherIcon(i));
        Font tpFont = fontNumBold.deriveFont(Font.BOLD, 21f);
        for (int i = 0; i < 10; i++) saveRes("tp_" + i, renderTextSprite(String.valueOf(i), tpFont, IVORY, 14, 26));
        String tpMinus = saveRes("tp_minus", renderTextSprite("-", tpFont, IVORY, 9, 26));
        String tpDef = saveRes("tp_def", renderTextSprite("-", tpFont, IVORY, 12, 26));
        String tpDeg = saveRes("tp_deg", renderTextSprite("°", tpFont, IVORY, 11, 26));

        // Battery (19px)
        Font batFont = fontNumBold.deriveFont(Font.BOLD, 19f);
        for (int i = 0; i < 10; i++) saveRes("bat_" + i, renderTextSprite(String.valueOf(i), batFont, IVORY, 12, 24));
        String batPct = saveRes("bat_pct", renderTextSprite("%", fontNumSemi.deriveFont(Font.PLAIN, 15f), LABEL_GRAY, 16, 24));

        // Bottom card numeric sprites
        Font hrFont = fontNumBold.deriveFont(Font.BOLD, 28f);
        for (int i = 0; i < 10; i++) saveRes("hr_" + i, renderTextSprite(String.valueOf(i), hrFont, IVORY, 17, 34));
        String hrDef = saveRes("hr_def", renderTextSprite("-", hrFont, IVORY, 15, 34));

        Font stFont = fontNumBold.deriveFont(Font.BOLD, 24f);
        for (int i = 0; i < 10; i++) saveRes("st_" + i, renderTextSprite(String.valueOf(i), stFont, IVORY, 15, 30));

        Font kcFont = fontNumBold.deriveFont(Font.BOLD, 26f);
        for (int i = 0; i < 10; i++) saveRes("kc_" + i, renderTextSprite(String.valueOf(i), kcFont, IVORY, 16, 32));

        // Tiny transparent hitbox sprite for fixed WIDGET jumps
        String hit = saveRes("hit", blank(8, 8, true));

        BufferedImage prevActive = renderPreviewActive(activeBg);
        BufferedImage prevAod = renderPreviewAod(aodBg);
        System.out.printf(Locale.ROOT, "RollingSeconds AOD non-black pixel ratio: %.2f%% (limit < 10%%)%n", calcNonBlackRatio(prevAod));

        savePngScaled(prevActive, 205, 251, new File(previewDir, "res.png"));
        saveJpeg(prevActive, 820, 1004, new File(previewDir, "cover.jpg"), 0.88f);
        saveJpeg(prevActive, 410, 502, new File(previewDir, "icon.jpg"), 0.88f);
        saveJpeg(prevAod, 820, 1004, new File(previewDir, "aod.jpg"), 0.88f);
        if (verifyActiveOut != null) { verifyActiveOut.getParentFile().mkdirs(); ImageIO.write(prevActive, "PNG", verifyActiveOut); }
        if (verifyAodOut != null) { verifyAodOut.getParentFile().mkdirs(); ImageIO.write(prevAod, "PNG", verifyAodOut); }

        String descXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Rolling Seconds</title>\n" +
            "  <title-cn>机械滚筒秒表</title-cn>\n" +
            "  <author>Meraki</author>\n" +
            "  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <version>1.0.0</version>\n" +
            "  <briefInfo>徕卡电影胶片与机械里程表美学：右侧三行滚动秒筒联动官方枚举前两秒(246/247)、前一秒(244/245)与当前秒(63/64)，搭配圆润雕塑数字与极简琥珀线框 AOD。</briefInfo>\n" +
            "  <font>Default</font>\n" +
            "  <font-cn>默认</font-cn>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "description.xml"), descXml);

        String infoXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Rolling Seconds</title>\n" +
            "  <title-cn>机械滚筒秒表</title-cn>\n" +
            "  <version>1.0.0</version>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"机械滚筒秒表\"},\"en\":{\"title\":\"Rolling Seconds\"}}</extra>\n" +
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
        // Top-left weekday badge (52) + month (51) + - + day (70/71)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wk_", 7)).append("\" res_name=\"").append(resList("wk_", 7)).append("\" ambient_mode=\"0\" res_position=\"38,26\" res_position_relative=\"38,26\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mon_", 12)).append("\" res_name=\"").append(resList("mon_", 12)).append("\" ambient_mode=\"0\" res_position=\"98,26\" res_position_relative=\"98,26\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(dtDash).append("\" res_name=\"").append(dtDash).append("\" ambient_mode=\"0\" res_position=\"124,26\" res_position_relative=\"124,26\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"134,26\" res_position_relative=\"134,26\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"146,26\" res_position_relative=\"146,26\" value_type=\"71\" unused_data_type=\"0\" />\n");

        // Top-center weather (248) + temp (4) + °
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wea_", 28)).append("\" res_name=\"").append(resList("wea_", 28)).append("\" ambient_mode=\"0\" res_position=\"176,24\" res_position_relative=\"176,24\" value_type=\"248\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("tp_", 10)).append("\" res_name=\"").append(resList("tp_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"248,26\" res_position_relative=\"248,26\" value_type=\"4\" unused_data_type=\"0\" res_sign=\"").append(tpMinus).append("\" res_default=\"").append(tpDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(tpDeg).append("\" res_name=\"").append(tpDeg).append("\" ambient_mode=\"0\" res_position=\"249,26\" res_position_relative=\"249,26\" />\n");

        // Top-right battery (9) + % + LINE_RES(163)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("bat_", 10)).append("\" res_name=\"").append(resList("bat_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"353,26\" res_position_relative=\"353,26\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(batPct).append("\" res_name=\"").append(batPct).append("\" ambient_mode=\"0\" res_position=\"354,26\" res_position_relative=\"354,26\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"LINE_RES\" ambient_mode=\"0\" res_name=\"\" res_primary=\"\" rect=\"292,51,78,5\" rect_relative=\"292,51,78,5\" line_color=\"#FF5CE669\" line_direction=\"0\" cap_type=\"round\" has_cap_type=\"1\" value_type=\"163\" unused_data_type=\"0\" />\n");

        // Bottom 3 cabins: HR (2), Steps (0 + 161), Calories (1 + 158)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("hr_", 10)).append("\" res_name=\"").append(resList("hr_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"88,412\" res_position_relative=\"88,412\" value_type=\"2\" unused_data_type=\"0\" res_default=\"").append(hrDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("st_", 10)).append("\" res_name=\"").append(resList("st_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"205,412\" res_position_relative=\"205,412\" value_type=\"0\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"LINE_RES\" ambient_mode=\"0\" res_name=\"\" res_primary=\"\" rect=\"167,444,76,5\" rect_relative=\"167,444,76,5\" line_color=\"#FF4DA6FF\" line_direction=\"0\" cap_type=\"round\" has_cap_type=\"1\" value_type=\"161\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("kc_", 10)).append("\" res_name=\"").append(resList("kc_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"322,412\" res_position_relative=\"322,412\" value_type=\"1\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"LINE_RES\" ambient_mode=\"0\" res_name=\"\" res_primary=\"\" rect=\"284,444,76,5\" rect_relative=\"284,444,76,5\" line_color=\"#FFFF8A2B\" line_direction=\"0\" cap_type=\"round\" has_cap_type=\"1\" value_type=\"158\" unused_data_type=\"0\" />\n");

        // AOD date row (centered horizontally across full 410px canvas, no seconds)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("awk_", 7)).append("\" res_name=\"").append(resList("awk_", 7)).append("\" ambient_mode=\"1\" res_position=\"153,363\" res_position_relative=\"153,363\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("amon_", 12)).append("\" res_name=\"").append(resList("amon_", 12)).append("\" ambient_mode=\"1\" res_position=\"199,363\" res_position_relative=\"199,363\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aDash).append("\" res_name=\"").append(aDash).append("\" ambient_mode=\"1\" res_position=\"225,363\" res_position_relative=\"225,363\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"235,363\" res_position_relative=\"235,363\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"247,363\" res_position_relative=\"247,363\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // TIME: Active HH/MM + 3-row rolling seconds drum (246/247 -> 244/245 -> 63/64), AOD HH/MM (NO seconds!)
        int ti = 0;
        sb.append("  <element label=\"TIME\" index=\"2\">\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hh_", 10)).append("\" res_name=\"").append(resList("hh_", 10)).append("\" ambient_mode=\"0\" res_position=\"46,100\" res_position_relative=\"46,100\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hh_", 10)).append("\" res_name=\"").append(resList("hh_", 10)).append("\" ambient_mode=\"0\" res_position=\"138,100\" res_position_relative=\"138,100\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hh_", 10)).append("\" res_name=\"").append(resList("hh_", 10)).append("\" ambient_mode=\"0\" res_position=\"46,216\" res_position_relative=\"46,216\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hh_", 10)).append("\" res_name=\"").append(resList("hh_", 10)).append("\" ambient_mode=\"0\" res_position=\"138,216\" res_position_relative=\"138,216\" value_type=\"62\" unused_data_type=\"0\" />\n");
        // Row 1: prev-2s (246 high, 247 low)
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("s2_", 10)).append("\" res_name=\"").append(resList("s2_", 10)).append("\" ambient_mode=\"0\" res_position=\"284,113\" res_position_relative=\"284,113\" value_type=\"246\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("s2_", 10)).append("\" res_name=\"").append(resList("s2_", 10)).append("\" ambient_mode=\"0\" res_position=\"310,113\" res_position_relative=\"310,113\" value_type=\"247\" unused_data_type=\"0\" />\n");
        // Row 2: prev-1s (244 high, 245 low)
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("s1_", 10)).append("\" res_name=\"").append(resList("s1_", 10)).append("\" ambient_mode=\"0\" res_position=\"276,157\" res_position_relative=\"276,157\" value_type=\"244\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("s1_", 10)).append("\" res_name=\"").append(resList("s1_", 10)).append("\" ambient_mode=\"0\" res_position=\"310,157\" res_position_relative=\"310,157\" value_type=\"245\" unused_data_type=\"0\" />\n");
        // Row 3: current-s (63 high, 64 low)
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("s0_", 10)).append("\" res_name=\"").append(resList("s0_", 10)).append("\" ambient_mode=\"0\" res_position=\"268,226\" res_position_relative=\"268,226\" value_type=\"63\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("s0_", 10)).append("\" res_name=\"").append(resList("s0_", 10)).append("\" ambient_mode=\"0\" res_position=\"312,226\" res_position_relative=\"312,226\" value_type=\"64\" unused_data_type=\"0\" />\n");
        // AOD HH/MM (NO seconds!)
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ah_", 10)).append("\" res_name=\"").append(resList("ah_", 10)).append("\" ambient_mode=\"1\" res_position=\"46,100\" res_position_relative=\"46,100\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ah_", 10)).append("\" res_name=\"").append(resList("ah_", 10)).append("\" ambient_mode=\"1\" res_position=\"138,100\" res_position_relative=\"138,100\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ah_", 10)).append("\" res_name=\"").append(resList("ah_", 10)).append("\" ambient_mode=\"1\" res_position=\"46,216\" res_position_relative=\"46,216\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ah_", 10)).append("\" res_name=\"").append(resList("ah_", 10)).append("\" ambient_mode=\"1\" res_position=\"138,216\" res_position_relative=\"138,216\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // WIDGET: 7 fixed click-to-jump shortcuts
        sb.append("  <element label=\"WIDGET\" index=\"3\">\n");
        sb.append(widgetFixed(0, 34, 20, 132, 48, 28, hit));    // 日期 -> 闹钟
        sb.append(widgetFixed(1, 172, 20, 96, 48, 21, hit));    // 天气
        sb.append(widgetFixed(2, 36, 88, 200, 244, 30, hit));   // 时分 -> 计时器
        sb.append(widgetFixed(3, 250, 88, 124, 244, 29, hit));  // 滚筒秒表 -> 秒表
        sb.append(widgetFixed(4, 34, 358, 108, 108, 11, hit));  // 心率
        sb.append(widgetFixed(5, 151, 358, 108, 108, 10, hit)); // 步数
        sb.append(widgetFixed(6, 268, 358, 108, 108, 12, hit)); // 热量
        sb.append("  </element>\n</watchface>\n");

        writeText(new File(projDir, "watchface/watch_face_config.xml"), sb.toString());
        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
