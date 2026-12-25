#!/usr/bin/env python3
"""生成「棋丸」启动器图标：朱砂底 + 象牙白「丸」字，字里的点是颗黑棋子。

「棋丸」取自《淮南子·齐俗训》「譬若播棋丸于地，员者走泽，方者处高」：
圆棋子滚得顺。图标只画一个圆润的「丸」——不画棋盘格，避开清一色的
木纹棋盘 + 黑白子图标。

产物：
  res/mipmap-*/ic_launcher.png          传统方形图标（圆盘，透明四角）
  res/drawable-nodpi/ic_launcher_fg.png 自适应图标前景（432×432，只含字，安全区内）
  /tmp/icons/preview_*.png              预览图（512 及深/浅底对照）
"""
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "res")
OUT = "/tmp/icons"

# 朱砂红：左上亮、右下沉
BG_A = (232, 84, 48)
BG_B = (174, 40, 24)
IVORY = (255, 244, 222)
INK = (26, 21, 18)

# 自适应图标：前景 432 中可见圆直径约 288（mask 会把外圈裁掉）
FG_SIZE = 432
FG_DISC = 288

SIZES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}


def bez(p0, p1, p2, n=64):
    out = []
    for i in range(n + 1):
        t = i / n
        x = (1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t * t * p2[0]
        y = (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t * t * p2[1]
        out.append((x, y))
    return out


def round_stroke(layer, pts, w, fill):
    d = ImageDraw.Draw(layer)
    r = w / 2.0
    for i in range(len(pts) - 1):
        d.line((pts[i][0], pts[i][1], pts[i + 1][0], pts[i + 1][1]),
               fill=fill, width=int(round(w)))
    for i in range(0, len(pts), 2):
        x, y = pts[i]
        d.ellipse((x - r, y - r, x + r, y + r), fill=fill)
    x, y = pts[-1]
    d.ellipse((x - r, y - r, x + r, y + r), fill=fill)


def glyph_paths(sz):
    """在 1024 坐标系里画「丸」：丿 + 横折弯钩，圆头粗笔；点留给棋子。"""
    k = sz / 1024.0

    def P(x, y):
        return (x * k, y * k)

    left = bez(P(498, 205), P(430, 480), P(238, 808))
    top = [P(250, 338), P(420, 338), P(610, 338)]
    right = bez(P(610, 338), P(752, 352), P(752, 520)) + \
        bez(P(752, 520), P(752, 700), P(722, 790))[1:]
    hook = bez(P(722, 790), P(612, 820), P(512, 742))
    return left, top + right + hook


def glyph_layer(sz, stroke_w=146, dot_r=96, dot_xy=(606, 536), with_shadow=True):
    """透明底上只画字与棋子点（含投影）。"""
    layer = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
    left, curve = glyph_paths(sz)
    w = stroke_w * sz / 1024.0
    cx, cy = dot_xy[0] * sz / 1024.0, dot_xy[1] * sz / 1024.0
    r = dot_r * sz / 1024.0

    if with_shadow:
        sh = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
        round_stroke(sh, left, w, (0, 0, 0, 130))
        round_stroke(sh, curve, w, (0, 0, 0, 130))
        ImageDraw.Draw(sh).ellipse((cx - r, cy - r, cx + r, cy + r), fill=(0, 0, 0, 130))
        sh = sh.filter(ImageFilter.GaussianBlur(sz * 0.011))
        off = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
        off.paste(sh, (0, int(sz * 0.014)))
        layer = Image.alpha_composite(layer, off)

    g = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
    round_stroke(g, left, w, IVORY + (255,))
    round_stroke(g, curve, w, IVORY + (255,))
    layer = Image.alpha_composite(layer, g)

    # 棋子点：墨色圆石，左上一点高光
    stone = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
    d = ImageDraw.Draw(stone)
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=INK + (255,))
    # 边缘一圈极淡暖色反光，像石子而不是墨团
    edge = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
    ImageDraw.Draw(edge).ellipse((cx - r * 0.78, cy - r * 0.78, cx + r * 0.78, cy + r * 0.78),
                                 outline=(255, 236, 205, 26), width=max(1, int(r * 0.07)))
    stone = Image.alpha_composite(stone, edge)
    gl = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
    ImageDraw.Draw(gl).ellipse((cx - r * 0.62, cy - r * 0.68, cx + r * 0.18, cy - r * 0.12),
                               fill=(255, 255, 255, 64))
    gl = gl.filter(ImageFilter.GaussianBlur(r * 0.17))
    stone = Image.alpha_composite(stone, gl)
    layer = Image.alpha_composite(layer, stone)
    return layer


def background(sz):
    """朱砂渐变 + 左上柔光。"""
    y, x = np.mgrid[0:sz, 0:sz].astype(np.float32)
    u = x / (sz - 1)
    v = y / (sz - 1)
    t = np.clip(u * 0.35 + v * 0.65, 0, 1) ** 1.05
    arr = np.zeros((sz, sz, 3), np.float32)
    for i in range(3):
        arr[..., i] = BG_A[i] * (1 - t) + BG_B[i] * t
    d = np.sqrt(((u - 0.30) / 0.5) ** 2 + ((v - 0.20) / 0.5) ** 2)
    glow = np.clip(1 - d, 0, 1) ** 2 * 0.10
    arr = arr + 255 * glow[..., None] * np.array([1.0, 0.85, 0.6], np.float32)
    arr = np.clip(arr, 0, 255).astype(np.uint8)
    return Image.fromarray(arr, "RGB").convert("RGBA")


def full_icon(sz):
    """非自适应用：圆盘图标（透明四角）。"""
    base = background(sz)
    base = Image.alpha_composite(base, glyph_layer(sz))
    # 贴边一圈极淡的暖色内沿，红底不至于糊成一片
    rim = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
    ImageDraw.Draw(rim).ellipse((0, 0, sz - 1, sz - 1),
                                outline=(255, 240, 210, 24), width=max(1, int(sz * 0.011)))
    base = Image.alpha_composite(base, rim)
    mask = Image.new("L", (sz, sz), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, sz - 1, sz - 1), fill=255)
    base.putalpha(mask)
    return base


