#!/usr/bin/env python3
"""生成「棋弈」启动器图标：棋盘 + 黑白双子，多密度输出。支持浅底/深底两套主题。"""
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

OUT = "/tmp/icons"
os.makedirs(OUT, exist_ok=True)

SS = 8  # 超采样倍数

THEMES = {
    "light": dict(
        bg_center=(246, 241, 231), bg_edge=(214, 204, 186),
        grid=(95, 78, 54), grid_a=0.86,
        dark_stone=(17, 19, 23), dark_edge=(0, 0, 0), dark_hl=54,
        light_stone=(254, 254, 253), light_low=(234, 233, 229), light_edge=(176, 172, 164),
        sh_a=92, ring=(0, 0, 0, 0),
    ),
    "dark": dict(
        bg_center=(24, 27, 34), bg_edge=(6, 7, 10),
        grid=(214, 178, 118), grid_a=0.66,
        dark_stone=(38, 43, 54), dark_edge=(104, 116, 136), dark_hl=40,
        light_stone=(246, 247, 250), light_low=(196, 202, 216), light_edge=(150, 156, 170),
        sh_a=120, ring=(255, 255, 255, 16),
    ),
    "vivid_yellow": dict(
        bg_center=(255, 199, 77), bg_edge=(242, 165, 52), flat=True,
        grid=(96, 56, 16), grid_a=0.90,
        dark_stone=(16, 16, 18), dark_edge=(0, 0, 0), dark_hl=56,
        light_stone=(255, 253, 246), light_low=(226, 214, 190), light_edge=(146, 112, 70),
        sh_a=84, ring=(0, 0, 0, 0), power=2.0,
    ),
    "vivid_blue": dict(
        bg_center=(86, 148, 255), bg_edge=(62, 106, 214), flat=True,
        grid=(255, 255, 255), grid_a=0.34,
        dark_stone=(10, 16, 32), dark_edge=(0, 0, 0), dark_hl=70,
        light_stone=(255, 255, 255), light_low=(214, 226, 245), light_edge=(82, 116, 172),
        sh_a=104, ring=(0, 0, 0, 0),
    ),
    "vivid_coral": dict(
        bg_center=(255, 180, 156), bg_edge=(240, 82, 58),
        grid=(124, 34, 21), grid_a=0.82,
        dark_stone=(26, 10, 8), dark_edge=(0, 0, 0), dark_hl=62,
        light_stone=(255, 249, 245), light_low=(238, 208, 198), light_edge=(168, 106, 92),
        sh_a=92, ring=(0, 0, 0, 0),
    ),
}


def radial(size, c1, c2, power=1.05):
    y, x = np.mgrid[0:size, 0:size]
    cx = cy = (size - 1) / 2
    r = np.sqrt((x - cx) ** 2 + (y - cy) ** 2) / (size * 0.5)
    t = np.clip(r, 0, 1) ** power
    img = np.zeros((size, size, 3), dtype=np.float32)
    for i in range(3):
        img[..., i] = c1[i] * (1 - t) + c2[i] * t
    return img


def spaced_alpha(a, k):
    return int(a * k)


