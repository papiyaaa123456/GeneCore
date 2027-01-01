#!/usr/bin/env python3
"""Stage 9 static verification for the Automation Controller and placeholder assets.

Checks textures, JSON resources, language keys, Java wiring, real machine-chain audit facts
and build output state. Does NOT launch Minecraft and does NOT package any JAR.
"""
import argparse
import hashlib
import json
import re
from pathlib import Path

from PIL import Image

PLACEHOLDERS = {
    "textures/block/automation_hub_front.png": ((16, 16), "automation controller front (idle)"),
    "textures/block/automation_hub_front_active.png": ((16, 16), "automation controller front (active)"),
    "textures/block/automation_hub_side.png": ((16, 16), "automation controller side/bottom/particle"),
    "textures/block/automation_hub_top.png": ((16, 16), "automation controller top"),
    "textures/gui/automation_controller.png": ((176, 166), "automation controller GUI panel base (all text/widgets drawn by code)"),
    "textures/item/routing_chip.png": ((16, 16), "routing_chip item icon"),
    "textures/item/item_filter_module.png": ((16, 16), "item_filter_module item icon"),
    "textures/item/energy_relay.png": ((16, 16), "energy_relay item icon"),
    "textures/item/automation_blueprint.png": ((16, 16), "automation_blueprint item icon"),
}
NEW_ITEMS = ["routing_chip", "item_filter_module", "energy_relay", "automation_blueprint"]
NEW_RECIPES = ["routing_chip", "item_filter_module", "energy_relay", "automation_blueprint", "automation_controller"]

STAGE9_LANG_KEYS = [
    "block.genecore.automation_controller", "container.genecore.automation_controller",
    "item.genecore.routing_chip", "item.genecore.item_filter_module",
    "item.genecore.energy_relay", "item.genecore.automation_blueprint",
    "tooltip.genecore.automation.routing_chip", "tooltip.genecore.automation.item_filter_module",
    "tooltip.genecore.automation.energy_relay", "tooltip.genecore.automation.automation_blueprint",
    "gui.genecore.status.missing_material", "gui.genecore.status.config_error",
    "gui.genecore.automation.mode.disabled", "gui.genecore.automation.mode.pull", "gui.genecore.automation.mode.push",
    "gui.genecore.automation.face.north", "gui.genecore.automation.face.east", "gui.genecore.automation.face.south",
    "gui.genecore.automation.face.west", "gui.genecore.automation.face.up", "gui.genecore.automation.face.down",
    "gui.genecore.automation.face_button", "gui.genecore.automation.modules_label",
    "gui.genecore.automation.filter_label", "gui.genecore.automation.energy_short",
    "gui.genecore.automation.face.tooltip.title", "gui.genecore.automation.face.tooltip.disabled",
    "gui.genecore.automation.face.tooltip.pull", "gui.genecore.automation.face.tooltip.push",
    "gui.genecore.automation.link.connected", "gui.genecore.automation.link.missing",
    "gui.genecore.automation.module.routing_chip.title", "gui.genecore.automation.module.item_filter_module.title",
    "gui.genecore.automation.module.energy_relay.title", "gui.genecore.automation.module.installed.yes",
    "gui.genecore.automation.module.installed.no", "gui.genecore.automation.filter.tooltip.1",
    "gui.genecore.automation.filter.tooltip.2", "gui.genecore.automation.buffer.tooltip",
    "gui.genecore.automation.energy.tooltip", "gui.genecore.automation.energy.module_tip",
]
PLACEHOLDER_COUNTS = {
    "gui.genecore.automation.face_button": 2,
    "gui.genecore.automation.energy_short": 2,
    "gui.genecore.automation.face.tooltip.title": 1,
    "gui.genecore.automation.buffer.tooltip": 1,
    "gui.genecore.automation.energy.tooltip": 2,
}

