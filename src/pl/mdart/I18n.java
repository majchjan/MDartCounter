package pl.mdart;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/**
 * Minimal in-app localisation (English / Polish).
 *
 * Every UI string is written inline as {@code t("English", "Polski")}, so both
 * translations sit next to the code that uses them. Unlike Android resource
 * folders, this lets the user switch language instantly inside the app,
 * which Android 4.0 does not support natively.
 */
final class I18n {

    static final String EN = "en";
    static final String PL = "pl";

    private static final String PREFS = "app";
    private static final String KEY = "lang";

    private static boolean polish;

    private I18n() {
    }

    /** Loads the saved language; on first run follows the system language. */
    static void init(Context ctx) {
        String lang = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null);
        if (lang == null) lang = PL.equals(Locale.getDefault().getLanguage()) ? PL : EN;
        polish = PL.equals(lang);
    }

    static void set(Context ctx, String lang) {
        polish = PL.equals(lang);
        SharedPreferences.Editor e = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        e.putString(KEY, polish ? PL : EN).apply();
    }

    static boolean isPolish() {
        return polish;
    }

    /** Picks the translation for the current language. */
    static String t(String en, String pl) {
        return polish ? pl : en;
    }

    /** Human readable dart, e.g. "T20", "Bull" or "Miss". */
    static String dart(Game.Dart d) {
        return d.multiplier == 0 ? t("Miss", "Pudło") : d.shortLabel();
    }
}
