package dev.cadence.copy;

/**
 * Make the launcher banner from the verified original, on the user's device.
 * Keep the lettering at a single scale. Only the clear margins of a simple
 * background can expand. All coordinates here are independent of density.
 */
public final class TileComposer {
    private TileComposer() {}

    public static final class Image {
        public final int width, height;
        public final int[] pixels;

        public Image(int width, int height, int[] pixels) {
            if (!supported(width, height) || pixels.length != width * height) {
                throw new IllegalArgumentException("Invalid tile dimensions");
            }
            this.width = width;
            this.height = height;
            this.pixels = pixels;
        }

        public static boolean supported(int w, int h) {
            return w >= 32 && h >= 16 && w <= 4096 && h <= 2160 && w * h <= 3_000_000;
        }

        int get(int x, int y) {
            return pixels[width * y + x];
        }

        private int sample(double x, double y) {
            x = Math.max(0, Math.min(x, width - 1));
            y = Math.max(0, Math.min(y, height - 1));
            int x0 = (int) x, y0 = (int) y;
            int x1 = Math.min(x0 + 1, width - 1), y1 = Math.min(y0 + 1, height - 1);
            return mix(mix(get(x0, y0), get(x1, y0), x - x0),
                       mix(get(x0, y1), get(x1, y1), x - x0), y - y0);
        }
    }

    private static int mix(int a, int b, double t) {
        if (a == b) return a;
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int c = (a >>> shift) & 255, d = (b >>> shift) & 255;
            result |= (int) Math.round(c + (d - c) * t) << shift;
        }
        return result;
    }

    private static int brightness(int p) {
        return (54 * ((p >>> 16) & 255) + 183 * ((p >>> 8) & 255) + 19 * (p & 255)) >>> 8;
    }

    /** A high-contrast, centred wordmark on a flat colour or a gentle gradient. */
    private static int[] bounds(Image image, boolean white) {
        int w = image.width, h = image.height;
        int x0 = w, y0 = h, x1 = -1, y1 = -1, count = 0;
        for (int y = 0; y < h; y++) {
            int left = brightness(image.get(0, y)), right = brightness(image.get(w - 1, y));
            for (int x = 0; x < w; x++) {
                int p = image.get(x, y);
                if ((p >>> 24) < 160) continue;
                int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
                if (white ? Math.min(r, Math.min(g, b)) < 198 : Math.max(r, Math.max(g, b)) > 52) continue;
                int contrast = brightness(p) - (left + (right - left) * x / (w - 1));
                if (white ? contrast < 55 : contrast > -55) continue;
                x0 = Math.min(x0, x);
                y0 = Math.min(y0, y);
                x1 = Math.max(x1, x);
                y1 = Math.max(y1, y);
                count++;
            }
        }
        if (count < w * h / 160 || count > w * h / 2 || x0 < w / 20 || x1 > 19 * w / 20
                || y0 < h / 16 || y1 > 15 * h / 16 || x1 - x0 < w / 5 || y1 - y0 < h / 9
                || Math.abs(x0 + x1 - w) > w / 5 || Math.abs(y0 + y1 - h) > h / 4) return null;
        return new int[]{x0, y0, x1 + 1, y1 + 1};
    }

    /** Map the outer margins back to the original edges without a seam, crop or repeated strip. */
    private static double margin(double position, double space, double source, double scale) {
        if (source == 0) return 0;
        double t = position / space;
        // The derivative where the margin meets the artwork must equal the logo scale.
        double slope = space / (source * scale);
        return source * (slope < 1 ? t * (1 + (1 - slope) * (1 - t))
                : .3 * t + .7 * Math.pow(t, (slope - .3) / .7));
    }

    private static double[] axis(int length, double start, double end, double centre, double scale) {
        double low = Math.max(0, start - 2), high = Math.min(length, end + 2);
        double offset = centre - scale * (low + high) / 2;
        double a = low * scale + offset, b = high * scale + offset;
        double[] positions = new double[length];
        for (int i = 0; i < length; i++) {
            double p = i + .5;
            if (p < a) positions[i] = margin(p, a, low, scale) - .5;
            else if (p >= b) positions[i] = length - margin(length - p, length - b, length - high, scale) - .5;
            else positions[i] = (p - offset) / scale - .5;
        }
        return positions;
    }

    public static Image compose(Image original, Image stamp) {
        int w = original.width, h = original.height;
        if (w < 128 || h < 72 || Math.abs((double) w / h - 16.0 / 9) > .09) {
            throw new IllegalArgumentException("Expected a landscape TV banner");
        }
        int[] box = bounds(original, true);
        if (box == null) box = bounds(original, false);
        int[] output = new int[w * h];
        Image result = new Image(w, h, output);
        double stampY;
        if (box != null) {
            double logoHeight = box[3] - box[1];
            double scale = Math.min(1, .478 * h / logoHeight);
            double logoCentre = Math.rint(h * .39 - logoHeight * scale / 2) + logoHeight * scale / 2;
            double[] xs = axis(w, box[0], box[2], Math.rint(w / 2.0 - (box[2] - box[0]) * scale / 2) + (box[2] - box[0]) * scale / 2, scale);
            double[] ys = axis(h, box[1], box[3], logoCentre, scale);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) output[y * w + x] = original.sample(xs[x], ys[y]);
            }
            stampY = Math.max(.765 * h, logoCentre + logoHeight * scale / 2 + h * .15);
        } else {
            // No reliable outline. Keep the entire picture intact, centre it above the signature
            // and continue the edge colours through the outer padding.
            double scale = .745;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) output[y * w + x] =
                        original.sample((x + .5 - w / 2.0) / scale + (w - 1) / 2.0, (y + .5) / scale - .5);
            }
            stampY = .85 * h;
        }
        int height = Math.max(12, (int) Math.round(h * .133));
        int width = (int) Math.round((double) height * stamp.width / stamp.height);
        int left = (w - width) / 2, top = (int) Math.round(stampY - height / 2.0);
        if (left < 0 || top < 0 || top + height > h) throw new IllegalArgumentException("Signature outside banner");
        long brightness = 0;
        for (int y = top; y < top + height; y++) {
            for (int x = left; x < left + width; x++) brightness += brightness(result.get(x, y));
        }
        // Only the mask alpha is used. Even a coloured input cannot tint a player's branding.
        int colour = brightness < 152L * width * height ? 0xffffffff : 0xff141414;
        // Area sampling keeps the fine lettering legible on a 320 × 180 launcher resource.
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                double sx = (double) stamp.width / width, sy = (double) stamp.height / height;
                double fromX = x * sx, toX = fromX + sx, fromY = y * sy, toY = fromY + sy;
                double a = 0;
                for (int j = (int) fromY; j < Math.min(toY, stamp.height); j++) {
                    double dy = Math.min(j + 1, toY) - Math.max(j, fromY);
                    for (int i = (int) fromX; i < Math.min(toX, stamp.width); i++) {
                        int p = stamp.get(i, j);
                        a += dy * (Math.min(i + 1, toX) - Math.max(i, fromX)) * (p >>> 24);
                    }
                }
                if (a == 0) continue;
                int pos = (top + y) * w + left + x;
                output[pos] = mix(output[pos], colour, Math.min(1, a / (255 * sx * sy)));
            }
        }
        return result;
    }
}
