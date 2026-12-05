package com.circle.gomoku;

/** 战绩统计。 */
public class StatsScreen extends ListScreen {

    public StatsScreen(RootView app) {
        super(app, "战绩", "段位 · " + Stats.rankName());
    }

    @Override
    protected void build() {
        int w = Stats.totalWins(), l = Stats.totalLosses(), d = Stats.totalDraws();
        add("段位", AppIcons.TROPHY, null)
                .value(Stats.rankName() + " · " + Stats.pts() + " 分");
        add("胜率", AppIcons.STATS, null)
                .value(String.format("%.0f%%", Stats.rate() * 100));
        add("总场次", AppIcons.LIST, null)
                .value(w + " 胜 / " + l + " 负 / " + d + " 平");
        add("最佳连胜", AppIcons.SPARK, null)
                .value(Stats.bestStreak() + " 连胜");

        add("五子棋", AppIcons.GOMOKU, null).value(rec(Games.GOMOKU));
        add("围棋", AppIcons.GO, null).value(rec(Games.GO));
        add("中国象棋", AppIcons.CHESS, null).value(rec(Games.XIANGQI));
        add("井字棋", AppIcons.TTT, null).value(rec(Games.TTT));

        addSmall("清空战绩", AppIcons.REFRESH, () -> {
            if (confirmTwice("clear")) {
                for (String g : new String[]{Games.GOMOKU, Games.GO, Games.XIANGQI, Games.TTT}) {
                    Store.setInt("g." + g + ".w", 0);
                    Store.setInt("g." + g + ".l", 0);
                    Store.setInt("g." + g + ".d", 0);
                }
                Store.setInt("rank.pts", 0);
                Store.setInt("rank.wins", 0);
                Store.setInt("rank.losses", 0);
                Store.setInt("rank.draws", 0);
                Store.setInt("rank.streak", 0);
                Store.setInt("rank.best", 0);
                rebuild();
                app.toast("战绩已清空");
            } else {
                app.toast("再点一次以清空");
            }
        });
    }

    private String rec(String gid) {
        return Stats.win(gid) + " 胜 " + Stats.lose(gid) + " 负";
    }
}
