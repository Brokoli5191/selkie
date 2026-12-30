#!/usr/bin/env python3
"""Draws the moving pictures of the READMEs into docs/readme: the header, the seal on land and the buttons.

The drawings are those of the app (app/src/main/res/raw/scene_*.svg), and docs/DRAWINGS.md says what stands in
them. A picture on GitHub cannot run a program, so every movement becomes an animation in CSS here. There is one
picture for the day and one for the night, because GitHub has a light and a dark theme as well.

To change a slogan or a button, change it at the end of this file and run it without arguments.
"""

import math
import pathlib
import re
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
RESOURCES = ROOT / "app/src/main/res"
OUTPUT = ROOT / "docs/readme"

SVG = "{http://www.w3.org/2000/svg}"
FONT = "Roboto,'Segoe UI',system-ui,-apple-system,'Helvetica Neue',Arial,sans-serif"
AMBER, SLATE, FOAM = "#F0AE3A", "#23363F", "#F3F6F5"

# The colors of the app icon. In the app, they come from the theme.
DAY = {
    "sky": AMBER, "skySoft": "#F6C770", "disc": "#FFF1D2", "discSoft": "#F9D793",
    "far": "#DB9630", "near": "#5F7A84", "water": "#3B5561", "waterDeep": SLATE, "waterLight": "#6F8B95",
    "fur": "#FFFFFF", "furShade": "#EEF1EF", "furDark": "#AEBBBE", "ink": "#1D2F37",
    "accent": "#1B6A86", "accentSoft": "#8FB8C6", "wood": "#8A6A4A", "woodDark": "#5E4632",
    "beak": "#C4601C", "tongue": "#E9967A", "title": SLATE,
}
NIGHT = {
    "sky": "#1B2C35", "skySoft": "#22363F", "disc": "#FBDFA6", "discSoft": "#2C434E",
    "far": "#243A45", "near": "#35505C", "water": "#3F5B67", "waterDeep": "#111E25", "waterLight": "#55727E",
    "fur": "#DCE5E6", "furShade": "#C2CFD2", "furDark": "#8CA0A6", "ink": "#111E25",
    "accent": AMBER, "accentSoft": "#B98A3C", "wood": "#6E5A45", "woodDark": "#4A3B2D",
    "beak": AMBER, "tongue": "#D98A72", "title": FOAM,
}


def short(number):
    return "0" if abs(number) < 0.005 else f"{number:.2f}".rstrip("0").rstrip(".")


def around(point, what):
    x, y = point
    return f"translate({short(x)}px,{short(y)}px) {what} translate({short(-x)}px,{short(-y)}px)"


def smooth(share):
    x = min(1, max(0, share))
    return x * x * (3 - 2 * x)


