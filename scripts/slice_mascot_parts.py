#!/usr/bin/env python3
"""Slices the 4 monolithic mascot body WebPs into 12 seam-extended rig layers + mascot_rig.json."""

from __future__ import annotations

import argparse
import json
import math
import subprocess
from io import BytesIO
from pathlib import Path
from PIL import Image, ImageDraw

CANVAS_W = 830
CANVAS_H = 832


def load_source(name: str, src_dir: Path | None) -> Image.Image:
    if src_dir and (src_dir / name).is_file():
        return Image.open(src_dir / name).convert("RGBA")
    raw = subprocess.check_output(["git", "show", f"fa8b25c:app/src/main/res/drawable-nodpi/{name}"])
    return Image.open(BytesIO(raw)).convert("RGBA")


def find_cap_brim_bottom(lit: Image.Image) -> list[int]:
    """Per-column y where the navy cap brim ends and the glass (or air) begins."""
    px = lit.load()
    brim = [0] * CANVAS_W
    for x in range(255, 576):
        last_navy = 0
        for y in range(314, 344):
            r, g, b, a = px[x, y]
            if a < 40:
                continue
            if b >= r - 8 and r < 155:
                last_navy = y
        if last_navy > 0:
            brim[x] = last_navy
    smoothed = brim[:]
    for x in range(260, 571):
        vals = [brim[k] for k in range(x - 2, x + 3) if brim[k] > 0]
        if vals:
            smoothed[x] = sorted(vals)[len(vals) // 2]
    return smoothed


def find_base_top(dark: Image.Image) -> list[int]:
    """Per-column y where the glass ends and the navy base collar begins."""
    px = dark.load()
    top = [605] * CANVAS_W
    for x in range(270, 565):
        dx = (x - 415.0) / 108.0
        arc_y = int(round(602.0 - 9.0 * min(1.3, dx * dx)))
        found = None
        for y in range(arc_y - 6, arc_y + 8):
            r, g, b, a = px[x, y]
            if a > 120 and b > r + 4 and r < 85:
                found = y
                break
        top[x] = found if found is not None else arc_y
    return top


def find_base_bottom(lit: Image.Image) -> list[int]:
    """Per-column y where the navy base bottom rim ends above the feet."""
    px = lit.load()
    bot = [714] * CANVAS_W
    for x in range(270, 565):
        dx = (x - 415.0) / 145.0
        curve = int(round(714.0 - 16.0 * (dx * dx)))
        in_foot_l = 332 <= x <= 390
        in_foot_r = 454 <= x <= 536
        if not in_foot_l and not in_foot_r:
            last_y = curve
            for y in range(690, 720):
                if px[x, y][3] > 40:
                    last_y = y
            bot[x] = min(last_y, 715)
        else:
            bot[x] = min(715, curve + 2)
    return bot


def new_canvas() -> Image.Image:
    return Image.new("RGBA", (CANVAS_W, CANVAS_H), (0, 0, 0, 0))


def slice_handle_and_cap(lit: Image.Image, brim_y: list[int]) -> tuple[Image.Image, Image.Image]:
    src = lit.load()
    handle = new_canvas()
    cap = new_canvas()
    hp = handle.load()
    cp = cap.load()

    for y in range(CANVAS_H):
        for x in range(CANVAS_W):
            r, g, b, a = src[x, y]
            if a == 0:
                continue
            if y < 160:
                hp[x, y] = (r, g, b, a)
            elif y <= 272:
                if y <= 264 and (x < 326 or x > 504):
                    hp[x, y] = (r, g, b, a)
                if (y <= 271 and 333 <= x <= 497) or (y > 271 and 300 <= x <= 530):
                    cp[x, y] = (r, g, b, a)
            elif y <= 340:
                by = brim_y[x]
                if by > 0:
                    if y <= by:
                        cp[x, y] = (r, g, b, a)
                    elif y == by + 1:
                        cp[x, y] = (r, g, b, int(a * 0.45))

    # Clean handle wire tips and tuck them 16px inward behind the cap lugs (y=248..264)
    for y in range(248, 265):
        l_samples = [hp[x, y] for x in range(290, 326) if hp[x, y][3] > 180]
        if l_samples:
            sample = l_samples[-1]
            for x in range(314, 344):
                if hp[x, y][3] < sample[3]:
                    fade = 1.0 if x < 336 else (344 - x) / 8.0
                    hp[x, y] = (sample[0], sample[1], sample[2], int(sample[3] * fade))
        r_samples = [hp[x, y] for x in range(504, 536) if hp[x, y][3] > 180]
        if r_samples:
            sample = r_samples[0]
            for x in range(486, 516):
                if hp[x, y][3] < sample[3]:
                    fade = 1.0 if x > 494 else (x - 486) / 8.0
                    hp[x, y] = (sample[0], sample[1], sample[2], int(sample[3] * fade))

    return handle, cap


def slice_glass(
    img: Image.Image,
    brim_y: list[int],
    base_top: list[int],
    mask_alpha_img: Image.Image | None = None,
) -> Image.Image:
    src = img.load()
    msk = mask_alpha_img.load() if mask_alpha_img else None
    out = new_canvas()
    op = out.load()

    for x in range(272, 560):
        ty = brim_y[x] if brim_y[x] > 0 else 336
        by = base_top[x]
        for y in range(ty, min(CANVAS_H, by + 2)):
            if y < 342 and (x < 301 or x > 529):
                continue
            r, g, b, a = src[x, y]
            if msk is not None:
                a = min(a, msk[x, y][3])
            if a == 0:
                continue
            op[x, y] = (r, g, b, a)

        if 302 <= x <= 528:
            valid_top = []
            for y in range(max(336, ty + 2), ty + 9):
                c = src[x, y]
                ma = msk[x, y][3] if msk else c[3]
                if c[3] > 100 and ma > 100 and (c[0] > 70 or c[2] > 70):
                    valid_top.append((c, ma))
            if valid_top:
                sr, sg, sb, sa = valid_top[0][0]
                ma = valid_top[0][1]
                for dy in range(1, 23):
                    yy = ty - dy
                    if yy < 0:
                        break
                    if x < 303 + dy * 0.35 or x > 527 - dy * 0.35:
                        continue
                    shade = max(0.72, 1.0 - dy * 0.012)
                    fade = 1.0 if dy <= 16 else (23 - dy) / 7.0
                    op[x, yy] = (
                        int(sr * shade),
                        int(sg * shade),
                        int(sb * shade),
                        int(min(sa, ma) * fade),
                    )

        if 312 <= x <= 518:
            valid_bot = []
            for y in range(by - 6, by):
                c = src[x, y]
                ma = msk[x, y][3] if msk else c[3]
                if c[3] > 100 and ma > 100:
                    valid_bot.append((c, ma))
            if valid_bot:
                sr, sg, sb, sa = valid_bot[-1][0]
                ma = valid_bot[-1][1]
                for dy in range(1, 17):
                    yy = by + dy
                    if yy >= CANVAS_H:
                        break
                    if x < 313 + dy * 0.35 or x > 517 - dy * 0.35:
                        continue
                    shade = max(0.75, 1.0 - dy * 0.012)
                    fade = 1.0 if dy <= 11 else (17 - dy) / 6.0
                    op[x, yy] = (
                        int(sr * shade),
                        int(sg * shade),
                        int(sb * shade),
                        int(min(sa, ma) * fade),
                    )

    return out


def slice_base(
    img: Image.Image,
    base_top: list[int],
    base_bot: list[int],
    silhouette_mask: Image.Image | None = None,
) -> Image.Image:
    src = img.load()
    msk = silhouette_mask.load() if silhouette_mask else None
    out = new_canvas()
    op = out.load()

    for x in range(268, 563):
        ty = base_top[x]
        by = base_bot[x]
        for y in range(ty - 2, by + 2):
            r, g, b, a = src[x, y]
            if msk is not None:
                a = min(a, msk[x, y][3])
            if a == 0:
                continue
            if y < ty:
                alpha = int(a * (0.35 if y == ty - 2 else 0.75))
            elif y > by:
                alpha = int(a * 0.4)
            else:
                alpha = a
            op[x, y] = (r, g, b, alpha)
    return out


def slice_feet(lit: Image.Image, base_bot: list[int]) -> tuple[Image.Image, Image.Image]:
    src = lit.load()
    foot_l = new_canvas()
    foot_r = new_canvas()
    fl = foot_l.load()
    fr = foot_r.load()

    for x in range(326, 392):
        for y in range(719, 775):
            r, g, b, a = src[x, y]
            if a > 0:
                fl[x, y] = (r, g, b, a)
        if 342 <= x <= 380 and src[x, 724][3] > 210:
            for dy in range(1, 20):
                yy = 722 - dy
                fade = 1.0 if dy <= 12 else (20 - dy) / 8.0
                if fl[x, yy][3] < int(250 * fade):
                    fl[x, yy] = (20, 26, 44, int(250 * fade))

    for x in range(454, 538):
        for y in range(719, 770):
            r, g, b, a = src[x, y]
            if a > 0:
                fr[x, y] = (r, g, b, a)
        if 460 <= x <= 492 and src[x, 724][3] > 210:
            for dy in range(1, 20):
                yy = 722 - dy
                fade = 1.0 if dy <= 12 else (20 - dy) / 8.0
                if fr[x, yy][3] < int(250 * fade):
                    fr[x, yy] = (20, 26, 44, int(250 * fade))

    return foot_l, foot_r


def slice_arms(candle: Image.Image, dark: Image.Image) -> tuple[Image.Image, Image.Image]:
    cp = candle.load()
    dp = dark.load()
    arm_l = new_canvas()
    arm_r = new_canvas()
    al = arm_l.load()
    ar = arm_r.load()

    for y in range(592, 716):
        body_left = 415
        for x in range(260, 415):
            if dp[x, y][3] > 80:
                body_left = x
                break
        if y <= 654:
            max_x = body_left + 12
            for x in range(225, max_x):
                r, g, b, a = cp[x, y]
                if a == 0:
                    continue
                if x <= body_left:
                    al[x, y] = (r, g, b, a)
                else:
                    al[x, y] = (r, g, b, int(a * (1.0 - (x - body_left) / 12.0)))
        else:
            for x in range(225, min(275, body_left - 1)):
                r, g, b, a = cp[x, y]
                if a > 0:
                    al[x, y] = (r, g, b, a)

    for y in range(518, 665):
        body_right = 415
        for x in range(570, 415, -1):
            if dp[x, y][3] > 80:
                body_right = x
                break
        if y < 584:
            min_x = 594
        elif y <= 636:
            min_x = body_right - 12
        else:
            min_x = 556

        for x in range(min_x, 685):
            r, g, b, a = cp[x, y]
            if a == 0:
                continue
            if y < 526:
                is_wick = (520 <= y <= 525) and (620 <= x <= 627) and (r < 145 and b < 90)
                if not is_wick:
                    continue
            if 584 <= y <= 636 and x < body_right:
                ar[x, y] = (r, g, b, int(a * (1.0 - (body_right - x) / 12.0)))
            else:
                ar[x, y] = (r, g, b, a)

    return arm_l, arm_r


def slice_candle_floor(candle: Image.Image) -> Image.Image:
    """Extracts standalone candle + saucer (no arm/hand) for ground placement when blanket occupies hands."""
    cp = candle.load()
    out = new_canvas()
    op = out.load()

    # Saucer + wax + wick live in x=578..674, y=519..624 in mascot_candle.webp.
    # Below y=608, clip smoothly to the saucer underside ellipse (no fingers).
    cx, cy, rx, ry = 626.0, 608.0, 45.0, 14.0
    for y in range(518, 625):
        for x in range(578, 675):
            r, g, b, a = cp[x, y]
            if a == 0:
                continue
            if y < 526:
                is_wick = (520 <= y <= 525) and (620 <= x <= 627) and (r < 145 and b < 90)
                if not is_wick:
                    continue
            if y >= 584 and x < 582:
                continue
            if y > cy:
                dx = (x - cx) / rx
                dy = (y - cy) / ry
                d2 = dx * dx + dy * dy
                if d2 > 1.0:
                    continue
                if d2 > 0.88:
                    a = int(a * (1.0 - d2) / 0.12)
            op[x, y] = (r, g, b, a)
    # Replace the thumb resting on the back-left saucer rim (x=578..602, y=590..608)
    # by mirroring the clean back-right saucer rim across cx=626.
    for y in range(590, 609):
        for x in range(578, 603):
            mx = int(round(2 * cx - x))
            op[x, y] = op[mx, y] if 578 <= mx < 675 else (0, 0, 0, 0)
    return out


def clean_blanket_neckline(blanket_path: Path) -> None:
    """Removes the inner back-of-blanket patch seen through the glass above the front V-shawl collar."""
    if not blanket_path.is_file():
        return
    im = Image.open(blanket_path).convert("RGBA")
    px = im.load()
    knots = [
        (276.0, 456.0),
        (305.0, 474.0),
        (345.0, 496.0),
        (385.0, 514.0),
        (415.0, 536.0),
        (445.0, 524.0),
        (485.0, 510.0),
        (522.0, 492.0),
        (548.0, 468.0),
        (558.0, 452.0),
    ]

    def v_curve(x: int) -> float:
        for i in range(len(knots) - 1):
            x0, y0 = knots[i]
            x1, y1 = knots[i + 1]
            if x0 <= x <= x1:
                t = (x - x0) / (x1 - x0)
                return y0 + (y1 - y0) * t
        return 456.0

    for x in range(276, 559):
        cut_y = v_curve(x)
        for y in range(415, int(cut_y) + 2):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            if y < cut_y - 1.5:
                px[x, y] = (0, 0, 0, 0)
            elif y < cut_y + 1.5:
                keep = max(0.0, min(1.0, (y - (cut_y - 1.5)) / 3.0))
                px[x, y] = (r, g, b, int(a * keep))
    im.save(blanket_path, "WEBP", quality=92, method=6)


def crop_and_save(img: Image.Image, out_path: Path, pad: int = 2) -> list[int]:
    bbox = img.getbbox()
    if bbox is None:
        raise RuntimeError(f"Empty layer for {out_path}")
    x0 = max(0, bbox[0] - pad)
    y0 = max(0, bbox[1] - pad)
    x1 = min(CANVAS_W, bbox[2] + pad)
    y1 = min(CANVAS_H, bbox[3] + pad)
    cropped = img.crop((x0, y0, x1, y1))
    cropped.save(out_path, "WEBP", quality=92, method=6)
    return [x0, y0, x1 - x0, y1 - y0]


def make_contact_sheet(parts: list[tuple[str, list[int], list[float], Path]], out_path: Path) -> None:
    cols = 4
    rows = math.ceil(len(parts) / cols)
    cell_w, cell_h = 260, 260
    sheet = Image.new("RGBA", (cols * cell_w, rows * cell_h), (28, 32, 42, 255))
    draw = ImageDraw.Draw(sheet)

    for idx, (pid, rect, pivot, path) in enumerate(parts):
        cx = (idx % cols) * cell_w
        cy = (idx // cols) * cell_h
        for yy in range(cy + 8, cy + cell_h - 28, 16):
            for xx in range(cx + 8, cx + cell_w - 8, 16):
                c = (40, 46, 58, 255) if ((xx // 16 + yy // 16) % 2 == 0) else (32, 37, 48, 255)
                draw.rectangle([xx, yy, min(xx + 15, cx + cell_w - 9), min(yy + 15, cy + cell_h - 29)], fill=c)

        im = Image.open(path).convert("RGBA")
        avail_w, avail_h = cell_w - 24, cell_h - 44
        scale = min(avail_w / im.width, avail_h / im.height, 1.0)
        nw, nh = max(1, int(im.width * scale)), max(1, int(im.height * scale))
        im_r = im.resize((nw, nh), Image.Resampling.LANCZOS)
        ox = cx + (cell_w - nw) // 2
        oy = cy + 8 + (avail_h - nh) // 2
        sheet.paste(im_r, (ox, oy), im_r)

        px_local = (pivot[0] - rect[0]) * scale + ox
        py_local = (pivot[1] - rect[1]) * scale + oy
        draw.line([px_local - 8, py_local, px_local + 8, py_local], fill=(255, 90, 90, 230), width=2)
        draw.line([px_local, py_local - 8, px_local, py_local + 8], fill=(255, 90, 90, 230), width=2)
        draw.text((cx + 10, cy + cell_h - 22), f"{pid} {rect[2]}x{rect[3]}", fill=(230, 235, 245, 255))

    sheet.save(out_path, "PNG")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--src", type=Path, default=Path("app/src/main/res/drawable-nodpi"))
    parser.add_argument("--out", type=Path, default=Path("app/src/main/res/drawable-nodpi"))
    parser.add_argument("--rig", type=Path, default=Path("app/src/main/res/raw/mascot_rig.json"))
    parser.add_argument("--sheet", type=Path, default=None)
    args = parser.parse_args()

    lit = load_source("mascot_lit.webp", args.src)
    dim = load_source("mascot_dim.webp", args.src)
    dark = load_source("mascot_dark.webp", args.src)
    candle = load_source("mascot_candle.webp", args.src)

    brim_y = find_cap_brim_bottom(lit)
    base_top = find_base_top(dark)
    base_bot = find_base_bottom(lit)

    handle, cap = slice_handle_and_cap(lit, brim_y)
    glass_lit = slice_glass(lit, brim_y, base_top)
    glass_dim = slice_glass(dim, brim_y, base_top)
    glass_dark = slice_glass(dark, brim_y, base_top)
    glass_candle = slice_glass(candle, brim_y, base_top, mask_alpha_img=dark)
    base = slice_base(lit, base_top, base_bot)
    base_candle = slice_base(candle, base_top, base_bot, silhouette_mask=dark)
    foot_l, foot_r = slice_feet(lit, base_bot)
    arm_l, arm_candle = slice_arms(candle, dark)
    candle_floor = slice_candle_floor(candle)
    clean_blanket_neckline(args.out / "mascot_item_blanket.webp")

    args.out.mkdir(parents=True, exist_ok=True)
    args.rig.parent.mkdir(parents=True, exist_ok=True)

    specs = [
        ("foot_l", foot_l, [362.0, 712.0], "feet", 15, 1, 1, "RIGID"),
        ("foot_r", foot_r, [486.0, 712.0], "feet", 15, 1, 1, "RIGID"),
        ("arm_l", arm_l, [304.0, 616.0], "body", 20, 1, 1, "RIGID"),
        ("arm_candle", arm_candle, [526.0, 618.0], "body", 22, 1, 1, "RIGID"),
        ("base", base, [415.0, 655.0], "body", 45, 6, 4, "BASE_SQUASH"),
        ("base_candle", base_candle, [415.0, 655.0], "body", 45, 6, 4, "BASE_SQUASH"),
        ("glass_lit", glass_lit, [415.0, 470.0], "head", 40, 8, 8, "GLASS_25D"),
        ("glass_dim", glass_dim, [415.0, 470.0], "head", 40, 8, 8, "GLASS_25D"),
        ("glass_dark", glass_dark, [415.0, 470.0], "head", 40, 8, 8, "GLASS_25D"),
        ("glass_candle", glass_candle, [415.0, 470.0], "head", 40, 8, 8, "GLASS_25D"),
        ("handle", handle, [415.0, 266.0], "cap", 55, 4, 6, "HANDLE_SWAY"),
        ("cap", cap, [415.0, 326.0], "cap", 60, 6, 4, "CAP_25D"),
    ]

    parts_json = {}
    sheet_items = []
    for pid, img, pivot, parent, z_order, m_cols, m_rows, d_mode in specs:
        out_file = args.out / f"mascot_part_{pid}.webp"
        rect = crop_and_save(img, out_file)
        parts_json[pid] = {
            "drawable": f"mascot_part_{pid}",
            "rect": rect,
            "pivot": pivot,
            "parent": parent,
            "zOrder": z_order,
            "meshCols": m_cols,
            "meshRows": m_rows,
            "deformMode": d_mode,
        }
        sheet_items.append((pid, rect, pivot, out_file))

    # Standalone floor candle positioned beside the blanket on the right
    cf_file = args.out / "mascot_part_candle_floor.webp"
    cf_src_rect = crop_and_save(candle_floor, cf_file)
    cf_x, cf_y = 588, 656
    cf_rect = [cf_x, cf_y, cf_src_rect[2], cf_src_rect[3]]
    cf_wick = [round(624.0 - cf_src_rect[0] + cf_x, 1), round(523.0 - cf_src_rect[1] + cf_y, 1)]
    cf_pivot = [round(cf_x + cf_src_rect[2] * 0.5, 1), round(cf_y + cf_src_rect[3] * 0.85, 1)]
    parts_json["candle_floor"] = {
        "drawable": "mascot_part_candle_floor",
        "rect": cf_rect,
        "pivot": cf_pivot,
        "parent": "ground",
        "zOrder": 52,
        "meshCols": 1,
        "meshRows": 1,
        "deformMode": "RIGID",
    }
    sheet_items.append(("candle_floor", cf_rect, cf_pivot, cf_file))

    rig = {
        "canvas": [CANVAS_W, CANVAS_H],
        "faceAnchor": [415.0, 462.0],
        "faceScale": 2.32,
        "candleWick": [624.0, 523.0],
        "candleFloorWick": cf_wick,
        "springs": {
            "capX": {"periodSec": 0.42, "dampingRatio": 0.62, "gain": 1.0},
            "capY": {"periodSec": 0.36, "dampingRatio": 0.64, "gain": 1.0},
            "capRot": {"periodSec": 0.46, "dampingRatio": 0.60, "gain": 1.0},
            "handle": {"periodSec": 0.68, "dampingRatio": 0.36, "gain": 1.15},
            "armL": {"periodSec": 0.48, "dampingRatio": 0.52, "gain": 1.0},
            "armCandle": {"periodSec": 0.44, "dampingRatio": 0.66, "gain": 0.9},
            "feet": {"periodSec": 0.32, "dampingRatio": 0.58, "gain": 1.0},
            "outfitX": {"periodSec": 0.54, "dampingRatio": 0.48, "gain": 1.05},
            "outfitY": {"periodSec": 0.38, "dampingRatio": 0.58, "gain": 1.0},
        },
        "parts": parts_json,
    }
    args.rig.write_text(json.dumps(rig, indent=2) + "\n", encoding="utf-8")

    if args.sheet is not None:
        args.sheet.parent.mkdir(parents=True, exist_ok=True)
        make_contact_sheet(sheet_items, args.sheet)

    print(f"Generated {len(specs)} parts and {args.rig}")


if __name__ == "__main__":
    main()
