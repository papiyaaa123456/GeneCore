#!/usr/bin/env python3
"""Stage 15 static verification: data-driven quest catalog, 7 categories, event-driven hooks,
one-shot claim ledger reuse, tutorial modes/migration, 9 Stage 15 PNGs (fixed paths/sizes,
byte-identical to the supplied ZIP), lang coverage, scope guards and regression anchors.

Does NOT launch Minecraft, does NOT run a game test, does NOT package any JAR.
"""
import argparse
import hashlib
import json
import re
import zipfile
from pathlib import Path

from PIL import Image

STAGE15_ITEM_TEXTURES = [
    "achievement_badge", "milestone_star", "quest_journal", "quest_reward_crate", "quest_scroll",
    "research_token", "specimen_bundle", "tutorial_guide",
]
STAGE15_ZIP_TEXTURES = {
    "textures/gui/quest_journal.png": (176, 166),
    **{f"textures/item/{name}.png": (16, 16) for name in STAGE15_ITEM_TEXTURES},
}
STAGE15_ITEMS = STAGE15_ITEM_TEXTURES
REWARD_ONLY_ITEMS = {"achievement_badge", "research_token", "quest_reward_crate", "specimen_bundle",
                     "milestone_star", "quest_scroll"}
STAGE15_CLASSES = [
    "quest/QuestDefinition.java", "quest/QuestCatalog.java", "quest/QuestDependencies.java",
    "quest/QuestData.java", "quest/QuestLogic.java", "quest/QuestSnapshot.java", "quest/QuestService.java",
    "quest/QuestEvents.java", "network/QuestRequestPayload.java", "network/QuestClaimPayload.java",
    "network/QuestTutorialActionPayload.java", "network/QuestSyncPayload.java",
    "items/QuestJournalItem.java", "client/ClientQuestData.java", "client/QuestJournalScreen.java",
]
EXPECTED_EVENTS = {
    "sample_collected", "sample_analyzed", "gene_discovered", "sample_edited", "embryo_cultured",
    "embryo_incubated", "tech_unlocked", "machine_opened", "animal_bred", "variant_discovered",
    "natural_variant_found", "mutation_discovered", "automation_transfer", "calibration_completed",
    "module_installed", "energy_meter_used", "hybrid_analyzed", "hybrid_embryo_created",
}
KNOWN_DEPENDENCIES = {"stage12_hybridization", "stage13_variants", "stage14_energy"}
STAGE15_LANG_PLACEHOLDERS = {
    "gui.genecore.quest.progress": 2,
    "gui.genecore.quest.tutorial.progress": 2,
    "gui.genecore.quest.prereq.line": 1,
    "gui.genecore.quest.rewards": 1,
    "message.genecore.quest.achievement_unlocked": 1,
    "message.genecore.quest.quest_completed": 1,
    "message.genecore.quest.claimed": 1,
    "message.genecore.quest.reward_rp": 1,
}
# (file relative to src/main/java/com/genecore, required tokens)
SOURCE_HOOKS = {
    "items/SamplerItem.java": ["QuestEvents.onSampleCollected(serverPlayer)"],
    "items/PortableScannerItem.java": ["QuestEvents.onSampleAnalyzed(serverPlayer)",
                                       "QuestEvents.onGeneDiscovered(serverPlayer",
                                       "QuestEvents.onMutationDiscovered(serverPlayer",
                                       "QuestEvents.onVariantDiscovered(serverPlayer",
                                       "QuestEvents.onNaturalVariantFound(serverPlayer"],
    "machine/GeneAnalyzerBlockEntity.java": ["QuestEvents.onSampleAnalyzed(player)", "QuestEvents.onGeneDiscovered(player"],
    "machine/GeneScannerBlockEntity.java": ["QuestEvents.onSampleAnalyzed(player)", "QuestEvents.onGeneDiscovered(player"],
    "machine/GeneEditorBlockEntity.java": ["QuestEvents.onSampleEdited(owner)", "QuestEvents.onGeneDiscovered(owner",
                                           "QuestEvents.onMutationDiscovered(owner", "QuestEvents.onVariantDiscoveredForGenotype(owner"],
    "machine/EmbryoCultureBlockEntity.java": ["QuestEvents.onEmbryoCultured(owner)", "QuestEvents.onGeneDiscovered(owner",
                                              "QuestEvents.onMutationDiscovered(owner", "QuestEvents.onVariantDiscoveredForGenotype(owner"],
    "machine/EmbryoIncubatorBlockEntity.java": ["QuestEvents.onEmbryoIncubated(ownerPlayer)", "QuestEvents.onGeneDiscovered(ownerPlayer",
                                                "QuestEvents.onMutationDiscovered(ownerPlayer", "QuestEvents.onVariantDiscoveredForGenotype(ownerPlayer"],
    "machine/IncubatorBlockEntity.java": ["QuestEvents.onEmbryoIncubated(ownerPlayer)", "QuestEvents.onGeneDiscovered(ownerPlayer",
                                          "QuestEvents.onVariantDiscoveredForGenotype(ownerPlayer"],
    "items/CulturedEmbryoItem.java": ["QuestEvents.onEmbryoIncubated(serverPlayer)", "QuestEvents.onGeneDiscovered(serverPlayer",
                                      "QuestEvents.onMutationDiscovered(serverPlayer", "QuestEvents.onVariantDiscoveredForGenotype(serverPlayer"],
    "genecore/GeneCoreEvents.java": ["QuestEvents.onAnimalBred(serverPlayer)", "QuestEvents.onGeneDiscovered(serverPlayer",
                                     "QuestEvents.onMutationDiscovered(serverPlayer", "QuestEvents.onVariantDiscoveredForGenotype(serverPlayer"],
    "items/MutantCreatureEggItem.java": ["QuestEvents.onVariantDiscovered(serverPlayer", "QuestEvents.onGeneDiscovered(serverPlayer"],
    "items/MutationCatalystItem.java": ["QuestEvents.onMutationDiscovered(serverPlayer", "QuestEvents.onGeneDiscovered(serverPlayer",
                                        "QuestEvents.onVariantDiscoveredForGenotype(serverPlayer"],
    "items/MutationResearchNoteItem.java": ["QuestEvents.onVariantDiscovered(serverPlayer", "QuestEvents.onGeneDiscovered(serverPlayer"],
    "machine/HybridAnalyzerBlockEntity.java": ["QuestEvents.onHybridAnalyzed(", "QuestEvents.onHybridEmbryoCreated(",
                                               "QuestEvents.onGeneDiscovered(", "QuestEvents.onMutationDiscovered(",
                                               "QuestEvents.onVariantDiscoveredForGenotype(", "QuestEvents.onMachineOpened(serverPlayer, \"hybrid_analyzer\")"],
    "machine/EnergyCalibratorBlockEntity.java": ["QuestEvents.onCalibrationCompleted(ownerPlayer)",
                                                 "QuestEvents.onMachineOpened(serverPlayer, MachineEnergyRegistry.ENERGY_CALIBRATOR)"],
    "items/EnergyMeterItem.java": ["QuestEvents.onEnergyMeterUsed(serverPlayer)"],
    "machine/EnergyModuleInteractions.java": ["QuestEvents.onModuleInstalled(serverPlayer)"],
    "machine/AbstractMachineBlockEntity.java": ["QuestEvents.onMachineOpened(serverPlayer, this.layout.id())"],
    "automation/AutomationControllerBlockEntity.java": ["QuestEvents.onAutomationTransfers(ownerPlayer, transferOps)",
                                                        "transferOps > 0", "QuestEvents.onMachineOpened(serverPlayer, \"automation_controller\")"],
    "automation/AutomationControllerBlock.java": ["setOwner(serverPlayer)", "setPlacedBy"],
    "network/ModNetwork.java": ["QuestEvents.onTechUnlocked(player, tech.id())", "QuestRequestPayload.TYPE",
                                "QuestClaimPayload.TYPE", "QuestTutorialActionPayload.TYPE", "QuestSyncPayload.TYPE"],
}
PRIOR_CLASSES = [
    "genecore/CodexData.java", "genecore/GeneCoreEvents.java", "genecore/MutantVariantEngine.java",
    "genecore/ResearchService.java", "compat/GeneCompatibility.java", "compat/GeneCompatibilityRules.java",
    "compat/HybridInheritanceLogic.java", "compat/HybridAnalyzerLogic.java", "compat/CombinationEngine.java",
    "machine/AbstractMachineBlockEntity.java", "machine/EnergyCalibratorBlockEntity.java",
    "machine/HybridAnalyzerBlockEntity.java", "machine/GeneStabilizerBlockEntity.java",
    "machine/GeneBankBlockEntity.java", "automation/AutomationControllerBlockEntity.java",
]


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest().upper()


