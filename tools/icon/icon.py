#!/usr/bin/env python3
"""
Draws the app icon: writes the Android drawables, and the pictures for the stores.

    pip install cairosvg
    python3 tools/icon/icon.py
"""
import os

import cairosvg

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
RES = os.path.join(ROOT, "app/src/main/res")
STORE = os.path.join(ROOT, "fastlane/metadata/android/en-US/images")
TOP, BOTTOM, WHITE, CYAN = "#1E4A50", "#0A1A1D", "#FFFFFF", "#7FE3EE"
# (path, colour, width, opacity) on Android's 108 x 108 icon grid; launchers show the middle 72, or less
LINES = [
    ("M40,28.5 h28 a11,11 0 0 1 11,11 v23 a11,11 0 0 1 -11,11 h-28 a11,11 0 0 1 -11,-11 v-23 a11,11 0 0 1 11,-11 z", WHITE, 2.8, 1),
    ("M29,69 a11,11 0 0 0 11,11 h28 a11,11 0 0 0 11,-11", WHITE, 2.2, 0.55),
    ("M47,36.5 V56.5 M61,36.5 L47.6,48.2 M52.6,44.6 L61.5,56.5", WHITE, 3.8, 1),
    ("M43.5,62.2 a16,16 0 0 0 21,0", CYAN, 2.8, 1),
]
NOTE = "<!-- Made by tools/icon/icon.py -->\n"
HEAD = '<?xml version="1.0" encoding="utf-8"?>\n'
ANDROID = 'xmlns:android="http://schemas.android.com/apk/res/android"'


def vector(lines, size=108, viewport=108, shift=0, extra=""):
    out = [f'{HEAD}{NOTE}<vector {ANDROID}\n    android:width="{size}dp"\n    android:height="{size}dp"\n'
           f'    android:viewportWidth="{viewport}"\n    android:viewportHeight="{viewport}">\n{extra}'
           f'    <group android:translateX="{shift}" android:translateY="{shift}">\n']
    for path, colour, width, opacity in lines:
        alpha = f'\n            android:strokeAlpha="{opacity}"' if opacity < 1 else ""
        out.append(f'        <path\n            android:pathData="{path}"\n            android:strokeColor="{colour}"\n'
                   f'            android:strokeWidth="{width}"{alpha}\n            android:strokeLineCap="round"\n'
                   '            android:strokeLineJoin="round" />\n')
    return "".join(out) + "    </group>\n</vector>\n"


def svg(box, corner=0):
    x, y, w, h = box
    lines = "".join(f'<path d="{p}" fill="none" stroke="{c}" stroke-width="{s}" stroke-opacity="{o}" '
                    'stroke-linecap="round" stroke-linejoin="round"/>' for p, c, s, o in LINES)
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x} {y} {w} {h}"><defs><linearGradient id="g" x1="0" y1="0" '
            f'x2="0" y2="1"><stop offset="0" stop-color="{TOP}"/><stop offset="1" stop-color="{BOTTOM}"/></linearGradient>'
            f'</defs><rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{corner}" fill="url(#g)"/>{lines}</svg>')


def write(path, text):
    with open(os.path.join(RES, path), "w", encoding="utf-8") as f:
        f.write(text)


write("drawable/ic_launcher_background.xml", f'{HEAD}{NOTE}<shape {ANDROID} android:shape="rectangle">\n    <gradient\n'
      f'        android:angle="270"\n        android:endColor="{BOTTOM}"\n        android:startColor="{TOP}" />\n</shape>\n')
write("drawable-v26/ic_launcher_foreground.xml", vector(LINES))
write("drawable-v26/ic_launcher_monochrome.xml", vector([(p, WHITE, s, o) for p, _, s, o in LINES]))
write("drawable-v26/ic_launcher.xml", f'{HEAD}{NOTE}<adaptive-icon {ANDROID}>\n'
      '    <background android:drawable="@drawable/ic_launcher_background" />\n'
      '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
      '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n</adaptive-icon>\n')
# before Android 8: no adaptive icons, so it brings its own rounded background
write("drawable/ic_launcher.xml", vector(LINES, 48, 72, -18,
      f'    <path\n        android:fillColor="#14343A"\n        android:pathData="M14,2 h44 a12,12 0 0 1 12,12 v44 a12,12 0 0 1 -12,12 '
      'h-44 a12,12 0 0 1 -12,-12 v-44 a12,12 0 0 1 12,-12 z" />\n'))
os.makedirs(STORE, exist_ok=True)
cairosvg.svg2png(svg((18, 18, 72, 72)).encode(), write_to=os.path.join(STORE, "icon.png"), output_width=512, output_height=512)
