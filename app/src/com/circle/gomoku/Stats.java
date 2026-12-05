package com.circle.gomoku;

/** 战绩与段位。 */
public class Stats {

    public static int pts() {
        return Store.getInt("rank.pts", 0);
    }

    public static int totalWins() {
        return Store.getInt("rank.wins", 0);
    }

    public static int totalLosses() {
        return Store.getInt("rank.losses", 0);
    }

    public static int totalDraws() {
        return Store.getInt("rank.draws", 0);
    }

    public static int streak() {
        return Store.getInt("rank.streak", 0);
    }

    public static int bestStreak() {
        return Store.getInt("rank.best", 0);
    }

    public static int win(String gid) {
        return Store.getInt("g." + gid + ".w", 0);
    }

    public static int lose(String gid) {
        return Store.getInt("g." + gid + ".l", 0);
    }

    public static int draw(String gid) {
        return Store.getInt("g." + gid + ".d", 0);
    }

    /** result: 1 胜 / -1 负 / 0 平 */
    public static void record(String gid, int result, String diff) {
        if (result > 0) Store.setInt("g." + gid + ".w", win(gid) + 1);
        else if (result < 0) Store.setInt("g." + gid + ".l", lose(gid) + 1);
        else Store.setInt("g." + gid + ".d", draw(gid) + 1);

        int p = pts();
        if (result > 0) {
            int bonus = new int[]{0, 2, 4, 7, 10}[Settings.level(diff)];
            int s = streak() + 1;
            Store.setInt("rank.wins", totalWins() + 1);
            Store.setInt("rank.streak", s);
            Store.setInt("rank.best", Math.max(bestStreak(), s));
            p += 10 + bonus + Math.min(5, Math.max(0, s - 1));
        } else if (result < 0) {
            Store.setInt("rank.losses", totalLosses() + 1);
            Store.setInt("rank.streak", 0);
            p -= 4;
        } else {
            Store.setInt("rank.draws", totalDraws() + 1);
            p += 3;
        }
        Store.setInt("rank.pts", Math.max(0, p));
    }

    public static final String[] RANK_N = {"棋童", "棋徒", "棋士", "棋手", "棋师", "大师", "棋圣"};
    public static final int[] RANK_P = {0, 60, 160, 320, 600, 1000, 1600};

    public static int rankIndex() {
        int p = pts(), i = 0;
        for (int k = 0; k < RANK_P.length; k++) if (p >= RANK_P[k]) i = k;
        return i;
    }

    public static String rankName() {
        return RANK_N[rankIndex()];
    }

    public static String nextRank() {
        int i = rankIndex();
        return i + 1 < RANK_N.length ? RANK_N[i + 1] : null;
    }

    public static float rankProgress() {
        int i = rankIndex();
        if (i + 1 >= RANK_P.length) return 1f;
        int p = pts();
        return Math.max(0, Math.min(1f, (p - RANK_P[i]) / (float) (RANK_P[i + 1] - RANK_P[i])));
    }

    public static float rate() {
        int w = totalWins(), l = totalLosses(), d = totalDraws();
        int n = w + l + d;
        if (n == 0) return 0f;
        return (w + d * 0.5f) / n;
    }
}
