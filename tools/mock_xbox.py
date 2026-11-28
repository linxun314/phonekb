
# -*- coding: utf-8 -*-
"""Xbox-style gamepad page mockups (design pass, v0.44 proposal)."""
from PIL import Image, ImageDraw, ImageFont

K = 2.75
SS = 3.0

FONT = "C:/Windows/Fonts/msyh.ttc"
FONTB = "C:/Windows/Fonts/msyhbd.ttc"

BG      = (18, 20, 26)
BODY    = (27, 31, 39)
EDGE    = (60, 68, 84)
KEY     = (37, 43, 54)
TEXT    = (230, 234, 241)
DIM     = (138, 147, 163)
DIM2    = (98, 106, 120)
ACCENT  = (76, 141, 255)
OK      = (58, 214, 122)
A_GREEN = (56, 168, 74)
B_RED   = (198, 62, 54)
X_BLUE  = (52, 118, 208)
Y_YELL  = (216, 160, 48)
STICK_RIM = (13, 16, 21)
STICK_TOP = (208, 214, 224)


def fnt(size_dp, bold=False):
    return ImageFont.truetype(FONTB if bold else FONT, max(8, int(round(size_dp * K * SS))))


def rr(d, box, r, fill=None, outline=None, width=0):
    d.rounded_rectangle([box[0] * K * SS, box[1] * K * SS, box[2] * K * SS, box[3] * K * SS],
                        radius=max(0.1, r) * K * SS, fill=fill, outline=outline,
                        width=int(width * K * SS) if width else 0)


def circ(d, cx, cy, r, fill=None, outline=None, width=0):
    d.ellipse([(cx - r) * K * SS, (cy - r) * K * SS, (cx + r) * K * SS, (cy + r) * K * SS],
              fill=fill, outline=outline, width=int(width * K * SS) if width else 0)


def text(d, cx, cy, s, size, color=TEXT, bold=False, anchor="mm"):
    d.text((cx * K * SS, cy * K * SS), s, font=fnt(size, bold), fill=color, anchor=anchor)


def line(d, pts, color, width):
    d.line([(p[0] * K * SS, p[1] * K * SS) for p in pts], fill=color,
           width=max(1, int(width * K * SS)), joint="curve")


def body_pieces(x0, y0, x1, y1, g=0.0):
    return [
        ((x0 + g, y0 + g, x1 - g, y0 + 122 - g), 54 - g),
        ((x0 + 42 + g, y0 + 66 + g, x1 - 42 - g, y1 - 34 - g), 50 - g),
        ((x0 + 2 + g, y1 - 152 + g, x0 + 198 - g, y1 - g), 70 - g),
        ((x1 - 198 + g, y1 - 152 + g, x1 - 2 - g, y1 - g), 70 - g),
    ]


def body_pieces_tall(x0, y0, x1, y1, g=0.0):
    return [
        ((x0 + g, y0 + g, x1 - g, y0 + 116 - g), 50 - g),
        ((x0 + 14 + g, y0 + 62 + g, x1 - 14 - g, y1 - 96 - g), 34 - g),
        ((x0 + 4 + g, y1 - 168 + g, x0 + 178 - g, y1 - g), 62 - g),
        ((x1 - 178 + g, y1 - 168 + g, x1 - 4 - g, y1 - g), 62 - g),
    ]


def draw_body(d, x0, y0, x1, y1):
    for box, r in body_pieces(x0, y0, x1, y1, g=-1.7):
        rr(d, box, r, fill=EDGE)
    for box, r in body_pieces(x0, y0, x1, y1):
        rr(d, box, r, fill=BODY)


def draw_grip_ribs(d, x0, y0, x1, y1):
    for side in (0, 1):
        for k in range(4):
            gy = y1 - 128 + k * 24
            bx0, bx1 = (x0 + 30, x0 + 146) if side == 0 else (x1 - 146, x1 - 30)
            rr(d, (bx0, gy, bx1, gy + 8), 4, fill=(31, 36, 45))


