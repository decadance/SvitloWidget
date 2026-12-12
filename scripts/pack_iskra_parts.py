"""Pack and clean Iskra's 1024x1024 layered PNGs into tight-cropped nodpi WebPs and iskra_rig.json."""

from __future__ import annotations

import json
import os
from collections import deque
from pathlib import Path
from PIL import Image

REPO_ROOT = Path(__file__).resolve().parent.parent
SRC_ROOT = Path(r"D:\dev\svitlograf\shots\v2\iskra")
OUT_DRAWABLE = REPO_ROOT / "app" / "src" / "play" / "res" / "drawable-nodpi"
OUT_RAW = REPO_ROOT / "app" / "src" / "play" / "res" / "raw" / "iskra_rig.json"

PAD = 4


def clean_small_components(im: Image.Image, min_area: int) -> Image.Image:
    im = im.copy()
    w, h = im.size
    px = im.load()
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
    return im


def clean_mug(cut_src_path: Path, hair_l: Image.Image) -> Image.Image:
    """Slice left bent arm + solid cream mug directly from 2048x2048 prop_mug_cut.png (zero holes)."""
    cut = Image.open(cut_src_path).convert("RGBA").resize((1024, 1024), Image.LANCZOS)
    cpx = cut.load()
    hpx = hair_l.load()
    out = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
    opx = out.load()

    # Trace right outline of the mug (x=462..488, y=397..471)
    right_edges: dict[int, int] = {}
    for y in range(398, 471):
        dark = [
            x for x in range(464, 488)
            if (cpx[x, y][0] + cpx[x, y][1] + cpx[x, y][2]) < 430 and cpx[x, y][2] < 135
        ]
        if dark:
            right_edges[y] = max(dark)
    known_ys = sorted(right_edges)
    for y in range(398, 471):
        if y not in right_edges and known_ys:
            below = [ky for ky in known_ys if ky < y]
            above = [ky for ky in known_ys if ky > y]
            if below and above:
                y0, y1 = below[-1], above[0]
                t = (y - y0) / (y1 - y0)
                right_edges[y] = round(right_edges[y0] + t * (right_edges[y1] - right_edges[y0]))
            elif below:
                right_edges[y] = right_edges[below[-1]]
            else:
                right_edges[y] = right_edges[above[0]]

    def seam_x(y: int) -> float:
        if y <= 325:
            return 444.0
        if y <= 365:
            return 444.0 - (y - 325) / 40.0 * 4.0
        if y <= 430:
            return 440.0 - (y - 365) / 65.0 * 6.0
        if y <= 495:
            return 434.0 - (y - 430) / 65.0 * 14.0
        return 420.0

    for y in range(288, 508):
        sx = seam_x(y)
        mug_rx = right_edges.get(y)
        max_x = int(round(max(sx, (mug_rx + 1) if mug_rx is not None else 0)))
        for x in range(280, min(1024, max_x + 1)):
            r, g, b, a = cpx[x, y]
            if a <= 8:
                continue
            # Exclude pigtail hair overlap above shoulder
            if y < 326 and (x >= 382 or hpx[x, y][3] > 20):
                continue
            # Bottom mug oval trim
            if y >= 470 and x > 416 and (r + g + b) > 520:
                continue
            # Feather along sweater crease when not inside the mug body
            if mug_rx is None and x > sx - 4:
                factor = max(0.0, min(1.0, (sx - x) / 4.0))
                a = round(a * factor)
            elif mug_rx is not None and x > mug_rx:
                a = min(a, 160)
            if a > 8:
                opx[x, y] = (r, g, b, a)
    return out


