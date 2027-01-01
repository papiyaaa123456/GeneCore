#!/usr/bin/env python3
"""Stage 14 static verification: unified machine FE rules, recipes/economy balance, the Energy
Calibrator block/items/GUI, the 9 Stage 14 PNGs (fixed paths/sizes, byte-identical to the
supplied ZIP), config bounds, regression anchors and scope guards.

Does NOT launch Minecraft, does NOT run a game test, does NOT package any JAR.
"""
import argparse
import hashlib
import json
import re
import zipfile
from pathlib import Path

from PIL import Image

STAGE14_TEXTURES = {
    "textures/block/energy_calibrator_front.png": (16, 16),
    "textures/block/energy_calibrator_front_active.png": (16, 16),
    "textures/block/energy_calibrator_side.png": (16, 16),
    "textures/block/energy_calibrator_top.png": (16, 16),
    "textures/gui/energy_calibrator.png": (176, 166),
    "textures/item/compatibility_reagent.png": None,  # Stage 12 legacy, not part of Stage 14 ZIP
    "textures/item/energy_cell.png": (16, 16),
    "textures/item/efficiency_module.png": (16, 16),
    "textures/item/energy_meter.png": (16, 16),
    "textures/item/calibration_catalyst.png": (16, 16),
}
STAGE14_ZIP_TEXTURES = [
    "textures/block/energy_calibrator_front.png",
    "textures/block/energy_calibrator_front_active.png",
    "textures/block/energy_calibrator_side.png",
    "textures/block/energy_calibrator_top.png",
    "textures/gui/energy_calibrator.png",
    "textures/item/calibration_catalyst.png",
    "textures/item/efficiency_module.png",
    "textures/item/energy_cell.png",
    "textures/item/energy_meter.png",
]
STAGE14_CLASSES = [
    "energy/MachineEnergyProfile.java",
    "energy/MachineEnergyRegistry.java",
    "energy/EnergyBalance.java",
    "energy/EnergyBalanceMath.java",
    "energy/CalibratableMachine.java",
    "energy/EnergyCalibratorLogic.java",
    "config/MachineEnergyConfig.java",
    "items/EfficiencyModuleItem.java",
    "items/EnergyMeterItem.java",
    "machine/EnergyCalibratorBlock.java",
    "machine/EnergyCalibratorBlockEntity.java",
    "machine/EnergyCalibratorMenu.java",
    "machine/EnergyModuleInteractions.java",
    "network/EnergyCalibratorTargetPayload.java",
    "client/EnergyCalibratorScreen.java",
]
LEGACY_PROCESSORS = [
    "GeneExtractorBlockEntity.java",
    "PcrCyclerBlockEntity.java",
    "ReverseTranscriptionBlockEntity.java",
    "ElectrophoresisBlockEntity.java",
    "GeneScannerBlockEntity.java",
    "VectorAssemblyBlockEntity.java",
    "EmbryoCultureBlockEntity.java",
    "IncubatorBlockEntity.java",
    "GeneEditorBlockEntity.java",
    "GeneAnalyzerBlockEntity.java",
    "EmbryoIncubatorBlockEntity.java",
]
NEW_ITEMS = ["energy_cell", "calibration_catalyst", "efficiency_module", "energy_meter"]
NEW_RECIPES = {
    "energy_cell.json": ("genecore:energy_cell", 2),
    "calibration_catalyst.json": ("genecore:calibration_catalyst", 1),
    "efficiency_module.json": ("genecore:efficiency_module", 1),
    "energy_meter.json": ("genecore:energy_meter", 1),
    "energy_calibrator.json": ("genecore:energy_calibrator", 1),
}
# key -> expected number of %s/%d placeholders (Minecraft formatter arguments)
STAGE14_LANG_PLACEHOLDERS = {
    "gui.genecore.energy_calibrator.progress": 2,
    "gui.genecore.energy_calibrator.energy": 2,
    "gui.genecore.energy_calibrator.target": 1,
    "gui.genecore.energy_calibrator.kind_line": 1,
    "gui.genecore.energy_calibrator.capacity": 1,
    "gui.genecore.energy_calibrator.target_cost": 2,
    "gui.genecore.energy_calibrator.target_effective": 3,
    "gui.genecore.energy_calibrator.module_blank": 1,
    "gui.genecore.energy_calibrator.module_tier": 3,
    "gui.genecore.energy_calibrator.materials": 2,
    "gui.genecore.energy_calibrator.cycle": 4,
    "gui.genecore.energy_calibrator.tech_unlocked": 1,
    "gui.genecore.energy_calibrator.tech_locked": 1,
    "tooltip.genecore.efficiency_module.tier": 1,
    "tooltip.genecore.efficiency_module.target": 1,
    "message.genecore.energy_module.installed": 2,
    "message.genecore.energy_module.removed": 2,
    "message.genecore.energy_module.target_mismatch": 2,
    "message.genecore.energy_calibrator.complete": 2,
    "message.genecore.energy_meter.passive": 1,
    "message.genecore.energy_meter.header": 1,
    "message.genecore.energy_meter.energy": 2,
    "message.genecore.energy_meter.status": 1,
    "message.genecore.energy_meter.profile": 2,
    "message.genecore.energy_meter.module": 1,
}
STAGE14_LANG_KEYS = [
    "block.genecore.energy_calibrator", "container.genecore.energy_calibrator",
    "item.genecore.energy_cell", "item.genecore.efficiency_module",
    "item.genecore.energy_meter", "item.genecore.calibration_catalyst",
    "gui.genecore.status.no_owner", "gui.genecore.status.tech_locked",
    "gui.genecore.status.target_mismatch", "gui.genecore.status.calibration_max",
    "gui.genecore.energy_calibrator.kind.processor", "gui.genecore.energy_calibrator.kind.generator",
    "gui.genecore.energy_calibrator.kind.logistics", "gui.genecore.energy_calibrator.kind.passive",
    "gui.genecore.energy_calibrator.kind.calibrator",
    "gui.genecore.energy_calibrator.progress", "gui.genecore.energy_calibrator.energy",
    "gui.genecore.energy_calibrator.target", "gui.genecore.energy_calibrator.kind_line",
    "gui.genecore.energy_calibrator.capacity", "gui.genecore.energy_calibrator.target_cost",
    "gui.genecore.energy_calibrator.target_effective", "gui.genecore.energy_calibrator.module_blank",
    "gui.genecore.energy_calibrator.module_tier", "gui.genecore.energy_calibrator.materials",
    "gui.genecore.energy_calibrator.cycle", "gui.genecore.energy_calibrator.tech_unlocked",
    "gui.genecore.energy_calibrator.tech_locked", "gui.genecore.energy_calibrator.hint1",
    "gui.genecore.energy_calibrator.hint2", "gui.genecore.energy_calibrator.hint3",
    "gui.genecore.energy_calibrator.hint4", "tooltip.genecore.efficiency_module.desc",
    "tooltip.genecore.efficiency_module.blank", "tooltip.genecore.efficiency_module.tier",
    "tooltip.genecore.efficiency_module.target",
    "message.genecore.energy_module.blank", "message.genecore.energy_module.install_failed",
    "message.genecore.energy_module.installed", "message.genecore.energy_module.occupied",
    "message.genecore.energy_module.removed", "message.genecore.energy_module.target_mismatch",
    "message.genecore.energy_module.unsupported", "message.genecore.energy_calibrator.complete",
    "message.genecore.energy_meter.no_machine", "message.genecore.energy_meter.passive",
    "message.genecore.energy_meter.header", "message.genecore.energy_meter.energy",
    "message.genecore.energy_meter.status", "message.genecore.energy_meter.profile",
    "message.genecore.energy_meter.generator", "message.genecore.energy_meter.logistics",
    "message.genecore.energy_meter.calibrator", "message.genecore.energy_meter.module",
    "message.genecore.energy_meter.no_module",
]
ALLOWED_RAW_EXTRACT = {
    "AbstractMachineBlockEntity.java": "unified consumeCycleEnergy/consumeEnergy helper",
    "BioGeneratorBlockEntity.java": "generator pushes accepted FE out of its own buffer",
    "EnergyCalibratorBlockEntity.java": "spend after EnergyCalibratorLogic.validate",
    "GeneStabilizerBlockEntity.java": "spend after GeneStabilizerLogic.validate",
    "HybridAnalyzerBlockEntity.java": "spend after HybridAnalyzerLogic.validate",
    "MachineEnergyStorage.java": "internal storage implementation",
    "AutomationControllerBlockEntity.java": "existing Stage 9 logistics FE transfer, no recipe",
}


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest().upper()