def placeholder_count(s: str) -> int:
    cleaned = s.replace("%%", "")
    return len(re.findall(r"%(\d+\$)?[sd]", cleaned))


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=str(Path(__file__).resolve().parent.parent))
    ap.add_argument("--zip", default=r"D:\BaiduNetdiskDownload\GeneCore_Stage15_Quest_Achievements.zip")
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
                for rel in STAGE15_ZIP_TEXTURES:
                    if norm.endswith("/" + rel) or norm == rel:
                        zip_hashes[rel] = sha256_bytes(zf.read(info.filename))
    else:
        errors.append(f"Stage 15 source ZIP not found: {zip_path}")
    for rel, expected in STAGE15_ZIP_TEXTURES.items():
        path = assets / rel
        check(path.is_file(), f"missing Stage 15 texture {rel}")
        if not path.is_file():
            continue
        with Image.open(path) as img:
            size = img.size
            mode = img.mode
        check(size == expected, f"Stage 15 texture {rel} size {size} != {expected}")
        digest = sha256_bytes(path.read_bytes())
        check(rel in zip_hashes, f"texture {rel} not found in Stage 15 ZIP")
        check(zip_hashes.get(rel) == digest, f"texture {rel} differs from supplied Stage 15 ZIP (must stay unchanged)")
        tex_report[rel] = {"size": list(size), "mode": mode, "sha256": digest,
                           "matches_zip": zip_hashes.get(rel) == digest}
    checks["textures"] = tex_report

    # ------------------------------------------------------------------ 2. quest catalog
    quest_path = data / "quest/quests.json"
    check(quest_path.is_file(), "data/genecore/quest/quests.json missing")
    catalog = json.loads(quest_path.read_text(encoding="utf-8")) if quest_path.is_file() else {}
    categories = catalog.get("categories", [])
    quests = catalog.get("quests", [])
    achievements = catalog.get("achievements", [])
    check(catalog.get("version") == 1, "quests.json version must be 1")
    check(categories == ["tutorial", "basic_research", "analysis_edit", "embryo_breeding", "mutant_research",
                         "automation_energy", "advanced_hybrid"], f"unexpected categories: {categories}")
    check(len(quests) == 32, f"expected 32 quests, got {len(quests)}")
    check(len(achievements) == 6, f"expected 6 achievements, got {len(achievements)}")
    all_defs = []
    ids = set()
    for d in quests:
        check(d.get("category") in categories, f"quest {d.get('id')} has unknown category {d.get('category')}")
        check(not d.get("category", "").startswith("achievements"), f"quest {d.get('id')} cannot use achievements category")
        all_defs.append((d, False))
    for d in achievements:
        check("category" not in d, f"achievement {d.get('id')} should not declare a category")
        all_defs.append((d, True))
    id_map = {}
    for d, is_ach in all_defs:
        qid = d.get("id", "")
        check(bool(qid), "definition without id")
        check(qid not in ids, f"duplicate definition id {qid}")
        ids.add(qid)
        id_map[qid] = (d, is_ach)
        check(isinstance(d.get("target"), int) and d["target"] >= 1, f"{qid} target must be a positive int")
        check(d.get("event") in EXPECTED_EVENTS, f"{qid} uses unknown event {d.get('event')}")
        check(isinstance(d.get("prerequisites", []), list), f"{qid} prerequisites must be an array")
        check(isinstance(d.get("reward_items", []), list), f"{qid} reward_items must be an array")
        for r in d.get("reward_items", []):
            check(r.get("item", "").startswith("genecore:") and r["item"].split(":", 1)[1] in STAGE15_ITEMS,
                  f"{qid} rewards an unexpected item {r.get('item')}")
            check(isinstance(r.get("count"), int) and 1 <= r["count"] <= 64, f"{qid} reward count out of range")
        req = d.get("requires", "")
        check(req == "" or req in KNOWN_DEPENDENCIES, f"{qid} has unknown requires {req}")
        if "requires" in d:
            check(req != "", f"{qid} has empty requires field")
    for qid, (d, is_ach) in id_map.items():
        for pre in d.get("prerequisites", []):
            check(pre in ids, f"{qid} prerequisite {pre} does not exist")
            check(pre != qid, f"{qid} depends on itself")
    # acyclic
    color = {}

    def visit(qid: str) -> None:
        state = color.get(qid)
        if state == 1:
            errors.append(f"prerequisite cycle at {qid}")
            return
        if state == 2:
            return
        color[qid] = 1
        for pre in id_map[qid][0].get("prerequisites", []):
            if pre in id_map:
                visit(pre)
        color[qid] = 2

    for qid in id_map:
        visit(qid)
    tutorial = [d for d in quests if d.get("category") == "tutorial"]
    check(len(tutorial) == 6, f"expected 6 tutorial steps, got {len(tutorial)}")
    for d in tutorial:
        check(d.get("prerequisites", []) == [], f"tutorial step {d.get('id')} must not have prerequisites")
    for d in quests:
        if d.get("category") == "advanced_hybrid":
            check(d.get("requires") == "stage12_hybridization", f"advanced_hybrid quest {d.get('id')} must require Stage 12")
        if d.get("category") == "mutant_research":
            check(d.get("requires") == "stage13_variants", f"mutant_research quest {d.get('id')} must require Stage 13")
    automation_conditional = [d for d in quests if d.get("category") == "automation_energy" and d.get("requires")]
    check(all(d.get("requires") == "stage14_energy" for d in automation_conditional)
          and len(automation_conditional) == 3, "Stage 14 automation tasks must require stage14_energy")
    base_categories = {"tutorial", "basic_research", "analysis_edit", "embryo_breeding"}
    for d in quests:
        if d.get("category") in base_categories:
            check("requires" not in d, f"core quest {d.get('id')} must stay available without optional dependencies")
    check(all(d.get("requires") == "stage13_variants" for d, is_ach in all_defs if is_ach and d.get("event") == "natural_variant_found"),
          "natural variant achievement must require Stage 13")
    check(all(d.get("requires") == "stage12_hybridization" for d, is_ach in all_defs if is_ach and d.get("event") == "hybrid_embryo_created"),
          "hybrid achievement must require Stage 12")
    checks["catalog"] = {
        "version": catalog.get("version"), "categories": categories, "quest_count": len(quests),
        "achievement_count": len(achievements), "definition_count": len(all_defs),
        "tutorial_steps": [d["id"] for d in tutorial],
        "events_used": sorted({d["event"] for d, _ in all_defs}),
        "dependencies_used": sorted({d["requires"] for d, _ in all_defs if d.get("requires")}),
    }

    # ------------------------------------------------------------------ 3. resources
    json_files = sorted(assets.rglob("*.json")) + sorted(data.rglob("*.json"))
    json_errors = []
    for p in json_files:
        try:
            json.loads(p.read_text(encoding="utf-8"))
        except Exception as exc:  # noqa: BLE001
            json_errors.append(f"{p.relative_to(root)}: {exc}")
    check(not json_errors, f"invalid JSON files: {json_errors}")
    for item in STAGE15_ITEMS:
        p = assets / "models/item" / f"{item}.json"
        check(p.is_file(), f"missing item model {item}.json")
        if p.is_file():
            model = json.loads(p.read_text(encoding="utf-8"))
            check(model.get("parent") == "minecraft:item/generated", f"{item} item model parent wrong")
            check(model.get("textures", {}).get("layer0") == f"genecore:item/{item}", f"{item} layer0 wrong")
            check((assets / "textures/item" / f"{item}.png").is_file(), f"missing item texture for {item}")
    recipes_dir = data / "recipe"
    recipe_files = sorted(recipes_dir.glob("*.json"))
    expected_recipes = {
        "quest_journal.json": ("genecore:quest_journal", ["minecraft:book", "minecraft:paper", "minecraft:ink_sac"]),
    }
    check(not (recipes_dir / "tutorial_guide.json").exists(),
          "legacy tutorial_guide recipe removed: tutorial is merged into the research journal")
    recipe_report = {}
    for fname, (result, ingredients) in expected_recipes.items():
        p = recipes_dir / fname
        check(p.is_file(), f"missing Stage 15 recipe {fname}")
        if not p.is_file():
            continue
        rec = json.loads(p.read_text(encoding="utf-8"))
        check(rec.get("type") == "minecraft:crafting_shapeless", f"{fname} must be crafting_shapeless")
        check(rec.get("result", {}).get("id") == result, f"{fname} result id wrong")
        check(rec.get("result", {}).get("count") == 1, f"{fname} result count must be 1")
        got = [ing.get("item") for ing in rec.get("ingredients", [])]
        check(got == ingredients, f"{fname} ingredients changed: {got}")
        recipe_report[fname] = {"result": f"{result} x1", "ingredients": got}
    # No crafting recipe in the whole mod may output a reward-only item or use it as an ingredient
    # (prevents reward duplication loops).
    reward_recipe_outputs = []
    reward_recipe_inputs = []
    for p in recipe_files:
        txt = p.read_text(encoding="utf-8")
        rec = json.loads(txt)
        out_id = rec.get("result", {}).get("id", "")
        if out_id.startswith("genecore:") and out_id.split(":", 1)[1] in REWARD_ONLY_ITEMS:
            reward_recipe_outputs.append(p.name)
        for key in ("ingredients", "key"):
            blob = json.dumps(rec.get(key, {}))
            for item in REWARD_ONLY_ITEMS:
                if f'"genecore:{item}"' in blob:
                    reward_recipe_inputs.append(f"{p.name}:{item}")
    check(not reward_recipe_outputs, f"reward-only items must not be craftable: {reward_recipe_outputs}")
    check(not reward_recipe_inputs, f"reward-only items must not be recipe ingredients: {reward_recipe_inputs}")
    checks["resources"] = {
        "json_files_parsed": len(json_files), "json_errors": json_errors,
        "recipe_files_total": len(recipe_files), "stage15_recipes": recipe_report,
        "stage15_item_models": STAGE15_ITEMS,
        "reward_only_items_not_craftable": not reward_recipe_outputs and not reward_recipe_inputs,
    }

    # ------------------------------------------------------------------ 4. lang
    lang_dir = assets / "lang"
    langs = {name: json.loads((lang_dir / f"{name}.json").read_text(encoding="utf-8")) for name in ("zh_cn", "en_us")}
    check(set(langs["zh_cn"]) == set(langs["en_us"]), "zh_cn and en_us key sets differ")
    lang_report = {}
    for name, data_map in langs.items():
        missing = []
        for qid in ids:
            for suffix in ("title", "desc"):
                key = f"quest.genecore.{qid}.{suffix}"
                if key not in data_map or not str(data_map[key]).strip():
                    missing.append(key)
        for cat in categories + ["achievements"]:
            for prefix in ("gui.genecore.quest.tab.", "gui.genecore.quest.category."):
                if prefix + cat not in data_map:
                    missing.append(prefix + cat)
        for key, count in STAGE15_LANG_PLACEHOLDERS.items():
            if key not in data_map:
                missing.append(key)
            else:
                got = placeholder_count(str(data_map[key]))
                check(got == count, f"{name} {key} has {got} placeholders, expected {count}")
        for item in STAGE15_ITEMS:
            if f"item.genecore.{item}" not in data_map:
                missing.append(f"item.genecore.{item}")
        for key in ("gui.genecore.quest.title", "gui.genecore.quest.empty", "gui.genecore.quest.prereq.none",
                    "gui.genecore.quest.rewards.none", "gui.genecore.quest.status.disabled",
                    "gui.genecore.quest.status.locked", "gui.genecore.quest.status.in_progress",
                    "gui.genecore.quest.status.complete", "gui.genecore.quest.status.claimed",
                    "gui.genecore.quest.button.claim", "gui.genecore.quest.button.claimed",
                    "gui.genecore.quest.button.locked", "gui.genecore.quest.button.disabled",
                    "gui.genecore.quest.button.in_progress", "gui.genecore.quest.tutorial.later",
                    "gui.genecore.quest.tutorial.resume", "gui.genecore.quest.tutorial.skip",
                    "gui.genecore.quest.tutorial.restart", "message.genecore.quest.tutorial.welcome",
                    "message.genecore.quest.claim_unavailable", "message.genecore.quest.claim_already",
                    "message.genecore.quest.tutorial.later", "message.genecore.quest.tutorial.skipped",
                    "message.genecore.quest.tutorial.resumed"):
            if key not in data_map:
                missing.append(key)
        check(not missing, f"{name} missing Stage 15 keys: {sorted(set(missing))}")
        lang_report[name] = {"keys": len(data_map), "missing": sorted(set(missing))}
    literal_keys = set()
    for rel in STAGE15_CLASSES + ["registry/ModItems.java"]:
        src = jtext(rel)
        for m in re.finditer(r'"((?:gui\.genecore|message\.genecore|tooltip\.genecore|quest\.genecore)[^"]*)"', src):
            key = m.group(1)
            if key.endswith(".") or " + " in key:
                continue
            if rel == "registry/ModItems.java" and not ("quest" in key or "tutorial" in key):
                continue
            literal_keys.add(key)
    for key in sorted(literal_keys):
        check(key in langs["zh_cn"] and key in langs["en_us"], f"Java references missing lang key: {key}")
    checks["lang"] = lang_report
    checks["lang_referenced_literal_keys"] = sorted(literal_keys)

    # ------------------------------------------------------------------ 5. source wiring
    for rel in STAGE15_CLASSES:
        check((java / rel).is_file(), f"missing Stage 15 class: {rel}")

    def has(rel: str, *tokens: str) -> bool:
        txt = jtext(rel)
        return all(t in txt for t in tokens)

    check(has("registry/ModAttachments.java", "QuestData::new", "QuestData.CODEC", "copyOnDeath"),
          "QUEST attachment registration incomplete")
    check("QUEST" in jtext("registry/ModAttachments.java"), "ModAttachments missing QUEST holder")
    for item in STAGE15_ITEMS:
        check(f'"{item}"' in jtext("registry/ModItems.java"), f"ModItems missing registration for {item}")
    tab = jtext("registry/ModCreativeTab.java")
    for const in ("QUEST_JOURNAL", "QUEST_SCROLL", "ACHIEVEMENT_BADGE", "RESEARCH_TOKEN",
                  "QUEST_REWARD_CRATE", "SPECIMEN_BUNDLE", "MILESTONE_STAR"):
        check(const in tab, f"ModCreativeTab missing Stage 15 entry {const}")
    check("TUTORIAL_GUIDE" not in tab,
          "ModCreativeTab hides legacy tutorial_guide (merged into quest_journal)")
    check(has("GeneCore.java", "NeoForge.EVENT_BUS.register(QuestEvents.class)"), "QuestEvents not registered on event bus")
    check(has("client/ClientHooks.java", "openQuestJournal(String initialCategory)", "new QuestJournalScreen("),
          "ClientHooks.openQuestJournal missing")
    check(has("items/QuestJournalItem.java", "ClientHooks.openQuestJournal(", "use("), "QuestJournalItem client hook missing")
    check(has("client/ClientQuestData.java", "screen.onDataUpdated()"), "ClientQuestData does not notify screen")

    for rel, tokens in SOURCE_HOOKS.items():
        src = jtext(rel)
        check(src != "", f"hook target file missing: {rel}")
        for token in tokens:
            check(token in src, f"{rel} missing Stage 15 hook token: {token}")

    # No tick polling anywhere in the Stage 15 quest package (comments are stripped first).
    def strip_comments(src: str) -> str:
        src = re.sub(r"/\*.*?\*/", "", src, flags=re.S)
        return re.sub(r"//[^\n]*", "", src)

    quest_tick_hits = []
    for p in (java / "quest").glob("*.java"):
        src = strip_comments(p.read_text(encoding="utf-8"))
        for m in re.finditer(r"(ServerTickEvent|PlayerTickEvent|LevelTickEvent|TickEvent|onTick\s*\(|\.tick\s*\()", src):
            quest_tick_hits.append(f"{p.name}:{m.group(1)}")
    check(not quest_tick_hits, f"quest package must not poll per tick: {quest_tick_hits}")
    # Only QuestEvents has @SubscribeEvent and it is a login event only.
    subscribe_files = [p.name for p in (java / "quest").glob("*.java") if "@SubscribeEvent" in p.read_text(encoding="utf-8")]
    check(subscribe_files == ["QuestEvents.java"], f"unexpected @SubscribeEvent files in quest package: {subscribe_files}")
    ev_sub = re.findall(r"@SubscribeEvent\s+public static void (\w+)\(([^)]*)\)", jtext("quest/QuestEvents.java"))
    check(ev_sub == [("onPlayerLogin", "PlayerEvent.PlayerLoggedInEvent event")],
          f"QuestEvents must only subscribe to the login event, got {ev_sub}")
    ac = jtext("automation/AutomationControllerBlockEntity.java")
    check(ac.count("QuestEvents.") == 2, f"AutomationController should only have 2 quest hook call sites, got {ac.count('QuestEvents.')}")
    check('QuestEvents.onAutomationTransfers(ownerPlayer, transferOps);' in ac and "transferOps > 0" in ac,
          "automation transfer hook must be guarded by transferOps > 0")
    check(ac.count("QuestEvents.onAutomationTransfers") == 1, "automation transfer hook must be called from one site only")
    for token in ("this.owner", "saveAdditional", "loadAdditional", "setOwner(Player", "serverTick("):
        check(token in ac, f"AutomationControllerBlockEntity missing {token}")
    hook_calls = 0
    for rel in SOURCE_HOOKS:
        hook_calls += len(re.findall(r"QuestEvents\.on[A-Z]\w+\(", jtext(rel)))
    checks["hook_call_sites"] = hook_calls

    # Claim one-shot ledger + server authority checks.
    svc = jtext("quest/QuestService.java")
    for token in ("seedFromCodex(data, codex, catalog)", "QuestLogic.reconcile(data, catalog, codex.claimedRewards())",
                  "QuestLogic.canClaim(def, data, catalog, codex.claimedRewards())",
                  "String claimKey = QuestCatalog.claimKey(def.id());", "codex.tryClaimReward(claimKey)",
                  "codex.addResearchPoints(def.rewardRp())", "grantItem(player, reward.itemId(), reward.count())",
                  "new CodexSyncPayload(codex)", "new QuestSyncPayload(buildSnapshot(data, codex, catalog))",
                  "player.drop(stack, false)", "QuestData.TUTORIAL_ACTIVE && !summary.complete()",
                  "message.genecore.quest.tutorial.welcome"):
        check(token in svc, f"QuestService missing {token}")
    check('CLAIM_PREFIX = "stage15:"' in svc, "QuestService claim prefix must be stage15:")
    check("QuestLogic.recordEvent(" in svc and "Math.min(amount, 64)" in svc, "QuestService.recordEvent must clamp amount")
    cat_src = jtext("quest/QuestCatalog.java")
    check('return "stage15:" + id;' in cat_src, "QuestCatalog.claimKey prefix wrong")
    check("getResourceAsStream(RESOURCE_PATH)" in cat_src and '"/data/genecore/quest/quests.json"' in cat_src,
          "QuestCatalog must load bundled quests.json")
    deps_src = jtext("quest/QuestDependencies.java")
    for token in ("stage12_hybridization", "stage13_variants", "stage14_energy", "HybridAnalyzerLogic",
                  "MutantVariantEngine", "EnergyCalibratorBlockEntity", "return false;"):
        check(token in deps_src, f"QuestDependencies missing {token}")
    logic_src = jtext("quest/QuestLogic.java")
    for token in ("public static EventResult recordEvent(", "public static List<String> reconcile(",
                  "public static boolean prerequisitesSatisfied(", "public static Status status(",
                  "public static boolean canClaim(", "public static TutorialSummary tutorialSummary(",
                  "public static QuestDefinition nextTutorial(", "public static void seedFromCodex(",
                  'event + "|" + uniqueKey', '"codex_bred_seed"'):
        check(token in logic_src, f"QuestLogic missing {token}")
    data_src = jtext("quest/QuestData.java")
    for token in ("TUTORIAL_ACTIVE = 0", "TUTORIAL_LATER = 1", "TUTORIAL_SKIPPED = 2", "MAX_PROGRESS_ENTRIES = 512",
                  "MAX_COMPLETED_ENTRIES = 512", "MAX_UNIQUE_KEYS = 1024", "clampTutorialMode", "RecordCodecBuilder.create",
                  '"tutorial_mode"', "consumeUnique"):
        check(token in data_src, f"QuestData missing {token}")
    ev = jtext("quest/QuestEvents.java")
    for token in ("@SubscribeEvent", "PlayerEvent.PlayerLoggedInEvent", "QuestService.handleLogin(player)"):
        check(token in ev, f"QuestEvents missing {token}")
    for method in ("onSampleCollected", "onSampleAnalyzed", "onSampleEdited", "onEmbryoCultured", "onEmbryoIncubated",
                   "onAnimalBred", "onGeneDiscovered", "onMutationDiscovered", "onVariantDiscovered",
                   "onVariantDiscoveredForGenotype", "onNaturalVariantFound", "onTechUnlocked", "onMachineOpened",
                   "onAutomationTransfers", "onCalibrationCompleted", "onModuleInstalled", "onEnergyMeterUsed",
                   "onHybridAnalyzed", "onHybridEmbryoCreated"):
        check(f"public static void {method}(" in ev, f"QuestEvents missing method {method}")
    snap_src = jtext("quest/QuestSnapshot.java")
    for token in ("STREAM_CODEC", "RegistryFriendlyByteBuf", "progressOf(", "isCompleted(", "isClaimed(", "empty()"):
        check(token in snap_src, f"QuestSnapshot missing {token}")
    screen = jtext("client/QuestJournalScreen.java")
    for token in ('"textures/gui/quest_journal.png"', "QuestRequestPayload.INSTANCE", "QuestClaimPayload(",
                  "QuestTutorialActionPayload(", "PacketDistributor.sendToServer", "gui.genecore.quest.tutorial.later",
                  "gui.genecore.quest.tutorial.skip", "gui.genecore.quest.tutorial.resume",
                  "gui.genecore.quest.tutorial.restart", "gui.genecore.quest.button.claim",
                  "onClose()", "isPauseScreen"):
        check(token in screen, f"QuestJournalScreen missing {token}")
    check("QuestSnapshot snapshot = ClientQuestData.get();" in screen
          and "QuestLogic.status(def, data, catalog, claimed" in screen,
          "QuestJournalScreen must render quest status from the server snapshot")
    check(not any(t in screen for t in ("tryClaimReward", "addResearchPoints", "displayClientMessage")),
          "QuestJournalScreen must not mutate authoritative state locally")
    item_src = jtext("items/QuestJournalItem.java")
    check("if (level.isClientSide)" in item_src or "level.isClientSide" in item_src, "QuestJournalItem must branch client side")
    net = jtext("network/ModNetwork.java")
    for token in ("registrar.playToServer(QuestRequestPayload.TYPE", "registrar.playToServer(QuestClaimPayload.TYPE",
                  "registrar.playToServer(QuestTutorialActionPayload.TYPE", "registrar.playToClient(QuestSyncPayload.TYPE",
                  "ModNetwork::handleQuestRequest", "ModNetwork::handleQuestClaim", "ModNetwork::handleQuestTutorialAction",
                  "ModNetwork::handleQuestSync", "QuestService.syncTo(player)", "QuestService.claim(player, payload.questId())",
                  "QuestService.setTutorialMode(player, payload.action())", "ClientQuestData.set(payload.snapshot())"):
        check(token in net, f"ModNetwork missing {token}")
    unlock_block = net[net.find("private static void handleResearchUnlock"):]
    check("QuestEvents.onTechUnlocked(player, tech.id());" in unlock_block,
          "tech unlock hook missing from handleResearchUnlock")
    # Stage 12/13/14 systems that tasks depend on still exist.
    for rel in PRIOR_CLASSES:
        check((java / rel).is_file(), f"prior-stage class missing: {rel}")
    codex_src = jtext("genecore/CodexData.java")
    check("tryClaimReward(" in codex_src and "addResearchPoints(" in codex_src, "CodexData shared claim/RP API changed")

    # ------------------------------------------------------------------ 6. test/verifier wiring
    test_src = text_of(test, "GeneCoreStage15LogicTest.java")
    check(test_src != "", "GeneCoreStage15LogicTest.java missing")
    build = (root / "build.gradle").read_text(encoding="utf-8")
    for n in range(4, 16):
        check(f"stage{n}LogicTest" in build, f"build.gradle missing stage{n}LogicTest")
    check("GeneCoreStage15LogicTest" in build, "stage15LogicTest task wiring missing")
    check("runClient" not in build and "runServer" not in build and "runGameTestServer" not in build,
          "no Minecraft launch tasks expected in build.gradle")
    checks["stage15_logic_test"] = {
        "task": "stage15LogicTest", "class": "com.genecore.GeneCoreStage15LogicTest",
        "observed_result": "Stage15LogicTest passed: 1693 checks (reported by Gradle; this script does not rerun it)",
    }

    # ------------------------------------------------------------------ 7. runtime scope
    libs_dir = root / "build/libs"
    libs = sorted(p.name for p in libs_dir.glob("*.jar")) if libs_dir.is_dir() else []
    check(libs == ["GeneCore-1.0.0.jar"], f"unexpected build/libs jars (must remain legacy only): {libs}")
    checks["runtime_scope"] = {
        "minecraft_launched": False, "game_tests_run": False, "final_jar_packaged": False,
        "build_libs_jars": libs, "expected_only_legacy_jar": libs == ["GeneCore-1.0.0.jar"],
    }

    # ------------------------------------------------------------------ 8. quest tables for the report
    zh = langs["zh_cn"]

    def table_row(d, is_ach):
        return {
            "id": d["id"],
            "title": zh.get(f"quest.genecore.{d['id']}.title", ""),
            "category": "achievements" if is_ach else d.get("category"),
            "achievement": is_ach,
            "event": d["event"],
            "target": d["target"],
            "prerequisites": d.get("prerequisites", []),
            "requires": d.get("requires", ""),
            "reward_rp": d.get("reward_rp", 0),
            "reward_items": [f"{r['item']} x{r['count']}" for r in d.get("reward_items", [])],
        }

    checks["quest_table"] = [table_row(d, False) for d in quests]
    checks["achievement_table"] = [table_row(d, True) for d in achievements]
    checks["tutorial_steps"] = [d["id"] for d in tutorial]
    checks["tutorial_total_rp"] = sum(d.get("reward_rp", 0) for d in tutorial)
    checks["total_reward_rp"] = sum(d.get("reward_rp", 0) for d, _ in all_defs)
    checks["event_hook_files"] = sorted(SOURCE_HOOKS)

    report = {
        "stage": 15,
        "errors": errors,
        "error_count": len(errors),
        "checks": checks,
        "deliverables_note": "No Minecraft launch, no GameTest run, no final JAR, no final packaging.",
        "notes": [
            "Stage 15 textures are copied byte-for-byte from the supplied ZIP at the fixed paths; "
            "8 item textures are 16x16 and quest_journal.png is 176x166; all labels/progress/buttons are drawn in code.",
            "quests.json is the single data source for 7 categories, 32 quests and 6 achievements; "
            "advanced_hybrid and Stage 13/14 conditional tasks are enabled only when QuestDependencies confirms the real class exists.",
            "Quest progress is pushed from real successful gameplay event sites in existing code; the quest package "
            "registers only PlayerLoggedInEvent and contains no tick handler.",
            "Rewards are one-shot through CodexData.tryClaimReward('stage15:' + questId) plus server-side revalidation "
            "of availability, completion and prerequisites; no crafting recipe outputs or consumes reward-only items.",
            "compileJava and stage15LogicTest pass (1693 checks); this is static/pure-Java verification, not in-game proof. "
            "No GameTest, client screen or server session was run.",
        ],
    }
    out = Path(args.json_out) if args.json_out else root / "dist/stage15/stage15_static_check.json"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "errors": errors, "error_count": len(errors), "json_files": len(json_files),
        "recipes": len(recipe_files), "textures": len(tex_report), "lang": lang_report,
        "quests": len(quests), "achievements": len(achievements), "hook_call_sites": hook_calls,
        "runtime_scope": checks["runtime_scope"],
    }, ensure_ascii=False))
    return 0 if not errors else 1


if __name__ == "__main__":
    raise SystemExit(main())