def extract_left_arm_from_cut(cut_src_path: Path, hair_l: Image.Image, strip_flame: bool = False) -> Image.Image:
    """Slice bent left arm + held prop cleanly from aligned 2048x2048 *_cut.png (zero holes)."""
    cut = Image.open(cut_src_path).convert("RGBA").resize((1024, 1024), Image.LANCZOS)
    cpx = cut.load()
    hpx = hair_l.load()
    out = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
    opx = out.load()

    def seam_x(y: int) -> float:
        if y <= 325:
            return 444.0
        if y <= 365:
            return 444.0 - (y - 325) / 40.0 * 4.0
        if y <= 430:
            return 440.0 - (y - 365) / 65.0 * 6.0
        if y <= 495:
            return 434.0 - (y - 430) / 65.0 * 14.0
        return 420.0

    for y in range(282, 506):
        sx = seam_x(y)
        max_x = int(round(sx))
        for x in range(275, min(1024, max_x + 1)):
            if strip_flame and y < 322 and 304 <= x <= 328:
                continue
            r, g, b, a = cpx[x, y]
            if a <= 8:
                continue
            # Exclude pigtail hair tips sitting above the left shoulder
            if y < 326 and (x >= 382 or hpx[x, y][3] > 20):
                continue
            if x > sx - 4:
                factor = max(0.0, min(1.0, (sx - x) / 4.0))
                a = round(a * factor)
            if a > 8:
                opx[x, y] = (r, g, b, a)
    return out


def clean_glasses(im: Image.Image) -> Image.Image:
    """Keep circular gold frames crisp and clear stray eyelash/skin fragments inside lenses."""
    out = clean_small_components(im, min_area=150)
    px = out.load()
    for y in range(160, 235):
        for x in range(440, 575):
            r, g, b, a = px[x, y]
            if a <= 16:
                continue
            dl = ((x - 470.5) ** 2 + (y - 201.5) ** 2) ** 0.5
            dr = ((x - 539.5) ** 2 + (y - 195.0) ** 2) ** 0.5
            if dl < 21.5 or dr < 21.5:
                px[x, y] = (0, 0, 0, 0)
    return out


def fill_bang_holes(hair: Image.Image, hair_front: Image.Image) -> Image.Image:
    """Fill eyebrow-shaped holes punched into waves/braid bangs using matching blonde pixels from hair_front."""
    out = hair.copy()
    hpx = out.load()
    fpx = hair_front.load()
    for y in range(146, 177):
        for x in range(442, 566):
            r, g, b, a = hpx[x, y]
            fr, fg, fb, fa = fpx[x, y]
            if fa > 24 and a < 245:
                # Composite hair under existing anti-aliased fringe so bangs stay seamless
                inv = 1.0 - a / 255.0
                na = min(255, round(a + fa * inv))
                if na > 0:
                    nr = round((r * (a / 255.0) + fr * (fa / 255.0) * inv) / (na / 255.0))
                    ng = round((g * (a / 255.0) + fg * (fa / 255.0) * inv) / (na / 255.0))
                    nb = round((b * (a / 255.0) + fb * (fa / 255.0) * inv) / (na / 255.0))
                    hpx[x, y] = (nr, ng, nb, na)
    return out


def clean_scarf(im: Image.Image) -> Image.Image:
    """Remove top-left white hair whiskers and hanging-tail navy sweater nibs cleanly."""
    out = clean_small_components(im, min_area=150)
    w, h = out.size
    px = out.load()

    # Clear pale/white hair-lock fills inside top-left region
    for y in range(228, 294):
        for x in range(420, 476):
            r, g, b, a = px[x, y]
            if a > 0 and r > 210 and g > 202 and b > 192:
                px[x, y] = (0, 0, 0, 0)

    # Multi-source BFS distance (in px) from genuine warm golden-knit pixels
    gold_dist = [999] * (w * h)
    q: deque[tuple[int, int]] = deque()
    for y in range(225, 320):
        for x in range(420, 520):
            r, g, b, a = px[x, y]
            if a > 120 and r > 165 and g > 110 and (r - b) > 45:
                gold_dist[y * w + x] = 0
                q.append((x, y))
    while q:
        cx, cy = q.popleft()
        nd = gold_dist[cy * w + cx] + 1
        if nd > 6:
            continue
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = cx + dx, cy + dy
            if 418 <= nx < 520 and 225 <= ny < 320 and gold_dist[ny * w + nx] > nd:
                gold_dist[ny * w + nx] = nd
                q.append((nx, ny))

    # Erase remaining thin top-left hair lock tip above collar fold (x<462, y<263)
    for y in range(228, 264):
        for x in range(420, 463):
            px[x, y] = (0, 0, 0, 0)

    # Erase brown hair-whisker strokes more than 4px outside the golden scarf knit
    for y in range(228, 296):
        for x in range(420, 476):
            if px[x, y][3] > 0 and gold_dist[y * w + x] > 4:
                px[x, y] = (0, 0, 0, 0)

    # Trim dark-navy sweater-stripe nibs protruding outside the hanging vertical scarf tail
    for y in range(340, 450):
        gold_xs = [x for x in range(480, 566) if px[x, y][3] > 120 and px[x, y][0] > 165 and (px[x, y][0] - px[x, y][2]) > 40]
        if not gold_xs:
            continue
        lx = min(gold_xs) - 3
        rx = max(gold_xs) + 3
        for x in range(475, 575):
            r, g, b, a = px[x, y]
            if a > 0 and (x < lx or x > rx):
                px[x, y] = (0, 0, 0, 0)

    return clean_small_components(out, min_area=150)


