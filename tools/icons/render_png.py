"""Renders Android vector drawables to PNG through SVG, path for path (no redrawing), for T300's Google Play icon.

Usage: render_png.py <out.png> <size px> <viewBox "x y w h"> <vector.xml> [<vector.xml> ...] [--bg #RRGGBB]
    [--tint #RRGGBB]

Layers are drawn in the order given. --bg fills the whole image first; --tint replaces every fill colour (for
previewing monochrome and notification icons the way Android tints them). The PNG is 32-bit RGBA with an embedded
sRGB profile, as Google Play asks. Check it with `sips -g all`.
"""
import sys
import xml.etree.ElementTree as ET

import io

import cairosvg
from PIL import Image

SRGB = "/System/Library/ColorSync/Profiles/sRGB Profile.icc"  # macOS

A = "{http://schemas.android.com/apk/res/android}"


def layer(path, tint):
    root = ET.parse(path).getroot()
    out = []
    for p in root.iter("path"):
        fill = p.get(A + "fillColor")
        if tint and fill:
            fill = tint
        attrs = [f'd="{p.get(A + "pathData")}"', f'fill="{fill or "none"}"']
        if p.get(A + "fillType") == "evenOdd":
            attrs.append('fill-rule="evenodd"')
        if p.get(A + "strokeColor"):
            attrs += [f'stroke="{p.get(A + "strokeColor")}"', f'stroke-width="{p.get(A + "strokeWidth")}"']
        if p.get(A + "strokeLineJoin"):
            attrs.append(f'stroke-linejoin="{p.get(A + "strokeLineJoin")}"')
        out.append(f"<path {' '.join(attrs)}/>")
    return "".join(out)


def main():
    args = sys.argv[1:]
    bg = tint = None
    if "--bg" in args:
        i = args.index("--bg"); bg = args[i + 1]; del args[i:i + 2]
    if "--tint" in args:
        i = args.index("--tint"); tint = args[i + 1]; del args[i:i + 2]
    out, size, view, *layers = args
    x, y, w, h = view.split()
    body = "".join(layer(l, tint) for l in layers)
    back = f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="{bg}"/>' if bg else ""
    svg = (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="{view}">'
        f"{back}{body}</svg>"
    )
    png = cairosvg.svg2png(bytestring=svg.encode(), output_width=int(size), output_height=int(size))
    with open(SRGB, "rb") as profile:
        Image.open(io.BytesIO(png)).convert("RGBA").save(out, icc_profile=profile.read(), optimize=True)


if __name__ == "__main__":
    main()
