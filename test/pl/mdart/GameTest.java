package pl.mdart;

/**
 * Simple game logic tests run with plain Java on a PC (no Android, no JUnit):
 *   ./test.sh
 */
public class GameTest {

    private static int passed = 0;

    public static void main(String[] args) {
        basicScoring();
        bustBelowZero();
        bustOnOne();
        checkoutNeedsDouble();
        checkoutWithDouble();
        nextCountsMissingDarts();
        undoRestoresState();
        legsAndSets();
        serialization();
        checkouts();
        averages();
        doublePercentage();
        lastDarts();
        legsOnlyMatch();
        settingsFormat();
        System.out.println("OK - assertions passed: " + passed);
    }

    // ------------------------------------------------------------------ helpers

    private static Game.Dart d(int seg, int mult) {
        return new Game.Dart(seg, mult, Float.NaN, Float.NaN);
    }

    private static Game game(int start) {
        Game.Settings s = new Game.Settings();
        s.startScore = start;
        return new Game(s);
    }

    private static void eq(Object expected, Object actual, String what) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(what + ": expected <" + expected + ">, got <" + actual + ">");
        }
        passed++;
    }

    private static void check(boolean cond, String what) {
        if (!cond) throw new AssertionError(what);
        passed++;
    }

    // ------------------------------------------------------------------ tests

    static void basicScoring() {
        Game g = game(501);
        g.throwDart(d(20, 3));
        g.throwDart(d(20, 3));
        g.throwDart(d(20, 3));
        eq(321, g.getScore(0), "501 - 180");
        check(!g.canThrow(), "no throwing after 3 darts");
        check(g.isTurnFinished(), "turn finished");
        g.next();
        eq(1, g.getCurrent(), "player 2 to throw");
        eq(180.0, g.getAverage(0), "average after 180");
        eq(180, g.getLastTurn(0), "last turn 180");
    }

    static void bustBelowZero() {
        Game g = game(40);
        g.throwDart(d(20, 3));
        check(g.isBust(), "bust below zero");
        eq(40, g.getScore(0), "score restored");
        check(!g.canThrow(), "turn over after a bust");
        eq(0.0, g.getAverage(0), "bust = 0 points");
    }

    static void bustOnOne() {
        Game g = game(41);
        g.throwDart(d(20, 2));
        check(g.isBust(), "leaving 1 is a bust with double out");
        eq(41, g.getScore(0), "score restored");
    }

    static void checkoutNeedsDouble() {
        Game g = game(40);
        g.throwDart(d(20, 1));
        g.throwDart(d(20, 1));
        check(g.isBust(), "reaching 0 with a single is a bust");
        eq(40, g.getScore(0), "score restored");
    }

    static void checkoutWithDouble() {
        Game g = game(40);
        g.throwDart(d(20, 2));
        check(g.isLegOver(), "leg over");
        eq(0, g.getLegWinner(), "leg winner");
        eq(1, g.getLegs(0), "1 leg");
        eq(40, g.getHistory(0).get(0).scored, "40 in history");
        check(g.getHistory(0).get(0).checkout, "marked as checkout");
        eq(120.0, g.getAverage(0), "average: 40 points with one dart");
        g.next();
        eq(2, g.getLegNumber(), "leg 2");
        eq(1, g.getCurrent(), "player 2 starts leg 2");
        eq(40, g.getScore(0), "scores reset");
    }

    static void nextCountsMissingDarts() {
        Game g = game(501);
        g.throwDart(d(20, 1));
        g.next();
        eq(20, g.getLastTurn(0), "20 points");
        eq(20.0, g.getAverage(0), "average counted over 3 darts");
    }

    static void undoRestoresState() {
        Game g = game(501);
        g.throwDart(d(20, 3));
        g.throwDart(d(19, 3));
        g.undo();
        eq(441, g.getScore(0), "second dart undone");
        eq(1, g.getTurnDarts().size(), "1 dart in the turn");
        g.throwDart(d(20, 1));
        g.throwDart(d(20, 1));
        g.next();
        g.undo();
        eq(0, g.getCurrent(), "'next player' undone");
        check(g.isTurnFinished(), "player 1's turn still finished");
        while (g.canUndo()) g.undo();
        eq(501, g.getScore(0), "everything undone");
    }

    static void legsAndSets() {
        Game.Settings s = new Game.Settings();
        s.startScore = 40;
        s.legsToWinSet = 2;
        s.setsToWin = 2;
        Game g = new Game(s);
        // leg 1: player 1 checks out
        g.throwDart(d(20, 2));
        g.next();
        // leg 2: player 2 starts and misses; player 1 checks out -> set to player 1
        g.next();
        g.throwDart(d(20, 2));
        check(g.isSetJustEnded(), "set over");
        eq(1, g.getSets(0), "1 set");
        eq(0, g.getLegs(0), "legs reset");
        check(!g.isMatchOver(), "match goes on");
        g.next();
        eq(2, g.getSetNumber(), "set 2");
        eq(1, g.getLegNumber(), "leg 1 of set 2");
        // set 1 had 2 legs (A, B started), but set 2 must be started by B, not A
        eq(1, g.getCurrent(), "player 2 starts set 2");
        // set 2: two legs to player 1
        if (g.getCurrent() != 0) g.next();
        g.throwDart(d(20, 2));
        g.next();
        if (g.getCurrent() != 0) g.next();
        g.throwDart(d(20, 2));
        check(g.isMatchOver(), "match over");
        check(!g.next(), "'next' does nothing after the match");
    }

    static void serialization() {
        Game g = game(501);
        g.throwDart(new Game.Dart(20, 3, 0.1f, -0.55f));
        g.throwDart(Game.Dart.miss());
        g.next();
        g.throwDart(d(25, 2));
        Game r = Game.restore(g.getSettings().serialize(), g.serializeActions());
        eq(g.getScore(0), r.getScore(0), "player 1 score");
        eq(g.getScore(1), r.getScore(1), "player 2 score");
        eq(g.getCurrent(), r.getCurrent(), "current player");
        eq(g.serializeActions(), r.serializeActions(), "actions");
    }

    static void checkouts() {
        eq("T20 T20 Bull", Checkout.suggest(170, 3), "170");
        eq(null, Checkout.suggest(169, 3), "169 cannot be finished");
        eq("T20 D20", Checkout.suggest(100, 2), "100");
        eq("D20", Checkout.suggest(40, 1), "40");
        eq("Bull", Checkout.suggest(50, 1), "50");
        eq(null, Checkout.suggest(100, 1), "100 with one dart");
        eq(null, Checkout.suggest(1, 3), "1");
        // every score 2..170 except the known exceptions must have a 3-dart checkout
        int[] impossible = {159, 162, 163, 165, 166, 168, 169};
        for (int sc = 2; sc <= 170; sc++) {
            boolean imp = false;
            for (int x : impossible) imp |= x == sc;
            String co = Checkout.suggest(sc, 3);
            check(imp == (co == null), "checkout for " + sc + ": " + co);
            if (co != null) check(sumOf(co) == sc, "suggestion " + co + " does not add up to " + sc);
        }
    }

    static void averages() {
        Game g = game(101);
        eq(-1.0, g.getAverage(0), "no data = -1");
        // turn 1 (starts at 101): 60 points -> 41 left
        g.throwDart(d(20, 1));
        g.throwDart(d(20, 1));
        g.throwDart(d(20, 1));
        g.next();
        g.next(); // player 2: 3 misses
        // turn 2 (starts at 41 < 60): 1 + D20 = checkout with 2 darts
        g.throwDart(d(1, 1));
        g.throwDart(d(20, 2));
        check(g.isLegOver(), "leg finished");
        // official: 101 points / 5 darts * 3 = 60.6
        eq(60.6, g.getAverage(0), "match average");
        eq(60.6, g.getLegAverage(0), "leg average");
        // excluding finish: only turn 1 -> 60 points / 3 darts
        eq(60.0, g.getScoringAverage(0), "average excluding finish");
        eq(60.0, g.getLegScoringAverage(0), "leg average excluding finish");
        g.next();
        eq(-1.0, g.getLegAverage(0), "new leg - leg average starts over");
        eq(60.6, g.getAverage(0), "match average kept");
    }

    static void doublePercentage() {
        Game g = game(40);
        g.throwDart(d(20, 1)); // at 40 -> attempt, 20 left
        g.throwDart(d(5, 1));  // at 20 -> attempt, 15 left
        g.throwDart(d(5, 1));  // at 15 -> not an attempt (odd), 10 left
        eq(2, g.getDoubleAttempts(0), "2 attempts");
        eq(0, g.getDoubleHits(0), "0 hits");
        g.next();
        g.next();
        g.throwDart(d(1, 1));  // at 10 -> attempt, 9 left
        g.throwDart(d(2, 1));  // at 9 -> not an attempt, 7 left
        g.throwDart(d(1, 1));  // at 7 -> not an attempt, 6 left
        eq(3, g.getDoubleAttempts(0), "3 attempts");
        eq(0, g.getDoubleHits(0), "still 0 hits");
        g.next();
        g.next();
        g.throwDart(d(3, 2));  // at 6 -> attempt and checkout
        eq(4, g.getDoubleAttempts(0), "4 attempts");
        eq(1, g.getDoubleHits(0), "1 hit");
    }

    static void lastDarts() {
        Game g = game(501);
        g.throwDart(d(20, 1));
        g.throwDart(d(1, 3));
        g.throwDart(d(25, 2));
        check(g.isWaitingForNext(), "waiting for the next player");
        eq(73, g.getLastTurn(0), "73 points");
        eq("20", g.getLastDarts(0).get(0).shortLabel(), "dart 1");
        eq("T1", g.getLastDarts(0).get(1).shortLabel(), "dart 2");
        eq("Bull", g.getLastDarts(0).get(2).shortLabel(), "dart 3");
        g.next();
        check(!g.isWaitingForNext(), "player 2 throwing");
    }

    static void legsOnlyMatch() {
        Game.Settings s = new Game.Settings();
        s.startScore = 40;
        s.setsToWin = 1;
        s.legsToWinSet = 2;
        Game g = new Game(s);
        g.throwDart(d(20, 2));
        check(!g.isSetJustEnded(), "no set end without sets");
        g.next();
        g.next();
        g.throwDart(d(20, 2));
        check(g.isMatchOver(), "first-to-2-legs match over");
        eq(2, g.getLegs(0), "legs stay visible after the match");
    }

    static void settingsFormat() {
        Game.Settings s = new Game.Settings();
        s.playerIds = new int[]{7, 3};
        s.playerNames = new String[]{"Anna", "Bob, Jr"};
        s.legsToWinSet = 9;
        Game.Settings r = Game.Settings.parse(s.serialize());
        eq(7, r.playerIds[0], "id 1");
        eq("Bob  Jr", r.playerNames[1], "comma removed from name");
        eq(9, r.legsToWinSet, "9 legs");
        boolean failed = false;
        try {
            Game.Settings.parse("2,501,1,1,3");
        } catch (RuntimeException e) {
            failed = true;
        }
        check(failed, "old format rejected");
    }

    private static int sumOf(String co) {
        int sum = 0;
        for (String t : co.split(" ")) {
            if (t.equals("Bull")) sum += 50;
            else if (t.startsWith("T")) sum += 3 * Integer.parseInt(t.substring(1));
            else if (t.startsWith("D")) sum += 2 * Integer.parseInt(t.substring(1));
            else sum += Integer.parseInt(t);
        }
        return sum;
    }
}
