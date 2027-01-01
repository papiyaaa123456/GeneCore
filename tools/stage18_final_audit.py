#!/usr/bin/env python3
"""Stage 18 final audit for the GeneCore mod (Minecraft 1.21.1 / NeoForge 21.1.269).

Read-only static/resource audit: no Minecraft launch, no Gradle invocation, no file mutation
except writing the JSON report. Reuses the Stage 16/17 audit core (tools/stage16_static_check.py)
and adds Stage 18 checks: pixel-level texture audit, resource reference graph, exact
localization/quest-event/tech-tree checks, survival reachability graph, Stage 18 fix source
assertions and compatibility/performance evidence collection.

Default output: dist/stage18/stage18_static_check.json
"""
from __future__ import annotations

import argparse
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import stage16_static_check as base  # noqa: E402

ROOT = base.ROOT
JAVA = base.JAVA
RES = base.RES
ASSETS = base.ASSETS
DATA = base.DATA
STAGE18_OUT = ROOT / "dist/stage18/stage18_static_check.json"
EXPECTED_BLOCKS = [
    "gene_editor", "gene_extractor", "pcr_cycler", "reverse_transcription_machine",
    "electrophoresis_unit", "vector_assembly_bench", "gene_scanner", "embryo_culture_chamber",
    "incubator", "embryo_incubator", "bio_generator", "gene_analyzer", "automation_controller",
    "gene_stabilizer", "gene_bank", "hybrid_analyzer", "energy_calibrator",
]
CORE_GENES = ["gene_crystal", "gene_armor", "gene_giant", "gene_glow", "gene_swift", "gene_spike"]
QUEST_EVENT_HANDLERS = {
    "animal_bred": "onAnimalBred",
    "automation_transfer": "onAutomationTransfers",
    "calibration_completed": "onCalibrationCompleted",
    "embryo_cultured": "onEmbryoCultured",
    "embryo_incubated": "onEmbryoIncubated",
    "energy_meter_used": "onEnergyMeterUsed",
    "gene_discovered": "onGeneDiscovered",
    "hybrid_analyzed": "onHybridAnalyzed",
    "hybrid_embryo_created": "onHybridEmbryoCreated",
    "machine_opened": "onMachineOpened",
    "module_installed": "onModuleInstalled",
    "mutation_discovered": "onMutationDiscovered",
    "natural_variant_found": "onNaturalVariantFound",
    "sample_analyzed": "onSampleAnalyzed",
    "sample_collected": "onSampleCollected",
    "sample_edited": "onSampleEdited",
    "tech_unlocked": "onTechUnlocked",
    "variant_discovered": "onVariantDiscovered",
}


def read_java(rel_path: str) -> str:
    return (JAVA / rel_path).read_text(encoding="utf-8")


