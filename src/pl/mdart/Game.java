package pl.mdart;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Match logic (X01, double out, sets and legs) for 2 players.
 *
 * Plain Java with no Android dependencies, so it can be unit tested on a PC (see test/).
 *
 * The game state is always rebuilt from a list of actions (dart thrown / next player).
 * "Undo" simply removes the last action and replays the rest, and saving a game
 * means saving its settings and the action list.
 */
public class Game {

    /** Turns started below this score do not count towards the "excluding finish" average. */
    public static final int SCORING_THRESHOLD = 60;

    // ------------------------------------------------------------------ settings

    public static class Settings {
        public int startScore = 501;
        public boolean doubleOut = true;
        /** 1 = no sets, the match is played in legs only. */
        public int setsToWin = 1;
        /** Legs needed to win a set (or the match when setsToWin == 1). */
        public int legsToWinSet = 3;
        /** Ids from the player list (-1 = player without a profile). */
        public int[] playerIds = {-1, -1};
        public String[] playerNames = {"Player 1", "Player 2"};

        public Settings copy() {
            Settings s = new Settings();
            s.startScore = startScore;
            s.doubleOut = doubleOut;
            s.setsToWin = setsToWin;
            s.legsToWinSet = legsToWinSet;
            s.playerIds = playerIds.clone();
            s.playerNames = playerNames.clone();
            return s;
        }

        public String serialize() {
            return "v2," + startScore + "," + (doubleOut ? 1 : 0) + "," + setsToWin + "," + legsToWinSet
                    + "," + playerIds[0] + "," + clean(playerNames[0])
                    + "," + playerIds[1] + "," + clean(playerNames[1]);
        }

        public static Settings parse(String str) {
            String[] p = str.split(",", -1);
            if (p.length != 9 || !"v2".equals(p[0])) {
                throw new IllegalArgumentException("Unknown settings format: " + str);
            }
            Settings s = new Settings();
            s.startScore = Integer.parseInt(p[1]);
            s.doubleOut = "1".equals(p[2]);
            s.setsToWin = clamp(Integer.parseInt(p[3]), 1, 9);
            s.legsToWinSet = clamp(Integer.parseInt(p[4]), 1, 99);
            s.playerIds = new int[]{Integer.parseInt(p[5]), Integer.parseInt(p[7])};
            s.playerNames = new String[]{p[6], p[8]};
            return s;
        }

        /** Removes characters used as separators in saved data. */
        public static String clean(String name) {
            return name.replace(',', ' ').replace(';', ' ').replace('|', ' ').trim();
        }

        private static int clamp(int v, int min, int max) {
            return Math.max(min, Math.min(max, v));
        }
    }

    // ------------------------------------------------------------------ dart

    public static class Dart {
        /** 0 = miss, 1..20, 25 = bull. */
        public final int segment;
        /** 0 = miss, 1 = single, 2 = double, 3 = treble. */
        public final int multiplier;
        /** Hit position relative to the board centre (outer double edge = 1), NaN if unknown. */
        public final float nx, ny;

        public Dart(int segment, int multiplier, float nx, float ny) {
            if (segment == 0 || multiplier == 0) {
                segment = 0;
                multiplier = 0;
            }
            this.segment = segment;
            this.multiplier = multiplier;
            this.nx = nx;
            this.ny = ny;
        }

        public static Dart miss() {
            return new Dart(0, 0, Float.NaN, Float.NaN);
        }

        public int value() {
            return segment * multiplier;
        }

        public boolean isDouble() {
            return multiplier == 2;
        }

        public boolean hasPosition() {
            return !Float.isNaN(nx) && !Float.isNaN(ny);
        }

        /** Short label for lists, e.g. "T20", "D16", "5", "25", "Bull", "0". */
        public String shortLabel() {
            if (multiplier == 0) return "0";
            if (segment == 25) return multiplier == 2 ? "Bull" : "25";
            if (multiplier == 3) return "T" + segment;
            if (multiplier == 2) return "D" + segment;
            return String.valueOf(segment);
        }
    }

