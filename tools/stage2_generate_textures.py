#!/usr/bin/env python3
"""Generate the Stage-2 mutant mob textures for GeneCore.

This script is intentionally deterministic and dependency-light (Pillow only).

Inputs:
  * Stage2 ZIP extract (assets/genecore/textures/entity/*.png) for the two validated base
    skins (crystal_chicken.png, crystal_sheep.png).
  * Vanilla 1.21.1 64x32 cow texture for the exact UV alpha mask used to rebuild
    armored_cow.png (the Stage2 armored_cow.png candidate only covers 516/1634 opaque pixels).
  * The Stage2 armored_cow.png palette is reused so the rebuilt cow keeps the supplied colours.

Outputs (written to --out, default: src/main/resources/assets/genecore/textures/entity):
  crystal_chicken.png, crystal_sheep.png, armored_cow.png
  crystal_chicken_parts.png, crystal_chicken_glow.png
  armored_cow_parts.png, armored_cow_glow.png
  crystal_sheep_parts.png, crystal_sheep_glow.png
"""
from __future__ import annotations

import argparse
import os
import shutil
from PIL import Image, ImageDraw

TRANSPARENT = (0, 0, 0, 0)


def px(draw: ImageDraw.ImageDraw, x: int, y: int, color: tuple[int, int, int, int]) -> None:
    draw.point((x, y), fill=color)


def crystal_tile(base, light, mid, shade, deep, accent) -> Image.Image:
    """16x16 bright, tint-friendly crystal tile (hard pixels, no blur)."""
    im = Image.new("RGBA", (16, 16), base + (255,))
    d = ImageDraw.Draw(im)
    # diagonal facet bands, clipped to tile
    for k in range(-20, 32, 5):
        d.line([(k, 0), (k + 15, 15)], fill=shade + (255,), width=1)
        d.line([(k + 1, 0), (k + 16, 15)], fill=mid + (255,), width=1)
    for k in range(-18, 32, 7):
        d.line([(k, 15), (k + 15, 0)], fill=mid + (255,), width=1)
    # bright triangular highlights near facet tips
    for cx, cy in ((3, 3), (11, 5), (6, 11), (13, 12)):
        d.polygon([(cx, cy - 2), (cx + 2, cy), (cx, cy + 2), (cx - 2, cy)], fill=light + (255,), outline=shade + (255,))
        px(d, cx, cy, light + (255,))
        px(d, cx, cy + 1, mid + (255,))
    # deep facet cracks and accent glints
    for i in range(4):
        x0 = (2 + i * 4) % 15
        y0 = (1 + i * 5) % 15
        d.line([(x0, y0), (min(15, x0 + 2), min(15, y0 + 3))], fill=deep + (255,))
    for x, y in ((1, 8), (8, 1), (14, 9), (9, 14), (15, 2)):
        px(d, x, y, accent + (255,))
    return im


def feather_tile(base, light, mid, shade, deep) -> Image.Image:
    im = Image.new("RGBA", (16, 16), base + (255,))
    d = ImageDraw.Draw(im)
    # overlapping feather barbs running diagonally
    for k in range(-16, 24, 4):
        d.line([(k, 0), (k + 15, 15)], fill=mid + (255,), width=1)
        d.line([(k + 1, 0), (k + 16, 15)], fill=light + (255,), width=1)
        d.line([(k - 1, 0), (k + 14, 15)], fill=shade + (255,), width=1)
    # quill shafts
    for k in range(-8, 20, 8):
        d.line([(k, 0), (k + 10, 10)], fill=deep + (255,), width=1)
    # torn feather notches
    for x, y in ((4, 6), (11, 3), (7, 12), (13, 10), (2, 13)):
        px(d, x, y, shade + (255,))
    return im


def bone_tile(base, light, mid, shade, deep) -> Image.Image:
    im = Image.new("RGBA", (16, 16), base + (255,))
    d = ImageDraw.Draw(im)
    for k in range(-16, 24, 5):
        d.line([(k, 0), (k + 15, 15)], fill=mid + (255,), width=1)
        d.line([(k + 2, 0), (k + 17, 15)], fill=light + (255,), width=1)
    for k in range(-12, 24, 9):
        d.line([(k, 15), (k + 15, 0)], fill=shade + (255,), width=1)
    # age cracks
    d.line([(3, 2), (6, 5)], fill=deep + (255,))
    d.line([(6, 5), (5, 8)], fill=deep + (255,))
    d.line([(10, 10), (12, 13)], fill=deep + (255,))
    for x, y in ((2, 6), (9, 2), (14, 7), (8, 13)):
        px(d, x, y, light + (255,))
    return im