def audit_stage18_fixes(audit: base.Audit) -> dict:
    quest_catalog = read_java("quest/QuestCatalog.java")
    codex = read_java("genecore/CodexData.java")
    embryo_inc = read_java("machine/EmbryoIncubatorBlockEntity.java")
    incubator = read_java("machine/IncubatorBlockEntity.java")
    bio = read_java("machine/BioGeneratorBlockEntity.java")
    components = read_java("registry/ModDataComponents.java")
    culture = read_java("items/CulturedEmbryoItem.java")
    creature = read_java("client/CreatureTextures.java")
    mutation_item = read_java("items/MutationRecordItem.java")
    mod_items = read_java("registry/ModItems.java")
    hybrid_screen = read_java("client/HybridAnalyzerScreen.java")
    build_gradle = (ROOT / "build.gradle").read_text(encoding="utf-8")
    genecore = read_java("GeneCore.java")
    config_calls = re.findall(
        r'modContainer\.registerConfig\(ModConfig\.Type\.(\w+),\s*(\w+)\.SPEC(?:\s*,\s*"([^"]+)")?\)',
        genecore,
    )
    config_files = []
    for cfg_type, spec_class, explicit_file in config_calls:
        file_name = explicit_file or f"genecore-{cfg_type.lower()}.toml"
        config_files.append((cfg_type, spec_class, file_name))

    checks = {
        "quest_category_fix": {
            "helper_present": "public static boolean categoryAvailable(" in quest_catalog,
            "instance_delegates": "categoryAvailable(this.categories, this.quests, category, this::isAvailable)" in quest_catalog,
            "returns_false_when_all_unavailable": "return !hasTask;" in quest_catalog,
            "old_bug_removed": "return true; // a category with no conditional tasks is always structurally available" not in quest_catalog,
        },
        "codex_sync_cap_fix": {
            "bounded_read_helper": "private static List<String> readList(FriendlyByteBuf buf, int cap)" in codex,
            "claimed_cap_uses_1024": "readList(buf, ResearchConfig.MAX_CLAIMED_REWARDS)" in codex,
            "unlocked_cap_uses_256": "readList(buf, ResearchConfig.MAX_UNLOCKED_TECHS)" in codex,
            "negative_guard": "if (raw <= 0)" in codex and "raw > 4096" in codex,
            "consumes_all_strings": "for (int i = 0; i < raw; i++)" in codex and "if (i < keep)" in codex,
            "old_fixed_512_cap_removed": "Math.min(buf.readVarInt(), 512)" not in codex,
        },
        "embryo_incubator_refund_fix": {
            "refund_fields": "private ItemStack refundSample = ItemStack.EMPTY;" in embryo_inc
                    and "private ItemStack refundMaterial = ItemStack.EMPTY;" in embryo_inc,
            "captures_before_extract": "ItemStack consumedSample = inputSample.copyWithCount(1);" in embryo_inc,
            "clear_pending_resets_refund": "this.refundSample = ItemStack.EMPTY;" in embryo_inc,
            "save_refund": 'tag.put("refund_sample", this.refundSample.save(registries));' in embryo_inc
                    and 'tag.put("refund_material", this.refundMaterial.save(registries));' in embryo_inc,
            "load_refund": 'tag.contains("refund_sample")' in embryo_inc
                    and 'ItemStack.parseOptional(registries, tag.getCompound("refund_sample"))' in embryo_inc,
            "drop_refunds_not_pending": "refundSampleDrop = this.refundSample.copy();" in embryo_inc
                    and "legacyPending = this.pendingEmbryo();" in embryo_inc,
            "legacy_fallback_kept": "fall back to the legacy pending-embryo drop" in embryo_inc,
            "old_unconditional_pending_drop_removed":
                "ItemStack pending = this.incubating ? this.pendingEmbryo() : ItemStack.EMPTY;" not in embryo_inc,
        },
        "incubator_hatch_and_profile_fix": {
            "hatch_returns_boolean": "private boolean hatch(ServerLevel level, ItemStack embryo, String species, List<String> genes, BlockPos above)" in incubator,
            "checks_add_fresh_entity": "if (!level.addFreshEntity(entity))" in incubator,
            "only_complete_on_success": "if (this.hatch(level, embryo, species, genes, above))" in incubator,
            "failure_does_not_consume": "this.status = MachineStatus.INVALID_INPUT;" in incubator,
            "shared_profile_helper": "public static EmbryoProfileData applyEmbryoProfile(" in culture,
            "helper_preserves_stability": "profile.setStability(embryoStability);" in culture,
            "helper_preserves_combinations": "CombinationEngine.apply(profile, combinationSource);" in culture,
            "helper_preserves_mutation": "profile.recordMutationResult(mutationGene, mutationSource, mutationBefore, embryoStability);" in culture,
            "incubator_uses_helper": "CulturedEmbryoItem.applyEmbryoProfile(" in incubator,
            "incubator_uses_real_stability": "profileData.stability()" in incubator,
            "incubator_records_mutation": "ResearchService.recordMutationEvent(codex, profileData.mutationGene()" in incubator,
            "incubator_records_combination": "ResearchService.recordCombination(codex, combo.id(), species, genes," in incubator,
            "direct_use_checks_add_result": "if (!serverLevel.addFreshEntity(entity))" in culture,
        },
        "bio_generator_fuel_pause_fix": {
            "pushes_before_pause": "this.pushEnergy(level);" in bio,
            "pauses_when_full": "this.energy.getEnergyStored() >= this.energy.getMaxEnergyStored()" in bio,
            "does_not_decrement_when_full": bio.index("this.energy.getEnergyStored() >= this.energy.getMaxEnergyStored()")
                    < bio.index("this.burnTime--;"),
        },
        "string_list_stream_guard": {
            "negative_guard": "if (raw <= 0)" in components,
            "consumes_all_strings": "for (int i = 0; i < raw; i++)" in components and "if (i < keep)" in components,
        },
        "stale_placeholder_comments_cleaned": {
            "creature_textures_comment": "opaque black RGBA placeholders" not in creature,
            "mutation_record_comment": "pure-black placeholder" not in mutation_item,
            "mod_items_comments": "black placeholders" not in mod_items,
            "hybrid_screen_comment": "placeholder background" not in hybrid_screen and "texture is pure black" not in hybrid_screen,
        },
        "stage18_logic_test_wired": {
            "test_file_exists": (ROOT / "src/test/java/com/genecore/GeneCoreStage18LogicTest.java").exists(),
            "gradle_task_defined": "stage18LogicTest" in build_gradle
                    and "com.genecore.GeneCoreStage18LogicTest" in build_gradle,
        },
        "config_file_conflict_fix": {
            "three_common_specs_registered": [c[1] for c in config_files]
                    == ["NaturalMutationConfig", "MutantVariantConfig", "MachineEnergyConfig"]
                    and all(c[0] == "COMMON" for c in config_files),
            "config_filenames_unique": len({c[2] for c in config_files}) == len(config_files) == 3,
            "natural_mutation_keeps_legacy_default":
                ("COMMON", "NaturalMutationConfig", "genecore-common.toml") in config_files,
            "mutant_variant_explicit_file":
                ("COMMON", "MutantVariantConfig", "genecore-mutant-variant-common.toml") in config_files,
            "machine_energy_explicit_file":
                ("COMMON", "MachineEnergyConfig", "genecore-machine-energy-common.toml") in config_files,
        },
    }
    flat = {f"{group}.{key}": bool(value) for group, values in checks.items() for key, value in values.items()}
    for name, ok in flat.items():
        audit.check(ok, f"Stage 18 fix/source assertion: {name}")
    return checks


def png_pixel_stats(path: Path):
    from PIL import Image
    im = Image.open(path).convert("RGBA")
    w, h = im.size
    try:
        data = list(im.get_flattened_data())
    except AttributeError:
        data = list(im.getdata())
    total = w * h
    opaque = 0
    nonblack = 0
    colors = set()
    for r, g, b, a in data:
        if a > 0:
            opaque += 1
            if (r, g, b) != (0, 0, 0):
                nonblack += 1
            if len(colors) < 4096:
                colors.add((r, g, b, a))
    return {
        "width": w, "height": h, "pixels": total,
        "opaque_pixels": opaque, "nonblack_pixels": nonblack,
        "opaque_ratio": round(opaque / total, 4) if total else 0,
        "nonblack_ratio": round(nonblack / total, 4) if total else 0,
        "color_samples": len(colors),
    }


