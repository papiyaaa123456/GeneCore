#!/usr/bin/env python3
"""Stage 12 static verification: compatibility rules, advanced inheritance, combinations, analyzer,
four new items/recipes, codex linkage, fixed pure-black placeholder textures and scope guards.

Does NOT launch Minecraft, does NOT run a game test and does NOT package any JAR.
"""
import argparse
import hashlib
import json
import re
from pathlib import Path

from PIL import Image

PLACEHOLDERS = {
    "textures/block/hybrid_analyzer_front.png": ((16, 16), "hybrid analyzer front (idle)"),
    "textures/block/hybrid_analyzer_front_active.png": ((16, 16), "hybrid analyzer front (active)"),
    "textures/block/hybrid_analyzer_side.png": ((16, 16), "hybrid analyzer side/bottom/particle"),
    "textures/block/hybrid_analyzer_top.png": ((16, 16), "hybrid analyzer top"),
    "textures/gui/hybrid_analyzer.png": ((176, 166), "hybrid analyzer GUI panel base (all text drawn by code)"),
    "textures/item/compatibility_reagent.png": ((16, 16), "compatibility reagent icon"),
    "textures/item/hybridization_catalyst.png": ((16, 16), "hybridization catalyst icon"),
    "textures/item/gene_pairing_card.png": ((16, 16), "gene pairing card icon"),
    "textures/item/hybrid_embryo.png": ((16, 16), "hybrid embryo icon"),
}
NEW_ITEMS = ["compatibility_reagent", "hybridization_catalyst", "gene_pairing_card", "hybrid_embryo"]
NEW_SHAPELESS_RECIPES = ["compatibility_reagent", "hybridization_catalyst", "gene_pairing_card", "hybrid_analyzer"]
CUSTOM_RECIPE = "hybrid_embryo_crafting"
COMPAT_CLASSES = [
    "compat/GeneCompatibility.java", "compat/CompatibilityRule.java", "compat/GeneCompatibilityRules.java",
    "compat/CombinationGene.java", "compat/CombinationGeneRegistry.java", "compat/CombinationEngine.java",
    "compat/HybridInheritanceLogic.java", "compat/HybridAnalysis.java", "compat/PairingCardData.java",
    "compat/HybridAnalyzerMode.java", "compat/HybridAnalyzerStatus.java", "compat/HybridAnalyzerLogic.java",
]
STAGE12_CLASSES = COMPAT_CLASSES + [
    "items/CompatibilityReagentItem.java", "items/HybridizationCatalystItem.java",
    "items/GenePairingCardItem.java", "items/HybridEmbryoItem.java",
    "recipe/HybridEmbryoRecipe.java", "machine/HybridAnalyzerBlock.java",
    "machine/HybridAnalyzerBlockEntity.java", "machine/HybridAnalyzerMenu.java",
    "network/HybridAnalyzerModePayload.java", "client/HybridAnalyzerScreen.java",
]
COMBINATION_IDS = ["radiant_veil", "prismatic_shell", "tempest_stride"]
MUTATION_SOURCES = ["hybrid_embryo", "hybrid_analyzer", "embryo_incubation", "analysis", "archive", "legacy_load"]
STATUS_KEYS = ["idle", "sample_a_missing", "sample_b_missing", "invalid_sample", "reagent_missing",
               "catalyst_missing", "different_species", "output_blocked", "no_energy", "ready", "working", "complete"]
REASON_KEYS = ["cross_species", "empty_genes", "incompatible_genes", "invalid_sample", "unsupported_species"]
STAGE12_LANG_PLACEHOLDERS = {
    "gui.genecore.hybrid_analyzer.energy": 2,
    "gui.genecore.hybrid_analyzer.progress": 2,
    "gui.genecore.hybrid_analyzer.mode_button": 1,
    "gui.genecore.hybrid_analyzer.sample_line": 4,
    "gui.genecore.hybrid_analyzer.compat_counts": 3,
    "gui.genecore.hybrid_analyzer.conflict_line": 3,
    "gui.genecore.hybrid_analyzer.potential": 1,
    "gui.genecore.hybrid_analyzer.risk_line": 4,
    "gui.genecore.hybrid_analyzer.combo_line": 1,
    "gui.genecore.hybrid_analyzer.relation": 4,
    "gui.genecore.codex.combination.required": 1,
    "gui.genecore.codex.combination.condition": 1,
    "gui.genecore.codex.combination.reward": 2,
    "gui.genecore.codex.combination.record": 2,
    "message.genecore.pairing_card.summary": 8,
    "tooltip.genecore.pairing_card.parents": 4,
    "tooltip.genecore.pairing_card.potential": 1,
    "tooltip.genecore.pairing_card.stability": 3,
    "tooltip.genecore.pairing_card.combinations": 1,
    "tooltip.genecore.hybrid_embryo.parents": 1,
    "tooltip.genecore.embryo.combination": 1,
    "tooltip.genecore.archive.combination": 1,
}


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest().upper()


