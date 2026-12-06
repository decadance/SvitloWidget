"""Build the Play Store phone screenshots (1080x1920) for uk and en.

Raw shots: shots/raw/<lang>/*.png (1008x2244).
Output:    docs/play/screenshots/<lang>/0N_*.png and shots/preview_uk_en.png.
Renders one HTML page per slide with headless Edge.
"""
import base64, io, os, subprocess, sys, tempfile
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
RAW = os.path.join(ROOT, "shots", "raw")
OUT = os.path.join(ROOT, "docs", "play", "screenshots")
EDGE = r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"
TMP = tempfile.mkdtemp(prefix="svitlo_slides_")
W, H = 1080, 1920
PHONE_W, BEZEL = 780, 14
SCR_W = PHONE_W - 2 * BEZEL
K = SCR_W / 1008  # raw px -> screen px


def clean_status_bar(im):
    """Erase the notification icons between the clock and the right-hand
    system icons by interpolating each row between the two edges."""
    px = im.load()
    x0, x1 = 166, 412
    for y in range(40, 112):
        a, b = px[x0 - 1, y], px[x1 + 1, y]
        for x in range(x0, x1 + 1):
            t = (x - x0) / (x1 - x0)
            px[x, y] = tuple(round(a[i] * (1 - t) + b[i] * t) for i in range(3))
    return im


def patch_upcoming_label(im, light):
    """en home widget still shows the Ukrainian 'Наступні відключення'
    header (app bug); paint the English label the app uses elsewhere."""
    d = ImageDraw.Draw(im)
    bg = im.getpixel((420, 1062))
    d.rectangle((80, 1040, 400, 1086), fill=bg)
    f = ImageFont.truetype(r"C:\Windows\Fonts\seguisb.ttf", 27)
    col = (40, 48, 46) if light else (226, 230, 228)
    d.text((84, 1064), "Upcoming outages", font=f, fill=col, anchor="lm")
    return im


def load(lang, name):
    im = Image.open(os.path.join(RAW, lang, name)).convert("RGB")
    im = clean_status_bar(im)
    if lang == "en" and name in ("01_home_dark.png", "10_home_light.png"):
        im = patch_upcoming_label(im, "light" in name)
    return im


def data_uri(im):
    b = io.BytesIO()
    im.save(b, "PNG")
    return "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()


TEXT = {
    1: dict(uk=("Світлограф", "Світло є чи ні —<br>одразу на екрані",
                "Живий відлік і графік на сьогодні та завтра"),
            en=("Svitlograf", "Power on or off —<br>right on your screen",
                "Live countdown and today's and tomorrow's schedule")),
    2: dict(uk=("Нове в 1.5", "Віджет на <span style='white-space:nowrap'>будь-який</span> смак",
                "Від 1×1 до 4×3: кільце, відлік, пігулка, шкала"),
            en=("New in 1.5", "A widget for every taste",
                "From 1×1 to 4×3: ring, countdown, pill, timeline")),
    3: dict(uk=("Вигляд", "Великий відлік до вимкнення",
                "Обирайте вигляд для кожного розміру й кожного віджета"),
            en=("Looks", "A big countdown to the next outage",
                "Pick a look for each size and each widget")),
    4: dict(uk=("Адреси", "Дім, робота, батьки",
                "Кожна адреса — своя черга і свій віджет"),
            en=("Addresses", "Home, work, parents",
                "Each address with its own group and widget")),
    5: dict(uk=("Факт", "Графік і реальний стан світла",
                "Дані з каналу СвітлоБота поруч із графіком"),
            en=("Reality", "Schedule vs. real power state",
                "From a SvitloBot channel, next to the schedule")),
    6: dict(uk=("Material You", "Кольори з ваших шпалер",
                "Світла й темна тема, без реклами й акаунтів"),
            en=("Material You", "Colours from your wallpaper",
                "Light and dark theme, no ads, no accounts")),
}

