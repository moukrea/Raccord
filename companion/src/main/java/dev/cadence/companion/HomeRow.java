package dev.cadence.companion;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.widget.TextView;

/** Small, density-aware marks for the home page. No publisher logos are packaged with Raccord. */
final class HomeRow extends Drawable {
    static final int SWITCH = -1, ARROW = -2, STATUS = -3, CHECK = -4;
    private static final int[] TINT = {0xff246cbf, 0xffc13b40, 0xff05756f};
    private static final int[] LIGHT = {0xff9ecbff, 0xffffb1b5, 0xff83e2d8};
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextView label;
    private final int kind;
    private final boolean dark;
    private boolean active;

    private HomeRow(TvPage page, TextView label, int kind) {
        this.kind = kind;
        this.label = label;
        dark = page.dark;
        int w = kind == STATUS ? 9 : kind == SWITCH ? 35 : kind == CHECK ? 20 : kind == ARROW ? 13 : 28;
        int h = kind == STATUS ? 9 : kind == SWITCH ? 20 : kind == CHECK ? 20 : kind == ARROW ? 16 : 28;
        setBounds(0, 0, page.dp(w), page.dp(h));
        brush.setTypeface(label.getTypeface());
    }

    static HomeRow attach(TvPage page, TextView label, int kind) {
        HomeRow mark = new HomeRow(page, label, kind);
        label.setCompoundDrawablePadding(page.dp(kind == STATUS ? 7 : 12));
        if (kind >= 0) {
            label.setPadding(page.dp(10), 0, page.dp(16), 0);
            label.setCompoundDrawables(mark, null, new HomeRow(page, label, ARROW), null);
        } else if (kind == STATUS) label.setCompoundDrawables(mark, null, null, null);
        else label.setCompoundDrawables(null, null, mark, null);
        return mark;
    }

    void active(boolean enabled) {
        if (active == enabled) return;
        active = enabled;
        invalidateSelf();
        if (kind >= 0) label.setAlpha(active || label.hasFocus() ? 1f : .65f);
    }

    @Override public boolean isStateful() { return true; }
    @Override protected boolean onStateChange(int[] state) {
        if (kind >= 0) label.setAlpha(active || label.hasFocus() ? 1f : .65f);
        invalidateSelf();
        return true;
    }

    @Override public void draw(Canvas canvas) {
        float w = getBounds().width(), h = getBounds().height();
        int mark = dark ? 0xff63e4cb : 0xff007666;
        boolean focused = label.hasFocus();
        brush.setStyle(Paint.Style.FILL);
        if (kind == CHECK) {
            if (!active) return;
            brush.setColor(label.getCurrentTextColor());
            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeWidth(w * .116f);
            brush.setStrokeCap(Paint.Cap.ROUND);
            brush.setStrokeJoin(Paint.Join.ROUND);
            Path check = new Path();
            check.moveTo(.13f * w,.52f * h);
            check.lineTo(.41f * w,.8f * h);
            check.lineTo(.9f * w,.23f * h);
            canvas.drawPath(check,brush);
        } else if (kind == SWITCH) {
            brush.setColor(active ? focused ? 0xff141414 : mark : focused ? 0x66000000 : dark ? 0xff535357 : 0xffc5c5c1);
            canvas.drawRoundRect(0, 0, w, h, h / 2, h / 2, brush);
            brush.setColor(0xffffffff);
            canvas.drawCircle(active ? w - h / 2 : h / 2, h / 2, h * .37f, brush);
        } else if (kind == STATUS) {
            brush.setColor(active ? (dark ? 0xff59cc8b : 0xff2f9a5f) : (dark ? 0xff94948e : 0xff9b9b95));
            canvas.drawCircle(w / 2, h / 2, h * .43f, brush);
        } else if (kind == ARROW) {
            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeWidth(h * .105f);
            brush.setStrokeCap(Paint.Cap.ROUND);
            brush.setStrokeJoin(Paint.Join.ROUND);
            brush.setColor(label.getCurrentTextColor());
            brush.setAlpha(focused ? 255 : 140);
            Path arrow = new Path();
            arrow.moveTo(w * .32f, h * .2f);
            arrow.lineTo(w * .69f, h * .5f);
            arrow.lineTo(w * .32f, h * .8f);
            canvas.drawPath(arrow, brush);
        } else {
            int colour = dark ? LIGHT[kind] : TINT[kind];
            brush.setColor(focused ? 0xffffffff : colour);
            if (!focused) brush.setAlpha(dark ? 35 : 28);
            canvas.drawRoundRect(0, 0, w, h, h * .31f, h * .31f, brush);
            brush.setColor(focused ? TINT[kind] : colour);
            brush.setTextSize(h * .56f);
            brush.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(Targets.NAMES[kind].substring(0, 1), w / 2,
                    (h - brush.ascent() - brush.descent()) / 2, brush);
        }
    }

    @Override public void setAlpha(int alpha) { brush.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { brush.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
