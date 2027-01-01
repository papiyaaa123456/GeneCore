#!/usr/bin/env python3
"""Stage 4 static verification for the Gene Editor (no Minecraft launch required)."""
import argparse
import hashlib
import json
import sys
import zipfile
from pathlib import Path

from PIL import Image


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest().upper()


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--input", required=True, help="extracted GeneCore_Stage4_Gene_Editing directory")
    ap.add_argument("--jar", default=None)
    ap.add_argument("--json-out", default=None)
    args = ap.parse_args()

    root = Path(args.root).resolve()
    src = Path(args.input).resolve()
    res = root / "src/main/resources"
    assets = res / "assets/genecore"
    java = root / "src/main/java/com/genecore"
    jar_path = Path(args.jar).resolve() if args.jar else root / "build/libs/GeneCore-1.0.0.jar"
    errors = []
    checks = {}

    def check(ok: bool, msg: str) -> None:
        if not ok:
            errors.append(msg)

    # ---- 1. supplied textures copied exactly, dimensions / alpha ----
    texture_map = {
        "block/gene_editor_front.png": (16, 16),
        "block/gene_editor_front_active.png": (16, 16),
        "block/gene_editor_side.png": (16, 16),
        "block/gene_editor_top.png": (16, 16),
        "gui/gene_editor.png": (176, 166),
    }
    tex_report = {}
    for rel, expected_size in texture_map.items():
        src_p = src / "assets/genecore/textures" / rel
        dst_p = assets / "textures" / rel
        check(src_p.is_file(), f"missing input texture {rel}")
        check(dst_p.is_file(), f"missing resource texture {rel}")
        if not (src_p.is_file() and dst_p.is_file()):
            continue
        same = sha256(src_p) == sha256(dst_p)
        check(same, f"texture {rel} differs from supplied stage4 input")
        im = Image.open(dst_p).convert("RGBA")
        px = list(im.getdata())
        opaque = sum(1 for *_rest, a in px if a == 255)
        partial = sum(1 for *_rest, a in px if 0 < a < 255)
        transparent = sum(1 for *_rest, a in px if a == 0)
        magenta = sum(1 for r, g, b, a in px if a > 0 and r >= 250 and g <= 5 and b >= 250)
        check(im.size == expected_size, f"{rel} size {im.size} != {expected_size}")
        check(magenta == 0, f"{rel} contains magenta error pixels")
        check(partial == 0 and transparent == 0, f"{rel} has unexpected transparency")
        tex_report[rel] = {"size": list(im.size), "opaque": opaque, "partial": partial,
                           "transparent": transparent, "magenta": magenta, "sha256_matches_input": same}
    active = assets / "textures/block/gene_editor_front_active.png"
    inactive = assets / "textures/block/gene_editor_front.png"
    check(active.is_file() and inactive.is_file() and sha256(active) != sha256(inactive),
          "active and idle front textures must differ")
    checks["textures"] = tex_report

    # ---- 2. JSON models / blockstate / lang ----
    bs_path = assets / "blockstates/gene_editor.json"
    bs = json.loads(bs_path.read_text(encoding="utf-8"))
    variants = bs.get("variants", {})
    check(len(variants) == 8, f"gene_editor blockstate expected 8 variants, got {len(variants)}")
    for facing in ("north", "east", "south", "west"):
        for active_flag, model in (("false", "genecore:block/gene_editor"), ("true", "genecore:block/gene_editor_active")):
            key = f"active={active_flag},facing={facing}"
            check(key in variants and variants[key].get("model") == model, f"blockstate variant {key} missing/wrong")
    model_tex = {}
    for model_name in ("gene_editor", "gene_editor_active"):
        mp = assets / f"models/block/{model_name}.json"
        model = json.loads(mp.read_text(encoding="utf-8"))
        textures = model.get("textures", {})
        for face in ("north", "east", "south", "west", "up", "down", "particle"):
            check(face in textures, f"{model_name} missing texture face {face}")
        for face, ref in textures.items():
            if not ref.startswith("genecore:"):
                check(False, f"{model_name} face {face} non-genecore ref {ref}")
                continue
            np = assets / "textures" / (ref.split(":", 1)[1] + ".png")
            check(np.is_file(), f"{model_name} face {face} missing texture {ref}")
        model_tex[model_name] = textures
    item_model = json.loads((assets / "models/item/gene_editor.json").read_text(encoding="utf-8"))
    check(item_model.get("parent") == "genecore:block/gene_editor", "item/gene_editor.json parent wrong")
    checks["models"] = {"blockstate_variants": len(variants), "model_textures": model_tex}

    lang = {}
    for locale in ("zh_cn", "en_us"):
        lp = assets / f"lang/{locale}.json"
        data = json.loads(lp.read_text(encoding="utf-8"))
        lang[locale] = data
    check(set(lang["zh_cn"]) == set(lang["en_us"]), "zh_cn / en_us key sets differ")
    required_lang = [
        "block.genecore.gene_editor", "container.genecore.gene_editor",
        "container.genecore.gene_editor.inventory",
        "gui.genecore.status.ready", "gui.genecore.status.unsupported_sample",
        "gui.genecore.status.unknown_gene", "gui.genecore.status.unsupported_gene",
        "gui.genecore.status.duplicate_gene", "gui.genecore.status.gene_not_present",
        "gui.genecore.gene_editor.mode.add", "gui.genecore.gene_editor.mode.remove",
        "gui.genecore.gene_editor.edit.tooltip", "gui.genecore.gene_editor.energy",
        "gui.genecore.gene_editor.energy.tooltip", "gui.genecore.gene_editor.progress",
        "message.genecore.gene_editor.started", "message.genecore.gene_editor.complete",
        "message.genecore.gene_editor.busy", "message.genecore.gene_editor.mode_locked",
        "message.genecore.gene_editor.failed",
        "tooltip.genecore.sample.genes", "tooltip.genecore.sample.edited", "tooltip.genecore.sample.hint",
    ]
    for locale in ("zh_cn", "en_us"):
        for key in required_lang:
            check(key in lang[locale] and bool(str(lang[locale][key]).strip()),
                  f"{locale} missing/empty lang key {key}")
    # Every MachineStatus key must have a translation.
    status_src = (java / "machine/MachineStatus.java").read_text(encoding="utf-8")
    import re
    m = re.search(r"String\[\] KEYS = \{(.*?)\};", status_src, re.S)
    keys = re.findall(r'"([a-z_]+)"', m.group(1)) if m else []
    check(len(keys) >= 17, f"MachineStatus KEYS unexpectedly short: {keys}")
    for key in keys:
        for locale in ("zh_cn", "en_us"):
            check(f"gui.genecore.status.{key}" in lang[locale], f"{locale} missing status key {key}")
    checks["lang"] = {"zh_keys": len(lang["zh_cn"]), "en_keys": len(lang["en_us"]), "status_keys": len(keys)}

    # ---- 3. source wiring ----
    def has(rel: str, *needles: str) -> None:
        p = java / rel
        check(p.is_file(), f"missing java source {rel}")
        if not p.is_file():
            return
        text = p.read_text(encoding="utf-8")
        for n in needles:
            check(n in text, f"{rel} missing required symbol/text: {n}")

    has("registry/ModBlocks.java", 'GENE_EDITOR = machine("gene_editor")')
    has("registry/ModBlockEntities.java", 'register("gene_editor"', 'GeneEditorBlockEntity::new', 'ModBlocks.GENE_EDITOR.get()')
    has("machine/MachineBlock.java", 'this == ModBlocks.GENE_EDITOR.get()', 'new GeneEditorBlockEntity(pos, state)')
    has("registry/ModMenus.java", 'GENE_EDITOR = registerEditor("gene_editor")', 'new GeneEditorMenu(ref[0].get(), id, inv, buf.readBlockPos())')
    has("registry/ModCreativeTab.java", 'output.accept(ModBlocks.GENE_EDITOR.get());')
    has("GeneCore.java", 'Capabilities.EnergyStorage.BLOCK, ModBlockEntities.GENE_EDITOR.get()',
        'Capabilities.ItemHandler.BLOCK, ModBlockEntities.GENE_EDITOR.get()')
    has("client/ClientSetup.java", 'ModMenus.GENE_EDITOR.get(), GeneEditorScreen::new')
    has("machine/GeneEditorBlockEntity.java",
        'extends AbstractMachineBlockEntity', 'EDIT_TIME = 100', 'EDIT_COST = 1200',
        'GeneEditingLogic.apply(', 'GeneCoreStacks.editedSample(', 'SampleItem', 'GeneInjectorItem', 'GeneItem',
        'requestStart(', 'requestRemoveMode(', 'saveAdditional(', 'remove_mode', 'editing',
        'inventory.extractItem(SLOT_SAMPLE, 1, false)', 'inventory.extractItem(SLOT_GENE, 1, false)',
        'insertOutput(SLOT_RESULT, plan.output())', 'getOwnerPlayer(level)',
        'ItemStack.matches(sample, this.activeSample)', 'ItemStack.matches(gene, this.activeGene)')
    has("machine/GeneEditorMenu.java",
        'extends AbstractContainerMenu', 'slotIndex != GeneEditorBlockEntity.SLOT_RESULT',
        'PLAYER_INV_Y = 180', 'HOTBAR_Y = 238', 'stillValid(')
    has("genecore/GeneEditingLogic.java",
        'public final class GeneEditingLogic', 'DUPLICATE_GENE', 'GENE_NOT_PRESENT', 'CONFLICT',
        'CORE_GENES', 'SUPPORTED_SPECIES', 'UNSUPPORTED_GENE', 'UNKNOWN_GENE')
    has("items/GeneCoreStacks.java", 'rawGenesOf(', 'editedSample(', 'List.copyOf(genes)',
        'DataComponents.RARITY', 'item instanceof SampleItem')
    has("items/SampleItem.java", 'tooltip.genecore.sample.genes', 'tooltip.genecore.sample.edited',
        'GeneCoreStacks.genesOf(stack)', 'GeneCoreStacks.speciesOf(stack)')
    has("client/GeneEditorScreen.java",
        'MachineLayout.GENE_EDITOR.texture()', 'GeneEditorModePayload', 'GeneEditorStartPayload',
        'graphics.fill(x + 15, y + 109, x + 160, y + 117', 'drawModeButtons', 'mouseClicked(',
        'gui.genecore.gene_editor.mode.add', 'gui.genecore.gene_editor.mode.remove')
    has("network/ModNetwork.java", 'GeneEditorModePayload.TYPE', 'GeneEditorStartPayload.TYPE',
        'player.containerMenu instanceof GeneEditorMenu', 'menu.getPos().equals(payload.pos())',
        'menu.stillValid(player)', 'editor.requestRemoveMode(payload.removeMode(), player)', 'editor.requestStart(player)')
    has("machine/MachineLayout.java", 'GENE_EDITOR("gene_editor"', 'Visual.EDITOR')
    has("machine/MachineStatus.java", 'DUPLICATE_GENE = 15', 'GENE_NOT_PRESENT = 16', 'READY = 11')
    has("gametest/GeneCoreGameTests.java", 'stage4_gene_editor_add_remove_and_validation', 'ModBlocks.GENE_EDITOR.get()')
    checks["source_wiring"] = "checked"

    # ---- 4. build files / test harness ----
    build_gradle = (root / "build.gradle").read_text(encoding="utf-8")
    check("stage4LogicTest" in build_gradle and "GeneCoreStage4LogicTest" in build_gradle,
          "build.gradle missing stage4LogicTest task")
    test_src = root / "src/test/java/com/genecore/GeneCoreStage4LogicTest.java"
    check(test_src.is_file() and "STAGE4_LOGIC_TESTS PASSED" in test_src.read_text(encoding="utf-8"),
          "pure-java Stage 4 test missing")
    checks["test_harness"] = {"test_source": str(test_src.relative_to(root)).replace("\\", "/"),
                              "task": "stage4LogicTest"}

    # ---- 5. built JAR structure ----
    jar_report = {}
    if not jar_path.is_file():
        errors.append(f"JAR not found: {jar_path}")
    else:
        with zipfile.ZipFile(jar_path) as z:
            names = set(z.namelist())
            pngs = sorted(n for n in names if n.endswith(".png") and n.startswith("assets/genecore/textures/"))
            counts = {}
            for category in ("block", "item", "gui", "entity"):
                counts[category] = sum(1 for n in pngs if n.startswith(f"assets/genecore/textures/{category}/"))
            check(counts == {"block": 40, "item": 36, "gui": 11, "entity": 17},
                  f"JAR texture counts unexpected: {counts}")
            required_entries = [
                "com/genecore/GeneCore.class",
                "com/genecore/machine/GeneEditorBlockEntity.class",
                "com/genecore/machine/GeneEditorMenu.class",
                "com/genecore/client/GeneEditorScreen.class",
                "com/genecore/network/GeneEditorModePayload.class",
                "com/genecore/network/GeneEditorStartPayload.class",
                "com/genecore/genecore/GeneEditingLogic.class",
                "assets/genecore/blockstates/gene_editor.json",
                "assets/genecore/models/block/gene_editor.json",
                "assets/genecore/models/block/gene_editor_active.json",
                "assets/genecore/models/item/gene_editor.json",
                "assets/genecore/textures/block/gene_editor_front.png",
                "assets/genecore/textures/block/gene_editor_front_active.png",
                "assets/genecore/textures/block/gene_editor_side.png",
                "assets/genecore/textures/block/gene_editor_top.png",
                "assets/genecore/textures/gui/gene_editor.png",
            ]
            for entry in required_entries:
                check(entry in names, f"JAR missing entry {entry}")
            # jar lang must include editor keys
            for locale in ("zh_cn", "en_us"):
                lj = json.loads(z.read(f"assets/genecore/lang/{locale}.json").decode("utf-8"))
                check("block.genecore.gene_editor" in lj and "gui.genecore.status.duplicate_gene" in lj,
                      f"JAR {locale} lang missing editor keys")
            jar_report = {"path": str(jar_path), "entries": len(names), "texture_counts": counts,
                          "total_pngs": len(pngs), "size_bytes": jar_path.stat().st_size,
                          "sha256": sha256(jar_path)}
    checks["jar"] = jar_report

    # ---- 6. optional test log evidence ----
    logic_log = root / "dist/stage4/logs/stage4_logic_test.log"
    if logic_log.is_file():
        text = logic_log.read_text(encoding="utf-8", errors="replace")
        check("STAGE4_LOGIC_TESTS PASSED: 60 checks" in text, "stage4_logic_test.log does not show 60 checks passed")
        checks["logic_test_log"] = "STAGE4_LOGIC_TESTS PASSED: 60 checks"
    checks["runtime_scope"] = {"minecraft_launched": False, "game_tests_run": False,
                               "note": "Stage 4 is static/compile/pure-Java verification only; in-game testing is deferred"}

    report = {"stage": 4, "errors": errors, "checks": checks}
    if args.json_out:
        Path(args.json_out).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"errors": errors, "jar": jar_report, "lang": checks.get("lang")}, ensure_ascii=False, indent=2))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())