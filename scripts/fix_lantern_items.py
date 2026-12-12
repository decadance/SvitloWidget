"""Repair cutout holes, stray spikes, and bleed artifacts in Lantern's scarves and headlamp WebPs."""

from __future__ import annotations

from collections import deque
from pathlib import Path
from PIL import Image

REPO_ROOT = Path(__file__).resolve().parent.parent
RES_DIR = REPO_ROOT / "app" / "src" / "play" / "res" / "drawable-nodpi"


def keep_largest_components(im: Image.Image, min_area: int = 80) -> Image.Image:
    out = im.copy()
    w, h = out.size
    px = out.load()
    vis = bytearray(w * h)
    for y in range(h):
        for x in range(w):
            idx = y * w + x
            if vis[idx] or px[x, y][3] <= 16:
                continue
            q = deque([(x, y)])
            vis[idx] = 1
            comp = []
            while q:
                cx, cy = q.popleft()
                comp.append((cx, cy))
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = cx + dx, cy + dy
                    if 0 <= nx < w and 0 <= ny < h:
                        nidx = ny * w + nx
                        if not vis[nidx] and px[nx, ny][3] > 16:
                            vis[nidx] = 1
                            q.append((nx, ny))
            if len(comp) < min_area:
                for cx, cy in comp:
                    px[cx, cy] = (0, 0, 0, 0)
    return out


def fix_headlamp(im: Image.Image) -> Image.Image:
    out = im.copy()
    px = out.load()

    # 1. Remove stray lantern-seam spike sticking up around x=362..398, y<274
    for y in range(245, 275):
        for x in range(345, 428):
            px[x, y] = (0, 0, 0, 0)

    # 2. Rebuild smooth curved elastic headband strap across x=328..444
    for x in range(328, 444):
        t = (x - 328) / (444.0 - 328.0)
        y_top = 276.0 + 1.5 * t
        y_bot = y_top + 15.0
        for y in range(int(y_top) - 2, int(y_bot) + 3):
            r0, g0, b0, a0 = px[x, y]
            # Keep solid bright metal/plastic strap hardware on far left/right
            if a0 > 220 and (r0 + g0 + b0) > 150 and (x < 336 or x > 436):
                continue
            v = (y - y_top) / 15.0
            if -0.08 <= v <= 1.08:
                # 3D-shaded charcoal woven strap matching left clip tone
                edge = min(v, 1.0 - v)
                aa = 255 if 0.0 <= v <= 1.0 else max(0, round(255 * (1.0 - abs(v - 0.5) * 1.8)))
                if v < 0.0:
                    aa = max(0, round(255 * (1.0 + v / 0.08)))
                elif v > 1.0:
                    aa = max(0, round(255 * (1.0 - (v - 1.0) / 0.08)))
                shade = 0.65 + 0.35 * min(1.0, max(0.0, edge * 4.5))
                rib = 4 if ((x + y) % 3 == 0) else -2
                cr = max(24, min(92, round(58 * shade + rib)))
                cg = max(28, min(98, round(64 * shade + rib)))
                cb = max(34, min(110, round(74 * shade + rib)))
                px[x, y] = (cr, cg, cb, aa)
            elif y < y_top:
                px[x, y] = (0, 0, 0, 0)
            elif y > y_bot and x < 428:
                px[x, y] = (0, 0, 0, 0)

    # 3. Round off harsh flat horizontal bottom cut under headlamp unit (y=297..303, x=415..528)
    for x in range(415, 532):
        # Soft feather on very bottom 2px rows
        for y, factor in ((299, 0.72), (300, 0.42), (301, 0.16), (302, 0.0)):
            r, g, b, a = px[x, y]
            if a > 0:
                px[x, y] = (r, g, b, round(a * factor))

    return keep_largest_components(out, min_area=120)