    // ------------------------------------------------------------------ turn history record

    public static class TurnRecord {
        public final int scored;
        public final int remaining;
        public final int darts;
        public final boolean bust;
        public final boolean checkout;

        TurnRecord(int scored, int remaining, int darts, boolean bust, boolean checkout) {
            this.scored = scored;
            this.remaining = remaining;
            this.darts = darts;
            this.bust = bust;
            this.checkout = checkout;
        }
    }

    // ------------------------------------------------------------------ actions

    private static final int A_DART = 0;
    private static final int A_NEXT = 1;

    private static class Action {
        final int type;
        final Dart dart;

        Action(int type, Dart dart) {
            this.type = type;
            this.dart = dart;
        }
    }

    private final Settings settings;
    private final List<Action> actions = new ArrayList<Action>();

    // ------------------------------------------------------------------ state derived from actions

    private int n;
    private int[] score, legs, sets;
    private int[] lastTurn;
    private boolean[] lastBust;
    private List<List<Dart>> lastDarts;
    private List<List<TurnRecord>> history;

    // statistics: whole match and current leg; "sc" = excluding finish
    private int[] points, darts, legPoints, legDarts;
    private int[] scPoints, scDarts, legScPoints, legScDarts;
    private int[] doubleAttempts, doubleHits;

    private int current;
    private List<Dart> turn;
    private int turnStart;
    private boolean turnCommitted;
    private boolean bust;
    private boolean legOver;
    private boolean matchOver;
    private boolean setJustEnded;
    private int legWinner;
    private int setNumber;
    private int legNumber;

    public Game(Settings settings) {
        this.settings = settings.copy();
        replay();
    }

    // ------------------------------------------------------------------ API for the UI

    /** Whether a dart can be thrown now (turn in progress, < 3 darts, no bust or checkout). */
    public boolean canThrow() {
        return !matchOver && !legOver && !turnCommitted && turn.size() < 3;
    }

    /** The turn is over (3 darts or bust) and waits for the next player. */
    public boolean isWaitingForNext() {
        return turnCommitted && !legOver && !matchOver;
    }

    public boolean throwDart(Dart d) {
        if (!canThrow()) return false;
        Action a = new Action(A_DART, d);
        actions.add(a);
        apply(a);
        return true;
    }

    /** "Next player" or "Next leg". Darts not thrown in the turn count as misses. */
    public boolean next() {
        if (matchOver) return false;
        Action a = new Action(A_NEXT, null);
        actions.add(a);
        apply(a);
        return true;
    }

    public boolean canUndo() {
        return !actions.isEmpty();
    }

    public boolean undo() {
        if (actions.isEmpty()) return false;
        actions.remove(actions.size() - 1);
        replay();
        return true;
    }

    // ------------------------------------------------------------------ getters

    public Settings getSettings() { return settings.copy(); }
    public int getPlayerCount() { return n; }
    public String getName(int p) { return settings.playerNames[p]; }
    public int getPlayerId(int p) { return settings.playerIds[p]; }
    public int getCurrent() { return current; }
    public int getScore(int p) { return score[p]; }
    public int getLegs(int p) { return legs[p]; }
    public int getSets(int p) { return sets[p]; }
    /** Score of the player's last turn, -1 if they have not thrown yet. */
    public int getLastTurn(int p) { return lastTurn[p]; }
    public boolean wasLastTurnBust(int p) { return lastBust[p]; }
    /** Darts of the player's last completed turn. */
    public List<Dart> getLastDarts(int p) { return Collections.unmodifiableList(lastDarts.get(p)); }
    public List<Dart> getTurnDarts() { return Collections.unmodifiableList(turn); }
    public int getTurnSum() {
        int s = 0;
        for (Dart d : turn) s += d.value();
        return s;
    }
    public boolean isBust() { return bust; }
    public boolean isTurnFinished() { return turnCommitted; }
    public boolean isLegOver() { return legOver; }
    public boolean isMatchOver() { return matchOver; }
    /** Whether the leg just won also finished a set. */
    public boolean isSetJustEnded() { return setJustEnded; }
    public int getLegWinner() { return legWinner; }
    public int getSetNumber() { return setNumber; }
    public int getLegNumber() { return legNumber; }
    public List<TurnRecord> getHistory(int p) { return Collections.unmodifiableList(history.get(p)); }

