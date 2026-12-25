"""Builds T300's vector drawables from the canvas's Final icon boards (8D-4b and N1).

Usage, from the repo root, in a virtual environment with skia-pathops, fonttools, cairosvg and pillow:

    python -I tools/icons/make_icons.py androidApp/src/main/res
    python -I tools/icons/render_png.py docs/store/play-icon-512.png 512 "18 18 72 72" \
        androidApp/src/main/res/drawable/ic_launcher_background.xml \
        androidApp/src/main/res/drawable/ic_launcher_foreground.xml

- ic_launcher_background.xml: solid #0D0E11, 108 dp.
- ic_launcher_foreground.xml: the board's paths as they are (arcs, fills, #0D0E11 gap strokes).
- ic_launcher_monochrome.xml: one white shape, with the gap strokes subtracted (skia-pathops).
- ic_notification.xml: N1 on a 24 dp grid, white, with the 1 dp gaps and the sleeve end subtracted.
"""
import sys
from pathlib import Path as FsPath

import pathops
from fontTools.pens.basePen import BasePen
from fontTools.svgLib.path import parse_path

GAP = "#0D0E11"

# 8D-4b, in the board's paint order: (pathData, fill or None, gap stroke width).
MARK = [
    ("M46.0,28 H51.25 A23.5,26 0 0 1 51.25,80 H46.0 A23.5,26 0 0 1 46.0,28 Z", "#6246E4", 1.8),  # back edge
    ("M27.75,54 A23.5,26 0 1 0 74.75,54 A23.5,26 0 1 0 27.75,54 Z", "#7457F0", 1.8),  # back face
    ("M51.25,28 H56.5 A23.5,26 0 0 1 56.5,80 H51.25 A23.5,26 0 0 1 51.25,28 Z", "#9C80FF", 1.8),  # middle edge
    ("M33.0,54 A23.5,26 0 1 0 80.0,54 A23.5,26 0 1 0 33.0,54 Z", "#B09CFF", 1.8),  # middle face
    ("M56.5,28 H61.75 A23.5,26 0 0 1 61.75,80 H56.5 A23.5,26 0 0 1 56.5,28 Z", "#9FC51F", 1.8),  # front edge
    ("M38.25,54 A23.5,26 0 1 0 85.25,54 A23.5,26 0 1 0 38.25,54 Z", "#C5F23A", 1.8),  # front face (Volt)
    ("M61.75,48.5 H66 A5,5.5 0 0 1 66,59.5 H61.75 A5,5.5 0 0 1 61.75,48.5 Z", "#8E96A3", 1.8),  # sleeve side
    ("M61,54 A5,5.5 0 1 0 71,54 A5,5.5 0 1 0 61,54 Z", "#D9DDE4", 1.8),  # sleeve end
    ("M43.0,54 A18.75,20.75 0 1 0 80.5,54 A18.75,20.75 0 1 0 43.0,54 Z", None, 1.5),  # front rim gap
    ("M63,54 A3,3.3 0 1 0 69,54 A3,3.3 0 1 0 63,54 Z", None, 1.3),  # sleeve ring gap
]
MARK_NAMES = [
    "back plate edge", "back plate face", "middle plate edge", "middle plate face", "front plate edge",
    "front plate face", "sleeve side", "sleeve end", "front rim", "sleeve ring",
]

# N1 · Stack: three plate silhouettes with 1 dp gaps, then the sleeve end cut out.
N1_PLATES = [
    "M2.0,12 A7,9 0 1 0 16.0,12 A7,9 0 1 0 2.0,12 Z",
    "M4.75,12 A7,9 0 1 0 18.75,12 A7,9 0 1 0 4.75,12 Z",
    "M7.5,12 A7,9 0 1 0 21.5,12 A7,9 0 1 0 7.5,12 Z",
]
N1_SLEEVE = "M12.8,12 A2.1,2.3 0 1 0 17.0,12 A2.1,2.3 0 1 0 12.8,12 Z"


def to_path(d):
    p = pathops.Path()
    parse_path(d, p.getPen())
    return p


def stroke_outline(d, width):
    p = to_path(d)
    p.stroke(width, pathops.LineCap.BUTT_CAP, pathops.LineJoin.ROUND_JOIN, 4)
    return p


def union(a, b):
    return pathops.op(a, b, pathops.PathOp.UNION)


def minus(a, b):
    return pathops.op(a, b, pathops.PathOp.DIFFERENCE)


def fmt(v):
    s = f"{v:.3f}".rstrip("0").rstrip(".")
    return "0" if s == "-0" else s


