import dev.cadence.copy.PlayerApp;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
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
            g.setPaint(new GradientPaint(75, 0, new Color(0x101a2d), 570, 360, new Color(0x14474a)));
            g.fillRect(0, 0, 640, 360);
            g.setColor(new Color(0x63e4cb));
            g.setFont(new Font("SansSerif", Font.BOLD, 32));
            int x = (640 - g.getFontMetrics().stringWidth("RACCORD") - 64) / 2;
            java.awt.geom.Path2D.Float logo = new java.awt.geom.Path2D.Float();
            logo.moveTo(x, 80);
            logo.lineTo(x + 21, 80);
            logo.curveTo(x + 43, 80, x + 44, 104, x + 29, 109);
            logo.lineTo(x + 40, 122);
            logo.lineTo(x + 26, 122);
            logo.lineTo(x + 14, 105);
            logo.lineTo(x + 10, 105);
            logo.lineTo(x + 10, 122);
            logo.lineTo(x, 122);
            logo.closePath();
            g.fill(logo);
            g.setColor(new Color(0xf4f7ff));
            g.fillPolygon(new int[]{x+12, x+27, x+12}, new int[]{87, 95, 103}, 3);
            g.setColor(new Color(0x63e4cb));
            g.drawString("RACCORD", x + 64, 113);
            g.setColor(new Color(0xf6fbff));
            boolean test = args.length == 2 && args[1].equals("--fixture");
            String title = test ? "Test vidéo" : app.title;
            int size = 94;
            do {
                g.setFont(new Font("SansSerif", Font.BOLD, size--));
            } while (g.getFontMetrics().stringWidth(title) > 540);
            g.drawString(title, (640 - g.getFontMetrics().stringWidth(title)) / 2, 242);
            g.dispose();
            ImageIO.write(image, "png", new File(folder, test ? "test_tile.png" : app.name() + ".png"));
            if (test) break;
        }
    }
}
