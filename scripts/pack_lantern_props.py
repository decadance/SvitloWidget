"""Extract clean RGBA alpha for regenerated WREATH, STATION, and GENERATOR and fit onto 830x832 Lantern."""

from __future__ import annotations

import json
from collections import deque
from pathlib import Path
from PIL import Image

REPO_ROOT = Path(__file__).resolve().parent.parent
BRAIN_DIR = Path(r"C:\Users\decadance\.gemini\antigravity\brain\70b2aedd-5ff4-434a-a5ab-a288b897517f")
OUT_RES = REPO_ROOT / "app" / "src" / "play" / "res" / "drawable-nodpi"
AUDIT_PATH = BRAIN_DIR / "scratch" / "wreath_station_gen_after.png"


def keep_main_components(im: Image.Image, min_area: int = 250) -> Image.Image:
    out = im.copy()
    w, h = out.size
    px = out.load()
    vis = bytearray(w * h)
    for y in range(h):
        for x in range(w):
            idx = y * w + x
            if vis[idx] or px[x, y][3] <= 12:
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
                        if not vis[nidx] and px[nx, ny][3] > 12:
                            vis[nidx] = 1
                            q.append((nx, ny))
            if len(comp) < min_area:
                for cx, cy in comp:
                    px[cx, cy] = (0, 0, 0, 0)
    return out


def matte_magenta(path: Path) -> Image.Image:
    src = Image.open(path).convert("RGBA")
    w, h = src.size
    px = src.load()
    bg_mask = bytearray(w * h)

    def mag_dom(r: int, g: int, b: int) -> int:
        return min(r, b) - g

    q: deque[tuple[int, int]] = deque()
    for sx, sy in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        bg_mask[sy * w + sx] = 1
        q.append((sx, sy))

    # Also seed enclosed magenta loops (area >= 40) inside arch
    vis = bytearray(w * h)
    for y in range(h):
        for x in range(w):
            idx = y * w + x
            if vis[idx] or bg_mask[idx]:
                continue
            r, g, b, _ = px[x, y]
            if mag_dom(r, g, b) > 40:
                cq = deque([(x, y)])
                vis[idx] = 1
                comp = []
                while cq:
                    cx, cy = cq.popleft()
                    comp.append((cx, cy))
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        nx, ny = cx + dx, cy + dy
                        if 0 <= nx < w and 0 <= ny < h:
                            nidx = ny * w + nx
                            if not vis[nidx]:
                                rr, gg, bb, _ = px[nx, ny]
                                if mag_dom(rr, gg, bb) > 20:
                                    vis[nidx] = 1
                                    cq.append((nx, ny))
                if len(comp) >= 40:
                    for cx, cy in comp:
                        bg_mask[cy * w + cx] = 1

    while q:
        cx, cy = q.popleft()
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = cx + dx, cy + dy
            if 0 <= nx < w and 0 <= ny < h:
                nidx = ny * w + nx
                if not bg_mask[nidx]:
                    r, g, b, _ = px[nx, ny]
                    if mag_dom(r, g, b) > 16:
                        bg_mask[nidx] = 1
                        q.append((nx, ny))

    for y in range(h):
        for x in range(w):
            idx = y * w + x
            r, g, b, _ = px[x, y]
            dom = mag_dom(r, g, b)
            if bg_mask[idx]:
                has_fg = any(
                    0 <= x + dx < w and 0 <= y + dy < h and not bg_mask[(y + dy) * w + (x + dx)]
                    for dx in (-2, -1, 0, 1, 2) for dy in (-2, -1, 0, 1, 2)
                )
                if has_fg and dom < 110:
                    a = max(0, min(255, round(255 * (1.0 - dom / 110.0))))
                    # Remove magenta bounce: lower minor channel toward natural warm shadow/highlight
                    nr = max(0, min(255, round(r - dom * 0.65)))
                    nb = max(0, min(255, round(b - dom * 0.65)))
                    px[x, y] = (nr, g, nb, a)
                else:
                    px[x, y] = (0, 0, 0, 0)
            else:
                has_bg = any(
                    0 <= x + dx < w and 0 <= y + dy < h and bg_mask[(y + dy) * w + (x + dx)]
                    for dx in (-2, -1, 0, 1, 2) for dy in (-2, -1, 0, 1, 2)
                )
                if has_bg and dom > 0:
                    # Subtle magenta despill on immediate border pixels
                    nr = max(0, min(255, r - round(dom * 0.5)))
                    nb = max(0, min(255, b - round(dom * 0.5)))
                    px[x, y] = (nr, g, nb, 255)
    return keep_main_components(src)


