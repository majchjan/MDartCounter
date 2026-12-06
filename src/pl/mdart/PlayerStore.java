package pl.mdart;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * Player list stored on the device.
 * Every player has a permanent id, which future statistics will be keyed by.
 */
final class PlayerStore {

    static final int MAX_NAME = 16;

    static final class Player {
        final int id;
        String name;

        Player(int id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static final String PREFS = "players";
    private final SharedPreferences prefs;
    private final List<Player> players = new ArrayList<Player>();
    private int nextId;

    PlayerStore(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        nextId = prefs.getInt("nextId", 1);
        String list = prefs.getString("list", "");
        if (list.length() > 0) {
            for (String item : list.split(";")) {
                int sep = item.indexOf('|');
                if (sep <= 0) continue;
                try {
                    players.add(new Player(Integer.parseInt(item.substring(0, sep)), item.substring(sep + 1)));
                } catch (NumberFormatException ignored) {
                    // corrupted entry - skip it
                }
            }
        }
    }

    List<Player> all() {
        return players;
    }

    Player byId(int id) {
        for (Player p : players) if (p.id == id) return p;
        return null;
    }

    /** Strips forbidden characters; returns "" when nothing is left. */
    static String sanitize(String name) {
        String s = Game.Settings.clean(name.replace('\n', ' '));
        if (s.length() > MAX_NAME) s = s.substring(0, MAX_NAME).trim();
        return s;
    }

    /** Whether another player already uses this name (case insensitive). */
    boolean nameTaken(String name, int exceptId) {
        for (Player p : players) {
            if (p.id != exceptId && p.name.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    Player add(String name) {
        Player p = new Player(nextId++, name);
        players.add(p);
        save();
        return p;
    }

    void rename(Player p, String name) {
        p.name = name;
        save();
    }

    void remove(Player p) {
        players.remove(p);
        save();
    }

    private void save() {
        StringBuilder sb = new StringBuilder();
        for (Player p : players) {
            if (sb.length() > 0) sb.append(';');
            sb.append(p.id).append('|').append(p.name);
        }
        prefs.edit().putInt("nextId", nextId).putString("list", sb.toString()).apply();
    }
}