def draw_icon(px, line_w, stone_r, theme="light", grid_n=4, lo_r=0.215, hi_r=0.785, k1=1, k2=3):
    P = THEMES[theme]
    S = px * SS
    if P.get("flat"):
        base_rgb = np.array(P["bg_center"], dtype=np.float32)
        g = np.linspace(1.075, 0.93, S, dtype=np.float32)[:, None, None]
        arr = np.clip(np.broadcast_to(base_rgb, (S, S, 3)) * g, 0, 255)
    else:
        arr = radial(S, P["bg_center"], P["bg_edge"], P.get("power", 1.05))
    base = Image.fromarray(arr.astype(np.uint8), "RGB").convert("RGBA")

    mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, S - 1, S - 1), fill=255)

    layer = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)

    # 贴边极淡内环，给圆一点边界（不内缩太多，避免出现"双环"）
    ring = max(1, int(S * 0.010))
    d.ellipse((ring, ring, S - 1 - ring, S - 1 - ring),
              outline=P["ring"], width=max(1, int(S * 0.004)))

    # 棋盘 4x4 格（5 条线）
    lo, hi = lo_r * S, hi_r * S
    n = grid_n
    lw = max(1, int(line_w * S))
    ga = int(255 * P["grid_a"])
    for i in range(n + 1):
        p = lo + (hi - lo) * i / n
        d.line((p, lo, p, hi), fill=P["grid"] + (ga,), width=lw)
        d.line((lo, p, hi, p), fill=P["grid"] + (ga,), width=lw)

    base = Image.alpha_composite(base, layer)
    base.putalpha(mask)

    r = stone_r * S
    yy, xx = np.mgrid[0:S, 0:S]
    step = (hi_r - lo_r) / grid_n
    x1 = y1 = (lo_r + step * k1) * S
    x2 = y2 = (lo_r + step * k2) * S

    # 投影
    sh = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ds = ImageDraw.Draw(sh)
    for (cx, cy) in ((x1, y1), (x2, y2)):
        ds.ellipse((cx - r * 0.98, cy - r * 0.9 + S * 0.013,
                    cx + r * 1.02, cy + r * 1.08 + S * 0.013), fill=(0, 0, 0, P["sh_a"]))
    sh = sh.filter(ImageFilter.GaussianBlur(S * 0.013))
    base = Image.alpha_composite(base, sh)

    # 深色子：径向渐变做出球面感（左上亮、右下暗）
    dx1 = (xx - x1) / r
    dy1 = (yy - y1) / r
    d1 = np.sqrt((dx1 + 0.42) ** 2 + (dy1 + 0.46) ** 2) / 1.75
    t1 = np.clip(d1, 0, 1) ** 0.9
    dimg = np.zeros((S, S, 4), dtype=np.uint8)
    hi_c = (41, 44, 52)
    lo_c = (8, 9, 12)
    for i in range(3):
        dimg[..., i] = (hi_c[i] * (1 - t1) + lo_c[i] * t1).astype(np.uint8)
    dimg[..., 3] = 255
    dcircle = Image.new("L", (S, S), 0)
    ImageDraw.Draw(dcircle).ellipse((x1 - r, y1 - r, x1 + r, y1 + r), fill=255)
    bs = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    bs.paste(Image.fromarray(dimg, "RGBA"), (0, 0), dcircle)
    # 顶部边缘反光
    rg = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(rg).arc((x1 - r * 0.94, y1 - r * 0.94, x1 + r * 0.94, y1 + r * 0.94),
                           195, 330, fill=(255, 255, 255, P["dark_hl"]), width=max(1, int(r * 0.07)))
    rg = rg.filter(ImageFilter.GaussianBlur(r * 0.06))
    bs = Image.alpha_composite(bs, Image.composite(rg, Image.new("RGBA", (S, S), (0, 0, 0, 0)), dcircle))
    base = Image.alpha_composite(base, bs)

    # 浅色子
    dx = (xx - x2) / r
    dy = (yy - y2) / r
    dist = np.sqrt(dx ** 2 + dy ** 2)
    t = np.clip((dx * 0.35 + dy * 0.55) * 0.5 + dist * 0.16, 0, 1)
    wimg = np.zeros((S, S, 4), dtype=np.uint8)
    for i in range(3):
        wimg[..., i] = (np.array(P["light_stone"][i]) * (1 - t)
                        + np.array(P["light_low"][i]) * t).astype(np.uint8)
    wimg[..., 3] = 255
    wcircle = Image.new("L", (S, S), 0)
    ImageDraw.Draw(wcircle).ellipse((x2 - r, y2 - r, x2 + r, y2 + r), fill=255)
    ws = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ws.paste(Image.fromarray(wimg, "RGBA"), (0, 0), wcircle)
    gl = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(gl).ellipse((x2 - r * 0.56, y2 - r * 0.70, x2 + r * 0.10, y2 - r * 0.10),
                               fill=(255, 255, 255, 96))
    gl = gl.filter(ImageFilter.GaussianBlur(r * 0.18))
    ws = Image.alpha_composite(ws, Image.composite(gl, Image.new("RGBA", (S, S), (0, 0, 0, 0)), wcircle))
    # 浅底上白子需要一圈细边
    de = ImageDraw.Draw(ws)
    de.ellipse((x2 - r, y2 - r, x2 + r, y2 + r),
               outline=P["light_edge"] + (80,), width=max(1, int(r * 0.035)))
    base = Image.alpha_composite(base, ws)

    return base.resize((px, px), Image.LANCZOS)


SIZES = {
    192: dict(line_w=0.0125, stone_r=0.096),
    144: dict(line_w=0.0130, stone_r=0.096),
    96: dict(line_w=0.0145, stone_r=0.098),
    72: dict(line_w=0.0200, stone_r=0.100, grid_n=4, lo_r=0.210, hi_r=0.790, k1=1, k2=3),
    48: dict(line_w=0.0270, stone_r=0.104, grid_n=4, lo_r=0.205, hi_r=0.795, k1=1, k2=3),
}

for theme in ("vivid_yellow", "vivid_blue"):
    outdir = os.path.join(OUT, theme)
    os.makedirs(outdir, exist_ok=True)
    for px, kw in SIZES.items():
        draw_icon(px, theme=theme, **kw).save(os.path.join(outdir, "ic_launcher_%d.png" % px))
    draw_icon(384, line_w=0.0125, stone_r=0.096, theme=theme).save(os.path.join(outdir, "preview_384.png"))

# 并排对比
cmp_img = Image.new("RGBA", (860, 420), (16, 16, 20, 255))
for i, theme in enumerate(("light", "dark")):
    big = Image.open(os.path.join(OUT, theme, "ic_launcher_192.png")).resize((260, 260), Image.LANCZOS)
    cmp_img.alpha_composite(big, (60 + i * 420, 40))
    s48 = Image.open(os.path.join(OUT, theme, "ic_launcher_48.png"))
    cmp_img.alpha_composite(s48, (120 + i * 420, 320))
    cmp_img.alpha_composite(s48.resize((96, 96), Image.NEAREST), (190 + i * 420, 296))
cmp_img.save(os.path.join(OUT, "compare.png"))
print("done")
