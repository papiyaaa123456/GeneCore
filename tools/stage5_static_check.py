#!/usr/bin/env python3
"""Stage 5 static resource/source verification (no Minecraft launch, no JAR packaging required)."""
import argparse
import hashlib
import json
import re
import sys
from pathlib import Path

from PIL import Image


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

    # 1. supplied textures copied exactly + dimensions/alpha
    texture_specs = {
        "block/embryo_incubator_front.png": (16, 16, "opaque"),
        "block/embryo_incubator_front_active.png": (16, 16, "opaque"),
        "block/embryo_incubator_side.png": (16, 16, "opaque"),
        "block/embryo_incubator_top.png": (16, 16, "opaque"),
        "gui/embryo_incubator.png": (176, 166, "opaque"),
        "item/embryo_capsule.png": (16, 16, "allow_transparent"),
    }
    tex_report = {}
    for rel, (ew, eh, mode) in texture_specs.items():
        supplied = src_input / "assets/genecore/textures" / rel
        dst = assets / "textures" / rel
        check(supplied.is_file(), f"missing input texture {rel}")
        check(dst.is_file(), f"missing resource texture {rel}")
        if not (supplied.is_file() and dst.is_file()):
            continue
        same = sha256(supplied) == sha256(dst)
        check(same, f"{rel} differs from supplied Stage 5 texture")
        im = Image.open(dst).convert("RGBA")
        px = list(im.getdata())
        partial = sum(1 for *_r, a in px if 0 < a < 255)
        transparent = sum(1 for *_r, a in px if a == 0)
        magenta = sum(1 for r, g, b, a in px if a > 0 and r >= 250 and g <= 5 and b >= 250)
        check(im.size == (ew, eh), f"{rel} size {im.size} != {(ew, eh)}")
        check(partial == 0, f"{rel} has semi-transparent pixels ({partial})")
        check(magenta == 0, f"{rel} has magenta error pixels ({magenta})")
        if mode == "opaque":
            check(transparent == 0, f"{rel} has unexpected transparent pixels ({transparent})")
        tex_report[rel] = {"size": list(im.size), "partial": partial, "transparent": transparent,
                           "magenta": magenta, "sha256_matches_input": same}
    check(sha256(assets / "textures/block/embryo_incubator_front.png")
          != sha256(assets / "textures/block/embryo_incubator_front_active.png"),
          "idle and active front textures are identical")
    checks["textures"] = tex_report

    # 2. blockstate / models / item model
    bs = json.loads((assets / "blockstates/embryo_incubator.json").read_text(encoding="utf-8"))
    variants = bs.get("variants", {})
    check(len(variants) == 8, f"embryo_incubator blockstate expected 8 variants, got {len(variants)}")
    for facing in ("north", "east", "south", "west"):
        for active_flag, model in (("false", "genecore:block/embryo_incubator"),
                                   ("true", "genecore:block/embryo_incubator_active")):
            key = f"active={active_flag},facing={facing}"
            check(key in variants and variants[key].get("model") == model, f"blockstate variant {key} missing/wrong")
    model_textures = {}
    for model_name in ("embryo_incubator", "embryo_incubator_active"):
        model = json.loads((assets / f"models/block/{model_name}.json").read_text(encoding="utf-8"))
        textures = model.get("textures", {})
        for face in ("north", "east", "south", "west", "up", "down", "particle"):
            check(face in textures, f"{model_name} missing face {face}")
        for face, ref in textures.items():
            check(ref.startswith("genecore:"), f"{model_name} face {face} non-genecore ref {ref}")
            if ref.startswith("genecore:"):
                p = assets / "textures" / (ref.split(":", 1)[1] + ".png")
                check(p.is_file(), f"{model_name} face {face} missing texture {ref}")
        model_textures[model_name] = textures
    item_block = json.loads((assets / "models/item/embryo_incubator.json").read_text(encoding="utf-8"))
    check(item_block.get("parent") == "genecore:block/embryo_incubator", "item/embryo_incubator.json parent wrong")
    item_capsule = json.loads((assets / "models/item/embryo_capsule.json").read_text(encoding="utf-8"))
    cap_tex = item_capsule.get("textures", {}).get("layer0")
    check(item_capsule.get("parent") == "minecraft:item/generated", "item/embryo_capsule parent wrong")
    check(cap_tex == "genecore:item/embryo_capsule", "item/embryo_capsule layer0 wrong")
    check((assets / "textures/item/embryo_capsule.png").is_file(), "embryo_capsule texture missing")
    checks["models"] = {"blockstate_variants": len(variants), "model_textures": model_textures,
                        "capsule_layer0": cap_tex}

    # 3. lang + status keys
    lang = {locale: json.loads((assets / f"lang/{locale}.json").read_text(encoding="utf-8"))
            for locale in ("zh_cn", "en_us")}
    check(set(lang["zh_cn"]) == set(lang["en_us"]), "zh_cn / en_us key sets differ")
    required = [
        "block.genecore.embryo_incubator", "container.genecore.embryo_incubator",
        "item.genecore.embryo_capsule", "tooltip.genecore.embryo_capsule",
        "gui.genecore.status.sample_not_edited", "gui.genecore.status.empty_genes",
        "gui.genecore.status.ready_start", "gui.genecore.status.sample_required",
        "gui.genecore.embryo_incubator.start.tooltip", "gui.genecore.embryo_incubator.start.busy",
        "gui.genecore.embryo_incubator.progress.tooltip", "gui.genecore.embryo_incubator.sample.tooltip",
        "gui.genecore.embryo_incubator.material.tooltip", "gui.genecore.embryo_incubator.output.tooltip",
        "message.genecore.embryo_incubator.started", "message.genecore.embryo_incubator.complete",
        "message.genecore.embryo_incubator.busy", "message.genecore.embryo_incubator.failed",
        "message.genecore.embryo_incubator.spawned", "message.genecore.embryo_incubator.invalid",
        "message.genecore.embryo_incubator.unsupported", "message.genecore.embryo_incubator.no_space",
        "message.genecore.sampler.cooldown",
    ]
    for locale in ("zh_cn", "en_us"):
        for key in required:
            check(key in lang[locale] and bool(str(lang[locale][key]).strip()),
                  f"{locale} missing/empty lang key {key}")
    status_src = (java / "machine/MachineStatus.java").read_text(encoding="utf-8")
    m = re.search(r"String\[\] KEYS = \{(.*?)\};", status_src, re.S)
    keys = re.findall(r'"([a-z_]+)"', m.group(1)) if m else []
    check(len(keys) == 21, f"MachineStatus KEYS expected 21, got {len(keys)}")
    for key in keys:
        for locale in ("zh_cn", "en_us"):
            check(f"gui.genecore.status.{key}" in lang[locale], f"{locale} missing status translation {key}")
    checks["lang"] = {"zh_keys": len(lang["zh_cn"]), "en_keys": len(lang["en_us"]), "status_keys": len(keys)}

    # 4. source wiring
    def has(rel: str, *needles: str) -> None:
        p = java / rel
        check(p.is_file(), f"missing java source {rel}")
        if not p.is_file():
            return
        text = p.read_text(encoding="utf-8")
        for n in needles:
            check(n in text, f"{rel} missing required symbol/text: {n}")

    has("registry/ModBlocks.java", 'EMBRYO_INCUBATOR = machine("embryo_incubator")')
    has("registry/ModBlockEntities.java", 'register("embryo_incubator"', 'EmbryoIncubatorBlockEntity::new',
        'ModBlocks.EMBRYO_INCUBATOR.get()')
    has("registry/ModItems.java", 'registerItem("embryo_capsule"', 'EmbryoCapsuleItem::new')
    has("registry/ModMenus.java", 'EMBRYO_INCUBATOR = registerEmbryoIncubator("embryo_incubator")',
        'new EmbryoIncubatorMenu(ref[0].get(), id, inv, buf.readBlockPos())')
    has("registry/ModCreativeTab.java", 'output.accept(ModBlocks.EMBRYO_INCUBATOR.get());',
        'output.accept(ModItems.EMBRYO_CAPSULE.get());')
    has("GeneCore.java", 'ModBlockEntities.EMBRYO_INCUBATOR.get(), (be, side) -> be.getEnergyStorage()',
        'ModBlockEntities.EMBRYO_INCUBATOR.get(), (be, side) -> be.getAutomationHandler()')
    has("client/ClientSetup.java", 'ModMenus.EMBRYO_INCUBATOR.get(), EmbryoIncubatorScreen::new')
    has("machine/MachineBlock.java", 'this == ModBlocks.EMBRYO_INCUBATOR.get()',
        'new EmbryoIncubatorBlockEntity(pos, state)')
    has("machine/MachineLayout.java", 'EMBRYO_INCUBATOR("embryo_incubator", new int[]{21, 68, 146}, new int[]{42, 42, 42}',
        'new int[]{0, 0, 1}', '12, 93, 152, 10')
    has("machine/MachineStatus.java", 'SAMPLE_NOT_EDITED = 17', 'EMPTY_GENES = 18',
        'READY_START = 19', 'SAMPLE_REQUIRED = 20', '"ready_start", "sample_required"')
    has("genecore/EmbryoIncubationLogic.java", 'public final class EmbryoIncubationLogic',
        'SUPPORTED_SPECIES', 'OPTIONAL_MATERIAL_IDS', 'INCUBATION_TIME = 200', 'SAMPLE_NOT_EDITED',
        'EMPTY_GENES', 'UNKNOWN_GENE', 'spawnOffsets()')
    has("machine/EmbryoIncubatorBlockEntity.java", 'extends AbstractMachineBlockEntity',
        'SLOT_SAMPLE = 0', 'SLOT_MATERIAL = 1', 'SLOT_RESULT = 2', 'DATA_INCUBATING = 5',
        'requestStart(', 'evaluateStart()', 'EmbryoIncubationLogic.validate',
        'inventory.extractItem(SLOT_SAMPLE, 1, false)', 'inventory.extractItem(SLOT_MATERIAL, 1, false)',
        'insertOutput(SLOT_RESULT, result)', 'canInsertOutput(SLOT_RESULT, result)',
        'OUTPUT_BLOCKED', 'dropAllContents(', 'saveAdditional(', 'loadAdditional(',
        '"incubating"', '"pending_species"', '"pending_genes"', 'GeneCoreStacks.culturedEmbryo(',
        'getOwnerPlayer(level)')
    has("machine/EmbryoIncubatorMenu.java", 'extends AbstractContainerMenu',
        'slotIndex != EmbryoIncubatorBlockEntity.SLOT_RESULT', 'PLAYER_INV_Y = 180',
        'HOTBAR_Y = 238', 'DATA_INCUBATING', 'stillValid(')
    has("client/EmbryoIncubatorScreen.java", 'MachineLayout.EMBRYO_INCUBATOR.texture()',
        'EmbryoIncubatorStartPayload', 'mouseClicked(', 'getSlot(EmbryoIncubatorBlockEntity.SLOT_SAMPLE)',
        'getSlot(EmbryoIncubatorBlockEntity.SLOT_MATERIAL)', 'getSlot(EmbryoIncubatorBlockEntity.SLOT_RESULT)',
        'PROGRESS_X = 12', 'PROGRESS_Y = 93', 'PROGRESS_BAR_X = 13', 'PROGRESS_BAR_Y = 94',
        'PROGRESS_BAR_W = 150', 'START_X = 11', 'START_Y = 145', 'START_W = 154', 'START_H = 13',
        'isIncubating()')
    has("network/EmbryoIncubatorStartPayload.java", 'record EmbryoIncubatorStartPayload(BlockPos pos)',
        'GeneCore.rl("embryo_incubator_start")')
    has("network/ModNetwork.java", 'EmbryoIncubatorStartPayload.TYPE', 'handleEmbryoIncubatorStart',
        'player.containerMenu instanceof EmbryoIncubatorMenu', 'menu.getPos().equals(payload.pos())',
        'menu.stillValid(player)', 'incubator.requestStart(player)')
    has("items/CulturedEmbryoItem.java", 'InteractionResultHolder<ItemStack> use(',
        'EmbryoIncubationLogic.validateEmbryo(', 'EmbryoIncubationLogic.spawnOffsets()',
        'ExpressionEngine.buildFromGenes(outcome.species(), outcome.genes(), 0.9f)',
        'living.setData(ModAttachments.GENETIC_PROFILE.get(), profile)',
        'ExpressionEngine.refresh(living, profile, false)', 'isSafeSpawn(', 'addFreshEntity(entity)',
        'stack.shrink(1)', 'CodexData', 'message.genecore.embryo_incubator.unsupported')
    has("items/EmbryoCapsuleItem.java", 'extends Item', 'tooltip.genecore.embryo_capsule')
    has("items/SamplerItem.java", 'player.getCooldowns().isOnCooldown(this)',
        'message.genecore.sampler.cooldown', 'addCooldown(this, 40)')
    checks["source_wiring"] = "checked"

    # 5. test harness
    gradle = (root / "build.gradle").read_text(encoding="utf-8")
    test_src = root / "src/test/java/com/genecore/GeneCoreStage5LogicTest.java"
    check("stage5LogicTest" in gradle and "GeneCoreStage5LogicTest" in gradle, "build.gradle missing stage5LogicTest")
    check(test_src.is_file() and "STAGE5_LOGIC_TESTS PASSED" in test_src.read_text(encoding="utf-8"),
          "Stage 5 pure-Java test missing")
    checks["test_harness"] = {"test_source": str(test_src.relative_to(root)).replace("\\", "/"),
                              "task": "stage5LogicTest"}
    checks["runtime_scope"] = {"minecraft_launched": False, "game_tests_run": False, "jar_packaged": False,
                               "note": "User requested no JAR packaging this round; static/compile/pure-Java only, "
                                       "in-game testing still deferred to the final stage"}

    report = {"stage": 5, "errors": errors, "checks": checks}
    if args.json_out:
        Path(args.json_out).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"errors": errors, "textures": tex_report, "lang": checks["lang"],
                      "models": checks["models"]}, ensure_ascii=False, indent=2))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())