def chip(d, box, label, color=DIM, size=11.5, bold=False, outline=None, accent_bg=None):
    h = box[3] - box[1]
    rr(d, box, min(13, h * 0.34), fill=(30, 35, 44) if accent_bg is None else accent_bg,
       outline=outline, width=1.3 if outline else 0)
    text(d, (box[0] + box[2]) / 2, (box[1] + box[3]) / 2 + 0.4, label, size, color, bold)


def chev(d, cx, cy, h, dirn, color=(226, 231, 240), w=1.6):
    if dirn == "up":
        line(d, [(cx - h, cy + h * 0.45), (cx, cy - h * 0.5), (cx + h, cy + h * 0.45)], color, w)
    elif dirn == "down":
        line(d, [(cx - h, cy - h * 0.45), (cx, cy + h * 0.5), (cx + h, cy - h * 0.45)], color, w)
    elif dirn == "left":
        line(d, [(cx + h * 0.45, cy - h), (cx - h * 0.5, cy), (cx + h * 0.45, cy + h)], color, w)
    else:
        line(d, [(cx - h * 0.45, cy - h), (cx + h * 0.5, cy), (cx - h * 0.45, cy + h)], color, w)


def draw_stick(d, cx, cy, r):
    circ(d, cx, cy, r, fill=STICK_RIM, outline=(50, 57, 70), width=1.3)
    circ(d, cx, cy, r * 0.70, fill=(22, 26, 32), outline=(40, 46, 58), width=1.0)
    circ(d, cx, cy, r * 0.52, fill=STICK_TOP)
    circ(d, cx, cy, r * 0.42, fill=(198, 204, 215))


def draw_face(d, cx, cy, r, gap):
    for lab, col, px, py in (("Y", Y_YELL, cx, cy - gap), ("X", X_BLUE, cx - gap, cy),
                             ("B", B_RED, cx + gap, cy), ("A", A_GREEN, cx, cy + gap)):
        circ(d, px, py, r, fill=col)
        circ(d, px, py, r, fill=None, outline=(255, 255, 255), width=0.9)
        text(d, px, py + 0.6, lab, r * 0.95, (252, 253, 255), True)


def draw_dpad(d, cx, cy, arm, thick):
    for dx, dy, dirn in ((0, -1, "up"), (0, 1, "down"), (-1, 0, "left"), (1, 0, "right")):
        bx = cx + dx * arm - thick / 2
        by = cy + dy * arm - thick / 2
        rr(d, (bx, by, bx + thick, by + thick), thick * 0.26, fill=(32, 37, 46), outline=(60, 68, 82), width=1.0)
        chev(d, bx + thick / 2, by + thick / 2, thick * 0.24, dirn)


def draw_center(d, cx, cy, scale=1.0):
    r1, r2 = 15 * scale, 21 * scale
    circ(d, cx - 44 * scale, cy, r1, fill=(33, 38, 47), outline=(58, 66, 80), width=1.0)
    for ox in (-5.0 * scale, 2.0 * scale):
        d.rectangle([(cx - 44 * scale + ox) * K * SS, (cy - 5 * scale) * K * SS,
                     (cx - 44 * scale + ox + 4 * scale) * K * SS, (cy + 5 * scale) * K * SS], fill=TEXT)
    circ(d, cx, cy - 10 * scale, r2, fill=(24, 28, 35), outline=(72, 80, 96), width=1.3)
    circ(d, cx, cy - 10 * scale, r2 * 0.72, fill=(94, 170, 94))
    circ(d, cx, cy - 10 * scale, r2 * 0.30, fill=(210, 235, 210))
    circ(d, cx + 44 * scale, cy, r1, fill=(33, 38, 47), outline=(58, 66, 80), width=1.0)
    for k in (-4.5, 0, 4.5):
        line(d, [(cx + 44 * scale - 6 * scale, cy + k * scale), (cx + 44 * scale + 6 * scale, cy + k * scale)],
             TEXT, 1.6)


