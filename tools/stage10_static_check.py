#!/usr/bin/env python3
"""Stage 10 static verification: stability/mutation logic wiring, Gene Stabilizer, resources.

Does NOT launch Minecraft, does NOT run a game test and does NOT package any JAR.
"""
import argparse
import hashlib
import json
import re
from pathlib import Path

from PIL import Image

PLACEHOLDERS = {
    "textures/block/gene_stabilizer_front.png": ((16, 16), "gene stabilizer front (idle)"),
    "textures/block/gene_stabilizer_front_active.png": ((16, 16), "gene stabilizer front (active)"),
    "textures/block/gene_stabilizer_side.png": ((16, 16), "gene stabilizer side/bottom/particle"),
    "textures/block/gene_stabilizer_top.png": ((16, 16), "gene stabilizer top"),
    "textures/gui/gene_stabilizer.png": ((176, 166), "gene stabilizer GUI panel base (text/buttons/bars drawn by code)"),
    "textures/item/stability_catalyst.png": ((16, 16), "stability_catalyst item icon"),
    "textures/item/mutation_sample.png": ((16, 16), "mutation_sample item icon"),
    "textures/item/stability_serum.png": ((16, 16), "stability_serum item icon"),
    "textures/item/mutation_record.png": ((16, 16), "mutation_record item icon"),
}
NEW_ITEMS = ["stability_catalyst", "mutation_sample", "stability_serum"]
NEW_RECIPES = ["stability_catalyst", "stability_serum", "mutation_sample", "mutation_record", "gene_stabilizer"]
STAGE10_LANG_KEYS = [
    "block.genecore.gene_stabilizer", "container.genecore.gene_stabilizer",
    "item.genecore.stability_catalyst", "item.genecore.mutation_sample", "item.genecore.stability_serum",
    "tooltip.genecore.stability_catalyst", "tooltip.genecore.mutation_sample", "tooltip.genecore.stability_serum",
    "tooltip.genecore.stability_serum.usage", "tooltip.genecore.mutation_record",
    "tooltip.genecore.mutation_record.usage", "gui.genecore.status.stability_max",
    "tooltip.genecore.sample.stability", "tooltip.genecore.embryo.stability",
    "message.genecore.scanner.gene_stability", "message.genecore.gene_editor.mutated",
    "message.genecore.gene_injection.mutated", "message.genecore.stability_serum.no_profile",
    "message.genecore.stability_serum.max", "message.genecore.stability_serum.success",
    "message.genecore.gene_stabilizer.complete", "message.genecore.mutation_record.empty",
    "message.genecore.mutation_record.header", "message.genecore.mutation_record.line",
    "message.genecore.mutation_record.stability_header", "message.genecore.mutation_record.stability_line",
    "gui.genecore.gene_stabilizer.stability", "gui.genecore.codex.mutation.record",
    "gui.genecore.codex.stability.record", "gui.genecore.codex.stability.high",
    "gui.genecore.codex.stability.medium", "gui.genecore.codex.stability.low",
    "gui.genecore.codex.mutation.source.breeding", "gui.genecore.codex.mutation.source.gene_editing",
    "gui.genecore.codex.mutation.source.embryo_culture", "gui.genecore.codex.mutation.source.embryo_incubator",
    "gui.genecore.codex.mutation.source.natural", "gui.genecore.codex.mutation.source.gene_injection",
    "gui.genecore.codex.mutation.source.gene_stabilizer", "gui.genecore.codex.mutation.source.stability_serum",
    "gui.genecore.codex.mutation.source.unknown",
]
PLACEHOLDER_COUNTS = {
    "tooltip.genecore.stability_serum.usage": 2,
    "tooltip.genecore.sample.stability": 1, "tooltip.genecore.embryo.stability": 1,
    "message.genecore.scanner.gene_stability": 2, "message.genecore.gene_editor.mutated": 1,
    "message.genecore.gene_injection.mutated": 1, "message.genecore.stability_serum.max": 1,
    "message.genecore.stability_serum.success": 2, "message.genecore.gene_stabilizer.complete": 2,
    "message.genecore.mutation_record.header": 1, "message.genecore.mutation_record.line": 4,
    "message.genecore.mutation_record.stability_header": 1, "message.genecore.mutation_record.stability_line": 4,
    "gui.genecore.gene_stabilizer.stability": 2, "gui.genecore.codex.mutation.record": 3,
    "gui.genecore.codex.stability.record": 3,
}
REQUIRED_CLASSES = [
    "genecore/GeneStability.java", "genecore/MutationRiskEngine.java",
    "machine/GeneStabilizerLogic.java", "machine/GeneStabilizerBlock.java",
    "machine/GeneStabilizerBlockEntity.java", "machine/GeneStabilizerMenu.java",
    "client/GeneStabilizerScreen.java", "items/StabilitySerumItem.java",
    "items/MutationRecordItem.java",
]


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest().upper()


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=str(Path(__file__).resolve().parent.parent))
    ap.add_argument("--json-out", default=None)
    args = ap.parse_args()
    root = Path(args.root).resolve()
    assets = root / "src/main/resources/assets/genecore"
    data = root / "src/main/resources/data/genecore"
    java = root / "src/main/java/com/genecore"
    test = root / "src/test/java/com/genecore"
    errors: list[str] = []
    checks: dict = {}

    def check(ok: bool, msg: str) -> None:
        if not ok:
            errors.append(msg)

    def text_of(rel: str) -> str:
        p = java / rel
        return p.read_text(encoding="utf-8") if p.is_file() else ""

    # 1. Stage 10 official pixel-art textures (replacing pure-black placeholders; exact paths/sizes).
    tex_report = {}
    for rel, ((w, h), purpose) in PLACEHOLDERS.items():
        path = assets / rel
        check(path.is_file(), f"missing Stage 10 texture {rel}")
        if not path.is_file():
            continue
        with Image.open(path) as img:
            mode = img.mode
            size = img.size
            px = list(img.convert("RGBA").getdata())
            unique_colors = len(set(px))
            is_pure_black = (unique_colors == 1 and px[0] == (0, 0, 0, 255))
            check(mode == "RGBA", f"{rel} mode {mode} != RGBA")
            check(size == (w, h), f"{rel} size {size} != {(w, h)}")
            check(not is_pure_black, f"{rel} is still pure opaque black placeholder")
            if rel.startswith(("textures/block/", "textures/gui/")):
                check(all(p[3] == 255 for p in px), f"{rel} block/GUI texture must be fully opaque RGBA")
            else:
                check(any(p[3] == 0 for p in px), f"{rel} item icon must keep a transparent background")
                check(any(p[3] == 255 and (p[0] or p[1] or p[2]) for p in px), f"{rel} item icon has no opaque artwork")
            check(unique_colors >= (6 if rel.startswith("textures/gui/") else (12 if rel.startswith("textures/block/") else 6)),
                  f"{rel} has too few colors for official pixel art ({unique_colors})")
        tex_report[rel] = {"size": [w, h], "mode": mode, "unique_colors": unique_colors,
                           "sha256": sha256(path), "purpose": purpose, "status": "OFFICIAL_PIXEL_ART"}
    checks["stage10_art_textures"] = {
        "count": len(tex_report),
        "all_official_art": all(v["status"] == "OFFICIAL_PIXEL_ART" for v in tex_report.values()),
        "sizes_unchanged": all(v["size"] == ([176, 166] if rel.startswith("textures/gui/") else [16, 16])
                               for rel, v in tex_report.items()),
        "files": tex_report,
    }
    check(len(tex_report) == 9, f"expected 9 Stage 10 textures, got {len(tex_report)}")
    mutation_record_model = assets / "models/item/mutation_record.json"
    check(mutation_record_model.is_file(), "missing existing item model mutation_record.json")
    if mutation_record_model.is_file():
        check(json.loads(mutation_record_model.read_text(encoding="utf-8")).get("textures", {}).get("layer0")
              == "genecore:item/mutation_record", "mutation_record item model layer0 mismatch")

    # 2. JSON resources, models and blockstate.
    json_files = sorted((root / "src/main/resources").rglob("*.json"))
    parse_errors = []
    for jf in json_files:
        try:
            json.loads(jf.read_text(encoding="utf-8"))
        except Exception as exc:
            parse_errors.append(f"{jf.relative_to(root)}: {exc}")
    check(not parse_errors, f"resource JSON parse errors: {parse_errors}")
    checks["json_files_parsed"] = len(json_files)

    def texture_file_for(ref: str) -> Path | None:
        if not ref.startswith("genecore:"):
            return None
        return assets / "textures" / (ref.split(":", 1)[1] + ".png")

    bs_path = assets / "blockstates/gene_stabilizer.json"
    check(bs_path.is_file(), "missing blockstates/gene_stabilizer.json")
    if bs_path.is_file():
        variants = json.loads(bs_path.read_text(encoding="utf-8")).get("variants", {})
        check(len(variants) == 8, f"gene_stabilizer blockstate variants {len(variants)} != 8")
        for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            for active, model in (("false", "genecore:block/gene_stabilizer"),
                                  ("true", "genecore:block/gene_stabilizer_active")):
                key = f"active={active},facing={facing}"
                entry = variants.get(key)
                check(entry is not None, f"blockstate missing variant {key}")
                if entry is not None:
                    check(entry.get("model") == model, f"variant {key} model mismatch: {entry}")
                    if y == 0:
                        check("y" not in entry or entry.get("y") == 0, f"variant {key} unexpected y rotation")
                    else:
                        check(entry.get("y") == y, f"variant {key} y rotation != {y}")

    block_models_checked = 0
    for model_name, front in (("gene_stabilizer", "gene_stabilizer_front"),
                              ("gene_stabilizer_active", "gene_stabilizer_front_active")):
        mp = assets / f"models/block/{model_name}.json"
        check(mp.is_file(), f"missing block model {model_name}.json")
        if not mp.is_file():
            continue
        block_models_checked += 1
        model = json.loads(mp.read_text(encoding="utf-8"))
        check(model.get("parent") == "minecraft:block/cube", f"{model_name} parent != minecraft:block/cube")
        tex = model.get("textures", {})
        expected = {"north": f"genecore:block/{front}", "east": "genecore:block/gene_stabilizer_side",
                    "south": "genecore:block/gene_stabilizer_side", "west": "genecore:block/gene_stabilizer_side",
                    "up": "genecore:block/gene_stabilizer_top", "down": "genecore:block/gene_stabilizer_side",
                    "particle": "genecore:block/gene_stabilizer_side"}
        for face, ref in expected.items():
            check(tex.get(face) == ref, f"{model_name} texture {face}={tex.get(face)} != {ref}")
        for face, ref in tex.items():
            tf = texture_file_for(ref)
            check(tf is not None and tf.is_file(), f"{model_name} texture reference missing file: {face}={ref}")

    item_models_checked = 0
    for item in NEW_ITEMS:
        mp = assets / f"models/item/{item}.json"
        check(mp.is_file(), f"missing item model {item}.json")
        if mp.is_file():
            item_models_checked += 1
            model = json.loads(mp.read_text(encoding="utf-8"))
            check(model.get("parent") == "minecraft:item/generated", f"{item} item model parent mismatch")
            layer0 = model.get("textures", {}).get("layer0")
            check(layer0 == f"genecore:item/{item}", f"{item} layer0 mismatch: {layer0}")
            tf = texture_file_for(layer0 or "")
            check(tf is not None and tf.is_file(), f"{item} layer0 texture file missing")
    stabilizer_item = assets / "models/item/gene_stabilizer.json"
    check(stabilizer_item.is_file(), "missing item model gene_stabilizer.json")
    if stabilizer_item.is_file():
        item_models_checked += 1
        model = json.loads(stabilizer_item.read_text(encoding="utf-8"))
        check(model.get("parent") == "genecore:block/gene_stabilizer",
              f"gene_stabilizer item model parent mismatch: {model}")
    checks["models"] = {"blockstate_variants": 8, "block_models": block_models_checked,
                        "item_models_checked": item_models_checked,
                        "gui_texture": "textures/gui/gene_stabilizer.png"}

    # 3. Recipes.
    recipe_dir = data / "recipe"
    recipe_files = sorted(recipe_dir.glob("*.json"))
    checks["recipe_files_total"] = len(recipe_files)
    check(len(recipe_files) >= 38 + len(NEW_RECIPES), f"expected at least 43 recipes, got {len(recipe_files)}")
    for name in NEW_RECIPES:
        rp = recipe_dir / f"{name}.json"
        check(rp.is_file(), f"missing recipe {name}.json")
        if not rp.is_file():
            continue
        recipe = json.loads(rp.read_text(encoding="utf-8"))
        check(recipe.get("type") == "minecraft:crafting_shapeless", f"recipe {name} not shapeless")
        ingredients = recipe.get("ingredients", [])
        check(isinstance(ingredients, list) and len(ingredients) >= 2, f"recipe {name} ingredients invalid")
        result = recipe.get("result", {})
        check(result.get("id") == f"genecore:{name}", f"recipe {name} result mismatch: {result}")
        check(isinstance(result.get("count"), int) and result["count"] >= 1, f"recipe {name} count invalid")
        for ing in ingredients:
            item = ing.get("item") if isinstance(ing, dict) else None
            check(isinstance(item, str) and item.count(":") == 1, f"recipe {name} invalid ingredient {ing}")

    # 4. Language keys.
    lang = {locale: json.loads((assets / f"lang/{locale}.json").read_text(encoding="utf-8"))
            for locale in ("zh_cn", "en_us")}
    check(set(lang["zh_cn"]) == set(lang["en_us"]), "zh_cn / en_us key sets differ")
    check(len(lang["zh_cn"]) >= 493 and len(lang["en_us"]) >= 493,
          f"lang key counts zh={len(lang['zh_cn'])} en={len(lang['en_us'])} expected >= 493")
    missing_lang = []
    for key in STAGE10_LANG_KEYS:
        for locale in ("zh_cn", "en_us"):
            value = lang[locale].get(key)
            if not isinstance(value, str) or not value.strip():
                missing_lang.append(f"{locale}:{key}")
            elif key in PLACEHOLDER_COUNTS and value.count("%s") != PLACEHOLDER_COUNTS[key]:
                missing_lang.append(f"{locale}:{key} placeholders {value.count('%s')} != {PLACEHOLDER_COUNTS[key]}")
    check(not missing_lang, "Stage 10 lang issues: " + ", ".join(missing_lang))
    checks["lang"] = {"zh_keys": len(lang["zh_cn"]), "en_keys": len(lang["en_us"]),
                      "stage10_required_keys": len(STAGE10_LANG_KEYS),
                      "key_sets_equal": set(lang["zh_cn"]) == set(lang["en_us"])}

    # 5. Java classes, registration and behavior wiring.
    for rel in REQUIRED_CLASSES:
        check((java / rel).is_file(), f"missing required class {rel}")
    check((test / "GeneCoreStage10LogicTest.java").is_file(), "missing GeneCoreStage10LogicTest.java")

    def has(rel: str, *tokens: str) -> bool:
        txt = text_of(rel)
        return all(t in txt for t in tokens)

    check(has("registry/ModBlocks.java", "GENE_STABILIZER", '"gene_stabilizer"', "GeneStabilizerBlock"),
          "ModBlocks gene_stabilizer wiring incomplete")
    check(has("registry/ModBlockEntities.java", "GENE_STABILIZER", '"gene_stabilizer"',
              "GeneStabilizerBlockEntity"), "ModBlockEntities gene_stabilizer wiring incomplete")
    check(has("registry/ModMenus.java", "GENE_STABILIZER", '"gene_stabilizer"', "GeneStabilizerMenu"),
          "ModMenus gene_stabilizer wiring incomplete")
    mod_items = text_of("registry/ModItems.java")
    for item in NEW_ITEMS:
        check(item in mod_items, f"ModItems missing {item}")
    check("MutationRecordItem" in mod_items and '"mutation_record"' in mod_items,
          "ModItems mutation_record is not wired to MutationRecordItem")
    check("StabilitySerumItem" in mod_items and "StabilitySerumItem::new" in mod_items,
          "ModItems stability_serum is not wired to StabilitySerumItem")
    mod_tab = text_of("registry/ModCreativeTab.java")
    check("GENE_STABILIZER" in mod_tab and "STABILITY_CATALYST" in mod_tab
          and "MUTATION_SAMPLE" in mod_tab and "STABILITY_SERUM" in mod_tab,
          "creative tab missing Stage 10 block/items")
    genecore = text_of("GeneCore.java")
    check("ModBlockEntities.GENE_STABILIZER.get()" in genecore
          and "be.getEnergyStorage()" in genecore and "be.getAutomationHandler()" in genecore,
          "GeneCore capability registration for gene_stabilizer incomplete")
    check(has("client/ClientSetup.java", "ModMenus.GENE_STABILIZER.get()", "GeneStabilizerScreen::new"),
          "ClientSetup screen registration missing")
    layout = text_of("machine/MachineLayout.java")
    check("GENE_STABILIZER" not in layout and "STABILIZER" not in layout,
          "MachineLayout must stay at the 12 legacy machine IDs")
    check("GENE_STABILIZER" not in text_of("machine/MachineBlock.java"),
          "MachineBlock should remain untouched for the legacy machines")
    check(len(re.findall(r'^\s+[A-Z_]+\("([a-z_]+)", new int\[\]', layout, re.M)) == 12,
          "MachineLayout no longer has 12 legacy machine IDs")
    status = text_of("machine/MachineStatus.java")
    check("STABILITY_MAX = 24" in status and "gui.genecore.status.stability_max" in status,
          "MachineStatus STABILITY_MAX missing")
    keys_block = re.search(r"KEYS\s*=\s*\{(.*?)\};", status, re.S)
    key_count = len(re.findall(r'"[a-z_]+"', keys_block.group(1))) if keys_block else -1
    check(key_count == 22, f"MachineStatus KEYS length {key_count} != 22")

    check(has("genecore/GeneStability.java", "STABILIZER_CAP = 90", "STABILIZER_STEP = 12",
              "initialFor(", "afterEdit(", "inherit(", "afterMutation(", "stabilize(", "mutationChance(",
              "Band"), "GeneStability incomplete")
    check(has("genecore/MutationRiskEngine.java", "MAX_GENES = 8", "eligiblePool(", "resolve(", "roll(",
              "SOURCE_BREEDING", "SOURCE_GENE_EDITING", "SOURCE_EMBRYO_CULTURE", "SOURCE_EMBRYO_INCUBATOR",
              "SOURCE_NATURAL", "SOURCE_GENE_INJECTION", "SOURCE_GENE_STABILIZER", "SOURCE_STABILITY_SERUM",
              "GeneCatalog.mutationPool()", "conflicts("), "MutationRiskEngine incomplete")
    check(has("genecore/GeneticProfile.java", "stability", "mutationSources", "recordMutationResult",
              "mutationSource", "CODEC", "STREAM_CODEC", "copy()"), "GeneticProfile stability fields incomplete")
    check(has("genecore/CodexData.java", "MutationRecord", "StabilityRecord", "mutationRecords",
              "stabilityRecords", "recordMutationEvent", "recordStabilityChange", "MAX_EVENT_RECORDS"),
          "CodexData Stage 10 records incomplete")
    check(has("genecore/ResearchService.java", "recordMutationEvent", "recordStabilityChange",
              "mutation:"), "ResearchService mutation/stability records incomplete")
    check(has("items/GeneCoreStacks.java", "stabilityOf(", "withStability(", "GeneStability",
              "culturedEmbryo(", "editedSample(", "mutationStabilityBeforeOf(",
              "MUTATION_STABILITY_BEFORE"), "GeneCoreStacks stability wiring incomplete")
    check(has("registry/ModDataComponents.java", "STABILITY", "MUTATION_SOURCE", "MUTATION_GENE",
              "MUTATION_STABILITY_BEFORE"), "ModDataComponents stability components missing")
    check(has("genecore/GeneticProfile.java", "last_mutation_before", "last_mutation_after",
              "lastMutationStabilityBefore", "lastMutationStabilityAfter"),
          "GeneticProfile persisted last-mutation fields missing")
    check(has("genecore/ResearchService.java", "source.isBlank()", "return 0;"),
          "ResearchService blank-source rejection missing")
    check(has("items/SamplerItem.java", "withStability("), "SamplerItem does not write sample stability")
    check(has("items/SampleItem.java", "tooltip.genecore.sample.stability"),
          "SampleItem missing stability tooltip")
    check(has("items/CulturedEmbryoItem.java", "tooltip.genecore.embryo.stability", "stabilityOf(",
              "recordMutationEvent", "recordBred", "mutationStabilityBeforeOf(", "hasMutation",
              "addMutationCount(1)"), "CulturedEmbryoItem stability hatch wiring incomplete")
    check(has("genecore/ExpressionEngine.java", "MUTATION_CHANCE", "GeneCatalog.mutationPool()",
              "GeneStability.inherit", "MutationRiskEngine.roll", "SOURCE_BREEDING",
              "recordMutationResult"), "ExpressionEngine breeding inheritance wiring incomplete")
    check(has("genecore/NaturalMutationEngine.java", "GeneStability.afterMutation", "SOURCE_NATURAL",
              "recordMutationResult"), "NaturalMutationEngine stability/source wiring incomplete")
    check(has("genecore/GeneCoreEvents.java", "recordMutationEvent", "recordStabilityChange",
              "SOURCE_GENE_INJECTION", "MutationRiskEngine.roll", "lastMutationStabilityBefore"),
          "GeneCoreEvents event records/injection risk wiring incomplete")
    check(has("machine/GeneEditorBlockEntity.java", "GeneStability.afterEdit", "MutationRiskEngine.roll",
              "SOURCE_GENE_EDITING", "recordMutationEvent", "recordStabilityChange"),
          "GeneEditorBlockEntity editing risk wiring incomplete")
    check(has("machine/EmbryoCultureBlockEntity.java", "MutationRiskEngine.roll", "SOURCE_EMBRYO_CULTURE",
              "planned_genes", "planned_stability", "planned_mutation_gene", "recordMutationEvent",
              "recordStabilityChange", "saveAdditional", "loadAdditional"),
          "EmbryoCultureBlockEntity planned mutation/stability wiring incomplete")
    check(has("machine/EmbryoIncubatorBlockEntity.java", "MutationRiskEngine.roll", "SOURCE_EMBRYO_INCUBATOR",
              "pending_stability", "pending_mutation_gene", "pendingEmbryo(", "recordMutationEvent",
              "pending_new_mutation", "pending_mutation_stability_before", "inputMutationSource"),
          "EmbryoIncubatorBlockEntity mutation/stability wiring incomplete")
    check(has("items/PortableScannerItem.java", "ResearchService.recordMutation(codex, gene.id())",
              "recordMutationEvent", "message.genecore.scanner.gene_stability", "!source.isEmpty()",
              "lastMutationStabilityBefore"), "PortableScannerItem Stage 10 wiring incomplete")
    check(has("client/CodexScreen.java", "mutation.record", "stability.record", "mutationSourceKey"),
          "CodexScreen mutation/stability record display missing")
    check(has("items/StabilitySerumItem.java", "SOURCE_STABILITY_SERUM", "GeneStability.stabilize",
              "recordStabilityChange"), "StabilitySerumItem incomplete")
    check(has("items/MutationRecordItem.java", "mutationRecords", "stabilityRecords", "sourceKey"),
          "MutationRecordItem incomplete")
    check(has("machine/GeneStabilizerLogic.java", "TIME = 100", "ENERGY_CAPACITY = 40000",
              "ENERGY_PER_TICK = 30", "ENERGY_TOTAL = TIME * ENERGY_PER_TICK", "validate(",
              "nextStability(", "STABILIZER_CAP"), "GeneStabilizerLogic incomplete")
    check(has("machine/GeneStabilizerBlockEntity.java", "GeneStabilizerLogic.validate",
              "SOURCE_GENE_STABILIZER", "recordStabilityChange", "STABILITY", "getAutomationHandler",
              "MachineEnergyStorage", "serverTick", "dropAllContents", "saveAdditional", "loadAdditional",
              "getRawInventory", "getContainerData", "pending_stability_changes", "flushPendingChanges",
              "change.owner()", "putUUID(\"owner\""),
          "GeneStabilizerBlockEntity incomplete")
    check(has("automation/AutomationControllerBlockEntity.java", "GeneStabilizerBlockEntity", "stabilizer.getStatus()"),
          "AutomationControllerBlockEntity stabilizer status summary missing")
    check(has("machine/GeneStabilizerBlock.java", "BaseEntityBlock", "FACING", "ACTIVE", "getTicker",
              "newBlockEntity", "useWithoutItem", "openMenu", "dropAllContents", "setPlacedBy"),
          "GeneStabilizerBlock incomplete")
    check(has("machine/GeneStabilizerMenu.java", "AbstractContainerMenu", "SLOT_SAMPLE", "SLOT_CATALYST",
              "SLOT_OUTPUT", "quickMoveStack", "stillValid", "TEXTURE_WIDTH = 176", "TEXTURE_HEIGHT = 166"),
          "GeneStabilizerMenu incomplete")
    screen = text_of("client/GeneStabilizerScreen.java")
    check(all(t in screen for t in ("AbstractContainerScreen", "textures/gui/gene_stabilizer.png",
                                    "MachineStatus.describe", "renderBg", "renderLabels", "drawSlotFrame",
                                    "progress", "energy")), "GeneStabilizerScreen incomplete")
    check("placeholder" not in screen.lower() and "new ItemStack" not in screen,
          "GeneStabilizerScreen must not special-case placeholder textures or fabricate items")
    for rel in ("machine/GeneStabilizerBlock.java", "machine/GeneStabilizerBlockEntity.java",
                "client/GeneStabilizerScreen.java", "machine/GeneStabilizerLogic.java"):
        check("gene_stabilizer_front" not in text_of(rel),
              f"{rel} must not hardcode block placeholder texture paths")
    build = (root / "build.gradle").read_text(encoding="utf-8")
    check("stage10LogicTest" in build and "GeneCoreStage10LogicTest" in build,
          "build.gradle stage10LogicTest missing")
    checks["source_wiring"] = {
        "required_classes": len(REQUIRED_CLASSES), "block": "gene_stabilizer",
        "menu": "gene_stabilizer", "items": NEW_ITEMS,
        "machine_layout_machine_count": 12, "machine_status_keys": key_count,
        "genecore_events_sources": ["breeding", "gene_editing", "embryo_culture", "embryo_incubator",
                                    "natural", "gene_injection", "gene_stabilizer", "stability_serum"],
    }

    # 6. Runtime scope evidence: no Minecraft launch, no JAR packaging.
    libs_dir = root / "build/libs"
    libs = sorted(p.name for p in libs_dir.glob("*.jar")) if libs_dir.is_dir() else []
    checks["runtime_scope"] = {
        "game_launched": False, "game_test_run": False, "jar_packaged": False,
        "build_libs_jars": libs, "expected_only_legacy_jar": libs == ["GeneCore-1.0.0.jar"],
    }
    check(libs == ["GeneCore-1.0.0.jar"], f"unexpected build/libs jars (no Stage 10 jar allowed): {libs}")

    report = {
        "stage": 10,
        "errors": errors,
        "error_count": len(errors),
        "checks": checks,
        "notes": [
            "All 9 Stage 10 textures (including mutation_record.png) have been replaced in place with official RGBA "
            "pixel art (same fixed paths/sizes; originals kept in dist/stage9-13_art/placeholder_backup).",
            "textures/item/mutation_record.png keeps the existing Stage 6 item ID/model/recipe IDs; its PNG was "
            "overridden by Stage 10 and now carries the Stage 10 official pixel art while the Stage 6 static "
            "regression accepts the official Stage 10 override for this one icon.",
            "No Minecraft launch, no game test, no JAR packaging performed in Stage 10.",
            "compileJava and GeneCoreStage10LogicTest success are static/pure-Java verification, not game runtime proof.",
        ],
    }
    out = Path(args.json_out) if args.json_out else root / "dist/stage10/stage10_static_check.json"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"errors": errors, "error_count": len(errors),
                      "texture_count": len(tex_report), "json_files_parsed": len(json_files),
                      "recipe_files_total": len(recipe_files), "lang": checks["lang"],
                      "runtime_scope": checks["runtime_scope"]}, ensure_ascii=False))
    return 0 if not errors else 1


if __name__ == "__main__":
    raise SystemExit(main())
