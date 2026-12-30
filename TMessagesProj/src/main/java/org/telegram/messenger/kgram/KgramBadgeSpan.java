package org.telegram.messenger.kgram;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.text.style.DynamicDrawableSpan;
import android.text.style.ImageSpan;

/**
 * Draws a kgram badge next to a display name without altering line height.
 */
public class KgramBadgeSpan extends ImageSpan {

    public KgramBadgeSpan(Drawable drawable) {
        super(drawable, DynamicDrawableSpan.ALIGN_BOTTOM);
    }

    @Override
    public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
        Drawable d = getDrawable();
        return d == null ? 0 : d.getBounds().right;
    }

    @Override
    public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
        Drawable d = getDrawable();
        if (d == null) {
            return;
        }
        Rect b = d.getBounds();
        Paint.FontMetricsInt f = paint.getFontMetricsInt();
        int center = y + (f.ascent + f.descent) / 2;
        canvas.save();
        canvas.translate(x, center - b.height() / 2f);
        d.draw(canvas);
        canvas.restore();
    }
}