def chrome(d, w, slim=False):
    rr(d, (12, 10, 58, 46), 12, fill=KEY)
    circ(d, 35, 28, 8, fill=None, outline=DIM, width=1.6)
    rr(d, (64, 10, 152, 46), 12, fill=(30, 36, 46), outline=ACCENT, width=1.3)
    text(d, 108, 28, "设备", 12.5, ACCENT, True)
    circ(d, 166, 24, 4.5, fill=OK)
    text(d, 176, 24, "已连接", 11.5, TEXT, False, "lm")
    text(d, 176, 37, "iQOO Pad2", 9.5, DIM, False, "lm")
    rr(d, (w - 96, 10, w - 12, 46), 12, fill=(30, 35, 44))
    text(d, w - 54, 28, "帮助", 12, DIM)
    tabs = ["键盘", "触控板", "媒体", "手柄", "双手"]
    x = 12
    for t in tabs:
        tw = 12.5 * len(t) + 16
        sel = t == "手柄"
        if sel:
            rr(d, (x, 56, x + tw, 88), 10, fill=(30, 35, 44))
        text(d, x + tw / 2, 72, t, 12.5, TEXT if sel else DIM, sel)
        x += tw + 3
    rr(d, (w - 66, 56, w - 12, 88), 10, fill=(30, 35, 44))
    text(d, w - 39, 72, "旋转", 11.5, TEXT)


def tool_row(d, w, y=98):
    y0, y1 = y, y + 33
    chip(d, (12, y0, 100, y1), "移动盘 ⌄")
    chip(d, (106, y0, 190, y1), "触控 关")
    chip(d, (w - 208, y0, w - 124, y1), "全屏", ACCENT, 11.5, False, ACCENT)
    chip(d, (w - 118, y0, w - 12, y1), "触控板", ACCENT, 11.5, False, ACCENT)


def landscape(flat=False):
    w, h = 872.0, 392.0
    img = Image.new("RGB", (int(w * K * SS), int(h * K * SS)), BG)
    d = ImageDraw.Draw(img)
    chrome(d, w)
    tool_row(d, w)
    x0, y0, x1, y1 = 26.0, 172.0, w - 26, h - 8
    draw_body(d, x0, y0, x1, y1)
    draw_grip_ribs(d, x0, y0, x1, y1)
    # triggers (above body) + bumpers (on body)
    for bx, lab in ((x0 + 40, "LT"), (x1 - 40, "RT")):
        pass
    rr(d, (x0 + 66, y0 - 24, x0 + 214, y0 - 2), 12, fill=(45, 52, 64), outline=(68, 76, 92), width=1.2)
    text(d, x0 + 140, y0 - 13, "LT", 11.5, DIM, True)
    rr(d, (x1 - 214, y0 - 24, x1 - 66, y0 - 2), 12, fill=(45, 52, 64), outline=(68, 76, 92), width=1.2)
    text(d, x1 - 140, y0 - 13, "RT", 11.5, DIM, True)
    rr(d, (x0 + 40, y0 + 8, x0 + 200, y0 + 40), 14, fill=(33, 38, 47), outline=(54, 61, 74), width=1.1)
    text(d, x0 + 120, y0 + 24, "LB", 13, TEXT, True)
    rr(d, (x1 - 200, y0 + 8, x1 - 40, y0 + 40), 14, fill=(33, 38, 47), outline=(54, 61, 74), width=1.1)
    text(d, x1 - 120, y0 + 24, "RB", 13, TEXT, True)
    # left stick + dpad
    draw_stick(d, x0 + 112, y0 + 104, 35)
    draw_dpad(d, x0 + 112, y0 + 182, 21, 20)
    # face + right stick
    draw_face(d, x1 - 112, y0 + 96, 19, 27)
    draw_stick(d, x1 - 112, y0 + 186, 27)
    # center
    cxm = (x0 + x1) / 2
    draw_center(d, cxm, y0 + 50, 0.92)
    chip(d, (cxm - 86, y0 + 84, cxm - 18, y0 + 106), "VIEW")
    chip(d, (cxm + 18, y0 + 84, cxm + 86, y0 + 106), "MENU")
    note = "方案 B2 · 扁平化（细描边 + 半透明机身）" if flat else "方案 B · 拟真机身（磨砂 + 握把纹 + 扳机 / 肩键）"
    text(d, w / 2, h - 3, note, 9, DIM2, False, "mb")
    return img.resize((int(w * K), int(h * K)), Image.LANCZOS)


