package com.circle.gomoku;

/** 设置主页（版式对齐参考图：居中标题 + 胶囊列表 + 底部小按钮）。 */
public class SettingsScreen extends ListScreen {

    public SettingsScreen(RootView app) {
        super(app, "设置", Ver.label(app.getContext()));
    }

    @Override
    protected void build() {
        add("外观与背景", AppIcons.SPARK, () -> app.push(new AppearanceScreen(app)))
                .value(Theme.name());
        add("文字显示", AppIcons.LIST, () -> app.push(new DisplayScreen(app)))
                .value(Settings.fontPct + "% " + Settings.WEIGHT_S[Settings.fontWeight]);
        add("对局设置", AppIcons.BOARD, () -> app.push(new SettingsGameScreen(app)))
                .value(Settings.boardN + "×" + Settings.boardN);
        add("AI 与托管", AppIcons.ROBOT, () -> app.push(new SettingsAIScreen(app)))
                .value(Settings.diffName(Settings.diff));
        add("声音与震动", AppIcons.SOUND, () -> app.push(new SettingsSoundScreen(app)))
                .value(Settings.sound ? "音效开" : "静音");
        add("表冠与旋钮", AppIcons.CLOCK, () -> app.push(new CrownScreen(app)))
                .value((Settings.crownReverse ? "反向" : "正向") + " " + Settings.crownSens + "%");
        add("手势对弈", AppIcons.GYRO, () -> app.push(new GestureScreen(app)))
                .value(Settings.gyroOn
                        ? "开 · " + Gesture.SENS_T[Settings.gyroPointer] : "关闭");
        add("转腕黑屏", AppIcons.MOON, () -> app.push(new BlackoutScreen(app)))
                .value(Settings.blackoutOn ? "开" : "关闭");
        add("后台悬浮球", AppIcons.GOMOKU, () -> app.push(new FloatScreen(app)))
                .value(Settings.floatOn ? "开" : "关闭");
        add("存储与权限", AppIcons.FOLDER, () -> app.push(new PermScreen(app)))
                .value(Perm.storageState(app.getContext()));
        add("恢复默认设置", AppIcons.REFRESH, () -> {
            if (confirmTwice("reset")) {
                Settings.resetAll();
                Bg.clear(app.getContext(), false);
                Bg.clear(app.getContext(), true);
                Theme.apply();
                Sfx.tap();
                rebuild();
                app.toast("已恢复默认设置");
            } else {
                app.toast("再点一次以恢复默认");
            }
        });
        add("人生重开", AppIcons.LIFE, () -> app.push(new LifeSettingsScreen(app)))
                .value(Settings.lifeAuto ? "自动" : "手动");
        addSmall("关于", AppIcons.INFO, () -> app.push(new AboutScreen(app)));
    }
}

class SettingsGameScreen extends ListScreen {

    public SettingsGameScreen(RootView app) {
        super(app, "对局设置", "点击切换");
    }

    @Override
    protected void build() {
        add("五子棋棋盘", AppIcons.GOMOKU, () -> {
            Settings.boardN = Settings.boardN == 15 ? 19 : Settings.boardN == 19 ? 13 : 15;
            Settings.save();
            Sfx.tap();
            rebuild();
        }).value(Settings.boardN + " 路");

        add("围棋棋盘", AppIcons.GO, () -> {
            Settings.goBoardN = Settings.goBoardN == 19 ? 13 : Settings.goBoardN == 13 ? 9 : 19;
            Settings.save();
            Sfx.tap();
            rebuild();
        }).value(Settings.goBoardN + " 路");

        add("2048 规格", AppIcons.TILE, () -> {
            Settings.board2048 = Settings.board2048 == 4 ? 5 : Settings.board2048 == 5 ? 6 : 4;
            Settings.save();
            Sfx.tap();
            rebuild();
        }).value(Settings.board2048 + "×" + Settings.board2048);

        add("执子颜色", AppIcons.GO, () -> {
            Settings.humanColor = Settings.humanColor == 1 ? 2 : 1;
            Settings.save();
            Sfx.tap();
            rebuild();
        }).value(Settings.humanColor == 1 ? "执黑先行" : "执白后行");

        add("落子确认", AppIcons.CHECK, () -> {
            Settings.confirmMove = !Settings.confirmMove;
            Settings.save();
            Sfx.tap();
            rebuild();
        }).value(Settings.confirmMove ? "开" : "关");

        add("显示坐标", AppIcons.GRID, () -> {
            Settings.showCoord = !Settings.showCoord;
            Settings.save();
            Sfx.tap();
            rebuild();
        }).value(Settings.showCoord ? "开" : "关");
    }
}