def fix_flag_scarf(im: Image.Image) -> Image.Image:
    out = im.copy()
    px = out.load()

    # 1. Remove stray top-right lantern-handle spike
    for y in range(554, 585):
        for x in range(512, 570):
            px[x, y] = (0, 0, 0, 0)

    # Collect clean blue-knit donor tiles from intact collar band (x=426..486, y=602..634)
    donor_w, donor_h = 56, 30
    donor = [[px[426 + dx, 602 + dy] for dx in range(donor_w)] for dy in range(donor_h)]

    def sample_blue(x: int, y: int, edge_shade: float = 1.0) -> tuple[int, int, int, int]:
        r, g, b, a = donor[(y - 602) % donor_h][(x - 426) % donor_w]
        if a < 180:
            r, g, b = 46, 102, 184
        return (
            max(0, min(255, round(r * edge_shade))),
            max(0, min(255, round(g * edge_shade))),
            max(0, min(255, round(b * edge_shade))),
            255,
        )

    # 2. Repair stepped bottom bite of blue collar (x=394..486, y=634..664)
    for x in range(394, 488):
        t = (x - 394) / (488.0 - 394.0)
        y_bot = 661.0 - 5.5 * t
        opaque_ys = [y for y in range(600, int(y_bot) + 1) if px[x, y][3] > 200]
        if not opaque_ys:
            continue
        start_y = max(628, max(opaque_ys) - 1)
        for y in range(start_y, int(y_bot) + 2):
            dist_bot = y_bot - y
            if dist_bot >= 0:
                shade = 0.78 + 0.22 * min(1.0, dist_bot / 4.0)
                if px[x, y][3] < 230:
                    px[x, y] = sample_blue(x, y, shade)
            elif dist_bot > -1.2 and px[x, y][3] < 160:
                r, g, b, _ = sample_blue(x, y, 0.75)
                px[x, y] = (r, g, b, 140)

    # 3. Repair rectangular hole in the blue hanging tail (y=646..726)
    for y in range(646, 728):
        t = (y - 646.0) / (728.0 - 646.0)
        # Left edge sweeps smoothly from x=267 down to x=248; right edge sits along x=338..330
        lx = 267.0 - 19.0 * t
        rx = 342.0 - 8.0 * t
        for x in range(int(lx) - 1, int(rx) + 2):
            r, g, b, a = px[x, y]
            if a >= 235:
                continue
            dl = x - lx
            dr = rx - x
            if dl >= 0 and dr >= 0:
                edge_dist = min(dl, dr)
                shade = 0.76 + 0.24 * min(1.0, edge_dist / 4.5)
                px[x, y] = sample_blue(x, y, shade)
            elif dl > -1.2 and dr > -1.2:
                cr, cg, cb, _ = sample_blue(x, y, 0.74)
                px[x, y] = (cr, cg, cb, 150)

    return keep_largest_components(out, min_area=120)


