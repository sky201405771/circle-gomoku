package com.circle.gomoku;

import java.util.ArrayList;
import java.util.Random;

/**
 * 海龟汤题库与进度。
 *
 * 题目是「汤面 / 两层提示 / 汤底」四段式。没有 AI 主持人，回答不了自由提问，
 * 所以把"猜想—验证"的过程拆成可控的两步：先看提示，再看汤底。
 */
public final class Soup {

    public static class Q {
        public final String title;
        public final String face;
        public final String hint1;
        public final String hint2;
        public final String truth;

        Q(String title, String face, String hint1, String hint2, String truth) {
            this.title = title;
            this.face = face;
            this.hint1 = hint1;
            this.hint2 = hint2;
            this.truth = truth;
        }
    }

    private static final ArrayList<Q> LIST = new ArrayList<>();

    static {
        add("海龟汤",
                "一名男子在海上遇难，被救起后走进一家餐厅，点了一碗海龟汤。"
                        + "他喝了一口，放下勺子，起身离开，再也没有回来。",
                "他和同伴在海上漂了很多天，是靠这碗「汤」活下来的。",
                "他喝到的那口汤，和记忆里的味道不一样——因为当年的汤里根本没有海龟。",
                "他和同伴在海上漂流，粮食早就吃完了。同伴说打到了一只海龟，"
                        + "每天给他端来一碗汤。他靠这碗汤撑到获救，同伴却没能上岸。\n\n"
                        + "多年后他在餐厅点了一碗真正的海龟汤，第一口就明白了："
                        + "当年那个味道，不是海龟。同伴割下自己的肉，骗他吃了下去。");

        add("电梯",
                "一个女人住在十二楼。每天下楼，她按一楼的按钮；每天回家，她只按八楼，"
                        + "然后走楼梯上四层。但下雨天，她会直接按十二楼。",
                "她不是不想按十二楼，是够不到。",
                "雨天她手里多了一样东西，让她能够到最上面那排按钮。",
                "她个子很矮，站在电梯里只能按到八楼以下的按钮。\n\n"
                        + "下雨天她带着伞，用伞尖去戳最上面那排，才能按到十二。");

        add("一杯水",
                "深夜，一个男人走进酒吧，对酒保说：「给我一杯水。」"
                        + "酒保抬头看了他一眼，从柜台下掏出一把手枪对准他。"
                        + "男人愣了一下，说了声「谢谢」，转身走了。",
                "他要水，不是为了喝。",
                "酒保看出来了，而且用了一个很粗暴的办法帮他。",
                "他打嗝停不下来，听说喝水能止嗝，才进酒吧要水。\n\n"
                        + "酒保一眼看出他在打嗝，觉得递水太慢，直接拔枪吓他。"
                        + "人一受惊，嗝就停了。所以他道了谢。");

        add("窗外的故事",
                "病房里住着两个人。靠窗的那位每天给邻床讲窗外的景色："
                        + "今天有小孩在放风筝，昨天有人在遛一条很大的狗。"
                        + "后来靠窗的人去世了，邻床请求换到那张床。他撑起身子往外看——窗外是一堵墙。",
                "靠窗的人从来没往外看过。",
                "他讲的那些，是讲给自己听的。",
                "靠窗的病人早就看不见了。他每天「描述」的景色全是编的，"
                        + "因为他知道邻床也下不了床，两个人都需要一点窗外的东西撑着。\n\n"
                        + "听故事的人后来才明白：那些风筝和狗，是留给他的。");

        add("后视镜",
                "深夜，出租车司机载了一位乘客。开出两条街后，他看了一眼后视镜，"
                        + "立刻靠边停车，拉开车门跑了。",
                "他不是被乘客吓跑的，是被「看不见」吓跑的。",
                "上车时他明明从后视镜里看见了那个人。",
                "乘客上车时，司机从后视镜里看到后座坐着一个人。\n\n"
                        + "开出两条街后他再看一眼——后座是空的。可他没听见开门声，"
                        + "车也没停过。他不敢回头，直接停车跑了。");

        add("生日蛋糕",
                "每年生日，他都会买一个小小的蛋糕，插上蜡烛，从不点燃，"
                        + "一个人坐在桌边吃完。这样过了二十年。",
                "蛋糕不是给他自己的。",
                "那一天既是他的生日，也是另一个人的忌日。",
                "他妻子在他三十岁生日那天去世，那天也是她的生日。\n\n"
                        + "从此每年这一天，他买两个人生日的蛋糕，插上蜡烛不点——"
                        + "点了就该许愿了，而他的愿望实现不了。");

        add("少了一级台阶",
                "她每天回家都要数着台阶上楼。这天她数到最后，发现少了一级，"
                        + "站在楼道里哭了起来。",
                "她不是靠眼睛认路的。",
                "少的不是台阶，是她的家。",
                "她是盲人，靠「十八级台阶」判断自己到家了。\n\n"
                        + "那天她数到十七级就摸到了平台——不是楼梯变短了，"
                        + "是她走错了单元。她哭，是因为意识到自己连回家的路都开始记不住了。");

        add("两把钥匙",
                "他每天出门都带两把钥匙，一把开门，另一把从来没用过，"
                        + "却从不离身。",
                "第二把钥匙开的门，已经不在了。",
                "他每天带着它，是为了记住一个人。",
                "第二把钥匙是他母亲家的。母亲去世后房子卖了，新住户换了锁。\n\n"
                        + "他还是每天带着那把已经打不开任何门的钥匙——"
                        + "他说，扔了它，就真的没有那个家了。");

        add("深夜来电",
                "凌晨三点，电话响了。她接起来，对方只说了一句「对不起」，就挂了。"
                        + "她坐了一整夜，天亮后去报了警。",
                "她听出了那个声音。",
                "「对不起」不是道歉，是告别。",
                "打电话的是她失踪三年的弟弟。三年前他留下一封遗书就没了消息，"
                        + "家里一直当他还活着。\n\n"
                        + "那句「对不起」的语气，和遗书上一模一样。她报警，是去认人的。");

        add("不摘面具的孩子",
                "一个孩子每天戴着面具，吃饭睡觉都不摘。母亲从不勉强他，"
                        + "只是每天替他换一条新的系带。",
                "面具下面不是脸。",
                "母亲换的不是系带，是绷带。",
                "孩子在一场火灾里毁了半张脸，植皮后要长期缠绷带。\n\n"
                        + "他给自己做了个面具盖住，说这样别人就不会盯着他看。"
                        + "母亲每天换的「系带」，其实是固定敷料的绷带——她从不说破。");

        // 其余题目在 SoupData 里，一行一条：题名|汤面|提示1|提示2|汤底
        for (String row : SoupData.RAW) {
            String[] seg = row.split("\\|", 5);
            if (seg.length == 5) add(seg[0], seg[1], seg[2], seg[3], seg[4]);
        }
    }

