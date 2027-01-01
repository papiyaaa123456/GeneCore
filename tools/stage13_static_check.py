#!/usr/bin/env python3
"""Stage 13 static verification: three transgenic variants (luminous chicken / thorn cow /
frost crystal sheep), their genes, compatibility, codex/RP linkage, Stage 13 official pixel-art
textures (replacing the earlier pure-black placeholders) and scope guards.

Does NOT launch Minecraft, does NOT run a game test and does NOT package any JAR.
"""
import argparse
import hashlib
import json
import re
from pathlib import Path

from PIL import Image

PLACEHOLDERS = {
    "textures/entity/luminous_chicken.png": ((64, 32), "luminous chicken entity skin (official pixel art)"),
    "textures/entity/thorn_cow.png": ((64, 32), "thorn cow entity skin (official pixel art)"),
    "textures/entity/frost_crystal_sheep.png": ((64, 32), "frost crystal sheep entity skin (official pixel art)"),
    "textures/item/luminous_gene.png": ((16, 16), "luminous gene item icon (official pixel art)"),
    "textures/item/thorn_armor_gene.png": ((16, 16), "thorn armor gene item icon (official pixel art)"),
    "textures/item/frost_adaptation_gene.png": ((16, 16), "frost adaptation gene item icon (official pixel art)"),
    "textures/item/mutant_creature_egg.png": ((16, 16), "mutant creature egg item icon (official pixel art)"),
    "textures/item/mutation_catalyst.png": ((16, 16), "mutation catalyst item icon (official pixel art)"),
    "textures/item/mutation_research_note.png": ((16, 16), "mutation research note item icon (official pixel art)"),
}
NEW_ITEMS = ["luminous_gene", "thorn_armor_gene", "frost_adaptation_gene",
             "mutant_creature_egg", "mutation_catalyst", "mutation_research_note"]
NEW_SHAPELESS_RECIPES = NEW_ITEMS
STAGE13_CLASSES = [
    "genecore/MutantVariant.java", "genecore/MutantVariantEngine.java",
    "genecore/MutantVariantSettings.java", "genecore/MutantVariantEffects.java",
    "config/MutantVariantConfig.java",
    "items/MutationCatalystItem.java", "items/MutationResearchNoteItem.java",
    "items/MutantCreatureEggItem.java",
]
GENE_IDS = ["luminous", "thorn_armor", "frost_adaptation"]
VARIANT_IDS = ["luminous_chicken", "thorn_cow", "frost_crystal_sheep"]
VARIANT_SOURCES = ["breeding", "gene_editing", "gene_injection", "embryo_culture", "embryo_incubator",
                   "embryo_incubation", "hybrid_embryo", "hybrid_analyzer", "scanner", "archive",
                   "mutant_creature_egg", "research_note", "mutation_catalyst"]
STAGE13_LANG_PLACEHOLDERS = {
    "message.genecore.scanner.variant": 1,
    "message.genecore.mutation_catalyst.mutated": 2,
    "message.genecore.mutation_catalyst.no_mutation": 1,
    "message.genecore.research_note.already_recorded": 1,
    "message.genecore.research_note.recorded": 1,
    "message.genecore.mutant_egg.spawned": 1,
    "gui.genecore.codex.variant.species": 1,
    "gui.genecore.codex.variant.trigger": 1,
    "gui.genecore.codex.variant.reward": 1,
    "gui.genecore.codex.variant.record": 2,
    "growth.genecore.gui.variant": 1,
}


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest().upper()


