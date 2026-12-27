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
 * Rolling Seconds v2 — Braun / Dieter Rams / Leica Q3 Minimalist Odometer for Honor Watch Fit 6 (410x502, HNHD07).
 *
 * Zero card boxes, zero redundant labels, zero bloated strokes. Pure OLED black + warm white + cool titanium gray
 * + a single Leica international orange accent (#FF4F17). Retains the experimental 3-row rolling seconds drum
 * using official enums 246/247 (prev-2s), 244/245 (prev-1s), and 63/64 (current-s).
 */
public class RollingSecondsGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2;

    static final Color PURE_BLACK = Color.BLACK;
    static final Color WARM_WHITE = new Color(0xF5, 0xF5, 0xF2);
    static final Color SILVER_MIN = new Color(0xB4, 0xB2, 0xAC);
    static final Color SILVER_MID = new Color(0x88, 0x90, 0xA0);
    static final Color TITAN_DIM = new Color(0x45, 0x4C, 0x5A);
    static final Color HAIRLINE = new Color(0x1E, 0x22, 0x2B);
    static final Color HAIRLINE_MID = new Color(0x2D, 0x33, 0x40);
    static final Color TRACK_DARK = new Color(0x22, 0x26, 0x30);
    static final Color TEXT_SUB = new Color(0xD8, 0xDD, 0xE6);
    static final Color ICON_GRAY = new Color(0x8C, 0x94, 0xA3);

    // Single crisp industrial accent color
    static final Color LEICA_ORANGE = new Color(0xEB, 0x4E, 0x1F);
    static final Color AOD_ORANGE = new Color(0xA6, 0x38, 0x16);
    static final Color AOD_HI = new Color(0xA2, 0xA6, 0xAE);
    static final Color AOD_LO = new Color(0x70, 0x74, 0x7E);
    static final Color AOD_LINE = new Color(0x2E, 0x33, 0x3D);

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

    // Pure optical glyph rendering (no artificial stroke inflation)
    static BufferedImage renderCleanDigit(String d, Font font, Color c, int w, int h) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        g.setFont(font);
        g.setColor(c);
        FontMetrics fm = g.getFontMetrics();
        float x = (w - fm.stringWidth(d)) / 2f;
        float y = h / 2f + (fm.getAscent() - fm.getDescent()) / 2f;
        g.drawString(d, x, y);
        g.dispose();
        return img;
    }

    // Minimalist monoline weather icon (24x24, warm white + subtle orange sun)
    static BufferedImage renderMinimalWeather(int idx) {
        BufferedImage img = blank(24, 24, true);
        Graphics2D g = g2(img);
        boolean night = (idx == 1 || idx == 2 || idx == 15 || idx == 20 || idx == 27);
        boolean sunny = (idx == 0 || idx == 3 || idx == 4 || idx == 26);
        boolean cloud = (idx >= 5 && idx <= 8) || idx == 16 || idx == 17 || idx == 18 || idx == 23 || idx == 24 || idx == 25;
        boolean rain = (idx >= 9 && idx <= 14) || idx == 21 || idx == 22;
        boolean snow = (idx == 19 || idx == 20 || idx == 21 || idx == 22);
        boolean thunder = (idx == 11 || idx == 12);

        g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        if (sunny || idx == 5 || idx == 6) {
            float sx = sunny ? 12f : 9.5f, sy = sunny ? 12f : 9f, r = sunny ? 4.0f : 3.0f;
            g.setColor(LEICA_ORANGE);
            g.fill(new Ellipse2D.Double(sx - r, sy - r, r * 2, r * 2));
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(i * 45);
                g.draw(new Line2D.Double(sx + Math.cos(a) * (r + 2.4), sy + Math.sin(a) * (r + 2.4),
                        sx + Math.cos(a) * (r + 4.3), sy + Math.sin(a) * (r + 4.3)));
            }
        } else if (night && !rain && !snow) {
            Area m = new Area(new Ellipse2D.Double(6, 5.5, 12, 12));
            m.subtract(new Area(new Ellipse2D.Double(10.5, 3.8, 11.5, 11.5)));
            g.setColor(TEXT_SUB);
            g.fill(m);
        }
        if (cloud || rain || snow || thunder) {
            float cy = (rain || snow || thunder) ? 10.5f : 13.5f;
            g.setColor(Color.BLACK);
            g.fill(new RoundRectangle2D.Float(5, cy - 1.5f, 14, 6.5f, 4, 4));
            g.setColor(WARM_WHITE);
            g.draw(new Arc2D.Double(4.5, cy - 2, 7.5, 7, 90, 180, Arc2D.OPEN));
            g.draw(new Arc2D.Double(8.5, cy - 5, 8, 8, 10, 160, Arc2D.OPEN));
            g.draw(new Arc2D.Double(13.5, cy - 1.5, 6, 6.5, -90, 180, Arc2D.OPEN));
            g.draw(new Line2D.Double(8, cy + 5, 16.5, cy + 5));
        }
        if (rain) {
            g.setColor(ICON_GRAY);
            g.draw(new Line2D.Double(8.5, 17, 7.3, 20.5));
            g.draw(new Line2D.Double(12.5, 17, 11.3, 20.5));
            g.draw(new Line2D.Double(16.5, 17, 15.3, 20.5));
        }
        if (snow) {
            g.setColor(WARM_WHITE);
            g.fill(new Ellipse2D.Double(8, 17.5, 2.0, 2.0));
            g.fill(new Ellipse2D.Double(12, 19.5, 2.0, 2.0));
            g.fill(new Ellipse2D.Double(16, 17.5, 2.0, 2.0));
        }
        if (thunder) {
            g.setColor(LEICA_ORANGE);
            g.draw(new Line2D.Double(13, 15.5, 10.8, 19));
            g.draw(new Line2D.Double(10.8, 19, 13.5, 19));
            g.draw(new Line2D.Double(13.5, 19, 11.2, 22.5));
        }
        g.dispose();
        return img;
    }

    // Unified minimal geometric icons (1.5px stroke language)
    static void drawPulseDot(Graphics2D g, float cx, float cy) {
        g.setColor(LEICA_ORANGE);
        g.fill(new Ellipse2D.Double(cx - 3.6, cy - 3.6, 7.2, 7.2));
        g.setColor(new Color(0xEB, 0x4E, 0x1F, 85));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new Ellipse2D.Double(cx - 6.2, cy - 6.2, 12.4, 12.4));
    }

    static void drawStepBars(Graphics2D g, float cx, float cy, Color c) {
        g.setColor(c);
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx - 5.5, cy + 4.5, cx - 5.5, cy + 1.0));
        g.draw(new Line2D.Double(cx - 1.5, cy + 4.5, cx - 1.5, cy - 2.0));
        g.draw(new Line2D.Double(cx + 2.5, cy + 4.5, cx + 2.5, cy - 5.0));
    }

    static void drawTinyBattery(Graphics2D g, float cx, float cy, Color c) {
        g.setColor(c);
        g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new RoundRectangle2D.Float(cx - 7.0f, cy - 3.5f, 12.0f, 7.0f, 1.8f, 1.8f));
        g.fill(new RoundRectangle2D.Float(cx + 5.7f, cy - 1.5f, 1.6f, 3.0f, 0.7f, 0.7f));
        g.fill(new RoundRectangle2D.Float(cx - 5.2f, cy - 1.8f, 7.0f, 3.6f, 0.8f, 0.8f));
    }

    static BufferedImage renderActiveBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // Subtle cylindrical light band on the right rolling drum region (symmetric falloff toward top & bottom)
        g.setPaint(new LinearGradientPaint(0, 102, 0, 358,
                new float[]{0f, 0.48f, 0.68f, 1f},
                new Color[]{PURE_BLACK, new Color(0x0E, 0x11, 0x16), new Color(0x13, 0x16, 0x1D), PURE_BLACK}));
        g.fillRect(248, 102, 124, 256);

        // Vertical razor-thin column divider
        g.setColor(HAIRLINE);
        g.fillRect(240, 108, 1, 244);

        // Open-aperture horizontal reference hairlines for active seconds row (no closed orange box)
        g.setColor(HAIRLINE_MID);
        g.fillRect(260, 232, 98, 1);
        g.fillRect(260, 326, 98, 1);

        // Signature Leica vermilion razor-cut vertical indicator bar on left of active second
        g.setColor(LEICA_ORANGE);
        g.fill(new Rectangle2D.Float(252f, 267f, 2.8f, 24f));

        // Delicate right-side vernier graduation ticks fading cleanly toward pure black top/bottom
        for (int i = 0; i <= 24; i++) {
            int y = 119 + i * 10; // exact match: i=16 -> y=279
            double dist = Math.abs(y - 279) / 160.0;
            int alpha = (int) Math.max(12, Math.min(180, (1.0 - dist * 0.92) * 180));
            boolean major = (i % 4 == 0);
            boolean active = (i == 16); // single unified datum line matching left bar!
            g.setColor(active ? LEICA_ORANGE : new Color(0xA4, 0xAC, 0xBA, alpha));
            g.setStroke(new BasicStroke(active ? 1.8f : (major ? 1.1f : 0.8f)));
            int len = active ? 11 : (major ? 7 : 4);
            g.draw(new Line2D.Double(374 - len, y, 374, y));
        }

        // Bottom hairline divider aligned cleanly to x=36..374
        g.setColor(HAIRLINE);
        g.fillRect(36, 396, 338, 1);

        // Unified 3-column minimal telemetry bar (all equal 68px centered tracks!)
        drawPulseDot(g, 62, 428);
        drawStepBars(g, 166, 428, ICON_GRAY);
        drawTinyBattery(g, 290, 428, ICON_GRAY);

        g.setColor(TRACK_DARK);
        g.fill(new RoundRectangle2D.Float(52, 452, 68, 2.6f, 2.6f, 2.6f));
        g.fill(new RoundRectangle2D.Float(171, 452, 68, 2.6f, 2.6f, 2.6f));
        g.fill(new RoundRectangle2D.Float(290, 452, 68, 2.6f, 2.6f, 2.6f));

        g.dispose();
        return img;
    }

    static BufferedImage renderAodBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);
        // Clean datum line + dim Leica orange tick (no empty placeholder box!)
        g.setColor(AOD_LINE);
        g.fillRect(244, 134, 1, 198);
        g.setColor(AOD_ORANGE);
        g.fill(new Rectangle2D.Float(242.8f, 218f, 3.0f, 24f));
        g.dispose();
        return img;
    }

    static BufferedImage renderPreviewActive(BufferedImage bg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Top bar (aligned strictly with bottom hairline x=36..374)
        drawCentered(g, "周日", fontMed.deriveFont(Font.PLAIN, 17.5f), LEICA_ORANGE, 56, 44);
        drawCentered(g, "12.27", fontReg.deriveFont(Font.PLAIN, 17.5f), TEXT_SUB, 108, 44);
        g.drawImage(renderMinimalWeather(0), 304, 32, null);
        drawCentered(g, "16°", fontMed.deriveFont(Font.PLAIN, 18.5f), WARM_WHITE, 354, 44);

        // Left hero stacked time (10 / 09) — refined Leica enamel weight & warm titanium silver
        Font hFont = fontMed.deriveFont(Font.PLAIN, 118f);
        Font mFont = fontReg.deriveFont(Font.PLAIN, 118f);
        g.drawImage(renderCleanDigit("1", hFont, WARM_WHITE, 78, 118), 46, 104, null);
        g.drawImage(renderCleanDigit("0", hFont, WARM_WHITE, 78, 118), 124, 104, null);
        g.drawImage(renderCleanDigit("0", mFont, SILVER_MIN, 78, 118), 46, 234, null);
        g.drawImage(renderCleanDigit("9", mFont, SILVER_MIN, 78, 118), 124, 234, null);

        // Right open cylindrical rolling seconds drum: 35 -> 36 -> 37
        Font s2Font = fontLight.deriveFont(Font.PLAIN, 33f);
        Font s1Font = fontReg.deriveFont(Font.PLAIN, 46f);
        Font s0Font = fontMed.deriveFont(Font.PLAIN, 70f);
        g.drawImage(renderCleanDigit("3", s2Font, TITAN_DIM, 26, 38), 284, 120, null);
        g.drawImage(renderCleanDigit("5", s2Font, TITAN_DIM, 26, 38), 308, 120, null);
        g.drawImage(renderCleanDigit("3", s1Font, SILVER_MID, 33, 52), 278, 168, null);
        g.drawImage(renderCleanDigit("6", s1Font, SILVER_MID, 33, 52), 308, 168, null);
        g.drawImage(renderCleanDigit("3", s0Font, LEICA_ORANGE, 44, 76), 266, 241, null);
        g.drawImage(renderCleanDigit("7", s0Font, LEICA_ORANGE, 44, 76), 308, 241, null);

        // Unified bottom 3-column telemetry bar (strictly centered above each 68px track)
        drawCentered(g, "76", fontReg.deriveFont(Font.PLAIN, 22f), WARM_WHITE, 96, 428);
        g.setColor(LEICA_ORANGE);
        g.fill(new RoundRectangle2D.Float(52, 452, 34, 2.6f, 2.6f, 2.6f));

        drawCentered(g, "8420", fontReg.deriveFont(Font.PLAIN, 22f), WARM_WHITE, 212, 428);
        g.setColor(SILVER_MIN);
        g.fill(new RoundRectangle2D.Float(171, 452, 48, 2.6f, 2.6f, 2.6f));

        drawCentered(g, "84%", fontReg.deriveFont(Font.PLAIN, 22f), WARM_WHITE, 334, 428);
        g.setColor(LEICA_ORANGE);
        g.fill(new RoundRectangle2D.Float(290, 452, 57, 2.6f, 2.6f, 2.6f));

        g.dispose();
        return p;
    }

    static BufferedImage renderPreviewAod(BufferedImage aodBg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(aodBg, 0, 0, null);
        Font aFont = fontLight.deriveFont(Font.PLAIN, 118f);
        g.drawImage(renderCleanDigit("1", aFont, AOD_HI, 78, 118), 46, 104, null);
        g.drawImage(renderCleanDigit("0", aFont, AOD_HI, 78, 118), 124, 104, null);
        g.drawImage(renderCleanDigit("0", aFont, AOD_LO, 78, 118), 46, 234, null);
        g.drawImage(renderCleanDigit("9", aFont, AOD_LO, 78, 118), 124, 234, null);
        drawCentered(g, "周日", fontReg.deriveFont(Font.PLAIN, 17f), AOD_ORANGE, 306, 216);
        drawCentered(g, "12.27", fontLight.deriveFont(Font.PLAIN, 18f), AOD_HI, 306, 244);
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

        // Hero HH (Medium) / MM (Regular warm silver) / AOD (Light)
        Font hFont = fontMed.deriveFont(Font.PLAIN, 118f);
        Font mFont = fontReg.deriveFont(Font.PLAIN, 118f);
        Font aFont = fontLight.deriveFont(Font.PLAIN, 118f);
        for (int i = 0; i < 10; i++) {
            saveRes("hh_" + i, renderCleanDigit(String.valueOf(i), hFont, WARM_WHITE, 78, 118));
            saveRes("mm_" + i, renderCleanDigit(String.valueOf(i), mFont, SILVER_MIN, 78, 118));
            saveRes("ah_" + i, renderCleanDigit(String.valueOf(i), aFont, AOD_HI, 78, 118));
            saveRes("am_" + i, renderCleanDigit(String.valueOf(i), aFont, AOD_LO, 78, 118));
        }

        // Open rolling seconds drum digits: T-2 (246/247), T-1 (244/245), NOW (63/64)
        Font s2Font = fontLight.deriveFont(Font.PLAIN, 33f);
        Font s1Font = fontReg.deriveFont(Font.PLAIN, 46f);
        Font s0Font = fontMed.deriveFont(Font.PLAIN, 70f);
        for (int i = 0; i < 10; i++) {
            saveRes("s2_" + i, renderCleanDigit(String.valueOf(i), s2Font, TITAN_DIM, 26, 38));
            saveRes("s1_" + i, renderCleanDigit(String.valueOf(i), s1Font, SILVER_MID, 33, 52));
            saveRes("s0_" + i, renderCleanDigit(String.valueOf(i), s0Font, LEICA_ORANGE, 44, 76));
        }

        // Top minimal date & weather
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        for (int i = 0; i < 7; i++) {
            saveRes("wk_" + i, renderTextSprite(weeks[i], fontMed.deriveFont(Font.PLAIN, 17.5f), LEICA_ORANGE, 40, 26));
            saveRes("awk_" + i, renderTextSprite(weeks[i], fontReg.deriveFont(Font.PLAIN, 17f), AOD_ORANGE, 40, 24));
        }
        Font dFont = fontReg.deriveFont(Font.PLAIN, 17.5f);
        for (int i = 0; i < 12; i++) {
            saveRes("mon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), dFont, TEXT_SUB, 24, 26));
            saveRes("amon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), fontLight.deriveFont(Font.PLAIN, 18f), AOD_HI, 24, 24));
        }
        String dDot = saveRes("d_dot", renderTextSprite(".", dFont, ICON_GRAY, 7, 26));
        String aDot = saveRes("a_dot", renderTextSprite(".", fontLight.deriveFont(Font.PLAIN, 18f), AOD_LO, 7, 24));
        for (int i = 0; i < 10; i++) {
            saveRes("dd_" + i, renderTextSprite(String.valueOf(i), dFont, TEXT_SUB, 11, 26));
            saveRes("add_" + i, renderTextSprite(String.valueOf(i), fontLight.deriveFont(Font.PLAIN, 18f), AOD_HI, 11, 24));
            saveRes("tp_" + i, renderTextSprite(String.valueOf(i), fontMed.deriveFont(Font.PLAIN, 18.5f), WARM_WHITE, 12, 26));
            saveRes("bm_" + i, renderTextSprite(String.valueOf(i), fontReg.deriveFont(Font.PLAIN, 22f), WARM_WHITE, 13, 28));
        }
        for (int i = 0; i < 28; i++) saveRes("wea_" + i, renderMinimalWeather(i));
        String tpMinus = saveRes("tp_minus", renderTextSprite("-", fontMed.deriveFont(Font.PLAIN, 18.5f), WARM_WHITE, 8, 26));
        String tpDef = saveRes("tp_def", renderTextSprite("-", fontMed.deriveFont(Font.PLAIN, 18.5f), WARM_WHITE, 11, 26));
        String tpDeg = saveRes("tp_deg", renderTextSprite("°", fontMed.deriveFont(Font.PLAIN, 18.5f), WARM_WHITE, 9, 26));
        String batPct = saveRes("bat_pct", renderTextSprite("%", fontReg.deriveFont(Font.PLAIN, 17f), ICON_GRAY, 15, 28));
        String hrDef = saveRes("hr_def", renderTextSprite("-", fontReg.deriveFont(Font.PLAIN, 22f), WARM_WHITE, 13, 28));
        String hit = saveRes("hit", blank(8, 8, true));

        BufferedImage prevActive = renderPreviewActive(activeBg);
        BufferedImage prevAod = renderPreviewAod(aodBg);
        System.out.printf(Locale.ROOT, "RollingSeconds v2 AOD non-black pixel ratio: %.2f%% (limit < 10%%)%n", calcNonBlackRatio(prevAod));

        savePngScaled(prevActive, 205, 251, new File(previewDir, "res.png"));
        saveJpeg(prevActive, 820, 1004, new File(previewDir, "cover.jpg"), 0.88f);
        saveJpeg(prevActive, 410, 502, new File(previewDir, "icon.jpg"), 0.88f);
        saveJpeg(prevAod, 820, 1004, new File(previewDir, "aod.jpg"), 0.88f);
        if (verifyActiveOut != null) { verifyActiveOut.getParentFile().mkdirs(); ImageIO.write(prevActive, "PNG", verifyActiveOut); }
        if (verifyAodOut != null) { verifyAodOut.getParentFile().mkdirs(); ImageIO.write(prevAod, "PNG", verifyAodOut); }

        writeText(new File(projDir, "description.xml"),
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<HnTheme>\n" +
            "  <title>Rolling Seconds</title>\n" +
            "  <title-cn>机械滚筒秒表</title-cn>\n" +
            "  <author>Meraki</author>\n  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n  <version>2.0.0</version>\n" +
            "  <briefInfo>极简工业排版 v2（Braun / Leica Q3 风格）：纯黑无框画布 + 国际橙唯一点睛色 + 粗细字重对比巨幅时分 + 开放式三行滚动秒筒（246/247→244/245→63/64）与极简 AOD。</briefInfo>\n" +
            "  <font>Default</font>\n  <font-cn>默认</font-cn>\n</HnTheme>\n");

        writeText(new File(projDir, "watchface/watch_face_info.xml"),
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<HnTheme>\n" +
            "  <title>Rolling Seconds</title>\n  <title-cn>机械滚筒秒表</title-cn>\n" +
            "  <version>2.0.0</version>\n  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"机械滚筒秒表\"},\"en\":{\"title\":\"Rolling Seconds\"}}</extra>\n</HnTheme>\n");

        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<watchface>\n");
        sb.append("  <element label=\"BACKGROUND\" index=\"0\">\n");
        sb.append("    <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(bgName).append("\" res_name=\"").append(bgName).append("\" ambient_mode=\"0\" res_position=\"0,0\" res_position_relative=\"0,0\" />\n");
        sb.append("    <layer index=\"1\" draw_type=\"SINGLE_RES\" res_active=\"").append(aodBgName).append("\" res_name=\"").append(aodBgName).append("\" ambient_mode=\"1\" res_position=\"0,0\" res_position_relative=\"0,0\" />\n");
        sb.append("  </element>\n");

        int di = 0;
        sb.append("  <element label=\"DATE\" index=\"1\">\n");
        // Top-left weekday (orange, no box) + month.day (aligned with bottom hairline x=36)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wk_", 7)).append("\" res_name=\"").append(resList("wk_", 7)).append("\" ambient_mode=\"0\" res_position=\"36,31\" res_position_relative=\"36,31\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mon_", 12)).append("\" res_name=\"").append(resList("mon_", 12)).append("\" ambient_mode=\"0\" res_position=\"83,31\" res_position_relative=\"83,31\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(dDot).append("\" res_name=\"").append(dDot).append("\" ambient_mode=\"0\" res_position=\"107,31\" res_position_relative=\"107,31\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"114,31\" res_position_relative=\"114,31\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"125,31\" res_position_relative=\"125,31\" value_type=\"71\" unused_data_type=\"0\" />\n");
        // Top-right minimal weather + temp
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wea_", 28)).append("\" res_name=\"").append(resList("wea_", 28)).append("\" ambient_mode=\"0\" res_position=\"304,32\" res_position_relative=\"304,32\" value_type=\"248\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("tp_", 10)).append("\" res_name=\"").append(resList("tp_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"362,31\" res_position_relative=\"362,31\" value_type=\"4\" unused_data_type=\"0\" res_sign=\"").append(tpMinus).append("\" res_default=\"").append(tpDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(tpDeg).append("\" res_name=\"").append(tpDeg).append("\" ambient_mode=\"0\" res_position=\"363,31\" res_position_relative=\"363,31\" />\n");
        // Unified 3-column bottom telemetry row: HR (2 + 157), Steps (0 + 161), Battery (9 + 163)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("bm_", 10)).append("\" res_name=\"").append(resList("bm_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"96,428\" res_position_relative=\"96,428\" value_type=\"2\" unused_data_type=\"0\" res_default=\"").append(hrDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"LINE_RES\" ambient_mode=\"0\" res_name=\"\" res_primary=\"\" rect=\"52,452,68,3\" rect_relative=\"52,452,68,3\" line_color=\"#FFEB4E1F\" line_direction=\"0\" cap_type=\"round\" has_cap_type=\"1\" value_type=\"157\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("bm_", 10)).append("\" res_name=\"").append(resList("bm_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"212,428\" res_position_relative=\"212,428\" value_type=\"0\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"LINE_RES\" ambient_mode=\"0\" res_name=\"\" res_primary=\"\" rect=\"171,452,68,3\" rect_relative=\"171,452,68,3\" line_color=\"#FFB4B2AC\" line_direction=\"0\" cap_type=\"round\" has_cap_type=\"1\" value_type=\"161\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("bm_", 10)).append("\" res_name=\"").append(resList("bm_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"340,414\" res_position_relative=\"340,414\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(batPct).append("\" res_name=\"").append(batPct).append("\" ambient_mode=\"0\" res_position=\"341,414\" res_position_relative=\"341,414\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"LINE_RES\" ambient_mode=\"0\" res_name=\"\" res_primary=\"\" rect=\"290,452,68,3\" rect_relative=\"290,452,68,3\" line_color=\"#FFEB4E1F\" line_direction=\"0\" cap_type=\"round\" has_cap_type=\"1\" value_type=\"163\" unused_data_type=\"0\" />\n");
        // AOD asymmetric balanced date beside vertical datum line
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("awk_", 7)).append("\" res_name=\"").append(resList("awk_", 7)).append("\" ambient_mode=\"1\" res_position=\"286,204\" res_position_relative=\"286,204\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("amon_", 12)).append("\" res_name=\"").append(resList("amon_", 12)).append("\" ambient_mode=\"1\" res_position=\"279,232\" res_position_relative=\"279,232\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aDot).append("\" res_name=\"").append(aDot).append("\" ambient_mode=\"1\" res_position=\"303,232\" res_position_relative=\"303,232\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"310,232\" res_position_relative=\"310,232\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"321,232\" res_position_relative=\"321,232\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // TIME: Active HH (Medium) / MM (Regular warm silver) + 3-row open rolling seconds drum (246/247 -> 244/245 -> 63/64)
        int ti = 0;
        sb.append("  <element label=\"TIME\" index=\"2\">\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hh_", 10)).append("\" res_name=\"").append(resList("hh_", 10)).append("\" ambient_mode=\"0\" res_position=\"46,104\" res_position_relative=\"46,104\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("hh_", 10)).append("\" res_name=\"").append(resList("hh_", 10)).append("\" ambient_mode=\"0\" res_position=\"124,104\" res_position_relative=\"124,104\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mm_", 10)).append("\" res_name=\"").append(resList("mm_", 10)).append("\" ambient_mode=\"0\" res_position=\"46,234\" res_position_relative=\"46,234\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mm_", 10)).append("\" res_name=\"").append(resList("mm_", 10)).append("\" ambient_mode=\"0\" res_position=\"124,234\" res_position_relative=\"124,234\" value_type=\"62\" unused_data_type=\"0\" />\n");
        // Rolling drum: T-2 (246/247) -> T-1 (244/245) -> NOW (63/64)
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("s2_", 10)).append("\" res_name=\"").append(resList("s2_", 10)).append("\" ambient_mode=\"0\" res_position=\"284,120\" res_position_relative=\"284,120\" value_type=\"246\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("s2_", 10)).append("\" res_name=\"").append(resList("s2_", 10)).append("\" ambient_mode=\"0\" res_position=\"308,120\" res_position_relative=\"308,120\" value_type=\"247\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("s1_", 10)).append("\" res_name=\"").append(resList("s1_", 10)).append("\" ambient_mode=\"0\" res_position=\"278,168\" res_position_relative=\"278,168\" value_type=\"244\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("s1_", 10)).append("\" res_name=\"").append(resList("s1_", 10)).append("\" ambient_mode=\"0\" res_position=\"308,168\" res_position_relative=\"308,168\" value_type=\"245\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("s0_", 10)).append("\" res_name=\"").append(resList("s0_", 10)).append("\" ambient_mode=\"0\" res_position=\"266,241\" res_position_relative=\"266,241\" value_type=\"63\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("s0_", 10)).append("\" res_name=\"").append(resList("s0_", 10)).append("\" ambient_mode=\"0\" res_position=\"308,241\" res_position_relative=\"308,241\" value_type=\"64\" unused_data_type=\"0\" />\n");
        // AOD HH / MM (NO seconds!)
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ah_", 10)).append("\" res_name=\"").append(resList("ah_", 10)).append("\" ambient_mode=\"1\" res_position=\"46,104\" res_position_relative=\"46,104\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ah_", 10)).append("\" res_name=\"").append(resList("ah_", 10)).append("\" ambient_mode=\"1\" res_position=\"124,104\" res_position_relative=\"124,104\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("am_", 10)).append("\" res_name=\"").append(resList("am_", 10)).append("\" ambient_mode=\"1\" res_position=\"46,234\" res_position_relative=\"46,234\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("am_", 10)).append("\" res_name=\"").append(resList("am_", 10)).append("\" ambient_mode=\"1\" res_position=\"124,234\" res_position_relative=\"124,234\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // WIDGET: 6 clean click-to-jump hotspots
        sb.append("  <element label=\"WIDGET\" index=\"3\">\n");
        sb.append(widgetFixed(0, 26, 20, 120, 42, 28, hit));    // Date -> Alarm
        sb.append(widgetFixed(1, 300, 20, 86, 42, 21, hit));    // Weather
        sb.append(widgetFixed(2, 34, 96, 198, 266, 30, hit));   // Time -> Timer
        sb.append(widgetFixed(3, 250, 96, 134, 266, 29, hit));  // Rolling Drum -> Stopwatch
        sb.append(widgetFixed(4, 38, 404, 86, 56, 11, hit));    // Heart Rate
        sb.append(widgetFixed(5, 152, 404, 108, 56, 10, hit));  // Steps
        sb.append("  </element>\n</watchface>\n");

        writeText(new File(projDir, "watchface/watch_face_config.xml"), sb.toString());
        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
