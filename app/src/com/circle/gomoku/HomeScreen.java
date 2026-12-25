package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/** 主菜单。 */
public class HomeScreen extends ListScreen {

    /** 退出确认弹窗：主界面右滑或按返回键都走这里，避免手一划就把应用划没了。 */
    private boolean askExit = false;
    private boolean pressYes = false, pressNo = false;
    private final RectF yesBox = new RectF(), noBox = new RectF(), askCard = new RectF();

    public HomeScreen(RootView app) {
        super(app, "棋丸", Ver.label(app.getContext()));
        showBack = false;
    }

    @Override
    protected boolean useBg() {
        return true;
    }

    @Override
    protected float bottomInset() {
        return super.bottomInset() + dp(10) * ui();
    }

    @Override
    protected void build() {
        add("五子棋", AppIcons.GOMOKU, () -> app.push(new ModeScreen(app, "gomoku")));
        add("围棋", AppIcons.GO, () -> app.push(new ModeScreen(app, "go")));
        add("中国象棋", AppIcons.CHESS, () -> app.push(new ModeScreen(app, "xiangqi")));
        add("井字棋", AppIcons.TTT, () -> app.push(new ModeScreen(app, "tictactoe")));
        add("2048", AppIcons.TILE, () -> app.push(new ModeScreen(app, "2048")));
        add("扫雷", AppIcons.BOMB, () -> app.push(new MinesScreen(app)));
        add("重力迷宫", AppIcons.MAZE, () -> app.push(new MazeScreen(app)));
        add("人生重开", AppIcons.LIFE, () -> app.push(new ModeScreen(app, "life")));
        add("台球", AppIcons.POOL, () -> app.push(new ModeScreen(app, "pool")));
        add("海龟汤", AppIcons.SOUP, () -> app.push(new ModeScreen(app, "soup")));
        add("音乐", AppIcons.MUSIC, () -> app.push(new MusicScreen(app)));
        add("文件", AppIcons.FOLDER, () -> app.push(new FilesScreen(app)));
        String newer = AutoUpdate.newer(app.getContext());
        add("检查更新", AppIcons.CLOUD, () -> app.push(new UpdateScreen(app)))
                .value(newer.length() > 0 ? "有新版本" : "");

        addSmall("战绩", AppIcons.STATS, () -> app.push(new StatsScreen(app)));
        addSmall("设置", AppIcons.GEAR, () -> app.push(new SettingsScreen(app)));
        addSmall("关于", AppIcons.INFO, () -> app.push(new AboutScreen(app)));
    }

    @Override
    public void onExternal() {
        // 自动检测回来 / 从更新页返回后刷新「检查更新」上的新版本标记
        if (app.current == this) rebuild();
    }

    // ---------------- 退出确认 ----------------

    @Override
    public void onShow() {
        super.onShow();
        askExit = false;
        pressYes = pressNo = false;
    }

    @Override
    public boolean onBack() {
        if (askExit) {
            askExit = false;
            pressYes = pressNo = false;
            invalidate();
            return true;
        }
        askExit = true;
        pressYes = pressNo = false;
        Sfx.tap();
        invalidate();
        return true;
    }

    @Override
    public boolean swipeBackSupported() {
        return true;
    }

    @Override
    public boolean onSwipeBack() {
        return onBack();
    }

    @Override
    public boolean onTouch(int action, float x, float y) {
        if (!askExit) return super.onTouch(action, x, y);
        if (action == 0) {
            pressYes = yesBox.contains(x, y);
            pressNo = noBox.contains(x, y);
            invalidate();
            return true;
        }
        if (action == 2) {
            if (pressYes && yesBox.contains(x, y)) {
                askExit = false;
                Sfx.tap();
                app.exitApp();
                return true;
            }
            if (pressNo && noBox.contains(x, y)) {
                askExit = false;
                Sfx.tap();
            }
            pressYes = pressNo = false;
            invalidate();
            return true;
        }
        if (action == 3) {
            pressYes = pressNo = false;
            invalidate();
        }
        return true;
    }

    @Override
    public void draw(Canvas c) {
        super.draw(c);
        if (askExit) drawAsk(c);
    }

    private void drawAsk(Canvas c) {
        c.drawColor(0xC0000000);
        float u = ui();
        float w = Math.min(contentW, dp(320) * u);
        float h = Math.min(dp(176) * u, Math.min(W(), H()) * 0.60f);
        float cx = W() / 2f, cy = H() / 2f;
        askCard.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f);
        T.roundRect(c, askCard, dp(roundLayout() ? 32 : 24) * u, 0xFF232326);

        float ts = dp(17) * u;
        float ss = dp(11.5f) * u;
        RectF row = new RectF(askCard.left, askCard.top + h * 0.14f,
                askCard.right, askCard.top + h * 0.14f + ts * 2.4f);
        T.text(c, "退出棋丸？", cx, T.baseline(row, ts), ts, T.TEXT, true, Paint.Align.CENTER);
        row.set(askCard.left, row.bottom, askCard.right, row.bottom + ss * 2.6f);
        T.text(c, "当前进度会自动保存", cx, T.baseline(row, ss), ss, T.SUB, false,
                Paint.Align.CENTER);

        float pad = dp(15) * u;
        float bh = Math.min(dp(40) * u, h * 0.26f);
        float by = askCard.bottom - pad - bh;
        float bw = (w - pad * 3f) / 2f;
        noBox.set(askCard.left + pad, by, askCard.left + pad + bw, by + bh);
        yesBox.set(askCard.right - pad - bw, by, askCard.right - pad, by + bh);

        float bs = dp(13) * u;
        T.pill(c, noBox, pressNo ? 0x3DFFFFFF : 0x26FFFFFF);
        T.text(c, "取消", noBox.centerX(), T.baseline(noBox, bs), bs, T.TEXT, false,
                Paint.Align.CENTER);
        T.pill(c, yesBox, pressYes ? T.ACCENT : T.ACCENT_BG);
        T.text(c, "退出", yesBox.centerX(), T.baseline(yesBox, bs), bs,
                pressYes ? 0xFFFFFFFF : T.ACCENT, true, Paint.Align.CENTER);
    }
}
