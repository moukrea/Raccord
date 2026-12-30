package dev.cadence.companion;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;

import dev.cadence.copy.CopyBuilder;
import dev.cadence.copy.TileComposer;
import dev.cadence.copy.TileComposer.Image;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Decode only the manifest's banner resources, after the entire APK set has passed verification. */
final class TvBanner implements CopyBuilder.Banner {
    private final Image mask;
    private final byte[] fallback;

    TvBanner(byte[] mask, byte[] fallback) throws IOException {
        this.mask = image(mask);
        this.fallback = fallback;
    }

    private static Image image(byte[] data) throws IOException {
        BitmapFactory.Options size = new BitmapFactory.Options();
        size.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, size);
        if (!Image.supported(size.outWidth, size.outHeight)) throw new IOException("Unexpected tile size");
        Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
        if (bitmap == null) throw new IOException("Unreadable banner");
        try {
            int w = bitmap.getWidth(), h = bitmap.getHeight();
            int[] pixels = new int[w * h];
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
            return new Image(w, h, pixels);
        } finally {
            bitmap.recycle();
        }
    }

    @Override public byte[] compose(byte[] original) throws IOException {
        Image out;
        try {
            out = TileComposer.compose(image(original), mask);
        } catch (IllegalArgumentException | IOException unsupported) {
            // Some players use a square icon as both resources. Never distort that icon.
            return fallback;
        }
        Bitmap tile = Bitmap.createBitmap(out.pixels, out.width, out.height, Bitmap.Config.ARGB_8888);
        try {
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            Bitmap.CompressFormat format = Bitmap.CompressFormat.PNG;
            if (original.length >= 12 && original[0] == 'R' && original[1] == 'I') {
                format = Build.VERSION.SDK_INT >= 30 ? Bitmap.CompressFormat.WEBP_LOSSLESS : Bitmap.CompressFormat.WEBP;
            }
            if (!tile.compress(format, 100, result)) throw new IOException("Could not encode the TV tile");
            return result.toByteArray();
        } finally {
            tile.recycle();
        }
    }
}
