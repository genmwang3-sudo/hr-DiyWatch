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

public class ActivityDigitalGenerator {
    static final int W = 410;
    static final int H = 502;
    static final int CX = W / 2;

    // Classic Apple Activity Digital palette
    static final Color PURE_BLACK = Color.BLACK;
    static final Color PURE_WHITE = new Color(0xFF, 0xFF, 0xFF);
    static final Color MUTED_GRAY = new Color(0xA4, 0xA8, 0xB0);

    static final Color RING_RED = new Color(0xFA, 0x20, 0x57);
    static final Color RING_RED_BG = new Color(0x36, 0x09, 0x15);
    static final Color RING_GREEN = new Color(0xA6, 0xFA, 0x1E);
    static final Color RING_GREEN_BG = new Color(0x1F, 0x2F, 0x07);
    static final Color RING_BLUE = new Color(0x1A, 0xE0, 0xFF);
    static final Color RING_BLUE_BG = new Color(0x06, 0x2D, 0x35);

    static final Color AOD_WHITE = new Color(0xC6, 0xCA, 0xD2);

    static final int RING_CX = 138;
    static final int RING_CY = 296;
    static final int RING_RECT_X = 24;
    static final int RING_RECT_Y = 182;
    static final int RING_RECT_SZ = 228; // center = (114,114) -> screen (138,296)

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