def matte_white_with_holes(path: Path, protected_rect: tuple[int, int, int, int] | None = None) -> Image.Image:
    src = Image.open(path).convert("RGBA")
    w, h = src.size
    px = src.load()
    bg_mask = bytearray(w * h)

    def whiteness(r: int, g: int, b: int) -> float:
        mn = min(r, g, b)
        mx = max(r, g, b)
        return mn - (mx - mn) * 1.4

    # 1. Edge-seeded flood-fill for outer background
    q: deque[tuple[int, int]] = deque()
    for sx, sy in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        bg_mask[sy * w + sx] = 1
        q.append((sx, sy))

    while q:
        cx, cy = q.popleft()
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = cx + dx, cy + dy
            if 0 <= nx < w and 0 <= ny < h:
                nidx = ny * w + nx
                if not bg_mask[nidx]:
                    r, g, b, _ = px[nx, ny]
                    if whiteness(r, g, b) > 205:
                        bg_mask[nidx] = 1
                        q.append((nx, ny))

    # 2. Detect enclosed white handle/cage holes (area >= 75, strictly outside protected dial/screen rect)
    vis = bytearray(w * h)
    for y in range(h):
        for x in range(w):
            idx = y * w + x
            if vis[idx] or bg_mask[idx]:
                continue
            r, g, b, _ = px[x, y]
            if whiteness(r, g, b) > 228:
                cq = deque([(x, y)])
                vis[idx] = 1
                comp = []
                in_prot = False
                while cq:
                    cx, cy = cq.popleft()
                    comp.append((cx, cy))
                    if protected_rect and protected_rect[0] <= cx <= protected_rect[2] and protected_rect[1] <= cy <= protected_rect[3]:
                        in_prot = True
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        nx, ny = cx + dx, cy + dy
                        if 0 <= nx < w and 0 <= ny < h:
                            nidx = ny * w + nx
                            if not vis[nidx] and not bg_mask[nidx]:
                                rr, gg, bb, _ = px[nx, ny]
                                if whiteness(rr, gg, bb) > 218:
                                    vis[nidx] = 1
                                    cq.append((nx, ny))
                if not in_prot and len(comp) >= 75:
                    for cx, cy in comp:
                        bg_mask[cy * w + cx] = 1

    # 3. Soft boundary AA ramp + white un-premultiply so dark themes never show chalky rims
    for y in range(h):
        for x in range(w):
            idx = y * w + x
            r, g, b, _ = px[x, y]
            if bg_mask[idx]:
                has_fg = any(
                    0 <= x + dx < w and 0 <= y + dy < h and not bg_mask[(y + dy) * w + (x + dx)]
                    for dx in (-2, -1, 0, 1, 2) for dy in (-2, -1, 0, 1, 2)
                )
                w_val = whiteness(r, g, b)
                if has_fg and w_val < 245:
                    a = max(0, min(255, round(255 * (245.0 - w_val) / 55.0)))
                    af = max(0.25, a / 255.0)
                    nr = max(0, min(255, round((r - 255.0 * (1.0 - af)) / af)))
                    ng = max(0, min(255, round((g - 255.0 * (1.0 - af)) / af)))
                    nb = max(0, min(255, round((b - 255.0 * (1.0 - af)) / af)))
                    px[x, y] = (nr, ng, nb, a)
                else:
                    px[x, y] = (0, 0, 0, 0)
            else:
                has_bg = any(
                    0 <= x + dx < w and 0 <= y + dy < h and bg_mask[(y + dy) * w + (x + dx)]
                    for dx in (-1, 0, 1) for dy in (-1, 0, 1)
                )
                if has_bg and min(r, g, b) > 140:
                    px[x, y] = (max(0, r - 28), max(0, g - 28), max(0, b - 28), 235)
    return keep_main_components(src)


def fit_wreath(im: Image.Image) -> Image.Image:
    bb = im.getchannel("A").getbbox()
    cropped = im.crop(bb)
    cw, ch = cropped.size
    cpx = cropped.load()

    # Measure floral crown width across top 45% of cropped wreath
    top_y_lim = round(ch * 0.45)
    crown_xs = [x for y in range(top_y_lim) for x in range(cw) if cpx[x, y][3] > 180]
    lx, rx = min(crown_xs), max(crown_xs)
    crown_w = rx - lx
    crown_cx = (lx + rx) * 0.5

    # Center of floral arch band on right side (avoids left ribbons)
    right_ys = [
        y for y in range(round(ch * 0.05), round(ch * 0.48))
        for x in range(round(cw * 0.50), round(cw * 0.85))
        if cpx[x, y][3] > 180
    ]
    crown_cy = (min(right_ys) + max(right_ys)) * 0.5

    target_w = 268.0
    scale = target_w / crown_w
    nw, nh = round(cw * scale), round(ch * scale)
    scaled = cropped.resize((nw, nh), Image.LANCZOS)

    canvas = Image.new("RGBA", (830, 832), (0, 0, 0, 0))
    px_off = round(416.0 - crown_cx * scale)
    # Seat floral crown naturally along the lower dome/hatband (y ~ 244) so it hugs the brim shoulder cleanly
    py_off = round(244.0 - crown_cy * scale)
    canvas.alpha_composite(scaled, (px_off, py_off))
    return canvas


