import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Check the pixels that a viewer really sees, not only the recognition log. */
public final class VerifyMenu {
    private static void check(BufferedImage image, int left, int expected, String message) {
        int matches = 0, samples = 0;
        for (int y = 425; y < 525; y += 3) {
            for (int x = left + 14; x < left + 51; x += 2) {
                int px = image.getRGB(x * image.getWidth() / 1280, y * image.getHeight() / 720);
                int diff = Math.abs(((px >> 16) & 255) - (expected >> 16))
                        + Math.abs(((px >> 8) & 255) - ((expected >> 8) & 255))
                        + Math.abs((px & 255) - (expected & 255));
                if (diff <= 8) matches++;
                samples++;
            }
        }
        if (10 * matches < 8 * samples) {
            throw new AssertionError(message + ": " + matches + "/" + samples + " matched pixels");
        }
    }

    private static void verifyBar(BufferedImage image, boolean side, boolean preview) {
        int blue = 0, hidden = 0, white = 0, green = 0;
        for (int y = 0; y < 720; y++) for (int x = 0; x < 1280; x++) {
            int c = image.getRGB(x * image.getWidth()/1280,y * image.getHeight()/720);
            int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            if (r > 218 && g < 28 && b > 68 && b < 142) hidden++;
            if (r < 25 && g > 96 && g < 150 && b > 224 && y < 70 && x < 430) blue++;
            if (r > 234 && g > 234 && b > 234 && x > 90 && x < 150 && y >= 437 && y < 476) white++;
            if (r < 33 && g > 105 && g < 136 && b > 81 && b < 111 && y > 35 && y < 67
                    && x >= 450 && x < 840) green++;
        }
        if (hidden > 0) throw new AssertionError("Original label still visible, pixels " + hidden);
        if (side && white < 860) throw new AssertionError("Settings did not move above Store");
        if (!side && !preview && blue < 800) throw new AssertionError("Incomplete Prime logo " + blue);
        if (preview && green < 11800) throw new AssertionError("Opaque strip over preview " + green);
    }

    public static void main(String[] args) throws Exception {
        BufferedImage covered = ImageIO.read(new File(args[0]));
        BufferedImage included = ImageIO.read(new File(args[1]));
        BufferedImage suspended = ImageIO.read(new File(args[2]));
        for (BufferedImage image : new BufferedImage[]{covered, included}) {
            check(image, 96, 0x13664f, "first surviving card must occupy the original first slot");
            check(image, 373, 0x5e3a73, "remaining card did not move with its neighbour");
            check(image, 651, 0x090f17, "vacated slot must be background");
        }
        check(suspended, 96, 0x384e73, "filter retained during playback");
        for (int step = 1; step <= 9; step++) {
            BufferedImage image = ImageIO.read(new File(args[step + 2]));
            boolean filtered = step == 2 || step == 6 || step == 7 || step == 8;
            check(image, 96, filtered ? 0x13664f : 0x384e73, "first card, step " + step);
            check(image, 373, filtered ? 0x090f17 : 0x13664f, "included card, step " + step);
            check(image, 651, filtered ? 0x090f17 : 0x5e3a73, "third card, step " + step);
        }
        verifyBar(ImageIO.read(new File(args[12])),false,false);
        verifyBar(ImageIO.read(new File(args[13])),true,false);
        verifyBar(ImageIO.read(new File(args[14])),false,true);
        System.out.println("PASS — hidden tabs and Store, rapid selection, transparent preview, restored menu");
        System.out.println("PASS — offer removal and reflow, included title, secure windows, retained player and Live TV preview");
    }
}
