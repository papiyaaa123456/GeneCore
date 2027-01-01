#!/usr/bin/env python3
"""Generate Stage 17 data-driven JSON resources (recipes, loot tables, mining tag).

This script is deterministic and only creates Stage 17 resources; it refuses to overwrite
pre-existing recipe/loot-table files so earlier-stage content is never silently replaced.
"""
from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
RECIPE_DIR = RES / "data/genecore/recipe"
LOOT_DIR = RES / "data/genecore/loot_table/blocks"
PICKAXE_TAG = RES / "data/minecraft/tags/block/mineable/pickaxe.json"

BLOCK_IDS = [
    "gene_editor", "gene_extractor", "pcr_cycler", "reverse_transcription_machine",
    "electrophoresis_unit", "vector_assembly_bench", "gene_scanner", "embryo_culture_chamber",
    "incubator", "embryo_incubator", "bio_generator", "gene_analyzer", "automation_controller",
    "gene_stabilizer", "gene_bank", "hybrid_analyzer", "energy_calibrator",
]

# Stage 17: twelve missing survival crafting recipes, tiered from basic lab equipment to late machines.
MACHINE_RECIPES = {
    "bio_generator": [
        "minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:copper_ingot",
        "minecraft:copper_ingot", "minecraft:furnace", "minecraft:redstone", "minecraft:glass",
    ],
    "gene_extractor": [
        "minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:copper_ingot",
        "minecraft:glass", "genecore:sample_tube", "minecraft:redstone",
    ],
    "gene_scanner": [
        "genecore:portable_scanner", "minecraft:iron_ingot", "minecraft:glass", "minecraft:redstone",
    ],
    "pcr_cycler": [
        "minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:copper_ingot",
        "minecraft:glass", "minecraft:redstone", "genecore:pcr_primer",
    ],
    "reverse_transcription_machine": [
        "minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:copper_ingot",
        "minecraft:glass", "minecraft:redstone", "genecore:reverse_transcriptase",
    ],
    "electrophoresis_unit": [
        "minecraft:glass", "minecraft:glass_pane", "minecraft:glass_pane",
        "minecraft:copper_ingot", "minecraft:copper_ingot", "minecraft:redstone", "genecore:buffer",
    ],
    "vector_assembly_bench": [
        "minecraft:iron_ingot", "minecraft:iron_ingot", "minecraft:glass", "minecraft:redstone",
        "genecore:dna_ligase", "genecore:vector_backbone",
    ],
    "gene_analyzer": [
        "genecore:gene_scanner", "minecraft:amethyst_shard", "minecraft:amethyst_shard",
        "minecraft:redstone", "minecraft:glass",
    ],
    "gene_editor": [
        "minecraft:iron_block", "minecraft:redstone_block", "minecraft:glass",
        "minecraft:amethyst_shard", "minecraft:amethyst_shard", "genecore:gene_scanner",
    ],
    "embryo_culture_chamber": [
        "minecraft:iron_block", "minecraft:redstone_block", "minecraft:glass", "minecraft:glass",
        "genecore:culture_medium", "genecore:culture_medium", "genecore:vector_assembly_bench",
    ],
    "embryo_incubator": [
        "minecraft:iron_block", "minecraft:redstone_block", "minecraft:glass", "minecraft:glass",
        "genecore:culture_medium", "genecore:gene_editor",
    ],
    "incubator": [
        "minecraft:iron_block", "minecraft:redstone_block", "minecraft:glass", "minecraft:glass",
        "genecore:culture_medium", "minecraft:gold_ingot", "minecraft:amethyst_shard",
    ],
}

# Stage 17: core genes come from tech-gated advanced extraction (never a cheap crafting-table recipe).
# Exactly three output stacks per recipe fit the extractor's three output slots.
CORE_EXTRACTIONS = {
    "gene_extraction_core_glow": {
        "input": "genecore:chicken_sample",
        "required_tech": "gene_analysis",
        "outputs": [
            ("genecore:dna", 1.0, {"genecore:gene": "chicken_feather"}),
            ("genecore:protein", 1.0, None),
            ("genecore:gene_glow", 0.35, None),
        ],
    },
    "gene_extraction_core_swift": {
        "input": "minecraft:feather",
        "required_tech": "chicken_breeding",
        "outputs": [
            ("genecore:dna", 0.8, {"genecore:gene": "chicken_feather"}),
            ("genecore:protein", 0.5, None),
            ("genecore:gene_swift", 0.35, None),
        ],
    },
    "gene_extraction_core_armor": {
        "input": "genecore:cow_sample",
        "required_tech": "cow_breeding",
        "outputs": [
            ("genecore:dna", 1.0, {"genecore:gene": "cow_milk"}),
            ("genecore:protein", 1.0, None),
            ("genecore:gene_armor", 0.35, None),
        ],
    },
    "gene_extraction_core_giant": {
        "input": "minecraft:leather",
        "required_tech": "advanced_editing",
        "outputs": [
            ("genecore:dna", 0.8, {"genecore:gene": "cow_hide"}),
            ("genecore:protein", 0.5, None),
            ("genecore:gene_giant", 0.35, None),
        ],
    },
    "gene_extraction_core_crystal": {
        "input": "genecore:sheep_sample",
        "required_tech": "precise_editing",
        "outputs": [
            ("genecore:dna", 1.0, {"genecore:gene": "sheep_wool"}),
            ("genecore:protein", 1.0, None),
            ("genecore:gene_crystal", 0.35, None),
        ],
    },
    "gene_extraction_core_spike": {
        "input": "minecraft:white_wool",
        "required_tech": "sheep_breeding",
        "outputs": [
            ("genecore:dna", 0.8, {"genecore:gene": "sheep_wool"}),
            ("genecore:protein", 0.4, None),
            ("genecore:gene_spike", 0.35, None),
        ],
    },
}


def write_new(path: Path, obj: object) -> None:
    if path.exists():
        raise SystemExit(f"Refusing to overwrite existing Stage 17 resource: {path}")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def main() -> None:
    for block_id, ingredients in MACHINE_RECIPES.items():
        write_new(RECIPE_DIR / f"{block_id}.json", {
            "type": "minecraft:crafting_shapeless",
            "ingredients": [{"item": item} for item in ingredients],
            "result": {"id": f"genecore:{block_id}", "count": 1},
        })

    for recipe_id, spec in CORE_EXTRACTIONS.items():
        outputs = []
        for item_id, chance, components in spec["outputs"]:
            stack = {"id": item_id, "count": 1}
            if components:
                stack["components"] = components
            outputs.append({"stack": stack, "chance": chance})
        write_new(RECIPE_DIR / f"{recipe_id}.json", {
            "type": "genecore:gene_extraction",
            "input": {"item": spec["input"]},
            "outputs": outputs,
            "energy": 12000,
            "time": 200,
            "required_tech": spec["required_tech"],
        })

    for block_id in BLOCK_IDS:
        write_new(LOOT_DIR / f"{block_id}.json", {
            "type": "minecraft:block",
            "pools": [{
                "rolls": 1,
                "bonus_rolls": 0,
                "entries": [{"type": "minecraft:item", "name": f"genecore:{block_id}"}],
                "conditions": [{"condition": "minecraft:survives_explosion"}],
            }],
            "random_sequence": f"genecore:blocks/{block_id}",
        })

    PICKAXE_TAG.parent.mkdir(parents=True, exist_ok=True)
    PICKAXE_TAG.write_text(json.dumps({
        "replace": False,
        "values": [f"genecore:{block_id}" for block_id in BLOCK_IDS],
    }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