class SettingsAIScreen extends ListScreen {

    public SettingsAIScreen(RootView app) {
        super(app, "AI 与托管", "点击切换难度");
    }

    @Override
    protected void build() {
        add("五子棋 AI", AppIcons.GOMOKU, () -> cycle(Games.GOMOKU))
                .value(Settings.diffName(Settings.diff));
        add("围棋 AI", AppIcons.GO, () -> cycle(Games.GO))
                .value(Settings.diffName(Settings.goDiff));
        add("象棋 AI", AppIcons.CHESS, () -> cycle(Games.XIANGQI))
                .value(Settings.diffName(Settings.xqDiff));
        add("井字棋 AI", AppIcons.TTT, () -> cycle(Games.TTT))
                .value(Settings.diffName(Settings.tttDiff));
        add("托管棋力", AppIcons.ROBOT, () -> {
            int i = (Settings.level(Settings.hostDiff) + 1) % 5;
            Settings.hostDiff = Settings.DIFF_V[i];
            Settings.save();
            Sfx.tap();
            rebuild();
        }).value(Settings.diffName(Settings.hostDiff));
        add("托管节奏", AppIcons.CLOCK, () -> {
            Settings.hostSpeed = Settings.hostSpeed % 5 + 1;
            Settings.save();
            Sfx.tap();
            rebuild();
        }).value(hostName());
    }

    private String hostName() {
        return new String[]{"很慢", "慢", "标准", "快", "很快"}[Settings.hostSpeed - 1];
    }

    private void cycle(String gid) {
        String cur = Settings.diffOf(gid);
        int i = (Settings.level(cur) + 1) % 5;
        Settings.setDiff(gid, Settings.DIFF_V[i]);
        Sfx.tap();
        rebuild();
    }
}

class SettingsSoundScreen extends ListScreen {

    public SettingsSoundScreen(RootView app) {
        super(app, "声音与震动", "对局反馈");
    }

    @Override
    protected void build() {
        add("音效", AppIcons.SOUND, () -> {
            Settings.sound = !Settings.sound;
            Sfx.soundOn = Settings.sound;
            Settings.save();
            if (Settings.sound) Sfx.place(true);
            rebuild();
        }).value(Settings.sound ? "开" : "关");

        add("震动", AppIcons.SPARK, () -> {
            Settings.vib = !Settings.vib;
            Sfx.vibOn = Settings.vib;
            Settings.save();
            Sfx.buzz(20);
            rebuild();
        }).value(Settings.vib ? "开" : "关");
    }
}


/** 外观与背景：主题、屏幕形状、背景图与调节。 */
class AppearanceScreen extends ListScreen {

    public AppearanceScreen(RootView app) {
        super(app, "外观与背景", "主题 · 背景 · 屏幕");
    }

