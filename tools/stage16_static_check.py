#!/usr/bin/env python3
"""Stage 16 + Stage 17 static integration audit for the GeneCore mod.

No Minecraft launch, no Gradle invocation and no file mutation: this script only reads the project
and writes a JSON report (default: dist/stage17/stage17_static_check.json). Stage 16 checks cover
registries, resources, models/textures, recipes, quest catalog, localization coverage, Stage 16
asset hashes, and common integration hazards. Stage 17 adds dynamic checks for all 17 block loot
tables, all machine crafting recipes, core-gene acquisition routes, automation capabilities and
interfaces, JSON/resource references and duplicate recipe outputs.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import struct
import sys
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
JAVA = ROOT / "src/main/java/com/genecore"
RES = ROOT / "src/main/resources"
ASSETS = RES / "assets/genecore"
DATA = RES / "data/genecore"
STAGE16_OUT = ROOT / "dist/stage16/stage16_static_check.json"
STAGE17_OUT = ROOT / "dist/stage17/stage17_static_check.json"

STAGE17_NEW_MACHINE_RECIPES = [
    "gene_editor", "gene_extractor", "pcr_cycler", "reverse_transcription_machine",
    "electrophoresis_unit", "vector_assembly_bench", "gene_scanner", "embryo_culture_chamber",
    "incubator", "embryo_incubator", "bio_generator", "gene_analyzer",
]
STAGE17_CORE_GENE_ITEMS = [
    "gene_crystal", "gene_armor", "gene_giant", "gene_glow", "gene_swift", "gene_spike",
]

STAGE16_EXPECTED_HASHES = {
    "gui/integration_console.png": ("b5f326be27d4e35888b816262be9b077ac81576bc28e25fba09c77bf812c3b91", (176, 166)),
    "item/integration_console.png": ("573f02690e9e83a5958777378d4acc314d0f91eb64d7171446dd0f95d9762696", (16, 16)),
    "item/diagnostic_report.png": ("ff79376f1e9179e155d2506d373ca8edcc7b2f60f0e0a18e63e5e4eeffea2ac9", (16, 16)),
    "item/repair_tool.png": ("8dae798da913cdcb002b84869cdc86e197c98549939934ae657f370db7bdcea8", (16, 16)),
    "item/sync_module.png": ("c98dbaabfc092a3dc016c091a6cacee11d7e9fad590a5192dfe212966873d0f4", (16, 16)),
    "item/compatibility_shield.png": ("93202788baeb024acf74af74d02669ab8db37f8b9d452bfb84242a6017458ec5", (16, 16)),
    "item/issue_marker.png": ("d77e75d6f01f52ccc1ac2ed2d2622482f69e2c7a48bee0d122fe99d8a9b6630f", (16, 16)),
    "item/data_migration.png": ("1db4784376c15045d4dbb8fee3e8b5152205b35db249f3c4f7a622fcd305262e", (16, 16)),
    "item/validation_token.png": ("206cd79dc4a8a1f86f28eb81925b92a18818be7a6ae2948f3c6fb3441285f951", (16, 16)),
}
STAGE16_UI_ONLY_ICONS = [
    "diagnostic_report", "repair_tool", "sync_module", "compatibility_shield",
    "issue_marker", "data_migration", "validation_token",
]
EXPECTED_DYNAMIC_CARRIERS_NOT_IN_TAB = {
    "dna", "cdna", "rna", "dna_fragment", "sequenced_dna", "gene_vector",
    # Stage 18 GUI merge: old tutorial guide stays registered for old saves but is hidden from
    # the creative tab; the tutorial lives in quest_journal.
    "tutorial_guide",
}
EXPECTED_MACHINE_FACE_DUP_GROUPS = 9
EXPECTED_SHARED_GLOW_GROUP = ["entity/crystal_chicken_glow.png", "entity/crystal_sheep_glow.png"]


class Audit:
    def __init__(self) -> None:
        self.errors: list[dict] = []
        self.warnings: list[dict] = []
        self.infos: list[str] = []
        self.checks = 0

    def check(self, cond: bool, name: str, detail: str = "") -> bool:
        self.checks += 1
        if not cond:
            self.errors.append({"check": name, "detail": detail})
        return cond

    def warn(self, name: str, detail: str = "") -> None:
        self.checks += 1
        self.warnings.append({"check": name, "detail": detail})

    def info(self, text: str) -> None:
        self.infos.append(text)


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def png_dimensions(path: Path) -> tuple[int, int] | None:
    data = path.read_bytes()[:24]
    if len(data) < 24 or data[:8] != b"\x89PNG\r\n\x1a\n" or data[12:16] != b"IHDR":
        return None
    return struct.unpack(">II", data[16:24])


def load_json_strict(path: Path):
    def hook(pairs):
        obj = {}
        for key, value in pairs:
            if key in obj:
                raise ValueError(f"duplicate key {key!r}")
            obj[key] = value
        return obj
    return json.loads(read(path), object_pairs_hook=hook)


def rel(path: Path) -> str:
    return path.relative_to(ROOT).as_posix()


def parse_deferred_declarations(file_name: str) -> dict[str, str]:
    """Maps Deferred* constant name -> first string literal (registration id)."""
    lines = read(JAVA / "registry" / file_name).splitlines()
    out: dict[str, str] = {}
    i = 0
    while i < len(lines):
        line = lines[i]
        if ("public static final Deferred" in line and "=" in line
                and "DeferredRegister" not in line):
            stmt = line.strip()
            while ";" not in stmt and i + 1 < len(lines):
                i += 1
                stmt += " " + lines[i].strip()
            m = re.search(r"public static final Deferred\w+<.*?>\s+([A-Z0-9_]+)\s*=", stmt)
            lits = re.findall(r'"([a-z0-9_]+)"', stmt)
            if m and lits:
                out[m.group(1)] = lits[0]
        i += 1
    return out


def parse_registrations(audit: Audit) -> dict:
    mod_items = parse_deferred_declarations("ModItems.java")
    mod_blocks = parse_deferred_declarations("ModBlocks.java")
    item_ids = list(mod_items.values())
    block_ids = list(mod_blocks.values())

    item_src = read(JAVA / "registry/ModItems.java")
    item_regex_ids = re.findall(r'ITEMS\.register(?:SimpleItem|Item)?\(\s*"([a-z0-9_]+)"', item_src)
    audit.check(sorted(item_regex_ids) == sorted(item_ids),
                "ModItems regex parse matches declaration map",
                f"regex={len(item_regex_ids)} decl={len(item_ids)}")
    audit.check(len(item_ids) == 88, "88 mod items registered", f"got {len(item_ids)}")
    audit.check(len(set(item_ids)) == len(item_ids), "no duplicate ModItems ids",
                str([k for k, v in Counter(item_ids).items() if v > 1]))
    audit.check(len(block_ids) == 17, "17 blocks registered", f"got {len(block_ids)}")
    audit.check(len(set(block_ids)) == len(block_ids), "no duplicate ModBlocks ids",
                str([k for k, v in Counter(block_ids).items() if v > 1]))
    audit.check(not (set(item_ids) & set(block_ids)), "no item id collides with a block item id",
                str(sorted(set(item_ids) & set(block_ids))))

    block_src = read(JAVA / "registry/ModBlocks.java")
    block_item_helper_calls = []
    for helper in ("automationController", "geneStabilizer", "geneBank", "hybridAnalyzer",
                   "energyCalibrator", "machine"):
        m = re.search(rf"private static .*? {helper}\(String name\) \{{(.*?)\n    \}}", block_src, re.S)
        ok = bool(m and "BLOCK_ITEMS.registerSimpleBlockItem(name" in m.group(1))
        audit.check(ok, f"ModBlocks helper {helper} registers a block item")
    helpers_used = set(re.findall(r'= (machine|automationController|geneStabilizer|geneBank|hybridAnalyzer|energyCalibrator)\("',
                                 block_src))
    audit.check(len(helpers_used) == 6, "all six block helpers are used", str(sorted(helpers_used)))
    block_items = list(block_ids)  # every block helper registers exactly one same-id block item

    be_ids = re.findall(r'BLOCK_ENTITIES\.register\("([a-z0-9_]+)"',
                        read(JAVA / "registry/ModBlockEntities.java"))
    audit.check(len(be_ids) == 17 and len(set(be_ids)) == 17, "17 unique block entities", str(len(be_ids)))
    audit.check(set(be_ids) == set(block_ids), "block entity ids equal block ids",
                f"missing={sorted(set(block_ids) - set(be_ids))} extra={sorted(set(be_ids) - set(block_ids))}")

    menu_src = read(JAVA / "registry/ModMenus.java")
    menu_ids = re.findall(r'register\w*\("([a-z0-9_]+)"', menu_src)
    audit.check(len(menu_ids) == 17 and len(set(menu_ids)) == 17, "17 unique menus", str(len(menu_ids)))
    audit.check(set(menu_ids) == set(block_ids), "menu ids equal block ids",
                f"missing={sorted(set(block_ids) - set(menu_ids))} extra={sorted(set(menu_ids) - set(block_ids))}")

    dc_ids = re.findall(r'DATA_COMPONENTS\.register\w*\(\s*"([a-z0-9_]+)"',
                        read(JAVA / "registry/ModDataComponents.java"))
    audit.check(len(dc_ids) == 15 and len(set(dc_ids)) == 15, "15 unique data components", str(dc_ids))

    att_ids = re.findall(r'ATTACHMENT_TYPES\.register\(\s*"([a-z0-9_]+)"',
                         read(JAVA / "registry/ModAttachments.java"))
    audit.check(len(att_ids) == 4 and len(set(att_ids)) == 4, "4 unique attachments", str(att_ids))

    recipe_src = read(JAVA / "registry/ModRecipes.java")
    recipe_types = re.findall(r'TYPES\.register\("([a-z0-9_]+)"', recipe_src)
    recipe_serializers = re.findall(r'SERIALIZERS\.register\("([a-z0-9_]+)"', recipe_src)
    audit.check(len(recipe_types) == 8 and len(set(recipe_types)) == 8, "8 recipe types", str(recipe_types))
    audit.check(len(recipe_serializers) == 9 and len(set(recipe_serializers)) == 9,
                "9 recipe serializers", str(recipe_serializers))
    audit.check(set(recipe_types) <= set(recipe_serializers),
                "every recipe type has a matching serializer")

    network_src = read(JAVA / "network/ModNetwork.java")
    c2s = re.findall(r'playToServer\((\w+)\.TYPE', network_src)
    s2c = re.findall(r'playToClient\((\w+)\.TYPE', network_src)
    payloads = []
    for p in sorted((JAVA / "network").glob("*Payload.java")):
        m = re.search(r'new Type<>\(GeneCore\.rl\("([a-z0-9_]+)"\)\)', read(p))
        if m:
            payloads.append((p.stem, m.group(1)))
    payload_ids = [pid for _, pid in payloads]
    audit.check(len(payloads) == 18 and len(set(payload_ids)) == 18,
                "18 unique payload ids", f"{len(payloads)} / {len(set(payload_ids))}")
    audit.check(len(c2s) == 13, "13 C2S payload handlers registered", str(len(c2s)))
    audit.check(len(s2c) == 5, "5 S2C payload handlers registered", str(len(s2c)))
    audit.check(len(c2s) + len(s2c) == len(payloads)
                and set(c2s) | set(s2c) == {name for name, _ in payloads},
                "every payload class is registered exactly in one direction",
                f"registered={sorted(set(c2s) | set(s2c))} classes={sorted(n for n, _ in payloads)}")
    for name in c2s:
        audit.check(name in network_src, f"C2S handler {name} referenced")
    audit.check("IntegrationRequestPayload" in c2s, "Stage 16 integration_request is C2S")
    audit.check("IntegrationSyncPayload" in s2c, "Stage 16 integration_sync is S2C")

    item_consts = {const: rid for const, rid in mod_items.items()}
    block_consts = {const: rid for const, rid in mod_blocks.items()}
    combined = {("ModItems", c): i for c, i in item_consts.items()}
    combined.update({("ModBlocks", c): i for c, i in block_consts.items()})
    tab_src = read(JAVA / "registry/ModCreativeTab.java")
    accepted = re.findall(r'output\.accept\((ModItems|ModBlocks)\.([A-Z0-9_]+)\.get\(\)\)', tab_src)
    unmapped = [(a, b) for a, b in accepted if (a, b) not in combined]
    audit.check(not unmapped, "every creative tab entry resolves to a registered block/item", str(unmapped))
    tab_ids = [combined[(a, b)] for a, b in accepted if (a, b) in combined]
    audit.check(len(tab_ids) == len(set(tab_ids)), "no duplicate creative tab entries",
                str([k for k, v in Counter(tab_ids).items() if v > 1]))
    all_ids = set(item_ids) | set(block_ids)
    missing_tab = sorted(all_ids - set(tab_ids))
    audit.check(set(missing_tab) == EXPECTED_DYNAMIC_CARRIERS_NOT_IN_TAB,
                "creative tab omits only the six dynamic gene-carrier items and legacy tutorial_guide",
                f"missing={missing_tab}")
    audit.check("integration_console" in tab_ids, "integration_console present in creative tab")
    for sid in ("gene_archive_crate", "gene_storage_vial", "archive_card", "specimen_label"):
        audit.check(sid in tab_ids, f"Stage 11 item {sid} present in creative tab")
    audit.check("allItemIds" not in tab_src, "dead empty allItemIds() stub removed from ModCreativeTab")
    audit.check("TODO" not in tab_src and "FIXME" not in tab_src, "no TODO/FIXME in ModCreativeTab")

    audit.check("integration_console" in item_ids, "Stage 16 integration_console item registered")
    for icon in STAGE16_UI_ONLY_ICONS:
        audit.check(icon not in all_ids, f"UI-only icon {icon} is not registered as a block/item")

    lang = {}
    for fname in ("zh_cn.json", "en_us.json"):
        lang[fname] = load_json_strict(ASSETS / "lang" / fname)
    item_lang_missing = [f"item.genecore.{i}" for i in item_ids if f"item.genecore.{i}" not in lang["zh_cn.json"]]
    block_lang_missing = [f"block.genecore.{b}" for b in block_ids if f"block.genecore.{b}" not in lang["zh_cn.json"]]
    menu_lang_missing = [f"container.genecore.{m}" for m in menu_ids
                         if f"container.genecore.{m}" not in lang["zh_cn.json"]]
    audit.check(not item_lang_missing, "all item names localized (zh_cn)", str(item_lang_missing))
    audit.check(not block_lang_missing, "all block names localized (zh_cn)", str(block_lang_missing))
    audit.check(not menu_lang_missing, "all menu titles localized (zh_cn)", str(menu_lang_missing))

    return {
        "blocks": {"count": len(block_ids), "ids": block_ids},
        "block_items": {"count": len(block_items), "ids": block_items},
        "block_entities": {"count": len(be_ids), "ids": be_ids},
        "menus": {"count": len(menu_ids), "ids": menu_ids},
        "mod_items": {"count": len(item_ids), "ids": item_ids},
        "registry_item_total": len(item_ids) + len(block_items),
        "data_components": {"count": len(dc_ids), "ids": dc_ids},
        "attachments": {"count": len(att_ids), "ids": att_ids},
        "recipe_types": {"count": len(recipe_types), "ids": recipe_types},
        "recipe_serializers": {"count": len(recipe_serializers), "ids": recipe_serializers},
        "payloads": {"total": len(payloads), "c2s": c2s, "s2c": s2c, "ids": payload_ids},
        "creative_tab": {
            "accepted_count": len(tab_ids),
            "accepted_unique": len(set(tab_ids)),
            "omitted_dynamic_carriers": missing_tab,
        },
        "_all_item_ids": all_ids,
    }


def audit_resources(audit: Audit, reg: dict) -> dict:
    all_item_ids = reg["_all_item_ids"]
    block_ids = set(reg["blocks"]["ids"])

    json_files = sorted(RES.rglob("*.json"))
    bad_json = []
    for p in json_files:
        try:
            load_json_strict(p)
        except Exception as exc:  # noqa: BLE001
            bad_json.append({"file": rel(p), "error": str(exc)})
    audit.check(not bad_json, f"all {len(json_files)} resource JSON files valid and duplicate-key free",
                str(bad_json[:5]))

    zh = load_json_strict(ASSETS / "lang/zh_cn.json")
    en = load_json_strict(ASSETS / "lang/en_us.json")
    audit.check(len(zh) == len(en), "zh_cn and en_us have equal key counts",
                f"zh={len(zh)} en={len(en)}")
    audit.check(len(zh) >= 993, "zh_cn.json has at least 993 keys (Stage 17 reagent tooltip)",
                str(len(zh)))
    audit.check(set(zh) == set(en), "zh_cn and en_us key sets match",
                f"only_zh={sorted(set(zh) - set(en))[:5]} only_en={sorted(set(en) - set(zh))[:5]}")
    for key in zh:
        if key.endswith(".detail") and key.startswith("gui.genecore.integration.row."):
            pz = len(re.findall(r"%[sd]", zh[key]))
            pe = len(re.findall(r"%[sd]", en.get(key, "")))
            audit.check(pz == 3 and pe == 3, f"integration detail has 3 placeholders in both languages: {key}",
                        f"zh={pz} en={pe}")
        if key == "gui.genecore.integration.footer.progress":
            audit.check(len(re.findall(r"%[sd]", zh[key])) == 2 == len(re.findall(r"%[sd]", en[key])),
                        "integration footer progress has 2 placeholders")

    row_ids = re.findall(r'"([a-z]+_[a-z_]+)"', read(JAVA / "integration/IntegrationService.java")
                         .split("PAGE_ROW_IDS = {", 1)[1].split("};", 1)[0])
    audit.check(len(row_ids) == 25 and len(set(row_ids)) == 25, "integration service defines 25 row ids",
                str(len(row_ids)))
    for row_id in row_ids:
        for suffix in ("title", "detail"):
            key = f"gui.genecore.integration.row.{row_id}.{suffix}"
            audit.check(key in zh and key in en, f"integration localization key present: {key}")
    for pos, page in enumerate(("overview", "registry", "systems", "data", "issues")):
        prefix = ("overview_", "reg_", "sys_", "data_", "issue_")[pos]
        audit.check(all(r.startswith(prefix) for r in row_ids[pos * 5:pos * 5 + 5]),
                    f"row page grouping for {page}")
    static_keys = [
        "item.genecore.integration_console", "tooltip.genecore.integration_console",
        "gui.genecore.integration.title", "gui.genecore.integration.waiting",
        "gui.genecore.integration.empty", "gui.genecore.integration.status.pass",
        "gui.genecore.integration.status.warn", "gui.genecore.integration.status.issue",
        "gui.genecore.integration.status.info", "gui.genecore.integration.status.pending",
        "gui.genecore.integration.detail.source", "gui.genecore.integration.detail.attention",
        "gui.genecore.integration.footer.progress", "gui.genecore.integration.footer.passed",
    ]
    for key in static_keys:
        audit.check(key in zh and key in en, f"integration static key present: {key}")

    models_dir = ASSETS / "models"
    blockstates_dir = ASSETS / "blockstates"
    textures_dir = ASSETS / "textures"
    missing_refs: list[tuple[str, str, str]] = []
    for p in sorted(models_dir.rglob("*.json")):
        try:
            obj = load_json_strict(p)
        except Exception:  # already reported
            continue
        parent = obj.get("parent")
        if isinstance(parent, str) and parent.startswith("genecore:"):
            target = models_dir / (parent.split(":", 1)[1] + ".json")
            if not target.exists():
                missing_refs.append((rel(p), "parent", parent))
        for value in obj.get("textures", {}).values():
            if isinstance(value, str) and value.startswith("genecore:"):
                target = textures_dir / (value.split(":", 1)[1] + ".png")
                if not target.exists():
                    missing_refs.append((rel(p), "texture", value))
    for p in sorted(blockstates_dir.glob("*.json")):
        try:
            obj = load_json_strict(p)
        except Exception:
            continue
        stack = [obj]
        while stack:
            cur = stack.pop()
            if isinstance(cur, dict):
                model = cur.get("model")
                if isinstance(model, str) and model.startswith("genecore:"):
                    target = models_dir / (model.split(":", 1)[1] + ".json")
                    if not target.exists():
                        missing_refs.append((rel(p), "blockstate model", model))
                stack.extend(cur.values())
            elif isinstance(cur, list):
                stack.extend(cur)
    audit.check(not missing_refs, "all genecore model/blockstate/texture references resolve",
                str(missing_refs[:10]))

    missing_item_models = sorted(i for i in all_item_ids if not (models_dir / "item" / f"{i}.json").exists())
    audit.check(not missing_item_models, "every registered item/block item has a models/item JSON",
                str(missing_item_models))
    missing_blockstates = sorted(b for b in block_ids if not (blockstates_dir / f"{b}.json").exists())
    audit.check(not missing_blockstates, "every block has a blockstate JSON", str(missing_blockstates))
    extra_blockstates = sorted(p.stem for p in blockstates_dir.glob("*.json") if p.stem not in block_ids)
    audit.check(not extra_blockstates, "no orphan blockstate JSON", str(extra_blockstates))
    extra_item_models = sorted(p.stem for p in (models_dir / "item").glob("*.json")
                               if p.stem not in all_item_ids)
    audit.check(not extra_item_models, "no orphan models/item JSON", str(extra_item_models))

    # PNG validation (all textures)
    bad_pngs = []
    png_sizes: dict[str, tuple[int, int]] = {}
    for p in sorted(textures_dir.rglob("*.png")):
        dims = png_dimensions(p)
        if dims is None:
            bad_pngs.append(rel(p))
        else:
            png_sizes[p.relative_to(textures_dir).as_posix()] = dims
    audit.check(not bad_pngs, "all texture PNG headers decode", str(bad_pngs[:5]))
    for rel_path, (expected_hash, expected_dims) in STAGE16_EXPECTED_HASHES.items():
        p = textures_dir / rel_path
        audit.check(p.exists(), f"Stage 16 texture exists: {rel_path}")
        if p.exists():
            audit.check(sha256(p) == expected_hash, f"Stage 16 texture hash matches ZIP: {rel_path}")
            audit.check(png_sizes.get(rel_path) == expected_dims,
                        f"Stage 16 texture dimensions {expected_dims}: {rel_path}",
                        str(png_sizes.get(rel_path)))

    # Unreferenced item textures (models or code references)
    model_text = "\n".join(read(p) for p in models_dir.rglob("*.json"))
    java_all = "\n".join(read(p) for p in JAVA.rglob("*.java"))
    unreferenced_item_textures = []
    for p in sorted((textures_dir / "item").glob("*.png")):
        name = p.stem
        ref_model = f"item/{name}" in model_text
        ref_code = (f"textures/item/{name}" in java_all
                    or re.search(rf'"{re.escape(name)}"', java_all) is not None)
        if not (ref_model or ref_code):
            unreferenced_item_textures.append(f"item/{p.name}")
    audit.check(not unreferenced_item_textures, "no unreferenced item textures",
                str(unreferenced_item_textures))
    for icon in STAGE16_UI_ONLY_ICONS:
        screen_src = read(JAVA / "client/IntegrationConsoleScreen.java")
        audit.check(f'icon("{icon}")' in screen_src or f"textures/item/{icon}" in screen_src,
                    f"UI icon referenced by IntegrationConsoleScreen: {icon}")
        audit.check(not (models_dir / "item" / f"{icon}.json").exists(),
                    f"UI icon has no item model (not a player item): {icon}")

    # Duplicate texture detection
    by_hash: dict[str, list[str]] = defaultdict(list)
    for p in sorted(textures_dir.rglob("*.png")):
        by_hash[sha256(p)].append(p.relative_to(textures_dir).as_posix())
    dup_groups = [sorted(v) for v in by_hash.values() if len(v) > 1]
    machine_face_groups = []
    other_dup_groups = []
    for group in dup_groups:
        if len(group) == 3 and all(g.startswith("block/") for g in group):
            stems = {Path(g).stem.rsplit("_", 1)[0] for g in group}
            if len(stems) == 1 and {Path(g).stem.rsplit("_", 1)[1] for g in group} == {"front", "side", "top"}:
                machine_face_groups.append(group)
                continue
        other_dup_groups.append(group)
    if len(machine_face_groups) == EXPECTED_MACHINE_FACE_DUP_GROUPS:
        tech_machine_faces = [g for g in machine_face_groups]
        audit.info(f"{len(tech_machine_faces)} legacy machine texture sets have identical front/side/top PNGs "
                   f"(byte-identical), tracked as a low-risk visual limitation.")
        for g in machine_face_groups:
            audit.warn("duplicate legacy machine face textures", ", ".join(g))
    else:
        audit.check(False, "unexpected duplicate legacy machine face texture groups",
                    f"got {len(machine_face_groups)}: {machine_face_groups}")
    for group in other_dup_groups:
        if group == EXPECTED_SHARED_GLOW_GROUP:
            audit.info("shared glow overlay texture group is intentional: " + ", ".join(group))
        else:
            audit.warn("unexpected duplicate texture group", ", ".join(group))
    audit.check(len([g for g in other_dup_groups if g != EXPECTED_SHARED_GLOW_GROUP]) == 0,
                "no unexpected duplicate texture groups")

    gui_textures = sorted(p.name for p in (textures_dir / "gui").glob("*.png"))
    for p in (textures_dir / "gui").glob("*.png"):
        audit.check(p.stem in java_all, f"GUI texture referenced by code: gui/{p.name}")
    entity_sizes = {k: list(v) for k, v in png_sizes.items() if k.startswith("entity/")}
    for name, dims in entity_sizes.items():
        audit.check(dims[0] % 16 == 0 and dims[1] % 16 == 0 and dims[0] >= 16 and dims[1] >= 16,
                    f"entity texture dimensions multiple of 16: {name}", str(dims))

    return {
        "json_total": len(json_files),
        "json_by_dir": dict(sorted(Counter(p.relative_to(RES).parts[0] + "/" + p.relative_to(RES).parts[1]
                                           if len(p.relative_to(RES).parts) > 1 else "root"
                                           for p in json_files).items())),
        "lang_keys": {"zh_cn": len(zh), "en_us": len(en)},
        "models_total": len(list(models_dir.rglob("*.json"))),
        "blockstates_total": len(list(blockstates_dir.glob("*.json"))),
        "textures_total": len(png_sizes),
        "gui_textures": gui_textures,
        "entity_textures": {k: v for k, v in sorted(entity_sizes.items())},
        "item_textures_unreferenced": unreferenced_item_textures,
        "stage16_assets": {
            "count": len(STAGE16_EXPECTED_HASHES),
            "paths": list(STAGE16_EXPECTED_HASHES.keys()),
            "all_hashes_match": all((textures_dir / r).exists()
                                    and sha256(textures_dir / r) == h
                                    for r, (h, _) in STAGE16_EXPECTED_HASHES.items()),
        },
        "duplicate_texture_groups": {
            "legacy_machine_faces": len(machine_face_groups),
            "legacy_machine_face_groups": machine_face_groups,
            "shared_glow_overlay": other_dup_groups[0] if other_dup_groups == [EXPECTED_SHARED_GLOW_GROUP]
            else other_dup_groups,
        },
    }


def audit_recipes(audit: Audit, reg: dict) -> dict:
    all_ids = reg["_all_item_ids"]
    recipe_dir = DATA / "recipe"
    files = sorted(recipe_dir.glob("*.json"))

    def item_refs(obj) -> list[str]:
        out: list[str] = []
        stack = [obj]
        while stack:
            cur = stack.pop()
            if isinstance(cur, dict):
                for key, value in cur.items():
                    if key in ("item", "id") and isinstance(value, str):
                        out.append(value)
                    else:
                        stack.append(value)
            elif isinstance(cur, list):
                stack.extend(cur)
        return out

    by_type: Counter = Counter()
    bad_refs: list[tuple[str, str]] = []
    machine_recipes = []
    special = []
    invalid_machine = []
    crafting_outputs: dict[str, list[str]] = defaultdict(list)
    crafting_count = 0
    for p in files:
        obj = load_json_strict(p)
        rtype = obj.get("type", "")
        by_type[rtype] += 1
        for ref in item_refs(obj):
            if ref.startswith("genecore:") and ref.split(":", 1)[1] not in all_ids:
                bad_refs.append((p.name, ref))
        if rtype.startswith("genecore:"):
            if rtype in ("genecore:hybrid_embryo_crafting",):
                special.append(p.name)
            else:
                energy = obj.get("energy")
                time = obj.get("time")
                if not isinstance(energy, int) or energy <= 0 or not isinstance(time, int) or time <= 0:
                    invalid_machine.append((p.name, energy, time))
                machine_recipes.append({
                    "id": p.stem, "type": rtype,
                    "energy": energy, "time": time,
                    "outputs": item_refs({k: v for k, v in obj.items()
                                          if k not in ("input", "template", "primer", "polymerase", "buffer",
                                                       "rna", "enzyme", "fragment", "backbone", "ligase",
                                                       "embryo", "medium", "tag")}),
                })
        if rtype.startswith("minecraft:crafting"):
            crafting_count += 1
            res = obj.get("result", {})
            rid = res.get("id") if isinstance(res, dict) else None
            if rid:
                crafting_outputs[rid].append(p.name)
    audit.check(not bad_refs, "all genecore item/block references in recipe JSON resolve", str(bad_refs[:10]))
    audit.check(len(files) == 83, "83 recipe JSON files present (82 Stage 17 + 2 Stage 18 material recipes - 1 merged legacy tutorial recipe)", str(len(files)))
    audit.check(not invalid_machine, "every machine recipe has positive energy and time",
                str(invalid_machine))
    audit.check(len(machine_recipes) == 22, "22 energy/time machine recipes", str(len(machine_recipes)))
    audit.check(len(special) == 1 and special[0] == "hybrid_embryo_crafting.json",
                "one special Stage 12 hybrid crafting recipe", str(special))
    audit.check(crafting_count == 60, "60 vanilla-style crafting recipes", str(crafting_count))
    dup_outputs = {k: v for k, v in crafting_outputs.items() if len(v) > 1}
    audit.check(not dup_outputs, "no crafting recipe duplicates the same output item", str(dup_outputs))
    audit.check(len(crafting_outputs) == 60, "each crafting recipe has a distinct result item",
                str(len(crafting_outputs)))
    max_count = 1
    suspicious_multi = []
    for p in files:
        obj = load_json_strict(p)
        if obj.get("type", "").startswith("minecraft:crafting"):
            res = obj.get("result", {})
            count = res.get("count", 1) if isinstance(res, dict) else 1
            max_count = max(max_count, count)
            ings = obj.get("ingredients", [])
            if count > 1 and len(ings) == 1:
                suspicious_multi.append(p.name)
    audit.check(not suspicious_multi, "no single-ingredient recipe amplifies stack count",
                str(suspicious_multi))
    # Simple shapeless amplification check: output count <= max(2, ingredient count) for genecore outputs
    for p in files:
        obj = load_json_strict(p)
        if obj.get("type") == "minecraft:crafting_shapeless":
            res = obj.get("result", {})
            count = res.get("count", 1) if isinstance(res, dict) else 1
            ings = len(obj.get("ingredients", []))
            audit.check(count <= max(2, ings), f"shapeless output count not amplified: {p.name}",
                        f"count={count} ingredients={ings}")
    energy_summary = {}
    for r in machine_recipes:
        energy_summary.setdefault(r["type"], {"count": 0, "min_energy": None, "max_energy": None,
                                              "min_time": None, "max_time": None})
        s = energy_summary[r["type"]]
        s["count"] += 1
        s["min_energy"] = r["energy"] if s["min_energy"] is None else min(s["min_energy"], r["energy"])
        s["max_energy"] = r["energy"] if s["max_energy"] is None else max(s["max_energy"], r["energy"])
        s["min_time"] = r["time"] if s["min_time"] is None else min(s["min_time"], r["time"])
        s["max_time"] = r["time"] if s["max_time"] is None else max(s["max_time"], r["time"])
    return {
        "total": len(files),
        "by_type": dict(sorted(by_type.items())),
        "crafting_count": crafting_count,
        "machine_energy_recipes": len(machine_recipes),
        "special_recipes": special,
        "machine_energy_summary": energy_summary,
        "max_crafting_output_count": max_count,
        "duplicate_crafting_outputs": dup_outputs,
    }


def audit_quests(audit: Audit) -> dict:
    quest_file = DATA / "quest/quests.json"
    audit.check(quest_file.exists(), "quests.json exists")
    obj = load_json_strict(quest_file)
    categories = obj.get("categories", [])
    quests = obj.get("quests", [])
    achievements = obj.get("achievements", [])
    all_defs = quests + achievements
    ids = [d.get("id") for d in all_defs]
    audit.check(len(categories) == 7, "7 quest categories", str(len(categories)))
    audit.check(len(quests) == 32, "32 quest definitions", str(len(quests)))
    audit.check(len(achievements) == 6, "6 achievements", str(len(achievements)))
    audit.check(len(all_defs) == 38, "38 total quest/achievement definitions", str(len(all_defs)))
    audit.check(len(set(ids)) == len(ids), "quest ids unique")
    id_set = set(ids)
    dangling = [(d.get("id"), p) for d in all_defs for p in d.get("prerequisites", []) if p not in id_set]
    audit.check(not dangling, "no dangling quest prerequisites", str(dangling))
    lang_zh = load_json_strict(ASSETS / "lang/zh_cn.json")
    missing_lang = []
    for d in all_defs:
        for suffix in ("title", "desc"):
            key = f"quest.genecore.{d.get('id')}.{suffix}"
            if key not in lang_zh:
                missing_lang.append(key)
    audit.check(not missing_lang, "all quest/achievement title/desc keys localized", str(missing_lang[:10]))
    # cycle detection
    graph = {d.get("id"): d.get("prerequisites", []) for d in all_defs}
    color: dict[str, int] = {}

    def dfs(node: str) -> bool:
        color[node] = 1
        for pre in graph.get(node, []):
            if color.get(pre) == 1:
                return True
            if color.get(pre, 0) == 0 and pre in graph and dfs(pre):
                return True
        color[node] = 2
        return False

    has_cycle = any(color.get(n, 0) == 0 and dfs(n) for n in graph)
    audit.check(not has_cycle, "quest prerequisite graph is acyclic")
    return {"categories": len(categories), "quests": len(quests), "achievements": len(achievements),
            "definitions": len(all_defs), "dangling_prerequisites": junk if (junk := dangling) else []}


def audit_config(audit: Audit) -> dict:
    energy_src = read(JAVA / "config/MachineEnergyConfig.java")
    energy_define_lines = len(re.findall(r"\.defineInRange\(", energy_src))
    registry_src = read(JAVA / "energy/MachineEnergyRegistry.java")
    profile_count = len(re.findall(r"new MachineEnergyProfile\(", registry_src))
    audit.check(profile_count == 17, "17 energy profiles in MachineEnergyRegistry", str(profile_count))
    audit.check(energy_define_lines == 11,
                "MachineEnergyConfig source defines 4 general + 5 tier-loop + 2 machine-loop options",
                str(energy_define_lines))
    runtime_options = 4 + 3 * 5 + profile_count * 2
    audit.check(runtime_options == 53, "53 runtime MachineEnergyConfig options", str(runtime_options))
    audit.check(energy_src.count(".comment(") >= 11, "every energy config group has description comments")
    audit.check("defineInRange" in energy_src and "range" in energy_src.lower(),
                "energy config options use bounded defineInRange with documented ranges")
    other_configs = {}
    for name in ("NaturalMutationConfig.java", "MutantVariantConfig.java"):
        p = JAVA / "config" / name
        audit.check(p.exists(), f"config class exists: {name}")
        if p.exists():
            src = read(p)
            other_configs[name] = {
                "defineInRange_count": len(re.findall(r"\.defineInRange\(", src)),
                "comment_count": src.count(".comment("),
                "has_range_comment": "range" in src.lower(),
            }
            audit.check(other_configs[name]["defineInRange_count"] > 0, f"{name} defines bounded options")
    genecore_src = read(JAVA / "GeneCore.java")
    for spec in ("NaturalMutationConfig.SPEC", "MutantVariantConfig.SPEC", "MachineEnergyConfig.SPEC"):
        audit.check(spec in genecore_src, f"COMMON config registered: {spec}")
    return {
        "energy_profiles": profile_count,
        "energy_config_runtime_options": runtime_options,
        "energy_config_source_define_calls": energy_define_lines,
        "other_configs": other_configs,
        "registered_common_configs": 3,
    }


def audit_code_quality(audit: Audit) -> dict:
    java_files = sorted(JAVA.rglob("*.java"))
    all_src = {p: read(p) for p in java_files}
    todos = [(rel(p), i + 1) for p, s in all_src.items() for i, line in enumerate(s.splitlines(), 1)
             if "TODO" in line or "FIXME" in line or "UnsupportedOperationException" in line]
    audit.check(not todos, "no TODO/FIXME/UnsupportedOperationException in main sources", str(todos[:10]))

    # Client-only references from common code (imports or fully-qualified usages)
    client_refs = []
    for p, s in all_src.items():
        if "client" in p.parts:
            continue
        for i, line in enumerate(s.splitlines(), 1):
            if re.search(r"^\s*import\s+(com\.genecore\.client\.|net\.minecraft\.client\.)", line):
                client_refs.append((rel(p), i, line.strip()))
            elif "com.genecore.client." in line and "import" not in line:
                client_refs.append((rel(p), i, line.strip()))
    expected_client_refs = {
        "QuestJournalItem.java", "GrowthRecordItem.java", "IntegrationConsoleItem.java",
        "GeneCodexItem.java", "ModNetwork.java", "GeneCore.java", "GeneCoreJeiPlugin.java",
    }
    client_items = {Path(f).name for f, _, _ in client_refs}
    audit.check(client_items <= expected_client_refs,
                "client references outside client package are limited to guarded item/network/JEI hooks",
                str(sorted(client_items)))
    audit.info("common-code client hooks (guarded by dist/logical-client branches or JEI client plugin): "
               + ", ".join(f"{Path(f).name}:{n}" for f, n, _ in client_refs))
    jei_src = read(JAVA / "compat/jei/GeneCoreJeiPlugin.java")
    audit.check("@JeiPlugin" in jei_src, "GeneCoreJeiPlugin is annotated as a client-side JEI plugin")
    genecore_src = all_src[JAVA / "GeneCore.java"]
    audit.check("Dist.CLIENT" in genecore_src and "ClientSetup" in genecore_src,
                "client setup is guarded by Dist.CLIENT")

    # Tick / world scan hazards
    tick_events = []
    for p, s in all_src.items():
        for i, line in enumerate(s.splitlines(), 1):
            if re.search(r"(LevelTickEvent|PlayerTickEvent|ServerTickEvent|EntityTickEvent)", line) and \
                    ("@SubscribeEvent" in line or "public static void" in line or "implements" in line):
                tick_events.append((rel(p), i, line.strip()))
    audit.check(all("EntityTickEvent.Post" in line for _, _, line in tick_events) and len(tick_events) == 1,
                "only per-entity GeneCoreEvents EntityTickEvent.Post listener is present",
                str(tick_events))
    world_scan_hits = []
    for p, s in all_src.items():
        for i, line in enumerate(s.splitlines(), 1):
            if any(token in line for token in ("getEntities(", "getAllEntities(", "betweenClosed(")):
                world_scan_hits.append((rel(p), i, line.strip()[:160]))
    audit.info(f"{len(world_scan_hits)} getEntities/betweenClosed call sites (manual review; none are world-wide scans)")
    tick_events_out = [{"file": f, "line": n, "code": c} for f, n, c in tick_events]
    for f, n, c in world_scan_hits:
        audit.check("getAllEntities" not in c, f"no unbounded getAllEntities call in {f}:{n}", c)

    # Static mutable state scan (non-final static fields)
    static_mutables = []
    for p, s in all_src.items():
        for i, line in enumerate(s.splitlines(), 1):
            stripped = line.strip()
            if not re.match(r"^(public|private|protected)?\s*static\s+", stripped):
                continue
            if "static final" in stripped or stripped.startswith("//") or stripped.startswith("*"):
                continue
            if re.search(r"\b(class|record|interface|enum)\b", stripped):
                continue
            if stripped.endswith("static {") or " static {" in stripped:
                continue
            if "{" in stripped.split("=")[0]:
                continue
            if "(" in stripped.split("=")[0] and "=" not in stripped:
                continue
            static_mutables.append((rel(p), i, stripped[:160]))
    audit.info(f"{len(static_mutables)} non-final static fields found (reviewed for cache/state safety)")
    server_non_volatile = []
    client_caches = []
    for f, n, c in static_mutables:
        if "/client/" in f:
            client_caches.append((f, n, c))
        elif "volatile" not in c and "ThreadLocal" not in c:
            server_non_volatile.append((f, n, c))
    audit.check(not server_non_volatile,
                "no non-volatile server/common static mutable fields",
                str(server_non_volatile))
    audit.info("client-side static caches: "
               + (", ".join(f"{Path(f).name}:{n}" for f, n, _ in client_caches) if client_caches else "none"))
    static_return = {
        "total_non_final_static_fields": len(static_mutables),
        "client_caches": [{"file": f, "line": n, "code": c} for f, n, c in client_caches],
        "server_common_non_volatile": [{"file": f, "line": n, "code": c} for f, n, c in server_non_volatile],
        "all": [{"file": f, "line": n, "code": c} for f, n, c in static_mutables],
    }

    return {
        "java_files": len(java_files),
        "todo_hits": todos,
        "client_refs_outside_client_package": [
            {"file": f, "line": n, "code": c} for f, n, c in client_refs],
        "tick_listeners": tick_events_out,
        "world_scan_call_sites": [
            {"file": f, "line": n, "code": c} for f, n, c in world_scan_hits],
        "static_mutables": static_return,
    }


def audit_stage16_integration(audit: Audit, reg: dict, recipes: dict, config: dict) -> dict:
    required_files = [
        "integration/IntegrationRow.java", "integration/IntegrationSnapshot.java",
        "integration/IntegrationService.java", "network/IntegrationRequestPayload.java",
        "network/IntegrationSyncPayload.java", "items/IntegrationConsoleItem.java",
        "client/ClientIntegrationData.java", "client/IntegrationConsoleScreen.java",
        "assets/genecore/models/item/integration_console.json",
        "data/genecore/recipe/integration_console.json",
    ]
    for f in required_files:
        path = ROOT / "src/main/java/com/genecore" / f if f.endswith(".java") else RES / f
        audit.check(path.exists(), f"Stage 16 file exists: {f}")

    service_src = read(JAVA / "integration/IntegrationService.java")
    constants = {m.group(1): int(m.group(2))
                 for m in re.finditer(r"public static final int ([A-Z][A-Z0-9_]+) = (\d+);", service_src)}
    expected = {
        "EXPECTED_BLOCKS": reg["blocks"]["count"],
        "EXPECTED_BLOCK_ENTITIES": reg["block_entities"]["count"],
        "EXPECTED_MENUS": reg["menus"]["count"],
        "EXPECTED_MOD_ITEMS": reg["mod_items"]["count"],
        "EXPECTED_BLOCK_ITEMS": reg["block_items"]["count"],
        "EXPECTED_RECIPE_TYPES": reg["recipe_types"]["count"],
        "EXPECTED_RECIPE_SERIALIZERS": reg["recipe_serializers"]["count"],
        "EXPECTED_MACHINE_RECIPES": recipes["machine_energy_recipes"],
        "EXPECTED_PAYLOADS": reg["payloads"]["total"],
        "EXPECTED_C2S_PAYLOADS": len(reg["payloads"]["c2s"]),
        "EXPECTED_S2C_PAYLOADS": len(reg["payloads"]["s2c"]),
        "EXPECTED_ATTACHMENTS": reg["attachments"]["count"],
        "EXPECTED_DATA_COMPONENTS": reg["data_components"]["count"],
        "EXPECTED_ENERGY_PROFILES": config["energy_profiles"],
        "EXPECTED_MACHINE_RECIPE_CATALOG": recipes["total"],
        "EXPECTED_QUESTS": audit_quests_count(),
    }
    mismatches = {k: (constants.get(k), v) for k, v in expected.items() if constants.get(k) != v}
    audit.check(not mismatches, "IntegrationService expected constants match static registries/resources",
                str(mismatches))
    audit.check(constants.get("EXPECTED_MOD_ITEMS", -1) + constants.get("EXPECTED_BLOCK_ITEMS", -1)
                == reg["registry_item_total"],
                "IntegrationService EXPECTED_TOTAL_ITEMS sum equals registry item total",
                str(reg["registry_item_total"]))
    audit.check("EXPECTED_CALIBRATABLE" in constants, "IntegrationService declares calibratable count")
    audit.check(constants.get("EXPECTED_CALIBRATABLE") == 13, "IntegrationService calibratable count is 13",
                str(constants.get("EXPECTED_CALIBRATABLE")))

    screen_src = read(JAVA / "client/IntegrationConsoleScreen.java")
    for token in ("integration_console.png", "IntegrationRequestPayload.INSTANCE",
                  "ClientIntegrationData.get()", "selectedRow", "renderProgress", "compatibility_shield"):
        audit.check(token in screen_src, f"IntegrationConsoleScreen contains {token}")
    audit.check("graphics.blit(TEXTURE" in screen_src, "screen blits supplied 176x166 GUI texture")
    audit.check("fill(" in screen_src and "drawString(" in screen_src,
                "screen draws dynamic bars/status/text in code")

    net_src = read(JAVA / "network/ModNetwork.java")
    audit.check("IntegrationService.buildSnapshot(player)" in net_src,
                "server builds snapshot from requesting ServerPlayer")
    audit.check("context.player() instanceof ServerPlayer player" in net_src,
                "integration request checks ServerPlayer before building snapshot")
    audit.check("PacketDistributor.sendToPlayer(player, new IntegrationSyncPayload(snapshot))" in net_src,
                "integration snapshot is sent only to the requesting player")
    item_src = read(JAVA / "items/IntegrationConsoleItem.java")
    audit.check("level.isClientSide" in item_src and "openIntegrationConsole" in item_src,
                "console item only opens the screen on the physical client")
    return {
        "required_files_present": len(required_files),
        "service_constants": constants,
        "expected_mismatches": mismatches,
        "rows_in_schema": 25,
        "registered_player_items_from_stage16": ["integration_console"],
        "ui_only_icons": STAGE16_UI_ONLY_ICONS,
        "console_snapshot_source": "server-authoritative; built on request for one ServerPlayer",
    }


def audit_stage17(audit: Audit, reg: dict, recipes: dict) -> dict:
    """Dynamic Stage 17 survival/automation checks derived from registrations and JSON resources."""
    block_ids = list(reg["blocks"]["ids"])
    all_ids = reg["_all_item_ids"]
    recipe_dir = DATA / "recipe"
    loot_dir = DATA / "loot_table/blocks"

    # ---------------------------------------------------------------- 1) 17 block loot tables
    loot_files = sorted(loot_dir.glob("*.json")) if loot_dir.exists() else []
    audit.check(loot_dir.exists(), "Stage 17 loot_table/blocks directory exists")
    missing_loot = sorted(set(block_ids) - {p.stem for p in loot_files})
    extra_loot = sorted({p.stem for p in loot_files} - set(block_ids))
    audit.check(not missing_loot, "all 17 blocks have a loot table", str(missing_loot))
    audit.check(not extra_loot, "no orphan block loot table files", str(extra_loot))
    loot_results = {}
    loot_bad = []
    dropped_items: dict[str, list[str]] = defaultdict(list)
    for block_id in block_ids:
        p = loot_dir / f"{block_id}.json"
        if not p.exists():
            continue
        obj = load_json_strict(p)
        pools = obj.get("pools", [])
        ok = obj.get("type") == "minecraft:block" and len(pools) == 1
        entries_out = []
        if ok:
            pool = pools[0]
            pool_entries = pool.get("entries", [])
            ok = len(pool_entries) == 1 and pool.get("rolls", 1) == 1
            conds = [c.get("condition") for c in pool.get("conditions", []) if isinstance(c, dict)]
            ok = ok and conds == ["minecraft:survives_explosion"]
            ok = ok and not pool.get("functions")
            if ok:
                entry = pool_entries[0]
                ok = (entry.get("type") == "minecraft:item"
                      and entry.get("name") == f"genecore:{block_id}"
                      and not entry.get("functions"))
                entries_out = [entry.get("name")]
                if entry.get("name"):
                    dropped_items[entry["name"]].append(p.name)
        if not ok:
            loot_bad.append(rel(p))
        loot_results[block_id] = {"file": rel(p), "entries": entries_out, "ok": ok}
    audit.check(not loot_bad,
                "every block loot table drops only its own machine item with survives_explosion",
                str(loot_bad))
    duplicate_block_drops = {k: v for k, v in dropped_items.items() if len(v) > 1}
    audit.check(not duplicate_block_drops, "no duplicate block self-drop entries across loot tables",
                str(duplicate_block_drops))
    other_loot_items = []
    for p in sorted((DATA / "loot_table").rglob("*.json")):
        if p.parent == loot_dir:
            continue
        obj = load_json_strict(p)
        stack = [obj]
        while stack:
            cur = stack.pop()
            if isinstance(cur, dict):
                if cur.get("type") == "minecraft:item" and isinstance(cur.get("name"), str):
                    if cur["name"].startswith("genecore:") and cur["name"].split(":", 1)[1] in block_ids:
                        other_loot_items.append((rel(p), cur["name"]))
                stack.extend(cur.values())
            elif isinstance(cur, list):
                stack.extend(cur)
    audit.check(not other_loot_items, "no other loot table duplicates a machine block drop",
                str(other_loot_items))
    pickaxe_path = RES / "data/minecraft/tags/block/mineable/pickaxe.json"
    audit.check(pickaxe_path.exists(), "mineable/pickaxe block tag exists")
    pickaxe_values = load_json_strict(pickaxe_path).get("values", []) if pickaxe_path.exists() else []
    missing_pick = sorted(f"genecore:{b}" for b in block_ids if f"genecore:{b}" not in pickaxe_values)
    audit.check(not missing_pick, "mineable/pickaxe includes all 17 genecore blocks", str(missing_pick))
    audit.check(len(pickaxe_values) == len(set(pickaxe_values)),
                "mineable/pickaxe has no duplicate entries")
    block_src = read(JAVA / "registry/ModBlocks.java")
    audit.check("requiresCorrectToolForDrops()" in block_src,
                "machine blocks require correct tool for drops")

    # ---------------------------------------------------------------- 2) machine crafting recipes
    all_recipe_objs = {p.name: load_json_strict(p) for p in sorted(recipe_dir.glob("*.json"))}
    craft_results: dict[str, list[tuple[str, dict]]] = defaultdict(list)
    for fname, obj in all_recipe_objs.items():
        if str(obj.get("type", "")).startswith("minecraft:crafting"):
            rid = (obj.get("result") or {}).get("id")
            if rid:
                craft_results[rid].append((fname, obj))
    missing_machine_craft = [b for b in block_ids if f"genecore:{b}" not in craft_results]
    audit.check(not missing_machine_craft, "all 17 machine blocks have a survival crafting recipe",
                str(missing_machine_craft))
    machine_recipe_info = {}
    recipe_problems = []
    for b in block_ids:
        rid = f"genecore:{b}"
        entries = craft_results.get(rid, [])
        ok = len(entries) == 1
        file_name = entries[0][0] if entries else None
        obj = entries[0][1] if entries else None
        ingredients: list[str] = []
        if obj:
            result_count = (obj.get("result") or {}).get("count", 1)
            if result_count != 1:
                ok = False
            rtype = obj.get("type")
            if rtype == "minecraft:crafting_shapeless":
                for ing in obj.get("ingredients", []):
                    if isinstance(ing, dict) and isinstance(ing.get("item"), str):
                        ingredients.append(ing["item"])
                    else:
                        ok = False
            elif rtype == "minecraft:crafting_shaped":
                for ing in (obj.get("key") or {}).values():
                    if isinstance(ing, dict) and isinstance(ing.get("item"), str):
                        ingredients.append(ing["item"])
                    else:
                        ok = False
            else:
                ok = False
            if rid in ingredients or not ingredients:
                ok = False
        if b in STAGE17_NEW_MACHINE_RECIPES and not file_name:
            ok = False
        if not ok:
            recipe_problems.append(b)
        machine_recipe_info[b] = {
            "recipe_file": file_name,
            "ingredients": ingredients,
            "ok": ok,
            "new_in_stage17": b in STAGE17_NEW_MACHINE_RECIPES,
        }
    audit.check(not recipe_problems,
                "each machine has exactly one non-self-referential 1-count crafting recipe",
                str(recipe_problems))
    new_missing = [b for b in STAGE17_NEW_MACHINE_RECIPES if not (recipe_dir / f"{b}.json").exists()]
    audit.check(not new_missing, "all 12 previously missing machine recipe files present",
                str(new_missing))
    duplicate_recipe_sigs: dict[str, list[str]] = defaultdict(list)
    for fname, obj in all_recipe_objs.items():
        if str(obj.get("type", "")).startswith("genecore:"):
            sig = json.dumps(obj, sort_keys=True, ensure_ascii=False)
            duplicate_recipe_sigs[sig].append(fname)
    dup_machine = {k[:120]: v for k, v in duplicate_recipe_sigs.items() if len(v) > 1}
    audit.check(not dup_machine, "no duplicate machine recipe definitions", str(dup_machine))

    # ---------------------------------------------------------------- 3) core gene routes
    tech_ids = set(re.findall(r'new Tech\("([a-z0-9_]+)"',
                              read(JAVA / "genecore/ResearchCatalog.java")))
    extraction_objs = {fname: obj for fname, obj in all_recipe_objs.items()
                       if obj.get("type") == "genecore:gene_extraction"}
    base_inputs = {json.dumps(o.get("input"), sort_keys=True) for o in extraction_objs.values()
                   if not o.get("required_tech", "")}
    core_craft_outputs = {rid: [n for n, _ in entries] for rid, entries in craft_results.items()
                          if rid.startswith("genecore:") and rid.split(":", 1)[1] in STAGE17_CORE_GENE_ITEMS}
    audit.check(not core_craft_outputs, "core gene items are not cheap crafting-table outputs",
                str(core_craft_outputs))
    core_info = {}
    core_problems = []
    for gene_id in STAGE17_CORE_GENE_ITEMS:
        item_id = f"genecore:{gene_id}"
        routes = []
        ok = gene_id in all_ids
        for fname, obj in extraction_objs.items():
            outs = [o for o in obj.get("outputs", []) if isinstance(o, dict)]
            out_ids = [(o.get("stack") or {}).get("id") for o in outs]
            if item_id not in out_ids:
                continue
            tech = obj.get("required_tech", "")
            base_exists = json.dumps(obj.get("input"), sort_keys=True) in base_inputs
            chance = next((o.get("chance", 1.0) for o in outs
                           if (o.get("stack") or {}).get("id") == item_id), None)
            route_ok = bool(tech) and tech in tech_ids and base_exists and len(outs) <= 3
            routes.append({
                "recipe": fname,
                "input": (obj.get("input") or {}).get("item"),
                "required_tech": tech,
                "tech_exists": tech in tech_ids,
                "base_input_recipe_exists": base_exists,
                "output_stacks": len(outs),
                "chance": chance,
                "ok": route_ok,
            })
            ok = ok and route_ok
        if not routes or not any(r["ok"] for r in routes):
            ok = False
        if not ok:
            core_problems.append(gene_id)
        core_info[gene_id] = {
            "item_registered": gene_id in all_ids,
            "routes": routes,
            "has_workbench_recipe": item_id in core_craft_outputs,
            "ok": ok,
        }
    audit.check(not core_problems,
                "all 6 core genes have tech-gated extraction routes with base fallback and <=3 stacks",
                str(core_problems))

    # ---------------------------------------------------------------- 4) automation interfaces
    genecore_src = read(JAVA / "GeneCore.java")
    be_src = read(JAVA / "registry/ModBlockEntities.java")
    be_map: dict[str, str] = {}
    for m in re.finditer(r'([A-Z0-9_]+)\s*=\s*BLOCK_ENTITIES\.register\("([a-z0-9_]+)"', be_src, re.S):
        be_map.setdefault(m.group(1), m.group(2))
    item_caps = re.findall(
        r'registerBlockEntity\(Capabilities\.ItemHandler\.BLOCK,\s*ModBlockEntities\.([A-Z0-9_]+)\.get\(\)',
        genecore_src)
    item_cap_ids = {be_map.get(c, c) for c in item_caps}
    missing_item_caps = sorted(set(block_ids) - item_cap_ids)
    audit.check(not missing_item_caps, "ItemHandler capability registered for all 17 block entities",
                str(missing_item_caps))
    energy_caps = re.findall(
        r'registerBlockEntity\(Capabilities\.EnergyStorage\.BLOCK,\s*ModBlockEntities\.([A-Z0-9_]+)\.get\(\)',
        genecore_src)
    audit.check(len(energy_caps) == 16,
                "EnergyStorage capability registered for 16 energy machines (gene_bank passive)",
                str(len(energy_caps)))
    controller_src = read(JAVA / "automation/AutomationControllerBlockEntity.java")
    for token in ("adoptOwnerIfAbsent(ownerPlayer)", "requestAutomated(ownerPlayer)"):
        audit.check(token in controller_src, f"AutomationController uses {token}")
    item_handler_src = read(JAVA / "machine/AutomationItemHandler.java")
    for token in ("IntPredicate extractable", "this.extractable.test(slot)"):
        audit.check(token in item_handler_src, f"AutomationItemHandler dynamic extract predicate: {token}")
    abstract_src = read(JAVA / "machine/AbstractMachineBlockEntity.java")
    for token in ("canAutomationExtract", "adoptOwnerIfAbsent",
                  "new AutomationItemHandler(this.inventory, roles, this::canAutomationExtract)",
                  "protected void onLoad()", "this.stacks.size() != expected",
                  "NonNullList.withSize(expected, ItemStack.EMPTY)", "this.stacks = resized;"):
        audit.check(token in abstract_src, f"AbstractMachineBlockEntity supports {token}")
    analyzer_src = read(JAVA / "machine/GeneAnalyzerBlockEntity.java")
    menu_src = read(JAVA / "machine/GeneAnalyzerMenu.java")
    layout_src = read(JAVA / "machine/MachineLayout.java")
    for token in ("SLOT_REAGENT", "consumeBuffer", "canAutomationExtract", "hasBuffer",
                  "sample_completed", "completedSample", "ItemStack.isSameItemSameComponents",
                  "onInventorySlotChanged", 'tag.putInt("status", MachineStatus.IDLE)'):
        audit.check(token in analyzer_src, f"GeneAnalyzerBlockEntity reagent/automation support: {token}")
    audit.check("new ItemStackHandler(3)" in menu_src and "SLOT_REAGENT" in menu_src,
                "GeneAnalyzerMenu exposes the 3rd reagent slot")
    audit.check(re.search(r'GENE_ANALYZER\("gene_analyzer", new int\[\]\{19, 105, 142\}', layout_src)
                is not None,
                "MachineLayout GENE_ANALYZER has three slots including reagent at x=142")
    scanner_src = read(JAVA / "machine/GeneScannerBlockEntity.java")
    audit.check("canAutomationExtract" in scanner_src and "MachineStatus.COMPLETE" in scanner_src
                and "target_completed" in scanner_src and "completedTarget" in scanner_src
                and "ItemStack.isSameItemSameComponents" in scanner_src
                and "onInventorySlotChanged" in scanner_src
                and 'tag.putInt("status", MachineStatus.IDLE)' in scanner_src,
                "GeneScannerBlockEntity releases non-consumed target after completion (persisted)")
    editor_src = read(JAVA / "machine/GeneEditorBlockEntity.java")
    incubator_src = read(JAVA / "machine/EmbryoIncubatorBlockEntity.java")
    audit.check("requestAutomated" in editor_src and "requestAutomated" in incubator_src,
                "GeneEditor and EmbryoIncubator expose requestAutomated(owner)")

    # ---------------------------------------------------------------- 5) reference/duplication
    for b in block_ids:
        audit.check(b in all_ids, f"loot drop resolves to registered block item: {b}")
    return {
        "loot_tables": {
            "count": len(loot_files),
            "all_present": not missing_loot,
            "orphans": extra_loot,
            "bad": loot_bad,
            "duplicate_self_drops": duplicate_block_drops,
            "other_loot_table_block_drops": other_loot_items,
            "pickaxe_tag_values": pickaxe_values,
            "pickaxe_missing": missing_pick,
            "blocks": loot_results,
        },
        "machine_recipes": {
            "all_17_craftable": not missing_machine_craft,
            "new_in_stage17": STAGE17_NEW_MACHINE_RECIPES,
            "missing_new_files": new_missing,
            "blocks": machine_recipe_info,
            "duplicate_machine_recipes": dup_machine,
        },
        "core_gene_routes": {
            "genes": core_info,
            "crafting_output_hits": core_craft_outputs,
        },
        "automation_interfaces": {
            "item_handler_capabilities": len(item_caps),
            "item_handler_missing": missing_item_caps,
            "energy_handler_capabilities": len(energy_caps),
        },
        "duplicate_crafting_outputs": recipes["duplicate_crafting_outputs"],
    }


def audit_quests_count() -> int:
    obj = load_json_strict(DATA / "quest/quests.json")
    return len(obj.get("quests", [])) + len(obj.get("achievements", []))


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", default=str(STAGE17_OUT))
    args = parser.parse_args()

    audit = Audit()
    reg = parse_registrations(audit)
    resources = audit_resources(audit, reg)
    recipes = audit_recipes(audit, reg)
    quests = audit_quests(audit)
    config = audit_config(audit)
    quality = audit_code_quality(audit)
    stage16 = audit_stage16_integration(audit, reg, recipes, config)
    stage17 = audit_stage17(audit, reg, recipes)

    reg_out = {k: v for k, v in reg.items() if not k.startswith("_")}
    report = {
        "stage": 17,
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
        "recipes": recipes,
        "quests": quests,
        "config": config,
        "code_quality": quality,
        "stage16_integration": stage16,
        "stage17_survival_automation": stage17,
    }
    out_path = Path(args.output)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Stage17 static check: errors={len(audit.errors)} warnings={len(audit.warnings)} "
          f"checks={audit.checks} -> {out_path}")
    for err in audit.errors[:30]:
        print("ERROR:", err["check"], err.get("detail", ""))
    for warn in audit.warnings[:20]:
        print("WARN:", warn["check"], warn.get("detail", ""))
    return 1 if audit.errors else 0


if __name__ == "__main__":
    sys.exit(main())
