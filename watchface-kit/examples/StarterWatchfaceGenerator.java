import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Locale;

/**
 * Minimal runnable starter watchface built on Fit6WatchfaceKit.
 * Demonstrates soft typography, weather/date/heart-rate/steps/battery telemetry,
 * fixed click-to-jump hotspots, and a low-power hollow AOD screen.
 */
public class StarterWatchfaceGenerator {
    static final Color PURE_BLACK = Color.BLACK;
    static final Color CARD_BG = new Color(0x11, 0x14, 0x1A);
    static final Color CARD_BORDER = new Color(0x28, 0x2E, 0x3A);
    static final Color TRACK_DARK = new Color(0x23, 0x28, 0x33);
    static final Color WHITE = new Color(0xF5, 0xF7, 0xFA);
    static final Color GRAY = new Color(0x8E, 0x96, 0xA6);
    static final Color ACCENT = new Color(0x38, 0xBD, 0xF8);
    static final Color HR_RED = new Color(0xFF, 0x45, 0x55);
    static final Color BAT_GREEN = new Color(0x30, 0xD1, 0x58);
    static final Color AOD_LINE = new Color(0x8C, 0xC8, 0xE8);
    static final Color AOD_DIM = new Color(0x46, 0x6A, 0x80);

    static BufferedImage renderActiveBg(Fit6WatchfaceKit.FontPack fonts) {
        BufferedImage img = Fit6WatchfaceKit.blank(Fit6WatchfaceKit.W, Fit6WatchfaceKit.H, false);
        Graphics2D g = Fit6WatchfaceKit.g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, Fit6WatchfaceKit.W, Fit6WatchfaceKit.H);

        // Top hairline & battery bar track
        g.setColor(new Color(0x22, 0x27, 0x32));
        g.fillRect(36, 74, 338, 1);
        g.setColor(TRACK_DARK);
        g.fill(new RoundRectangle2D.Float(296, 54, 74, 5, 5, 5));
        Fit6WatchfaceKit.drawBatteryGlyph(g, 304, 40, BAT_GREEN);

        // Bottom 2 telemetry cards
        int[] xs = {36, 214};
        for (int x : xs) {
            g.setColor(CARD_BG);
            g.fill(new RoundRectangle2D.Float(x, 344, 160, 112, 22, 22));
            g.setColor(CARD_BORDER);
            g.setStroke(new BasicStroke(1.2f));
            g.draw(new RoundRectangle2D.Float(x, 344, 160, 112, 22, 22));
        }

        Fit6WatchfaceKit.drawHeart(g, 92, 372, 9.0f, HR_RED);
        Fit6WatchfaceKit.drawCenteredText(g, "心率", fonts.cnReg.deriveFont(Font.PLAIN, 14f), GRAY, 126, 372);
        Fit6WatchfaceKit.drawCenteredText(g, "BPM", fonts.numBold.deriveFont(Font.BOLD, 11f), GRAY, 116, 434);

        Fit6WatchfaceKit.drawWalkIcon(g, 270, 372, 1.0f, ACCENT);
        Fit6WatchfaceKit.drawCenteredText(g, "步数", fonts.cnReg.deriveFont(Font.PLAIN, 14f), GRAY, 304, 372);
        g.setColor(TRACK_DARK);
        g.fill(new RoundRectangle2D.Float(236, 432, 116, 6, 6, 6));

