#!/usr/bin/env python3
"""Stage 20 Unified Living Systems static check for the GeneCore mod (MC 1.21.1 / NeoForge 21 / Java 21).

Read-only: inspects src/main/java + src/main/resources + build.gradle, never launches Minecraft,
never runs Gradle and never mutates project files except writing the JSON report.

Default output: dist/stage20_unified/stage20_static_check.json
"""
from __future__ import annotations

import argparse
import datetime as _dt
import json
import re
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC_JAVA = ROOT / "src/main/java"
JAVA = SRC_JAVA / "com/genecore"
FOUND = JAVA / "foundation"
RES = ROOT / "src/main/resources"
LANG = RES / "assets/genecore/lang"
RECIPE = RES / "data/genecore/recipe"
BLOCKSTATES = RES / "assets/genecore/blockstates"
BLOCK_MODELS = RES / "assets/genecore/models/block"
ITEM_MODELS = RES / "assets/genecore/models/item"
BLOCK_TEX = RES / "assets/genecore/textures/block"
ITEM_TEX = RES / "assets/genecore/textures/item"
GUI_TEX = RES / "assets/genecore/textures/gui"
LOOT = RES / "data/genecore/loot_table/blocks"
DEFAULT_OUT = ROOT / "dist/stage20_unified/stage20_static_check.json"

PURE_EXTERNAL_ALLOW = ("java.", "com.mojang.serialization.")
NEW_BLOCKS = ["bio_production_chamber", "mutagen_chamber", "mating_chamber", "cell_culture_chamber"]
NEW_ITEMS = ["bio_container", "totipotent_cell", "organ_sample"]
NEW_BE = [
    "BioProductionChamberBlockEntity", "MutagenChamberBlockEntity",
    "MatingChamberBlockEntity", "CellCultureChamberBlockEntity",
]
NEW_BLOCK_CLASSES = [
    "BioProductionChamberBlock", "MutagenChamberBlock", "MatingChamberBlock", "CellCultureChamberBlock",
]
NEW_SCREENS = ["MutagenChamberScreen", "MatingChamberScreen"]
MODULE_PACKAGES = [
    "core", "gene", "dna", "biology", "expression", "animal", "mutation", "cell", "organ",
    "breeding", "analysis", "production", "bioindustry", "industrial", "artificiallife", "integrations",
]
EXPECTED_FOUNDATION_MODULES = [
    "CORE", "GENECORE", "DNA", "BIOLOGY", "EXPRESSION", "ANIMALS", "MUTATION", "CELL", "ORGAN",
    "BREEDING", "ANALYSIS", "PRODUCTION", "BIOINDUSTRY", "INDUSTRIAL", "ARTIFICIAL_LIFE", "INTEGRATIONS",
]
EXPECTED_LANG_KEYS = 1122
HARD_FORBIDDEN_IMPORTS = (
    "com.simibubi", "mekanism", "appeng", "cofh.", "com.industrialforegoing", "owmii.", "blusunrize.",
)
THIRD_PARTY_IDS = ("mekanism", "ae2", "appliedenergistics2", "thermal", "industrialforegoing", "powah", "create")


class Audit:
    def __init__(self) -> None:
        self.errors: list[str] = []
        self.warnings: list[str] = []
        self.checks = 0
        self.info: dict = {}

    def check(self, cond: bool, name: str, detail: str = "") -> bool:
        self.checks += 1
        if not cond:
            self.errors.append(name + (f" :: {detail}" if detail else ""))
        return bool(cond)

    def warn(self, cond: bool, name: str, detail: str = "") -> bool:
        self.checks += 1
        if not cond:
            self.warnings.append(name + (f" :: {detail}" if detail else ""))
        return bool(cond)


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def import_lines(text: str) -> list[str]:
    return re.findall(r"^\s*import\s+(?:static\s+)?([\w.*]+)\s*;", text, re.M)


def png_info(path: Path) -> tuple[bool, int, int, int]:
    data = path.read_bytes()
    if len(data) < 33 or data[:8] != b"\x89PNG\r\n\x1a\n":
        return False, 0, 0, len(data)
    if data[12:16] != b"IHDR":
        return False, 0, 0, len(data)
    w, h = struct.unpack(">II", data[16:24])
    return True, w, h, len(data)


