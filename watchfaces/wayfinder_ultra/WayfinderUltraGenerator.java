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

public class WayfinderUltraGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2; // 205
    static final int CY = H / 2; // 251

    // Apple Watch Ultra Wayfinder palette
    static final Color PURE_BLACK = Color.BLACK;
    static final Color PURE_WHITE = new Color(0xF6, 0xF7, 0xF9);
    static final Color TITAN_SILVER = new Color(0xC6, 0xCB, 0xD4);
    static final Color DIM_TEXT = new Color(0x88, 0x8F, 0x9C);
    static final Color BEZEL_DARK = new Color(0x16, 0x19, 0x1F);
    static final Color BEZEL_RIM = new Color(0x32, 0x38, 0x44);
    static final Color SUB_BG = new Color(0x11, 0x14, 0x19);
    static final Color SUB_TRACK = new Color(0x28, 0x2D, 0x36);

    static final Color ULTRA_ORANGE = new Color(0xFF, 0x5A, 0x1F);
    static final Color HR_RED = new Color(0xFF, 0x3B, 0x30);
    static final Color GREEN_OK = new Color(0x30, 0xD1, 0x58);
    static final Color NIGHT_RED = new Color(0xC8, 0x29, 0x1E);
    static final Color NIGHT_RED_DIM = new Color(0x9A, 0x24, 0x1B);

    static Font fontNumBold;
    static Font fontNumSemi;
    static Font fontNumLight;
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

    static void drawMountainIcon(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        GeneralPath p = new GeneralPath();
        p.moveTo(cx - 10f * s, cy + 6f * s);
        p.lineTo(cx - 3f * s, cy - 6.5f * s);
        p.lineTo(cx + 2.2f * s, cy + 2.2f * s);
        p.lineTo(cx + 5.0f * s, cy - 2.0f * s);
        p.lineTo(cx + 10f * s, cy + 6f * s);
        p.closePath();
        g.fill(p);
    }

    static void drawBaroIcon(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(cx - 7, cy - 7, 14, 14));
        g.draw(new Line2D.Double(cx, cy, cx + 4.0, cy - 3.6));
        g.fill(new Ellipse2D.Double(cx - 1.5, cy - 1.5, 3, 3));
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

    static void drawWalkingIcon(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx + 0.8 * s, cy - 11.5 * s, 5.2 * s, 5.2 * s));
        g.setStroke(new BasicStroke(2.7f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx + 1.2 * s, cy - 4.8 * s, cx - 1.4 * s, cy + 2.0 * s));
        g.draw(new Line2D.Double(cx + 0.8 * s, cy - 3.6 * s, cx + 5.8 * s, cy + 0.4 * s));
        g.draw(new Line2D.Double(cx + 0.5 * s, cy - 3.6 * s, cx - 4.8 * s, cy + 0.2 * s));
        g.draw(new Line2D.Double(cx - 1.4 * s, cy + 2.0 * s, cx + 4.4 * s, cy + 9.2 * s));
        g.draw(new Line2D.Double(cx - 1.4 * s, cy + 2.0 * s, cx - 5.2 * s, cy + 9.5 * s));
    }

    static void drawFlameIcon(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        GeneralPath p = new GeneralPath();
        p.moveTo(cx, cy + 8.2f * s);
        p.curveTo(cx - 6.8f * s, cy + 6.8f * s, cx - 7.0f * s, cy - 0.5f * s, cx - 2.6f * s, cy - 4.8f * s);
        p.curveTo(cx - 2.0f * s, cy - 2.0f * s, cx - 0.4f * s, cy - 1.4f * s, cx + 0.6f * s, cy - 8.2f * s);
        p.curveTo(cx + 5.8f * s, cy - 3.5f * s, cx + 7.2f * s, cy + 5.8f * s, cx, cy + 8.2f * s);
        p.closePath();
        g.fill(p);
    }

    static void drawSubDialDisc(Graphics2D g, int cx, int cy) {
        g.setColor(SUB_BG);
        g.fill(new Ellipse2D.Double(cx - 39, cy - 39, 78, 78));
        g.setColor(SUB_TRACK);
        g.setStroke(new BasicStroke(6.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(cx - 36, cy - 36, 72, 72));
    }

    static BufferedImage renderActiveBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // 1. Subtle deep titanium outer bezel ring (r=154..178)
        g.setColor(BEZEL_DARK);
        g.setStroke(new BasicStroke(24.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(CX - 166, CY - 166, 332, 332));
        g.setColor(BEZEL_RIM);
        g.setStroke(new BasicStroke(1.4f));
        g.draw(new Ellipse2D.Double(CX - 178, CY - 178, 356, 356));
        g.draw(new Ellipse2D.Double(CX - 154, CY - 154, 308, 308));

        // 2. Compass ticks on outer bezel (every 5°, major every 30°, skip label windows)
        for (int deg = 0; deg < 360; deg += 5) {
            if (deg % 30 == 0) continue; // Keep clean breaks for E/S/W/degree labels & north triangle
            double rad = Math.toRadians(deg - 90.0);
            double r1 = 171.0;
            double r2 = 177.0;
            g.setColor(new Color(0x5E, 0x66, 0x74));
            g.setStroke(new BasicStroke(1.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(
                CX + r1 * Math.cos(rad), CY + r1 * Math.sin(rad),
                CX + r2 * Math.cos(rad), CY + r2 * Math.sin(rad)
            ));
        }

        // Compass labels uniformly on outer bezel (r=166) with clean dark backing pads
        Font fDir = fontNumBold.deriveFont(Font.BOLD, 14f);
        Font fDeg = fontNumSemi.deriveFont(Font.PLAIN, 11f);
        for (int deg = 0; deg < 360; deg += 30) {
            double rad = Math.toRadians(deg - 90.0);
            float tx = (float) (CX + 166.0 * Math.cos(rad));
            float ty = (float) (CY + 166.0 * Math.sin(rad));
            if (deg == 0) {
                GeneralPath tri = new GeneralPath();
                tri.moveTo(CX, CY - 177);
                tri.lineTo(CX - 7, CY - 165);
                tri.lineTo(CX + 7, CY - 165);
                tri.closePath();
                g.setColor(ULTRA_ORANGE);
                g.fill(tri);
                drawCenteredText(g, "N", fDir, ULTRA_ORANGE, CX, CY - 154);
            } else if (deg == 90) {
                g.setColor(BEZEL_DARK);
                g.fill(new Ellipse2D.Double(tx - 10, ty - 10, 20, 20));
                drawCenteredText(g, "E", fDir, PURE_WHITE, tx, ty);
            } else if (deg == 180) {
                g.setColor(BEZEL_DARK);
                g.fill(new Ellipse2D.Double(tx - 10, ty - 10, 20, 20));
                drawCenteredText(g, "S", fDir, PURE_WHITE, tx, ty);
            } else if (deg == 270) {
                g.setColor(BEZEL_DARK);
                g.fill(new Ellipse2D.Double(tx - 10, ty - 10, 20, 20));
                drawCenteredText(g, "W", fDir, PURE_WHITE, tx, ty);
            } else {
                g.setColor(BEZEL_DARK);
                g.fill(new Ellipse2D.Double(tx - 12, ty - 9, 24, 18));
                drawCenteredText(g, String.valueOf(deg), fDeg, new Color(0xD2, 0xD7, 0xE0), tx, ty);
            }
        }

        // 3. Inner minute/hour chapter ring (r=144)
        for (int i = 0; i < 60; i++) {
            double rad = Math.toRadians(i * 6.0 - 90.0);
            boolean hour = (i % 5 == 0);
            double r1 = hour ? 131.0 : 140.0;
            double r2 = 148.0;
            g.setColor(hour ? PURE_WHITE : new Color(0x63, 0x6A, 0x76));
            g.setStroke(new BasicStroke(hour ? 3.8f : 1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (i == 0) continue; // N label sits near 12 o'clock
            g.draw(new Line2D.Double(
                CX + r1 * Math.cos(rad), CY + r1 * Math.sin(rad),
                CX + r2 * Math.cos(rad), CY + r2 * Math.sin(rad)
            ));
        }

        // 4. Three sub-dial dark bases & tracks: Left HR (130,251), Right Steps (280,251), Bottom Cal (205,328)
        drawSubDialDisc(g, 130, 251);
        drawSubDialDisc(g, 280, 251);
        drawSubDialDisc(g, 205, 328);

        // Sub-dial icons
        drawHeartFilled(g, 130, 234, 8.2f, HR_RED);
        drawWalkingIcon(g, 280, 234, 0.90f, GREEN_OK);
        drawFlameIcon(g, 205, 311, 0.95f, ULTRA_ORANGE);

        // 5. Corner static icons & units
        drawMountainIcon(g, 44, 42, 1.0f, ULTRA_ORANGE);
        drawCenteredText(g, "海拔 m", fontCnReg.deriveFont(Font.PLAIN, 11.5f), DIM_TEXT, 68, 63);

        // Bottom-left battery track arc (r=196, start=198 -> end=234 clock angle)
        g.setColor(SUB_TRACK);
        g.setStroke(new BasicStroke(9.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(CX - 196, CY - 196, 392, 392, 90 - 198, -(234 - 198), Arc2D.OPEN));

        // Bottom-right barometer icon + hPa unit
        drawBaroIcon(g, 292, 456, TITAN_SILVER);
        drawCenteredText(g, "hPa", fontNumSemi.deriveFont(Font.PLAIN, 13f), DIM_TEXT, 370, 456);

        g.dispose();
        return img;
    }

    static BufferedImage renderAodBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // Ultra night-mode red minimal outer 12 markers + north chevron
        g.setColor(NIGHT_RED_DIM);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new Ellipse2D.Double(CX - 170, CY - 170, 340, 340));

        for (int i = 0; i < 12; i++) {
            double rad = Math.toRadians(i * 30.0 - 90.0);
            if (i == 0) {
                GeneralPath tri = new GeneralPath();
                tri.moveTo(CX, CY - 176);
                tri.lineTo(CX - 7, CY - 163);
                tri.lineTo(CX + 7, CY - 163);
                tri.closePath();
                g.setColor(NIGHT_RED);
                g.fill(tri);
            } else {
                boolean card = (i % 3 == 0);
                double r1 = card ? 156.0 : 162.0;
                double r2 = 170.0;
                g.setColor(card ? NIGHT_RED : NIGHT_RED_DIM);
                g.setStroke(new BasicStroke(card ? 2.4f : 1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(
                    CX + r1 * Math.cos(rad), CY + r1 * Math.sin(rad),
                    CX + r2 * Math.cos(rad), CY + r2 * Math.sin(rad)
                ));
            }
        }
        g.dispose();
        return img;
    }

    // Rounded capsule baton hands inspired by Apple Watch Ultra Wayfinder (strictly symmetric around w/2, h/2)
    static BufferedImage renderBatonHand(int w, int h, float halfW, float tipDist, float tailDist, Color outer, Color innerSlot) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        float cx = w / 2f;
        float cy = h / 2f;

        // Smooth rounded stem connecting tail to baton body
        g.setColor(outer);
        g.setStroke(new BasicStroke(Math.max(4.0f, halfW * 0.62f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx, cy + tailDist, cx, cy - 10f));

        // Rounded capsule main body (baton)
        float bodyTop = cy - tipDist;
        float bodyBot = cy - 10f;
        float bodyW = halfW * 2.0f;
        g.setColor(outer);
        g.fill(new RoundRectangle2D.Float(cx - halfW, bodyTop, bodyW, bodyBot - bodyTop, bodyW, bodyW));

        // Soft recessed inner slot
        if (innerSlot != null) {
            float slotW = bodyW * 0.44f;
            float slotTop = bodyTop + bodyW * 0.52f;
            float slotBot = bodyBot - bodyW * 0.52f;
            if (slotBot > slotTop + 4f) {
                g.setColor(innerSlot);
                g.fill(new RoundRectangle2D.Float(cx - slotW / 2f, slotTop, slotW, slotBot - slotTop, slotW, slotW));
            }
        }

        // Smooth rounded center hub cap
        g.setColor(outer);
        g.fill(new Ellipse2D.Double(cx - 7.8, cy - 7.8, 15.6, 15.6));
        g.dispose();
        return img;
    }

    static BufferedImage renderSecondHand(int w, int h, float tipDist, float tailDist) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        float cx = w / 2f;
        float cy = h / 2f;
        g.setColor(ULTRA_ORANGE);
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx, cy + tailDist, cx, cy - tipDist));
        // Lollipop counter dot
        g.fill(new Ellipse2D.Double(cx - 4.2, cy - tipDist + 24.0, 8.4, 8.4));
        // Center cap
        g.fill(new Ellipse2D.Double(cx - 5.5, cy - 5.5, 11, 11));
        g.setColor(PURE_BLACK);
        g.fill(new Ellipse2D.Double(cx - 2.3, cy - 2.3, 4.6, 4.6));
        g.dispose();
        return img;
    }

    static void drawRotated(Graphics2D g, BufferedImage hand, double clockDeg) {
        AffineTransform old = g.getTransform();
        g.translate(CX, CY);
        g.rotate(Math.toRadians(clockDeg));
        g.drawImage(hand, -hand.getWidth() / 2, -hand.getHeight() / 2, null);
        g.setTransform(old);
    }

    static BufferedImage renderPreviewActive(BufferedImage bg, BufferedImage hrH, BufferedImage mnH, BufferedImage scH) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Top-left altitude: 428
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 21f));
        g.setColor(PURE_WHITE);
        FontMetrics fm = g.getFontMetrics();
        g.drawString("428", 58, 30 + fm.getAscent());

        // Top-right temp: 22° / 16/26
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 24f));
        fm = g.getFontMetrics();
        g.drawString("22", 354 - fm.stringWidth("22"), 28 + fm.getAscent());
        g.drawString("°", 356, 28 + fm.getAscent());
        Font fmm = fontNumSemi.deriveFont(Font.PLAIN, 14f);
        g.setFont(fmm);
        g.setColor(TITAN_SILVER);
        fm = g.getFontMetrics();
        g.drawString("16", 328 - fm.stringWidth("16"), 58 + fm.getAscent());
        g.drawString("/", 332, 58 + fm.getAscent());
        g.drawString("26", 342, 58 + fm.getAscent());

        // Date row + unread dot
        g.setColor(HR_RED);
        g.fill(new Ellipse2D.Double(200, 129, 10, 10));
        drawCenteredText(g, "周六", fontCnBold.deriveFont(Font.BOLD, 16f), ULTRA_ORANGE, 174, 162);
        drawCenteredText(g, "12/26", fontNumSemi.deriveFont(Font.PLAIN, 16f), PURE_WHITE, 224, 162);

        // Sub-dial arcs + live demo values
        g.setStroke(new BasicStroke(6.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(HR_RED);
        g.draw(new Arc2D.Double(130 - 36, 251 - 36, 72, 72, 90, -210, Arc2D.OPEN));
        drawCenteredText(g, "74", fontNumBold.deriveFont(Font.BOLD, 20f), PURE_WHITE, 130, 260);

        g.setColor(GREEN_OK);
        g.draw(new Arc2D.Double(280 - 36, 251 - 36, 72, 72, 90, -260, Arc2D.OPEN));
        drawCenteredText(g, "8420", fontNumBold.deriveFont(Font.BOLD, 14f), PURE_WHITE, 280, 260);

        g.setColor(ULTRA_ORANGE);
        g.draw(new Arc2D.Double(205 - 36, 328 - 36, 72, 72, 90, -195, Arc2D.OPEN));
        drawCenteredText(g, "386", fontNumBold.deriveFont(Font.BOLD, 18f), PURE_WHITE, 205, 337);

        // Bottom-left battery arc (82%)
        g.setColor(GREEN_OK);
        g.setStroke(new BasicStroke(9.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(CX - 196, CY - 196, 392, 392, 90 - 198, -29.5, Arc2D.OPEN));
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 22f));
        g.setColor(PURE_WHITE);
        fm = g.getFontMetrics();
        g.drawString("82", 84 - fm.stringWidth("82"), 442 + fm.getAscent());
        g.drawString("%", 86, 442 + fm.getAscent());

        // Bottom-right barometer: 1013
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 18f));
        g.setColor(PURE_WHITE);
        fm = g.getFontMetrics();
        g.drawString("1013", 352 - fm.stringWidth("1013"), 444 + fm.getAscent());

        // Hands at 10:09:32
        drawRotated(g, hrH, 304.5);
        drawRotated(g, mnH, 54.0);
        drawRotated(g, scH, 192.0);
        g.dispose();
        return p;
    }

    static BufferedImage renderPreviewAod(BufferedImage aodBg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(aodBg, 0, 0, null);
        drawCenteredText(g, "10:09", fontNumLight.deriveFont(Font.PLAIN, 74f), NIGHT_RED, CX, 240);
        drawCenteredText(g, "周六 12/26", fontCnLight.deriveFont(Font.PLAIN, 18f), NIGHT_RED_DIM, CX, 314);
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

        // Corner altitude (21px bold)
        Font altFont = fontNumBold.deriveFont(Font.BOLD, 21f);
        for (int i = 0; i < 10; i++) saveRes("alt_" + i, renderTextSprite(String.valueOf(i), altFont, PURE_WHITE, 13, 26));
        String altMinus = saveRes("alt_minus", renderTextSprite("-", altFont, PURE_WHITE, 9, 26));
        String altDef = saveRes("alt_def", renderTextSprite("-", altFont, PURE_WHITE, 12, 26));

        // Corner temp (24px bold) + ° + min/max (14px semi)
        Font tmpFont = fontNumBold.deriveFont(Font.BOLD, 24f);
        for (int i = 0; i < 10; i++) saveRes("tmp_" + i, renderTextSprite(String.valueOf(i), tmpFont, PURE_WHITE, 15, 28));
        String tmpMinus = saveRes("tmp_minus", renderTextSprite("-", tmpFont, PURE_WHITE, 10, 28));
        String tmpDef = saveRes("tmp_def", renderTextSprite("-", tmpFont, PURE_WHITE, 14, 28));
        String tmpDeg = saveRes("tmp_deg", renderTextSprite("°", tmpFont, PURE_WHITE, 12, 28));

        Font mmFont = fontNumSemi.deriveFont(Font.PLAIN, 14f);
        for (int i = 0; i < 10; i++) saveRes("mm_" + i, renderTextSprite(String.valueOf(i), mmFont, TITAN_SILVER, 9, 18));
        String mmMinus = saveRes("mm_minus", renderTextSprite("-", mmFont, TITAN_SILVER, 7, 18));
        String mmSlash = saveRes("mm_slash", renderTextSprite("/", mmFont, DIM_TEXT, 8, 18));

        // Battery (22px bold) + %
        Font batFont = fontNumBold.deriveFont(Font.BOLD, 22f);
        for (int i = 0; i < 10; i++) saveRes("bat_" + i, renderTextSprite(String.valueOf(i), batFont, PURE_WHITE, 14, 26));
        String batPct = saveRes("bat_pct", renderTextSprite("%", batFont, PURE_WHITE, 20, 26));

        // Barometer (18px bold)
        Font barFont = fontNumBold.deriveFont(Font.BOLD, 18f);
        for (int i = 0; i < 10; i++) saveRes("bar_" + i, renderTextSprite(String.valueOf(i), barFont, PURE_WHITE, 11, 24));
        String barDef = saveRes("bar_def", renderTextSprite("-", barFont, PURE_WHITE, 11, 24));

        // Date line (Mon..Sun, Month, /, Day) + unread dot
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        Font wkFont = fontCnBold.deriveFont(Font.BOLD, 16f);
        Font dtFont = fontNumSemi.deriveFont(Font.PLAIN, 16f);
        for (int i = 0; i < 7; i++) saveRes("wk_" + i, renderTextSprite(weeks[i], wkFont, ULTRA_ORANGE, 42, 22));
        for (int i = 0; i < 12; i++) saveRes("mon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), dtFont, PURE_WHITE, 24, 22));
        String dtSlash = saveRes("dt_slash", renderTextSprite("/", dtFont, TITAN_SILVER, 8, 22));
        for (int i = 0; i < 10; i++) saveRes("dd_" + i, renderTextSprite(String.valueOf(i), dtFont, PURE_WHITE, 11, 22));

        String msg0 = saveRes("msg_0", blank(10, 10, true));
        BufferedImage msg1Img = blank(10, 10, true);
        Graphics2D mg = g2(msg1Img);
        mg.setColor(HR_RED);
        mg.fill(new Ellipse2D.Double(0.5, 0.5, 9, 9));
        mg.dispose();
        String msg1 = saveRes("msg_1", msg1Img);

        // Sub-dial digits: HR (20px), Steps (16px), Cal (18px)
        Font hrFont = fontNumBold.deriveFont(Font.BOLD, 20f);
        for (int i = 0; i < 10; i++) saveRes("hr_" + i, renderTextSprite(String.valueOf(i), hrFont, PURE_WHITE, 13, 24));
        String hrDef = saveRes("hr_def", renderTextSprite("-", hrFont, PURE_WHITE, 12, 24));
        Font stFont = fontNumBold.deriveFont(Font.BOLD, 14f);
        for (int i = 0; i < 10; i++) saveRes("st_" + i, renderTextSprite(String.valueOf(i), stFont, PURE_WHITE, 9, 20));
        Font calFont = fontNumBold.deriveFont(Font.BOLD, 18f);
        for (int i = 0; i < 10; i++) saveRes("cl_" + i, renderTextSprite(String.valueOf(i), calFont, PURE_WHITE, 11, 22));

        // Soft rounded baton hands (centered at exact 205,251)
        BufferedImage hrHand = renderBatonHand(32, 216, 8.2f, 92f, 20f, PURE_WHITE, new Color(0x28, 0x2D, 0x36));
        String hrHandName = saveRes("hand_hr", hrHand);
        BufferedImage mnHand = renderBatonHand(26, 310, 6.4f, 136f, 24f, PURE_WHITE, new Color(0x28, 0x2D, 0x36));
        String mnHandName = saveRes("hand_mn", mnHand);
        BufferedImage scHand = renderSecondHand(22, 340, 148f, 34f);
        String scHandName = saveRes("hand_sc", scHand);

        // Night-mode red AOD digits (74px Light) + date
        Font aFont = fontNumLight.deriveFont(Font.PLAIN, 74f);
        for (int i = 0; i < 10; i++) saveRes("at_" + i, renderTextSprite(String.valueOf(i), aFont, NIGHT_RED, 42, 78));
        String atColon = saveRes("at_colon", renderTextSprite(":", aFont, NIGHT_RED, 18, 78));
        Font awkFont = fontCnLight.deriveFont(Font.PLAIN, 18f);
        Font adtFont = fontNumLight.deriveFont(Font.PLAIN, 18f);
        for (int i = 0; i < 7; i++) saveRes("awk_" + i, renderTextSprite(weeks[i], awkFont, NIGHT_RED_DIM, 44, 24));
        for (int i = 0; i < 12; i++) saveRes("amon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), adtFont, NIGHT_RED_DIM, 26, 24));
        String aSlash = saveRes("adt_slash", renderTextSprite("/", adtFont, NIGHT_RED_DIM, 10, 24));
        for (int i = 0; i < 10; i++) saveRes("add_" + i, renderTextSprite(String.valueOf(i), adtFont, NIGHT_RED_DIM, 12, 24));

        String hit = saveRes("hit", blank(32, 32, true));

        BufferedImage prevActive = renderPreviewActive(activeBg, hrHand, mnHand, scHand);
        BufferedImage prevAod = renderPreviewAod(aodBg);
        double aodRatio = calcNonBlackRatio(prevAod);
        System.out.printf(Locale.ROOT, "WayfinderUltra AOD non-black pixel ratio: %.2f%% (limit < 10%%)%n", aodRatio);

        savePngScaled(prevActive, 226, 276, new File(previewDir, "res.png"));
        saveJpeg(prevActive, 820, 1004, new File(previewDir, "cover.jpg"), 0.88f);
        saveJpeg(prevActive, 328, 402, new File(previewDir, "icon.jpg"), 0.88f);
        saveJpeg(prevAod, 820, 1004, new File(previewDir, "aod.jpg"), 0.88f);
        if (verifyActiveOut != null) { verifyActiveOut.getParentFile().mkdirs(); ImageIO.write(prevActive, "PNG", verifyActiveOut); }
        if (verifyAodOut != null) { verifyAodOut.getParentFile().mkdirs(); ImageIO.write(prevAod, "PNG", verifyAodOut); }

        String descXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Wayfinder Ultra</title>\n" +
            "  <title-cn>寻路者 Ultra</title-cn>\n" +
            "  <author>Meraki</author>\n" +
            "  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <version>1.1.0</version>\n" +
            "  <briefInfo>致敬 Apple Watch Ultra 寻路者战术指针码表（v2 柔化 HONOR Sans 字体 + 圆角棒形夜光针），配实时海拔/气压、三组子盘及暗夜红 AOD。</briefInfo>\n" +
            "  <font>Default</font>\n" +
            "  <font-cn>默认</font-cn>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "description.xml"), descXml);

        String infoXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Wayfinder Ultra</title>\n" +
            "  <title-cn>寻路者 Ultra</title-cn>\n" +
            "  <version>1.1.0</version>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"寻路者 Ultra\"},\"en\":{\"title\":\"Wayfinder Ultra\"}}</extra>\n" +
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
        // Corner Top-left: Altitude (8)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("alt_", 10)).append("\" res_name=\"").append(resList("alt_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"58,30\" res_position_relative=\"58,30\" value_type=\"8\" unused_data_type=\"0\" res_sign=\"").append(altMinus).append("\" res_default=\"").append(altDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Corner Top-right: Temp (4) + ° + Min (21) / Max (20)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("tmp_", 10)).append("\" res_name=\"").append(resList("tmp_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"354,28\" res_position_relative=\"354,28\" value_type=\"4\" unused_data_type=\"0\" res_sign=\"").append(tmpMinus).append("\" res_default=\"").append(tmpDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(tmpDeg).append("\" res_name=\"").append(tmpDeg).append("\" ambient_mode=\"0\" res_position=\"356,28\" res_position_relative=\"356,28\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("mm_", 10)).append("\" res_name=\"").append(resList("mm_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"328,58\" res_position_relative=\"328,58\" value_type=\"21\" unused_data_type=\"0\" res_sign=\"").append(mmMinus).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(mmSlash).append("\" res_name=\"").append(mmSlash).append("\" ambient_mode=\"0\" res_position=\"331,58\" res_position_relative=\"331,58\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("mm_", 10)).append("\" res_name=\"").append(resList("mm_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"341,58\" res_position_relative=\"341,58\" value_type=\"20\" unused_data_type=\"0\" res_sign=\"").append(mmMinus).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Corner Bottom-left: Battery arc (163) + digits (9) + %
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"0,0,410,502\" rect_relative=\"0,0,410,502\" center_point=\"205,251\" center_point_relative=\"205,251\" radius=\"196\" line_width=\"9\" start_angle=\"198\" end_angle=\"234\" value_type=\"163\" unused_data_type=\"0\" arc_color=\"#FF30D158\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("bat_", 10)).append("\" res_name=\"").append(resList("bat_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"84,442\" res_position_relative=\"84,442\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(batPct).append("\" res_name=\"").append(batPct).append("\" ambient_mode=\"0\" res_position=\"86,442\" res_position_relative=\"86,442\" />\n");
        // Corner Bottom-right: Barometer (7)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("bar_", 10)).append("\" res_name=\"").append(resList("bar_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"352,444\" res_position_relative=\"352,444\" value_type=\"7\" unused_data_type=\"0\" res_default=\"").append(barDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Inner top: Unread dot (72) + Weekday (52) MM/DD (51,/,70,71)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(msg0).append(",").append(msg1).append("\" res_name=\"").append(msg0).append(",").append(msg1).append("\" ambient_mode=\"0\" res_position=\"200,129\" res_position_relative=\"200,129\" value_type=\"72\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wk_", 7)).append("\" res_name=\"").append(resList("wk_", 7)).append("\" ambient_mode=\"0\" res_position=\"153,151\" res_position_relative=\"153,151\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mon_", 12)).append("\" res_name=\"").append(resList("mon_", 12)).append("\" ambient_mode=\"0\" res_position=\"198,151\" res_position_relative=\"198,151\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(dtSlash).append("\" res_name=\"").append(dtSlash).append("\" ambient_mode=\"0\" res_position=\"223,151\" res_position_relative=\"223,151\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"232,151\" res_position_relative=\"232,151\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"244,151\" res_position_relative=\"244,151\" value_type=\"71\" unused_data_type=\"0\" />\n");
        // Left sub-dial: HR (157, 2)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"88,209,84,84\" rect_relative=\"88,209,84,84\" center_point=\"42,42\" center_point_relative=\"42,42\" radius=\"36\" line_width=\"6\" start_angle=\"0\" end_angle=\"360\" value_type=\"157\" unused_data_type=\"0\" arc_color=\"#FFFF3B30\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("hr_", 10)).append("\" res_name=\"").append(resList("hr_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"130,260\" res_position_relative=\"130,260\" value_type=\"2\" unused_data_type=\"0\" res_default=\"").append(hrDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Right sub-dial: Steps (161, 0)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"238,209,84,84\" rect_relative=\"238,209,84,84\" center_point=\"42,42\" center_point_relative=\"42,42\" radius=\"36\" line_width=\"6\" start_angle=\"0\" end_angle=\"360\" value_type=\"161\" unused_data_type=\"0\" arc_color=\"#FF30D158\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("st_", 10)).append("\" res_name=\"").append(resList("st_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"280,260\" res_position_relative=\"280,260\" value_type=\"0\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Bottom sub-dial: Calories (158, 1)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"163,286,84,84\" rect_relative=\"163,286,84,84\" center_point=\"42,42\" center_point_relative=\"42,42\" radius=\"36\" line_width=\"6\" start_angle=\"0\" end_angle=\"360\" value_type=\"158\" unused_data_type=\"0\" arc_color=\"#FFFF5A1F\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("cl_", 10)).append("\" res_name=\"").append(resList("cl_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"205,337\" res_position_relative=\"205,337\" value_type=\"1\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // AOD Date row (night-mode red)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("awk_", 7)).append("\" res_name=\"").append(resList("awk_", 7)).append("\" ambient_mode=\"1\" res_position=\"146,302\" res_position_relative=\"146,302\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("amon_", 12)).append("\" res_name=\"").append(resList("amon_", 12)).append("\" ambient_mode=\"1\" res_position=\"198,302\" res_position_relative=\"198,302\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aSlash).append("\" res_name=\"").append(aSlash).append("\" ambient_mode=\"1\" res_position=\"226,302\" res_position_relative=\"226,302\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"238,302\" res_position_relative=\"238,302\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"251,302\" res_position_relative=\"251,302\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // TIME: Active analog sword hands + AOD Night-mode digital HH:MM (NO seconds in AOD)
        int ti = 0;
        sb.append("  <element label=\"TIME\" index=\"2\">\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"HAND_RES\" ambient_mode=\"0\" res_active_left=\"").append(hrHandName).append("\" res_name=\"").append(hrHandName).append("\" rotate_start_angel=\"0\" rotate_end_angel=\"360\" rotate_point_hand=\"16,108\" rotate_point_angel=\"205,251\" rotate_rect=\"189,143,32,216\" rotate_rect_relative=\"189,143,32,216\" is_rotate_type=\"0\" value_type=\"150\" rotation_center_x=\"205\" rotation_center_y=\"251\" center_x=\"16\" center_y=\"108\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"HAND_RES\" ambient_mode=\"0\" res_active_left=\"").append(mnHandName).append("\" res_name=\"").append(mnHandName).append("\" rotate_start_angel=\"0\" rotate_end_angel=\"360\" rotate_point_hand=\"13,155\" rotate_point_angel=\"205,251\" rotate_rect=\"192,96,26,310\" rotate_rect_relative=\"192,96,26,310\" is_rotate_type=\"0\" value_type=\"153\" rotation_center_x=\"205\" rotation_center_y=\"251\" center_x=\"13\" center_y=\"155\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"HAND_RES\" ambient_mode=\"0\" res_active_left=\"").append(scHandName).append("\" res_name=\"").append(scHandName).append("\" rotate_start_angel=\"0\" rotate_end_angel=\"360\" rotate_point_hand=\"11,170\" rotate_point_angel=\"205,251\" rotate_rect=\"194,81,22,340\" rotate_rect_relative=\"194,81,22,340\" is_rotate_type=\"0\" value_type=\"154\" rotation_center_x=\"205\" rotation_center_y=\"251\" center_x=\"11\" center_y=\"170\" />\n");
        // AOD HH:MM
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"112,201\" res_position_relative=\"112,201\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"154,201\" res_position_relative=\"154,201\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(atColon).append("\" res_name=\"").append(atColon).append("\" ambient_mode=\"1\" res_position=\"196,201\" res_position_relative=\"196,201\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"214,201\" res_position_relative=\"214,201\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"256,201\" res_position_relative=\"256,201\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // 8 fixed WIDGET jumps
        sb.append("  <element label=\"WIDGET\" index=\"3\">\n");
        sb.append(widgetFixed(0, 20, 18, 118, 62, 22, hit));   // 海拔
        sb.append(widgetFixed(1, 272, 18, 118, 66, 21, hit));  // 天气
        sb.append(widgetFixed(2, 276, 434, 116, 48, 23, hit)); // 气压
        sb.append(widgetFixed(3, 146, 144, 118, 36, 28, hit)); // 日期 -> 闹钟
        sb.append(widgetFixed(4, 88, 209, 84, 84, 11, hit));   // 心率
        sb.append(widgetFixed(5, 238, 209, 84, 84, 10, hit));  // 步数
        sb.append(widgetFixed(6, 163, 286, 84, 84, 12, hit));  // 卡路里
        sb.append(widgetFixed(7, 175, 221, 60, 60, 37, hit));  // 中轴 -> 指南针
        sb.append("  </element>\n</watchface>\n");

        writeText(new File(projDir, "watchface/watch_face_config.xml"), sb.toString());
        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
