package pl.mdart;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Dartboard drawn on a Canvas and scaled to the available space.
 *
 * Touch handling: while a finger is on the board the field under it is highlighted and
 * a bubble with its name (e.g. "T20") is shown above the finger. The hit is registered
 * only when the finger is lifted, so it can be corrected by sliding.
 *
 * The static board is cached in a Bitmap so old hardware does not have to redraw it
 * on every frame.
 */
public class DartboardView extends View {

    public interface Listener {
        void onHit(Game.Dart dart);
    }

    /** Segment numbers clockwise, starting at the top. */
    static final int[] ORDER = {20, 1, 18, 4, 13, 6, 10, 15, 2, 17, 3, 19, 7, 16, 8, 11, 14, 9, 12, 5};

    // Radii relative to the outer edge of the double ring (= 1). Bull, 25, doubles and trebles
    // are deliberately much larger than on a real board, so they are easy to hit with a finger:
    //   bull 0.08, 25 ring: 0.11, treble: 0.18, double: 0.21
    static final float R_BULL = 0.08f;
    static final float R_OUTER_BULL = 0.19f;
    static final float R_TRIPLE_IN = 0.44f;
    static final float R_TRIPLE_OUT = 0.62f;
    static final float R_DOUBLE_IN = 0.79f;
    static final float R_DOUBLE_OUT = 1.0f;
    static final float R_NUMBERS = 1.15f;

    private static final int C_BG = 0xFF101215;
    private static final int C_SURROUND = 0xFF1A1D22;
    private static final int C_DARK = 0xFF1C1C1C;
    private static final int C_LIGHT = 0xFFE9DFC4;
    private static final int C_RED = 0xFFC9332C;
    private static final int C_GREEN = 0xFF1F7D3E;
    private static final int C_WIRE = 0xFF8C9199;
    private static final int C_NUMBER = 0xFFE8EAED;
    private static final int C_ACCENT = 0xFFF2B630;

    private Listener listener;
    private boolean accepting = true;
    private final List<Game.Dart> darts = new ArrayList<Game.Dart>();

    private float cx, cy, radius;
    private Bitmap cache;

    private boolean touching;
    private float touchX, touchY;
    private Game.Dart preview;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final RectF rect2 = new RectF();
    private final Path path = new Path();