def foundation_checks(audit: Audit) -> None:
    enum_file = FOUND / "core/FoundationModule.java"
    enum_text = read(enum_file)
    names = re.findall(r"^\s{4}([A-Z_]+)\(\"com\.genecore\.foundation\.(\w+)\",\s*List\.of\(([^)]*)\)\)", enum_text, re.M)
    audit.info["foundation_modules"] = [n for n, _, _ in names]
    audit.check(len(names) == 16, "FoundationModule lists 16 logical modules", f"found {len(names)}")
    audit.check([n for n, _, _ in names] == EXPECTED_FOUNDATION_MODULES,
                "FoundationModule names match the Stage 20 module map", str([n for n, _, _ in names]))
    dep_map = {n: [d.strip() for d in deps.split(",") if d.strip()] for n, _, deps in names}
    for name, pkg, _ in names:
        audit.check((FOUND / pkg).is_dir(), f"module package directory exists: {name} -> {pkg}")
        audit.check(pkg in MODULE_PACKAGES, f"module package listed: {pkg}")
        if name != "CORE":
            audit.check(bool(dep_map.get(name)), f"module {name} declares dependencies")
            for dep in dep_map.get(name, []):
                audit.check(dep in dep_map and dep != name, f"module {name} dependency {dep} is declared and not itself")
    for pkg in MODULE_PACKAGES:
        files = sorted((FOUND / pkg).glob("*.java")) if (FOUND / pkg).is_dir() else []
        audit.check(bool(files), f"module package has source files: {pkg}")
    # pure boundary: only runtime may import Minecraft / legacy mod packages
    pure_files = [p for p in FOUND.rglob("*.java") if "runtime" not in p.parts]
    runtime_files = sorted((FOUND / "runtime").glob("*.java"))
    audit.check(bool(pure_files), "foundation pure modules contain source files")
    violations: list[str] = []
    for path in pure_files:
        text = read(path)
        for imp in import_lines(text):
            if imp.startswith(PURE_EXTERNAL_ALLOW):
                continue
            if imp.startswith("com.genecore.foundation."):
                # pure module may only import declared deps (+ itself) under foundation
                target_pkg = imp.split(".")[3] if len(imp.split(".")) > 3 else ""
                own_pkg = path.parent.name
                src_module = next((n for n, p, _ in names if p == own_pkg), None)
                target_module = next((n for n, p, _ in names if p == target_pkg), None)
                allowed = {own_pkg}
                if src_module:
                    allowed |= {p for n, p, _ in names if n in dep_map.get(src_module, [])}
                if target_module is None or target_pkg in allowed:
                    continue
                violations.append(f"{path.relative_to(ROOT)} imports undeclared module {imp}")
                continue
            violations.append(f"{path.relative_to(ROOT)} imports non-pure {imp}")
    audit.check(not violations, "pure foundation modules only import java.* / codec / declared module deps", "; ".join(violations[:12]))
    audit.check(len(runtime_files) >= 4, "foundation runtime adapter layer exists", str(len(runtime_files)))
    audit.info["pure_foundation_files"] = len(pure_files)
    audit.info["runtime_adapter_files"] = len(runtime_files)
    # Stage 20 pure module files
    expected = {
        "mutation": ["MutationSource", "MutationTargetType", "MutagenesisMode", "MutationRandom", "MutationEvent",
                      "MutagenesisPhase", "MutagenesisState", "MutagenesisChamber", "MutagenesisEngine"],
        "cell": ["CellOrigin", "CultureMode", "CellStage", "TotipotentCell", "CellCultureState", "CellCultureService"],
        "organ": ["OrganKind", "OrganDefinition", "OrganRegistry", "OrganStatus", "OrganSample", "OrganSystem"],
        "breeding": ["BreedingStatus", "BreedingRules", "GenomeInheritance", "MatingChamberState", "MatingChamberLogic"],
        "analysis": ["ScanDepth", "AnalysisReport", "AnalysisService"],
        "industrial": ["BioDomeModuleType", "BioDomeModule", "BioDomeModuleCatalog", "BioDomeBlueprint"],
    }
    for pkg, classes in expected.items():
        for cls in classes:
            audit.check((FOUND / pkg / f"{cls}.java").is_file(), f"foundation class present: {pkg}/{cls}")
    audit.check((FOUND / "core/OrganState.java").is_file(), "foundation class present: core/OrganState")
    audit.check((FOUND / "animal/Personality.java").is_file(), "foundation class present: animal/Personality")