class _DataPen(BasePen):
    """Writes a path as pathData with M, L, Q, C and Z only (BasePen splits fontTools' implied quads)."""

    def __init__(self):
        super().__init__(None)
        self.out = []

    def _moveTo(self, pt):
        self.out.append(f"M{fmt(pt[0])},{fmt(pt[1])}")

    def _lineTo(self, pt):
        self.out.append(f"L{fmt(pt[0])},{fmt(pt[1])}")

    def _qCurveToOne(self, c, pt):
        self.out.append(f"Q{fmt(c[0])},{fmt(c[1])} {fmt(pt[0])},{fmt(pt[1])}")

    def _curveToOne(self, c1, c2, pt):
        self.out.append(f"C{fmt(c1[0])},{fmt(c1[1])} {fmt(c2[0])},{fmt(c2[1])} {fmt(pt[0])},{fmt(pt[1])}")

    def _closePath(self):
        self.out.append("Z")


def path_data(p):
    p.convertConicsToQuads()
    pen = _DataPen()
    p.draw(pen)
    return "".join(pen.out)


def fill_type(p):
    return "evenOdd" if p.fillType == pathops.FillType.EVEN_ODD else "nonZero"


def vector(size, viewport, body, comment):
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        f"<!--\n{comment}\n-->\n"
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        f'    android:width="{size}dp"\n'
        f'    android:height="{size}dp"\n'
        f'    android:viewportWidth="{viewport}"\n'
        f'    android:viewportHeight="{viewport}">\n'
        f"{body}"
        "</vector>\n"
    )


def background():
    body = '    <path\n        android:fillColor="#0D0E11"\n        android:pathData="M0,0h108v108h-108z" />\n'
    return vector(108, 108, body, "  Launcher icon background layer (T300): solid #0D0E11, fully opaque.")


def foreground():
    parts = []
    for (d, fill, width), name in zip(MARK, MARK_NAMES):
        attrs = [f'android:pathData="{d}"']
        if fill:
            attrs.insert(0, f'android:fillColor="{fill}"')
        attrs += [f'android:strokeColor="{GAP}"', f'android:strokeWidth="{fmt(width)}"']
        if fill:
            attrs.append('android:strokeLineJoin="round"')
        joined = "\n        ".join(attrs)
        parts.append(f"    <!-- {name} -->\n    <path\n        {joined} />\n")
    comment = (
        "  Launcher icon foreground layer (T300): the 8D-4b mark from the canvas's \"Final icon, step 1\" board,\n"
        "  path for path. Three 25 kg plates and a sleeve end inside the 66 dp safe zone; the 1.8 dp gaps are\n"
        "  strokes in the background colour. Also the splash screen icon."
    )
    return vector(108, 108, "".join(parts), comment)


def monochrome():
    shape = pathops.Path()
    for d, fill, width in MARK:
        if fill:
            shape = union(shape, to_path(d))
        shape = minus(shape, stroke_outline(d, width))
    body = (
        "    <path\n"
        '        android:fillColor="#FFFFFF"\n'
        f'        android:fillType="{fill_type(shape)}"\n'
        f'        android:pathData="{path_data(shape)}" />\n'
    )
    comment = (
        "  Launcher icon monochrome layer (T300), for themed icons on Android 13 and later: the 8D-4b silhouette in\n"
        "  one colour, with every gap cut out as a hole. Generated from the foreground's paths by subtracting the\n"
        "  stroked gaps (skia-pathops), since Android tints the whole layer and a painted gap would vanish."
    )
    return vector(108, 108, body, comment)


def notification():
    shape = pathops.Path()
    for d in N1_PLATES:
        shape = union(shape, to_path(d))
        shape = minus(shape, stroke_outline(d, 1.0))
    shape = minus(shape, to_path(N1_SLEEVE))
    body = (
        "    <path\n"
        '        android:fillColor="#FFFFFF"\n'
        f'        android:fillType="{fill_type(shape)}"\n'
        f'        android:pathData="{path_data(shape)}" />\n'
    )
    comment = (
        "  Notification small icon (T300): N1 \u00b7 Stack from the canvas's \"Final icon, step 2: notification icon\"\n"
        "  board. Three plate silhouettes with 1 dp gaps and the sleeve end, cut out as holes, inside the 20 dp\n"
        "  live area. Android uses only the alpha channel."
    )
    return vector(24, 24, body, comment), shape


def main():
    res = FsPath(sys.argv[1])
    drawable = res / "drawable"
    (drawable / "ic_launcher_background.xml").write_text(background())
    (drawable / "ic_launcher_foreground.xml").write_text(foreground())
    (drawable / "ic_launcher_monochrome.xml").write_text(monochrome())
    text, shape = notification()
    (drawable / "ic_notification.xml").write_text(text)
    print("notification bounds (must stay inside the 20 dp live area, 2 to 22):", shape.bounds)


if __name__ == "__main__":
    main()