    public DartboardView(Context context) {
        super(context);
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        setHapticFeedbackEnabled(true);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    /** Whether the board accepts hits right now. */
    public void setAccepting(boolean a) {
        accepting = a;
        if (!a) {
            touching = false;
            preview = null;
        }
        invalidate();
    }

    /** Darts of the current turn, drawn as markers on the board. */
    public void setDarts(List<Game.Dart> list) {
        darts.clear();
        darts.addAll(list);
        invalidate();
    }

    // ------------------------------------------------------------------ size and cache

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        cx = w / 2f;
        cy = h / 2f;
        radius = Math.min(w, h) / 2f / (R_NUMBERS + 0.03f);
        if (cache != null) {
            cache.recycle();
            cache = null;
        }
        if (w > 0 && h > 0) {
            cache = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            drawBoard(new Canvas(cache));
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (cache != null) {
            cache.recycle();
            cache = null;
        }
    }

    private void drawBoard(Canvas c) {
        c.drawColor(C_BG);
        float R = radius;

        fill.setColor(C_SURROUND);
        c.drawCircle(cx, cy, R * R_NUMBERS, fill);

        // Wedges painted from the outside in: double, single, treble, single.
        for (int i = 0; i < 20; i++) {
            boolean dark = (i % 2 == 0);
            int single = dark ? C_DARK : C_LIGHT;
            int ring = dark ? C_RED : C_GREEN;
            float start = -99f + i * 18f;
            wedge(c, R * R_DOUBLE_OUT, start, ring);
            wedge(c, R * R_DOUBLE_IN, start, single);
            wedge(c, R * R_TRIPLE_OUT, start, ring);
            wedge(c, R * R_TRIPLE_IN, start, single);
        }
        fill.setColor(C_GREEN);
        c.drawCircle(cx, cy, R * R_OUTER_BULL, fill);
        fill.setColor(C_RED);
        c.drawCircle(cx, cy, R * R_BULL, fill);

        // Wires.
        stroke.setColor(C_WIRE);
        stroke.setAlpha(150);
        stroke.setStrokeWidth(Math.max(1f, R * 0.005f));
        for (int i = 0; i < 20; i++) {
            double a = Math.toRadians(-99f + i * 18f);
            float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
            c.drawLine(cx + cos * R * R_OUTER_BULL, cy + sin * R * R_OUTER_BULL,
                    cx + cos * R, cy + sin * R, stroke);
        }
        float[] rings = {R_BULL, R_OUTER_BULL, R_TRIPLE_IN, R_TRIPLE_OUT, R_DOUBLE_IN, R_DOUBLE_OUT};
        for (float r : rings) c.drawCircle(cx, cy, R * r, stroke);
        stroke.setAlpha(255);

        // Segment numbers.
        text.setColor(C_NUMBER);
        text.setTextSize(R * 0.085f);
        float rn = R * (R_DOUBLE_OUT + R_NUMBERS) / 2f;
        float textOffset = -(text.descent() + text.ascent()) / 2f;
        for (int i = 0; i < 20; i++) {
            double a = Math.toRadians(-90f + i * 18f);
            c.drawText(String.valueOf(ORDER[i]),
                    cx + (float) Math.cos(a) * rn,
                    cy + (float) Math.sin(a) * rn + textOffset, text);
        }
    }

    private void wedge(Canvas c, float r, float start, int color) {
        rect.set(cx - r, cy - r, cx + r, cy + r);
        fill.setColor(color);
        c.drawArc(rect, start, 18f, true, fill);
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void onDraw(Canvas c) {
        if (cache != null) {
            c.drawBitmap(cache, 0, 0, bitmapPaint);
        } else {
            c.drawColor(C_BG);
        }

        if (touching && preview != null) drawHighlight(c);

        // Markers for the darts of the current turn.
        float mr = radius * 0.04f;
        int idx = 0;
        for (Game.Dart d : darts) {
            idx++;
            if (!d.hasPosition()) continue;
            float x = cx + d.nx * radius, y = cy + d.ny * radius;
            fill.setColor(C_ACCENT);
            c.drawCircle(x, y, mr, fill);
            stroke.setColor(0xFF000000);
            stroke.setStrokeWidth(Math.max(1f, mr * 0.2f));
            c.drawCircle(x, y, mr, stroke);
            text.setColor(0xFF000000);
            text.setTextSize(mr * 1.3f);
            c.drawText(String.valueOf(idx), x, y - (text.descent() + text.ascent()) / 2f, text);
        }

        if (touching && preview != null) drawBubble(c);
    }

    private void drawHighlight(Canvas c) {
        float dx = touchX - cx, dy = touchY - cy;
        float r = (float) Math.sqrt(dx * dx + dy * dy) / radius;
        fill.setColor(0x70FFFFFF);
        if (r <= R_BULL) {
            c.drawCircle(cx, cy, radius * R_BULL, fill);
            return;
        }
        if (r <= R_OUTER_BULL) {
            path.reset();
            path.setFillType(Path.FillType.EVEN_ODD);
            path.addCircle(cx, cy, radius * R_OUTER_BULL, Path.Direction.CW);
            path.addCircle(cx, cy, radius * R_BULL, Path.Direction.CW);
            c.drawPath(path, fill);
            return;
        }
        if (r > R_DOUBLE_OUT) return; // miss - nothing to highlight
        float r1, r2;
        if (r <= R_TRIPLE_IN) { r1 = R_OUTER_BULL; r2 = R_TRIPLE_IN; }
        else if (r <= R_TRIPLE_OUT) { r1 = R_TRIPLE_IN; r2 = R_TRIPLE_OUT; }
        else if (r <= R_DOUBLE_IN) { r1 = R_TRIPLE_OUT; r2 = R_DOUBLE_IN; }
        else { r1 = R_DOUBLE_IN; r2 = R_DOUBLE_OUT; }
        int i = segmentIndex(dx, dy);
        float start = -99f + i * 18f;
        rect.set(cx - radius * r2, cy - radius * r2, cx + radius * r2, cy + radius * r2);
        rect2.set(cx - radius * r1, cy - radius * r1, cx + radius * r1, cy + radius * r1);
        path.reset();
        path.setFillType(Path.FillType.WINDING);
        path.arcTo(rect, start, 18f, true);
        path.arcTo(rect2, start + 18f, -18f);
        path.close();
        c.drawPath(path, fill);
    }

    private void drawBubble(Canvas c) {
        String label = I18n.dart(preview);
        text.setTextSize(radius * 0.13f);
        float tw = text.measureText(label);
        float pad = radius * 0.05f;
        float bh = radius * 0.13f + pad * 2f;
        float bw = tw + pad * 3f;
        float bx = touchX;
        float by = touchY - radius * 0.30f; // above the finger so it is not covered
        bx = Math.max(bw / 2f + 4, Math.min(getWidth() - bw / 2f - 4, bx));
        by = Math.max(bh / 2f + 4, by);
        rect.set(bx - bw / 2f, by - bh / 2f, bx + bw / 2f, by + bh / 2f);
        fill.setColor(0xEE0D0F12);
        c.drawRoundRect(rect, pad, pad, fill);
        stroke.setColor(C_ACCENT);
        stroke.setStrokeWidth(Math.max(2f, radius * 0.008f));
        c.drawRoundRect(rect, pad, pad, stroke);
        text.setColor(C_ACCENT);
        c.drawText(label, bx, by - (text.descent() + text.ascent()) / 2f, text);
    }

    // ------------------------------------------------------------------ touch

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!accepting || radius <= 0) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                touching = true;
                touchX = e.getX();
                touchY = e.getY();
                preview = hitAt(touchX, touchY);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                Game.Dart hit = hitAt(e.getX(), e.getY());
                touching = false;
                preview = null;
                invalidate();
                if (hit != null && listener != null) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    listener.onHit(hit);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                touching = false;
                preview = null;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private int segmentIndex(float dx, float dy) {
        double deg = Math.toDegrees(Math.atan2(dy, dx)); // 0 = 3 o'clock, grows clockwise
        double a = (deg + 90.0 + 9.0 + 720.0) % 360.0;
        return ((int) (a / 18.0)) % 20;
    }

    /** The hit at a screen point, or null when the point is outside the board (incl. number ring). */
    Game.Dart hitAt(float x, float y) {
        float dx = x - cx, dy = y - cy;
        float nx = dx / radius, ny = dy / radius;
        float r = (float) Math.sqrt(nx * nx + ny * ny);
        if (r > R_NUMBERS) return null;
        if (r > R_DOUBLE_OUT) return new Game.Dart(0, 0, nx, ny);
        if (r <= R_BULL) return new Game.Dart(25, 2, nx, ny);
        if (r <= R_OUTER_BULL) return new Game.Dart(25, 1, nx, ny);
        int seg = ORDER[segmentIndex(dx, dy)];
        int mult;
        if (r <= R_TRIPLE_IN) mult = 1;
        else if (r <= R_TRIPLE_OUT) mult = 3;
        else if (r <= R_DOUBLE_IN) mult = 1;
        else mult = 2;
        return new Game.Dart(seg, mult, nx, ny);
    }
}
