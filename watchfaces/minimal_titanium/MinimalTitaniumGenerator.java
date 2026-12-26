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

public class MinimalTitaniumGenerator {
    static final int W = 410;
    static final int H = 502;

    // Minimalist OLED + Champagne Titanium palette
    static final Color PURE_BLACK = Color.BLACK;
    static final Color SNOW_WHITE = new Color(0xF5, 0xF6, 0xF8);
    static final Color CHAMPAGNE = new Color(0xD6, 0xC3, 0xA0);
    static final Color SILVER = new Color(0xB0, 0xB5, 0xC0);
    static final Color HEADER_DATE = new Color(0xE8, 0xEA, 0xEE);
    static final Color HAIRLINE = new Color(0x20, 0x23, 0x29);
    static final Color TRACK_DARK = new Color(0x22, 0x25, 0x2C);
    static final Color PILL_FILL = new Color(0x16, 0x18, 0x1D);
    static final Color PILL_RIM = new Color(0x2E, 0x32, 0x3C);

    static final Color CORAL_HR = new Color(0xE8, 0x6A, 0x5A);
    static final Color SAGE_BAT = new Color(0x58, 0xD6, 0x8D);
    static final Color AMBER_CAL = new Color(0xE8, 0x92, 0x54);
    static final Color BLUE_ALIPAY = new Color(0x3E, 0x96, 0xFF);
    static final Color TEAL_STRESS = new Color(0x4E, 0xCD, 0xC4);
    static final Color YELLOW_SUN = new Color(0xFF, 0xD4, 0x3B);
    static final Color RAIN_BLUE = new Color(0x66, 0xB8, 0xFF);
    static final Color SAND_AMBER = new Color(0xD9, 0xA0, 0x48);
    static final Color WIND_CYAN = new Color(0x7E, 0xD6, 0xDF);

    static final Color AOD_WHITE = new Color(0xC8, 0xCC, 0xD4);
    static final Color AOD_CHAMPAGNE = new Color(0xB2, 0x9F, 0x7E);
    static final Color AOD_DATE = new Color(0x9A, 0x9E, 0xA8);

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