def audit_resources_stage18(audit: base.Audit, resources: dict) -> dict:
    textures_dir = ASSETS / "textures"
    all_png = sorted(textures_dir.rglob("*.png"))
    logo = RES / "logo.png"
    stats = {}
    blank_or_placeholder = []
    dims_by_folder = defaultdict(Counter)
    for p in all_png + ([logo] if logo.exists() else []):
        key = p.relative_to(RES).as_posix()
        try:
            st = png_pixel_stats(p)
        except Exception as exc:  # noqa: BLE001
            audit.check(False, f"PNG decodes for pixel audit: {key}", str(exc))
            continue
        stats[key] = st
        if p != logo:
            dims_by_folder[p.relative_to(textures_dir).parent.as_posix()][(st["width"], st["height"])] += 1
        if st["opaque_pixels"] == 0 or st["nonblack_pixels"] == 0 or st["opaque_ratio"] < 0.01:
            blank_or_placeholder.append((key, st))
    audit.check(not blank_or_placeholder, "no blank/fully transparent/near-black placeholder PNGs",
                str(blank_or_placeholder[:10]))
    audit.check(logo.exists() and logo in [logo] and stats.get("logo.png", {}).get("width") == 128
                and stats.get("logo.png", {}).get("height") == 128,
                "root logo.png exists and is 128x128", str(stats.get("logo.png")))

    # Dimension rules by asset purpose
    bad_dims = []
    for key, st in stats.items():
        if key == "logo.png":
            continue
        rel_tex = key[len("assets/genecore/textures/"):]
        if rel_tex.startswith("item/"):
            if (st["width"], st["height"]) != (16, 16):
                bad_dims.append((key, st["width"], st["height"], "item should be 16x16"))
        elif rel_tex.startswith("block/"):
            if (st["width"], st["height"]) != (16, 16):
                bad_dims.append((key, st["width"], st["height"], "block should be 16x16"))
        elif rel_tex.startswith("gui/"):
            expected = (256, 220) if rel_tex in ("gui/codex.png", "gui/research_codex.png") else (176, 166)
            if (st["width"], st["height"]) != expected:
                bad_dims.append((key, st["width"], st["height"], f"gui should be {expected}"))
        elif rel_tex.startswith("entity/"):
            expected = (64, 64) if rel_tex in ("entity/feather_overlay.png", "entity/glow_overlay.png") else (64, 32)
            if (st["width"], st["height"]) != expected:
                bad_dims.append((key, st["width"], st["height"], f"entity should be {expected}"))
    audit.check(not bad_dims, "all PNG dimensions match their resource purpose", str(bad_dims[:10]))
    audit.check(len([k for k in stats if k.startswith("assets/genecore/textures/gui/")]) == 22,
                "22 GUI textures present")
    audit.check(dims_by_folder["gui"].get((176, 166), 0) == 20
                and dims_by_folder["gui"].get((256, 220), 0) == 2,
                "GUI texture dimensions split is 20 x 176x166 + 2 x 256x220",
                str(dict(dims_by_folder["gui"])))

    # Entity UV / model size check
    base_entity_pngs = [k for k in stats if k.startswith("assets/genecore/textures/entity/")
                        and (stats[k]["width"], stats[k]["height"]) == (64, 32)]
    overlay_entity_pngs = [k for k in stats if k.startswith("assets/genecore/textures/entity/")
                           and (stats[k]["width"], stats[k]["height"]) == (64, 64)]
    audit.check(len(base_entity_pngs) == 18 and len(overlay_entity_pngs) == 2,
                "18 base entity skins 64x32 + 2 overlay textures 64x64",
                f"base={len(base_entity_pngs)} overlays={len(overlay_entity_pngs)}")
    audit.warn("entity overlay textures 64x64 applied by GeneOverlayLayer to 64x32 vanilla animal models",
               "feather_overlay.png / glow_overlay.png are sparse translucent overlays; UV layout differs on "
               "64x32 pig/chicken/cow/sheep models versus 64x64 player/villager/horse models; verify visually in-game")

    # GUI texture dimensions vs screen constants (direct ResourceLocation screens)
    screens = {}
    java_files = sorted(JAVA.rglob("*.java"))
    java_text = "\n".join(p.read_text(encoding="utf-8") for p in java_files)
    for p in java_files:
        src = p.read_text(encoding="utf-8")
        for m in re.finditer(r'GeneCore\.rl\("textures/gui/([a-z0-9_]+\.png)"\)', src):
            name = m.group(1)
            w = re.search(r"(?:int\s+W|TEX_W)\s*=\s*(\d+)", src)
            h = re.search(r"(?:int\s+H|TEX_H)\s*=\s*(\d+)", src)
            if w and h:
                screens[name] = {"file": p.relative_to(JAVA).as_posix(), "w": int(w.group(1)), "h": int(h.group(1))}
            else:
                screens.setdefault(name, {"file": p.relative_to(JAVA).as_posix(), "w": None, "h": None})
        # split-line enum-style ResourceLocation constants in special machine screens
        for m in re.finditer(r'"textures/gui/([a-z0-9_]+\.png)"', src):
            name = m.group(1)
            if name not in screens:
                screens[name] = {"file": p.relative_to(JAVA).as_posix(), "w": 176, "h": 166}
    layout_src = read_java("machine/MachineLayout.java")
    layout_ids = re.findall(r'^\s+[A-Z_]+\("([a-z0-9_]+)"', layout_src, flags=re.M)
    audit.check(len(layout_ids) == 12, "MachineLayout declares 12 machine GUI textures", str(layout_ids))
    direct_mismatch = []
    for name, info in screens.items():
        if info["w"] is None:
            continue
        st = stats.get(f"assets/genecore/textures/gui/{name}")
        if not st or st["width"] != info["w"] or st["height"] != info["h"]:
            direct_mismatch.append((name, info, st))
    for lid in layout_ids:
        st = stats.get(f"assets/genecore/textures/gui/{lid}.png")
        if not st or (st["width"], st["height"]) != (176, 166):
            direct_mismatch.append((lid, "MachineLayout 176x166", st))
    audit.check(not direct_mismatch, "GUI texture sizes match Screen constants and MachineLayout geometry",
                str(direct_mismatch))
    audit.check(len(layout_ids) + len([n for n in screens if n not in layout_ids]) == 21,
                "21 active GUI textures accounted for (12 MachineLayout + 9 special screens)",
                f"layout={len(layout_ids)} screens={sorted(screens)}")

    # Resource reference graph (models / blockstates / item models / textures)
    models = {p.relative_to(ASSETS / "models").as_posix()[:-5]: json.loads(p.read_text(encoding="utf-8"))
              for p in sorted((ASSETS / "models").rglob("*.json"))}
    bstates = {p.stem: json.loads(p.read_text(encoding="utf-8"))
               for p in sorted((ASSETS / "blockstates").glob("*.json"))}
    bad_refs = []
    used_models = set()
    json_tex_used = set()

    def norm_ns(ref: str) -> str:
        return ref if ":" in ref else "minecraft:" + ref

    def model_key(ref: str) -> str:
        ns, path = norm_ns(ref).split(":", 1)
        return path if ns == "genecore" else "minecraft:" + path

    def add_texture_ref(value: str, origin: str):
        if not isinstance(value, str) or value.startswith("#"):
            return
        ns, path = norm_ns(value).split(":", 1)
        if ns == "genecore":
            json_tex_used.add(path)
            if not (textures_dir / (path + ".png")).exists():
                bad_refs.append((origin, "missing texture", value))

    def visit_model(ref: str, origin: str):
        stack = [model_key(ref)]
        while stack:
            key = stack.pop()
            if key in used_models:
                continue
            used_models.add(key)
            obj = models.get(key)
            if obj is None:
                if not key.startswith("minecraft:"):
                    bad_refs.append((origin, "missing model", key))
                continue
            parent = obj.get("parent")
            if isinstance(parent, str):
                stack.append(model_key(parent))
            for value in (obj.get("textures") or {}).values():
                add_texture_ref(value, origin)

    for block, bs in bstates.items():
        for variant in (bs.get("variants") or {}).values():
            if isinstance(variant, str):
                visit_model(variant, f"blockstate:{block}")
            elif isinstance(variant, dict) and "model" in variant:
                visit_model(variant["model"], f"blockstate:{block}")
        for part in bs.get("multipart") or []:
            apply = part.get("apply") if isinstance(part, dict) else None
            if isinstance(apply, dict) and "model" in apply:
                visit_model(apply["model"], f"blockstate:{block}")
    item_models = sorted(k for k in models if k.startswith("item/"))
    for key in item_models:
        used_models.add(key)
        obj = models[key]
        if isinstance(obj.get("parent"), str):
            visit_model(obj["parent"], f"item-model:{key}")
        for value in (obj.get("textures") or {}).values():
            add_texture_ref(value, f"item-model:{key}")
    audit.check(not bad_refs, "model/blockstate/texture reference graph fully resolves", str(bad_refs[:10]))
    audit.check(len(bstates) == 17 and set(bstates) == set(EXPECTED_BLOCKS),
                "exactly 17 blockstates matching the 17 block IDs", f"{len(bstates)}")
    registered_items = {"genecore:" + x for x in base.parse_registrations(base.Audit())["_all_item_ids"]}
    audit.check({k[len("item/"):] for k in item_models} == {i.split(":", 1)[1] for i in registered_items},
                "105 item models exactly match registered item/block-item IDs",
                f"models={len(item_models)} items={len(registered_items)}")
    unused_block_models = sorted(k for k in models if not k.startswith("item/") and k not in used_models)
    audit.check(not unused_block_models, "no unreferenced block models", str(unused_block_models))

    all_tex = {p.relative_to(textures_dir).as_posix()[:-4] for p in all_png}
    code_exact_tex = set(re.findall(r"textures/((?:gui|item|block|entity)/[a-z0-9_]+)\.png", java_text))
    # UI-only item icons can be referenced by name via helper calls (icon("...")) or enum tokens;
    # GUI textures are matched by exact ResourceLocation path or MachineLayout enum id so legacy
    # gui/codex.png (same stem as the "codex" attachment id) is not falsely counted as used.
    quoted_item_icons = {f"item/{stem}" for stem in re.findall(r'"([a-z0-9_]+)"', java_text)}
    unused_textures = sorted(
        tex for tex in all_tex
        if tex not in json_tex_used and tex not in code_exact_tex
        and tex not in {f"gui/{lid}" for lid in layout_ids}
        and not (tex.startswith("item/") and tex in quoted_item_icons)
    )
    audit.check(unused_textures == ["gui/codex"], "only legacy unused GUI texture is gui/codex.png",
                str(unused_textures))
    if "gui/codex" in unused_textures:
        audit.warn("unused legacy GUI texture gui/codex.png (256x220, Stage 6 art superseded by research_codex.png)",
                   "kept read-only; not referenced by any Screen/model/model JSON; low-risk cleanup candidate")
    # case-sensitivity audit on all resource relative paths
    bad_case = [p.relative_to(RES).as_posix() for p in RES.rglob("*")
                if p.is_file() and p.relative_to(RES).as_posix() != p.relative_to(RES).as_posix().lower()
                and not p.name.startswith(".")]
    audit.check(not bad_case, "all resource paths are lowercase (no case-collision risk on Linux servers)",
                str(bad_case[:10]))

    # Language coverage extracted from Java literals
    zh = json.loads((ASSETS / "lang/zh_cn.json").read_text(encoding="utf-8"))
    en = json.loads((ASSETS / "lang/en_us.json").read_text(encoding="utf-8"))
    key_literals = set()
    for m in re.finditer(r'"((?:container\.genecore|gui|item|block|entity|tooltip|message|quest|tech|gene|research|'
                         r'effect|screen|category|integration|status|config|key|button)\.[A-Za-z0-9_.]+)"', java_text):
        key = m.group(1)
        if key.endswith("."):
            continue
        key_literals.add(key)
    missing_keys = sorted(k for k in key_literals if k not in zh or k not in en)
    audit.check(not missing_keys, "all literal localization keys used in Java exist in both languages",
                str(missing_keys[:20]))
    tech_keys = []
    for tech in re.findall(r'new Tech\("([a-z0-9_]+)"', read_java("genecore/ResearchCatalog.java")):
        for suffix in ("name", "desc", "effect"):
            tech_keys.append(f"tech.genecore.{tech}.{suffix}")
    missing_tech_keys = [k for k in tech_keys if k not in zh or k not in en]
    audit.check(not missing_tech_keys, "all 10 research tech name/desc/effect keys localized",
                str(missing_tech_keys))

    # duplicate hash groups summary
    dups = resources.get("duplicate_texture_groups", {})
    return {
        "png_total": len(all_png),
        "png_with_logo": len(all_png) + (1 if logo.exists() else 0),
        "dimension_groups": {k: {f"{w}x{h}": c for (w, h), c in v.items()} for k, v in dims_by_folder.items()},
        "blank_or_placeholder_pngs": [k for k, _ in blank_or_placeholder],
        "nonblack_lowest": sorted(
            ({"path": k, **{kk: vv for kk, vv in st.items() if kk in ("width", "height", "opaque_ratio", "nonblack_ratio", "color_samples")}}
             for k, st in stats.items() if k != "logo.png"),
            key=lambda x: x["nonblack_ratio"])[:5],
        "gui_screen_dimension_checks": screens,
        "models_total": len(models),
        "block_models_total": len([k for k in models if k.startswith("block/")]),
        "item_models_total": len(item_models),
        "blockstates_total": len(bstates),
        "json_texture_refs_used": len(json_tex_used),
        "unused_textures": unused_textures,
        "duplicate_groups": {
            "legacy_machine_face_groups": dups.get("legacy_machine_faces", 0),
            "shared_glow_group": dups.get("shared_glow_overlay", []),
        },
        "literal_lang_keys_checked": len(key_literals),
        "missing_literal_lang_keys": missing_keys,
        "logo": stats.get("logo.png"),
    }


