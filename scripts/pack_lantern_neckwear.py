"""Extract clean matte RGBA from isolated 3D neckwear renders and align onto Lantern (830x832)."""

from __future__ import annotations

from collections import deque
from pathlib import Path
from PIL import Image

REPO_ROOT = Path(__file__).resolve().parent.parent
BRAIN_DIR = Path(r"C:\Users\decadance\.gemini\antigravity\brain\70b2aedd-5ff4-434a-a5ab-a288b897517f")
OUT_RES = REPO_ROOT / "app" / "src" / "play" / "res" / "drawable-nodpi"
AUDIT_PATH = BRAIN_DIR / "scratch" / "neckwear_new_audit.png"


def keep_main_components(im: Image.Image, min_area: int = 300) -> Image.Image:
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


def matte_chroma_green(path: Path) -> Image.Image:
    src = Image.open(path).convert("RGBA")
    w, h = src.size
    px = src.load()
    bg_mask = bytearray(w * h)

    # Corner-seeded BFS through green-dominant pixels
    def green_dom(r: int, g: int, b: int) -> int:
        return g - max(r, b)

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
                    if green_dom(r, g, b) > 14:
                        bg_mask[nidx] = 1
                        q.append((nx, ny))

    # Build smooth boundary alpha + despill green spill in border pixels
    for y in range(h):
        for x in range(w):
            idx = y * w + x
            r, g, b, _ = px[x, y]
            dom = green_dom(r, g, b)
            if bg_mask[idx]:
                # Keep soft anti-aliased fringe where green dominance drops near edge
                has_fg_nbr = any(
                    0 <= x + dx < w and 0 <= y + dy < h and not bg_mask[(y + dy) * w + (x + dx)]
                    for dx in (-2, -1, 0, 1, 2) for dy in (-2, -1, 0, 1, 2)
                )
                if has_fg_nbr and dom < 95:
                    a = max(0, min(255, round(255 * (1.0 - dom / 95.0))))
                    # Unmix chroma green (1, 175, 61) -> keep clean despill RGB
                    ng = min(g, max(r, b))
                    px[x, y] = (r, ng, b, a)
                else:
                    px[x, y] = (0, 0, 0, 0)
            else:
                # Interior foreground pixel: despill minor chroma bounce on border 3px
                if dom > 0:
                    px[x, y] = (r, min(g, max(r, b) + 2), b, 255)
    return keep_main_components(src)


def matte_white_bg(path: Path) -> Image.Image:
    src = Image.open(path).convert("RGBA")
    w, h = src.size
    px = src.load()
    bg_mask = bytearray(w * h)

    def whiteness(r: int, g: int, b: int) -> float:
        mn = min(r, g, b)
        mx = max(r, g, b)
        return mn - (mx - mn) * 1.4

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

    for y in range(h):
        for x in range(w):
            idx = y * w + x
            r, g, b, _ = px[x, y]
            if bg_mask[idx]:
                # Keep soft fringe next to saturated blue/yellow yarn
                has_fg_nbr = any(
                    0 <= x + dx < w and 0 <= y + dy < h and not bg_mask[(y + dy) * w + (x + dx)]
                    for dx in (-2, -1, 0, 1, 2) for dy in (-2, -1, 0, 1, 2)
                )
                sat = max(r, g, b) - min(r, g, b)
                if has_fg_nbr and sat > 10:
                    a = max(0, min(255, round(255 * min(1.0, sat / 65.0))))
                    af = max(0.2, a / 255.0)
                    # Un-premultiply white halo -> pure yarn color
                    nr = max(0, min(255, round((r - 255.0 * (1.0 - af)) / af)))
                    ng = max(0, min(255, round((g - 255.0 * (1.0 - af)) / af)))
                    nb = max(0, min(255, round((b - 255.0 * (1.0 - af)) / af)))
                    px[x, y] = (nr, ng, nb, a)
                else:
                    px[x, y] = (0, 0, 0, 0)
            else:
                # De-white outer 2px border pixels right next to background
                has_bg_nbr = any(
                    0 <= x + dx < w and 0 <= y + dy < h and bg_mask[(y + dy) * w + (x + dx)]
                    for dx in (-1, 0, 1) for dy in (-1, 0, 1)
                )
                if has_bg_nbr:
                    mn = min(r, g, b)
                    if mn > 160:
                        px[x, y] = (max(0, r - 22), max(0, g - 22), max(0, b - 22), 235)
    return keep_main_components(src)


