package com.circle.gomoku;

import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.ArrayList;

/** 纯文本滚动页（规则、关于）。 */
public class TextScreen extends Screen {

    private final String body;

    /** Compose 文本页读取正文。 */
    public String bodyText() {
        return body;
    }
    private ArrayList<String> lines = new ArrayList<>();
    private float cachedW = -1;
    private float lineH;

    public TextScreen(RootView app, String title, String body) {
        super(app);
        this.title = title;
        this.subtitle = "";
        this.body = body;
        showBack = true;
    }

    @Override
    public void draw(Canvas c) {
        drawBase(c);
        computeContent();
        float ts = dp(15) * ui();
        if (cachedW != contentW) {
            lines = T.wrap(body, ts, contentW);
            cachedW = contentW;
        }
        lineH = ts * 1.68f;
        float startY = listTop + dp(4) * ui();
        totalHeight = lines.size() * lineH + dp(40) * ui();
        maxScroll = Math.max(0, totalHeight - (H() - startY - dp(8) * ui() - bottomInset()));
        if (scrollY > maxScroll) scrollY = maxScroll;

        int sv = c.save();
        c.clipRect(0, listTop, W(), H() - bottomInset());
        float y = startY + ts - scrollY;
        for (String ln : lines) {
            if (y > listTop - lineH && y < H() + lineH) {
                T.text(c, ln, contentX, y, ts, 0xFFD5D5DA, false, Paint.Align.LEFT);
            }
            y += lineH;
        }
        c.restoreToCount(sv);

        drawScrollBar(c);
        layoutHeader(c);
        drawBack(c);
    }

    private float totalHeight = 0;

    @Override
    public boolean onTouch(int action, float x, float y) {
        return super.onTouch(action, x, y);
    }
}