def fit_ground_prop(im: Image.Image, target_w: float, x_right: int, y_floor: int) -> Image.Image:
    bb = im.getchannel("A").getbbox()
    cropped = im.crop(bb)
    cw, ch = cropped.size
    scale = target_w / cw
    nw, nh = round(cw * scale), round(ch * scale)
    scaled = cropped.resize((nw, nh), Image.LANCZOS)
    canvas = Image.new("RGBA", (830, 832), (0, 0, 0, 0))
    canvas.alpha_composite(scaled, (x_right - nw, y_floor - nh))
    return canvas


def main() -> None:
    wreath_raw = matte_magenta(BRAIN_DIR / "wreath_raw_1797081299271.jpg")
    # Protect station LCD/socket face (y=360..840) and generator voltmeter face (x=640..760, y=400..540)
    station_raw = matte_white_with_holes(BRAIN_DIR / "station_raw_1797081276166.jpg", protected_rect=(180, 360, 740, 860))
    generator_raw = matte_white_with_holes(BRAIN_DIR / "generator_raw_v2_1797081310960.jpg", protected_rect=(640, 400, 760, 540))

    wreath = fit_wreath(wreath_raw)
    station = fit_ground_prop(station_raw, target_w=234.0, x_right=282, y_floor=758)
    generator = fit_ground_prop(generator_raw, target_w=232.0, x_right=286, y_floor=762)

    OUT_RES.mkdir(parents=True, exist_ok=True)
    wreath.save(OUT_RES / "mascot_item_wreath.webp", "WEBP", quality=95, method=6)
    station.save(OUT_RES / "mascot_item_station.webp", "WEBP", quality=95, method=6)
    generator.save(OUT_RES / "mascot_item_generator.webp", "WEBP", quality=95, method=6)

    print("Saved WREATH, STATION, GENERATOR:")
    print("  wreath bbox:", wreath.getchannel("A").getbbox())
    print("  station bbox:", station.getchannel("A").getbbox())
    print("  generator bbox:", generator.getchannel("A").getbbox())

    # Build visual audit contact sheet: light, dark, and worn on Lantern
    rig = json.load(open(REPO_ROOT / "app" / "src" / "play" / "res" / "raw" / "mascot_rig.json"))
    lantern = Image.new("RGBA", (830, 832), (0, 0, 0, 0))
    for pid in ("foot_l", "foot_r", "glass_lit", "base", "cap", "handle"):
        pr = rig["parts"][pid]["rect"]
        lantern.alpha_composite(Image.open(OUT_RES / f"mascot_part_{pid}.webp").convert("RGBA"), (pr[0], pr[1]))

    W, H = 360, 360
    sheet = Image.new("RGBA", (W * 3, H * 3), (24, 30, 42, 255))
    for col, (name, item_im, is_cap) in enumerate([
        ("WREATH", wreath, True),
        ("STATION", station, False),
        ("GENERATOR", generator, False),
    ]):
        b = item_im.getchannel("A").getbbox()
        crop = item_im.crop((max(0, b[0] - 8), max(0, b[1] - 8), min(830, b[2] + 8), min(832, b[3] + 8)))
        crop.thumbnail((W - 24, H - 24), Image.LANCZOS)
        ox, oy = (W - crop.width) // 2, (H - crop.height) // 2
        t0 = Image.new("RGBA", (W, H), (235, 240, 232, 255))
        t0.alpha_composite(crop, (ox, oy))
        sheet.paste(t0, (col * W, 0))
        t1 = Image.new("RGBA", (W, H), (28, 34, 48, 255))
        t1.alpha_composite(crop, (ox, oy))
        sheet.paste(t1, (col * W, H))

        comp = Image.new("RGBA", (830, 832), (0, 0, 0, 0))
        if is_cap:
            comp.alpha_composite(lantern)
            comp.alpha_composite(item_im)
        else:
            comp.alpha_composite(item_im)
            comp.alpha_composite(lantern)
        lc = comp.crop((30, 120, 620, 790))
        lc.thumbnail((W - 16, H - 16), Image.LANCZOS)
        t2 = Image.new("RGBA", (W, H), (215, 238, 216, 255))
        t2.alpha_composite(lc, ((W - lc.width) // 2, (H - lc.height) // 2))
        sheet.paste(t2, (col * W, H * 2))

    AUDIT_PATH.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(AUDIT_PATH)
    print(f"Saved audit sheet to {AUDIT_PATH}")


if __name__ == "__main__":
    main()
