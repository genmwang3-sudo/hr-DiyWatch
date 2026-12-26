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

public class NikeGlobeGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2; // 205
    static final int CY = H / 2; // 251

    static final Color PURE_BLACK = Color.BLACK;
    static final Color PURE_WHITE = new Color(0xFF, 0xFF, 0xFF);
    static final Color NIKE_RED = new Color(0xFA, 0x24, 0x24);
    static final Color NIKE_RED_DARK = new Color(0x4E, 0x0C, 0x0C);
    static final Color GLOBE_DIM = new Color(0x2F, 0x32, 0x3A);
    static final Color PILL_RED_DARK = new Color(0x8E, 0x16, 0x16);
    static final Color PILL_RED_TODAY = new Color(0xE8, 0x26, 0x26);
    static final Color AOD_WHITE = new Color(0xC8, 0xCC, 0xD4);
    static final Color AOD_RED = new Color(0x98, 0x1A, 0x1A);

    static final int GLOBE_R = 148;
    static final int GLOBE_BOX = 304;
    static final int GLOBE_X = CX - GLOBE_BOX / 2; // 53
    static final int GLOBE_Y = CY - GLOBE_BOX / 2; // 99
    static final double TILT_RAD = Math.toRadians(28.0); // North pole tilted forward toward viewer
    static final double ROLL_RAD = Math.toRadians(20.0); // Tilted toward upper-right like reference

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

    // 3D tilted sphere projection (returns screen x, y, and depth z where z>=0 is front hemisphere)
    static double[] projectSphere(double latDeg, double lonDeg, double cx, double cy, double r) {
        double lat = Math.toRadians(latDeg);
        double lon = Math.toRadians(lonDeg);
        double x = Math.cos(lat) * Math.sin(lon);
        double y = Math.sin(lat);
        double z = Math.cos(lat) * Math.cos(lon);

        // Rotate around X axis (tilt pole toward viewer)
        double y1 = y * Math.cos(TILT_RAD) - z * Math.sin(TILT_RAD);
        double z1 = y * Math.sin(TILT_RAD) + z * Math.cos(TILT_RAD);
        double x1 = x;

        // Rotate around Z axis (roll north pole toward upper-right)
        double x2 = x1 * Math.cos(ROLL_RAD) + y1 * Math.sin(ROLL_RAD);
        double y2 = -x1 * Math.sin(ROLL_RAD) + y1 * Math.cos(ROLL_RAD);
        return new double[]{cx + x2 * r, cy - y2 * r, z1};
    }

    static void drawGlobeWireframe(Graphics2D g, double cx, double cy, double r, float lineW) {
        g.setStroke(new BasicStroke(lineW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        // Outer rim
        g.draw(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));

        // 12 meridians (every 15 deg across 180 deg)
        for (int lon = -180; lon < 180; lon += 20) {
            GeneralPath p = new GeneralPath();
            boolean penDown = false;
            for (int lat = -90; lat <= 90; lat += 3) {
                double[] pt = projectSphere(lat, lon, cx, cy, r);
                if (pt[2] >= -0.02) {
                    if (!penDown) {
                        p.moveTo(pt[0], pt[1]);
                        penDown = true;
                    } else {
                        p.lineTo(pt[0], pt[1]);
                    }
                } else {
                    penDown = false;
                }
            }
            g.draw(p);
        }

        // Parallels (latitude rings)
        for (int lat = -75; lat <= 75; lat += 15) {
            GeneralPath p = new GeneralPath();
            boolean penDown = false;
            for (int lon = -180; lon <= 180; lon += 3) {
                double[] pt = projectSphere(lat, lon, cx, cy, r);
                if (pt[2] >= -0.02) {
                    if (!penDown) {
                        p.moveTo(pt[0], pt[1]);
                        penDown = true;
                    } else {
                        p.lineTo(pt[0], pt[1]);
                    }
                } else {
                    penDown = false;
                }
            }
            g.draw(p);
        }
    }

    // Stencil mask placed ON TOP of the rotating DATA_SECOND_RATIO ARC_RES sweep bands
    static BufferedImage renderGlobeMask() {
        BufferedImage img = blank(GLOBE_BOX, GLOBE_BOX, true);
        Graphics2D g = g2(img);
        double mc = GLOBE_BOX / 2.0; // 152
        // Opaque black disc covers the sweep bands everywhere except the wireframe slits
        g.setColor(PURE_BLACK);
        g.fill(new Ellipse2D.Double(mc - 151.5, mc - 151.5, 303.0, 303.0));

        // Punch transparent 3D globe wireframe windows
        g.setComposite(AlphaComposite.Clear);
        drawGlobeWireframe(g, mc, mc, GLOBE_R, 2.0f);
        g.dispose();
        return img;
    }

    // Bold athletic italic Nike-style digits (78x94)
    static BufferedImage renderNikeDigit(int d, Color color, boolean outlineOnly) {
        int w = 78, h = 94;
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        g.setColor(color);

        Font base = fontNumBold.deriveFont(Font.BOLD | Font.ITALIC, 92f);
        AffineTransform italic = AffineTransform.getShearInstance(-0.14, 0.0);
        Font f = base.deriveFont(italic);
        java.awt.font.GlyphVector gv = f.createGlyphVector(g.getFontRenderContext(), String.valueOf(d));
        Shape s = gv.getOutline();
        Rectangle2D b = s.getBounds2D();
        double tx = (w - b.getWidth()) / 2.0 - b.getX();
        double ty = (h - b.getHeight()) / 2.0 - b.getY();
        AffineTransform at = AffineTransform.getTranslateInstance(tx, ty);
        Shape centered = at.createTransformedShape(s);

        if (outlineOnly) {
            g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(centered);
        } else {
            g.fill(centered);
        }
        g.dispose();
        return img;
    }

    // Crisp vector Nike Swoosh (68x28)
    static BufferedImage renderSwoosh(Color color) {
        BufferedImage img = blank(68, 28, true);
        Graphics2D g = g2(img);
        g.setColor(color);
        GeneralPath p = new GeneralPath();
        p.moveTo(15, 6);
        p.curveTo(8, 13, 6, 21, 14, 24);
        p.curveTo(20, 26, 30, 22, 62, 6);
        p.curveTo(31, 16, 21, 17, 17, 14);
        p.curveTo(14, 12, 14, 9, 15, 6);
        p.closePath();
        g.fill(p);
        g.dispose();
        return img;
    }

    // Tiny red triple concentric activity icon (34x34)
    static void drawMiniRedRings(Graphics2D g, float cx, float cy) {
        g.setColor(NIKE_RED);
        g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(cx - 13, cy - 13, 26, 26, 90, -280, Arc2D.OPEN));
        g.draw(new Arc2D.Double(cx - 8.5f, cy - 8.5f, 17, 17, 90, -230, Arc2D.OPEN));
        g.draw(new Arc2D.Double(cx - 4, cy - 4, 8, 8, 90, -180, Arc2D.OPEN));
    }

    static BufferedImage renderActiveBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // 1. Dim 3D wireframe globe behind sweep bands
        g.setColor(GLOBE_DIM);
        drawGlobeWireframe(g, CX, CY, GLOBE_R, 1.5f);

        // 2. Top-left temperature curved red arc (center 205,251, r=196, clock 296..344)
        double rArc = 196.0;
        g.setColor(NIKE_RED_DARK);
        g.setStroke(new BasicStroke(8.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(CX - rArc, CY - rArc, rArc * 2, rArc * 2, 90 - 344, 344 - 296, Arc2D.OPEN));
        g.setColor(NIKE_RED);
        g.draw(new Arc2D.Double(CX - rArc, CY - rArc, rArc * 2, rArc * 2, 90 - 344, 36, Arc2D.OPEN));
        // Small white indicator dot near right end of temp arc
        double dotRad = Math.toRadians(344 - 90);
        g.setColor(PURE_WHITE);
        g.fill(new Ellipse2D.Double(CX + rArc * Math.cos(dotRad) - 4.0, CY + rArc * Math.sin(dotRad) - 4.0, 8.0, 8.0));

        // 3. Top-right 3-day tilted red pill backing (yesterday | today | tomorrow)
        AffineTransform old = g.getTransform();
        g.translate(310, 86);
        g.rotate(Math.toRadians(22));
        g.setColor(PILL_RED_DARK);
        g.fill(new RoundRectangle2D.Float(-52, -13, 32, 26, 8, 8));
        g.fill(new RoundRectangle2D.Float(20, -13, 32, 26, 8, 8));
        g.setColor(PILL_RED_TODAY);
        g.fill(new RoundRectangle2D.Float(-16, -13, 32, 26, 8, 8));
        g.setTransform(old);

        // 4. Bottom-left battery dark red track arc (exact match to ARC_RES 196..238)
        g.setColor(NIKE_RED_DARK);
        g.setStroke(new BasicStroke(9.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(CX - rArc, CY - rArc, rArc * 2, rArc * 2, 90 - 238, 238 - 196, Arc2D.OPEN));

        // 5. Bottom-right separator dots & mini red triple-ring icon
        g.setColor(NIKE_RED);
        g.fill(new Ellipse2D.Double(276, 444, 4, 4));
        g.fill(new Ellipse2D.Double(310, 444, 4, 4));
        drawMiniRedRings(g, 352, 446);

        g.dispose();
        return img;
    }

    static BufferedImage renderPreviewActive(BufferedImage bg, BufferedImage globeMask, BufferedImage swoosh) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Simulated rotating sweep at 15 seconds (90° sector from 12 o'clock to 3 o'clock)
        g.setColor(PURE_WHITE);
        g.setStroke(new BasicStroke(76.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.draw(new Arc2D.Double(CX - 112, CY - 112, 224, 224, 90, -90, Arc2D.OPEN));
        g.setStroke(new BasicStroke(68.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.draw(new Arc2D.Double(CX - 42, CY - 42, 84, 84, 90, -90, Arc2D.OPEN));
        // Punch through globe mask so ONLY 3D wireframe lines glow white in that sector!
        g.drawImage(globeMask, GLOBE_X, GLOBE_Y, null);

        // Re-draw top-left temp arc dot? No, arc is outside r=152 so unaffected.
        // Top-left Temp: 7° / 0 / 1
        drawCenteredText(g, "7°", fontNumSemi.deriveFont(Font.PLAIN, 23f), PURE_WHITE, 82, 54);
        drawCenteredText(g, "0", fontNumSemi.deriveFont(Font.PLAIN, 14f), NIKE_RED, 28, 152);
        drawCenteredText(g, "1", fontNumSemi.deriveFont(Font.PLAIN, 14f), NIKE_RED, 166, 48);

        // Top-center unread red dot
        g.setColor(NIKE_RED);
        g.fill(new Ellipse2D.Double(199, 44, 12, 12));

        // Top-right weekday + yesterday/today/tomorrow
        drawCenteredText(g, "周六", fontCnBold.deriveFont(Font.BOLD, 21f), PURE_WHITE, 326, 46);
        drawCenteredText(g, "25", fontNumSemi.deriveFont(Font.PLAIN, 14f), new Color(0xF5, 0xD0, 0xD0), 275, 76);
        drawCenteredText(g, "26", fontNumBold.deriveFont(Font.BOLD, 15f), PURE_WHITE, 310, 86);
        drawCenteredText(g, "27", fontNumSemi.deriveFont(Font.PLAIN, 14f), new Color(0xF5, 0xD0, 0xD0), 344, 98);

        // Center athletic italic stacked Nike time: 15 / 56 + Red Swoosh
        g.drawImage(renderNikeDigit(1, PURE_WHITE, false), 128, 140, null);
        g.drawImage(renderNikeDigit(5, PURE_WHITE, false), 208, 140, null);
        g.drawImage(renderNikeDigit(5, PURE_WHITE, false), 120, 240, null);
        g.drawImage(renderNikeDigit(6, PURE_WHITE, false), 200, 240, null);
        g.drawImage(swoosh, CX - 34, 344, null);

        // Bottom-left battery arc (76%)
        double rArc = 196.0;
        g.setColor(NIKE_RED);
        g.setStroke(new BasicStroke(9.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(CX - rArc, CY - rArc, rArc * 2, rArc * 2, 90 - 238, 32, Arc2D.OPEN));
        drawCenteredText(g, "76%", fontNumSemi.deriveFont(Font.PLAIN, 23f), PURE_WHITE, 82, 454);

        // Bottom-right red activity stats
        Font sf = fontNumSemi.deriveFont(Font.PLAIN, 17f);
        drawCenteredText(g, "357", sf, NIKE_RED, 254, 446);
        drawCenteredText(g, "21", sf, NIKE_RED, 294, 446);
        drawCenteredText(g, "7", sf, NIKE_RED, 324, 446);

        g.dispose();
        return p;
    }

    static BufferedImage renderPreviewAod(BufferedImage aodSwoosh) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);
        g.drawImage(renderNikeDigit(1, AOD_WHITE, true), 128, 134, null);
        g.drawImage(renderNikeDigit(5, AOD_WHITE, true), 208, 134, null);
        g.drawImage(renderNikeDigit(5, AOD_WHITE, true), 120, 238, null);
        g.drawImage(renderNikeDigit(6, AOD_WHITE, true), 200, 238, null);
        g.drawImage(aodSwoosh, CX - 34, 348, null);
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

        BufferedImage activeBg = renderActiveBackground();
        String bgName = saveRes("bg", activeBg);
        String aodBgName = saveRes("bg_aod", blank(W, H, false));
        BufferedImage globeMask = renderGlobeMask();
        String globeMaskName = saveRes("globe_mask", globeMask);
        BufferedImage swoosh = renderSwoosh(NIKE_RED);
        String swooshName = saveRes("swoosh", swoosh);
        BufferedImage aodSwoosh = renderSwoosh(AOD_RED);
        String aodSwooshName = saveRes("aod_swoosh", aodSwoosh);

        // Athletic italic digits (Active solid white + AOD outline)
        for (int i = 0; i < 10; i++) saveRes("nd_" + i, renderNikeDigit(i, PURE_WHITE, false));
        for (int i = 0; i < 10; i++) saveRes("ad_" + i, renderNikeDigit(i, AOD_WHITE, true));

        // Top-left temp / battery white digits (23px)
        Font w23 = fontNumSemi.deriveFont(Font.PLAIN, 23f);
        for (int i = 0; i < 10; i++) saveRes("w23_" + i, renderTextSprite(String.valueOf(i), w23, PURE_WHITE, 14, 28));
        String w23Minus = saveRes("w23_minus", renderTextSprite("-", w23, PURE_WHITE, 9, 28));
        String w23Def = saveRes("w23_def", renderTextSprite("-", w23, PURE_WHITE, 12, 28));
        String degChar = saveRes("deg", renderTextSprite("°", w23, PURE_WHITE, 12, 28));
        String pctChar = saveRes("pct", renderTextSprite("%", w23, PURE_WHITE, 20, 28));

        // Temp min/max tiny red digits (14px)
        Font r14 = fontNumSemi.deriveFont(Font.PLAIN, 14f);
        for (int i = 0; i < 10; i++) saveRes("r14_" + i, renderTextSprite(String.valueOf(i), r14, NIKE_RED, 9, 18));
        String r14Minus = saveRes("r14_minus", renderTextSprite("-", r14, NIKE_RED, 7, 18));

        // Top-center unread dot (72)
        String msg0 = saveRes("msg_0", blank(14, 14, true));
        BufferedImage m1 = blank(14, 14, true);
        Graphics2D mg = g2(m1);
        mg.setColor(NIKE_RED);
        mg.fill(new Ellipse2D.Double(1, 1, 12, 12));
        mg.dispose();
        String msg1 = saveRes("msg_1", m1);

        // Top-right weekday (52, Mon..Sun) + yesterday/today/tomorrow date digits
        Font wkFont = fontCnBold.deriveFont(Font.BOLD, 21f);
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        for (int i = 0; i < 7; i++) saveRes("wk_" + i, renderTextSprite(weeks[i], wkFont, PURE_WHITE, 56, 26));
        Font dyFont = fontNumSemi.deriveFont(Font.PLAIN, 14f);
        for (int i = 0; i < 10; i++) saveRes("dy_" + i, renderTextSprite(String.valueOf(i), dyFont, new Color(0xF5, 0xD0, 0xD0), 9, 18));
        Font dtFont = fontNumBold.deriveFont(Font.BOLD, 15f);
        for (int i = 0; i < 10; i++) saveRes("dt_" + i, renderTextSprite(String.valueOf(i), dtFont, PURE_WHITE, 10, 19));

        // Bottom-right red activity digits (17px)
        Font a17 = fontNumSemi.deriveFont(Font.PLAIN, 17f);
        for (int i = 0; i < 10; i++) saveRes("a17_" + i, renderTextSprite(String.valueOf(i), a17, NIKE_RED, 11, 22));

        String hit = saveRes("hit", blank(32, 32, true));

        BufferedImage prevActive = renderPreviewActive(activeBg, globeMask, swoosh);
        BufferedImage prevAod = renderPreviewAod(aodSwoosh);
        System.out.printf(Locale.ROOT, "AOD non-black pixel ratio: %.2f%% (limit < 10%%)%n", calcNonBlackRatio(prevAod));

        savePngScaled(prevActive, 226, 276, new File(previewDir, "res.png"));
        saveJpeg(prevActive, 820, 1004, new File(previewDir, "cover.jpg"), 0.86f);
        saveJpeg(prevActive, 328, 402, new File(previewDir, "icon.jpg"), 0.86f);
        saveJpeg(prevAod, 820, 1004, new File(previewDir, "aod.jpg"), 0.86f);
        if (verifyActiveOut != null) { verifyActiveOut.getParentFile().mkdirs(); ImageIO.write(prevActive, "PNG", verifyActiveOut); }
        if (verifyAodOut != null) { verifyAodOut.getParentFile().mkdirs(); ImageIO.write(prevAod, "PNG", verifyAodOut); }

        String descXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Nike Globe Red</title>\n" +
            "  <title-cn>动感地球红</title-cn>\n" +
            "  <author>Meraki</author>\n" +
            "  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <version>1.0.0</version>\n" +
            "  <briefInfo>3D 经纬线地球随秒针实时动态扫光，搭运动斜体大字、红黑配色、电量弧与细线 AOD 息屏显示。</briefInfo>\n" +
            "  <font>Default</font>\n" +
            "  <font-cn>默认</font-cn>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "description.xml"), descXml);

        String infoXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Nike Globe Red</title>\n" +
            "  <title-cn>动感地球红</title-cn>\n" +
            "  <version>1.0.0</version>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"动感地球红\"},\"en\":{\"title\":\"Nike Globe Red\"}}</extra>\n" +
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
        // Dynamic 3D Globe sweep: SINGLE ARC_RES driven by DATA_SECOND_RATIO (154) + wireframe stencil mask
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"square\" has_cap_type=\"0\" res_secondary=\"\" rect=\"").append(GLOBE_X).append(",").append(GLOBE_Y).append(",").append(GLOBE_BOX).append(",").append(GLOBE_BOX).append("\" rect_relative=\"").append(GLOBE_X).append(",").append(GLOBE_Y).append(",").append(GLOBE_BOX).append(",").append(GLOBE_BOX).append("\" center_point=\"152,152\" center_point_relative=\"152,152\" radius=\"76\" line_width=\"148\" start_angle=\"0\" end_angle=\"360\" value_type=\"154\" unused_data_type=\"0\" arc_color=\"#FFFFFFFF\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(globeMaskName).append("\" res_name=\"").append(globeMaskName).append("\" ambient_mode=\"0\" res_position=\"").append(GLOBE_X).append(",").append(GLOBE_Y).append("\" res_position_relative=\"").append(GLOBE_X).append(",").append(GLOBE_Y).append("\" />\n");
        // Red swoosh on top of globe mask (Active + AOD)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(swooshName).append("\" res_name=\"").append(swooshName).append("\" ambient_mode=\"0\" res_position=\"").append(CX - 34).append(",344\" res_position_relative=\"").append(CX - 34).append(",344\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(aodSwooshName).append("\" res_name=\"").append(aodSwooshName).append("\" ambient_mode=\"1\" res_position=\"").append(CX - 34).append(",348\" res_position_relative=\"").append(CX - 34).append(",348\" />\n");
        // Top-left temp (4) + deg + min (21) + max (20)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("w23_", 10)).append("\" res_name=\"").append(resList("w23_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"88,40\" res_position_relative=\"88,40\" value_type=\"4\" unused_data_type=\"0\" res_sign=\"").append(w23Minus).append("\" res_default=\"").append(w23Def).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(degChar).append("\" res_name=\"").append(degChar).append("\" ambient_mode=\"0\" res_position=\"89,40\" res_position_relative=\"89,40\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("r14_", 10)).append("\" res_name=\"").append(resList("r14_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"28,143\" res_position_relative=\"28,143\" value_type=\"21\" unused_data_type=\"0\" res_sign=\"").append(r14Minus).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("r14_", 10)).append("\" res_name=\"").append(resList("r14_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"166,39\" res_position_relative=\"166,39\" value_type=\"20\" unused_data_type=\"0\" res_sign=\"").append(r14Minus).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Top-center unread dot (72)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(msg0).append(",").append(msg1).append("\" res_name=\"").append(msg0).append(",").append(msg1).append("\" ambient_mode=\"0\" res_position=\"198,43\" res_position_relative=\"198,43\" value_type=\"72\" unused_data_type=\"0\" />\n");
        // Top-right weekday (52) + yesterday (30) / today (17) / tomorrow (31)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wk_", 7)).append("\" res_name=\"").append(resList("wk_", 7)).append("\" ambient_mode=\"0\" res_position=\"298,33\" res_position_relative=\"298,33\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("dy_", 10)).append("\" res_name=\"").append(resList("dy_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"275,67\" res_position_relative=\"275,67\" value_type=\"30\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("dt_", 10)).append("\" res_name=\"").append(resList("dt_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"310,76\" res_position_relative=\"310,76\" value_type=\"17\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("dy_", 10)).append("\" res_name=\"").append(resList("dy_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"344,89\" res_position_relative=\"344,89\" value_type=\"31\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Bottom-left dynamic battery arc (163) + 76%
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"0,0,410,502\" rect_relative=\"0,0,410,502\" center_point=\"205,251\" center_point_relative=\"205,251\" radius=\"196\" line_width=\"9\" start_angle=\"196\" end_angle=\"238\" value_type=\"163\" unused_data_type=\"0\" arc_color=\"#FFFA2424\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("w23_", 10)).append("\" res_name=\"").append(resList("w23_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"88,440\" res_position_relative=\"88,440\" value_type=\"9\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(pctChar).append("\" res_name=\"").append(pctChar).append("\" ambient_mode=\"0\" res_position=\"89,440\" res_position_relative=\"89,440\" />\n");
        // Bottom-right red activity stats: Calories (1), Mod-High (3), Stand (15)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("a17_", 10)).append("\" res_name=\"").append(resList("a17_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"254,435\" res_position_relative=\"254,435\" value_type=\"1\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("a17_", 10)).append("\" res_name=\"").append(resList("a17_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"294,435\" res_position_relative=\"294,435\" value_type=\"3\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("a17_", 10)).append("\" res_name=\"").append(resList("a17_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"324,435\" res_position_relative=\"324,435\" value_type=\"15\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("  </element>\n");

        // TIME (drawn on top of globe mask & sweep!)
        int ti = 0;
        sb.append("  <element label=\"TIME\" index=\"2\">\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("nd_", 10)).append("\" res_name=\"").append(resList("nd_", 10)).append("\" ambient_mode=\"0\" res_position=\"128,140\" res_position_relative=\"128,140\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("nd_", 10)).append("\" res_name=\"").append(resList("nd_", 10)).append("\" ambient_mode=\"0\" res_position=\"208,140\" res_position_relative=\"208,140\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("nd_", 10)).append("\" res_name=\"").append(resList("nd_", 10)).append("\" ambient_mode=\"0\" res_position=\"120,240\" res_position_relative=\"120,240\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("nd_", 10)).append("\" res_name=\"").append(resList("nd_", 10)).append("\" ambient_mode=\"0\" res_position=\"200,240\" res_position_relative=\"200,240\" value_type=\"62\" unused_data_type=\"0\" />\n");
        // AOD outline italic HH / MM
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"128,134\" res_position_relative=\"128,134\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"208,134\" res_position_relative=\"208,134\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"120,238\" res_position_relative=\"120,238\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("ad_", 10)).append("\" res_name=\"").append(resList("ad_", 10)).append("\" ambient_mode=\"1\" res_position=\"200,238\" res_position_relative=\"200,238\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // 5 fixed click-to-jump WIDGET containers
        sb.append("  <element label=\"WIDGET\" index=\"3\">\n");
        sb.append(widgetFixed(0, 18, 22, 160, 145, 21, hit));   // 天气
        sb.append(widgetFixed(1, 178, 22, 54, 56, 18, hit));    // 消息
        sb.append(widgetFixed(2, 114, 136, 180, 198, 28, hit)); // 主时间 -> 闹钟
        sb.append(widgetFixed(3, 152, 334, 106, 48, 26, hit));  // Swoosh -> 锻炼
        sb.append(widgetFixed(4, 226, 420, 154, 52, 33, hit));  // 右下活动 -> 活动记录
        sb.append("  </element>\n</watchface>\n");

        writeText(new File(projDir, "watchface/watch_face_config.xml"), sb.toString());
        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
