package pl.mdart;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.text.InputFilter;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

import static pl.mdart.I18n.t;

/**
 * "New game" dialog: pick two players (players can be added, renamed and deleted here),
 * the starting score, the finish rule, sets and legs.
 */
final class NewGameDialog {

    interface Callback {
        void onStart(Game.Settings settings);
    }

    private static final int PLAYERS_PER_ROW = 3;

    private final Activity act;
    private final Callback cb;
    private final PlayerStore store;
    /** Selected players in order: the first one starts the match. */
    private final List<Integer> selected = new ArrayList<Integer>();

    private LinearLayout playerGrid;
    private TextView swapBtn;
    private Choice start, out, sets, legs;

    static void show(Activity act, Game.Settings current, Callback cb) {
        new NewGameDialog(act, cb).open(current);
    }

    private NewGameDialog(Activity act, Callback cb) {
        this.act = act;
        this.cb = cb;
        this.store = new PlayerStore(act);
    }

    // ------------------------------------------------------------------ choice row

    /** A row of buttons for picking one of several values. */
    private final class Choice {
        final int[] values;
        final TextView[] chips;
        final TextView label;
        Runnable onChange;
        int selectedIdx;

        Choice(LinearLayout parent, String labelText, int[] values, String[] labels, int current) {
            this.values = values;
            this.chips = new TextView[values.length];
            label = sectionLabel(parent, labelText);

            LinearLayout row = new LinearLayout(act);
            for (int i = 0; i < values.length; i++) {
                final int idx = i;
                TextView c = chip(labels[i]);
                c.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        select(idx);
                        if (onChange != null) onChange.run();
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.px(44), 1);
                if (i > 0) lp.leftMargin = Ui.px(6);
                row.addView(c, lp);
                chips[i] = c;
                if (values[i] == current) selectedIdx = i;
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = Ui.px(6);
            parent.addView(row, rlp);
            select(selectedIdx);
        }

        void select(int idx) {
            selectedIdx = idx;
            for (int i = 0; i < chips.length; i++) styleChip(chips[i], i == idx);
        }

        int value() {
            return values[selectedIdx];
        }
    }

    private static String[] numbers(int[] values) {
        String[] s = new String[values.length];
        for (int i = 0; i < values.length; i++) s[i] = String.valueOf(values[i]);
        return s;
    }

    // ------------------------------------------------------------------ building the dialog