# raw shot, crop of the raw top (raw px), pop-out box (raw px, uk coords),
# en y-offset of the pop-out, pop-out scale vs. phone, nudge (dx, dy) of the
# pop-out from its in-place position (it sits enlarged over its source),
# round pop-out?
SLIDES = [
    dict(n=1, slug="home_widgets", shot="01_home_dark.png", crop=0,
         pop=(47, 443, 961, 1217), en_dy=0, scale=1.2, nudge=(40, 40)),
    dict(n=2, slug="looks_ring", shot="04_looks_2x2_dark.png", crop=160,
         pop=(263, 767, 745, 1249), en_dy=-16, scale=1.45, nudge=(0, 0), round=True),
    dict(n=3, slug="looks_countdown", shot="05_looks_4x2_dark.png", crop=160,
         pop=(126, 768, 882, 1248), en_dy=-16, scale=1.3, nudge=(60, 0)),
    dict(n=4, slug="addresses", shot="09_widget_settings_dark.png", crop=180,
         pop=(36, 327, 972, 491), en_dy=72, scale=1.2, nudge=(40, 0)),
    dict(n=5, slug="schedule_vs_fact", shot="02_app_dark.png", crop=230,
         pop=(36, 663, 972, 1248), en_dy=0, scale=1.2, nudge=(40, 40)),
    dict(n=6, slug="material_you", shot="10_home_light.png", crop=0,
         pop=(60, 1243, 568, 1751), en_dy=0, scale=1.3, nudge=(-30, 0), round=True,
         light=True),
]

PAGE = """<!doctype html><html><head><meta charset="utf-8"><style>
*{{margin:0;padding:0;box-sizing:border-box}}
html,body{{width:{W}px;height:{H}px;overflow:hidden}}
body{{font-family:"Google Sans Flex","Google Sans","Segoe UI Variable Display","Inter",sans-serif;
 background:{bg};position:relative;-webkit-font-smoothing:antialiased}}
.txt{{position:absolute;left:84px;right:84px;top:120px}}
.kicker{{font-size:30px;font-weight:600;letter-spacing:.14em;text-transform:uppercase;color:{accent};margin-bottom:26px}}
h1{{font-size:84px;font-weight:700;line-height:1.04;letter-spacing:-.02em;color:{fg};text-wrap:balance}}
.sub{{font-size:38px;font-weight:500;line-height:1.3;color:{sub};margin-top:28px;text-wrap:balance}}
.phone{{position:absolute;top:600px;left:{px}px;width:{PW}px;height:2400px;padding:{B}px;background:#0b0f0e;
 border-radius:64px;box-shadow:0 0 0 2px rgba(255,255,255,.08),0 40px 120px rgba(0,0,0,{sh})}}
.screen{{width:100%;height:100%;border-radius:52px;overflow:hidden;background:#000}}
.screen img{{display:block;width:{SW}px;margin-top:-{crop}px}}
.pop{{position:absolute;background-image:url({uri});background-repeat:no-repeat;
 border-radius:{pr};box-shadow:0 30px 80px rgba(0,0,0,{psh}),0 0 0 2px rgba(255,255,255,.06)}}
</style></head><body>
<div class="txt"><div class="kicker">{kicker}</div><h1 id="h">{head}</h1><div class="sub">{subline}</div></div>
<div class="phone" id="p"><div class="screen"><img src="{uri}"></div></div>
{popdiv}
<script>
const h=document.getElementById('h');let fs=84;
const lines=()=>Math.round(h.getBoundingClientRect().height/(fs*1.04));
while(lines()>2&&fs>56){{fs-=2;h.style.fontSize=fs+'px';}}
const tb=document.querySelector('.txt').getBoundingClientRect().bottom;
const pt=Math.min(640,Math.max(560,Math.round(tb+60)));
document.getElementById('p').style.top=pt+'px';
const q=document.getElementById('q');if(q)q.style.top=(pt+{pdy})+'px';
</script></body></html>"""