def audit_quest_events_stage18(audit: base.Audit, reg: dict) -> dict:
    quests_src = (JAVA / "quest/QuestEvents.java").read_text(encoding="utf-8")
    main_java = {p: p.read_text(encoding="utf-8") for p in sorted(JAVA.rglob("*.java"))}
    external_text = "\n".join(src for p, src in main_java.items() if p.name != "QuestEvents.java")
    obj = json.loads((DATA / "quest/quests.json").read_text(encoding="utf-8"))
    all_defs = obj.get("quests", []) + obj.get("achievements", [])
    events = sorted({d["event"] for d in all_defs})
    wiring = {}
    for event in events:
        method = QUEST_EVENT_HANDLERS.get(event)
        call_sites = re.findall(rf"QuestEvents\.{method}\(" if method else r"$^", external_text)
        declaration = bool(method and re.search(rf"public static void {method}\(", quests_src))
        literal_in_events = f'"{event}"' in quests_src
        wiring[event] = {
            "handler": method,
            "declared_in_QuestEvents": declaration,
            "event_literal_in_QuestEvents": literal_in_events,
            "external_call_sites": len(call_sites),
        }
        audit.check(method is not None, f"quest event has mapped handler: {event}")
        audit.check(declaration and literal_in_events,
                    f"QuestEvents handler records exact event literal: {event}", str(wiring[event]))
        audit.check(len(call_sites) >= 1, f"QuestEvents handler is called from game code: {event}",
                    str(len(call_sites)))
    registered = set(reg["_all_item_ids"])
    bad_rewards = []
    reward_items = Counter()
    for d in all_defs:
        for reward in d.get("reward_items", []) or []:
            item = reward.get("item", "")
            reward_items[item] += 1
            if item.startswith("genecore:") and item.split(":", 1)[1] not in registered:
                bad_rewards.append((d.get("id"), item))
    audit.check(not bad_rewards, "all quest reward genecore items resolve to registered items", str(bad_rewards))
    return {
        "events": wiring,
        "event_count": len(events),
        "reward_item_refs": len(reward_items),
        "distinct_reward_items": sorted(reward_items),
        "bad_rewards": bad_rewards,
    }


