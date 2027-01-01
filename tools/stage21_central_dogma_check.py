"""Stage 21 Central Dogma static integration checks (no Minecraft launch)."""
import json
import re
import sys
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "src/main/java/com/genecore"
RES = ROOT / "src/main/resources"
OUT = ROOT / "dist/stage21_central_dogma"

errors = []
warnings = []
checks = 0


def check(cond, msg):
    global checks
    checks += 1
    if not cond:
        errors.append(msg)


def read(path):
    return path.read_text(encoding="utf-8")


def need(rel):
    p = JAVA / rel
    check(p.is_file(), f"missing Java file {rel}")
    return read(p) if p.is_file() else ""


# 1. Core Stage 21 source files
java_files = [
    "foundation/core/VersionedCodec",
    "foundation/dna/DnaDataType", "foundation/dna/DnaGeneEntry", "foundation/dna/DnaData",
    "foundation/dna/DnaLimits", "foundation/dna/DnaTags", "foundation/dna/DnaService",
    "foundation/dna/DnaCopyTier", "foundation/dna/DnaEditorService",
    "foundation/biology/BiologicalTags", "foundation/biology/RnaType", "foundation/biology/RnaData",
    "foundation/biology/RnaTypeRegistry", "foundation/biology/RnaTranscriptionService",
    "foundation/biology/ProteinData", "foundation/biology/ProteinSynthesis",
    "items/DnaStacks", "items/ProteinStacks", "items/DnaItem", "items/ProteinItem",
    "machine/DnaReplicatorBlockEntity", "machine/DnaTranscriberBlockEntity",
    "machine/ProteinSynthesizerBlockEntity", "machine/DnaEditorBlockEntity",
    "machine/DnaEditorMenu", "client/DnaEditorScreen", "client/BiologicalDeviceScreen",
    "network/DnaEditorModePayload", "recipe/DnaCombineRecipe",
]
for f in java_files:
    need(f + ".java")

# 2. Unified DNA item/data contracts
dna_data = read(JAVA / "foundation/dna/DnaData.java")
for field in ["schema_version", "type", "genes", "source_kind", "source_species", "source_detail"]:
    check(f'"{field}"' in dna_data, f"DnaData codec missing field {field}")
check("VersionedCodec.alwaysWriteSchema" in dna_data, "DNA schema version always written on encode")
dna_types = read(JAVA / "foundation/dna/DnaDataType.java")
for t in ["SINGLE_GENE", "MULTI_GENE", "COMPLETE_GENOME"]:
    check(t in dna_types, f"DnaDataType missing {t}")
dna_tags = read(JAVA / "foundation/dna/DnaTags.java")
for t in ["genecore:dna/phototrophic", "genecore:dna/crystallization", "genecore:dna/bioluminescence",
          "genecore:dna/metabolism", "genecore:dna/organ", "genecore:dna/reproduction"]:
    check(t in dna_tags, f"DnaTags missing {t}")
dna_service = read(JAVA / "foundation/dna/DnaService.java")
for marker in ["combine(", "copy(", "extractRandom(", "addGene(", "removeGene("]:
    check(marker in dna_service, f"DnaService missing {marker}")
dna_limits = read(JAVA / "foundation/dna/DnaLimits.java")
for marker in ["limitOf", "resetOverrides", "setOverride"]:
    check(marker in dna_limits, f"DnaLimits missing {marker}")
dna_editor_service = read(JAVA / "foundation/dna/DnaEditorService.java")
for marker in ["ADD", "REMOVE", "REPLACE", "INCREASE", "DECREASE"]:
    check(marker in dna_editor_service, f"DnaEditorService missing mode {marker}")
copytier = read(JAVA / "foundation/dna/DnaCopyTier.java")
check("BASIC_SINGLE_ONLY" in copytier and "ADVANCED_MULTI_AND_GENOME" in copytier, "DnaCopyTier tiers")

# 3. RNA contracts
rna_data = read(JAVA / "foundation/biology/RnaData.java")
for field in ["rna_type", "source_gene", "protein", "transcription_info", "valid", "created_at", "ttl"]:
    check(f'"{field}"' in rna_data, f"RnaData codec missing {field}")
rna_registry = read(JAVA / "foundation/biology/RnaTypeRegistry.java")
for marker in ["forProtein", "forGene", "DEFAULT_TTL_TICKS"]:
    check(marker in rna_registry, f"RnaTypeRegistry missing {marker}")
rna_transcription = read(JAVA / "foundation/biology/RnaTranscriptionService.java")
for marker in ["transcribe(", "transcribeGenes(", "validate(", "usableRna("]:
    check(marker in rna_transcription, f"RnaTranscriptionService missing {marker}")
mod_items = read(JAVA / "registry/ModItems.java")
# Legacy single genecore:rna remains for old saves; Stage 21 adds no per-RNA-type items.
check(len(re.findall(r'registerItem\("rna"', mod_items)) == 1,
      "only the single legacy rna item exists; no per-RNA-type items")