def render(html, out_png):
    page = os.path.join(TMP, os.path.basename(out_png) + ".html")
    with open(page, "w", encoding="utf-8") as f:
        f.write(html)
    subprocess.run([EDGE, "--headless=new", "--disable-gpu", "--hide-scrollbars",
                    "--force-device-scale-factor=1", f"--window-size={W},{H}",
                    "--virtual-time-budget=2000", f"--screenshot={out_png}",
                    "file:///" + page.replace("\\", "/")],
                   check=True, capture_output=True)
    im = Image.open(out_png)
    if im.size != (W, H):
        raise SystemExit(f"{out_png}: size {im.size}")


def main():
    made = {}
    for lang in ("uk", "en"):
        os.makedirs(os.path.join(OUT, lang), exist_ok=True)
        made[lang] = []
        for s in SLIDES:
            light = s.get("light", False)
            im = load(lang, s["shot"])
            uri = data_uri(im)
            x0, y0, x1, y1 = s["pop"]
            if lang == "en":
                y0 += s["en_dy"]; y1 += s["en_dy"]
            ps = K * s["scale"]
            pw, ph = round((x1 - x0) * ps), round((y1 - y0) * ps)
            dx, dy = s["nudge"]
            pl = round((W - PHONE_W) / 2 + BEZEL + (x0 + x1) / 2 * K - pw / 2 + dx)
            pl = max(28, min(W - 28 - pw, pl))
            pdy = round(BEZEL + ((y0 + y1) / 2 - s["crop"]) * K - ph / 2 + dy)
            popdiv = (f'<div class="pop" id="q" style="left:{pl}px;width:{pw}px;height:{ph}px;'
                      f'background-size:{1008 * ps:.1f}px auto;'
                      f'background-position:{-x0 * ps:.1f}px {-y0 * ps:.1f}px"></div>')
            kicker, head, subline = TEXT[s["n"]][lang]
            if light:
                bg = ("radial-gradient(1200px 900px at 100% 0%,#bfe6cf 0%,rgba(191,230,207,0) 70%),"
                      "radial-gradient(1100px 900px at 0% 100%,#c6e2ea 0%,rgba(198,226,234,0) 70%),#eaf3ee")
                colors = dict(accent="#1f7a4c", fg="#0f1a15", sub="rgba(15,26,21,.72)", sh=".28", psh=".22")
            else:
                bg = ("radial-gradient(1200px 900px at 100% 0%,#1f6b45 0%,rgba(31,107,69,0) 70%),"
                      "radial-gradient(1100px 900px at 0% 100%,#0f3b4a 0%,rgba(15,59,74,0) 70%),#0d1714")
                colors = dict(accent="#7fe0a5", fg="#fff", sub="rgba(255,255,255,.78)", sh=".55", psh=".5")
            html = PAGE.format(W=W, H=H, bg=bg, px=(W - PHONE_W) // 2, PW=PHONE_W, B=BEZEL,
                               SW=SCR_W, crop=round(s["crop"] * K), uri=uri,
                               pr="50%" if s.get("round") else "40px", kicker=kicker,
                               head=head, subline=subline, popdiv=popdiv, pdy=pdy, **colors)
            out = os.path.join(OUT, lang, f"{s['n']:02d}_{s['slug']}.png")
            render(html, out)
            made[lang].append(out)
            print(out)
    # contact sheet: uk on top row, en below
    tw, th, gap = 270, 480, 16
    sheet = Image.new("RGB", (6 * tw + 7 * gap, 2 * th + 3 * gap), (40, 40, 40))
    for r, lang in enumerate(("uk", "en")):
        for c, f in enumerate(made[lang]):
            sheet.paste(Image.open(f).convert("RGB").resize((tw, th), Image.LANCZOS),
                        (gap + c * (tw + gap), gap + r * (th + gap)))
    p = os.path.join(ROOT, "shots", "preview_uk_en.png")
    sheet.save(p)
    print(p)


if __name__ == "__main__":
    main()
