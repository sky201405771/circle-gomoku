package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Random;

/**
 * 人生重开模拟器。
 *
 * 分三步：先挑词条（天赋），再把点数分到五项属性，最后一年一年往下走。
 * 整个页面刻意不吃「界面大小」设置——版式是写死的，跟着滑块变就会溢出，
 * 所以只用设备基准缩放，字号也不走全局字号倍数。
 */
public class LifeScreen extends Screen {

    private static final Random RND = new Random();

    private static final String[] ATTR = {"颜值", "智力", "体质", "家境", "快乐"};
    private static final int CHR = 0, INT = 1, STR = 2, MNY = 3, HAP = 4;

    private static final int PH_TALENT = 0, PH_POINT = 1, PH_LIFE = 2;

    // 事件性质：只影响日志配色
    private static final int K_FLAT = 0, K_JOY = 1, K_SAD = 2, K_TURN = 3;

    private int phase = PH_TALENT;

    private int[] a = new int[5];
    private int age = 0;
    private boolean alive = true, cheat = false, ended = false;
    private int lifespan = 70;
    private int points = 20;

    private final ArrayList<LogItem> log = new ArrayList<>();
    private final ArrayList<Talent> picked = new ArrayList<>();
    private final ArrayList<Talent> cand = new ArrayList<>();
    private String verdict = "";

    // ---- 固定版式（不吃 Settings.uiScalePct / fontPct） ----
    private float u = 1f;
    private float cw, cx;
    /** 小屏（圆表 466 之类）走紧凑版式：单行词条、压扁属性卡。 */
    private boolean compact = false;

    private final RectF backRect = new RectF();
    private final RectF btnNext = new RectF();
    private final RectF btnRestart = new RectF();
    private final RectF btnAuto = new RectF();
    private final RectF cardRect = new RectF();
    private final RectF logRect = new RectF();
    private final RectF[] indRow = new RectF[5];
    private final RectF[] candRow = new RectF[6];
    private final RectF[] minusBox = new RectF[5];
    private final RectF[] plusBox = new RectF[5];

    private final Handler LH = new Handler(Looper.getMainLooper());
    private boolean auto = false;
    private boolean pressedAuto = false;
    private boolean pressedNext = false, pressedRestart = false, pressedBack = false;
    private int pressedCand = -1;
    private int pressedMinus = -1, pressedPlus = -1;

    /** 日志滚动：0 = 贴在最新一条，越大越往昨天看。 */
    private float logScroll = 0f, logMax = 0f;
    private boolean logDrag = false;
    private float logDownY = 0f;
    /** 日志的惯性 / 表冠冲量（像素每帧），两路共用一个速度，手感一致。 */
    private float logVel = 0f;
    private long logTick = 0, logMoveT = 0;
    private boolean logMoved = false;

    private final ArrayList<Line> lines = new ArrayList<>();
    private boolean linesDirty = true;
    private float lineH = 0f;
    private float lineW = 0f;

    private boolean lucky = false, dull = false, oldLuck = false, bitter = false;
    /** 最近几年发生过的事，避免连着好几年撞同一条。 */
    private final ArrayList<Ev> recent = new ArrayList<>();

    private final Runnable autoRun = new Runnable() {
        @Override
        public void run() {
            if (!auto) return;
            if (ended) {
                auto = false;
                invalidate();
                return;
            }
            nextYear();
            invalidate();
            if (auto && !ended) LH.postDelayed(this, Settings.lifeDelay());
        }
    };

    private void setAuto(boolean on) {
        auto = on;
        LH.removeCallbacks(autoRun);
        if (on && !ended && phase == PH_LIFE) LH.postDelayed(autoRun, 240);
        invalidate();
    }

    @Override
    public void onShow() {
        if (Settings.lifeAuto && phase == PH_LIFE && !ended) setAuto(true);
    }

    @Override
    public void onHide() {
        LH.removeCallbacks(autoRun);
        auto = false;
    }

    public LifeScreen(RootView app, boolean cheat) {
        super(app);
        this.title = "人生重开";
        this.cheat = cheat;
        rollTalents();
    }

    // ---------------- 词条 ----------------

    private static class Talent {
        final String name, desc;
        final int chr, in, str, mny, hap;
        final int flag;   // 1 命硬 2 锦鲤 3 钝感 4 老来福 5 苦尽甘来

        Talent(String n, String d, int c, int i, int s, int m, int h, int f) {
            name = n;
            desc = d;
            chr = c;
            in = i;
            str = s;
            mny = m;
            hap = h;
            flag = f;
        }
    }

    private static final Talent[] POOL = {
            new Talent("天生丽质", "颜值 +3", 3, 0, 0, 0, 0, 0),
            new Talent("过目不忘", "智力 +3", 0, 3, 0, 0, 0, 0),
            new Talent("铁打的身体", "体质 +3", 0, 0, 3, 0, 0, 0),
            new Talent("金汤匙", "家境 +3", 0, 0, 0, 3, 0, 0),
            new Talent("乐天派", "快乐 +3", 0, 0, 0, 0, 3, 0),
            new Talent("早慧", "智力 +2，快乐 +1", 0, 2, 0, 0, 1, 0),
            new Talent("运动细胞", "体质 +2，颜值 +1", 1, 0, 2, 0, 0, 0),
            new Talent("会来事", "家境 +2，快乐 +1", 0, 0, 0, 2, 1, 0),
            new Talent("书虫", "智力 +3，体质 −1", 0, 3, -1, 0, 0, 0),
            new Talent("社交达人", "颜值 +2，家境 +1", 2, 0, 0, 1, 0, 0),
            new Talent("心大", "快乐 +2，体质 +1", 0, 0, 1, 0, 2, 3),
            new Talent("艺术细胞", "颜值 +2，智力 +1", 2, 1, 0, 0, 0, 0),
            new Talent("人间清醒", "智力 +2，快乐 +1", 0, 2, 0, 0, 1, 0),
            new Talent("劳碌命", "家境 +3，快乐 −1", 0, 0, 0, 3, -1, 0),
            new Talent("命硬", "寿命 +10 年", 0, 0, 1, 0, 0, 1),
            new Talent("锦鲤", "坏事更容易躲开", 0, 0, 0, 0, 1, 2),
            new Talent("钝感力", "坏情绪减半", 0, 0, 0, 0, 1, 3),
            new Talent("老来福", "晚年更安稳", 0, 0, 0, 1, 1, 4),
            new Talent("普通天赋", "五项各 +1", 1, 1, 1, 1, 1, 0),
            new Talent("苦尽甘来", "早年磕绊，中年后转运", 0, 1, 1, 0, 0, 5)
    };

