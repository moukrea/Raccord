import dev.cadence.copy.PlayerApp;
import java.awt.Color;
import java.awt.Font;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Distinct TV launcher tiles. Do not copy any publisher artwork into the manager. */
public final class MakeBanners {
    public static void main(String[] args) throws Exception {
        File folder = new File(args[0]);
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IllegalStateException("Output directory");
        for (PlayerApp app : PlayerApp.values()) {
            BufferedImage image = new BufferedImage(640, 360, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(new Color(0x101a2d));
            g.fillRect(0, 0, 640, 360);
            Font plex = Font.createFont(Font.TRUETYPE_FONT, new File("companion/src/main/assets/fonts/plex-600.ttf"));
            g.setColor(new Color(0xf2f2f0));
            BufferedImage mark = ImageIO.read(new File("assets/tile-mask.png"));
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            int width = Math.round(48f * mark.getWidth() / mark.getHeight());
            g.drawImage(mark, (640 - width) / 2, 244, width, 48, null);
            boolean test = args.length == 2 && args[1].equals("--fixture");
            String title = test ? "Test vidéo" : app.title;
            int size = 94;
            do {
                g.setFont(plex.deriveFont((float) size--));
            } while (g.getFontMetrics().stringWidth(title) > 540);
            g.drawString(title, (640 - g.getFontMetrics().stringWidth(title)) / 2, 172);
            g.dispose();
            ImageIO.write(image, "png", new File(folder, test ? "test_tile.png" : app.name() + ".png"));
            if (test) break;
        }
    }
}