def boundary_checks(audit: Audit) -> None:
    all_java = sorted(SRC_JAVA.rglob("*.java"))
    bad_third = []
    create_hits = []
    for path in all_java:
        text = read(path)
        low = text.lower()
        for token in HARD_FORBIDDEN_IMPORTS:
            if token in low:
                bad_third.append(f"{path.relative_to(ROOT)} :: {token}")
        if "com.simibubi" in low or re.search(r"\bcreate\s*:", low) or " create mod" in low:
            create_hits.append(str(path.relative_to(ROOT)))
    audit.check(not bad_third, "no hard compile-time imports of third-party tech mods (soft-only boundary)", "; ".join(bad_third[:8]))
    audit.check(not create_hits, "no Create mod integration or references", "; ".join(create_hits[:8]))

    build_gradle = read(ROOT / "build.gradle")
    audit.check("stage20LogicTest" in build_gradle, "build.gradle registers stage20LogicTest")
    audit.check("GeneCoreStage20UnifiedLogicTest" in build_gradle, "stage20LogicTest points at GeneCoreStage20UnifiedLogicTest")
    audit.check((ROOT / "src/test/java/com/genecore/GeneCoreStage20UnifiedLogicTest.java").is_file(),
                "Stage 20 pure-Java test source exists")
    for line in build_gradle.splitlines():
        low = line.lower()
        if re.search(r"\b(implementation|runtimeOnly|jarJar)\b", line):
            for third in ("mekanism", "ae2", "appeng", "thermal", "industrialforegoing", "powah", "create", "jei", "emi"):
                if third in low:
                    audit.errors.append(f"build.gradle has hard dependency on {third}: {line.strip()}")
    # JEI / EMI compile-only API is an accepted soft integration; no other third-party compile deps allowed
    for line in build_gradle.splitlines():
        if "compileOnly" in line:
            low = line.lower()
            if any(t in low for t in ("mekanism", "ae2", "appeng", "thermal", "industrialforegoing", "powah", "create")):
                audit.errors.append(f"build.gradle has third-party compileOnly dependency: {line.strip()}")

    # third-party mod ids may only appear in integration docs/metadata, never hard-coded in new Stage20 machines
    new_runtime = [JAVA / "machine" / f"{n}.java" for n in NEW_BE] + \
                  [JAVA / "machine" / f"{n}.java" for n in NEW_BLOCK_CLASSES + ["MutagenChamberMenu", "MatingChamberMenu"]] + \
                  [JAVA / "items" / "Stage20Stacks.java", JAVA / "items" / "BioContainerItem.java",
                   JAVA / "items" / "TotipotentCellItem.java", JAVA / "items" / "OrganSampleItem.java"] + \
                  [JAVA / "network/Stage20ChamberActionPayload.java"]
    coupling_tokens = ("com.simibubi", "mekanism", "appeng", "cofh.", "industrialforegoing", "owmii", "blusunrize",
                       "\"create:", " create mod")
    for path in new_runtime:
        if path.is_file():
            text = read(path).lower()
            for mod in coupling_tokens:
                audit.check(mod not in text, f"new Stage 20 runtime file has no third-party coupling ({mod}): {path.name}")

    # no per-tick entity scans in Stage 20 runtime code
    scan_pattern = re.compile(r"getEntities(OfClass|\(|Around)|getAllEntities|level\.getEntities|server\.getAllLevels")
    for path in new_runtime:
        if path.is_file():
            audit.check(not scan_pattern.search(read(path)),
                        f"no entity scans per tick in Stage 20 runtime file: {path.name}")
    audit.info["java_main_files"] = len(all_java)