def portrait(flat=False):
    w, h = 392.0, 872.0
    img = Image.new("RGB", (int(w * K * SS), int(h * K * SS)), BG)
    d = ImageDraw.Draw(img)
    rr(d, (12, 12, 56, 48), 12, fill=KEY)
    circ(d, 34, 30, 8, fill=None, outline=DIM, width=1.6)
    rr(d, (62, 12, 146, 48), 12, fill=(30, 36, 46), outline=ACCENT, width=1.3)
    text(d, 104, 30, "设备", 11.5, ACCENT, True)
    circ(d, 158, 23, 4.5, fill=OK)
    text(d, 168, 23, "已连接", 10.5, TEXT, False, "lm")
    text(d, 168, 37, "iQOO Pad2", 9, DIM, False, "lm")
    rr(d, (w - 80, 12, w - 12, 48), 12, fill=(30, 35, 44))
    text(d, w - 46, 30, "帮助", 11, DIM)
    x = 12
    for t in ["键盘", "触控板", "媒体", "手柄", "双手"]:
        tw = 11.5 * len(t) + 10
        sel = t == "手柄"
        if sel:
            rr(d, (x, 56, x + tw, 86), 9, fill=(30, 35, 44))
        text(d, x + tw / 2, 71, t, 10.5, TEXT if sel else DIM, sel)
        x += tw + 1
    chip(d, (12, 94, 84, 124), "移动盘", size=10.5)
    chip(d, (90, 94, 162, 124), "触控 关", size=10.5)
    chip(d, (w - 152, 94, w - 84, 124), "全屏", ACCENT, 10.5, False, ACCENT)
    chip(d, (w - 78, 94, w - 12, 124), "触控板", ACCENT, 10.5, False, ACCENT)
    x0, y0, x1, y1 = 12.0, 160.0, w - 12, h - 8
    for box, r in body_pieces_tall(x0, y0, x1, y1, g=-1.7):
        rr(d, box, r, fill=EDGE)
    for box, r in body_pieces_tall(x0, y0, x1, y1):
        rr(d, box, r, fill=BODY)
    draw_grip_ribs(d, x0, y0, x1, y1)
    rr(d, (x0 + 40, y0 - 20, x0 + 156, y0 + 2), 11, fill=(45, 52, 64), outline=(68, 76, 92), width=1.2)
    text(d, x0 + 98, y0 - 9, "LT", 10.5, DIM, True)
    rr(d, (x1 - 156, y0 - 20, x1 - 40, y0 + 2), 11, fill=(45, 52, 64), outline=(68, 76, 92), width=1.2)
    text(d, x1 - 98, y0 - 9, "RT", 10.5, DIM, True)
    rr(d, (x0 + 22, y0 + 8, x0 + 152, y0 + 42), 14, fill=(33, 38, 47), outline=(54, 61, 74), width=1.1)
    text(d, x0 + 87, y0 + 25, "LB", 13, TEXT, True)
    rr(d, (x1 - 152, y0 + 8, x1 - 22, y0 + 42), 14, fill=(33, 38, 47), outline=(54, 61, 74), width=1.1)
    text(d, x1 - 87, y0 + 25, "RB", 13, TEXT, True)
    draw_center(d, (x0 + x1) / 2, y0 + 76, 0.92)
    draw_stick(d, x0 + 84, y0 + 210, 48)
    text(d, x0 + 84, y0 + 268, "L 摇杆", 9, DIM2)
    draw_face(d, x1 - 88, y0 + 226, 24, 34)
    draw_dpad(d, x0 + 84, y0 + 420, 30, 26)
    draw_stick(d, x1 - 88, y0 + 432, 42)
    text(d, x1 - 88, y0 + 492, "R 摇杆", 9, DIM2)
    cxm = (x0 + x1) / 2
    chip(d, (cxm - 74, y0 + 350, cxm - 6, y0 + 372), "VIEW", size=9)
    chip(d, (cxm + 6, y0 + 350, cxm + 74, y0 + 372), "MENU", size=9)
    text(d, w / 2, h - 2, "方案 B · 竖屏（手柄占满可用高度）", 9, DIM2, False, "mb")
    return img.resize((int(w * K), int(h * K)), Image.LANCZOS)


