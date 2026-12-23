"""Draws the README pictures from the app itself: its skies, its icons, its font and its layout.

    pip install fonttools
    python docs/art/draw.py

Run it again when Skies.kt, Icons.kt or a screen shown here changes. The words are turned into shapes, because
GitHub shows an SVG without any font of ours. Everything in the pictures is made up.
"""
import math
import random
import re
from pathlib import Path

from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.ttLib import TTFont

HERE = Path(__file__).parent
MAIN = HERE.parent.parent / "app/src/main"
V2 = MAIN / "java/com/peterish8/rosit/v2"
SKIES = {n: ["#" + c for c in re.findall(r"0xFF([0-9A-F]{6})", line)] for n, line in re.findall(r"val (\w+) = listOf\((.*?)\)\.map", (V2 / "Skies.kt").read_text("utf8"))}
ICONS = dict(re.findall(r'line\("(\w+)", "([^"]+)"', (V2 / "Icons.kt").read_text("utf8")))
FONTS = {w: TTFont(MAIN / f"res/font/hanken_{n}.ttf") for w, n in ((400, "regular"), (500, "medium"), (600, "semibold"))}
SHEET, PANEL, WHITE_INK, NIGHT_INK, META = "#070A1E", "#0B0308", "#2A0A22", "#0C1A4A", "#B9C5EE"
SEAS = {"Dawn": ("#E9B596", "#66668F", "#1B2A4E"), "Noon": ("#A9CBE3", "#2F6CAE", "#123568"), "Dusk": ("#D9814E", "#4A2145", "#120B24"), "Night": ("#66719C", "#13264F", "#040A1C")}