class Animations:
    """What moves in one picture. Parts that move in the same way share an animation."""

    def __init__(self):
        self.names = {}

    def of(self, motion, center=None):
        """The class for a movement, for example for "tilt 3 4.6s 107.06,51.37 @0.15"."""
        return self.names.setdefault(self._animation(motion, center), f"m{len(self.names)}")

    def css(self):
        return "\n".join(
            f"@keyframes {name}{{{frames}}}.{name}{{animation:{name} {timing}}}"
            for (frames, timing), name in self.names.items()
        )

    def _animation(self, motion, center):
        kind, *words = motion.split()
        sizes = [float(word) for word in words if re.fullmatch(r"-?[\d.]+", word)]
        times = [float(word[:-1]) for word in words if re.fullmatch(r"[\d.]+s", word)]
        point = next((tuple(map(float, word.split(","))) for word in words if "," in word), center)
        lag = next((float(word[1:]) for word in words if word[0] == "@"), 0)
        turns = next((int(word[1:]) for word in words if word[0] == "x"), None)

        def frame(share, transform):
            return f"{short(100 * share)}%{{transform:{transform}}}"

        swings = {
            "bob": lambda size: f"translateY({short(size)}px)",
            "drift": lambda size: f"translateX({short(size)}px)",
            "tilt": lambda size: around(point, f"rotate({short(size)}deg)"),
            "pulse": lambda size: around(point, f"scale({short(1 + size)})"),
            "stretch": lambda size: around(point, f"scale({short(1 + size)},1)"),
        }
        if kind in swings and turns is None:
            # A sine wave, which is where it was drawn at second 0.
            size, period = sizes[0], times[0]
            frames = frame(0, swings[kind](-size)) + frame(1, swings[kind](size))
            begin = short((lag - 0.25) * period)
            return frames, f"{short(period / 2)}s cubic-bezier(.37,0,.63,1) {begin}s infinite alternate"
        if kind in swings:
            size, (period, every) = sizes[0], times
            frames = frame(0, swings[kind](0))
            for step in range(1, turns * 8 + 1):
                swing = step / 8
                force = smooth(min(swing / 0.6, turns - swing))
                now = size * force * math.sin(2 * math.pi * (swing - lag))
                frames += frame(swing * period / every, swings[kind](now))
            return frames + frame(1, swings[kind](0)), f"{short(every)}s linear infinite"
        if kind == "blink":
            period, frames = times[0], ""
            for moment in (0.5, 1.4, 2.6, 2.66, 3.5):
                for second, share in ((-0.07, 1), (0, 0.08), (0.04, 0.08), (0.18, 1)):
                    eye = around(point, f"scale(1,{short(share)})")
                    frames += frame((moment * period + second) / (4 * period), eye)
            return frames, f"{short(4 * period)}s linear infinite"
        if kind == "breathe":
            up, across = sizes if len(sizes) == 2 else sizes * 2
            out = around(point, "scale(1,1)")
            full = around(point, f"scale({short(1 + across)},{short(1 + up)})")
            frames = frame(0, out) + frame(0.4, full) + frame(0.9, out) + frame(1, out)
            return frames, f"{short(times[0])}s cubic-bezier(.37,0,.63,1) infinite"
        if kind == "flow":
            return frame(1, f"translateX({short(sizes[0])}px)"), f"{short(times[0])}s linear infinite"
        if kind == "cross":
            start, end = sizes
            frames = frame(0, f"translateX({short(start)}px)") + frame(1, f"translateX({short(end)}px)")
            return frames, f"{short(times[0])}s linear {short(times[0] * start / (end - start))}s infinite"
        raise ValueError(f'"{motion}" is not known here yet')


class Drawing:
    """A drawing of the app, by day or by night."""

    def __init__(self, name, animations, is_night):
        root = ET.parse(RESOURCES / f"raw/scene_{name}.svg").getroot()
        self.animations = animations
        self.other_time = "day" if is_night else "night"
        self.parts = {part.get("id"): part for part in root if part.get("id")}
        self.everything = list(root)

    def part(self, name, disc="disc"):
        """@param disc what else has the color of the sun in the app, for example a beak"""
        return self._text(self.parts[name], disc)

    def all(self):
        return "\n".join(self._text(node) for node in self.everything)

    def _text(self, node, disc="disc"):
        motions = [motion.strip() for motion in node.get("data-motion", "").split(";") if motion.strip()]
        # Drops only fly when somebody taps the picture.
        if node.get("data-time") == self.other_time or any(m.startswith("splash") for m in motions):
            return ""
        tag = node.tag.removeprefix(SVG)
        attributes = "".join(
            f' {name}="{value.replace("line-", "line ").replace("disc", disc) if name == "class" else value}"'
            for name, value in node.attrib.items()
            if name != "id" and not name.startswith("data-")
        )
        if tag != "g":
            return f"<{tag}{attributes}/>"
        inner = "".join(self._text(child, disc) for child in node)
        for motion in reversed(motions):
            inner = f'<g class="{self.animations.of(motion, self._center(node))}">{inner}</g>'
        return f"<g{attributes}>{inner}</g>" if attributes else inner

    @staticmethod
    def _center(node):
        """Good enough for what grows and shrinks here: stars, lights on the water and a flame."""
        points = []
        for shape in node.iter():
            if shape.get("cx"):
                points.append((float(shape.get("cx")), float(shape.get("cy"))))
            if shape.get("d"):
                points += [tuple(map(float, point)) for point in re.findall(r"(-?[\d.]+),(-?[\d.]+)[VHZz\sAMLl]", shape.get("d") + "Z")]
        if not points:
            return 0, 0
        xs, ys = zip(*points)
        return (min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2


def picture(width, height, content, animations, is_night):
    colors = NIGHT if is_night else DAY
    fills = "".join(f".{role}{{fill:{color}}}" for role, color in colors.items())
    lines = "".join(f".line.{role}{{fill:none;stroke:{color}}}" for role, color in colors.items() if f'"line {role}"' in content)
    return f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} {height}" width="{width * 2}" height="{height * 2}">
