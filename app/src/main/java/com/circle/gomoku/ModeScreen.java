package com.circle.gomoku;

/** 进入某个游戏前的准备页：人机 / 双人 / 规则。 */
public class ModeScreen extends ListScreen {

    private final String gid;

    public ModeScreen(RootView app, String gid) {
        super(app, Games.name(gid), "选择对局方式");
        this.gid = gid;
    }

    @Override
    protected void build() {
        if (Games.isBoard(gid)) {
            add("人机对战", AppIcons.ROBOT, () -> app.push(new DiffScreen(app, gid)))
                    .value(Settings.diffName(Settings.diffOf(gid)));
            add("双人对战", AppIcons.BOARD, () -> app.push(new BoardScreen(app, gid, "pvp")));
            String live = Store.getStr("live." + gid, null);
            if (live != null && live.length() > 0) {
                add("继续上局", AppIcons.REPLAY, () -> {
                    BoardScreen s = new BoardScreen(app, gid, "ai");
                    if (s.restore(live)) app.push(s);
                    else app.toast("残局已失效");
                });
            }
            add("玩法说明", AppIcons.INFO, () -> app.push(new TextScreen(app, Games.name(gid) + " · 规则", tutorial(gid))));
        } else if (Games.P2048.equals(gid)) {
            add("开始挑战", AppIcons.TILE, () -> app.push(new Route2048(app)))
                    .value(Settings.board2048 + "×" + Settings.board2048);
            add("棋盘规格", AppIcons.GRID, () -> {
                int n = Settings.board2048;
                n = n == 4 ? 5 : n == 5 ? 6 : 4;
                Settings.board2048 = n;
                Settings.save();
                rebuild();
            }).value(Settings.board2048 + "×" + Settings.board2048);
            add("玩法说明", AppIcons.INFO, () -> app.push(new TextScreen(app, "2048 · 规则", tutorial(gid))));
        } else if (Games.POOL.equals(gid)) {
            add("开始一局", AppIcons.POOL, () -> app.push(new RoutePool(app)))
                    .value(Store.getInt("bestPool", 0) > 0
                            ? "最少 " + Store.getInt("bestPool", 0) + " 杆" : "还没清过台");
            add("玩法说明", AppIcons.INFO, () -> app.push(new TextScreen(app, "台球 · 玩法", tutorial(gid))));
        } else if (Games.SOUP.equals(gid)) {
            add("开始读汤", AppIcons.SOUP, () -> app.push(new RouteSoup(app)))
                    .value(Soup.seenCount() + "/" + Soup.count() + " 已读");
            add("玩法说明", AppIcons.INFO, () -> app.push(new TextScreen(app, "海龟汤 · 玩法", tutorial(gid))));
            add("清空阅读记录", AppIcons.REFRESH, () -> {
                if (confirmTwice("soupClear")) {
                    Soup.clearSeen();
                    Store.setInt("soupIdx", 0);
                    Sfx.tap();
                    rebuild();
                    app.toast("已清空阅读记录");
                } else {
                    app.toast("再点一次以清空");
                }
            });
        } else {
            add("开始新的一生", AppIcons.LIFE, () -> app.push(new RouteLife(app, false)));
            add("开挂模式", AppIcons.SPARK, () -> app.push(new RouteLife(app, true)))
                    .sub("60 点属性 · 全天赋任选");
            add("玩法说明", AppIcons.INFO, () -> app.push(new TextScreen(app, "人生重开 · 玩法", tutorial(gid))));
        }
    }

    private String tutorial(String gid) {
        switch (gid) {
            case Games.GOMOKU:
                return "黑棋先行，双方轮流在交叉点落子。\n\n"
                        + "先在横、竖、斜任意方向连成五子的一方获胜。\n\n"
                        + "点击棋盘落子；开启「落子确认」后，第一次点击预览、再点同一位置确认。\n\n"
                        + "底部的四个按钮分别是：悔棋、提示、托管、重开。托管后 AI 会替你走棋。";
            case Games.GO:
                return "黑棋先行，双方轮流在交叉点落子。\n\n"
                        + "棋子四周的空白交叉点称为「气」。当一块棋的气被对方全部占据，这块棋就被提走。\n\n"
                        + "本作采用简化规则：不允许自杀，不设打劫，终局按盘面棋子与围空计算胜负。\n\n"
                        + "点击棋盘落子，底栏可悔棋、提示、托管或重开。";
            case Games.XIANGQI:
                return "红方先行。车走直线，马走日字（蹩马腿不可走），象走田字（塞象眼不可走，不过河），"
                        + "士走斜线不出九宫，将帅不出九宫，炮翻山吃子，兵卒过河后可横走。\n\n"
                        + "将死或困毙对方即获胜。点击自己的棋子选中，再点目标点落子。\n\n"
                        + "底栏可悔棋、提示、托管或重开。";
            case Games.TTT:
                return "双方轮流在 3×3 格中落子，先在横、竖、斜方向连成三子者获胜。\n\n"
                        + "九格填满仍无三连则为平局。\n\n"
                        + "「困难」以上难度采用完全搜索，正常对局无法取胜，最多和棋。";
            case Games.P2048:
                return "在棋盘上滑动，所有方块朝该方向移动；两个数字相同的方块相撞时合并为它们的和，并计入分数。\n\n"
                        + "每滑动一次，会在空位随机出现一个 2 或 4。合成 2048 即达成目标，之后仍可继续挑战更高分。\n\n"
                        + "棋盘填满且无法移动时游戏结束。底栏可以悔棋、托管（AI 自动走）或重开。";
            case Games.POOL:
                return Rules.pool();
            case Games.SOUP:
                return Rules.soup();
            default:
                return "每一世开始时随机生成颜值、智力、体质、家境四项属性。\n\n"
                        + "属性越高，越容易触发好的事件。逐年推进，遇到事件做出选择，直到生命结束。\n\n"
                        + "「开挂模式」提供 60 点属性和全部天赋，天赋随便选、不限个数，用来体验爽局；开挂人生单独标识，不会写进正常人生的记录。";
        }
    }
}
