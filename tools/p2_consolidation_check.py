"""P2 consolidation static checks for GeneCore 1.0.0 (no Minecraft launch, no JAR build).

Checks registry/asset/language/recipe integrity, removal of the research/quest/codex/calibrator/
organ-runtime systems, the single tutorial book + extension API, unified DNA sample tube and the
single five-species embryo gate. Writes a machine-readable summary to dist/p2_consolidation_tutorial/.
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "src/main/resources"
JAVA = ROOT / "src/main/java/com/genecore"
TEST = ROOT / "src/test/java/com/genecore"
DIST = ROOT / "dist/p2_consolidation_tutorial"
DIST.mkdir(parents=True, exist_ok=True)

errors: list[str] = []
warnings: list[str] = []
checks = 0
metrics: dict[str, object] = {}


def check(cond: bool, msg: str) -> None:
    global checks
    checks += 1
    if not cond:
        errors.append(msg)


def warn(cond: bool, msg: str) -> None:
    if not cond:
        warnings.append(msg)


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def js(path: Path):
    return json.loads(read(path))


def strip_comments(src: str) -> str:
    src = re.sub(r"/\*.*?\*/", "", src, flags=re.S)
    return re.sub(r"//[^\n]*", "", src)


# ---------------------------------------------------------------- registry inventory
mod_items = read(JAVA / "registry/ModItems.java")
mod_blocks = read(JAVA / "registry/ModBlocks.java")
mod_bes = read(JAVA / "registry/ModBlockEntities.java")
mod_menus = read(JAVA / "registry/ModMenus.java")
mod_recipes = read(JAVA / "registry/ModRecipes.java")

item_ids = re.findall(r'ITEMS\.register(?:SimpleItem|Item)?\(\s*"([a-z0-9_]+)"', mod_items)
block_pairs = re.findall(r'public static final DeferredBlock<[^>]+>\s+([A-Z0-9_]+)\s*=\s*\w+\("([a-z0-9_]+)"\)', mod_blocks)
block_by_field = {field: bid for field, bid in block_pairs}
block_ids = [bid for _, bid in block_pairs]
be_ids = re.findall(r'BLOCK_ENTITIES\.register\(\s*"([a-z0-9_]+)"', mod_bes)
menu_ids = re.findall(r'=\s*register\w*\(\s*"([a-z0-9_]+)"', mod_menus)
energy_src_text = read(JAVA / "energy/MachineEnergyRegistry.java")
energy_consts = dict(re.findall(r'public static final String ([A-Z0-9_]+) = "([a-z0-9_]+)"', energy_src_text))
energy_fields = [energy_consts.get(f, f) for f in re.findall(r'new MachineEnergyProfile\(\s*([A-Z0-9_]+)\s*,', energy_src_text)]
recipe_types = set(re.findall(r'SERIALIZERS\.register\(\s*"([a-z0-9_]+)"', mod_recipes))
recipe_type_defs = set(re.findall(r'TYPES\.register\(\s*"([a-z0-9_]+)"', mod_recipes))

metrics["items"] = len(item_ids)
metrics["blocks"] = len(block_ids)
metrics["block_entities"] = len(be_ids)
metrics["menus"] = len(menu_ids)
metrics["energy_profiles"] = len(energy_fields)
metrics["recipe_serializers"] = sorted(recipe_types)
metrics["recipe_types"] = sorted(recipe_type_defs)

check(len(item_ids) == len(set(item_ids)), "duplicate ModItems registration id")
check(len(block_ids) == len(set(block_ids)), "duplicate ModBlocks registration id")
check(len(block_ids) == 18, f"expected 18 machine blocks, got {len(block_ids)}")
check(set(block_ids) == set(be_ids), "ModBlockEntities ids do not match ModBlocks ids")
check(set(block_ids) == set(menu_ids), "ModMenus ids do not match ModBlocks ids")
check(set(block_ids) == set(energy_fields), f"MachineEnergyRegistry does not cover every machine block: {sorted(set(block_ids) ^ set(energy_fields))}")
check("dna_combination" in recipe_types, "dna_combination serializer missing")
check((recipe_types - {"dna_combination"}) == recipe_type_defs, "recipe serializer/type sets differ")

# ---------------------------------------------------------------- legacy systems removed
removed_java = [
    "genecore/ResearchService.java", "genecore/ResearchCatalog.java", "genecore/ResearchConfig.java",
    "genecore/CodexData.java", "quest", "bank", "foundation/organ",
    "client/ClientCodexData.java", "client/ClientQuestData.java", "client/CodexScreen.java",
    "client/QuestJournalScreen.java", "client/GeneAnalyzerScreen.java", "client/GeneEditorScreen.java",
    "client/GeneBankScreen.java", "client/EnergyCalibratorScreen.java",
    "items/GeneCodexItem.java", "items/QuestJournalItem.java", "items/GeneDataItem.java",
    "items/MutationRecordItem.java", "items/MutationResearchNoteItem.java", "items/OrganSampleItem.java",
    "items/EnergyMeterItem.java", "items/EfficiencyModuleItem.java", "items/GeneArchiveCrateItem.java",
    "items/ArchiveCarrierItem.java", "items/SpecimenLabelItem.java",
    "machine/GeneAnalyzerBlockEntity.java", "machine/GeneAnalyzerMenu.java",
    "machine/GeneEditorBlockEntity.java", "machine/GeneEditorMenu.java",
    "machine/GeneBankBlockEntity.java", "machine/GeneBankMenu.java",
    "machine/EnergyCalibratorBlock.java", "machine/EnergyCalibratorBlockEntity.java",
    "machine/EnergyCalibratorMenu.java", "machine/EnergyModuleInteractions.java",
    "genecore/GeneAnalyzerLogic.java", "genecore/GeneEditingLogic.java",
    "genecore/NaturalMutationEngine.java", "genecore/NaturalMutationService.java",
    "genecore/NaturalMutationSettings.java", "config/NaturalMutationConfig.java",
    "energy/CalibratableMachine.java", "energy/EnergyCalibratorLogic.java",
    "recipe/HybridEmbryoRecipe.java", "api/ResearchTreeSpec.java", "extension/ResearchResolver.java",
    "foundation/core/OrganDescriptor.java", "foundation/core/OrganState.java",
    "foundation/biology/OrganProfile.java",
]
for rel in removed_java:
    check(not (JAVA / rel).exists(), f"removed runtime path still exists: {rel}")

removed_identifiers = [
    "ResearchService", "ResearchCatalog", "ResearchConfig", "CodexData", "QuestEvents", "ClientCodexData",
    "ClientQuestData", "CodexScreen", "QuestJournalScreen", "GeneCodexItem", "QuestJournalItem",
    "MutationRecordItem", "MutationResearchNoteItem", "GeneDataItem", "GeneAnalyzerBlockEntity",
    "GeneEditorBlockEntity", "GeneBankBlockEntity", "EnergyCalibratorBlock", "EnergyCalibratorBlockEntity",
    "CalibratableMachine", "EnergyCalibratorLogic", "EnergyModuleInteractions", "EfficiencyModuleItem",
    "EnergyMeterItem", "GeneArchiveCrateItem", "ArchiveCarrierItem", "SpecimenLabelItem", "OrganSampleItem",
    "NaturalMutationEngine", "NaturalMutationService", "NaturalMutationConfig", "NaturalMutationSettings",
    "OrganSystem", "OrganState", "OrganProfile", "ResearchResolver", "ResearchTreeSpec",
    "registerResearchTree", "FinalizeSpawnEvent", "HybridEmbryoRecipe",
]
removed_code_ids = ["energy_calibrator", "gene_analyzer", "gene_bank", "gene_editor", "organ_sample"]
for path in sorted(JAVA.rglob("*.java")):
    code = strip_comments(read(path))
    for ident in removed_identifiers:
        check(ident not in code, f"removed identifier {ident} still referenced in {path.relative_to(JAVA)}")
    for rid in removed_code_ids:
        check(rid not in code, f"removed id string {rid} still referenced in {path.relative_to(JAVA)}")

check("registerGuideChapter" in read(JAVA / "api/AddonContext.java"), "AddonContext.registerGuideChapter missing")
check("registerResearchTree" not in read(JAVA / "api/AddonContext.java"), "AddonContext.registerResearchTree remains")
check((JAVA / "api/OrganSpec.java").is_file(), "organ API OrganSpec removed")
check("registerOrgan" in read(JAVA / "api/AddonContext.java"), "registerOrgan API removed")
check("GUIDE_CHAPTER" in read(JAVA / "api/ContentType.java") and "GUIDE_PAGE" in read(JAVA / "api/ContentType.java"),
      "guide content types missing")
check("RESEARCH_TREE" not in read(JAVA / "api/ContentType.java"), "RESEARCH_TREE content type remains")
check("guide_chapter" in read(JAVA / "extension/AddonJsonCodec.java"), "JSON guide_chapter codec missing")
check((JAVA / "api/GuideChapterSpec.java").is_file() and (JAVA / "api/GuidePageSpec.java").is_file(),
      "guide chapter/page API specs missing")
check("guideChapters()" in read(JAVA / "api/GeneCoreApi.java"), "GeneCoreApi.guideChapters missing")

removed_resource_ids = [
    "calibration_catalyst", "efficiency_module", "energy_calibrator", "energy_meter", "gene_analyzer",
    "gene_bank", "gene_codex", "gene_editor", "organ_sample", "quest_journal", "research_codex",
    "specimen_label", "gene_archive_crate", "archive_card", "gene_data", "hybrid_embryo_crafting",
    "mutation_record", "mutation_research_note", "embryo_incubator", "mutation_marker",
    "growth_record", "incubator", "dna_replicator_basic", "dna_replicator_advanced",
    "chicken_sample", "cow_sample", "sheep_sample", "horse_sample", "villager_sample",
    "chicken_embryo", "cow_embryo", "sheep_embryo", "horse_embryo", "villager_embryo",
]
check(not (RES / "data/genecore/quest").exists(), "quest data directory still exists")
for rid in removed_resource_ids:
    check(not (RES / f"data/genecore/recipe/{rid}.json").exists(), f"removed recipe still exists: {rid}")
    check(not (RES / f"assets/genecore/models/item/{rid}.json").exists(), f"removed item model still exists: {rid}")

removed_block_ids = ["energy_calibrator", "gene_analyzer", "gene_bank", "gene_editor", "embryo_incubator", "incubator",
                     "dna_replicator_basic", "dna_replicator_advanced"]
for bid in removed_block_ids:
    for rel in [f"assets/genecore/blockstates/{bid}.json", f"assets/genecore/models/block/{bid}.json",
                f"assets/genecore/models/block/{bid}_active.json", f"assets/genecore/models/item/{bid}.json",
                f"data/genecore/loot_table/blocks/{bid}.json", f"assets/genecore/textures/gui/{bid}.png"]:
        check(not (RES / rel).exists(), f"removed block asset still exists: {rel}")

scan_roots = [RES / "data", RES / "assets/genecore/models", RES / "assets/genecore/blockstates"]
scanned_files = 0
for base in scan_roots:
    for path in sorted(base.rglob("*.json")):
        scanned_files += 1
        text = read(path)
        for rid in removed_resource_ids + removed_block_ids:
            if f"genecore:{rid}" in text:
                errors.append(f"removed id genecore:{rid} referenced by {path.relative_to(RES)}")
metrics["resource_json_scanned"] = scanned_files

# ---------------------------------------------------------------- language files
lang = {code: js(RES / f"assets/genecore/lang/{code}.json") for code in ("en_us", "zh_cn")}
check(set(lang["en_us"]) == set(lang["zh_cn"]), "en_us/zh_cn key sets differ")
metrics["lang_keys"] = len(lang["en_us"])
for key in lang["en_us"]:
    check(not key.startswith(("quest.", "tech.", "organ.", "gui.genecore.codex.")), f"removed language key remains: {key}")
    check(str(lang["en_us"][key]).strip() != "" and str(lang["zh_cn"][key]).strip() != "", f"empty translation: {key}")

# every literal Component.translatable key must exist in both languages
VANILLA_KEYS = {"container.inventory"}
literal_keys: set[str] = set()
dynamic_prefixes: set[str] = set()
for path in sorted(JAVA.rglob("*.java")):
    text = read(path)
    for m in re.finditer(r'Component\.translatable\(\s*"([^"]+)"', text):
        literal_keys.add(m.group(1))
    for m in re.finditer(r'Component\.translatable\(\s*"([^"]+)"\s*\+', text):
        dynamic_prefixes.add(m.group(1))
for key in sorted(literal_keys):
    if key in VANILLA_KEYS:
        continue
    if key.endswith("."):
        check(any(k.startswith(key) for k in lang["en_us"]), f"Java dynamic translation prefix has no keys: {key}")
        continue
    check(key in lang["en_us"] and key in lang["zh_cn"], f"Java translation key missing from lang: {key}")
for prefix in sorted(dynamic_prefixes):
    check(any(k.startswith(prefix) for k in lang["en_us"]), f"dynamic translation prefix has no keys: {prefix}")
metrics["java_literal_lang_keys"] = len(literal_keys)

# ---------------------------------------------------------------- items/assets/lang coverage
item_set = set(item_ids)
block_set = set(block_ids)
registered = item_set | block_set


def texture_exists(ref: str) -> bool:
    if not ref.startswith("genecore:"):
        return True
    return (RES / "assets/genecore/textures" / (ref.split(":", 1)[1] + ".png")).is_file()


missing_models = []
missing_textures = []
for iid in sorted(item_set):
    mp = RES / f"assets/genecore/models/item/{iid}.json"
    if not mp.is_file():
        missing_models.append(iid)
        continue
    model = js(mp)
    for ref in model.get("textures", {}).values():
        if isinstance(ref, str) and not texture_exists(ref):
            missing_textures.append(f"{iid}:{ref}")
    lang_key = f"item.genecore.{iid}"
    check(lang_key in lang["en_us"] and lang_key in lang["zh_cn"], f"item lang key missing: {lang_key}")
check(not missing_models, f"item models missing: {missing_models}")
check(not missing_textures, f"item model textures missing: {missing_textures}")

missing_block_assets = []
for bid in sorted(block_set):
    for rel in [f"assets/genecore/blockstates/{bid}.json", f"assets/genecore/models/block/{bid}.json",
                f"assets/genecore/models/item/{bid}.json", f"data/genecore/loot_table/blocks/{bid}.json"]:
        if not (RES / rel).is_file():
            missing_block_assets.append(rel)
    lang_key = f"block.genecore.{bid}"
    check(lang_key in lang["en_us"] and lang_key in lang["zh_cn"], f"block lang key missing: {lang_key}")
check(not missing_block_assets, f"block assets missing: {missing_block_assets}")

# every model file under models/block must reference existing textures
for mp in sorted((RES / "assets/genecore/models/block").glob("*.json")):
    model = js(mp)
    for ref in model.get("textures", {}).values():
        if isinstance(ref, str):
            check(texture_exists(ref), f"block model {mp.name} missing texture {ref}")

# blockstates must reference existing block models
for bp in sorted((RES / "assets/genecore/blockstates").glob("*.json")):
    state = js(bp)
    for variant in state.get("variants", {}).values():
        for key in ("model",):
            if key in variant:
                model_ref = variant[key]
                if model_ref.startswith("genecore:"):
                    rel = "assets/genecore/models/" + model_ref.split(":", 1)[1] + ".json"
                    check((RES / rel).is_file(), f"blockstate {bp.name} references missing model {model_ref}")

# ---------------------------------------------------------------- tutorial book & guide
tutorial_src = read(JAVA / "tutorial/TutorialCatalog.java")
chapter_defs = re.findall(r'list\.add\(chapter\("([a-z_]+)",\s*"genecore:([a-z_]+)",\s*(\d+)', tutorial_src)
check(len(chapter_defs) == 9, f"TutorialCatalog core chapters expected 9, got {len(chapter_defs)}")
page_defs = re.findall(r'page\("([a-z0-9_]+)"([^)]*)\)', tutorial_src)
check(len(page_defs) == 18, f"TutorialCatalog core pages expected 18, got {len(page_defs)}")
for cid, icon, _order in chapter_defs:
    check(icon in registered, f"tutorial chapter {cid} icon not registered: {icon}")
    for suffix in ("title",):
        key = f"guide.genecore.chapter.{cid}.{suffix}"
        check(key in lang["en_us"] and key in lang["zh_cn"], f"tutorial chapter lang missing: {key}")
    check(lang["en_us"].get(f"guide.genecore.chapter.{cid}.title", "?").strip() != "", f"empty chapter title {cid}")
for pid, icons in page_defs:
    for suffix in ("title", "body"):
        key = f"guide.genecore.page.{pid}.{suffix}"
        check(key in lang["en_us"] and key in lang["zh_cn"], f"tutorial page lang missing: {key}")
    for icon in re.findall(r'"genecore:([a-z0-9_]+)"', icons):
        check(icon in registered, f"tutorial page {pid} icon not registered: {icon}")
for key in ("guide.genecore.empty", "guide.genecore.prev", "guide.genecore.next",
            "item.genecore.tutorial_book"):
    check(key in lang["en_us"] and key in lang["zh_cn"], f"tutorial book lang missing: {key}")
check(item_ids.count("tutorial_book") == 1, "tutorial_book must be registered exactly once")
tutorial_aliases = ["gene_codex", "research_codex", "tutorial_guide", "quest_journal", "quest_scroll"]
for alias in tutorial_aliases:
    check(f'ITEMS.addAlias(GeneCore.rl("{alias}"), GeneCore.rl("tutorial_book"))' in mod_items,
          f"legacy book alias missing: {alias}")
for rel in ("assets/genecore/textures/item/tutorial_book.png", "assets/genecore/models/item/tutorial_book.json",
            "assets/genecore/textures/gui/tutorial_book.png", "data/genecore/recipe/tutorial_book.json"):
    check((RES / rel).is_file(), f"tutorial book resource missing: {rel}")
for rel in ("items/TutorialBookItem.java", "client/TutorialBookScreen.java"):
    check((JAVA / rel).is_file(), f"tutorial book class missing: {rel}")

# ---------------------------------------------------------------- unified DNA tube
dna_regs = re.findall(r'ITEMS\.register(?:SimpleItem|Item)?\(\s*"(dna_sample_tube|sample_tube|dna|cdna|sequenced_dna|gene_vector)"', mod_items)
check(dna_regs == ["dna_sample_tube"], f"only dna_sample_tube may be registered, got {dna_regs}")
for alias in ("sample_tube", "dna", "cdna", "sequenced_dna", "gene_vector"):
    check(f'ITEMS.addAlias(GeneCore.rl("{alias}"), GeneCore.rl("dna_sample_tube"))' in mod_items,
          f"legacy DNA carrier alias missing: {alias}")
for alias in ("rna",):
    check(f'ITEMS.addAlias(GeneCore.rl("{alias}"), GeneCore.rl("rna_sample_tube"))' in mod_items,
          "legacy RNA carrier alias missing")
for alias in ("protein",):
    check(f'ITEMS.addAlias(GeneCore.rl("{alias}"), GeneCore.rl("protein_sample_tube"))' in mod_items,
          "legacy protein carrier alias missing")
for tube in ("dna_sample_tube", "rna_sample_tube", "protein_sample_tube"):
    check(tube in item_set, f"sample tube item missing: {tube}")
    check((RES / f"data/genecore/tags/item/sample_tubes.json").is_file(), "sample_tubes item tag missing")
if (RES / "data/genecore/tags/item/sample_tubes.json").is_file():
    values = set(js(RES / "data/genecore/tags/item/sample_tubes.json").get("values", []))
    check(values == {f"genecore:{t}" for t in ("dna_sample_tube", "rna_sample_tube", "protein_sample_tube")},
          f"sample_tubes tag values unexpected: {sorted(values)}")
if (RES / "data/genecore/tags/item/pcr_templates.json").is_file():
    values = js(RES / "data/genecore/tags/item/pcr_templates.json").get("values", [])
    check(set(values) == {"genecore:dna_sample_tube"},
          f"pcr_templates must hold only dna_sample_tube (PCR rejects crude extract), got {values}")
for old_tag in ("dna_sample_tubes.json", "rna_sample_tubes.json", "protein_sample_tubes.json"):
    check(not (RES / "data/genecore/tags/item" / old_tag).exists(), f"stale per-kind tube tag exists: {old_tag}")

# ---------------------------------------------------------------- recipes and machine references
RECIPE_DIR = RES / "data/genecore/recipe"
recipe_files = sorted(RECIPE_DIR.glob("*.json"))
metrics["recipes"] = len(recipe_files)
recipe_refs = 0
for rp in recipe_files:
    data = js(rp)
    rtype = data.get("type", "")
    if rtype.startswith("genecore:"):
        check(rtype.split(":", 1)[1] in recipe_types, f"recipe {rp.name} uses unregistered type {rtype}")
    stack = [(rp.name, "$", data)]
    while stack:
        fname, path, node = stack.pop()
        if isinstance(node, dict):
            for k, v in node.items():
                if k in ("item", "id") and isinstance(v, str) and v.startswith("genecore:"):
                    recipe_refs += 1
                    check(v.split(":", 1)[1] in registered, f"recipe {fname}{path} references unregistered item {v}")
                stack.append((fname, path + "." + str(k), v))
        elif isinstance(node, list):
            for idx, v in enumerate(node):
                stack.append((fname, path + f"[{idx}]", v))
metrics["recipe_item_refs_checked"] = recipe_refs
check(not (RECIPE_DIR / "hybrid_embryo_crafting.json").exists(), "hybrid_embryo_crafting recipe must be gone")

# every machine block must be recognized by some machine block entity / menu / energy profile already checked.
# machine recipes should exist for the recipe-driven machines
machine_recipe_expect = {
    "gene_extraction": True, "pcr": True, "reverse_transcription": True, "electrophoresis": True,
    "vector_assembly": True, "embryo_culture": True, "incubation": True, "gene_scan": True,
    "dna_combination": True,
}
for rt in machine_recipe_expect:
    count = sum(1 for rp in recipe_files if js(rp).get("type") == f"genecore:{rt}")
    metrics[f"recipes_{rt}"] = count
    check(count >= 1, f"no recipe JSON uses registered genecore recipe type {rt}")

# ---------------------------------------------------------------- D1/D2 energy + D8 electrophoresis + D9 embryo
energy_src = strip_comments(read(JAVA / "energy/EnergyBalance.java"))
balance_math = strip_comments(read(JAVA / "energy/EnergyBalanceMath.java"))
profile_src = strip_comments(read(JAVA / "energy/MachineEnergyProfile.java"))
check("calibrat" not in energy_src.lower() and "tier" not in energy_src.lower(), "EnergyBalance still has calibrator/tier logic")
check("calibrat" not in balance_math.lower() and "tier" not in balance_math.lower(), "EnergyBalanceMath still has calibrator/tier logic")
check("calibrat" not in profile_src.lower() and "tier" not in profile_src.lower(), "MachineEnergyProfile still has calibrator/tier fields")
check("ENERGY_CALIBRATOR" not in mod_blocks and "GENE_BANK" not in mod_blocks and "GENE_EDITOR" not in mod_blocks
      and "GENE_ANALYZER" not in mod_blocks, "removed machine block constants remain in ModBlocks")
check("energy_calibrator" not in read(JAVA / "foundation/industrial/BioDomeModuleCatalog.java"), "dead energy_calibrator module entry remains")

electro = read(JAVA / "machine/ElectrophoresisBlockEntity.java")
check("extractItem(1, 1, false)" in electro, "electrophoresis does not consume buffer")
check("extractItem(0" not in electro, "electrophoresis must not consume DNA sample tube")
check("setStackInSlot" not in electro and ".insertItem(" not in electro, "electrophoresis must not produce any item output")
check("OUTPUT_SLOT" not in electro, "electrophoresis still declares an output slot")
electro_recipe = read(JAVA / "recipe/ElectrophoresisRecipe.java")
check("return ItemStack.EMPTY;" in electro_recipe, "electrophoresis recipe must not expose an item product")
check("electrophoresis_sequenced" not in electro_recipe, "electrophoresis recipe still fabricates a DNA output")
jei = read(JAVA / "compat/jei/GeneCoreJeiPlugin.java")
gel_layout = jei.split("private static void layoutGel", 1)[1].split("private static void layoutVector", 1)[0]
check("addOutputSlot" not in gel_layout, "JEI electrophoresis layout must not show an output slot")

embryo = read(JAVA / "genecore/EmbryoIncubationLogic.java")
for species in ("SPECIES_CHICKEN", "SPECIES_COW", "SPECIES_SHEEP", "SPECIES_HORSE", "SPECIES_VILLAGER"):
    check(species in embryo, f"embryo gate missing {species}")
check("SUPPORTED_SPECIES = Set.of(" in embryo, "embryo gate must be one shared set")

# ---------------------------------------------------------------- Stage 23 extract / entities / EMI / embryo cleanup
check("BIOLOGICAL_EXTRACT" in mod_items and "biological_extract" in item_set,
      "crude biological_extract item missing")
check("BIOLOGICAL_SAMPLE" not in mod_items and "biological_sample" not in item_set,
      "Stage 33: vanilla biological_sample item must be removed")
check("EMBRYO =" in mod_items and "embryo" in item_set,
      "unified embryo item missing")
for legacy_sample in ("chicken_sample", "cow_sample", "sheep_sample", "horse_sample", "villager_sample"):
    check(f'ITEMS.addAlias(GeneCore.rl("{legacy_sample}"), GeneCore.rl("biological_sample"))' not in mod_items,
          f"Stage 33: legacy vanilla sample alias must be removed: {legacy_sample}")
for legacy_embryo in ("chicken_embryo", "cow_embryo", "sheep_embryo", "horse_embryo", "villager_embryo"):
    check(f'ITEMS.addAlias(GeneCore.rl("{legacy_embryo}"), GeneCore.rl("embryo"))' in mod_items,
          f"legacy embryo id not aliased to embryo: {legacy_embryo}")
for natural_sample in ("luminous_chicken_sample", "thorn_cow_sample", "frost_crystal_sheep_sample",
                       "frosthorn_ram_sample", "emberback_boar_sample", "crystalback_borer_sample",
                       "lumen_weaver_sample"):
    check(natural_sample in item_set, f"natural-mutant independent sample missing: {natural_sample}")
for host in ("chicken", "cow", "sheep", "horse", "villager"):
    ep = RECIPE_DIR / f"embryo_from_{host}_sample.json"
    check(not ep.is_file(), f"Stage 33: vanilla host embryo recipe must be removed: {ep.name}")
    xp = RECIPE_DIR / f"gene_extraction_{host}_sample.json"
    check(not xp.is_file(), f"Stage 33: vanilla host extraction recipe must be removed: {xp.name}")
for native_species in ("luminous_chicken", "thorn_cow", "frost_crystal_sheep",
                       "frosthorn_ram", "emberback_boar", "crystalback_borer", "lumen_weaver"):
    ep = RECIPE_DIR / f"embryo_from_{native_species}_sample.json"
    check(ep.is_file(), f"Stage 33: native embryo crafting recipe missing: embryo_from_{native_species}_sample.json")
    if ep.is_file():
        ed = js(ep)
        ing = ed.get("ingredients", [])
        check(any(isinstance(i, dict) and i.get("item") == f"genecore:{native_species}_sample" for i in ing),
              f"embryo recipe {ep.name} must consume the dedicated native sample")
        res = ed.get("result", {})
        check(res.get("id") == "genecore:embryo"
              and res.get("components", {}).get("genecore:species") == f"genecore:{native_species}",
              f"embryo recipe {ep.name} must output species-tagged embryo")
    xp = RECIPE_DIR / f"gene_extraction_{native_species}_sample.json"
    check(xp.is_file(), f"native sample extraction recipe missing: {xp.name}")
base_tag = js(RES / "data/genecore/tags/item/base_embryos.json").get("values", [])
check(base_tag == ["genecore:embryo"], f"base_embryos tag must hold only unified embryo, got {base_tag}")
check("EXTRACT_DATA" in read(JAVA / "registry/ModDataComponents.java"),
      "extract_data data component missing")
check((RES / "assets/genecore/textures/item/biological_extract.png").is_file(),
      "biological_extract texture missing")
for entity_id in ("luminous_chicken", "thorn_cow", "frost_crystal_sheep",
                  "frosthorn_ram", "emberback_boar", "crystalback_borer", "lumen_weaver"):
    check(f"{entity_id.upper()} =" in read(JAVA / "registry/ModEntities.java"),
          f"EntityType missing for {entity_id}")
    check(f"DeferredSpawnEggItem" in mod_items and f"{entity_id}_spawn_egg" in item_set,
          f"real spawn egg missing for {entity_id}")
    check((RES / f"assets/genecore/textures/entity/{entity_id}.png").is_file(),
          f"entity texture missing for {entity_id}")
    egg_model = js(RES / f"assets/genecore/models/item/{entity_id}_spawn_egg.json")
    check(egg_model.get("parent") == "minecraft:item/template_spawn_egg",
          f"spawn egg must use vanilla template_spawn_egg model: {entity_id}")
for removed_java in ("machine/EmbryoIncubatorBlockEntity.java", "machine/EmbryoIncubatorMenu.java",
                     "client/EmbryoIncubatorScreen.java", "network/EmbryoIncubatorStartPayload.java"):
    check(not (JAVA / removed_java).exists(), f"legacy embryo incubator class still exists: {removed_java}")
check("embryo_culture_chamber" in mod_blocks and "battery" in mod_blocks,
      "embryo culture (with merged hatching) or battery block missing")
check("EMBRYO_INCUBATOR" not in mod_blocks and "EMBRYO_INCUBATOR" not in read(JAVA / "registry/ModBlockEntities.java"),
      "legacy embryo_incubator registration remains")
check(not (JAVA / "machine/DnaReplicatorBlockEntity.java").exists(),
      "DNA replicator class should be merged into PCR cycler")
check("DNA_REPLICATOR" not in mod_blocks and "DNA_REPLICATOR" not in read(JAVA / "registry/ModBlockEntities.java")
      and "DNA_REPLICATOR" not in read(JAVA / "registry/ModMenus.java"),
      "legacy DNA replicator registrations remain; use PCR cycler copy mode")
pcr_src = read(JAVA / "machine/PcrCyclerBlockEntity.java")
check("tickCopy" in pcr_src and "DnaService.copy" in pcr_src and "ADVANCED_MULTI_AND_GENOME" in pcr_src,
      "PCR cycler copy mode missing (merged DNA replicator)")
check("nextCopyMode" in pcr_src and "hasCopyReagents" in pcr_src
      and "extractItem(SLOT_POLYMERASE" in pcr_src and "extractItem(SLOT_BUFFER" in pcr_src,
      "PCR copy mode must use primer-absent mode and consume polymerase/buffer")
check("ExtractStacks" not in pcr_src and "DnaStacks.isDna(template)" in pcr_src
      and "stack.is(ModTags.Items.PCR_TEMPLATES) && DnaStacks.isDna(stack)" in pcr_src,
      "PCR cycler must accept DNA templates only, never crude biological extract")
scanner_src = read(JAVA / "machine/GeneScannerBlockEntity.java")
check("ExtractStacks.isExtract" in scanner_src and "extract_purification" in scanner_src
      and "DnaStacks.ofGene" in scanner_src,
      "gene scanner must purify biological extract into DNA")
check(not (JAVA / "items/ScanReportItem.java").exists() and "scan_report" not in item_set
      and not (RES / "assets/genecore/models/item/scan_report.json").exists(),
      "gene detection report item must remain removed")
for recipe in sorted((RES / "data/genecore/recipe").glob("gene_extraction_*.json")):
    data = js(recipe)
    outputs = data.get("outputs", [])
    check(len(outputs) > 0, f"extraction recipe has no outputs: {recipe.name}")
    for out in outputs:
        stack = out.get("stack", {})
        check(stack.get("id") == "genecore:biological_extract",
              f"extractor must only output biological_extract: {recipe.name}")
        comps = stack.get("components", {})
        check("genecore:extract_data" in comps, f"extract output missing extract_data: {recipe.name}")
        check("genecore:dna_data" not in comps and "genecore:rna_data" not in comps
              and "genecore:protein_data" not in comps,
              f"extractor must not output finished tubes: {recipe.name}")
emi_plugin = JAVA / "compat/emi/GeneCoreEmiPlugin.java"
check(emi_plugin.is_file() and "@EmiEntrypoint" in read(emi_plugin), "native EMI plugin missing")
check("emi-neoforge" in read(ROOT / "build.gradle"), "EMI compile-only dependency missing from build.gradle")

# ---------------------------------------------------------------- known legacy/inert items documented as warnings
check("ITEMS.registerItem(\"hybrid_embryo\"" in mod_items, "inert hybrid_embryo legacy item missing")
warn("hybrid_embryo" in read(JAVA / "registry/ModCreativeTab.java"),
     "hybrid_embryo stays out of the creative tab (legacy inert save-compat item)")
check("SPAWN_EGG" in read(JAVA / "registry/ModCreativeTab.java"),
      "original-species spawn eggs must be visible in the creative tab")
check("MUTATION_MARKER" not in mod_items and "mutation_marker" not in item_set,
      "mutation_marker item must be removed")
warn("energy_cell" in read(JAVA / "registry/ModItems.java"), "energy_cell retained as cell-culture material")
check("SOURCE_RESEARCH_NOTE" not in read(JAVA / "genecore/MutantVariantEngine.java"),
      "legacy research_note mutation source constant must be removed")

# ---------------------------------------------------------------- Stage 30: dominance / sequence / integrity removal
for removed_java in (
        "foundation/core/Dominance.java",
        "foundation/expression/ExpressionRolls.java",
        "foundation/analysis/AnalysisService.java",
        "foundation/analysis/AnalysisReport.java",
        "foundation/analysis/ScanDepth.java",
        "foundation/cell/CellCultureService.java",
        "foundation/cell/CellCultureState.java",
        "foundation/cell/CellStage.java",
        "foundation/cell/CultureMode.java"):
    check(not (JAVA / removed_java).exists(), f"Stage 30: removed class still exists: {removed_java}")
check(not (JAVA / "foundation/analysis").exists(), "Stage 30: dead analysis package must be gone")
gene_src = read(JAVA / "genecore/Gene.java")
gene_def_src = read(JAVA / "foundation/gene/GeneDefinition.java")
allele_src = read(JAVA / "foundation/gene/GeneAllele.java")
instance_src = read(JAVA / "genecore/GeneInstance.java")
profile_src = read(JAVA / "genecore/GeneticProfile.java")
expression_src = read(JAVA / "foundation/expression/ExpressionService.java")
for legacy_token in ("dominant", "recessive", "expressionChance", "sequence", "integrity"):
    check(legacy_token not in gene_src and legacy_token not in gene_def_src,
          f"Stage 30: legacy token {legacy_token} still present in Gene/GeneDefinition")
    check(legacy_token not in allele_src and legacy_token not in instance_src and legacy_token not in profile_src,
          f"Stage 30: legacy token {legacy_token} still present in allele/instance/profile")
check("ExpressionRolls" not in expression_src and "evaluate(ExpressionInput" in expression_src,
      "Stage 30: expression evaluation must be deterministic without ExpressionRolls")
for forbidden_method in ("decayIntegrity", "averageIntegrity", "inheritedIntegrity", "clampIntegrity"):
    check(forbidden_method not in read(JAVA / "genecore/ExpressionEngine.java")
          and forbidden_method not in profile_src,
          f"Stage 30: integrity/stability residue method remains: {forbidden_method}")
spec_src = read(JAVA / "api/GeneSpec.java")
json_codec_src = read(JAVA / "extension/AddonJsonCodec.java")
for api_legacy in ("dominant", "expressionChance", "expression_chance", "sequence"):
    check(api_legacy not in spec_src and api_legacy not in json_codec_src,
          f"Stage 30: removed addon field still present: {api_legacy}")
check("Dominance" not in profile_src and "Dominance" not in read(JAVA / "genecore/ExpressionEngine.java"),
      "Stage 30: dominance references must not remain in expression/profile code")
check(len(lang["zh_cn"]) == 846 and len(lang["en_us"]) == 846,
      "Stage 33/34: zh/en language files must both have 846 keys after recipe-viewer and phenotype-class labels")
for removed_key in ("gene.genecore.format.dominant", "gene.genecore.format.recessive",
                    "growth.genecore.gui.dominant", "growth.genecore.gui.recessive",
                    "tooltip.genecore.gene.dominant", "tooltip.genecore.gene.recessive",
                    "tooltip.genecore.gene.sequence", "tooltip.genecore.gene.expression",
                    "gui.genecore.embryo_editor.recessive", "gui.genecore.growth.mutation_source.research_note"):
    check(removed_key not in lang["zh_cn"] and removed_key not in lang["en_us"],
          f"Stage 30: removed language key still present: {removed_key}")
check("gui.genecore.embryo_editor.suppressed" in lang["zh_cn"]
      and "gui.genecore.embryo_editor.suppressed" in lang["en_us"],
      "Stage 30: conflict-suppressed label missing")
for key in ("zh_cn", "en_us"):
    values = " ".join(lang[key].values())
    for word in ("显性", "隐性", "表达概率", "碱基序列", "Dominant:", "Recessive:", "Sequence:"):
        check(word not in values, f"Stage 30: dominance/sequence wording remains in {key}: {word}")
for removed_const in ("CELL_CULTURE_SCHEMA", "ORGAN_SAMPLE_SCHEMA"):
    check(removed_const not in read(JAVA / "foundation/core/FoundationVersion.java"),
          f"Stage 30: stale schema constant remains: {removed_const}")
check((TEST / "GeneCoreStage30SimplificationLogicTest.java").is_file(),
      "Stage 30 simplification logic test missing")

# ---------------------------------------------------------------- Stage 31: emberback boar neutral melee retaliation
boar_entity_src = read(JAVA / "entities/EmberbackBoarEntity.java")
entity_registry_src = read(JAVA / "registry/ModEntities.java")
check("class EmberbackBoarEntity extends Pig" in boar_entity_src
      and "super.registerGoals()" in boar_entity_src,
      "Stage 31: emberback boar must keep inheriting vanilla Pig goals")
check("MeleeAttackGoal" in boar_entity_src and "HurtByTargetGoal" in boar_entity_src
      and "PanicGoal" in boar_entity_src and "setAlertOthers()" in boar_entity_src,
      "Stage 31: boar needs retaliatory melee target goals and panic removal")
check("ATTACK_DAMAGE = 4.0D" in boar_entity_src,
      "Stage 31: boar gore damage constant must be 4.0")
check("add(Attributes.ATTACK_DAMAGE, EmberbackBoarEntity.ATTACK_DAMAGE)" in entity_registry_src,
      "Stage 31: boar must explicitly register ATTACK_DAMAGE attribute (Pig.createAttributes has none)")
check((TEST / "GeneCoreStage31BoarAttackLogicTest.java").is_file(),
      "Stage 31 boar attack logic test missing")

# ---------------------------------------------------------------- tests still registered
build = read(ROOT / "build.gradle")
expected_tasks = ["stage5LogicTest", "stage8LogicTest", "stage9LogicTest", "stage19LogicTest", "stage21LogicTest",
                  "stage21SampleTubeLogicTest", "stage22LogicTest", "stage22ExampleAddonRun", "stage22P2LogicTest",
                  "stage26LogicTest", "stage27LogicTest", "stage30LogicTest", "stage31LogicTest"]
for task in expected_tasks:
    check(f"'{task}'" in build or f'"{task}"' in build, f"build.gradle missing logic test task {task}")
check((TEST / "GeneCoreStage22P2ConsolidationLogicTest.java").is_file(), "P2 consolidation logic test missing")
check((TEST / "GeneCoreStage26MutantSampleLogicTest.java").is_file(), "Stage 26 mutant sample logic test missing")
check((TEST / "GeneCoreStage27EmbryoEditorLogicTest.java").is_file(), "Stage 27 embryo editor logic test missing")
# ---- Stage 27: embryo editor / growth chamber split and preview
check(not (JAVA / "machine/CellCultureChamberBlock.java").exists()
      and not (JAVA / "machine/CellCultureChamberBlockEntity.java").exists(),
      "Stage 27: old cell culture chamber classes must be gone")
check((JAVA / "machine/EmbryoEditorBlockEntity.java").is_file()
      and (JAVA / "client/EmbryoEditorScreen.java").is_file()
      and (JAVA / "genecore/EmbryoEditorPreview.java").is_file(),
      "Stage 27: embryo editor block entity/screen/preview classes missing")
editor_src = read(JAVA / "machine/EmbryoEditorBlockEntity.java")
growth_src = read(JAVA / "machine/EmbryoCultureBlockEntity.java")
check("SLOT_COUNT = 6" in editor_src and "EmbryoCultureRecipe" in editor_src
      and "MutationRiskEngine.roll" in editor_src,
      "Stage 27: embryo editor must own gene fusion and the one-time mutation roll")
check("SLOT_COUNT = 2" in growth_src and "IncubationRecipe" in growth_src
      and "DnaStacks" not in growth_src and "EmbryoCultureRecipe" not in growth_src,
      "Stage 27: embryo growth chamber must only grow edited embryos")
check("EMBRYO_EDITOR(\"cell_culture_chamber\"" in read(JAVA / "machine/MachineLayout.java")
      and "EMBRYO_CULTURE(\"embryo_culture_chamber\", new int[]{26, 26}" in read(JAVA / "machine/MachineLayout.java"),
      "Stage 27: embryo editor and 2-slot growth chamber layouts missing")
screen_src = read(JAVA / "client/EmbryoEditorScreen.java")
check("EmbryoEditorPreview.compute" in screen_src and "renderEntityInInventoryFollowsAngle" in screen_src
      and "previewSignature" in screen_src and "mouseScrolled" in screen_src,
      "Stage 27: editor screen preview caching/model/scroll wiring missing")
check((RECIPE_DIR / "embryo_edit_cultured.json").is_file(),
      "Stage 27: recipe for re-editing an edited embryo missing")
check("new ItemStack(ModBlocks.EMBRYO_EDITOR.get()), EMBRYO_CULTURE" in read(JAVA / "compat/jei/GeneCoreJeiPlugin.java")
      and "category(\"embryo_culture\", ModBlocks.EMBRYO_EDITOR.get())" in read(JAVA / "compat/emi/GeneCoreEmiPlugin.java"),
      "Stage 27: JEI/EMI embryo culture category must point to the embryo editor")

# ---------------------------------------------------------------- Stage 24: no gene injection / no direct DNA crafting / JEI labels
events_src = read(JAVA / "genecore/GeneCoreEvents.java")
check("SampleTubeKind.DNA" not in events_src and "SampleTubeStacks.dnaData" not in events_src
      and "gene.injected" not in events_src,
      "direct right-click DNA gene injection must be removed from GeneCoreEvents")
sample_tube_src = read(JAVA / "items/SampleTubeItem.java")
check("inject_hint" not in sample_tube_src, "DNA sample tube tooltip still advertises right-click injection")
sampler_src = read(JAVA / "items/SamplerItem.java")
check("consumeTube" not in sampler_src and "DNA_SAMPLE_TUBE" not in sampler_src,
      "sampler must not require/consume a crafted empty DNA tube")
for rid in ("dna_sample_tube", "luminous_gene", "thorn_armor_gene", "frost_adaptation_gene"):
    check(not (RECIPE_DIR / f"{rid}.json").exists(), f"direct DNA crafting recipe must be removed: {rid}.json")
for rid in ("sampler", "gene_extractor", "tutorial_book"):
    rp = RECIPE_DIR / f"{rid}.json"
    check(rp.is_file(), f"utility recipe missing: {rid}.json")
    if rp.is_file():
        check("genecore:dna_sample_tube" not in read(rp) and "minecraft:glass_bottle" in read(rp),
              f"utility recipe {rid}.json must not require a DNA sample tube")
jei_src = read(JAVA / "compat/jei/GeneCoreJeiPlugin.java")
emi_src = read(JAVA / "compat/emi/GeneCoreEmiPlugin.java")
for color in ("0xFF88DDE8", "0xFFAAAAAA", "0xFFCCCCCC"):
    check(color not in jei_src, f"JEI still uses non-black description color {color}")
    check(color not in emi_src, f"EMI still uses non-black description color {color}")
check("TEXT_COLOR = 0xFF000000" in jei_src, "JEI description text must be black")
check("TEXT = 0xFF000000" in emi_src, "EMI description text must be black")
check("gui.genecore.jei.product" in jei_src and "gui.genecore.jei.pcr_copy" in jei_src
      and "gui.genecore.jei.input" in jei_src, "JEI product/mode/input labels missing")
check((JAVA / "compat/RecipeSpectrum.java").is_file()
      and "RecipeSpectrum.scans(" in jei_src and "RecipeSpectrum.pcr(" in jei_src
      and "RecipeSpectrum.embryos(" in jei_src and "RecipeSpectrum.transcriptions(" in emi_src
      and "RecipeSpectrum.proteins(" in emi_src,
      "Stage 33: JEI/EMI must expand concrete tagged recipe variants via RecipeSpectrum")
check("UNIFIED_CRAFTING" in jei_src and "container.genecore.unified_crafting" in jei_src,
      "JEI unified crafting category for labelled unified outputs missing")
check("container.genecore.unified_crafting" in lang["zh_cn"] and "container.genecore.unified_crafting" in lang["en_us"],
      "unified crafting JEI title translation missing")
check("tooltip.genecore.dna.inject_hint" not in lang["zh_cn"] and "tooltip.genecore.dna.inject_hint" not in lang["en_us"],
      "removed DNA injection tooltip key still present")
# Stage 26: mutant creature samples keep natural genes plus acquired profile genes and extraction honors them.
check("SampleGeneProfile.capture(" in sampler_src and "profile.allGeneIds()" in sampler_src
      and "GeneCoreStacks.sampleOf(species, capturedGenes)" in sampler_src,
      "sampler must merge species natural genes with the sampled creature's profile genes")
check((JAVA / "genecore/SampleGeneProfile.java").is_file()
      and (JAVA / "genecore/SampleExtractionLogic.java").is_file(),
      "Stage 26 pure sample gene rules missing")
check((TEST / "GeneCoreStage26MutantSampleLogicTest.java").is_file(),
      "Stage 26 mutant sample pure-Java logic test missing")
sample_item_src = read(JAVA / "items/SampleItem.java")
check("MUTATION_SOURCE.get()) != null" in sample_item_src
      and "if (stack.get(com.genecore.registry.ModDataComponents.GENES.get()) != null)" not in sample_item_src,
      "captured sample genes must not be mislabeled as an edited sample")
extractor_src = read(JAVA / "machine/GeneExtractorBlockEntity.java")
check("SampleExtractionLogic.extraGeneIds(" in extractor_src
      and "SampleExtractionLogic.guaranteedGeneIds(" in extractor_src
      and "inputSnapshot" in extractor_src,
      "gene extractor must derive guaranteed crude extracts from acquired sample genes")

summary = {
    "checks": checks,
    "errors": errors,
    "warnings": warnings,
    "metrics": metrics,
}
(DIST / "static_check.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(f"P2 consolidation static check: checks={checks} errors={len(errors)} warnings={len(warnings)}")
for e in errors:
    print("ERROR:", e)
for w in warnings:
    print("WARN:", w)
print("METRICS:", json.dumps(metrics, ensure_ascii=False, sort_keys=True))
sys.exit(1 if errors else 0)