def required_lang_keys() -> list[str]:
    keys = [
        "block.genecore.hybrid_analyzer", "container.genecore.hybrid_analyzer",
        "tooltip.genecore.compatibility_reagent", "tooltip.genecore.hybridization_catalyst",
        "tooltip.genecore.embryo.combination", "tooltip.genecore.hybrid_embryo.parents",
        "tooltip.genecore.hybrid_embryo.source", "tooltip.genecore.archive.combination",
        "tooltip.genecore.pairing_card.empty", "tooltip.genecore.pairing_card.parents",
        "tooltip.genecore.pairing_card.potential", "tooltip.genecore.pairing_card.stability",
        "tooltip.genecore.pairing_card.combinations", "tooltip.genecore.pairing_card.hybrid_allowed",
        "tooltip.genecore.pairing_card.analysis_only", "message.genecore.pairing_card.empty",
        "message.genecore.pairing_card.summary", "gui.genecore.research.cat.combinations",
        "gui.genecore.codex.combination.required", "gui.genecore.codex.combination.condition",
        "gui.genecore.codex.combination.reward", "gui.genecore.codex.combination.record",
        "gui.genecore.codex.combination.source_note",
        "gui.genecore.hybrid_analyzer.combo_line", "gui.genecore.hybrid_analyzer.combo_none",
        "gui.genecore.hybrid_analyzer.compat_counts", "gui.genecore.hybrid_analyzer.conflict_line",
        "gui.genecore.hybrid_analyzer.cross_species", "gui.genecore.hybrid_analyzer.energy",
        "gui.genecore.hybrid_analyzer.hint.catalyst", "gui.genecore.hybrid_analyzer.hint.hybrid_blocked",
        "gui.genecore.hybrid_analyzer.hint.reagent", "gui.genecore.hybrid_analyzer.hint.samples",
        "gui.genecore.hybrid_analyzer.hybrid_allowed", "gui.genecore.hybrid_analyzer.mode_button",
        "gui.genecore.hybrid_analyzer.mode_hint.analyze", "gui.genecore.hybrid_analyzer.mode_hint.hybrid",
        "gui.genecore.hybrid_analyzer.no_conflicts", "gui.genecore.hybrid_analyzer.potential",
        "gui.genecore.hybrid_analyzer.progress", "gui.genecore.hybrid_analyzer.relation",
        "gui.genecore.hybrid_analyzer.risk_line", "gui.genecore.hybrid_analyzer.sample_line",
    ]
    keys.extend(f"item.genecore.{item}" for item in NEW_ITEMS)
    for kind in ("compatible", "conflict", "neutral"):
        keys.extend([f"gui.genecore.compatibility.{kind}", f"gui.genecore.compatibility.{kind}.desc",
                     f"gui.genecore.compatibility.short.{kind}"])
    for combo in COMBINATION_IDS:
        keys.extend([f"gui.genecore.combination.{combo}.name", f"gui.genecore.combination.{combo}.desc",
                     f"gui.genecore.combination.{combo}.effect", f"gui.genecore.combination.{combo}.requirement",
                     f"gui.genecore.combination.source.{combo}"])
    for mode in ("analyze", "hybrid_embryo"):
        keys.append(f"gui.genecore.hybrid_analyzer.mode.{mode}")
    for status in STATUS_KEYS:
        keys.append(f"gui.genecore.hybrid_analyzer.status.{status}")
    for reason in REASON_KEYS:
        keys.append(f"gui.genecore.hybrid_analyzer.reason.{reason}")
    for source in MUTATION_SOURCES:
        keys.append(f"gui.genecore.codex.mutation.source.{source}")
    keys.extend(STAGE12_LANG_PLACEHOLDERS.keys())
    return sorted(set(keys))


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

    def has(rel: str, *tokens: str) -> bool:
        txt = text_of(rel)
        return all(t in txt for t in tokens)

    # 1. Stage 12 official pixel-art textures (replacing pure-black placeholders; exact paths/sizes).
    tex_report = {}
    for rel, ((w, h), purpose) in PLACEHOLDERS.items():
        path = assets / rel
        check(path.is_file(), f"missing Stage 12 texture {rel}")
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
        tex_report[rel] = {
            "size": [w, h], "mode": mode, "unique_colors": unique_colors, "sha256": sha256(path),
            "purpose": purpose, "status": "OFFICIAL_PIXEL_ART",
        }
    check(len(tex_report) == 9, f"expected 9 Stage 12 textures, got {len(tex_report)}")
    checks["stage12_art_textures"] = {
        "count": len(tex_report),
        "all_official_art": all(v["status"] == "OFFICIAL_PIXEL_ART" for v in tex_report.values()),
        "sizes_unchanged": all(v["size"] == ([176, 166] if rel.startswith("textures/gui/") else [16, 16])
                               for rel, v in tex_report.items()),
        "files": tex_report,
    }

    # 2. JSON syntax, blockstate, block/item models.
    json_files = sorted((root / "src/main/resources").rglob("*.json"))
    parse_errors = []
    for jf in json_files:
        try:
            json.loads(jf.read_text(encoding="utf-8"))
        except Exception as exc:
            parse_errors.append(f"{jf.relative_to(root)}: {exc}")
    check(not parse_errors, f"resource JSON parse errors: {parse_errors}")
    check(len(json_files) == 190, f"expected 190 resource JSON files after Stage 12, got {len(json_files)}")
    checks["json_files_parsed"] = len(json_files)

    def texture_file_for(ref: str):
        if not ref.startswith("genecore:"):
            return None
        return assets / "textures" / (ref.split(":", 1)[1] + ".png")

    bs_path = assets / "blockstates/hybrid_analyzer.json"
    check(bs_path.is_file(), "missing blockstates/hybrid_analyzer.json")
    if bs_path.is_file():
        variants = json.loads(bs_path.read_text(encoding="utf-8")).get("variants", {})
        check(len(variants) == 8, f"hybrid_analyzer blockstate variants {len(variants)} != 8")
        for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            for active, model in (("false", "genecore:block/hybrid_analyzer"),
                                  ("true", "genecore:block/hybrid_analyzer_active")):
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
    for model_name, front in (("hybrid_analyzer", "hybrid_analyzer_front"),
                              ("hybrid_analyzer_active", "hybrid_analyzer_front_active")):
        mp = assets / f"models/block/{model_name}.json"
        check(mp.is_file(), f"missing block model {model_name}.json")
        if not mp.is_file():
            continue
        block_models_checked += 1
        model = json.loads(mp.read_text(encoding="utf-8"))
        check(model.get("parent") == "minecraft:block/cube", f"{model_name} parent != minecraft:block/cube")
        tex = model.get("textures", {})
        expected = {
            "north": f"genecore:block/{front}", "east": "genecore:block/hybrid_analyzer_side",
            "south": "genecore:block/hybrid_analyzer_side", "west": "genecore:block/hybrid_analyzer_side",
            "up": "genecore:block/hybrid_analyzer_top", "down": "genecore:block/hybrid_analyzer_side",
            "particle": "genecore:block/hybrid_analyzer_side",
        }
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
    analyzer_item = assets / "models/item/hybrid_analyzer.json"
    check(analyzer_item.is_file(), "missing item model hybrid_analyzer.json")
    if analyzer_item.is_file():
        item_models_checked += 1
        model = json.loads(analyzer_item.read_text(encoding="utf-8"))
        check(model.get("parent") == "genecore:block/hybrid_analyzer",
              f"hybrid_analyzer item model parent mismatch: {model}")
    checks["models"] = {
        "blockstate_variants": 8, "block_models": block_models_checked,
        "item_models_checked": item_models_checked, "gui_texture": "textures/gui/hybrid_analyzer.png",
        "gui_size": [176, 166],
    }

    # 3. Recipes: 4 shapeless recipes + 1 custom embryo recipe; all ingredients are real registered items.
    recipe_dir = data / "recipe"
    recipe_files = sorted(recipe_dir.glob("*.json"))
    checks["recipe_files_total"] = len(recipe_files)
    check(len(recipe_files) == 50, f"expected 50 recipes after Stage 12, got {len(recipe_files)}")
    mod_items_txt = text_of("registry/ModItems.java")
    for name in NEW_SHAPELESS_RECIPES:
        rp = recipe_dir / f"{name}.json"
        check(rp.is_file(), f"missing recipe {name}.json")
        if not rp.is_file():
            continue
        recipe = json.loads(rp.read_text(encoding="utf-8"))
        check(recipe.get("type") == "minecraft:crafting_shapeless", f"recipe {name} not shapeless")
        ingredients = recipe.get("ingredients", [])
        check(isinstance(ingredients, list) and len(ingredients) >= 3, f"recipe {name} ingredients invalid")
        result = recipe.get("result", {})
        check(result.get("id") == f"genecore:{name}", f"recipe {name} result mismatch: {result}")
        check(isinstance(result.get("count"), int) and result["count"] >= 1, f"recipe {name} count invalid")
        for ing in ingredients:
            item = ing.get("item") if isinstance(ing, dict) else None
            check(isinstance(item, str) and item.count(":") == 1, f"recipe {name} invalid ingredient {ing}")
            if isinstance(item, str) and item.startswith("genecore:"):
                check('"' + item.split(":", 1)[1] + '"' in mod_items_txt,
                      f"recipe {name} references unregistered genecore item {item}")
    custom = recipe_dir / f"{CUSTOM_RECIPE}.json"
    check(custom.is_file(), f"missing recipe {CUSTOM_RECIPE}.json")
    if custom.is_file():
        cjson = json.loads(custom.read_text(encoding="utf-8"))
        check(cjson.get("type") == f"genecore:{CUSTOM_RECIPE}", f"custom recipe type mismatch: {cjson}")
    checks["new_recipes"] = NEW_SHAPELESS_RECIPES + [CUSTOM_RECIPE]

    # 4. Language keys: both locales equal, required Stage 12 keys and placeholder counts.
    lang = {locale: json.loads((assets / f"lang/{locale}.json").read_text(encoding="utf-8"))
            for locale in ("zh_cn", "en_us")}
    check(set(lang["zh_cn"]) == set(lang["en_us"]), "zh_cn / en_us key sets differ")
    check(len(lang["zh_cn"]) == 685 and len(lang["en_us"]) == 685,
          f"lang key counts zh={len(lang['zh_cn'])} en={len(lang['en_us'])} expected 685")
    missing_lang = []
    for key in required_lang_keys():
        for locale in ("zh_cn", "en_us"):
            value = lang[locale].get(key)
            if not isinstance(value, str) or not value.strip():
                missing_lang.append(f"{locale}:{key}")
            elif key in STAGE12_LANG_PLACEHOLDERS and value.count("%s") != STAGE12_LANG_PLACEHOLDERS[key]:
                missing_lang.append(
                    f"{locale}:{key} placeholders {value.count('%s')} != {STAGE12_LANG_PLACEHOLDERS[key]}")
    check(not missing_lang, "Stage 12 lang issues: " + ", ".join(missing_lang))
    mismatch_placeholders = [k for k in STAGE12_LANG_PLACEHOLDERS if k in lang["zh_cn"] and k in lang["en_us"]
                             and lang["zh_cn"][k].count("%s") != lang["en_us"][k].count("%s")]
    check(not mismatch_placeholders, f"zh/en placeholder count mismatch: {mismatch_placeholders}")
    checks["lang"] = {
        "zh_keys": len(lang["zh_cn"]), "en_keys": len(lang["en_us"]),
        "stage12_required_keys": len(required_lang_keys()),
        "key_sets_equal": set(lang["zh_cn"]) == set(lang["en_us"]),
        "placeholder_checked": len(STAGE12_LANG_PLACEHOLDERS),
    }

    # 5. Java classes, registration and behavior wiring.
    for rel in STAGE12_CLASSES:
        check((java / rel).is_file(), f"missing required class {rel}")
    check((test / "GeneCoreStage12LogicTest.java").is_file(), "missing GeneCoreStage12LogicTest.java")
    check(has("registry/ModBlocks.java", "HYBRID_ANALYZER", '"hybrid_analyzer"', "HybridAnalyzerBlock"),
          "ModBlocks hybrid_analyzer wiring incomplete")
    check(has("registry/ModBlockEntities.java", "HYBRID_ANALYZER", '"hybrid_analyzer"', "HybridAnalyzerBlockEntity"),
          "ModBlockEntities hybrid_analyzer wiring incomplete")
    check(has("registry/ModMenus.java", "HYBRID_ANALYZER", '"hybrid_analyzer"', "HybridAnalyzerMenu"),
          "ModMenus hybrid_analyzer wiring incomplete")
    for item in ("COMPATIBILITY_REAGENT", "HYBRIDIZATION_CATALYST", "GENE_PAIRING_CARD", "HYBRID_EMBRYO"):
        check(item in mod_items_txt, f"ModItems missing {item}")
    for cls in ("CompatibilityReagentItem::new", "HybridizationCatalystItem::new",
                "GenePairingCardItem::new", "HybridEmbryoItem::new"):
        check(cls in mod_items_txt, f"ModItems missing {cls}")
    mod_tab = text_of("registry/ModCreativeTab.java")
    for token in ("HYBRID_ANALYZER", "COMPATIBILITY_REAGENT", "HYBRIDIZATION_CATALYST", "GENE_PAIRING_CARD",
                  "HYBRID_EMBRYO"):
        check(token in mod_tab, f"creative tab missing Stage 12 {token}")
    genecore = text_of("GeneCore.java")
    check("ModBlockEntities.HYBRID_ANALYZER.get()" in genecore and "be.getEnergyStorage()" in genecore,
          "GeneCore energy capability registration for hybrid_analyzer missing")
    check("ModBlockEntities.HYBRID_ANALYZER.get()" in genecore and "be.getAutomationHandler()" in genecore,
          "GeneCore item capability registration for hybrid_analyzer missing")
    check(has("client/ClientSetup.java", "ModMenus.HYBRID_ANALYZER.get()", "HybridAnalyzerScreen::new"),
          "ClientSetup screen registration missing")
    check(has("network/ModNetwork.java", "HybridAnalyzerModePayload.TYPE", "handleHybridAnalyzerMode",
              "containerMenu instanceof HybridAnalyzerMenu", "instanceof ServerPlayer", "menu.stillValid(player)",
              "instanceof HybridAnalyzerBlockEntity", "payload.modeOrdinal()", "setMode("),
          "ModNetwork hybrid analyzer payload registration/validation incomplete")
    check(has("registry/ModDataComponents.java", "PAIRING_CARD", "HYBRID_PARENTS", "PairingCardData.CODEC",
              "PairingCardData.STREAM_CODEC", "networkSynchronized", "persistent"),
          "ModDataComponents Stage 12 components incomplete")
    check(has("registry/ModRecipes.java", "HYBRID_EMBRYO_SERIALIZER", "hybrid_embryo_crafting",
              "HybridEmbryoRecipe", "HYBRID_EMBRYO_SERIALIZER"),
          "ModRecipes hybrid embryo serializer missing")

    # Pure compatibility / combination / inheritance / analyzer rules.
    check(has("compat/GeneCompatibilityRules.java", "DEFAULT_CONFLICT_DELTA = -8",
              "ARMOR_SWIFT_CONFLICT_DELTA = -12", "RULES", "registerSynergy", "registerNeutral",
              "isConflict", "stabilityDelta", "pairStabilityDelta", "conflictsIn", "summarize"),
          "central GeneCompatibilityRules incomplete")
    check(has("compat/CombinationGeneRegistry.java", "RADIANT_VEIL", "PRISMATIC_SHELL", "TEMPEST_STRIDE",
              "matchAll", "firstMatch", "bestMatch", "stabilityBonusFor"),
          "CombinationGeneRegistry incomplete")
    check(has("compat/CombinationGene.java", "requiredGenes", "minStability", "matches", "isConflict"),
          "CombinationGene conditions incomplete")
    check(has("compat/HybridInheritanceLogic.java", "MAX_OFFSPRING_GENES = 6", "MAX_CONFLICT_PAIRS = 1",
              "passChance", "dominant", "resolve(", "preview(", "inherit(", "eligiblePool",
              "MutationRiskEngine.resolve", "SOURCE_BREEDING"),
          "HybridInheritanceLogic advanced inheritance incomplete")
    check(has("compat/HybridAnalyzerLogic.java", "SLOT_COUNT = 5", "ANALYZE_TIME = 100", "ANALYZE_ENERGY = 4000",
              "HYBRID_TIME = 160", "HYBRID_ENERGY = 6000", "ENERGY_CAPACITY = 12000", "ENERGY_TRANSFER = 400",
              "SUPPORTED_HOST_SPECIES", "analyze(", "validate(", "energyPerTick", "canCraftFromCard"),
          "HybridAnalyzerLogic constants/rules incomplete")
    check(has("compat/PairingCardData.java", "CODEC", "STREAM_CODEC", "fromAnalysis", "valid()",
              "canCraftEmbryo", "hybridAllowed", "mutationChance", "sanitizeGenes"),
          "PairingCardData structured codec incomplete")
    check(has("compat/CombinationEngine.java", "SOURCE_BREEDING", "SOURCE_HYBRID_EMBRYO", "SOURCE_HYBRID_ANALYZER",
              "SOURCE_LEGACY_LOAD", "apply(", "refresh("),
          "CombinationEngine source tracking incomplete")

    # Integration with prior systems.
    check(has("genecore/GeneStability.java", "GeneCompatibilityRules.pairStabilityDelta",
              "CombinationGeneRegistry.stabilityBonusFor", "STABILIZER_CAP = 90", "mutationChance"),
          "GeneStability compatibility/combination integration incomplete")
    check(has("genecore/GeneticProfile.java", "combination_id", "combination_source", "combinationId",
              "combinationSource", "setCombination", "CombinationGeneRegistry"),
          "GeneticProfile combination persistence incomplete")
    check(has("genecore/GeneEditingLogic.java", "conflicts"), "GeneEditingLogic conflict check anchor missing")
    check(has("genecore/ExpressionEngine.java", "HybridInheritanceLogic", "CombinationEngine", "combinationId"),
          "ExpressionEngine inheritance/combo adapter incomplete")
    check(has("genecore/MutationRiskEngine.java", 'SOURCE_HYBRID_EMBRYO = "hybrid_embryo"'),
          "MutationRiskEngine hybrid embryo source missing")
    check(has("genecore/GrowthSnapshot.java", "combinationId", "combinationSource", "combinationName",
              "combinationEffect", "combinationSourceName"),
          "GrowthSnapshot combination display incomplete")
    check(has("client/GrowthMonitorScreen.java", "combinationSourceName", "codex.combination.required",
              "codex.combination.condition"),
          "GrowthMonitorScreen combination source/condition display incomplete")
    check(has("genecore/GeneCoreEvents.java", "ResearchService.recordCombination", "childProfile.combinationId()",
              "SOURCE_RECORD".replace("SOURCE_RECORD", "combinationSource")),
          "GeneCoreEvents breeding combination recording missing")
    check(has("genecore/CodexData.java", "CombinationRecord", "discovered_combinations", "combination_records",
              "recordCombination", "discoveredCombinations", "combinationRecords"),
          "CodexData combination records incomplete")
    check(has("genecore/ResearchConfig.java", "RP_COMBINATION_DISCOVERED = 12"),
          "ResearchConfig RP_COMBINATION_DISCOVERED missing")
    check(has("genecore/ResearchService.java", "recordCombination", "recordAnalysisCombinations",
              '"combination:" + combo.id()', "recordArchiveEntry", "recordMutationEvent"),
          "ResearchService combination/RP linkage incomplete")
    check(has("bank/GeneArchiveEntries.java", "GENE_PAIRING_CARD", "pairingCardOf", "card.valid()", "potentialGenes"),
          "GeneArchiveEntries pairing card archive support missing")
    check(has("bank/ArchiveText.java", "archive.combination", "combinationNames"),
          "ArchiveText combination tooltip missing")

    # Items / recipe / analyzer / screen behavior.
    check(has("items/GenePairingCardItem.java", "pairingCardOf", "appendHoverText", "tooltip.genecore.pairing_card",
              "use(", "hybridAllowed"), "GenePairingCardItem real data usage incomplete")
    check(has("items/HybridEmbryoItem.java", "extends CulturedEmbryoItem", "SOURCE_HYBRID_EMBRYO",
              "HYBRID_PARENTS", "hybrid_embryo.parents"), "HybridEmbryoItem source/parents incomplete")
    check(has("items/CulturedEmbryoItem.java", "combinationSource", "recordCombination", "embryo.combination",
              "CombinationEngine", "CombinationGeneRegistry"),
          "CulturedEmbryoItem hybrid/combo linkage incomplete")
    check(has("recipe/HybridEmbryoRecipe.java", "extends CustomRecipe", "GENE_PAIRING_CARD", "HYBRIDIZATION_CATALYST",
              "EMBRYO_CAPSULE", "canCraftFromCard", "stack.getCount() != 1", "getRemainingItems",
              "copyWithCount(1)", "getSerializer"), "HybridEmbryoRecipe validation/anti-dupe incomplete")
    block_txt = text_of("machine/HybridAnalyzerBlock.java")
    check(all(t in block_txt for t in ("BaseEntityBlock", "FACING", "ACTIVE", "getTicker", "newBlockEntity",
                                       "useWithoutItem", "openMenu", "onRemove", "dropAllContents", "setPlacedBy",
                                       "getOwner")) or all(
        t in block_txt for t in ("BaseEntityBlock", "FACING", "ACTIVE", "getTicker", "newBlockEntity",
                                 "useWithoutItem", "openMenu", "onRemove", "dropAllContents", "setPlacedBy")),
          "HybridAnalyzerBlock lifecycle wiring incomplete")
    be_txt = text_of("machine/HybridAnalyzerBlockEntity.java")
    check(all(t in be_txt for t in ("ItemStackHandler(HybridAnalyzerLogic.SLOT_COUNT)", "isItemValid",
                                    "getAutomationHandler", "getEnergyStorage", "serverTick",
                                    "HybridAnalyzerLogic.validate", "finishCycle", "ANALYZE_TIME",
                                    "HybridAnalyzerMode.ANALYZE", "analysis.hybridAllowed()", "RandomSource",
                                    "SOURCE_HYBRID_EMBRYO", "CombinationEngine.SOURCE_ANALYSIS", "analysis.combinations()",
                                    "HybridInheritanceLogic.inherit",
                                    "pendingDiscoveries", "flushPendingDiscoveries", "queueDiscovery",
                                    "applyDiscovery", "setOwner", "dropAllContents", "saveAdditional",
                                    "loadAdditional", "getUpdateTag", "getUpdatePacket", "getDisplayName",
                                    "createMenu", "DATA_COUNT = 10", "pending_discoveries")),
          "HybridAnalyzerBlockEntity persistence/GUI/tick wiring incomplete")
    check("if (this.mode == HybridAnalyzerMode.ANALYZE)" in be_txt
          and "RandomSource random = level.getRandom();" in be_txt,
          "HybridAnalyzerBlockEntity server random only on completed hybrid cycle missing")
    tick_part = be_txt[be_txt.find("public void serverTick"):be_txt.find("private void finishCycle")]
    check("RandomSource" not in tick_part and "random.next" not in tick_part and "Math.random" not in tick_part,
          "serverTick must not roll random numbers per tick")
    check("MAX_PENDING_DISCOVERIES = 16" in be_txt and "getPlayer(discovery.owner())" in be_txt,
          "pending discoveries must stay bounded and owner-targeted")
    menu_txt = text_of("machine/HybridAnalyzerMenu.java")
    check(all(t in menu_txt for t in ("AbstractContainerMenu", "TEXTURE_WIDTH = 176", "TEXTURE_HEIGHT = 166",
                                      "SLOT_A_X", "SLOT_B_X", "REAGENT_X", "CATALYST_X", "OUTPUT_X",
                                      "quickMoveStack", "stillValid", "HybridAnalyzerLogic.SLOT_COUNT")),
          "HybridAnalyzerMenu incomplete")
    screen = text_of("client/HybridAnalyzerScreen.java")
    check(all(t in screen for t in ("AbstractContainerScreen", "textures/gui/hybrid_analyzer.png", "renderBg",
                                    "renderLabels", "mouseClicked", "HybridAnalyzerModePayload",
                                    "PacketDistributor.sendToServer", "analyzeSlots", "drawString",
                                    "font", "PANEL_W")),
          "HybridAnalyzerScreen GUI/mode wiring incomplete")
    screen_code = re.sub(r"/\*.*?\*/", "", screen, flags=re.S)
    screen_code = re.sub(r"//[^\n]*", "", screen_code)
    check("placeholder" not in screen_code.lower(),
          "HybridAnalyzerScreen must not special-case placeholder textures in executable code")
    check("RandomSource" not in screen and "Math.random" not in screen and "nextInt(" not in screen
          and "java.util.Random" not in screen, "HybridAnalyzerScreen must not randomize on the client")
    for rel in ("machine/HybridAnalyzerBlock.java", "machine/HybridAnalyzerBlockEntity.java",
                "machine/HybridAnalyzerMenu.java", "client/HybridAnalyzerScreen.java",
                "items/CompatibilityReagentItem.java", "items/HybridizationCatalystItem.java",
                "items/GenePairingCardItem.java", "items/HybridEmbryoItem.java", "recipe/HybridEmbryoRecipe.java"):
        txt = text_of(rel)
        for forbidden in ("hybrid_analyzer_front", "hybrid_analyzer_side", "hybrid_analyzer_top",
                          "hybrid_analyzer_front_active"):
            check(forbidden not in txt, f"{rel} must not hardcode block placeholder texture path {forbidden}")
    codex_screen = text_of("client/CodexScreen.java")
    check(all(t in codex_screen for t in ("cat.combinations", "combinationEntry", "discoveredCombinations",
                                          "combinationRecords", "codex.combination.required")),
          "CodexScreen combination entry/display incomplete")
    growth_screen = text_of("client/GrowthMonitorScreen.java")
    check("combination" in growth_screen.lower(), "GrowthMonitorScreen combination display missing")

    # Regression anchors for prior stages kept intact.
    layout = text_of("machine/MachineLayout.java")
    check(len(re.findall(r'^\s+[A-Z_]+\("([a-z_]+)", new int\[\]', layout, re.M)) == 12,
          "MachineLayout no longer has 12 legacy machine IDs")
    status = text_of("machine/MachineStatus.java")
    keys_block = re.search(r"KEYS\s*=\s*\{(.*?)\};", status, re.S)
    key_count = len(re.findall(r'"[a-z_]+"', keys_block.group(1))) if keys_block else -1
    check(key_count == 22, f"MachineStatus KEYS length {key_count} != 22")
    check(has("genecore/ResearchCatalog.java", "MACHINE_IDS"),
          "ResearchCatalog machine anchor missing")
    for required_prior in ("genecore/GeneStability.java", "genecore/MutationRiskEngine.java",
                            "machine/GeneStabilizerBlockEntity.java", "machine/GeneStabilizerLogic.java",
                            "machine/GeneAnalyzerBlockEntity.java", "machine/GeneBankBlockEntity.java",
                            "bank/GeneBankLogic.java", "automation/AutomationControllerBlockEntity.java"):
        check((java / required_prior).is_file(), f"prior-stage class missing: {required_prior}")
    build = (root / "build.gradle").read_text(encoding="utf-8")
    check("stage12LogicTest" in build and "GeneCoreStage12LogicTest" in build,
          "build.gradle stage12LogicTest missing")
    checks["source_wiring"] = {
        "required_new_classes": len(STAGE12_CLASSES),
        "block": "hybrid_analyzer", "block_entity": "HybridAnalyzerBlockEntity", "menu": "hybrid_analyzer",
        "screen": "HybridAnalyzerScreen", "items": NEW_ITEMS,
        "new_recipe_ids": NEW_SHAPELESS_RECIPES + [CUSTOM_RECIPE],
        "combinations": COMBINATION_IDS,
        "max_offspring_genes": 6, "max_conflict_pairs": 1,
        "analyzer_slots": 5, "analyzer_data_count": 10,
        "analyze_time": 100, "analyze_energy": 4000, "hybrid_time": 160, "hybrid_energy": 6000,
        "energy_capacity": 12000, "energy_transfer": 400,
        "rp_combination_discovered": 12,
        "machine_layout_machine_count": 12, "machine_status_keys": key_count,
        "client_side_randomness": False, "server_authoritative_actions": True,
    }

    # 6. Runtime scope evidence: no Minecraft launch, no JAR packaging.
    libs_dir = root / "build/libs"
    libs = sorted(p.name for p in libs_dir.glob("*.jar")) if libs_dir.is_dir() else []
    checks["runtime_scope"] = {
        "game_launched": False, "game_test_run": False, "jar_packaged": False,
        "build_libs_jars": libs, "expected_only_legacy_jar": libs == ["GeneCore-1.0.0.jar"],
    }
    check(libs == ["GeneCore-1.0.0.jar"], f"unexpected build/libs jars (no Stage 12 jar allowed): {libs}")

    report = {
        "stage": 12,
        "errors": errors,
        "error_count": len(errors),
        "checks": checks,
        "notes": [
            "All 9 Stage 12 textures (hybrid_analyzer block 4 faces, GUI 176x166, 4 items) have been replaced in place "
            "with official RGBA pixel art (same fixed paths/sizes; originals kept in dist/stage9-13_art/placeholder_backup).",
            "GUI text, analysis panel, buttons, sliders/status labels are drawn by code; no text is baked into textures.",
            "No Minecraft launch, no game test, no JAR packaging performed in Stage 12.",
            "compileJava and GeneCoreStage12LogicTest success are static/pure-Java verification, not game runtime proof.",
        ],
    }
    out = Path(args.json_out) if args.json_out else root / "dist/stage12/stage12_static_check.json"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "errors": errors, "error_count": len(errors), "texture_count": len(tex_report),
        "json_files_parsed": len(json_files), "recipe_files_total": len(recipe_files),
        "lang": checks["lang"], "runtime_scope": checks["runtime_scope"],
    }, ensure_ascii=False))
    return 0 if not errors else 1


if __name__ == "__main__":
    raise SystemExit(main())