def clean_outfit_neck(outfit: Image.Image, base_body: Image.Image) -> Image.Image:
    """Strip the stray smiling mouth/chin fragment (y < 262) and restore clean base neck skin."""
    out = outfit.copy()
    opx = out.load()
    bpx = base_body.load()
    for y in range(0, 263):
        for x in range(1024):
            if 486 <= x <= 544 and y >= 238 and bpx[x, y][3] > 20:
                opx[x, y] = bpx[x, y]
            else:
                opx[x, y] = (0, 0, 0, 0)
    return out


def clean_candle_solo(candle: Image.Image) -> Image.Image:
    """Slice standalone candlestick without hand or cream sleeve (for custom-sleeve outfits)."""
    solo = candle.copy()
    spx = solo.load()
    for y in range(322, 430):
        for x in range(327, 450):
            spx[x, y] = (0, 0, 0, 0)
    cx = 315.5
    for y in range(378, 426):
        for x in range(316, 351):
            mx = int(round(2 * cx - x))
            if 280 <= mx <= 315:
                r, g, b, a = spx[mx, y]
                if a > 20:
                    spx[x, y] = (r, g, b, a)
    for y in range(425, 505):
        for x in range(280, 450):
            spx[x, y] = (0, 0, 0, 0)
    return solo


def find_pin_centroid(im: Image.Image, search_rect: tuple[int, int, int, int]) -> list[float]:
    px = im.load()
    x0, y0, x1, y1 = search_rect
    sx = sy = cnt = 0
    for y in range(y0, y1):
        for x in range(x0, x1):
            r, g, b, a = px[x, y]
            # Bright warm yellow-gold star pin pixels
            if a > 120 and r > 215 and g > 175 and b < 140:
                sx += x
                sy += y
                cnt += 1
    if cnt == 0:
        return [(x0 + x1) * 0.5, (y0 + y1) * 0.5]
    return [round(sx / cnt, 1), round(sy / cnt, 1)]


def save_tight(im: Image.Image, name: str) -> list[int]:
    bbox = im.getchannel("A").getbbox()
    if bbox is None:
        raise ValueError(f"Empty alpha bbox for {name}")
    l = max(0, bbox[0] - PAD)
    t = max(0, bbox[1] - PAD)
    r = min(1024, bbox[2] + PAD)
    b = min(1024, bbox[3] + PAD)
    cropped = im.crop((l, t, r, b))
    out_path = OUT_DRAWABLE / f"iskra_{name}.webp"
    cropped.save(out_path, "WEBP", quality=94, method=6)
    return [l, t, r - l, b - t]