    private void open(Game.Settings current) {
        for (int id : current.playerIds) {
            if (store.byId(id) != null && !selected.contains(id)) selected.add(id);
        }

        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.px(20);
        box.setPadding(p, Ui.px(6), p, p);
        box.setBackgroundColor(Ui.BG);

        // players
        LinearLayout playersHeader = new LinearLayout(act);
        playersHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView pl = Ui.text(act, 13, Ui.MUTED, Ui.bold);
        pl.setText(t("Players – pick two, the first one starts the match",
                "Gracze – wybierz dwóch, pierwszy zaczyna mecz"));
        playersHeader.addView(pl, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        swapBtn = Ui.button(act, t("Swap order", "Zamień kolejność"), false);
        swapBtn.setTextSize(TypedValue.COMPLEX_UNIT_PX, 13 * Ui.scale);
        swapBtn.setPadding(Ui.px(12), 0, Ui.px(12), 0);
        swapBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (selected.size() == 2) {
                    selected.add(selected.remove(0));
                    rebuildPlayers();
                }
            }
        });
        playersHeader.addView(swapBtn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.px(34)));
        LinearLayout.LayoutParams phl = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        phl.topMargin = Ui.px(14);
        box.addView(playersHeader, phl);

        playerGrid = new LinearLayout(act);
        playerGrid.setOrientation(LinearLayout.VERTICAL);
        box.addView(playerGrid);
        TextView tip = Ui.text(act, 11, Ui.MUTED, Typeface.DEFAULT);
        tip.setText(t("Long-press a player to rename or delete them.",
                "Przytrzymaj gracza, aby zmienić nazwę lub go usunąć."));
        tip.setPadding(0, Ui.px(6), 0, 0);
        box.addView(tip);
        rebuildPlayers();

        // rules
        int[] starts = {101, 201, 301, 401, 501, 701};
        start = new Choice(box, t("Starting score", "Punkty startowe"), starts, numbers(starts), current.startScore);
        out = new Choice(box, t("Finish", "Zakończenie"), new int[]{1, 0},
                new String[]{"Double out", t("Any", "Dowolne")}, current.doubleOut ? 1 : 0);
        int[] setValues = {1, 2, 3, 4, 5};
        sets = new Choice(box, t("Sets to win the match (1 = legs only)",
                "Sety do wygrania meczu (1 = gra tylko na legi)"), setValues, numbers(setValues), current.setsToWin);
        int[] legValues = {1, 2, 3, 4, 5, 6, 7, 8, 9};
        legs = new Choice(box, "", legValues, numbers(legValues), current.legsToWinSet);
        sets.onChange = new Runnable() {
            @Override
            public void run() {
                updateLegsLabel();
            }
        };
        updateLegsLabel();

        ScrollView scroll = new ScrollView(act);
        scroll.addView(box);

        TextView title = Ui.text(act, 20, Ui.TEXT, Typeface.DEFAULT_BOLD);
        title.setText(t("New game", "Nowa gra"));
        title.setPadding(p, p, p, Ui.px(4));
        title.setBackgroundColor(Ui.BG);

        final AlertDialog dialog = new AlertDialog.Builder(act, AlertDialog.THEME_HOLO_DARK)
                .setCustomTitle(title)
                .setView(scroll)
                .setNegativeButton(t("Cancel", "Anuluj"), null)
                .setPositiveButton("Start", null)
                .create();
        dialog.show();
        DisplayMetrics dm = act.getResources().getDisplayMetrics();
        dialog.getWindow().setLayout((int) (Math.max(dm.widthPixels, dm.heightPixels) * 0.55f),
                WindowManager.LayoutParams.WRAP_CONTENT);
        // custom "Start" handler, so the dialog stays open until two players are picked
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (selected.size() < 2) {
                    toast(t("Pick two players", "Wybierz dwóch graczy"));
                    return;
                }
                Game.Settings s = new Game.Settings();
                s.startScore = start.value();
                s.doubleOut = out.value() == 1;
                s.setsToWin = sets.value();
                s.legsToWinSet = legs.value();
                for (int i = 0; i < 2; i++) {
                    PlayerStore.Player pl = store.byId(selected.get(i));
                    s.playerIds[i] = pl.id;
                    s.playerNames[i] = pl.name;
                }
                dialog.dismiss();
                cb.onStart(s);
            }
        });
    }

    private void updateLegsLabel() {
        legs.label.setText(sets.value() > 1
                ? t("Legs to win a set", "Legi do wygrania seta")
                : t("Legs to win the match", "Legi do wygrania meczu"));
    }

    private void rebuildPlayers() {
        playerGrid.removeAllViews();
        List<View> cells = new ArrayList<View>();
        for (final PlayerStore.Player pl : store.all()) {
            int order = selected.indexOf(pl.id);
            TextView c = chip(order >= 0 ? (order + 1) + ". " + pl.name : pl.name);
            c.setSingleLine(true);
            c.setEllipsize(TextUtils.TruncateAt.END);
            styleChip(c, order >= 0);
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    togglePlayer(pl.id);
                }
            });
            c.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    editPlayer(pl);
                    return true;
                }
            });
            cells.add(c);
        }
        TextView add = chip(t("+ New player", "+ Nowy gracz"));
        add.setTextColor(Ui.ACCENT);
        add.setBackgroundDrawable(Ui.dashed(Ui.PANEL, Ui.ACCENT, 1, 8));
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editPlayer(null);
            }
        });
        cells.add(add);

        LinearLayout row = null;
        for (int i = 0; i < cells.size(); i++) {
            if (i % PLAYERS_PER_ROW == 0) {
                row = new LinearLayout(act);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = Ui.px(6);
                playerGrid.addView(row, rlp);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.px(44), 1);
            if (i % PLAYERS_PER_ROW > 0) lp.leftMargin = Ui.px(6);
            row.addView(cells.get(i), lp);
        }
        // pad the last row so all buttons have the same width
        int rest = cells.size() % PLAYERS_PER_ROW;
        if (rest > 0) {
            for (int i = rest; i < PLAYERS_PER_ROW; i++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.px(44), 1);
                lp.leftMargin = Ui.px(6);
                row.addView(new View(act), lp);
            }
        }
        Ui.setEnabled(swapBtn, selected.size() == 2);
    }

    private void togglePlayer(int id) {
        Integer key = id;
        if (selected.contains(key)) {
            selected.remove(key);
        } else if (selected.size() < 2) {
            selected.add(key);
        } else {
            selected.set(1, key); // two already picked - replace the second one
        }
        rebuildPlayers();
    }

    /** Adds a player (pl == null) or edits an existing one. */
    private void editPlayer(final PlayerStore.Player pl) {
        final EditText input = new EditText(act);
        input.setSingleLine(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(PlayerStore.MAX_NAME)});
        input.setHint(t("Name or nickname", "Imię lub ksywka"));
        if (pl != null) {
            input.setText(pl.name);
            input.setSelection(pl.name.length());
        }
        AlertDialog.Builder b = new AlertDialog.Builder(act, AlertDialog.THEME_HOLO_DARK)
                .setTitle(pl == null ? t("New player", "Nowy gracz") : t("Edit player", "Edytuj gracza"))
                .setView(input)
                .setNegativeButton(t("Cancel", "Anuluj"), null)
                .setPositiveButton(pl == null ? t("Add", "Dodaj") : t("Save", "Zapisz"), null);
        if (pl != null) {
            b.setNeutralButton(t("Delete", "Usuń"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    confirmDelete(pl);
                }
            });
        }
        final AlertDialog d = b.create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String name = PlayerStore.sanitize(input.getText().toString());
                if (name.length() == 0) {
                    toast(t("Enter a name", "Podaj nazwę gracza"));
                    return;
                }
                if (store.nameTaken(name, pl == null ? -1 : pl.id)) {
                    toast(t("A player with this name already exists", "Gracz o tej nazwie już istnieje"));
                    return;
                }
                if (pl == null) {
                    PlayerStore.Player added = store.add(name);
                    if (selected.size() < 2) selected.add(added.id);
                } else {
                    store.rename(pl, name);
                }
                d.dismiss();
                rebuildPlayers();
            }
        });
    }

    private void confirmDelete(final PlayerStore.Player pl) {
        new AlertDialog.Builder(act, AlertDialog.THEME_HOLO_DARK)
                .setTitle(t("Delete player?", "Usunąć gracza?"))
                .setMessage(t("\"" + pl.name + "\" will be removed from the player list.",
                        "„" + pl.name + "” zniknie z listy graczy."))
                .setNegativeButton(t("Cancel", "Anuluj"), null)
                .setPositiveButton(t("Delete", "Usuń"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        store.remove(pl);
                        selected.remove(Integer.valueOf(pl.id));
                        rebuildPlayers();
                    }
                })
                .show();
    }

    // ------------------------------------------------------------------ helpers

    private TextView sectionLabel(LinearLayout parent, String text) {
        TextView l = Ui.text(act, 13, Ui.MUTED, Ui.bold);
        l.setText(text);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        llp.topMargin = Ui.px(16);
        parent.addView(l, llp);
        return l;
    }

    private TextView chip(String text) {
        TextView c = Ui.text(act, 15, Ui.TEXT, Ui.bold);
        c.setText(text);
        c.setGravity(Gravity.CENTER);
        c.setClickable(true);
        c.setPadding(Ui.px(6), 0, Ui.px(6), 0);
        styleChip(c, false);
        return c;
    }

    private static void styleChip(TextView c, boolean on) {
        c.setBackgroundDrawable(on ? Ui.rect(Ui.ACCENT, 0, 0, 8) : Ui.rect(Ui.PANEL, Ui.BORDER, 1, 8));
        c.setTextColor(on ? Ui.BLACK : Ui.TEXT);
    }

    private void toast(String msg) {
        Toast.makeText(act, msg, Toast.LENGTH_SHORT).show();
    }
}