<style>
{fills}{lines}
{animations.css()}
@media (prefers-reduced-motion:reduce){{*{{animation:none!important}}}}
</style>
<clipPath id="card"><rect width="{width}" height="{height}" rx="14"/></clipPath>
<g clip-path="url(#card)">
{content}
</g>
</svg>
"""


def header(slogan, is_night):
    """The seal and the gull of Home, with more sea beside them for the words."""
    width, height, shift, sun = 440, 180, 122, 308
    animations = Animations()
    home = Drawing("home", animations, is_night)

    def moving(motion, inner, center=None):
        return f'<g class="{animations.of(motion, center)}">{inner}</g>'

    def waves(y, begin, role, *motions):
        count = math.ceil((width + 60 - begin) / 46) + 1
        line = f"M{begin},{y}" + "a41.29,41.29 0 0 0 46,0" * count + f"V{height + 20}H{begin}Z"
        inner = f'<path class="{role}" d="{line}"/>'
        for motion in motions:
            inner = moving(motion, inner)
        return inner

    def lights(y, role, motion, *places):
        line = "".join(f"M{x},{y + dy}q{long / 2:g},-2.6 {long},0q{-long / 2:g},2.6 {-long},0Z" for x, dy, long in places)
        return moving(motion, f'<path class="{role}" d="{line}"/>')

    def star(x, y, radius, motion=None):
        dot = f'<circle class="disc" cx="{x}" cy="{y}" r="{radius}"/>'
        return moving(motion, dot, (x, y)) if motion else dot

    if is_night:
        sky = f'<circle class="accent" cx="{sun}" cy="90" r="42"/>' + "".join(
            star(*place)
            for place in (
                (22, 74, 0.8), (151, 14, 1), (174, 52, 0.9), (262, 24, 0.9), (287, 40, 0.8), (352, 58, 0.8),
                (392, 48, 0.9), (414, 27, 1), (428, 60, 0.8), (196, 11, 0.8), (331, 31, 0.9),
                (312, 15, 1.5, "pulse 0.35 3.7s"), (400, 13, 1.7, "pulse 0.35 4.9s @0.3"), (170, 31, 1.4, "pulse 0.35 4.3s @0.6"),
            )
        )
    else:
        cloud = "M379,34A5,5 0 0 1 384,28A9,9 0 0 1 400,26A6.4,6.4 0 0 1 410,29.4A3.4,3.4 0 0 1 411,34Z"
        sky = f'<circle class="disc" cx="{sun}" cy="90" r="42"/>' + moving("cross -420 90 260s", f'<path class="skySoft" d="{cloud}"/>')
    content = [
        f'<path class="sky" d="M0,0H{width}V{height}H0Z"/>',
        sky,
        '<path class="far" d="M-60,87.5A170.36,170.36 0 0 1 82,87.5ZM280,87.5A351.24,351.24 0 0 1 522,87.5Z"/>',
        # Every sea begins a little higher than the next one ends, or the sky would shine through.
        f'<path class="near" d="M0,85.5H{width}V104H0Z"/>',
        f'<g transform="translate({shift} 0)">{home.part("pup")}</g>',
        f'<path class="waterDeep" d="M0,99.5H{width}V{height}H0Z"/>',
        f'<g transform="translate({shift} 0)">{home.part("ring")}</g>',
        lights(109, "near", "drift 2.5 8s", (188, -1, 64), (258, 0, 34), (404, 1, 30)),
        lights(125, "water", "drift -4 9.5s", (206, 1, 48), (184, 14, 30), (268, -1, 26), (246, 13, 40)),
        f'<g transform="translate({shift} 0)">{home.part("gull", "beak")}{home.part("seal", "tongue")}</g>',
        waves(152, -24, "waterLight", "bob 1 5.6s", "flow -46 14.4s"),
        waves(156, -24, "water", "bob 1 5.6s", "flow -46 14.4s"),
        waves(170, -47, "waterDeep", "bob 1.2 4.3s @0.35", "flow -46 9s"),
        f'<g font-family="{FONT}" font-weight="700">',
        '<text class="title" x="21" y="67" font-size="45" letter-spacing="-.6">Selkie</text>',
        f'<text fill="{FOAM}" x="23" y="131.5" font-size="20">{slogan}</text>',
        "</g>",
    ]
    return picture(width, height, "\n".join(content), animations, is_night)


def on_land(is_night):
    """The page about Selkie shows this: the coat that a seal takes off when it turns into a human."""
    animations = Animations()
    return picture(320, 180, Drawing("about", animations, is_night).all(), animations, is_night)


def button(text, icon, width, is_main):
    """Like the buttons of the app. Now and then, the arrow for a download drops into its tray."""
    vector = (RESOURCES / f"drawable/ic_{icon}.xml").read_text(encoding="utf-8")
    arrow, *tray = re.findall(r"[^Z]+Z", re.search(r'pathData="([^"]*)"', vector)[1])
    tray = "".join(tray)
    if is_main:
        ground, label, left = AMBER, SLATE, 18
        style = """<style>
