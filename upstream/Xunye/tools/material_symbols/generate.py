"""Refresh Android vectors from the bundled Material Symbols Outlined 2.973 source.

Run python tools/material_symbols/generate.py [--check] with fonttools==4.63.0.
Symbols.kt is the catalog. For a new name, add MaterialSymbol(R.drawable.ms_name)
there. If the filled contour differs, add R.drawable.ms_name_filled as argument 2.
The Android build only consumes the checked-in XML, never Python or the font.
"""

import argparse
import re
from pathlib import Path

from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont


HERE = Path(__file__).resolve().parent
MAIN = HERE.parents[1] / "app/src/main"
CATALOG = MAIN / "java/io/legado/app/ui/widget/components/icon/Symbols.kt"
DRAWABLE = MAIN / "res/drawable"
FONT = HERE / "material_symbols_outlined.ttf"
SYMBOL = re.compile(
    r"MaterialSymbol\(\s*R\.drawable\.ms_(\w+)"
    r"(?:,\s*R\.drawable\.ms_(\w+))?,?\s*\)"
)


def glyph_names(font):
    """Decode the font's required ligatures using its own character map."""
    cmap = font.getBestCmap()
    chars = {cmap[ord(c)]: c for c in "abcdefghijklmnopqrstuvwxyz0123456789_"}
    gsub = font["GSUB"].table
    result = {}
    for record in gsub.FeatureList.FeatureRecord:
        if record.FeatureTag != "rlig":
            continue
        for index in record.Feature.LookupListIndex:
            for table in gsub.LookupList.Lookup[index].SubTable:
                table = getattr(table, "ExtSubTable", table)
                for first, ligatures in table.ligatures.items():
                    for lig in ligatures:
                        key = "".join(chars[g] for g in [first, *lig.Component])
                        result[key] = lig.LigGlyph
    return result


def vector(glyphs, glyph_name, units):
    # Font Y grows upwards. The existing font's centered baseline is at 1 em.
    pen = SVGPathPen(glyphs, ntos=lambda v: f"{v:g}")
    glyphs[glyph_name].draw(TransformPen(pen, (1, 0, 0, -1, 0, units)))
    data = pen.getCommands()
    if not data:
        raise ValueError(f"Missing outline for {glyph_name}")
    return f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Material Symbols Outlined, Copyright 2026 Google LLC, Apache-2.0.
     Converted to vector by tools/material_symbols/generate.py. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="{units}" android:viewportHeight="{units}">
    <path android:fillColor="#FF000000" android:pathData="{data}" />
</vector>
"""


def render(font):
    source = CATALOG.read_text(encoding="utf-8")
    entries = SYMBOL.findall(source)
    if not entries or len(entries) != source.count("MaterialSymbol("):
        raise ValueError("Unrecognized MaterialSymbol declaration in Symbols.kt")
    units = font["head"].unitsPerEm
    if font["hhea"].ascent + font["hhea"].descent != units:
        raise ValueError("Font metrics changed. Recheck vertical alignment.")
    names = glyph_names(font)
    axes = {"wght": 400, "GRAD": 0, "opsz": 24}
    regular, filled = [font.getGlyphSet(location=dict(axes, FILL=s)) for s in (0, 1)]
    output = {}
    for name, alternate in entries:
        glyph = names[name]
        normal = vector(regular, glyph, units)
        selected = vector(filled, glyph, units)
        output[f"ms_{name}.xml"] = normal
        expected = f"{name}_filled" if selected != normal else ""
        if alternate != expected:
            hint = f", R.drawable.ms_{expected}" if expected else ""
            raise ValueError(f"Use MaterialSymbol(R.drawable.ms_{name}{hint}) in Symbols.kt")
        if expected:
            output[f"ms_{expected}.xml"] = selected
    return output


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="check without writing")
    args = parser.parse_args()
    with TTFont(FONT) as font:
        vectors = render(font)
    stale = {p.name for p in DRAWABLE.glob("ms_*.xml")} - vectors.keys()
    for name, xml in vectors.items():
        path = DRAWABLE / name
        if path.exists() and path.read_text(encoding="utf-8") == xml:
            continue
        if args.check:
            stale.add(name)
        else:
            path.write_text(xml, encoding="utf-8", newline="\n")
    if stale:
        raise SystemExit("Missing, changed or unreferenced vectors: " + ", ".join(sorted(stale)))
    print(f"Verified {len(vectors)} Material Symbols vectors")


if __name__ == "__main__":
    main()