def measure_collar_and_fit(
    im: Image.Image,
    target_wrap_w: float,
    target_cx: float,
    target_collar_y: float,
    collar_band_top_frac: float = 0.05,
    collar_band_bot_frac: float = 0.50,
    trim_top_cut_frac: float = 0.0,
) -> Image.Image:
    """Measure front collar wrap width, softly round upper cuffs to avoid flat cuts, and fit onto 830x832."""
    bb = im.getchannel("A").getbbox()
    if bb is None:
        raise ValueError("Empty alpha after matte extraction")
    cropped = im.crop(bb)
    cw, ch = cropped.size

    # Trim inward-curving back horns with a soft arched/diagonal wrap-around curve (no flat horizontal line)
    if trim_top_cut_frac > 0.0:
        base_cut = ch * trim_top_cut_frac
        mid_x = cw * 0.52
        cpx = cropped.load()
        for y in range(round(base_cut + ch * 0.14)):
            for x in range(cw):
                r, g, b, a = cpx[x, y]
                if a <= 0:
                    continue
                # Arch lower at center/back, tapering softly upward slightly toward outer edges so the fold looks rounded
                nx = abs(x - mid_x) / (cw * 0.48)
                cut_y = base_cut - (cw * 0.035) * min(1.0, nx * nx) + (18.0 * max(0.0, nx - 0.72) ** 2 * 12.0)
                if y < cut_y:
                    cpx[x, y] = (0, 0, 0, 0)
                elif y < cut_y + 12.0:
                    f = (y - cut_y) / 12.0
                    cpx[x, y] = (r, g, b, round(a * f))
        bb2 = cropped.getchannel("A").getbbox()
        if bb2:
            cropped = cropped.crop(bb2)
            cw, ch = cropped.size

    # Measure front collar band width (excluding any tail sticking slightly lower)
    cpx = cropped.load()
    y0 = round(ch * collar_band_top_frac)
    y1 = round(ch * collar_band_bot_frac)
    wrap_xs = [x for y in range(y0, y1) for x in range(cw) if cpx[x, y][3] > 180]
    lx = min(wrap_xs)
    rx = max(wrap_xs)
    wrap_w = max(1, rx - lx)
    collar_cx = (lx + rx) * 0.5

    # Estimate collar vertical front-center using right half (unaffected by left hanging tail)
    right_ys = [
        y for y in range(round(ch * 0.10), round(ch * 0.85))
        for x in range(round(cw * 0.55), round(cw * 0.72))
        if cpx[x, y][3] > 180
    ]
    collar_cy = (min(right_ys) + max(right_ys)) * 0.5 if right_ys else ch * 0.45

    scale = target_wrap_w / wrap_w
    nw = max(1, round(cw * scale))
    nh = max(1, round(ch * scale))
    scaled = cropped.resize((nw, nh), Image.LANCZOS)

    canvas = Image.new("RGBA", (830, 832), (0, 0, 0, 0))
    px_off = round(target_cx - collar_cx * scale)
    py_off = round(target_collar_y - collar_cy * scale)
    canvas.alpha_composite(scaled, (px_off, py_off))
    return canvas