def metal_tile() -> Image.Image:
    """32x16 dark gunmetal armor plate with panel seams, bevels, rivets and scratches."""
    base = (43, 50, 60, 255)
    dark = (29, 35, 44, 255)
    mid = (58, 69, 82, 255)
    hi = (86, 100, 116, 255)
    edge = (122, 139, 158, 255)
    teal = (42, 86, 98, 255)
    im = Image.new("RGBA", (32, 16), base)
    d = ImageDraw.Draw(im)
    # pixel-level mottling
    for y in range(16):
        for x in range(32):
            h = (x * 17 + y * 29 + (x * y) % 7) % 23
            if h == 0:
                px(d, x, y, mid)
            elif h == 1:
                px(d, x, y, dark)
            elif h == 2:
                px(d, x, y, teal)
    # panel seams (horizontal + vertical) with bevel highlight
    for x0 in (0, 16):
        d.line([(x0, 0), (x0, 15)], fill=dark)
        d.line([(x0 + 1, 0), (x0 + 1, 15)], fill=mid)
    d.line([(0, 8), (31, 8)], fill=dark)
    d.line([(0, 9), (31, 9)], fill=mid)
    # top/bottom bevel hints
    d.line([(0, 0), (31, 0)], fill=hi)
    d.line([(0, 15), (31, 15)], fill=dark)
    # rivets at panel corners
    for x, y in ((2, 2), (13, 2), (2, 6), (13, 6), (18, 2), (29, 2), (18, 6), (29, 6),
                 (2, 11), (13, 11), (2, 13), (13, 13), (18, 11), (29, 11), (18, 13), (29, 13)):
        px(d, x, y, dark)
        px(d, x + 1, y, edge)
        px(d, x, y + 1, hi)
    # scratches
    d.line([(5, 4), (9, 4)], fill=mid)
    d.line([(22, 4), (25, 5)], fill=mid)
    d.line([(19, 12), (24, 12)], fill=dark)
    d.line([(6, 12), (7, 13)], fill=hi)
    # small teal warning pip
    px(d, 15, 11, edge)
    px(d, 16, 11, teal)
    return im


