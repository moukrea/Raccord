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

    private static PrimeAction episode(String label, String change) {
        BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas(image, 14);
        if ("trailer".equals(change)) g.fillRect(100, 120, 470, 240);
        if (!"blank".equals(change)) {
            String number = change.startsWith("digit") ? change.substring(5)
                    : "episode".equals(change) ? "4" : "5";
            g.drawString("Season 2 episode " + number, 418, 590);
            g.drawString("A family adventure", 418, 621);
        }
        if ("upsell".equals(change)) g.setColor(Color.DARK_GRAY);
        g.fillRoundRect(98,526,"edge".equals(change) ? 287 : 286,37,12,12);
        g.setColor(Color.BLACK);
        if (!"missing".equals(change)) g.fillPolygon(new int[]{152,165,152},new int[]{536,544,552},3);
        g.drawString("button".equals(change) ? "Start over" : "Resume episode 5", 176,550);
        g.setColor("upsell".equals(change) || "both".equals(change) ? Color.WHITE : Color.DARK_GRAY);
        g.fillRoundRect(98,586,286,37,12,12);
        g.setColor(Color.WHITE);
        g.drawString("Watch without ads", 155,610);
        g.fillRect(107,570,"trailer".equals(change) ? 96 : 203,3);
        g.setColor(new Color(0x007fff));
        g.fillOval(99,638,14,14);
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(2));
        if (!"dot".equals(change)) {
            g.drawLine(102,645,105,648);
            g.drawLine(105,648,110,642);
        }
        g.setColor(Color.WHITE);
        if ("edge".equals(change)) g.setColor(new Color(0xf6f6f6));
        g.drawString(label,123,650);
        if ("gold".equals(change)) {
            g.setColor(new Color(0xffcd00));
            g.fillRect(99,630,12,13);
        }
        g.dispose();
        return PrimeAction.scan(image.getRGB(0,0,W,H,null,0,W), LABELS);
    }

    private static PrimeGrid.Box secondary(String text, boolean focused) {
        BufferedImage image = new BufferedImage(W,H,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas(image, 16);
        g.setColor(focused ? Color.WHITE : Color.DARK_GRAY);
        g.fillRoundRect(98,586,286,37,12,12);
        g.setColor(focused ? Color.BLACK : Color.WHITE);
        g.drawString(text,241 - g.getFontMetrics().stringWidth(text) / 2,610);
        g.dispose();
        return PrimeGrid.adFree(image.getRGB(0,0,W,H,null,0,W), LABELS);
    }

    private static void offers() {
        for (boolean focused : new boolean[]{true,false}) {
            for (String phrase : new String[]{"Regarder sans publicité","Watch without ads","Watch ad-free","Go ad-free"}) {
                PrimeGrid.Box box = secondary(phrase,focused);
                check(box != null && box.focused == focused && box.contains(200,602)
                        && !box.contains(200,544) && !box.contains(200,645), "ad-free offer " + phrase);
            }
            for (String text : new String[]{"", "Reprendre l’épisode 1","Regarder maintenant","Bande-annonce",
                    "Watch with ads","Watch episode 3","Watch for free","Start over","Trailer","More episodes"}) {
                check(secondary(text,focused) == null, "keep regular actions " + text);
            }
        }
    }

    // The Android 11 renderer leaves three columns between "avec" and
    // "Amazon". Place the words by ink bounds so this test is font independent.
    private static boolean narrowLabel(String suffix, int gap) {
        BufferedImage image = new BufferedImage(W,H,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas(image,14);
        g.drawString("Inclus avec",123,650);
        g.drawString(suffix,250,650);
        g.dispose();
        int[] p = image.getRGB(0,0,W,H,null,0,W);
        int end = 0, start = W;
        for (int y = 635; y < 655; y++) {
            for (int x = 123; x < 420; x++) {
                if ((p[y * W + x] & 255) < 112) continue;
                if (x < 250) end = Math.max(end, x);
                else start = Math.min(start, x);
            }
        }
        int shift = start - end - 1 - gap;
        for (int y = 635; y < 655; y++) {
            System.arraycopy(p, y * W + 250, p, y * W + 250 - shift, 180);
        }
        return LABELS.included(p,115,645);
    }

    private static void episodes() {
        check(narrowLabel("Amazon Prime", 3), "narrow space before Amazon");
        check(!narrowLabel("Amazon Prime", 2), "touching words");
        for (String other : new String[]{"Amazon Max","Amazon Crime","Apple Prime","Prime +"}) {
            check(!narrowLabel(other, 3), "narrow space before " + other);
        }
        for (String phrase : new String[]{"Inclus avec Amazon Prime", "Included with Amazon Prime"}) {
            PrimeAction choice = episode(phrase, "");
            check(choice != null && choice.same(episode(phrase,"trailer")), "static episode UI " + phrase);
            check(choice.same(episode(phrase,"edge")), "antialiasing and edge variation " + phrase);
            PrimeAction[] digits = new PrimeAction[10];
            for (int i = 0; i < digits.length; i++) {
                digits[i] = episode(phrase,"digit" + i);
                check(digits[i] != null, "episode " + i);
                for (int j = 0; j < i; j++) {
                    check(!digits[i].same(digits[j]), "different numbers " + i + " and " + j);
                }
            }
            for (String change : new String[]{"blank","missing","dot","gold","upsell","both"}) {
                check(episode(phrase,change) == null, "episode rejected " + change);
            }
            for (String change : new String[]{"episode","button"}) {
                check(!choice.same(episode(phrase,change)), "episode details changed " + change);
            }
        }
        for (String other : new String[]{"Inclus avec Amazon Max","Inclus avec Amazon Prime +",
                "Louez avec Amazon Prime","Inclus avec autres Prime","Included with Amazon Crime",
                "Included with Amazon Prime Video","Included with your Prime","Included with Amazon",
                "Exclusive with Amazon Prime","Watch with Amazon Prime","Included with Apple Prime"}) {
            check(episode(other,"") == null, "not confirmed " + other);
        }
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
        g = stable(action);
        g.observe(MENU,action,1324,1370);
        g.down(MENU,OK,1300,1371);
        g.up(OK,1300,1390);
        check(g.take(1520) != null, "remote event queued behind an identical third frame");
        g = stable(action);
        g.observe(MENU,frame(EN,"episode"),1324,1370);
        g.down(MENU,OK,1300,1371);
        g.up(OK,1300,1390);
        check(g.take(1520) == null, "later change vetoes a queued event");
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
        check(g.begin(press(action),6000), "cold worker");
        check(g.verify(MENU,action,6010,6360) == 0, "discard slow first observation");
        check(g.verify(MENU,action,6490,6530) == 0, "still require two fresh observations");
        check(g.verify(MENU,action,6680,6710) == OK, "second fresh observation");
        check(g.begin(press(action),6000), "several cold scans");
        check(g.verify(MENU,action,6010,6700) == 0 && g.verify(MENU,action,6900,7510) < 0,
                "slow menu cannot extend the confirmation deadline");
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
        episodes();
        offers();
        retry(action);
        System.out.println("Prime resume · synthetic labels, changed actions, deadlines and one-use input passed");
    }
}