    @Override
    protected void build() {
        add("主题颜色", AppIcons.PALETTE, () -> app.push(new ThemeScreen(app)))
                .value(Theme.name());

        add("屏幕形状", AppIcons.SHAPE, () -> {
            Settings.roundScreen = !Settings.roundScreen;
            Settings.save();
            rebuild();
            app.toast(Settings.roundScreen ? "圆屏布局" : "方屏布局");
        }).value(Settings.roundScreen ? "圆屏" : "方屏");

        Btn blur = add("背景模糊", 0, null);
        blur.slider = true;
        blur.sMin = 0;
        blur.sMax = 100;
        blur.sVal = Settings.bgBlur;
        blur.unit = "%";
        blur.onChange = () -> {
            Settings.bgBlur = (int) blur.sVal;
            Settings.save();
        };

        Btn bright = add("背景亮度", 0, null);
        bright.slider = true;
        bright.sMin = 20;
        bright.sMax = 200;
        bright.sVal = Settings.bgBright;
        bright.unit = "%";
        bright.onChange = () -> {
            Settings.bgBright = (int) bright.sVal;
            Settings.save();
        };

        add("毛玻璃卡片", AppIcons.SPARK, () -> {
            Settings.glassOn = !Settings.glassOn;
            Settings.save();
            rebuild();
            Sfx.tap();
            app.toast(Settings.glassOn ? "卡片已透出背景" : "卡片恢复纯色");
        }).value(Settings.glassOn ? "已开启" : "关闭");

        Btn gb = add("毛玻璃模糊", 0, null);
        gb.slider = true;
        gb.sMin = 0;
        gb.sMax = 100;
        gb.sVal = Settings.glassBlur;
        gb.unit = "%";
        gb.enabled = Settings.glassOn;
        gb.onChange = () -> {
            Settings.glassBlur = (int) gb.sVal;
            Settings.save();
        };

        add("主界面背景", AppIcons.IMAGE, () -> app.pickImage(false))
                .value(Bg.has(false) ? "已设置" : "未设置");
        add("棋盘背景", AppIcons.IMAGE, () -> app.pickImage(true))
                .value(Bg.has(true) ? "已设置" : "未设置");

        add("恢复默认背景", AppIcons.REFRESH, () -> {
            Bg.clear(app.getContext(), false);
            Bg.clear(app.getContext(), true);
            Settings.bgBlur = 0;
            Settings.bgBright = 100;
            Settings.save();
            rebuild();
            app.toast("背景已恢复默认");
        });
    }
}

/** 文字与显示：界面大小、字体大小、字体粗细。 */
class DisplayScreen extends ListScreen {

    public DisplayScreen(RootView app) {
        super(app, "文字与显示", "界面大小 · 字号 · 字重");
    }

    @Override
    protected void build() {
        Btn ui = add("界面大小", AppIcons.SHAPE, null);
        ui.slider = true;
        ui.sMin = 75;
        ui.sMax = 135;
        ui.sVal = Settings.uiScalePct;
        ui.unit = "%";
        ui.onChange = () -> {
            Settings.uiScalePct = (int) ui.sVal;
            Settings.save();
        };
        ui.onRelease = () -> {
            app.applyDisplay();
            rebuild();
            app.toast("界面大小 " + Settings.uiScalePct + "%");
        };

        Btn fs = add("字体大小", AppIcons.LIST, null);
        fs.slider = true;
        fs.sMin = 80;
        fs.sMax = 140;
        fs.sVal = Settings.fontPct;
        fs.unit = "%";
        fs.onChange = () -> {
            Settings.fontPct = (int) fs.sVal;
            Settings.save();
            Settings.applyText();
            invalidate();
        };
        fs.onRelease = this::rebuild;

        add("字体粗细", AppIcons.SPARK, () -> {
            Settings.fontWeight = (Settings.fontWeight + 1) % Settings.WEIGHT_T.length;
            Settings.save();
            Settings.applyText();
            Sfx.tap();
            rebuild();
        }).value(Settings.WEIGHT_T[Settings.fontWeight]);

        add("列表与转场动效", AppIcons.SPARK, () -> {
            Settings.listMotion = (Settings.listMotion + 1) % Settings.MOTION_T.length;
            Settings.save();
            Sfx.tap();
            rebuild();
        }).value(Settings.MOTION_T[Settings.listMotion]);

        addSmall("恢复默认", AppIcons.REFRESH, () -> {
            Settings.uiScalePct = 100;
            Settings.fontPct = 100;
            Settings.fontWeight = 1;
            Settings.listMotion = 0;
            Settings.save();
            Settings.applyText();
            app.applyDisplay();
            rebuild();
            app.toast("文字与显示已恢复默认");
        });
    }
}

