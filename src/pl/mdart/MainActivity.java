package pl.mdart;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.text.Html;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

import static pl.mdart.I18n.t;

/**
 * The only screen of the app: score panel on the left, dartboard on the right.
 * The UI is built in code (no layout files) and scaled with {@link Ui#px}.
 */
public class MainActivity extends Activity implements DartboardView.Listener {

    static final String TAG = "MDart";
    private static final String PREFS = "game";
    /** Delay (ms) after a finished turn (3 darts or bust) before the next player is up. */
    private static final long AUTO_NEXT_MS = 2000;
    private static final String MUTED_HEX = "#8D95A1";

    private Game game;

    private final Handler handler = new Handler();
    private boolean autoNextPending;
    private final Runnable autoNext = new Runnable() {
        @Override
        public void run() {
            autoNextPending = false;
            if (game.isWaitingForNext()) {
                game.next();
                changed();
            }
        }
    };

    private DartboardView board;
    private TextView title, subtitle;
    private LinearLayout cardsBox;
    private PlayerCard[] cards;
    private TextView turnHeader, turnSum, hint;
    private final TextView[] slots = new TextView[3];
    private LinearLayout historyHeader, historyRows;
    private ScrollView historyScroll;
    private TextView missBtn, undoBtn, nextBtn;

    private DartsAudioManager audio;
    private boolean setMusicPlaying = false;

    private static boolean isMusicSet(int n){
        int[] tab = {1,2,4,5,7};
        for (int m : tab) {
            if(n == m) return true;
        }
        return false;
    }

    private static class PlayerCard {
        LinearLayout root;
        TextView name, badge, stats, avg, avgNoFinish, last, score;
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        Ui.init(dm.widthPixels, dm.heightPixels);
        I18n.init(this);

        audio = new DartsAudioManager(this);
        
        boolean restored = loadGame();
        buildScreen();
        if (!restored) showNewGameDialog();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUi();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        cancelAutoNext();
        saveGame();
        refresh();
    }