    private void rollTalents() {
        phase = PH_TALENT;
        cand.clear();
        picked.clear();
        ArrayList<Talent> pool = new ArrayList<>();
        for (Talent t : POOL) pool.add(t);
        for (int i = 0; i < 6 && !pool.isEmpty(); i++) {
            cand.add(pool.remove(RND.nextInt(pool.size())));
        }
        for (int i = 0; i < 5; i++) a[i] = 1;
        points = cheat ? 60 : 20;
    }

    private int pickLimit() {
        return 3;
    }

    private void togglePick(int idx) {
        if (idx < 0 || idx >= cand.size()) return;
        Talent t = cand.get(idx);
        if (picked.contains(t)) {
            picked.remove(t);
        } else if (picked.size() < pickLimit()) {
            picked.add(t);
        } else {
            app.toast("最多选 " + pickLimit() + " 个词条");
            return;
        }
        Sfx.tap();
        invalidate();
    }

    private void goPoints() {
        if (picked.isEmpty()) {
            app.toast("至少选一个词条");
            return;
        }
        phase = PH_POINT;
        Sfx.tap();
        invalidate();
    }

    private int cap() {
        return cheat ? 30 : 12;
    }

    private int spent() {
        int s = 0;
        for (int i = 0; i < 5; i++) s += a[i] - 1;
        return s;
    }

    private void beginLife() {
        for (Talent t : picked) {
            a[CHR] += t.chr;
            a[INT] += t.in;
            a[STR] += t.str;
            a[MNY] += t.mny;
            a[HAP] += t.hap;
        }
        for (int i = 0; i < 5; i++) a[i] = Math.max(1, Math.min(40, a[i]));

        age = 0;
        alive = true;
        ended = false;
        verdict = "";
        auto = false;
        LH.removeCallbacks(autoRun);
        log.clear();
        recent.clear();
        logScroll = 0f;
        linesDirty = true;

        int hard = 0, luckyN = 0, dullN = 0, oldN = 0, bitterN = 0;
        for (Talent t : picked) {
            if (t.flag == 1) hard++;
            if (t.flag == 2) luckyN++;
            if (t.flag == 3) dullN++;
            if (t.flag == 4) oldN++;
            if (t.flag == 5) bitterN++;
        }
        lifespan = 58 + a[STR] * 2 + RND.nextInt(14) + hard * 10;
        lucky = luckyN > 0;
        dull = dullN > 0;
        oldLuck = oldN > 0;
        bitter = bitterN > 0;

        log.add(new LogItem("你出生了。词条：" + joinTalents() + "。", T.ACCENT));
        phase = PH_LIFE;
        nextYear();
    }