class Art:
    def __init__(self, w, h, title):
        self.w, self.h, self.title, self.defs, self.body, self.n, self.glyphs, self.r = w, h, title, [], [], 0, {}, random.Random(7)

    def id(self, kind="d"):
        self.n += 1
        return f"{kind}{self.n}"

    def put(self, *parts):
        self.body.extend(parts)

    def linear(self, stops, across=False):
        i = self.id("g")
        end = 'x2="1" y2="0"' if across else 'x2="0" y2="1"'
        self.defs.append(f'<linearGradient id="{i}" x1="0" y1="0" {end}>{self.stops(stops)}</linearGradient>')
        return f"url(#{i})"

    def radial(self, stops):
        i = self.id("g")
        self.defs.append(f'<radialGradient id="{i}">{self.stops(stops)}</radialGradient>')
        return f"url(#{i})"

    @staticmethod
    def stops(stops):
        out = []
        for k, s in enumerate(stops):
            at, colour, a = s if isinstance(s, tuple) else (k / (len(stops) - 1), s, 1)
            out.append(f'<stop offset="{at:.3g}" stop-color="{colour}"' + (f' stop-opacity="{a}"' if a != 1 else "") + "/>")
        return "".join(out)

    def clip(self, x, y, w, h, r):
        i = self.id("c")
        self.defs.append(f'<clipPath id="{i}"><rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{r}"/></clipPath>')
        return f'clip-path="url(#{i})"'

    # ---------- words, as shapes ----------
    def width(self, text, size, weight=600, track=-.015):
        f = FONTS[weight]
        cmap, hmtx = f.getBestCmap(), f["hmtx"]
        return sum(hmtx[cmap[ord(c)]][0] for c in text) * size / f["head"].unitsPerEm + track * size * len(text)

    def text(self, text, x, y, size, weight=600, fill="#fff", a=1, anchor="start", track=-.015, extra=""):
        """y is the line the letters stand on."""
        f = FONTS[weight]
        cmap, hmtx, shapes = f.getBestCmap(), f["hmtx"], f.getGlyphSet()
        k = size / f["head"].unitsPerEm
        wide = self.width(text, size, weight, track)
        x -= wide if anchor == "end" else wide / 2 if anchor == "middle" else 0
        at, out = 0.0, []
        for c in text:
            name = cmap[ord(c)]
            if (weight, name) not in self.glyphs:
                pen = SVGPathPen(shapes, ntos=lambda v: str(round(v)))
                shapes[name].draw(pen)
                self.glyphs[weight, name] = f"t{len(self.glyphs)}"
                self.defs.append(f'<path id="{self.glyphs[weight, name]}" d="{pen.getCommands()}"/>')
            if c != " ":
                out.append(f'<use href="#{self.glyphs[weight, name]}" x="{at:.0f}"/>')
            at += hmtx[name][0] + track * size / k
        o = f' opacity="{a}"' if a != 1 else ""
        return f'<g transform="translate({x:.1f} {y:.1f}) scale({k:.5f} {-k:.5f})" fill="{fill}"{o} {extra}>{"".join(out)}</g>'

    def icon(self, name, x, y, size=24, colour="#fff", turn=0):
        fill = colour if name == "Play" else "none"
        rot = f" rotate({turn} 12 12)" if turn else ""
        return f'<g transform="translate({x} {y}) scale({size / 24:.4g}){rot}"><path d="{ICONS[name]}" fill="{fill}" stroke="{colour}" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"/></g>'

    def round(self, icon, x, y, box=48, size=24, fill="#fff", a=.15, colour="#fff", turn=0):
        c = box / 2
        return f'<circle cx="{x + c}" cy="{y + c}" r="{c}" fill="{fill}" fill-opacity="{a}"/>' + self.icon(icon, x + c - size / 2, y + c - size / 2, size, colour, turn)

    # ---------- the world ----------
    def sky(self, hour, w, horizon, x=0):
        return f'<rect x="{x}" width="{w}" height="{horizon + 1}" fill="{self.linear(SKIES[hour])}"/>'

    def stars(self, w, h, n, x=0):
        out = []
        for i in range(n):
            y = h * self.r.random() ** 1.5
            out.append(f'<circle class="s{i % 3}" cx="{x + w * self.r.random():.0f}" cy="{y:.0f}" r="{.5 + self.r.random() * .9:.1f}" fill="#fff" opacity="{.75 * (1 - y / h) + .1:.2f}"/>')
        return "".join(out)

    def cloud(self, x, y, w, colour, a):
        out = []
        for i in range(5):
            u = i / 4 - .5
            out.append(f'<ellipse cx="{x + u * w:.0f}" cy="{y + self.r.uniform(-.03, .03) * w:.0f}" rx="{w * (.3 - .22 * abs(u)):.0f}" ry="{w * (.034 - .02 * abs(u)):.1f}"/>')
        return f'<g class="cl" fill="{colour}" opacity="{a}" filter="url(#soft)">{"".join(out)}</g>'

    def sun(self, x, y, r):
        return f'<circle cx="{x}" cy="{y}" r="{r * 3.6}" fill="{self.radial([(0, "#FFD9A0", .75), (.3, "#FFC27A", .34), (1, "#FF9A50", 0)])}"/><circle cx="{x}" cy="{y}" r="{r}" fill="{self.radial([(0, "#FFF7DF", 1), (.7, "#FFE9B8", 1), (1, "#FFD48C", 1)])}"/>'

    def moon(self, x, y, r):
        r1 = random.Random(3)
        c = f"m{self.n}"
        self.defs.append(f'<clipPath id="{c}"><circle r="100"/></clipPath>')
        seas = "".join(f'<ellipse cx="{a}" cy="{b}" rx="{p}" ry="{q}" transform="rotate({t} {a} {b})"/>' for a, b, p, q, t in ((-34, -30, 30, 24, 20), (12, -36, 22, 17, -10), (40, -14, 20, 26, 12), (-48, 10, 20, 32, 8), (22, 14, 17, 15, 0), (-14, 44, 22, 14, 25), (56, 26, 10, 14, 0)))
        pits = "".join(f'<circle cx="{r1.uniform(-80, 80):.0f}" cy="{r1.uniform(-80, 80):.0f}" r="{r1.uniform(1.5, 5):.1f}"/>' for _ in range(26))
        return (f'<circle cx="{x}" cy="{y}" r="{r * 3}" fill="{self.radial([(0, "#DDE4FF", .55), (.33, "#B9C8FF", .3), (1, "#8FA4F0", 0)])}"/>'
                f'<g transform="translate({x} {y}) scale({r / 100:.4g})"><g clip-path="url(#{c})"><circle r="100" fill="{self.radial([(0, "#F1ECDC", 1), (.75, "#E2DCCB", 1), (1, "#B9B4A8", 1)])}"/>'
                f'<g fill="#8E8B83" opacity=".5" filter="url(#mist)">{seas}</g><g fill="#fff" opacity=".28">{pits}</g></g></g>')

    def sea(self, hour, w, top, h, light=None, x=0, glint="#FFE2B4"):
        a, b, c = SEAS[hour]
        out = [f'<rect x="{x}" y="{top}" width="{w}" height="{h}" fill="{self.linear([(0, a, 1), (.16, b, 1), (1, c, 1)])}"/>']
        rows = max(12, int(h / 7))
        for i in range(rows):
            u = ((i + .5) / rows) ** 1.7
            y, long, d = top + h * u, 10 + 70 * u, []
            for _ in range(int(w / (long * 1.9))):
                x0, l, dip = x + self.r.uniform(-20, w), long * self.r.uniform(.5, 1.5), 1 + 3.4 * u
                d.append(f"M{x0:.0f} {y + self.r.uniform(-1, 1) * (1 + 5 * u):.1f}q{l / 2:.0f} {-dip:.1f} {l:.0f} 0")
            out.append(f'<path class="w{i % 4}" d="{"".join(d)}" fill="none" stroke="{a if i % 2 else c}" stroke-opacity="{.5 - .2 * u:.2f}" stroke-width="{.7 + 1.7 * u:.1f}" stroke-linecap="round"/>')
        if light is not None:
            for i in range(26):
                u = ((i + .5) / 26) ** 1.6
                rx, off = (12 + 62 * u) * self.r.uniform(.6, 1.15), self.r.uniform(-12, 12) * u
                out.append(f'<ellipse class="g{i % 4}" cx="{light + off:.0f}" cy="{top + 2 + h * u:.1f}" rx="{rx:.0f}" ry="{.8 + 2.3 * u:.1f}" fill="{glint}" opacity="{.8 - .5 * u:.2f}"/>')
        return "".join(out)

    # ---------- the photo in the made-up memory: the last light, and the first street lamps ----------
    def photo(self, x, y, w, h, r):
        lamps = "".join(f'<circle cx="{a}" cy="{b}" r="{26 * s}" fill="{self.radial([(0, "#FFE9B0", .9), (.25, "#FFD48A", .4), (1, "#FFB860", 0)])}"/><path d="M{a} {b + 2}V{300}M{a} {b}h{-9 * s}" stroke="#1A1018" stroke-width="{3.2 * s}" stroke-linecap="round" fill="none"/><circle cx="{a - 9 * s}" cy="{b + 2}" r="{4 * s}" fill="#FFF3D0"/>' for a, b, s in ((52, 120, 1.25), (128, 152, .9), (182, 170, .62), (220, 181, .45)))
        people = '<g fill="#150C15"><path d="M262 262c0-13 5-19 11-19s11 6 11 19v34h-22z"/><circle cx="273" cy="235" r="7.5"/><path d="M290 270c0-11 4-16 9-16s9 5 9 16v26h-18z"/><circle cx="299" cy="247" r="6.5"/></g>'
        return (f'<g {self.clip(x, y, w, h, r)}><svg x="{x}" y="{y}" width="{w}" height="{h}" viewBox="0 0 340 300" preserveAspectRatio="xMidYMid slice"><rect width="340" height="300" fill="{self.linear(SKIES["Golden"][3:])}"/>'
                + self.sun(236, 196, 21) + f'<path d="M0 214c50-14 96-10 150-2s120 4 190-12v100H0z" fill="#3A2028"/><path d="M0 252c80-16 190-12 340 4v44H0z" fill="#24141D"/>{lamps}{people}</svg></g>')

    def wave(self, x, y, n=30, moving=True):
        out = []
        for i in range(n):
            h = 7 + 22 * abs(math.sin(i * 1.7) * math.cos(i * .61))
            out.append(f'<rect class="{"v%d" % (i % 5) if moving else ""}" x="{x + i * 7.3:.1f}" y="{y - h / 2:.1f}" width="3" height="{h:.1f}" rx="1.5" fill="#fff" opacity=".62"/>')
        return "".join(out)

    def phone(self, x, y, k, inside, bob=""):
        c = self.clip(0, 0, 390, 844, 50)
        return (f'<g transform="translate({x} {y})"><g class="{bob}"><g transform="scale({k})"><rect x="-26" y="10" width="442" height="880" rx="80" fill="#000" opacity=".42" filter="url(#far)"/>'
                f'<rect x="-11" y="-11" width="412" height="866" rx="61" fill="#0A0A10"/><rect x="-10" y="-10" width="410" height="864" rx="60" fill="none" stroke="#fff" stroke-opacity=".24" stroke-width="1.6"/><g {c}>{inside}</g></g></g></g>')

    # ---------- three real screens, in the app's own 390 wide units ----------
    def home(self):
        o = [self.sky("Dusk", 390, 520), self.sun(312, 452, 58), self.cloud(120, 330, 150, "#2B1430", .4)]
        w = self.width("Wednesday", 18)
        o += [self.text("Wednesday", 24, 80, 18), self.text("23 December", 24 + w + 6, 80, 18, 500, a=.72), self.round("Phone", 268, 50), self.round("Cog", 326, 50)]
        y, s = 160, 34
        for row in ([("A year ago today, you", .72)], [("and ", .72), ("Meera ", 1), None, (" Until", 1)], [("the streetlights ", 1), ("in Sea", .72)], [("days.", .72)]):
            x = 24
            for part in row:
                if part is None:
                    o.append(self.photo(x + 2, y - 30, 56, 36, 18))
                    x += 62
                else:
                    o.append(self.text(part[0], x, y, s, a=part[1], track=-.022))
                    x += self.width(part[0], s, track=-.022)
            y += 43
        o += [f'<circle cx="54" cy="370" r="30" fill="#fff"/>', self.icon("Play", 41, 357, 26, WHITE_INK), self.wave(100, 370)]
        o += [f'<rect y="440" width="390" height="460" rx="36" fill="{PANEL}"/><rect x="179" y="447" width="40" height="4" rx="2" fill="#fff" opacity=".3"/>', self.text("Lately", 24, 482, 18), self.icon("Down", 80, 466, 20, "#C9BCC7"), self.icon("Search", 338, 464, 24)]
        for i, (t, d, c) in enumerate((("The sea looked tired", "Monday, 6:10 pm", "Dusk"), ("Late, but worth it", "Sunday, 11:40 am", "Noon"), ("One more chai", "Friday, 4:25 pm", "Golden"))):
            top = 502 + 68 * i
            o += [f'<g {self.clip(24, top, 52, 60, 16)}><rect x="24" y="{top}" width="52" height="60" fill="{self.linear(SKIES[c][4:])}"/><circle cx="{40 + 9 * i}" cy="{top + 38}" r="7" fill="#FFF0CC"/><path d="M24 {top + 45}q26 -8 52 2v16H24z" fill="#10101c" opacity=".55"/></g>', self.text(t, 90, top + 24, 17.5), self.text(d, 90, top + 48, 15, 500, "#A99DA8")]
        o += ['<rect x="87" y="750" width="216" height="68" rx="34" fill="#241A26"/><rect x="87.5" y="750.5" width="215" height="67" rx="33.5" fill="none" stroke="#fff" stroke-opacity=".14"/><circle cx="125" cy="784" r="26" fill="#fff" opacity=".16"/><rect x="163" y="756" width="64" height="56" rx="28" fill="#fff"/>', self.icon("Home", 113, 772), self.icon("Plus", 183, 772, 24, WHITE_INK), self.icon("Calendar", 253, 772)]
        return "".join(o)

    def call(self):
        o = [self.sky("Night", 390, 601), self.stars(390, 430, 46), self.cloud(90, 540, 150, "#0A1230", .55), self.cloud(320, 520, 130, "#0A1230", .5), self.moon(195, 188, 59), self.sea("Night", 390, 600, 244, 195, glint="#F2F4FF"), self.round("Pen", 16, 50)]
        o += [self.text("Rosit", 195, 290, 24, anchor="middle"), self.text("0:42", 195, 317, 17, 500, a=.86, anchor="middle")]
        for i, (t, a) in enumerate((("we waited under the old clock", .3), ("and it would not stop raining", .5), ("and Meera counted every train", 1), ("until the lights came on", 1))):
            o.append(self.text(t, 195, 384 + 31 * i, 21, a=a, anchor="middle", extra=f'class="l{i}"' if i > 1 else ""))
        o += [self.round("Mic", 75, 660, 76, 32, "#3A4470", .9), self.round("Phone", 239, 660, 76, 34, "#E5484D", 1, turn=135), self.text("Mute", 113, 760, 16, 500, anchor="middle"), self.text("Hang up", 277, 760, 16, 500, anchor="middle")]
        return "".join(o)

    def letter(self):
        tint = "#3B2126"
        o = [f'<rect width="390" height="844" fill="{tint}"/>', self.photo(0, 0, 390, 450, 0), f'<rect y="250" width="390" height="202" fill="{self.linear([(0, tint, 0), (.8, tint, 1), (1, tint, 1)])}"/>', self.round("Back", 16, 50, fill="#1A0E14", a=.5), self.round("More", 326, 50, fill="#1A0E14", a=.5)]
        o.append(self.text("Until the streetlights", 24, 438, 34, track=-.025))
        for i, t in enumerate(("Dear Diary, we said ten more", "minutes and stayed until the", "lamps came on, one by one.", "Meera counted them out loud.", "Nobody wanted to be the first", "to say it was time to go home.")):
            o.append(self.text(t, 24, 488 + 29 * i, 19, 500))
        o += [self.text("Tuesday 23 December. In Sea days, with Meera.", 24, 702, 15.5, 500, a=.8), '<circle cx="54" cy="778" r="30" fill="#fff"/>', self.icon("Play", 41, 765, 26, WHITE_INK), self.wave(100, 778, 29), self.icon("More", 340, 766)]
        return "".join(o)

    def save(self, name):
        soft = '<filter id="soft" x="-50%" y="-300%" width="200%" height="700%"><feGaussianBlur stdDeviation="7"/></filter><filter id="mist"><feGaussianBlur stdDeviation="5"/></filter><filter id="far" x="-30%" y="-30%" width="160%" height="160%"><feGaussianBlur stdDeviation="26"/></filter>'
        svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {self.w} {self.h}" role="img" aria-labelledby="t"><title id="t">{self.title}</title><style>{MOVES}</style><defs>{soft}{"".join(self.defs)}</defs>{"".join(self.body)}</svg>\n'
        (HERE / name).write_text(svg, "utf8", newline="\n")
        print(name, len(svg) // 1024, "KB")


# Slow and physical, like the app. Still for anyone who asked their device for less movement.
MOVES = ("@keyframes w{to{transform:translateX(16px)}}@keyframes g{to{opacity:.12;transform:translateX(5px)}}@keyframes s{to{opacity:.12}}@keyframes c{to{transform:translateX(46px)}}@keyframes b{to{transform:translateY(-9px)}}@keyframes v{to{transform:scaleY(.35)}}"
         "@keyframes night{0%,38%{opacity:0}52%,88%{opacity:1}100%{opacity:0}}@keyframes set{0%{transform:translateY(-34px)}44%,92%{transform:translateY(120px)}100%{transform:translateY(-34px)}}@keyframes rise{0%,40%{transform:translateY(190px)}62%,86%{transform:none}100%{transform:translateY(190px)}}@keyframes in{0%,84%,100%{opacity:1;translate:0 0}88%{opacity:0;translate:0 0}89%,93%{opacity:0;translate:0 8px}}"
         + "".join(f".w{i}{{animation:w {4.5 + i * 1.3}s ease-in-out {-i * 1.1}s infinite alternate}}.g{i}{{animation:g {1.7 + i * .6}s ease-in-out {-i * .7}s infinite alternate}}" for i in range(4))
         + "".join(f".s{i}{{animation:s {2.6 + i * 1.4}s ease-in-out {-i}s infinite alternate}}.b{i}{{animation:b {5 + i * .9}s ease-in-out {-i * 1.7}s infinite alternate}}" for i in range(3))
         + "".join(f".v{i}{{transform-box:fill-box;transform-origin:center;animation:v {.7 + i * .17:.2f}s ease-in-out {-i * .3:.1f}s infinite alternate}}" for i in range(5))
         + ".cl{animation:c 26s ease-in-out infinite alternate}.night{animation:night 32s ease-in-out infinite}.set{animation:set 32s ease-in-out infinite}.rise{animation:rise 32s ease-in-out infinite}"
         + "".join(f".in{i}{{animation:in 12s ease-out {i * .55:.2f}s infinite both}}" for i in range(8))
         + "@media(prefers-reduced-motion:reduce){*{animation:none!important}}")


def hero():
    a = Art(1280, 760, "Rosit: a private diary that listens. Three screens over a moving sea, from dusk to night.")
    a.put(f'<g {a.clip(0, 0, 1280, 760, 36)}>', a.sky("Dusk", 1280, 500), '<g class="set">', a.sun(1178, 452, 52), "</g>", a.cloud(230, 330, 330, "#2A1330", .5), a.cloud(1040, 280, 300, "#2A1330", .42), a.sea("Dusk", 1280, 500, 260, 1178),
          '<g class="night">', a.sky("Night", 1280, 500), a.stars(1280, 420, 120), '<g class="rise">', a.moon(1178, 300, 46), "</g>", a.cloud(260, 400, 320, "#0A1230", .6), a.cloud(1010, 360, 300, "#0A1230", .55), a.sea("Night", 1280, 500, 260, 1178, glint="#F2F4FF"), "</g>")
    a.put(a.text("Rosit", 640, 122, 92, anchor="middle", track=-.035), a.text("A private diary that listens.", 640, 172, 30, 500, a=.9, anchor="middle"))
    a.put(a.phone(196, 292, .66, a.home(), "b1"), a.phone(827, 292, .66, a.letter(), "b2"), a.phone(485, 216, .795, a.call(), "b0"), "</g>")
    a.save("hero.svg")


def story():
    a = Art(1280, 560, "Pick a photo, talk about it, and Rosit writes the letter.")
    a.put(f'<g {a.clip(0, 0, 1280, 560, 36)}>', a.sky("Night", 1280, 420), a.stars(1280, 330, 90), a.sea("Night", 1280, 420, 140, 640, glint="#F2F4FF"))
    for i, (big, small) in enumerate((("Pick a photo", "Or none. That is fine too."), ("Talk about it", "Say it as it comes."), ("Keep the letter", "Change anything first."))):
        x = 48 + 402 * i
        a.put(a.text(big, x + 6, 74, 30, track=-.025), a.text(small, x + 6, 104, 18, 500, META), f'<rect x="{x}" y="134" width="380" height="372" rx="36" fill="{SHEET}" fill-opacity=".86"/><rect x="{x + .5}" y="134.5" width="379" height="371" rx="35.5" fill="none" stroke="#fff" stroke-opacity=".1"/>')
    a.put('<g class="b0">', a.photo(76, 162, 324, 316, 28), "</g>", f'<circle cx="372" cy="190" r="17" fill="#fff"/>', a.icon("Check", 362, 180, 20, NIGHT_INK))
    x = 450
    for i, t in enumerate(("we said ten more minutes", "and stayed until the lamps", "came on, one by one")):
        a.put(a.text(t, x + 190, 214 + 36 * i, 23, anchor="middle", extra=f'class="in{i}"'))
    a.put('<g transform="translate(530 358)">', a.wave(0, 0, 30), "</g>", f'<rect x="{x + 28}" y="414" width="112" height="60" rx="30" fill="#fff" fill-opacity=".14"/>', a.icon("Pause", x + 72, 432), f'<rect x="{x + 152}" y="414" width="200" height="60" rx="30" fill="#fff"/>', a.text("Done", x + 252, 451, 19, fill=WHITE_INK, anchor="middle"))
    x = 852
    a.put(a.text("Until the streetlights", x + 28, 196, 28, track=-.025, extra='class="in0"'))
    for i, t in enumerate(("Dear Diary, we said ten more", "minutes and stayed until the", "lamps came on, one by one.", "Meera counted them out loud.")):
        a.put(a.text(t, x + 28, 240 + 30 * i, 19.5, 500, extra=f'class="in{i + 1}"'))
    at = x + 28
    for i, n in enumerate(("Diary", "Text", "Facts", "My words")):
        w = a.width(n, 15) + 26
        a.put(f'<rect x="{at:.0f}" y="354" width="{w:.0f}" height="42" rx="21" fill="#fff" fill-opacity="{1 if i == 0 else .13}"/>', a.text(n, at + w / 2, 380, 15, fill=NIGHT_INK if i == 0 else "#fff", anchor="middle"))
        at += w + 6
    a.put(f'<rect x="{x + 28}" y="414" width="324" height="60" rx="30" fill="#fff"/>', a.text("Keep it", x + 190, 451, 20, fill=WHITE_INK, anchor="middle"), "</g>")
    a.save("story.svg")


def hours():
    a = Art(1280, 400, "The same sea at dawn, noon, dusk and night. The sky in Rosit follows the clock.")
    a.put(f'<g {a.clip(0, 0, 1280, 400, 36)}>')
    for i, (hour, time, line) in enumerate((("Dawn", "6:30 am", "First light"), ("Noon", "12:30 pm", "Wide awake"), ("Dusk", "6:15 pm", "Last light"), ("Night", "9:45 pm", "The call comes"))):
        x = 320 * i
        a.put(f'<g {a.clip(x, 0, 320.5, 400, 0)}>', a.sky(hour, 321, 262, x))
        if hour == "Night":
            a.put(a.stars(320, 220, 44, x), a.moon(x + 190, 168, 34))
        else:
            a.put(a.sun(x + {"Dawn": 110, "Noon": 176, "Dusk": 214}[hour], {"Dawn": 232, "Noon": 128, "Dusk": 246}[hour], {"Dawn": 34, "Noon": 26, "Dusk": 40}[hour]))
        a.put(a.cloud(x + 130, 190, 150, {"Dawn": "#EBC6BC", "Noon": "#FFFFFF", "Dusk": "#2A1330", "Night": "#0A1230"}[hour], .5), a.sea(hour, 321, 262, 138, x + {"Dawn": 110, "Noon": 176, "Dusk": 214, "Night": 190}[hour], x, "#F2F4FF" if hour == "Night" else "#FFF1D0"))
        a.put(a.text(time, x + 28, 56, 26, track=-.02), a.text(line, x + 28, 82, 17, 500, a=.86), "</g>")
    a.put("</g>")
    a.save("hours.svg")


if __name__ == "__main__":
    hero()
    story()
    hours()
