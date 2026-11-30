#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
生成日历小组件的选择器预览图（ColorOS 只认 previewImage 静态 PNG）。

输出: app/src/main/res/drawable-nodpi/widget_preview_calendar.png
规格: 1290×645（430×215dp × 3px/dp，4×2 卡片），圆角 60px（20dp）。
样例: 2026 年 11 月（周日起始，29 号今天高亮 + 红圆标 1，30 号橙圆标 2）。
到期标记 = 数字下方 8dp 数字圆标（白字 5dp）；日历第 7 个等高行
「今天是星期日」（节日日则显「今天是xx」主色，与日期行同行高）。
2026-11-29 晚起真卡按当月实际周数显示（11 月 = 5 周，多余行 GONE，
剩余行等分），预览同步 5 行、行高重新均分；今日列表 2 行。

用法: python tools/gen_widget_preview_calendar.py
依赖: Pillow；中文字体取 Windows 自带微软雅黑。
"""
import os
from PIL import Image, ImageDraw, ImageFont

SCALE = 3  # px per dp
W = 430 * SCALE
H = 215 * SCALE
RADIUS = 20 * SCALE
PADDING = 8 * SCALE

CARD = (255, 255, 255, 255)
TITLE = (31, 45, 61, 255)       # #1F2D3D
MUTED = (138, 148, 166, 255)    # #8A94A6
ACCENT = (230, 162, 60, 255)    # #E6A23C
RED = (226, 75, 74, 255)        # #E24B4A
RED_TXT = (245, 108, 108, 255)  # #F56C6C
ROW_EXPIRED = (255, 241, 240, 255)  # widget_row_expired #FFF1F0
ROW_SOON = (255, 247, 230, 255)     # widget_row_soon #FFF7E6
BAR_GREEN = (103, 194, 58, 255)     # #67C23A
BAR_AMBER = (230, 162, 60, 255)
DIVIDER = (31, 138, 148, 166)   # #1F8A94A6

FONT_PATH = os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "Fonts", "msyh.ttc")
FONT_BOLD_PATH = os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "Fonts", "msyhbd.ttc")

def font(size_dp, bold=False):
    path = FONT_BOLD_PATH if bold else FONT_PATH
    return ImageFont.truetype(path, size_dp * SCALE)

def text(draw, xy, s, size_dp, color, bold=False, anchor="la"):
    draw.text(xy, s, font=font(size_dp, bold), fill=color, anchor=anchor)

def rounded(draw, box, radius_dp, fill, outline=None, width=0):
    draw.rounded_rectangle(box, radius=radius_dp * SCALE, fill=fill,
                           outline=outline, width=width)

def main():
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    # 白卡 + 20dp 圆角（与 widget_bg 一致）
    rounded(draw, (0, 0, W, H), 20, CARD)

    x0, y0 = PADDING, PADDING
    content_w = W - PADDING * 2

    # ---- 头部：日期 + 农历（普通日样例，无节日行） ----
    header_y = y0
    text(draw, (x0, header_y), "11月29日", 14, TITLE, bold=True)
    date_w = draw.textlength("11月29日", font=font(14, True))
    text(draw, (x0 + date_w + 5 * SCALE, header_y + 2 * SCALE), "丙午马年十月廿五", 11, MUTED)

    # 右侧圆钮：显示模式切换（天/日）+ 相机 + 加号（同真实卡片 22dp）
    btn = 22 * SCALE
    add_cx = x0 + content_w - btn // 2
    add_cy = header_y + 12 * SCALE
    cam_cx = add_cx - btn - 6 * SCALE
    mode_cx = cam_cx - btn - 6 * SCALE
    # 模式切换钮：实心品牌黄底 + 白字「天」（= 当前显示倒计时，与相机/加号同款）
    draw.ellipse((mode_cx - btn // 2, add_cy - btn // 2,
                  mode_cx + btn // 2, add_cy + btn // 2), fill=(255, 193, 7, 255))
    draw.text((mode_cx, add_cy - 1 * SCALE), "天", font=font(10, True),
              fill=(255, 255, 255, 255), anchor="mm")
    draw.ellipse((add_cx - btn // 2, add_cy - btn // 2,
                  add_cx + btn // 2, add_cy + btn // 2), fill=(255, 193, 7, 255))
    draw.text((add_cx, add_cy - 1 * SCALE), "+", font=font(14, True),
              fill=(255, 255, 255, 255), anchor="mm")
    draw.ellipse((cam_cx - btn // 2, add_cy - btn // 2,
                  cam_cx + btn // 2, add_cy + btn // 2), fill=(255, 193, 7, 255))
    # 相机简形：机身 + 镜头
    bw, bh = 12 * SCALE, 8 * SCALE
    bx, by = cam_cx - bw // 2, add_cy - bh // 2 - 1 * SCALE
    draw.rounded_rectangle((bx, by, bx + bw, by + bh), radius=2 * SCALE, fill=(255, 255, 255, 255))
    draw.rounded_rectangle((cam_cx - 3 * SCALE, by - 2 * SCALE, cam_cx + 3 * SCALE, by + 1),
                           radius=1 * SCALE, fill=(255, 255, 255, 255))
    draw.ellipse((cam_cx - 3 * SCALE, add_cy - 3 * SCALE, cam_cx + 3 * SCALE, add_cy + 3 * SCALE),
                 fill=(255, 193, 7, 255))
    draw.ellipse((cam_cx - 2 * SCALE, add_cy - 2 * SCALE, cam_cx + 2 * SCALE, add_cy + 2 * SCALE),
                 fill=(255, 255, 255, 255))

    # ---- 分隔线 ----
    div_y = header_y + 22 * SCALE
    draw.line((x0, div_y, x0 + content_w, div_y), fill=DIVIDER, width=1)

    # ---- 主体：左列表 + 右日历 ----
    body_y = div_y + 4 * SCALE
    left_w = int(content_w * 0.55)
    right_x = x0 + left_w + 8 * SCALE
    right_w = content_w - left_w - 8 * SCALE

    # 左侧今日列表 2 行（22dp 高，圆角 8dp）
    row_h = 22 * SCALE
    rows = [("牛奶", "已过期", RED_TXT, ROW_EXPIRED, BAR_GREEN),
            ("面包", "今天", ACCENT, ROW_SOON, BAR_AMBER)]
    ry = body_y
    for name, days, dcolor, bg, bar in rows:
        rounded(draw, (x0, ry, x0 + left_w, ry + row_h), 8, bg)
        draw.rectangle((x0 + 8 * SCALE, ry + 6 * SCALE,
                        x0 + 10 * SCALE, ry + 16 * SCALE), fill=bar)
        text(draw, (x0 + 16 * SCALE, ry + 5 * SCALE), name, 11, TITLE)
        dw = draw.textlength(days, font=font(10, True))
        text(draw, (x0 + left_w - 10 * SCALE - dw, ry + 6 * SCALE), days, 10, dcolor, bold=True)
        ry += row_h + 3 * SCALE

    # 右侧日历：2026 年 11 月，周日起始
    cell_w = right_w // 7
    head_y = body_y
    for i, wd in enumerate(["日", "一", "二", "三", "四", "五", "六"]):
        color = RED if i in (0, 6) else MUTED
        text(draw, (right_x + i * cell_w + cell_w // 2, head_y), wd, 8, color, anchor="ma")
    # 行高按卡片剩余高度均分（5 行月份，与真卡 weight=1 一致）
    row_y = head_y + 12 * SCALE
    row_h_grid = 25 * SCALE
    weeks = [
        [1, 2, 3, 4, 5, 6, 7],
        [8, 9, 10, 11, 12, 13, 14],
        [15, 16, 17, 18, 19, 20, 21],
        [22, 23, 24, 25, 26, 27, 28],
        [29, 30, None, None, None, None, None],
    ]
    badges = {29: (RED, "1"), 30: (ACCENT, "2")}
    for week in weeks:
        for i, d in enumerate(week):
            cx = right_x + i * cell_w
            if d is None:
                continue
            cell_box = (cx + 2 * SCALE, row_y, cx + cell_w - 2 * SCALE, row_y + row_h_grid)
            if d == 29:  # 今天：主色低透明度高亮 + 加粗
                rounded(draw, cell_box, 6, (230, 162, 60, 30))
            num_color = (176, 112, 16, 255) if d == 29 else TITLE
            text(draw, (cx + cell_w // 2, row_y + 2 * SCALE), str(d), 9, num_color,
                 bold=(d == 29), anchor="ma")
            if d in badges:  # 数字圆标：数字下方 10dp 处，8dp 圆 + 5dp 白字
                color, label = badges[d]
                r = 4 * SCALE
                cy = row_y + 15 * SCALE
                draw.ellipse((cx + cell_w // 2 - r, cy - r,
                              cx + cell_w // 2 + r, cy + r), fill=color)
                draw.text((cx + cell_w // 2, cy), label, font=font(5),
                          fill=(255, 255, 255, 255), anchor="mm")
        row_y += row_h_grid + 6 * SCALE

    # 第 7 行（与日期行同行高同位）：今天是节日/星期x（样例 = 星期日回落态，灰色）
    text(draw, (right_x + right_w // 2, row_y + 2 * SCALE), "今天是星期日", 9, MUTED,
         anchor="ma")

    out = os.path.join(os.path.dirname(__file__), "..",
                       "app/src/main/res/drawable-nodpi/widget_preview_calendar.png")
    img.save(os.path.abspath(out))
    print("saved:", os.path.abspath(out))

if __name__ == "__main__":
    main()