/** 主题色选择。 */
class ThemeScreen extends ListScreen {

    public ThemeScreen(RootView app) {
        super(app, "主题颜色", "选中后全局生效");
    }

    @Override
    protected void build() {
        for (int i = 0; i < Theme.NAMES.length; i++) {
            final int k = i;
            boolean on = Settings.theme == i;
            Btn b = add(Theme.NAMES[i], on ? AppIcons.CHECK : 0, () -> {
                Settings.theme = k;
                Settings.save();
                Theme.apply();
                rebuild();
                app.toast("已切换为" + Theme.NAMES[k]);
            });
            b.iconColor = Theme.ACCENT[i];
            b.value = on ? "使用中" : "";
        }
    }
}

/** 人生重开：自动继续与速度。 */
class LifeSettingsScreen extends ListScreen {

    public LifeSettingsScreen(RootView app) {
        super(app, "人生重开", "自动推进与节奏");
    }

    @Override
    protected void build() {
        add("自动继续", AppIcons.LIFE, () -> {
            Settings.lifeAuto = !Settings.lifeAuto;
            Settings.save();
            rebuild();
        }).value(Settings.lifeAuto ? "开" : "关");

        Btn sp = add("推进速度", AppIcons.CLOCK, null);
        sp.slider = true;
        sp.sMin = 1;
        sp.sMax = 5;
        sp.sVal = Settings.lifeSpeed;
        sp.unit = " 档";
        sp.onChange = () -> {
            Settings.lifeSpeed = (int) sp.sVal;
            Settings.save();
        };
    }
}

class GestureScreen extends ListScreen {

    public GestureScreen(RootView app) {
        super(app, "手势对弈", "倾斜定点，握拳确认");
    }

    @Override
    protected void build() {
        add("手势控制", AppIcons.GYRO, () -> {
            Settings.gyroOn = !Settings.gyroOn;
            Settings.save();
            Sfx.tap();
            rebuild();
        }).value(Settings.gyroOn ? "已开启" : "关闭");

        add("移动灵敏度", AppIcons.ARROW, () -> {
            Settings.gyroPointer = (Settings.gyroPointer + 1) % Gesture.SENS_T.length;
            Settings.save();
            Sfx.tap();
            rebuild();
        }).value(Gesture.SENS_T[Settings.gyroPointer]);

        add("握拳灵敏度", AppIcons.CHECK, () -> {
            Settings.gyroGrip = (Settings.gyroGrip + 1) % Gesture.SENS_T.length;
            Settings.save();
            Sfx.tap();
            rebuild();
        }).value(Gesture.SENS_T[Settings.gyroGrip]);

        add("传感器诊断", AppIcons.INFO, () -> app.push(new SensorScreen(app)))
                .value(Tilt.describe(app.getContext()));

        note("进棋盘后右上角多一个手掌键，点一下就能开关手势。开启后手腕的倾斜角度"
                + "直接对应光标位置：偏多少格就走多少格，手一停光标就定在那儿，"
                + "回正就回原位 —— 不会再顺着一侧一直滑。");
        note("握拳一次选中光标所在格，再握一次落子；中途走格会改选新位置。"
                + "悔棋、提示、托管等按钮用手指点，和以前一样。");
        note("移动灵敏度管倾斜多少度走一格：迟钝档要歪得更多才动，灵敏档轻轻一偏就走。"
                + "握拳灵敏度管要多大力气才算一次握拳。");
        note("棋盘大、手腕转不到角上时，先把光标走到边缘，关掉再开一次手势就重新定心，"
                + "可以接着往外走。");
        note("没有旋转矢量的表也支持：会自动改用原始陀螺仪积分，再不行退回重力感应。"
                + "手感以旋转矢量为准，回退方案灵敏度和稳定性都会差一些。");
    }
}

