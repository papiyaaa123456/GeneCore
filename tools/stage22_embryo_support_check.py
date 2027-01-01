#!/usr/bin/env python3
"""Stage 22 embryo support-range consistency check (static, no Minecraft launch)."""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
JAVA = ROOT / "src/main/java/com/genecore"
RES = ROOT / "src/main/resources"
ASSETS = RES / "assets/genecore"
DATA = RES / "data/genecore"

SPECIES = ["chicken", "cow", "sheep", "horse", "villager"]

errors = []
checks = 0


def check(ok, msg):
    global checks
    checks += 1
    if not ok:
        errors.append(msg)


def read(path):
    return path.read_text(encoding="utf-8")


# 1. Registration / creative tab / textures / models / localization for all five embryos.
mod_items = read(JAVA / "registry/ModItems.java")
creative = read(JAVA / "registry/ModCreativeTab.java")
zh = json.loads(read(ASSETS / "lang/zh_cn.json"))
en = json.loads(read(ASSETS / "lang/en_us.json"))
for species in SPECIES:
    item_id = f"{species}_embryo"
    check(f'"{item_id}"' in mod_items, f"ModItems missing registration: {item_id}")
    check(f"ModItems.{species.upper()}_EMBRYO.get()" in creative, f"creative tab missing: {item_id}")
    check((ASSETS / f"models/item/{item_id}.json").is_file(), f"missing model: {item_id}")
    check((ASSETS / f"textures/item/{item_id}.png").is_file(), f"missing texture: {item_id}")
    check(f"item.genecore.{item_id}" in zh and f"item.genecore.{item_id}" in en,
          f"missing name localization: {item_id}")
    recipe = json.loads(read(DATA / f"recipe/{item_id}.json"))
    check(recipe.get("type") == "minecraft:crafting_shapeless", f"unexpected recipe type: {item_id}")
    ingredients = recipe.get("ingredients", [])
    check(any(i.get("item") == f"genecore:{species}_sample" for i in ingredients),
          f"recipe missing {species}_sample: {item_id}")
    check(any(i.get("item") == "genecore:culture_medium" for i in ingredients),
          f"recipe missing culture_medium: {item_id}")
    check(any(i.get("item") == "minecraft:egg" for i in ingredients),
          f"recipe missing egg: {item_id}")
    check(recipe.get("result", {}).get("id") == f"genecore:{item_id}",
          f"recipe output mismatch: {item_id}")

# 2. Base embryo tag and culture recipe cover all five species.
tag = json.loads(read(DATA / "tags/item/base_embryos.json"))
tag_values = set(tag.get("values", []))
check(tag_values == {f"genecore:{s}_embryo" for s in SPECIES},
      "base_embryos tag must contain exactly five base embryos")
culture = json.loads(read(DATA / "recipe/embryo_culture.json"))
check(culture.get("embryo", {}).get("tag") == "genecore:base_embryos",
      "embryo_culture recipe must consume genecore:base_embryos tag")

# 3. Unified embryo gate covers all five species; hatchable alias shares it.
logic = read(JAVA / "genecore/EmbryoIncubationLogic.java")
check("HATCHABLE_SPECIES" in logic, "EmbryoIncubationLogic missing HATCHABLE_SPECIES")
supported_block = re.search(r"SUPPORTED_SPECIES\s*=\s*Set\.of\((.*?)\);", logic, re.S)
check(supported_block is not None, "cannot locate SUPPORTED_SPECIES block")
if supported_block:
    body = supported_block.group(1)
    for const in ("SPECIES_CHICKEN", "SPECIES_COW", "SPECIES_SHEEP", "SPECIES_HORSE", "SPECIES_VILLAGER"):
        check(const in body, f"SUPPORTED_SPECIES missing {const}")
check("HATCHABLE_SPECIES = SUPPORTED_SPECIES" in logic,
      "HATCHABLE_SPECIES must alias SUPPORTED_SPECIES")
check("public static Outcome validateEmbryo(" in logic, "missing validateEmbryo API")
check("public static boolean isHatchableSpecies(" in logic, "missing isHatchableSpecies API")
check("ExtensionPlatform.isSpeciesSupported" in logic, "extension species fallback missing")

# 4. Direct use item calls the five-species hatch gate; machine paths have no 3-species whitelist.
cultured = read(JAVA / "items/CulturedEmbryoItem.java")
check("EmbryoIncubationLogic.validateEmbryo(" in cultured, "CulturedEmbryoItem must use validateEmbryo")
check("EmbryoIncubationLogic.validate(" not in cultured, "CulturedEmbryoItem still calls old sample gate")
incubator = read(JAVA / "machine/IncubatorBlockEntity.java")
check("EmbryoIncubationLogic" not in incubator, "Incubator machine must not apply Stage 5 sample whitelist")
check("BuiltInRegistries.ENTITY_TYPE.get" in incubator, "Incubator machine must resolve arbitrary registered species")
culture_be = read(JAVA / "machine/EmbryoCultureBlockEntity.java")
check("BASE_EMBRYOS" not in culture_be or "ModTags.Items.BASE_EMBRYOS" in culture_be,
      "Embryo culture chamber should accept base_embryos tag")
for banned in ("SPECIES_CHICKEN", "SPECIES_HORSE", "isSupportedSpecies"):
    check(banned not in culture_be, f"Embryo culture chamber unexpectedly hardcodes {banned}")

# 5. Player-facing embryo/sample messages no longer claim three-species-only support.
for key in ("message.genecore.embryo_incubator.unsupported", "gui.genecore.status.unsupported_sample"):
    msg_zh = zh.get(key, "")
    msg_en = en.get(key, "")
    check("鸡、牛、羊" not in msg_zh and "chicken, cow, sheep" not in msg_en.lower(),
          f"{key} still claims three-species-only support")

# 6. Stage 5 logic test covers five-species validation and hatch gate.
test_src = read(ROOT / "src/test/java/com/genecore/GeneCoreStage5LogicTest.java")
for token in ("validateEmbryo(GeneCatalog.SPECIES_HORSE", "validateEmbryo(GeneCatalog.SPECIES_VILLAGER",
              "validate(GeneCatalog.SPECIES_HORSE, true", "validate(GeneCatalog.SPECIES_VILLAGER, true",
              "isHatchableSpecies"):
    check(token in test_src, f"Stage5 logic test missing: {token}")

print(json.dumps({"errors": errors, "checks": checks, "status": "passed" if not errors else "failed"},
                 ensure_ascii=False))
raise SystemExit(1 if errors else 0)
