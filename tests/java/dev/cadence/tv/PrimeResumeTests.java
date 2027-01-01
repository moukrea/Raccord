package dev.cadence.tv;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

public final class PrimeResumeTests {
    private static final String EN = "Included with Prime", FR = "Inclus avec Prime";
    private static final int W = PrimeGrid.W, H = PrimeGrid.H;
    private static final Object MENU = new Object();
    private static final int OK = 23;
    private static final Font FONT = testFont();
    private static final PrimeLabel LABELS = new PrimeLabel(PrimeResumeTests::paint, 4);

    // Keep host glyphs reproducible across JDKs. The emulator fixture uses Android's system font.
    private static Font testFont() {
        try {
            return Font.createFont(Font.TRUETYPE_FONT, new File("companion/src/main/assets/fonts/plex-400.ttf"));
        } catch (IOException | FontFormatException ex) {
            throw new AssertionError(ex);
        }
    }

    private static void check(boolean value, String what) {
        if (!value) throw new AssertionError(what);
    }

    private static Graphics2D canvas(BufferedImage image, int size) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        g.setColor(Color.WHITE);
        g.setFont(FONT.deriveFont((float) size));
        return g;
    }

    private static void paint(String word, int[] pixels, int w, int h, int sample) {
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas(image, 13 + sample);
        g.drawString(word, 2, h - 7);
        g.dispose();
        image.getRGB(0, 0, w, h, pixels, 0, w);
    }

    private static PrimeAction frame(String label, String change) {
        BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas(image, 14);
        if (!"blank".equals(change)) {
            g.drawString("Test title", 96, 142);
            g.drawString("Season 1 episode " + ("episode".equals(change) ? "3" : "2"), 96, 200);
            g.drawString("A synopsis for a test programme", 96, 290);
        }
        if ("focus".equals(change)) g.setColor(Color.DARK_GRAY);
        g.fillRoundRect(96, 350, 160, 60, 12, 12);
        g.setColor(Color.BLACK);
        if ("other".equals(change)) g.fillRect(117, 372, 13, 16);
        else g.fillPolygon(new int[]{117, 130, 117}, new int[]{372, 380, 388}, 3);
        g.drawString("button".equals(change) ? "Play again" : "Resume", 143, 385);
        g.setColor(new Color(0x007fff));
        if ("progress".equals(change)) g.fillRect(100, 417, 102, 3);
        if (!"missing".equals(change)) g.fillOval(97, 435, 14, 14);
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(2));
        if (!"dot".equals(change)) {
            g.drawLine(100, 442, 103, 445);
            g.drawLine(103, 445, 108, 439);
        }
        g.setColor(Color.WHITE);
        g.drawString(label, 120, 447);
        if ("gold".equals(change)) {
            g.setColor(new Color(0xffcd00));
            g.fillRect(399, 389, 12, 13);
        }
        g.dispose();
        return PrimeAction.scan(image.getRGB(0, 0, W, H, null, 0, W), LABELS);
    }

    private static PrimeResume stable(PrimeAction action) {
        PrimeResume guard = new PrimeResume();
        guard.observe(MENU, action, 1000, 1010);
        guard.observe(MENU, action, 1200, 1210);
        return guard;
    }

    private static PrimeResume.Press press(PrimeAction action) {
        PrimeResume guard = stable(action);
        guard.down(MENU, OK, 1300, 1301);
        guard.up(OK, 1300, 1370);
        PrimeResume.Press p = guard.take(1560);
        check(p != null && guard.take(1600) == null, "one press per launch");
        return p;
    }

    private static void selections(PrimeAction action) {
        PrimeResume g = new PrimeResume();
        g.observe(MENU, action, 1200, 1210);
        g.down(MENU, OK, 1300, 1310);
        g.up(OK, 1300, 1320);
        check(g.take(1400) == null, "one frame cannot arm");
        for (String invalid : new String[]{"stale", "long", "other", "repeat", "navigation", "late",
                "unreleased", "focus", "early", "slow", "replacement", "other surface"}) {
            g = stable(action);
            if ("focus".equals(invalid)) g.observe(null, null, 1220, 1230);
            if ("replacement".equals(invalid)) g.observe(new Object(), action, 1220, 1230);
            long time = "stale".equals(invalid) ? 1910 : "early".equals(invalid) ? 1190 : 1300;
            g.down("other surface".equals(invalid) ? new Object() : MENU, OK, time,
                    time + ("slow".equals(invalid) ? 650 : 5));
            if ("repeat".equals(invalid)) g.down(MENU, OK, time, time + 40);
            if (!"unreleased".equals(invalid)) {
                g.up("other".equals(invalid) ? 66 : OK, time, time + ("long".equals(invalid) ? 500 : 50));
            }
            if ("navigation".equals(invalid)) g.clear();
            check(g.take(time + ("late".equals(invalid) ? 3100 : 620)) == null, invalid);
        }
    }

    private static void retry(PrimeAction action) {
        PrimeResume g = new PrimeResume();
        PrimeResume.Press p = press(action);
        check(g.begin(p, 5800), "start after settling");
        check(g.verify(MENU, action, 5810, 5830) == 0, "another sample required");
        check(g.verify(MENU, action, 5860, 5880) == 0, "short interval");
        check(g.verify(MENU, action, 6090, 6110) == OK, "verified");
        check(g.verify(MENU, action, 6340, 6350) < 0 && !g.begin(p, 6400), "no replay");
        check(!g.begin(press(action), 17000), "expired hand-off");
        for (String invalid : new String[]{"episode", "button", "missing", "gold", "other", "focus",
                "cancel", "different menu", "old frame", "too late", "slow"}) {
            check(g.begin(press(action), 6000), "begin " + invalid);
            check(g.verify(MENU, action, 6010, 6050) == 0, "first look " + invalid);
            if ("cancel".equals(invalid)) g.clear();
            Object menu = "different menu".equals(invalid) ? new Object() : MENU;
            long time = "old frame".equals(invalid) ? 5990 : "too late".equals(invalid) ? 7900 : 6350;
            int result = g.verify(menu, frame(EN, invalid), time, time + ("slow".equals(invalid) ? 260 : 20));
            check(result < 0 && !g.checking(), "manual after " + invalid);
        }
    }

    public static void main(String[] args) {
        PrimeAction action = frame(EN, "");
        check(action != null && action.same(frame(EN, "progress")), "included and still focused");
        check(frame(FR, "") != null && !action.same(frame(FR, "")), "French label");
        for (String label : new String[]{"", "Included with Max", "Included with Ultra", "Included with Store",
                "Included with Drive", "Included with Prime Video", "Not included with Prime", "Free trial",
                "Watch with Prime", "You purchased this", "Avec un abonnement", "Inclus avec Starz",
                "Inclus avec Prime +", "Inclus avec Apple", "Commencez votre essai gratuit", "Essai avec Prime",
                "Louez avec Prime", "Louer avec Prime", "Inclus sans Prime", "Inclus hors Prime",
                "Purchase with Prime", "Subscribe with Prime", "Excluded with Prime", "Unlinked with Prime",
                "Activate with Prime", "Exclusive with Prime", "Stream with Prime", "Preorder with Prime"}) {
            check(frame(label, "") == null, "unconfirmed label " + label);
        }
        for (String change : new String[]{"blank", "other", "dot", "gold", "missing", "focus"}) {
            check(frame(EN, change) == null, "blocked " + change);
        }
        for (String channel : new String[]{"Crime", "Canal", "Fandor", "Prime+", "Prime1", "Polar", "Cine+",
                "Films", "Ciné+", "Drama", "Grime", "Pixar", "Paramount+", "STARZ", "MUBI", "OCS"}) {
            for (String prefix : new String[]{"Included with ", "Inclus avec "}) {
                check(frame(prefix + channel, "") == null, "channel " + prefix + channel);
            }
        }
        check(!action.same(frame(EN, "episode")) && !action.same(frame(EN, "button")), "changed details");
        check(PrimeAction.scan(new int[0], LABELS) == null, "no data");
        selections(action);
        retry(action);
        System.out.println("Prime resume · synthetic labels, changed actions, deadlines and one-use input passed");
    }
}
