package com.circle.gomoku;

/** 难度选择，选完直接开局。 */
public class DiffScreen extends ListScreen {

    private final String gid;

    public DiffScreen(RootView app, String gid) {
        super(app, "AI 难度", Games.name(gid) + " · 选择对手强度");
        this.gid = gid;
    }

    @Override
    protected void build() {
        String cur = Settings.diffOf(gid);
        for (int i = 4; i >= 0; i--) {
            final String v = Settings.DIFF_V[i];
            Btn b = add(Settings.DIFF_T[i], 0, () -> {
                Settings.setDiff(gid, v);
                Sfx.tap();
                app.pop();
                app.push(new BoardScreen(app, gid, "ai"));
            });
            if (v.equals(cur)) b.value("当前");
        }
        addSmall("说明", AppIcons.INFO, () -> app.toast(desc()));
    }

    private String desc() {
        String cur = Settings.diffOf(gid);
        switch (Settings.level(cur)) {
            case 0: return "白痴：几乎随机落子，适合熟悉规则";
            case 1: return "简单：只看眼前一步";
            case 2: return "普通：会进攻也会防守";
            case 3: return "困难：多步搜索，失误很少";
            default: return "地狱：全力搜索，请谨慎挑战";
        }
    }
}
