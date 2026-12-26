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

public class AllInOneGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2; // 205

    // Palette matching "实用超全功能" (Active + AOD)
    static final Color PURE_BLACK = Color.BLACK;
    static final Color PURE_WHITE = new Color(0xFF, 0xFF, 0xFF);
    static final Color SOFT_WHITE = new Color(0xD8, 0xDA, 0xDC);
    static final Color AOD_WHITE = new Color(0xD4, 0xD6, 0xDB);
    static final Color AOD_DIM = new Color(0xB8, 0xBC, 0xC4);
    static final Color MUTED_GRAY = new Color(0x94, 0x97, 0x9E);
    static final Color LABEL_GRAY = new Color(0xB5, 0xB7, 0xBE);
    static final Color DIVIDER = new Color(0x24, 0x26, 0x2B);

    static final Color RED_PILL = new Color(0xB8, 0x38, 0x34);
    static final Color AOD_RED_PILL = new Color(0x8C, 0x2D, 0x2D);
    static final Color PERIOD_PILL = new Color(0xC8, 0xCA, 0xD0);

    static final Color PURPLE_SLEEP = new Color(0x9D, 0x84, 0xFF);
    static final Color GREEN_BAT = new Color(0x52, 0xD6, 0x74);
    static final Color AMBER_ALARM = new Color(0xF0, 0xA8, 0x40);
    static final Color YELLOW_SUN = new Color(0xFF, 0xD4, 0x3B);
    static final Color RAIN_BLUE = new Color(0x66, 0xB8, 0xFF);
    static final Color ORANGE_HOT = new Color(0xF2, 0x6A, 0x36);
    static final Color SAND_AMBER = new Color(0xD9, 0xA0, 0x48);
    static final Color WIND_CYAN = new Color(0x7E, 0xD6, 0xDF);

    static final Color PILL_BLUE = new Color(0x4A, 0x8F, 0xE2);
    static final Color PILL_RED = new Color(0xD8, 0x5B, 0x5B);
    static final Color PILL_YELLOW = new Color(0xCF, 0xA2, 0x32);
    static final Color PILL_ORANGE = new Color(0xD9, 0x82, 0x36);
    static final Color PILL_GREEN = new Color(0x52, 0xBE, 0x82);

    static final Color TEAL_STRESS = new Color(0x4E, 0xCD, 0xC4);
    static final Color RED_HEART = new Color(0xF0, 0x5A, 0x5A);
    static final Color AMBER_STR = new Color(0xE8, 0xA8, 0x48);
    static final Color GREEN_PHONE = new Color(0x52, 0xC9, 0x78);
    static final Color BLUE_ALIPAY = new Color(0x3E, 0x96, 0xFF);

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

    static BufferedImage renderPillTextSprite(String text, Font font, Color bg, Color fg, int w, int h, float arc) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        g.setColor(bg);
        g.fill(new RoundRectangle2D.Float(1, 2, w - 2, h - 4, arc, arc));
        drawCenteredText(g, text, font, fg, w / 2f, h / 2f);
        g.dispose();
        return img;
    }

    // Icons
    static void drawEnvelopeIcon(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new RoundRectangle2D.Float(cx - 9, cy - 6.5f, 18, 13, 3, 3));
        GeneralPath p = new GeneralPath();
        p.moveTo(cx - 8, cy - 5);
        p.lineTo(cx, cy + 1.5f);
        p.lineTo(cx + 8, cy - 5);
        g.draw(p);
    }

    static void drawAlarmIcon(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(cx - 7.5, cy - 6.5, 15, 15));
        g.draw(new Line2D.Double(cx - 8.5, cy - 6.5, cx - 5.5, cy - 9.0));
        g.draw(new Line2D.Double(cx + 8.5, cy - 6.5, cx + 5.5, cy - 9.0));
        g.draw(new Line2D.Double(cx, cy - 2.5, cx, cy + 1.5));
        g.draw(new Line2D.Double(cx, cy + 1.5, cx + 3.5, cy + 3.5));
    }

    static void drawMoonIcon(Graphics2D g, float cx, float cy, float r, Color color) {
        Area m = new Area(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        m.subtract(new Area(new Ellipse2D.Double(cx - r * 0.15f, cy - r * 1.1f, r * 1.75f, r * 1.75f)));
        g.setColor(color);
        g.fill(m);
    }

    static void drawBatterySmall(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new RoundRectangle2D.Float(cx - 9.5f, cy - 5.0f, 16.5f, 10.0f, 2.5f, 2.5f));
        g.fill(new RoundRectangle2D.Float(cx - 7.2f, cy - 2.8f, 10.0f, 5.6f, 1.5f, 1.5f));
        g.fill(new RoundRectangle2D.Float(cx + 7.5f, cy - 2.2f, 2.2f, 4.4f, 1.0f, 1.0f));
    }

    static void drawStressIcon(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx - 3.5, cy - 8.5, 7, 7));
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx, cy - 0.5, cx, cy + 5.5));
        g.draw(new Line2D.Double(cx - 6.5, cy + 3.0, cx, cy + 0.5));
        g.draw(new Line2D.Double(cx + 6.5, cy + 3.0, cx, cy + 0.5));
        g.draw(new Line2D.Double(cx - 5.5, cy + 8.5, cx, cy + 5.0));
        g.draw(new Line2D.Double(cx + 5.5, cy + 8.5, cx, cy + 5.0));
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

    static void drawDumbbellIcon(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.fill(new RoundRectangle2D.Float(cx - 10, cy - 4.5f, 3.5f, 9, 2, 2));
        g.fill(new RoundRectangle2D.Float(cx - 6, cy - 6.5f, 3.5f, 13, 2, 2));
        g.fill(new Rectangle2D.Float(cx - 2.5f, cy - 1.5f, 5, 3));
        g.fill(new RoundRectangle2D.Float(cx + 2.5f, cy - 6.5f, 3.5f, 13, 2, 2));
        g.fill(new RoundRectangle2D.Float(cx + 6.5f, cy - 4.5f, 3.5f, 9, 2, 2));
    }

    static void drawPhoneIcon(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        AffineTransform old = g.getTransform();
        g.translate(cx, cy);
        g.rotate(Math.toRadians(-35));
        g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(-8, -5, 16, 10, 200, 140, Arc2D.OPEN));
        g.fill(new RoundRectangle2D.Float(-9, -3, 4.5f, 4.5f, 2, 2));
        g.fill(new RoundRectangle2D.Float(4.5f, -3, 4.5f, 4.5f, 2, 2));
        g.setTransform(old);
    }

    static void drawAlipayIcon(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.fill(new RoundRectangle2D.Float(cx - 9, cy - 9, 18, 18, 5, 5));
        drawCenteredText(g, "支", fontCnBold.deriveFont(Font.BOLD, 12f), PURE_WHITE, cx, cy);
    }

    // Weather icons (36x30 ARGB, 28 states s_w0..s_w27)
    static void drawSunSmall(Graphics2D g, float cx, float cy, float r, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 8; i++) {
            double rad = Math.toRadians(i * 45.0);
            g.draw(new Line2D.Double(
                cx + (r + 2.2) * Math.cos(rad), cy + (r + 2.2) * Math.sin(rad),
                cx + (r + 4.8) * Math.cos(rad), cy + (r + 4.8) * Math.sin(rad)
            ));
        }
    }

    static void drawCloudSmall(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        Area c = new Area(new RoundRectangle2D.Float(cx - 10 * s, cy - 1 * s, 20 * s, 9 * s, 9 * s, 9 * s));
        c.add(new Area(new Ellipse2D.Double(cx - 7 * s, cy - 7 * s, 11 * s, 11 * s)));
        c.add(new Area(new Ellipse2D.Double(cx - 1 * s, cy - 5 * s, 8 * s, 8 * s)));
        g.fill(c);
    }

    static void drawRaindropsSmall(Graphics2D g, float cx, float cy, int count) {
        g.setColor(RAIN_BLUE);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        float sp = count >= 4 ? 4.5f : 5.5f;
        float sx = cx - (count - 1) * sp / 2f;
        for (int i = 0; i < count; i++) {
            float x = sx + i * sp;
            g.draw(new Line2D.Double(x, cy, x - 1.5f, cy + 4.5f));
        }
    }

    static BufferedImage renderWeatherIconSmall(int idx) {
        BufferedImage img = blank(36, 30, true);
        Graphics2D g = g2(img);
        if (idx == 0) {
            drawCloudSmall(g, 18, 16, 1.0f, SOFT_WHITE);
        } else if (idx == 1) {
            drawSunSmall(g, 18, 15, 5.5f, YELLOW_SUN);
        } else if (idx == 2) {
            drawMoonIcon(g, 18, 15, 7.5f, SOFT_WHITE);
        } else if (idx == 3) {
            drawSunSmall(g, 22, 11, 4.0f, YELLOW_SUN);
            drawCloudSmall(g, 16, 17, 0.9f, PURE_WHITE);
        } else if (idx == 4) {
            drawMoonIcon(g, 23, 11, 5.0f, YELLOW_SUN);
            drawCloudSmall(g, 16, 17, 0.9f, SOFT_WHITE);
        } else if (idx == 5) {
            drawCloudSmall(g, 20, 14, 0.85f, MUTED_GRAY);
            drawCloudSmall(g, 15, 17, 0.9f, SOFT_WHITE);
        } else if (idx == 6) {
            drawSunSmall(g, 18, 15, 3.0f, RAIN_BLUE);
        } else if (idx == 7) {
            drawSunSmall(g, 18, 15, 6.0f, ORANGE_HOT);
        } else if (idx >= 8 && idx <= 14) {
            drawCloudSmall(g, 18, 12, 0.95f, PURE_WHITE);
            drawRaindropsSmall(g, 18, 22, (idx == 9 || idx == 14) ? 2 : (idx == 8 || idx == 10 ? 3 : 4));
        } else if (idx == 15 || idx == 16) {
            drawCloudSmall(g, 18, 12, 0.95f, SOFT_WHITE);
            g.setColor(YELLOW_SUN);
            GeneralPath b = new GeneralPath();
            b.moveTo(19, 17); b.lineTo(14, 23); b.lineTo(18, 23); b.lineTo(16, 29); b.lineTo(22, 22); b.lineTo(18, 22); b.closePath();
            g.fill(b);
        } else if (idx == 17) {
            drawCloudSmall(g, 18, 12, 0.95f, SOFT_WHITE);
            drawRaindropsSmall(g, 15, 22, 2);
            g.setColor(PURE_WHITE); g.fill(new Ellipse2D.Double(22, 22, 4, 4));
        } else if (idx >= 18 && idx <= 22) {
            drawCloudSmall(g, 18, 12, 0.95f, SOFT_WHITE);
            g.setColor(PURE_WHITE);
            g.fill(new Ellipse2D.Double(12, 22, 3.5, 3.5));
            g.fill(new Ellipse2D.Double(17, 24, 3.5, 3.5));
            g.fill(new Ellipse2D.Double(22, 22, 3.5, 3.5));
        } else if (idx == 23 || idx == 24) {
            g.setColor(SAND_AMBER);
            g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(8, 11, 26, 11));
            g.draw(new Line2D.Double(11, 16, 29, 16));
            g.draw(new Line2D.Double(8, 21, 24, 21));
        } else if (idx == 25) {
            g.setColor(WIND_CYAN);
            g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(8, 13, 25, 13));
            g.draw(new Line2D.Double(10, 19, 28, 19));
        } else {
            drawCloudSmall(g, 18, 12, 0.85f, SOFT_WHITE);
            g.setColor(idx == 27 ? SAND_AMBER : MUTED_GRAY);
            g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(9, 21, 27, 21));
            g.draw(new Line2D.Double(11, 25, 25, 25));
        }
        g.dispose();
        return img;
    }

    // Moon phase sprite (64x88 ARGB): realistic shaded moon sphere + Chinese phase label
    static BufferedImage renderMoonPhase(int phaseIdx, String label) {
        BufferedImage img = blank(64, 88, true);
        Graphics2D g = g2(img);
        float cx = 32f, cy = 30f, r = 22f;

        // Dark side sphere
        g.setColor(new Color(0x28, 0x2A, 0x30));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));

        // Lit portion computed per pixel for smooth terminator + subtle lunar craters
        // 0=新月, 1=峨眉月, 2=上弦月, 3=盈凸月, 4=满月, 5=亏凸月, 6=下弦月, 7=残月
        double phaseAngle = phaseIdx * (Math.PI / 4.0); // 0..7pi/4
        double cosP = Math.cos(phaseAngle);
        for (int y = (int) (cy - r); y <= (int) (cy + r); y++) {
            for (int x = (int) (cx - r); x <= (int) (cx + r); x++) {
                double dx = (x - cx) / r;
                double dy = (y - cy) / r;
                double d2 = dx * dx + dy * dy;
                if (d2 > 1.0) continue;
                double dz = Math.sqrt(1.0 - d2);
                boolean lit;
                if (phaseIdx == 0) lit = false;
                else if (phaseIdx == 4) lit = true;
                else if (phaseIdx < 4) {
                    // Waxing: right side lit; sun vector = (sinP, 0, -cosP)
                    double dot = dx * Math.sin(phaseAngle) - dz * cosP;
                    lit = dot > 0;
                } else {
                    // Waning: left side lit
                    double dot = dx * Math.sin(phaseAngle) - dz * cosP;
                    lit = dot > 0;
                }
                if (lit) {
                    // Subtle spherical shading + organic lunar maria patches (no grid pattern)
                    double shade = 0.62 + 0.36 * dz;
                    double maria = 0.0;
                    double dm1 = (dx + 0.28) * (dx + 0.28) + (dy + 0.18) * (dy + 0.18);
                    double dm2 = (dx - 0.18) * (dx - 0.18) + (dy - 0.22) * (dy - 0.22);
                    double dm3 = (dx + 0.06) * (dx + 0.06) + (dy + 0.38) * (dy + 0.38);
                    if (dm1 < 0.20) maria -= 0.16 * (1.0 - dm1 / 0.20);
                    if (dm2 < 0.14) maria -= 0.13 * (1.0 - dm2 / 0.14);
                    if (dm3 < 0.12) maria -= 0.12 * (1.0 - dm3 / 0.12);
                    int v = (int) Math.max(88, Math.min(238, 226 * (shade + maria)));
                    img.setRGB(x, y, (0xFF << 24) | (v << 16) | (v << 8) | Math.min(255, v + 5));
                }
            }
        }
        // Subtle rim stroke
        g.setColor(new Color(0x52, 0x55, 0x5E));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));

        // Phase label below
        drawCenteredText(g, label, fontCnReg.deriveFont(Font.PLAIN, 15f), SOFT_WHITE, cx, 70);
        g.dispose();
        return img;
    }

    static BufferedImage renderActiveBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // Horizontal dividers
        g.setColor(DIVIDER);
        g.setStroke(new BasicStroke(1.0f));
        g.draw(new Line2D.Double(46, 60, W - 46, 60));
        g.draw(new Line2D.Double(22, 132, W - 22, 132));
        g.draw(new Line2D.Double(22, 178, W - 22, 178));
        g.draw(new Line2D.Double(22, 300, W - 22, 300));
        g.draw(new Line2D.Double(22, 374, W - 22, 374));
        g.draw(new Line2D.Double(46, 442, W - 46, 442));

        // Row 1: 消息 | 闹钟
        drawEnvelopeIcon(g, 114, 38, SOFT_WHITE);
        drawCenteredText(g, "消息", fontCnReg.deriveFont(Font.PLAIN, 17f), SOFT_WHITE, 148, 38);
        g.setColor(DIVIDER);
        g.draw(new Line2D.Double(CX, 28, CX, 48));
        drawAlarmIcon(g, 244, 38, AMBER_ALARM);
        drawCenteredText(g, "闹钟", fontCnReg.deriveFont(Font.PLAIN, 17f), SOFT_WHITE, 278, 38);

        // Row 2: Sleep | (Weather live) | 当前电量
        drawMoonIcon(g, 52, 82, 7.2f, PURPLE_SLEEP);
        drawCenteredText(g, "Sleep", fontNumSemi.deriveFont(Font.PLAIN, 15f), LABEL_GRAY, 88, 82);
        drawBatterySmall(g, 294, 82, GREEN_BAT);
        drawCenteredText(g, "当前电量", fontCnReg.deriveFont(Font.PLAIN, 14f), MUTED_GRAY, 330, 110);

        // Row 5: 5 colored pills (步数, 热量, 站立, 海拔, 公里)
        int[] px = {58, 131, 205, 279, 352};
        String[] pLabel = {"步数", "热量", "站立", "海拔", "公里"};
        Color[] pColor = {PILL_BLUE, PILL_RED, PILL_YELLOW, PILL_ORANGE, PILL_GREEN};
        Font pillFont = fontCnBold.deriveFont(Font.BOLD, 14f);
        for (int i = 0; i < 5; i++) {
            g.setColor(pColor[i]);
            g.fill(new RoundRectangle2D.Float(px[i] - 29, 311, 58, 22, 8, 8));
            drawCenteredText(g, pLabel[i], pillFont, PURE_BLACK, px[i], 322);
        }

        // Row 6: 压力监测 | 心率 | 中高强度
        drawStressIcon(g, 56, 396, TEAL_STRESS);
        drawCenteredText(g, "压力监测", fontCnReg.deriveFont(Font.PLAIN, 14f), MUTED_GRAY, 81, 420);
        drawHeartFilled(g, 176, 396, 8.2f, RED_HEART);
        drawDumbbellIcon(g, 298, 396, AMBER_STR);
        drawCenteredText(g, "中高强度", fontCnReg.deriveFont(Font.PLAIN, 14f), MUTED_GRAY, 328, 420);

        // Row 7: 电话 | 支付
        drawPhoneIcon(g, 114, 466, GREEN_PHONE);
        drawCenteredText(g, "电话", fontCnReg.deriveFont(Font.PLAIN, 17f), SOFT_WHITE, 148, 466);
        g.setColor(DIVIDER);
        g.draw(new Line2D.Double(CX, 456, CX, 476));
        drawAlipayIcon(g, 244, 466, BLUE_ALIPAY);
        drawCenteredText(g, "支付", fontCnReg.deriveFont(Font.PLAIN, 17f), SOFT_WHITE, 278, 466);

        g.dispose();
        return img;
    }

    static BufferedImage renderAodBatteryIcon() {
        BufferedImage img = blank(24, 14, true);
        Graphics2D g = g2(img);
        drawBatterySmall(g, 11.5f, 7f, GREEN_BAT);
        g.dispose();
        return img;
    }

    static BufferedImage renderPreviewActive(BufferedImage bg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Unread dot
        g.setColor(RED_HEART);
        g.fill(new Ellipse2D.Double(119, 26, 7, 7));

        // Row 2 sample: Sleep 7h30m, Weather 28°C 今日下雨, Battery 98%
        drawCenteredText(g, "7h30m", fontNumSemi.deriveFont(Font.PLAIN, 19f), PURE_WHITE, 82, 110);
        g.drawImage(renderWeatherIconSmall(9), 154, 68, null);
        drawCenteredText(g, "28°C", fontNumSemi.deriveFont(Font.PLAIN, 19f), PURE_WHITE, 222, 82);
        drawCenteredText(g, "今日下雨", fontCnReg.deriveFont(Font.PLAIN, 14f), MUTED_GRAY, 205, 110);
        drawCenteredText(g, "98%", fontNumSemi.deriveFont(Font.PLAIN, 19f), PURE_WHITE, 340, 82);

        // Row 3 sample: 10-22 [周二] 十月廿二 酉时休息
        drawCenteredText(g, "10-22", fontNumSemi.deriveFont(Font.PLAIN, 17f), PURE_WHITE, 53, 155);
        g.drawImage(renderPillTextSprite("周二", fontCnBold.deriveFont(Font.BOLD, 15f), RED_PILL, PURE_WHITE, 56, 26, 8), 96, 142, null);
        drawCenteredText(g, "十月廿二", fontCnReg.deriveFont(Font.PLAIN, 16f), SOFT_WHITE, 208, 155);
        drawCenteredText(g, "酉时休息", fontCnReg.deriveFont(Font.PLAIN, 16f), LABEL_GRAY, 334, 155);

        // Row 4 sample: Moon phase + 18:12 + [傍晚] 40
        g.drawImage(renderMoonPhase(4, "满月"), 22, 195, null);
        drawCenteredText(g, "18:12", fontNumBold.deriveFont(Font.BOLD, 76f), PURE_WHITE, 203, 239);
        g.drawImage(renderPillTextSprite("傍晚", fontCnBold.deriveFont(Font.BOLD, 14f), PERIOD_PILL, PURE_BLACK, 56, 24, 8), 325, 200, null);
        drawCenteredText(g, "40", fontNumBold.deriveFont(Font.BOLD, 42f), PURE_WHITE, 353, 258);

        // Row 5 sample numbers
        Font nFont = fontNumSemi.deriveFont(Font.PLAIN, 18f);
        drawCenteredText(g, "7980", nFont, PURE_WHITE, 58, 350);
        drawCenteredText(g, "395", nFont, PURE_WHITE, 131, 350);
        drawCenteredText(g, "34", nFont, PURE_WHITE, 205, 350);
        drawCenteredText(g, "2680", nFont, PURE_WHITE, 279, 350);
        drawCenteredText(g, "4.12", nFont, PURE_WHITE, 352, 350);

        // Row 6 sample numbers
        drawCenteredText(g, "66", nFont, PURE_WHITE, 88, 396);
        drawCenteredText(g, "116", nFont, PURE_WHITE, 212, 396);
        drawCenteredText(g, "58-155", fontNumSemi.deriveFont(Font.PLAIN, 15f), MUTED_GRAY, 205, 421);
        drawCenteredText(g, "43", nFont, PURE_WHITE, 334, 396);

        g.dispose();
        return p;
    }

    static BufferedImage renderPreviewAod() {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // Battery icon + 80%
        drawBatterySmall(g, 177.5f, 184f, GREEN_BAT);
        drawCenteredText(g, "80%", fontNumSemi.deriveFont(Font.PLAIN, 17f), AOD_DIM, 224, 184);

        // Main time: 10:08
        drawCenteredText(g, "10:08", fontNumBold.deriveFont(Font.BOLD, 78f), AOD_WHITE, 205, 250);

        // Bottom row: [周五] 10-18
        g.drawImage(renderPillTextSprite("周五", fontCnBold.deriveFont(Font.BOLD, 15f), AOD_RED_PILL, AOD_WHITE, 56, 26, 8), 132, 308, null);
        drawCenteredText(g, "10-18", fontNumSemi.deriveFont(Font.PLAIN, 17f), AOD_DIM, 234, 321);

        g.dispose();
        return p;
    }

    static double calcNonBlackRatio(BufferedImage img) {
        int nonBlack = 0;
        int total = img.getWidth() * img.getHeight();
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int rgb = img.getRGB(x, y) & 0xFFFFFF;
                if (rgb != 0) nonBlack++;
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

    static String widgetContainer(int idx, int x, int y, int w, int h, int dataType, String hitRes) {
        return "    <container index=\"" + idx + "\" ambient_mode=\"0\" is_support_option=\"false\" rect=\"" + x + "," + y + "," + w + "," + h + "\" data_type=\"" + dataType + "\">\n" +
               "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + hitRes + "\" res_name=\"" + hitRes + "\" ambient_mode=\"0\" res_position=\"" + x + "," + y + "\" res_position_relative=\"0,0\" />\n" +
               "    </container>\n";
    }

    public static void main(String[] args) throws Exception {
        projDir = new File(args[0]);
        File fontDir = new File(args[1]);
        File verifyActiveOut = args.length > 2 ? new File(args[2]) : null;
        File verifyAodOut = args.length > 3 ? new File(args[3]) : null;
        resDir = new File(projDir, "watchface/res");
        previewDir = new File(projDir, "preview");
        resDir.mkdirs();
        previewDir.mkdirs();
        loadFonts(fontDir);

        // 1. Active & AOD backgrounds
        BufferedImage activeBg = renderActiveBackground();
        String activeBgName = saveRes("bg_active", activeBg);
        BufferedImage aodBg = blank(W, H, false);
        String aodBgName = saveRes("bg_aod", aodBg);

        // 2. Unread badge (72): blank + red dot
        String msg0 = saveRes("msg_0", blank(8, 8, true));
        BufferedImage msg1Img = blank(8, 8, true);
        Graphics2D mg = g2(msg1Img);
        mg.setColor(RED_HEART);
        mg.fill(new Ellipse2D.Double(0.5, 0.5, 7, 7));
        mg.dispose();
        String msg1 = saveRes("msg_1", msg1Img);

        // 3. Weather icons (248, 28 states, 36x30) & Weather text (248, 28 states, 114x24)
        String[] weaLabels = {
            "未知天气", "今日晴", "今夜晴", "今日多云", "今夜多云", "今日阴", "今日寒冷", "今日炎热",
            "今日有雨", "今日小雨", "今日中雨", "中到大雨", "今日大雨", "今日暴雨", "今日阵雨",
            "雷阵雨", "雷雨冰雹", "雨夹雪", "今日有雪", "今日小雪", "今日中雪", "今日大雪", "今日暴雪",
            "沙尘暴", "今日浮尘", "今日有风", "今日有雾", "今日有霾"
        };
        Font weaFont = fontCnReg.deriveFont(Font.PLAIN, 14f);
        for (int i = 0; i < 28; i++) {
            saveRes("weai_" + i, renderWeatherIconSmall(i));
            saveRes("weat_" + i, renderTextSprite(weaLabels[i], weaFont, MUTED_GRAY, 114, 24));
        }

        // 4. Shared 18px white digits (Row 2 temp/bat, Row 5 stats, Row 6 stats)
        Font num18 = fontNumSemi.deriveFont(Font.PLAIN, 18f);
        for (int i = 0; i < 10; i++) {
            saveRes("n18_" + i, renderTextSprite(String.valueOf(i), num18, PURE_WHITE, 12, 24));
        }
        String n18Minus = saveRes("n18_minus", renderTextSprite("-", num18, PURE_WHITE, 8, 24));
        String n18Def = saveRes("n18_def", renderTextSprite("-", num18, PURE_WHITE, 11, 24));
        String n18Dot = saveRes("n18_dot", renderTextSprite(".", num18, PURE_WHITE, 6, 24));
        String unitDegC = saveRes("unit_degc", renderTextSprite("°C", num18, PURE_WHITE, 22, 24));
        String unitPct = saveRes("unit_pct", renderTextSprite("%", num18, PURE_WHITE, 18, 24));

        // 5. Small muted HR min/max digits (15px)
        Font num15 = fontNumSemi.deriveFont(Font.PLAIN, 15f);
        for (int i = 0; i < 10; i++) {
            saveRes("n15_" + i, renderTextSprite(String.valueOf(i), num15, MUTED_GRAY, 9, 20));
        }
        String n15Dash = saveRes("n15_dash", renderTextSprite("-", num15, MUTED_GRAY, 8, 20));

        // 6. Date row (Row 3): Month (01..12), "-", Day hi/lo (0..9), Weekday red pill (Mon..Sun for 52)
        Font dateFont = fontNumSemi.deriveFont(Font.PLAIN, 17f);
        for (int i = 0; i < 12; i++) {
            saveRes("mon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), dateFont, PURE_WHITE, 26, 26));
        }
        String dateDash = saveRes("date_dash", renderTextSprite("-", dateFont, PURE_WHITE, 10, 26));
        for (int i = 0; i < 10; i++) {
            saveRes("dd_" + i, renderTextSprite(String.valueOf(i), dateFont, PURE_WHITE, 13, 26));
        }
        Font wkFont = fontCnBold.deriveFont(Font.BOLD, 15f);
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        for (int i = 0; i < 7; i++) {
            saveRes("wk_" + i, renderPillTextSprite(weeks[i], wkFont, RED_PILL, PURE_WHITE, 56, 26, 8));
        }

        // 7. Lunar date (92: 正月..腊月, 93: 初/十/廿/三/二, 94: 十/一..九)
        Font lunarFont = fontCnReg.deriveFont(Font.PLAIN, 16f);
        String[] lMonths = {"正月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "冬月", "腊月"};
        for (int i = 0; i < 12; i++) {
            saveRes("lm_" + i, renderTextSprite(lMonths[i], lunarFont, SOFT_WHITE, 44, 26));
        }
        String[] lHi = {"初", "十", "廿", "三", "二"};
        for (int i = 0; i < 5; i++) {
            saveRes("lh_" + i, renderTextSprite(lHi[i], lunarFont, SOFT_WHITE, 20, 26));
        }
        String[] lLo = {"十", "一", "二", "三", "四", "五", "六", "七", "八", "九"};
        for (int i = 0; i < 10; i++) {
            saveRes("ll_" + i, renderTextSprite(lLo[i], lunarFont, SOFT_WHITE, 20, 26));
        }

        // 8. 12 Shichen label (99) & Period pill (99)
        String[] shichen = {
            "子时睡觉", "丑时熟睡", "寅时深睡", "卯时起床",
            "辰时早餐", "巳时工作", "午时午休", "未时专注",
            "申时活力", "酉时休息", "戌时放松", "亥时入眠"
        };
        String[] periods = {"凌晨", "凌晨", "凌晨", "清晨", "早晨", "上午", "中午", "下午", "下午", "傍晚", "晚上", "深夜"};
        Font pFont = fontCnBold.deriveFont(Font.BOLD, 14f);
        for (int i = 0; i < 12; i++) {
            saveRes("sc_" + i, renderTextSprite(shichen[i], lunarFont, LABEL_GRAY, 100, 26));
        }
        // Reuse distinct period pill sprites across 12 slots
        Map<String, String> periodCache = new HashMap<>();
        String[] periodRefs = new String[12];
        for (int i = 0; i < 12; i++) {
            String lbl = periods[i];
            if (!periodCache.containsKey(lbl)) {
                periodCache.put(lbl, saveRes("pd_" + lbl, renderPillTextSprite(lbl, pFont, PERIOD_PILL, PURE_BLACK, 56, 24, 8)));
            }
            periodRefs[i] = periodCache.get(lbl);
        }
        String periodList = String.join(",", periodRefs);

        // 9. Moon phase (116, 8 frames, 64x88)
        String[] moonLabels = {"新月", "峨眉月", "上弦月", "盈凸月", "满月", "亏凸月", "下弦月", "残月"};
        for (int i = 0; i < 8; i++) {
            saveRes("moon_" + i, renderMoonPhase(i, moonLabels[i]));
        }

        // 10. Main Active clock HH:MM (48x96) + colon (18x96) + Seconds SS (28x48)
        Font bigClock = fontNumBold.deriveFont(Font.BOLD, 76f);
        for (int i = 0; i < 10; i++) {
            saveRes("ch_" + i, renderTextSprite(String.valueOf(i), bigClock, PURE_WHITE, 48, 96));
        }
        String chColon = saveRes("ch_colon", renderTextSprite(":", bigClock, PURE_WHITE, 18, 96));
        Font secFont = fontNumBold.deriveFont(Font.BOLD, 42f);
        for (int i = 0; i < 10; i++) {
            saveRes("cs_" + i, renderTextSprite(String.valueOf(i), secFont, PURE_WHITE, 28, 48));
        }

        // 11. AOD assets (ambient_mode="1"): battery icon, AOD dim digits, AOD red weekday pill, AOD HH:MM
        String aodBatIcon = saveRes("aod_bat", renderAodBatteryIcon());
        Font aodSm = fontNumSemi.deriveFont(Font.PLAIN, 17f);
        for (int i = 0; i < 10; i++) {
            saveRes("ad_" + i, renderTextSprite(String.valueOf(i), aodSm, AOD_DIM, 11, 22));
        }
        String aodPct = saveRes("aod_pct", renderTextSprite("%", aodSm, AOD_DIM, 17, 22));
        String aodDash = saveRes("aod_dash", renderTextSprite("-", aodSm, AOD_DIM, 10, 22));
        for (int i = 0; i < 12; i++) {
            saveRes("am_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), aodSm, AOD_DIM, 26, 26));
        }
        for (int i = 0; i < 7; i++) {
            saveRes("awk_" + i, renderPillTextSprite(weeks[i], wkFont, AOD_RED_PILL, AOD_WHITE, 56, 26, 8));
        }
        Font aodClock = fontNumBold.deriveFont(Font.BOLD, 78f);
        for (int i = 0; i < 10; i++) {
            saveRes("ac_" + i, renderTextSprite(String.valueOf(i), aodClock, AOD_WHITE, 48, 90));
        }
        String acColon = saveRes("ac_colon", renderTextSprite(":", aodClock, AOD_WHITE, 18, 90));

        // 12. Transparent hitbox for WIDGET containers
        String hit = saveRes("hit", blank(32, 32, true));

        // 13. Previews + AOD pixel check
        BufferedImage prevActive = renderPreviewActive(activeBg);
        BufferedImage prevAod = renderPreviewAod();
        double aodRatio = calcNonBlackRatio(prevAod);
        System.out.printf(Locale.ROOT, "AOD non-black pixel ratio: %.2f%% (limit < 10%%)%n", aodRatio);

        savePngScaled(prevActive, 226, 276, new File(previewDir, "res.png"));
        saveJpeg(prevActive, 820, 1004, new File(previewDir, "cover.jpg"), 0.85f);
        saveJpeg(prevActive, 328, 402, new File(previewDir, "icon.jpg"), 0.85f);
        saveJpeg(prevAod, 820, 1004, new File(previewDir, "aod.jpg"), 0.85f);
        if (verifyActiveOut != null) {
            verifyActiveOut.getParentFile().mkdirs();
            ImageIO.write(prevActive, "PNG", verifyActiveOut);
        }
        if (verifyAodOut != null) {
            verifyAodOut.getParentFile().mkdirs();
            ImageIO.write(prevAod, "PNG", verifyAodOut);
        }

        // 14. description.xml & watchface/watch_face_info.xml
        String descXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>All In One</title>\n" +
            "  <title-cn>实用超全功能</title-cn>\n" +
            "  <author>Meraki</author>\n" +
            "  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <version>1.0.0</version>\n" +
            "  <briefInfo>复刻实用超全功能表盘（含AOD息屏显示），适配荣耀手表 Fit 6 方屏。</briefInfo>\n" +
            "  <font>Default</font>\n" +
            "  <font-cn>默认</font-cn>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "description.xml"), descXml);

        String infoXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>All In One</title>\n" +
            "  <title-cn>实用超全功能</title-cn>\n" +
            "  <version>1.0.0</version>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"实用超全功能\"},\"en\":{\"title\":\"All In One\"}}</extra>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "watchface/watch_face_info.xml"), infoXml);

        // 15. watchface/watch_face_config.xml
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
        sb.append("<watchface>\n");

        // BACKGROUND (Active + AOD)
        sb.append("  <element label=\"BACKGROUND\" index=\"0\">\n");
        sb.append("    <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(activeBgName).append("\" res_name=\"").append(activeBgName).append("\" ambient_mode=\"0\" res_position=\"0,0\" res_position_relative=\"0,0\" />\n");
        sb.append("    <layer index=\"1\" draw_type=\"SINGLE_RES\" res_active=\"").append(aodBgName).append("\" res_name=\"").append(aodBgName).append("\" ambient_mode=\"1\" res_position=\"0,0\" res_position_relative=\"0,0\" />\n");
        sb.append("  </element>\n");

        // DATE (Active + AOD)
        int di = 0;
        sb.append("  <element label=\"DATE\" index=\"1\">\n");
        // Unread dot (72)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(msg0).append(",").append(msg1).append("\" res_name=\"").append(msg0).append(",").append(msg1).append("\" ambient_mode=\"0\" res_position=\"118,25\" res_position_relative=\"118,25\" value_type=\"72\" unused_data_type=\"0\" />\n");
        // Sleep text (142)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"TEXT\" ambient_mode=\"0\" text_rect=\"22,96,120,28\" text_rect_relative=\"22,96,120,28\" text_align=\"CENTER\" text_size=\"20\" text_font=\"2\" text_active_color=\"#FFFFFFFF\" text_color=\"#FFFFFFFF\" value_type=\"142\" unused_data_type=\"0\" />\n");
        // Weather icon (248) + temp (4) + °C + weather text (248)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("weai_", 28)).append("\" res_name=\"").append(resList("weai_", 28)).append("\" ambient_mode=\"0\" res_position=\"154,68\" res_position_relative=\"154,68\" value_type=\"248\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n18_", 10)).append("\" res_name=\"").append(resList("n18_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"230,70\" res_position_relative=\"230,70\" value_type=\"4\" unused_data_type=\"0\" res_sign=\"").append(n18Minus).append("\" res_default=\"").append(n18Def).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(unitDegC).append("\" res_name=\"").append(unitDegC).append("\" ambient_mode=\"0\" res_position=\"231,70\" res_position_relative=\"231,70\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("weat_", 28)).append("\" res_name=\"").append(resList("weat_", 28)).append("\" ambient_mode=\"0\" res_position=\"148,98\" res_position_relative=\"148,98\" value_type=\"248\" unused_data_type=\"0\" />\n");
        // Battery (9) + %
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n18_", 10)).append("\" res_name=\"").append(resList("n18_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"350,70\" res_position_relative=\"350,70\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(unitPct).append("\" res_name=\"").append(unitPct).append("\" ambient_mode=\"0\" res_position=\"351,70\" res_position_relative=\"351,70\" />\n");
        // Row 3: MM-DD + [周二] + 农历 + 时辰
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mon_", 12)).append("\" res_name=\"").append(resList("mon_", 12)).append("\" ambient_mode=\"0\" res_position=\"22,142\" res_position_relative=\"22,142\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(dateDash).append("\" res_name=\"").append(dateDash).append("\" ambient_mode=\"0\" res_position=\"48,142\" res_position_relative=\"48,142\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"58,142\" res_position_relative=\"58,142\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"71,142\" res_position_relative=\"71,142\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wk_", 7)).append("\" res_name=\"").append(resList("wk_", 7)).append("\" ambient_mode=\"0\" res_position=\"96,142\" res_position_relative=\"96,142\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("lm_", 12)).append("\" res_name=\"").append(resList("lm_", 12)).append("\" ambient_mode=\"0\" res_position=\"166,142\" res_position_relative=\"166,142\" value_type=\"92\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("lh_", 5)).append("\" res_name=\"").append(resList("lh_", 5)).append("\" ambient_mode=\"0\" res_position=\"210,142\" res_position_relative=\"210,142\" value_type=\"93\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ll_", 10)).append("\" res_name=\"").append(resList("ll_", 10)).append("\" ambient_mode=\"0\" res_position=\"230,142\" res_position_relative=\"230,142\" value_type=\"94\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("sc_", 12)).append("\" res_name=\"").append(resList("sc_", 12)).append("\" ambient_mode=\"0\" res_position=\"284,142\" res_position_relative=\"284,142\" value_type=\"99\" unused_data_type=\"0\" />\n");
        // Row 4: Moon phase (116) + Period pill (99)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("moon_", 8)).append("\" res_name=\"").append(resList("moon_", 8)).append("\" ambient_mode=\"0\" res_position=\"22,195\" res_position_relative=\"22,195\" value_type=\"116\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(periodList).append("\" res_name=\"").append(periodList).append("\" ambient_mode=\"0\" res_position=\"325,200\" res_position_relative=\"325,200\" value_type=\"99\" unused_data_type=\"0\" />\n");
        // Row 5: Steps (0), Calories (1), Standup (15), Altitude (8), Distance (238 float!)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n18_", 10)).append("\" res_name=\"").append(resList("n18_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"58,338\" res_position_relative=\"58,338\" value_type=\"0\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n18_", 10)).append("\" res_name=\"").append(resList("n18_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"131,338\" res_position_relative=\"131,338\" value_type=\"1\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n18_", 10)).append("\" res_name=\"").append(resList("n18_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"205,338\" res_position_relative=\"205,338\" value_type=\"15\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n18_", 10)).append("\" res_name=\"").append(resList("n18_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"279,338\" res_position_relative=\"279,338\" value_type=\"8\" unused_data_type=\"0\" res_sign=\"").append(n18Minus).append("\" res_default=\"").append(n18Def).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n18_", 10)).append("\" res_name=\"").append(resList("n18_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"352,338\" res_position_relative=\"352,338\" value_type=\"238\" unused_data_type=\"0\" res_decimal_point=\"").append(n18Dot).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"1\" />\n");
        // Row 6: Stress (26), HeartRate (2), HR min (19)-max (18), Mod-High (3)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n18_", 10)).append("\" res_name=\"").append(resList("n18_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"74,384\" res_position_relative=\"74,384\" value_type=\"26\" unused_data_type=\"0\" res_default=\"").append(n18Def).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n18_", 10)).append("\" res_name=\"").append(resList("n18_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"194,384\" res_position_relative=\"194,384\" value_type=\"2\" unused_data_type=\"0\" res_default=\"").append(n18Def).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n15_", 10)).append("\" res_name=\"").append(resList("n15_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"200,411\" res_position_relative=\"200,411\" value_type=\"19\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(n15Dash).append("\" res_name=\"").append(n15Dash).append("\" ambient_mode=\"0\" res_position=\"201,411\" res_position_relative=\"201,411\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n15_", 10)).append("\" res_name=\"").append(resList("n15_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"210,411\" res_position_relative=\"210,411\" value_type=\"18\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n18_", 10)).append("\" res_name=\"").append(resList("n18_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"320,384\" res_position_relative=\"320,384\" value_type=\"3\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");

        // AOD DATE layers (ambient_mode="1")
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aodBatIcon).append("\" res_name=\"").append(aodBatIcon).append("\" ambient_mode=\"1\" res_position=\"166,177\" res_position_relative=\"166,177\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_align=\"RIGHT\" res_position=\"230,173\" res_position_relative=\"230,173\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aodPct).append("\" res_name=\"").append(aodPct).append("\" ambient_mode=\"1\" res_position=\"231,173\" res_position_relative=\"231,173\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("awk_", 7)).append("\" res_name=\"").append(resList("awk_", 7)).append("\" ambient_mode=\"1\" res_position=\"132,308\" res_position_relative=\"132,308\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("am_", 12)).append("\" res_name=\"").append(resList("am_", 12)).append("\" ambient_mode=\"1\" res_position=\"202,308\" res_position_relative=\"202,308\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aodDash).append("\" res_name=\"").append(aodDash).append("\" ambient_mode=\"1\" res_position=\"228,310\" res_position_relative=\"228,310\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"238,310\" res_position_relative=\"238,310\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"250,310\" res_position_relative=\"250,310\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // TIME (Active HH:MM:SS + AOD HH:MM, NO seconds in AOD!)
        int ti = 0;
        sb.append("  <element label=\"TIME\" index=\"2\">\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ch_", 10)).append("\" res_name=\"").append(resList("ch_", 10)).append("\" ambient_mode=\"0\" res_position=\"94,191\" res_position_relative=\"94,191\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ch_", 10)).append("\" res_name=\"").append(resList("ch_", 10)).append("\" ambient_mode=\"0\" res_position=\"144,191\" res_position_relative=\"144,191\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(chColon).append("\" res_name=\"").append(chColon).append("\" ambient_mode=\"0\" res_position=\"194,191\" res_position_relative=\"194,191\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ch_", 10)).append("\" res_name=\"").append(resList("ch_", 10)).append("\" ambient_mode=\"0\" res_position=\"214,191\" res_position_relative=\"214,191\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ch_", 10)).append("\" res_name=\"").append(resList("ch_", 10)).append("\" ambient_mode=\"0\" res_position=\"264,191\" res_position_relative=\"264,191\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("cs_", 10)).append("\" res_name=\"").append(resList("cs_", 10)).append("\" ambient_mode=\"0\" res_position=\"324,234\" res_position_relative=\"324,234\" value_type=\"63\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("cs_", 10)).append("\" res_name=\"").append(resList("cs_", 10)).append("\" ambient_mode=\"0\" res_position=\"354,234\" res_position_relative=\"354,234\" value_type=\"64\" unused_data_type=\"0\" />\n");
        // AOD HH:MM
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ac_", 10)).append("\" res_name=\"").append(resList("ac_", 10)).append("\" ambient_mode=\"1\" res_position=\"100,206\" res_position_relative=\"100,206\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ac_", 10)).append("\" res_name=\"").append(resList("ac_", 10)).append("\" ambient_mode=\"1\" res_position=\"150,206\" res_position_relative=\"150,206\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(acColon).append("\" res_name=\"").append(acColon).append("\" ambient_mode=\"1\" res_position=\"200,206\" res_position_relative=\"200,206\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ac_", 10)).append("\" res_name=\"").append(resList("ac_", 10)).append("\" ambient_mode=\"1\" res_position=\"220,206\" res_position_relative=\"220,206\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ac_", 10)).append("\" res_name=\"").append(resList("ac_", 10)).append("\" ambient_mode=\"1\" res_position=\"270,206\" res_position_relative=\"270,206\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // 16 fixed click-to-jump WIDGET containers
        sb.append("  <element label=\"WIDGET\" index=\"3\">\n");
        sb.append(widgetContainer(0, 70, 18, 132, 42, 18, hit));   // 消息
        sb.append(widgetContainer(1, 208, 18, 132, 42, 28, hit));  // 闹钟
        sb.append(widgetContainer(2, 22, 64, 120, 66, 25, hit));   // 睡眠
        sb.append(widgetContainer(3, 144, 64, 122, 66, 21, hit));  // 天气
        sb.append(widgetContainer(4, 94, 188, 218, 102, 30, hit)); // 主时间 -> 计时器
        sb.append(widgetContainer(5, 320, 196, 72, 94, 29, hit));  // 秒钟 -> 秒表
        sb.append(widgetContainer(6, 22, 308, 73, 62, 10, hit));   // 步数
        sb.append(widgetContainer(7, 95, 308, 73, 62, 12, hit));   // 热量
        sb.append(widgetContainer(8, 168, 308, 74, 62, 15, hit));  // 站立
        sb.append(widgetContainer(9, 242, 308, 73, 62, 22, hit));  // 海拔
        sb.append(widgetContainer(10, 315, 308, 73, 62, 24, hit)); // 距离
        sb.append(widgetContainer(11, 22, 378, 118, 60, 16, hit)); // 压力
        sb.append(widgetContainer(12, 144, 378, 122, 60, 11, hit));// 心率
        sb.append(widgetContainer(13, 268, 378, 120, 60, 13, hit));// 中高强度
        sb.append(widgetContainer(14, 70, 446, 132, 42, 38, hit)); // 电话
        sb.append(widgetContainer(15, 208, 446, 132, 42, 27, hit));// 支付宝
        sb.append("  </element>\n");
        sb.append("</watchface>\n");

        writeText(new File(projDir, "watchface/watch_face_config.xml"), sb.toString());
        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
