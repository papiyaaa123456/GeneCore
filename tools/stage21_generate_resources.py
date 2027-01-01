"""Generate Stage 21 GUI textures and machine resource JSONs (deterministic, no Minecraft launch)."""
from __future__ import annotations

import json
import shutil
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src" / "main" / "resources"
ASSETS = RES / "assets" / "genecore"
DATA = RES / "data" / "genecore"

GUI_DIR = ASSETS / "textures" / "gui"
BLOCK_TEX = ASSETS / "textures" / "block"

# id -> (slot positions matching MachineLayout, bar rect, window rect or None, accent color, source block textures)
MACHINES = {
    "dna_editor": {
        "slots": [(20, 24), (56, 24), (92, 24), (128, 24)],
        "bar": (52, 54, 72, 8),
        "window": None,
        "accent": (86, 210, 224),
        "source": "gene_editor",
    },
    "dna_replicator_basic": {
        "slots": [(22, 18), (22, 42), (44, 18), (134, 30)],
        "bar": (72, 22, 56, 12),
        "window": (72, 38, 56, 28),
        "accent": (93, 224, 180),
        "source": "pcr_cycler",
    },
    "dna_replicator_advanced": {
        "slots": [(22, 18), (22, 42), (44, 18), (134, 30)],
        "bar": (72, 22, 56, 12),
        "window": (72, 38, 56, 28),
        "accent": (122, 168, 255),
        "source": "pcr_cycler",
    },
    "dna_transcriber": {
        "slots": [(26, 30)],
        "bar": (56, 34, 34, 10),
        "window": None,
        "accent": (240, 178, 78),
        "source": "reverse_transcription_machine",
    },
    "protein_synthesizer": {
        "slots": [(134, 30)],
        "bar": (56, 34, 34, 10),
        "window": None,
        "accent": (180, 128, 246),
        "source": "vector_assembly_bench",
    },
}

BG = (27, 39, 48, 255)
BG_INNER = (36, 53, 65, 255)
BORDER_LIGHT = (126, 160, 172, 255)
BORDER_DARK = (12, 18, 22, 255)
SLOT_FILL = (13, 21, 27, 255)
SLOT_EDGE = (62, 86, 98, 255)
SLOT_HI = (88, 118, 130, 255)


def draw_gui(mid: str, spec: dict) -> None:
    img = Image.new("RGBA", (176, 166), BG)
    d = ImageDraw.Draw(img)
    # panel border and inner bevel
    d.rectangle([0, 0, 175, 165], outline=BORDER_DARK)
    d.rectangle([1, 1, 174, 164], outline=BORDER_LIGHT)
    d.rectangle([3, 3, 172, 162], outline=(47, 70, 82, 255))
    d.rectangle([4, 4, 171, 161], fill=BG_INNER)
    accent = spec["accent"]
    # top header strip accent line
    d.line([(5, 16), (170, 16)], fill=(24, 36, 44, 255))
    d.line([(5, 17), (170, 17)], fill=accent + (180,))
    # energy bar frame (9,17,8,52)
    d.rectangle([7, 15, 19, 70], fill=BORDER_DARK)
    d.rectangle([8, 16, 18, 69], fill=SLOT_FILL, outline=SLOT_EDGE)
    d.line([(9, 17), (9, 68)], fill=(40, 58, 68, 255))
    # progress bar frame
    bx, by, bw, bh = spec["bar"]
    d.rectangle([bx - 2, by - 2, bx + bw + 1, by + bh + 1], fill=BORDER_DARK)
    d.rectangle([bx - 1, by - 1, bx + bw, by + bh], fill=SLOT_FILL, outline=SLOT_EDGE)
    # optional visual window
    win = spec["window"]
    if win is not None:
        wx, wy, ww, wh = win
        d.rectangle([wx - 2, wy - 2, wx + ww + 1, wy + wh + 1], fill=BORDER_DARK)
        d.rectangle([wx - 1, wy - 1, wx + ww, wy + wh], fill=(14, 24, 31, 255), outline=SLOT_EDGE)
        # small PCR-like bars inside window
        for i, c in enumerate([(224, 82, 62), (224, 169, 60), (53, 198, 214)]):
            px = wx + 3 + i * 17
            d.rectangle([px, wy + wh - 12, px + 12, wy + wh - 5], fill=c + (190,))
        d.rectangle([wx + 4, wy + 5, wx + ww - 5, wy + 6], fill=accent + (160,))
    # slots (frame 18x18 around 16x16 item area at x,y)
    for sx, sy in spec["slots"]:
        d.rectangle([sx - 1, sy - 1, sx + 16, sy + 16], fill=SLOT_EDGE)
        d.rectangle([sx, sy, sx + 15, sy + 15], fill=SLOT_FILL)
        d.line([(sx, sy), (sx + 15, sy)], fill=(7, 11, 14, 255))
        d.line([(sx, sy), (sx, sy + 15)], fill=(7, 11, 14, 255))
        d.line([(sx + 16, sy + 1), (sx + 16, sy + 16)], fill=SLOT_HI)
        d.line([(sx + 1, sy + 16), (sx + 16, sy + 16)], fill=SLOT_HI)
    # player inventory + hotbar slots
    for row in range(3):
        for col in range(9):
            sx = 8 + col * 18
            sy = 84 + row * 18
            d.rectangle([sx - 1, sy - 1, sx + 16, sy + 16], fill=SLOT_EDGE)
            d.rectangle([sx, sy, sx + 15, sy + 15], fill=SLOT_FILL)
            d.line([(sx, sy), (sx + 15, sy)], fill=(7, 11, 14, 255))
            d.line([(sx, sy), (sx, sy + 15)], fill=(7, 11, 14, 255))
    for col in range(9):
        sx = 8 + col * 18
        sy = 142
        d.rectangle([sx - 1, sy - 1, sx + 16, sy + 16], fill=SLOT_EDGE)
        d.rectangle([sx, sy, sx + 15, sy + 15], fill=SLOT_FILL)
        d.line([(sx, sy), (sx + 15, sy)], fill=(7, 11, 14, 255))
        d.line([(sx, sy), (sx, sy + 15)], fill=(7, 11, 14, 255))
    # separator line above hotbar
    d.line([(7, 140), (168, 140)], fill=(47, 70, 82, 255))
    img.save(GUI_DIR / f"{mid}.png")


