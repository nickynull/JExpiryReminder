#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
生成日历小组件的选择器预览图（ColorOS 只认 previewImage 静态 PNG）。

输出: app/src/main/res/drawable-nodpi/widget_preview_calendar.png
规格: 1290×645（430×215dp × 3px/dp，4×2 卡片），圆角 60px（20dp）。
样例: 2026 年 11 月（周日起始，29 号今天高亮 + 红角标 1，30 号橙角标 2）。

【1:1 复原】全部几何/配色逐项取自真卡源文件，勿凭感觉调数：
- 卡片: widget_bg（白底 20dp 圆角）+ 全局 padding 8dp
- 头部: widget_calendar.xml —— 内容高 24dp（按钮决定，与普通组件一致），日期 16dp Bold
  #1F2D3D + 农历 10dp #8A94A6（间距 4dp，与按钮行同在 24dp 内垂直居中）；
  右侧 3 个 24dp 圆钮 #FFC107（天/相机/加号），间距 8dp，最右贴边
- 无分隔线（2026-12-04 用户定案移除）；主体: 头部下 2dp，高度 = 215-8-24-2-8 = 173dp
- 左列表 weight 0.55 / 右日历 weight 0.45 + marginStart 8dp
- 列表行: widget_item.xml —— minHeight 26dp、行间 divider 6dp（与普通组件一致）、圆角 8dp、
  padding 4dp、色条 3×12dp、物品名 13dp（距色条 4dp）、右侧状态字 10dp Bold
  （Provider 代码 setTextViewTextSize 10dp 覆盖 XML 的 12dp）
- 日历: 星期表头 9dp（周日起始，日/六 #E24B4A 其余 #8A94A6），下余高度按
  可见 weight 行均分（5 周月 = 5 日期行 + 1「今天是x」行 = 6 行）
- 格: 日期 9dp 顶对齐（距格顶 0dp）；「今天」整格 #1AE6A23C 6dp 圆角（10% alpha 折算）；
  每格为竖直 LinearLayout（2027-01-02 终案）：日期在上、角标在下自然排布，
  日期高度由 WidgetFont 写确定 dp = 9dp×倍率×1.25（含字形盒），XML 边距 0dp，
  角标不靠 marginTop 绝对定位；
  角标 = 满格宽左右各留 4dp 外边距（2026-11-30 用户定案方案 B）、2dp 圆角方块，
  高度 = min(格高 − 日期高度 − 0.5dp 行底余量, 10dp)（真卡上限 10~12dp），白字 5dp 居中；
  状态色 widget_badge_*：expired #F56C6C / soon #E6A23C
- 文字定位: Android includeFontPadding=false 时 TextView 高 = ascent+descent，
  用 PIL font.getmetrics() 同源计算，baseline = top + ascent