    /** Android 4.0 tablets cannot hide the system bar - it can only be dimmed. */
    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LOW_PROFILE);
    }

    // ------------------------------------------------------------------ saving

    /** @return true when a saved game was loaded */
    private boolean loadGame() {
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        String s = p.getString("settings", null);
        if (s != null) {
            try {
                game = Game.restore(s, p.getString("actions", ""));
                return true;
            } catch (RuntimeException e) {
                Log.w(TAG, "Could not read the saved game", e);
                p.edit().remove("settings").remove("actions").apply();
                Toast.makeText(this,t("Saved game was corrupted and deleted.","Zapisana gra była uszkodzona i usunięta."), Toast.LENGTH_SHORT).show();
            }
        }
        game = new Game(new Game.Settings());
        return false;
    }

    private void saveGame() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString("settings", game.getSettings().serialize())
                .putString("actions", game.serializeActions())
                .apply();
    }

    // ------------------------------------------------------------------ building the UI

    /** (Re)builds the whole screen, e.g. after a language change. */
    private void buildScreen() {
        setContentView(buildUi());
        rebuildPlayers();
        refresh();
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(Ui.BG);

        // ---- left panel
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.px(14);
        left.setPadding(pad, pad, pad, pad);
        root.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 34));

        // header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        title = Ui.text(this, 22, Ui.TEXT, Ui.condensed);
        title.setSingleLine(true);
        subtitle = Ui.text(this, 12, Ui.MUTED, Typeface.DEFAULT);
        subtitle.setPadding(0, Ui.px(4), 0, 0);
        titles.addView(title);
        titles.addView(subtitle);
        header.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        // shows the flag of the language you switch TO
        FlagView lang = new FlagView(this, I18n.isPolish() ? FlagView.UK : FlagView.PL);
        lang.setBackgroundDrawable(Ui.pressable(
                Ui.rect(Ui.PANEL, Ui.BORDER, 1, 8), Ui.rect(Ui.PANEL_PRESSED, Ui.BORDER, 1, 8)));
        lang.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                I18n.set(MainActivity.this, I18n.isPolish() ? I18n.EN : I18n.PL);
                buildScreen();
            }
        });
        LinearLayout.LayoutParams langLp = new LinearLayout.LayoutParams(Ui.px(52), Ui.px(44));
        langLp.leftMargin = Ui.px(8);
        header.addView(lang, langLp);

        TextView newGame = Ui.button(this, t("New game", "Nowa gra"), false);
        newGame.setTextSize(TypedValue.COMPLEX_UNIT_PX, 14 * Ui.scale);
        newGame.setPadding(Ui.px(14), 0, Ui.px(14), 0);
        newGame.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showNewGameDialog();
            }
        });
        LinearLayout.LayoutParams ngLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.px(44));
        ngLp.leftMargin = Ui.px(8);
        header.addView(newGame, ngLp);
        left.addView(header);

        // player cards
        cardsBox = new LinearLayout(this);
        cardsBox.setOrientation(LinearLayout.VERTICAL);
        left.addView(cardsBox, marginTop(10));

        // current turn
        LinearLayout turnBox = new LinearLayout(this);
        turnBox.setOrientation(LinearLayout.VERTICAL);
        turnBox.setBackgroundDrawable(Ui.rect(Ui.PANEL, Ui.BORDER, 1, 10));
        int tp = Ui.px(12);
        turnBox.setPadding(tp, tp, tp, tp);
        LinearLayout turnTop = new LinearLayout(this);
        turnTop.setGravity(Gravity.CENTER_VERTICAL);
        turnHeader = Ui.text(this, 12, Ui.MUTED, Typeface.DEFAULT);
        turnHeader.setSingleLine(true);
        turnHeader.setEllipsize(TextUtils.TruncateAt.END);
        turnSum = Ui.text(this, 22, Ui.TEXT, Ui.condensed);
        turnTop.addView(turnHeader, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        turnTop.addView(turnSum);
        turnBox.addView(turnTop);
        LinearLayout slotRow = new LinearLayout(this);
        for (int i = 0; i < 3; i++) {
            TextView s = Ui.text(this, 12, Ui.MUTED, Typeface.DEFAULT);
            s.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.px(46), 1);
            if (i > 0) lp.leftMargin = Ui.px(8);
            slotRow.addView(s, lp);
            slots[i] = s;
        }
        turnBox.addView(slotRow, marginTop(8));
        hint = Ui.text(this, 13, Ui.TEXT_DIM, Typeface.DEFAULT);
        hint.setPadding(0, Ui.px(8), 0, 0);
        turnBox.addView(hint);
        left.addView(turnBox, marginTop(8));

        // leg history table
        LinearLayout historyBox = new LinearLayout(this);
        historyBox.setOrientation(LinearLayout.VERTICAL);
        historyBox.setBackgroundDrawable(Ui.rect(Ui.PANEL, Ui.BORDER, 1, 10));
        historyBox.setPadding(0, Ui.px(6), 0, Ui.px(6));
        historyHeader = new LinearLayout(this);
        historyHeader.setOrientation(LinearLayout.VERTICAL);
        historyBox.addView(historyHeader);
        historyScroll = new ScrollView(this);
        historyScroll.setFillViewport(true);
        historyRows = new LinearLayout(this);
        historyRows.setOrientation(LinearLayout.VERTICAL);
        historyScroll.addView(historyRows);
        historyBox.addView(historyScroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        hlp.topMargin = Ui.px(8);
        left.addView(historyBox, hlp);

        // buttons
        LinearLayout btnRow = new LinearLayout(this);
        missBtn = Ui.button(this, t("Miss (0)", "Pudło (0)"), false);
        undoBtn = Ui.button(this, t("Undo", "Cofnij"), false);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, Ui.px(46), 1);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, Ui.px(46), 1);
        b2.leftMargin = Ui.px(8);
        btnRow.addView(missBtn, b1);
        btnRow.addView(undoBtn, b2);
        left.addView(btnRow, marginTop(8));

        nextBtn = Ui.button(this, "", true);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.px(46));
        nlp.topMargin = Ui.px(8);
        left.addView(nextBtn, nlp);

        missBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                registerDart(Game.Dart.miss());
            }
        });
        undoBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cancelAutoNext();
                if (game.undo()) changed();
            }
        });
        nextBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cancelAutoNext();
                if (game.isSetJustEnded() || game.isMatchOver()){
                    audio.stopSetMusic();
                    setMusicPlaying = false;
                }
                if (game.isMatchOver()) {
                    showNewGameDialog();
                } else if (game.next()) {
                    changed();
                }
            }
        });

        // ---- separator and board
        View sep = new View(this);
        sep.setBackgroundColor(Ui.BORDER);
        root.addView(sep, new LinearLayout.LayoutParams(Math.max(1, Ui.px(1)), LinearLayout.LayoutParams.MATCH_PARENT));

        board = new DartboardView(this);
        board.setListener(this);
        root.addView(board, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 66));

        return root;
    }

    private LinearLayout.LayoutParams marginTop(float m) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.px(m);
        return lp;
    }

    /** Player cards and the table header depend on the players - rebuilt for every new game. */
    private void rebuildPlayers() {
        int n = game.getPlayerCount();
        cardsBox.removeAllViews();
        cards = new PlayerCard[n];
        for (int i = 0; i < n; i++) {
            PlayerCard c = new PlayerCard();
            c.root = new LinearLayout(this);
            c.root.setOrientation(LinearLayout.HORIZONTAL);
            c.root.setGravity(Gravity.CENTER_VERTICAL);
            c.root.setPadding(Ui.px(14), Ui.px(10), Ui.px(14), Ui.px(10));

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            LinearLayout nameRow = new LinearLayout(this);
            nameRow.setGravity(Gravity.CENTER_VERTICAL);
            c.name = Ui.text(this, 17, Ui.TEXT, Ui.bold);
            c.name.setText(name(i));
            c.name.setSingleLine(true);
            c.name.setEllipsize(TextUtils.TruncateAt.END);
            c.badge = Ui.text(this, 10, Ui.BLACK, Ui.bold);
            c.badge.setPadding(Ui.px(7), Ui.px(3), Ui.px(7), Ui.px(3));
            c.badge.setSingleLine(true);
            nameRow.addView(c.name, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 0));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.leftMargin = Ui.px(8);
            nameRow.addView(c.badge, blp);
            info.addView(nameRow);
            c.stats = infoLine(info, 14, Ui.TEXT, Ui.condensed, 7);
            c.avg = infoLine(info, 14, Ui.TEXT, Ui.condensed, 4);
            c.avgNoFinish = infoLine(info, 14, Ui.TEXT, Ui.condensed, 4);
            c.last = infoLine(info, 12, Ui.TEXT_DIM, Typeface.DEFAULT, 6);
            c.root.addView(info, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

            c.score = Ui.text(this, 62, Ui.TEXT, Ui.condensed);
            c.score.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            c.root.addView(c.score);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.topMargin = Ui.px(8);
            cardsBox.addView(c.root, lp);
            cards[i] = c;
        }

        // table header: DARTS | player (SCORED, LEFT)
        historyHeader.removeAllViews();
        LinearLayout row1 = new LinearLayout(this);
        LinearLayout row2 = new LinearLayout(this);
        row1.addView(cell(t("DARTS", "RZUTKI"), 11, Ui.MUTED, true), weight(1));
        row2.addView(cell("", 10, Ui.MUTED, false), weight(1));
        for (int i = 0; i < n; i++) {
            row1.addView(cell(name(i).toUpperCase(Locale.getDefault()), 11, Ui.TEXT_DIM, true), weight(2));
            row2.addView(cell(t("SCORED", "RZUT"), 10, Ui.MUTED, true), weight(1));
            row2.addView(cell(t("LEFT", "ZOST."), 10, Ui.MUTED, true), weight(1));
        }
        historyHeader.addView(row1);
        LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r2.topMargin = Ui.px(4);
        r2.bottomMargin = Ui.px(6);
        historyHeader.addView(row2, r2);
        View line = new View(this);
        line.setBackgroundColor(Ui.BORDER);
        historyHeader.addView(line, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Ui.px(1))));
    }

    /** Player name; players without a profile get a translated default name. */
    private String name(int p) {
        return game.getPlayerId(p) < 0 ? t("Player ", "Gracz ") + (p + 1) : game.getName(p);
    }

    private TextView infoLine(LinearLayout parent, float size, int color, Typeface tf, float top) {
        TextView t = Ui.text(this, size, color, tf);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(0, Ui.px(top), 0, 0);
        parent.addView(t);
        return t;
    }

    private TextView cell(String s, float size, int color, boolean bold) {
        TextView t = Ui.text(this, size, color, bold ? Ui.bold : Typeface.DEFAULT);
        t.setText(s);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    // ------------------------------------------------------------------ darts and automatic player change

    @Override
    public void onHit(Game.Dart dart) {
        registerDart(dart);
    }

    /**
     * Registers a dart. If the turn is already over (waiting for the player change),
     * moves to the next player first - no need to wait for the timer.
     */
    private void registerDart(Game.Dart dart) {
        if (game.isWaitingForNext()) {
            cancelAutoNext();
            game.next();
        }
        if (!game.throwDart(dart)) return;
        if (game.isWaitingForNext()) {
            autoNextPending = true;
            handler.postDelayed(autoNext, AUTO_NEXT_MS);
        }
        changed();
    }

    private void cancelAutoNext() {
        handler.removeCallbacks(autoNext);
        autoNextPending = false;
    }

    // ------------------------------------------------------------------ refreshing

    private void changed() {
        saveGame();
        refresh();
    }

    private void refresh() {
        Game.Settings s = game.getSettings();
        int n = game.getPlayerCount();
        int cur = game.getCurrent();
        boolean withSets = s.setsToWin > 1;

        if ((game.isSetJustEnded() || game.isMatchOver()) && !setMusicPlaying && isMusicSet(game.getSetNumber())) {
            audio.playSetWin();
            setMusicPlaying = true;
        }

        // header
        if (game.isMatchOver()) {
            title.setText(s.startScore + " · " + t("MATCH OVER", "KONIEC MECZU"));
        } else if (withSets) {
            title.setText(s.startScore + " · SET " + game.getSetNumber() + " · LEG " + game.getLegNumber());
        } else {
            title.setText(s.startScore + " · LEG " + game.getLegNumber());
        }
        subtitle.setText(describe(s));

        // cards
        for (int i = 0; i < n; i++) {
            PlayerCard c = cards[i];
            boolean active = i == cur && !game.isLegOver();
            boolean winner = game.isLegOver() && game.getLegWinner() == i;
            c.root.setBackgroundDrawable(active
                    ? Ui.rect(Ui.ACCENT_BG, Ui.ACCENT, 2, 10)
                    : Ui.rect(Ui.PANEL, winner ? Ui.GREEN : Ui.BORDER, winner ? 2 : 1, 10));
            if (active) {
                c.badge.setText(t("THROWING", "RZUCA"));
                c.badge.setBackgroundDrawable(Ui.rect(Ui.ACCENT, 0, 0, 4));
                c.badge.setVisibility(View.VISIBLE);
            } else if (winner) {
                c.badge.setText(game.isMatchOver() ? t("WON THE MATCH", "WYGRAŁ MECZ")
                        : game.isSetJustEnded() ? t("WON THE SET", "WYGRAŁ SET")
                        : t("WON THE LEG", "WYGRAŁ LEG"));
                c.badge.setBackgroundDrawable(Ui.rect(Ui.GREEN, 0, 0, 4));
                c.badge.setVisibility(View.VISIBLE);
            } else {
                c.badge.setVisibility(View.GONE);
            }

            StringBuilder st = new StringBuilder();
            if (withSets) st.append(label(t("Sets", "Sety"))).append(' ').append(game.getSets(i)).append(gap());
            st.append(label(t("Legs", "Legi"))).append(' ').append(game.getLegs(i));
            if (s.doubleOut) {
                int att = game.getDoubleAttempts(i), hit = game.getDoubleHits(i);
                st.append(gap()).append(label(t("Doubles", "Double"))).append(' ');
                if (att == 0) {
                    st.append("—");
                } else {
                    st.append(Math.round(hit * 100f / att)).append("% ")
                            .append(label("(" + hit + "/" + att + ")"));
                }
            }
            c.stats.setText(Html.fromHtml(st.toString()));
            c.avg.setText(Html.fromHtml(label(t("Avg leg", "Śr. leg")) + " " + fmt(game.getLegAverage(i))
                    + gap() + label(t("match", "mecz")) + " " + fmt(game.getAverage(i))));
            c.avgNoFinish.setText(Html.fromHtml(label(t("Excl. finish: leg", "Bez końcówki: leg"))
                    + " " + fmt(game.getLegScoringAverage(i))
                    + gap() + label(t("match", "mecz")) + " " + fmt(game.getScoringAverage(i))));
            c.last.setText(t("Last: ", "Ostatnio: ") + lastTurnText(i));
            c.score.setText(String.valueOf(game.getScore(i)));
            c.score.setTextColor(active ? Ui.TEXT : Ui.TEXT_DIM);
        }

        // current turn
        List<Game.Dart> darts = game.getTurnDarts();
        int dartNo = Math.min(darts.size() + 1, 3);
        turnHeader.setText(t("Turn", "Kolejka") + " · " + name(cur) + " · " + t("dart", "rzutka") + " " + dartNo + "/3");
        turnSum.setText(String.valueOf(game.getTurnSum()));
        turnSum.setTextColor(game.isBust() ? Ui.RED : Ui.TEXT);
        boolean canThrow = game.canThrow();
        String dartWord = t("dart", "rzutka");
        for (int i = 0; i < 3; i++) {
            TextView sl = slots[i];
            if (i < darts.size()) {
                Game.Dart d = darts.get(i);
                sl.setText(Html.fromHtml("<b>" + I18n.dart(d) + "</b><br/><small>" + d.value() + "</small>"));
                sl.setTextColor(Ui.TEXT);
                sl.setBackgroundDrawable(Ui.rect(0xFF232831, Ui.BORDER, 1, 8));
            } else if (canThrow && i == darts.size()) {
                sl.setText(Html.fromHtml("<font color='#F2B630'>&#8226;</font><br/>" + dartWord + " " + (i + 1)));
                sl.setTextColor(Ui.TEXT);
                sl.setBackgroundDrawable(Ui.dashed(0xFF1F1D17, Ui.ACCENT, 1, 8));
            } else {
                sl.setText(dartWord + " " + (i + 1));
                sl.setTextColor(Ui.MUTED);
                sl.setBackgroundDrawable(Ui.rect(0xFF191C22, Ui.BORDER, 1, 8));
            }
        }
        updateHint(s, cur, darts);

        // buttons
        boolean canEnter = canThrow || game.isWaitingForNext();
        Ui.setEnabled(missBtn, canEnter);
        Ui.setEnabled(undoBtn, game.canUndo());
        if (game.isMatchOver()) nextBtn.setText(t("New game", "Nowa gra"));
        else if (game.isLegOver()) nextBtn.setText(game.isSetJustEnded() ? t("Next set", "Następny set") : t("Next leg", "Następny leg"));
        else nextBtn.setText(t("Next player", "Następny gracz"));

        refreshHistory(s, n);

        board.setDarts(darts);
        board.setAccepting(canEnter);
    }

    private static String label(String s) {
        return "<font color='" + MUTED_HEX + "'>" + TextUtils.htmlEncode(s) + "</font>";
    }

    private static String gap() {
        return "&nbsp;&nbsp;&nbsp;";
    }

    private static String fmt(double avg) {
        return avg < 0 ? "—" : String.format(Locale.US, "%.2f", avg);
    }

    /** E.g. "20, T1, Bull (73)" or "T20, T20 (BUST)". */
    private String lastTurnText(int p) {
        if (game.getLastTurn(p) < 0) return "—";
        StringBuilder sb = new StringBuilder();
        for (Game.Dart d : game.getLastDarts(p)) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(d.shortLabel());
        }
        if (sb.length() == 0) sb.append("—");
        sb.append(game.wasLastTurnBust(p) ? " (BUST)" : " (" + game.getLastTurn(p) + ")");
        return sb.toString();
    }

    private void updateHint(Game.Settings s, int cur, List<Game.Dart> darts) {
        int color = Ui.TEXT_DIM;
        String msg;
        if (game.isMatchOver()) {
            String w = name(game.getLegWinner());
            msg = t(w + " wins the match!", "Mecz wygrywa " + w + "!");
            color = Ui.GREEN;
        } else if (game.isLegOver()) {
            String w = name(game.getLegWinner());
            msg = game.isSetJustEnded()
                    ? t("Set to " + w + "!", "Set dla: " + w + "!")
                    : t("Leg to " + w + "!", "Leg dla: " + w + "!");
            color = Ui.GREEN;
        } else if (game.isBust()) {
            msg = t("BUST! Score goes back to ", "BUST! Wynik wraca do ") + game.getScore(cur) + ".";
            color = Ui.RED;
        } else if (game.isTurnFinished()) {
            String next = name((cur + 1) % game.getPlayerCount());
            msg = autoNextPending
                    ? t(next + " is up next…", "Za chwilę rzuca " + next + "…")
                    : t("Turn over – " + next + " to throw.", "Koniec kolejki – rzuca " + next + ".");
        } else {
            String co = s.doubleOut ? Checkout.suggest(game.getScore(cur), game.getDartsLeft()) : null;
            if (co != null) {
                msg = t("Checkout: ", "Zamknięcie: ") + co;
                color = Ui.ACCENT;
            } else if (darts.isEmpty()) {
                msg = t("First dart – good luck!", "Pierwsza rzutka – powodzenia!");
            } else {
                msg = t("Remaining: ", "Zostało: ") + game.getScore(cur);
            }
        }
        hint.setText(msg);
        hint.setTextColor(color);
    }

    private void refreshHistory(Game.Settings s, int n) {
        historyRows.removeAllViews();
        int rounds = 0;
        for (int i = 0; i < n; i++) rounds = Math.max(rounds, game.getHistory(i).size());

        // starting row
        LinearLayout first = historyRow();
        first.addView(cell("0", 13, Ui.MUTED, false), weight(1));
        for (int i = 0; i < n; i++) {
            first.addView(cell("", 13, Ui.TEXT, false), weight(1));
            first.addView(cell(String.valueOf(s.startScore), 14, Ui.TEXT, true), weight(1));
        }
        historyRows.addView(first);

        for (int r = 0; r < rounds; r++) {
            LinearLayout row = historyRow();
            row.addView(cell(String.valueOf((r + 1) * 3), 13, Ui.MUTED, false), weight(1));
            for (int i = 0; i < n; i++) {
                List<Game.TurnRecord> h = game.getHistory(i);
                if (r < h.size()) {
                    Game.TurnRecord tr = h.get(r);
                    int col = tr.bust ? Ui.RED : tr.checkout ? Ui.GREEN : Ui.TEXT_DIM;
                    row.addView(cell(tr.bust ? "BUST" : String.valueOf(tr.scored), 13, col, false), weight(1));
                    row.addView(cell(String.valueOf(tr.remaining), 14, Ui.TEXT, true), weight(1));
                } else {
                    row.addView(cell("", 13, Ui.TEXT, false), weight(1));
                    row.addView(cell("", 14, Ui.TEXT, false), weight(1));
                }
            }
            historyRows.addView(row);
        }
        historyScroll.post(new Runnable() {
            @Override
            public void run() {
                historyScroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    private LinearLayout historyRow() {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, Ui.px(5), 0, Ui.px(5));
        return row;
    }

    private static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w);
    }

    /** E.g. "Double out · first to 3 legs". */
    static String describe(Game.Settings s) {
        StringBuilder b = new StringBuilder();
        b.append(s.doubleOut ? "Double out" : t("Any finish", "Dowolne zakończenie"));
        int l = s.legsToWinSet;
        String legs = t(l == 1 ? "first to 1 leg" : "first to " + l + " legs",
                l == 1 ? "do 1 wygranego lega" : "do " + l + " wygranych legów");
        if (s.setsToWin > 1) {
            b.append(t(" · sets: ", " · set ")).append(legs)
                    .append(t(" · match: first to " + s.setsToWin + " sets",
                            " · mecz do " + s.setsToWin + " wygranych setów"));
        } else {
            b.append(t(" · ", " · mecz ")).append(legs);
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ new game

    private void showNewGameDialog() {
        NewGameDialog.show(this, game.getSettings(), new NewGameDialog.Callback() {
            @Override
            public void onStart(Game.Settings settings) {
                cancelAutoNext();
                audio.stopSetMusic();
                setMusicPlaying = false;
                game = new Game(settings);
                rebuildPlayers();
                changed();
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        audio.release();
    }
}