    /** Official 3-dart average for the match (all darts). -1 when there is no data. */
    public double getAverage(int p) { return avg(points[p], darts[p]); }
    /** Official 3-dart average for the current (or just finished) leg. */
    public double getLegAverage(int p) { return avg(legPoints[p], legDarts[p]); }
    /** Match average excluding turns started below {@link #SCORING_THRESHOLD}. */
    public double getScoringAverage(int p) { return avg(scPoints[p], scDarts[p]); }
    /** Leg average excluding turns started below {@link #SCORING_THRESHOLD}. */
    public double getLegScoringAverage(int p) { return avg(legScPoints[p], legScDarts[p]); }

    /** Darts thrown while the score was a one-dart finish (attempts at a double). */
    public int getDoubleAttempts(int p) { return doubleAttempts[p]; }
    public int getDoubleHits(int p) { return doubleHits[p]; }

    /** Darts left in the current turn. */
    public int getDartsLeft() {
        return canThrow() ? 3 - turn.size() : 0;
    }

    private static double avg(int pts, int d) {
        return d == 0 ? -1 : pts * 3.0 / d;
    }

    /** Whether the score can be finished with one dart (double out). */
    public static boolean isOneDartFinish(int s) {
        return s == 50 || (s >= 2 && s <= 40 && s % 2 == 0);
    }

    // ------------------------------------------------------------------ engine

    private void replay() {
        n = settings.playerNames.length;
        score = new int[n];
        legs = new int[n];
        sets = new int[n];
        lastTurn = new int[n];
        lastBust = new boolean[n];
        points = new int[n];
        darts = new int[n];
        legPoints = new int[n];
        legDarts = new int[n];
        scPoints = new int[n];
        scDarts = new int[n];
        legScPoints = new int[n];
        legScDarts = new int[n];
        doubleAttempts = new int[n];
        doubleHits = new int[n];
        history = new ArrayList<List<TurnRecord>>();
        lastDarts = new ArrayList<List<Dart>>();
        for (int i = 0; i < n; i++) {
            history.add(new ArrayList<TurnRecord>());
            lastDarts.add(new ArrayList<Dart>());
            lastTurn[i] = -1;
        }
        setNumber = 1;
        legNumber = 1;
        matchOver = false;
        setJustEnded = false;
        resetLeg();
        for (Action a : actions) apply(a);
    }

    private void resetLeg() {
        for (int i = 0; i < n; i++) {
            score[i] = settings.startScore;
            history.get(i).clear();
            legPoints[i] = 0;
            legDarts[i] = 0;
            legScPoints[i] = 0;
            legScDarts[i] = 0;
        }
        // Official rule: the throw alternates every leg, and every set is started by
        // the player who did not start the previous set (regardless of its length).
        current = ((setNumber - 1) + (legNumber - 1)) % n;
        legOver = false;
        legWinner = -1;
        startTurn();
    }

    private void startTurn() {
        turn = new ArrayList<Dart>();
        turnStart = score[current];
        turnCommitted = false;
        bust = false;
    }

    private void apply(Action a) {
        if (a.type == A_DART) {
            applyDart(a.dart);
        } else {
            applyNext();
        }
    }