@keyframes drop{0%,88%{transform:translateY(0)}92%{transform:translateY(-90px)}96%{transform:translateY(50px)}100%{transform:translateY(0)}}
.arrow{animation:drop 6s cubic-bezier(.37,0,.63,1) infinite}
@media (prefers-reduced-motion:reduce){.arrow{animation:none}}
</style>
"""
        coin = f'<circle cx="32" cy="32" r="24" fill="{SLATE}"/>'
        sign = f'<path class="arrow" d="{arrow}"/><path d="{tray}"/>'
    else:
        ground, label, left, style, coin = SLATE, FOAM, 24, "", ""
        sign = f'<path d="{arrow}{tray}"/>'
    middle = (left + 38 + width - 20) / 2
    return f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} 64" width="{width}" height="64">
{style}<rect width="{width}" height="64" rx="32" fill="{ground}"/>
{coin}<g transform="translate({left} 18) scale(.02917)" fill="{AMBER}">{sign}</g>
<text x="{middle:g}" y="39.5" text-anchor="middle" font-family="{FONT}" font-weight="700" font-size="21" fill="{label}">{text}</text>
</svg>
"""


def main():
    pictures = {}
    for language, slogan in (("en", "Throw me a link."), ("de", "Her mit dem Link.")):
        pictures[f"header.{language}"] = header(slogan, is_night=False)
        pictures[f"header.{language}.dark"] = header(slogan, is_night=True)
    pictures["land"] = on_land(is_night=False)
    pictures["land.dark"] = on_land(is_night=True)
    pictures["download.en"] = button("Download", "download", 200, is_main=True)
    pictures["download.de"] = button("Herunterladen", "download", 248, is_main=True)
    pictures["language.en"] = button("Auf Deutsch", "translate", 212, is_main=False)
    pictures["language.de"] = button("In English", "translate", 186, is_main=False)
    OUTPUT.mkdir(parents=True, exist_ok=True)
    for name, text in pictures.items():
        ET.fromstring(text)  # Fails if it is no valid file.
        (OUTPUT / f"{name}.svg").write_text(text, encoding="utf-8")


if __name__ == "__main__":
    main()