def main() -> None:
    scarf_raw = matte_chroma_green(BRAIN_DIR / "scarf_raw_v2_1797080680077.jpg")
    flag_raw = matte_white_bg(BRAIN_DIR / "flag_scarf_raw_1797080660548.jpg")
    vyshyv_raw = matte_chroma_green(BRAIN_DIR / "vyshyvanka_raw_final_1797080692285.jpg")

    scarf = measure_collar_and_fit(
        scarf_raw,
        target_wrap_w=254.0,
        target_cx=416.0,
        target_collar_y=592.0,
        trim_top_cut_frac=0.14,
    )
    flag_scarf = measure_collar_and_fit(
        flag_raw,
        target_wrap_w=256.0,
        target_cx=416.0,
        target_collar_y=596.0,
        trim_top_cut_frac=0.13,
    )
    vyshyvanka = measure_collar_and_fit(
        vyshyv_raw,
        target_wrap_w=244.0,
        target_cx=416.0,
        target_collar_y=606.0,
        collar_band_top_frac=0.18,
        collar_band_bot_frac=0.58,
        trim_top_cut_frac=0.0,
    )

    OUT_RES.mkdir(parents=True, exist_ok=True)
    scarf.save(OUT_RES / "mascot_item_scarf.webp", "WEBP", quality=95, method=6)
    flag_scarf.save(OUT_RES / "mascot_item_flag_scarf.webp", "WEBP", quality=95, method=6)
    vyshyvanka.save(OUT_RES / "mascot_item_vyshyvanka.webp", "WEBP", quality=95, method=6)
    print("Saved all 3 regenerated neckwear WebPs:")
    print("  scarf bbox:", scarf.getchannel("A").getbbox())
    print("  flag_scarf bbox:", flag_scarf.getchannel("A").getbbox())
    print("  vyshyvanka bbox:", vyshyvanka.getchannel("A").getbbox())

    # Build visual audit contact sheet: isolated light, isolated dark, and fitted on Lantern!
    import json
    rig = json.load(open(REPO_ROOT / "app" / "src" / "play" / "res" / "raw" / "mascot_rig.json"))
    lantern_base = Image.new("RGBA", (830, 832), (0, 0, 0, 0))
    for pid in ("foot_l", "foot_r", "glass_lit", "base", "cap", "handle"):
        pr = rig["parts"][pid]["rect"]
        part_im = Image.open(OUT_RES / f"mascot_part_{pid}.webp").convert("RGBA")
        lantern_base.alpha_composite(part_im, (pr[0], pr[1]))

    W, H = 360, 360
    items = [("SCARF", scarf), ("FLAG_SCARF", flag_scarf), ("VYSHYVANKA", vyshyvanka)]
    sheet = Image.new("RGBA", (W * 3, H * 3), (24, 30, 42, 255))
    for col, (name, item_im) in enumerate(items):
        # Row 0: isolated light grey
        crop = item_im.crop((210, 520, 620, 800))
        crop.thumbnail((W - 24, H - 24), Image.LANCZOS)
        ox, oy = (W - crop.width) // 2, (H - crop.height) // 2
        t0 = Image.new("RGBA", (W, H), (235, 240, 232, 255))
        t0.alpha_composite(crop, (ox, oy))
        sheet.paste(t0, (col * W, 0))
        # Row 1: isolated dark navy
        t1 = Image.new("RGBA", (W, H), (28, 34, 48, 255))
        t1.alpha_composite(crop, (ox, oy))
        sheet.paste(t1, (col * W, H))
        # Row 2: fitted onto Lantern body
        comp = lantern_base.copy()
        comp.alpha_composite(item_im)
        lc = comp.crop((185, 130, 645, 790))
        lc.thumbnail((W - 16, H - 16), Image.LANCZOS)
        t2 = Image.new("RGBA", (W, H), (215, 238, 216, 255))
        t2.alpha_composite(lc, ((W - lc.width) // 2, (H - lc.height) // 2))
        sheet.paste(t2, (col * W, H * 2))

    AUDIT_PATH.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(AUDIT_PATH)
    print(f"Saved audit sheet to {AUDIT_PATH}")


if __name__ == "__main__":
    main()