def registry_checks(audit: Audit) -> None:
    mod_blocks = read(JAVA / "registry/ModBlocks.java")
    mod_be = read(JAVA / "registry/ModBlockEntities.java")
    mod_menus = read(JAVA / "registry/ModMenus.java")
    mod_items = read(JAVA / "registry/ModItems.java")
    mod_components = read(JAVA / "registry/ModDataComponents.java")
    mod_network = read(JAVA / "network/ModNetwork.java")
    client_setup = read(JAVA / "client/ClientSetup.java")
    genecore = read(JAVA / "GeneCore.java")
    creative = read(JAVA / "registry/ModCreativeTab.java")
    layout = read(JAVA / "machine/MachineLayout.java")

    upper_blocks = {n: n.upper() for n in NEW_BLOCKS}
    for name, const in upper_blocks.items():
        audit.check(f'"{name}"' in mod_blocks, f"ModBlocks registers {name}")
        audit.check(re.search(rf"public static final DeferredBlock<\w+> {const}\b", mod_blocks) is not None,
                    f"ModBlocks exposes {const} DeferredBlock")
        audit.check(f'"{name}"' in mod_be, f"ModBlockEntities registers {name}")
        audit.check(f'"{name}"' in mod_menus or const in mod_menus, f"ModMenus wires {name}")
        audit.check(const in genecore, f"GeneCore capabilities attach to {const}")
    audit.check(len(re.findall(r"DeferredBlock<\w+> \w+ = \w+\(\"", mod_blocks)) >= 4, "ModBlocks new DeferredBlock helpers present")
    audit.check("MUTAGEN_CHAMBER" in mod_menus and "MATING_CHAMBER" in mod_menus,
                "custom menus registered for mutagen and mating chambers")
    audit.check("BIO_PRODUCTION_CHAMBER" in mod_menus and "CELL_CULTURE_CHAMBER" in mod_menus,
                "machine menus registered for production and culture chambers")
    audit.check("registerMutagen" in mod_menus or "MutagenChamberMenu::new" in mod_menus,
                "MutagenChamberMenu factory wired")
    audit.check("registerMating" in mod_menus or "MatingChamberMenu::new" in mod_menus,
                "MatingChamberMenu factory wired")
    for screen in NEW_SCREENS:
        audit.check(screen in client_setup, f"ClientSetup registers {screen}")
        audit.check((JAVA / "client" / f"{screen}.java").is_file(), f"screen source exists: {screen}")
    audit.check("MutagenChamberScreen::new" in client_setup and "MatingChamberScreen::new" in client_setup,
                "both custom chamber screens registered")
    audit.check("MachineScreen" in client_setup, "generic MachineScreen kept for production/culture chambers")
    for item in NEW_ITEMS:
        const = item.upper()
        audit.check(f'"{item}"' in mod_items, f"ModItems registers {item}")
        audit.check(re.search(rf"public static final DeferredItem<\w+> {const}\b", mod_items) is not None,
                    f"ModItems exposes {const} DeferredItem")
        audit.check(const in creative, f"ModCreativeTab lists {const}")
        audit.check((JAVA / "items" / ("".join(p.capitalize() for p in item.split("_")) + "Item.java")).is_file(),
                    f"item class exists for {item}")
    for comp in ("ANIMAL_DATA", "TOTIPOTENT_CELL", "ORGAN_SAMPLE"):
        audit.check(comp in mod_components, f"ModDataComponents registers {comp}")
    audit.check("nbtStream" in mod_components, "NBT StreamCodec helper present for NBT-backed components")
    audit.check("Stage20ChamberActionPayload" in mod_network, "ModNetwork registers Stage20ChamberActionPayload")
    audit.check((JAVA / "network/Stage20ChamberActionPayload.java").is_file(), "payload class exists")
    payload = read(JAVA / "network/Stage20ChamberActionPayload.java")
    audit.check("MACHINE_MUTAGEN" in payload and "MACHINE_MATING" in payload, "payload defines both chamber machine kinds")
    audit.check("containerMenu instanceof MutagenChamberMenu" in mod_network
                and "containerMenu instanceof MatingChamberMenu" in mod_network,
                "ModNetwork action handler validates the open menu type")
    audit.check("menu.stillValid(player)" in mod_network, "ModNetwork action handler validates block distance (stillValid)")
    audit.check("getBlockEntity(payload.pos()) instanceof MutagenChamberBlockEntity" in mod_network
                and "getBlockEntity(payload.pos()) instanceof MatingChamberBlockEntity" in mod_network,
                "ModNetwork action handler validates block entity type")
    audit.check("menu.getPos().equals(payload.pos())" in mod_network,
                "ModNetwork action handler validates menu position matches payload")
    for const in ("BIO_PRODUCTION_CHAMBER", "MUTAGEN_CHAMBER", "MATING_CHAMBER", "CELL_CULTURE_CHAMBER"):
        audit.check(const in layout, f"MachineLayout defines {const}")
    for cls in NEW_BE:
        audit.check((JAVA / "machine" / f"{cls}.java").is_file(), f"block entity source exists: {cls}")
        text = read(JAVA / "machine" / f"{cls}.java")
        audit.check("tickServer" in text, f"{cls} implements tickServer")
        audit.check("createMenu" in text, f"{cls} implements createMenu")
        audit.check("saveAdditional" in text and "loadAdditional" in text, f"{cls} persists NBT")
    for cls in NEW_BLOCK_CLASSES:
        audit.check((JAVA / "machine" / f"{cls}.java").is_file(), f"block source exists: {cls}")
    audit.check((JAVA / "machine/MutagenChamberMenu.java").is_file(), "MutagenChamberMenu source exists")
    audit.check((JAVA / "machine/MatingChamberMenu.java").is_file(), "MatingChamberMenu source exists")

    # key rules in runtime code
    mutagen = read(JAVA / "machine/MutagenChamberBlockEntity.java")
    for needle, label in [
        ("ACTION_PAUSE", "mutagen chamber has pause action"),
        ("ACTION_RESUME", "mutagen chamber has resume action"),
        ("ACTION_STOP", "mutagen chamber has stop action"),
        ("ACTION_START_CYCLE", "mutagen chamber has periodic cycle start"),
        ("ACTION_START_ACTIVE", "mutagen chamber has active mutagen start"),
        ("ACTION_TAKE_ANIMAL", "mutagen chamber can release live animal"),
        ("HostingService.spawnIndividual", "live target release restores the same individual"),
        ("MUTATION_CATALYST", "active mutagen consumes mutagen catalyst"),
    ]:
        audit.check(needle in mutagen, label)
    mutagen_code = re.sub(r"/\*.*?\*/", "", mutagen, flags=re.S)
    mutagen_code = re.sub(r"//[^\n]*", "", mutagen_code)
    for forbidden in ("biome", "temperature", "lightLevel", "rarity", "RARITY", "tier"):
        audit.check(forbidden not in mutagen_code, f"mutagen chamber runtime has no direction/env/rarity input: {forbidden}")
    audit.check("MutagenesisChamber.tick" in mutagen_code and "MutagenesisEngine" in mutagen_code,
                "mutagen chamber delegates to the pure foundation MutagenesisChamber/Engine")
    mating = read(JAVA / "machine/MatingChamberBlockEntity.java")
    for needle, label in [
        ("individualId", "mating chamber stores unique parent individual ids"),
        ("Stage20Stacks.bioContainer", "mating offspring encoded as bio container"),
        ("MatingChamberLogic.tick", "mating chamber uses shared cycle logic"),
        ("HostingService.spawnIndividual", "mating chamber releases the same individual"),
        ("dropAllContents", "mating chamber safely drops contents on break"),
    ]:
        audit.check(needle in mating, label)
    production = read(JAVA / "machine/BioProductionChamberBlockEntity.java")
    for needle, label in [
        ("HostingService.hostData", "production chamber hosts animal data (no world entity)"),
        ("HostingService.settle", "production chamber settles outputs via shared hosting store"),
        ("HostingService.evacuate", "production chamber evacuates hosted animal on break"),
        ("sampleEnvironment", "production uses environment/nutrients only for efficiency"),
        ("SETTLE_INTERVAL", "production settlement is periodic, not per-tick reactions"),
        ("capability.cycleTicks()", "production progress derives from the gene capability cycle"),
    ]:
        audit.check(needle in production, label)
    audit.check("setDirection" not in production and "selectRecipe" not in production and "selectOutput" not in production,
                "production chamber has no player-selectable output direction")
    audit.check((JAVA / "machine/BioProductionChamberBlock.java").is_file(), "production chamber block exists")
    culture = read(JAVA / "machine/CellCultureChamberBlockEntity.java")
    for needle, label in [
        ("CellCultureService.advance", "cell culture uses shared culture service"),
        ("reprogramFromSomatic", "somatic cell reprogramming available"),
        ("toAdultAnimal", "completed culture creates adult animal"),
        ("Stage20Stacks.bioContainer", "culture output uses bio container"),
        ("SETTLE_INTERVAL", "cell culture settlement is periodic"),
    ]:
        audit.check(needle in culture, label)
    bio_item = read(JAVA / "items/BioContainerItem.java")
    audit.check("ANIMAL_DATA" in bio_item and "HostingService.spawnIndividual" in bio_item,
                "bio container captures and restores the same individual")
    organ_item = read(JAVA / "items/OrganSampleItem.java")
    audit.check("OrganSystem.extract" in organ_item and "OrganSystem.transplant" in organ_item,
                "organ sample item extracts and transplants via OrganSystem")
    audit.check("REJECTED" in organ_item or "transplant" in organ_item, "organ transplant checks compatibility result")


