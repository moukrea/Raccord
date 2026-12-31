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

    public static void main(String[] args) throws Exception {
        BufferedImage covered = ImageIO.read(new File(args[0]));
        BufferedImage included = ImageIO.read(new File(args[1]));
        BufferedImage suspended = ImageIO.read(new File(args[2]));
        check(covered, 96, 0x163239, "focused overlay absent");
        check(covered, 373, 0x384e73, "included card obscured");
        check(included, 96, 0x101c26, "unfocused overlay absent");
        check(included, 373, 0x384e73, "focused included card obscured");
        check(suspended, 96, 0x384e73, "overlay retained during playback");
        for (int step = 1; step <= 9; step++) {
            BufferedImage image = ImageIO.read(new File(args[step + 2]));
            boolean filtered = step == 2 || step == 6 || step == 7 || step == 8;
            check(image, 96, filtered ? 0x163239 : 0x384e73, "first card, step " + step);
            check(image, 373, 0x384e73, "included card, step " + step);
            check(image, 651, filtered ? 0x101c26 : 0x384e73, "third card, step " + step);
        }
        System.out.println("PASS — offer masks, included title, secure windows, retained player and Live TV preview");
    }
}
