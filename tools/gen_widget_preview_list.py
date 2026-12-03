#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
生成列表小组件（中/大）的选择器预览图（ColorOS 只认 previewImage 静态 PNG）。

输出：
- app/src/main/res/drawable-nodpi/widget_preview_medium.png  430×216dp
- app/src/main/res/drawable-nodpi/widget_preview_large.png   430×430dp

【1:1 复原】几何/配色取自真卡 widget_medium/large.xml + widget_item.xml / WidgetTheme：
- 卡片白底 20dp 圆角，全局 padding 8dp
- 头部 24dp：左侧「15 提醒」16dp Bold #1F2D3D + 10dp #E6A23C；右侧三颗 24dp
  圆钮（天/相机/加号，#FFC107 底、白字/白图标），间距 8dp，加号贴右边。
  2026-12-02 新增「天/日」切换钮，与日历组件同款（两格紧凑卡不加）。
- 列表行 widget_item：minHeight 26dp、divider 6dp、圆角 8dp、色条 3×12dp、
  物品名 13dp、右侧状态字 10dp Bold（2026-12-02 起与日历统一 10dp）
- 全部字号用 dp（勿用 sp）
- 文字定位：includeFontPadding=false 时 TextView 高≈ascent+descent，
  用 PIL font.getmetrics() 同源计算，baseline = top + ascent

