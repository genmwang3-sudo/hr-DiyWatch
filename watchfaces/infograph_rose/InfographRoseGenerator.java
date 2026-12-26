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

public class InfographRoseGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2; // 205
    static final int CY = H / 2; // 251

    // Sub-dial centers (matching Image 2 layout & proportions)
    static final int TOP_LOGO_X = CX, TOP_LOGO_Y = 136;
    static final int LEFT_SUB_X = 108, LEFT_SUB_Y = CY, SUB_R = 52;
    static final int RIGHT_SUB_X = 302, RIGHT_SUB_Y = CY;
    static final int BOT_SUB_X = CX, BOT_SUB_Y = 346, BOT_R = 46;

    // Color palette (matching Image 2: pure black + crisp white + muted dusty rose)
    static final Color PURE_WHITE = new Color(0xFF, 0xFF, 0xFF);
    static final Color OFF_WHITE = new Color(0xF2, 0xF2, 0xF4);
    static final Color SOFT_WHITE = new Color(0xD8, 0xD8, 0xDC);
    static final Color ROSE = new Color(0x9C, 0x57, 0x52);
    static final Color ROSE_BRIGHT = new Color(0xB8, 0x73, 0x6D);
    static final Color ROSE_TRACK = new Color(0x3A, 0x24, 0x23);
    static final Color ROSE_TICK = new Color(0x6E, 0x45, 0x42);
    static final Color SUB_BG = new Color(0x18, 0x15, 0x16);
    static final Color DARK_TRACK = new Color(0x30, 0x30, 0x34);
    static final Color BOT_TICK_DIM = new Color(0x3E, 0x36, 0x36);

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

    static void drawAppleLogo(Graphics2D g, float cx, float cy, float scale) {
        g.setColor(PURE_WHITE);
        // Body built from smooth cubic curves centered at (cx, cy)
        GeneralPath body = new GeneralPath();
        body.moveTo(cx, cy - 5.5f * scale);
        // Right upper lobe
        body.curveTo(cx + 3.2f * scale, cy - 9.0f * scale, cx + 9.2f * scale, cy - 8.8f * scale, cx + 11.4f * scale, cy - 4.2f * scale);
        // Bite cutout on right side
        body.curveTo(cx + 7.2f * scale, cy - 2.0f * scale, cx + 7.4f * scale, cy + 4.4f * scale, cx + 12.2f * scale, cy + 6.4f * scale);
        // Lower right side to bottom right lobe
        body.curveTo(cx + 10.6f * scale, cy + 11.2f * scale, cx + 7.2f * scale, cy + 15.8f * scale, cx + 4.1f * scale, cy + 15.6f * scale);
        // Bottom dip
        body.curveTo(cx + 2.2f * scale, cy + 15.5f * scale, cx + 1.1f * scale, cy + 14.3f * scale, cx, cy + 14.3f * scale);
        body.curveTo(cx - 1.1f * scale, cy + 14.3f * scale, cx - 2.2f * scale, cy + 15.5f * scale, cx - 4.1f * scale, cy + 15.6f * scale);
        // Lower left lobe
        body.curveTo(cx - 7.4f * scale, cy + 15.8f * scale, cx - 12.4f * scale, cy + 9.2f * scale, cx - 12.4f * scale, cy + 1.2f * scale);
        // Upper left lobe
        body.curveTo(cx - 12.4f * scale, cy - 5.8f * scale, cx - 6.8f * scale, cy - 9.2f * scale, cx - 2.8f * scale, cy - 7.4f * scale);
        body.curveTo(cx - 1.3f * scale, cy - 6.7f * scale, cx - 0.6f * scale, cy - 5.5f * scale, cx, cy - 5.5f * scale);
        body.closePath();
        g.fill(body);

        // Leaf angled upper right
        GeneralPath leaf = new GeneralPath();
        leaf.moveTo(cx + 0.3f * scale, cy - 8.4f * scale);
        leaf.curveTo(cx + 0.5f * scale, cy - 13.0f * scale, cx + 4.2f * scale, cy - 16.0f * scale, cx + 7.4f * scale, cy - 15.8f * scale);
        leaf.curveTo(cx + 7.2f * scale, cy - 11.4f * scale, cx + 3.8f * scale, cy - 8.3f * scale, cx + 0.3f * scale, cy - 8.4f * scale);
        leaf.closePath();
        g.fill(leaf);
    }

    static void drawHeartOutline(Graphics2D g, float cx, float cy, float size) {
        GeneralPath heart = new GeneralPath();
        float s = size;
        heart.moveTo(cx, cy + 0.80f * s);
        heart.curveTo(cx - 1.05f * s, cy + 0.15f * s, cx - 1.12f * s, cy - 0.72f * s, cx - 0.52f * s, cy - 0.82f * s);
        heart.curveTo(cx - 0.18f * s, cy - 0.88f * s, cx - 0.04f * s, cy - 0.62f * s, cx, cy - 0.45f * s);
        heart.curveTo(cx + 0.04f * s, cy - 0.62f * s, cx + 0.18f * s, cy - 0.88f * s, cx + 0.52f * s, cy - 0.82f * s);
        heart.curveTo(cx + 1.12f * s, cy - 0.72f * s, cx + 1.05f * s, cy + 0.15f * s, cx, cy + 0.80f * s);
        heart.closePath();

        // Gradient stroke mimicking Image 2's rose heart fading softly at lower-right
        g.setPaint(new GradientPaint(
            cx - s, cy - s, new Color(0xBA, 0x71, 0x6A),
            cx + 0.9f * s, cy + 0.8f * s, new Color(0x42, 0x24, 0x22)
        ));
        g.setStroke(new BasicStroke(6.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(heart);
    }

    static void drawWalkingPerson(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx - 1.8f * s, cy - 7.8f * s, 3.6f * s, 3.6f * s));
        g.setStroke(new BasicStroke(2.2f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        // Torso
        g.draw(new Line2D.Double(cx + 0.2f * s, cy - 3.6f * s, cx - 0.8f * s, cy + 1.2f * s));
        // Arms
        g.draw(new Line2D.Double(cx - 0.2f * s, cy - 2.6f * s, cx - 3.6f * s, cy - 0.4f * s));
        g.draw(new Line2D.Double(cx + 0.2f * s, cy - 2.6f * s, cx + 3.2f * s, cy - 0.6f * s));
        // Legs
        g.draw(new Line2D.Double(cx - 0.8f * s, cy + 1.2f * s, cx - 3.2f * s, cy + 5.8f * s));
        g.draw(new Line2D.Double(cx - 0.8f * s, cy + 1.2f * s, cx + 2.8f * s, cy + 4.4f * s));
        g.draw(new Line2D.Double(cx + 2.8f * s, cy + 4.4f * s, cx + 3.4f * s, cy + 6.4f * s));
    }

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

    static BufferedImage renderBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, W, H);

        // 1. Oversized main dial tick ring (matching Image 2 full-width presence)
        double rOuter = 186.0;
        // 120 fine ticks + 12 bold white hour ticks
        for (int i = 0; i < 120; i++) {
            double rad = Math.toRadians(i * 3.0 - 90.0);
            boolean hour = (i % 10 == 0);
            boolean min = (i % 2 == 0);
            if (hour) {
                g.setColor(PURE_WHITE);
                g.setStroke(new BasicStroke(3.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(
                    CX + 168.0 * Math.cos(rad), CY + 168.0 * Math.sin(rad),
                    CX + rOuter * Math.cos(rad), CY + rOuter * Math.sin(rad)
                ));
            } else if (min) {
                g.setColor(ROSE_TICK);
                g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(
                    CX + 172.0 * Math.cos(rad), CY + 172.0 * Math.sin(rad),
                    CX + rOuter * Math.cos(rad), CY + rOuter * Math.sin(rad)
                ));
            } else {
                g.setColor(new Color(0x46, 0x2B, 0x29));
                g.setStroke(new BasicStroke(0.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(
                    CX + 175.0 * Math.cos(rad), CY + 175.0 * Math.sin(rad),
                    CX + rOuter * Math.cos(rad), CY + rOuter * Math.sin(rad)
                ));
            }
        }

        // 2. Top-right temperature curved white arc (clock 18..54, mid=36.0; clean bar since Watch Fit 6 has no temp-ratio)
        double trR = 198.0;
        g.setColor(OFF_WHITE);
        g.setStroke(new BasicStroke(10.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(CX - trR, CY - trR, trR * 2, trR * 2, 36, 36, Arc2D.OPEN));

        // 3. Bottom-left battery dark track arc (exact match to ARC_RES: center=(205,251), r=198, 192..232)
        double blR = 198.0;
        g.setColor(DARK_TRACK);
        g.setStroke(new BasicStroke(11.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(CX - blR, CY - blR, blR * 2, blR * 2, 90 - 232, 232 - 192, Arc2D.OPEN));

        // 4. Top center Apple logo
        drawAppleLogo(g, TOP_LOGO_X, TOP_LOGO_Y, 1.35f);

        // (Left sub-dial, Right sub-dial, and Bottom-right calorie icon are rendered inside WIDGET <option> sprites
        // so switching custom options on the watch leaves no ghost graphics behind.)

        // 7. Bottom sub-dial: 48 uniform dim radial ticks (lit dynamically by standup ARC_RES + stencil mask)
        for (int i = 0; i < 48; i++) {
            double clockDeg = i * (360.0 / 48.0);
            double rad = Math.toRadians(clockDeg - 90.0);
            g.setColor(BOT_TICK_DIM);
            g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(
                BOT_SUB_X + 37.5 * Math.cos(rad), BOT_SUB_Y + 37.5 * Math.sin(rad),
                BOT_SUB_X + 45.0 * Math.cos(rad), BOT_SUB_Y + 45.0 * Math.sin(rad)
            ));
        }

        g.dispose();
        return img;
    }

    // Stencil mask (100x100) placed on top of the bottom Standup ARC_RES so only the 48 radial ticks shine through
    static BufferedImage renderBotTickMask() {
        BufferedImage img = blank(100, 100, true);
        Graphics2D g = g2(img);
        Area annulus = new Area(new Ellipse2D.Double(2.5, 2.5, 95.0, 95.0)); // outer r=47.5
        annulus.subtract(new Area(new Ellipse2D.Double(14.5, 14.5, 71.0, 71.0))); // inner r=35.5
        g.setColor(Color.BLACK);
        g.fill(annulus);

        g.setComposite(AlphaComposite.Clear);
        g.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 48; i++) {
            double clockDeg = i * (360.0 / 48.0);
            double rad = Math.toRadians(clockDeg - 90.0);
            g.draw(new Line2D.Double(
                50.0 + 37.5 * Math.cos(rad), 50.0 + 37.5 * Math.sin(rad),
                50.0 + 45.0 * Math.cos(rad), 50.0 + 45.0 * Math.sin(rad)
            ));
        }
        g.dispose();
        return img;
    }

    static BufferedImage renderSubDialBase() {
        BufferedImage img = blank(104, 104, true);
        Graphics2D g = g2(img);
        g.setColor(SUB_BG);
        g.fill(new Ellipse2D.Double(0, 0, 104, 104));
        g.dispose();
        return img;
    }

    static BufferedImage renderSubDialRing(float lineWidth) {
        BufferedImage img = renderSubDialBase();
        Graphics2D g = g2(img);
        g.setColor(ROSE_TRACK);
        g.setStroke(new BasicStroke(lineWidth, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(10.0, 10.0, 84.0, 84.0));
        g.dispose();
        return img;
    }

    static void drawCrescentMoon(Graphics2D g, float cx, float cy, float r, Color color) {
        Area moon = new Area(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        moon.subtract(new Area(new Ellipse2D.Double(cx - r * 0.2f, cy - r * 1.15f, r * 1.75f, r * 1.75f)));
        g.setColor(color);
        g.fill(moon);
    }

    static void drawSpeechBubbles(Graphics2D g, float cx, float cy, boolean unread) {
        // Back bubble (right)
        g.setColor(SOFT_WHITE);
        g.fill(new Ellipse2D.Double(cx - 2, cy - 8, 22, 17));
        GeneralPath tailR = new GeneralPath();
        tailR.moveTo(cx + 12, cy + 7);
        tailR.lineTo(cx + 18, cy + 12);
        tailR.lineTo(cx + 16, cy + 5);
        tailR.closePath();
        g.fill(tailR);

        // Front bubble (left)
        g.setColor(PURE_WHITE);
        g.fill(new Ellipse2D.Double(cx - 17, cy - 13, 25, 19));
        GeneralPath tailL = new GeneralPath();
        tailL.moveTo(cx - 10, cy + 4);
        tailL.lineTo(cx - 15, cy + 10);
        tailL.lineTo(cx - 4, cy + 6);
        tailL.closePath();
        g.fill(tailL);

        // Two subtle eye dots inside front bubble
        g.setColor(new Color(0x18, 0x15, 0x16));
        g.fill(new Ellipse2D.Double(cx - 10, cy - 6, 3.2, 3.2));
        g.fill(new Ellipse2D.Double(cx - 2, cy - 6, 3.2, 3.2));

        if (unread) {
            g.setColor(new Color(0xE8, 0x5A, 0x54));
            g.fill(new Ellipse2D.Double(cx + 10, cy - 15, 9, 9));
        }
    }

    static void drawMusicNote(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(2.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.fill(new Ellipse2D.Double(cx - 11, cy + 4, 8, 6.5));
        g.fill(new Ellipse2D.Double(cx + 3, cy + 1, 8, 6.5));
        g.draw(new Line2D.Double(cx - 3.5, cy + 6, cx - 3.5, cy - 11));
        g.draw(new Line2D.Double(cx + 10.5, cy + 3, cx + 10.5, cy - 14));
        g.setStroke(new BasicStroke(4.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx - 3.5, cy - 11, cx + 10.5, cy - 14));
    }

    static void drawStopwatchIcon(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(cx - 10, cy - 7, 20, 20));
        g.draw(new Line2D.Double(cx - 4, cy - 12, cx + 4, cy - 12));
        g.draw(new Line2D.Double(cx, cy - 12, cx, cy - 7));
        g.draw(new Line2D.Double(cx + 8, cy - 9, cx + 11, cy - 6));
        g.draw(new Line2D.Double(cx, cy + 3, cx, cy - 3));
        g.draw(new Line2D.Double(cx, cy + 3, cx + 5, cy + 5));
    }

    static BufferedImage renderOpt0Hr() {
        BufferedImage img = renderSubDialBase();
        Graphics2D g = g2(img);
        drawHeartOutline(g, 52, 51, 31f);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt1Stress() {
        BufferedImage img = renderSubDialRing(7.0f);
        Graphics2D g = g2(img);
        drawCenteredText(g, "压力", fontCnReg.deriveFont(Font.PLAIN, 14f), ROSE_BRIGHT, 52, 74);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt2Stand() {
        BufferedImage img = renderSubDialRing(8.0f);
        Graphics2D g = g2(img);
        drawCenteredText(g, "站立", fontCnReg.deriveFont(Font.PLAIN, 14f), ROSE_BRIGHT, 52, 75);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt3Workout() {
        BufferedImage img = renderSubDialRing(4.0f);
        Graphics2D g = g2(img);
        drawWalkingPerson(g, 52, 42, 1.8f, PURE_WHITE);
        drawCenteredText(g, "锻炼", fontCnReg.deriveFont(Font.PLAIN, 14f), ROSE_BRIGHT, 52, 74);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt4Steps() {
        BufferedImage img = renderSubDialRing(8.0f);
        Graphics2D g = g2(img);
        drawWalkingPerson(g, 52, 76, 1.25f, ROSE_BRIGHT);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt5Cal() {
        BufferedImage img = renderSubDialRing(8.0f);
        Graphics2D g = g2(img);
        drawFlameIcon(g, 52, 75, 1.05f, ROSE_BRIGHT);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt6Sleep() {
        BufferedImage img = renderSubDialRing(4.0f);
        Graphics2D g = g2(img);
        drawCrescentMoon(g, 52, 40, 15f, PURE_WHITE);
        drawCenteredText(g, "睡眠", fontCnReg.deriveFont(Font.PLAIN, 14f), ROSE_BRIGHT, 52, 74);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt7Spo2() {
        BufferedImage img = renderSubDialRing(4.0f);
        Graphics2D g = g2(img);
        drawCenteredText(g, "SpO2", fontNumBold.deriveFont(Font.PLAIN, 16f), PURE_WHITE, 52, 42);
        drawCenteredText(g, "血氧", fontCnReg.deriveFont(Font.PLAIN, 14f), ROSE_BRIGHT, 52, 72);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt8Cal() {
        BufferedImage img = blank(130, 62, true);
        Graphics2D g = g2(img);
        // Matches v8 screen coords: 千卡 centered at (306+17=323, 435+13=448), flame at (350, 448)
        drawCenteredText(g, "千卡", fontCnReg.deriveFont(Font.PLAIN, 15f), SOFT_WHITE, 73, 28);
        drawFlameIcon(g, 100, 28, 1.15f, ROSE_BRIGHT);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt9Alipay() {
        BufferedImage img = blank(130, 62, true);
        Graphics2D g = g2(img);
        g.setColor(ROSE);
        g.fill(new RoundRectangle2D.Double(22, 15, 28, 28, 7, 7));
        drawCenteredText(g, "支", fontCnBold.deriveFont(Font.PLAIN, 18f), PURE_WHITE, 36, 29);
        drawCenteredText(g, "支付宝", fontCnReg.deriveFont(Font.PLAIN, 18f), PURE_WHITE, 88, 29);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt10Msg(boolean unread) {
        BufferedImage img = blank(130, 62, true);
        Graphics2D g = g2(img);
        drawSpeechBubbles(g, 36, 29, unread);
        drawCenteredText(g, unread ? "新消息" : "消息", fontCnReg.deriveFont(Font.PLAIN, 18f), PURE_WHITE, 88, 29);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt11Music() {
        BufferedImage img = blank(130, 62, true);
        Graphics2D g = g2(img);
        drawMusicNote(g, 36, 29, ROSE_BRIGHT);
        drawCenteredText(g, "音乐", fontCnReg.deriveFont(Font.PLAIN, 18f), PURE_WHITE, 84, 29);
        g.dispose();
        return img;
    }

    static BufferedImage renderOpt12Stopwatch() {
        BufferedImage img = blank(130, 62, true);
        Graphics2D g = g2(img);
        drawStopwatchIcon(g, 36, 29, ROSE_BRIGHT);
        drawCenteredText(g, "秒表", fontCnReg.deriveFont(Font.PLAIN, 18f), PURE_WHITE, 84, 29);
        g.dispose();
        return img;
    }

    static BufferedImage renderBorderSub() {
        BufferedImage img = blank(104, 104, true);
        Graphics2D g = g2(img);
        g.setColor(new Color(0xB8, 0x73, 0x6D, 0xE6));
        g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(2, 2, 100, 100));
        g.dispose();
        return img;
    }

    static BufferedImage renderBorderBr() {
        BufferedImage img = blank(130, 62, true);
        Graphics2D g = g2(img);
        g.setColor(new Color(0xB8, 0x73, 0x6D, 0xE6));
        g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new RoundRectangle2D.Double(2, 2, 126, 58, 16, 16));
        g.dispose();
        return img;
    }

    // Symmetric hands around exact canvas center (w/2, h/2) so watch engine pivot is locked at (205, 251)
    static BufferedImage renderSymmetricSolidHand(int w, int h, int tipY, float thickness, float connectorBottomY, float connectorW) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        float cx = w / 2f;
        float cy = h / 2f;

        // Subtle dark drop shadow for depth over sub-dials
        g.setColor(new Color(0, 0, 0, 110));
        g.setStroke(new BasicStroke(thickness + 2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx, connectorBottomY - 12f, cx, tipY + 1f));

        // Thin white stem from pivot to capsule
        g.setColor(PURE_WHITE);
        g.setStroke(new BasicStroke(connectorW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx, cy, cx, connectorBottomY));

        // Bold solid white rounded capsule (matching Image 2)
        g.setColor(PURE_WHITE);
        g.setStroke(new BasicStroke(thickness, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx, connectorBottomY - 4f, cx, tipY));

        g.dispose();
        return img;
    }

    static BufferedImage renderSymmetricSecondHand(int w, int h, int tipY, int tailY) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        float cx = w / 2f;
        float cy = h / 2f;

        g.setColor(ROSE_BRIGHT);
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx, tailY, cx, tipY));

        // Center white ring with dark rose core (matching Image 2)
        g.setColor(PURE_WHITE);
        g.fill(new Ellipse2D.Double(cx - 7.0, cy - 7.0, 14.0, 14.0));
        g.setColor(new Color(0x52, 0x26, 0x24));
        g.fill(new Ellipse2D.Double(cx - 4.0, cy - 4.0, 8.0, 8.0));
        g.dispose();
        return img;
    }

    static void drawRotatedCenterHand(Graphics2D g, BufferedImage hand, double cx, double cy, double deg) {
        AffineTransform old = g.getTransform();
        g.translate(cx, cy);
        g.rotate(Math.toRadians(deg));
        g.drawImage(hand, -hand.getWidth() / 2, -hand.getHeight() / 2, null);
        g.setTransform(old);
    }

    static BufferedImage renderPreview(BufferedImage bg, BufferedImage botTickMask, BufferedImage hourHand, BufferedImage minHand, BufferedImage secHand) {
        BufferedImage prev = blank(W, H, false);
        Graphics2D g = g2(prev);
        g.drawImage(bg, 0, 0, null);

        // Sample Top-left: 26 周六 / 12月26日
        drawCenteredText(g, "26", fontNumSemi.deriveFont(Font.PLAIN, 22f), PURE_WHITE, 60, 52);
        drawCenteredText(g, "周六", fontCnReg.deriveFont(Font.PLAIN, 21f), PURE_WHITE, 107, 52);
        drawCenteredText(g, "12月26日", fontCnReg.deriveFont(Font.PLAIN, 16f), SOFT_WHITE, 82, 78);

        // Sample Top-right: -9° + -9 / 0 (aligned to 18..54 arc midpoint 36°)
        drawCenteredText(g, "-9°", fontNumSemi.deriveFont(Font.PLAIN, 28f), PURE_WHITE, 346, 56);
        drawCenteredText(g, "-9", fontNumSemi.deriveFont(Font.PLAIN, 15f), SOFT_WHITE, 246, 59.5f);
        drawCenteredText(g, "0", fontNumSemi.deriveFont(Font.PLAIN, 15f), SOFT_WHITE, 372, 153.5f);

        // Sample Left sub-dial HR: disc + heart + 73 (default option 0)
        g.drawImage(renderOpt0Hr(), 56, 199, null);
        drawCenteredText(g, "73", fontNumBold.deriveFont(Font.PLAIN, 18f), PURE_WHITE, LEFT_SUB_X, LEFT_SUB_Y + 8);

        // Sample Right sub-dial Steps: disc + track + person + arc + 1034 (default option 4)
        g.drawImage(renderOpt4Steps(), 250, 199, null);
        g.setColor(new Color(0xB8, 0x68, 0x62));
        g.setStroke(new BasicStroke(8.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(RIGHT_SUB_X - 42.0, RIGHT_SUB_Y - 42.0, 84.0, 84.0, 90, -140, Arc2D.OPEN));
        drawCenteredText(g, "1034", fontNumSemi.deriveFont(Font.PLAIN, 20f), ROSE_BRIGHT, RIGHT_SUB_X, RIGHT_SUB_Y - 6);

        // Sample Bottom sub-dial dynamic 48-tick standup ring (~67% / 240 deg) + time: 09:57
        g.setColor(new Color(0xC4, 0x76, 0x70));
        g.setStroke(new BasicStroke(9.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(BOT_SUB_X - 41.5, BOT_SUB_Y - 41.5, 83.0, 83.0, 90, -240, Arc2D.OPEN));
        g.drawImage(botTickMask, 155, 296, null);
        drawCenteredText(g, "09:57", fontNumBold.deriveFont(Font.PLAIN, 21f), PURE_WHITE, BOT_SUB_X, BOT_SUB_Y);

        // Sample Bottom-left battery arc + 71% (aligned to 192..232 arc midpoint 212°)
        double blR = 198.0;
        g.setColor(PURE_WHITE);
        g.setStroke(new BasicStroke(11.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(CX - blR, CY - blR, blR * 2, blR * 2, 90 - 232, 28, Arc2D.OPEN));
        drawCenteredText(g, "71%", fontNumSemi.deriveFont(Font.PLAIN, 27f), PURE_WHITE, 82, 458);

        // Sample Bottom-right calories: 54千卡 + flame (default option 8)
        g.drawImage(renderOpt8Cal(), 250, 420, null);
        drawCenteredText(g, "54", fontNumSemi.deriveFont(Font.PLAIN, 20f), PURE_WHITE, 292, 448);

        // Sample hands (matching Image 2 aesthetic ~ 3:06 / 10:09)
        drawRotatedCenterHand(g, hourHand, CX, CY, 92.0);
        drawRotatedCenterHand(g, minHand, CX, CY, 25.0);
        drawRotatedCenterHand(g, secHand, CX, CY, 60.0);

        g.dispose();
        return prev;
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

        // 1. Background + bottom 48-tick dynamic stencil mask
        String bgName = saveRes("bg", renderBackground());
        BufferedImage bg = ImageIO.read(new File(resDir, bgName));
        BufferedImage botTickMask = renderBotTickMask();
        String botTickMaskName = saveRes("bot_tick_mask", botTickMask);

        // 2. Weekday SELECTED_RES (DATA_WEEK=52):
        // TemplateWatch prepends the 7th image as frame 0, so input order MUST be Mon..Sun!
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        for (int i = 0; i < 7; i++) {
            saveRes("week_" + i, renderTextSprite(weeks[i], fontCnReg.deriveFont(Font.PLAIN, 21f), PURE_WHITE, 54, 28));
        }

        // 3. Date digits (0-9) for top-left DATA_DATE=17
        Font dateFont = fontNumSemi.deriveFont(Font.PLAIN, 22f);
        for (int i = 0; i < 10; i++) {
            saveRes("date_" + i, renderTextSprite(String.valueOf(i), dateFont, PURE_WHITE, 14, 28));
        }

        // 4. Month sprites (1月..12月) for top-left second line DATA_MONTH=51
        for (int i = 0; i < 12; i++) {
            saveRes("month_" + i, renderTextSprite((i + 1) + "月", fontCnReg.deriveFont(Font.PLAIN, 16f), SOFT_WHITE, 44, 24));
        }
        // Small date digits + "日" for second line (e.g. 12月26日)
        Font subDateFont = fontCnReg.deriveFont(Font.PLAIN, 16f);
        for (int i = 0; i < 10; i++) {
            saveRes("sdate_" + i, renderTextSprite(String.valueOf(i), subDateFont, SOFT_WHITE, 10, 24));
        }
        String dayChar = saveRes("day_char", renderTextSprite("日", subDateFont, SOFT_WHITE, 20, 24));

        // 5. Top-right Temperature digits (0-9) + minus + default + degree
        Font tempFont = fontNumSemi.deriveFont(Font.PLAIN, 28f);
        for (int i = 0; i < 10; i++) {
            saveRes("temp_" + i, renderTextSprite(String.valueOf(i), tempFont, PURE_WHITE, 18, 34));
        }
        String tempMinus = saveRes("temp_minus", renderTextSprite("-", tempFont, PURE_WHITE, 12, 34));
        String tempDef = saveRes("temp_def", renderTextSprite("-", tempFont, PURE_WHITE, 16, 34));
        String tempDeg = saveRes("temp_deg", renderTextSprite("°", tempFont, PURE_WHITE, 12, 34));

        // 6. Top-right min/max small temp digits (0-9) + minus
        Font tempSmFont = fontNumSemi.deriveFont(Font.PLAIN, 15f);
        for (int i = 0; i < 10; i++) {
            saveRes("tsm_" + i, renderTextSprite(String.valueOf(i), tempSmFont, SOFT_WHITE, 10, 19));
        }
        String tsmMinus = saveRes("tsm_minus", renderTextSprite("-", tempSmFont, SOFT_WHITE, 8, 19));

        // 7. Left sub-dial Heart Rate digits (0-9) + default dash
        Font hrFont = fontNumBold.deriveFont(Font.PLAIN, 18f);
        for (int i = 0; i < 10; i++) {
            saveRes("hr_" + i, renderTextSprite(String.valueOf(i), hrFont, PURE_WHITE, 12, 24));
        }
        String hrDef = saveRes("hr_def", renderTextSprite("-", hrFont, PURE_WHITE, 12, 24));

        // 8. Right sub-dial Steps digits (0-9) in dusty rose
        Font stepFont = fontNumSemi.deriveFont(Font.PLAIN, 20f);
        for (int i = 0; i < 10; i++) {
            saveRes("step_" + i, renderTextSprite(String.valueOf(i), stepFont, ROSE_BRIGHT, 13, 26));
        }

        // 9. Bottom sub-dial digital time (0-9) + colon
        Font timeFont = fontNumBold.deriveFont(Font.PLAIN, 21f);
        for (int i = 0; i < 10; i++) {
            saveRes("time_" + i, renderTextSprite(String.valueOf(i), timeFont, PURE_WHITE, 13, 28));
        }
        String timeColon = saveRes("time_colon", renderTextSprite(":", timeFont, PURE_WHITE, 8, 28));

        // 10. Bottom-left Battery digits (0-9) + %
        Font batFont = fontNumSemi.deriveFont(Font.PLAIN, 27f);
        for (int i = 0; i < 10; i++) {
            saveRes("bat_" + i, renderTextSprite(String.valueOf(i), batFont, PURE_WHITE, 17, 32));
        }
        String batPct = saveRes("bat_pct", renderTextSprite("%", batFont, PURE_WHITE, 23, 32));

        // 11. Bottom-right Calories digits (0-9) (千卡 + flame rendered inside opt8_cal sprite)
        Font calFont = fontNumSemi.deriveFont(Font.PLAIN, 20f);
        for (int i = 0; i < 10; i++) {
            saveRes("cal_" + i, renderTextSprite(String.valueOf(i), calFont, PURE_WHITE, 12, 26));
        }

        // 12. Symmetric analog hands (pivot EXACTLY at canvas center (w/2, h/2) -> watch (205, 251))
        BufferedImage hourHand = renderSymmetricSolidHand(28, 236, 16, 13.0f, 94f, 4.2f);
        String hourName = saveRes("hand_hour", hourHand);
        BufferedImage minHand = renderSymmetricSolidHand(26, 340, 14, 12.0f, 146f, 4.2f);
        String minName = saveRes("hand_min", minHand);
        BufferedImage secHand = renderSymmetricSecondHand(20, 368, 12, 216);
        String secName = saveRes("hand_sec", secHand);

        // 12b. Fully-transparent ARGB hitbox for fixed clickable WIDGET containers (Weather & Alarm)
        String hitSq = saveRes("hit_sq", blank(88, 88, true));

        // 12c. Native watch-side customizable option sprites (3 slots, 13 options) + highlight borders
        String opt0Hr = saveRes("opt0_hr", renderOpt0Hr());
        String opt1Stress = saveRes("opt1_stress", renderOpt1Stress());
        String opt2Stand = saveRes("opt2_stand", renderOpt2Stand());
        String opt3Workout = saveRes("opt3_workout", renderOpt3Workout());
        String opt4Steps = saveRes("opt4_steps", renderOpt4Steps());
        String opt5Cal = saveRes("opt5_cal", renderOpt5Cal());
        String opt6Sleep = saveRes("opt6_sleep", renderOpt6Sleep());
        String opt7Spo2 = saveRes("opt7_spo2", renderOpt7Spo2());
        String opt8Cal = saveRes("opt8_cal", renderOpt8Cal());
        String opt9Alipay = saveRes("opt9_alipay", renderOpt9Alipay());
        String opt10Msg0 = saveRes("opt10_msg0", renderOpt10Msg(false));
        String opt10Msg1 = saveRes("opt10_msg1", renderOpt10Msg(true));
        String opt11Music = saveRes("opt11_music", renderOpt11Music());
        String opt12Stopwatch = saveRes("opt12_stopwatch", renderOpt12Stopwatch());
        String borderSub = saveRes("border_sub", renderBorderSub());
        String borderBr = saveRes("border_br", renderBorderBr());

        // 13. Preview images (exact exportRio.xml specs)
        BufferedImage prevFull = renderPreview(bg, botTickMask, hourHand, minHand, secHand);
        savePngScaled(prevFull, 226, 276, new File(previewDir, "res.png"));
        saveJpeg(prevFull, 820, 1004, new File(previewDir, "cover.jpg"), 0.88f);
        saveJpeg(prevFull, 328, 402, new File(previewDir, "icon.jpg"), 0.88f);
        if (verifyPreviewOut != null) {
            verifyPreviewOut.getParentFile().mkdirs();
            ImageIO.write(prevFull, "PNG", verifyPreviewOut);
        }

        // 14. description.xml
        String descXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Infograph Rose</title>\n" +
            "  <title-cn>图文暗红</title-cn>\n" +
            "  <author>Meraki</author>\n" +
            "  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <version>2.6.0</version>\n" +
            "  <briefInfo>专为荣耀手表 Fit 6 打造的暗红玫瑰图文表盘。</briefInfo>\n" +
            "  <font>Default</font>\n" +
            "  <font-cn>默认</font-cn>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "description.xml"), descXml);

        // 15. watchface/watch_face_info.xml (title MUST be first child)
        String infoXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Infograph Rose</title>\n" +
            "  <title-cn>图文暗红</title-cn>\n" +
            "  <version>2.6.0</version>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"图文暗红\"},\"en\":{\"title\":\"Infograph Rose\"}}</extra>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "watchface/watch_face_info.xml"), infoXml);

        // 16. watchface/watch_face_config.xml
        // IMPORTANT Watch Fit 6 (RioV2) engine rules verified from live device + TemplateWatch.exe:
        // - NO <element label="WIDGET"> (skipped by watch). Put all complications inside DATE (index 1).
        // - Omit res_decimal_point entirely on integer COMBINED_RES (even "" turns on 2 decimal places!).
        // - Omit empty res_sign / res_default attributes so unused tags stay clean.
        // - HAND_RES uses res_active_left + res_name, and symmetric canvas centered at (205, 251).
        String cfgXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<watchface>\n" +
            "  <element label=\"BACKGROUND\" index=\"0\">\n" +
            "    <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + bgName + "\" res_name=\"" + bgName + "\" ambient_mode=\"0\" res_position=\"0,0\" res_position_relative=\"0,0\" />\n" +
            "  </element>\n" +
            "  <element label=\"DATE\" index=\"1\">\n" +
            // Top-left line 1: Date (17) RIGHT-aligned at x=74 + Weekday (52) at x=80
            "    <layer index=\"0\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("date_", 10) + "\" res_name=\"" + resList("date_", 10) + "\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"74,38\" res_position_relative=\"74,38\" value_type=\"17\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    <layer index=\"1\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("week_", 7) + "\" res_name=\"" + resList("week_", 7) + "\" ambient_mode=\"0\" res_position=\"80,38\" res_position_relative=\"80,38\" value_type=\"52\" unused_data_type=\"0\" />\n" +
            // Top-left line 2: Month (51) + Date (17) + 日 (pulled clear of 11 o'clock tick)
            "    <layer index=\"2\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("month_", 12) + "\" res_name=\"" + resList("month_", 12) + "\" ambient_mode=\"0\" res_position=\"40,66\" res_position_relative=\"40,66\" value_type=\"51\" unused_data_type=\"0\" />\n" +
            "    <layer index=\"3\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("sdate_", 10) + "\" res_name=\"" + resList("sdate_", 10) + "\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"82,66\" res_position_relative=\"82,66\" value_type=\"17\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    <layer index=\"4\" draw_type=\"SINGLE_RES\" res_active=\"" + dayChar + "\" res_name=\"" + dayChar + "\" ambient_mode=\"0\" res_position=\"104,66\" res_position_relative=\"104,66\" />\n" +
            // Top-right Temperature (4) RIGHT-aligned at x=354 + ° at x=356 + Min (21) + Max (20)
            "    <layer index=\"5\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("temp_", 10) + "\" res_name=\"" + resList("temp_", 10) + "\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"354,39\" res_position_relative=\"354,39\" value_type=\"4\" unused_data_type=\"0\" res_sign=\"" + tempMinus + "\" res_default=\"" + tempDef + "\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    <layer index=\"6\" draw_type=\"SINGLE_RES\" res_active=\"" + tempDeg + "\" res_name=\"" + tempDeg + "\" ambient_mode=\"0\" res_position=\"356,39\" res_position_relative=\"356,39\" />\n" +
            "    <layer index=\"7\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("tsm_", 10) + "\" res_name=\"" + resList("tsm_", 10) + "\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"256,50\" res_position_relative=\"256,50\" value_type=\"21\" unused_data_type=\"0\" res_sign=\"" + tsmMinus + "\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    <layer index=\"8\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("tsm_", 10) + "\" res_name=\"" + resList("tsm_", 10) + "\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"367,144\" res_position_relative=\"367,144\" value_type=\"20\" unused_data_type=\"0\" res_sign=\"" + tsmMinus + "\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            // Bottom sub-dial dynamic 48-tick Standup Ratio ring (159) + stencil mask
            "    <layer index=\"9\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"155,296,100,100\" rect_relative=\"155,296,100,100\" center_point=\"50,50\" center_point_relative=\"50,50\" radius=\"41\" line_width=\"9\" start_angle=\"0\" end_angle=\"360\" value_type=\"159\" unused_data_type=\"0\" arc_color=\"#FFC47670\" />\n" +
            "    <layer index=\"10\" draw_type=\"SINGLE_RES\" res_active=\"" + botTickMaskName + "\" res_name=\"" + botTickMaskName + "\" ambient_mode=\"0\" res_position=\"155,296\" res_position_relative=\"155,296\" />\n" +
            // Bottom sub-dial Digital Time (DATA_HOUR_HIGH=59, DATA_HOUR_LOW=60, :, DATA_MINITE_HIGH=61, DATA_MINITE_LOW=62)
            "    <layer index=\"11\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("time_", 10) + "\" res_name=\"" + resList("time_", 10) + "\" ambient_mode=\"0\" res_position=\"172,332\" res_position_relative=\"172,332\" value_type=\"59\" unused_data_type=\"0\" />\n" +
            "    <layer index=\"12\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("time_", 10) + "\" res_name=\"" + resList("time_", 10) + "\" ambient_mode=\"0\" res_position=\"186,332\" res_position_relative=\"186,332\" value_type=\"60\" unused_data_type=\"0\" />\n" +
            "    <layer index=\"13\" draw_type=\"SINGLE_RES\" res_active=\"" + timeColon + "\" res_name=\"" + timeColon + "\" ambient_mode=\"0\" res_position=\"201,332\" res_position_relative=\"201,332\" />\n" +
            "    <layer index=\"14\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("time_", 10) + "\" res_name=\"" + resList("time_", 10) + "\" ambient_mode=\"0\" res_position=\"211,332\" res_position_relative=\"211,332\" value_type=\"61\" unused_data_type=\"0\" />\n" +
            "    <layer index=\"15\" draw_type=\"SELECTED_RES\" res_active=\"" + resList("time_", 10) + "\" res_name=\"" + resList("time_", 10) + "\" ambient_mode=\"0\" res_position=\"225,332\" res_position_relative=\"225,332\" value_type=\"62\" unused_data_type=\"0\" />\n" +
            // Bottom-left Battery arc (163): full-screen rect so local center_point (205,251) == global (205,251)
            "    <layer index=\"16\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"0,0,410,502\" rect_relative=\"0,0,410,502\" center_point=\"205,251\" center_point_relative=\"205,251\" radius=\"198\" line_width=\"11\" start_angle=\"192\" end_angle=\"232\" value_type=\"163\" unused_data_type=\"0\" arc_color=\"#FFFFFFFF\" />\n" +
            "    <layer index=\"17\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("bat_", 10) + "\" res_name=\"" + resList("bat_", 10) + "\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"86,442\" res_position_relative=\"86,442\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    <layer index=\"18\" draw_type=\"SINGLE_RES\" res_active=\"" + batPct + "\" res_name=\"" + batPct + "\" ambient_mode=\"0\" res_position=\"88,442\" res_position_relative=\"88,442\" />\n" +
            "  </element>\n" +
            // Analog hands in TIME (drawn on top, symmetric canvas centered at exact (205, 251))
            "  <element label=\"TIME\" index=\"2\">\n" +
            "    <layer index=\"0\" draw_type=\"HAND_RES\" ambient_mode=\"0\" res_active_left=\"" + hourName + "\" res_name=\"" + hourName + "\" rotate_start_angel=\"0\" rotate_end_angel=\"360\" rotate_point_hand=\"14,118\" rotate_point_angel=\"205,251\" rotate_rect=\"191,133,28,236\" rotate_rect_relative=\"191,133,28,236\" is_rotate_type=\"0\" value_type=\"150\" rotation_center_x=\"205\" rotation_center_y=\"251\" center_x=\"14\" center_y=\"118\" />\n" +
            "    <layer index=\"1\" draw_type=\"HAND_RES\" ambient_mode=\"0\" res_active_left=\"" + minName + "\" res_name=\"" + minName + "\" rotate_start_angel=\"0\" rotate_end_angel=\"360\" rotate_point_hand=\"13,170\" rotate_point_angel=\"205,251\" rotate_rect=\"192,81,26,340\" rotate_rect_relative=\"192,81,26,340\" is_rotate_type=\"0\" value_type=\"153\" rotation_center_x=\"205\" rotation_center_y=\"251\" center_x=\"13\" center_y=\"170\" />\n" +
            "    <layer index=\"2\" draw_type=\"HAND_RES\" ambient_mode=\"0\" res_active_left=\"" + secName + "\" res_name=\"" + secName + "\" rotate_start_angel=\"0\" rotate_end_angel=\"360\" rotate_point_hand=\"10,184\" rotate_point_angel=\"205,251\" rotate_rect=\"195,67,20,368\" rotate_rect_relative=\"195,67,20,368\" is_rotate_type=\"0\" value_type=\"154\" rotation_center_x=\"205\" rotation_center_y=\"251\" center_x=\"10\" center_y=\"184\" />\n" +
            "  </element>\n" +
            // Native watch-side customizable slots + fixed Weather/Alarm jump containers in WIDGET
            "  <element label=\"WIDGET\" index=\"3\" is_support_option=\"true\">\n" +
            "    <container index=\"0\" ambient_mode=\"0\" is_support_option=\"true\" is_move_layer=\"true\" available_option=\"0,1,2,3\" selected_option=\"0\" rect=\"56,199,104,104\" res_preview_border=\"" + borderSub + "\" />\n" +
            "    <container index=\"1\" ambient_mode=\"0\" is_support_option=\"true\" is_move_layer=\"true\" available_option=\"4,5,6,7\" selected_option=\"4\" rect=\"250,199,104,104\" res_preview_border=\"" + borderSub + "\" />\n" +
            "    <container index=\"2\" ambient_mode=\"0\" is_support_option=\"true\" is_move_layer=\"true\" available_option=\"8,9,10,11,12\" selected_option=\"8\" rect=\"250,420,130,62\" res_preview_border=\"" + borderBr + "\" />\n" +
            "    <container index=\"3\" ambient_mode=\"0\" is_support_option=\"false\" rect=\"240,16,160,175\" data_type=\"21\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + hitSq + "\" res_name=\"" + hitSq + "\" ambient_mode=\"0\" res_position=\"276,59\" res_position_relative=\"36,43\" />\n" +
            "    </container>\n" +
            "    <container index=\"4\" ambient_mode=\"0\" is_support_option=\"false\" rect=\"161,304,88,88\" data_type=\"28\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + hitSq + "\" res_name=\"" + hitSq + "\" ambient_mode=\"0\" res_position=\"161,304\" res_position_relative=\"0,0\" />\n" +
            "    </container>\n" +
            // Slot 0 options (Left sub-dial: 56,199,104,104)
            "    <option index=\"0\" data_type=\"11\" res_preview=\"" + opt0Hr + "\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + opt0Hr + "\" res_name=\"" + opt0Hr + "\" ambient_mode=\"0\" res_position=\"56,199\" res_position_relative=\"0,0\" />\n" +
            "      <layer index=\"1\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("hr_", 10) + "\" res_name=\"" + resList("hr_", 10) + "\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"108,247\" res_position_relative=\"52,48\" value_type=\"2\" unused_data_type=\"0\" res_default=\"" + hrDef + "\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    </option>\n" +
            "    <option index=\"1\" data_type=\"16\" res_preview=\"" + opt1Stress + "\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + opt1Stress + "\" res_name=\"" + opt1Stress + "\" ambient_mode=\"0\" res_position=\"56,199\" res_position_relative=\"0,0\" />\n" +
            "      <layer index=\"1\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("step_", 10) + "\" res_name=\"" + resList("step_", 10) + "\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"108,236\" res_position_relative=\"52,37\" value_type=\"26\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    </option>\n" +
            "    <option index=\"2\" data_type=\"15\" res_preview=\"" + opt2Stand + "\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + opt2Stand + "\" res_name=\"" + opt2Stand + "\" ambient_mode=\"0\" res_position=\"56,199\" res_position_relative=\"0,0\" />\n" +
            "      <layer index=\"1\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"58,201,100,100\" rect_relative=\"2,2,100,100\" center_point=\"50,50\" center_point_relative=\"50,50\" radius=\"42\" line_width=\"8\" start_angle=\"0\" end_angle=\"360\" value_type=\"159\" unused_data_type=\"0\" arc_color=\"#FFB86862\" />\n" +
            "      <layer index=\"2\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("step_", 10) + "\" res_name=\"" + resList("step_", 10) + "\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"108,232\" res_position_relative=\"52,33\" value_type=\"15\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    </option>\n" +
            "    <option index=\"3\" data_type=\"26\" res_preview=\"" + opt3Workout + "\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + opt3Workout + "\" res_name=\"" + opt3Workout + "\" ambient_mode=\"0\" res_position=\"56,199\" res_position_relative=\"0,0\" />\n" +
            "    </option>\n" +
            // Slot 1 options (Right sub-dial: 250,199,104,104)
            "    <option index=\"4\" data_type=\"10\" res_preview=\"" + opt4Steps + "\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + opt4Steps + "\" res_name=\"" + opt4Steps + "\" ambient_mode=\"0\" res_position=\"250,199\" res_position_relative=\"0,0\" />\n" +
            "      <layer index=\"1\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"252,201,100,100\" rect_relative=\"2,2,100,100\" center_point=\"50,50\" center_point_relative=\"50,50\" radius=\"42\" line_width=\"8\" start_angle=\"0\" end_angle=\"360\" value_type=\"161\" unused_data_type=\"0\" arc_color=\"#FFB86862\" />\n" +
            "      <layer index=\"2\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("step_", 10) + "\" res_name=\"" + resList("step_", 10) + "\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"302,232\" res_position_relative=\"52,33\" value_type=\"0\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    </option>\n" +
            "    <option index=\"5\" data_type=\"12\" res_preview=\"" + opt5Cal + "\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + opt5Cal + "\" res_name=\"" + opt5Cal + "\" ambient_mode=\"0\" res_position=\"250,199\" res_position_relative=\"0,0\" />\n" +
            "      <layer index=\"1\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"252,201,100,100\" rect_relative=\"2,2,100,100\" center_point=\"50,50\" center_point_relative=\"50,50\" radius=\"42\" line_width=\"8\" start_angle=\"0\" end_angle=\"360\" value_type=\"158\" unused_data_type=\"0\" arc_color=\"#FFB86862\" />\n" +
            "      <layer index=\"2\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("step_", 10) + "\" res_name=\"" + resList("step_", 10) + "\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"302,232\" res_position_relative=\"52,33\" value_type=\"1\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    </option>\n" +
            "    <option index=\"6\" data_type=\"25\" res_preview=\"" + opt6Sleep + "\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + opt6Sleep + "\" res_name=\"" + opt6Sleep + "\" ambient_mode=\"0\" res_position=\"250,199\" res_position_relative=\"0,0\" />\n" +
            "    </option>\n" +
            "    <option index=\"7\" data_type=\"40\" res_preview=\"" + opt7Spo2 + "\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + opt7Spo2 + "\" res_name=\"" + opt7Spo2 + "\" ambient_mode=\"0\" res_position=\"250,199\" res_position_relative=\"0,0\" />\n" +
            "    </option>\n" +
            // Slot 2 options (Bottom-right: 250,420,130,62)
            "    <option index=\"8\" data_type=\"12\" res_preview=\"" + opt8Cal + "\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + opt8Cal + "\" res_name=\"" + opt8Cal + "\" ambient_mode=\"0\" res_position=\"250,420\" res_position_relative=\"0,0\" />\n" +
            "      <layer index=\"1\" draw_type=\"COMBINED_RES\" res_active=\"" + resList("cal_", 10) + "\" res_name=\"" + resList("cal_", 10) + "\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"304,435\" res_position_relative=\"54,15\" value_type=\"1\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n" +
            "    </option>\n" +
            "    <option index=\"9\" data_type=\"27\" res_preview=\"" + opt9Alipay + "\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + opt9Alipay + "\" res_name=\"" + opt9Alipay + "\" ambient_mode=\"0\" res_position=\"250,420\" res_position_relative=\"0,0\" />\n" +
            "    </option>\n" +
            "    <option index=\"10\" data_type=\"18\" res_preview=\"" + opt10Msg0 + "\">\n" +
            "      <layer index=\"0\" draw_type=\"SELECTED_RES\" res_active=\"" + opt10Msg0 + "," + opt10Msg1 + "\" res_name=\"" + opt10Msg0 + "," + opt10Msg1 + "\" ambient_mode=\"0\" res_position=\"250,420\" res_position_relative=\"0,0\" value_type=\"72\" unused_data_type=\"0\" />\n" +
            "    </option>\n" +
            "    <option index=\"11\" data_type=\"36\" res_preview=\"" + opt11Music + "\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + opt11Music + "\" res_name=\"" + opt11Music + "\" ambient_mode=\"0\" res_position=\"250,420\" res_position_relative=\"0,0\" />\n" +
            "    </option>\n" +
            "    <option index=\"12\" data_type=\"29\" res_preview=\"" + opt12Stopwatch + "\">\n" +
            "      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"" + opt12Stopwatch + "\" res_name=\"" + opt12Stopwatch + "\" ambient_mode=\"0\" res_position=\"250,420\" res_position_relative=\"0,0\" />\n" +
            "    </option>\n" +
            "  </element>\n" +
            "</watchface>\n";
        writeText(new File(projDir, "watchface/watch_face_config.xml"), cfgXml);

        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