check(len(re.findall(r'registerItem\("dna"', mod_items)) == 1, "unified DNA item registered")
check('registerItem("protein", ProteinItem::new)' in mod_items, "unified protein item uses ProteinItem")
check('registerItem("dna", DnaItem::new)' in mod_items, "unified DNA item uses DnaItem")

# 4. Protein contracts
protein_registry = read(JAVA / "foundation/biology/ProteinRegistry.java")
for marker in ["translateInternalRna", "translateAllRna", "materializable", "industrial()", "internal()"]:
    check(marker in protein_registry, f"ProteinRegistry missing {marker}")
protein_synthesis = read(JAVA / "foundation/biology/ProteinSynthesis.java")
for marker in ["profileOf", "energy(", "ticks("]:
    check(marker in protein_synthesis, f"ProteinSynthesis missing {marker}")
synthesizer = read(JAVA / "machine/ProteinSynthesizerBlockEntity.java")
for marker in ["DnaTranscriberBlockEntity", "RnaTranscriptionService.validate", "PROTEIN_NOT_MATERIALIZABLE",
               "RNA_EXPIRED", "PROTEIN_NOT_DEFINED", "ProteinStacks.of"]:
    check(marker in synthesizer, f"ProteinSynthesizer missing {marker}")
check("setSelectedProtein" not in synthesizer and "setProtein" not in synthesizer,
      "protein synthesizer has no manual protein selection")

# 5. Machine/data integration
mod_components = read(JAVA / "registry/ModDataComponents.java")
for comp, codec in [("dna_data", "DnaData.CODEC"), ("rna_data", "RnaData.CODEC"), ("protein_data", "ProteinData.CODEC")]:
    check(f'registerComponentType("{comp}"' in mod_components, f"missing component {comp}")
    check(codec in mod_components, f"component {comp} missing codec {codec}")
mod_blocks = read(JAVA / "registry/ModBlocks.java")
mod_bes = read(JAVA / "registry/ModBlockEntities.java")
mod_menus = read(JAVA / "registry/ModMenus.java")
genecore = read(JAVA / "GeneCore.java")
for machine in ["dna_editor", "dna_replicator_basic", "dna_replicator_advanced", "dna_transcriber", "protein_synthesizer"]:
    check(f'"{machine}"' in mod_blocks, f"ModBlocks missing {machine}")
    check(f'"{machine}"' in mod_bes, f"ModBlockEntities missing {machine}")
    check(f'"{machine}"' in mod_menus, f"ModMenus missing {machine}")
    check(f"ModBlockEntities.{machine.upper()}.get()" in genecore, f"GeneCore capabilities missing {machine}")
network = read(JAVA / "network/ModNetwork.java")
check("DnaEditorModePayload" in network and "handleDnaEditorMode" in network, "network payload registration")
client_setup = read(JAVA / "client/ClientSetup.java")
check("DnaEditorScreen" in client_setup and "BiologicalDeviceScreen" in client_setup, "screen registration")
extractor = read(JAVA / "machine/GeneExtractorBlockEntity.java")
for marker in ["LIVE_EXTRACTION_TICKS", "LIVE_EXTRACTION_ENERGY", "extractRandom", "tickLiveExtraction",
               "Stage20Stacks.animalOf"]:
    check(marker in extractor, f"GeneExtractor live extraction missing {marker}")
editor = read(JAVA / "machine/DnaEditorBlockEntity.java")
for marker in ["finalPlan.consumesReagent()", "extractItem(SLOT_TARGET", "handleModeRequest",
               "active_plan", "edit_mode"]:
    check(marker in editor, f"DnaEditorBlockEntity missing {marker}")
transcriber = read(JAVA / "machine/DnaTranscriberBlockEntity.java")
for marker in ["extractRnaForTransfer", "rnaBuffer", "RnaTranscriptionService.transcribe"]:
    check(marker in transcriber, f"DnaTranscriberBlockEntity missing {marker}")
replicator = read(JAVA / "machine/DnaReplicatorBlockEntity.java")
for marker in ["DnaService.copy", "sameContent"]:
    check(marker in replicator, f"DnaReplicatorBlockEntity missing {marker}")
recipe = read(JAVA / "recipe/DnaCombineRecipe.java")
check("DnaService.combine" in recipe and "DnaStacks.of" in recipe, "DnaCombineRecipe combines DNA")
mod_recipes = read(JAVA / "registry/ModRecipes.java")
check('"dna_combination"' in mod_recipes and "DnaCombineRecipe" in mod_recipes, "dna_combination serializer")
expr = read(JAVA / "foundation/expression/ExpressionService.java")
check("RnaTranscriptionService.transcribeGenes" in expr and "translateInternalRna" in expr,
      "ExpressionService reuses unified transcription/protein translation")

