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

public class SkeletonTourbillonGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2;

    // Swiss Haute Horlogerie palette
    static final Color PURE_BLACK = Color.BLACK;
    static final Color PLATE_TOP = new Color(0x1E, 0x22, 0x2D);
    static final Color PLATE_BOT = new Color(0x10, 0x13, 0x1A);
    static final Color PLATE_RIM = new Color(0x3D, 0x44, 0x54);
    static final Color WELL_BG = new Color(0x07, 0x09, 0x0E);

    static final Color ROSE_GOLD = new Color(0xE6, 0xB9, 0x80);
    static final Color ROSE_GOLD_DARK = new Color(0xA6, 0x76, 0x42);
    static final Color ROSE_GOLD_LIGHT = new Color(0xF6, 0xD8, 0xAC);
    static final Color STEEL_LIGHT = new Color(0xD8, 0xDF, 0xEB);
    static final Color STEEL_MID = new Color(0x8D, 0x97, 0xA8);
    static final Color STEEL_DARK = new Color(0x4E, 0x55, 0x64);
    static final Color BLUED_STEEL = new Color(0x4B, 0x8B, 0xFF);
    static final Color RUBY = new Color(0xEB, 0x26, 0x55);
    static final Color RUBY_DARK = new Color(0x8C, 0x10, 0x30);
    static final Color IVORY = new Color(0xF5, 0xF2, 0xEB);
    static final Color SUB_GREEN = new Color(0x34, 0xD3, 0x78);
    static final Color MUTED_GRAY = new Color(0x96, 0x9D, 0xAC);
    static final Color AOD_GOLD = new Color(0xD8, 0xA8, 0x70);
    static final Color AOD_GOLD_DIM = new Color(0xA4, 0x7C, 0x4E);

    // Gear & Tourbillon centers
    static final int LG_CX = 116, LG_CY = 160;   // Minute gear (153)
    static final int RG_CX = 294, RG_CY = 160;   // Hour gear (150)
    static final int TB_CX = 205, TB_CY = 356;   // 60s Tourbillon cage (154)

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

    // Soft sculpted rounded display digits via real GlyphVector outlines (with subtle embossed shadow for active bridge)
    static BufferedImage renderRoundedDigit(int d, int w, int h, float aspectX, float roundStroke, Color color, boolean hollowOnly) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        Font base = fontDisplayRound.deriveFont(Font.BOLD, 110f);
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

        if (hollowOnly) {
            g.setColor(color);
            g.setStroke(new BasicStroke(roundStroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(s);
        } else {
            // Subtle drop shadow for floating sculptural relief over smoked sapphire
            Shape sh = AffineTransform.getTranslateInstance(0, 2.0).createTransformedShape(s);
            g.setColor(new Color(0, 0, 0, 140));
            g.fill(sh);
            g.setStroke(new BasicStroke(roundStroke + 1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(sh);
            g.setColor(color);
            g.fill(s);
            if (roundStroke > 0.2f) {
                g.setStroke(new BasicStroke(roundStroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(s);
            }
        }
        g.dispose();
        return img;
    }

    static BufferedImage renderColon(int w, int h, float dotD, Color color, boolean hollow) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        g.setColor(color);
        if (hollow) {
            g.setStroke(new BasicStroke(1.8f));
            g.draw(new Ellipse2D.Double((w - dotD) / 2.0, h * 0.30 - dotD / 2.0, dotD, dotD));
            g.draw(new Ellipse2D.Double((w - dotD) / 2.0, h * 0.70 - dotD / 2.0, dotD, dotD));
        } else {
            g.fill(new Ellipse2D.Double((w - dotD) / 2.0, h * 0.30 - dotD / 2.0, dotD, dotD));
            g.fill(new Ellipse2D.Double((w - dotD) / 2.0, h * 0.70 - dotD / 2.0, dotD, dotD));
        }
        g.dispose();
        return img;
    }

    // Watchmaker blued-steel slotted screw
    static void drawBluedScrew(Graphics2D g, float cx, float cy, float r, double slotDeg) {
        g.setColor(new Color(0x16, 0x22, 0x3A));
        g.fill(new Ellipse2D.Double(cx - r - 1.0, cy - r - 1.0, (r + 1.0) * 2, (r + 1.0) * 2));
        g.setPaint(new RadialGradientPaint(
            new Point2D.Float(cx - r * 0.3f, cy - r * 0.3f), r * 1.4f,
            new float[]{0f, 0.7f, 1f},
            new Color[]{new Color(0x88, 0xB8, 0xFF), BLUED_STEEL, new Color(0x1C, 0x3A, 0x7A)}
        ));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        double rad = Math.toRadians(slotDeg);
        g.setColor(new Color(0x0B, 0x16, 0x30));
        g.setStroke(new BasicStroke(Math.max(1.1f, r * 0.36f), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx - r * 0.85 * Math.cos(rad), cy - r * 0.85 * Math.sin(rad),
                                 cx + r * 0.85 * Math.cos(rad), cy + r * 0.85 * Math.sin(rad)));
    }

    // Synthetic ruby jewel bearing with gold chaton bezel
    static void drawRubyBearing(Graphics2D g, float cx, float cy, float r) {
        g.setColor(ROSE_GOLD);
        g.fill(new Ellipse2D.Double(cx - r - 2.2, cy - r - 2.2, (r + 2.2) * 2, (r + 2.2) * 2));
        g.setPaint(new RadialGradientPaint(
            new Point2D.Float(cx - r * 0.32f, cy - r * 0.32f), r * 1.3f,
            new float[]{0f, 0.55f, 1f},
            new Color[]{new Color(0xFF, 0x9E, 0xB8), RUBY, RUBY_DARK}
        ));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        g.setColor(new Color(255, 255, 255, 190));
        g.fill(new Ellipse2D.Double(cx - r * 0.45, cy - r * 0.52, r * 0.38, r * 0.32));
    }

    // Precision skeletonized rotating gear (112x112 symmetric around 56,56)
    static BufferedImage renderSkeletonGear(int sz, int teeth, double outerR, double innerR, Color cLight, Color cDark, boolean goldAccent) {
        BufferedImage img = blank(sz, sz, true);
        Graphics2D g = g2(img);
        float cx = sz / 2f, cy = sz / 2f;

        // Build involute-style gear silhouette
        GeneralPath gear = new GeneralPath();
        int steps = teeth * 4;
        for (int i = 0; i < steps; i++) {
            double a = (2.0 * Math.PI * i) / steps - Math.PI / 2.0;
            int m = i % 4;
            double r = (m == 1 || m == 2) ? outerR : (outerR - 6.0);
            double x = cx + r * Math.cos(a);
            double y = cy + r * Math.sin(a);
            if (i == 0) gear.moveTo(x, y); else gear.lineTo(x, y);
        }
        gear.closePath();

        // Subtract 5 curved skeleton cutouts
        Area body = new Area(gear);
        double holeInner = 16.0;
        double holeOuter = innerR - 3.0;
        for (int s = 0; s < 5; s++) {
            double startDeg = s * 72.0 + 10.0;
            double sweepDeg = 52.0;
            double a0 = Math.toRadians(startDeg);
            double a1 = Math.toRadians(startDeg + sweepDeg);
            GeneralPath cutout = new GeneralPath();
            cutout.moveTo(cx + holeInner * Math.cos(a0), cy + holeInner * Math.sin(a0));
            cutout.lineTo(cx + holeOuter * Math.cos(a0), cy + holeOuter * Math.sin(a0));
            for (int k = 1; k <= 8; k++) {
                double ak = a0 + (a1 - a0) * k / 8.0;
                cutout.lineTo(cx + holeOuter * Math.cos(ak), cy + holeOuter * Math.sin(ak));
            }
            cutout.lineTo(cx + holeInner * Math.cos(a1), cy + holeInner * Math.sin(a1));
            for (int k = 7; k >= 0; k--) {
                double ak = a0 + (a1 - a0) * k / 8.0;
                cutout.lineTo(cx + holeInner * Math.cos(ak), cy + holeInner * Math.sin(ak));
            }
            cutout.closePath();
            body.subtract(new Area(cutout));
        }

        // Metallic brushed gradient fill
        g.setPaint(new LinearGradientPaint(0, 0, sz, sz, new float[]{0f, 0.5f, 1f}, new Color[]{cLight, cDark, cLight}));
        g.fill(body);
        g.setColor(new Color(0, 0, 0, 110));
        g.setStroke(new BasicStroke(1.0f));
        g.draw(body);

        // Beveled inner ring
        g.setColor(goldAccent ? ROSE_GOLD_LIGHT : STEEL_LIGHT);
        g.setStroke(new BasicStroke(1.4f));
        g.draw(new Ellipse2D.Double(cx - innerR + 1.5, cy - innerR + 1.5, (innerR - 1.5) * 2, (innerR - 1.5) * 2));

        // 12 o'clock blued steel pointer marker on gear so rotation is unmistakably readable
        GeneralPath ptr = new GeneralPath();
        ptr.moveTo(cx, cy - outerR + 1.0);
        ptr.lineTo(cx - 4.5, cy - innerR + 5.0);
        ptr.lineTo(cx + 4.5, cy - innerR + 5.0);
        ptr.closePath();
        g.setColor(BLUED_STEEL);
        g.fill(ptr);

        // Central ruby jewel bearing
        drawRubyBearing(g, cx, cy, 6.2f);
        g.dispose();
        return img;
    }

    // Flying 60-second Tourbillon Cage (134x134 symmetric around 67,67) — bound to value_type=154
    static BufferedImage renderTourbillonCage() {
        int sz = 134;
        BufferedImage img = blank(sz, sz, true);
        Graphics2D g = g2(img);
        float cx = sz / 2f, cy = sz / 2f;

        // Outer balance wheel ring (r=52)
        g.setPaint(new LinearGradientPaint(10, 10, sz - 10, sz - 10, new float[]{0f, 0.5f, 1f}, new Color[]{ROSE_GOLD_LIGHT, ROSE_GOLD_DARK, ROSE_GOLD_LIGHT}));
        g.setStroke(new BasicStroke(6.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(cx - 52, cy - 52, 104, 104));

        // 12 gold inertia timing screws around balance wheel
        for (int i = 0; i < 12; i++) {
            double rad = Math.toRadians(i * 30.0);
            float sx = (float) (cx + 57.5 * Math.cos(rad));
            float sy = (float) (cy + 57.5 * Math.sin(rad));
            g.setColor(i == 9 ? BLUED_STEEL : ROSE_GOLD_LIGHT); // index 9 = 12 o'clock (-90°)
            g.fill(new Ellipse2D.Double(sx - 2.3, sy - 2.3, 4.6, 4.6));
        }

        // Inner titanium cage ring (r=33)
        g.setColor(STEEL_LIGHT);
        g.setStroke(new BasicStroke(2.6f));
        g.draw(new Ellipse2D.Double(cx - 33, cy - 33, 66, 66));

        // 3 curved lyre-style brushed steel tourbillon bridges
        for (int i = 0; i < 3; i++) {
            double baseDeg = i * 120.0 - 90.0;
            double r1 = 10.0, r2 = 52.0;
            double a0 = Math.toRadians(baseDeg);
            double aMid = Math.toRadians(baseDeg + 18.0);
            GeneralPath arm = new GeneralPath();
            arm.moveTo(cx + r1 * Math.cos(a0), cy + r1 * Math.sin(a0));
            arm.quadTo(cx + 30.0 * Math.cos(aMid), cy + 30.0 * Math.sin(aMid), cx + r2 * Math.cos(a0), cy + r2 * Math.sin(a0));
            g.setColor(STEEL_MID);
            g.setStroke(new BasicStroke(6.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(arm);
            g.setColor(STEEL_LIGHT);
            g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(arm);
        }

        // Delicate blued-steel second pointer spear pointing straight UP (12 o'clock)
        GeneralPath spear = new GeneralPath();
        spear.moveTo(cx, cy - 64);
        spear.lineTo(cx - 4.8, cy - 49);
        spear.lineTo(cx, cy - 53);
        spear.lineTo(cx + 4.8, cy - 49);
        spear.closePath();
        g.setColor(BLUED_STEEL);
        g.fill(spear);

        // Micro gold satellite escape wheel accents
        for (int i = 0; i < 3; i++) {
            double rad = Math.toRadians(i * 120.0 - 30.0);
            float sx = (float) (cx + 33 * Math.cos(rad));
            float sy = (float) (cy + 33 * Math.sin(rad));
            drawBluedScrew(g, sx, sy, 3.0f, i * 50.0);
        }

        // Center large ruby jewel bearing
        drawRubyBearing(g, cx, cy, 8.2f);
        g.dispose();
        return img;
    }

    // Smoked translucent sapphire floating bridge ABOVE upper rotating gears and BELOW HH:MM digits (342x74)
    static BufferedImage renderSapphireBridge() {
        int bw = 342, bh = 74;
        BufferedImage img = blank(bw, bh, true);
        Graphics2D g = g2(img);

        // Soft top/bottom drop shadow cast onto rotating gears beneath
        g.setColor(new Color(0, 0, 0, 115));
        g.fill(new RoundRectangle2D.Float(3, 5, bw - 6, bh - 5, 22, 22));

        // Translucent smoked sapphire glass body so rotating rose-gold/steel gears subtly shine through!
        g.setPaint(new LinearGradientPaint(0, 3, 0, bh - 5,
            new float[]{0f, 0.45f, 1f},
            new Color[]{new Color(0x28, 0x32, 0x48, 168), new Color(0x11, 0x15, 0x22, 178), new Color(0x0B, 0x0E, 0x16, 186)}));
        g.fill(new RoundRectangle2D.Float(2, 2, bw - 4, bh - 8, 20, 20));

        // Subtle glass specular sheen along top bevel
        g.setClip(new RoundRectangle2D.Float(2, 2, bw - 4, bh - 8, 20, 20));
        g.setPaint(new GradientPaint(0, 2, new Color(255, 255, 255, 34), 0, 26, new Color(255, 255, 255, 0)));
        g.fillRect(2, 2, bw - 4, 26);
        g.setClip(null);

        // Rose gold beveled outer frame
        g.setPaint(new LinearGradientPaint(0, 0, bw, bh, new float[]{0f, 0.5f, 1f}, new Color[]{ROSE_GOLD_LIGHT, ROSE_GOLD_DARK, ROSE_GOLD}));
        g.setStroke(new BasicStroke(1.8f));
        g.draw(new RoundRectangle2D.Float(2, 2, bw - 4, bh - 8, 20, 20));

        // 4 corner blued-steel micro screws locking the bridge
        drawBluedScrew(g, 18, 16, 4.0f, 35);
        drawBluedScrew(g, bw - 18, 16, 4.0f, 125);
        drawBluedScrew(g, 18, bh - 22, 4.0f, 70);
        drawBluedScrew(g, bw - 18, bh - 22, 4.0f, 15);

        g.dispose();
        return img;
    }

    // 8-state lunar moonphase disc (64x64) inside night-sky sapphire window
    static BufferedImage renderMoonPhase(int phase) {
        int sz = 64;
        BufferedImage img = blank(sz, sz, true);
        Graphics2D g = g2(img);
        float cx = 32f, cy = 32f;

        // Deep starry sapphire disc
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), 30f, new float[]{0f, 1f},
            new Color[]{new Color(0x16, 0x22, 0x42), new Color(0x07, 0x0B, 0x16)}));
        g.fill(new Ellipse2D.Double(2, 2, 60, 60));

        // Tiny gold stars
        g.setColor(new Color(0xF6, 0xD8, 0xAC, 185));
        g.fill(new Ellipse2D.Double(14, 15, 2.0, 2.0));
        g.fill(new Ellipse2D.Double(48, 18, 1.8, 1.8));
        g.fill(new Ellipse2D.Double(16, 46, 1.6, 1.6));
        g.fill(new Ellipse2D.Double(46, 44, 2.2, 2.2));

        // Illuminated golden moon shape
        float mr = 17f;
        BufferedImage moonBuf = blank(sz, sz, true);
        Graphics2D mg = g2(moonBuf);
        mg.setPaint(new RadialGradientPaint(new Point2D.Float(cx - 5, cy - 5), mr * 1.4f, new float[]{0f, 1f},
            new Color[]{new Color(0xFF, 0xF4, 0xD2), ROSE_GOLD}));
        mg.fill(new Ellipse2D.Double(cx - mr, cy - mr, mr * 2, mr * 2));
        // Subtle crater shading
        mg.setColor(new Color(0xA6, 0x76, 0x42, 55));
        mg.fill(new Ellipse2D.Double(cx - 6, cy - 8, 7, 7));
        mg.fill(new Ellipse2D.Double(cx + 3, cy + 1, 8, 6));
        mg.fill(new Ellipse2D.Double(cx - 9, cy + 5, 5, 5));

        // Apply phase shadow mask
        mg.setComposite(AlphaComposite.SrcAtop);
        mg.setColor(new Color(0x0B, 0x10, 0x20, 235));
        if (phase == 0) {
            mg.fillRect(0, 0, sz, sz); // 新月
        } else if (phase == 1) {
            mg.fill(new Ellipse2D.Double(cx - mr - 7, cy - mr - 1, mr * 2 + 2, mr * 2 + 2));
        } else if (phase == 2) {
            mg.fillRect(0, 0, (int) cx, sz);
        } else if (phase == 3) {
            mg.fill(new Ellipse2D.Double(cx - mr - 18, cy - mr - 1, mr * 2, mr * 2 + 2));
        } else if (phase == 5) {
            mg.fill(new Ellipse2D.Double(cx + 18, cy - mr - 1, mr * 2, mr * 2 + 2));
        } else if (phase == 6) {
            mg.fillRect((int) cx, 0, (int) cx, sz);
        } else if (phase == 7) {
            mg.fill(new Ellipse2D.Double(cx - mr + 7, cy - mr - 1, mr * 2 + 2, mr * 2 + 2));
        }
        mg.dispose();
        g.drawImage(moonBuf, 0, 0, null);

        // Rose gold bezel ring
        g.setColor(ROSE_GOLD);
        g.setStroke(new BasicStroke(1.8f));
        g.draw(new Ellipse2D.Double(2, 2, 60, 60));
        g.dispose();
        return img;
    }

    static BufferedImage renderWeatherSmall(int idx) {
        BufferedImage img = blank(24, 24, true);
        Graphics2D g = g2(img);
        boolean sunny = (idx == 0 || idx == 3 || idx == 4 || idx == 26);
        boolean night = (idx == 1 || idx == 2 || idx == 15 || idx == 20 || idx == 27);
        boolean rain = (idx >= 9 && idx <= 14) || idx == 21 || idx == 22;
        if (sunny) {
            g.setColor(ROSE_GOLD_LIGHT);
            g.fill(new Ellipse2D.Double(7, 7, 10, 10));
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(i * 45);
                g.draw(new Line2D.Double(12 + Math.cos(a) * 6.8, 12 + Math.sin(a) * 6.8, 12 + Math.cos(a) * 9.5, 12 + Math.sin(a) * 9.5));
            }
        } else if (night && !rain) {
            Area m = new Area(new Ellipse2D.Double(6, 5, 13, 13));
            m.subtract(new Area(new Ellipse2D.Double(11, 3, 13, 13)));
            g.setColor(STEEL_LIGHT);
            g.fill(m);
        } else {
            g.setColor(STEEL_LIGHT);
            g.fill(new Ellipse2D.Double(3, 9, 9, 8));
            g.fill(new Ellipse2D.Double(8, 5, 10, 10));
            g.fill(new Ellipse2D.Double(14, 10, 7, 7));
            g.fill(new RoundRectangle2D.Float(6, 13, 13, 4, 3, 3));
            if (rain) {
                g.setColor(BLUED_STEEL);
                g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(8, 19, 7, 23));
                g.draw(new Line2D.Double(14, 19, 13, 23));
            }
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

    static void drawBaroIcon(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(cx - 6, cy - 6, 12, 12));
        g.draw(new Line2D.Double(cx, cy, cx + 3.6, cy - 3.2));
        g.fill(new Ellipse2D.Double(cx - 1.2, cy - 1.2, 2.4, 2.4));
    }

    static void drawSubDialBase(Graphics2D g, int cx, int cy, int r) {
        g.setColor(WELL_BG);
        g.fill(new Ellipse2D.Double(cx - r - 2, cy - r - 2, (r + 2) * 2, (r + 2) * 2));
        g.setColor(new Color(0x28, 0x2E, 0x3A));
        g.setStroke(new BasicStroke(4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        g.setColor(new Color(0x46, 0x4E, 0x60));
        g.setStroke(new BasicStroke(0.9f));
        g.draw(new Ellipse2D.Double(cx - r - 3.5, cy - r - 3.5, (r + 3.5) * 2, (r + 3.5) * 2));
    }

    static BufferedImage renderActiveBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // 1. Main titanium chassis plate with Geneva stripes (Côtes de Genève)
        Shape plate = new RoundRectangle2D.Double(14, 14, 382, 474, 96, 96);
        g.setPaint(new LinearGradientPaint(0, 14, 0, 488, new float[]{0f, 0.5f, 1f}, new Color[]{PLATE_TOP, new Color(0x16, 0x1A, 0x23), PLATE_BOT}));
        g.fill(plate);

        g.setClip(plate);
        for (int x = 14; x < 396; x += 28) {
            g.setPaint(new GradientPaint(x, 0, new Color(255, 255, 255, 11), x + 14, 0, new Color(0, 0, 0, 14), true));
            g.fillRect(x, 14, 28, 474);
            g.setColor(new Color(255, 255, 255, 8));
            g.drawLine(x, 14, x, 488);
        }
        g.setClip(null);

        // Outer rose-gold-tinted beveled frame
        g.setColor(PLATE_RIM);
        g.setStroke(new BasicStroke(2.2f));
        g.draw(plate);
        g.setColor(new Color(0xE6, 0xB9, 0x80, 90));
        g.setStroke(new BasicStroke(1.0f));
        g.draw(new RoundRectangle2D.Double(20, 20, 370, 462, 88, 88));

        // Corner chassis blued-steel screws
        drawBluedScrew(g, 52, 444, 4.2f, 25);
        drawBluedScrew(g, 358, 444, 4.2f, 115);

        // 2. Recessed dark cavities for upper left & right rotating gears (with subtle concentric engine-turned circles)
        for (int[] c : new int[][]{{LG_CX, LG_CY}, {RG_CX, RG_CY}}) {
            g.setColor(WELL_BG);
            g.fill(new Ellipse2D.Double(c[0] - 58, c[1] - 58, 116, 116));
            g.setColor(new Color(0x28, 0x2F, 0x3F));
            g.setStroke(new BasicStroke(1.0f));
            g.draw(new Ellipse2D.Double(c[0] - 34, c[1] - 34, 68, 68));
            g.draw(new Ellipse2D.Double(c[0] - 20, c[1] - 20, 40, 40));
            g.setColor(new Color(0x38, 0x3F, 0x4E));
            g.setStroke(new BasicStroke(1.5f));
            g.draw(new Ellipse2D.Double(c[0] - 58, c[1] - 58, 116, 116));
        }

        // 3. Top-right barometer static label
        drawBaroIcon(g, 288, 48, ROSE_GOLD);
        drawCenteredText(g, "hPa", fontNumSemi.deriveFont(Font.PLAIN, 12f), MUTED_GRAY, 354, 72);

        // 4. Tourbillon deep well (cx=205, cy=352, r=70) + golden Archimedean hairspring + 60 micro ticks
        g.setColor(WELL_BG);
        g.fill(new Ellipse2D.Double(TB_CX - 70, TB_CY - 70, 140, 140));
        g.setColor(new Color(0xE6, 0xB9, 0x80, 110));
        g.setStroke(new BasicStroke(1.2f));
        for (double theta = 0.2; theta < 24.0; theta += 0.14) {
            double r = 6.0 + theta * 1.45;
            double x1 = TB_CX + r * Math.cos(theta);
            double y1 = TB_CY + r * Math.sin(theta);
            double r2 = 6.0 + (theta + 0.14) * 1.45;
            double x2 = TB_CX + r2 * Math.cos(theta + 0.14);
            double y2 = TB_CY + r2 * Math.sin(theta + 0.14);
            g.draw(new Line2D.Double(x1, y1, x2, y2));
        }
        // Outer seconds track ticks around tourbillon well
        for (int i = 0; i < 60; i++) {
            double rad = Math.toRadians(i * 6.0 - 90.0);
            boolean major = (i % 5 == 0);
            double r1 = major ? 69.0 : 71.0;
            double r2 = 75.5;
            g.setColor(i == 0 ? BLUED_STEEL : (major ? ROSE_GOLD : STEEL_DARK));
            g.setStroke(new BasicStroke(major ? 2.0f : 1.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(TB_CX + r1 * Math.cos(rad), TB_CY + r1 * Math.sin(rad),
                                     TB_CX + r2 * Math.cos(rad), TB_CY + r2 * Math.sin(rad)));
        }

        // 5. Four symmetrical Swiss sub-dials (left x=80, right x=330; upper y=318, lower y=388)
        drawSubDialBase(g, 80, 318, 26);   // HR
        drawSubDialBase(g, 80, 388, 26);   // Power reserve (Battery)
        drawSubDialBase(g, 330, 318, 26);  // Steps
        drawSubDialBase(g, 330, 388, 26);  // Weather

        drawHeart(g, 80, 307, 4.6f, RUBY);
        drawCenteredText(g, "PWR", fontNumBold.deriveFont(Font.BOLD, 9.0f), SUB_GREEN, 80, 377);
        drawCenteredText(g, "步", fontCnBold.deriveFont(Font.BOLD, 9.5f), ROSE_GOLD, 330, 307);

        // 6. Bottom engraved signature plaque for calories
        g.setColor(new Color(0x0D, 0x10, 0x16));
        g.fill(new RoundRectangle2D.Float(134, 439, 142, 26, 13, 13));
        g.setColor(new Color(0xE6, 0xB9, 0x80, 120));
        g.setStroke(new BasicStroke(1.0f));
        g.draw(new RoundRectangle2D.Float(134, 439, 142, 26, 13, 13));
        drawCenteredText(g, "kcal", fontNumSemi.deriveFont(Font.PLAIN, 12f), ROSE_GOLD, 224, 452);

        g.dispose();
        return img;
    }

    static BufferedImage renderAodBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);
        // Minimal 3-arm curved flying tourbillon cage wireframe (consistent with main dial!)
        g.setColor(AOD_GOLD_DIM);
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(TB_CX - 42, TB_CY - 42, 84, 84));
        g.draw(new Ellipse2D.Double(TB_CX - 11, TB_CY - 11, 22, 22));
        for (int i = 0; i < 3; i++) {
            double baseDeg = i * 120.0 - 90.0;
            double a0 = Math.toRadians(baseDeg);
            double aMid = Math.toRadians(baseDeg + 20.0);
            GeneralPath arm = new GeneralPath();
            arm.moveTo(TB_CX + 11.0 * Math.cos(a0), TB_CY + 11.0 * Math.sin(a0));
            arm.quadTo(TB_CX + 26.0 * Math.cos(aMid), TB_CY + 26.0 * Math.sin(aMid), TB_CX + 42.0 * Math.cos(a0), TB_CY + 42.0 * Math.sin(a0));
            g.draw(arm);
        }
        g.draw(new Line2D.Double(94, 248, 316, 248));
        g.dispose();
        return img;
    }

    static void drawRotatedCenter(Graphics2D g, BufferedImage img, int cx, int cy, double clockDeg) {
        AffineTransform old = g.getTransform();
        g.translate(cx, cy);
        g.rotate(Math.toRadians(clockDeg));
        g.drawImage(img, -img.getWidth() / 2, -img.getHeight() / 2, null);
        g.setTransform(old);
    }

    static BufferedImage renderPreviewActive(BufferedImage bg, BufferedImage leftGear, BufferedImage rightGear, BufferedImage tourbillon, BufferedImage bridge, BufferedImage moon4) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Top moonphase window
        g.drawImage(moon4, 173, 66, null);

        // Top-left date + ruby unread dot
        drawCenteredText(g, "周六", fontCnBold.deriveFont(Font.BOLD, 16f), ROSE_GOLD, 62, 44);
        g.setColor(RUBY);
        g.fill(new Ellipse2D.Double(92, 39, 9, 9));
        drawCenteredText(g, "12/26", fontNumSemi.deriveFont(Font.PLAIN, 16f), IVORY, 62, 72);

        // Top-right barometer value
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 18f));
        g.setColor(IVORY);
        FontMetrics fm = g.getFontMetrics();
        g.drawString("1013", 364 - fm.stringWidth("1013"), 37 + fm.getAscent());

        // Sub-dial live progress arcs & values
        g.setStroke(new BasicStroke(4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(RUBY);
        g.draw(new Arc2D.Double(80 - 26, 318 - 26, 52, 52, 90, -210, Arc2D.OPEN));
        drawCenteredText(g, "74", fontNumBold.deriveFont(Font.BOLD, 15f), IVORY, 80, 325);

        g.setColor(SUB_GREEN);
        g.draw(new Arc2D.Double(80 - 26, 388 - 26, 52, 52, 90, -295, Arc2D.OPEN));
        drawCenteredText(g, "82", fontNumBold.deriveFont(Font.BOLD, 15f), IVORY, 80, 395);

        g.setColor(ROSE_GOLD);
        g.draw(new Arc2D.Double(330 - 26, 318 - 26, 52, 52, 90, -260, Arc2D.OPEN));
        drawCenteredText(g, "8420", fontNumBold.deriveFont(Font.BOLD, 12.5f), IVORY, 330, 325);

        g.drawImage(renderWeatherSmall(0), 318, 368, null);
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 14f));
        g.setColor(IVORY);
        fm = g.getFontMetrics();
        g.drawString("22", 336 - fm.stringWidth("22"), 391 + fm.getAscent());
        g.drawString("°", 337, 391 + fm.getAscent());

        // Bottom signature plaque calories
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 15f));
        g.setColor(IVORY);
        fm = g.getFontMetrics();
        g.drawString("386", 206 - fm.stringWidth("386"), 441 + fm.getAscent());

        // 3D Z-order: 3 rotating gears/tourbillon -> translucent smoked sapphire bridge -> sculpted HH:MM digits
        drawRotatedCenter(g, leftGear, LG_CX, LG_CY, 54.0);
        drawRotatedCenter(g, rightGear, RG_CX, RG_CY, 304.0);
        drawRotatedCenter(g, tourbillon, TB_CX, TB_CY, 192.0);
        g.drawImage(bridge, 34, 196, null);

        g.drawImage(renderRoundedDigit(1, 46, 50, 0.92f, 2.8f, IVORY, false), 98, 206, null);
        g.drawImage(renderRoundedDigit(0, 46, 50, 0.92f, 2.8f, IVORY, false), 146, 206, null);
        g.drawImage(renderColon(16, 50, 8.0f, ROSE_GOLD, false), 196, 206, null);
        g.drawImage(renderRoundedDigit(0, 46, 50, 0.92f, 2.8f, IVORY, false), 216, 206, null);
        g.drawImage(renderRoundedDigit(9, 46, 50, 0.92f, 2.8f, IVORY, false), 264, 206, null);

        g.dispose();
        return p;
    }

    static BufferedImage renderPreviewAod(BufferedImage aodBg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(aodBg, 0, 0, null);
        g.drawImage(renderRoundedDigit(1, 58, 88, 0.88f, 1.8f, AOD_GOLD, true), 76, 152, null);
        g.drawImage(renderRoundedDigit(0, 58, 88, 0.88f, 1.8f, AOD_GOLD, true), 136, 152, null);
        g.drawImage(renderColon(18, 88, 7.5f, AOD_GOLD, true), 196, 152, null);
        g.drawImage(renderRoundedDigit(0, 58, 88, 0.88f, 1.8f, AOD_GOLD, true), 216, 152, null);
        g.drawImage(renderRoundedDigit(9, 58, 88, 0.88f, 1.8f, AOD_GOLD, true), 276, 152, null);
        drawCenteredText(g, "12/26 周六", fontCnLight.deriveFont(Font.PLAIN, 18f), AOD_GOLD_DIM, CX, 274);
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

        // 3 independent rotating mechanical assemblies
        BufferedImage leftGear = renderSkeletonGear(112, 24, 52.0, 41.0, ROSE_GOLD_LIGHT, ROSE_GOLD_DARK, true);
        String leftGearName = saveRes("gear_min", leftGear);
        BufferedImage rightGear = renderSkeletonGear(112, 20, 52.0, 41.0, STEEL_LIGHT, STEEL_DARK, false);
        String rightGearName = saveRes("gear_hr", rightGear);
        BufferedImage tourbillon = renderTourbillonCage();
        String tourbillonName = saveRes("tourbillon", tourbillon);

        // Floating smoked sapphire bridge above upper gears
        BufferedImage bridge = renderSapphireBridge();
        String bridgeName = saveRes("bridge", bridge);

        // 8-state lunar moonphase (116)
        BufferedImage moon4 = null;
        for (int i = 0; i < 8; i++) {
            BufferedImage m = renderMoonPhase(i);
            if (i == 4) moon4 = m;
            saveRes("moon_" + i, m);
        }

        // Top-left date & weekday + ruby unread dot
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        for (int i = 0; i < 7; i++) saveRes("wk_" + i, renderTextSprite(weeks[i], fontCnBold.deriveFont(Font.BOLD, 16f), ROSE_GOLD, 42, 22));
        Font dtFont = fontNumSemi.deriveFont(Font.PLAIN, 16f);
        for (int i = 0; i < 12; i++) saveRes("mon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), dtFont, IVORY, 22, 22));
        String dtSlash = saveRes("dt_slash", renderTextSprite("/", dtFont, MUTED_GRAY, 8, 22));
        for (int i = 0; i < 10; i++) saveRes("dd_" + i, renderTextSprite(String.valueOf(i), dtFont, IVORY, 11, 22));

        String msg0 = saveRes("msg_0", blank(10, 10, true));
        BufferedImage m1 = blank(10, 10, true);
        Graphics2D mg = g2(m1); mg.setColor(RUBY); mg.fill(new Ellipse2D.Double(0.5, 0.5, 9, 9)); mg.dispose();
        String msg1 = saveRes("msg_1", m1);

        // Top-right barometer (18px)
        Font barFont = fontNumBold.deriveFont(Font.BOLD, 18f);
        for (int i = 0; i < 10; i++) saveRes("bar_" + i, renderTextSprite(String.valueOf(i), barFont, IVORY, 11, 24));
        String barDef = saveRes("bar_def", renderTextSprite("-", barFont, IVORY, 11, 24));

        // Sub-dial digits: HR/PWR (15px), Steps (12.5px), Temp (14px), Cal (15px)
        Font f15 = fontNumBold.deriveFont(Font.BOLD, 15f);
        for (int i = 0; i < 10; i++) saveRes("n15_" + i, renderTextSprite(String.valueOf(i), f15, IVORY, 10, 20));
        String n15Def = saveRes("n15_def", renderTextSprite("-", f15, IVORY, 9, 20));

        Font f12 = fontNumBold.deriveFont(Font.BOLD, 12.5f);
        for (int i = 0; i < 10; i++) saveRes("st_" + i, renderTextSprite(String.valueOf(i), f12, IVORY, 8, 18));

        for (int i = 0; i < 28; i++) saveRes("wea_" + i, renderWeatherSmall(i));
        Font f14 = fontNumBold.deriveFont(Font.BOLD, 14f);
        for (int i = 0; i < 10; i++) saveRes("tp_" + i, renderTextSprite(String.valueOf(i), f14, IVORY, 9, 18));
        String tpMinus = saveRes("tp_minus", renderTextSprite("-", f14, IVORY, 6, 18));
        String tpDef = saveRes("tp_def", renderTextSprite("-", f14, IVORY, 8, 18));
        String tpDeg = saveRes("tp_deg", renderTextSprite("°", f14, IVORY, 8, 18));

        // Sculpted bridge HH:MM (46x50) + AOD hollow rose-gold HH:MM (58x88)
        for (int i = 0; i < 10; i++) saveRes("td_" + i, renderRoundedDigit(i, 46, 50, 0.92f, 2.8f, IVORY, false));
        String tColon = saveRes("t_colon", renderColon(16, 50, 8.0f, ROSE_GOLD, false));
        for (int i = 0; i < 10; i++) saveRes("ad_" + i, renderRoundedDigit(i, 58, 88, 0.88f, 1.8f, AOD_GOLD, true));
        String aColon = saveRes("a_colon", renderColon(18, 88, 7.5f, AOD_GOLD, true));

        // AOD date row (Light)
        Font adFont = fontNumLight.deriveFont(Font.PLAIN, 18f);
        Font awFont = fontCnLight.deriveFont(Font.PLAIN, 18f);
        for (int i = 0; i < 12; i++) saveRes("amon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), adFont, AOD_GOLD_DIM, 24, 24));
        String aSlash = saveRes("a_slash", renderTextSprite("/", adFont, AOD_GOLD_DIM, 9, 24));
        for (int i = 0; i < 10; i++) saveRes("add_" + i, renderTextSprite(String.valueOf(i), adFont, AOD_GOLD_DIM, 12, 24));
        for (int i = 0; i < 7; i++) saveRes("awk_" + i, renderTextSprite(weeks[i], awFont, AOD_GOLD_DIM, 44, 24));

        String hit = saveRes("hit", blank(32, 32, true));

        BufferedImage prevActive = renderPreviewActive(activeBg, leftGear, rightGear, tourbillon, bridge, moon4);
        BufferedImage prevAod = renderPreviewAod(aodBg);
        System.out.printf(Locale.ROOT, "SkeletonTourbillon AOD non-black pixel ratio: %.2f%% (limit < 10%%)%n", calcNonBlackRatio(prevAod));

        savePngScaled(prevActive, 226, 276, new File(previewDir, "res.png"));
        saveJpeg(prevActive, 820, 1004, new File(previewDir, "cover.jpg"), 0.88f);
        saveJpeg(prevActive, 328, 402, new File(previewDir, "icon.jpg"), 0.88f);
        saveJpeg(prevAod, 820, 1004, new File(previewDir, "aod.jpg"), 0.88f);
        if (verifyActiveOut != null) { verifyActiveOut.getParentFile().mkdirs(); ImageIO.write(prevActive, "PNG", verifyActiveOut); }
        if (verifyAodOut != null) { verifyAodOut.getParentFile().mkdirs(); ImageIO.write(prevAod, "PNG", verifyAodOut); }

        String descXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Skeleton Tourbillon</title>\n" +
            "  <title-cn>三轴镂空陀飞轮</title-cn>\n" +
            "  <author>Meraki</author>\n" +
            "  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <version>1.0.0</version>\n" +
            "  <briefInfo>原创三轴机械镂空表盘：分针玫瑰金齿轮、时针精钢齿轮与 6 点位飞行陀飞轮笼架各自独立旋转，熏黑蓝宝石桥板悬浮遮挡，配真实 8 态月相与玫瑰金线框 AOD。</briefInfo>\n" +
            "  <font>Default</font>\n" +
            "  <font-cn>默认</font-cn>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "description.xml"), descXml);

        String infoXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Skeleton Tourbillon</title>\n" +
            "  <title-cn>三轴镂空陀飞轮</title-cn>\n" +
            "  <version>1.0.0</version>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"三轴镂空陀飞轮\"},\"en\":{\"title\":\"Skeleton Tourbillon\"}}</extra>\n" +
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
        // Moonphase (116)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("moon_", 8)).append("\" res_name=\"").append(resList("moon_", 8)).append("\" ambient_mode=\"0\" res_position=\"173,66\" res_position_relative=\"173,66\" value_type=\"116\" unused_data_type=\"0\" />\n");
        // Top-left weekday (52) + unread dot (72) + MM/DD (51,/,70,71)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wk_", 7)).append("\" res_name=\"").append(resList("wk_", 7)).append("\" ambient_mode=\"0\" res_position=\"41,33\" res_position_relative=\"41,33\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(msg0).append(",").append(msg1).append("\" res_name=\"").append(msg0).append(",").append(msg1).append("\" ambient_mode=\"0\" res_position=\"91,38\" res_position_relative=\"91,38\" value_type=\"72\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mon_", 12)).append("\" res_name=\"").append(resList("mon_", 12)).append("\" ambient_mode=\"0\" res_position=\"36,61\" res_position_relative=\"36,61\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(dtSlash).append("\" res_name=\"").append(dtSlash).append("\" ambient_mode=\"0\" res_position=\"58,61\" res_position_relative=\"58,61\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"66,61\" res_position_relative=\"66,61\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"77,61\" res_position_relative=\"77,61\" value_type=\"71\" unused_data_type=\"0\" />\n");
        // Top-right barometer (7)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("bar_", 10)).append("\" res_name=\"").append(resList("bar_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"364,37\" res_position_relative=\"364,37\" value_type=\"7\" unused_data_type=\"0\" res_default=\"").append(barDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // 4 symmetrical Swiss sub-dials
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"50,288,60,60\" rect_relative=\"50,288,60,60\" center_point=\"30,30\" center_point_relative=\"30,30\" radius=\"26\" line_width=\"4\" start_angle=\"0\" end_angle=\"360\" value_type=\"157\" unused_data_type=\"0\" arc_color=\"#FFEB2655\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n15_", 10)).append("\" res_name=\"").append(resList("n15_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"80,325\" res_position_relative=\"80,325\" value_type=\"2\" unused_data_type=\"0\" res_default=\"").append(n15Def).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"50,358,60,60\" rect_relative=\"50,358,60,60\" center_point=\"30,30\" center_point_relative=\"30,30\" radius=\"26\" line_width=\"4\" start_angle=\"0\" end_angle=\"360\" value_type=\"163\" unused_data_type=\"0\" arc_color=\"#FF34D378\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n15_", 10)).append("\" res_name=\"").append(resList("n15_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"80,395\" res_position_relative=\"80,395\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"300,288,60,60\" rect_relative=\"300,288,60,60\" center_point=\"30,30\" center_point_relative=\"30,30\" radius=\"26\" line_width=\"4\" start_angle=\"0\" end_angle=\"360\" value_type=\"161\" unused_data_type=\"0\" arc_color=\"#FFE6B980\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("st_", 10)).append("\" res_name=\"").append(resList("st_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"330,325\" res_position_relative=\"330,325\" value_type=\"0\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wea_", 28)).append("\" res_name=\"").append(resList("wea_", 28)).append("\" ambient_mode=\"0\" res_position=\"318,368\" res_position_relative=\"318,368\" value_type=\"248\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("tp_", 10)).append("\" res_name=\"").append(resList("tp_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"336,391\" res_position_relative=\"336,391\" value_type=\"4\" unused_data_type=\"0\" res_sign=\"").append(tpMinus).append("\" res_default=\"").append(tpDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(tpDeg).append("\" res_name=\"").append(tpDeg).append("\" ambient_mode=\"0\" res_position=\"337,391\" res_position_relative=\"337,391\" />\n");
        // Bottom calories plaque (1)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n15_", 10)).append("\" res_name=\"").append(resList("n15_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"206,441\" res_position_relative=\"206,441\" value_type=\"1\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // AOD date row (12/26 周六)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("amon_", 12)).append("\" res_name=\"").append(resList("amon_", 12)).append("\" ambient_mode=\"1\" res_position=\"150,262\" res_position_relative=\"150,262\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aSlash).append("\" res_name=\"").append(aSlash).append("\" ambient_mode=\"1\" res_position=\"175,262\" res_position_relative=\"175,262\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"185,262\" res_position_relative=\"185,262\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"197,262\" res_position_relative=\"197,262\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("awk_", 7)).append("\" res_name=\"").append(resList("awk_", 7)).append("\" ambient_mode=\"1\" res_position=\"216,262\" res_position_relative=\"216,262\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // TIME: 3D Z-order! 3 rotating gears/tourbillon -> floating sapphire bridge -> HH:MM digits -> AOD hollow HH:MM
        int ti = 0;
        sb.append("  <element label=\"TIME\" index=\"2\">\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"HAND_RES\" ambient_mode=\"0\" res_active_left=\"").append(leftGearName).append("\" res_name=\"").append(leftGearName).append("\" rotate_start_angel=\"0\" rotate_end_angel=\"360\" rotate_point_hand=\"56,56\" rotate_point_angel=\"116,160\" rotate_rect=\"60,104,112,112\" rotate_rect_relative=\"60,104,112,112\" is_rotate_type=\"0\" value_type=\"153\" rotation_center_x=\"116\" rotation_center_y=\"160\" center_x=\"56\" center_y=\"56\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"HAND_RES\" ambient_mode=\"0\" res_active_left=\"").append(rightGearName).append("\" res_name=\"").append(rightGearName).append("\" rotate_start_angel=\"0\" rotate_end_angel=\"360\" rotate_point_hand=\"56,56\" rotate_point_angel=\"294,160\" rotate_rect=\"238,104,112,112\" rotate_rect_relative=\"238,104,112,112\" is_rotate_type=\"0\" value_type=\"150\" rotation_center_x=\"294\" rotation_center_y=\"160\" center_x=\"56\" center_y=\"56\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"HAND_RES\" ambient_mode=\"0\" res_active_left=\"").append(tourbillonName).append("\" res_name=\"").append(tourbillonName).append("\" rotate_start_angel=\"0\" rotate_end_angel=\"360\" rotate_point_hand=\"67,67\" rotate_point_angel=\"205,356\" rotate_rect=\"138,289,134,134\" rotate_rect_relative=\"138,289,134,134\" is_rotate_type=\"0\" value_type=\"154\" rotation_center_x=\"205\" rotation_center_y=\"356\" center_x=\"67\" center_y=\"67\" />\n");
        // Smoked translucent sapphire bridge overlapping bottom of both upper gears!
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(bridgeName).append("\" res_name=\"").append(bridgeName).append("\" ambient_mode=\"0\" res_position=\"34,196\" res_position_relative=\"34,196\" />\n");
        // Sculpted ivory HH:MM digits sitting cleanly on top of the bridge
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("td_", 10)).append("\" res_name=\"").append(resList("td_", 10)).append("\" ambient_mode=\"0\" res_position=\"98,206\" res_position_relative=\"98,206\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("td_", 10)).append("\" res_name=\"").append(resList("td_", 10)).append("\" ambient_mode=\"0\" res_position=\"146,206\" res_position_relative=\"146,206\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(tColon).append("\" res_name=\"").append(tColon).append("\" ambient_mode=\"0\" res_position=\"196,206\" res_position_relative=\"196,206\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("td_", 10)).append("\" res_name=\"").append(resList("td_", 10)).append("\" ambient_mode=\"0\" res_position=\"216,206\" res_position_relative=\"216,206\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("td_", 10)).append("\" res_name=\"").append(resList("td_", 10)).append("\" ambient_mode=\"0\" res_position=\"264,206\" res_position_relative=\"264,206\" value_type=\"62\" unused_data_type=\"0\" />\n");
        // AOD rose-gold hollow HH:MM (NO seconds)
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"76,152\" res_position_relative=\"76,152\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"136,152\" res_position_relative=\"136,152\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aColon).append("\" res_name=\"").append(aColon).append("\" ambient_mode=\"1\" res_position=\"196,152\" res_position_relative=\"196,152\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"216,152\" res_position_relative=\"216,152\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"276,152\" res_position_relative=\"276,152\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // 10 fixed WIDGET jumps
        sb.append("  <element label=\"WIDGET\" index=\"3\">\n");
        sb.append(widgetFixed(0, 32, 28, 58, 58, 28, hit));    // 日期 -> 闹钟
        sb.append(widgetFixed(1, 86, 28, 30, 32, 18, hit));    // 未读红宝石
        sb.append(widgetFixed(2, 276, 28, 96, 56, 23, hit));   // 气压
        sb.append(widgetFixed(3, 34, 198, 342, 70, 29, hit));  // 桥板 -> 秒表
        sb.append(widgetFixed(4, 140, 286, 130, 130, 30, hit));// 陀飞轮 -> 计时器
        sb.append(widgetFixed(5, 50, 288, 60, 60, 11, hit));   // 心率
        sb.append(widgetFixed(6, 50, 358, 60, 60, 33, hit));   // 动储 -> 活动记录
        sb.append(widgetFixed(7, 300, 288, 60, 60, 10, hit));  // 步数
        sb.append(widgetFixed(8, 300, 358, 60, 60, 21, hit));  // 天气
        sb.append(widgetFixed(9, 134, 439, 142, 26, 12, hit)); // 卡路里
        sb.append("  </element>\n</watchface>\n");

        writeText(new File(projDir, "watchface/watch_face_config.xml"), sb.toString());
        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