/**
 * 转腕黑屏的开关与说明。
 *
 * 开关必须即时生效：改完立刻调 {@link RootView#setBlackout(boolean)}，
 * 否则用户会以为没打开、转头再转两下手腕发现没反应。
 */
class BlackoutScreen extends ListScreen {

    public BlackoutScreen(RootView app) {
        super(app, "转腕黑屏", "转两下黑屏 · 转三下恢复");
    }

    @Override
    protected void build() {
        add("转腕黑屏", AppIcons.MOON, () -> {
            Settings.blackoutOn = !Settings.blackoutOn;
            Settings.save();
            app.setBlackout(Settings.blackoutOn);
            Sfx.tap();
            if (Settings.blackoutOn) {
                app.toast(app.blackoutReady()
                        ? "已开启 · 转两下试试" : "已开启 · 但没找到陀螺仪");
            }
            rebuild();
        }).value(Settings.blackoutOn ? "开" : "关闭");

        add("传感器", AppIcons.GYRO, () -> app.push(new SensorScreen(app)))
                .value(Blackout.describe(app.getContext()));

        add("完整说明", AppIcons.INFO, () ->
                app.push(new TextScreen(app, "转腕黑屏 · 使用说明", Rules.blackout())));

        note("快速转腕两下 → 整屏变黑；黑屏时再快速转三下 → 恢复。"
                + "两下之间不要超过一秒，每下大约转四分之一圈。");
        note("黑屏时点一下屏幕或按返回键也能恢复 —— 这是留的逃生口，"
                + "免得传感器认不出动作时被困在全黑界面里。");
        note("黑屏只是让屏幕显示全黑，没有真正锁屏或静音，通知该来还是会来。");
        note("开启后会常驻监听陀螺仪，比平时多一些耗电；不用时建议关掉。");
    }
}

/**
 * 后台悬浮球：开关、权限状态与说明。
 *
 * <p>开关必须同时满足「用户想开」和「系统允许」，否则会出现
 * 勾上了但切后台什么都没有的情况。</p>
 */
class FloatScreen extends ListScreen {

    public FloatScreen(RootView app) {
        super(app, "后台悬浮球", "切到后台时的回到棋弈入口");
    }

    @Override
    public void onExternal() {
        if (app.current == this) rebuild();
    }

    @Override
    protected void build() {
        add("悬浮球", AppIcons.GOMOKU, () -> toggle())
                .value(Settings.floatOn ? "开" : "关闭");

        add("悬浮窗权限", AppIcons.SHAPE, () -> {
            android.app.Activity a = app.getContext() instanceof android.app.Activity
                    ? (android.app.Activity) app.getContext() : null;
            if (a != null) Perm.askOverlay(a);
        }).value(Perm.overlay(app.getContext()) ? "已授权" : "未授权");

        add("通知权限", AppIcons.INFO, () -> {
            android.app.Activity a = app.getContext() instanceof android.app.Activity
                    ? (android.app.Activity) app.getContext() : null;
            if (a != null) Perm.askNotifications(a);
        }).value(Perm.notifications(app.getContext()) ? "已授权" : "未授权");

        add("立即显示", AppIcons.PLAY, () -> {
            if (!Perm.overlay(app.getContext())) {
                app.toast("先开启悬浮窗权限");
                return;
            }
            Settings.floatOn = true;
            Settings.save();
            FloatService.show(app.getContext());
            rebuild();
            app.toast("悬浮球已显示 · 可拖动试试");
        }).value(FloatService.running() ? "正在显示" : "预览");

        add("关闭悬浮球", AppIcons.MINUS, () -> {
            Settings.floatOn = false;
            Settings.save();
            FloatService.hide(app.getContext());
            rebuild();
            app.toast("已关闭悬浮球");
        });

        note("开启后，切到别的应用或桌面时会浮出一颗小球；单击回到棋弈，拖动换位置，"
                + "松手自动贴到最近的左右边缘，长按关闭。");
        note("圆形表盘上，球心被限制在屏幕圆内：拖到四个角也只会在圆弧以内，"
                + "不会有一半悬在黑色边框外面点不到。");
        note("悬浮球靠一个常驻的前台服务实现，通知栏会有一条「棋弈悬浮球」。"
                + "它会多耗一点电，不用时记得关掉。");
        note("部分系统（华为、小米等）会限制后台弹出窗口，如果切后台看不到球，"
                + "需要在系统的应用管理里允许「显示在其他应用上层」和「自启动」。");
    }

