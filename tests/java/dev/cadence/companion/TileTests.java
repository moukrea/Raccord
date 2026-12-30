package dev.cadence.companion;

import dev.cadence.copy.TileComposer;
import dev.cadence.copy.TileComposer.Image;
import java.util.Arrays;

/** The public test vectors contain no service artwork. */
public final class TileTests {
    private static final int LIGHT = 0xfffafafa, DARK = 0xff131418;
    private static final int MASK = 0xffae266a, WHITE = 0xffffffff, BLACK = 0xff141414;

    private static void require(boolean value) {
        if (!value) throw new AssertionError();
    }

    private static Image plain(int w, int h, int colour) {
        int[] p = new int[w * h];
        Arrays.fill(p, colour);
        return new Image(w, h, p);
    }

    private static void layout(int w, int h, int height, boolean inverse) {
        Image source = plain(w, h, inverse ? LIGHT : DARK);
        int start = (h - height) / 2;
        for (int y = start; y < start + height; y++) {
            for (int x = w / 6; x < w - w / 6; x++) source.pixels[w * y + x] = inverse ? DARK : LIGHT;
        }
        int[] untouched = source.pixels.clone();
        Image result = TileComposer.compose(source, plain(120, 36, MASK));
        require(Arrays.equals(untouched, source.pixels));
        require(source.width == result.width && source.height == result.height);
        int top = h, bottom = -1, markTop = h, markBottom = -1, left = w, right = -1;
        for (int i = 0; i < result.pixels.length; i++) {
            int p = result.pixels[i], x = i % w, y = i / w;
            require(p != MASK);
            if (p == (inverse ? BLACK : WHITE)) {
                markTop = Math.min(markTop, y);
                markBottom = Math.max(markBottom, y);
            } else if (p == (inverse ? DARK : LIGHT)) {
                top = Math.min(top, y);
                bottom = Math.max(bottom, y);
                left = Math.min(left, x);
                right = Math.max(right, x);
            }
        }
        require(markBottom < h * .95 && markTop > h * .64 && markBottom > markTop);
        require(top > h * .10 && bottom < markTop - h * .05 && bottom > top);
        require(Math.abs(left + right - (w - 1)) <= 2);
        double expected = (double) (w - 2 * (w / 6)) / height;
        require(Math.abs((right - left + 1.0) / (bottom - top + 1.0) - expected) < .09);
    }

    public static void main(String[] args) {
        layout(320, 180, 62, false);
        layout(512, 288, 180, false);
        layout(640, 360, 134, true);
        Image fallback = TileComposer.compose(plain(320, 180, DARK), plain(120, 36, MASK));
        require(fallback.pixels[153 * 320 + 160] == WHITE);
        require(!Image.supported(5000, 5000) && !Image.supported(-1, 200));
        try {
            TileComposer.compose(plain(160, 160, DARK), plain(120, 36, MASK));
            throw new AssertionError("Square input must not be stretched");
        } catch (IllegalArgumentException expected) {
            // The caller supplies the neutral Raccord fallback.
        }
        System.out.println("PASS · monochrome tiles, original proportions, alignment and fallback");
    }
}
