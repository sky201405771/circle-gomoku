package com.circle.gomoku;

/** 游戏元信息。 */
public class Games {

    public static final String GOMOKU = "gomoku";
    public static final String GO = "go";
    public static final String XIANGQI = "xiangqi";
    public static final String TTT = "tictactoe";
    public static final String P2048 = "2048";
    public static final String LIFE = "life";
    public static final String POOL = "pool";
    public static final String SOUP = "soup";

    public static String name(String gid) {
        switch (gid) {
            case GOMOKU: return "五子棋";
            case GO: return "围棋";
            case XIANGQI: return "中国象棋";
            case TTT: return "井字棋";
            case P2048: return "2048";
            case LIFE: return "人生重开";
            case POOL: return "台球";
            case SOUP: return "海龟汤";
            default: return "棋弈";
        }
    }

    public static boolean isBoard(String gid) {
        return GOMOKU.equals(gid) || GO.equals(gid) || XIANGQI.equals(gid) || TTT.equals(gid);
    }
}