def adaptive_fg():
    """432 前景只放字；缩到可见圆直径，居中留出 72px 安全边。"""
    fg = Image.new("RGBA", (FG_SIZE, FG_SIZE), (0, 0, 0, 0))
    g = glyph_layer(FG_DISC)
    off = (FG_SIZE - FG_DISC) // 2
    fg.alpha_composite(g, (off, off))
    return fg


def main():
    os.makedirs(OUT, exist_ok=True)
    # 1024 画布出母版，再降采样，边缘才干净
    master = full_icon(1024)
    for folder, px in SIZES.items():
        d = os.path.join(RES, folder)
        os.makedirs(d, exist_ok=True)
        master.resize((px, px), Image.LANCZOS).save(os.path.join(d, "ic_launcher.png"))

    fg = adaptive_fg()
    os.makedirs(os.path.join(RES, "drawable-nodpi"), exist_ok=True)
    fg.save(os.path.join(RES, "drawable-nodpi", "ic_launcher_fg.png"))

    master.resize((512, 512), Image.LANCZOS).save(os.path.join(OUT, "preview_512.png"))

    # 对照：深色 / 浅色底上，512 / 144 / 96 / 48 / 32
    sheet = Image.new("RGB", (860, 580), (18, 18, 22))
    light = Image.new("RGB", (430, 580), (236, 236, 240))
    sheet.paste(light, (430, 0))
    big = master.resize((360, 360), Image.LANCZOS)
    for x0 in (35, 465):
        sheet.paste(big, (x0, 20), big)
        for i, s in enumerate((144, 96, 48, 32)):
            ic = master.resize((s, s), Image.LANCZOS)
            sheet.paste(ic, (x0 + 96 - s // 2 + i * 78, 430 + (144 - s) // 2), ic)
    sheet.save(os.path.join(OUT, "preview_sheet.png"))
    print("icons written")


if __name__ == "__main__":
    main()
