#!/usr/bin/env python3
"""Stage 7 static resource/source verification (no Minecraft launch, no JAR packaging)."""
import argparse
import hashlib
import json
import re
import sys
from pathlib import Path

from PIL import Image

BLOCK_TEXTURES = "gene_analyzer_front gene_analyzer_front_active gene_analyzer_side gene_analyzer_top".split()
ITEM_TEXTURES = "analysis_vial dna_fragment field_research gene_data gene_sample gene_scanner mutation_marker rare_mutation".split()
NEW_ITEMS = "gene_data gene_sample mutation_marker field_research rare_mutation analysis_vial".split()
MACHINE_IDS = "gene_extractor pcr_cycler reverse_transcription_machine electrophoresis_unit vector_assembly_bench gene_scanner embryo_culture_chamber incubator bio_generator gene_editor embryo_incubator gene_analyzer".split()
CONFIG_KEYS = "naturalMutationEnabled naturalMutationChance chickenChance cowChance sheepChance allowedBiomes maxMutatedMobsPerChunk allowSpawnEgg allowStructure allowOtherSources".split()
REQUIRED_CLASSES = [
    "machine/GeneAnalyzerBlockEntity.java", "machine/GeneAnalyzerMenu.java", "client/GeneAnalyzerScreen.java",
    "items/GeneDataItem.java", "genecore/GeneAnalyzerLogic.java", "genecore/NaturalMutationSettings.java",
    "genecore/NaturalMutationEngine.java", "genecore/NaturalMutationService.java", "config/NaturalMutationConfig.java",
]


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest().upper()


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--input", required=True)
    ap.add_argument("--json-out", default=None)
    args = ap.parse_args()

    root = Path(args.root).resolve()
    src_input = Path(args.input).resolve()
    assets = root / "src/main/resources/assets/genecore"
    java = root / "src/main/java/com/genecore"
    errors = []
    checks = {}

    def check(ok: bool, msg: str) -> None:
        if not ok:
            errors.append(msg)

    def text_of(rel: str) -> str:
        p = java / rel
        if not p.is_file():
            return ""
        return p.read_text(encoding="utf-8")

    # 1. Supplied textures copied exactly, sizes / alpha / magenta checks.
    texture_specs = {"gui/gene_analyzer.png": (176, 166, "opaque")}
    for name in BLOCK_TEXTURES:
        texture_specs[f"block/{name}.png"] = (16, 16, "opaque")
    for name in ITEM_TEXTURES:
        texture_specs[f"item/{name}.png"] = (16, 16, "allow_transparent")
    tex_report = {}
    for rel, (ew, eh, mode) in texture_specs.items():
        supplied = src_input / "assets/genecore/textures" / rel
        dst = assets / "textures" / rel
        check(supplied.is_file(), f"missing supplied input texture {rel}")
        check(dst.is_file(), f"missing resource texture {rel}")
        if not (supplied.is_file() and dst.is_file()):
            continue
        same = sha256(supplied) == sha256(dst)
        check(same, f"{rel} differs from supplied Stage 7 texture")
        im = Image.open(dst).convert("RGBA")
        px = list(im.getdata())
        partial = sum(1 for *_r, a in px if 0 < a < 255)
        transparent = sum(1 for *_r, a in px if a == 0)
        opaque = sum(1 for *_r, a in px if a == 255)
        magenta = sum(1 for r, g, b, a in px if a > 0 and r >= 250 and g <= 5 and b >= 250)
        check(im.size == (ew, eh), f"{rel} size {im.size} != {(ew, eh)}")
        check(partial == 0, f"{rel} has semi-transparent pixels ({partial})")
        check(magenta == 0, f"{rel} has magenta error pixels ({magenta})")
        if mode == "opaque":
            check(transparent == 0, f"{rel} has unexpected transparent pixels ({transparent})")
        else:
            check(opaque > 0, f"{rel} item icon is empty/fully transparent")
        tex_report[rel] = {"size": list(im.size), "partial": partial, "transparent": transparent,
                           "opaque": opaque, "magenta": magenta, "sha256_matches_input": same}
    checks["textures"] = tex_report

    # 2. All resource JSON parses; analyzer blockstate/model/item model wiring.
    json_files = sorted((root / "src/main/resources").rglob("*.json"))
    json_errors = []
    for jf in json_files:
        try:
            json.loads(jf.read_text(encoding="utf-8"))
        except Exception as exc:  # noqa: BLE001
            json_errors.append(f"{jf.relative_to(root)}: {exc}")
    check(not json_errors, "invalid resource JSON: " + "; ".join(json_errors))
    checks["json_files_parsed"] = len(json_files)

    blockstate_path = assets / "blockstates/gene_analyzer.json"
    check(blockstate_path.is_file(), "missing blockstates/gene_analyzer.json")
    if blockstate_path.is_file():
        bs = json.loads(blockstate_path.read_text(encoding="utf-8")).get("variants", {})
        check(len(bs) == 8, f"gene_analyzer blockstate variants {len(bs)} != 8")
        for active in ("false", "true"):
            for facing in ("north", "east", "south", "west"):
                key = f"active={active},facing={facing}"
                check(key in bs, f"blockstate missing variant {key}")
        expected_model = "genecore:block/gene_analyzer_active"
        check(bs.get("active=true,facing=north", {}).get("model") == expected_model,
              "active=true variant must use gene_analyzer_active model")
        check(bs.get("active=false,facing=north", {}).get("model") == "genecore:block/gene_analyzer",
              "active=false variant must use gene_analyzer model")
    for model_name, front_tex in (("gene_analyzer", "gene_analyzer_front"), ("gene_analyzer_active", "gene_analyzer_front_active")):
        mp = assets / f"models/block/{model_name}.json"
        check(mp.is_file(), f"missing block model {model_name}.json")
        if mp.is_file():
            model = json.loads(mp.read_text(encoding="utf-8"))
            tex = model.get("textures", {})
            check(tex.get("north") == f"genecore:block/{front_tex}", f"{model_name} north texture wrong: {tex.get('north')}")
            check(tex.get("particle") == "genecore:block/gene_analyzer_side", f"{model_name} particle texture wrong")
            for face in ("north", "east", "south", "west", "up", "down", "particle"):
                ref = tex.get(face, "")
                check(ref.startswith("genecore:block/"), f"{model_name} face {face} lacks genecore block texture")
                if ref.startswith("genecore:block/"):
                    check((assets / "textures/block" / (ref.split("/")[-1] + ".png")).is_file(),
                          f"{model_name} missing texture for {face}={ref}")
    item_models = NEW_ITEMS + ["gene_analyzer", "gene_scanner", "dna_fragment"]
    for name in item_models:
        mp = assets / f"models/item/{name}.json"
        check(mp.is_file(), f"missing item model {name}.json")
        if not mp.is_file():
            continue
        model = json.loads(mp.read_text(encoding="utf-8"))
        if name == "gene_analyzer":
            check(model.get("parent") == "genecore:block/gene_analyzer", "gene_analyzer item model parent wrong")
        else:
            check(model.get("parent") == "minecraft:item/generated", f"{name} item model parent wrong")
            layer0 = model.get("textures", {}).get("layer0")
            check(layer0 == f"genecore:item/{name}", f"{name} item model layer0 wrong: {layer0}")
            check((assets / f"textures/item/{name}.png").is_file(), f"{name} item texture missing")
    checks["models"] = {"blockstate_variants": 8, "block_models": 2, "item_models": len(item_models),
                        "item_models_checked": item_models}

    # 3. Concept/reference images must not be used as game textures.
    concept_leaks = [str(p.relative_to(root)) for p in (root / "src/main/resources").rglob("*")
                     if p.is_file() and ("concept" in p.name.lower() or "stage7_preview" in p.name.lower())]
    check(not concept_leaks, "concept/reference image leaked into resources: " + ", ".join(concept_leaks))
    checks["concept_leaks"] = concept_leaks

    # 4. Language keys: equal key sets, all Stage 7 keys and status keys present.
    lang = {locale: json.loads((assets / f"lang/{locale}.json").read_text(encoding="utf-8"))
            for locale in ("zh_cn", "en_us")}
    check(set(lang["zh_cn"]) == set(lang["en_us"]), "zh_cn / en_us key sets differ")
    required_lang = [
        "block.genecore.gene_analyzer", "container.genecore.gene_analyzer", "container.genecore.gene_analyzer.inventory",
        "gui.genecore.status.no_material", "gui.genecore.gene_analyzer.analysis_status",
        "gui.genecore.gene_analyzer.gene_signature", "gui.genecore.gene_analyzer.waiting",
        "gui.genecore.gene_analyzer.no_material", "gui.genecore.gene_analyzer.input.tooltip",
        "gui.genecore.gene_analyzer.output.tooltip", "gui.genecore.gene_analyzer.progress.tooltip",
        "gui.genecore.research.machine.gene_analyzer.desc", "message.genecore.gene_analyzer.recorded",
        "message.genecore.scanner.natural", "tooltip.genecore.gene_data.species",
        "tooltip.genecore.gene_data.count", "tooltip.genecore.gene_data.empty",
    ]
    required_lang += [f"item.genecore.{name}" for name in NEW_ITEMS]
    for key in required_lang:
        for locale in ("zh_cn", "en_us"):
            check(key in lang[locale] and bool(str(lang[locale][key]).strip()), f"{locale} missing/empty lang key {key}")
    status_src = text_of("machine/MachineStatus.java")
    match = re.search(r"KEYS\s*=\s*\{(.*?)\};", status_src, re.S)
    status_keys = re.findall(r'"([a-z_]+)"', match.group(1)) if match else []
    check(len(status_keys) >= 22, f"too few MachineStatus keys parsed: {len(status_keys)}")
    check("no_material" in status_keys, "MachineStatus KEYS missing no_material")
    check("public static final int NO_MATERIAL = 21" in status_src, "MachineStatus NO_MATERIAL code changed")
    for key in status_keys:
        for locale in ("zh_cn", "en_us"):
            check(f"gui.genecore.status.{key}" in lang[locale], f"{locale} missing status translation {key}")
    checks["lang"] = {"zh_keys": len(lang["zh_cn"]), "en_keys": len(lang["en_us"]),
                       "status_keys": len(status_keys), "stage7_required_keys": len(required_lang)}

    # 5. Java source structure and wiring checks.
    for rel in REQUIRED_CLASSES:
        check((java / rel).is_file(), f"missing Stage 7 source class {rel}")

    analyzer_be = text_of("machine/GeneAnalyzerBlockEntity.java")
    for token in ["GeneCoreStacks.genesOf", "GeneCoreStacks.speciesOf", "GeneAnalyzerLogic.validate",
                  "GeneCoreStacks.scanReport", "ModItems.GENE_DATA", "ANALYSIS_ENERGY", "NO_MATERIAL",
                  "consumeEnergy", "consumeBuffer", "countBuffer", "ResearchService.discoverSpecies",
                  "ResearchService.discoverGene", "canInsertOutput", "insertOutput", "createMenu"]:
        check(token in analyzer_be, f"GeneAnalyzerBlockEntity missing {token}")
    check("ResearchService.recordMutation" not in analyzer_be,
          "analyzer must not register mutation entries (samples have no natural-source marker)")
    check("RandomSource" not in analyzer_be and ".random" not in analyzer_be,
          "analyzer must not use random number generation")
    check("SampleItem" in analyzer_be and "SLOT_INPUT = 0" in analyzer_be and "SLOT_OUTPUT = 1" in analyzer_be,
          "analyzer sample input / output slots wiring missing")

    analyzer_menu = text_of("machine/GeneAnalyzerMenu.java")
    for token in ["TEXTURE_WIDTH = 176", "TEXTURE_HEIGHT = 166", "PLAYER_INV_Y = 180", "HOTBAR_Y = 238",
                  "EXTRA_HEIGHT = 260", "getDisplayGenes", "getInputGenes", "getOutputGenes",
                  "new SimpleContainerData(AbstractMachineBlockEntity.DATA_COUNT)"]:
        check(token in analyzer_menu, f"GeneAnalyzerMenu missing {token}")

    analyzer_screen = text_of("client/GeneAnalyzerScreen.java")
    for token in ["MachineLayout.GENE_ANALYZER.texture()", "renderComponentTooltip", "drawProgress",
                  "MachineStatus.NO_MATERIAL", "mouseClicked", "totalPages", "GeneCatalog.get"]:
        check(token in analyzer_screen, f"GeneAnalyzerScreen missing {token}")
    check("PacketDistributor" not in analyzer_screen, "analyzer screen must not use client reward packets")
    check("new ItemStack" not in analyzer_screen, "analyzer screen must not fabricate items client-side")

    logic = text_of("genecore/GeneAnalyzerLogic.java")
    for token in ["ANALYSIS_TIME = 100", "ANALYSIS_ENERGY = 4000", "REQUIRED_REAGENT_COUNT = 1",
                  "NOT_SAMPLE", "UNSUPPORTED_SPECIES", "EMPTY_GENES", "sanitizeGenes"]:
        check(token in logic, f"GeneAnalyzerLogic missing {token}")

    settings = text_of("genecore/NaturalMutationSettings.java")
    for token in ["0.002D", "chanceFor", "biomeAllowed", "DEFAULT"]:
        check(token in settings, f"NaturalMutationSettings missing {token}")
    engine = text_of("genecore/NaturalMutationEngine.java")
    for token in ["acceptsSpawnType", "MobSpawnType.BREEDING", "MobSpawnType.SPAWN_EGG", "MobSpawnType.STRUCTURE",
                  "canMutateInChunk", "baseProfile", "eligibleGenes", "conflictsWithAny", "createProfile",
                  "addMutationCount(1)"]:
        check(token in engine, f"NaturalMutationEngine missing {token}")
    service = text_of("genecore/NaturalMutationService.java")
    for token in ["TAG_ROLL_DONE", "TAG_NATURAL_MUTANT", "getBoolean(TAG_ROLL_DONE)", "putBoolean(TAG_ROLL_DONE, true)",
                  "nextDouble()", "chanceFor(species)", "biomeAllowed", "canMutateInChunk", "countMutantsInChunk",
                  "mob.setData(ModAttachments.GENETIC_PROFILE.get()", "ExpressionEngine.refresh",
                  "mob.syncData(ModAttachments.GENETIC_PROFILE.get())", "setPersistenceRequired()",
                  "putBoolean(TAG_NATURAL_MUTANT, true)", "eligibleGenes", "createProfile"]:
        check(token in service, f"NaturalMutationService missing {token}")
    check("putBoolean(TAG_ROLL_DONE, true)" in service
          and service.find("putBoolean(TAG_ROLL_DONE, true)") < service.find("nextDouble()"),
          "roll-done marker must be set before the random roll")
    check("isNaturalMutant" in service and "getPersistentData" in service, "natural mutant persistent marker missing")

    events = text_of("genecore/GeneCoreEvents.java")
    for token in ["onFinalizeSpawn(FinalizeSpawnEvent event)", "NaturalMutationService.tryApply(serverLevel, mob, event.getSpawnType())",
                  "ParticleTypes.END_ROD", "tickCount % 80 == 0", "NaturalMutationService.isNaturalMutant(living)"]:
        check(token in events, f"GeneCoreEvents missing Stage 7 token {token}")
    check("FinalizeSpawnEvent" in events and "GeneCoreEvents.onFinalizeSpawn" not in events,
          "finalize spawn listener wiring check")
    scanner = text_of("items/PortableScannerItem.java")
    for token in ["NaturalMutationService.isNaturalMutant(target)", "ResearchService.recordMutation(codex, gene.id())",
                  "realMutationSource", "message.genecore.scanner.natural"]:
        check(token in scanner, f"PortableScannerItem missing {token}")

    config = text_of("config/NaturalMutationConfig.java")
    check("ModConfigSpec SPEC" in config and "ModConfigSpec.Builder" in config, "NaturalMutationConfig spec builder missing")
    for key in CONFIG_KEYS:
        check(f'"{key}"' in config, f"NaturalMutationConfig missing key {key}")
    check("new NaturalMutationSettings(" in config and "SPEC.isLoaded()" in config, "config settings snapshot missing")
    genecore = text_of("GeneCore.java")
    check("modContainer.registerConfig(ModConfig.Type.COMMON, NaturalMutationConfig.SPEC)" in genecore,
          "GeneCore constructor does not register common config")
    check("ModBlockEntities.GENE_ANALYZER.get()" in genecore and "be.getEnergyStorage()" in genecore
          and "be.getAutomationHandler()" in genecore, "GENE_ANALYZER capabilities missing")
    client_setup = text_of("client/ClientSetup.java")
    check("ModMenus.GENE_ANALYZER.get(), GeneAnalyzerScreen::new" in client_setup,
          "ClientSetup missing GeneAnalyzerScreen registration")
    for rel, tokens in {
        "registry/ModBlocks.java": ["GENE_ANALYZER = machine(\"gene_analyzer\")"],
        "registry/ModBlockEntities.java": ["GeneAnalyzerBlockEntity::new", "ModBlocks.GENE_ANALYZER.get()"],
        "registry/ModMenus.java": ["GENE_ANALYZER = registerAnalyzer(\"gene_analyzer\")", "new GeneAnalyzerMenu"],
        "registry/ModItems.java": ["GENE_DATA", "GENE_SAMPLE", "MUTATION_MARKER", "FIELD_RESEARCH", "RARE_MUTATION", "ANALYSIS_VIAL"],
        "machine/MachineBlock.java": ["new GeneAnalyzerBlockEntity(pos, state)"],
        "machine/MachineLayout.java": ["GENE_ANALYZER(\"gene_analyzer\"", "Visual.ANALYZER"],
    }.items():
        src = text_of(rel)
        for token in tokens:
            check(token in src, f"{rel} missing {token}")
    creative = text_of("registry/ModCreativeTab.java")
    for token in ["ModBlocks.GENE_ANALYZER.get()", "ModItems.GENE_DATA.get()", "ModItems.GENE_SAMPLE.get()",
                  "ModItems.MUTATION_MARKER.get()", "ModItems.FIELD_RESEARCH.get()", "ModItems.RARE_MUTATION.get()",
                  "ModItems.ANALYSIS_VIAL.get()"]:
        check(token in creative, f"ModCreativeTab missing {token}")
    data_item = text_of("items/GeneDataItem.java")
    for token in ["extends ScanReportItem", "GeneCoreStacks.genesOf(stack)", "GeneCatalog.get(geneId)",
                  "gene.descriptionKey()", "gene.dominant()"]:
        check(token in data_item, f"GeneDataItem missing {token}")

    # 6. ResearchCatalog machine ids must match MachineLayout enum ids and include gene_analyzer.
    layout_src = text_of("machine/MachineLayout.java")
    layout_ids = set(re.findall(r'^\s*[A-Z_]+\("([a-z_]+)"', layout_src, re.M))
    check(layout_ids == set(MACHINE_IDS), f"MachineLayout ids {sorted(layout_ids)} != expected {sorted(MACHINE_IDS)}")
    catalog_src = text_of("genecore/ResearchCatalog.java")
    check("gene_analyzer" in catalog_src, "ResearchCatalog MACHINE_IDS missing gene_analyzer")
    # every machine layout id needs a block, block entity, menu and lang description
    blocks_src = text_of("registry/ModBlocks.java")
    be_src = text_of("registry/ModBlockEntities.java")
    menus_src = text_of("registry/ModMenus.java")
    for mid in MACHINE_IDS:
        check(f'machine("{mid}")' in blocks_src, f"ModBlocks missing machine block {mid}")
        check(f'register("{mid}"' in be_src, f"ModBlockEntities missing {mid}")
        check(mid in menus_src, f"ModMenus missing {mid}")
        for locale in ("zh_cn", "en_us"):
            check(f"gui.genecore.research.machine.{mid}.desc" in lang[locale], f"{locale} missing machine desc for {mid}")
    checks["source_wiring"] = {"required_classes": len(REQUIRED_CLASSES), "machine_count": len(MACHINE_IDS),
                               "layout_machine_ids": sorted(layout_ids), "config_keys": len(CONFIG_KEYS)}

    report = {"stage": 7, "errors": errors, "error_count": len(errors), "checks": checks,
              "note": "Static check only; does not prove in-game rendering or gameplay. Minecraft was not launched."}
    out = args.json_out
    if out:
        out_path = Path(out)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"errors": errors, "texture_count": len(tex_report), "lang": checks["lang"],
                      "source_wiring": checks["source_wiring"], "json_files_parsed": checks["json_files_parsed"]},
                     ensure_ascii=False))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())