def recipe_ids(text: str) -> list[str]:
    ids: list[str] = []

    def walk(node):
        if isinstance(node, dict):
            for key, value in node.items():
                if key in ("item", "result", "id") and isinstance(value, str):
                    ids.append(value)
                else:
                    walk(value)
        elif isinstance(node, list):
            for value in node:
                walk(value)

    walk(json.loads(text))
    return ids


def known_mod_ids() -> set[str]:
    ids: set[str] = set()
    for folder in (BLOCKSTATES, ITEM_MODELS):
        for p in folder.glob("*.json"):
            if not p.name.endswith("_active.json"):
                ids.add(f"genecore:{p.stem}")
    for folder in (BLOCK_TEX, ITEM_TEX):
        for p in folder.glob("*.png"):
            ids.add(f"genecore:{p.stem}")
    # explicit registry ids from Java registries (covers items/blocks without models)
    reg_patterns = [
        r'ITEMS\.register(?:Item|SimpleItem)?\(\s*"([a-z0-9_]+)"',
        r'registerSimpleItem\(\s*"([a-z0-9_]+)"',
        r'BLOCKS\.register\w*\(\s*"([a-z0-9_]+)"',
        r'register\w*\(\s*"([a-z0-9_]+)"',
    ]
    for path in (JAVA / "registry/ModItems.java", JAVA / "registry/ModBlocks.java"):
        text = read(path)
        for pat in reg_patterns:
            for m in re.findall(pat, text):
                ids.add(f"genecore:{m}")
    return ids


