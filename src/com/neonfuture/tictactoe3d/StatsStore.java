package com.neonfuture.tictactoe3d;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/** Local-only statistics, streaks, match history and leaderboard. */
public final class StatsStore {

    private static final String FILE = "neon_stats";
    private static final int HISTORY_CAP = 40;

    public static final int RESULT_WIN = 1;
    public static final int RESULT_LOSS = 2;
    public static final int RESULT_DRAW = 3;

    public static final class PlayerRow {
        public String name;
        public int wins;
        public int losses;
        public int draws;

        public int matches() {
            return wins + losses + draws;
        }

        public int winRate() {
            int m = matches();
            return m == 0 ? 0 : Math.round(100f * wins / m);
        }
    }

    public static final class HistoryRow {
        public String mode;
        public String p1;
        public String p2;
        public String result;
        public long time;
        public long durationMs;
    }

    private final SharedPreferences sp;

    private int total;
    private int wins;
    private int losses;
    private int draws;
    private int streak;
    private int bestStreak;
    private int[] aiWins = new int[3];
    private int[] aiLosses = new int[3];
    private int[] aiDraws = new int[3];
    private final List<HistoryRow> history = new ArrayList<>();
    private final List<PlayerRow> players = new ArrayList<>();

    public StatsStore(Context context) {
        sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        load();
    }

    private void load() {
        try {
            String raw = sp.getString("data", null);
            if (raw == null) return;
            JSONObject o = new JSONObject(raw);
            total = o.optInt("total");
            wins = o.optInt("wins");
            losses = o.optInt("losses");
            draws = o.optInt("draws");
            streak = o.optInt("streak");
            bestStreak = o.optInt("best");
            JSONArray aw = o.optJSONArray("aiW");
            JSONArray al = o.optJSONArray("aiL");
            JSONArray ad = o.optJSONArray("aiD");
            for (int i = 0; i < 3; i++) {
                aiWins[i] = aw != null ? aw.optInt(i) : 0;
                aiLosses[i] = al != null ? al.optInt(i) : 0;
                aiDraws[i] = ad != null ? ad.optInt(i) : 0;
            }
            JSONArray h = o.optJSONArray("history");
            if (h != null) {
                for (int i = 0; i < h.length(); i++) {
                    JSONObject e = h.optJSONObject(i);
                    if (e == null) continue;
                    HistoryRow r = new HistoryRow();
                    r.mode = e.optString("m");
                    r.p1 = e.optString("p1");
                    r.p2 = e.optString("p2");
                    r.result = e.optString("r");
                    r.time = e.optLong("t");
                    r.durationMs = e.optLong("d");
                    history.add(r);
                }
            }
            JSONObject p = o.optJSONObject("players");
            if (p != null) {
                Iterator<String> it = p.keys();
                while (it.hasNext()) {
                    String name = it.next();
                    JSONObject rec = p.optJSONObject(name);
                    if (rec == null) continue;
                    PlayerRow row = new PlayerRow();
                    row.name = name;
                    row.wins = rec.optInt("w");
                    row.losses = rec.optInt("l");
                    row.draws = rec.optInt("d");
                    players.add(row);
                }
            }
        } catch (JSONException ignored) {
        }
    }

