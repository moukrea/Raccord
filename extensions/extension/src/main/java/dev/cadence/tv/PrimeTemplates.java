package dev.cadence.tv;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;

/** Built on the menu worker with fixed English and French words and the TV's own system fonts. */
final class PrimeTemplates {
    private PrimeTemplates() {}

    // Only the fixed templates are shared across the hand-off. They are immutable
    // and contain no data from the title page or a previous selection.
    private static volatile PrimeLabel cached;

    static PrimeLabel get() {
        PrimeLabel value = cached;
        if (value == null) cached = value = create();
        return value;
    }

    private static PrimeLabel create() {
        Bitmap image = Bitmap.createBitmap(PrimeLabel.COLS, PrimeLabel.ROWS, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(image);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
            paint.setColor(Color.WHITE);
            Typeface[] fonts = {Typeface.DEFAULT, Typeface.create("sans-serif-medium", Typeface.NORMAL),
                    Typeface.DEFAULT_BOLD};
            return new PrimeLabel((word, pixels, w, h, sample) -> {
                canvas.drawColor(Color.BLACK);
                paint.setTypeface(fonts[sample % fonts.length]);
                paint.setTextSize(13 + .5f * (sample / fonts.length));
                canvas.drawText(word, 2, h - 7, paint);
                image.getPixels(pixels, 0, w, 0, 0, w, h);
            }, 7 * fonts.length);
        } finally {
            image.recycle();
        }
    }
}