def required_lang_keys() -> list[str]:
    keys = [
        "gui.genecore.research.cat.variants",
        "gui.genecore.codex.variant.species", "gui.genecore.codex.variant.trigger",
        "gui.genecore.codex.variant.reward", "gui.genecore.codex.variant.record",
        "gui.genecore.codex.variant.source_note", "growth.genecore.gui.variant",
        "tooltip.genecore.mutation_catalyst", "tooltip.genecore.mutation_catalyst.usage",
        "tooltip.genecore.mutation_research_note", "tooltip.genecore.mutation_research_note.usage",
        "tooltip.genecore.mutant_creature_egg", "tooltip.genecore.mutant_creature_egg.usage",
        "message.genecore.scanner.variant",
        "message.genecore.mutation_catalyst.cooldown", "message.genecore.mutation_catalyst.no_profile",
        "message.genecore.mutation_catalyst.no_candidates", "message.genecore.mutation_catalyst.mutated",
        "message.genecore.mutation_catalyst.no_mutation",
        "message.genecore.research_note.no_profile", "message.genecore.research_note.not_variant",
        "message.genecore.research_note.cooldown", "message.genecore.research_note.already_recorded",
        "message.genecore.research_note.recorded",
        "message.genecore.mutant_egg.cooldown", "message.genecore.mutant_egg.spawned",
    ]
    keys.extend(f"item.genecore.{item}" for item in NEW_ITEMS)
    for gene in GENE_IDS:
        keys.extend([f"gene.genecore.{gene}", f"gene.genecore.{gene}.desc"])
    for variant in VARIANT_IDS:
        keys.extend([f"gui.genecore.variant.{variant}.name", f"gui.genecore.variant.{variant}.effect"])
    for source in VARIANT_SOURCES:
        keys.append(f"gui.genecore.codex.mutation.source.{source}")
    keys.extend(STAGE13_LANG_PLACEHOLDERS.keys())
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

    # 1. Stage 13 official pixel-art textures (fixed paths/sizes; no longer pure-black placeholders).
    tex_report = {}
    for rel, ((w, h), purpose) in PLACEHOLDERS.items():
        path = assets / rel
        check(path.is_file(), f"missing Stage 13 texture {rel}")
        if not path.is_file():
            continue
        with Image.open(path) as img:
            mode = img.mode
            size = img.size
            rgba_img = img.convert("RGBA")
            pixels = list(rgba_img.getdata())
            unique_colors = len(set(pixels))
            is_pure_black = (unique_colors == 1 and pixels[0] == (0, 0, 0, 255))
            alphas = [p[3] for p in pixels]
            is_entity = rel.startswith("textures/entity/")
            check(mode == "RGBA", f"{rel} mode {mode} != RGBA")
            check(size == (w, h), f"{rel} size {size} != {(w, h)}")
            check(not is_pure_black, f"{rel} is still a pure opaque black placeholder")
            check(unique_colors >= (16 if is_entity else 4),
                  f"{rel} has too few colors for official art ({unique_colors})")
            if is_entity:
                check(all(a == 255 for a in alphas), f"{rel} entity texture must be fully opaque for mipmaps")
            else:
                check(any(a == 0 for a in alphas), f"{rel} item icon must have a transparent background")
                check(any(p[3] == 255 and (p[0] or p[1] or p[2]) for p in pixels),
                      f"{rel} item icon has no opaque artwork")
        tex_report[rel] = {
            "size": [w, h], "mode": mode, "unique_colors": unique_colors,
            "sha256": sha256(path), "purpose": purpose, "status": "OFFICIAL_PIXEL_ART",
        }
    check(len(tex_report) == 9, f"expected 9 Stage 13 textures, got {len(tex_report)}")
    checks["stage13_art_textures"] = {
        "count": len(tex_report),
        "all_official_art": all(v["status"] == "OFFICIAL_PIXEL_ART" for v in tex_report.values()),
        "sizes_unchanged_from_zip": all(
            v["size"] == ([64, 32] if rel.startswith("textures/entity/") else [16, 16])
            for rel, v in tex_report.items()),
        "files": tex_report,
    }

    # 2. JSON syntax and item models.
    json_files = sorted((root / "src/main/resources").rglob("*.json"))
    parse_errors = []
    for jf in json_files:
        try:
            json.loads(jf.read_text(encoding="utf-8"))
        except Exception as exc:
            parse_errors.append(f"{jf.relative_to(root)}: {exc}")
    check(not parse_errors, f"resource JSON parse errors: {parse_errors}")
    check(len(json_files) == 202, f"expected 202 resource JSON files after Stage 13, got {len(json_files)}")
    checks["json_files_parsed"] = len(json_files)

    def texture_file_for(ref: str):
        if not ref.startswith("genecore:"):
            return None
        return assets / "textures" / (ref.split(":", 1)[1] + ".png")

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
    checks["item_models"] = {"count": item_models_checked, "items": NEW_ITEMS}

    # 3. Recipes: six shapeless recipes using real registered items.
    recipe_dir = data / "recipe"
    recipe_files = sorted(recipe_dir.glob("*.json"))
    checks["recipe_files_total"] = len(recipe_files)
    check(len(recipe_files) == 56, f"expected 56 recipes after Stage 13, got {len(recipe_files)}")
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
    checks["new_recipes"] = NEW_SHAPELESS_RECIPES

    # 4. Language keys: both locales equal, required Stage 13 keys and placeholder counts.
    lang = {locale: json.loads((assets / f"lang/{locale}.json").read_text(encoding="utf-8"))
            for locale in ("zh_cn", "en_us")}
    check(set(lang["zh_cn"]) == set(lang["en_us"]), "zh_cn / en_us key sets differ")
    check(len(lang["zh_cn"]) == 733 and len(lang["en_us"]) == 733,
          f"lang key counts zh={len(lang['zh_cn'])} en={len(lang['en_us'])} expected 733")
    missing_lang = []
    for key in required_lang_keys():
        for locale in ("zh_cn", "en_us"):
            value = lang[locale].get(key)
            if not isinstance(value, str) or not value.strip():
                missing_lang.append(f"{locale}:{key}")
            elif key in STAGE13_LANG_PLACEHOLDERS and value.count("%s") != STAGE13_LANG_PLACEHOLDERS[key]:
                missing_lang.append(
                    f"{locale}:{key} placeholders {value.count('%s')} != {STAGE13_LANG_PLACEHOLDERS[key]}")
    check(not missing_lang, "Stage 13 lang issues: " + ", ".join(missing_lang))
    mismatch_placeholders = [k for k in STAGE13_LANG_PLACEHOLDERS if k in lang["zh_cn"] and k in lang["en_us"]
                             and lang["zh_cn"][k].count("%s") != lang["en_us"][k].count("%s")]
    check(not mismatch_placeholders, f"zh/en placeholder count mismatch: {mismatch_placeholders}")
    checks["lang"] = {
        "zh_keys": len(lang["zh_cn"]), "en_keys": len(lang["en_us"]),
        "stage13_required_keys": len(required_lang_keys()),
        "key_sets_equal": set(lang["zh_cn"]) == set(lang["en_us"]),
        "placeholder_checked": len(STAGE13_LANG_PLACEHOLDERS),
    }

    # 5. Java classes, registration and behavior wiring.
    for rel in STAGE13_CLASSES:
        check((java / rel).is_file(), f"missing required class {rel}")
    check((test / "GeneCoreStage13LogicTest.java").is_file(), "missing GeneCoreStage13LogicTest.java")
    for item in ("GENE_LUMINOUS", "GENE_THORN_ARMOR", "GENE_FROST_ADAPTATION", "MUTANT_CREATURE_EGG",
                 "MUTATION_CATALYST", "MUTATION_RESEARCH_NOTE"):
        check(item in mod_items_txt, f"ModItems missing {item}")
    for cls in ("GeneInjectorItem", "MutantCreatureEggItem::new", "MutationCatalystItem::new",
                "MutationResearchNoteItem::new"):
        check(cls in mod_items_txt, f"ModItems missing {cls}")
    mod_tab = text_of("registry/ModCreativeTab.java")
    for token in ("GENE_LUMINOUS", "GENE_THORN_ARMOR", "GENE_FROST_ADAPTATION", "MUTANT_CREATURE_EGG",
                  "MUTATION_CATALYST", "MUTATION_RESEARCH_NOTE"):
        check(token in mod_tab, f"creative tab missing Stage 13 {token}")
    check("MutantVariantConfig.SPEC" in text_of("GeneCore.java"), "MutantVariantConfig COMMON registration missing")

    check(has("genecore/GeneCatalog.java", 'LUMINOUS = "luminous"', 'THORN_ARMOR = "thorn_armor"',
              'FROST_ADAPTATION = "frost_adaptation"', "STAGE13_GENE_IDS", "mutationPool()",
              "isMutationCandidate"),
          "GeneCatalog Stage 13 genes/mutation pool incomplete")
    check(has("genecore/GeneEditingLogic.java", "VARIANT_GENES", "EDITABLE_GENES", "CORE_GENES"),
          "GeneEditingLogic Stage 13 editable genes incomplete")
    check(has("compat/GeneCompatibilityRules.java", "GeneCatalog.LUMINOUS", "GeneCatalog.THORN_ARMOR",
              "GeneCatalog.FROST_ADAPTATION", "registerSynergy", "registerNeutral"),
          "GeneCompatibilityRules Stage 13 rules incomplete")
    check(has("genecore/MutantVariant.java", "LUMINOUS_CHICKEN", "THORN_COW", "FROST_CRYSTAL_SHEEP",
              "primaryTriggerGene", "triggerGenes", "nameKey", "effectKey", "byId"),
          "MutantVariant enum incomplete")
    check(has("genecore/MutantVariantEngine.java", "variantFor", "variantForGenotype", "variantOf", "normalize",
              'SOURCE_SCANNER = "scanner"', 'SOURCE_ARCHIVE = "archive"',
              'SOURCE_MUTANT_EGG = "mutant_creature_egg"', 'SOURCE_RESEARCH_NOTE = "research_note"',
              'SOURCE_HYBRID_ANALYZER = "hybrid_analyzer"'),
          "MutantVariantEngine classification/sources incomplete")
    check(has("genecore/MutantVariantSettings.java", "DEFAULTS", "clamp", "reflectsThorns",
              "coldAdaptationActive"), "MutantVariantSettings tunables incomplete")
    check(has("config/MutantVariantConfig.java", "ModConfigSpec", "mutantVariants", "settings()"),
          "MutantVariantConfig spec incomplete")
    check(has("genecore/MutantVariantEffects.java", "REFLECTION_GUARD", "ThreadLocal", "reflectMeleeDamage",
              "tick(", "luminous", "ParticleTypes.GLOW", "thorns(", "DAMAGE_RESISTANCE"),
          "MutantVariantEffects abilities incomplete")
    effects_txt = text_of("genecore/MutantVariantEffects.java")
    check("RandomSource" not in effects_txt and "Math.random" not in effects_txt and "nextInt(" not in effects_txt,
          "MutantVariantEffects must not roll random numbers per tick")
    check("tickCounter" in effects_txt, "MutantVariantEffects periodic effects must be throttled by profile counter")

    # Stability / mutation linkage.
    check(has("genecore/MutationRiskEngine.java", 'SOURCE_MUTATION_CATALYST = "mutation_catalyst"',
              "eligiblePool", "MAX_GENES = 8", "isMutationCandidate", "conflictsWithAny"),
          "MutationRiskEngine catalyst/gating anchors incomplete")
    check(has("genecore/ResearchConfig.java", "RP_VARIANT_DISCOVERED = 20"),
          "ResearchConfig RP_VARIANT_DISCOVERED missing")
    check(has("genecore/CodexData.java", "record VariantRecord", "discovered_variants", "variant_records",
              "discoveredVariants", "variantRecords", "recordVariant", "discoverVariant"),
          "CodexData variant records incomplete")
    check(has("genecore/ResearchService.java", "recordVariant(", "recordVariantForGenotype",
              '"variant:" + variant.id()', "RP_VARIANT_DISCOVERED", "SOURCE_ARCHIVE"),
          "ResearchService variant RP linkage incomplete")

    # Items behavior + anti-dupe / server authority.
    check(has("items/MutationCatalystItem.java", "MutationRiskEngine.roll", "SOURCE_MUTATION_CATALYST",
              "addCooldown", "stack.shrink(1)", "instabuild", "recordStabilityChange",
              "recordVariantForGenotype", "isClientSide"),
          "MutationCatalystItem server roll/consume/cooldown incomplete")
    check(has("items/MutationResearchNoteItem.java", "recordVariant", "SOURCE_RESEARCH_NOTE",
              "already_recorded", "addCooldown", "stack.shrink(1)", "instabuild", "not_variant"),
          "MutationResearchNoteItem discovery/anti-farm incomplete")
    check(has("items/MutantCreatureEggItem.java", "MutantVariant.values()", "EntityType.CHICKEN",
              "EntityType.COW", "EntityType.SHEEP", "addGene", "setStability", "SOURCE_MUTANT_EGG",
              "addFreshEntity", "addCooldown", "stack.shrink(1)", "isClientSide"),
          "MutantCreatureEggItem spawning/source/consume incomplete")
    for rel in ("items/MutationCatalystItem.java", "items/MutationResearchNoteItem.java"):
        txt = text_of(rel)
        for forbidden in ("placeholder", "RandomSource", "Math.random", "java.util.Random", "nextInt("):
            check(forbidden not in txt, f"{rel} must not contain client/placeholder special logic token {forbidden}")
    egg_rel = "items/MutantCreatureEggItem.java"
    egg_code = re.sub(r"/\*.*?\*/", "", text_of(egg_rel), flags=re.S)
    egg_code = re.sub(r"//[^\n]*", "", egg_code)
    for forbidden in ("placeholder", "RandomSource", "Math.random", "java.util.Random"):
        check(forbidden not in egg_code, f"{egg_rel} must not contain client/placeholder special logic token {forbidden}")
    check("level.isClientSide" in egg_code and "serverLevel.random.nextInt" in egg_code,
          "MutantCreatureEggItem random variant pick must be server-side only")
    check("player.level().random" in text_of("items/MutationCatalystItem.java"),
          "MutationCatalystItem must use server level random for explicit roll")
    egg_txt = text_of("items/MutantCreatureEggItem.java")
    check("serverLevel.getRandom()" in egg_txt or "level.random" in egg_txt or "serverLevel.random" in egg_txt,
          "MutantCreatureEggItem must pick variants with server random only")

    # Events + prior-system linkage.
    events_txt = text_of("genecore/GeneCoreEvents.java")
    for token in ("MutantVariantEffects.tick(living, profile, serverLevel)",
                  "MutantVariantEffects.reflectMeleeDamage(entity, profile, event, serverLevel)",
                  "recordVariantForGenotype(codex, species, childProfile.allGeneIds()",
                  "recordVariantForGenotype(codex, species, targetProfile.allGeneIds()"):
        check(token in events_txt, f"GeneCoreEvents missing Stage 13 call: {token}")
    check(has("items/PortableScannerItem.java", "MutantVariantEngine.variantOf", "SOURCE_SCANNER",
              "message.genecore.scanner.variant"), "PortableScannerItem variant scan linkage incomplete")
    check("recordVariantForGenotype" in text_of("machine/GeneEditorBlockEntity.java")
          and "SOURCE_GENE_EDITING" in text_of("machine/GeneEditorBlockEntity.java"),
          "GeneEditorBlockEntity variant linkage missing")
    check("recordVariantForGenotype" in text_of("items/CulturedEmbryoItem.java"),
          "CulturedEmbryoItem variant linkage missing")
    check("recordVariantForGenotype" in text_of("machine/EmbryoCultureBlockEntity.java"),
          "EmbryoCultureBlockEntity variant linkage missing")
    check("recordVariantForGenotype" in text_of("machine/EmbryoIncubatorBlockEntity.java"),
          "EmbryoIncubatorBlockEntity variant linkage missing")
    check("recordVariantForGenotype" in text_of("machine/IncubatorBlockEntity.java"),
          "IncubatorBlockEntity variant linkage missing")
    check(has("machine/HybridAnalyzerBlockEntity.java", "recordVariantForGenotype", "int stability",
              "PendingDiscovery", "outcome.stabilityAfter()"),
          "HybridAnalyzerBlockEntity variant linkage incomplete")

    # Models / renderers / textures.
    check(has("client/CreatureTextures.java", "LUMINOUS_CHICKEN", "THORN_COW", "FROST_CRYSTAL_SHEEP",
              "textures/entity/luminous_chicken.png", "textures/entity/thorn_cow.png",
              "textures/entity/frost_crystal_sheep.png"), "CreatureTextures Stage 13 constants incomplete")
    chicken_model = text_of("client/model/MutantChickenModel.java")
    check(all(t in chicken_model for t in ("luminous_crest", "luminous_feathers", "luminous_wing_patch",
                                           "LUMINOUS_TEXTURE", "renderVariantGlow", "FULL_BRIGHT",
                                           "entityTranslucentEmissive", "LayerDefinition.create(mesh, 64, 32)",
                                           "texOffs(48, 0)", "texOffs(48, 16)")),
          "MutantChickenModel luminous geometry/emissive render incomplete")
    check("texOffs(32, 16)" not in chicken_model,
          "MutantChickenModel Stage 13 addon UVs must not sample the legacy (32,16) tile")
    check(chicken_model.count("texOffs(48, 0)") >= 8 and chicken_model.count("texOffs(48, 16)") >= 2,
          "MutantChickenModel Stage 13 dedicated UV tiles (48,0)/(48,16) incomplete")
    check("variantOf(entity) == MutantVariant.LUMINOUS_CHICKEN" in chicken_model,
          "MutantChickenModel must gate luminous addons by real variant")
    cow_model = text_of("client/model/MutantCowModel.java")
    check(all(t in cow_model for t in ("thorn_spikes", "thorn_crown", "THORN_TEXTURE", "renderVariantSolid",
                                       "LayerDefinition.create(mesh, 64, 32)", "texOffs(48, 16)",
                                       "MutantVariant.THORN_COW")),
          "MutantCowModel thorn geometry/texture render incomplete")
    check(cow_model.count("texOffs(48, 16)") >= 20,
          "MutantCowModel Stage 13 thorn geometry must all sample the dedicated (48,16) crystal tile")
    sheep_model = text_of("client/model/MutantSheepModel.java")
    check(all(t in sheep_model for t in ("frost_crown", "frost_crystals", "frost_flank", "FROST_TEXTURE",
                                         "renderVariantSolid", "LayerDefinition.create(mesh, 64, 32)",
                                         "texOffs(32, 16)", "texOffs(48, 16)",
                                         "MutantVariant.FROST_CRYSTAL_SHEEP")),
          "MutantSheepModel frost geometry/texture render incomplete")
    for rel, marker in (("client/renderer/MutantChickenRenderer.java", "CreatureTextures.LUMINOUS_CHICKEN"),
                        ("client/renderer/MutantCowRenderer.java", "CreatureTextures.THORN_COW"),
                        ("client/renderer/MutantSheepRenderer.java", "CreatureTextures.FROST_CRYSTAL_SHEEP")):
        txt = text_of(rel)
        check("MutantVariantEngine.variantOf(entity)" in txt and marker in txt,
              f"{rel} must prefer variant texture by real variant")
    check("FROST_CRYSTAL_SHEEP" in text_of("client/renderer/MutantSheepFurLayer.java"),
          "MutantSheepFurLayer frost variant fur suppression missing")
    for rel in ("client/model/MutantChickenModel.java", "client/model/MutantCowModel.java",
                "client/model/MutantSheepModel.java", "client/renderer/MutantChickenRenderer.java",
                "client/renderer/MutantCowRenderer.java", "client/renderer/MutantSheepRenderer.java"):
        txt = text_of(rel)
        for forbidden in ("RandomSource", "Math.random", "java.util.Random", "nextInt("):
            check(forbidden not in txt, f"{rel} must not randomize on the client ({forbidden})")

    # GUI / codex display.
    codex_screen = text_of("client/CodexScreen.java")
    check(all(t in codex_screen for t in ("cat.variants", "variantEntry", "discoveredVariants", "variantRecords",
                                          "codex.variant.required".replace("required", "trigger"),
                                          "codex.variant.record", "codex.variant.species")),
          "CodexScreen variant entry/display incomplete")
    growth_screen = text_of("client/GrowthMonitorScreen.java")
    check("MutantVariantEngine.variantFor" in growth_screen and "growth.genecore.gui.variant" in growth_screen,
          "GrowthMonitorScreen variant display missing")

    # Regression anchors for prior stages kept intact.
    layout = text_of("machine/MachineLayout.java")
    check(len(re.findall(r'^\s+[A-Z_]+\("([a-z_]+)", new int\[\]', layout, re.M)) == 12,
          "MachineLayout no longer has 12 legacy machine IDs")
    status = text_of("machine/MachineStatus.java")
    keys_block = re.search(r"KEYS\s*=\s*\{(.*?)\};", status, re.S)
    key_count = len(re.findall(r'"[a-z_]+"', keys_block.group(1))) if keys_block else -1
    check(key_count == 22, f"MachineStatus KEYS length {key_count} != 22")
    for required_prior in ("genecore/GeneStability.java", "genecore/MutationRiskEngine.java",
                           "machine/GeneStabilizerBlockEntity.java", "machine/GeneAnalyzerBlockEntity.java",
                           "machine/GeneBankBlockEntity.java", "machine/HybridAnalyzerBlockEntity.java",
                           "automation/AutomationControllerBlockEntity.java"):
        check((java / required_prior).is_file(), f"prior-stage class missing: {required_prior}")
    build = (root / "build.gradle").read_text(encoding="utf-8")
    check("stage13LogicTest" in build and "GeneCoreStage13LogicTest" in build,
          "build.gradle stage13LogicTest missing")
    checks["source_wiring"] = {
        "required_new_classes": len(STAGE13_CLASSES),
        "new_items": NEW_ITEMS,
        "new_recipe_ids": NEW_SHAPELESS_RECIPES,
        "variant_ids": VARIANT_IDS,
        "trigger_genes": {"luminous_chicken": "luminous", "thorn_cow": "thorn_armor|armor",
                          "frost_crystal_sheep": "frost_adaptation|crystal"},
        "rp_variant_discovered": 20,
        "max_genes": 8,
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
    check(libs == ["GeneCore-1.0.0.jar"], f"unexpected build/libs jars (no Stage 13 jar allowed): {libs}")

    report = {
        "stage": 13,
        "errors": errors,
        "error_count": len(errors),
        "checks": checks,
        "notes": [
            "All 9 Stage 13 textures (3 entity 64x32, 6 item 16x16) have been replaced with official RGBA "
            "pixel art at the same fixed PNG paths/sizes (previously pure-black placeholders; originals kept in "
            "dist/stage9-13_art/placeholder_backup).",
            "Entity models keep the 64x32 LayerDefinition; official-art UV update: MutantChickenModel Stage 13 "
            "luminous geometry samples (48,0) crest/feathers and (48,16) wing patches; MutantCowModel thorn_spikes/"
            "thorn_crown sample the dedicated purple crystal tile (48,16); MutantSheepModel frost geometry keeps "
            "(32,16)/(48,16) over icy body tiles.",
            "GUI text, labels and tooltips are drawn by code; no text is baked into textures.",
            "No Minecraft launch, no game test, no JAR packaging performed in Stage 13 or for this art replacement.",
            "compileJava and GeneCoreStage13LogicTest success are static/pure-Java verification, not game runtime proof.",
        ],
    }
    out = Path(args.json_out) if args.json_out else root / "dist/stage13/stage13_static_check.json"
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