def main() -> None:
    OUT_DRAWABLE.mkdir(parents=True, exist_ok=True)
    OUT_RAW.parent.mkdir(parents=True, exist_ok=True)

    def load_base(n: str) -> Image.Image:
        return Image.open(SRC_ROOT / "layers" / f"iskra_{n}.png").convert("RGBA")

    def load_wardrobe(n: str) -> Image.Image:
        return Image.open(SRC_ROOT / "wardrobe" / "layers" / f"iskra_{n}.png").convert("RGBA")

    body_im = load_base("body")
    hair_l_im = load_base("hair_tail_l")
    hair_front_im = load_base("hair_front")
    anorak_im = clean_outfit_neck(load_wardrobe("outfit_anorak"), body_im)
    vyshyvanka_im = clean_outfit_neck(load_wardrobe("outfit_vyshyvanka"), body_im)
    glasses_im = clean_glasses(load_wardrobe("acc_glasses"))
    scarf_im = clean_scarf(load_wardrobe("acc_scarf"))
    prop_candle_im = extract_left_arm_from_cut(SRC_ROOT / "wardrobe" / "src" / "prop_candle_cut.png", hair_l_im, strip_flame=True)
    candle_solo_im = clean_candle_solo(prop_candle_im)
    prop_phone_im = extract_left_arm_from_cut(SRC_ROOT / "wardrobe" / "src" / "prop_phone_cut.png", hair_l_im, strip_flame=False)
    prop_mug_im = clean_mug(SRC_ROOT / "wardrobe" / "src" / "prop_mug_cut.png", hair_l_im)

    waves_im = fill_bang_holes(load_wardrobe("hair_waves"), hair_front_im)
    braid_im = fill_bang_holes(load_wardrobe("hair_braid"), hair_front_im)
    pin_im = load_base("iconic_pin")

    # Verify zero interior transparent holes on prop arms composited over body
    for pname, pim, src_cut in [
        ("prop_candle", prop_candle_im, "prop_candle_cut.png"),
        ("prop_phone", prop_phone_im, "prop_phone_cut.png"),
        ("prop_mug", prop_mug_im, "prop_mug_cut.png"),
    ]:
        cut_chk = Image.open(SRC_ROOT / "wardrobe" / "src" / src_cut).convert("RGBA").resize((1024, 1024), Image.LANCZOS)
        comp_chk = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
        comp_chk.alpha_composite(body_im)
        comp_chk.alpha_composite(pim)
        c1, c2 = cut_chk.load(), comp_chk.load()
        miss = sum(1 for y in range(326, 505) for x in range(275, 486) if c1[x, y][3] > 200 and c2[x, y][3] < 120)
        print(f"Hole check {pname} + body: missing_px={miss}")
        assert miss < 40, f"{pname} still has {miss} holes!"

    images: dict[str, Image.Image] = {
        "hair_tail_l": hair_l_im,
        "hair_tail_r": load_base("hair_tail_r"),
        "arm_l": load_base("arm_l"),
        "body": body_im,
        "head_base": load_base("head_base"),
        "arm_r": load_base("arm_r"),
        "hair_front": hair_front_im,
        "iconic_pin": pin_im,
        "hair_waves": waves_im,
        "hair_braid": braid_im,
        "outfit_anorak": anorak_im,
        "outfit_vyshyvanka": vyshyvanka_im,
        "acc_headphones": load_wardrobe("acc_headphones"),
        "acc_scarf": scarf_im,
        "acc_glasses": glasses_im,
        "prop_candle": prop_candle_im,
        "candle_solo": candle_solo_im,
        "prop_phone": prop_phone_im,
        "prop_mug": prop_mug_im,
    }

    part_meta = {
        "hair_tail_l":       {"pivot": [428, 100], "parent": "head", "zOrder": 35, "meshCols": 4, "meshRows": 8, "deformMode": "HAIR_TAIL_SWAY"},
        "hair_tail_r":       {"pivot": [618, 94],  "parent": "head", "zOrder": 35, "meshCols": 4, "meshRows": 8, "deformMode": "HAIR_TAIL_SWAY"},
        "arm_l":             {"pivot": [426, 336], "parent": "body", "zOrder": 25, "meshCols": 4, "meshRows": 6, "deformMode": "ARM_SWAY_L"},
        "body":              {"pivot": [512, 975], "parent": "body", "zOrder": 30, "meshCols": 6, "meshRows": 8, "deformMode": "BODY_BREATH"},
        "outfit_anorak":     {"pivot": [512, 975], "parent": "body", "zOrder": 30, "meshCols": 6, "meshRows": 8, "deformMode": "BODY_BREATH"},
        "outfit_vyshyvanka": {"pivot": [512, 975], "parent": "body", "zOrder": 30, "meshCols": 6, "meshRows": 8, "deformMode": "BODY_BREATH"},
        "head_base":         {"pivot": [518, 259], "parent": "head", "zOrder": 40, "meshCols": 6, "meshRows": 6, "deformMode": "HEAD_25D"},
        "arm_r":             {"pivot": [585, 336], "parent": "body", "zOrder": 52, "meshCols": 4, "meshRows": 6, "deformMode": "ARM_SWAY_R"},
        "acc_headphones":    {"pivot": [514, 275], "parent": "body", "zOrder": 54, "meshCols": 4, "meshRows": 4, "deformMode": "ACCESSORY_SWAY"},
        "acc_scarf":         {"pivot": [514, 260], "parent": "body", "zOrder": 55, "meshCols": 4, "meshRows": 6, "deformMode": "ACCESSORY_SWAY"},
        "hair_front":        {"pivot": [518, 130], "parent": "head", "zOrder": 60, "meshCols": 6, "meshRows": 6, "deformMode": "HAIR_FRONT_25D"},
        "hair_waves":        {"pivot": [518, 130], "parent": "head", "zOrder": 60, "meshCols": 6, "meshRows": 8, "deformMode": "HAIR_FRONT_25D"},
        "hair_braid":        {"pivot": [518, 130], "parent": "head", "zOrder": 60, "meshCols": 6, "meshRows": 8, "deformMode": "HAIR_FRONT_25D"},
        "acc_glasses":       {"pivot": [506, 198], "parent": "head", "zOrder": 65, "meshCols": 1, "meshRows": 1, "deformMode": "RIGID"},
        "prop_candle":       {"pivot": [424, 380], "parent": "body", "zOrder": 68, "meshCols": 4, "meshRows": 4, "deformMode": "ARM_SWAY_L"},
        "candle_solo":       {"pivot": [316, 380], "parent": "body", "zOrder": 68, "meshCols": 1, "meshRows": 1, "deformMode": "RIGID"},
        "prop_phone":        {"pivot": [424, 380], "parent": "body", "zOrder": 68, "meshCols": 4, "meshRows": 4, "deformMode": "ARM_SWAY_L"},
        "prop_mug":          {"pivot": [424, 380], "parent": "body", "zOrder": 68, "meshCols": 4, "meshRows": 4, "deformMode": "ARM_SWAY_L"},
        "iconic_pin":        {"pivot": [571, 134], "parent": "head", "zOrder": 75, "meshCols": 1, "meshRows": 1, "deformMode": "RIGID"},
    }

    parts_json = {}
    for pid, im in images.items():
        rect = save_tight(im, pid)
        meta = dict(part_meta[pid])
        meta["rect"] = rect
        parts_json[pid] = meta

    pin_anchors = {
        "default": find_pin_centroid(pin_im, (545, 95, 598, 170)),
        "hair_waves": find_pin_centroid(waves_im, (548, 102, 596, 155)),
        "hair_braid": find_pin_centroid(braid_im, (548, 110, 598, 165)),
    }

    rig_json = {
        "canvas": [1024, 1024],
        "faceAnchor": [508, 204],
        "faceScale": 1.0,
        "headPivot": [518, 259],
        "candleWick": [316, 324],
        "candleSoloWick": [316, 324],
        "pinAnchors": pin_anchors,
        "crops": {
            "full": [260, 48, 764, 1004],
            "waist": [266, 54, 722, 566],
            "face": [375, 58, 650, 312],
        },
        "springs": {
            "headX":      {"periodSec": 0.36, "dampingRatio": 0.68, "gain": 0.9},
            "headY":      {"periodSec": 0.34, "dampingRatio": 0.70, "gain": 0.9},
            "headRot":    {"periodSec": 0.42, "dampingRatio": 0.62, "gain": 1.0},
            "hairFront":  {"periodSec": 0.46, "dampingRatio": 0.54, "gain": 1.05},
            "hairTailL":  {"periodSec": 0.60, "dampingRatio": 0.42, "gain": 1.25},
            "hairTailR":  {"periodSec": 0.64, "dampingRatio": 0.42, "gain": 1.25},
            "armL":       {"periodSec": 0.50, "dampingRatio": 0.56, "gain": 0.95},
            "armR":       {"periodSec": 0.52, "dampingRatio": 0.56, "gain": 0.95},
            "outfitSway": {"periodSec": 0.56, "dampingRatio": 0.48, "gain": 1.1},
        },
        "parts": parts_json,
    }

    OUT_RAW.write_text(json.dumps(rig_json, indent=2) + "\n", encoding="utf-8")
    print(f"Packed {len(parts_json)} Iskra WebP parts to {OUT_DRAWABLE}")
    print(f"Pin anchors: {pin_anchors}")


if __name__ == "__main__":
    main()