def flatten_item_tags(reg: dict) -> dict[str, set[str]]:
    raw_tags: dict[str, list[str]] = {}
    for root, prefix in ((DATA / "tags/item", "genecore:"), (RES / "data/minecraft/tags/item", "minecraft:")):
        if not root.exists():
            continue
        for p in sorted(root.glob("*.json")):
            obj = json.loads(p.read_text(encoding="utf-8"))
            tag = prefix + p.stem
            raw_tags[tag] = list(obj.get("values", []))
    resolved: dict[str, set[str]] = {}

    def resolve(tag: str, seen=None) -> set[str]:
        if tag in resolved:
            return resolved[tag]
        seen = set() if seen is None else seen
        if tag in seen:
            return set()
        seen.add(tag)
        out = set()
        for entry in raw_tags.get(tag, []):
            if entry.startswith("#"):
                out |= resolve(entry[1:], seen)
            else:
                out.add(entry)
        resolved[tag] = out
        return out

    for tag in raw_tags:
        resolve(tag)
    return resolved


def ingredient_alternatives(spec, tags: dict[str, set[str]]) -> list[set[str]]:
    """Returns a list of alternatives groups: each group is a set of accepted item IDs."""
    groups = []
    if isinstance(spec, dict):
        if "item" in spec and isinstance(spec["item"], str):
            groups.append({spec["item"]})
        elif "tag" in spec and isinstance(spec["tag"], str):
            tag = spec["tag"]
            tag = tag if ":" in tag else "genecore:" + tag
            vals = set(tags.get(tag, set()))
            groups.append(vals if vals else {f"#{tag}"})
        elif "children" in spec and isinstance(spec["children"], list):
            for child in spec["children"]:
                groups.extend(ingredient_alternatives(child, tags))
    elif isinstance(spec, list):
        for item in spec:
            groups.extend(ingredient_alternatives(item, tags))
    return groups