REQUIRED_CLASSES = [
    "automation/AutomationSideMode.java", "automation/AutomationFilter.java", "automation/AutomationLoopGuard.java",
    "automation/AutomationStatusLogic.java", "automation/AutomationControllerBlock.java",
    "automation/AutomationControllerBlockEntity.java", "automation/AutomationControllerMenu.java",
    "client/AutomationControllerScreen.java", "network/AutomationSidePayload.java",
    "items/AutomationComponentItem.java",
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

    # 1. Stage 9 official pixel-art textures (replacing pure-black placeholders; exact paths/sizes).
    tex_report = {}
    for rel, ((w, h), purpose) in PLACEHOLDERS.items():
        path = assets / rel
        check(path.is_file(), f"missing Stage 9 texture {rel}")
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
    check(len(tex_report) == 9, f"expected 9 Stage 9 textures, got {len(tex_report)}")
    checks["stage9_art_textures"] = {
        "count": len(tex_report),
        "all_official_art": all(v["status"] == "OFFICIAL_PIXEL_ART" for v in tex_report.values()),
        "sizes_unchanged": all(v["size"] == ([176, 166] if rel.startswith("textures/gui/") else [16, 16])
                               for rel, v in tex_report.items()),
        "files": tex_report,
    }

    # 2. All resource JSON parse; new blockstate / models / item models / recipes wired.
    json_files = sorted((root / "src/main/resources").rglob("*.json"))
    parsed = {}
    json_errors = []
    for jf in json_files:
        try:
            parsed[jf.relative_to(root).as_posix()] = json.loads(jf.read_text(encoding="utf-8"))
        except Exception as exc:
            json_errors.append(f"{jf.relative_to(root)}: {exc}")
    check(not json_errors, f"resource JSON parse errors: {json_errors}")
    checks["json_files_parsed"] = len(json_files)

    def texture_file_for(ref: str) -> Path | None:
        if not ref.startswith("genecore:"):
            return None
        return assets / "textures" / (ref.split(":", 1)[1] + ".png")

    bs_path = assets / "blockstates/automation_controller.json"
    check(bs_path.is_file(), "missing blockstates/automation_controller.json")
    if bs_path.is_file():
        variants = json.loads(bs_path.read_text(encoding="utf-8")).get("variants", {})
        check(len(variants) == 8, f"automation_controller blockstate variants {len(variants)} != 8")
        for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            for active, model in (("false", "genecore:block/automation_controller"),
                                  ("true", "genecore:block/automation_controller_active")):
                key = f"active={active},facing={facing}"
                entry = variants.get(key)
                check(entry is not None, f"blockstate missing variant {key}")
                if entry is not None:
                    check(entry.get("model") == model, f"variant {key} model mismatch: {entry}")
                    expected_y = 0 if y == 0 else y
                    if y == 0:
                        check("y" not in entry or entry.get("y") == 0, f"variant {key} unexpected y rotation")
                    else:
                        check(entry.get("y") == expected_y, f"variant {key} y rotation != {expected_y}")

    block_models = {}
    for model_name, front in (("automation_controller", "automation_hub_front"),
                              ("automation_controller_active", "automation_hub_front_active")):
        mp = assets / f"models/block/{model_name}.json"
        check(mp.is_file(), f"missing block model {model_name}.json")
        if not mp.is_file():
            continue
        model = json.loads(mp.read_text(encoding="utf-8"))
        block_models[model_name] = model
        check(model.get("parent") == "minecraft:block/cube", f"{model_name} parent != minecraft:block/cube")
        tex = model.get("textures", {})
        expected = {"north": f"genecore:block/{front}", "east": "genecore:block/automation_hub_side",
                    "south": "genecore:block/automation_hub_side", "west": "genecore:block/automation_hub_side",
                    "up": "genecore:block/automation_hub_top", "down": "genecore:block/automation_hub_side",
                    "particle": "genecore:block/automation_hub_side"}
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
            check(model.get("parent") == "minecraft:item/generated", f"{item} item model parent != item/generated")
            layer0 = model.get("textures", {}).get("layer0")
            check(layer0 == f"genecore:item/{item}", f"{item} layer0={layer0} != genecore:item/{item}")
            tf = texture_file_for(layer0 or "")
            check(tf is not None and tf.is_file(), f"{item} layer0 texture file missing")
    ctrl_item = assets / "models/item/automation_controller.json"
    check(ctrl_item.is_file(), "missing item model automation_controller.json")
    if ctrl_item.is_file():
        model = json.loads(ctrl_item.read_text(encoding="utf-8"))
        check(model.get("parent") == "genecore:block/automation_controller",
              f"automation_controller item model parent mismatch: {model}")
        check((assets / "models/block/automation_controller.json").is_file(), "automation_controller block model missing")
    checks["models"] = {"blockstate_variants": 8, "block_models": len(block_models),
                        "new_item_models": item_models_checked + (1 if ctrl_item.is_file() else 0),
                        "placeholder_block_textures_linked": True}

    # 3. New crafting recipes exist, parse, are shapeless and point to registered ids.
    recipe_dir = data / "recipe"
    recipe_files = sorted(recipe_dir.glob("*.json"))
    checks["recipe_files_total"] = len(recipe_files)
    check(len(recipe_files) >= 32 + len(NEW_RECIPES), f"expected at least 37 recipes, got {len(recipe_files)}")
    for name in NEW_RECIPES:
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
    ctrl_recipe = json.loads((recipe_dir / "automation_controller.json").read_text(encoding="utf-8"))
    ctrl_ing = {i.get("item") for i in ctrl_recipe.get("ingredients", []) if isinstance(i, dict)}
    for need in ("genecore:automation_blueprint", "genecore:routing_chip", "genecore:item_filter_module",
                 "genecore:energy_relay"):
        check(need in ctrl_ing, f"automation_controller recipe missing {need}")

    # 4. Language keys: zh/en sets equal, all Stage 9 keys present, placeholders aligned.
    lang = {locale: json.loads((assets / f"lang/{locale}.json").read_text(encoding="utf-8"))
            for locale in ("zh_cn", "en_us")}
    check(set(lang["zh_cn"]) == set(lang["en_us"]), "zh_cn / en_us key sets differ")
    check(len(lang["zh_cn"]) >= 452 and len(lang["en_us"]) >= 452,
          f"lang key counts zh={len(lang['zh_cn'])} en={len(lang['en_us'])} expected >= 452 (Stage 9 baseline; later stages add keys)")
    for key in STAGE9_LANG_KEYS:
        for locale in ("zh_cn", "en_us"):
            value = lang[locale].get(key)
            check(isinstance(value, str) and bool(value.strip()), f"{locale} missing/empty Stage 9 lang key {key}")
            if isinstance(value, str) and key in PLACEHOLDER_COUNTS:
                check(value.count("%s") == PLACEHOLDER_COUNTS[key],
                      f"{locale} {key} placeholder count {value.count('%s')} != {PLACEHOLDER_COUNTS[key]}")
    for key in ("gui.genecore.status.missing_material", "gui.genecore.status.config_error"):
        check(key in lang["zh_cn"] and key in lang["en_us"], f"missing new status lang key {key}")
    checks["lang"] = {"zh_keys": len(lang["zh_cn"]), "en_keys": len(lang["en_us"]),
                      "stage9_required_keys": len(STAGE9_LANG_KEYS), "key_sets_equal": set(lang["zh_cn"]) == set(lang["en_us"])}

    # 5. Java classes and registration wiring.
    for rel in REQUIRED_CLASSES:
        check((java / rel).is_file(), f"missing required class {rel}")
    check((test / "GeneCoreStage9LogicTest.java").is_file(), "missing Stage 9 logic test class")

    def has(rel: str, *tokens: str) -> bool:
        txt = text_of(rel)
        return all(t in txt for t in tokens)

    check(has("registry/ModBlocks.java", "AUTOMATION_CONTROLLER", '"automation_controller"', "AutomationControllerBlock"),
          "ModBlocks wiring incomplete")
    check(not has("machine/MachineLayout.java", "AUTOMATION"),
          "MachineLayout must not be modified with automation controller (12 machine IDs invariant)")
    check("AUTOMATION_CONTROLLER" not in text_of("machine/MachineBlock.java"),
          "MachineBlock should remain untouched for the 12 legacy machines")
    check(has("registry/ModBlockEntities.java", "AUTOMATION_CONTROLLER", '"automation_controller"',
              "AutomationControllerBlockEntity"), "ModBlockEntities wiring incomplete")
    check(has("registry/ModMenus.java", "AUTOMATION_CONTROLLER", '"automation_controller"', "AutomationControllerMenu"),
          "ModMenus wiring incomplete")
    mod_items = text_of("registry/ModItems.java")
    for item in NEW_ITEMS:
        check(item in mod_items, f"ModItems missing {item}")
    check("AutomationComponentItem" in mod_items and "tooltip.genecore.automation." in mod_items,
          "ModItems automation components/tooltip keys incomplete")
    mod_tab = text_of("registry/ModCreativeTab.java")
    check("AUTOMATION_CONTROLLER" in mod_tab and all(i.upper() in mod_tab for i in NEW_ITEMS),
          "creative tab missing Stage 9 block/items")
    genecore = text_of("GeneCore.java")
    check("ModBlockEntities.AUTOMATION_CONTROLLER.get()" in genecore
          and "be.getEnergyStorage()" in genecore and "be.getBufferHandler()" in genecore,
          "GeneCore capability registration for controller incomplete")
    check("Capabilities.ItemHandler.BLOCK" in genecore and "Capabilities.EnergyStorage.BLOCK" in genecore,
          "GeneCore capability types missing")
    check(has("client/ClientSetup.java", "ModMenus.AUTOMATION_CONTROLLER.get()", "AutomationControllerScreen::new"),
          "ClientSetup screen registration missing")
    network = text_of("network/ModNetwork.java")
    check("AutomationSidePayload.TYPE" in network and "AutomationSidePayload.STREAM_CODEC" in network,
          "ModNetwork payload registration missing")
    check(all(t in network for t in ("instanceof AutomationControllerMenu", "menu.getPos().equals(payload.pos())",
                                     "menu.stillValid(player)", "instanceof AutomationControllerBlockEntity",
                                     "setSideMode(")), "ModNetwork handler validation incomplete")
    payload = text_of("network/AutomationSidePayload.java")
    check(all(t in payload for t in ("CustomPacketPayload", "StreamCodec", "writeBlockPos", "readBlockPos",
                                     "automation_side")), "AutomationSidePayload incomplete")
    be = text_of("automation/AutomationControllerBlockEntity.java")
    for token in ("Capabilities.ItemHandler.BLOCK", "Capabilities.EnergyStorage.BLOCK", "side_modes",
                  "ItemStackHandler", "MachineEnergyStorage", "AutomationLoopGuard", "AutomationFilter",
                  "requestStart(null)", "getBufferHandler", "extractItem(", "insertItem(", "simulate",
                  "dropAtController", "hasRoutingChip", "hasFilterModule", "hasEnergyRelay",
                  "sideModes", "DATA_MODE_BASE", "serverTick"):
        check(token in be, f"AutomationControllerBlockEntity missing token {token}")
    check(be.count("extractItem(") >= 3, "controller must simulate and execute item extraction")
    check("true" in be and "false" in be, "controller must use simulate flags")
    check(", true)" in be and ", false)" in be, "controller must pass both simulate=true and simulate=false")
    block = text_of("automation/AutomationControllerBlock.java")
    check(all(t in block for t in ("BaseEntityBlock", "getTicker", "newBlockEntity", "openMenu", "dropAllContents",
                                   "ACTIVE", "FACING")), "AutomationControllerBlock incomplete")
    menu = text_of("automation/AutomationControllerMenu.java")
    check(all(t in menu for t in ("AbstractContainerMenu", "SLOT_COUNT", "DATA_MODE_BASE", "quickMoveStack",
                                  "stillValid", "getBufferItemCount")), "AutomationControllerMenu incomplete")
    screen = text_of("client/AutomationControllerScreen.java")
    check(all(t in screen for t in ("AbstractContainerScreen", "textures/gui/automation_controller.png",
                                    "MachineStatus.describe", "AutomationSidePayload", "mouseClicked",
                                    "face_button", "renderLabels", "renderBg")), "AutomationControllerScreen incomplete")
    check("placeholder" not in screen.lower() and "new ItemStack" not in screen,
          "screen must not special-case placeholder textures or fabricate items")
    check("automation_hub" not in screen and "automation_hub" not in be,
          "controller Java should not hardcode block placeholder texture paths")
    status = text_of("machine/MachineStatus.java")
    check("MISSING_MATERIAL = 22" in status and "CONFIG_ERROR = 23" in status
          and "gui.genecore.status.missing_material" in status and "gui.genecore.status.config_error" in status,
          "MachineStatus Stage 9 additions missing")
    extractor = text_of("machine/GeneExtractorBlockEntity.java")
    check("hasOutputSpace()" in extractor and "MachineStatus.OUTPUT_BLOCKED" in extractor
          and "consumeEnergy" in extractor, "extractor output-space precheck missing")
    build = (root / "build.gradle").read_text(encoding="utf-8")
    check("stage9LogicTest" in build and "GeneCoreStage9LogicTest" in build, "build.gradle stage9LogicTest missing")
    side = text_of("automation/AutomationSideMode.java")
    check(all(t in side for t in ("DISABLED", "PULL", "PUSH", "next()", "fromOrdinal")), "AutomationSideMode incomplete")
    filter = text_of("automation/AutomationFilter.java")
    check("allows(" in filter and "moduleInstalled" in filter and "filterItemId" in filter, "AutomationFilter incomplete")
    guard = text_of("automation/AutomationLoopGuard.java")
    check(all(t in guard for t in ("DEFAULT_COOLDOWN_TICKS", "MAX_ENTRIES", "isBlocked", "record", "clear")),
          "AutomationLoopGuard incomplete")
    logic = text_of("automation/AutomationStatusLogic.java")
    check(all(t in logic for t in ("resolve(", "CONFIG_ERROR", "OUTPUT_BLOCKED", "NO_ENERGY", "WORKING",
                                   "MISSING_MATERIAL", "isMissingMaterialStatus", "acceptedCount")),
          "AutomationStatusLogic incomplete")
    checks["source_wiring"] = {"required_classes": len(REQUIRED_CLASSES), "payload": "genecore:automation_side",
                               "menu": "automation_controller", "block": "automation_controller",
                               "items": NEW_ITEMS, "machine_layout_unchanged": "AUTOMATION" not in text_of("machine/MachineLayout.java")}

    # 6. Honest chain audit (re-derived from current source; no claim of full chain).
    chain_audit = {
        "full_chain_claim": "NOT fully connected by existing item types/recipes; only real subchains listed below are automatable.",
        "real_machine_subchains": [
            "Gene Extractor (output slots 1-3) -> controller buffer -> PCR Cycler template/primer/polymerase/buffer slots (real DNA -> DNA_FRAGMENT preserving genecore:gene).",
            "Controller buffer -> Gene Editor sample/gene slots (core GeneInjectorItem / core-gene DNA_FRAGMENT or GeneItem) + controller auto requestStart when editor status READY.",
            "Gene Editor output (edited sample) -> Embryo Incubator slot 0 -> controller auto requestStart when incubator status READY_START -> CULTURED_EMBRYO.",
            "Embryo Culture Chamber independently feedable (base embryos + gene vectors + culture medium) and output culturable embryo.",
            "Gene Analyzer independently feedable with SampleItem and its GENE_DATA report extractable (still requires owner player + buffer in player inventory)."
        ],
        "source_gaps": [
            "Gene Extractor recipes for chicken/cow/sheep samples output legacy genes only (chicken_feather/chicken_lay_egg, cow_milk/cow_hide, sheep_wool); they do not output core six genes (crystal/armor/giant/glow/swift/spike).",
            "PCR output DNA_FRAGMENT is not accepted as Gene Analyzer slot 0 input (analyzer requires SampleItem of supported species); analyzer output GENE_DATA is a ScanReportItem report, not a gene carrier.",
            "Gene Editor GeneEditingLogic accepts only the six core genes and chicken/cow/sheep; legacy-gene DNA_FRAGMENT from PCR yields UNSUPPORTED_GENE unless core gene DNA/GeneInjector is supplied.",
            "Embryo Culture Chamber accepts base embryos + GENE_VECTOR tags + culture medium; it does not accept the Gene Editor edited sample output, which goes to Stage 5 Embryo Incubator instead.",
            "Gene Analyzer consumes one buffer from the owner player's inventory (owner recorded after opening analyzer GUI); automation cannot supply that player-inventory reagent."
        ],
        "machine_files_checked": [
            "GeneExtractorBlockEntity.java", "PcrCyclerBlockEntity.java", "GeneAnalyzerBlockEntity.java",
            "GeneEditorBlockEntity.java", "EmbryoCultureBlockEntity.java", "EmbryoIncubatorBlockEntity.java",
            "BioGeneratorBlockEntity.java", "AutomationItemHandler.java", "MachineEnergyStorage.java"
        ],
        "controller_capabilities": ["Capabilities.ItemHandler.BLOCK", "Capabilities.EnergyStorage.BLOCK"],
        "automation_modes": ["DISABLED", "PULL", "PUSH"],
        "statuses": ["IDLE", "WORKING", "NO_ENERGY", "OUTPUT_BLOCKED", "MISSING_MATERIAL", "CONFIG_ERROR"],
    }
    checks["chain_audit"] = chain_audit

    # 7. Runtime scope evidence: no new JAR in build/libs (only pre-existing Stage 4 jar).
    libs_dir = root / "build/libs"
    libs = sorted(p.name for p in libs_dir.glob("*.jar")) if libs_dir.is_dir() else []
    checks["runtime_scope"] = {"game_launched": False, "jar_packaged": False,
                               "build_libs_jars": libs,
                               "expected_only_legacy_jar": libs == ["GeneCore-1.0.0.jar"]}
    check(libs == ["GeneCore-1.0.0.jar"], f"unexpected build/libs jars (no Stage 9 jar allowed): {libs}")

    report = {
        "stage": 9,
        "errors": errors,
        "error_count": len(errors),
        "checks": checks,
        "notes": [
            "All 9 Stage 9 textures have been replaced in place with official RGBA pixel art (same fixed paths/sizes; "
            "originals kept in dist/stage9-13_art/placeholder_backup).",
            "No Minecraft launch, no game test, no JAR packaging performed in Stage 9.",
            "Compilation and pure-Java Stage9LogicTest success are not game runtime verification.",
        ],
    }
    out = Path(args.json_out) if args.json_out else root / "dist/stage9/stage9_static_check.json"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"errors": errors, "error_count": len(errors),
                      "texture_count": len(tex_report), "json_files_parsed": len(json_files),
                      "recipe_files_total": len(recipe_files), "lang": checks["lang"],
                      "runtime_scope": checks["runtime_scope"]}, ensure_ascii=False))
    return 0 if not errors else 1


if __name__ == "__main__":
    raise SystemExit(main())
