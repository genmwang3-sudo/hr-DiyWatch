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

public class MoodWellnessGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2;

    // Gentle healing twilight palette matching reference "情绪养生"
    static final Color PURE_BLACK = Color.BLACK;
    static final Color PURE_WHITE = new Color(0xFF, 0xFF, 0xFF);
    static final Color LAVENDER = new Color(0xB4, 0xBD, 0xF0);
    static final Color LAVENDER_DIM = new Color(0x7D, 0x86, 0xB8);
    static final Color SOFT_GRAY = new Color(0xAA, 0xB0, 0xC2);
    static final Color SEC_BLUE = new Color(0xA8, 0xB8, 0xDE);
    static final Color CARD_BG = new Color(0x16, 0x19, 0x26);
    static final Color CARD_BORDER = new Color(0x2D, 0x33, 0x4A);
    static final Color YI_BG = new Color(0x27, 0x34, 0x56);
    static final Color YI_DOT = new Color(0x6D, 0xB4, 0xFF);
    static final Color JI_BG = new Color(0x45, 0x24, 0x36);
    static final Color JI_DOT = new Color(0xFF, 0x86, 0x6E);
    static final Color HR_PINK = new Color(0xFF, 0x6E, 0x8A);
    static final Color CAL_ORANGE = new Color(0xFF, 0x9B, 0x54);
    static final Color STEP_CYAN = new Color(0x6E, 0xDC, 0xFF);
    static final Color STAND_GOLD = new Color(0xFF, 0xD2, 0x70);

    // Character eye centers in screen coords (strictly fixed across all 5 mood frames)
    // Character sprite: 116x116 placed at (42, 184) -> face center (100, 242)
    static final int CHAR_X = 42, CHAR_Y = 184, CHAR_SZ = 116;
    static final int LEFT_EYE_SCREEN_X = 85, LEFT_EYE_SCREEN_Y = 228;
    static final int RIGHT_EYE_SCREEN_X = 115, RIGHT_EYE_SCREEN_Y = 228;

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

    static BufferedImage renderPillText(String text, Font font, Color bg, Color fg, int w, int h) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        g.setColor(bg);
        g.fill(new RoundRectangle2D.Float(1, 1, w - 2, h - 2, h - 2, h - 2));
        drawCenteredText(g, text, font, fg, w / 2f, h / 2f);
        g.dispose();
        return img;
    }

    // Soft rounded clock digits using Calibri Bold GlyphVector outlines
    static BufferedImage renderRoundedDigit(int d, int w, int h, float aspectX, float roundStroke, Color color) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        Font base = fontDisplayRound.deriveFont(Font.BOLD, 110f);
        java.awt.font.FontRenderContext frc = g.getFontRenderContext();
        Rectangle2D refB = base.createGlyphVector(frc, "0").getOutline().getBounds2D();

        float pad = roundStroke * 0.65f + 2.0f;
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
        g.fill(s);
        if (roundStroke > 0.2f) {
            g.setStroke(new BasicStroke(roundStroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(s);
        }
        g.dispose();
        return img;
    }

    static BufferedImage renderColon(int w, int h, float dotD, Color color) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        g.setColor(color);
        g.fill(new Ellipse2D.Double((w - dotD) / 2.0, h * 0.31 - dotD / 2.0, dotD, dotD));
        g.fill(new Ellipse2D.Double((w - dotD) / 2.0, h * 0.69 - dotD / 2.0, dotD, dotD));
        g.dispose();
        return img;
    }

    // Rotating pupil hand (strictly symmetric 26x26 canvas, pivot (13,13), pupil sits at top offset r=5.6)
    static BufferedImage renderPupilHand() {
        BufferedImage img = blank(26, 26, true);
        Graphics2D g = g2(img);
        float px = 13.0f, py = 7.4f;
        g.setColor(new Color(0x16, 0x1A, 0x28));
        g.fill(new Ellipse2D.Double(px - 6.0, py - 6.0, 12.0, 12.0));
        // Glossy specular eye catchlight
        g.setColor(PURE_WHITE);
        g.fill(new Ellipse2D.Double(px - 3.2, py - 3.4, 3.2, 3.2));
        g.setColor(new Color(255, 255, 255, 160));
        g.fill(new Ellipse2D.Double(px + 1.2, py + 1.5, 1.6, 1.6));
        g.dispose();
        return img;
    }

    // Cute circular mood character (116x116). Eye sockets are ALWAYS centered at local (43,44) & (73,44) -> screen (85,228) & (115,228)
    static BufferedImage renderMoodCharacter(int level) {
        BufferedImage img = blank(CHAR_SZ, CHAR_SZ, true);
        Graphics2D g = g2(img);
        Color faceTop, faceBot, cheek, outline;
        switch (level) {
            case 0: // 平静 / 无效
            case 1: // 放松 (mint-sky healing)
                faceTop = new Color(0xA6, 0xE8, 0xD2);
                faceBot = new Color(0x76, 0xC8, 0xB4);
                cheek = new Color(0xFF, 0xA8, 0xB8, 130);
                outline = new Color(0x52, 0x99, 0x89);
                break;
            case 2: // 正常 (soft sky blue)
                faceTop = new Color(0x9E, 0xCE, 0xFF);
                faceBot = new Color(0x75, 0xA8, 0xE8);
                cheek = new Color(0xFF, 0xA5, 0xC0, 125);
                outline = new Color(0x55, 0x7E, 0xB8);
                break;
            case 3: // 中等 (matching reference lavender-blue thinking face!)
                faceTop = new Color(0xB8, 0xC0, 0xF5);
                faceBot = new Color(0x92, 0x9C, 0xDF);
                cheek = new Color(0xFF, 0xA2, 0xC8, 125);
                outline = new Color(0x6D, 0x76, 0xB4);
                break;
            default: // 偏高 (warm peach take-a-breath)
                faceTop = new Color(0xFF, 0xBD, 0xA3);
                faceBot = new Color(0xF2, 0x90, 0x76);
                cheek = new Color(0xFF, 0x6E, 0x78, 120);
                outline = new Color(0xC2, 0x68, 0x52);
                break;
        }

        // Soft ambient glow behind head
        g.setPaint(new RadialGradientPaint(
            new Point2D.Float(58, 58), 58f,
            new float[]{0.6f, 1f},
            new Color[]{new Color(faceTop.getRed(), faceTop.getGreen(), faceTop.getBlue(), 45), new Color(0, 0, 0, 0)}
        ));
        g.fill(new Ellipse2D.Double(0, 0, 116, 116));

        // Round body head
        g.setPaint(new GradientPaint(58, 8, faceTop, 58, 108, faceBot));
        g.fill(new Ellipse2D.Double(9, 10, 98, 96));
        g.setColor(outline);
        g.setStroke(new BasicStroke(2.0f));
        g.draw(new Ellipse2D.Double(9, 10, 98, 96));

        // Cute soft blush cheeks
        g.setColor(cheek);
        g.fill(new Ellipse2D.Double(22, 57, 17, 10));
        g.fill(new Ellipse2D.Double(77, 57, 17, 10));

        // Exact fixed white eye sockets: left (43,44), right (73,44), radius=14
        g.setColor(PURE_WHITE);
        g.fill(new Ellipse2D.Double(29, 30, 28, 28));
        g.fill(new Ellipse2D.Double(59, 30, 28, 28));
        g.setColor(new Color(0x28, 0x30, 0x48, 120));
        g.setStroke(new BasicStroke(1.6f));
        g.draw(new Ellipse2D.Double(29, 30, 28, 28));
        g.draw(new Ellipse2D.Double(59, 30, 28, 28));

        // Mood mouth & cute hand gesture
        g.setColor(new Color(0x28, 0x2F, 0x47));
        g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        if (level <= 1) {
            // Happy gentle smile
            g.draw(new Arc2D.Double(46, 62, 24, 16, 200, 140, Arc2D.OPEN));
        } else if (level == 2) {
            // Calm subtle grin
            g.draw(new Arc2D.Double(48, 66, 20, 10, 205, 130, Arc2D.OPEN));
        } else if (level == 3) {
            // Soft thinking hand gently resting under chin (3 subtle rounded fingers + cuff curve)
            g.draw(new Arc2D.Double(49, 66, 18, 9, 12, 150, Arc2D.OPEN));
            g.setColor(PURE_WHITE);
            g.fill(new RoundRectangle2D.Float(36, 77, 29, 16, 12, 12));
            g.fill(new RoundRectangle2D.Float(54, 71, 13, 18, 10, 10));
            g.setColor(new Color(0x3A, 0x42, 0x62));
            g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new RoundRectangle2D.Float(36, 77, 29, 16, 12, 12));
            g.draw(new RoundRectangle2D.Float(54, 71, 13, 18, 10, 10));
            // Gentle finger fold lines
            g.draw(new Line2D.Double(44, 81, 53, 81));
            g.draw(new Line2D.Double(44, 86, 53, 86));
        } else {
            // Puff / deep-breath "o" mouth + little sweat drop
            g.fill(new Ellipse2D.Double(53, 70, 10, 9));
            g.setColor(new Color(0x7A, 0xD2, 0xFF));
            GeneralPath drop = new GeneralPath();
            drop.moveTo(92, 20);
            drop.curveTo(97, 29, 98, 35, 92, 36);
            drop.curveTo(86, 35, 87, 29, 92, 20);
            g.fill(drop);
        }
        g.dispose();
        return img;
    }

    static BufferedImage renderMoodPhrase(int level) {
        String[] phrases = {
            "轻松自在，状态不错",
            "状态超棒，轻松惬意",
            "节奏刚好，稳步前行",
            "没事，放轻松",
            "深呼吸，先歇一会"
        };
        BufferedImage img = blank(190, 32, true);
        Graphics2D g = g2(img);
        Font f = fontCnBold.deriveFont(Font.BOLD, 19.5f);
        g.setFont(f);
        g.setColor(PURE_WHITE);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(phrases[Math.min(level, 4)], 0, 16 + (fm.getAscent() - fm.getDescent()) / 2f);
        g.dispose();
        return img;
    }

    // 12 Shichen exclusive wellness reminder card (194x80)
    static BufferedImage renderShichenCard(String name, String yi, String ji) {
        BufferedImage img = blank(194, 80, true);
        Graphics2D g = g2(img);
        g.setColor(CARD_BG);
        g.fill(new RoundRectangle2D.Float(1, 1, 192, 78, 16, 16));
        g.setColor(CARD_BORDER);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new RoundRectangle2D.Float(1, 1, 192, 78, 16, 16));

        // Left vertical shichen column (e.g., 申 / 时)
        drawCenteredText(g, name.substring(0, 1), fontCnBold.deriveFont(Font.BOLD, 19f), LAVENDER, 24, 26);
        drawCenteredText(g, "时", fontCnReg.deriveFont(Font.PLAIN, 17f), LAVENDER_DIM, 24, 54);
        g.setColor(new Color(0x2B, 0x31, 0x48));
        g.draw(new Line2D.Double(46, 14, 46, 66));

        // Row 1: 宜 pill
        g.setColor(YI_BG);
        g.fill(new RoundRectangle2D.Float(56, 12, 126, 24, 12, 12));
        g.setColor(YI_DOT);
        g.fill(new Ellipse2D.Double(58, 14, 20, 20));
        drawCenteredText(g, "宜", fontCnBold.deriveFont(Font.BOLD, 12f), new Color(0x0B, 0x16, 0x26), 68, 24);
        g.setFont(fontCnReg.deriveFont(Font.PLAIN, 13.5f));
        g.setColor(new Color(0xE8, 0xEE, 0xFF));
        FontMetrics fm = g.getFontMetrics();
        g.drawString(yi, 84, 24 + (fm.getAscent() - fm.getDescent()) / 2f);

        // Row 2: 忌 pill
        g.setColor(JI_BG);
        g.fill(new RoundRectangle2D.Float(56, 44, 126, 24, 12, 12));
        g.setColor(JI_DOT);
        g.fill(new Ellipse2D.Double(58, 46, 20, 20));
        drawCenteredText(g, "忌", fontCnBold.deriveFont(Font.BOLD, 12f), new Color(0x26, 0x0C, 0x12), 68, 56);
        g.setFont(fontCnReg.deriveFont(Font.PLAIN, 13.5f));
        g.setColor(new Color(0xFF, 0xE8, 0xEC));
        fm = g.getFontMetrics();
        g.drawString(ji, 84, 56 + (fm.getAscent() - fm.getDescent()) / 2f);

        g.dispose();
        return img;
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

    static void drawStandIcon(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx - 3.0, cy - 8.5, 6.0, 6.0));
        g.fill(new RoundRectangle2D.Float(cx - 4.2f, cy - 1.2f, 8.4f, 9.5f, 4.0f, 4.0f));
    }

    static BufferedImage renderActiveBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // Soft twilight indigo top ambient glow fading cleanly to pure OLED black
        g.setPaint(new GradientPaint(0, 0, new Color(0x28, 0x30, 0x4A), 0, 178, PURE_BLACK));
        g.fillRect(0, 0, W, 178);

        // Subtle glowing stars in the top sky
        int[][] stars = {{62, 42, 2}, {118, 28, 1}, {296, 34, 2}, {348, 52, 2}, {322, 74, 1}, {78, 86, 1}};
        for (int[] st : stars) {
            g.setColor(new Color(0xC8, 0xD4, 0xFF, st[2] == 2 ? 120 : 75));
            g.fill(new Ellipse2D.Double(st[0], st[1], st[2] * 1.4, st[2] * 1.4));
        }

        // Top mini battery outline (154, 28, 38x16)
        g.setColor(new Color(0x88, 0x92, 0xB8));
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new RoundRectangle2D.Float(154, 28, 37, 16, 5, 5));
        g.fill(new RoundRectangle2D.Float(192, 33, 2.5f, 6f, 1.5f, 1.5f));

        // 4-segment stress label + dimmed color bar base (184, 268, 182x10)
        g.setFont(fontCnReg.deriveFont(Font.PLAIN, 13.5f));
        g.setColor(SOFT_GRAY);
        FontMetrics fm = g.getFontMetrics();
        g.drawString("压力：", 184, 244 + (fm.getAscent() - fm.getDescent()) / 2f);

        Color[] segs = {
            new Color(0x5B, 0x49, 0x22),
            new Color(0x1E, 0x52, 0x36),
            new Color(0x22, 0x42, 0x6E),
            new Color(0x3F, 0x2D, 0x6B)
        };
        int sx = 184;
        for (int i = 0; i < 4; i++) {
            g.setColor(segs[i]);
            g.fill(new RoundRectangle2D.Float(sx, 268, 43, 10, 8, 8));
            sx += 46;
        }

        // Left-lower calorie & heart rate icons
        g.setColor(new Color(0x24, 0x1A, 0x16));
        g.fill(new Ellipse2D.Double(46, 321, 28, 28));
        drawFlame(g, 60, 335, 0.85f, CAL_ORANGE);

        g.setColor(new Color(0x28, 0x18, 0x22));
        g.fill(new Ellipse2D.Double(46, 359, 28, 28));
        drawHeart(g, 60, 373, 6.8f, HR_PINK);

        // Bottom metrics icons (Steps & Stand)
        g.setColor(new Color(0x16, 0x23, 0x2C));
        g.fill(new Ellipse2D.Double(86, 424, 28, 28));
        drawFootprint(g, 100, 438, STEP_CYAN);

        g.setColor(new Color(0x26, 0x22, 0x16));
        g.fill(new Ellipse2D.Double(240, 424, 28, 28));
        drawStandIcon(g, 254, 438, STAND_GOLD);

        g.dispose();
        return img;
    }

    // Translucent 4-color tint mask + clipped inner dividers so the live LINE_RES(172) visibly glows in 4 colors!
    static BufferedImage renderStressBarOverlay() {
        BufferedImage img = blank(186, 14, true);
        Graphics2D g = g2(img);
        Shape capsule = new RoundRectangle2D.Float(1, 2, 182, 10, 8, 8);
        g.setClip(capsule);
        // Semi-transparent 4-zone color glaze over the bright dynamic fill
        Color[] tints = {
            new Color(0xF2, 0xC4, 0x5A, 155), // 黄: 放松
            new Color(0x55, 0xD6, 0x8A, 155), // 绿: 正常
            new Color(0x5D, 0xA9, 0xFF, 155), // 蓝: 中等
            new Color(0xA6, 0x7B, 0xFF, 155)  // 紫: 偏高
        };
        int x = 1;
        for (int i = 0; i < 4; i++) {
            g.setColor(tints[i]);
            g.fillRect(x, 2, 44, 10);
            if (i < 3) {
                g.setColor(new Color(0x0E, 0x10, 0x18));
                g.fillRect(x + 43, 2, 3, 10);
            }
            x += 46;
        }
        g.setClip(null);
        g.setColor(new Color(255, 255, 255, 65));
        g.setStroke(new BasicStroke(1.0f));
        g.draw(capsule);
        g.dispose();
        return img;
    }

    static BufferedImage renderAodBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);
        // Cute minimal closed-eye sleeping face outline
        g.setColor(LAVENDER_DIM);
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(CX - 28, 274, 56, 56));
        g.draw(new Arc2D.Double(CX - 16, 290, 12, 9, 200, 140, Arc2D.OPEN));
        g.draw(new Arc2D.Double(CX + 4, 290, 12, 9, 200, 140, Arc2D.OPEN));
        g.draw(new Arc2D.Double(CX - 8, 307, 16, 9, 205, 130, Arc2D.OPEN));
        g.dispose();
        return img;
    }

    static void drawRotatedPupil(Graphics2D g, BufferedImage pupil, int cx, int cy, double clockDeg) {
        AffineTransform old = g.getTransform();
        g.translate(cx, cy);
        g.rotate(Math.toRadians(clockDeg));
        g.drawImage(pupil, -13, -13, null);
        g.setTransform(old);
    }

    static BufferedImage renderPreviewActive(BufferedImage bg, BufferedImage char3, BufferedImage phrase3, BufferedImage pupil, BufferedImage stressOverlay, BufferedImage shenCard) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Top battery fill (90%) + 90%
        g.setColor(new Color(0x79, 0xC4, 0xFF));
        g.fill(new RoundRectangle2D.Float(157, 31, 28, 10, 3, 3));
        g.setFont(fontNumSemi.deriveFont(Font.PLAIN, 15f));
        g.setColor(PURE_WHITE);
        FontMetrics fm = g.getFontMetrics();
        g.drawString("90", 232 - fm.stringWidth("90"), 25 + fm.getAscent());
        g.drawString("%", 234, 25 + fm.getAscent());

        // Date row: 11/18 周六 pill
        drawCenteredText(g, "11/18", fontNumSemi.deriveFont(Font.PLAIN, 16f), SOFT_GRAY, 178, 67);
        g.drawImage(renderPillText("周六", fontCnBold.deriveFont(Font.BOLD, 13.5f), LAVENDER, new Color(0x14, 0x18, 0x26), 46, 22), 210, 56, null);

        // Rounded hero clock 10:08:37
        g.drawImage(renderRoundedDigit(1, 44, 66, 0.90f, 3.0f, PURE_WHITE), 60, 88, null);
        g.drawImage(renderRoundedDigit(0, 44, 66, 0.90f, 3.0f, PURE_WHITE), 106, 88, null);
        g.drawImage(renderColon(14, 66, 8.0f, LAVENDER), 152, 88, null);
        g.drawImage(renderRoundedDigit(0, 44, 66, 0.90f, 3.0f, PURE_WHITE), 168, 88, null);
        g.drawImage(renderRoundedDigit(8, 44, 66, 0.90f, 3.0f, PURE_WHITE), 214, 88, null);
        g.drawImage(renderColon(12, 54, 6.2f, SEC_BLUE), 260, 99, null);
        g.drawImage(renderRoundedDigit(3, 34, 52, 0.88f, 2.0f, SEC_BLUE), 274, 101, null);
        g.drawImage(renderRoundedDigit(7, 34, 52, 0.88f, 2.0f, SEC_BLUE), 310, 101, null);

        // Character + rotating eye pupils (10:08 -> left eye ~304°, right eye ~48°)
        g.drawImage(char3, CHAR_X, CHAR_Y, null);
        drawRotatedPupil(g, pupil, LEFT_EYE_SCREEN_X, LEFT_EYE_SCREEN_Y, 304.0);
        drawRotatedPupil(g, pupil, RIGHT_EYE_SCREEN_X, RIGHT_EYE_SCREEN_Y, 48.0);

        // Mood phrase + stress 73 + dynamic progress bar fill
        g.drawImage(phrase3, 184, 198, null);
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 16f));
        g.setColor(new Color(0xC5, 0xCC, 0xFF));
        fm = g.getFontMetrics();
        g.drawString("73", 222, 234 + fm.getAscent());

        g.setColor(new Color(0xF5, 0xF8, 0xFF));
        g.fill(new RoundRectangle2D.Float(184, 268, Math.round(182 * 0.73f), 10, 8, 8));
        g.drawImage(stressOverlay, 183, 266, null);

        // Left-lower calories & HR
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 18f));
        g.setColor(PURE_WHITE);
        fm = g.getFontMetrics();
        g.drawString("417", 82, 323 + fm.getAscent());
        g.drawString("108", 82, 361 + fm.getAscent());

        // Shichen card (申时 宜轻量放空 忌精神内耗)
        g.drawImage(shenCard, 180, 312, null);

        // Bottom metrics (Steps 7829, Stand 16)
        g.drawString("7829", 122, 426 + fm.getAscent());
        g.drawString("16", 276, 426 + fm.getAscent());

        g.dispose();
        return p;
    }

    static BufferedImage renderPreviewAod(BufferedImage aodBg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(aodBg, 0, 0, null);
        drawCenteredText(g, "10:08", fontNumLight.deriveFont(Font.PLAIN, 72f), LAVENDER, CX, 206);
        drawCenteredText(g, "11/18 周六", fontCnLight.deriveFont(Font.PLAIN, 18f), LAVENDER_DIM, CX, 376);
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

        // Top battery digits (15px) + %
        Font batFont = fontNumSemi.deriveFont(Font.PLAIN, 15f);
        for (int i = 0; i < 10; i++) saveRes("bat_" + i, renderTextSprite(String.valueOf(i), batFont, PURE_WHITE, 10, 20));
        String batPct = saveRes("bat_pct", renderTextSprite("%", batFont, PURE_WHITE, 15, 20));

        // Date row: Month (51), /, Day (70, 71), Weekday pill (52)
        Font dtFont = fontNumSemi.deriveFont(Font.PLAIN, 16f);
        for (int i = 0; i < 12; i++) saveRes("mon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), dtFont, SOFT_GRAY, 22, 22));
        String dtSlash = saveRes("dt_slash", renderTextSprite("/", dtFont, SOFT_GRAY, 8, 22));
        for (int i = 0; i < 10; i++) saveRes("dd_" + i, renderTextSprite(String.valueOf(i), dtFont, SOFT_GRAY, 11, 22));
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        Font wkFont = fontCnBold.deriveFont(Font.BOLD, 13.5f);
        for (int i = 0; i < 7; i++) saveRes("wk_" + i, renderPillText(weeks[i], wkFont, LAVENDER, new Color(0x14, 0x18, 0x26), 46, 22));

        // Rounded hero clock HH:MM (44x66) + :SS (34x52)
        for (int i = 0; i < 10; i++) saveRes("hh_" + i, renderRoundedDigit(i, 44, 66, 0.90f, 3.0f, PURE_WHITE));
        String hColon = saveRes("h_colon", renderColon(14, 66, 8.0f, LAVENDER));
        for (int i = 0; i < 10; i++) saveRes("ss_" + i, renderRoundedDigit(i, 34, 52, 0.88f, 2.0f, SEC_BLUE));
        String sColon = saveRes("s_colon", renderColon(12, 54, 6.2f, SEC_BLUE));

        // AOD digits (72px Light) + date
        Font aFont = fontNumLight.deriveFont(Font.PLAIN, 72f);
        for (int i = 0; i < 10; i++) saveRes("at_" + i, renderTextSprite(String.valueOf(i), aFont, LAVENDER, 42, 76));
        String aColon = saveRes("a_colon", renderTextSprite(":", aFont, LAVENDER, 18, 76));
        Font adFont = fontNumLight.deriveFont(Font.PLAIN, 18f);
        Font awFont = fontCnLight.deriveFont(Font.PLAIN, 18f);
        for (int i = 0; i < 12; i++) saveRes("amon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), adFont, LAVENDER_DIM, 24, 24));
        String aSlash = saveRes("a_slash", renderTextSprite("/", adFont, LAVENDER_DIM, 9, 24));
        for (int i = 0; i < 10; i++) saveRes("add_" + i, renderTextSprite(String.valueOf(i), adFont, LAVENDER_DIM, 12, 24));
        for (int i = 0; i < 7; i++) saveRes("awk_" + i, renderTextSprite(weeks[i], awFont, LAVENDER_DIM, 44, 24));

        // Stress-linked character (5 levels) & mood phrases (5 levels) for value_type=117
        BufferedImage char3 = null, phrase3 = null;
        for (int i = 0; i < 5; i++) {
            BufferedImage c = renderMoodCharacter(i);
            BufferedImage ph = renderMoodPhrase(i);
            if (i == 3) { char3 = c; phrase3 = ph; }
            saveRes("ch_" + i, c);
            saveRes("ph_" + i, ph);
        }

        // Rotating eye pupil (reused by both left eye 150 & right eye 153)
        BufferedImage pupil = renderPupilHand();
        String pupilName = saveRes("pupil", pupil);

        // Stress bar divider overlay
        BufferedImage stressOverlay = renderStressBarOverlay();
        String stressOverlayName = saveRes("stress_ov", stressOverlay);

        // Stress numeric digits (16px bold)
        Font stFont = fontNumBold.deriveFont(Font.BOLD, 16f);
        for (int i = 0; i < 10; i++) saveRes("sr_" + i, renderTextSprite(String.valueOf(i), stFont, new Color(0xC5, 0xCC, 0xFF), 11, 22));
        String srDef = saveRes("sr_def", renderTextSprite("-", stFont, new Color(0xC5, 0xCC, 0xFF), 10, 22));

        // 12 Shichen exclusive wellness cards (value_type=99)
        String[][] shichenData = {
            {"子", "深度熟睡", "熬夜刷屏"},
            {"丑", "养肝排毒", "思虑过度"},
            {"寅", "静心安眠", "骤然起身"},
            {"卯", "温水润肠", "空腹咖啡"},
            {"辰", "营养早餐", "匆忙狼吞"},
            {"巳", "专注攻坚", "久坐憋尿"},
            {"午", "小憩养神", "暴饮暴食"},
            {"未", "适度补水", "生冷油腻"},
            {"申", "轻量放空", "精神内耗"},
            {"酉", "舒缓拉伸", "过度劳累"},
            {"戌", "温水泡脚", "剧烈运动"},
            {"亥", "放下手机", "情绪激动"}
        };
        BufferedImage shenCard = null;
        for (int i = 0; i < 12; i++) {
            BufferedImage card = renderShichenCard(shichenData[i][0], shichenData[i][1], shichenData[i][2]);
            if (i == 8) shenCard = card; // 申时
            saveRes("sc_" + i, card);
        }

        // Metric digits (18px bold): Calories, HR, Steps, Stand
        Font mFont = fontNumBold.deriveFont(Font.BOLD, 18f);
        for (int i = 0; i < 10; i++) saveRes("m18_" + i, renderTextSprite(String.valueOf(i), mFont, PURE_WHITE, 12, 24));
        String m18Def = saveRes("m18_def", renderTextSprite("-", mFont, PURE_WHITE, 11, 24));

        String hit = saveRes("hit", blank(32, 32, true));

        BufferedImage prevActive = renderPreviewActive(activeBg, char3, phrase3, pupil, stressOverlay, shenCard);
        BufferedImage prevAod = renderPreviewAod(aodBg);
        System.out.printf(Locale.ROOT, "MoodWellness AOD non-black pixel ratio: %.2f%% (limit < 10%%)%n", calcNonBlackRatio(prevAod));

        savePngScaled(prevActive, 226, 276, new File(previewDir, "res.png"));
        saveJpeg(prevActive, 820, 1004, new File(previewDir, "cover.jpg"), 0.88f);
        saveJpeg(prevActive, 328, 402, new File(previewDir, "icon.jpg"), 0.88f);
        saveJpeg(prevAod, 820, 1004, new File(previewDir, "aod.jpg"), 0.88f);
        if (verifyActiveOut != null) { verifyActiveOut.getParentFile().mkdirs(); ImageIO.write(prevActive, "PNG", verifyActiveOut); }
        if (verifyAodOut != null) { verifyAodOut.getParentFile().mkdirs(); ImageIO.write(prevAod, "PNG", verifyAodOut); }

        String descXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Mood Wellness</title>\n" +
            "  <title-cn>情绪养生</title-cn>\n" +
            "  <author>Meraki</author>\n" +
            "  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <version>1.0.0</version>\n" +
            "  <briefInfo>左眼随时针、右眼随分针转动的治愈情绪表盘：表情与文案随压力联动，配动态四色压力条、十二时辰宜忌卡与闭眼休眠风 AOD。</briefInfo>\n" +
            "  <font>Default</font>\n" +
            "  <font-cn>默认</font-cn>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "description.xml"), descXml);

        String infoXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Mood Wellness</title>\n" +
            "  <title-cn>情绪养生</title-cn>\n" +
            "  <version>1.0.0</version>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"情绪养生\"},\"en\":{\"title\":\"Mood Wellness\"}}</extra>\n" +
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
        // Top mini battery dynamic bar (163) + digits (9) + %
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"LINE_RES\" ambient_mode=\"0\" res_name=\"\" res_primary=\"\" rect=\"157,31,31,10\" rect_relative=\"157,31,31,10\" line_color=\"#FF79C4FF\" line_direction=\"0\" cap_type=\"round\" has_cap_type=\"1\" value_type=\"163\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("bat_", 10)).append("\" res_name=\"").append(resList("bat_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"232,25\" res_position_relative=\"232,25\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(batPct).append("\" res_name=\"").append(batPct).append("\" ambient_mode=\"0\" res_position=\"234,25\" res_position_relative=\"234,25\" />\n");
        // Date row: 11/18 周六
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mon_", 12)).append("\" res_name=\"").append(resList("mon_", 12)).append("\" ambient_mode=\"0\" res_position=\"153,56\" res_position_relative=\"153,56\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(dtSlash).append("\" res_name=\"").append(dtSlash).append("\" ambient_mode=\"0\" res_position=\"175,56\" res_position_relative=\"175,56\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"183,56\" res_position_relative=\"183,56\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"194,56\" res_position_relative=\"194,56\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wk_", 7)).append("\" res_name=\"").append(resList("wk_", 7)).append("\" ambient_mode=\"0\" res_position=\"210,56\" res_position_relative=\"210,56\" value_type=\"52\" unused_data_type=\"0\" />\n");
        // Mood character & phrase driven by Stress Level (value_type=117)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ch_", 5)).append("\" res_name=\"").append(resList("ch_", 5)).append("\" ambient_mode=\"0\" res_position=\"42,184\" res_position_relative=\"42,184\" value_type=\"117\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ph_", 5)).append("\" res_name=\"").append(resList("ph_", 5)).append("\" ambient_mode=\"0\" res_position=\"184,198\" res_position_relative=\"184,198\" value_type=\"117\" unused_data_type=\"0\" />\n");
        // Stress value (26) + dynamic progress bar (172) + translucent 4-color clipped overlay
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("sr_", 10)).append("\" res_name=\"").append(resList("sr_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"222,234\" res_position_relative=\"222,234\" value_type=\"26\" unused_data_type=\"0\" res_default=\"").append(srDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"LINE_RES\" ambient_mode=\"0\" res_name=\"\" res_primary=\"\" rect=\"184,268,182,10\" rect_relative=\"184,268,182,10\" line_color=\"#FFF5F8FF\" line_direction=\"0\" cap_type=\"round\" has_cap_type=\"1\" value_type=\"172\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(stressOverlayName).append("\" res_name=\"").append(stressOverlayName).append("\" ambient_mode=\"0\" res_position=\"183,266\" res_position_relative=\"183,266\" />\n");
        // 12 Shichen exclusive wellness card (value_type=99)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("sc_", 12)).append("\" res_name=\"").append(resList("sc_", 12)).append("\" ambient_mode=\"0\" res_position=\"180,312\" res_position_relative=\"180,312\" value_type=\"99\" unused_data_type=\"0\" />\n");
        // Left-lower Calories (1), HR (2); Bottom Steps (0), Stand (15)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("m18_", 10)).append("\" res_name=\"").append(resList("m18_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"82,323\" res_position_relative=\"82,323\" value_type=\"1\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("m18_", 10)).append("\" res_name=\"").append(resList("m18_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"82,361\" res_position_relative=\"82,361\" value_type=\"2\" unused_data_type=\"0\" res_default=\"").append(m18Def).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("m18_", 10)).append("\" res_name=\"").append(resList("m18_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"122,426\" res_position_relative=\"122,426\" value_type=\"0\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("m18_", 10)).append("\" res_name=\"").append(resList("m18_", 10)).append("\" ambient_mode=\"0\" res_align=\"LEFT\" res_position=\"276,426\" res_position_relative=\"276,426\" value_type=\"15\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // AOD date row (11/18 周六)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("amon_", 12)).append("\" res_name=\"").append(resList("amon_", 12)).append("\" ambient_mode=\"1\" res_position=\"150,364\" res_position_relative=\"150,364\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aSlash).append("\" res_name=\"").append(aSlash).append("\" ambient_mode=\"1\" res_position=\"175,364\" res_position_relative=\"175,364\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"185,364\" res_position_relative=\"185,364\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"197,364\" res_position_relative=\"197,364\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("awk_", 7)).append("\" res_name=\"").append(resList("awk_", 7)).append("\" ambient_mode=\"1\" res_position=\"216,364\" res_position_relative=\"216,364\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // TIME: Active HH:MM:SS + Rotating eye pupils (Left 150 hour, Right 153 minute) + AOD HH:MM (NO seconds)
        int ti = 0;
        sb.append("  <element label=\"TIME\" index=\"2\">\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hh_", 10)).append("\" res_name=\"").append(resList("hh_", 10)).append("\" ambient_mode=\"0\" res_position=\"60,88\" res_position_relative=\"60,88\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hh_", 10)).append("\" res_name=\"").append(resList("hh_", 10)).append("\" ambient_mode=\"0\" res_position=\"106,88\" res_position_relative=\"106,88\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(hColon).append("\" res_name=\"").append(hColon).append("\" ambient_mode=\"0\" res_position=\"152,88\" res_position_relative=\"152,88\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hh_", 10)).append("\" res_name=\"").append(resList("hh_", 10)).append("\" ambient_mode=\"0\" res_position=\"168,88\" res_position_relative=\"168,88\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hh_", 10)).append("\" res_name=\"").append(resList("hh_", 10)).append("\" ambient_mode=\"0\" res_position=\"214,88\" res_position_relative=\"214,88\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(sColon).append("\" res_name=\"").append(sColon).append("\" ambient_mode=\"0\" res_position=\"260,99\" res_position_relative=\"260,99\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ss_", 10)).append("\" res_name=\"").append(resList("ss_", 10)).append("\" ambient_mode=\"0\" res_position=\"274,101\" res_position_relative=\"274,101\" value_type=\"63\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ss_", 10)).append("\" res_name=\"").append(resList("ss_", 10)).append("\" ambient_mode=\"0\" res_position=\"310,101\" res_position_relative=\"310,101\" value_type=\"64\" unused_data_type=\"0\" />\n");
        // Left eye pupil follows hour hand (150) at (85, 228)
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"HAND_RES\" ambient_mode=\"0\" res_active_left=\"").append(pupilName).append("\" res_name=\"").append(pupilName).append("\" rotate_start_angel=\"0\" rotate_end_angel=\"360\" rotate_point_hand=\"13,13\" rotate_point_angel=\"85,228\" rotate_rect=\"72,215,26,26\" rotate_rect_relative=\"72,215,26,26\" is_rotate_type=\"0\" value_type=\"150\" rotation_center_x=\"85\" rotation_center_y=\"228\" center_x=\"13\" center_y=\"13\" />\n");
        // Right eye pupil follows minute hand (153) at (115, 228)
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"HAND_RES\" ambient_mode=\"0\" res_active_left=\"").append(pupilName).append("\" res_name=\"").append(pupilName).append("\" rotate_start_angel=\"0\" rotate_end_angel=\"360\" rotate_point_hand=\"13,13\" rotate_point_angel=\"115,228\" rotate_rect=\"102,215,26,26\" rotate_rect_relative=\"102,215,26,26\" is_rotate_type=\"0\" value_type=\"153\" rotation_center_x=\"115\" rotation_center_y=\"228\" center_x=\"13\" center_y=\"13\" />\n");
        // AOD HH:MM
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"112,168\" res_position_relative=\"112,168\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"154,168\" res_position_relative=\"154,168\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aColon).append("\" res_name=\"").append(aColon).append("\" ambient_mode=\"1\" res_position=\"196,168\" res_position_relative=\"196,168\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"214,168\" res_position_relative=\"214,168\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"256,168\" res_position_relative=\"256,168\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // 8 fixed WIDGET jumps
        sb.append("  <element label=\"WIDGET\" index=\"3\">\n");
        sb.append(widgetFixed(0, 148, 22, 114, 30, 33, hit));  // 顶部电量 -> 活动记录
        sb.append(widgetFixed(1, 56, 84, 296, 74, 28, hit));   // 时钟 -> 闹钟
        sb.append(widgetFixed(2, 42, 184, 326, 114, 16, hit)); // 角色+压力 -> 压力
        sb.append(widgetFixed(3, 44, 316, 120, 36, 12, hit));  // 热量
        sb.append(widgetFixed(4, 44, 354, 120, 36, 11, hit));  // 心率
        sb.append(widgetFixed(5, 180, 312, 194, 80, 34, hit)); // 十二时辰 -> 呼吸训练
        sb.append(widgetFixed(6, 82, 420, 120, 38, 10, hit));  // 步数
        sb.append(widgetFixed(7, 236, 420, 120, 38, 15, hit)); // 站立
        sb.append("  </element>\n</watchface>\n");

        writeText(new File(projDir, "watchface/watch_face_config.xml"), sb.toString());
        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