def audit_survival_stage18(audit: base.Audit, reg: dict) -> dict:
    all_ids = {"genecore:" + x for x in reg["_all_item_ids"]}
    tags = flatten_item_tags(reg)
    recipe_dir = DATA / "recipe"
    recipes = []
    by_output = defaultdict(list)
    machine_recipe_steps = []
    for p in sorted(recipe_dir.glob("*.json")):
        obj = json.loads(p.read_text(encoding="utf-8"))
        rtype = obj.get("type", "")
        rid = p.stem
        groups = []
        outputs = []
        notes = []
        if rtype == "minecraft:crafting_shapeless":
            groups = ingredient_alternatives(obj.get("ingredients", []), tags)
            outputs = [obj.get("result", {}).get("id")]
        elif rtype == "minecraft:crafting_shaped":
            for key, spec in (obj.get("key") or {}).items():
                # each key is required once even if it appears multiple times in pattern
                groups.extend(ingredient_alternatives(spec, tags))
            outputs = [obj.get("result", {}).get("id")]
        elif rtype == "genecore:hybrid_embryo_crafting":
            groups = [{"genecore:gene_pairing_card"}, {"genecore:hybridization_catalyst"}, {"genecore:embryo_capsule"}]
            outputs = ["genecore:hybrid_embryo"]
        elif rtype.startswith("genecore:"):
            input_keys = ["input", "template", "primer", "polymerase", "buffer", "rna", "enzyme",
                          "fragment", "backbone", "ligase", "embryo"]
            for key in input_keys:
                if key in obj:
                    groups.extend(ingredient_alternatives(obj[key], tags))
            if rtype == "genecore:embryo_culture" and obj.get("medium"):
                groups.append({"genecore:culture_medium"})
                notes.append("culture_medium counted from numeric medium field (machine also requires slot 4 medium)")
            if rtype == "genecore:incubation":
                groups.append({"genecore:culture_medium"})
                notes.append("incubation machine also requires culture_medium in slot 1")
            if rtype == "genecore:gene_extraction":
                outputs = [o.get("stack", {}).get("id") for o in obj.get("outputs", [])]
            else:
                implied = {
                    "genecore:pcr": ["genecore:dna_fragment"],
                    "genecore:reverse_transcription": ["genecore:cdna"],
                    "genecore:electrophoresis": ["genecore:sequenced_dna"],
                    "genecore:vector_assembly": ["genecore:gene_vector"],
                    "genecore:embryo_culture": ["genecore:cultured_embryo"],
                    # Shared gene_scan recipe type is used by both GeneAnalyzer (gene_data) and
                    # GeneScanner (scan_report); both outputs are real machine products.
                    "genecore:gene_scan": ["genecore:gene_data", "genecore:scan_report"],
                }
                outputs = implied.get(rtype, [])
            if rtype == "genecore:incubation":
                notes.append("hatches a living entity (no item output)")
            machine_recipe_steps.append({
                "id": rid, "type": rtype,
                "required_groups": [sorted(g) for g in groups],
                "outputs": outputs,
                "notes": notes,
            })
        else:
            continue
        outputs = [o for o in outputs if isinstance(o, str)]
        entry = {"id": rid, "type": rtype, "groups": groups, "outputs": outputs, "notes": notes}
        recipes.append(entry)
        for out in outputs:
            by_output[out].append(entry)

    obtainable = {f"genecore:{s}" for s in ("chicken_sample", "cow_sample", "sheep_sample",
                                             "horse_sample", "villager_sample")}

    def group_ok(group: set[str]) -> bool:
        return any(item.startswith("minecraft:") or item in obtainable for item in group)

    changed = True
    iterations = 0
    activated = []
    while changed and iterations < 100:
        iterations += 1
        changed = False
        for entry in recipes:
            if entry["id"] in activated:
                continue
            if all(group_ok(group) for group in entry["groups"] if group):
                activated.append(entry["id"])
                for out in entry["outputs"]:
                    if out not in obtainable:
                        obtainable.add(out)
                        changed = True
    blocked = [r for r in recipes if r["id"] not in activated]
    blocked_machine = [r for r in blocked if r["type"].startswith("genecore:")]
    # A recipe blocked only because its inputs are missing, or because its outputs are blocked:
    # report all; machine input materials must be obtainable for the factory chain.
    for step in machine_recipe_steps:
        if step["id"] in {r["id"] for r in blocked}:
            audit.check(False, f"machine recipe inputs are reachable: {step['id']}", str(step["required_groups"]))

    craftable = {o for r in recipes for o in r["outputs"] if r["id"] in activated}
    # dynamic carriers are items produced by machines or obtained via quest rewards;
    # list registered items that have no recipe/machine source for transparent classification.
    quest_obj = json.loads((DATA / "quest/quests.json").read_text(encoding="utf-8"))
    quest_rewards = set()
    for d in quest_obj.get("quests", []) + quest_obj.get("achievements", []):
        for r in d.get("reward_items", []) or []:
            if r.get("item"):
                quest_rewards.add(r["item"])
    not_obtainable = sorted(i for i in all_ids if i not in obtainable
                            and not i.startswith("minecraft:"))
    quest_only = sorted(i for i in not_obtainable if i in quest_rewards)
    no_recipe_or_reward = sorted(i for i in not_obtainable if i not in quest_rewards)
    # Registered items with recipe sources vs only creative/decorative:
    # report explicitly; only recipe-blocking materials are errors.
    audit.check(not blocked_machine, "all machine processing recipes have reachable input materials",
                str([r["id"] for r in blocked_machine]))
    audit.check(not any(g and next(iter(g)).startswith("#") for r in recipes for g in r["groups"]),
                "no unresolved mod item tag in recipe inputs",
                str([(r["id"], g) for r in recipes for g in r["groups"]
                     if g and next(iter(g)).startswith("#")])[:5])
    core_crafting = [r["id"] for r in recipes if r["type"].startswith("minecraft:crafting")
                     and any(o in {f"genecore:{g}" for g in CORE_GENES} for o in r["outputs"])]
    audit.check(not core_crafting, "no crafting recipe directly outputs the six core genes", str(core_crafting))
    # Stage 18 fixes: two required materials previously had no survival source and blocked
    # hybrid_embryo_crafting / mutation_research_note. Verify both new recipes close the chain.
    for material in ("embryo_capsule", "mutation_marker"):
        hits = [r["id"] for r in recipes if r["type"].startswith("minecraft:crafting")
                and f"genecore:{material}" in r["outputs"]]
        audit.check(f"genecore:{material}" in obtainable and len(hits) == 1,
                    f"Stage 18 survival material has a crafting source: {material}", str(hits))
    for product in ("hybrid_embryo", "mutation_research_note"):
        audit.check(f"genecore:{product}" in obtainable,
                    f"Stage 18 previously dead recipe output is now survival-obtainable: {product}")
    dynamic_sources = {
        "genecore:growth_record": "PortableScannerItem creates GrowthRecordItem stacks on entity scan",
        "genecore:archive_card": "GeneBankBlockEntity + GeneArchiveEntries.archiveCard build carrier from archived entry",
        "genecore:gene_storage_vial": "GeneBankBlockEntity + GeneArchiveEntries.storageVial build carrier from archived entry",
        "genecore:gene_archive_crate": "GeneBankBlockEntity + GeneArchiveEntries.archiveCrate bundles up to 8 entries",
    }
    decorative_creative_only = [
        "genecore:analysis_vial", "genecore:breeding_record", "genecore:dna_record",
        "genecore:field_research", "genecore:gene_discovery", "genecore:gene_sample",
        "genecore:machine_research", "genecore:maturation_vial", "genecore:rare_mutation",
        "genecore:research_flask", "genecore:research_point", "genecore:species_record",
    ]
    # Stage 18 GUI/UX merge: the old tutorial_guide item stays registered for pre-merge saves but
    # is no longer craftable or shown in the creative tab; the tutorial lives in quest_journal.
    legacy_merged_items = ["genecore:tutorial_guide"]
    portable_src = read_java("items/PortableScannerItem.java")
    bank_src = read_java("machine/GeneBankBlockEntity.java")
    archive_src = read_java("bank/GeneArchiveEntries.java")
    dynamic_evidence = {
        "genecore:growth_record": "new ItemStack(ModItems.GROWTH_RECORD.get())" in portable_src,
        "genecore:archive_card": "GeneArchiveEntries.archiveCard(" in bank_src and "new ItemStack(ModItems.ARCHIVE_CARD.get())" in archive_src,
        "genecore:gene_storage_vial": "GeneArchiveEntries.storageVial(" in bank_src and "new ItemStack(ModItems.GENE_STORAGE_VIAL.get())" in archive_src,
        "genecore:gene_archive_crate": "GeneArchiveEntries.archiveCrate(" in bank_src and "new ItemStack(ModItems.GENE_ARCHIVE_CRATE.get())" in archive_src,
    }
    for item_id, ok in dynamic_evidence.items():
        audit.check(ok, f"dynamic runtime source evidence exists: {item_id}")
    known_no_source = set(dynamic_sources) | set(decorative_creative_only) | set(legacy_merged_items)
    unclassified_no_source = sorted(set(no_recipe_or_reward) - known_no_source)
    audit.check(not unclassified_no_source,
                "every item without recipe/machine/quest source is classified as dynamic runtime output, creative-only decorative or legacy merged",
                str(unclassified_no_source))
    audit.check("genecore:tutorial_guide" in legacy_merged_items
                and not (DATA / "recipe/tutorial_guide.json").exists(),
                "legacy tutorial_guide remains registered for old saves but its duplicate recipe is removed",
                str(sorted(set(no_recipe_or_reward) & set(legacy_merged_items))))
    # Stage 18 recipe count must reflect the two gap-fix recipes minus the merged tutorial recipe.
    audit.check(len(recipes) == 83, "survival recipe graph covers 83 JSON recipes (60 crafting + 22 machine + 1 hybrid)",
                str(len(recipes)))
    # Exact 17 machine crafting recipes and 17 loot table self-drops (Stage 17 baseline re-check)
    machine_craftable = {}
    for block in EXPECTED_BLOCKS:
        hits = [r["id"] for r in recipes if r["type"].startswith("minecraft:crafting")
                and f"genecore:{block}" in r["outputs"]]
        machine_craftable[block] = hits
        audit.check(len(hits) == 1, f"exactly one survival crafting recipe for machine: {block}", str(hits))
    return {
        "recipe_count": len(recipes),
        "activation_iterations": iterations,
        "seed_samples": ["chicken_sample", "cow_sample", "sheep_sample", "horse_sample", "villager_sample"],
        "obtainable_count": len([i for i in obtainable if i in all_ids]),
        "registered_items_total": len(all_ids),
        "not_obtainable_by_recipe_or_machine": not_obtainable,
        "quest_reward_only_items": quest_only,
        "dynamic_runtime_source_items": dynamic_sources,
        "dynamic_runtime_evidence": dynamic_evidence,
        "creative_only_decorative_items": decorative_creative_only,
        "unclassified_no_source_items": unclassified_no_source,
        "no_recipe_or_quest_reward": no_recipe_or_reward,
        "blocked_recipes": [r["id"] for r in blocked],
        "blocked_machine_recipes": [r["id"] for r in blocked_machine],
        "machine_crafting_recipes": machine_craftable,
        "machine_steps": machine_recipe_steps,
        "core_gene_crafting_hits": core_crafting,
    }