用法: python tools/gen_widget_preview_calendar.py
依赖: Pillow；中文字体取 Windows 自带微软雅黑。
"""
import os
from PIL import Image, ImageDraw, ImageFont

SCALE = 3  # px per dp
W = 430 * SCALE
H = 215 * SCALE
RADIUS = 20 * SCALE

# ---- 配色（浅色主题，与 widget_calendar.xml / WidgetTheme 一致）----
CARD = (255, 255, 255, 255)
TITLE = (31, 45, 61, 255)        # #1F2D3D
MUTED = (138, 148, 166, 255)     # #8A94A6
ACCENT = (230, 162, 60, 255)     # #E6A23C
WEEKEND = (226, 75, 74, 255)     # #E24B4A 星期表头周末
RED_TXT = (245, 108, 108, 255)   # #F56C6C expired 状态字/角标
AMBER = (230, 162, 60, 255)      # #E6A23C soon 状态字/角标
BTN_YELLOW = (255, 193, 7, 255)  # #FFC107 圆钮
WHITE = (255, 255, 255, 255)
ROW_EXPIRED = (255, 241, 240, 255)  # widget_row_expired #FFF1F0
ROW_SOON = (255, 247, 230, 255)     # widget_row_soon #FFF7E6
BAR_GREEN = (103, 194, 58, 255)     # 示例分类色条 #67C23A
BAR_AMBER = (230, 162, 60, 255)
# #1AE6A23C（10% 主色）在白底上的合成结果
TODAY_BG = (253, 246, 235, 255)

FONT_PATH = os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "Fonts", "msyh.ttc")
FONT_BOLD_PATH = os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "Fonts", "msyhbd.ttc")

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
    """按 TextView 语义画字：top_dp = 视图顶，baseline = top + ascent。
    anchor: ms=水平居中 / ls=左对齐 / rs=右对齐（均以 baseline 定位）。"""
    draw.text((P(x_dp), P(top_dp + ascent(size_dp, bold))), s,
              font=font(size_dp, bold), fill=color, anchor=anchor)

def text_mid(draw, cx_dp, cy_dp, s, size_dp, color, bold=False):
    """gravity=center 语义：整字中心对齐给定点。"""
    draw.text((P(cx_dp), P(cy_dp)), s, font=font(size_dp, bold), fill=color, anchor="mm")

def rounded(draw, box_dp, radius_dp, fill):
    draw.rounded_rectangle([P(box_dp[0]), P(box_dp[1]), P(box_dp[2]), P(box_dp[3])],
                           radius=P(radius_dp), fill=fill)

def text_w(draw, s, size_dp, bold=False):
    return draw.textlength(s, font=font(size_dp, bold)) / SCALE

def main():
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    rounded(draw, (0, 0, 430, 215), 20, CARD)  # widget_bg 白底 20dp 圆角

    PAD = 8
    x0 = y0 = PAD
    cw = 430 - PAD * 2          # 内容宽 414dp

    # ---- 头部（高 24dp = 三个 24dp 圆钮决定，与普通组件一致；minHeight 24dp）----
    header_h = 24
    header_cy = y0 + header_h / 2
    date_h = line_h(16, True)
    text_top(draw, x0, header_cy - date_h / 2, "11月29日", 16, TITLE, bold=True, anchor="ls")
    date_w = text_w(draw, "11月29日", 16, True)
    lunar_h = line_h(10)
    text_top(draw, x0 + date_w + 4, header_cy - lunar_h / 2, "丙午马年十月廿五", 10, MUTED, anchor="ls")

    # 右侧圆钮：加号最右贴边，向左 8dp 间隔依次为相机、模式切换（与普通组件一致）
    btn = 24
    add_cx = x0 + cw - btn / 2
    cam_cx = add_cx - btn / 2 - 8 - btn / 2
    mode_cx = cam_cx - btn / 2 - 8 - btn / 2
    r = btn / 2
    draw.ellipse([P(mode_cx - r), P(header_cy - r), P(mode_cx + r), P(header_cy + r)], fill=BTN_YELLOW)
    text_mid(draw, mode_cx, header_cy, "天", 10, WHITE, bold=True)
    draw.ellipse([P(cam_cx - r), P(header_cy - r), P(cam_cx + r), P(header_cy + r)], fill=BTN_YELLOW)
    # 相机简形（图标区 24-4*2=16dp，与真卡 padding 4dp 一致）
    bx, by = cam_cx - 7, header_cy - 4.5
    draw.rounded_rectangle([P(bx), P(by), P(bx + 14), P(by + 9)], radius=P(2), fill=WHITE)
    draw.rounded_rectangle([P(cam_cx - 3.5), P(by - 3), P(cam_cx + 3.5), P(by)], radius=P(1), fill=WHITE)
    draw.ellipse([P(cam_cx - 3.5), P(header_cy - 3.5), P(cam_cx + 3.5), P(header_cy + 3.5)], fill=BTN_YELLOW)
    draw.ellipse([P(cam_cx - 2.5), P(header_cy - 2.5), P(cam_cx + 2.5), P(header_cy + 2.5)], fill=WHITE)
    draw.ellipse([P(add_cx - r), P(header_cy - r), P(add_cx + r), P(header_cy + r)], fill=BTN_YELLOW)
    text_mid(draw, add_cx, header_cy, "+", 15, WHITE)

    # ---- 主体：头部 + 2dp 起，到底部 padding（分隔线已移除）----
    body_y = y0 + header_h + 2
    body_h = (215 - PAD) - body_y  # 173dp
    left_w = (cw - 8) * 0.55       # weight 0.55 / 0.45 + marginStart 8dp
    right_x = x0 + left_w + 8
    right_w = cw - left_w - 8

    # ---- 左列表（widget_item：行 26dp + divider 6dp，与普通组件一致）----
    rows = [
        ("牛奶", "已过期 3 天", RED_TXT, ROW_EXPIRED, BAR_GREEN),
        ("面包", "今天到期", AMBER, ROW_SOON, BAR_AMBER),
    ]
    row_h, gap = 26, 6
    name_h = line_h(13)
    days_h = line_h(10, True)
    ry = body_y
    for name, days, dcolor, bg, bar in rows:
        rounded(draw, (x0, ry, x0 + left_w, ry + row_h), 8, bg)
        # 色条 3×12dp 垂直居中，radius 2dp（widget_bar）
        draw.rounded_rectangle([P(x0 + 4), P(ry + 7), P(x0 + 4 + 3), P(ry + 7 + 12)],
                               radius=P(2), fill=bar)
        text_top(draw, x0 + 4 + 3 + 4, ry + (row_h - name_h) / 2, name, 13, TITLE, anchor="ls")
        text_top(draw, x0 + left_w - 4, ry + (row_h - days_h) / 2, days, 10, dcolor,
                 bold=True, anchor="rs")
        ry += row_h + gap

    # ---- 右日历：表头 9dp，其余高度按可见 weight 行均分 ----
    cell_w = right_w / 7
    head_h = line_h(9)
    for i, wd in enumerate(["日", "一", "二", "三", "四", "五", "六"]):
        color = WEEKEND if i in (0, 6) else MUTED
        text_top(draw, right_x + i * cell_w + cell_w / 2, body_y, wd, 9, color)

    # 5 周月：5 个日期行 + 第 7 行「今天是x」= 6 个可见 weight 行
    n_rows = 6
    row_h_grid = (body_h - head_h) / n_rows
    row_top = body_y + head_h
    weeks = [
        [1, 2, 3, 4, 5, 6, 7],
        [8, 9, 10, 11, 12, 13, 14],
        [15, 16, 17, 18, 19, 20, 21],
        [22, 23, 24, 25, 26, 27, 28],
        [29, 30, None, None, None, None, None],
    ]
    badges = {29: (RED_TXT, "1"), 30: (AMBER, "2")}  # widget_badge_expired / _soon
    for week in weeks:
        for i, d in enumerate(week):
            if d is None:
                continue
            cx = right_x + i * cell_w
            if d == 29:  # 今天：整格 #1AE6A23C 6dp 圆角，数字加粗主色
                rounded(draw, (cx, row_top, cx + cell_w, row_top + row_h_grid), 6, TODAY_BG)
            num_color = ACCENT if d == 29 else TITLE
            date_top = row_top
            date_h = 9 * 1.25  # 日期确定高度（含字形盒），与 WidgetFont.dayAreaFor 同源
            text_top(draw, cx + cell_w / 2, date_top, str(d), 9, num_color, bold=(d == 29))
            if d in badges:  # 竖直 LinearLayout 自然排在日期下方：min(格高 − 日期高度 − 0.5dp 余量, 10dp)
                color, label = badges[d]
                b_top = date_top + date_h
                b_h = min(row_h_grid - date_h - 0.5, 10)
                rounded(draw, (cx + 4, b_top, cx + cell_w - 4, b_top + b_h), 2, color)
                text_mid(draw, cx + cell_w / 2, b_top + b_h / 2, label, 5, WHITE)
        row_top += row_h_grid

    # 第 7 行（等高 weight 行）：今天是节日/星期x，gravity=center 全居中
    text_mid(draw, right_x + right_w / 2, row_top + row_h_grid / 2, "今天是星期日", 9, MUTED)

    out = os.path.join(os.path.dirname(__file__), "..",
                       "app/src/main/res/drawable-nodpi/widget_preview_calendar.png")
    img.save(os.path.abspath(out))
    print("saved:", os.path.abspath(out))

if __name__ == "__main__":
    main()