    static void drawRunningPerson(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx + 2.5f * s, cy - 15.5f * s, 7.2f * s, 7.2f * s));
        g.setStroke(new BasicStroke(4.2f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx + 3.0f * s, cy - 6.5f * s, cx - 2.5f * s, cy + 3.0f * s));
        g.draw(new Line2D.Double(cx + 2.2f * s, cy - 5.0f * s, cx + 8.5f * s, cy - 1.0f * s));
        g.draw(new Line2D.Double(cx + 8.5f * s, cy - 1.0f * s, cx + 11.5f * s, cy - 4.5f * s));
        g.draw(new Line2D.Double(cx + 2.0f * s, cy - 5.0f * s, cx - 6.5f * s, cy - 6.0f * s));
        g.draw(new Line2D.Double(cx - 6.5f * s, cy - 6.0f * s, cx - 10.5f * s, cy - 1.5f * s));
        g.draw(new Line2D.Double(cx - 2.5f * s, cy + 3.0f * s, cx + 4.5f * s, cy + 7.5f * s));
        g.draw(new Line2D.Double(cx + 4.5f * s, cy + 7.5f * s, cx + 2.5f * s, cy + 16.0f * s));
        g.draw(new Line2D.Double(cx - 2.5f * s, cy + 3.0f * s, cx - 7.5f * s, cy + 10.0f * s));
        g.draw(new Line2D.Double(cx - 7.5f * s, cy + 10.0f * s, cx - 13.5f * s, cy + 11.5f * s));
    }

    static BufferedImage renderBpmLabel() {
        BufferedImage img = blank(126, 30, true);
        Graphics2D g = g2(img);
        Font fBpm = fontNumSemi.deriveFont(Font.PLAIN, 22f);
        Font fNow = fontCnReg.deriveFont(Font.PLAIN, 20f);
        g.setFont(fBpm);
        g.setColor(PURE_WHITE);
        FontMetrics fm1 = g.getFontMetrics();
        float y = 15f + (fm1.getAscent() - fm1.getDescent()) / 2f;
        g.drawString("BPM", 2, y);
        g.setFont(fNow);
        g.setColor(MUTED_GRAY);
        FontMetrics fm2 = g.getFontMetrics();
        float y2 = 15f + (fm2.getAscent() - fm2.getDescent()) / 2f;
        g.drawString("现在", 58, y2);
        g.dispose();
        return img;
    }

    static BufferedImage renderActiveBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // Top-right neon green workout runner
        drawRunningPerson(g, 336, 56, 1.05f, RING_GREEN);

        // 3 concentric activity ring dark tracks (outer r=96, mid r=68, inner r=40, lw=24)
        g.setStroke(new BasicStroke(24.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(RING_RED_BG);
        g.draw(new Ellipse2D.Double(RING_CX - 96, RING_CY - 96, 192, 192));
        g.setColor(RING_GREEN_BG);
        g.draw(new Ellipse2D.Double(RING_CX - 68, RING_CY - 68, 136, 136));
        g.setColor(RING_BLUE_BG);
        g.draw(new Ellipse2D.Double(RING_CX - 40, RING_CY - 40, 80, 80));

        g.dispose();
        return img;
    }

    static BufferedImage renderAodBackground() {
        BufferedImage img = blank(W, H, false);
        Graphics2D g = g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, W, H);

        // Subtle thin dim ring outlines for ambient glance
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0x4A, 0x12, 0x20));
        g.draw(new Ellipse2D.Double(CX - 54, 290 - 54, 108, 108));
        g.setColor(new Color(0x2F, 0x46, 0x0C));
        g.draw(new Ellipse2D.Double(CX - 42, 290 - 42, 84, 84));
        g.setColor(new Color(0x0A, 0x3D, 0x46));
        g.draw(new Ellipse2D.Double(CX - 30, 290 - 30, 60, 60));

        g.dispose();
        return img;
    }

    static BufferedImage renderPreviewActive(BufferedImage bg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(bg, 0, 0, null);

        // Top-left: 周六 / 26
        drawCenteredText(g, "周六", fontCnBold.deriveFont(Font.BOLD, 19f), RING_RED, 68, 42);
        drawCenteredText(g, "26", fontNumBold.deriveFont(Font.BOLD, 25f), PURE_WHITE, 68, 74);

        // Top-center unread dot
        g.setColor(RING_RED);
        g.fill(new Ellipse2D.Double(199, 44, 12, 12));

        // Right-aligned HH:MM:SS
        drawCenteredText(g, "15:56:57", fontNumBold.deriveFont(Font.BOLD, 56f), PURE_WHITE, 250, 136);

        // Concentric active progress arcs (round caps)
        g.setStroke(new BasicStroke(24.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(RING_RED);
        g.draw(new Arc2D.Double(RING_CX - 96, RING_CY - 96, 192, 192, 90, -255, Arc2D.OPEN));
        g.setColor(RING_GREEN);
        g.draw(new Arc2D.Double(RING_CX - 68, RING_CY - 68, 136, 136, 90, -220, Arc2D.OPEN));
        g.setColor(RING_BLUE);
        g.draw(new Arc2D.Double(RING_CX - 40, RING_CY - 40, 80, 80, 90, -210, Arc2D.OPEN));

        // Right 3 stacked activity numbers
        Font nFont = fontNumBold.deriveFont(Font.BOLD, 52f);
        g.setFont(nFont);
        FontMetrics fm = g.getFontMetrics();
        g.setColor(RING_RED);
        g.drawString("357", 374 - fm.stringWidth("357"), 252);
        g.setColor(RING_GREEN);
        g.drawString("21", 374 - fm.stringWidth("21"), 316);
        g.setColor(RING_BLUE);
        g.drawString("7", 374 - fm.stringWidth("7"), 380);

        // Bottom heart rate: 87 BPM 现在
        drawCenteredText(g, "87", fontNumSemi.deriveFont(Font.PLAIN, 23f), PURE_WHITE, 162, 449);
        g.drawImage(renderBpmLabel(), 188, 434, null);

        g.dispose();
        return p;
    }

    static BufferedImage renderPreviewAod(BufferedImage aodBg) {
        BufferedImage p = blank(W, H, false);
        Graphics2D g = g2(p);
        g.drawImage(aodBg, 0, 0, null);
        drawCenteredText(g, "15:56", fontNumBold.deriveFont(Font.BOLD, 74f), AOD_WHITE, CX, 176);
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
        BufferedImage aodBg = renderAodBackground();
        String aodBgName = saveRes("bg_aod", aodBg);

        // Weekday (52, Mon..Sun) + Date (17)
        Font wkFont = fontCnBold.deriveFont(Font.BOLD, 19f);
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        for (int i = 0; i < 7; i++) saveRes("wk_" + i, renderTextSprite(weeks[i], wkFont, RING_RED, 52, 24));
        Font dtFont = fontNumBold.deriveFont(Font.BOLD, 25f);
        for (int i = 0; i < 10; i++) saveRes("dt_" + i, renderTextSprite(String.valueOf(i), dtFont, PURE_WHITE, 16, 28));

        // Unread dot (72)
        String msg0 = saveRes("msg_0", blank(14, 14, true));
        BufferedImage m1 = blank(14, 14, true);
        Graphics2D mg = g2(m1);
        mg.setColor(RING_RED);
        mg.fill(new Ellipse2D.Double(1, 1, 12, 12));
        mg.dispose();
        String msg1 = saveRes("msg_1", m1);

        // Active HH:MM:SS (33x60, colon 16x60)
        Font tFont = fontNumBold.deriveFont(Font.BOLD, 56f);
        for (int i = 0; i < 10; i++) saveRes("tm_" + i, renderTextSprite(String.valueOf(i), tFont, PURE_WHITE, 33, 60));
        String tmColon = saveRes("tm_colon", renderTextSprite(":", tFont, PURE_WHITE, 16, 60));

        // AOD HH:MM (46x82, colon 18x82)
        Font aFont = fontNumBold.deriveFont(Font.BOLD, 74f);
        for (int i = 0; i < 10; i++) saveRes("at_" + i, renderTextSprite(String.valueOf(i), aFont, AOD_WHITE, 46, 82));
        String atColon = saveRes("at_colon", renderTextSprite(":", aFont, AOD_WHITE, 18, 82));

        // Right 3 stacked activity digits (52px bold, 30x56)
        Font actFont = fontNumBold.deriveFont(Font.BOLD, 52f);
        for (int i = 0; i < 10; i++) saveRes("ar_" + i, renderTextSprite(String.valueOf(i), actFont, RING_RED, 30, 56));
        for (int i = 0; i < 10; i++) saveRes("ag_" + i, renderTextSprite(String.valueOf(i), actFont, RING_GREEN, 30, 56));
        for (int i = 0; i < 10; i++) saveRes("ab_" + i, renderTextSprite(String.valueOf(i), actFont, RING_BLUE, 30, 56));

        // Bottom heart rate (23px semi) + BPM 现在
        Font hrFont = fontNumSemi.deriveFont(Font.PLAIN, 23f);
        for (int i = 0; i < 10; i++) saveRes("hr_" + i, renderTextSprite(String.valueOf(i), hrFont, PURE_WHITE, 14, 30));
        String hrDef = saveRes("hr_def", renderTextSprite("-", hrFont, PURE_WHITE, 14, 30));
        String bpmLabel = saveRes("bpm_lbl", renderBpmLabel());

        String hit = saveRes("hit", blank(32, 32, true));

        BufferedImage prevActive = renderPreviewActive(activeBg);
        BufferedImage prevAod = renderPreviewAod(aodBg);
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
            "  <title>Activity Digital</title>\n" +
            "  <title-cn>健身记录数字</title-cn>\n" +
            "  <author>Meraki</author>\n" +
            "  <designer>Meraki</designer>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <version>1.1.0</version>\n" +
            "  <briefInfo>复刻经典健身记录数字三环表盘（含AOD息屏与全区点击跳转），适配荣耀手表 Fit 6 方屏。</briefInfo>\n" +
            "  <font>Default</font>\n" +
            "  <font-cn>默认</font-cn>\n" +
            "</HnTheme>\n";
        writeText(new File(projDir, "description.xml"), descXml);

        String infoXml =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
            "<HnTheme>\n" +
            "  <title>Activity Digital</title>\n" +
            "  <title-cn>健身记录数字</title-cn>\n" +
            "  <version>1.1.0</version>\n" +
            "  <screen>HNHD07</screen>\n" +
            "  <extra>{\"zh-cn\":{\"title\":\"健身记录数字\"},\"en\":{\"title\":\"Activity Digital\"}}</extra>\n" +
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
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("wk_", 7)).append("\" res_name=\"").append(resList("wk_", 7)).append("\" ambient_mode=\"0\" res_position=\"42,30\" res_position_relative=\"42,30\" value_type=\"52\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("dt_", 10)).append("\" res_name=\"").append(resList("dt_", 10)).append("\" ambient_mode=\"0\" res_align=\"CENTER\" res_position=\"68,74\" res_position_relative=\"68,74\" value_type=\"17\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(msg0).append(",").append(msg1).append("\" res_name=\"").append(msg0).append(",").append(msg1).append("\" ambient_mode=\"0\" res_position=\"198,43\" res_position_relative=\"198,43\" value_type=\"72\" unused_data_type=\"0\" />\n");
        // 3 concentric activity rings: Calories (158), Mod-High (160), Stand (159)
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"").append(RING_RECT_X).append(",").append(RING_RECT_Y).append(",").append(RING_RECT_SZ).append(",").append(RING_RECT_SZ).append("\" rect_relative=\"").append(RING_RECT_X).append(",").append(RING_RECT_Y).append(",").append(RING_RECT_SZ).append(",").append(RING_RECT_SZ).append("\" center_point=\"114,114\" center_point_relative=\"114,114\" radius=\"96\" line_width=\"24\" start_angle=\"0\" end_angle=\"360\" value_type=\"158\" unused_data_type=\"0\" arc_color=\"#FFFA2057\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"").append(RING_RECT_X).append(",").append(RING_RECT_Y).append(",").append(RING_RECT_SZ).append(",").append(RING_RECT_SZ).append("\" rect_relative=\"").append(RING_RECT_X).append(",").append(RING_RECT_Y).append(",").append(RING_RECT_SZ).append(",").append(RING_RECT_SZ).append("\" center_point=\"114,114\" center_point_relative=\"114,114\" radius=\"68\" line_width=\"24\" start_angle=\"0\" end_angle=\"360\" value_type=\"160\" unused_data_type=\"0\" arc_color=\"#FFA6FA1E\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"ARC_RES\" ambient_mode=\"0\" res_name=\"\" cap_type=\"round\" has_cap_type=\"1\" res_secondary=\"\" rect=\"").append(RING_RECT_X).append(",").append(RING_RECT_Y).append(",").append(RING_RECT_SZ).append(",").append(RING_RECT_SZ).append("\" rect_relative=\"").append(RING_RECT_X).append(",").append(RING_RECT_Y).append(",").append(RING_RECT_SZ).append(",").append(RING_RECT_SZ).append("\" center_point=\"114,114\" center_point_relative=\"114,114\" radius=\"40\" line_width=\"24\" start_angle=\"0\" end_angle=\"360\" value_type=\"159\" unused_data_type=\"0\" arc_color=\"#FF1AE0FF\" />\n");
        // Right 3 stacked activity values
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("ar_", 10)).append("\" res_name=\"").append(resList("ar_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"374,204\" res_position_relative=\"374,204\" value_type=\"1\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("ag_", 10)).append("\" res_name=\"").append(resList("ag_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"374,268\" res_position_relative=\"374,268\" value_type=\"3\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("ab_", 10)).append("\" res_name=\"").append(resList("ab_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"374,332\" res_position_relative=\"374,332\" value_type=\"15\" unused_data_type=\"0\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        // Bottom heart rate (2) + BPM 现在
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList("hr_", 10)).append("\" res_name=\"").append(resList("hr_", 10)).append("\" ambient_mode=\"0\" res_align=\"RIGHT\" res_position=\"182,434\" res_position_relative=\"182,434\" value_type=\"2\" unused_data_type=\"0\" res_default=\"").append(hrDef).append("\" x_offset=\"0\" y_offset=\"0\" float_data=\"0\" />\n");
        sb.append("    <layer index=\"").append(di++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(bpmLabel).append("\" res_name=\"").append(bpmLabel).append("\" ambient_mode=\"0\" res_position=\"188,434\" res_position_relative=\"188,434\" />\n");
        sb.append("  </element>\n");

        // TIME (Active HH:MM:SS + AOD HH:MM, NO seconds in AOD)
        int ti = 0;
        sb.append("  <element label=\"TIME\" index=\"2\">\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("tm_", 10)).append("\" res_name=\"").append(resList("tm_", 10)).append("\" ambient_mode=\"0\" res_position=\"130,106\" res_position_relative=\"130,106\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("tm_", 10)).append("\" res_name=\"").append(resList("tm_", 10)).append("\" ambient_mode=\"0\" res_position=\"164,106\" res_position_relative=\"164,106\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(tmColon).append("\" res_name=\"").append(tmColon).append("\" ambient_mode=\"0\" res_position=\"198,106\" res_position_relative=\"198,106\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("tm_", 10)).append("\" res_name=\"").append(resList("tm_", 10)).append("\" ambient_mode=\"0\" res_position=\"216,106\" res_position_relative=\"216,106\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("tm_", 10)).append("\" res_name=\"").append(resList("tm_", 10)).append("\" ambient_mode=\"0\" res_position=\"250,106\" res_position_relative=\"250,106\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(tmColon).append("\" res_name=\"").append(tmColon).append("\" ambient_mode=\"0\" res_position=\"284,106\" res_position_relative=\"284,106\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("tm_", 10)).append("\" res_name=\"").append(resList("tm_", 10)).append("\" ambient_mode=\"0\" res_position=\"302,106\" res_position_relative=\"302,106\" value_type=\"63\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("tm_", 10)).append("\" res_name=\"").append(resList("tm_", 10)).append("\" ambient_mode=\"0\" res_position=\"336,106\" res_position_relative=\"336,106\" value_type=\"64\" unused_data_type=\"0\" />\n");
        // AOD HH:MM
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"104,135\" res_position_relative=\"104,135\" value_type=\"59\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"150,135\" res_position_relative=\"150,135\" value_type=\"60\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(atColon).append("\" res_name=\"").append(atColon).append("\" ambient_mode=\"1\" res_position=\"196,135\" res_position_relative=\"196,135\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"214,135\" res_position_relative=\"214,135\" value_type=\"61\" unused_data_type=\"0\" />\n");
        sb.append("    <layer index=\"").append(ti++).append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList("at_", 10)).append("\" res_name=\"").append(resList("at_", 10)).append("\" ambient_mode=\"1\" res_position=\"260,135\" res_position_relative=\"260,135\" value_type=\"62\" unused_data_type=\"0\" />\n");
        sb.append("  </element>\n");

        // 8 fixed click-to-jump WIDGET containers
        sb.append("  <element label=\"WIDGET\" index=\"3\">\n");
        sb.append(widgetFixed(0, 175, 24, 60, 56, 18, hit));   // 消息
        sb.append(widgetFixed(1, 296, 26, 84, 64, 26, hit));   // 锻炼
        sb.append(widgetFixed(2, 126, 100, 248, 72, 28, hit)); // 时间 -> 闹钟
        sb.append(widgetFixed(3, 28, 188, 220, 216, 33, hit)); // 三环 -> 活动记录
        sb.append(widgetFixed(4, 264, 198, 118, 62, 12, hit)); // 红数 -> 卡路里
        sb.append(widgetFixed(5, 264, 262, 118, 62, 13, hit)); // 绿数 -> 中高强度
        sb.append(widgetFixed(6, 264, 326, 118, 62, 15, hit)); // 蓝数 -> 站立
        sb.append(widgetFixed(7, 116, 428, 188, 46, 11, hit)); // 心率
        sb.append("  </element>\n</watchface>\n");

        writeText(new File(projDir, "watchface/watch_face_config.xml"), sb.toString());
        System.out.println("Generated " + (nextResId - 1) + " PNG assets into " + resDir.getAbsolutePath());
    }
}