def fix_vyshyvanka(im: Image.Image) -> Image.Image:
    out = im.copy()
    px = out.load()

    def is_dark_navy_bleed(r: int, g: int, b: int) -> bool:
        return r < 98 and g < 108 and b < 138 and (b - r) >= 6

    # 1. Remove dark-navy lantern base blocks behind bow/tails and below ribbon (y >= 604)
    for y in range(604, 730):
        for x in range(245, 545):
            r, g, b, a = px[x, y]
            if a > 0 and is_dark_navy_bleed(r, g, b):
                px[x, y] = (0, 0, 0, 0)

    # Also strip faint navy halo/fringe attached right under ribbon right band (x=410..542)
    for x in range(410, 544):
        for y in range(634, 655):
            r, g, b, a = px[x, y]
            if a > 0 and (b > r + 4 and r < 118):
                px[x, y] = (0, 0, 0, 0)

    # 2. Compute smooth top/bottom ribbon curve on right band (x=336..536) and fill missing linen holes
    raw_top: dict[int, int] = {}
    raw_bot: dict[int, int] = {}
    for x in range(334, 540):
        ys = []
        for y in range(576, 646):
            r, g, b, a = px[x, y]
            if a > 120 and not is_dark_navy_bleed(r, g, b):
                ys.append(y)
        if ys:
            raw_top[x] = min(ys)
            raw_bot[x] = max(ys)

    # Smooth band envelope across wide neighboring window so wide gaps keep a flat bottom curve
    smooth_top: dict[int, float] = {}
    smooth_bot: dict[int, float] = {}
    for x in range(340, 536):
        tops = sorted(raw_top[nx] for nx in range(x - 24, x + 25) if nx in raw_top)
        bots = sorted(raw_bot[nx] for nx in range(x - 24, x + 25) if nx in raw_bot)
        if tops and bots:
            smooth_top[x] = tops[max(0, len(tops) // 5)]
            smooth_bot[x] = bots[min(len(bots) - 1, (len(bots) * 4) // 5)]

    # Build clean woven linen fill for every hole or navy bleed spot inside smooth ribbon band
    for x in range(344, 535):
        if x not in smooth_top:
            continue
        yt = smooth_top[x]
        yb = smooth_bot[x]
        if yb - yt < 12:
            continue
        for y in range(int(yt) + 1, int(yb)):
            r, g, b, a = px[x, y]
            # Keep red embroidery, black embroidery strokes, and existing clean white/cream linen!
            is_white_or_red = (r > 135 and (r - b > 35 or r + g + b > 420)) or (max(r, g, b) < 85 and (b - r) < 8)
            if a >= 230 and is_white_or_red and not is_dark_navy_bleed(r, g, b):
                continue
            v = (y - yt) / max(1.0, yb - yt)
            # Subtle cylindrical linen shading (slightly warmer darker near edges, creamy center)
            edge = min(v, 1.0 - v)
            lum = 0.87 + 0.13 * min(1.0, edge * 3.5)
            weave = 3 if ((x + y) % 2 == 0) else -2
            lr = max(180, min(246, round(235 * lum + weave)))
            lg = max(175, min(242, round(230 * lum + weave)))
            lb = max(165, min(232, round(220 * lum + weave)))
            # Thin warm border on very top/bottom edge pixels so ribbon contour stays crisp
            if v < 0.08 or v > 0.92:
                lr, lg, lb = round(lr * 0.82), round(lg * 0.80), round(lb * 0.78)
            px[x, y] = (lr, lg, lb, 255)

    return keep_largest_components(out, min_area=120)


def fix_scarf(im: Image.Image) -> Image.Image:
    out = im.copy()
    px = out.load()

    # 1. Remove stray top-center red/dark spike sticking up at x=374..414, y<576
    for y in range(554, 577):
        for x in range(372, 418):
            r, g, b, a = px[x, y]
            if a > 0:
                px[x, y] = (0, 0, 0, 0)

    # 2. Strip faint dark-navy lantern bleed pixels along outer scarf halo
    for y in range(555, 725):
        for x in range(265, 566):
            r, g, b, a = px[x, y]
            if 0 < a < 210 and (b > r + 12 and r < 110):
                px[x, y] = (0, 0, 0, 0)

    return keep_largest_components(out, min_area=120)


def main() -> None:
    tasks = [
        ("mascot_item_headlamp.webp", fix_headlamp),
        ("mascot_item_flag_scarf.webp", fix_flag_scarf),
        ("mascot_item_vyshyvanka.webp", fix_vyshyvanka),
        ("mascot_item_scarf.webp", fix_scarf),
    ]
    for fn, fn_fix in tasks:
        path = RES_DIR / fn
        im = Image.open(path).convert("RGBA")
        fixed = fn_fix(im)
        fixed.save(path, "WEBP", quality=95, method=6)
        print(f"Repaired {fn}: bbox={fixed.getchannel('A').getbbox()}")


if __name__ == "__main__":
    main()
