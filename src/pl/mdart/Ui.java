package pl.mdart;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

/**
 * Colours, fonts and helpers for building the UI in code.
 *
 * All sizes are given in "design pixels" for a 1280x800 screen and multiplied by
 * a scale factor, so the layout looks the same on any screen regardless of its density.
 */
final class Ui {

    static final int BG = 0xFF15181D;
    static final int PANEL = 0xFF1C2027;
    static final int PANEL_PRESSED = 0xFF2A303A;
    static final int BORDER = 0xFF2C323C;
    static final int TEXT = 0xFFE8EAED;
    static final int TEXT_DIM = 0xFFC3C8D0;
    static final int MUTED = 0xFF8D95A1;
    static final int ACCENT = 0xFFF2B630;
    static final int ACCENT_PRESSED = 0xFFD99E1C;
    static final int ACCENT_BG = 0xFF29230F;
    static final int RED = 0xFFF0605A;
    static final int GREEN = 0xFF4CC46A;
    static final int BLACK = 0xFF111111;

    static float scale = 1f;
    static Typeface bold = Typeface.DEFAULT_BOLD;
    /** Narrow bold font for scores; Android < 4.1 falls back to the regular bold font. */
    static Typeface condensed = Typeface.DEFAULT_BOLD;

    private Ui() {
    }

    static void init(int screenW, int screenH) {
        int w = Math.max(screenW, screenH);
        int h = Math.min(screenW, screenH);
        scale = Math.min(w / 1280f, h / 800f);
        Typeface c = Typeface.create("sans-serif-condensed", Typeface.BOLD);
        condensed = c != null ? c : Typeface.DEFAULT_BOLD;
    }

    /** Design pixels -> screen pixels. */
    static int px(float design) {
        return Math.max(1, Math.round(design * scale));
    }

    static TextView text(Context ctx, float size, int color, Typeface tf) {
        TextView t = new TextView(ctx);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * scale);
        t.setTextColor(color);
        t.setTypeface(tf);
        t.setIncludeFontPadding(false);
        return t;
    }

    static GradientDrawable rect(int fill, int strokeColor, float strokeW, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius * scale);
        if (strokeW > 0) g.setStroke(px(strokeW), strokeColor);
        return g;
    }

    static GradientDrawable dashed(int fill, int strokeColor, float strokeW, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius * scale);
        g.setStroke(px(strokeW), strokeColor, px(4), px(3));
        return g;
    }

    static Drawable pressable(Drawable normal, Drawable pressed) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, pressed);
        s.addState(new int[]{}, normal);
        return s;
    }

    /** Flat button matching the design (a TextView, to avoid the Holo button style). */
    static TextView button(Context ctx, String label, boolean primary) {
        TextView b = text(ctx, 16, primary ? BLACK : TEXT, bold);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setClickable(true);
        b.setFocusable(true);
        if (primary) {
            b.setBackgroundDrawable(pressable(rect(ACCENT, 0, 0, 8), rect(ACCENT_PRESSED, 0, 0, 8)));
        } else {
            b.setBackgroundDrawable(pressable(rect(PANEL, BORDER, 1, 8), rect(PANEL_PRESSED, BORDER, 1, 8)));
        }
        return b;
    }

    static void setEnabled(TextView v, boolean enabled) {
        v.setEnabled(enabled);
        v.setAlpha(enabled ? 1f : 0.4f);
    }
}
