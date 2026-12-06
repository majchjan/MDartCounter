package pl.mdart;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * A button showing a flag (drawn in code, no image files).
 * Used for the language switch: it shows the language you will switch TO.
 */
class FlagView extends View {

    static final int UK = 0;
    static final int PL = 1;

    private final int flag;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    FlagView(Context ctx, int flag) {
        super(ctx);
        this.flag = flag;
        setClickable(true);
        setFocusable(true);
        setContentDescription(flag == UK ? "English" : "Polski");
    }

    @Override
    protected void onDraw(Canvas c) {
        // flag area: 3:2, centred, leaving room for the button background
        float w = getWidth() * 0.66f;
        float h = w * 2f / 3f;
        if (h > getHeight() * 0.6f) {
            h = getHeight() * 0.6f;
            w = h * 1.5f;
        }
        float x = (getWidth() - w) / 2f, y = (getHeight() - h) / 2f;
        r.set(x, y, x + w, y + h);

        c.save();
        c.clipRect(r); // clipRect works with hardware acceleration on Android 4.0 (clipPath does not)
        paint.setStyle(Paint.Style.FILL);
        if (flag == PL) {
            paint.setColor(0xFFFFFFFF);
            c.drawRect(x, y, x + w, y + h / 2f, paint);
            paint.setColor(0xFFDC143C);
            c.drawRect(x, y + h / 2f, x + w, y + h, paint);
        } else {
            drawUnionJack(c, x, y, w, h);
        }
        c.restore();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(0x66000000);
        c.drawRect(r, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    /** Simplified Union Jack (the red diagonals are not offset). */
    private void drawUnionJack(Canvas c, float x, float y, float w, float h) {
        paint.setColor(0xFF012169);
        c.drawRect(x, y, x + w, y + h, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setColor(0xFFFFFFFF);
        paint.setStrokeWidth(h * 0.2f);
        c.drawLine(x, y, x + w, y + h, paint);
        c.drawLine(x + w, y, x, y + h, paint);
        paint.setColor(0xFFC8102E);
        paint.setStrokeWidth(h * 0.067f);
        c.drawLine(x, y, x + w, y + h, paint);
        c.drawLine(x + w, y, x, y + h, paint);
        paint.setStyle(Paint.Style.FILL);

        float cx = x + w / 2f, cy = y + h / 2f;
        float white = h / 3f / 2f, red = h / 5f / 2f;
        paint.setColor(0xFFFFFFFF);
        c.drawRect(x, cy - white, x + w, cy + white, paint);
        c.drawRect(cx - white, y, cx + white, y + h, paint);
        paint.setColor(0xFFC8102E);
        c.drawRect(x, cy - red, x + w, cy + red, paint);
        c.drawRect(cx - red, y, cx + red, y + h, paint);
    }
}
