package pl.mdart;

/**
 * Checkout suggestions (double out), e.g. 170 -> "T20 T20 Bull".
 * Plain Java, unit tested on a PC.
 */
public final class Checkout {

    /** Preferred finishing doubles, best first. */
    private static final int[] DOUBLES = {20, 16, 18, 12, 10, 8, 19, 17, 14, 15, 13, 11, 9, 7, 6, 5, 4, 3, 2, 1};

    /** Preferred first dart of a three-dart checkout. */
    private static final int[] FIRST_TREBLES = {20, 19, 18, 17, 16, 15, 14, 13, 12, 11, 10};

    private Checkout() {
    }

    /**
     * @return a suggestion, or null when the score cannot be finished with dartsLeft darts
     */
    public static String suggest(int score, int dartsLeft) {
        if (score < 2 || score > 170 || dartsLeft < 1) return null;
        String r = finish1(score);
        if (r != null) return r;
        if (dartsLeft >= 2) {
            r = finish2(score);
            if (r != null) return r;
        }
        if (dartsLeft >= 3) {
            for (int t : FIRST_TREBLES) {
                r = finishAfter("T" + t, score - 3 * t);
                if (r != null) return r;
            }
            r = finishAfter("Bull", score - 50);
            if (r != null) return r;
            r = finishAfter("25", score - 25);
            if (r != null) return r;
            for (int s = 20; s >= 1; s--) {
                r = finishAfter(String.valueOf(s), score - s);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static String finishAfter(String first, int rest) {
        if (rest < 2) return null;
        String r = finish1(rest);
        if (r == null) r = finish2(rest);
        return r == null ? null : first + " " + r;
    }

    private static String finish1(int s) {
        if (s == 50) return "Bull";
        if (s % 2 == 0 && s >= 2 && s <= 40) return "D" + (s / 2);
        return null;
    }

    private static String finish2(int s) {
        for (int d : DOUBLES) {
            String setup = setup(s - 2 * d);
            if (setup != null) return setup + " D" + d;
        }
        String setup = setup(s - 50);
        return setup != null ? setup + " Bull" : null;
    }

    /** A single set-up dart scoring exactly rem points. */
    private static String setup(int rem) {
        if (rem <= 0) return null;
        if (rem <= 20) return String.valueOf(rem);
        if (rem == 25) return "25";
        if (rem == 50) return "Bull";
        if (rem % 3 == 0 && rem <= 60) return "T" + (rem / 3);
        if (rem % 2 == 0 && rem <= 40) return "D" + (rem / 2);
        return null;
    }
}