landscape(False).save("mock-xbox-b-landscape.png")
landscape(True).save("mock-xbox-b2-landscape.png")
portrait(False).save("mock-xbox-b-portrait.png")
print("ok")


def body_pieces_ergo(x0, y0, x1, y1, g=0.0):
    return [
        ((x0 + 34 + g, y0 + g, x1 - 34 - g, y0 + 92 - g), 44 - g),
        ((x0 + 10 + g, y0 + 62 + g, x1 - 10 - g, y1 - 8 - g), 34 - g),
        ((x0 + g, y1 - 132 + g, x0 + 196 - g, y1 - g), 60 - g),
        ((x1 - 196 + g, y1 - 132 + g, x1 - g, y1 - g), 60 - g),
    ]


def landscape_ergo():
    w, h = 872.0, 392.0
    img = Image.new("RGB", (int(w * K * SS), int(h * K * SS)), BG)
    d = ImageDraw.Draw(img)
    chrome(d, w)
    tool_row(d, w)
    x0, y0, x1, y1 = 24.0, 168.0, w - 24, h - 6
    # body silhouette
    for box, r in body_pieces_ergo(x0, y0, x1, y1, g=-1.8):
        rr(d, box, r, fill=EDGE)
    for box, r in body_pieces_ergo(x0, y0, x1, y1):
        rr(d, box, r, fill=BODY)
    draw_grip_ribs(d, x0, y0, x1, y1)
    # ---- top row: triggers above, bumpers on the shoulders
    rr(d, (x0 + 76, y0 - 26, x0 + 226, y0 - 4), 11, fill=(45, 52, 64), outline=(70, 78, 94), width=1.2)
    text(d, x0 + 151, y0 - 15, "LT", 11.5, DIM, True)
    rr(d, (x1 - 226, y0 - 26, x1 - 76, y0 - 4), 11, fill=(45, 52, 64), outline=(70, 78, 94), width=1.2)
    text(d, x1 - 151, y0 - 15, "RT", 11.5, DIM, True)
    rr(d, (x0 + 52, y0 + 6, x0 + 218, y0 + 38), 13, fill=(33, 38, 47), outline=(56, 63, 76), width=1.1)
    text(d, x0 + 135, y0 + 22, "LB", 12.5, TEXT, True)
    rr(d, (x1 - 218, y0 + 6, x1 - 52, y0 + 38), 13, fill=(33, 38, 47), outline=(56, 63, 76), width=1.1)
    text(d, x1 - 135, y0 + 22, "RB", 12.5, TEXT, True)
    # ---- ergonomic positions (Xbox): left stick up-left, d-pad down-right of it,
    #      ABXY up-right, right stick down-left of it, Xbox/View/Menu in the middle
    draw_stick(d, x0 + 150, y0 + 104, 42)
    draw_dpad(d, x0 + 252, y0 + 164, 19, 18)
    draw_face(d, x1 - 150, y0 + 100, 20, 29)
    draw_stick(d, x1 - 252, y0 + 164, 28)
    # middle cluster
    cxm = (x0 + x1) / 2
    circ(d, cxm, y0 + 56, 20, fill=(24, 28, 35), outline=(72, 80, 96), width=1.3)
    circ(d, cxm, y0 + 56, 14, fill=(94, 170, 94))
    circ(d, cxm, y0 + 56, 5.5, fill=(216, 238, 216))
    circ(d, cxm - 66, y0 + 100, 13, fill=(33, 38, 47), outline=(58, 66, 80), width=1.0)
    for ox in (-4.6, 1.6):
        d.rectangle([(cxm - 66 + ox) * K * SS, (y0 + 100 - 4.6) * K * SS,
                     (cxm - 66 + ox + 3.6) * K * SS, (y0 + 100 + 4.6) * K * SS], fill=TEXT)
    circ(d, cxm + 66, y0 + 100, 13, fill=(33, 38, 47), outline=(58, 66, 80), width=1.0)
    for k in (-4.2, 0, 4.2):
        line(d, [(cxm + 66 - 5.6, y0 + 100 + k), (cxm + 66 + 5.6, y0 + 100 + k)], TEXT, 1.5)
    text(d, cxm - 66, y0 + 124, "VIEW", 7.5, DIM2)
    text(d, cxm + 66, y0 + 124, "MENU", 7.5, DIM2)
    text(d, w / 2, h - 3, "方案 B · 拟真机身（参考 Xbox 人体工学排布 · 横屏专用）", 9, DIM2, False, "mb")
    return img.resize((int(w * K), int(h * K)), Image.LANCZOS)