# 6. Resources
machines = ["dna_editor", "dna_replicator_basic", "dna_replicator_advanced", "dna_transcriber", "protein_synthesizer"]
for machine in machines:
    gui = RES / f"assets/genecore/textures/gui/{machine}.png"
    check(gui.is_file(), f"missing GUI texture {machine}.png")
    if gui.is_file():
        im = Image.open(gui)
        check(im.size == (176, 166), f"GUI {machine}.png must be 176x166, got {im.size}")
    for suffix in ["front", "front_active", "side", "top"]:
        tex = RES / f"assets/genecore/textures/block/{machine}_{suffix}.png"
        check(tex.is_file(), f"missing block texture {machine}_{suffix}.png")
        if tex.is_file():
            im = Image.open(tex)
            check(im.size == (16, 16), f"block texture {machine}_{suffix}.png must be 16x16, got {im.size}")
    json_files = [
        f"assets/genecore/blockstates/{machine}.json",
        f"assets/genecore/models/block/{machine}.json",
        f"assets/genecore/models/block/{machine}_active.json",
        f"assets/genecore/models/item/{machine}.json",
        f"data/genecore/loot_table/blocks/{machine}.json",
        f"data/genecore/recipe/{machine}.json",
    ]
    for jf in json_files:
        p = RES / jf
        check(p.is_file(), f"missing resource JSON {jf}")
        if p.is_file():
            try:
                data = json.loads(read(p))
                check(isinstance(data, dict) and data, f"empty/invalid JSON {jf}")
            except Exception as exc:
                check(False, f"JSON parse error {jf}: {exc}")
combine = RES / "data/genecore/recipe/dna_combination.json"
check(combine.is_file(), "missing dna_combination recipe JSON")
if combine.is_file():
    check(json.loads(read(combine)).get("type") == "genecore:dna_combination", "dna_combination recipe type")
en = json.loads(read(RES / "assets/genecore/lang/en_us.json"))
zh = json.loads(read(RES / "assets/genecore/lang/zh_cn.json"))
check(set(en) == set(zh), "EN/ZH lang key sets match")
check(len(en) == 1244 and len(zh) == 1244, f"lang key count 1244/1244 expected, got {len(en)}/{len(zh)}")
for key in ["container.genecore.dna_editor", "container.genecore.dna_replicator_basic",
            "container.genecore.dna_replicator_advanced", "container.genecore.dna_transcriber",
            "container.genecore.protein_synthesizer", "gui.genecore.dna_editor.mode.add",
            "gui.genecore.dna_editor.mode.remove", "gui.genecore.dna_editor.mode.replace",
            "gui.genecore.dna_editor.mode.increase", "gui.genecore.dna_editor.mode.decrease",
            "message.genecore.dna.status.max_copies", "message.genecore.rna.status.ok",
            "message.genecore.rna.validation.not_materializable"]:
    check(key in en and key in zh, f"missing Stage21 lang key {key}")

# 7. Tests/log evidence
for test_rel in ["src/test/java/com/genecore/GeneCoreStage21CentralDogmaLogicTest.java",
                 "src/test/java/com/genecore/GeneCoreStage21SampleTubeLogicTest.java"]:
    check((ROOT / test_rel).is_file(), f"missing test {test_rel}")
build_gradle = read(ROOT / "build.gradle")
check("stage21LogicTest" in build_gradle and "stage21SampleTubeLogicTest" in build_gradle,
      "Stage21 logic test tasks registered")
logs = {}
for key, filename, marker in [
    ("compile", "build_stage21_central_dogma_compile.log", "BUILD SUCCESSFUL"),
    ("stage21_logic_test", "build_stage21_logic_test.log", "Stage21CentralDogmaLogicTest passed: 908 checks"),
    ("sample_tube_test", "build_stage21_sample_tube_logic_test.log", "Stage 21 Sample Tube Logic: 464 checks passed"),
    ("full_logic_suite", "build_stage21_sample_tube_full_tests.log", "BUILD SUCCESSFUL"),
]:
    p = ROOT / filename
    if p.is_file():
        txt = p.read_text(encoding="utf-8", errors="replace")
        ok = marker in txt
        logs[key] = {"file": filename, "exists": True, "expected_marker": marker, "matched": ok}
        check(ok, f"log {filename} missing marker {marker}")
    else:
        logs[key] = {"file": filename, "exists": False, "expected_marker": marker, "matched": False}
        warnings.append(f"log not generated yet: {filename}")

OUT.mkdir(parents=True, exist_ok=True)
result = {
    "stage": "21-central-dogma",
    "checks": checks,
    "errors": errors,
    "warnings": warnings,
    "lang_keys": {"en_us": len(en), "zh_cn": len(zh)},
    "logs": logs,
    "status": "ok" if not errors else "failed",
}
(OUT / "static_check.json").write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(json.dumps(result, ensure_ascii=False, indent=2))
sys.exit(1 if errors else 0)