def write_json(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def copy_block_textures(mid: str, source: str) -> None:
    for suffix in ("front", "front_active", "side", "top"):
        src = BLOCK_TEX / f"{source}_{suffix}.png"
        dst = BLOCK_TEX / f"{mid}_{suffix}.png"
        if not src.exists():
            raise FileNotFoundError(src)
        shutil.copyfile(src, dst)


def write_machine_resources(mid: str) -> None:
    write_json(ASSETS / "blockstates" / f"{mid}.json", {
        "variants": {
            "active=false,facing=north": {"model": f"genecore:block/{mid}"},
            "active=false,facing=east": {"model": f"genecore:block/{mid}", "y": 90},
            "active=false,facing=south": {"model": f"genecore:block/{mid}", "y": 180},
            "active=false,facing=west": {"model": f"genecore:block/{mid}", "y": 270},
            "active=true,facing=north": {"model": f"genecore:block/{mid}_active"},
            "active=true,facing=east": {"model": f"genecore:block/{mid}_active", "y": 90},
            "active=true,facing=south": {"model": f"genecore:block/{mid}_active", "y": 180},
            "active=true,facing=west": {"model": f"genecore:block/{mid}_active", "y": 270},
        }
    })
    for active in (False, True):
        suffix = "_active" if active else ""
        write_json(ASSETS / "models" / "block" / f"{mid}{suffix}.json", {
            "parent": "minecraft:block/cube",
            "textures": {
                "north": f"genecore:block/{mid}_front{'_active' if active else ''}",
                "east": f"genecore:block/{mid}_side",
                "south": f"genecore:block/{mid}_side",
                "west": f"genecore:block/{mid}_side",
                "up": f"genecore:block/{mid}_top",
                "down": f"genecore:block/{mid}_side",
                "particle": f"genecore:block/{mid}_side",
            },
        })
    write_json(ASSETS / "models" / "item" / f"{mid}.json", {"parent": f"genecore:block/{mid}"})
    write_json(DATA / "loot_table" / "blocks" / f"{mid}.json", {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1,
            "bonus_rolls": 0,
            "entries": [{"type": "minecraft:item", "name": f"genecore:{mid}"}],
            "conditions": [{"condition": "minecraft:survives_explosion"}],
        }],
        "random_sequence": f"genecore:blocks/{mid}",
    })


RECIPES = {
    "dna_editor": ["minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:glass", "minecraft:redstone",
                   "genecore:pcr_primer", "genecore:dna_ligase"],
    "dna_replicator_basic": ["minecraft:iron_ingot", "minecraft:glass", "minecraft:redstone",
                             "genecore:polymerase", "genecore:buffer"],
    "dna_replicator_advanced": ["genecore:dna_replicator_basic", "minecraft:gold_ingot", "minecraft:diamond",
                                "minecraft:redstone_block", "genecore:polymerase", "genecore:buffer"],
    "dna_transcriber": ["minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:glass", "minecraft:redstone",
                        "genecore:reverse_transcriptase", "genecore:buffer"],
    "protein_synthesizer": ["minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:glass",
                             "minecraft:redstone_block", "genecore:culture_medium", "genecore:vector_backbone"],
}


def write_recipes() -> None:
    for mid, ingredients in RECIPES.items():
        write_json(DATA / "recipe" / f"{mid}.json", {
            "type": "minecraft:crafting_shapeless",
            "ingredients": [{"item": i} for i in ingredients],
            "result": {"id": f"genecore:{mid}", "count": 1},
        })
    write_json(DATA / "recipe" / "dna_combination.json", {
        "type": "genecore:dna_combination",
        "category": "misc",
    })


def main() -> None:
    for mid, spec in MACHINES.items():
        draw_gui(mid, spec)
        copy_block_textures(mid, spec["source"])
        write_machine_resources(mid)
    write_recipes()
    print("stage21 resources generated:", len(MACHINES), "machines")


if __name__ == "__main__":
    main()
