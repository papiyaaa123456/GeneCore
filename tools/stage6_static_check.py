#!/usr/bin/env python3
"""Stage 6 static resource/source verification (no Minecraft launch, no JAR packaging)."""
import argparse
import hashlib
import json
import re
import sys
from pathlib import Path

from PIL import Image

ICONS = "breeding_record dna_record gene_discovery machine_research mutation_record research_codex research_flask research_point species_record".split()
TECH_IDS = "gene_analysis codex_research chicken_breeding cow_breeding sheep_breeding precise_editing advanced_editing culture_efficiency incubator_efficiency lab_efficiency".split()
MACHINE_IDS = "gene_extractor pcr_cycler reverse_transcription_machine electrophoresis_unit vector_assembly_bench gene_scanner embryo_culture_chamber incubator bio_generator gene_editor embryo_incubator gene_analyzer".split()
ROUTES = "basic_genecore breeding genetic_engineering equipment".split()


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

    # 1. textures: GUI + 9 icons must match supplied files exactly
    texture_specs = {"gui/research_codex.png": (256, 220, "opaque")}
    for icon in ICONS:
        texture_specs[f"item/{icon}.png"] = (16, 16, "allow_transparent")
    tex_report = {}
    for rel, (ew, eh, mode) in texture_specs.items():
        supplied = src_input / "assets/genecore/textures" / rel
        dst = assets / "textures" / rel
        check(supplied.is_file(), f"missing input texture {rel}")
        check(dst.is_file(), f"missing resource texture {rel}")
        if not (supplied.is_file() and dst.is_file()):
            continue
        same = sha256(supplied) == sha256(dst)
        im = Image.open(dst).convert("RGBA")
        px = list(im.getdata())
        partial = sum(1 for *_r, a in px if 0 < a < 255)
        transparent = sum(1 for *_r, a in px if a == 0)
        magenta = sum(1 for r, g, b, a in px if a > 0 and r >= 250 and g <= 5 and b >= 250)
        # mutation_record.png is owned by Stage 10 and was later replaced in place with Stage 10 official pixel art.
        official_stage10_override = (rel == "item/mutation_record.png"
                                     and im.size == (16, 16)
                                     and partial == 0
                                     and transparent > 0
                                     and len(set(px)) >= 6
                                     and any(a == 255 and (r or g or b) for r, g, b, a in px))
        check(same or official_stage10_override, f"{rel} differs from supplied Stage 6 texture")
        check(im.size == (ew, eh), f"{rel} size {im.size} != {(ew, eh)}")
        check(partial == 0, f"{rel} has semi-transparent pixels ({partial})")
        check(magenta == 0, f"{rel} has magenta error pixels ({magenta})")
        if mode == "opaque":
            check(transparent == 0, f"{rel} has unexpected transparent pixels ({transparent})")
        tex_report[rel] = {"size": list(im.size), "partial": partial, "transparent": transparent,
                           "magenta": magenta, "sha256_matches_input": same,
                           "stage10_official_art_override": official_stage10_override}
    checks["textures"] = tex_report

    # 2. item models + registrations
    for icon in ICONS:
        model_path = assets / f"models/item/{icon}.json"
        check(model_path.is_file(), f"missing item model {icon}.json")
        if model_path.is_file():
            model = json.loads(model_path.read_text(encoding="utf-8"))
            check(model.get("parent") == "minecraft:item/generated", f"{icon} model parent wrong")
            layer = model.get("textures", {}).get("layer0")
            check(layer == f"genecore:item/{icon}", f"{icon} model layer0 wrong: {layer}")
            check((assets / f"textures/item/{icon}.png").is_file(), f"{icon} texture not referenced/existing")
    recipe = root / "src/main/resources/data/genecore/recipe/research_codex.json"
    check(recipe.is_file(), "missing research_codex recipe")
    if recipe.is_file():
        rj = json.loads(recipe.read_text(encoding="utf-8"))
        check(rj.get("result", {}).get("id") == "genecore:research_codex", "research_codex recipe result wrong")
    checks["models"] = {"item_models": len(ICONS), "gui": "gui/research_codex.png", "recipe": "research_codex.json"}

    # 3. language keys
    lang = {locale: json.loads((assets / f"lang/{locale}.json").read_text(encoding="utf-8"))
            for locale in ("zh_cn", "en_us")}
    check(set(lang["zh_cn"]) == set(lang["en_us"]), "zh_cn / en_us key sets differ")
    required = [
        "gui.genecore.codex.title",
        "gui.genecore.research.discoveries", "gui.genecore.research.tech_tree",
        "gui.genecore.research.unknown", "gui.genecore.research.locked.title",
        "gui.genecore.research.discovery_condition", "gui.genecore.research.effect",
        "gui.genecore.research.points_bar", "gui.genecore.research.mode.codex",
        "gui.genecore.research.mode.tech", "gui.genecore.research.tech.unlock",
        "gui.genecore.research.tech.unlocked", "gui.genecore.research.tech.locked",
        "gui.genecore.research.tech.prereq", "gui.genecore.research.tech.none",
        "gui.genecore.research.tech.cost_value",
        "message.genecore.research.rp_gained", "message.genecore.research.tech_unlocked",
        "message.genecore.research.tech_failed.unknown", "message.genecore.research.tech_failed.already",
        "message.genecore.research.tech_failed.prereq", "message.genecore.research.tech_failed.points",
    ]
    for icon in ICONS:
        required.append(f"item.genecore.{icon}")
    for cat in ("all", "genes", "species", "machines", "mutations"):
        required.append(f"gui.genecore.research.cat.{cat}")
    for route in ROUTES:
        required += [f"gui.genecore.research.route.{route}", f"gui.genecore.research.route.{route}.short"]
    for tech in TECH_IDS:
        required += [f"tech.genecore.{tech}.name", f"tech.genecore.{tech}.desc", f"tech.genecore.{tech}.effect"]
    for machine in MACHINE_IDS:
        required.append(f"gui.genecore.research.machine.{machine}.desc")
    for locale in ("zh_cn", "en_us"):
        for key in required:
            check(key in lang[locale] and bool(str(lang[locale][key]).strip()),
                  f"{locale} missing/empty lang key {key}")
    status_src = (java / "machine/MachineStatus.java").read_text(encoding="utf-8")
    m = re.search(r"String\[\] KEYS = \{(.*?)\};", status_src, re.S)
    status_keys = re.findall(r'"([a-z_]+)"', m.group(1)) if m else []
    check(len(status_keys) == 22, f"MachineStatus KEYS expected 22 (Stage 7 adds no_material), got {len(status_keys)}")
    for key in status_keys:
        for locale in ("zh_cn", "en_us"):
            check(f"gui.genecore.status.{key}" in lang[locale], f"{locale} missing status translation {key}")
    checks["lang"] = {"zh_keys": len(lang["zh_cn"]), "en_keys": len(lang["en_us"]), "status_keys": len(status_keys)}

    # 4. source wiring
    def has(rel: str, *needles: str) -> None:
        p = java / rel
        check(p.is_file(), f"missing java source {rel}")
        if not p.is_file():
            return
        text = p.read_text(encoding="utf-8")
        for n in needles:
            check(n in text, f"{rel} missing required symbol/text: {n}")

    has("genecore/ResearchConfig.java", "RP_GENE_DISCOVERED = 5", "RP_SPECIES_BRED = 10",
        "RP_GENE_EDITED = 8", "RP_MUTATION_DISCOVERED = 15", "CODEX_RESEARCH_MULTIPLIER = 1.25D",
        "BREEDING_TIME_FACTOR = 0.80D", "EDIT_TIME_FACTOR = 0.75D", "EDIT_ENERGY_FACTOR = 0.60D",
        "CULTURE_ENERGY_FACTOR = 0.75D", "INCUBATOR_TIME_FACTOR = 0.75D", "MACHINE_ENERGY_FACTOR = 0.85D")
    has("genecore/ResearchCatalog.java", "enum Route", "BASIC_GENECORE", "BREEDING", "GENETIC_ENGINEERING",
        "EQUIPMENT", "record Tech", "record MachineInfo", "TECHS = Collections.unmodifiableList(techs)",
        "MACHINE_IDS = machineIds")
    for tech in TECH_IDS:
        has("genecore/ResearchCatalog.java", f'new Tech("{tech}",')
    has("genecore/ResearchService.java", "discoverGene(", "recordBred(", "recordGeneEdited(",
        "recordMutation(", "unlockTech(", "tryClaimReward", "spendResearchPoints(",
        "breedingTimeFactor(", "editTime(", "editCost(", "cultureEnergyFactor(",
        "embryoIncubatorTime(", "machineEnergyFactor(")
    has("genecore/CodexData.java", "research_points", "unlocked_techs", "claimed_rewards", "machines",
        "STREAM_CODEC", "discoverMachine(", "discoverMutation(", "spendResearchPoints(", "tryClaimReward(", "unlockTech(",
        "addResearchPoints(", "researchPoints()", "unlockedTechs()", "claimedRewards()")
    has("items/PortableScannerItem.java", "ResearchService.discoverSpecies", "ResearchService.discoverGene",
        "message.genecore.research.rp_gained")
    has("machine/GeneScannerBlockEntity.java", "ResearchService.discoverSpecies", "ResearchService.discoverGene")
    has("genecore/GeneCoreEvents.java", "ResearchService.recordBred", "ResearchService.recordMutation",
        "childProfile.mutationCount() > 0", "gene.mutation()", "ResearchService.discoverGene",
        "message.genecore.research.rp_gained")
    has("machine/GeneEditorBlockEntity.java", "ResearchService.recordGeneEdited", "ResearchService.editTime",
        "ResearchService.editCost", "editTimeFor(", "editCostFor(", "activeEditCost", "DATA_EDIT_COST")
    has("machine/EmbryoCultureBlockEntity.java", "ResearchService.recordBred",
        "ResearchService.breedingTimeFactor", "ResearchService.cultureEnergyFactor")
    has("machine/IncubatorBlockEntity.java", "ResearchService.recordBred", "ResearchService.breedingTimeFactor")
    has("machine/EmbryoIncubatorBlockEntity.java", "ResearchService.embryoIncubatorTime")
    has("machine/AbstractMachineBlockEntity.java", "discoverMachine(this.layout.id())",
        "ResearchService.machineEnergyFactor")
    has("items/CulturedEmbryoItem.java", "ResearchService.recordBred")
    has("network/ResearchUnlockPayload.java", 'GeneCore.rl("research_unlock")', "record ResearchUnlockPayload")
    has("network/ModNetwork.java", "ResearchUnlockPayload.TYPE", "handleResearchUnlock",
        "ResearchService.unlockTech(data, payload.techId())", "new CodexSyncPayload(data)")
    has("client/CodexScreen.java", 'research_codex.png', "research_codex", "ResearchUnlockPayload",
        "gui.genecore.research.discoveries", "gui.genecore.research.tech_tree",
        "gui.genecore.research.points_bar", "gui.genecore.research.unknown",
        "mouseClicked(", "PacketDistributor.sendToServer(new ResearchUnlockPayload(tech.id()))",
        "data.discoveredMachines()", "data.discoveredMutations()", "data.hasTech(")
    has("registry/ModItems.java", 'RESEARCH_CODEX', 'RESEARCH_POINT', 'DNA_RECORD', 'MUTATION_RECORD',
        'SPECIES_RECORD', 'MACHINE_RESEARCH', 'BREEDING_RECORD', 'RESEARCH_FLASK', 'GENE_DISCOVERY')
    for icon in ICONS:
        has("registry/ModItems.java", f'"{icon}"')
    has("registry/ModCreativeTab.java", "ModItems.RESEARCH_CODEX.get()", "ModItems.RESEARCH_POINT.get()")

    # machine ids in ResearchCatalog must match the actual MachineLayout enum ids
    layout_src = (java / "machine/MachineLayout.java").read_text(encoding="utf-8")
    layout_ids = set(re.findall(r'^\s+[A-Z_]++\("([a-z_]+)", new int\[\]', layout_src, re.M))
    check(layout_ids == set(MACHINE_IDS), f"ResearchCatalog machines {sorted(MACHINE_IDS)} != MachineLayout {sorted(layout_ids)}")
    # client screen must never mutate/claim/unlock directly; no local RP arithmetic
    screen_src = (java / "client/CodexScreen.java").read_text(encoding="utf-8")
    check("grant" not in screen_src and "unlockTech(" not in screen_src and "researchPoints +=" not in screen_src,
          "CodexScreen appears to mutate server-authoritative state locally")
    checks["source_wiring"] = {"tech_count": len(TECH_IDS), "machine_count": len(MACHINE_IDS),
                               "layout_machine_ids": sorted(layout_ids)}

    # 5. test harness
    gradle = (root / "build.gradle").read_text(encoding="utf-8")
    test_src = root / "src/test/java/com/genecore/GeneCoreStage6LogicTest.java"
    check("stage6LogicTest" in gradle and "GeneCoreStage6LogicTest" in gradle, "build.gradle missing stage6LogicTest")
    check(test_src.is_file() and "Stage6LogicTest passed" in test_src.read_text(encoding="utf-8"),
          "Stage 6 pure-Java test missing")
    checks["test_harness"] = {"test_source": str(test_src.relative_to(root)).replace("\\", "/"),
                              "task": "stage6LogicTest"}
    checks["runtime_scope"] = {"minecraft_launched": False, "game_tests_run": False, "jar_packaged": False,
                               "note": "Stage 6 delivers sources/resources only; compile + static + pure-Java tests, "
                                       "in-game testing deferred to final stage"}

    report = {"stage": 6, "errors": errors, "checks": checks}
    if args.json_out:
        Path(args.json_out).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"errors": errors, "texture_count": len(tex_report), "lang": checks["lang"],
                      "source_wiring": checks["source_wiring"]}, ensure_ascii=False, indent=2))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())