def audit_tech_tree_stage18(audit: base.Audit) -> dict:
    catalog_src = read_java("genecore/ResearchCatalog.java")
    pattern = re.compile(
        r'new Tech\("([a-z0-9_]+)",\s*Route\.[A-Z_]+,\s*(\d+),\s*List\.of\(([^)]*)\),\s*"([a-z0-9_]+)"\)')
    techs = []
    for m in pattern.finditer(catalog_src):
        tid, cost, prereqs_raw, effect = m.group(1), int(m.group(2)), m.group(3), m.group(4)
        prereqs = re.findall(r'"([a-z0-9_]+)"', prereqs_raw)
        techs.append({"id": tid, "cost": cost, "prerequisites": prereqs, "effect": effect})
    audit.check(len(techs) == 10, "parsed 10 research tech nodes from ResearchCatalog", str(len(techs)))
    ids = [t["id"] for t in techs]
    audit.check(len(ids) == len(set(ids)), "tech ids unique")
    id_set = set(ids)
    topo_ok = True
    seen = set()
    for t in techs:
        for p in t["prerequisites"]:
            audit.check(p in id_set, f"tech prerequisite exists: {t['id']} -> {p}")
            if p not in seen:
                topo_ok = False
        seen.add(t["id"])
    audit.check(topo_ok, "tech list is topologically ordered")
    total_cost = sum(t["cost"] for t in techs)
    audit.check(total_cost == 179, "total tech tree cost is 179 RP", str(total_cost))
    main_text = "\n".join(p.read_text(encoding="utf-8") for p in JAVA.rglob("*.java")
                          if p.name not in ("ResearchCatalog.java",))
    effect_refs = {}
    for t in techs:
        uses = len(re.findall(rf'"{t["id"]}"', main_text))
        effect_refs[t["id"]] = uses
        audit.check(uses >= 1, f"tech id has real effect/reference outside catalog: {t['id']}", str(uses))
    roots = [t["id"] for t in techs if not t["prerequisites"]]
    audit.check(len(roots) == 4, "four independent root technologies", str(roots))
    # RP economy source tokens: Add RP clamped to cap and unlockTech checks cost/prereqs.
    gene_catalog_src = read_java("genecore/GeneCatalog.java")
    gene_count = len(re.findall(r'register\(new Gene\(', gene_catalog_src))
    codex_src = read_java("genecore/CodexData.java")
    audit.check("public void addResearchPoints(int amount)" in codex_src
                and "public boolean spendResearchPoints(int cost)" in codex_src
                and "public boolean unlockTech(String techId)" in codex_src,
                "RP add/spend/unlock entry points exist in CodexData")
    audit.check(gene_count == 21, "GeneCatalog registers 21 genes (8 natural + 6 core + 3 Stage13 + 4 mutation-only)",
                str(gene_count))
    return {
        "tech_count": len(techs), "total_cost": total_cost, "roots": roots,
        "techs": techs, "outside_catalog_reference_counts": effect_refs,
        "gene_count_in_catalog": gene_count,
    }