    private void applyDart(Dart d) {
        if (settings.doubleOut && isOneDartFinish(score[current])) doubleAttempts[current]++;
        turn.add(d);
        int ns = score[current] - d.value();
        boolean isBust = ns < 0
                || (settings.doubleOut && ns == 1)
                || (ns == 0 && settings.doubleOut && !d.isDouble());
        if (isBust) {
            bust = true;
            score[current] = turnStart;
            commitTurn(3, true, false);
        } else {
            score[current] = ns;
            if (ns == 0) {
                if (settings.doubleOut) doubleHits[current]++;
                commitTurn(turn.size(), false, true);
                legWon(current);
            } else if (turn.size() == 3) {
                commitTurn(3, false, false);
            }
        }
    }

    private void applyNext() {
        if (legOver) {
            if (matchOver) return;
            if (setJustEnded) {
                setNumber++;
                legNumber = 1;
            } else {
                legNumber++;
            }
            setJustEnded = false;
            resetLeg();
            return;
        }
        if (!turnCommitted) commitTurn(3, false, false);
        current = (current + 1) % n;
        startTurn();
    }

    /** A bust counts as 3 darts, a checkout as the darts actually thrown. */
    private void commitTurn(int dartCount, boolean wasBust, boolean checkout) {
        int p = current;
        int scored = turnStart - score[p];
        points[p] += scored;
        darts[p] += dartCount;
        legPoints[p] += scored;
        legDarts[p] += dartCount;
        if (turnStart >= SCORING_THRESHOLD) {
            scPoints[p] += scored;
            scDarts[p] += dartCount;
            legScPoints[p] += scored;
            legScDarts[p] += dartCount;
        }
        lastTurn[p] = scored;
        lastBust[p] = wasBust;
        lastDarts.set(p, new ArrayList<Dart>(turn));
        history.get(p).add(new TurnRecord(scored, score[p], dartCount, wasBust, checkout));
        turnCommitted = true;
    }

    private void legWon(int p) {
        legOver = true;
        legWinner = p;
        legs[p]++;
        if (legs[p] >= settings.legsToWinSet) {
            sets[p]++;
            if (sets[p] >= settings.setsToWin) {
                matchOver = true; // legs are kept so the final score stays visible
            } else {
                setJustEnded = true;
                for (int i = 0; i < n; i++) legs[i] = 0;
            }
        }
    }

    // ------------------------------------------------------------------ save / restore

    public String serializeActions() {
        StringBuilder sb = new StringBuilder();
        for (Action a : actions) {
            if (sb.length() > 0) sb.append(';');
            if (a.type == A_NEXT) {
                sb.append('N');
            } else {
                Dart d = a.dart;
                sb.append('D').append(d.segment).append(':').append(d.multiplier).append(':')
                        .append(d.hasPosition() ? Float.toString(d.nx) : "x").append(':')
                        .append(d.hasPosition() ? Float.toString(d.ny) : "x");
            }
        }
        return sb.toString();
    }

    /** Rebuilds a game from saved data. Throws on corrupted data. */
    public static Game restore(String settingsStr, String actionsStr) {
        try{
            Game g = new Game(Settings.parse(settingsStr));
            if (actionsStr != null && actionsStr.length() > 0) {
                for (String t : actionsStr.split(";")) {
                    if (t.equals("N")) {
                        g.actions.add(new Action(A_NEXT, null));
                    } else if (t.startsWith("D")) {
                        String[] p = t.substring(1).split(":");
                        float nx = "x".equals(p[2]) ? Float.NaN : Float.parseFloat(p[2]);
                        float ny = "x".equals(p[3]) ? Float.NaN : Float.parseFloat(p[3]);
                        g.actions.add(new Action(A_DART,
                                new Dart(Integer.parseInt(p[0]), Integer.parseInt(p[1]), nx, ny)));
                    }
                }
                g.replay();
            }
            return g;
        } catch (Exception e){
            throw new IllegalArgumentException("Corrupted saved game",e);
        }
    }
}
