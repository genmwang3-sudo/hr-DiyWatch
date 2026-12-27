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

/**
 * Skeleton Tourbillon v2 — Openworked Haute-Horology Regulator for Honor Watch Fit 6 (410x502, HNHD07).
 *
 * Pure OLED black canvas, single circular brushed-gold chapter ring, 3 independent non-concentric
 * mechanical axes (48-tooth gold minute wheel, 36-tooth steel hour wheel, 6 o'clock flying tourbillon
 * with 4.5-turn hairspring & blued-steel seconds tip), floating frameless HONORSansCN time numerals,
 * realistic silver moonphase, and minimal corner telemetry arcs.
 */
public class SkeletonTourbillonGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2;
    static final int CY = H / 2;

    // Monochromatic haute-horology palette (pure black + champagne gold + brushed platinum + 1 jewel accent)
    static final Color PURE_BLACK = Color.BLACK;
    static final Color CAVITY_DARK = new Color(0x09, 0x0B, 0x0E);
    static final Color CAVITY_MID = new Color(0x14, 0x18, 0x20);
    static final Color GOLD_HI = new Color(0xF0, 0xDF, 0xC0);
    static final Color GOLD = new Color(0xD8, 0xBC, 0x8C);
    static final Color GOLD_MID = new Color(0xA8, 0x8A, 0x5B);
    static final Color GOLD_DARK = new Color(0x5E, 0x4A, 0x2D);
    static final Color GOLD_AOD = new Color(0x8C, 0x76, 0x52);
    static final Color GOLD_AOD_DIM = new Color(0x46, 0x3B, 0x29);

    static final Color STEEL_HI = new Color(0xEE, 0xF1, 0xF6);
    static final Color STEEL = new Color(0xC9, 0xD0, 0xDB);
    static final Color STEEL_MID = new Color(0x7E, 0x87, 0x96);
    static final Color STEEL_DARK = new Color(0x3B, 0x41, 0x4C);

    static final Color WARM_PLATINUM = new Color(0xEA, 0xE6, 0xDE);
    static final Color CORNER_TEXT = new Color(0xC8, 0xC4, 0xBC);
    static final Color CORNER_ICON = new Color(0xC9, 0xAF, 0x7A);
    static final Color RUBY_CORE = new Color(0xB8, 0x20, 0x3A);
    static final Color RUBY_HI = new Color(0xF0, 0x70, 0x88);
    static final Color BLUED_STEEL = new Color(0x5B, 0x9B, 0xE6);

    // Non-concentric movement centers (all hands <= 51,455 px^2)
    static final int MIN_WHEEL_X = 262, MIN_WHEEL_Y = 184; // 128x128 = 16,384 px^2 (value_type=153)
    static final int HR_WHEEL_X = 138, HR_WHEEL_Y = 218;   // 104x104 = 10,816 px^2 (value_type=150)
    static final int TOURB_X = 205, TOURB_Y = 336;         // 136x136 = 18,496 px^2 (value_type=154)
    static final int MOON_X = 205, MOON_Y = 96;

    static Font fontLight;
    static Font fontReg;
    static Font fontMed;

    static File resDir, previewDir, projDir;
    static int nextResId = 1;
    static final Map<String, String> resMap = new LinkedHashMap<>();

    static String saveRes(String key, BufferedImage img) throws IOException {
        String name = String.format(Locale.ROOT, "A100_%03d.png", nextResId++);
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

    static Font loadFontOrFallback(File[] dirs, String[] names, int style) {
        for (String name : names) {
            for (File dir : dirs) {
                if (dir == null) continue;
                File f = new File(dir, name);
                if (f.exists() && f.canRead()) {
                    try {
                        return Font.createFont(Font.TRUETYPE_FONT, f);
                    } catch (Exception ignored) {}
                }
            }
        }
        return new Font(Font.SANS_SERIF, style, 20);
    }

    static void loadFonts(File fontDir, File extraFontDir) {
        File[] dirs = new File[]{extraFontDir, fontDir};
        fontLight = loadFontOrFallback(dirs, new String[]{"HONORSansCN-Light.ttf", "segoeuil.ttf", "GOTHIC.TTF", "calibril.ttf"}, Font.PLAIN);
        fontReg = loadFontOrFallback(dirs, new String[]{"HONORSansCN-Regular.ttf", "GOTHIC.TTF", "segoeui.ttf", "calibri.ttf"}, Font.PLAIN);
        fontMed = loadFontOrFallback(dirs, new String[]{"HONORSansCN-Medium.ttf", "segoeuisl.ttf", "GOTHIC.TTF", "arial.ttf"}, Font.PLAIN);
    }

    static void drawCentered(Graphics2D g, String text, Font font, Color c, float cx, float cy) {
        g.setFont(font);
        g.setColor(c);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, cx - fm.stringWidth(text) / 2f, cy + (fm.getAscent() - fm.getDescent()) / 2f);
    }

    static BufferedImage renderTextSprite(String text, Font font, Color c, int w, int h) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        drawCentered(g, text, font, c, w / 2f, h / 2f);
        g.dispose();
        return img;
    }

    // Floating frameless numeral with subtle soft drop shadow (no bloated strokes)
    static BufferedImage renderFloatingDigit(String ch, Font font, Color topC, Color botC, int w, int h, boolean shadow) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        g.setFont(font);
        FontMetrics fm = g.getFontMetrics();
        float x = (w - fm.stringWidth(ch)) / 2f;
        float y = h / 2f + (fm.getAscent() - fm.getDescent()) / 2f;
        if (shadow) {
            g.setColor(new Color(0, 0, 0, 175));
            g.drawString(ch, x, y + 2.2f);
            g.setColor(new Color(0, 0, 0, 95));
            g.drawString(ch, x + 0.8f, y + 1.2f);
        }
        g.setPaint(new GradientPaint(0, h * 0.14f, topC, 0, h * 0.86f, botC));
        g.drawString(ch, x, y);
        g.dispose();
        return img;
    }

    static BufferedImage renderFloatingColon(int w, int h, Color c, boolean shadow) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        float d = 4.4f;
        double y1 = h * 0.36 - d / 2.0, y2 = h * 0.64 - d / 2.0;
        if (shadow) {
            g.setColor(new Color(0, 0, 0, 170));
            g.fill(new Ellipse2D.Double((w - d) / 2.0, y1 + 1.8, d, d));
            g.fill(new Ellipse2D.Double((w - d) / 2.0, y2 + 1.8, d, d));
        }
        g.setColor(c);
        g.fill(new Ellipse2D.Double((w - d) / 2.0, y1, d, d));
        g.fill(new Ellipse2D.Double((w - d) / 2.0, y2, d, d));
        g.dispose();
        return img;
    }

    // Minimal monochrome line-art weather icons (24x24) in champagne white
    static BufferedImage renderMonoWeather(int idx) {
        BufferedImage img = blank(24, 24, true);
        Graphics2D g = g2(img);
        boolean night = (idx == 1 || idx == 2 || idx == 15 || idx == 20 || idx == 27);
        boolean sunny = (idx == 0 || idx == 3 || idx == 4 || idx == 26);
        boolean cloud = (idx >= 5 && idx <= 8) || idx == 16 || idx == 17 || idx == 18 || idx == 23 || idx == 24 || idx == 25;
        boolean rain = (idx >= 9 && idx <= 14) || idx == 21 || idx == 22;
        boolean snow = (idx == 19 || idx == 20 || idx == 21 || idx == 22);
        boolean thunder = (idx == 11 || idx == 12);

        g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        if (sunny || idx == 5 || idx == 6) {
            float sx = sunny ? 12f : 9.5f, sy = sunny ? 12f : 9f, r = sunny ? 4.3f : 3.2f;
            g.setColor(GOLD_HI);
            g.draw(new Ellipse2D.Double(sx - r, sy - r, r * 2, r * 2));
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(i * 45);
                g.draw(new Line2D.Double(sx + Math.cos(a) * (r + 2.0), sy + Math.sin(a) * (r + 2.0),
                        sx + Math.cos(a) * (r + 3.8), sy + Math.sin(a) * (r + 3.8)));
            }
        } else if (night && !rain && !snow) {
            Area m = new Area(new Ellipse2D.Double(6, 5.5, 12, 12));
            m.subtract(new Area(new Ellipse2D.Double(10.5, 3.8, 11.5, 11.5)));
            g.setColor(STEEL_HI);
            g.fill(m);
        }
        if (cloud || rain || snow || thunder) {
            float cy = (rain || snow || thunder) ? 10.5f : 13.5f;
            g.setColor(new Color(0x09, 0x0B, 0x0E, 210));
            g.fill(new RoundRectangle2D.Float(5, cy - 1.5f, 14, 6.5f, 4, 4));
            g.setColor(STEEL_HI);
            g.draw(new Arc2D.Double(4.5, cy - 2, 7.5, 7, 90, 180, Arc2D.OPEN));
            g.draw(new Arc2D.Double(8.5, cy - 5, 8, 8, 10, 160, Arc2D.OPEN));
            g.draw(new Arc2D.Double(13.5, cy - 1.5, 6, 6.5, -90, 180, Arc2D.OPEN));
            g.draw(new Line2D.Double(8, cy + 5, 16.5, cy + 5));
        }
        if (rain) {
            g.setColor(GOLD);
            g.draw(new Line2D.Double(8.5, 17, 7.3, 20.5));
            g.draw(new Line2D.Double(12.5, 17, 11.3, 20.5));
            g.draw(new Line2D.Double(16.5, 17, 15.3, 20.5));
        }
        if (snow) {
            g.setColor(STEEL_HI);
            g.fill(new Ellipse2D.Double(8, 17.5, 2.0, 2.0));
            g.fill(new Ellipse2D.Double(12, 19.5, 2.0, 2.0));
            g.fill(new Ellipse2D.Double(16, 17.5, 2.0, 2.0));
        }
        if (thunder) {
            g.setColor(GOLD_HI);
            g.draw(new Line2D.Double(13, 15.5, 10.8, 19));
            g.draw(new Line2D.Double(10.8, 19, 13.5, 19));
            g.draw(new Line2D.Double(13.5, 19, 11.2, 22.5));
        }
        g.dispose();
        return img;
    }

    // Luxury geometric pearl-silver moonphase on deep midnight blue (zero crater/face illusion!)
    static BufferedImage renderSilverMoon(int idx) {
        int s = 28;
        BufferedImage img = blank(s, s, true);
        Graphics2D g = g2(img);
        float c = s / 2f, r = 10.6f;

        // Deep midnight enamel sky disc + 2 pinpoint gold stars
        g.setColor(new Color(0x0D, 0x15, 0x28));
        g.fill(new Ellipse2D.Double(c - r, c - r, r * 2, r * 2));
        g.setColor(new Color(0xF0, 0xDF, 0xC0, 175));
        g.fill(new Ellipse2D.Double(c - 5.2, c - 4.2, 1.3, 1.3));
        g.fill(new Ellipse2D.Double(c + 3.6, c + 3.8, 1.1, 1.1));

        // Pure smooth pearl-silver lunar phase (no blotches)
        if (idx > 0) {
            float mr = 6.8f;
            Area moon = new Area(new Ellipse2D.Double(c - mr, c - mr, mr * 2, mr * 2));
            if (idx == 1) {
                moon.subtract(new Area(new Ellipse2D.Double(c - mr - mr * 0.52, c - mr, mr * 2, mr * 2)));
            } else if (idx == 2) {
                moon.intersect(new Area(new Rectangle2D.Double(c, c - mr, mr, mr * 2)));
            } else if (idx == 3) {
                Area add = new Area(new Rectangle2D.Double(c, c - mr, mr, mr * 2));
                add.add(new Area(new Ellipse2D.Double(c - mr * 0.45, c - mr, mr * 0.9, mr * 2)));
                moon.intersect(add);
            } else if (idx == 5) {
                Area add = new Area(new Rectangle2D.Double(c - mr, c - mr, mr, mr * 2));
                add.add(new Area(new Ellipse2D.Double(c - mr * 0.45, c - mr, mr * 0.9, mr * 2)));
                moon.intersect(add);
            } else if (idx == 6) {
                moon.intersect(new Area(new Rectangle2D.Double(c - mr, c - mr, mr, mr * 2)));
            } else if (idx == 7) {
                moon.subtract(new Area(new Ellipse2D.Double(c - mr + mr * 0.52, c - mr, mr * 2, mr * 2)));
            }
            g.setPaint(new LinearGradientPaint(c - mr, c - mr, c + mr, c + mr,
                    new float[]{0f, 1f}, new Color[]{new Color(0xF6, 0xF3, 0xEC), new Color(0xCB, 0xC4, 0xB4)}));
            g.fill(moon);
        }

        // Ultra-fine champagne rim
        g.setColor(new Color(GOLD_MID.getRed(), GOLD_MID.getGreen(), GOLD_MID.getBlue(), 165));
        g.setStroke(new BasicStroke(0.95f));
        g.draw(new Ellipse2D.Double(c - r - 0.5, c - r - 0.5, (r + 0.5) * 2, (r + 0.5) * 2));
        g.dispose();
        return img;
    }

    static void drawTinyHeart(Graphics2D g, float cx, float cy, float s, Color c) {
        g.setColor(c);
        GeneralPath h = new GeneralPath();
        h.moveTo(cx, cy + 0.85f * s);
        h.curveTo(cx - 1.08f * s, cy + 0.15f * s, cx - 1.15f * s, cy - 0.72f * s, cx - 0.52f * s, cy - 0.85f * s);
        h.curveTo(cx - 0.15f * s, cy - 0.90f * s, cx - 0.04f * s, cy - 0.62f * s, cx, cy - 0.44f * s);
        h.curveTo(cx + 0.04f * s, cy - 0.62f * s, cx + 0.15f * s, cy - 0.90f * s, cx + 0.52f * s, cy - 0.85f * s);
        h.curveTo(cx + 1.15f * s, cy - 0.72f * s, cx + 1.08f * s, cy + 0.15f * s, cx, cy + 0.85f * s);
        h.closePath();
        g.fill(h);
    }

    static void drawTinyBattery(Graphics2D g, float cx, float cy, Color c) {
        g.setColor(c);
        g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new RoundRectangle2D.Float(cx - 6.5f, cy - 3.2f, 11.5f, 6.4f, 1.8f, 1.8f));
        g.fill(new RoundRectangle2D.Float(cx + 5.6f, cy - 1.4f, 1.5f, 2.8f, 0.7f, 0.7f));
        g.fill(new RoundRectangle2D.Float(cx - 4.9f, cy - 1.7f, 6.8f, 3.4f, 0.8f, 0.8f));
    }

    static void drawTinyStepMark(Graphics2D g, float cx, float cy, Color c) {
        g.setColor(c);
        g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx - 5.0, cy + 3.5, cx - 5.0, cy + 0.5));
        g.draw(new Line2D.Double(cx - 1.5, cy + 3.5, cx - 1.5, cy - 2.0));
        g.draw(new Line2D.Double(cx + 2.0, cy + 3.5, cx + 2.0, cy - 4.2));
    }

    static void drawRubyJewel(Graphics2D g, float cx, float cy, float r) {
        // Brushed steel bevel collar + deep faceted ruby jewel
        g.setColor(STEEL_DARK);
        g.fill(new Ellipse2D.Double(cx - r - 1.6, cy - r - 1.6, (r + 1.6) * 2, (r + 1.6) * 2));
        g.setColor(GOLD_MID);
        g.setStroke(new BasicStroke(0.85f));
        g.draw(new Ellipse2D.Double(cx - r - 1.1, cy - r - 1.1, (r + 1.1) * 2, (r + 1.1) * 2));
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx - r * 0.35f, cy - r * 0.35f), r * 1.25f,
                new float[]{0f, 0.55f, 1f},
                new Color[]{RUBY_HI, RUBY_CORE, new Color(0x4E, 0x0A, 0x18)}));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        g.setColor(new Color(255, 255, 255, 160));
        g.fill(new Ellipse2D.Double(cx - r * 0.45, cy - r * 0.48, r * 0.42, r * 0.32));
    }

    // Fine precision Swiss gear (thin teeth, slender spokes, brushed metallic sheen)
    static BufferedImage renderPrecisionGear(int size, int teeth, double rOuter, double rRoot, double rInner,
                                             int spokes, Color hi, Color mid, Color dark, boolean goldAccent) {
        BufferedImage img = blank(size, size, true);
        Graphics2D g = g2(img);
        double c = size / 2.0;

        // 1. Fine involute-style tooth ring
        GeneralPath gear = new GeneralPath();
        int steps = teeth * 4;
        for (int i = 0; i < steps; i++) {
            double ang = (Math.PI * 2.0 * i) / steps - Math.PI / 2.0;
            int phase = i % 4;
            double r = (phase == 1 || phase == 2) ? rOuter : rRoot;
            double px = c + Math.cos(ang) * r;
            double py = c + Math.sin(ang) * r;
            if (i == 0) gear.moveTo(px, py); else gear.lineTo(px, py);
        }
        gear.closePath();

        // Subtract inner cutout
        Area ring = new Area(gear);
        ring.subtract(new Area(new Ellipse2D.Double(c - rInner, c - rInner, rInner * 2, rInner * 2)));
        g.setPaint(new LinearGradientPaint(0, (float) (c - rOuter), size, (float) (c + rOuter),
                new float[]{0f, 0.38f, 0.72f, 1f}, new Color[]{hi, mid, dark, mid}));
        g.fill(ring);

        // Inner bevel hairline
        g.setColor(new Color(hi.getRed(), hi.getGreen(), hi.getBlue(), 140));
        g.setStroke(new BasicStroke(0.9f));
        g.draw(new Ellipse2D.Double(c - rInner, c - rInner, rInner * 2, rInner * 2));
        g.setColor(new Color(0, 0, 0, 90));
        g.draw(new Ellipse2D.Double(c - rRoot + 0.8, c - rRoot + 0.8, (rRoot - 0.8) * 2, (rRoot - 0.8) * 2));

        // 2. Slender tapered radial spokes
        for (int s = 0; s < spokes; s++) {
            double a = (Math.PI * 2.0 * s) / spokes - Math.PI / 2.0;
            double perp = a + Math.PI / 2.0;
            double w1 = 2.6, w2 = 1.4;
            double r0 = 7.0, r1 = rInner + 1.0;
            GeneralPath sp = new GeneralPath();
            sp.moveTo(c + Math.cos(a) * r0 + Math.cos(perp) * w1, c + Math.sin(a) * r0 + Math.sin(perp) * w1);
            sp.lineTo(c + Math.cos(a) * r1 + Math.cos(perp) * w2, c + Math.sin(a) * r1 + Math.sin(perp) * w2);
            sp.lineTo(c + Math.cos(a) * r1 - Math.cos(perp) * w2, c + Math.sin(a) * r1 - Math.sin(perp) * w2);
            sp.lineTo(c + Math.cos(a) * r0 - Math.cos(perp) * w1, c + Math.sin(a) * r0 - Math.sin(perp) * w1);
            sp.closePath();
            g.setPaint(new GradientPaint((float) (c + Math.cos(a) * r0), (float) (c + Math.sin(a) * r0), mid,
                    (float) (c + Math.cos(a) * r1), (float) (c + Math.sin(a) * r1), hi));
            g.fill(sp);
            // Tiny blued/gold pointer marker along spoke 0 (top) so rotation reads naturally
            if (s == 0) {
                g.setColor(goldAccent ? GOLD_HI : BLUED_STEEL);
                g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(c + Math.cos(a) * (rInner - 10), c + Math.sin(a) * (rInner - 10),
                        c + Math.cos(a) * (rOuter - 1.5), c + Math.sin(a) * (rOuter - 1.5)));
            }
        }

        // 3. Slender central collet + tiny jewel eye
        g.setColor(mid);
        g.fill(new Ellipse2D.Double(c - 8.5, c - 8.5, 17, 17));
        g.setColor(hi);
        g.setStroke(new BasicStroke(0.8f));
        g.draw(new Ellipse2D.Double(c - 8.5, c - 8.5, 17, 17));
        drawRubyJewel(g, (float) c, (float) c, 2.8f);

        g.dispose();
        return img;
    }

    // 6 o'clock Flying Tourbillon cage (136x136, rotating 1 rev/min via value_type=154)
    static BufferedImage renderTourbillonCage() {
        int s = 136;
        BufferedImage img = blank(s, s, true);
        Graphics2D g = g2(img);
        double c = s / 2.0;

        // 1. Delicate gold balance wheel rim with 12 micro inertia poising weights
        double rBal = 47.0;
        g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setPaint(new LinearGradientPaint(0, (float) (c - rBal), s, (float) (c + rBal),
                new float[]{0f, 0.5f, 1f}, new Color[]{GOLD_HI, GOLD, GOLD_DARK}));
        g.draw(new Ellipse2D.Double(c - rBal, c - rBal, rBal * 2, rBal * 2));
        for (int i = 0; i < 12; i++) {
            double a = Math.toRadians(i * 30.0);
            double wx = c + Math.cos(a) * (rBal + 3.2);
            double wy = c + Math.sin(a) * (rBal + 3.2);
            g.setColor(GOLD_HI);
            g.fill(new Ellipse2D.Double(wx - 1.3, wy - 1.3, 2.6, 2.6));
        }

        // 2. Ultra-slender outer titanium carriage ring
        double rCar = 56.5;
        g.setStroke(new BasicStroke(1.2f));
        g.setColor(new Color(STEEL.getRed(), STEEL.getGreen(), STEEL.getBlue(), 185));
        g.draw(new Ellipse2D.Double(c - rCar, c - rCar, rCar * 2, rCar * 2));

        // 3. Swiss Lyre-inspired 3-arm flying bridge (refined tapering curves, no spinner blobs!)
        for (int i = 0; i < 3; i++) {
            double a = Math.toRadians(i * 120.0 - 90.0);
            AffineTransform old = g.getTransform();
            g.rotate(a, c, c);
            GeneralPath arm = new GeneralPath();
            arm.moveTo(c + 9.0, c - 2.3);
            arm.curveTo(c + 24.0, c - 5.2, c + 39.0, c - 2.6, c + 55.8, c - 1.1);
            arm.lineTo(c + 55.8, c + 1.1);
            arm.curveTo(c + 39.0, c + 2.6, c + 24.0, c + 5.2, c + 9.0, c + 2.3);
            arm.closePath();
            g.setPaint(new GradientPaint((float) (c + 8), (float) c, STEEL_HI, (float) (c + 56), (float) c, STEEL_MID));
            g.fill(arm);
            g.setColor(new Color(0, 0, 0, 75));
            g.setStroke(new BasicStroke(0.6f));
            g.draw(arm);
            // Tiny polished gold screw on each arm
            g.setColor(GOLD_HI);
            g.fill(new Ellipse2D.Double(c + 28.0 - 1.5, c - 1.5, 3.0, 3.0));
            g.setTransform(old);
        }

        // 4. Fine blued-steel seconds pointer tip at 12 o'clock (0 deg)
        GeneralPath ptr = new GeneralPath();
        ptr.moveTo(c, c - 64.0);
        ptr.lineTo(c + 2.3, c - 53.0);
        ptr.lineTo(c - 2.3, c - 53.0);
        ptr.closePath();
        g.setColor(BLUED_STEEL);
        g.fill(ptr);

        // 5. Delicate center collet + micro ruby jewel
        g.setColor(STEEL_HI);
        g.fill(new Ellipse2D.Double(c - 9.0, c - 9.0, 18, 18));
        g.setColor(STEEL_DARK);
        g.setStroke(new BasicStroke(0.8f));
        g.draw(new Ellipse2D.Double(c - 9.0, c - 9.0, 18, 18));
        drawRubyJewel(g, (float) c, (float) c, 3.2f);

        g.dispose();
        return img;
    }

    static BufferedImage renderActiveBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // 1. Deep openworked circular movement cavity (no outer rectangular frame, no screws!)
        double rDial = 188.0;
        Shape dialClip = new Ellipse2D.Double(CX - rDial, CY - rDial, rDial * 2, rDial * 2);
        Shape oldClip = g.getClip();
        g.setClip(dialClip);
        g.setPaint(new RadialGradientPaint(new Point2D.Float(CX, CY - 20), (float) rDial,
                new float[]{0f, 0.72f, 1f},
                new Color[]{CAVITY_MID, CAVITY_DARK, new Color(0x04, 0x05, 0x07)}));
        g.fillRect(0, 0, W, H);

        // Subtle perlage / circular graining hairlines inside dark cavity
        g.setColor(new Color(0xFF, 0xFF, 0xFF, 7));
        g.setStroke(new BasicStroke(0.8f));
        for (int r = 42; r < 186; r += 18) {
            g.draw(new Ellipse2D.Double(CX - r, CY - r, r * 2, r * 2));
        }

        // Brushed movement skeleton bridges anchoring both wheels to the mainplate
        g.setStroke(new BasicStroke(12f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0x16, 0x1A, 0x22));
        g.draw(new Line2D.Double(52, 256, HR_WHEEL_X, HR_WHEEL_Y));
        g.draw(new Line2D.Double(HR_WHEEL_X, HR_WHEEL_Y, MIN_WHEEL_X, MIN_WHEEL_Y));
        g.draw(new Line2D.Double(MIN_WHEEL_X, MIN_WHEEL_Y, 362, 166));
        g.setStroke(new BasicStroke(0.8f));
        g.setColor(new Color(0x38, 0x3F, 0x4C, 130));
        g.draw(new Line2D.Double(56, 249, HR_WHEEL_X - 2, HR_WHEEL_Y - 6));
        g.draw(new Line2D.Double(MIN_WHEEL_X + 2, MIN_WHEEL_Y - 6, 358, 159));
        // Tiny slotted gold bridge screws
        for (int[] sc : new int[][]{{74, 248}, {340, 174}}) {
            g.setColor(GOLD_MID);
            g.fill(new Ellipse2D.Double(sc[0] - 2.6, sc[1] - 2.6, 5.2, 5.2));
            g.setColor(new Color(0x12, 0x14, 0x18));
            g.setStroke(new BasicStroke(0.8f));
            g.draw(new Line2D.Double(sc[0] - 2.0, sc[1] - 1.2, sc[0] + 2.0, sc[1] + 1.2));
        }

        // Recessed gear well shadows for subtle 3D depth
        g.setColor(new Color(0, 0, 0, 145));
        g.fill(new Ellipse2D.Double(MIN_WHEEL_X - 64, MIN_WHEEL_Y - 64, 128, 128));
        g.fill(new Ellipse2D.Double(HR_WHEEL_X - 52, HR_WHEEL_Y - 52, 104, 104));

        // 6 o'clock recessed tourbillon aperture + 4.5-turn Archimedes hairspring + 60-tick ring
        g.setColor(new Color(0x05, 0x06, 0x09));
        g.fill(new Ellipse2D.Double(TOURB_X - 66, TOURB_Y - 66, 132, 132));
        g.setColor(new Color(GOLD_MID.getRed(), GOLD_MID.getGreen(), GOLD_MID.getBlue(), 85));
        g.setStroke(new BasicStroke(0.9f));
        g.draw(new Ellipse2D.Double(TOURB_X - 66, TOURB_Y - 66, 132, 132));

        // Hairline 60-second scale around tourbillon window
        for (int i = 0; i < 60; i++) {
            double a = Math.toRadians(i * 6.0 - 90.0);
            boolean major = (i % 5 == 0);
            double r0 = major ? 58.0 : 61.0, r1 = 64.5;
            g.setColor(major ? GOLD : new Color(0x4E, 0x55, 0x62));
            g.setStroke(new BasicStroke(major ? 1.1f : 0.7f));
            g.draw(new Line2D.Double(TOURB_X + Math.cos(a) * r0, TOURB_Y + Math.sin(a) * r0,
                    TOURB_X + Math.cos(a) * r1, TOURB_Y + Math.sin(a) * r1));
        }

        // Delicate 4.5-turn blued-steel gradient hairspring underneath the flying cage
        for (int k = 0; k < 180; k++) {
            double t0 = k / 180.0, t1 = (k + 1) / 180.0;
            double a0 = t0 * Math.PI * 2.0 * 4.5, a1 = t1 * Math.PI * 2.0 * 4.5;
            double r0 = 7.5 + t0 * 28.5, r1 = 7.5 + t1 * 28.5;
            int alpha = (int) (35 + t0 * 65);
            g.setColor(new Color(0x52, 0x7A, 0xB0, alpha));
            g.setStroke(new BasicStroke(1.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(TOURB_X + Math.cos(a0) * r0, TOURB_Y + Math.sin(a0) * r0,
                    TOURB_X + Math.cos(a1) * r1, TOURB_Y + Math.sin(a1) * r1));
        }

        // Soft feathered horizontal smoked-sapphire band behind floating time (eliminates gear interference, no hard plate/screws)
        g.setPaint(new LinearGradientPaint(0, 140, 0, 244,
                new float[]{0f, 0.25f, 0.75f, 1f},
                new Color[]{new Color(0, 0, 0, 0), new Color(4, 5, 8, 195), new Color(4, 5, 8, 195), new Color(0, 0, 0, 0)}));
        g.fillRect(0, 140, W, 104);
        g.setClip(oldClip);

        // 2. Single ultra-refined circular chapter ring + 60 hairline ticks
        g.setColor(new Color(GOLD_DARK.getRed(), GOLD_DARK.getGreen(), GOLD_DARK.getBlue(), 150));
        g.setStroke(new BasicStroke(1.1f));
        g.draw(dialClip);
        for (int i = 0; i < 60; i++) {
            double a = Math.toRadians(i * 6.0 - 90.0);
            boolean hour = (i % 5 == 0);
            if (i == 0) {
                // Double baton index at 12 o'clock
                for (double off : new double[]{-3.0, 3.0}) {
                    double b = Math.toRadians(-90.0 + off * 0.45);
                    g.setColor(GOLD_HI);
                    g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g.draw(new Line2D.Double(CX + Math.cos(b) * 172, CY + Math.sin(b) * 172,
                            CX + Math.cos(b) * 185, CY + Math.sin(b) * 185));
                }
            } else if (hour) {
                g.setColor(GOLD);
                g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(CX + Math.cos(a) * 174, CY + Math.sin(a) * 174,
                        CX + Math.cos(a) * 185, CY + Math.sin(a) * 185));
            } else {
                g.setColor(new Color(0x46, 0x4A, 0x54));
                g.setStroke(new BasicStroke(0.8f));
                g.draw(new Line2D.Double(CX + Math.cos(a) * 179, CY + Math.sin(a) * 179,
                        CX + Math.cos(a) * 185, CY + Math.sin(a) * 185));
            }
        }

        // 3. Minimal corner dark arc tracks with subtle range ticks (pulled inside Fit 6 safe zone)
        g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0x26, 0x29, 0x31));
        g.draw(new Arc2D.Double(CX - 196, CY - 196, 392, 392, 198, 36, Arc2D.OPEN));
        g.draw(new Arc2D.Double(CX - 196, CY - 196, 392, 392, -54, 36, Arc2D.OPEN));

        // Cohesive champagne-gold tiny corner glyphs (aligned strictly above their numeric centers)
        drawTinyHeart(g, 52, 412, 5.0f, CORNER_ICON);
        drawTinyBattery(g, 358, 412, CORNER_ICON);
        drawTinyStepMark(g, 178, 460, CORNER_ICON);

        g.dispose();
        return img;
    }

    static BufferedImage renderAodBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);
        // 12 champagne hour indices (brighter cardinal 12/3/6/9)
        for (int i = 0; i < 12; i++) {
            boolean cardinal = (i % 3 == 0);
            double a = Math.toRadians(i * 30.0 - 90.0);
            g.setColor(cardinal ? GOLD_AOD : GOLD_AOD_DIM);
            g.setStroke(new BasicStroke(cardinal ? 1.8f : 1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(CX + Math.cos(a) * (cardinal ? 172 : 177), CY + Math.sin(a) * (cardinal ? 172 : 177),
                    CX + Math.cos(a) * 185, CY + Math.sin(a) * 185));
        }
        // Subtle 6 o'clock tourbillon silhouette (18% opacity 3-arm bridge + ring, never empty circle)
        g.setColor(new Color(0x4E, 0x41, 0x2D));
        g.setStroke(new BasicStroke(1.0f));
        g.draw(new Ellipse2D.Double(TOURB_X - 54, TOURB_Y - 54, 108, 108));
        g.setColor(new Color(0x36, 0x2D, 0x1F));
        g.draw(new Ellipse2D.Double(TOURB_X - 42, TOURB_Y - 42, 84, 84));
        for (int i = 0; i < 3; i++) {
            double a = Math.toRadians(i * 120.0 - 90.0);
            g.draw(new Line2D.Double(TOURB_X + Math.cos(a) * 8, TOURB_Y + Math.sin(a) * 8,
                    TOURB_X + Math.cos(a) * 53, TOURB_Y + Math.sin(a) * 53));
        }
        g.fill(new Ellipse2D.Double(TOURB_X - 4, TOURB_Y - 4, 8, 8));
        g.dispose();
        return img;
    }

    static BufferedImage renderPreviewActive(BufferedImage bg, BufferedImage hrGear, BufferedImage minGear, BufferedImage cage) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Rotate gears to aesthetic 10:09:38 pose
        AffineTransform old = g.getTransform();
        g.rotate(Math.toRadians(304.5), HR_WHEEL_X, HR_WHEEL_Y);
        g.drawImage(hrGear, HR_WHEEL_X - hrGear.getWidth() / 2, HR_WHEEL_Y - hrGear.getHeight() / 2, null);
        g.setTransform(old);

        g.rotate(Math.toRadians(54.0), MIN_WHEEL_X, MIN_WHEEL_Y);
        g.drawImage(minGear, MIN_WHEEL_X - minGear.getWidth() / 2, MIN_WHEEL_Y - minGear.getHeight() / 2, null);
        g.setTransform(old);

        g.rotate(Math.toRadians(228.0), TOURB_X, TOURB_Y);
        g.drawImage(cage, TOURB_X - cage.getWidth() / 2, TOURB_Y - cage.getHeight() / 2, null);
        g.setTransform(old);

        // 12 o'clock luxury pearl-silver moonphase on midnight blue
        g.drawImage(renderSilverMoon(3), MOON_X - 14, MOON_Y - 14, null);

        // Elliptical radial feathered smoked-sapphire halo (never clips outer champagne ring!)
        g.setPaint(new RadialGradientPaint(
                new Rectangle2D.Float(CX - 130, 140, 260, 106),
                new float[]{0f, 0.58f, 1f},
                new Color[]{new Color(4, 5, 8, 210), new Color(4, 5, 8, 125), new Color(4, 5, 8, 0)},
                MultipleGradientPaint.CycleMethod.NO_CYCLE));
        g.fill(new Ellipse2D.Double(CX - 130, 140, 260, 106));

        // Floating warm-platinum time 10:09 (crisp horological Medium weight)
        Font tFont = fontMed.deriveFont(Font.PLAIN, 62f);
        g.drawImage(renderFloatingDigit("1", tFont, new Color(0xFA, 0xF7, 0xF0), new Color(0xE4, 0xDF, 0xD6), 42, 68, true), 111, 158, null);
        g.drawImage(renderFloatingDigit("0", tFont, new Color(0xFA, 0xF7, 0xF0), new Color(0xE4, 0xDF, 0xD6), 42, 68, true), 152, 158, null);
        g.drawImage(renderFloatingColon(18, 68, GOLD_HI, true), 196, 158, null);
        g.drawImage(renderFloatingDigit("0", tFont, new Color(0xFA, 0xF7, 0xF0), new Color(0xE4, 0xDF, 0xD6), 42, 68, true), 216, 158, null);
        g.drawImage(renderFloatingDigit("9", tFont, new Color(0xFA, 0xF7, 0xF0), new Color(0xE4, 0xDF, 0xD6), 42, 68, true), 257, 158, null);

        // Corner subtle info (pulled inward inside Fit 6 safe zone, unified warm silver + champagne)
        drawCentered(g, "周日 12/27", fontLight.deriveFont(Font.PLAIN, 16.5f), CORNER_TEXT, 82, 42);
        g.drawImage(renderMonoWeather(0), 302, 30, null);
        drawCentered(g, "18°", fontLight.deriveFont(Font.PLAIN, 17.5f), CORNER_TEXT, 348, 42);

        // Corner thin arcs (HR 157, Battery 163)
        g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(GOLD_MID);
        g.draw(new Arc2D.Double(CX - 196, CY - 196, 392, 392, 198, 22, Arc2D.OPEN));
        g.setColor(GOLD);
        g.draw(new Arc2D.Double(CX - 196, CY - 196, 392, 392, -54, 29, Arc2D.OPEN));

        drawCentered(g, "74", fontLight.deriveFont(Font.PLAIN, 16.5f), CORNER_TEXT, 52, 434);
        drawCentered(g, "84%", fontLight.deriveFont(Font.PLAIN, 16.5f), CORNER_TEXT, 358, 434);
        drawCentered(g, "8420", fontLight.deriveFont(Font.PLAIN, 16f), CORNER_TEXT, 212, 460);

        g.dispose();
        return p;
    }

    static BufferedImage renderPreviewAod(BufferedImage aodBg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(aodBg, 0, 0, null);
        Font aFont = fontLight.deriveFont(Font.PLAIN, 62f);
        g.drawImage(renderFloatingDigit("1", aFont, GOLD_HI, GOLD_AOD, 42, 68, false), 111, 158, null);
        g.drawImage(renderFloatingDigit("0", aFont, GOLD_HI, GOLD_AOD, 42, 68, false), 152, 158, null);
        g.drawImage(renderFloatingColon(18, 68, GOLD_AOD, false), 196, 158, null);
        g.drawImage(renderFloatingDigit("0", aFont, GOLD_HI, GOLD_AOD, 42, 68, false), 216, 158, null);
        g.drawImage(renderFloatingDigit("9", aFont, GOLD_HI, GOLD_AOD, 42, 68, false), 257, 158, null);
        drawCentered(g, "周日 12/27", fontLight.deriveFont(Font.PLAIN, 16f), GOLD_AOD, CX, 114);
        g.dispose();
        return p;
    }

    static double calcNonBlackRatio(BufferedImage img) {
        int nb = 0, total = img.getWidth() * img.getHeight();
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if ((img.getRGB(x, y) & 0xFFFFFF) != 0) nb++;
            }
        }
        return (nb * 100.0) / total;
    }

    static void saveJpeg(BufferedImage src, int tw, int th, File out, float quality) throws IOException {
        BufferedImage scaled = new BufferedImage(tw, th, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = g2(scaled);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(src, 0, 0, tw, th, null);
        g.dispose();
        ImageWriter w = ImageIO.getImageWritersByFormatName("jpg").next();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            w.setOutput(ios);
            ImageWriteParam p = w.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(quality);
            w.write(null, new IIOImage(scaled, null, null), p);
        } finally {
            w.dispose();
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

    static void writeText(File f, String content) throws IOException {
        try (Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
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

    static String handLayer(int idx, String res, int size, int dialX, int dialY, int vt) {
        int half = size / 2;
        int rx = dialX - half, ry = dialY - half;
        return "    <layer index=\"" + idx + "\" draw_type=\"HAND_RES\" ambient_mode=\"0\" res_active_left=\"" + res
                + "\" res_name=\"" + res + "\" rotate_start_angel=\"0\" rotate_end_angel=\"360\" rotate_point_hand=\""
                + half + "," + half + "\" rotate_point_angel=\"" + dialX + "," + dialY + "\" rotate_rect=\""
                + rx + "," + ry + "," + size + "," + size + "\" rotate_rect_relative=\"" + rx + "," + ry + ","
                + size + "," + size + "\" is_rotate_type=\"0\" value_type=\"" + vt + "\" rotation_center_x=\""
                + dialX + "\" rotation_center_y=\"" + dialY + "\" center_x=\"" + half + "\" center_y=\"" + half + "\" />\n";
    }

    static String widgetFixed(int idx, int x, int y, int w, int h, int dt, String hit) {
        return "    <container index=\"" + idx + "\" ambient_mode=\"0\" is_support_option=\"false\" rect=\""
                + x + "," + y + "," + w + "," + h + "\" data_type=\"" + dt + "\">\n"
                + "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + hit + "\" res_name=\"" + hit
                + "\" ambient_mode=\"0\" res_position=\"" + x + "," + y + "\" res_position_relative=\"0,0\" />\n"
                + "    </container>\n";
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

        // 3 precision non-concentric mechanical wheels/cages (slightly softened highlights so 10:09 pops crisply)
        BufferedImage hrGear = renderPrecisionGear(104, 24, 48.0, 42.5, 35.5, 6, new Color(0xC4, 0xCC, 0xD8), STEEL, STEEL_DARK, false);
        BufferedImage minGear = renderPrecisionGear(128, 32, 60.0, 54.0, 46.5, 5, new Color(0xD6, 0xBE, 0x96), GOLD, GOLD_DARK, true);
        BufferedImage cage = renderTourbillonCage();
        String hrGearName = saveRes("gear_hr", hrGear);
        String minGearName = saveRes("gear_min", minGear);
        String cageName = saveRes("cage_sec", cage);

        // Elliptical radial feathered smoked-sapphire halo placed above gears & below floating HH:MM
        BufferedImage veil = blank(260, 106, true);
        Graphics2D vg = g2(veil);
        vg.setPaint(new RadialGradientPaint(
                new Rectangle2D.Float(0, 0, 260, 106),
                new float[]{0f, 0.58f, 1f},
                new Color[]{new Color(4, 5, 8, 210), new Color(4, 5, 8, 125), new Color(4, 5, 8, 0)},
                MultipleGradientPaint.CycleMethod.NO_CYCLE));
        vg.fill(new Ellipse2D.Double(0, 0, 260, 106));
        vg.dispose();
        String veilName = saveRes("time_veil", veil);

        // Floating warm-platinum HH:MM digits (crisp horological Medium weight)
        Font tFont = fontMed.deriveFont(Font.PLAIN, 62f);
        Font aFont = fontLight.deriveFont(Font.PLAIN, 62f);
        for (int i = 0; i < 10; i++) {
            saveRes("tm_" + i, renderFloatingDigit(String.valueOf(i), tFont, new Color(0xFA, 0xF7, 0xF0), new Color(0xE4, 0xDF, 0xD6), 42, 68, true));
            saveRes("at_" + i, renderFloatingDigit(String.valueOf(i), aFont, GOLD_HI, GOLD_AOD, 42, 68, false));
        }
        String tColon = saveRes("t_colon", renderFloatingColon(18, 68, GOLD_HI, true));
        String aColon = saveRes("a_colon", renderFloatingColon(18, 68, GOLD_AOD, false));

        // Realistic silver moonphase (8 states, 116)
        for (int i = 0; i < 8; i++) saveRes("moon_" + i, renderSilverMoon(i));

        // Corner dates & telemetry sprites (unified warm silver CORNER_TEXT)
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        Font dFont = fontLight.deriveFont(Font.PLAIN, 16.5f);
        for (int i = 0; i < 7; i++) {
            saveRes("wk_" + i, renderTextSprite(weeks[i], dFont, CORNER_TEXT, 38, 22));
            saveRes("awk_" + i, renderTextSprite(weeks[i], fontLight.deriveFont(Font.PLAIN, 16f), GOLD_AOD, 38, 22));
        }
        for (int i = 0; i < 12; i++) {
            saveRes("mon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), dFont, CORNER_TEXT, 22, 22));
            saveRes("amon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), fontLight.deriveFont(Font.PLAIN, 16f), GOLD_AOD, 22, 22));
        }
        String dSlash = saveRes("d_slash", renderTextSprite("/", dFont, STEEL_MID, 9, 22));
        String aSlash = saveRes("a_slash", renderTextSprite("/", fontLight.deriveFont(Font.PLAIN, 16f), GOLD_AOD_DIM, 9, 22));
        for (int i = 0; i < 10; i++) {
            saveRes("dd_" + i, renderTextSprite(String.valueOf(i), dFont, CORNER_TEXT, 10, 22));
            saveRes("add_" + i, renderTextSprite(String.valueOf(i), fontLight.deriveFont(Font.PLAIN, 16f), GOLD_AOD, 10, 22));
            saveRes("tp_" + i, renderTextSprite(String.valueOf(i), fontLight.deriveFont(Font.PLAIN, 17.5f), CORNER_TEXT, 11, 24));
            saveRes("sm_" + i, renderTextSprite(String.valueOf(i), fontLight.deriveFont(Font.PLAIN, 16.5f), CORNER_TEXT, 10, 22));
            saveRes("st_" + i, renderTextSprite(String.valueOf(i), fontLight.deriveFont(Font.PLAIN, 16f), CORNER_TEXT, 10, 22));
        }
        for (int i = 0; i < 28; i++) saveRes("wea_" + i, renderMonoWeather(i));
        String tpMinus = saveRes("tp_minus", renderTextSprite("-", fontLight.deriveFont(Font.PLAIN, 17.5f), CORNER_TEXT, 8, 24));
        String tpDef = saveRes("tp_def", renderTextSprite("-", fontLight.deriveFont(Font.PLAIN, 17.5f), CORNER_TEXT, 10, 24));
        String tpDeg = saveRes("tp_deg", renderTextSprite("°", fontLight.deriveFont(Font.PLAIN, 17.5f), CORNER_TEXT, 9, 24));
        String batPct = saveRes("bat_pct", renderTextSprite("%", fontLight.deriveFont(Font.PLAIN, 13.5f), STEEL_MID, 14, 22));
        String hrDef = saveRes("hr_def", renderTextSprite("-", fontLight.deriveFont(Font.PLAIN, 16.5f), CORNER_TEXT, 10, 22));
        // Tiny unread dot (6x6)
        String msg0 = saveRes("msg_0", blank(6, 6, true));
        BufferedImage m1 = blank(6, 6, true);
        Graphics2D mg = g2(m1); mg.setColor(RUBY_CORE); mg.fill(new Ellipse2D.Double(0.5, 0.5, 5, 5)); mg.dispose();
        String msg1 = saveRes("msg_1", m1);
        String hit = saveRes("hit", blank(8, 8, true));

        BufferedImage prevActive = renderPreviewActive(activeBg, hrGear, minGear, cage);
        BufferedImage prevAod = renderPreviewAod(aodBg);
        System.out.printf(Locale.ROOT, "SkeletonTourbillon v2 AOD non-black pixel ratio: %.2f%% (limit < 10%%)%n", calcNonBlackRatio(prevAod));

        savePngScaled(prevActive, 205, 251, new File(previewDir, "res.png"));
        saveJpeg(prevActive, 820, 1004, new File(previewDir, "cover.jpg"), 0.88f);
        saveJpeg(prevActive, 410, 502, new File(previewDir, "icon.jpg"), 0.88f);
        saveJpeg(prevAod, 820, 1004, new File(previewDir, "aod.jpg"), 0.88f);
        if (verifyActiveOut != null) { verifyActiveOut.getParentFile().mkdirs(); ImageIO.write(prevActive, "PNG", verifyActiveOut); }
        if (verifyAodOut != null) { verifyAodOut.getParentFile().mkdirs(); ImageIO.write(prevAod, "PNG", verifyAodOut); }

        writeText(new File(projDir, "description.xml"),
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<HnTheme>\n" +
            "  <title>Skeleton Tourbillon</title>\n" +
            "  <title-cn>三轴镂空陀飞轮</title-cn>\n" +
            "  <author>Meraki</author>\n  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n  <version>2.0.0</version>\n" +
            "  <briefInfo>高级制表镂空三轴机械表盘 v2：精钢与香槟金双偏心细齿齿轮 + 6 点位飞行陀飞轮笼架（配阿基米德游丝与烤蓝秒尖）+ 写实银月相 + 无框悬浮数字与极简香槟 AOD。</briefInfo>\n" +
            "  <font>Default</font>\n  <font-cn>默认</font-cn>\n</HnTheme>\n");

        writeText(new File(projDir, "watchface/watch_face_info.xml"),
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<HnTheme>\n" +
            "  <title>Skeleton Tourbillon</title>\n  <title-cn>三轴镂空陀飞轮</title-cn>\n" +
            "  <version>2.0.0</version>\n  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"三轴镂空陀飞轮\"},\"en\":{\"title\":\"Skeleton Tourbillon\"}}</extra>\n</HnTheme>\n");

        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<watchface>\n");
        sb.append("  <element label=\"BACKGROUND\" index=\"0\">\n");
        sb.append("    <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(bgName).append("\" res_name=\"").append(bgName).append("\" ambient_mode=\"0\" res_position=\"0,0\" res_position_relative=\"0,0\" />\n");
        sb.append("    <layer index=\"1\" draw_type=\"SINGLE_RES\" res_active=\"").append(aodBgName).append("\" res_name=\"").append(aodBgName).append("\" ambient_mode=\"1\" res_position=\"0,0\" res_position_relative=\"0,0\" />\n");
        sb.append("  </element>\n");

        int di = 0;
        sb.append("  <element label=\"DATE\" index=\"1\">\n");
        // 12 o'clock realistic silver moonphase (116)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("moon_", 8)).append("\" res_name=\"").append(resList("moon_", 8)).append("\" ambient_mode=\"0\" res_position=\"").append(MOON_X - 14).append(",").append(MOON_Y - 14).append("\" res_position_relative=\"").append(MOON_X - 14).append(",").append(MOON_Y - 14).append("\" value_type=\"116\" unused_data_type=\"0\" />\n");
        // Top-left weekday + date + tiny unread dot (pulled inside Fit 6 safe zone)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wk_", 7)).append("\" res_name=\"").append(resList("wk_", 7)).append("\" ambient_mode=\"0\" res_position=\"38,31\" res_position_relative=\"38,31\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mon_", 12)).append("\" res_name=\"").append(resList("mon_", 12)).append("\" ambient_mode=\"0\" res_position=\"78,31\" res_position_relative=\"78,31\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(dSlash).append("\" res_name=\"").append(dSlash).append("\" ambient_mode=\"0\" res_position=\"100,31\" res_position_relative=\"100,31\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"109,31\" res_position_relative=\"109,31\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"119,31\" res_position_relative=\"119,31\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(msg0).append(",").append(msg1).append("\" res_name=\"").append(msg0).append(",").append(msg1).append("\" ambient_mode=\"0\" res_position=\"133,39\" res_position_relative=\"133,39\" value_type=\"72\" unused_data_type=\"0\" />\n");
        // Top-right monochrome weather + temp
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wea_", 28)).append("\" res_name=\"").append(resList("wea_", 28)).append("\" ambient_mode=\"0\" res_position=\"302,30\" res_position_relative=\"302,30\" value_type=\"248\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("tp_", 10)).append("\" res_name=\"").append(resList("tp_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"357,30\" res_position_relative=\"357,30\" value_type=\"4\" unused_data_type=\"0\" res_sign=\"").append(tpMinus).append("\" res_default=\"").append(tpDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(tpDeg).append("\" res_name=\"").append(tpDeg).append("\" ambient_mode=\"0\" res_position=\"358,30\" res_position_relative=\"358,30\" />\n");
        // Bottom-left HR arc (157) + value (2), Bottom-right Battery arc (163) + value (9)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"9,55,392,392\" rect_relative=\"9,55,392,392\" center_point=\"196,196\" center_point_relative=\"196,196\" radius=\"196\" line_width=\"3\" start_angle=\"252\" end_angle=\"216\" value_type=\"157\" unused_data_type=\"0\" arc_color=\"#FFA88A5B\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("sm_", 10)).append("\" res_name=\"").append(resList("sm_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"52,434\" res_position_relative=\"52,434\" value_type=\"2\" unused_data_type=\"0\" res_default=\"").append(hrDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"9,55,392,392\" rect_relative=\"9,55,392,392\" center_point=\"196,196\" center_point_relative=\"196,196\" radius=\"196\" line_width=\"3\" start_angle=\"144\" end_angle=\"108\" value_type=\"163\" unused_data_type=\"0\" arc_color=\"#FFD8BC8C\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("sm_", 10)).append("\" res_name=\"").append(resList("sm_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"360,423\" res_position_relative=\"360,423\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(batPct).append("\" res_name=\"").append(batPct).append("\" ambient_mode=\"0\" res_position=\"361,423\" res_position_relative=\"361,423\" />\n");
        // Bottom center minimal steps (0)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("st_", 10)).append("\" res_name=\"").append(resList("st_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"212,460\" res_position_relative=\"212,460\" value_type=\"0\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // AOD top minimal date (shifted down to clear 11/1 o'clock ticks)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("awk_", 7)).append("\" res_name=\"").append(resList("awk_", 7)).append("\" ambient_mode=\"1\" res_position=\"159,103\" res_position_relative=\"159,103\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("amon_", 12)).append("\" res_name=\"").append(resList("amon_", 12)).append("\" ambient_mode=\"1\" res_position=\"199,103\" res_position_relative=\"199,103\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aSlash).append("\" res_name=\"").append(aSlash).append("\" ambient_mode=\"1\" res_position=\"221,103\" res_position_relative=\"221,103\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"230,103\" res_position_relative=\"230,103\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"240,103\" res_position_relative=\"240,103\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // TIME: 3 non-concentric rotating mechanical axes + feathered smoked-sapphire veil + floating HH:MM above them
        int ti = 0;
        sb.append("  <element label=\"TIME\" index=\"2\">\n");
        sb.append(handLayer(ti++, hrGearName, 104, HR_WHEEL_X, HR_WHEEL_Y, 150));
        sb.append(handLayer(ti++, minGearName, 128, MIN_WHEEL_X, MIN_WHEEL_Y, 153));
        sb.append(handLayer(ti++, cageName, 136, TOURB_X, TOURB_Y, 154));
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(veilName).append("\" res_name=\"").append(veilName).append("\" ambient_mode=\"0\" res_position=\"").append(CX - 130).append(",140\" res_position_relative=\"").append(CX - 130).append(",140\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("tm_", 10)).append("\" res_name=\"").append(resList("tm_", 10)).append("\" ambient_mode=\"0\" res_position=\"111,158\" res_position_relative=\"111,158\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("tm_", 10)).append("\" res_name=\"").append(resList("tm_", 10)).append("\" ambient_mode=\"0\" res_position=\"152,158\" res_position_relative=\"152,158\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(tColon).append("\" res_name=\"").append(tColon).append("\" ambient_mode=\"0\" res_position=\"196,158\" res_position_relative=\"196,158\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("tm_", 10)).append("\" res_name=\"").append(resList("tm_", 10)).append("\" ambient_mode=\"0\" res_position=\"216,158\" res_position_relative=\"216,158\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("tm_", 10)).append("\" res_name=\"").append(resList("tm_", 10)).append("\" ambient_mode=\"0\" res_position=\"257,158\" res_position_relative=\"257,158\" value_type=\"62\" unused_data_type=\"0\" />\n");
        // AOD floating time (no seconds)
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"111,158\" res_position_relative=\"111,158\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"152,158\" res_position_relative=\"152,158\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aColon).append("\" res_name=\"").append(aColon).append("\" ambient_mode=\"1\" res_position=\"196,158\" res_position_relative=\"196,158\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"216,158\" res_position_relative=\"216,158\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"257,158\" res_position_relative=\"257,158\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // WIDGET: 6 clean click-to-jump hotspots
        sb.append("  <element label=\"WIDGET\" index=\"3\">\n");
        sb.append(widgetFixed(0, 24, 18, 108, 42, 28, hit));    // Date -> Alarm
        sb.append(widgetFixed(1, 304, 18, 86, 42, 21, hit));    // Weather
        sb.append(widgetFixed(2, 106, 152, 198, 80, 30, hit));  // Time -> Timer
        sb.append(widgetFixed(3, 138, 270, 134, 134, 29, hit)); // Tourbillon -> Stopwatch
        sb.append(widgetFixed(4, 18, 404, 62, 56, 11, hit));    // Heart Rate
        sb.append(widgetFixed(5, 160, 446, 94, 36, 10, hit));   // Steps
        sb.append("  </element>\n</watchface>\n");

        writeText(new File(projDir, "watchface/watch_face_config.xml"), sb.toString());
        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
