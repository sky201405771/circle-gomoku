package com.circle.gomoku;

/** 表冠与旋钮：方向、灵敏度，以及"到底有没有收到事件"的实时诊断。 */
class CrownScreen extends ListScreen {

    private Btn rowLast, rowSrc, rowCount;

    CrownScreen(RootView app) {
        super(app, "表冠与旋钮", "旋转 · 灵敏度 · 诊断");
    }

    @Override
    protected void build() {
        add("旋转方向", AppIcons.REFRESH, () -> {
            Settings.crownReverse = !Settings.crownReverse;
            Settings.save();
            Sfx.tap();
            rebuild();
        }).value(Settings.crownReverse ? "反向" : "正向");

        Btn sens = add("旋转灵敏度", AppIcons.GRID, null);
        sens.slider = true;
        sens.sMin = 30;
        sens.sMax = 250;
        sens.sVal = Settings.crownSens;
        sens.unit = "%";
        sens.onChange = () -> {
            Settings.crownSens = (int) sens.sVal;
            Settings.save();
        };

        rowLast = add("最近一次", 0, null).value(app.crownLast);
        rowSrc = add("输入来源", 0, null).value(app.crownSource);
        rowCount = add("事件统计", 0, null).value(countText());

        note("旋转表冠时，「最近一次」会跟着变，说明系统已经把表冠交给了本应用。"
                + "若它一直停在「还没有收到」，说明这台手表的系统没有把表冠开放给第三方应用，"
                + "这时用手指上下滑动、或在棋盘上双指拖动同样可以操作。");

        addSmall("清空记录", AppIcons.UNDO, () -> {
            app.crownLast = "还没有收到表冠事件";
            app.crownSource = "—";
            app.crownScrollEvents = 0;
            app.crownKeyEvents = 0;
            app.crownSteps = 0;
            rebuild();
        });
    }

    private String countText() {
        return "滚 " + app.crownScrollEvents + " · 键 " + app.crownKeyEvents
                + " · " + app.crownSteps + " 格";
    }

    @Override
    public void update() {
        super.update();
        if (rowLast == null) return;
        String last = app.crownLast;
        String src = app.crownSource;
        if (!last.equals(rowLast.value) || !src.equals(rowSrc.value)) {
            rowLast.value = last;
            rowSrc.value = src;
            rowCount.value = countText();
            invalidate();
        }
    }
}
