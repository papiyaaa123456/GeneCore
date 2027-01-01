"""Generates the three 16x16 pixel-art sample tube item textures.

The project's existing item textures are all 16x16 RGBA PNGs, so the sample tubes
keep that project specification instead of 32x32. All three share one silhouette
matching the supplied design reference: a slightly tilted tube with a ridged dark
metal cap, tinted glass rim, translucent liquid column and rounded bottom. They
differ only in glass/liquid palette and the white biological motif inside.
"""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "src/main/resources/assets/genecore/textures/item"

CAP = {
    "K": (46, 51, 59, 255),
    "G": (91, 99, 110, 255),
    "L": (155, 165, 179, 255),
}


def palette(glass_light, glass_dark, highlight, liquid_light, liquid_base, motif_soft):
    return {
        **CAP,
        "e": glass_light,
        "d": glass_dark,
        "h": highlight,
        "c": liquid_light,
        "b": liquid_base,
        "W": (255, 255, 255, 255),
        "w": motif_soft,
    }


def build_grid(interior_rows):
    """Builds a 16x16 tilted tube: cap rows 1-4, body rows 5-13, rounded tip 14-15."""
    assert len(interior_rows) == 9, len(interior_rows)
    rows = [["."] * 16 for _ in range(16)]

    def put(y, x0, text):
        for i, ch in enumerate(text):
            rows[y][x0 + i] = ch

    # Dark grey metal cap with vertical ridged highlight, offset to the right of the body.
    put(1, 8, "KKKKK")
    put(2, 7, "KGGLLLK")
    put(3, 7, "KLKGKLK")
    put(4, 7, "KKKKKKK")
    # Glass body shifts one pixel left every two rows to match the reference tilt.
    starts = [6, 6, 5, 5, 4, 4, 3, 3, 2]
    for y, (x0, inside) in enumerate(zip(starts, interior_rows), start=5):
        assert len(inside) == 5, inside
        put(y, x0, "e" + inside + "d")
    put(14, 2, "e" + "cccc" + "d")
    put(15, 3, "ebbd")
    return ["".join(r) for r in rows]


def render(grid, colors, path):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for y, row in enumerate(grid):
        assert len(row) == 16, row
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            px[x, y] = colors[ch]
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path, format="PNG")


# 5-pixel-wide interior column patterns (left glass edge / right glass edge are added by build_grid).
DNA_INTERIOR = [
    "hhccb",
    "cWWcb",  # double helix: two strands + rungs, repeated down the tube
    "cWcWb",
    "cWcWb",
    "ccWcb",
    "cWcWb",
    "cWcWb",
    "cWWcb",
    "ccbbb",
]
RNA_INTERIOR = [
    "hhccb",
    "ccWcb",  # single-stranded RNA: one white strand snaking diagonally
    "cWccb",
    "cWccb",
    "ccWcb",
    "cccWb",
    "ccWcb",
    "cWccb",
    "ccbbb",
]
PROTEIN_INTERIOR = [
    "hhccb",
    "cwccb",
    "cWWcb",  # compact protein molecule cluster with side branches
    "cWWWb",
    "cWWcb",
    "cwccb",
    "ccccb",
    "ccccb",
    "ccbbb",
]

DNA_COLORS = palette((117, 203, 255, 255), (25, 79, 154, 255), (173, 225, 255, 255),
                     (42, 154, 255, 255), (18, 93, 216, 255), (190, 230, 255, 255))
RNA_COLORS = palette((123, 226, 143, 255), (24, 110, 46, 255), (195, 250, 205, 255),
                     (75, 204, 102, 255), (34, 146, 60, 255), (215, 255, 220, 255))
PROTEIN_COLORS = palette((255, 214, 122, 255), (140, 84, 12, 255), (255, 237, 178, 255),
                         (255, 184, 46, 255), (216, 125, 16, 255), (255, 224, 138, 255))


def main():
    items = [
        ("dna_sample_tube", DNA_INTERIOR, DNA_COLORS),
        ("rna_sample_tube", RNA_INTERIOR, RNA_COLORS),
        ("protein_sample_tube", PROTEIN_INTERIOR, PROTEIN_COLORS),
    ]
    for name, interior, colors in items:
        render(build_grid(interior), colors, OUT / f"{name}.png")
        print(f"wrote {name}.png 16x16")


if __name__ == "__main__":
    main()