def audit_perf_compat_stage18(audit: base.Audit, reg: dict) -> dict:
    # Data compatibility tokens: persisted fields are optional/defaulted on load.
    abstract_src = read_java("machine/AbstractMachineBlockEntity.java")
    analyzer_src = read_java("machine/GeneAnalyzerBlockEntity.java")
    scanner_src = read_java("machine/GeneScannerBlockEntity.java")
    incubator_src = read_java("machine/IncubatorBlockEntity.java")
    embryo_inc_src = read_java("machine/EmbryoIncubatorBlockEntity.java")
    codex_src = read_java("genecore/CodexData.java")
    tokens = {
        "old_inventory_resize_on_load": "NonNullList<ItemStack> resized = NonNullList.withSize(expected, ItemStack.EMPTY);" in abstract_src
                and 'this.inventory.deserializeNBT(registries, tag.getCompound("inventory"));' in abstract_src,
        "analyzer_completed_sample_persisted": "sample_completed" in analyzer_src
                and "completedSample" in analyzer_src,
        "scanner_completed_target_persisted": "target_completed" in scanner_src
                and "completedTarget" in scanner_src,
        "embryo_refund_fields_persisted": "refund_sample" in embryo_inc_src and "refund_material" in embryo_inc_src,
        "codex_optional_fields": codex_src.count("optionalFieldOf(") >= 10,
        "incubator_hatch_failure_safe": "if (this.hatch(level, embryo, species, genes, above))" in incubator_src,
        "machine_owner_uuid_load": "parseUuid" in abstract_src,
    }
    for k, v in tokens.items():
        audit.check(v, f"compatibility/migration source token: {k}")
    # Server-authoritative packet handlers in ModNetwork: every playToServer handler must guard
    # context.player() instanceof ServerPlayer; machine action handlers additionally check the
    # exact open Menu; playToClient handlers only update client caches/screens.
    network_src = read_java("network/ModNetwork.java")
    payload_classes = sorted(p.name for p in (JAVA / "network").glob("*Payload.java"))
    server_guards = network_src.count("context.player() instanceof ServerPlayer")
    menu_checks = network_src.count("player.containerMenu instanceof")
    client_handlers = network_src.count("context.enqueueWork(() -> com.genecore.client.")
    enqueue_count = network_src.count("context.enqueueWork")
    audit.check(len(payload_classes) == 18, "18 network payload record classes", str(len(payload_classes)))
    audit.check(server_guards == 13, "13 C2S handlers guard context.player() as ServerPlayer", str(server_guards))
    audit.check(client_handlers == 5, "5 S2C handlers update client-side state only", str(client_handlers))
    audit.check(enqueue_count == server_guards + client_handlers,
                "all enqueueWork handlers are either ServerPlayer-guarded C2S or client-only S2C",
                f"enqueue={enqueue_count} c2s={server_guards} s2c={client_handlers}")
    audit.check(menu_checks >= 7, "machine-action C2S handlers validate the open Menu instance",
                str(menu_checks))
    # Static performance evidence
    events_src = read_java("genecore/GeneCoreEvents.java")
    growth_src = read_java("genecore/GrowthSystem.java")
    natural_src = read_java("genecore/NaturalMutationService.java")
    perf_tokens = {
        "only_entity_tick_listener": "EntityTickEvent.Post" in events_src,
        "growth_sync_only_on_stage_change": "syncIfChanged" in events_src and "stageOf" in growth_src,
        "natural_mutation_chunk_local": "ChunkPos" in natural_src or "AABB" in natural_src,
        "local_aabb_queries": "AABB" in natural_src,
        "no_world_get_all_entities": "getAllEntities(" not in "\n".join(
            p.read_text(encoding="utf-8") for p in JAVA.rglob("*.java")),
    }
    for k, v in perf_tokens.items():
        audit.check(v, f"performance source token: {k}")
    return {
        "compatibility_tokens": tokens,
        "payload_classes": payload_classes,
        "network_handler_audit": {
            "payload_record_classes": len(payload_classes),
            "c2s_server_player_guards": server_guards,
            "c2s_menu_instance_checks": menu_checks,
            "s2c_client_only_handlers": client_handlers,
            "enqueue_work_total": enqueue_count,
        },
        "performance_tokens": perf_tokens,
        "manual_perf_notes": [
            "GeneCoreEvents.onEntityTick visits every AgeableMob each tick and calls GrowthSystem.syncIfChanged; "
            "it only calls entity.setData when the 3-stage status changes, so no block/entity sync packet is sent each tick.",
            "NaturalMutationService runs only on FinalizeSpawn with config chance, persists a per-mob roll-done tag "
            "and uses a chunk-local AABB mutant count limit; no per-tick world scan.",
            "AutomationControllerBlockEntity queries six adjacent block capabilities per tick with 8 transfer cap "
            "and a 4-tick/128-entry AutomationLoopGuard.",
            "No unbounded getAllEntities call sites exist; getEntities call sites are chunk/area-local (see base audit).",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", default=str(STAGE18_OUT))
    args = parser.parse_args()

    audit = base.Audit()
    reg = base.parse_registrations(audit)
    resources = base.audit_resources(audit, reg)
    recipes = base.audit_recipes(audit, reg)
    quests = base.audit_quests(audit)
    config = base.audit_config(audit)
    quality = base.audit_code_quality(audit)
    stage16 = base.audit_stage16_integration(audit, reg, recipes, config)
    stage17 = base.audit_stage17(audit, reg, recipes)

    fixes = audit_stage18_fixes(audit)
    res18 = audit_resources_stage18(audit, resources)
    quest_events = audit_quest_events_stage18(audit, reg)
    survival = audit_survival_stage18(audit, reg)
    tech = audit_tech_tree_stage18(audit)
    perf = audit_perf_compat_stage18(audit, reg)

    reg_out = {k: v for k, v in reg.items() if not k.startswith("_")}
    report = {
        "stage": 18,
        "project_root": ROOT.as_posix(),
        "summary": {
            "error_count": len(audit.errors),
            "warning_count": len(audit.warnings),
            "check_count": audit.checks,
            "errors": audit.errors,
            "warnings": audit.warnings,
            "infos": audit.infos,
        },
        "registries": reg_out,
        "resources": resources,
        "resource_integrity_stage18": res18,
        "recipes": recipes,
        "quests": quests,
        "quest_events_stage18": quest_events,
        "config": config,
        "code_quality": quality,
        "stage16_integration": stage16,
        "stage17_survival_automation": stage17,
        "stage18_fixes": fixes,
        "survival_graph_stage18": survival,
        "tech_tree_stage18": tech,
        "performance_compat_stage18": perf,
    }
    out_path = Path(args.output)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Stage18 final audit: errors={len(audit.errors)} warnings={len(audit.warnings)} "
          f"checks={audit.checks} -> {out_path}")
    for err in audit.errors[:40]:
        print("ERROR:", err["check"], err.get("detail", ""))
    for warn in audit.warnings[:30]:
        print("WARN:", warn["check"], warn.get("detail", ""))
    return 1 if audit.errors else 0


if __name__ == "__main__":
    sys.exit(main())