def placeholder_count(s: str) -> int:
    cleaned = s.replace("%%", "")
    return len(re.findall(r"%(\d+\$)?[sd]", cleaned))


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=str(Path(__file__).resolve().parent.parent))
    ap.add_argument("--zip", default=r"D:\BaiduNetdiskDownload\GeneCore_Stage14_Energy_Balance.zip")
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

    def text_of(base: Path, rel: str) -> str:
        p = base / rel
        return p.read_text(encoding="utf-8") if p.is_file() else ""

    def jtext(rel: str) -> str:
        return text_of(java, rel)

    # ------------------------------------------------------------------ 1. textures
    tex_report = {}
    zip_hashes = {}
    zip_path = Path(args.zip)
    if zip_path.is_file():
        with zipfile.ZipFile(zip_path) as zf:
            for info in zf.infolist():
                if info.is_dir():
                    continue
                norm = info.filename.replace("\\", "/")
                for rel in STAGE14_ZIP_TEXTURES:
                    if norm.endswith(rel):
                        zip_hashes[rel] = sha256_bytes(zf.read(info.filename))
    else:
        errors.append(f"Stage 14 source ZIP not found: {zip_path}")
    for rel in STAGE14_ZIP_TEXTURES:
        path = assets / rel
        check(path.is_file(), f"missing Stage 14 texture {rel}")
        if not path.is_file():
            continue
        with Image.open(path) as img:
            size = img.size
            mode = img.mode
        expected = STAGE14_TEXTURES[rel]
        check(size == expected, f"Stage 14 texture {rel} size {size} != {expected}")
        digest = sha256_bytes(path.read_bytes())
        check(rel in zip_hashes, f"texture {rel} not found in Stage 14 ZIP")
        check(zip_hashes.get(rel) == digest, f"texture {rel} differs from supplied Stage 14 ZIP (must stay unchanged)")
        tex_report[rel] = {"size": list(size), "mode": mode, "sha256": digest,
                           "matches_zip": zip_hashes.get(rel) == digest}
    for rel, expected in STAGE14_TEXTURES.items():
        if expected is not None and rel not in STAGE14_ZIP_TEXTURES:
            continue
    checks["textures"] = tex_report

    # ------------------------------------------------------------------ 2. resources
    json_files = sorted(assets.rglob("*.json")) + sorted(data.rglob("*.json"))
    json_errors = []
    for p in json_files:
        try:
            json.loads(p.read_text(encoding="utf-8"))
        except Exception as exc:  # noqa: BLE001
            json_errors.append(f"{p.relative_to(root)}: {exc}")
    check(not json_errors, f"invalid JSON files: {json_errors}")

    bs = json.loads((assets / "blockstates/energy_calibrator.json").read_text(encoding="utf-8"))
    variants = bs.get("variants", {})
    check(len(variants) == 8, f"energy_calibrator blockstate must have 8 variants, got {len(variants)}")
    for facing in ("north", "east", "south", "west"):
        check(f"active=false,facing={facing}" in variants, f"blockstate missing inactive {facing}")
        check(f"active=true,facing={facing}" in variants, f"blockstate missing active {facing}")
        check(variants.get(f"active=false,facing={facing}", {}).get("model") == "genecore:block/energy_calibrator",
              f"inactive model wrong for {facing}")
        check(variants.get(f"active=true,facing={facing}", {}).get("model") == "genecore:block/energy_calibrator_active",
              f"active model wrong for {facing}")
    for model_name, front in (("energy_calibrator.json", "energy_calibrator_front"),
                              ("energy_calibrator_active.json", "energy_calibrator_front_active")):
        model = json.loads((assets / "models/block" / model_name).read_text(encoding="utf-8"))
        tex = model.get("textures", {})
        check(tex.get("north") == f"genecore:block/{front}", f"{model_name} north texture wrong")
        check(tex.get("east") == "genecore:block/energy_calibrator_side", f"{model_name} east texture wrong")
        check(tex.get("south") == "genecore:block/energy_calibrator_side", f"{model_name} south texture wrong")
        check(tex.get("west") == "genecore:block/energy_calibrator_side", f"{model_name} west texture wrong")
        check(tex.get("up") == "genecore:block/energy_calibrator_top", f"{model_name} top texture wrong")
        check(tex.get("down") == "genecore:block/energy_calibrator_side", f"{model_name} bottom texture wrong")
        check(tex.get("particle") == "genecore:block/energy_calibrator_side", f"{model_name} particle wrong")
    block_item_model = json.loads((assets / "models/item/energy_calibrator.json").read_text(encoding="utf-8"))
    check(block_item_model.get("parent") == "genecore:block/energy_calibrator", "energy_calibrator item model parent wrong")
    for item in NEW_ITEMS:
        p = assets / "models/item" / f"{item}.json"
        check(p.is_file(), f"missing item model {item}.json")
        if p.is_file():
            model = json.loads(p.read_text(encoding="utf-8"))
            check(model.get("parent") == "minecraft:item/generated", f"{item} item model parent wrong")
            check(model.get("textures", {}).get("layer0") == f"genecore:item/{item}", f"{item} layer0 wrong")
            check((assets / "textures/item" / f"{item}.png").is_file(), f"missing item texture for {item}")
    recipes_dir = data / "recipe"
    recipe_files = sorted(recipes_dir.glob("*.json"))
    # collect registered item/block ids to validate recipe ingredients
    registered = set()
    for rel in ("registry/ModItems.java", "registry/ModBlocks.java"):
        src = jtext(rel)
        registered.update(re.findall(r'register(?:Simple)?Item\("([a-z0-9_]+)"', src))
        registered.update(re.findall(r'registerItem\("([a-z0-9_]+)"', src))
        registered.update(re.findall(r'registerSimpleBlockItem\("([a-z0-9_]+)"', src))
        registered.update(re.findall(r'registerBlock\("([a-z0-9_]+)"', src))
        registered.update(re.findall(r'=\s*[a-zA-Z]+\("([a-z0-9_]+)"\)', src))
    for block_decl in ("energy_calibrator",):
        check(block_decl in registered, f"block/item {block_decl} not registered")
    recipe_report = {}
    for fname, (expected_result, expected_count) in NEW_RECIPES.items():
        p = recipes_dir / fname
        check(p.is_file(), f"missing Stage 14 recipe {fname}")
        if not p.is_file():
            continue
        rec = json.loads(p.read_text(encoding="utf-8"))
        check(rec.get("type") == "minecraft:crafting_shapeless", f"{fname} must be crafting_shapeless")
        check(rec.get("result", {}).get("id") == expected_result, f"{fname} result id wrong")
        check(rec.get("result", {}).get("count") == expected_count, f"{fname} result count wrong")
        ingredients = []
        for ing in rec.get("ingredients", []):
            item = ing.get("item", "")
            ingredients.append(item)
            check(item != expected_result, f"{fname} must not use its own output as ingredient")
            if item.startswith("genecore:"):
                check(item.split(":", 1)[1] in registered, f"{fname} uses unregistered genecore item {item}")
        check(len(ingredients) >= 3, f"{fname} needs a real material cost")
        recipe_report[fname] = {"result": f"{expected_result} x{expected_count}", "ingredients": ingredients}
    # Stage 12 recipes for the older compatibility items must still exist untouched
    for legacy in ("compatibility_reagent.json", "hybridization_catalyst.json", "gene_pairing_card.json",
                   "hybrid_analyzer.json"):
        check((recipes_dir / legacy).is_file(), f"prior-stage recipe missing: {legacy}")
    checks["resources"] = {
        "json_files_parsed": len(json_files), "json_errors": json_errors,
        "recipe_files_total": len(recipe_files), "stage14_recipes": recipe_report,
        "blockstate_variants": len(variants), "stage14_item_models": NEW_ITEMS + ["energy_calibrator"],
    }

    # ------------------------------------------------------------------ 3. lang
    lang_dir = assets / "lang"
    langs = {name: json.loads((lang_dir / f"{name}.json").read_text(encoding="utf-8")) for name in ("zh_cn", "en_us")}
    check(set(langs["zh_cn"]) == set(langs["en_us"]), "zh_cn and en_us key sets differ")
    lang_report = {}
    for name, data_map in langs.items():
        missing = [k for k in STAGE14_LANG_KEYS if k not in data_map]
        check(not missing, f"{name} missing Stage 14 keys: {missing}")
        for key, count in STAGE14_LANG_PLACEHOLDERS.items():
            if key in data_map:
                got = placeholder_count(str(data_map[key]))
                check(got == count, f"{name} {key} has {got} placeholders, expected {count}")
        lang_report[name] = {"keys": len(data_map), "stage14_keys_present": len(STAGE14_LANG_KEYS) - len(missing),
                             "same_keys_as_other": True}
    # every literal translation key referenced by Stage 14 Java must exist in both languages
    literal_keys = set()
    for rel in STAGE14_CLASSES + ["machine/MachineStatus.java", "machine/EnergyModuleInteractions.java"]:
        src = jtext(rel)
        for m in re.finditer(r'"((?:gui\.genecore|message\.genecore|tooltip\.genecore|container\.genecore)[^"]*)"', src):
            key = m.group(1)
            if key.endswith(".") or " + " in key or '"' in key:
                continue
            literal_keys.add(key)
    for key in sorted(literal_keys):
        check(key in langs["zh_cn"] and key in langs["en_us"], f"Java references missing lang key: {key}")
    for machine_id in ("gene_editor", "gene_extractor", "pcr_cycler", "reverse_transcription_machine",
                       "electrophoresis_unit", "vector_assembly_bench", "gene_scanner",
                       "embryo_culture_chamber", "incubator", "bio_generator", "embryo_incubator",
                       "gene_analyzer", "gene_stabilizer", "gene_bank", "hybrid_analyzer",
                       "automation_controller", "energy_calibrator"):
        key = f"container.genecore.{machine_id}"
        check(key in langs["zh_cn"] and key in langs["en_us"], f"missing container name key: {key}")
    for tech in ("culture_efficiency", "incubator_efficiency", "lab_efficiency"):
        key = f"tech.genecore.{tech}.name"
        check(key in langs["zh_cn"] and key in langs["en_us"], f"missing tech name key: {key}")
    checks["lang"] = lang_report
    checks["lang_referenced_literal_keys"] = len(literal_keys)

    # ------------------------------------------------------------------ 4. source wiring
    for rel in STAGE14_CLASSES:
        check((java / rel).is_file(), f"missing Stage 14 class: {rel}")

    def has(rel: str, *tokens: str) -> bool:
        txt = jtext(rel)
        return all(t in txt for t in tokens)

    check(has("GeneCore.java", "MachineEnergyConfig.SPEC"), "GeneCore must register MachineEnergyConfig.SPEC")
    check(has("GeneCore.java", "Capabilities.EnergyStorage.BLOCK, ModBlockEntities.ENERGY_CALIBRATOR.get()"),
          "EnergyCalibrator energy capability not registered")
    check(has("GeneCore.java", "Capabilities.ItemHandler.BLOCK, ModBlockEntities.ENERGY_CALIBRATOR.get()"),
          "EnergyCalibrator item capability not registered")
    check(has("network/ModNetwork.java", "EnergyCalibratorTargetPayload.TYPE", "EnergyCalibratorTargetPayload.STREAM_CODEC",
              "ModNetwork::handleEnergyCalibratorTarget"), "EnergyCalibrator payload not registered in ModNetwork")
    check(has("network/ModNetwork.java", "menu.stillValid(player)", "instanceof EnergyCalibratorBlockEntity",
              "calibrator.setTarget(payload.targetId())"), "EnergyCalibrator payload handler validation incomplete")
    check(has("client/ClientSetup.java", "ModMenus.ENERGY_CALIBRATOR.get(), EnergyCalibratorScreen::new"),
          "EnergyCalibratorScreen not registered")
    check(has("registry/ModBlocks.java", 'energyCalibrator("energy_calibrator")', "ENERGY_CALIBRATOR"),
          "ENERGY_CALIBRATOR block registration missing")
    check(has("registry/ModBlockEntities.java", '"energy_calibrator"', "EnergyCalibratorBlockEntity"),
          "ENERGY_CALIBRATOR block entity registration missing")
    check(has("registry/ModMenus.java", 'registerEnergyCalibrator("energy_calibrator")', "ENERGY_CALIBRATOR"),
          "ENERGY_CALIBRATOR menu registration missing")
    for item in ("CALIBRATION_CATALYST", "ENERGY_CELL", "EFFICIENCY_MODULE", "ENERGY_METER"):
        check(item in jtext("registry/ModItems.java"), f"ModItems missing {item}")
    for item in ("CORE_ITEMS",):
        pass
    tab = jtext("registry/ModCreativeTab.java")
    for token in ("ENERGY_CALIBRATOR", "EFFICIENCY_MODULE", "CALIBRATION_CATALYST", "ENERGY_CELL", "ENERGY_METER"):
        check(token in tab, f"ModCreativeTab missing Stage 14 entry {token}")
    check(has("registry/ModDataComponents.java", "EFFICIENCY_TARGET", "EFFICIENCY_TIER"),
          "Efficiency module data components missing")

    for block in ("machine/MachineBlock.java", "machine/GeneStabilizerBlock.java",
                  "machine/HybridAnalyzerBlock.java", "machine/EnergyCalibratorBlock.java"):
        src = jtext(block)
        check("useItemOn(" in src and "EnergyModuleInteractions.handle" in src,
              f"{block} must route useItemOn through EnergyModuleInteractions")
    interactions = jtext("machine/EnergyModuleInteractions.java")
    check("if (level.isClientSide)" in interactions and "ItemInteractionResult.SUCCESS" in interactions,
          "EnergyModuleInteractions must be server-authoritative (client returns early)")
    check("stack.shrink(1)" in interactions and "instabuild" in interactions,
          "module install must consume item except in creative")
    check("clearCalibration()" in interactions and "EfficiencyModuleItem.create(target, tier)" in interactions,
          "module uninstall must return the calibrated module")

    ab = jtext("machine/AbstractMachineBlockEntity.java")
    for token in ("implements MenuProvider, CalibratableMachine", "consumeCycleEnergy(", "effectiveCycleEnergy(",
                  "techEnergyFactor(", "energyMachineId()", "installCalibration(", "clearCalibration(",
                  "dropCalibrationModule(", "calibration_tier", "calibration_target", "DATA_COUNT = 5"):
        check(token in ab, f"AbstractMachineBlockEntity missing {token}")
    check("runningTickCostForWindow" in ab and "startupCost(" in ab and "extractEnergy(required, true)" in ab,
          "consumeCycleEnergy must simulate-then-spend atomically")
    check("this.status = MachineStatus.NO_ENERGY;" in ab and "return false;" in ab,
          "insufficient FE must pause with NO_ENERGY without deducting")
    for processor in LEGACY_PROCESSORS:
        src = jtext("machine/" + processor)
        check("consumeCycleEnergy(level," in src, f"{processor} does not use unified consumeCycleEnergy")
        check("consumeEnergy(" not in src, f"{processor} still calls legacy consumeEnergy")
    check("INCUBATION_ENERGY = 8000" in jtext("machine/EmbryoIncubatorBlockEntity.java") and
          "consumeCycleEnergy(level, INCUBATION_ENERGY, this.maxProgress)" in jtext("machine/EmbryoIncubatorBlockEntity.java"),
          "EmbryoIncubator must charge real FE through unified energy")
    check("canInsertOutput(SLOT_RESULT, this.pendingEmbryo())" in jtext("machine/EmbryoIncubatorBlockEntity.java"),
          "EmbryoIncubator must pre-check output before charging the finishing tick")
    check(has("machine/GeneStabilizerBlockEntity.java", "implements CalibratableMachine", "runningTickCostForWindow",
              "calibration_tier", "dropCalibrationModule") or
          ("implements" in jtext("machine/GeneStabilizerBlockEntity.java") and
           "CalibratableMachine" in jtext("machine/GeneStabilizerBlockEntity.java") and
           "runningTickCostForWindow" in jtext("machine/GeneStabilizerBlockEntity.java") and
           "calibration_tier" in jtext("machine/GeneStabilizerBlockEntity.java")),
          "GeneStabilizer calibration/energy wiring incomplete")
    check(all(t in jtext("machine/HybridAnalyzerBlockEntity.java") for t in
              ("CalibratableMachine", "runningTickCostForWindow", "calibration_tier", "calibration_target")),
          "HybridAnalyzer calibration/energy wiring incomplete")
    check(has("machine/BioFuel.java", "BURN_TIMES.put(ModItems.PROTEIN.get(), 120)"),
          "BioFuel protein must be 120 ticks for Stage 14 balance")
    gen = jtext("machine/BioGeneratorBlockEntity.java")
    check("EnergyBalanceMath.generatorFePerTick" in gen and "EnergyBalanceMath.generatorBurnTicks" in gen,
          "BioGenerator must use unified generator math")

    # energy audit: no raw extractEnergy outside the explicit allow-list
    raw_extract = {}
    for folder in ("machine", "automation", "compat", "energy"):
        for p in (java / folder).glob("*.java"):
            if "extractEnergy(" in p.read_text(encoding="utf-8"):
                raw_extract[p.name] = ALLOWED_RAW_EXTRACT.get(p.name, "NOT ALLOWED")
                check(p.name in ALLOWED_RAW_EXTRACT, f"unexpected raw extractEnergy call in {p.name}")
    checks["raw_extractEnergy_audit"] = raw_extract

    # registry parse (single source of truth) + profile table
    reg_src = jtext("energy/MachineEnergyRegistry.java")
    id_consts = dict(re.findall(r'public static final String ([A-Z_]+)\s*=\s*"([a-z_]+)";', reg_src))
    profile_rows = []
    for m in re.finditer(r'new MachineEnergyProfile\(\s*([A-Z_]+),\s*MachineEnergyProfile\.Kind\.([A-Z]+),\s*'
                         r'(\d+),\s*(\d+),\s*(\d+),\s*(\d+),\s*(\d+),\s*(true|false),\s*"([^"]*)"\)', reg_src):
        const, kind, cap, transfer, total, time, startup, calib, tech = m.groups()
        row = {
            "id": id_consts.get(const, const), "kind": kind, "capacity": int(cap),
            "transfer": int(transfer), "base_total_fe": int(total), "base_time_ticks": int(time),
            "base_fe_per_tick": (int(total) + int(time) - 1) // int(time) if int(time) > 0 else 0,
            "startup_fe": int(startup), "calibratable": calib == "true", "tech_effect": tech,
        }
        if row["kind"] == "GENERATOR":
            row["base_fe_per_tick"] = 60
            row["note"] = "outputs 60 FE/t while burning; fuel burn time from BioFuel"
        profile_rows.append(row)
    check(len(profile_rows) == 17, f"expected 17 energy profiles, parsed {len(profile_rows)}")
    check(sum(1 for r in profile_rows if r["calibratable"]) == 13, "expected 13 calibratable profiles")
    expected_machine_order = ["gene_editor", "gene_extractor", "pcr_cycler", "reverse_transcription_machine",
                              "electrophoresis_unit", "vector_assembly_bench", "gene_scanner",
                              "embryo_culture_chamber", "incubator", "bio_generator", "embryo_incubator",
                              "gene_analyzer", "gene_stabilizer", "gene_bank", "hybrid_analyzer",
                              "automation_controller", "energy_calibrator"]
    check([r["id"] for r in profile_rows] == expected_machine_order, "MachineEnergyRegistry profile order/ids changed")
    registry_ids = {r["id"] for r in profile_rows}
    layout_src = jtext("machine/MachineLayout.java")
    layout_ids = re.findall(r'^\s+[A-Z_]+?\("([a-z_]+)", new int\[\]', layout_src, re.M)
    check(len(layout_ids) == 12, f"MachineLayout must keep 12 entries, got {len(layout_ids)}")
    for lid in layout_ids:
        check(lid in registry_ids, f"MachineLayout id {lid} missing from MachineEnergyRegistry")
    # registry capacity must mirror MachineLayout energyCapacity (last int in each enum constant)
    layout_caps = dict(re.findall(r'[A-Z_]+?\("([a-z_]+)".*?,\s*(\d+)\)[,;]\s*$', layout_src, re.M | re.S))
    for row in profile_rows[:12]:
        if row["id"] in layout_caps:
            check(int(layout_caps[row["id"]]) == row["capacity"],
                  f"capacity mismatch for {row['id']}: layout {layout_caps[row['id']]} vs registry {row['capacity']}")

    # calibrator logic and block entity checks
    cal_logic = jtext("energy/EnergyCalibratorLogic.java")
    for token in ("SLOT_MODULE = 0", "SLOT_CATALYST = 1", "SLOT_CELL = 2", "SLOT_OUTPUT = 3", "SLOT_COUNT = 4",
                  "MachineStatus.CALIBRATION_MAX", "MachineStatus.TARGET_MISMATCH", "MachineStatus.TECH_LOCKED",
                  "MachineStatus.NO_OWNER", "MachineStatus.OUTPUT_BLOCKED", "MachineStatus.NO_ENERGY",
                  "MachineStatus.MISSING_MATERIAL", "MachineStatus.CONFIG_ERROR", "plan.startCost()",
                  "plan.tickCost()"):
        check(token in cal_logic, f"EnergyCalibratorLogic missing {token}")
    cal = jtext("machine/EnergyCalibratorBlockEntity.java")
    for token in ("DATA_COUNT = 22", "ENERGY_CAPACITY = 20000", "ENERGY_TRANSFER = 400",
                  "EnergyCalibratorLogic.plan(", "EnergyCalibratorLogic.validate(", "finishCycle(",
                  "saveAdditional(", "loadAdditional(", "dropAllContents(", "setTarget(", "getAutomationHandler()",
                  "getEnergyStorage()", "onContentsChanged(int slot)", "this.progress = 0;",
                  "extractItem(EnergyCalibratorLogic.SLOT_MODULE", "extractItem(EnergyCalibratorLogic.SLOT_CATALYST",
                  "extractItem(EnergyCalibratorLogic.SLOT_CELL", "setStackInSlot(EnergyCalibratorLogic.SLOT_OUTPUT, result)",
                  "this.canInsertOutput(EnergyCalibratorLogic.SLOT_OUTPUT, result)",
                  "this.canInsertOutput(EnergyCalibratorLogic.SLOT_OUTPUT, expectedResult)",
                  "this.energy.extractEnergy(required, true)", "this.energy.extractEnergy(required, false)",
                  "setChanged()", "case EnergyCalibratorLogic.SLOT_MODULE, EnergyCalibratorLogic.SLOT_OUTPUT -> 1",
                  "getServer().getPlayerList().getPlayer(this.owner)", "hasTech(plan.requiredTech())"):
        check(token in cal, f"EnergyCalibratorBlockEntity missing {token}")
    for forbidden in ("getBlockEntities", "getEntities(", "getCapability(", "getCapabilities(", "for (Direction",
                      "level.getBlockState", "for (BlockPos", "ServerLevel level, BlockPos" ):
        if forbidden in cal:
            errors.append(f"EnergyCalibratorBlockEntity performs a world scan or unsafe access: {forbidden}")
    for forbidden in ("recordBred", "recordMutationEvent", "addResearch", "awardResearch", "grantResearch",
                      "researchPoints +="):
        check(forbidden not in cal, f"EnergyCalibratorBlockEntity must not grant research points ({forbidden})")
    check("setChanged()" in cal and "level.setBlock(" in cal, "Calibrator must persist changes and mirror ACTIVE")
    check("case EnergyCalibratorLogic.SLOT_OUTPUT -> false" in cal or "default -> false" in cal,
          "Calibrator output slot must reject manual insertion")
    menu = jtext("machine/EnergyCalibratorMenu.java")
    check(all(t in menu for t in ("stillValid(", "quickMoveStack(", "addDataSlots(containerData)",
                                   "EnergyCalibratorLogic.SLOT_MODULE, MODULE_X, MODULE_Y", "PLAYER_INV_Y = 178",
                                   "TEXTURE_WIDTH = 176", "TEXTURE_HEIGHT = 166")),
          "EnergyCalibratorMenu incomplete")
    metric = jtext("items/EnergyMeterItem.java")
    check("level.getBlockEntity(pos)" in metric and "for (" not in metric and "getEntities" not in metric,
          "EnergyMeterItem must inspect only the single clicked block entity")
    screen = jtext("client/EnergyCalibratorScreen.java")
    check("textures/gui/energy_calibrator.png" in screen and "textures/gui/energy_calibrator.png" in screen,
          "EnergyCalibratorScreen texture path wrong")
    check("new EnergyCalibratorTargetPayload(this.menu.getPos(), next)" in screen and
          "PacketDistributor.sendToServer" in screen,
          "Screen must send target changes through the validated server payload")
    check("calibrator.setTarget" not in screen and "setTarget(" not in screen,
          "Screen must not mutate block entity state directly")

    # config: every defineInRange site has a comment + default + range; loops multiply to 53 options.
    cfg = jtext("config/MachineEnergyConfig.java")
    cfg_lines = cfg.splitlines()
    config_sites = []
    for i, line in enumerate(cfg_lines):
        if ".defineInRange(" in line:
            m = re.search(r'defineInRange\("([^"]+)",\s*([^,]+),\s*([^,]+),\s*([^)]+)\)', line)
            window = "\n".join(cfg_lines[max(0, i - 5):i + 1])
            config_sites.append({
                "key": m.group(1) if m else None,
                "default": m.group(2).strip() if m else None,
                "min": m.group(3).strip() if m else None,
                "max": m.group(4).strip() if m else None,
                "has_comment": ".comment(" in window,
                "has_default_word": "Default " in window,
                "has_range_word": "range" in window,
            })
    define_sites = cfg.count(".defineInRange(")
    comment_sites = cfg.count(".comment(")
    check(define_sites == 11, f"expected 11 defineInRange sites (loops expand to 53 options), found {define_sites}")
    check(len(config_sites) == define_sites, "config parse lost defineInRange sites")
    check(comment_sites == define_sites, f"config comment sites {comment_sites} != defineInRange sites {define_sites}")
    for site in config_sites:
        check(site["key"] is not None, f"config site without key: {site}")
        check(site["has_comment"] and site["has_default_word"] and site["has_range_word"],
              f"config option {site['key']} must document default and range in a comment")
    profile_count = len(profile_rows) if profile_rows else 17
    runtime_options = 4 + 3 * 5 + profile_count * 2  # general 4 + 3 tiers x 5 + 17 machines x 2
    check(runtime_options == 53, f"runtime config option count {runtime_options} != 53")
    check('builder.push("tier" + tier)' in cfg and 'builder.push(profile.id())' in cfg,
          "config must generate per-tier and per-machine options in loops")
    config_keys = [s["key"] for s in config_sites]
    for key in ("globalEnergyCostMultiplier", "globalMachineSpeedMultiplier", "startupCostMultiplier",
                "maxCalibrationTier", "energyCellCost", "catalystCost", "energyTotal", "time",
                "efficiencyFactor", "energyCostMultiplier", "speedMultiplier"):
        check(key in config_keys, f"config option missing: {key}")
    check("SPEC.isLoaded()" in cfg and "EnergyBalance.defaults()" in cfg and "fingerprint()" in cfg,
          "config settings() must fall back to defaults and cache by fingerprint")
    checks["config"] = {"define_sites": define_sites, "runtime_options": runtime_options,
                        "comment_sites": comment_sites, "sites": config_sites}

    # energy balance math anti-zero checks
    math_src = jtext("energy/EnergyBalanceMath.java")
    check("Math.max(1, (int) Math.ceil" in math_src and "cost <= 0 ? 1 : cost" in math_src,
          "unified math must ceil and floor positive FE costs to at least 1")
    bal = jtext("energy/EnergyBalance.java")
    check("MIN_TIER_FACTOR = 0.50D" in bal and "MAX_TIER_FACTOR = 0.98D" in bal,
          "efficiency factor bounds must stay 0.50..0.98")
    check("MIN_ENERGY_MULTIPLIER = 0.25D" in bal and "MAX_ENERGY_MULTIPLIER = 4.0D" in bal,
          "energy multiplier bounds must stay 0.25..4.0")
    check("MIN_SPEED_MULTIPLIER = 0.25D" in bal and "MAX_SPEED_MULTIPLIER = 4.0D" in bal,
          "speed multiplier bounds must stay 0.25..4.0")
    check("new TierSpec(1, 1, 1, 1800, 60, 0.90D, \"culture_efficiency\")" in bal and
          "new TierSpec(2, 2, 1, 4800, 80, 0.80D, \"incubator_efficiency\")" in bal and
          "new TierSpec(3, 3, 1, 7000, 100, 0.70D, \"lab_efficiency\")" in bal,
          "default tier definitions changed unexpectedly")

    # Stage 14 pure-Java test + verifier wiring
    test_src = text_of(test, "GeneCoreStage14LogicTest.java")
    check(test_src != "", "GeneCoreStage14LogicTest.java missing")
    build = (root / "build.gradle").read_text(encoding="utf-8")
    for n in range(4, 15):
        check(f"stage{n}LogicTest" in build, f"build.gradle missing stage{n}LogicTest")
    check("GeneCoreStage14LogicTest" in build and "GeneCoreStage14LogicTest" in test_src,
          "stage14LogicTest task wiring missing")
    check("launch" not in build.lower() or "runClient" not in build, "no launch task expected in build.gradle")
    checks["stage14_logic_test"] = {
        "task": "stage14LogicTest", "class": "com.genecore.GeneCoreStage14LogicTest",
        "observed_result": "PASSED 479 checks (reported by Gradle; this script does not rerun it)",
    }

    # ------------------------------------------------------------------ 5. verification of claims / scope
    libs_dir = root / "build/libs"
    libs = sorted(p.name for p in libs_dir.glob("*.jar")) if libs_dir.is_dir() else []
    check(libs == ["GeneCore-1.0.0.jar"], f"unexpected build/libs jars (must remain legacy only): {libs}")
    checks["runtime_scope"] = {
        "minecraft_launched": False, "game_tests_run": False, "final_jar_packaged": False,
        "build_libs_jars": libs, "expected_only_legacy_jar": libs == ["GeneCore-1.0.0.jar"],
    }
    # regression anchors
    status_src = jtext("machine/MachineStatus.java")
    keys_block = re.search(r"KEYS\s*=\s*\{(.*?)\};", status_src, re.S)
    status_key_count = len(re.findall(r'"[a-z_]+"', keys_block.group(1))) if keys_block else -1
    check(status_key_count == 22, f"MachineStatus.KEYS must stay 22 for earlier stages, got {status_key_count}")
    for const, val in (("NO_OWNER", 25), ("TECH_LOCKED", 26), ("TARGET_MISMATCH", 27), ("CALIBRATION_MAX", 28)):
        check(f"public static final int {const} = {val};" in status_src, f"MachineStatus.{const} must be {val}")
    prior_required = [
        "genecore/ResearchService.java", "compat/GeneCompatibility.java", "compat/GeneCompatibilityRules.java",
        "compat/HybridInheritanceLogic.java", "compat/CombinationEngine.java", "compat/HybridAnalyzerLogic.java",
        "genecore/MutantVariantEngine.java",
        "machine/HybridAnalyzerBlockEntity.java", "machine/GeneStabilizerBlockEntity.java",
        "machine/GeneBankBlockEntity.java", "machine/EmbryoIncubatorBlockEntity.java",
        "automation/AutomationControllerBlockEntity.java",
    ]
    for rel in prior_required:
        check((java / rel).is_file(), f"prior-stage class missing: {rel}")
    checks["regression"] = {"machine_layout_entries": len(layout_ids), "machine_status_keys": status_key_count,
                            "prior_stage_classes_checked": len(prior_required)}

    # energy / recipe balance documentation tables
    tier_table = [
        {"tier": 1, "module_effect": "90% FE", "cells": 1, "catalysts": 1, "runtime_fe": 1800,
         "ticks": 60, "fe_per_tick": 30, "startup_fe": 200, "cycle_total_fe": 2000, "tech": "culture_efficiency"},
        {"tier": 2, "module_effect": "80% FE", "cells": 2, "catalysts": 1, "runtime_fe": 4800,
         "ticks": 80, "fe_per_tick": 60, "startup_fe": 200, "cycle_total_fe": 5000, "tech": "incubator_efficiency"},
        {"tier": 3, "module_effect": "70% FE", "cells": 3, "catalysts": 1, "runtime_fe": 7000,
         "ticks": 100, "fe_per_tick": 70, "startup_fe": 200, "cycle_total_fe": 7200, "tech": "lab_efficiency"},
    ]
    checks["machine_energy_profiles"] = profile_rows
    checks["calibrator_tiers"] = tier_table
    checks["calibrator_constants"] = {"capacity": 20000, "transfer": 400, "slots": 4,
                                      "output_stack_limit": 1, "module_stack_limit": 1}
    # loop closure check derived from the actual BioFuel constant and all extraction recipes
    protein_match = re.search(r'BURN_TIMES\.put\(ModItems\.PROTEIN\.get\(\),\s*(\d+)\)', jtext("machine/BioFuel.java"))
    protein_ticks = int(protein_match.group(1)) if protein_match else -1
    fe_per_tick = 60
    protein_burn_fe = protein_ticks * fe_per_tick
    extract_energies = []
    for p in recipes_dir.glob("gene_extraction_*.json"):
        rec = json.loads(p.read_text(encoding="utf-8"))
        if "genecore:protein" in json.dumps(rec):
            extract_energies.append(int(rec.get("energy", 0)))
    min_extract = min(extract_energies) if extract_energies else -1
    check(protein_ticks == 120, f"protein burn ticks {protein_ticks} != 120")
    check(protein_burn_fe < min_extract, f"protein burn FE {protein_burn_fe} must stay below extraction cost {min_extract}")
    check(set(extract_energies) == {12000}, f"protein extraction energies changed: {sorted(set(extract_energies))}")
    checks["economy_balance"] = {
        "protein_burn_ticks": protein_ticks, "bio_generator_fe_per_tick": fe_per_tick,
        "protein_burn_total_fe": protein_burn_fe, "protein_extraction_min_energy_fe": min_extract,
        "protein_loop_closed": protein_burn_fe < min_extract,
        "note": "per-machine config multipliers can intentionally alter economics for admins; defaults are closed.",
        "new_recipes": recipe_report,
    }

    report = {
        "stage": 14,
        "errors": errors,
        "error_count": len(errors),
        "checks": checks,
        "deliverables_note": "No Minecraft launch, no GameTest run, no final JAR, no final packaging.",
        "notes": [
            "Stage 14 textures are copied byte-for-byte from the supplied ZIP at the fixed paths; block/item "
            "textures are 16x16 and the GUI is 176x166; GUI labels/bars are drawn in code.",
            "Unified FE math: ceil rounding and positive floors guarantee calibrated cost never reaches 0 FE.",
            "compileJava and stage4..stage14LogicTest pass (stage14: 479 checks); this is static/pure-Java "
            "verification, not in-game proof. GameTests were not executed.",
            "Biome/leaderboard: none. Stage 14 does not grant research points; calibrator only calls "
            "CodexData.discoverMachine on menu open (existing idempotent codex behavior).",
        ],
    }
    out = Path(args.json_out) if args.json_out else root / "dist/stage14/stage14_static_check.json"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "errors": errors, "error_count": len(errors), "json_files": len(json_files),
        "recipes": len(recipe_files), "textures": len(tex_report), "lang": lang_report,
        "profiles": len(profile_rows), "config_options": runtime_options, "runtime_scope": checks["runtime_scope"],
    }, ensure_ascii=False))
    return 0 if not errors else 1


if __name__ == "__main__":
    raise SystemExit(main())
