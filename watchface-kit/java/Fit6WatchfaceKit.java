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
 * Reusable pure-JDK-17 watchface scaffolding kit for Honor Watch Fit 6
 * (Rio-B19G / RioV2, 410x502, screen code HNHD07).
 *
 * Includes soft typography loading (HONOR Sans CN + Calibri Bold rounded GlyphVector digits),
 * common vector micro-icons, automatic resource allocation, preview export, and guarded XML
 * emission enforcing known Fit 6 engine limits.
 */
public final class Fit6WatchfaceKit {
    public static final int W = 410;
    public static final int H = 502;
    public static final int CX = W / 2;
    public static final int CY = H / 2;
    public static final String SCREEN_CODE = "HNHD07";
    public static final int MAX_HAND_AREA = 51_455; // 1/4 of 410x502 (rhine_12)
    public static final int MAX_BIN_BYTES = 1_600_000;

    private static final Set<Integer> SECOND_VALUE_TYPES = Set.of(63, 64, 154, 244, 245, 246, 247);

    private Fit6WatchfaceKit() {}

    public static Graphics2D g2(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        return g;
    }

    public static BufferedImage blank(int w, int h, boolean alpha) {
        return new BufferedImage(w, h, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
    }

    /** Soft typography loader: prefers optional HONOR Sans CN static TTFs and Calibri Bold. */
    public static final class FontPack {
        public final Font numBold;
        public final Font numSemi;
        public final Font numLight;
        public final Font displayRound;
        public final Font cnBold;
        public final Font cnReg;
        public final Font cnLight;

        public FontPack(File fontDir, File extraFontDir) {
            File[] dirs = new File[]{extraFontDir, fontDir};
            this.numBold = loadOrFallback(dirs, new String[]{"HONORSansCN-Medium.ttf", "calibrib.ttf", "arialbd.ttf"}, Font.BOLD);
            this.numSemi = loadOrFallback(dirs, new String[]{"HONORSansCN-Regular.ttf", "calibri.ttf", "arial.ttf"}, Font.PLAIN);
            this.numLight = loadOrFallback(dirs, new String[]{"HONORSansCN-Light.ttf", "calibril.ttf", "segoeuil.ttf"}, Font.PLAIN);
            this.displayRound = loadOrFallback(dirs, new String[]{"calibrib.ttf", "HONORSansCN-Medium.ttf", "arialbd.ttf"}, Font.BOLD);
            this.cnBold = loadOrFallback(dirs, new String[]{"HONORSansCN-Medium.ttf", "calibrib.ttf", "msyhbd.ttc"}, Font.BOLD);
            this.cnReg = loadOrFallback(dirs, new String[]{"HONORSansCN-Regular.ttf", "calibri.ttf", "msyh.ttc"}, Font.PLAIN);
            this.cnLight = loadOrFallback(dirs, new String[]{"HONORSansCN-Light.ttf", "calibril.ttf", "msyhl.ttc"}, Font.PLAIN);
        }

        private static Font loadOrFallback(File[] dirs, String[] candidates, int fallbackStyle) {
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
    }

    public static void drawCenteredText(Graphics2D g, String text, Font font, Color color, float cx, float cy) {
        g.setFont(font);
        g.setColor(color);
        FontMetrics fm = g.getFontMetrics();
        float x = cx - fm.stringWidth(text) / 2f;
        float y = cy + (fm.getAscent() - fm.getDescent()) / 2f;
        g.drawString(text, x, y);
    }

    public static BufferedImage renderTextSprite(String text, Font font, Color color, int w, int h) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        drawCenteredText(g, text, font, color, w / 2f, h / 2f);
        g.dispose();
        return img;
    }

    /**
     * Sculpted rounded display digit built from real GlyphVector outlines, uniformly scaled
     * from reference glyph "0" height for consistent cap/baseline across 0..9.
     */
    public static BufferedImage renderRoundedDigit(
            Font baseFont, int d, int w, int h,
            float aspectX, float roundStroke,
            Color topColor, Color botColor, boolean hollowDouble) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        Font base = baseFont.deriveFont(Font.BOLD, 140f);
        java.awt.font.FontRenderContext frc = g.getFontRenderContext();
        Rectangle2D refB = base.createGlyphVector(frc, "0").getOutline().getBounds2D();

        float pad = roundStroke * 0.72f + 2.5f;
        float scaleY = (float) ((h - 2.0 * pad) / refB.getHeight());
        float scaleX = scaleY * aspectX;

        Shape raw = base.createGlyphVector(frc, String.valueOf(d)).getOutline();
        Rectangle2D rb = raw.getBounds2D();

        AffineTransform at = new AffineTransform();
        at.translate((w - rb.getWidth() * scaleX) / 2.0 - rb.getX() * scaleX, pad - refB.getY() * scaleY);
        at.scale(scaleX, scaleY);
        Shape s = at.createTransformedShape(raw);

        if (hollowDouble) {
            g.setColor(botColor);
            g.setStroke(new BasicStroke(roundStroke + 1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(s);
            g.setComposite(AlphaComposite.Clear);
            g.setStroke(new BasicStroke(Math.max(1.2f, roundStroke - 0.9f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(s);
            g.setComposite(AlphaComposite.SrcOver);
            g.setColor(topColor);
            g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(s);
        } else {
            g.setPaint(topColor.equals(botColor)
                ? topColor
                : new GradientPaint(0, pad, topColor, 0, h - pad, botColor));
            g.fill(s);
            if (roundStroke > 0.15f) {
                g.setStroke(new BasicStroke(roundStroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(s);
            }
        }
        g.dispose();
        return img;
    }

    public static BufferedImage renderColon(int w, int h, float dotD, Color color) {
        BufferedImage img = blank(w, h, true);
        Graphics2D g = g2(img);
        g.setColor(color);
        g.fill(new Ellipse2D.Double((w - dotD) / 2.0, h * 0.31 - dotD / 2.0, dotD, dotD));
        g.fill(new Ellipse2D.Double((w - dotD) / 2.0, h * 0.69 - dotD / 2.0, dotD, dotD));
        g.dispose();
        return img;
    }

    /** Minimalist 28-state weather icon renderer for value_type=248. */
    public static BufferedImage renderWeatherIcon(int idx, int size) {
        BufferedImage img = blank(size, size, true);
        Graphics2D g = g2(img);
        float k = size / 32f;
        g.scale(k, k);
        boolean night = (idx == 1 || idx == 2 || idx == 15 || idx == 20 || idx == 27);
        boolean sunny = (idx == 0 || idx == 3 || idx == 4 || idx == 26);
        boolean cloud = (idx >= 5 && idx <= 8) || idx == 16 || idx == 17 || idx == 18 || idx == 23 || idx == 24 || idx == 25;
        boolean rain = (idx >= 9 && idx <= 14) || idx == 21 || idx == 22;
        boolean snow = (idx == 19 || idx == 20 || idx == 21 || idx == 22);
        boolean thunder = (idx == 11 || idx == 12);

        if (sunny || idx == 5 || idx == 6) {
            float sx = sunny ? 16f : 12f, sy = sunny ? 16f : 11.5f, sr = sunny ? 6.5f : 4.8f;
            g.setColor(new Color(0xFF, 0xD4, 0x3B));
            g.fill(new Ellipse2D.Double(sx - sr, sy - sr, sr * 2, sr * 2));
            g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(i * 45);
                g.draw(new Line2D.Double(sx + Math.cos(a) * (sr + 2.4), sy + Math.sin(a) * (sr + 2.4),
                        sx + Math.cos(a) * (sr + 5.0), sy + Math.sin(a) * (sr + 5.0)));
            }
        } else if (night && !rain && !snow) {
            Area m = new Area(new Ellipse2D.Double(9, 8, 15, 15));
            m.subtract(new Area(new Ellipse2D.Double(14, 5, 15, 15)));
            g.setColor(new Color(0xC8, 0xDC, 0xFF));
            g.fill(m);
        }
        if (cloud || rain || snow || thunder) {
            float cy = (rain || snow || thunder) ? 14f : 18f;
            g.setColor(new Color(0xE6, 0xEC, 0xF5));
            g.fill(new Ellipse2D.Double(6, cy - 3, 11, 10));
            g.fill(new Ellipse2D.Double(11.5, cy - 7, 11.5, 11.5));
            g.fill(new Ellipse2D.Double(18, cy - 2, 9, 9));
            g.fill(new RoundRectangle2D.Float(9, cy + 1.5f, 16, 6f, 3.5f, 3.5f));
        }
        if (rain) {
            g.setColor(new Color(0x38, 0xBD, 0xF8));
            g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(11, 23, 9, 28));
            g.draw(new Line2D.Double(17, 23, 15, 28));
            g.draw(new Line2D.Double(23, 23, 21, 28));
        }
        if (snow) {
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(10, 23, 3.0, 3.0));
            g.fill(new Ellipse2D.Double(16, 25, 3.0, 3.0));
            g.fill(new Ellipse2D.Double(22, 23, 3.0, 3.0));
        }
        if (thunder) {
            g.setColor(new Color(0xFF, 0xD4, 0x3B));
            GeneralPath z = new GeneralPath();
            z.moveTo(17, 20); z.lineTo(13, 25.5); z.lineTo(16.8, 25.5);
            z.lineTo(14.5, 31); z.lineTo(20.5, 24); z.lineTo(16.8, 24); z.closePath();
            g.fill(z);
        }
        g.dispose();
        return img;
    }

    public static void drawHeart(Graphics2D g, float cx, float cy, float s, Color color) {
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

    public static void drawFlame(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        GeneralPath p = new GeneralPath();
        p.moveTo(cx, cy + 7.5f * s);
        p.curveTo(cx - 6.0f * s, cy + 6.0f * s, cx - 6.0f * s, cy - 0.5f * s, cx - 2.1f * s, cy - 4.2f * s);
        p.curveTo(cx - 1.5f * s, cy - 1.5f * s, cx - 0.3f * s, cy - 1.0f * s, cx + 0.5f * s, cy - 7.3f * s);
        p.curveTo(cx + 5.2f * s, cy - 2.8f * s, cx + 6.2f * s, cy + 5.0f * s, cx, cy + 7.5f * s);
        p.closePath();
        g.fill(p);
    }

    public static void drawWalkIcon(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(cx + 0.5 * s, cy - 9.8 * s, 4.4 * s, 4.4 * s));
        g.setStroke(new BasicStroke(2.3f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx + 0.9 * s, cy - 4.0 * s, cx - 1.0 * s, cy + 1.6 * s));
        g.draw(new Line2D.Double(cx + 0.5 * s, cy - 2.9 * s, cx + 4.8 * s, cy + 0.3 * s));
        g.draw(new Line2D.Double(cx + 0.4 * s, cy - 2.9 * s, cx - 3.9 * s, cy + 0.2 * s));
        g.draw(new Line2D.Double(cx - 1.0 * s, cy + 1.6 * s, cx + 3.6 * s, cy + 7.8 * s));
        g.draw(new Line2D.Double(cx - 1.0 * s, cy + 1.6 * s, cx - 4.2 * s, cy + 8.0 * s));
    }

    public static void drawBatteryGlyph(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new RoundRectangle2D.Float(cx - 8.5f, cy - 4.2f, 15.0f, 8.4f, 2.2f, 2.2f));
        g.fill(new RoundRectangle2D.Float(cx + 7.2f, cy - 2.0f, 2.0f, 4.0f, 0.8f, 0.8f));
        g.fill(new RoundRectangle2D.Float(cx - 6.5f, cy - 2.3f, 8.8f, 4.6f, 1.2f, 1.2f));
    }

    public static void drawMountain(Graphics2D g, float cx, float cy, float s, Color color) {
        g.setColor(color);
        GeneralPath p = new GeneralPath();
        p.moveTo(cx - 9f * s, cy + 5.5f * s);
        p.lineTo(cx - 2.5f * s, cy - 6f * s);
        p.lineTo(cx + 2f * s, cy + 2f * s);
        p.lineTo(cx + 4.8f * s, cy - 2f * s);
        p.lineTo(cx + 9f * s, cy + 5.5f * s);
        p.closePath();
        g.fill(p);
    }

    public static void drawBarometer(Graphics2D g, float cx, float cy, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Double(cx - 6.5, cy - 6.5, 13, 13));
        g.draw(new Line2D.Double(cx, cy, cx + 3.8, cy - 3.3));
        g.fill(new Ellipse2D.Double(cx - 1.3, cy - 1.3, 2.6, 2.6));
    }

    public static BufferedImage renderMoonPhase(int phaseIdx, int size) {
        // 8-state lunar phase (value_type=116): 0=new .. 4=full .. 7=waning crescent
        BufferedImage img = blank(size, size, true);
        Graphics2D g = g2(img);
        float r = size * 0.42f;
        float cx = size / 2f, cy = size / 2f;
        g.setColor(new Color(0x2A, 0x2F, 0x3A));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        if (phaseIdx != 0) {
            Color lit = new Color(0xF5, 0xEC, 0xD2);
            g.setColor(lit);
            if (phaseIdx == 4) {
                g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
            } else {
                Area disc = new Area(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
                double angle = (phaseIdx / 8.0) * Math.PI * 2.0;
                double shift = Math.cos(angle) * r * 1.4;
                if (phaseIdx < 4) {
                    Area cut = new Area(new Ellipse2D.Double(cx - r - (r - shift), cy - r, r * 2, r * 2));
                    disc.subtract(cut);
                } else {
                    Area cut = new Area(new Ellipse2D.Double(cx - r + (r - shift), cy - r, r * 2, r * 2));
                    disc.subtract(cut);
                }
                g.fill(disc);
            }
        }
        g.dispose();
        return img;
    }

    public static double calcNonBlackRatio(BufferedImage img) {
        int nonBlack = 0;
        int total = img.getWidth() * img.getHeight();
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if ((img.getRGB(x, y) & 0xFFFFFF) != 0) nonBlack++;
            }
        }
        return (nonBlack * 100.0) / total;
    }

    public static String argbHex(Color c) {
        return String.format(Locale.ROOT, "#%02X%02X%02X%02X", c.getAlpha(), c.getRed(), c.getGreen(), c.getBlue());
    }

    public static void saveJpeg(BufferedImage src, int tw, int th, File out, float quality) throws IOException {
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

    public static void savePngScaled(BufferedImage src, int tw, int th, File out) throws IOException {
        BufferedImage scaled = new BufferedImage(tw, th, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = g2(scaled);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(src, 0, 0, tw, th, null);
        g.dispose();
        ImageIO.write(scaled, "PNG", out);
    }

    public static void writeText(File file, String content) throws IOException {
        file.getParentFile().mkdirs();
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            w.write(content);
        }
    }

    /** Guarded project builder that allocates A100_*.png names and enforces Fit 6 engine limits. */
    public static final class ProjectWriter {
        public final File projDir;
        public final File resDir;
        public final File previewDir;
        private int nextResId = 1;
        private final Map<String, String> resMap = new LinkedHashMap<>();
        private final Map<String, Dimension> resDims = new LinkedHashMap<>();

        private final StringBuilder bgXml = new StringBuilder();
        private final StringBuilder dateXml = new StringBuilder();
        private final StringBuilder timeXml = new StringBuilder();
        private final StringBuilder widgetXml = new StringBuilder();
        private int bgIdx = 0, dateIdx = 0, timeIdx = 0, widgetIdx = 0;
        private boolean hasOptionWidget = false;
        private int count154 = 0;

        public ProjectWriter(File projDir) {
            this.projDir = projDir;
            this.resDir = new File(projDir, "watchface/res");
            this.previewDir = new File(projDir, "preview");
            this.resDir.mkdirs();
            this.previewDir.mkdirs();
        }

        public String saveRes(String key, BufferedImage img) throws IOException {
            String name = String.format(Locale.ROOT, "A100_%03d.png", nextResId++);
            ImageIO.write(img, "PNG", new File(resDir, name));
            if (key != null) resMap.put(key, name);
            resDims.put(name, new Dimension(img.getWidth(), img.getHeight()));
            return name;
        }

        public String res(String key) {
            String v = resMap.get(key);
            if (v == null) throw new IllegalArgumentException("Unknown resource key: " + key);
            return v;
        }

        public String resList(String prefix, int count) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < count; i++) {
                if (i > 0) sb.append(",");
                sb.append(res(prefix + i));
            }
            return sb.toString();
        }

        public int assetCount() {
            return nextResId - 1;
        }

        private void guardValueType(int ambientMode, int valueType) {
            if (ambientMode == 1 && SECOND_VALUE_TYPES.contains(valueType)) {
                throw new IllegalArgumentException("AOD (ambient_mode=1) forbids second value_type=" + valueType);
            }
            if (valueType == 154) {
                count154++;
                if (count154 > 1) {
                    throw new IllegalArgumentException("Fit 6 forbids multiple value_type=154 layers in one watchface");
                }
            }
        }

        private StringBuilder target(String element) {
            return switch (element) {
                case "BACKGROUND" -> bgXml;
                case "DATE" -> dateXml;
                case "TIME" -> timeXml;
                default -> throw new IllegalArgumentException("Invalid element: " + element);
            };
        }

        private int nextIdx(String element) {
            return switch (element) {
                case "BACKGROUND" -> bgIdx++;
                case "DATE" -> dateIdx++;
                case "TIME" -> timeIdx++;
                default -> throw new IllegalArgumentException("Invalid element: " + element);
            };
        }

        public void addSingle(String element, String resName, int x, int y, int ambientMode) {
            target(element).append("    <layer index=\"").append(nextIdx(element))
                .append("\" draw_type=\"SINGLE_RES\" res_active=\"").append(resName)
                .append("\" res_name=\"").append(resName)
                .append("\" ambient_mode=\"").append(ambientMode)
                .append("\" res_position=\"").append(x).append(",").append(y)
                .append("\" res_position_relative=\"").append(x).append(",").append(y).append("\" />\n");
        }

        public void addSelected(String element, String resList, int x, int y, int valueType, int ambientMode) {
            guardValueType(ambientMode, valueType);
            target(element).append("    <layer index=\"").append(nextIdx(element))
                .append("\" draw_type=\"SELECTED_RES\" res_active=\"").append(resList)
                .append("\" res_name=\"").append(resList)
                .append("\" ambient_mode=\"").append(ambientMode)
                .append("\" res_position=\"").append(x).append(",").append(y)
                .append("\" res_position_relative=\"").append(x).append(",").append(y)
                .append("\" value_type=\"").append(valueType)
                .append("\" unused_data_type=\"0\" />\n");
        }

        public void addCombined(String element, String resList, String align, int x, int y, int valueType,
                                int ambientMode, String resSign, String resDefault, int floatData, String resDecimalPoint) {
            guardValueType(ambientMode, valueType);
            StringBuilder sb = target(element);
            sb.append("    <layer index=\"").append(nextIdx(element))
                .append("\" draw_type=\"COMBINED_RES\" res_active=\"").append(resList)
                .append("\" res_name=\"").append(resList)
                .append("\" ambient_mode=\"").append(ambientMode)
                .append("\" res_align=\"").append(align)
                .append("\" res_position=\"").append(x).append(",").append(y)
                .append("\" res_position_relative=\"").append(x).append(",").append(y)
                .append("\" value_type=\"").append(valueType)
                .append("\" unused_data_type=\"0\"");
            if (resSign != null && !resSign.isEmpty()) sb.append(" res_sign=\"").append(resSign).append("\"");
            if (resDefault != null && !resDefault.isEmpty()) sb.append(" res_default=\"").append(resDefault).append("\"");
            if (floatData != 0 && resDecimalPoint != null && !resDecimalPoint.isEmpty()) {
                sb.append(" res_decimal_point=\"").append(resDecimalPoint).append("\"");
            }
            sb.append(" x_offset=\"0\" y_offset=\"0\" float_data=\"").append(floatData).append("\" />\n");
        }

        public void addArc(String element, int x, int y, int w, int h, int radius, int lineWidth,
                           int startAngle, int endAngle, Color color, int valueType, int ambientMode, boolean roundCap) {
            guardValueType(ambientMode, valueType);
            target(element).append("    <layer index=\"").append(nextIdx(element))
                .append("\" draw_type=\"ARC_RES\" ambient_mode=\"").append(ambientMode)
                .append("\" res_name=\"\" cap_type=\"").append(roundCap ? "round" : "butt")
                .append("\" has_cap_type=\"").append(roundCap ? "1" : "0")
                .append("\" res_secondary=\"\" rect=\"").append(x).append(",").append(y).append(",").append(w).append(",").append(h)
                .append("\" rect_relative=\"").append(x).append(",").append(y).append(",").append(w).append(",").append(h)
                .append("\" center_point=\"").append(w / 2).append(",").append(h / 2)
                .append("\" center_point_relative=\"").append(w / 2).append(",").append(h / 2)
                .append("\" radius=\"").append(radius)
                .append("\" line_width=\"").append(lineWidth)
                .append("\" start_angle=\"").append(startAngle)
                .append("\" end_angle=\"").append(endAngle)
                .append("\" value_type=\"").append(valueType)
                .append("\" unused_data_type=\"0\" arc_color=\"").append(argbHex(color)).append("\" />\n");
        }

        public void addLine(String element, int x, int y, int w, int h, Color color,
                            int direction, int valueType, int ambientMode, boolean roundCap) {
            guardValueType(ambientMode, valueType);
            target(element).append("    <layer index=\"").append(nextIdx(element))
                .append("\" draw_type=\"LINE_RES\" ambient_mode=\"").append(ambientMode)
                .append("\" res_name=\"\" res_primary=\"\" rect=\"").append(x).append(",").append(y).append(",").append(w).append(",").append(h)
                .append("\" rect_relative=\"").append(x).append(",").append(y).append(",").append(w).append(",").append(h)
                .append("\" line_color=\"").append(argbHex(color))
                .append("\" line_direction=\"").append(direction)
                .append("\" cap_type=\"").append(roundCap ? "round" : "square")
                .append("\" has_cap_type=\"").append(roundCap ? "1" : "0")
                .append("\" value_type=\"").append(valueType)
                .append("\" unused_data_type=\"0\" />\n");
        }

        public void addHand(String element, String resName, int handPivotX, int handPivotY,
                            int dialPivotX, int dialPivotY, int valueType, int ambientMode) {
            guardValueType(ambientMode, valueType);
            Dimension d = resDims.get(resName);
            if (d == null) throw new IllegalArgumentException("Unknown hand resource: " + resName);
            if (d.width * d.height > MAX_HAND_AREA) {
                throw new IllegalArgumentException("Hand PNG exceeds rhine_12 (1/4 screen = 51455 px^2): "
                        + resName + " is " + d.width + "x" + d.height + " = " + (d.width * d.height));
            }
            int rx = dialPivotX - handPivotX;
            int ry = dialPivotY - handPivotY;
            target(element).append("    <layer index=\"").append(nextIdx(element))
                .append("\" draw_type=\"HAND_RES\" ambient_mode=\"").append(ambientMode)
                .append("\" res_active_left=\"").append(resName)
                .append("\" res_name=\"").append(resName)
                .append("\" rotate_start_angel=\"0\" rotate_end_angel=\"360\" rotate_point_hand=\"")
                .append(handPivotX).append(",").append(handPivotY)
                .append("\" rotate_point_angel=\"").append(dialPivotX).append(",").append(dialPivotY)
                .append("\" rotate_rect=\"").append(rx).append(",").append(ry).append(",").append(d.width).append(",").append(d.height)
                .append("\" rotate_rect_relative=\"").append(rx).append(",").append(ry).append(",").append(d.width).append(",").append(d.height)
                .append("\" is_rotate_type=\"0\" value_type=\"").append(valueType)
                .append("\" rotation_center_x=\"").append(dialPivotX)
                .append("\" rotation_center_y=\"").append(dialPivotY)
                .append("\" center_x=\"").append(handPivotX)
                .append("\" center_y=\"").append(handPivotY).append("\" />\n");
        }

        public void addWidgetFixed(int x, int y, int w, int h, int dataType, String hitRes) {
            widgetXml.append("    <container index=\"").append(widgetIdx++)
                .append("\" ambient_mode=\"0\" is_support_option=\"false\" rect=\"")
                .append(x).append(",").append(y).append(",").append(w).append(",").append(h)
                .append("\" data_type=\"").append(dataType).append("\">\n")
                .append("      <layer index=\"0\" draw_type=\"SINGLE_RES\" res_active=\"").append(hitRes)
                .append("\" res_name=\"").append(hitRes).append("\" ambient_mode=\"0\" res_position=\"")
                .append(x).append(",").append(y).append("\" res_position_relative=\"0,0\" />\n")
                .append("    </container>\n");
        }

        public void addWidgetSlot(String availableOptionsCsv, int selectedOption,
                                  int x, int y, int w, int h, String borderRes) {
            hasOptionWidget = true;
            widgetXml.append("    <container index=\"").append(widgetIdx++)
                .append("\" ambient_mode=\"0\" is_support_option=\"true\" is_move_layer=\"true\" available_option=\"")
                .append(availableOptionsCsv).append("\" selected_option=\"").append(selectedOption)
                .append("\" rect=\"").append(x).append(",").append(y).append(",").append(w).append(",").append(h)
                .append("\" res_preview_border=\"").append(borderRes).append("\" />\n");
        }

        public void addRawWidgetOption(String optionXml) {
            hasOptionWidget = true;
            widgetXml.append(optionXml);
        }

        public void exportPreviews(BufferedImage activePreview, BufferedImage aodPreview,
                                   File verifyActiveOut, File verifyAodOut) throws IOException {
            savePngScaled(activePreview, 205, 251, new File(previewDir, "res.png"));
            saveJpeg(activePreview, 820, 1004, new File(previewDir, "cover.jpg"), 0.88f);
            saveJpeg(activePreview, 410, 502, new File(previewDir, "icon.jpg"), 0.88f);
            if (aodPreview != null) {
                double ratio = calcNonBlackRatio(aodPreview);
                System.out.printf(Locale.ROOT, "AOD non-black pixel ratio: %.2f%% (limit < 10%%)%n", ratio);
                if (ratio >= 10.0) {
                    System.out.println("WARNING: AOD non-black pixel ratio exceeds 10%!");
                }
                saveJpeg(aodPreview, 820, 1004, new File(previewDir, "aod.jpg"), 0.88f);
            }
            if (verifyActiveOut != null) {
                verifyActiveOut.getParentFile().mkdirs();
                ImageIO.write(activePreview, "PNG", verifyActiveOut);
            }
            if (verifyAodOut != null && aodPreview != null) {
                verifyAodOut.getParentFile().mkdirs();
                ImageIO.write(aodPreview, "PNG", verifyAodOut);
            }
        }

        public void writeAllXml(String titleEn, String titleCn, String version, String briefCn) throws IOException {
            String descXml =
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
                "<HnTheme>\n" +
                "  <title>" + titleEn + "</title>\n" +
                "  <title-cn>" + titleCn + "</title-cn>\n" +
                "  <author>hr-DiyWatch</author>\n" +
                "  <designer>hr-DiyWatch</designer>\n" +
                "  <screen>" + SCREEN_CODE + "</screen>\n" +
                "  <version>" + version + "</version>\n" +
                "  <briefInfo>" + briefCn + "</briefInfo>\n" +
                "  <font>Default</font>\n" +
                "  <font-cn>默认</font-cn>\n" +
                "</HnTheme>\n";
            writeText(new File(projDir, "description.xml"), descXml);

            String infoXml =
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
                "<HnTheme>\n" +
                "  <title>" + titleEn + "</title>\n" +
                "  <title-cn>" + titleCn + "</title-cn>\n" +
                "  <version>" + version + "</version>\n" +
                "  <screen>" + SCREEN_CODE + "</screen>\n" +
                "  <extra>{\"zh-cn\":{\"title\":\"" + titleCn + "\"},\"en\":{\"title\":\"" + titleEn + "\"}}</extra>\n" +
                "</HnTheme>\n";
            writeText(new File(projDir, "watchface/watch_face_info.xml"), infoXml);

            StringBuilder cfg = new StringBuilder();
            cfg.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<watchface>\n");
            cfg.append("  <element label=\"BACKGROUND\" index=\"0\">\n").append(bgXml).append("  </element>\n");
            cfg.append("  <element label=\"DATE\" index=\"1\">\n").append(dateXml).append("  </element>\n");
            cfg.append("  <element label=\"TIME\" index=\"2\">\n").append(timeXml).append("  </element>\n");
            if (widgetXml.length() > 0) {
                cfg.append("  <element label=\"WIDGET\" index=\"3\"")
                    .append(hasOptionWidget ? " is_support_option=\"true\"" : "")
                    .append(">\n").append(widgetXml).append("  </element>\n");
            }
            cfg.append("</watchface>\n");
            writeText(new File(projDir, "watchface/watch_face_config.xml"), cfg.toString());
            System.out.println("Generated " + assetCount() + " PNG assets into " + resDir.getAbsolutePath());
        }
    }
}