def glow_tile(size_w: int, size_h: int, bright_box: tuple[int, int, int, int], line_density: int) -> Image.Image:
    """Emissive tile on transparent background: bright top-left node + branching crack lines."""
    im = Image.new("RGBA", (size_w, size_h), TRANSPARENT)
    d = ImageDraw.Draw(im)
    bx, by, bw, bh = bright_box
    cores = [(255, 255, 255, 255), (224, 247, 255, 255), (165, 243, 252, 255), (103, 232, 249, 255), (56, 189, 248, 255)]
    for y in range(by, min(size_h, by + bh)):
        for x in range(bx, min(size_w, bx + bw)):
            # hot core at top-left, cooling toward the edge
            t = ((x - bx) * 5 + (y - by) * 7 + x * y) % 11
            if x < bx + 2 and y < by + 2:
                c = cores[0]
            elif t < 2:
                c = cores[0]
            elif t < 5:
                c = cores[1]
            elif t < 8:
                c = cores[2]
            elif t < 10:
                c = cores[3]
            else:
                c = cores[4]
            im.putpixel((x, y), c)
    # branching cracks across the rest of the tile
    for y in range(2, size_h):
        for x in range(2, size_w):
            if bx <= x < bx + bw and by <= y < by + bh:
                continue
            v = (x * 3 + y * 5 + (x ^ y) * 2) % line_density
            if v == 0:
                im.putpixel((x, y), cores[(x + y) % len(cores)])
            elif v == 1:
                im.putpixel((x, y), cores[(x + y + 2) % len(cores)])
    # explicit bright crack nodes
    for cx, cy in ((size_w // 2, min(size_h - 2, 5)), (min(size_w - 3, 7), size_h - 3)):
        if 0 <= cy < size_h:
            im.putpixel((cx, cy), cores[0])
            if cx + 1 < size_w:
                im.putpixel((cx + 1, cy), cores[2])
            if cy + 1 < size_h:
                im.putpixel((cx, cy + 1), cores[3])
    return im


def build_armored_cow(vanilla_cow_path: str, stage2_cow_path: str) -> Image.Image:
    """Rebuild a full 64x32 cow skin from the vanilla alpha mask using the Stage2 palette."""
    vanilla = Image.open(vanilla_cow_path).convert("RGBA")
    stage2 = Image.open(stage2_cow_path).convert("RGBA")
    if vanilla.size != (64, 32):
        raise ValueError(f"Unexpected vanilla cow size: {vanilla.size}")
    if stage2.size != (64, 32):
        raise ValueError(f"Unexpected Stage2 cow size: {stage2.size}")

    # Stage2 palette (dominant colours sampled from the supplied armored_cow.png)
    dark_hide = (74, 47, 35, 255)
    deep_hide = (38, 27, 24, 255)
    mid_hide = (116, 76, 52, 255)
    tan = (166, 119, 78, 255)
    cream = (215, 174, 126, 255)
    armor_dark = (31, 36, 45, 255)
    armor_mid = (50, 60, 72, 255)
    energy = (40, 218, 207, 255)
    energy_hi = (165, 243, 252, 255)

    out = Image.new("RGBA", (64, 32), TRANSPARENT)
    for y in range(32):
        for x in range(64):
            r, g, b, a = vanilla.getpixel((x, y))
            if a == 0:
                continue
            lum = (r * 299 + g * 587 + b * 114) // 1000
            h = (x * 13 + y * 7 + (x * y) % 5) % 19
            # pink udder -> warm cream leather
            if r > g + 35 and r > b + 35:
                c = cream if (x + y) % 3 else tan
            # greys (vanilla horn/hoof areas) -> dark gunmetal armor trim
            elif abs(r - g) < 12 and abs(g - b) < 12:
                if lum > 170:
                    c = armor_mid
                elif lum > 120:
                    c = armor_dark
                else:
                    c = deep_hide
                if (x + y) % 11 == 0:
                    c = armor_mid
            # light hide patches -> Stage2 cream / tan
            elif lum > 140:
                c = cream if h < 8 else tan if h < 15 else mid_hide
            # dark hide -> Stage2 dark / mid brown with a few armor-dark spots
            else:
                if h < 6:
                    c = dark_hide
                elif h < 11:
                    c = armor_dark if h == 10 else deep_hide
                elif h < 16:
                    c = mid_hide
                else:
                    c = tan if h == 18 else dark_hide
            out.putpixel((x, y), c)

    # deterministic cyan energy cracks along hide patch borders / dark regions
    cracks = 0
    for y in range(32):
        for x in range(64):
            if out.getpixel((x, y))[3] == 0:
                continue
            # find an opaque neighbor with a very different luminance => patch boundary
            r, g, b, _ = out.getpixel((x, y))
            lum = (r + g + b) // 3
            boundary = False
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < 64 and 0 <= ny < 32:
                    pr, pg, pb, pa = out.getpixel((nx, ny))
                    if pa and abs(((pr + pg + pb) // 3) - lum) > 55:
                        boundary = True
                        break
            if boundary and (x * 5 + y * 11) % 17 == 0 and cracks < 28:
                out.putpixel((x, y), energy_hi if (x + y) % 3 == 0 else energy)
                cracks += 1
    if cracks < 12:
        for y in range(32):
            for x in range(64):
                if out.getpixel((x, y))[3] and (x * 3 + y * 7) % 29 == 0:
                    out.putpixel((x, y), energy)
                    cracks += 1
                    if cracks >= 20:
                        break
            if cracks >= 20:
                break
    return out


def write_png(im: Image.Image, path: str) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    im.save(path)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--stage2", required=True, help="Extracted GeneCore_Mutant_Mobs_Stage2.zip directory")
    ap.add_argument("--vanilla", required=True, help="Directory containing vanilla chicken/cow/sheep PNGs")
    ap.add_argument("--out", required=True, help="Output assets/genecore/textures/entity directory")
    args = ap.parse_args()

    s2 = os.path.join(args.stage2, "assets", "genecore", "textures", "entity")
    os.makedirs(args.out, exist_ok=True)

    # 1) validated Stage2 base skins, copied verbatim
    for name in ("crystal_chicken.png", "crystal_sheep.png"):
        shutil.copyfile(os.path.join(s2, name), os.path.join(args.out, name))

    # 2) rebuilt full-UV armored cow skin
    cow = build_armored_cow(os.path.join(args.vanilla, "cow.png"), os.path.join(s2, "armored_cow.png"))
    write_png(cow, os.path.join(args.out, "armored_cow.png"))

    # 3) addon / glow atlases (all 64x32 to match Minecraft's entity atlas size)
    crystal_bright = crystal_tile((242, 247, 255), (255, 255, 255), (220, 236, 250), (185, 210, 235), (143, 176, 208), (232, 221, 255))
    crystal_accent = crystal_tile((198, 216, 236), (236, 246, 255), (176, 201, 226), (142, 172, 204), (108, 140, 176), (224, 212, 255))
    feather = feather_tile((244, 241, 234), (255, 253, 246), (224, 219, 207), (198, 191, 176), (164, 155, 138))
    bone = bone_tile((232, 220, 194), (247, 239, 217), (212, 196, 164), (196, 178, 144), (142, 124, 94))
    metal = metal_tile()
    wool_crystal = crystal_tile((246, 242, 255), (255, 255, 255), (226, 217, 247), (205, 191, 236), (177, 156, 217), (194, 240, 255))

    # chicken parts: A(0,0) primary, B(16,0) accent, C(32,0) feather; Stage 3 adds
    # metal armor plate tile at (48,0) and bone spike tile at (0,16) for armor/spike genes.
    chicken_parts = Image.new("RGBA", (64, 32), TRANSPARENT)
    chicken_parts.paste(crystal_bright, (0, 0))
    chicken_parts.paste(crystal_accent, (16, 0))
    chicken_parts.paste(feather, (32, 0))
    chicken_parts.paste(metal.crop((0, 0, 16, 16)), (48, 0))
    chicken_parts.paste(bone, (0, 16))
    write_png(chicken_parts, os.path.join(args.out, "crystal_chicken_parts.png"))

    # chicken glow: bright node top-left 5x5, fracture lines across 16x16
    chicken_glow = Image.new("RGBA", (64, 32), TRANSPARENT)
    chicken_glow.paste(glow_tile(16, 16, (0, 0, 5, 5), 7), (0, 0))
    write_png(chicken_glow, os.path.join(args.out, "crystal_chicken_glow.png"))

    # cow parts: MetalDark (0,0 32x16), Bone (32,0), Crystal (48,0), Feather (32,16)
    cow_parts = Image.new("RGBA", (64, 32), TRANSPARENT)
    cow_parts.paste(metal, (0, 0))
    cow_parts.paste(bone, (32, 0))
    cow_parts.paste(crystal_bright, (48, 0))
    cow_parts.paste(feather, (32, 16))
    write_png(cow_parts, os.path.join(args.out, "armored_cow_parts.png"))

    # cow glow: rows 0..3 across 32x16 bright (crack strips / eyes), rows 4..15 transparent with cracks
    cow_glow = Image.new("RGBA", (64, 32), TRANSPARENT)
    cow_glow.paste(glow_tile(32, 16, (0, 0, 32, 4), 5), (0, 0))
    write_png(cow_glow, os.path.join(args.out, "armored_cow_glow.png"))

    # sheep parts: A(0,0) primary crystal, B(16,0) accent crystal, C(32,0) wool crystal;
    # Stage 3 adds metal armor plate tile at (48,0) and bone spike tile at (0,16).
    sheep_parts = Image.new("RGBA", (64, 32), TRANSPARENT)
    sheep_parts.paste(crystal_bright, (0, 0))
    sheep_parts.paste(crystal_accent, (16, 0))
    sheep_parts.paste(wool_crystal, (32, 0))
    sheep_parts.paste(metal.crop((0, 0, 16, 16)), (48, 0))
    sheep_parts.paste(bone, (0, 16))
    write_png(sheep_parts, os.path.join(args.out, "crystal_sheep_parts.png"))

    sheep_glow = Image.new("RGBA", (64, 32), TRANSPARENT)
    sheep_glow.paste(glow_tile(16, 16, (0, 0, 5, 5), 7), (0, 0))
    write_png(sheep_glow, os.path.join(args.out, "crystal_sheep_glow.png"))

    print("Stage-2 textures written to", args.out)


if __name__ == "__main__":
    main()