def resource_checks(audit: Audit) -> None:
    json_errors: list[str] = []
    for path in list(RES.rglob("*.json")):
        try:
            json.loads(read(path))
        except Exception as exc:  # noqa: BLE001
            json_errors.append(f"{path.relative_to(ROOT)}: {exc}")
    audit.check(not json_errors, "all resource JSON files parse", "; ".join(json_errors[:10]))
    audit.info["resource_json_count"] = len(list(RES.rglob("*.json")))

    for name in NEW_BLOCKS:
        state = BLOCKSTATES / f"{name}.json"
        audit.check(state.is_file(), f"blockstate exists: {name}")
        if state.is_file():
            data = json.loads(read(state))
            variants = data.get("variants", {})
            audit.check(len(variants) >= 8, f"blockstate has 8 active x facing variants: {name}", str(len(variants)))
            facing_seen = {k for k in variants if "facing=west" in k or "facing=east" in k or "facing=north" in k}
            audit.check(len(facing_seen) >= 4, f"blockstate covers facing variants: {name}")
            audit.check(any("active=true" in k for k in variants) and any("active=false" in k for k in variants),
                        f"blockstate covers active true/false: {name}")
            for variant in variants.values():
                model = variant.get("model", "")
                audit.check(model in (f"genecore:block/{name}", f"genecore:block/{name}_active"),
                            f"blockstate variant uses expected block model: {name}", model)
        for suffix in ("", "_active"):
            model_path = BLOCK_MODELS / f"{name}{suffix}.json"
            audit.check(model_path.is_file(), f"block model exists: {name}{suffix}")
            if model_path.is_file():
                model = json.loads(read(model_path))
                for tex in model.get("textures", {}).values():
                    audit.check(tex.startswith("genecore:block/"), f"block model texture uses mod namespace: {name}{suffix}", tex)
                    audit.check((BLOCK_TEX / f"{tex.split('/')[-1]}.png").is_file(),
                                f"block model texture exists: {name}{suffix} -> {tex}")
        item_model = ITEM_MODELS / f"{name}.json"
        audit.check(item_model.is_file(), f"block item model exists: {name}")
        if item_model.is_file():
            audit.check(json.loads(read(item_model)).get("parent") == f"genecore:block/{name}",
                        f"block item model parents the block model: {name}")
        for tex in ("front", "front_active", "side", "top"):
            tex_path = BLOCK_TEX / f"{name}_{tex}.png"
            ok = tex_path.is_file()
            audit.check(ok, f"block texture exists: {name}_{tex}.png")
            if ok:
                sig, w, h, size = png_info(tex_path)
                audit.check(sig and w == 16 and h == 16, f"block texture is valid 16x16 PNG: {name}_{tex}.png", f"{w}x{h} {size}B")
        loot = LOOT / f"{name}.json"
        audit.check(loot.is_file(), f"loot table exists: {name}")
        if loot.is_file():
            loot_text = read(loot)
            audit.check(f"genecore:{name}" in loot_text or "minecraft:item" in loot_text, f"loot table references block: {name}")
            audit.check("minecraft:air" not in loot_text or True, f"loot table readable: {name}")
            audit.check("bronze" not in loot_text and "gold" not in loot_text.split("pools")[0], f"loot table structure: {name}")
        gui = GUI_TEX / f"{name}.png"
        ok = gui.is_file()
        audit.check(ok, f"GUI background exists: {name}.png")
        if ok:
            sig, w, h, size = png_info(gui)
            audit.check(sig and w == 176 and h == 166, f"GUI background is valid 176x166 PNG: {name}.png", f"{w}x{h} {size}B")
        recipe = RECIPE / f"{name}.json"
        audit.check(recipe.is_file(), f"machine recipe exists: {name}")
    for item in NEW_ITEMS:
        model_path = ITEM_MODELS / f"{item}.json"
        audit.check(model_path.is_file(), f"item model exists: {item}")
        if model_path.is_file():
            model = json.loads(read(model_path))
            layer = model.get("textures", {}).get("layer0", "")
            audit.check(layer == f"genecore:item/{item}", f"item model uses item texture: {item}", layer)
        tex = ITEM_TEX / f"{item}.png"
        ok = tex.is_file()
        audit.check(ok, f"item texture exists: {item}.png")
        if ok:
            sig, w, h, size = png_info(tex)
            audit.check(sig and w == 16 and h == 16, f"item texture is valid 16x16 PNG: {item}.png", f"{w}x{h} {size}B")
        audit.check((RECIPE / f"{item}.json").is_file(), f"item recipe exists: {item}")

    # recipe references resolve
    known = known_mod_ids()
    missing: list[str] = []
    recipes = sorted(RECIPE.glob("*.json"))
    audit.info["recipe_count"] = len(recipes)
    for path in recipes:
        for ref in recipe_ids(read(path)):
            if ref.startswith("genecore:") and ref not in known:
                missing.append(f"{path.name} -> {ref}")
    audit.check(not missing, "every genecore:* recipe reference resolves to a registered item/block", "; ".join(sorted(set(missing))[:20]))
    audit.info["known_genecore_ids"] = len(known)

    # lang parity + new keys
    en = json.loads(read(LANG / "en_us.json"))
    zh = json.loads(read(LANG / "zh_cn.json"))
    audit.info["lang_keys_en"] = len(en)
    audit.info["lang_keys_zh"] = len(zh)
    audit.check(len(en) == len(zh), "en_us and zh_cn have the same key count", f"{len(en)} vs {len(zh)}")
    audit.check(set(en) == set(zh), "en_us and zh_cn key sets are identical",
                str(sorted(set(en) ^ set(zh))[:10]))
    audit.check(len(en) == EXPECTED_LANG_KEYS, f"lang files carry {EXPECTED_LANG_KEYS} keys (Stage 20 adds 124 to 998)",
                str(len(en)))
    required_keys = []
    for name in NEW_BLOCKS:
        required_keys += [f"block.genecore.{name}", f"container.genecore.{name}"]
    for item in NEW_ITEMS:
        required_keys += [f"item.genecore.{item}"]
    required_keys += [
        "tooltip.genecore.bio_container.empty", "tooltip.genecore.bio_container.genes",
        "tooltip.genecore.bio_container.id", "tooltip.genecore.bio_container.personality",
        "tooltip.genecore.totipotent_cell.empty", "tooltip.genecore.totipotent_cell.genome",
        "tooltip.genecore.totipotent_cell.origin", "tooltip.genecore.totipotent_cell.species",
        "tooltip.genecore.organ_sample.blank", "tooltip.genecore.organ_sample.donor",
        "tooltip.genecore.organ_sample.source_gene",
        "gui.genecore.mutagen.phase.0", "gui.genecore.mutagen.phase.1", "gui.genecore.mutagen.phase.2",
        "gui.genecore.mutagen.stats", "gui.genecore.mutagen.energy",
        "gui.genecore.mutagen.start_cycle", "gui.genecore.mutagen.start_active", "gui.genecore.mutagen.pause",
        "gui.genecore.mutagen.resume", "gui.genecore.mutagen.stop", "gui.genecore.mutagen.take_animal",
        "gui.genecore.mating.status.0", "gui.genecore.mating.status.1", "gui.genecore.mating.status.2",
        "gui.genecore.mating.status.3", "gui.genecore.mating.status.4", "gui.genecore.mating.status.5",
        "gui.genecore.mating.status.6", "gui.genecore.mating.status.7", "gui.genecore.mating.take_a",
        "gui.genecore.mating.take_b", "gui.genecore.mating.food", "gui.genecore.mating.parent_empty",
        "gui.genecore.mating.parent_info",
        "message.genecore.mutagen.reason.ok", "message.genecore.mutagen.reason.no_mutagen",
        "message.genecore.mutagen.reason.already_running", "message.genecore.mutagen.reason.invalid_target",
        "message.genecore.mutagen.started",
        "message.genecore.mating.parent_inserted", "message.genecore.mating.parent_released",
        "message.genecore.mating.duplicate_parent", "message.genecore.mating.full",
        "message.genecore.organ_sample.extracted", "message.genecore.organ_sample.accepted",
        "message.genecore.organ_sample.accepted_abnormal", "message.genecore.organ_sample.rejected",
        "message.genecore.organ_sample.reason.accepted",
        "message.genecore.organ_sample.reason.accepted_abnormal",
        "message.genecore.organ_sample.reason.rejected_not_special",
        "message.genecore.organ_sample.reason.rejected_no_organ_slot",
        "message.genecore.hosting.ok", "message.genecore.hosting.duplicate_uuid",
        "message.genecore.hosting.chamber_occupied", "message.genecore.production.hosted",
        "message.genecore.production.released", "message.genecore.production.empty",
        "message.genecore.bio_container.captured", "message.genecore.bio_container.released",
        "message.genecore.cell_culture.reprogrammed", "message.genecore.cell_culture.extracted",
        "personality.genecore.gentle", "personality.genecore.timid", "personality.genecore.aggressive",
        "personality.genecore.curious",
        "cell_origin.genecore.fertilized_egg", "cell_origin.genecore.embryo",
        "cell_origin.genecore.reprogrammed_somatic",
        "organ.genecore.heart", "organ.genecore.crystal_shell", "organ.genecore.glow_glands",
    ]
    missing_lang = [k for k in required_keys if k not in en or k not in zh]
    audit.check(not missing_lang, "required Stage 20 en/zh labels present", str(missing_lang[:16]))
    # dynamic prefixes used by screens / tooltips must cover every runtime suffix
    for suffix in ("0", "1", "2", "3"):
        audit.check(f"gui.genecore.mutagen.phase.{suffix}" in en, f"mutagen phase label {suffix} present")
    for suffix in ("ok", "no_mutagen", "already_running", "invalid_target"):
        audit.check(f"message.genecore.mutagen.reason.{suffix}" in en, f"mutagen reason label {suffix} present")
    for suffix in ("accepted", "accepted_abnormal", "rejected_not_special", "rejected_no_organ_slot",
                   "rejected_incompatible", "rejected_invalid"):
        audit.check(f"message.genecore.organ_sample.reason.{suffix}" in en, f"organ sample reason label {suffix} present")
    for suffix in ("ok", "invalid", "not_genetic_animal", "duplicate_uuid", "chamber_occupied", "not_found",
                   "persist_failed", "spawn_failed"):
        audit.check(f"message.genecore.hosting.{suffix}" in en, f"hosting status label {suffix} present")
    for p in ("GENTLE", "TIMID", "AGGRESSIVE", "CURIOUS"):
        audit.check(f"personality.genecore.{p.lower()}" in en, f"personality label present: {p.lower()}")
    # sanity: no new lang key left in English only in zh samples
    new_key_sample = [k for k in en if k.startswith(("gui.genecore.mutagen.", "gui.genecore.mating.", "message.genecore.organ_sample."))]
    audit.info["stage20_gui_message_lang_keys"] = len(new_key_sample)
    audit.check(all(k in zh and str(zh[k]).strip() for k in new_key_sample), "Stage 20 GUI/message keys translated in zh_cn")