用法: python tools/gen_widget_preview_list.py
依赖: Pillow；中文字体取 Windows 自带微软雅黑。
"""
import os
from PIL import Image, ImageDraw, ImageFont

SCALE = 3  # px per dp

FONT_PATH = os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "Fonts", "msyh.ttc")
FONT_BOLD_PATH = os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "Fonts", "msyhbd.ttc")

# 浅色主题（与 WidgetTheme / widget_*.xml 一致）
CARD = (255, 255, 255, 255)
TITLE = (31, 45, 61, 255)        # #1F2D3D
ACCENT = (230, 162, 60, 255)     # #E6A23C
BTN_YELLOW = (255, 193, 7, 255)  # #FFC107
WHITE = (255, 255, 255, 255)
RED = (245, 108, 108, 255)       # #F56C6C
AMBER = (230, 162, 60, 255)      # #E6A23C
BLUE = (64, 158, 255, 255)       # #409EFF
GREEN = (103, 194, 58, 255)      # #67C23A
GRAY = (144, 147, 153, 255)      # #909399
ROW_EXPIRED = (255, 241, 240, 255)  # #FFF1F0
ROW_SOON = (255, 247, 230, 255)     # #FFF7E6
ROW_MONTH = (238, 245, 255, 255)    # #EEF5FF
ROW_NORMAL = (245, 247, 250, 255)   # #F5F7FA

# 样例行：(物品名, 状态字, 状态色, 行底色, 分类色条)
ROWS_MEDIUM = [
    ("牛奶", "已过期 3 天", RED, ROW_EXPIRED, GREEN),
    ("酸奶", "还有 3 天", AMBER, ROW_SOON, BLUE),
    ("面膜", "还有 18 天", BLUE, ROW_MONTH, AMBER),
    ("洗衣液", "还有 58 天", GREEN, ROW_NORMAL, GREEN),
]
ROWS_LARGE = [
    ("牛奶", "已过期 3 天", RED, ROW_EXPIRED, GREEN),
    ("酸奶", "还有 3 天", AMBER, ROW_SOON, BLUE),
    ("面膜", "还有 18 天", BLUE, ROW_MONTH, AMBER),
    ("感冒灵颗粒", "还有 6 天", AMBER, ROW_SOON, BLUE),
    ("咖啡豆", "还有 25 天", BLUE, ROW_MONTH, GRAY),
    ("洗衣液", "还有 58 天", GREEN, ROW_NORMAL, GREEN),
    ("剃须刀片", "还有 90 天", GREEN, ROW_NORMAL, AMBER),
]

_font_cache = {}


def font(size_dp, bold=False):
    key = (size_dp, bold)
    if key not in _font_cache:
        path = FONT_BOLD_PATH if bold else FONT_PATH
        _font_cache[key] = ImageFont.truetype(path, size_dp * SCALE)
    return _font_cache[key]


def line_h(size_dp, bold=False):
    """Android includeFontPadding=false 的 TextView 高度（dp）≈ ascent+descent。"""
    a, d = font(size_dp, bold).getmetrics()
    return (a + d) / SCALE


def ascent(size_dp, bold=False):
    """字体 ascent（dp）。"""
    return font(size_dp, bold).getmetrics()[0] / SCALE


def P(v):
    """dp -> px"""
    return int(round(v * SCALE))


def text_top(draw, x_dp, top_dp, s, size_dp, color, bold=False, anchor="ms"):
    """按 TextView 语义画字：top_dp = 视图顶，baseline = top + ascent。"""
    draw.text(
        (P(x_dp), P(top_dp + ascent(size_dp, bold))), s,
        font=font(size_dp, bold), fill=color, anchor=anchor,
    )


def text_mid(draw, cx_dp, cy_dp, s, size_dp, color, bold=False):
    """gravity=center 语义：整字中心对齐给定点。"""
    draw.text((P(cx_dp), P(cy_dp)), s, font=font(size_dp, bold), fill=color, anchor="mm")


def text_w(draw, s, size_dp, bold=False):
    return draw.textlength(s, font=font(size_dp, bold)) / SCALE


def rounded(draw, box_dp, radius_dp, fill):
    draw.rounded_rectangle(
        [P(box_dp[0]), P(box_dp[1]), P(box_dp[2]), P(box_dp[3])],
        radius=P(radius_dp), fill=fill,
    )


def draw_one(w_dp, h_dp, rows, out_name):
    img = Image.new("RGBA", (w_dp * SCALE, h_dp * SCALE), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    rounded(draw, (0, 0, w_dp, h_dp), 20, CARD)  # widget_bg 白底 20dp 圆角

    pad = 8
    x0 = pad
    cw = w_dp - pad * 2
    btn = 24
    gap = 8
    header_h = btn

    # 头部：左侧统计；右侧三颗圆钮（mode / camera / add），加号贴右边
    cy = pad + header_h / 2
    count_h = line_h(16, True)
    text_top(draw, x0, cy - count_h / 2, "15", 16, TITLE, bold=True, anchor="ls")
    count_w = text_w(draw, "15", 16, True)
    label_h = line_h(10)
    text_top(draw, x0 + count_w + 4, cy - label_h / 2, "提醒", 10, ACCENT, anchor="ls")

    add_left = x0 + cw - btn
    add_cx = add_left + btn / 2
    cam_cx = add_left - gap - btn / 2
    mode_cx = cam_cx - btn / 2 - gap - btn / 2
    r = btn / 2
    # mode：实心品牌黄底 + 白字「天」（当前模式；两格紧凑卡没有这颗钮）
    draw.ellipse(
        [P(mode_cx - r), P(cy - r), P(mode_cx + r), P(cy + r)], fill=BTN_YELLOW,
    )
    text_mid(draw, mode_cx, cy, "天", 10, WHITE, bold=True)
    # camera：品牌黄底 + 手绘白相机（与 ic_widget_camera 同形）
    draw.ellipse(
        [P(cam_cx - r), P(cy - r), P(cam_cx + r), P(cy + r)], fill=BTN_YELLOW,
    )
    bx, by = cam_cx - 6, cy - 4
    draw.rounded_rectangle([P(bx), P(by), P(bx + 12), P(by + 8)], radius=P(2), fill=WHITE)
    draw.rounded_rectangle(
        [P(cam_cx - 3), P(by - 3), P(cam_cx + 3), P(by)], radius=P(1), fill=WHITE,
    )
    draw.ellipse([P(cam_cx - 3), P(cy - 3), P(cam_cx + 3), P(cy + 3)], fill=BTN_YELLOW)
    draw.ellipse([P(cam_cx - 2), P(cy - 2), P(cam_cx + 2), P(cy + 2)], fill=WHITE)
    # add：品牌黄底 + 白字
    draw.ellipse(
        [P(add_cx - r), P(cy - r), P(add_cx + r), P(cy + r)], fill=BTN_YELLOW,
    )
    text_mid(draw, add_cx, cy, "+", 15, WHITE)

    # 列表行：沿用既有预览图视觉（行内 padding 10dp、色条距左 10dp）
    row_h, gap_row = 26, 6
    ry = pad + header_h + 8
    for name, status, scolor, bg, bar in rows:
        rounded(draw, (x0, ry, x0 + cw, ry + row_h), 8, bg)
        draw.rounded_rectangle(
            [P(x0 + 10), P(ry + 7), P(x0 + 13), P(ry + 19)],
            radius=P(2), fill=bar,
        )
        nh = line_h(13)
        text_top(
            draw, x0 + 23, ry + (row_h - nh) / 2, name, 13, TITLE, anchor="ls",
        )
        sh = line_h(10, True)
        text_top(
            draw, x0 + cw - 10, ry + (row_h - sh) / 2, status, 10, scolor,
            bold=True, anchor="rs",
        )
        ry += row_h + gap_row

    out = os.path.join(
        os.path.dirname(__file__), "..", "app/src/main/res/drawable-nodpi", out_name,
    )
    img.save(os.path.abspath(out))
    print("saved:", os.path.abspath(out))


def main():
    draw_one(430, 216, ROWS_MEDIUM, "widget_preview_medium.png")
    draw_one(430, 430, ROWS_LARGE, "widget_preview_large.png")


if __name__ == "__main__":
    main()