    private static void add(String title, String face, String h1, String h2, String truth) {
        LIST.add(new Q(title, face, h1, h2, truth));
    }

    public static int count() {
        return LIST.size();
    }

    public static Q get(int i) {
        if (LIST.isEmpty()) return null;
        return LIST.get(Math.max(0, Math.min(LIST.size() - 1, i)));
    }

    /**
     * 已读题号的解析缓存。
     *
     * 题库涨到 350 题以后，页眉每帧都要问一次「已读几题」，如果每次都去拆
     * 那串逗号分隔的题号，一帧就是几百次字符串切分。这里按存储的原文做缓存，
     * 只有真正写入时才重新解析。
     */
    private static String seenKey;
    private static boolean[] seenFlag;

    private static boolean[] flags() {
        String s = Store.getStr("soupSeen", "");
        if (s.equals(seenKey) && seenFlag != null && seenFlag.length == LIST.size()) {
            return seenFlag;
        }
        boolean[] f = new boolean[LIST.size()];
        if (!s.isEmpty()) {
            for (String p : s.split(",")) {
                try {
                    int v = Integer.parseInt(p.trim());
                    if (v >= 0 && v < f.length) f[v] = true;
                } catch (NumberFormatException ignored) {
                    // 脏数据直接跳过，不能因为一条坏记录把整页打崩
                }
            }
        }
        seenKey = s;
        seenFlag = f;
        return f;
    }

    /** 这一题读过了没有。 */
    public static boolean seen(int i) {
        boolean[] f = flags();
        return i >= 0 && i < f.length && f[i];
    }

    public static void markSeen(int i) {
        if (i < 0 || i >= LIST.size() || seen(i)) return;
        String s = Store.getStr("soupSeen", "");
        Store.setStr("soupSeen", s.isEmpty() ? String.valueOf(i) : s + "," + i);
    }

    public static int seenCount() {
        int n = 0;
        for (boolean b : flags()) if (b) n++;
        return n;
    }

    public static void clearSeen() {
        Store.setStr("soupSeen", "");
        seenKey = null;
        seenFlag = null;
    }

    /** 下一题：优先没看过的，全看完就按顺序轮。 */
    public static int next(int cur, Random rnd) {
        boolean[] f = flags();
        ArrayList<Integer> pool = new ArrayList<>();
        for (int i = 0; i < f.length; i++) {
            if (i != cur && !f[i]) pool.add(i);
        }
        if (pool.isEmpty()) {
            for (int i = 0; i < LIST.size(); i++) if (i != cur) pool.add(i);
        }
        if (pool.isEmpty()) return cur;
        return pool.get(rnd.nextInt(pool.size()));
    }
}