landscape_ergo().save("mock-xbox-ergo-landscape.png")


def cross_points(cx, cy, arm, thick, round_r):
    """Rounded plus-shape polygon points (dp)."""
    h = thick / 2.0
    a = arm + h
    r = round_r
    pts = []
    import math
    # go around the plus: each corner is rounded by walking an arc
    corners = [
        (cx - h, cy - a, 90, 180),   # top-left of vertical arm
        (cx + h, cy - a, 0, 90),
        (cx + a, cy - h, 270, 360),
        (cx + a, cy + h, 0, 90),
        (cx + h, cy + a, 0, 90),
        (cx - h, cy + a, 90, 180),
        (cx - a, cy + h, 180, 270),
        (cx - a, cy - h, 270, 360),
    ]
    # simpler: build a 12-gon without rounding, then rely on SS + a soft stroke
    pts = [
        (cx - h, cy - a), (cx + h, cy - a), (cx + h, cy - h),
        (cx + a, cy - h), (cx + a, cy + h), (cx + h, cy + h),
        (cx + h, cy + a), (cx - h, cy + a), (cx - h, cy + h),
        (cx - a, cy + h), (cx - a, cy - h), (cx - h, cy - h),
    ]
    return pts


def draw_dpad_connected(d, cx, cy, arm, thick):
    h = thick / 2.0
    a = arm + h
    # drop shadow-ish outer plate
    outer = cross_points(cx, cy, arm + 1.6, thick + 3.2, 0)
    d.polygon([(p[0] * K * SS, p[1] * K * SS) for p in outer], fill=EDGE)
    body = cross_points(cx, cy, arm, thick, 0)
    d.polygon([(p[0] * K * SS, p[1] * K * SS) for p in body], fill=(32, 37, 46))
    # inner seams: 4 short lines from the notch corners to the centre cross
    seam = (52, 59, 72)
    for sx, sy in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
        line(d, [(cx + sx * h, cy + sy * h), (cx + sx * (h + 0.6), cy + sy * (h + 0.6))], seam, 1.0)
    # centre pivot
    circ(d, cx, cy, thick * 0.20, fill=(26, 30, 38), outline=(58, 66, 80), width=1.0)
    circ(d, cx, cy, thick * 0.10, fill=(120, 130, 146))
    chev(d, cx, cy - arm * 0.62, thick * 0.26, "up")
    chev(d, cx, cy + arm * 0.62, thick * 0.26, "down")
    chev(d, cx - arm * 0.62, cy, thick * 0.26, "left")
    chev(d, cx + arm * 0.62, cy, thick * 0.26, "right")