    private void save() {
        try {
            JSONObject o = new JSONObject();
            o.put("total", total);
            o.put("wins", wins);
            o.put("losses", losses);
            o.put("draws", draws);
            o.put("streak", streak);
            o.put("best", bestStreak);
            JSONArray aw = new JSONArray();
            JSONArray al = new JSONArray();
            JSONArray ad = new JSONArray();
            for (int i = 0; i < 3; i++) {
                aw.put(aiWins[i]);
                al.put(aiLosses[i]);
                ad.put(aiDraws[i]);
            }
            o.put("aiW", aw);
            o.put("aiL", al);
            o.put("aiD", ad);
            JSONArray h = new JSONArray();
            int start = Math.max(0, history.size() - HISTORY_CAP);
            for (int i = start; i < history.size(); i++) {
                HistoryRow r = history.get(i);
                JSONObject e = new JSONObject();
                e.put("m", r.mode);
                e.put("p1", r.p1);
                e.put("p2", r.p2);
                e.put("r", r.result);
                e.put("t", r.time);
                e.put("d", r.durationMs);
                h.put(e);
            }
            o.put("history", h);
            JSONObject p = new JSONObject();
            for (PlayerRow row : players) {
                JSONObject rec = new JSONObject();
                rec.put("w", row.wins);
                rec.put("l", row.losses);
                rec.put("d", row.draws);
                p.put(row.name, rec);
            }
            o.put("players", p);
            sp.edit().putString("data", o.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    private void pushHistory(String mode, String p1, String p2, String result, long dur) {
        HistoryRow r = new HistoryRow();
        r.mode = mode;
        r.p1 = p1;
        r.p2 = p2;
        r.result = result;
        r.time = System.currentTimeMillis();
        r.durationMs = dur;
        history.add(r);
        while (history.size() > HISTORY_CAP) history.remove(0);
    }

    private PlayerRow player(String name) {
        for (PlayerRow p : players) {
            if (p.name.equalsIgnoreCase(name)) return p;
        }
        PlayerRow p = new PlayerRow();
        p.name = name;
        players.add(p);
        return p;
    }

    /** Result of a match where the human played the AI. */
    public void recordVsAi(int difficulty, int result, long durationMs, String humanName, String aiName) {
        total++;
        if (result == RESULT_WIN) {
            wins++;
            streak++;
            if (streak > bestStreak) bestStreak = streak;
            aiWins[difficulty]++;
            player(humanName).wins++;
            player(aiName).losses++;
        } else if (result == RESULT_LOSS) {
            losses++;
            streak = 0;
            aiLosses[difficulty]++;
            player(humanName).losses++;
            player(aiName).wins++;
        } else {
            draws++;
            streak = 0;
            aiDraws[difficulty]++;
            player(humanName).draws++;
            player(aiName).draws++;
        }
        String res = result == RESULT_WIN ? "WIN" : (result == RESULT_LOSS ? "LOSS" : "DRAW");
        String diff = TicTacToeAI.NAMES[difficulty];
        pushHistory("VS AI (" + diff + ")", humanName, aiName, res, durationMs);
        save();
    }

    /** Result of a local pass-and-play match. */
    public void recordLocal(String winnerName, String loserName, long durationMs) {
        total++;
        if (winnerName == null) {
            draws++;
            player(loserName == null ? "PLAYER 1" : loserName).draws++;
            save();
            pushHistory("LOCAL DUEL", "PLAYER 1", "PLAYER 2", "DRAW", durationMs);
            save();
            return;
        }
        player(winnerName).wins++;
        player(loserName).losses++;
        pushHistory("LOCAL DUEL", winnerName, loserName, "WIN", durationMs);
        save();
    }

    /** Spectated AI-vs-AI match (no personal progression). */
    public void recordSpectator(long durationMs, String p1, String p2, String winner) {
        pushHistory("AI VS AI", p1, p2, winner == null ? "DRAW" : winner, durationMs);
        save();
    }

    public void reset() {
        total = 0;
        wins = 0;
        losses = 0;
        draws = 0;
        streak = 0;
        bestStreak = 0;
        aiWins = new int[3];
        aiLosses = new int[3];
        aiDraws = new int[3];
        history.clear();
        players.clear();
        sp.edit().clear().apply();
    }

    public int total() {
        return total;
    }

    public int wins() {
        return wins;
    }

    public int losses() {
        return losses;
    }

    public int draws() {
        return draws;
    }

    public int streak() {
        return streak;
    }

    public int bestStreak() {
        return bestStreak;
    }

    public int winRate() {
        int decided = wins + losses + draws;
        return decided == 0 ? 0 : Math.round(100f * wins / decided);
    }

    public int aiWins(int difficulty) {
        return aiWins[difficulty];
    }

    public int aiLosses(int difficulty) {
        return aiLosses[difficulty];
    }

    public int aiDraws(int difficulty) {
        return aiDraws[difficulty];
    }

    public List<HistoryRow> history() {
        List<HistoryRow> copy = new ArrayList<>(history);
        Collections.reverse(copy);
        return copy;
    }

    public List<PlayerRow> leaderboard() {
        List<PlayerRow> copy = new ArrayList<>(players);
        Collections.sort(copy, new Comparator<PlayerRow>() {
            @Override
            public int compare(PlayerRow a, PlayerRow b) {
                if (b.wins != a.wins) return b.wins - a.wins;
                if (b.winRate() != a.winRate()) return b.winRate() - a.winRate();
                return b.matches() - a.matches();
            }
        });
        return copy;
    }
}