    // Bespoke rounded-geometric vector numerals (Swiss/Braun minimalist aesthetic)
    static BufferedImage renderGeoDigit(int d, int w, int h, float sw, Color color) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        g.setColor(color);
        g.setStroke(new BasicStroke(sw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

        float padX = sw * 0.5f + 4.5f;
        float padY = sw * 0.5f + 4.0f;
        float l = padX;
        float r = w - padX;
        float t = padY;
        float b = h - padY;
        float m = h * 0.50f;
        float cx = w * 0.50f;
        float gw = r - l;
        float gh = b - t;
        float cr = Math.min(gw * 0.42f, gh * 0.24f);

        switch (d) {
            case 0:
                g.draw(new RoundRectangle2D.Float(l, t, gw, gh, cr * 2.0f, cr * 2.0f));
                break;
            case 1:
                g.draw(new Line2D.Float(cx + gw * 0.08f, t, cx + gw * 0.08f, b));
                g.draw(new Line2D.Float(cx - gw * 0.24f, t + gh * 0.16f, cx + gw * 0.08f, t));
                break;
            case 2: {
                GeneralPath p = new GeneralPath();
                p.moveTo(l, t + cr);
                p.quadTo(l, t, l + cr, t);
                p.lineTo(r - cr, t);
                p.quadTo(r, t, r, t + cr);
                p.lineTo(r, m - gh * 0.12f);
                p.curveTo(r, m + gh * 0.06f, l, m + gh * 0.16f, l, b - gh * 0.16f);
                p.lineTo(l, b);
                p.lineTo(r, b);
                g.draw(p);
                break;
            }
            case 3: {
                float mr = Math.min(cr, gh * 0.20f);
                GeneralPath p = new GeneralPath();
                p.moveTo(l, t + mr);
                p.quadTo(l, t, l + mr, t);
                p.lineTo(r - mr, t);
                p.quadTo(r, t, r, t + mr);
                p.lineTo(r, m - mr);
                p.quadTo(r, m, r - mr, m);
                p.lineTo(l + gw * 0.22f, m);
                p.moveTo(r - mr, m);
                p.quadTo(r, m, r, m + mr);
                p.lineTo(r, b - mr);
                p.quadTo(r, b, r - mr, b);
                p.lineTo(l + mr, b);
                p.quadTo(l, b, l, b - mr);
                g.draw(p);
                break;
            }
            case 4: {
                GeneralPath p = new GeneralPath();
                float vx = l + gw * 0.72f;
                float hy = t + gh * 0.68f;
                p.moveTo(vx, b);
                p.lineTo(vx, t);
                p.lineTo(l, hy);
                p.lineTo(r, hy);
                g.draw(p);
                break;
            }
            case 5: {
                float mr = Math.min(cr, gh * 0.22f);
                GeneralPath p = new GeneralPath();
                p.moveTo(r, t);
                p.lineTo(l, t);
                p.lineTo(l, m - gh * 0.02f);
                p.lineTo(r - mr, m - gh * 0.02f);
                p.quadTo(r, m - gh * 0.02f, r, m - gh * 0.02f + mr);
                p.lineTo(r, b - mr);
                p.quadTo(r, b, r - mr, b);
                p.lineTo(l + mr, b);
                p.quadTo(l, b, l, b - mr);
                g.draw(p);
                break;
            }
            case 6: {
                float mr = Math.min(cr, gh * 0.22f);
                GeneralPath p = new GeneralPath();
                p.moveTo(r, t + mr);
                p.quadTo(r, t, r - mr, t);
                p.lineTo(l + mr, t);
                p.quadTo(l, t, l, t + mr);
                p.lineTo(l, b - mr);
                p.quadTo(l, b, l + mr, b);
                p.lineTo(r - mr, b);
                p.quadTo(r, b, r, b - mr);
                p.lineTo(r, m - gh * 0.02f + mr);
                p.quadTo(r, m - gh * 0.02f, r - mr, m - gh * 0.02f);
                p.lineTo(l, m - gh * 0.02f);
                g.draw(p);
                break;
            }
            case 7: {
                GeneralPath p = new GeneralPath();
                p.moveTo(l, t);
                p.lineTo(r, t);
                p.lineTo(l + gw * 0.34f, b);
                g.draw(p);
                break;
            }
            case 8: {
                float rTop = Math.min(gw * 0.38f, (m - t) * 0.48f);
                float rBot = Math.min(gw * 0.40f, (b - m) * 0.48f);
                g.draw(new RoundRectangle2D.Float(l + gw * 0.03f, t, gw * 0.94f, m - t, rTop * 2f, rTop * 2f));
                g.draw(new RoundRectangle2D.Float(l, m, gw, b - m, rBot * 2f, rBot * 2f));
                break;
            }
            case 9: {
                float mr = Math.min(cr, gh * 0.22f);
                GeneralPath p = new GeneralPath();
                p.moveTo(l, b - mr);
                p.quadTo(l, b, l + mr, b);
                p.lineTo(r - mr, b);
                p.quadTo(r, b, r, b - mr);
                p.lineTo(r, t + mr);
                p.quadTo(r, t, r - mr, t);
                p.lineTo(l + mr, t);
                p.quadTo(l, t, l, t + mr);
                p.lineTo(l, m + gh * 0.02f - mr);
                p.quadTo(l, m + gh * 0.02f, l + mr, m + gh * 0.02f);
                p.lineTo(r, m + gh * 0.02f);
                g.draw(p);
                break;
            }
        }
        g.dispose();
        return img;
    }

    // Minimalist icons
    static void drawFlameIcon(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        GeneralPath p = new GeneralPath();
        p.moveTo(cx, cy - 9f * s);
        p.curveTo(cx + 5f * s, cy - 4f * s, cx + 7.5f * s, cy + 1f * s, cx + 5.8f * s, cy + 5.5f * s);
        p.curveTo(cx + 4.5f * s, cy + 8.5f * s, cx + 1.8f * s, cy + 9.5f * s, cx, cy + 9.5f * s);
        p.curveTo(cx - 2.5f * s, cy + 9.5f * s, cx - 6f * s, cy + 7.5f * s, cx - 6f * s, cy + 3.5f * s);
        p.curveTo(cx - 6f * s, cy + 0.5f * s, cx - 4f * s, cy - 2.2f * s, cx - 2.2f * s, cy - 3.8f * s);
        p.curveTo(cx - 2.4f * s, cy - 1.2f * s, cx - 0.8f * s, cy - 0.8f * s, cx - 0.4f * s, cy - 2.2f * s);
        p.curveTo(cx + 0.2f * s, cy - 4.2f * s, cx - 0.2f * s, cy - 6.8f * s, cx, cy - 9f * s);
        p.closePath();
        g.fill(p);
    }

    static void drawWalkingPerson(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx - 1.8f * s, cy - 7.8f * s, 3.6f * s, 3.6f * s));
        g.setStroke(new BasicStroke(2.2f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx + 0.2f * s, cy - 3.6f * s, cx - 0.8f * s, cy + 1.2f * s));
        g.draw(new Line2D.Double(cx - 0.2f * s, cy - 2.6f * s, cx - 3.6f * s, cy - 0.4f * s));
        g.draw(new Line2D.Double(cx + 0.2f * s, cy - 2.6f * s, cx + 3.2f * s, cy - 0.6f * s));
        g.draw(new Line2D.Double(cx - 0.8f * s, cy + 1.2f * s, cx - 3.2f * s, cy + 5.8f * s));
        g.draw(new Line2D.Double(cx - 0.8f * s, cy + 1.2f * s, cx + 2.8f * s, cy + 4.4f * s));
        g.draw(new Line2D.Double(cx + 2.8f * s, cy + 4.4f * s, cx + 3.4f * s, cy + 6.4f * s));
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

    static void drawBoltIcon(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        GeneralPath p = new GeneralPath();
        p.moveTo(cx + 1.8f * s, cy - 8.5f * s);
        p.lineTo(cx - 5.2f * s, cy + 0.8f * s);
        p.lineTo(cx - 0.2f * s, cy + 0.8f * s);
        p.lineTo(cx - 1.8f * s, cy + 8.5f * s);
        p.lineTo(cx + 5.2f * s, cy - 0.8f * s);
        p.lineTo(cx + 0.2f * s, cy - 0.8f * s);
        p.closePath();
        g.fill(p);
    }