def landscape_ergo2():
    w, h = 872.0, 392.0
    img = Image.new("RGB", (int(w * K * SS), int(h * K * SS)), BG)
    d = ImageDraw.Draw(img)
    chrome(d, w)
    tool_row(d, w)
    x0, y0, x1, y1 = 24.0, 168.0, w - 24, h - 6
    for box, r in body_pieces_ergo(x0, y0, x1, y1, g=-1.8):
        rr(d, box, r, fill=EDGE)
    for box, r in body_pieces_ergo(x0, y0, x1, y1):
        rr(d, box, r, fill=BODY)
    draw_grip_ribs(d, x0, y0, x1, y1)
    rr(d, (x0 + 76, y0 - 26, x0 + 226, y0 - 4), 11, fill=(45, 52, 64), outline=(70, 78, 94), width=1.2)
    text(d, x0 + 151, y0 - 15, "LT", 11.5, DIM, True)
    rr(d, (x1 - 226, y0 - 26, x1 - 76, y0 - 4), 11, fill=(45, 52, 64), outline=(70, 78, 94), width=1.2)
    text(d, x1 - 151, y0 - 15, "RT", 11.5, DIM, True)
    rr(d, (x0 + 52, y0 + 6, x0 + 218, y0 + 38), 13, fill=(33, 38, 47), outline=(56, 63, 76), width=1.1)
    text(d, x0 + 135, y0 + 22, "LB", 12.5, TEXT, True)
    rr(d, (x1 - 218, y0 + 6, x1 - 52, y0 + 38), 13, fill=(33, 38, 47), outline=(56, 63, 76), width=1.1)
    text(d, x1 - 135, y0 + 22, "RB", 12.5, TEXT, True)
    draw_stick(d, x0 + 150, y0 + 104, 42)
    draw_dpad_connected(d, x0 + 252, y0 + 164, 26, 30)
    draw_face(d, x1 - 150, y0 + 100, 20, 29)
    draw_stick(d, x1 - 252, y0 + 164, 28)
    cxm = (x0 + x1) / 2
    circ(d, cxm, y0 + 56, 20, fill=(24, 28, 35), outline=(72, 80, 96), width=1.3)
    circ(d, cxm, y0 + 56, 14, fill=(94, 170, 94))
    circ(d, cxm, y0 + 56, 5.5, fill=(216, 238, 216))
    circ(d, cxm - 66, y0 + 100, 13, fill=(33, 38, 47), outline=(58, 66, 80), width=1.0)
    for ox in (-4.6, 1.6):
        d.rectangle([(cxm - 66 + ox) * K * SS, (y0 + 100 - 4.6) * K * SS,
                     (cxm - 66 + ox + 3.6) * K * SS, (y0 + 100 + 4.6) * K * SS], fill=TEXT)
    circ(d, cxm + 66, y0 + 100, 13, fill=(33, 38, 47), outline=(58, 66, 80), width=1.0)
    for k in (-4.2, 0, 4.2):
        line(d, [(cxm + 66 - 5.6, y0 + 100 + k), (cxm + 66 + 5.6, y0 + 100 + k)], TEXT, 1.5)
    text(d, cxm - 66, y0 + 124, "VIEW", 7.5, DIM2)
    text(d, cxm + 66, y0 + 124, "MENU", 7.5, DIM2)
    text(d, w / 2, h - 3, "十字键连成一整块（四臂各是一个独立按键区域）", 9, DIM2, False, "mb")
    return img.resize((int(w * K), int(h * K)), Image.LANCZOS)


landscape_ergo2().save("mock-xbox-ergo2-landscape.png")