        g.dispose();
        return img;
    }

    static BufferedImage renderAodBg() {
        BufferedImage img = Fit6WatchfaceKit.blank(Fit6WatchfaceKit.W, Fit6WatchfaceKit.H, false);
        Graphics2D g = Fit6WatchfaceKit.g2(img);
        g.setColor(PURE_BLACK);
        g.fillRect(0, 0, Fit6WatchfaceKit.W, Fit6WatchfaceKit.H);
        g.setColor(AOD_DIM);
        g.fillRect(140, 294, 130, 1);
        g.dispose();
        return img;
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            throw new IllegalArgumentException("Usage: StarterWatchfaceGenerator <projectDir> <fontDir> [verifyActive.png] [verifyAod.png] [extraFontDir]");
        }
        File projDir = new File(args[0]);
        File fontDir = new File(args[1]);
        File verifyActiveOut = args.length > 2 && !args[2].isEmpty() ? new File(args[2]) : null;
        File verifyAodOut = args.length > 3 && !args[3].isEmpty() ? new File(args[3]) : null;
        File extraFontDir = args.length > 4 && !args[4].isEmpty() ? new File(args[4]) : null;

        Fit6WatchfaceKit.FontPack fonts = new Fit6WatchfaceKit.FontPack(fontDir, extraFontDir);
        Fit6WatchfaceKit.ProjectWriter pw = new Fit6WatchfaceKit.ProjectWriter(projDir);

        BufferedImage activeBg = renderActiveBg(fonts);
        BufferedImage aodBg = renderAodBg();
        String bgName = pw.saveRes("bg", activeBg);
        String aodBgName = pw.saveRes("bg_aod", aodBg);
        pw.addSingle("BACKGROUND", bgName, 0, 0, 0);
        pw.addSingle("BACKGROUND", aodBgName, 0, 0, 1);

        // Hero HH:MM digits (active + AOD hollow)
        for (int i = 0; i < 10; i++) {
            pw.saveRes("hh_" + i, Fit6WatchfaceKit.renderRoundedDigit(fonts.displayRound, i, 78, 126, 0.90f, 3.8f, Color.WHITE, WHITE, false));
            pw.saveRes("ah_" + i, Fit6WatchfaceKit.renderRoundedDigit(fonts.displayRound, i, 78, 126, 0.90f, 2.4f, AOD_LINE, AOD_DIM, true));
        }
        String colon = pw.saveRes("colon", Fit6WatchfaceKit.renderColon(24, 126, 12.0f, ACCENT));
        String aColon = pw.saveRes("acolon", Fit6WatchfaceKit.renderColon(24, 126, 8.0f, AOD_DIM));

        // Active TIME
        pw.addSelected("TIME", pw.resList("hh_", 10), 36, 146, 59, 0);
        pw.addSelected("TIME", pw.resList("hh_", 10), 116, 146, 60, 0);
        pw.addSingle("TIME", colon, 193, 146, 0);
        pw.addSelected("TIME", pw.resList("hh_", 10), 216, 146, 61, 0);
        pw.addSelected("TIME", pw.resList("hh_", 10), 296, 146, 62, 0);

        // AOD TIME (no seconds)
        pw.addSelected("TIME", pw.resList("ah_", 10), 36, 146, 59, 1);
        pw.addSelected("TIME", pw.resList("ah_", 10), 116, 146, 60, 1);
        pw.addSingle("TIME", aColon, 193, 146, 1);
        pw.addSelected("TIME", pw.resList("ah_", 10), 216, 146, 61, 1);
        pw.addSelected("TIME", pw.resList("ah_", 10), 296, 146, 62, 1);

        // Top bar: weekday + month-day + weather + temp + battery
        String[] weeks = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        for (int i = 0; i < 7; i++) {
            pw.saveRes("wk_" + i, Fit6WatchfaceKit.renderTextSprite(weeks[i], fonts.cnBold.deriveFont(Font.BOLD, 18f), WHITE, 46, 26));
            pw.saveRes("awk_" + i, Fit6WatchfaceKit.renderTextSprite(weeks[i], fonts.cnLight.deriveFont(Font.PLAIN, 18f), AOD_LINE, 46, 26));
        }
        Font dtFont = fonts.numBold.deriveFont(Font.BOLD, 18f);
        for (int i = 0; i < 12; i++) {
            pw.saveRes("mon_" + i, Fit6WatchfaceKit.renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), dtFont, WHITE, 26, 26));
            pw.saveRes("amon_" + i, Fit6WatchfaceKit.renderTextSprite(String.format(Locale.ROOT, "%02d", i + 1), fonts.numLight.deriveFont(Font.PLAIN, 18f), AOD_LINE, 26, 26));
        }
        String dash = pw.saveRes("dash", Fit6WatchfaceKit.renderTextSprite("-", dtFont, GRAY, 10, 26));
        String aDash = pw.saveRes("adash", Fit6WatchfaceKit.renderTextSprite("-", fonts.numLight.deriveFont(Font.PLAIN, 18f), AOD_DIM, 10, 26));
        for (int i = 0; i < 10; i++) {
            pw.saveRes("dd_" + i, Fit6WatchfaceKit.renderTextSprite(String.valueOf(i), dtFont, WHITE, 12, 26));
            pw.saveRes("add_" + i, Fit6WatchfaceKit.renderTextSprite(String.valueOf(i), fonts.numLight.deriveFont(Font.PLAIN, 18f), AOD_LINE, 12, 26));
            pw.saveRes("tp_" + i, Fit6WatchfaceKit.renderTextSprite(String.valueOf(i), fonts.numBold.deriveFont(Font.BOLD, 20f), WHITE, 14, 26));
            pw.saveRes("bat_" + i, Fit6WatchfaceKit.renderTextSprite(String.valueOf(i), fonts.numBold.deriveFont(Font.BOLD, 18f), WHITE, 12, 24));
            pw.saveRes("hr_" + i, Fit6WatchfaceKit.renderTextSprite(String.valueOf(i), fonts.numBold.deriveFont(Font.BOLD, 30f), WHITE, 19, 36));
            pw.saveRes("st_" + i, Fit6WatchfaceKit.renderTextSprite(String.valueOf(i), fonts.numBold.deriveFont(Font.BOLD, 26f), WHITE, 16, 32));
        }
        for (int i = 0; i < 28; i++) pw.saveRes("wea_" + i, Fit6WatchfaceKit.renderWeatherIcon(i, 32));
        String tpMinus = pw.saveRes("tp_minus", Fit6WatchfaceKit.renderTextSprite("-", fonts.numBold.deriveFont(Font.BOLD, 20f), WHITE, 10, 26));
        String tpDef = pw.saveRes("tp_def", Fit6WatchfaceKit.renderTextSprite("-", fonts.numBold.deriveFont(Font.BOLD, 20f), WHITE, 12, 26));
        String tpDeg = pw.saveRes("tp_deg", Fit6WatchfaceKit.renderTextSprite("°", fonts.numBold.deriveFont(Font.BOLD, 20f), WHITE, 10, 26));
        String batPct = pw.saveRes("bat_pct", Fit6WatchfaceKit.renderTextSprite("%", fonts.numSemi.deriveFont(Font.PLAIN, 15f), GRAY, 16, 24));
        String hrDef = pw.saveRes("hr_def", Fit6WatchfaceKit.renderTextSprite("-", fonts.numBold.deriveFont(Font.BOLD, 30f), WHITE, 16, 36));
        String hit = pw.saveRes("hit", Fit6WatchfaceKit.blank(8, 8, true));

        pw.addSelected("DATE", pw.resList("wk_", 7), 38, 28, 52, 0);
        pw.addSelected("DATE", pw.resList("mon_", 12), 90, 28, 51, 0);
        pw.addSingle("DATE", dash, 116, 28, 0);
        pw.addSelected("DATE", pw.resList("dd_", 10), 126, 28, 70, 0);
        pw.addSelected("DATE", pw.resList("dd_", 10), 138, 28, 71, 0);

        pw.addSelected("DATE", pw.resList("wea_", 28), 178, 25, 248, 0);
        pw.addCombined("DATE", pw.resList("tp_", 10), "RIGHT", 248, 28, 4, 0, tpMinus, tpDef, 0, null);
        pw.addSingle("DATE", tpDeg, 249, 28, 0);

        pw.addCombined("DATE", pw.resList("bat_", 10), "RIGHT", 352, 28, 9, 0, null, null, 0, null);
        pw.addSingle("DATE", batPct, 353, 28, 0);
        pw.addLine("DATE", 296, 54, 74, 5, BAT_GREEN, 0, 163, 0, true);

        pw.addCombined("DATE", pw.resList("hr_", 10), "CENTER", 116, 405, 2, 0, null, hrDef, 0, null);
        pw.addCombined("DATE", pw.resList("st_", 10), "CENTER", 294, 402, 0, 0, null, null, 0, null);
        pw.addLine("DATE", 236, 432, 116, 6, ACCENT, 0, 161, 0, true);

        // AOD date row
        pw.addSelected("DATE", pw.resList("awk_", 7), 151, 316, 52, 1);
        pw.addSelected("DATE", pw.resList("amon_", 12), 199, 316, 51, 1);
        pw.addSingle("DATE", aDash, 225, 316, 1);
        pw.addSelected("DATE", pw.resList("add_", 10), 235, 316, 70, 1);
        pw.addSelected("DATE", pw.resList("add_", 10), 247, 316, 71, 1);

        // Fixed click-to-jump widgets
        pw.addWidgetFixed(36, 20, 128, 46, 28, hit);   // Date -> Alarm
        pw.addWidgetFixed(172, 20, 96, 46, 21, hit);   // Weather
        pw.addWidgetFixed(36, 146, 338, 126, 30, hit); // Time -> Timer
        pw.addWidgetFixed(36, 344, 160, 112, 11, hit); // Heart Rate
        pw.addWidgetFixed(214, 344, 160, 112, 10, hit);// Steps

        // Sample preview images
        BufferedImage prevActive = Fit6WatchfaceKit.blank(Fit6WatchfaceKit.W, Fit6WatchfaceKit.H, false);
        Graphics2D g = Fit6WatchfaceKit.g2(prevActive);
        g.drawImage(activeBg, 0, 0, null);
        Fit6WatchfaceKit.drawCenteredText(g, "周日 12-27", fonts.cnBold.deriveFont(Font.BOLD, 18f), WHITE, 96, 41);
        g.drawImage(Fit6WatchfaceKit.renderWeatherIcon(0, 32), 178, 25, null);
        Fit6WatchfaceKit.drawCenteredText(g, "18°", fonts.numBold.deriveFont(Font.BOLD, 20f), WHITE, 234, 41);
        Fit6WatchfaceKit.drawCenteredText(g, "86%", fonts.numBold.deriveFont(Font.BOLD, 18f), WHITE, 344, 40);
        g.setColor(BAT_GREEN);
        g.fill(new RoundRectangle2D.Float(296, 54, 62, 5, 5, 5));
        g.drawImage(Fit6WatchfaceKit.renderRoundedDigit(fonts.displayRound, 1, 78, 126, 0.90f, 3.8f, Color.WHITE, WHITE, false), 36, 146, null);
        g.drawImage(Fit6WatchfaceKit.renderRoundedDigit(fonts.displayRound, 0, 78, 126, 0.90f, 3.8f, Color.WHITE, WHITE, false), 116, 146, null);
        g.drawImage(Fit6WatchfaceKit.renderColon(24, 126, 12.0f, ACCENT), 193, 146, null);
        g.drawImage(Fit6WatchfaceKit.renderRoundedDigit(fonts.displayRound, 0, 78, 126, 0.90f, 3.8f, Color.WHITE, WHITE, false), 216, 146, null);
        g.drawImage(Fit6WatchfaceKit.renderRoundedDigit(fonts.displayRound, 9, 78, 126, 0.90f, 3.8f, Color.WHITE, WHITE, false), 296, 146, null);
        Fit6WatchfaceKit.drawCenteredText(g, "74", fonts.numBold.deriveFont(Font.BOLD, 30f), WHITE, 116, 405);
        Fit6WatchfaceKit.drawCenteredText(g, "7850", fonts.numBold.deriveFont(Font.BOLD, 26f), WHITE, 294, 402);
        g.setColor(ACCENT);
        g.fill(new RoundRectangle2D.Float(236, 432, 86, 6, 6, 6));
        g.dispose();

        BufferedImage prevAod = Fit6WatchfaceKit.blank(Fit6WatchfaceKit.W, Fit6WatchfaceKit.H, false);
        Graphics2D ag = Fit6WatchfaceKit.g2(prevAod);
        ag.drawImage(aodBg, 0, 0, null);
        ag.drawImage(Fit6WatchfaceKit.renderRoundedDigit(fonts.displayRound, 1, 78, 126, 0.90f, 2.4f, AOD_LINE, AOD_DIM, true), 36, 146, null);
        ag.drawImage(Fit6WatchfaceKit.renderRoundedDigit(fonts.displayRound, 0, 78, 126, 0.90f, 2.4f, AOD_LINE, AOD_DIM, true), 116, 146, null);
        ag.drawImage(Fit6WatchfaceKit.renderColon(24, 126, 8.0f, AOD_DIM), 193, 146, null);
        ag.drawImage(Fit6WatchfaceKit.renderRoundedDigit(fonts.displayRound, 0, 78, 126, 0.90f, 2.4f, AOD_LINE, AOD_DIM, true), 216, 146, null);
        ag.drawImage(Fit6WatchfaceKit.renderRoundedDigit(fonts.displayRound, 9, 78, 126, 0.90f, 2.4f, AOD_LINE, AOD_DIM, true), 296, 146, null);
        Fit6WatchfaceKit.drawCenteredText(ag, "周日 12-27", fonts.cnLight.deriveFont(Font.PLAIN, 18f), AOD_LINE, Fit6WatchfaceKit.CX, 329);
        ag.dispose();

        pw.exportPreviews(prevActive, prevAod, verifyActiveOut, verifyAodOut);
        pw.writeAllXml("Starter Fit6", "极简起步", "1.0.0", "基于 Fit6WatchfaceKit 生成的极简示例表盘，含天气、心率、步数、电量、点击跳转与空心 AOD。");
    }
}