    private void toggle() {
        if (Settings.floatOn) {
            Settings.floatOn = false;
            Settings.save();
            FloatService.hide(app.getContext());
            app.toast("已关闭悬浮球");
        } else {
            if (!Perm.overlay(app.getContext())) {
                app.toast("先开启「悬浮窗权限」");
                android.app.Activity a = app.getContext() instanceof android.app.Activity
                        ? (android.app.Activity) app.getContext() : null;
                if (a != null) Perm.askOverlay(a);
                rebuild();
                return;
            }
            Settings.floatOn = true;
            Settings.save();
            if (!Perm.notifications(app.getContext())) {
                android.app.Activity a = app.getContext() instanceof android.app.Activity
                        ? (android.app.Activity) app.getContext() : null;
                if (a != null) Perm.askNotifications(a);
            }
            app.toast("已开启 · 切到后台就能看到");
        }
        rebuild();
    }
}

/** 存储与权限：把四个和文件 / 音乐 / 后台有关的授权集中在一页。 */
class PermScreen extends ListScreen {

    public PermScreen(RootView app) {
        super(app, "存储与权限", "文件 · 音乐 · 通知 · 悬浮窗");
    }

    @Override
    public void onExternal() {
        if (app.current == this) rebuild();
    }

    @Override
    protected void build() {
        add("所有文件访问", AppIcons.FOLDER, () -> askAll())
                .value(Perm.storageState(app.getContext()));
        add("音频读取", AppIcons.MUSIC, () -> askAudio())
                .value(Perm.mediaAudio(app.getContext()) ? "已授权" : "未授权");
        add("通知", AppIcons.INFO, () -> askNotif())
                .value(Perm.notifications(app.getContext()) ? "已授权" : "未授权");
        add("悬浮窗", AppIcons.SHAPE, () -> askOverlay())
                .value(Perm.overlay(app.getContext()) ? "已授权" : "未授权");

        note("「所有文件访问」是 Android 11 引入的独立开关，打开后文件管理器才能"
                + "浏览内部存储和存储卡里的任意目录，音乐扫描也依赖它。");
        note("文件管理器只用这个权限读写你点开的文件，没有后台上传；"
                + "卸载应用后系统会自动收回。");
        note("Android 13 起通知也要单独授权，否则后台播放和悬浮球的通知不会显示，"
                + "但服务本身仍会运行。");
    }

    private android.app.Activity act() {
        return app.getContext() instanceof android.app.Activity
                ? (android.app.Activity) app.getContext() : null;
    }

    private void askAll() {
        android.app.Activity a = act();
        if (a != null) Perm.askAllFiles(a);
        else app.toast("无法打开系统设置");
    }

    private void askAudio() {
        android.app.Activity a = act();
        if (a != null) Perm.askAudio(a);
        else app.toast("无法申请权限");
    }

    private void askNotif() {
        android.app.Activity a = act();
        if (a != null) Perm.askNotifications(a);
        else app.toast("无法申请权限");
    }

    private void askOverlay() {
        android.app.Activity a = act();
        if (a != null) Perm.askOverlay(a);
        else app.toast("无法打开系统设置");
    }
}