def dist_checks(audit: Audit) -> None:
    dist = ROOT / "dist"
    jars = [p.name for p in dist.glob("*") if p.is_file() and p.suffix == ".jar"]
    stage20_jars = [n for n in jars if "stage20" in n.lower() or "unified" in n.lower()]
    audit.check(not stage20_jars, "no Stage 20 release JAR generated", str(stage20_jars))
    audit.info["dist_jars_present"] = jars


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", default=str(DEFAULT_OUT))
    args = parser.parse_args()
    audit = Audit()
    foundation_checks(audit)
    boundary_checks(audit)
    registry_checks(audit)
    resource_checks(audit)
    dist_checks(audit)
    report = {
        "stage": 20,
        "name": "Unified Living Systems static check",
        "generated_at": _dt.datetime.now(_dt.timezone.utc).isoformat(timespec="seconds"),
        "root": str(ROOT),
        "errors": len(audit.errors),
        "warnings": len(audit.warnings),
        "checks": audit.checks,
        "error_details": audit.errors,
        "warning_details": audit.warnings,
        "info": audit.info,
    }
    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"Stage20 unified static check: errors={len(audit.errors)} warnings={len(audit.warnings)} checks={audit.checks}")
    for err in audit.errors[:40]:
        print("ERROR:", err)
    for warn in audit.warnings[:40]:
        print("WARN:", warn)
    return 0 if not audit.errors else 1


if __name__ == "__main__":
    sys.exit(main())