    // Minimalist weather icons (36x30, 28 states s_w0..s_w27)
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

    static void drawMoonSmall(Graphics2D g, float cx, float cy, float r, Color color) {
        Area m = new Area(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        m.subtract(new Area(new Ellipse2D.Double(cx - r * 0.15f, cy - r * 1.1f, r * 1.75f, r * 1.75f)));
        g.setColor(color);
        g.fill(m);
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

    static BufferedImage renderWeatherIcon(int idx) {
        BufferedImage img = blank(36, 30, true);
        Graphics2D g = g2(img);
        if (idx == 0) {
            drawCloudSmall(g, 18, 16, 1.0f, SILVER);
        } else if (idx == 1) {
            drawSunSmall(g, 18, 15, 5.5f, YELLOW_SUN);
        } else if (idx == 2) {
            drawMoonSmall(g, 18, 15, 7.5f, CHAMPAGNE);
        } else if (idx == 3) {
            drawSunSmall(g, 22, 11, 4.0f, YELLOW_SUN);
            drawCloudSmall(g, 16, 17, 0.9f, SNOW_WHITE);
        } else if (idx == 4) {
            drawMoonSmall(g, 23, 11, 5.0f, CHAMPAGNE);
            drawCloudSmall(g, 16, 17, 0.9f, SILVER);
        } else if (idx == 5) {
            drawCloudSmall(g, 20, 14, 0.85f, new Color(0x6E, 0x73, 0x7E));
            drawCloudSmall(g, 15, 17, 0.9f, SILVER);
        } else if (idx == 6) {
            drawSunSmall(g, 18, 15, 3.0f, RAIN_BLUE);
        } else if (idx == 7) {
            drawSunSmall(g, 18, 15, 6.0f, AMBER_CAL);
        } else if (idx >= 8 && idx <= 14) {
            drawCloudSmall(g, 18, 12, 0.95f, SNOW_WHITE);
            drawRaindropsSmall(g, 18, 22, (idx == 9 || idx == 14) ? 2 : (idx == 8 || idx == 10 ? 3 : 4));
        } else if (idx == 15 || idx == 16) {
            drawCloudSmall(g, 18, 12, 0.95f, SILVER);
            drawBoltIcon(g, 18, 23, 0.65f, YELLOW_SUN);
        } else if (idx == 17) {
            drawCloudSmall(g, 18, 12, 0.95f, SILVER);
            drawRaindropsSmall(g, 15, 22, 2);
            g.setColor(SNOW_WHITE);
            g.fill(new Ellipse2D.Double(22, 22, 4, 4));
        } else if (idx >= 18 && idx <= 22) {
            drawCloudSmall(g, 18, 12, 0.95f, SILVER);
            g.setColor(SNOW_WHITE);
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
            drawCloudSmall(g, 18, 12, 0.85f, SILVER);
            g.setColor(idx == 27 ? SAND_AMBER : new Color(0x6E, 0x73, 0x7E));
            g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(9, 21, 27, 21));
            g.draw(new Line2D.Double(11, 25, 25, 25));
        }
        g.dispose();
        return img;
    }

    // Customizable quick-action pill sprites (104x52 ARGB)
    static BufferedImage renderPillBase() {
        BufferedImage img = blank(104, 52, true);
        Graphics2D g = g2(img);
        g.setColor(PILL_FILL);
        g.fill(new RoundRectangle2D.Float(1, 1, 102, 50, 50, 50));
        g.setColor(PILL_RIM);
        g.setStroke(new BasicStroke(1.3f));
        g.draw(new RoundRectangle2D.Float(1, 1, 102, 50, 50, 50));
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt0Alipay() {
        BufferedImage img = renderPillBase();
        Graphics2D g = g2(img);
        g.setColor(BLUE_ALIPAY);
        g.fill(new RoundRectangle2D.Float(14, 15, 22, 22, 6, 6));
        drawCenteredText(g, "支", fontCnBold.deriveFont(Font.BOLD, 14f), SNOW_WHITE, 25, 26);
        drawCenteredText(g, "支付", fontCnSemi(), HEADER_DATE, 65, 26);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt1Workout() {
        BufferedImage img = renderPillBase();
        Graphics2D g = g2(img);
        // Minimalist sage running figure
        float cx = 25f, cy = 26f, s = 0.72f;
        g.setColor(SAGE_BAT);
        g.fill(new Ellipse2D.Double(cx + 2.5f * s, cy - 15.5f * s, 7.2f * s, 7.2f * s));
        g.setStroke(new BasicStroke(4.0f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx + 3.0f * s, cy - 6.5f * s, cx - 2.5f * s, cy + 3.0f * s));
        g.draw(new Line2D.Double(cx + 2.2f * s, cy - 5.0f * s, cx + 8.5f * s, cy - 1.0f * s));
        g.draw(new Line2D.Double(cx + 2.0f * s, cy - 5.0f * s, cx - 6.5f * s, cy - 6.0f * s));
        g.draw(new Line2D.Double(cx - 2.5f * s, cy + 3.0f * s, cx + 4.5f * s, cy + 7.5f * s));
        g.draw(new Line2D.Double(cx + 4.5f * s, cy + 7.5f * s, cx + 2.5f * s, cy + 16.0f * s));
        g.draw(new Line2D.Double(cx - 2.5f * s, cy + 3.0f * s, cx - 7.5f * s, cy + 10.0f * s));
        drawCenteredText(g, "锻炼", fontCnSemi(), HEADER_DATE, 65, 26);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt2Timer() {
        BufferedImage img = renderPillBase();
        Graphics2D g = g2(img);
        g.setColor(CHAMPAGNE);
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(15, 16, 20, 20));
        g.draw(new Line2D.Double(25, 26, 25, 20));
        g.draw(new Line2D.Double(25, 26, 30, 28));
        g.draw(new Line2D.Double(22, 13, 28, 13));
        drawCenteredText(g, "计时", fontCnSemi(), HEADER_DATE, 65, 26);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt3Music() {
        BufferedImage img = renderPillBase();
        Graphics2D g = g2(img);
        g.setColor(SNOW_WHITE);
        g.setStroke(new BasicStroke(2.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(21, 31, 21, 18));
        g.draw(new Line2D.Double(31, 29, 31, 16));
        g.draw(new Line2D.Double(21, 18, 31, 16));
        g.fill(new Ellipse2D.Double(15.5, 28.5, 7, 5.5));
        g.fill(new Ellipse2D.Double(25.5, 26.5, 7, 5.5));
        drawCenteredText(g, "音乐", fontCnSemi(), HEADER_DATE, 65, 26);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt4Stress() {
        BufferedImage img = renderPillBase();
        Graphics2D g = g2(img);
        float cx = 27f, cy = 26f;
        g.setColor(TEAL_STRESS);
        g.fill(new Ellipse2D.Double(cx - 3.5, cy - 8.5, 7, 7));
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx, cy - 0.5, cx, cy + 5.5));
        g.draw(new Line2D.Double(cx - 6.5, cy + 3.0, cx, cy + 0.5));
        g.draw(new Line2D.Double(cx + 6.5, cy + 3.0, cx, cy + 0.5));
        g.draw(new Line2D.Double(cx - 5.5, cy + 8.5, cx, cy + 5.0));
        g.draw(new Line2D.Double(cx + 5.5, cy + 8.5, cx, cy + 5.0));
        g.dispose();
        return img;
    }

    static BufferedImage renderBorderPill() {
        BufferedImage img = blank(104, 52, true);
        Graphics2D g = g2(img);
        g.setColor(CHAMPAGNE);
        g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new RoundRectangle2D.Float(1.5f, 1.5f, 101, 49, 49, 49));
        g.dispose();
        return img;
    }

    static Font fontCnSemi() {
        return fontCnReg.deriveFont(Font.PLAIN, 17f);
    }

    static BufferedImage renderActiveBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // Architectural hairline dividers
        g.setColor(HAIRLINE);
        g.setStroke(new BasicStroke(1.0f));
        g.draw(new Line2D.Double(34, 84, 376, 84));
        g.draw(new Line2D.Double(248, 106, 248, 318));
        g.draw(new Line2D.Double(34, 342, 376, 342));

        // Subtle separator dot between weekday & date
        g.setColor(new Color(0x52, 0x56, 0x62));
        g.fill(new Ellipse2D.Double(84.5, 51.5, 3.2, 3.2));

        // Right column micro accents: seconds pulse dot & calories flame
        g.setColor(CHAMPAGNE);
        g.fill(new Ellipse2D.Double(267.5, 133.5, 5.2, 5.2));
        drawFlameIcon(g, 278, 213, 0.96f, AMBER_CAL);

        // Bottom 3 precision micro-ring dark tracks (r=38, lw=5)
        int[] rcx = {86, 205, 324};
        int rcy = 414;
        g.setColor(TRACK_DARK);
        g.setStroke(new BasicStroke(5.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int cx : rcx) {
            g.draw(new Ellipse2D.Double(cx - 38, rcy - 38, 76, 76));
        }

        // Crisp minimalist icons inside top half of each ring
        drawWalkingPerson(g, 86, 396, 1.05f, CHAMPAGNE);
        drawHeartFilled(g, 205, 396, 7.6f, CORAL_HR);
        drawBoltIcon(g, 324, 396, 1.05f, SAGE_BAT);

        g.dispose();
        return img;
    }

    static BufferedImage renderPreviewActive(BufferedImage bg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Header: 周六 · 12/26 + unread dot | sunny 24°
        drawCenteredText(g, "周六", fontCnBold.deriveFont(Font.BOLD, 19f), CHAMPAGNE, 58, 53);
        drawCenteredText(g, "12/26", fontNumSemi.deriveFont(Font.PLAIN, 19f), HEADER_DATE, 126, 53);
        g.setColor(CORAL_HR);
        g.fill(new Ellipse2D.Double(166, 49, 7, 7));

        g.drawImage(renderWeatherIcon(1), 276, 38, null);
        drawCenteredText(g, "24°", fontNumSemi.deriveFont(Font.PLAIN, 21f), SNOW_WHITE, 346, 53);

        // Left stacked hero geometric clock: 10 / 09
        g.drawImage(renderGeoDigit(1, 92, 108, 12.0f, SNOW_WHITE), 38, 98, null);
        g.drawImage(renderGeoDigit(0, 92, 108, 12.0f, SNOW_WHITE), 136, 98, null);
        g.drawImage(renderGeoDigit(0, 92, 108, 12.0f, CHAMPAGNE), 38, 216, null);
        g.drawImage(renderGeoDigit(9, 92, 108, 12.0f, CHAMPAGNE), 136, 216, null);

        // Right column: 36s, 428 cal, Alipay pill
        g.drawImage(renderGeoDigit(3, 36, 48, 5.4f, SILVER), 284, 112, null);
        g.drawImage(renderGeoDigit(6, 36, 48, 5.4f, SILVER), 324, 112, null);
        drawCenteredText(g, "428", fontNumSemi.deriveFont(Font.PLAIN, 21f), SNOW_WHITE, 322, 213);
        g.drawImage(renderOpt0Alipay(), 268, 264, null);

        // Bottom 3 micro-rings sample arcs + numbers
        g.setStroke(new BasicStroke(5.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(CHAMPAGNE);
        g.draw(new Arc2D.Double(86 - 38, 414 - 38, 76, 76, 90, -245, Arc2D.OPEN));
        drawCenteredText(g, "7842", fontNumSemi.deriveFont(Font.PLAIN, 17f), SNOW_WHITE, 86, 423);

        g.setColor(CORAL_HR);
        g.draw(new Arc2D.Double(205 - 38, 414 - 38, 76, 76, 90, -165, Arc2D.OPEN));
        drawCenteredText(g, "72", fontNumBold.deriveFont(Font.BOLD, 19f), SNOW_WHITE, 205, 423);

        g.setColor(SAGE_BAT);
        g.draw(new Arc2D.Double(324 - 38, 414 - 38, 76, 76, 90, -295, Arc2D.OPEN));
        drawCenteredText(g, "82", fontNumBold.deriveFont(Font.BOLD, 19f), SNOW_WHITE, 324, 423);

        g.dispose();
        return p;
    }

    static BufferedImage renderPreviewAod() {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // Slender centered stacked geometric clock: 10 / 09
        g.drawImage(renderGeoDigit(1, 92, 108, 5.2f, AOD_WHITE), 109, 114, null);
        g.drawImage(renderGeoDigit(0, 92, 108, 5.2f, AOD_WHITE), 207, 114, null);
        g.drawImage(renderGeoDigit(0, 92, 108, 5.2f, AOD_CHAMPAGNE), 109, 228, null);
        g.drawImage(renderGeoDigit(9, 92, 108, 5.2f, AOD_CHAMPAGNE), 207, 228, null);

        // Subtle centered date: 周六 12/26
        drawCenteredText(g, "周六", fontCnReg.deriveFont(Font.PLAIN, 17f), AOD_CHAMPAGNE, 164, 374);
        drawCenteredText(g, "12/26", fontNumSemi.deriveFont(Font.PLAIN, 17f), AOD_DATE, 232, 374);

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
        resDir = new File(projDir, "watchface/res");
        previewDir = new File(projDir, "preview");
        resDir.mkdirs();
        previewDir.mkdirs();
        loadFonts(fontDir);

        // 1. Active & AOD backgrounds
        BufferedImage activeBg = renderActiveBackground();
        String activeBgName = saveRes("bg_active", activeBg);
        String aodBgName = saveRes("bg_aod", blank(W, H, false));

        // 2. Hero geometric digits (Active HH white, Active MM champagne, Seconds silver, AOD HH/MM slender)
        for (int i = 0; i < 10; i++) saveRes("hw_" + i, renderGeoDigit(i, 92, 108, 12.0f, SNOW_WHITE));
        for (int i = 0; i < 10; i++) saveRes("mc_" + i, renderGeoDigit(i, 92, 108, 12.0f, CHAMPAGNE));
        for (int i = 0; i < 10; i++) saveRes("ss_" + i, renderGeoDigit(i, 36, 48, 5.4f, SILVER));
        for (int i = 0; i < 10; i++) saveRes("ah_" + i, renderGeoDigit(i, 92, 108, 5.2f, AOD_WHITE));
        for (int i = 0; i < 10; i++) saveRes("am_" + i, renderGeoDigit(i, 92, 108, 5.2f, AOD_CHAMPAGNE));

        // 3. Header weekday (52, Mon..Sun), month (51), date (70/71), slash, unread dot (72)
        Font wkFont = fontCnBold.deriveFont(Font.BOLD, 19f);
        Font dtFont = fontNumSemi.deriveFont(Font.PLAIN, 19f);
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        for (int i = 0; i < 7; i++) saveRes("wk_" + i, renderTextSprite(weeks[i], wkFont, CHAMPAGNE, 48, 26));
        for (int i = 0; i < 12; i++) saveRes("mon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), dtFont, HEADER_DATE, 28, 26));
        String dtSlash = saveRes("dt_slash", renderTextSprite("/", dtFont, SILVER, 10, 26));
        for (int i = 0; i < 10; i++) saveRes("dd_" + i, renderTextSprite(String.valueOf(i), dtFont, HEADER_DATE, 14, 26));

        String msg0 = saveRes("msg_0", blank(8, 8, true));
        BufferedImage msg1Img = blank(8, 8, true);
        Graphics2D mg = g2(msg1Img);
        mg.setColor(CORAL_HR);
        mg.fill(new Ellipse2D.Double(0.5, 0.5, 7, 7));
        mg.dispose();
        String msg1 = saveRes("msg_1", msg1Img);

        // 4. AOD subtle date sprites (weekday, month, slash, day)
        Font aodWkFont = fontCnReg.deriveFont(Font.PLAIN, 17f);
        Font aodDtFont = fontNumSemi.deriveFont(Font.PLAIN, 17f);
        for (int i = 0; i < 7; i++) saveRes("awk_" + i, renderTextSprite(weeks[i], aodWkFont, AOD_CHAMPAGNE, 48, 24));
        for (int i = 0; i < 12; i++) saveRes("amon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), aodDtFont, AOD_DATE, 26, 24));
        String aodSlash = saveRes("adt_slash", renderTextSprite("/", aodDtFont, AOD_DATE, 10, 24));
        for (int i = 0; i < 10; i++) saveRes("add_" + i, renderTextSprite(String.valueOf(i), aodDtFont, AOD_DATE, 13, 24));

        // 5. Weather 28-state icons (248) + temp digits (21px)
        for (int i = 0; i < 28; i++) saveRes("wea_" + i, renderWeatherIcon(i));
        Font tFont = fontNumSemi.deriveFont(Font.PLAIN, 21f);
        for (int i = 0; i < 10; i++) saveRes("n21_" + i, renderTextSprite(String.valueOf(i), tFont, SNOW_WHITE, 14, 28));
        String n21Minus = saveRes("n21_minus", renderTextSprite("-", tFont, SNOW_WHITE, 9, 28));
        String n21Def = saveRes("n21_def", renderTextSprite("-", tFont, SNOW_WHITE, 12, 28));
        String tempDeg = saveRes("temp_deg", renderTextSprite("°", tFont, SNOW_WHITE, 12, 28));

        // 6. Bottom ring digits: Steps (17px) + HR/Battery (19px)
        Font stFont = fontNumSemi.deriveFont(Font.PLAIN, 17f);
        for (int i = 0; i < 10; i++) saveRes("st_" + i, renderTextSprite(String.valueOf(i), stFont, SNOW_WHITE, 11, 22));
        Font rbFont = fontNumBold.deriveFont(Font.BOLD, 19f);
        for (int i = 0; i < 10; i++) saveRes("rb_" + i, renderTextSprite(String.valueOf(i), rbFont, SNOW_WHITE, 12, 24));
        String rbDef = saveRes("rb_def", renderTextSprite("-", rbFont, SNOW_WHITE, 12, 24));

        // 7. Quick-action pill options (5 options) + highlight border
        String opt0 = saveRes("opt0_alipay", renderOpt0Alipay());
        String opt1 = saveRes("opt1_workout", renderOpt1Workout());
        String opt2 = saveRes("opt2_timer", renderOpt2Timer());
        String opt3 = saveRes("opt3_music", renderOpt3Music());
        String opt4 = saveRes("opt4_stress", renderOpt4Stress());
        String borderPill = saveRes("border_pill", renderBorderPill());

        // 8. Transparent hitbox for fixed clickable WIDGET containers
        String hit = saveRes("hit", blank(32, 32, true));

        // 9. Previews + AOD pixel check
        BufferedImage prevActive = renderPreviewActive(activeBg);
        BufferedImage prevAod = renderPreviewAod();
        double aodRatio = calcNonBlackRatio(prevAod);
        System.out.printf(Locale.ROOT, "AOD non-black pixel ratio: %.2f%% (limit < 10%%)%n", aodRatio);

        savePngScaled(prevActive, 226, 276, new File(previewDir, "res.png"));
        saveJpeg(prevActive, 820, 1004, new File(previewDir, "cover.jpg"), 0.86f);
        saveJpeg(prevActive, 328, 402, new File(previewDir, "icon.jpg"), 0.86f);
        saveJpeg(prevAod, 820, 1004, new File(previewDir, "aod.jpg"), 0.86f);
        if (verifyActiveOut != null) {
            verifyActiveOut.getParentFile().mkdirs();
            ImageIO.write(prevActive, "PNG", verifyActiveOut);
        }
        if (verifyAodOut != null) {
            verifyAodOut.getParentFile().mkdirs();
            ImageIO.write(prevAod, "PNG", verifyAodOut);
        }

        // 10. description.xml & watchface/watch_face_info.xml
        String descXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Minimal Titanium</title>\n" +
            "  <title-cn>极简钛金</title-cn>\n" +
            "  <author>Meraki</author>\n" +
            "  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <version>1.0.0</version>\n" +
            "  <briefInfo>原创极简钛金表盘，纯黑双色几何大字，支持步数/心率/电量三环、长按自定义快捷胶囊与细线AOD息屏显示。</briefInfo>\n" +
            "  <font>Default</font>\n" +
            "  <font-cn>默认</font-cn>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "description.xml"), descXml);

        String infoXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Minimal Titanium</title>\n" +
            "  <title-cn>极简钛金</title-cn>\n" +
            "  <version>1.0.0</version>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"极简钛金\"},\"en\":{\"title\":\"Minimal Titanium\"}}</extra>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "watchface/watch_face_info.xml"), infoXml);

        // 11. watchface/watch_face_config.xml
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
        // Header left: Weekday (52), Month (51), "/", Day hi/lo (70/71), Unread dot (72)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wk_", 7)).append("\" res_name=\"").append(resList("wk_", 7)).append("\" ambient_mode=\"0\" res_position=\"34,40\" res_position_relative=\"34,40\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mon_", 12)).append("\" res_name=\"").append(resList("mon_", 12)).append("\" ambient_mode=\"0\" res_position=\"94,40\" res_position_relative=\"94,40\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(dtSlash).append("\" res_name=\"").append(dtSlash).append("\" ambient_mode=\"0\" res_position=\"122,40\" res_position_relative=\"122,40\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"132,40\" res_position_relative=\"132,40\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"146,40\" res_position_relative=\"146,40\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(msg0).append(",").append(msg1).append("\" res_name=\"").append(msg0).append(",").append(msg1).append("\" ambient_mode=\"0\" res_position=\"166,48\" res_position_relative=\"166,48\" value_type=\"72\" unused_data_type=\"0\" />\n");
        // Header right: Weather (248) + Temp (4) + °
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wea_", 28)).append("\" res_name=\"").append(resList("wea_", 28)).append("\" ambient_mode=\"0\" res_position=\"276,38\" res_position_relative=\"276,38\" value_type=\"248\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n21_", 10)).append("\" res_name=\"").append(resList("n21_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"358,39\" res_position_relative=\"358,39\" value_type=\"4\" unused_data_type=\"0\" res_sign=\"").append(n21Minus).append("\" res_default=\"").append(n21Def).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(tempDeg).append("\" res_name=\"").append(tempDeg).append("\" ambient_mode=\"0\" res_position=\"359,39\" res_position_relative=\"359,39\" />\n");
        // Right column tier 2: Calories (1)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n21_", 10)).append("\" res_name=\"").append(resList("n21_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"296,199\" res_position_relative=\"296,199\" value_type=\"1\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Bottom 3 precision rings: Steps (161/0), HR (157/2), Battery (163/9)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"42,370,88,88\" rect_relative=\"42,370,88,88\" center_point=\"44,44\" center_point_relative=\"44,44\" radius=\"38\" line_width=\"5\" start_angle=\"0\" end_angle=\"360\" value_type=\"161\" unused_data_type=\"0\" arc_color=\"#FFD6C3A0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("st_", 10)).append("\" res_name=\"").append(resList("st_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"86,412\" res_position_relative=\"86,412\" value_type=\"0\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"161,370,88,88\" rect_relative=\"161,370,88,88\" center_point=\"44,44\" center_point_relative=\"44,44\" radius=\"38\" line_width=\"5\" start_angle=\"0\" end_angle=\"360\" value_type=\"157\" unused_data_type=\"0\" arc_color=\"#FFE86A5A\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("rb_", 10)).append("\" res_name=\"").append(resList("rb_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"205,411\" res_position_relative=\"205,411\" value_type=\"2\" unused_data_type=\"0\" res_default=\"").append(rbDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"280,370,88,88\" rect_relative=\"280,370,88,88\" center_point=\"44,44\" center_point_relative=\"44,44\" radius=\"38\" line_width=\"5\" start_angle=\"0\" end_angle=\"360\" value_type=\"163\" unused_data_type=\"0\" arc_color=\"#FF58D68D\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("rb_", 10)).append("\" res_name=\"").append(resList("rb_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"324,411\" res_position_relative=\"324,411\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // AOD Date line (ambient_mode="1"): 周六 12/26
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("awk_", 7)).append("\" res_name=\"").append(resList("awk_", 7)).append("\" ambient_mode=\"1\" res_position=\"140,362\" res_position_relative=\"140,362\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("amon_", 12)).append("\" res_name=\"").append(resList("amon_", 12)).append("\" ambient_mode=\"1\" res_position=\"198,362\" res_position_relative=\"198,362\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aodSlash).append("\" res_name=\"").append(aodSlash).append("\" ambient_mode=\"1\" res_position=\"224,362\" res_position_relative=\"224,362\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"234,362\" res_position_relative=\"234,362\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"247,362\" res_position_relative=\"247,362\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // TIME (Active stacked HH/MM + SS; AOD slender centered stacked HH/MM, NO seconds!)
        int ti = 0;
        sb.append("  <element label=\"TIME\" index=\"2\">\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hw_", 10)).append("\" res_name=\"").append(resList("hw_", 10)).append("\" ambient_mode=\"0\" res_position=\"38,98\" res_position_relative=\"38,98\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hw_", 10)).append("\" res_name=\"").append(resList("hw_", 10)).append("\" ambient_mode=\"0\" res_position=\"136,98\" res_position_relative=\"136,98\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mc_", 10)).append("\" res_name=\"").append(resList("mc_", 10)).append("\" ambient_mode=\"0\" res_position=\"38,216\" res_position_relative=\"38,216\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mc_", 10)).append("\" res_name=\"").append(resList("mc_", 10)).append("\" ambient_mode=\"0\" res_position=\"136,216\" res_position_relative=\"136,216\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ss_", 10)).append("\" res_name=\"").append(resList("ss_", 10)).append("\" ambient_mode=\"0\" res_position=\"284,112\" res_position_relative=\"284,112\" value_type=\"63\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ss_", 10)).append("\" res_name=\"").append(resList("ss_", 10)).append("\" ambient_mode=\"0\" res_position=\"324,112\" res_position_relative=\"324,112\" value_type=\"64\" unused_data_type=\"0\" />\n");
        // AOD stacked slender HH/MM
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ah_", 10)).append("\" res_name=\"").append(resList("ah_", 10)).append("\" ambient_mode=\"1\" res_position=\"109,114\" res_position_relative=\"109,114\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ah_", 10)).append("\" res_name=\"").append(resList("ah_", 10)).append("\" ambient_mode=\"1\" res_position=\"207,114\" res_position_relative=\"207,114\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("am_", 10)).append("\" res_name=\"").append(resList("am_", 10)).append("\" ambient_mode=\"1\" res_position=\"109,228\" res_position_relative=\"109,228\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("am_", 10)).append("\" res_name=\"").append(resList("am_", 10)).append("\" ambient_mode=\"1\" res_position=\"207,228\" res_position_relative=\"207,228\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // WIDGET: 1 native customizable quick-action pill (5 options) + 7 fixed click-to-jump containers
        sb.append("  <element label=\"WIDGET\" index=\"3\" is_support_option=\"true\">\n");
        sb.append("    <container index=\"0\" ambient_mode=\"0\" is_support_option=\"true\" is_move_layer=\"true\" available_option=\"0,1,2,3,4\" selected_option=\"0\" rect=\"268,264,104,52\" res_preview_border=\"").append(borderPill).append("\" />\n");
        sb.append(widgetFixed(1, 28, 26, 160, 54, 18, hit));   // 消息
        sb.append(widgetFixed(2, 262, 26, 122, 54, 21, hit));  // 天气
        sb.append(widgetFixed(3, 34, 94, 202, 236, 28, hit));  // 主时间 -> 闹钟
        sb.append(widgetFixed(4, 264, 100, 116, 70, 29, hit)); // 秒钟 -> 秒表
        sb.append(widgetFixed(5, 264, 182, 116, 64, 12, hit)); // 卡路里
        sb.append(widgetFixed(6, 40, 368, 92, 92, 10, hit));   // 步数
        sb.append(widgetFixed(7, 159, 368, 92, 92, 11, hit));  // 心率
        // 5 customizable pill options
        sb.append("    <option index=\"0\" data_type=\"27\" res_preview=\"").append(opt0).append("\">\n");
        sb.append("      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(opt0).append("\" res_name=\"").append(opt0).append("\" ambient_mode=\"0\" res_position=\"268,264\" res_position_relative=\"0,0\" />\n");
        sb.append("    </option>\n");
        sb.append("    <option index=\"1\" data_type=\"26\" res_preview=\"").append(opt1).append("\">\n");
        sb.append("      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(opt1).append("\" res_name=\"").append(opt1).append("\" ambient_mode=\"0\" res_position=\"268,264\" res_position_relative=\"0,0\" />\n");
        sb.append("    </option>\n");
        sb.append("    <option index=\"2\" data_type=\"30\" res_preview=\"").append(opt2).append("\">\n");
        sb.append("      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(opt2).append("\" res_name=\"").append(opt2).append("\" ambient_mode=\"0\" res_position=\"268,264\" res_position_relative=\"0,0\" />\n");
        sb.append("    </option>\n");
        sb.append("    <option index=\"3\" data_type=\"36\" res_preview=\"").append(opt3).append("\">\n");
        sb.append("      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(opt3).append("\" res_name=\"").append(opt3).append("\" ambient_mode=\"0\" res_position=\"268,264\" res_position_relative=\"0,0\" />\n");
        sb.append("    </option>\n");
        sb.append("    <option index=\"4\" data_type=\"16\" res_preview=\"").append(opt4).append("\">\n");
        sb.append("      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(opt4).append("\" res_name=\"").append(opt4).append("\" ambient_mode=\"0\" res_position=\"268,264\" res_position_relative=\"0,0\" />\n");
        sb.append("      <layer index=\"1\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n21_", 10)).append("\" res_name=\"").append(resList("n21_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"314,276\" res_position_relative=\"46,12\" value_type=\"26\" unused_data_type=\"0\" res_default=\"").append(n21Def).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    </option>\n");
        sb.append("  </element>\n");
        sb.append("</watchface>\n");

        writeText(new File(projDir, "watchface/watch_face_config.xml"), sb.toString());
        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
