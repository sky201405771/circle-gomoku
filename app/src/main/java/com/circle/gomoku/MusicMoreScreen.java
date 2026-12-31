package com.circle.gomoku;

/** 播放设置：倍速、音量、睡眠定时、收藏、队列与文件信息。 */
public class MusicMoreScreen extends ListScreen {

    private final Music.Listener listener = new Music.Listener() {
        @Override
        public void onMusicChanged() {
            if (app.current == MusicMoreScreen.this) rebuild();
        }
    };

    public MusicMoreScreen(RootView app) {
        super(app, "播放设置", "倍速 · 音量 · 定时 · 队列");
    }

    @Override
    public void onShow() {
        Music.init(app.getContext());
        Music.addListener(listener);
        rebuild();
    }

    @Override
    public void onHide() {
        Music.removeListener(listener);
        super.onHide();
    }

    @Override
    protected void build() {
        Music.Track t = Music.current();

        if (t != null) {
            add("正在播放 · " + t.title, Music.playing() ? AppIcons.PLAY : AppIcons.PAUSE,
                    () -> app.push(new RoutePlayer(app)))
                    .value(Music.playing() ? "播放中" : "已暂停").accent(true);
        }

        add("播放倍速", AppIcons.SPARK, () -> {
            Music.cycleSpeed();
            app.toast("倍速 " + Music.speedName());
            rebuild();
        }).value(Music.speedName());

        Btn vol = add("音量", AppIcons.SOUND, null);
        vol.slider = true;
        vol.sMin = 0;
        vol.sMax = 100;
        vol.sVal = Music.volumePct();
        vol.unit = "%";
        vol.onChange = () -> Music.setVolumePct((int) vol.sVal);

        add("睡眠定时", AppIcons.MOON, () -> {
            int m = Music.cycleSleep();
            app.toast(m <= 0 ? "睡眠定时已关闭" : "将在 " + m + " 分钟后暂停");
            rebuild();
        }).value(Music.sleepText());

        if (t != null) {
            boolean fav = Music.isFav(t.path);
            add(fav ? "取消收藏" : "收藏这首", AppIcons.HEART, () -> {
                boolean now = Music.toggleFav(t.path);
                app.toast(now ? "已收藏" : "已取消收藏");
                rebuild();
            }).value(fav ? "已收藏" : "未收藏");
        }

        int ni = Music.nextIndex();
        if (ni >= 0 && ni != Music.index() && Music.size() > 0) {
            Music.Track nt = Music.tracks().get(ni);
            add("下一首 · " + nt.title, AppIcons.NEXT, () -> Music.play(app.getContext(), ni))
                    .value(Music.durText(nt.duration));
        } else if (Music.mode() == Music.SHUFFLE) {
            add("下一首", AppIcons.NEXT, () -> Music.next(app.getContext())).value("随机");
        }

        add("播放模式", AppIcons.REPEAT, () -> {
            Music.cycleMode();
            rebuild();
        }).value(Music.MODE_T[Music.mode()]);

        if (t != null) {
            add("复制文件路径", AppIcons.FILE, () -> {
                if (Updater.copy(app.getContext(), "音频路径", t.path)) app.toast("路径已复制");
                else app.toast("复制失败：" + t.path);
            });
        }

        note("数据都在这台设备上：收藏、最近播放和上次听到的位置会记住，重新扫描曲库也不会丢。"
                + "定时只在应用运行时生效，到点会自动暂停并保留进度。");
    }
}
