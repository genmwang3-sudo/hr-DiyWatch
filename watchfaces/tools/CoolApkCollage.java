import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class CoolApkCollage {
    static final int W = 1920;
    static final int H = 1080;

    static Font loadFont(File dir, String[] names, int style, float size) {
        for (String n : names) {
            File f = new File(dir, n);
            if (f.exists() && f.canRead()) {
                try {
                    return Font.createFont(Font.TRUETYPE_FONT, f).deriveFont(style, size);
                } catch (Exception ignored) {}
            }
        }
        return new Font(Font.SANS_SERIF, style, (int) size);
    }

    static void drawCentered(Graphics2D g, String s, Font f, Color c, float cx, float cy) {
        g.setFont(f);
        g.setColor(c);
        FontMetrics fm = g.getFontMetrics();
        float x = cx - fm.stringWidth(s) / 2f;
        float y = cy + (fm.getAscent() - fm.getDescent()) / 2f;
        g.drawString(s, x, y);
    }

    static void drawWatch(Graphics2D g, BufferedImage screen, BufferedImage aod, int x, int y, int sw, int sh) {
        int pad = 16;
        int bx = x - pad, by = y - pad, bw = sw + pad * 2, bh = sh + pad * 2;
        // Soft drop shadow
        for (int i = 14; i >= 1; i--) {
            g.setColor(new Color(0, 0, 0, 9));
            g.fill(new RoundRectangle2D.Float(bx - i * 1.2f, by + i * 1.4f, bw + i * 2.4f, bh + i * 2.4f, 88 + i, 88 + i));
        }
        // Crown button on right side
        g.setColor(new Color(0x56, 0x5B, 0x64));
        g.fill(new RoundRectangle2D.Float(bx + bw - 2, by + bh * 0.25f, 12, 54, 8, 8));
        g.setColor(new Color(0x2E, 0x32, 0x38));
        g.draw(new RoundRectangle2D.Float(bx + bw - 2, by + bh * 0.25f, 12, 54, 8, 8));
        // Titanium outer bezel
        g.setPaint(new GradientPaint(bx, by, new Color(0x72, 0x77, 0x80), bx + bw, by + bh, new Color(0x2D, 0x31, 0x37)));
        g.fill(new RoundRectangle2D.Float(bx, by, bw, bh, 88, 88));
        // Inner dark chamfer
        g.setColor(new Color(0x0D, 0x0E, 0x11));
        g.fill(new RoundRectangle2D.Float(x - 6, y - 6, sw + 12, sh + 12, 74, 74));

        // Clipped screen image
        Shape oldClip = g.getClip();
        Shape screenClip = new RoundRectangle2D.Float(x, y, sw, sh, 66, 66);
        g.setClip(screenClip);
        g.drawImage(screen, x, y, sw, sh, null);
        g.setClip(oldClip);

        // Subtle glass rim highlight
        g.setColor(new Color(255, 255, 255, 26));
        g.setStroke(new BasicStroke(1.4f));
        g.draw(screenClip);

        // Optional AOD mini floating preview neatly placed below the watch bezel (zero overlap with watch screen!)
        if (aod != null) {
            int aw = 82, ah = 100;
            int ax = x + sw - aw - 8;
            int ay = y + sh + 48;
            g.setColor(new Color(0, 0, 0, 120));
            g.fill(new RoundRectangle2D.Float(ax - 3, ay + 4, aw + 10, ah + 10, 20, 20));
            g.setColor(new Color(0x4A, 0x4F, 0x5A));
            g.fill(new RoundRectangle2D.Float(ax - 3, ay - 3, aw + 6, ah + 6, 18, 18));
            Shape c2 = new RoundRectangle2D.Float(ax, ay, aw, ah, 15, 15);
            g.setClip(c2);
            g.drawImage(aod, ax, ay, aw, ah, null);
            g.setClip(oldClip);
            g.setColor(new Color(0xD6, 0xC3, 0xA0));
            drawCentered(g, "AOD", new Font(Font.SANS_SERIF, Font.BOLD, 10), new Color(0xD6, 0xC3, 0xA0), ax + aw / 2f, ay + ah + 13);
        }
    }

    public static void main(String[] args) throws Exception {
        File root = new File(args[0]);
        File fontDir = new File(args[1]);
        File outFile = new File(args[2]);

        Font cnBold = loadFont(fontDir, new String[]{"msyhbd.ttc", "msyhbd.ttf", "simhei.ttf"}, Font.BOLD, 30);
        Font cnReg = loadFont(fontDir, new String[]{"msyh.ttc", "msyh.ttf", "simhei.ttf"}, Font.PLAIN, 22);
        Font titleFont = cnBold.deriveFont(Font.BOLD, 54f);
        Font subFont = cnReg.deriveFont(Font.PLAIN, 26f);
        Font cardTitle = cnBold.deriveFont(Font.BOLD, 30f);
        Font cardSub = cnReg.deriveFont(Font.PLAIN, 21f);

        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        // Deep charcoal gradient + subtle champagne radial glow
        g.setPaint(new GradientPaint(0, 0, new Color(0x14, 0x16, 0x1B), W, H, new Color(0x09, 0x0A, 0x0D)));
        g.fillRect(0, 0, W, H);
        g.setPaint(new RadialGradientPaint(
            new Point2D.Float(W / 2f, H * 0.42f), 900f,
            new float[]{0f, 1f},
            new Color[]{new Color(0xD6, 0xC3, 0xA0, 26), new Color(0, 0, 0, 0)}
        ));
        g.fillRect(0, 0, W, H);

        // Header
        drawCentered(g, "荣耀手表 Fit 6 自制表盘合集", titleFont, new Color(0xF5, 0xF6, 0xF8), W / 2f, 108);
        drawCentered(g, "Java 代码生成 + TemplateWatch 编译 + Protobuf 质检 + AI Agent 协作  ·  410×502", subFont, new Color(0xA6, 0xAC, 0xB8), W / 2f, 166);

        // 4 watches
        String[] paths = {
            "infograph_rose/preview_v10.png",
            "modular_ultra/preview_v2.png",
            "all_in_one/preview_v1.png",
            "minimal_titanium/preview_v1.png"
        };
        String[] aodPaths = {
            null,
            null,
            "all_in_one/preview_v1_aod.png",
            "minimal_titanium/preview_v1_aod.png"
        };
        String[] titles = {"图文暗红 v10", "超级模块·精准 v2", "实用超全功能 v1", "极简钛金 v1"};
        String[] subs = {
            "动态48格站立圈 · 长按自定义",
            "气压 / 海拔动态条 · 昼夜图标",
            "16处点击跳转 · 独立AOD屏保",
            "AI原创 · 双色几何大字 · AOD"
        };

        int sw = 330, sh = 404;
        int gap = 96;
        int totalW = 4 * sw + 3 * gap;
        int startX = (W - totalW) / 2;
        int startY = 236;

        for (int i = 0; i < 4; i++) {
            BufferedImage scr = ImageIO.read(new File(root, paths[i]));
            BufferedImage aod = aodPaths[i] != null ? ImageIO.read(new File(root, aodPaths[i])) : null;
            int wx = startX + i * (sw + gap);
            drawWatch(g, scr, aod, wx, startY, sw, sh);
            float cx = wx + sw / 2f;
            if (aod != null) {
                drawCentered(g, titles[i], cardTitle, i == 3 ? new Color(0xD6, 0xC3, 0xA0) : new Color(0xF2, 0xF4, 0xF7), wx + 115, startY + sh + 86);
                drawCentered(g, subs[i], cardSub.deriveFont(Font.PLAIN, 17f), new Color(0x8E, 0x95, 0xA2), wx + 115, startY + sh + 124);
            } else {
                drawCentered(g, titles[i], cardTitle, new Color(0xF2, 0xF4, 0xF7), cx, startY + sh + 86);
                drawCentered(g, subs[i], cardSub, new Color(0x8E, 0x95, 0xA2), cx, startY + sh + 124);
            }
        }

        // Bottom subtle accent bar & footer
        g.setColor(new Color(0x28, 0x2C, 0x35));
        g.fillRect(140, 968, W - 280, 1);
        drawCentered(g, "HONOR Watch Fit 6 (Rio-B19G / HNHD07)  ·  Offline .hnt Deployment", cnReg.deriveFont(Font.PLAIN, 19f), new Color(0x6E, 0x74, 0x80), W / 2f, 1010);

        g.dispose();
        outFile.getParentFile().mkdirs();
        ImageIO.write(img, "PNG", outFile);
        System.out.println("Saved collage: " + outFile.getAbsolutePath() + " (" + outFile.length() + " bytes)");
    }
}
