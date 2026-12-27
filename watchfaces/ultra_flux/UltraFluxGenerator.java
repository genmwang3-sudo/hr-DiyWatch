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

public class UltraFluxGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2;

    // watchOS 11 Flux inspired Ultra palette
    static final Color PURE_BLACK = Color.BLACK;
    static final Color TITAN_BASE = new Color(0x0A, 0x0C, 0x10);
    static final Color PURE_WHITE = new Color(0xFF, 0xFF, 0xFF);
    static final Color TITAN_RIM = new Color(0x52, 0x58, 0x66);
    static final Color ULTRA_ORANGE = new Color(0xEB, 0x4B, 0x14);
    static final Color ULTRA_ORANGE_AOD = new Color(0xE8, 0x53, 0x1E);
    static final Color AOD_GRAY = new Color(0x7A, 0x80, 0x8C);
    static final Color HR_RED = new Color(0xFF, 0x3B, 0x30);
    static final Color GREEN_OK = new Color(0x30, 0xD1, 0x58);
    static final Color ICE_BLUE = new Color(0x38, 0xBD, 0xF8);
    static final Color SUN_YELLOW = new Color(0xFF, 0xD4, 0x3B);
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

    // Sculpted soft-edge Flux architectural display glyphs built from real Calibri Bold GlyphVector outlines.
    // Scaled uniformly from reference "0" height so all digits keep optical proportion, natural counters, and rounded curves.
    static Shape buildSculptedFluxShape(Graphics2D g, int d, int w, int h, float pad) {
        Font base = fontDisplayRound.deriveFont(Font.BOLD, 160f);
        java.awt.font.FontRenderContext frc = g.getFontRenderContext();
        Rectangle2D refB = base.createGlyphVector(frc, "0").getOutline().getBounds2D();

        float scaleY = (float) ((h - 2.0 * pad) / refB.getHeight());
        float scaleX = scaleY * 0.84f;

        Shape raw = base.createGlyphVector(frc, String.valueOf(d)).getOutline();
        Rectangle2D rb = raw.getBounds2D();
        double scaledW = rb.getWidth() * scaleX;
        double tx = (w - scaledW) / 2.0 - rb.getX() * scaleX;
        double ty = pad - refB.getY() * scaleY;

        AffineTransform at = new AffineTransform();
        at.translate(tx, ty);
        at.scale(scaleX, scaleY);
        return at.createTransformedShape(raw);
    }

    static BufferedImage renderFluxDigitActive(int d) {
        int w = 148, h = 172;
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        Shape s = buildSculptedFluxShape(g, d, w, h, 14f);
        // Subtle soft dark halo for crisp contrast across black & orange wave boundary
        g.setColor(new Color(0, 0, 0, 98));
        g.setStroke(new BasicStroke(16.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(s);
        // Soft rounded solid white sculptural fill
        g.setColor(PURE_WHITE);
        g.fill(s);
        g.setStroke(new BasicStroke(9.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(s);
        g.dispose();
        return img;
    }

    // Hollow double-wall neon orange outline digit for AOD (true glyph contour, low lit pixels)
    static BufferedImage renderFluxDigitAod(int d) {
        int w = 148, h = 172;
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        Shape s = buildSculptedFluxShape(g, d, w, h, 14f);
        g.setColor(ULTRA_ORANGE_AOD);
        g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(s);
        g.dispose();
        return img;
    }

    static BufferedImage renderWeatherSmall(int idx) {
        BufferedImage img = blank(26, 26, true);
        Graphics2D g = g2(img);
        boolean night = (idx == 1 || idx == 2 || idx == 15 || idx == 20 || idx == 27);
        boolean sunny = (idx == 0 || idx == 3 || idx == 4 || idx == 26);
        boolean rain = (idx >= 9 && idx <= 14) || idx == 21 || idx == 22;
        if (sunny) {
            g.setColor(SUN_YELLOW);
            g.fill(new Ellipse2D.Double(8, 8, 10, 10));
            g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(i * 45);
                g.draw(new Line2D.Double(13 + Math.cos(a) * 7, 13 + Math.sin(a) * 7, 13 + Math.cos(a) * 9.5, 13 + Math.sin(a) * 9.5));
            }
        } else if (night && !rain) {
            Area m = new Area(new Ellipse2D.Double(7, 6, 13, 13));
            m.subtract(new Area(new Ellipse2D.Double(12, 4, 13, 13)));
            g.setColor(MOON_BLUE);
            g.fill(m);
        } else {
            g.setColor(new Color(0xE8, 0xEE, 0xF7));
            g.fill(new Ellipse2D.Double(4, 10, 9, 8));
            g.fill(new Ellipse2D.Double(9, 6, 10, 10));
            g.fill(new Ellipse2D.Double(15, 11, 7, 7));
            g.fill(new RoundRectangle2D.Float(7, 14, 13, 4.5f, 3, 3));
            if (rain) {
                g.setColor(ICE_BLUE);
                g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(9, 20, 8, 24));
                g.draw(new Line2D.Double(15, 20, 14, 24));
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

    static void drawWalkIcon(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx + 0.6 * s, cy - 10.5 * s, 4.8 * s, 4.8 * s));
        g.setStroke(new BasicStroke(2.4f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx + 1.0 * s, cy - 4.4 * s, cx - 1.2 * s, cy + 1.8 * s));
        g.draw(new Line2D.Double(cx + 0.6 * s, cy - 3.2 * s, cx + 5.2 * s, cy + 0.4 * s));
        g.draw(new Line2D.Double(cx + 0.4 * s, cy - 3.2 * s, cx - 4.2 * s, cy + 0.2 * s));
        g.draw(new Line2D.Double(cx - 1.2 * s, cy + 1.8 * s, cx + 4.0 * s, cy + 8.5 * s));
        g.draw(new Line2D.Double(cx - 1.2 * s, cy + 1.8 * s, cx - 4.6 * s, cy + 8.8 * s));
    }

    static void drawBatteryGlyph(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.fill(new RoundRectangle2D.Float(cx - 7.5f, cy - 4.0f, 13.5f, 8.0f, 2.4f, 2.4f));
        g.fill(new RoundRectangle2D.Float(cx + 6.5f, cy - 2.0f, 2.2f, 4.0f, 1.0f, 1.0f));
    }

    // Active base titanium background behind the rising orange LINE_RES
    static BufferedImage renderActiveBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(TITAN_BASE);
        g.fillRect(0, 0, W, H);
        // Subtle vertical brushed metallic lines
        g.setColor(new Color(255, 255, 255, 6));
        for (int x = 18; x < W - 18; x += 6) {
            g.drawLine(x, 18, x, H - 18);
        }
        g.dispose();
        return img;
    }

    // Full-screen ARGB mask overlay placed ABOVE LINE_RES(154) and BELOW data/digits
    static BufferedImage renderFluxOverlayMask() {
        BufferedImage img = blank(W, H, true);
        Graphics2D g = g2(img);

        // 1. Cut rounded outer watch bezel frame in pure black
        Area outer = new Area(new Rectangle2D.Double(0, 0, W, H));
        outer.subtract(new Area(new RoundRectangle2D.Double(16, 18, 378, 466, 78, 78)));
        g.setColor(PURE_BLACK);
        g.fill(outer);

        // 2. Subtle horizontal scanlines + edge vignette inside the window for rich OLED texture
        g.setClip(new RoundRectangle2D.Double(16, 18, 378, 466, 78, 78));
        g.setColor(new Color(0, 0, 0, 26));
        for (int y = 20; y < H - 18; y += 6) {
            g.drawLine(16, y, W - 16, y);
        }
        g.setPaint(new RadialGradientPaint(
            new Point2D.Float(CX, H / 2f), 260f,
            new float[]{0.62f, 1.0f},
            new Color[]{new Color(0, 0, 0, 0), new Color(0, 0, 0, 88)}
        ));
        g.fillRect(16, 18, 378, 466);
        g.setClip(null);

        // 3. Delicate titanium hairline border & 60 side second micro-ticks
        g.setColor(new Color(255, 255, 255, 42));
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new RoundRectangle2D.Double(16, 18, 378, 466, 78, 78));

        for (int i = 0; i <= 30; i++) {
            float y = 78 + i * (346f / 30f);
            boolean major = (i % 5 == 0);
            g.setColor(new Color(255, 255, 255, major ? 130 : 58));
            g.setStroke(new BasicStroke(major ? 1.8f : 1.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(22, y, major ? 31 : 27, y));
            g.draw(new Line2D.Double(major ? 379 : 383, y, 388, y));
        }

        // 4. Top & bottom dark translucent frosted pills (bottom pill lifted into safe bezel margin)
        g.setColor(new Color(8, 10, 14, 214));
        g.fill(new RoundRectangle2D.Float(46, 22, 318, 38, 19, 19));
        g.fill(new RoundRectangle2D.Float(44, 434, 322, 38, 19, 19));
        g.setColor(new Color(255, 255, 255, 48));
        g.setStroke(new BasicStroke(1.1f));
        g.draw(new RoundRectangle2D.Float(46, 22, 318, 38, 19, 19));
        g.draw(new RoundRectangle2D.Float(44, 434, 322, 38, 19, 19));

        // Bottom pill icons & micro-dividers
        g.setColor(new Color(255, 255, 255, 44));
        g.draw(new Line2D.Double(148, 443, 148, 463));
        g.draw(new Line2D.Double(262, 443, 262, 463));
        drawHeart(g, 72, 453, 7.6f, HR_RED);
        drawWalkIcon(g, 170, 453, 0.78f, GREEN_OK);
        drawBatteryGlyph(g, 286, 453, ICE_BLUE);

        g.dispose();
        return img;
    }

    static BufferedImage renderPreviewActive(BufferedImage bg, BufferedImage overlay) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Simulate LINE_RES(154) rising bottom-to-top to ~58% height (second ~35)
        int rectY = 18, rectH = 466;
        int fillH = Math.round(rectH * 0.58f);
        g.setColor(ULTRA_ORANGE);
        g.fillRect(16, rectY + rectH - fillH, 378, fillH);

        // Apply rounded bezel & pill mask on top
        g.drawImage(overlay, 0, 0, null);

        // Top pill values
        drawCenteredText(g, "周六", fontCnBold.deriveFont(Font.BOLD, 16f), ULTRA_ORANGE, 88, 41);
        drawCenteredText(g, "12/26", fontNumSemi.deriveFont(Font.PLAIN, 16f), PURE_WHITE, 138, 41);
        g.setColor(HR_RED);
        g.fill(new Ellipse2D.Double(201, 36, 9, 9));
        g.drawImage(renderWeatherSmall(0), 274, 28, null);
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 18f));
        g.setColor(PURE_WHITE);
        FontMetrics fm = g.getFontMetrics();
        g.drawString("22", 334 - fm.stringWidth("22"), 30 + fm.getAscent());
        g.drawString("°", 336, 30 + fm.getAscent());

        // Giant architectural stacked clock 10 / 09
        g.drawImage(renderFluxDigitActive(1), 50, 72, null);
        g.drawImage(renderFluxDigitActive(0), 212, 72, null);
        g.drawImage(renderFluxDigitActive(0), 50, 254, null);
        g.drawImage(renderFluxDigitActive(9), 212, 254, null);

        // Bottom pill values
        drawCenteredText(g, "74", fontNumBold.deriveFont(Font.BOLD, 18f), PURE_WHITE, 112, 453);
        drawCenteredText(g, "8420", fontNumBold.deriveFont(Font.BOLD, 17f), PURE_WHITE, 218, 453);
        g.setFont(fontNumBold.deriveFont(Font.BOLD, 18f));
        g.setColor(PURE_WHITE);
        fm = g.getFontMetrics();
        g.drawString("82", 336 - fm.stringWidth("82"), 442 + fm.getAscent());
        g.drawString("%", 336, 442 + fm.getAscent());

        g.dispose();
        return p;
    }

    static BufferedImage renderPreviewAod() {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);
        drawCenteredText(g, "周六 12/26", fontCnReg.deriveFont(Font.PLAIN, 17f), AOD_GRAY, CX, 46);
        g.drawImage(renderFluxDigitAod(1), 50, 72, null);
        g.drawImage(renderFluxDigitAod(0), 212, 72, null);
        g.drawImage(renderFluxDigitAod(0), 50, 254, null);
        g.drawImage(renderFluxDigitAod(9), 212, 254, null);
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
        String aodBgName = saveRes("bg_aod", blank(W, H, false));
        BufferedImage overlay = renderFluxOverlayMask();
        String overlayName = saveRes("overlay", overlay);

        // Giant architectural digits (Active solid white + dark halo, AOD hollow orange)
        for (int i = 0; i < 10; i++) saveRes("fd_" + i, renderFluxDigitActive(i));
        for (int i = 0; i < 10; i++) saveRes("ad_" + i, renderFluxDigitAod(i));

        // Top pill date/week/weather/unread
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        for (int i = 0; i < 7; i++) saveRes("wk_" + i, renderTextSprite(weeks[i], fontCnBold.deriveFont(Font.BOLD, 16f), ULTRA_ORANGE, 42, 22));
        for (int i = 0; i < 12; i++) saveRes("mon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), fontNumSemi.deriveFont(Font.PLAIN, 16f), PURE_WHITE, 24, 22));
        String dSlash = saveRes("d_slash", renderTextSprite("/", fontNumSemi.deriveFont(Font.PLAIN, 16f), new Color(0x9A, 0xA0, 0xAC), 8, 22));
        for (int i = 0; i < 10; i++) saveRes("dd_" + i, renderTextSprite(String.valueOf(i), fontNumSemi.deriveFont(Font.PLAIN, 16f), PURE_WHITE, 11, 22));

        String msg0 = saveRes("msg_0", blank(10, 10, true));
        BufferedImage m1 = blank(10, 10, true);
        Graphics2D mg = g2(m1); mg.setColor(HR_RED); mg.fill(new Ellipse2D.Double(0.5, 0.5, 9, 9)); mg.dispose();
        String msg1 = saveRes("msg_1", m1);

        for (int i = 0; i < 28; i++) saveRes("wea_" + i, renderWeatherSmall(i));
        Font tFont = fontNumBold.deriveFont(Font.BOLD, 18f);
        for (int i = 0; i < 10; i++) saveRes("n18_" + i, renderTextSprite(String.valueOf(i), tFont, PURE_WHITE, 12, 22));
        String n18Minus = saveRes("n18_minus", renderTextSprite("-", tFont, PURE_WHITE, 8, 22));
        String n18Def = saveRes("n18_def", renderTextSprite("-", tFont, PURE_WHITE, 11, 22));
        String deg = saveRes("deg", renderTextSprite("°", tFont, PURE_WHITE, 10, 22));
        String pct = saveRes("pct", renderTextSprite("%", tFont, PURE_WHITE, 17, 22));

        // Bottom pill Steps (17px)
        Font sFont = fontNumBold.deriveFont(Font.BOLD, 17f);
        for (int i = 0; i < 10; i++) saveRes("st_" + i, renderTextSprite(String.valueOf(i), sFont, PURE_WHITE, 10, 22));

        // AOD top date (Light)
        for (int i = 0; i < 7; i++) saveRes("awk_" + i, renderTextSprite(weeks[i], fontCnLight.deriveFont(Font.PLAIN, 17f), AOD_GRAY, 42, 22));
        for (int i = 0; i < 12; i++) saveRes("amon_" + i, renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), fontNumLight.deriveFont(Font.PLAIN, 17f), AOD_GRAY, 24, 22));
        String aSlash = saveRes("a_slash", renderTextSprite("/", fontNumLight.deriveFont(Font.PLAIN, 17f), AOD_GRAY, 8, 22));
        for (int i = 0; i < 10; i++) saveRes("add_" + i, renderTextSprite(String.valueOf(i), fontNumLight.deriveFont(Font.PLAIN, 17f), AOD_GRAY, 11, 22));

        String hit = saveRes("hit", blank(32, 32, true));

        BufferedImage prevActive = renderPreviewActive(activeBg, overlay);
        BufferedImage prevAod = renderPreviewAod();
        System.out.printf(Locale.ROOT, "UltraFlux AOD non-black pixel ratio: %.2f%% (limit < 10%%)%n", calcNonBlackRatio(prevAod));

        savePngScaled(prevActive, 226, 276, new File(previewDir, "res.png"));
        saveJpeg(prevActive, 820, 1004, new File(previewDir, "cover.jpg"), 0.88f);
        saveJpeg(prevActive, 328, 402, new File(previewDir, "icon.jpg"), 0.88f);
        saveJpeg(prevAod, 820, 1004, new File(previewDir, "aod.jpg"), 0.88f);
        if (verifyActiveOut != null) { verifyActiveOut.getParentFile().mkdirs(); ImageIO.write(prevActive, "PNG", verifyActiveOut); }
        if (verifyAodOut != null) { verifyAodOut.getParentFile().mkdirs(); ImageIO.write(prevAod, "PNG", verifyAodOut); }

        String descXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Ultra Flux</title>\n" +
            "  <title-cn>极境光瀑 Ultra</title-cn>\n" +
            "  <author>Meraki</author>\n" +
            "  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <version>1.1.0</version>\n" +
            "  <briefInfo>致敬 watchOS 11 Flux（v2 雕塑圆润巨字 + 双壁空心霓虹 AOD）：国际橙秒级动态攀升光瀑切割全屏巨字，配上下微胶囊信息栏。</briefInfo>\n" +
            "  <font>Default</font>\n" +
            "  <font-cn>默认</font-cn>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "description.xml"), descXml);

        String infoXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Ultra Flux</title>\n" +
            "  <title-cn>极境光瀑 Ultra</title-cn>\n" +
            "  <version>1.1.0</version>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"极境光瀑 Ultra\"},\"en\":{\"title\":\"Ultra Flux\"}}</extra>\n" +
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
        // ONLY value_type=154 layer: rising international orange Flux wave bottom-to-top every second!
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"LINE_RES\" ambient_mode=\"0\" res_name=\"\" res_primary=\"\" rect=\"16,18,378,466\" rect_relative=\"16,18,378,466\" line_color=\"#FFEB4B14\" line_direction=\"3\" cap_type=\"square\" has_cap_type=\"0\" value_type=\"154\" unused_data_type=\"0\" />\n");
        // Rounded bezel mask + scanlines + top/bottom dark frosted pills
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(overlayName).append("\" res_name=\"").append(overlayName).append("\" ambient_mode=\"0\" res_position=\"0,0\" res_position_relative=\"0,0\" />\n");
        // Top pill data: Weekday (52), Month (51) / Day (70,71), Unread (72), Weather (248), Temp (4)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wk_", 7)).append("\" res_name=\"").append(resList("wk_", 7)).append("\" ambient_mode=\"0\" res_position=\"67,30\" res_position_relative=\"67,30\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("mon_", 12)).append("\" res_name=\"").append(resList("mon_", 12)).append("\" ambient_mode=\"0\" res_position=\"112,30\" res_position_relative=\"112,30\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(dSlash).append("\" res_name=\"").append(dSlash).append("\" ambient_mode=\"0\" res_position=\"136,30\" res_position_relative=\"136,30\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"144,30\" res_position_relative=\"144,30\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("dd_", 10)).append("\" res_name=\"").append(resList("dd_", 10)).append("\" ambient_mode=\"0\" res_position=\"155,30\" res_position_relative=\"155,30\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(msg0).append(",").append(msg1).append("\" res_name=\"").append(msg0).append(",").append(msg1).append("\" ambient_mode=\"0\" res_position=\"200,36\" res_position_relative=\"200,36\" value_type=\"72\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wea_", 28)).append("\" res_name=\"").append(resList("wea_", 28)).append("\" ambient_mode=\"0\" res_position=\"274,28\" res_position_relative=\"274,28\" value_type=\"248\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n18_", 10)).append("\" res_name=\"").append(resList("n18_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"334,30\" res_position_relative=\"334,30\" value_type=\"4\" unused_data_type=\"0\" res_sign=\"").append(n18Minus).append("\" res_default=\"").append(n18Def).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(deg).append("\" res_name=\"").append(deg).append("\" ambient_mode=\"0\" res_position=\"336,30\" res_position_relative=\"336,30\" />\n");
        // Bottom pill data: HR (2), Steps (0), Battery (9) + %
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n18_", 10)).append("\" res_name=\"").append(resList("n18_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"112,453\" res_position_relative=\"112,453\" value_type=\"2\" unused_data_type=\"0\" res_default=\"").append(n18Def).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("st_", 10)).append("\" res_name=\"").append(resList("st_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"218,453\" res_position_relative=\"218,453\" value_type=\"0\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("n18_", 10)).append("\" res_name=\"").append(resList("n18_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"336,442\" res_position_relative=\"336,442\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(pct).append("\" res_name=\"").append(pct).append("\" ambient_mode=\"0\" res_position=\"336,442\" res_position_relative=\"336,442\" />\n");
        // AOD top date
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("awk_", 7)).append("\" res_name=\"").append(resList("awk_", 7)).append("\" ambient_mode=\"1\" res_position=\"154,35\" res_position_relative=\"154,35\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("amon_", 12)).append("\" res_name=\"").append(resList("amon_", 12)).append("\" ambient_mode=\"1\" res_position=\"202,35\" res_position_relative=\"202,35\" value_type=\"51\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aSlash).append("\" res_name=\"").append(aSlash).append("\" ambient_mode=\"1\" res_position=\"226,35\" res_position_relative=\"226,35\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"234,35\" res_position_relative=\"234,35\" value_type=\"70\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("add_", 10)).append("\" res_name=\"").append(resList("add_", 10)).append("\" ambient_mode=\"1\" res_position=\"245,35\" res_position_relative=\"245,35\" value_type=\"71\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // TIME: Giant stacked HH / MM (Active solid white + dark halo, AOD hollow orange outline; NO seconds)
        int ti = 0;
        sb.append("  <element label=\"TIME\" index=\"2\">\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("fd_", 10)).append("\" res_name=\"").append(resList("fd_", 10)).append("\" ambient_mode=\"0\" res_position=\"50,72\" res_position_relative=\"50,72\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("fd_", 10)).append("\" res_name=\"").append(resList("fd_", 10)).append("\" ambient_mode=\"0\" res_position=\"212,72\" res_position_relative=\"212,72\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("fd_", 10)).append("\" res_name=\"").append(resList("fd_", 10)).append("\" ambient_mode=\"0\" res_position=\"50,254\" res_position_relative=\"50,254\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("fd_", 10)).append("\" res_name=\"").append(resList("fd_", 10)).append("\" ambient_mode=\"0\" res_position=\"212,254\" res_position_relative=\"212,254\" value_type=\"62\" unused_data_type=\"0\" />\n");
        // AOD hollow outline HH / MM
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"50,72\" res_position_relative=\"50,72\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"212,72\" res_position_relative=\"212,72\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"50,254\" res_position_relative=\"50,254\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"212,254\" res_position_relative=\"212,254\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // 7 fixed WIDGET jumps
        sb.append("  <element label=\"WIDGET\" index=\"3\">\n");
        sb.append(widgetFixed(0, 48, 22, 128, 38, 28, hit));   // 日期 -> 闹钟
        sb.append(widgetFixed(1, 182, 22, 46, 38, 18, hit));   // 未读消息
        sb.append(widgetFixed(2, 260, 22, 102, 38, 21, hit));  // 天气
        sb.append(widgetFixed(3, 50, 72, 310, 354, 30, hit));  // 时钟 -> 计时器
        sb.append(widgetFixed(4, 46, 434, 100, 38, 11, hit));  // 心率
        sb.append(widgetFixed(5, 148, 434, 114, 38, 10, hit)); // 步数
        sb.append(widgetFixed(6, 264, 434, 100, 38, 33, hit)); // 电量栏 -> 活动记录
        sb.append("  </element>\n</watchface>\n");

        writeText(new File(projDir, "watchface/watch_face_config.xml"), sb.toString());
        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
