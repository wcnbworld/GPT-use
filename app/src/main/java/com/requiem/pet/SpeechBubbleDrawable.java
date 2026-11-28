package com.requiem.pet;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** A continuous rounded outline with a pointer facing the pet. */
final class SpeechBubbleDrawable extends Drawable {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path outline = new Path();
    private final float density;
    private boolean pointsUp;
    private int pointerX;

    SpeechBubbleDrawable(float density) {
        this.density = density;
        fill.setColor(PetTheme.PANEL);
        border.setColor(PetTheme.LINE);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(density);
    }

    void setPointer(boolean pointsUp, int pointerX) {
        if (this.pointsUp == pointsUp && this.pointerX == pointerX) return;
        this.pointsUp = pointsUp; this.pointerX = pointerX;
        rebuild(); invalidateSelf();
    }

    @Override protected void onBoundsChange(Rect bounds) { rebuild(); }

    private void rebuild() {
        Rect bounds = getBounds();
        outline.reset();
        if (bounds.isEmpty()) return;
        float inset = border.getStrokeWidth() / 2;
        float left = bounds.left + inset, right = bounds.right - inset;
        float tipTop = bounds.top + inset, tipBottom = bounds.bottom - inset;
        float tail = Math.min(8 * density, (tipBottom - tipTop) / 3);
        float top = tipTop + (pointsUp ? tail : 0);
        float bottom = tipBottom - (pointsUp ? 0 : tail);
        float radius = Math.min(12 * density, Math.min((right - left) / 2, (bottom - top) / 2));
        float half = Math.min(7 * density, Math.max(0, (right - left) / 2 - radius));
        float tip = Math.max(left + radius + half, Math.min(bounds.left + pointerX, right - radius - half));
        outline.moveTo(left + radius, top);
        if (pointsUp) {
            outline.lineTo(tip - half, top); outline.lineTo(tip, tipTop); outline.lineTo(tip + half, top);
        }
        outline.lineTo(right - radius, top); outline.quadTo(right, top, right, top + radius);
        outline.lineTo(right, bottom - radius); outline.quadTo(right, bottom, right - radius, bottom);
        if (!pointsUp) {
            outline.lineTo(tip + half, bottom); outline.lineTo(tip, tipBottom); outline.lineTo(tip - half, bottom);
        }
        outline.lineTo(left + radius, bottom); outline.quadTo(left, bottom, left, bottom - radius);
        outline.lineTo(left, top + radius); outline.quadTo(left, top, left + radius, top);
        outline.close();
    }

    @Override public void draw(Canvas canvas) {
        canvas.drawPath(outline, fill); canvas.drawPath(outline, border);
    }
    @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); border.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { fill.setColorFilter(filter); border.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