    private String joinTalents() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < picked.size(); i++) {
            if (i > 0) sb.append("、");
            sb.append(picked.get(i).name);
        }
        return sb.toString();
    }

    // ---------------- 事件 ----------------

    private static class Ev {
        int min, max, kind, chr, in, str, mny, hap;
        String text;

        Ev(int min, int max, String text, int chr, int in, int str, int mny, int hap, int kind) {
            this.min = min;
            this.max = max;
            this.text = text;
            this.chr = chr;
            this.in = in;
            this.str = str;
            this.mny = mny;
            this.hap = hap;
            this.kind = kind;
        }
    }

    private static final Ev[] EVENTS = {
            // 幼年
            new Ev(0, 1, "满月那天家里摆了两桌酒，你被轮流抱着。", 1, 0, 0, 0, 1, K_FLAT),
            new Ev(0, 3, "家里添了一台旧电视，你盯着雪花屏看了一下午。", 0, 1, 0, 0, 1, K_FLAT),
            new Ev(1, 3, "你学会了走路，第一步就扑进了父亲怀里。", 0, 1, 1, 0, 1, K_JOY),
            new Ev(1, 5, "你把家里的墙画成抽象派，被追着打了半条街。", -1, 1, 1, 0, 1, K_FLAT),
            new Ev(2, 4, "你半夜发烧到 39 度，母亲抱着你在急诊排了两小时。", 0, 0, -2, 0, -1, K_SAD),
            new Ev(3, 6, "幼儿园老师夸你眼睛亮，你得意了一整天。", 1, 0, 0, 0, 1, K_JOY),
            new Ev(4, 7, "你在小区里当了孩子王，学会了发号施令。", 0, 1, 1, 0, 1, K_FLAT),
            new Ev(5, 8, "第一次考试拿了满分，父母把卷子贴在墙上。", 0, 2, 0, 0, 1, K_JOY),
            new Ev(5, 9, "你捡到一只流浪猫，偷偷养在楼道里。", 0, 0, 0, 0, 3, K_JOY),
            new Ev(6, 10, "你迷上了拆东西，家里的闹钟没能幸免。", 0, 2, 0, 0, 0, K_FLAT),
            new Ev(7, 11, "一场高烧烧了三天，父母轮流守着你。", 0, 0, -2, 0, -1, K_SAD),
            new Ev(8, 12, "你被选进校队，跑起来像一阵风。", 0, 0, 2, 0, 1, K_JOY),
            new Ev(9, 13, "你偷偷看完一整本小说，眼睛近视了。", 0, 1, -1, 0, 1, K_FLAT),
            // 少年
            new Ev(10, 14, "转学去了新城市，你在陌生教室里坐了很久。", 0, 0, 0, 0, -2, K_SAD),
            new Ev(11, 15, "你收到一封没有署名的信，心跳了很久。", 1, 0, 0, 0, 2, K_JOY),
            new Ev(11, 16, "你和最好的朋友闹翻了，一个学期没说话。", 0, 0, 0, 0, -2, K_SAD),
            new Ev(12, 16, "中考前夜，你把错题本又翻了一遍。", 0, 2, 0, 0, -1, K_FLAT),
            new Ev(13, 17, "你第一次登上舞台，灯光刺眼，掌声很响。", 1, 0, 0, 0, 2, K_JOY),
            new Ev(14, 18, "你熬夜写完人生第一篇小说，没人看，但很快乐。", 0, 1, -1, 0, 3, K_JOY),
            new Ev(14, 18, "你偷偷去网吧通宵，被父亲在门口堵住。", -1, 1, -1, 0, -1, K_SAD),
            new Ev(15, 18, "高考成绩出来，全家沉默了一晚。", 0, 1, 0, 0, -2, K_SAD),
            new Ev(15, 19, "你在毕业纪念册上写满了名字。", 0, 0, 0, 0, 2, K_FLAT),
            new Ev(16, 19, "你考上了理想的大学，父亲喝醉了。", 0, 2, 0, 1, 3, K_TURN),
            new Ev(16, 20, "你第一次离开家，火车开动时你没敢回头。", 0, 0, 0, 0, 1, K_TURN),
            // 青年
            new Ev(17, 22, "大学里你遇到一群能聊到天亮的人。", 0, 1, 0, 0, 3, K_JOY),
            new Ev(18, 23, "你谈了一场很笨拙的恋爱。", 1, 0, 0, 0, 3, K_JOY),
            new Ev(18, 24, "你在图书馆待到闭馆，把一本书读了三遍。", 0, 2, 0, 0, 1, K_FLAT),
            new Ev(19, 24, "毕业季，你在出租屋里投了两百份简历。", 0, 1, -1, 0, -2, K_SAD),
            new Ev(20, 26, "你拿到第一份工资，请父母吃了一顿饭。", 0, 0, 0, 2, 3, K_JOY),
            new Ev(20, 27, "你被中介坑了押金，在派出所坐到半夜。", 0, 0, -1, -2, -2, K_SAD),
            new Ev(21, 28, "你被上司当众批评，回家路上下起了雨。", 0, 1, 0, 0, -3, K_SAD),
            new Ev(22, 30, "你跳槽成功，工资翻了一倍。", 0, 1, 0, 3, 2, K_TURN),
            new Ev(22, 31, "你开始健身，第一次觉得自己能掌控身体。", 0, 0, 2, 0, 2, K_JOY),
            new Ev(23, 32, "你买了人生第一辆车，虽然是二手的。", 0, 0, 0, 2, 2, K_JOY),
            new Ev(24, 33, "你在一场婚礼上遇见了后来很重要的人。", 1, 0, 0, 0, 3, K_TURN),
            new Ev(24, 35, "你结婚了，婚礼上你哭了。", 1, 0, 0, 1, 4, K_TURN),
            new Ev(25, 34, "你养的狗走丢了，你贴了三百张寻狗启事。", 0, 0, 0, -1, -3, K_SAD),
            new Ev(25, 38, "孩子出生，你在医院走廊坐了一夜。", 1, 0, -1, 1, 4, K_TURN),
            new Ev(26, 40, "你开始脱发，也开始早睡。", -1, 0, -1, 0, -1, K_FLAT),
            new Ev(27, 42, "你终于还清房贷，站在阳台上抽了根烟。", 0, 0, 0, 3, 3, K_JOY),
            new Ev(27, 40, "你被朋友拉去创业，赔了半年积蓄。", 0, 1, -1, -3, -2, K_SAD),
            new Ev(28, 45, "父母的身体开始变差，你频繁往返医院。", 0, 0, -1, -2, -3, K_SAD),
            new Ev(29, 48, "你升了职，也失去了周末。", 0, 1, -1, 3, -1, K_FLAT),
            // 壮年
            new Ev(30, 50, "你重新捡起年少时的爱好。", 0, 0, 0, 0, 3, K_JOY),
            new Ev(30, 46, "你带全家出了一趟远门，照片洗了两本。", 1, 0, 0, -1, 4, K_JOY),
            new Ev(31, 55, "孩子叛逆期，你们大吵了一架。", 0, 0, 0, 0, -3, K_SAD),
            new Ev(32, 50, "你换了一个城市生活，重新认识路。", 0, 0, 0, 1, 1, K_TURN),
            new Ev(33, 52, "你的作品被一个陌生人认真读完，并写了长评。", 1, 1, 0, 0, 3, K_JOY),
            new Ev(34, 55, "你在体检报告上看到几个箭头。", 0, 0, -2, 0, -2, K_SAD),
            new Ev(35, 58, "你开始跑步，从三公里跑到半马。", 0, 0, 2, 0, 3, K_JOY),
            new Ev(36, 58, "你送走了一位很亲的长辈。", 0, 0, 0, 0, -4, K_SAD),
            new Ev(37, 55, "你学会了做饭，周末愿意花一下午熬一锅汤。", 0, 0, 1, 0, 2, K_FLAT),
            new Ev(38, 60, "你被裁员，赔偿金撑了八个月。", 0, 0, 0, -3, -2, K_SAD),
            new Ev(39, 58, "你带父母去做了一次全面体检，结果还好。", 0, 0, 0, -1, 3, K_JOY),
            new Ev(40, 62, "孩子考上大学，你把他送到车站。", 0, 0, 0, -1, 3, K_TURN),
            // 中老年
            new Ev(42, 65, "你开始每天散步，认识了一群棋友。", 0, 1, 1, 0, 3, K_JOY),
            new Ev(40, 62, "你在阳台上种了几盆花，活下来两盆。", 0, 0, 0, 0, 2, K_FLAT),
            new Ev(44, 66, "你在老同学聚会上发现大家都老了。", 0, 0, 0, 0, 1, K_FLAT),
            new Ev(45, 68, "你退休了，时间忽然变得很长。", 0, 0, 0, 0, 2, K_TURN),
            new Ev(46, 70, "你带着老伴去看了一次海。", 1, 0, 0, -1, 4, K_JOY),
            new Ev(48, 72, "你开始学一样年轻时没时间学的东西。", 0, 2, 0, 0, 3, K_JOY),
            new Ev(50, 75, "老朋友一个个离开，你开始害怕电话铃。", 0, 0, 0, 0, -3, K_SAD),
            new Ev(52, 78, "孙子趴在你膝头，让你讲年轻时的故事。", 1, 0, 0, 0, 4, K_JOY),
            new Ev(55, 80, "你在院子里种下一棵树。", 0, 0, 0, 0, 3, K_FLAT),
            new Ev(58, 85, "你把旧照片整理成册，写下几个名字。", 0, 0, 0, 0, 2, K_FLAT),
            new Ev(60, 88, "你开始记不清昨天的事，却记得很久以前。", -1, -1, -1, 0, 1, K_SAD),
            new Ev(62, 90, "你搬去和孩子一起住，换了张床睡不惯。", 0, 0, 0, 0, -1, K_FLAT),
            new Ev(65, 92, "你坐在窗边晒太阳，觉得这一生还不错。", 0, 0, 0, 0, 4, K_JOY),
            new Ev(68, 95, "你收到一封来自很远地方的信，字迹陌生。", 1, 0, 0, 0, 2, K_JOY),
            new Ev(70, 99, "你把存了半辈子的东西一件件送人。", 0, 0, 0, 0, 1, K_FLAT),
            new Ev(72, 99, "你在梦里回到了小时候的那条街。", 0, 0, 0, 0, 3, K_FLAT)
    };

    private LogItem pickEv() {
        ArrayList<Ev> ok = new ArrayList<>();
        for (Ev e : EVENTS) {
            if (age >= e.min && age <= e.max) ok.add(e);
        }
        if (ok.isEmpty()) {
            return new LogItem("第 " + age + " 年 · " + stageName()
                    + "：这一年平平淡淡，日子照常过去。", T.SUB);
        }
        Ev ev = ok.get(RND.nextInt(ok.size()));
        for (int tries = 0; tries < 8 && recent.contains(ev) && ok.size() > 1; tries++) {
            ev = ok.get(RND.nextInt(ok.size()));
        }
        recent.add(ev);
        if (recent.size() > 5) recent.remove(0);

        // 锦鲤：撞上坏事有一定概率重摇一次
        if (lucky && ev.kind == K_SAD && RND.nextFloat() < 0.45f) {
            ev = ok.get(RND.nextInt(ok.size()));
        }
        int hap = ev.hap;
        if (dull && hap < 0) hap = hap / 2;
        if (oldLuck && age >= 60 && ev.kind == K_SAD) hap += 1;
        if (bitter && age < 30 && ev.kind == K_JOY) hap -= 1;

        a[CHR] = clamp(a[CHR] + ev.chr);
        a[INT] = clamp(a[INT] + ev.in);
        a[STR] = clamp(a[STR] + ev.str);
        a[MNY] = clamp(a[MNY] + ev.mny);
        a[HAP] = clamp(a[HAP] + hap);

        int color;
        switch (ev.kind) {
            case K_JOY:
                color = T.GOOD;
                break;
            case K_SAD:
                color = T.BAD;
                break;
            case K_TURN:
                color = T.ACCENT;
                break;
            default:
                color = 0xFFC2C2C8;
        }
        return new LogItem("第 " + age + " 年 · " + stageName() + "：" + ev.text, color);
    }

    private void nextYear() {
        if (!alive) return;
        age++;
        if (age > lifespan) {
            alive = false;
            ended = true;
            String reason = a[STR] <= 1 ? "身体彻底垮了" : "寿数已尽";
            verdict = judge();
            log.add(new LogItem("第 " + age + " 年，你走了。" + reason + "。" + verdict, T.WARN));
            if (logScroll < 4f) logScroll = 0f;
            linesDirty = true;
            Sfx.lose();
            invalidate();
            return;
        }
        log.add(pickEv());
        // 体质见底不直接判死，先大病一场：扣寿数，给一次翻身机会。
        // 否则开局体质 1 的人抽两条负面事件就没了，太劝退。
        if (a[STR] <= 0) {
            a[STR] = 1;
            lifespan = Math.max(age + 2, lifespan - 4);
            log.add(new LogItem("第 " + age + " 年：你大病一场，在床上躺了半年。", T.BAD));
        }
        if (log.size() > 80) log.remove(0);
        if (logScroll < 4f) logScroll = 0f;   // 本来就贴底才跟随，别打断正在翻旧账的人
        linesDirty = true;
        Sfx.tap();
        invalidate();
    }

    private int clamp(int v) {
        return Math.max(0, Math.min(30, v));
    }

    private String stageName() {
        if (age <= 3) return "幼年";
        if (age <= 12) return "童年";
        if (age <= 18) return "少年";
        if (age <= 30) return "青年";
        if (age <= 45) return "壮年";
        if (age <= 60) return "中年";
        if (age <= 75) return "老年";
        return "暮年";
    }

    private String judge() {
        int sum = a[CHR] + a[INT] + a[STR] + a[MNY] + a[HAP];
        if (sum >= 90) return " 这一生波澜壮阔，足以写成一本书。";
        if (sum >= 65) return " 你过得不错，有遗憾，也有值得回忆的时刻。";
        if (sum >= 40) return " 平凡的一生，也是独一无二的一生。";
        return " 这一生有些辛苦，但愿下一世会更好。";
    }

    // ---------------- 布局 ----------------

    private void layout() {
        u = app.baseUi();
        compact = Math.min(W(), H()) / Math.max(1f, T.density) < 300f;
        float margin = dp(16) * u;
        cw = Math.min(W() - margin * 2, dp(430) * u);
        if (roundLayout()) cw = Math.min(cw, Math.min(W(), H()) * 0.84f);
        cx = (W() - cw) / 2f;

        float top = dp(22) * u + dp(30) * u;
        float barH = dp(compact ? 36 : 42) * u;
        float by = H() - dp(compact ? 10 : 14) * u - barH;

        // 词条 / 点数页只有三个按钮，把"下一步"拉宽，别留一个没用的空位
        if (phase == PH_LIFE) {
            float rowW = rowWidthAt(by + barH / 2f, cw);
            float bx = (W() - rowW) / 2f;
            float right = bx + rowW;
            backRect.set(bx, by, bx + barH, by + barH);
            bx += barH + dp(7) * u;
            float w = Math.max(dp(38) * u, (right - bx - dp(7) * u * 2) / 3f);
            btnAuto.set(bx, by, bx + w, by + barH);
            btnNext.set(bx + w + dp(7) * u, by, bx + w * 2 + dp(7) * u, by + barH);
            btnRestart.set(bx + w * 2 + dp(7) * u * 2, by,
                    bx + w * 2 + dp(7) * u * 2 + w, by + barH);
        } else {
            float rowW = rowWidthAt(by + barH / 2f, cw);
            float bx = (W() - rowW) / 2f;
            float right = bx + rowW;
            backRect.set(bx, by, bx + barH, by + barH);
            bx += barH + dp(7) * u;
            float small = Math.max(dp(46) * u, (right - bx - dp(7) * u) * 0.38f);
            btnRestart.set(bx, by, bx + small, by + barH);
            btnNext.set(bx + small + dp(7) * u, by, right, by + barH);
            btnAuto.set(0, 0, 0, 0);
        }

        float contentTop = top + dp(compact ? 26 : 32) * u;
        float avail = Math.max(dp(50) * u, by - dp(8) * u - contentTop);

        if (phase == PH_LIFE) {
            float minLog = dp(compact ? 86 : 64) * u;
            float cardH = compact ? dp(40) * u
                    : Math.min(dp(94) * u, Math.max(dp(52) * u, avail - minLog - dp(9) * u));
            cardRect.set(cx, contentTop, cx + cw, contentTop + cardH);
            float lt = cardRect.bottom + dp(compact ? 7 : 9) * u;
            logRect.set(cx, lt, cx + cw, Math.max(lt + dp(28) * u, by - dp(8) * u));
        } else if (phase == PH_TALENT) {
            float gap = dp(compact ? 4 : 5) * u;
            float rh = Math.min(dp(compact ? 31 : 44) * u, (avail - gap * 5) / 6f);
            float totalH = rh * 6 + gap * 5;
            float start = contentTop + Math.max(0f, (avail - totalH) * 0.34f);
            for (int i = 0; i < 6; i++) {
                float y = start + i * (rh + gap);
                candRow[i] = new RectF(cx, y, cx + cw, y + rh);
            }
        } else {
            float gap = dp(compact ? 4 : 6) * u;
            float rh = Math.min(dp(compact ? 33 : 40) * u, (avail - gap * 4) / 5f);
            float totalH = rh * 5 + gap * 4;
            float start = contentTop + Math.max(0f, (avail - totalH) * 0.34f);
            for (int i = 0; i < 5; i++) {
                float y = start + i * (rh + gap);
                indRow[i] = new RectF(cx, y, cx + cw, y + rh);
                float bs = rh * (compact ? 0.66f : 0.70f);
                plusBox[i] = new RectF(cx + cw - bs - dp(6) * u, y + (rh - bs) / 2f,
                        cx + cw - dp(6) * u, y + (rh - bs) / 2f + bs);
                minusBox[i] = new RectF(plusBox[i].left - bs - dp(4) * u, plusBox[i].top,
                        plusBox[i].left - dp(4) * u, plusBox[i].bottom);
            }
        }
    }

    private float titleSz() {
        return dp(16) * u;
    }

    private float subSz() {
        return dp(10.5f) * u;
    }

    /** 基线计算：T.baseline 内部会乘全局字号，这里除回去，保持固定尺寸。 */
    private float baseOf(RectF r, float size) {
        float k = T.fontScale <= 0.01f ? 1f : T.fontScale;
        return T.baseline(r, size / k);
    }

    // ---------------- 交互 ----------------

    @Override
    public boolean onBack() {
        if (phase == PH_POINT) {
            phase = PH_TALENT;
            invalidate();
            return true;
        }
        if (phase == PH_TALENT) return false;
        saveLive();
        return false;
    }

    private void saveLive() {
        if (phase == PH_LIFE && !ended) {
            Settings.lifeAuto = auto;
            Settings.save();
        }
    }

    @Override
    public boolean onTouch(int action, float x, float y) {
        layout();
        if (phase == PH_LIFE) return touchLife(action, x, y);
        if (phase == PH_TALENT) return touchTalent(action, x, y);
        return touchPoints(action, x, y);
    }

    private boolean touchLife(int action, float x, float y) {
        if (action == 0) {
            pressedNext = btnNext.contains(x, y);
            pressedRestart = btnRestart.contains(x, y);
            pressedAuto = btnAuto.contains(x, y);
            pressedBack = backRect.contains(x, y);
            logDrag = false;
            logMoved = false;
            logVel = 0f;
            // 整个正文区（属性卡 + 日志）都能拖：手指落在字上想往上翻，
            // 结果因为起点差了几像素落在卡片上就不动，是最难受的一种手感。
            if (!pressedNext && !pressedRestart && !pressedAuto && !pressedBack
                    && y >= cardRect.top && y <= logRect.bottom
                    && x >= cx && x <= cx + cw) {
                logDrag = true;
                logDownY = y;
                logMoveT = evTime > 0 ? evTime : android.os.SystemClock.uptimeMillis();
            }
            return true;
        }
        if (action == 1) {
            if (logDrag) {
                float d = y - logDownY;
                if (!logMoved && Math.abs(d) > dp(4)) logMoved = true;
                long now = evTime > 0 ? evTime : android.os.SystemClock.uptimeMillis();
                if (Math.abs(d) > 0.5f) {
                    float dt = Math.max(4f, Math.min(48f, now - logMoveT));
                    logVel = (d / dt) * 16f;
                    if (Math.abs(logVel) > 90f) logVel = logVel > 0 ? 90f : -90f;
                    logMoveT = now;
                }
                logScroll = clampLog(logScroll + d);
                if (logScroll <= 0f || logScroll >= logMax) logVel = 0f;
                logDownY = y;
                invalidate();
            }
            return true;
        }
        if (action == 3) {
            pressedNext = pressedRestart = pressedBack = pressedAuto = false;
            logDrag = false;
            return true;
        }
        if (action == 2) {
            if (pressedBack && backRect.contains(x, y)) {
                pressedBack = false;
                saveLive();
                app.pop();
                return true;
            }
            if (pressedNext && btnNext.contains(x, y)) {
                pressedNext = false;
                if (alive) nextYear();
                else restart();
                return true;
            }
            if (pressedRestart && btnRestart.contains(x, y)) {
                pressedRestart = false;
                restart();
                return true;
            }
            if (pressedAuto && btnAuto.contains(x, y)) {
                pressedAuto = false;
                setAuto(!auto);
                return true;
            }
            pressedNext = pressedRestart = pressedAuto = false;
            logDrag = false;
            long upT = evTime > 0 ? evTime : android.os.SystemClock.uptimeMillis();
            if (upT - logMoveT > 90 || !logMoved) logVel = 0f;
        }
        return true;
    }

    private float clampLog(float v) {
        return Math.max(0f, Math.min(logMax, v));
    }

    private void restart() {
        LH.removeCallbacks(autoRun);
        auto = false;
        log.clear();
        recent.clear();
        verdict = "";
        linesDirty = true;
        logScroll = 0f;
        rollTalents();
        Sfx.tap();
        invalidate();
    }

    private boolean touchTalent(int action, float x, float y) {
        if (action == 0) {
            pressedNext = btnNext.contains(x, y);
            pressedRestart = btnRestart.contains(x, y);
            pressedBack = backRect.contains(x, y);
            pressedCand = -1;
            for (int i = 0; i < 6; i++) {
                if (candRow[i].contains(x, y)) pressedCand = i;
            }
            return true;
        }
        if (action == 2) {
            if (pressedBack && backRect.contains(x, y)) {
                app.pop();
                return true;
            }
            if (pressedNext && btnNext.contains(x, y)) {
                pressedNext = false;
                goPoints();
                return true;
            }
            if (pressedRestart && btnRestart.contains(x, y)) {
                pressedRestart = false;
                rollTalents();
                Sfx.tap();
                invalidate();
                return true;
            }
            int i = pressedCand;
            pressedCand = -1;
            if (i >= 0 && candRow[i].contains(x, y)) togglePick(i);
            return true;
        }
        if (action == 3) {
            pressedNext = pressedBack = pressedRestart = false;
            pressedCand = -1;
        }
        return true;
    }

    private boolean touchPoints(int action, float x, float y) {
        if (action == 0) {
            pressedNext = btnNext.contains(x, y);
            pressedRestart = btnRestart.contains(x, y);
            pressedBack = backRect.contains(x, y);
            pressedMinus = pressedPlus = -1;
            for (int i = 0; i < 5; i++) {
                if (minusBox[i].contains(x, y)) pressedMinus = i;
                if (plusBox[i].contains(x, y)) pressedPlus = i;
            }
            return true;
        }
        if (action == 2) {
            if (pressedBack && backRect.contains(x, y)) {
                phase = PH_TALENT;
                invalidate();
                return true;
            }
            if (pressedNext && btnNext.contains(x, y)) {
                pressedNext = false;
                beginLife();
                return true;
            }
            if (pressedRestart && btnRestart.contains(x, y)) {
                pressedRestart = false;
                for (int i = 0; i < 5; i++) a[i] = 1;
                Sfx.tap();
                invalidate();
                return true;
            }
            int mi = pressedMinus, pi = pressedPlus;
            pressedMinus = pressedPlus = -1;
            if (mi >= 0 && minusBox[mi].contains(x, y) && a[mi] > 1) {
                a[mi]--;
                Sfx.tap();
                invalidate();
            }
            if (pi >= 0 && plusBox[pi].contains(x, y)) {
                if (spent() < points && a[pi] < cap()) {
                    a[pi]++;
                    Sfx.tap();
                } else if (spent() >= points) {
                    app.toast("点数用完了");
                }
                invalidate();
            }
            return true;
        }
        if (action == 3) {
            pressedNext = pressedBack = pressedRestart = false;
            pressedMinus = pressedPlus = -1;
        }
        return true;
    }

    @Override
    public void onCrown(float notches) {
        if (phase != PH_LIFE) return;
        float sens = Math.max(0.3f, Math.min(2.5f, Settings.crownSens / 100f));
        if (Settings.crownReverse) notches = -notches;
        // 一格给一次冲量、之后逐帧衰减：连续转是连续滚，停手还会滑一小段
        float stepPx = dp(32) * u * sens;
        logVel += -notches * stepPx * (1f - 0.90f);
        if (Math.abs(logVel) > 140f) logVel = logVel > 0 ? 140f : -140f;
        logTick = 0;
        invalidate();
    }

    @Override
    public void update() {
        long now = android.os.SystemClock.uptimeMillis();
        float dt = logTick == 0 ? 16.67f : Math.max(4f, Math.min(48f, now - logTick));
        logTick = now;
        float step = dt / 16.67f;
        if (!logDrag && Math.abs(logVel) > 0.25f) {
            logScroll = clampLog(logScroll + logVel * step);
            logVel *= (float) Math.pow(0.90f, step);
            if (Math.abs(logVel) < 0.35f) logVel = 0f;
            if (logScroll <= 0f || logScroll >= logMax) logVel = 0f;
        } else if (!logDrag) {
            logVel = 0f;
        }
    }

    // ---------------- 绘制 ----------------

    @Override
    public void draw(Canvas c) {
        drawBase(c);
        layout();

        float ts = titleSz();
        float top = dp(22) * u + dp(28) * u;
        String sub;
        if (phase == PH_TALENT) {
            sub = "选 " + picked.size() + "/" + pickLimit() + " 个词条";
        } else if (phase == PH_POINT) {
            sub = "剩余点数 " + Math.max(0, points - spent());
        } else {
            sub = (cheat ? "开挂 · " : "") + "第 " + age + " 年 · " + stageName();
        }
        T.textFixed(c, "人生重开", W() / 2f, top, ts, T.TEXT, true, Paint.Align.CENTER);
        T.textFixed(c, sub, W() / 2f, top + subSz() * 1.9f, subSz(),
                phase == PH_LIFE && !alive ? T.BAD : T.SUB, false, Paint.Align.CENTER);

        if (phase == PH_TALENT) drawTalent(c);
        else if (phase == PH_POINT) drawPoints(c);
        else drawLife(c);

        drawBottom(c);
    }

    private void drawBottom(Canvas c) {
        float bs = dp((compact ? 12 : 13)) * u;

        T.circle(c, backRect.centerX(), backRect.centerY(), backRect.width() / 2f,
                pressedBack ? 0x55FFFFFF : 0x33FFFFFF);
        T.icon(c, T.Icons.BACK, backRect.centerX(), backRect.centerY(),
                backRect.width() * 0.46f, pressedBack ? 0xFFFFFFFF : 0xFFE6E6E6);

        if (phase == PH_LIFE) {
            T.pill(c, btnAuto, auto ? T.ACCENT_BG : 0xFF2E2E33);
            T.textFixed(c, auto ? "暂停" : "自动", btnAuto.centerX(), baseOf(btnAuto, bs), bs,
                    auto ? T.ACCENT : 0xFFDDDDE2, false, Paint.Align.CENTER);

            T.pill(c, btnNext, pressedNext ? T.ACCENT_BG_DOWN : T.ACCENT_BG);
            T.textFixed(c, alive ? "继续" : "再来", btnNext.centerX(), baseOf(btnNext, bs), bs,
                    T.ACCENT, true, Paint.Align.CENTER);

            T.pill(c, btnRestart, pressedRestart ? T.CARD_DOWN : 0xFF2E2E33);
            T.textFixed(c, "重开", btnRestart.centerX(), baseOf(btnRestart, bs), bs,
                    0xFFDDDDE2, false, Paint.Align.CENTER);
        } else {
            T.pill(c, btnRestart, pressedRestart ? T.CARD_DOWN : 0xFF2E2E33);
            T.textFixed(c, "重置", btnRestart.centerX(), baseOf(btnRestart, bs), bs,
                    0xFFDDDDE2, false, Paint.Align.CENTER);

            T.pill(c, btnNext, pressedNext ? T.ACCENT_BG_DOWN : T.ACCENT_BG);
            String nt = phase == PH_TALENT ? "下一步" : "开始人生";
            T.textFixed(c, nt, btnNext.centerX(), baseOf(btnNext, bs), bs,
                    T.ACCENT, true, Paint.Align.CENTER);
        }
    }

    private void drawTalent(Canvas c) {
        float ns = dp(compact ? 11.5f : 12.5f) * u;
        float ds = dp(compact ? 9f : 9.5f) * u;
        for (int i = 0; i < 6; i++) {
            RectF r = candRow[i];
            Talent t = cand.get(i);
            boolean on = picked.contains(t);
            boolean down = pressedCand == i;
            if (Settings.glassOn) Bg.glass(c, r, r.height() / 2f);
            else T.pill(c, r, on ? T.ACCENT_BG : (down ? T.CARD_DOWN : 0xFF232327));
            if (on) T.pillStroke(c, r, T.ACCENT, Math.max(1f, dp(1.2f) * u));

            if (compact) {
                // 小屏一行放完：左边名字，右边效果
                T.textFixed(c, t.name, r.left + dp(10) * u, r.centerY() + ns * 0.35f, ns,
                        on ? T.ACCENT : T.TEXT, on, Paint.Align.LEFT);
                T.textFixed(c, t.desc, r.right - dp(10) * u, r.centerY() + ds * 0.34f, ds,
                        on ? 0xFFBFD4F5 : T.DIM, false, Paint.Align.RIGHT);
            } else {
                T.textFixed(c, t.name, r.left + dp(13) * u, r.centerY() - dp(2) * u, ns,
                        on ? T.ACCENT : T.TEXT, on, Paint.Align.LEFT);
                T.textFixed(c, t.desc, r.left + dp(13) * u, r.centerY() + ds * 1.55f, ds,
                        on ? 0xFFBFD4F5 : T.DIM, false, Paint.Align.LEFT);
            }

            if (on) {
                float ck = dp(compact ? 7 : 8.5f) * u;
                float ckx = r.right - dp(compact ? 26 : 16) * u;
                T.circle(c, ckx, r.centerY(), ck, T.ACCENT);
                T.icon(c, T.Icons.CHECK, ckx, r.centerY(), ck * 1.2f, 0xFF10203A);
            }
        }
    }

    private void drawPoints(Canvas c) {
        float ls = dp(compact ? 9.5f : 11.5f) * u;
        float vs = dp(compact ? 12 : 14) * u;
        for (int i = 0; i < 5; i++) {
            RectF r = indRow[i];
            if (Settings.glassOn) Bg.glass(c, r, r.height() / 2f);
            else T.pill(c, r, 0xFF232327);

            T.textFixed(c, ATTR[i], r.left + dp(compact ? 10 : 13) * u, r.centerY() + ls * 0.36f,
                    ls, T.SUB, false, Paint.Align.LEFT);

            float bx = r.left + dp(compact ? 36 : 46) * u;
            float bw = Math.max(dp(30) * u, r.width() - dp(compact ? 104 : 146) * u);
            float by = r.centerY();
            RectF bar = new RectF(bx, by - dp(2.5f) * u, bx + bw, by + dp(2.5f) * u);
            T.roundRect(c, bar, dp(3) * u, 0xFF2C2C31);
            float p = Math.min(1f, (a[i] - 1) / Math.max(1f, cap() - 1));
            if (p > 0) {
                RectF fill = new RectF(bar.left, bar.top, bar.left + bw * p, bar.bottom);
                T.roundRect(c, fill, dp(3) * u, i == HAP ? 0xFFE8A87C : T.ACCENT);
            }

            RectF mb = minusBox[i], pb = plusBox[i];
            T.circle(c, mb.centerX(), mb.centerY(), mb.width() / 2f,
                    pressedMinus == i ? 0x66FFFFFF : 0xFF303036);
            T.textFixed(c, "−", mb.centerX(), mb.centerY() + vs * 0.34f, vs,
                    a[i] > 1 ? T.TEXT : T.DIM, false, Paint.Align.CENTER);

            T.circle(c, pb.centerX(), pb.centerY(), pb.width() / 2f,
                    pressedPlus == i ? T.ACCENT_BG_DOWN : T.ACCENT_BG);
            T.textFixed(c, "+", pb.centerX(), pb.centerY() + vs * 0.34f, vs,
                    spent() < points && a[i] < cap() ? T.ACCENT : T.DIM, false, Paint.Align.CENTER);

            T.textFixed(c, String.valueOf(a[i]), pb.left - dp(compact ? 6 : 9) * u,
                    r.centerY() + vs * 0.36f, vs, T.TEXT, true, Paint.Align.RIGHT);
        }
    }

    private void drawLife(Canvas c) {
        if (Settings.glassOn) Bg.glass(c, cardRect, dp(16) * u);
        else T.roundRect(c, cardRect, dp(16) * u, 0xFF1B1B1E);
        if (compact) {
            // 小圆屏：五行竖排太吃高度，压成一行五列，把空间让给日志
            float colW = cardRect.width() / 5f;
            float ls2 = dp(8.5f) * u;
            float vs2 = dp(13) * u;
            for (int i = 0; i < 5; i++) {
                float ccx = cardRect.left + colW * (i + 0.5f);
                T.textFixed(c, ATTR[i], ccx, cardRect.centerY() - dp(2) * u, ls2,
                        T.SUB, false, Paint.Align.CENTER);
                T.textFixed(c, String.valueOf(a[i]), ccx, cardRect.centerY() + dp(12) * u, vs2,
                        T.TEXT, true, Paint.Align.CENTER);
            }
        } else {
        float rowH = cardRect.height() / 5f;
        float ls = dp(compact ? 8f : 9.5f) * u;
        float lw = dp(compact ? 20 : 26) * u;
        for (int i = 0; i < 5; i++) {
            float cy = cardRect.top + rowH * (i + 0.5f);
            T.textFixed(c, ATTR[i], cardRect.left + dp(compact ? 9 : 12) * u, cy + ls * 0.36f, ls,
                    T.SUB, false, Paint.Align.LEFT);
            float bx = cardRect.left + dp(compact ? 9 : 12) * u + lw;
            float bw = cardRect.width() - lw - dp(compact ? 32 : 42) * u - dp(9) * u;
            RectF bar = new RectF(bx, cy - dp(2.5f) * u, bx + bw, cy + dp(2.5f) * u);
            T.roundRect(c, bar, dp(2.5f) * u, 0xFF2C2C31);
            float p = Math.min(1f, a[i] / 20f);
            if (p > 0) {
                RectF fill = new RectF(bar.left, bar.top, bar.left + bw * p, bar.bottom);
                T.roundRect(c, fill, dp(2.5f) * u, i == HAP ? 0xFFE8A87C : T.ACCENT);
            }
            T.textFixed(c, String.valueOf(a[i]), cardRect.right - dp(9) * u, cy + ls * 0.36f,
                    ls, T.TEXT, true, Paint.Align.RIGHT);
        }

        }
        drawLog(c);
    }

    private static class LogItem {
        final String text;
        final int color;

        LogItem(String t, int c) {
            text = t;
            color = c;
        }
    }

    private static class Line {
        final String t;
        final int c;

        Line(String t, int c) {
            this.t = t;
            this.c = c;
        }
    }

    private void rebuildLines(float w, float fs) {
        lines.clear();
        for (LogItem it : log) {
            ArrayList<String> ws = T.wrapFixed(it.text, fs, w);
            for (int i = 0; i < ws.size(); i++) {
                // 续行压暗一点，读起来有层次
                int col = i == 0 ? it.color : (it.color & 0x00FFFFFF) | 0xB0000000;
                lines.add(new Line(ws.get(i), col));
            }
            lines.add(new Line("", 0));
        }
        lineH = fs * 1.55f;
        lineW = w;
        linesDirty = false;
    }

    private static final android.graphics.Paint FADE_P = new android.graphics.Paint();

    private void drawLog(Canvas c) {
        float fs = dp(compact ? 10.5f : 11.5f) * u;
        float inner = logRect.width() - dp(2) * u;
        if (linesDirty || Math.abs(lineW - inner) > 0.5f) rebuildLines(inner, fs);

        float viewH = logRect.height();
        float total = lines.size() * lineH;
        logMax = Math.max(0f, total - viewH);
        if (logScroll > logMax) logScroll = logMax;

        int sv = c.save();
        c.clipRect(logRect.left, logRect.top, logRect.right, logRect.bottom);

        float base;
        if (total <= viewH) base = logRect.top + fs;
        else base = logRect.bottom - total + fs + logScroll;

        float y = base;
        for (Line ln : lines) {
            if (y > logRect.top - lineH && y < logRect.bottom + lineH && ln.t.length() > 0) {
                T.textFixed(c, ln.t, logRect.left, y, fs, ln.c, false, Paint.Align.LEFT);
            }
            y += lineH;
        }

        // 上下两端淡出：被滚到边缘的半行自然消隐，而不是被硬切一刀
        if (logMax > 1f) {
            float fh = dp(10) * u;
            int bg = (T.BG & 0x00FFFFFF) | 0xFF000000;
            FADE_P.setShader(new android.graphics.LinearGradient(
                    logRect.left, logRect.top, logRect.left, logRect.top + fh,
                    bg, bg & 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(logRect.left, logRect.top, logRect.right, logRect.top + fh, FADE_P);
            if (logScroll < logMax - 1f) {
                FADE_P.setShader(new android.graphics.LinearGradient(
                        logRect.left, logRect.bottom - fh, logRect.left, logRect.bottom,
                        bg & 0x00FFFFFF, bg, android.graphics.Shader.TileMode.CLAMP));
                c.drawRect(logRect.left, logRect.bottom - fh, logRect.right, logRect.bottom, FADE_P);
            }
            FADE_P.setShader(null);
        }

        // 有滚动空间时右侧给一条细滚动条：位置、余量一眼可见，
        // 比在正文里塞"↑ 更早"干净，也不会压到第一行字
        if (logMax > 1f) {
            float tw = Math.max(2f, dp(2.5f) * u);
            float trackH = logRect.height() - dp(2) * u;
            float thumbH = Math.max(dp(18) * u, trackH * (viewH / total));
            float k = logMax <= 0f ? 0f : (logMax - logScroll) / logMax;
            float ty = logRect.top + dp(1) * u + k * (trackH - thumbH);
            RectF thumb = new RectF(logRect.right - tw, ty, logRect.right, ty + thumbH);
            T.roundRect(c, thumb, tw / 2f, 0x55FFFFFF);
        }
        c.restoreToCount(sv);
    }

    @Override
    public boolean animating() {
        return Math.abs(logVel) > 0.3f;
    }
}
