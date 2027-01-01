#!/usr/bin/env python3
"""Stage 22 no-stability static audit (no Minecraft launch).

Verifies that the genome stability system is removed end to end:
model / mutation / compatibility / machines / energy / data components / integration
console / recipes / loot / tags / language / public API / example addons.
"""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
JAVA = ROOT / "src/main/java/com/genecore"
RES = ROOT / "src/main/resources"
ASSETS = RES / "assets/genecore"
DATA = RES / "data/genecore"
EXAMPLES = ROOT / "examples"
TESTS = ROOT / "src/test/java/com/genecore"

errors = []
checks = 0


def check(ok, msg):
    global checks
    checks += 1
    if not ok:
        errors.append(msg)


def read(path):
    return path.read_text(encoding="utf-8")


def java_files(root):
    return sorted(root.rglob("*.java")) if root.exists() else []


def json_files(root):
    return sorted(root.rglob("*.json")) if root.exists() else []


# 1. Removed classes / resources do not exist anymore.
removed_java = [
    "genecore/GeneStability.java",
    "items/StabilitySerumItem.java",
    "machine/GeneStabilizerBlock.java",
    "machine/GeneStabilizerBlockEntity.java",
    "machine/GeneStabilizerLogic.java",
    "machine/GeneStabilizerMenu.java",
    "client/GeneStabilizerScreen.java",
    "foundation/expression/StabilityReport.java",
]
for rel in removed_java:
    check(not (JAVA / rel).exists(), f"removed Java class still exists: {rel}")

removed_resources = [
    "blockstates/gene_stabilizer.json",
    "models/block/gene_stabilizer.json",
    "models/block/gene_stabilizer_active.json",
    "models/item/gene_stabilizer.json",
    "models/item/stability_catalyst.json",
    "models/item/stability_serum.json",
    "textures/block/gene_stabilizer_front.png",
    "textures/block/gene_stabilizer_front_active.png",
    "textures/block/gene_stabilizer_side.png",
    "textures/block/gene_stabilizer_top.png",
    "textures/gui/gene_stabilizer.png",
    "textures/item/stability_catalyst.png",
    "textures/item/stability_serum.png",
]
for rel in removed_resources:
    check(not (ASSETS / rel).exists(), f"removed asset still exists: {rel}")
check(not (DATA / "loot_table/blocks/gene_stabilizer.json").exists(), "stabilizer loot table still exists")
for rel in ("gene_stabilizer", "stability_catalyst", "stability_serum"):
    check(not (DATA / f"recipe/{rel}.json").exists(), f"removed recipe still exists: {rel}")

# 2. No stability vocabulary in runtime Java, resources, or example addons.
vocab = re.compile(r"stabil|稳定性|稳定器|稳定剂|稳定血清|稳定催化|稳定$", re.IGNORECASE)
for root in (ROOT / "src/main/java", RES, EXAMPLES):
    hits = []
    for p in sorted(root.rglob("*")):
        if p.is_file() and p.suffix in (".java", ".json", ".mcmeta", ".txt", ".md", ".js", ".gradle"):
            for i, line in enumerate(read(p).splitlines(), 1):
                if vocab.search(line):
                    hits.append(f"{p.relative_to(ROOT)}:{i}:{line.strip()[:120]}")
    check(not hits, f"stability vocabulary remains in {root.relative_to(ROOT)}: {hits[:8]}")

# 3. Foundation gene / genome / metadata / profile models carry no stability field.
gene = read(JAVA / "genecore/Gene.java")
gene_header = re.search(r"public record Gene\((.*?)\)\s*\{", gene, re.S)
check(gene_header is not None, "cannot parse Gene record header")
if gene_header:
    parts = [p.strip() for p in gene_header.group(1).split(",") if p.strip()]
    check(len(parts) == 12, f"Gene record must have 12 components (11 legacy + metadata), got {len(parts)}")
    check(not any("stability" in p.lower() for p in parts), "Gene record must not carry stability")
check("public Gene(String id, String sourceSpecies, GeneType type, boolean dominant, float expressionChance," in gene,
      "Gene 11-argument backwards-compatible constructor missing")
check("boolean mutation, String sequence) {" in gene and "GeneMetadata.DEFAULT" in gene
      and "stability" not in gene.lower(),
      "Gene constructors must be the 11-component no-stability form")
genome = read(JAVA / "foundation/gene/Genome.java")
check("public final class Genome" in genome and "private final List<GeneAllele> alleles;" in genome,
      "Genome must hold only the allele list")
check("public Genome(List<GeneAllele> alleles)" in genome and "stability" not in genome.lower(),
      "Genome constructor must be the single-argument allele list")
check("new Genome(List<GeneAllele>" in genome or ".apply(inst, Genome::new)" in genome,
      "Genome codec must decode directly into the allele-only constructor")
meta = read(JAVA / "foundation/gene/GeneMetadata.java")
check("record GeneMetadata(" in meta and "stability" not in meta.lower(), "GeneMetadata must not carry stability")
check("public static final GeneMetadata DEFAULT = new GeneMetadata(" in meta,
      "GeneMetadata.DEFAULT must exist")
profile = read(JAVA / "genecore/GeneticProfile.java")
check("stability" not in profile.lower(), "GeneticProfile must not carry stability")
check("recordMutationResult(String geneId, String source)" in profile,
      "GeneticProfile.recordMutationResult must take only geneId + source")
compat = read(JAVA / "compat/GeneCompatibility.java")
compat_block = re.search(r"enum GeneCompatibility\s*\{(.*?);", compat, re.S)
check(compat_block is not None, "cannot parse GeneCompatibility enum")
if compat_block:
    names = re.findall(r"\b([A-Z][A-Z_]+)\s*\(", compat_block.group(1))
    check(names == ["COMPATIBLE", "CONFLICT", "NEUTRAL"],
          f"GeneCompatibility must only have COMPATIBLE/CONFLICT/NEUTRAL, got {names}")
compat_rules = read(JAVA / "compat/GeneCompatibilityRules.java")
check("stabilityDelta" not in compat_rules and "pairStabilityDelta" not in compat_rules,
      "GeneCompatibilityRules must not expose stability deltas")
combination = read(JAVA / "compat/CombinationGene.java")
check("minStability" not in combination and "matches(Collection<String>" in combination,
      "CombinationGene must match gene sets only")
check("stabilityBonusFor" not in read(JAVA / "compat/CombinationGeneRegistry.java"),
      "CombinationGeneRegistry must not grant stability bonuses")

# 4. Fixed mutation chance and source set.
risk = read(JAVA / "genecore/MutationRiskEngine.java")
check("BASE_MUTATION_CHANCE = 0.04D" in risk, "MutationRiskEngine fixed 4% base chance missing")
check("public static double mutationChance()" in risk, "mutationChance must take no parameters")
check(re.search(r"resolve\(String speciesId, Collection<String> rawGenes,\s*String source, double roll, int pick\)", risk) is not None,
      "MutationRiskEngine.resolve signature must not accept stability")
check("stability" not in risk.lower(), "MutationRiskEngine must not mention stability")
mutagen = read(JAVA / "foundation/mutation/MutagenesisEngine.java")
check("BASE_CHANCE = 0.04D" in mutagen and "MAX_CHANCE = 0.95D" in mutagen,
      "MutagenesisEngine fixed base chance / cap missing")
check("public static double chance(MutationSource source)" in mutagen,
      "MutagenesisEngine.chance must take only MutationSource")
check("stabilityCost" not in mutagen and "stabilityBefore" not in mutagen and "stabilityAfter" not in mutagen,
      "MutagenesisEngine stability cost fields remain")
source = read(JAVA / "foundation/mutation/MutationSource.java")
source_enum = re.search(r"enum MutationSource\s*\{(.*?);", source, re.S)
check(source_enum is not None, "cannot parse MutationSource enum")
if source_enum:
    names = re.findall(r"\b([A-Z][A-Z_]+)\s*\(", source_enum.group(1))
    check(names == ["NATURAL", "BREEDING", "GENE_EDITING", "MUTAGEN_CYCLE", "MUTAGEN_ACTIVE"],
          f"MutationSource must have exactly five non-stability sources, got {names}")
inherit = read(JAVA / "compat/HybridInheritanceLogic.java")
check("public record Outcome(List<String> genes, double mutationChance, boolean mutated," in inherit,
      "HybridInheritanceLogic.Outcome must not carry stability")
check("STABILITY_REGRESSION" not in read(JAVA / "foundation/breeding/GenomeInheritance.java"),
      "GenomeInheritance must not apply stability regression")
check("LOW_STABILITY" not in read(JAVA / "foundation/breeding/BreedingStatus.java"),
      "BreedingStatus must not contain LOW_STABILITY")
check("public static Optional<TotipotentCell> reprogramFromSomatic(" in read(JAVA / "foundation/cell/TotipotentCell.java")
      and "stability" not in read(JAVA / "foundation/cell/TotipotentCell.java").lower(),
      "TotipotentCell reprogramming must not check stability")

# 5. Codex / research stream alignment.
codex = read(JAVA / "genecore/CodexData.java")
check("StabilityRecord" not in codex and "stabilityRecords" not in codex,
      "CodexData must not contain StabilityRecord stream")
check("record MutationRecord(String geneId, String species, String source, long time)" in codex,
      "MutationRecord must be the 4-field no-stability form")
research = read(JAVA / "genecore/ResearchService.java")
check("recordStabilityChange" not in research, "ResearchService must not expose recordStabilityChange")
check("public static int recordMutationEvent(CodexData codex, String geneId, String source, String species," in research,
      "ResearchService.recordMutationEvent must use the 5-argument no-stability form")

# 6. Machine status / energy profiles / calibratable list.
energy_path = next(JAVA.rglob("MachineEnergyRegistry.java"))
energy = read(energy_path)
check("GENE_STABILIZER" not in energy and "gene_stabilizer" not in energy,
      "MachineEnergyRegistry still references stabilizer")
profiles = re.findall(r"new MachineEnergyProfile\((.*?)\)\);", energy, re.S)
check(len(profiles) == 16, f"MachineEnergyRegistry must have 16 profiles, got {len(profiles)}")
calibratable = sum(1 for p in profiles if re.search(r",\s*true\s*,", p))
check(calibratable == 12, f"MachineEnergyRegistry must have 12 calibratable machines, got {calibratable}")
status_file = next(JAVA.rglob("MachineStatus.java"))
status = read(status_file)
check("STABILITY_MAX" not in status, "MachineStatus still contains STABILITY_MAX")
check("STABILITY" not in status.upper(), "MachineStatus still contains stability wording")

# 7. IntegrationService constants and 5 x 5 page layout.
svc = read(JAVA / "integration/IntegrationService.java")
for const, val in (("EXPECTED_ENERGY_PROFILES", 16), ("EXPECTED_CALIBRATABLE", 12),
                   ("EXPECTED_DATA_COMPONENTS", 19)):
    m = re.search(rf"{const}\s*=\s*(\d+);", svc)
    check(m is not None and int(m.group(1)) == val, f"{const} must be {val}, got {m.group(1) if m else None}")
ids_match = re.search(r"PAGE_ROW_IDS\s*=\s*\{(.*?)\};", svc, re.S)
check(ids_match is not None, "cannot parse PAGE_ROW_IDS")
if ids_match:
    ids = re.findall(r'"([a-z0-9_]+)"', ids_match.group(1))
    check(len(ids) == 25, f"PAGE_ROW_IDS must keep 25 slots for the 5x5 console layout, got {len(ids)}")
    check(len(set(ids)) == len(ids), "PAGE_ROW_IDS contains duplicate ids")
    check("sys_stability" not in ids, "sys_stability row still present")
    check(ids[10:15] == ["sys_genes", "sys_machines", "sys_energy", "sys_hybrid", "sys_dna"],
          f"systems page rows wrong: {ids[10:15]}")
    check(ids[15:20] == ["data_codex", "data_quest", "data_tutorial", "data_save", "data_authority"],
          f"data page rows shifted: {ids[15:20]}")
    check(ids[20:25] == ["issue_catalog", "issue_recipes", "issue_config", "issue_limits", "issue_ingame"],
          f"issues page rows shifted: {ids[20:25]}")
check('rows.add(new IntegrationRow("sys_dna",' in svc, "sys_dna row builder missing")
check("dataComponents == EXPECTED_DATA_COMPONENTS" in svc, "sys_dna row must compare data component count")

# 8. Data components / registries / automation / API.
components = read(JAVA / "registry/ModDataComponents.java")
comp_names = re.findall(r'registerComponentType\("([a-z0-9_]+)"', components)
check(len(comp_names) == 19, f"ModDataComponents must register 19 components, got {len(comp_names)}")
check(not any("stabil" in n for n in comp_names), "ModDataComponents still registers stability component")
for registry_name in ("ModItems.java", "ModBlocks.java", "ModBlockEntities.java"):
    text = read(JAVA / "registry" / registry_name)
    for token in ("STABILITY", "Stabilizer", "stabilizer", "stability_serum", "stability_catalyst"):
        check(token not in text, f"{registry_name} still references {token}")
automation = read(JAVA / "automation/AutomationControllerBlockEntity.java")
check("STABILIZER" not in automation.upper() and "stabil" not in automation.lower(),
      "AutomationController still routes the removed stabilizer")
api_gene = read(JAVA / "api/GeneSpec.java")
check(".stability(" not in api_gene and "stability(" not in api_gene and "Stability" not in api_gene,
      "GeneSpec must not expose stability builder API")
api_rule = read(JAVA / "api/InheritanceRuleSpec.java")
check("stability" not in api_rule.lower(), "InheritanceRuleSpec must not expose stability delta")
platform = read(JAVA / "extension/ExtensionPlatform.java")
check("inheritanceStabilityDelta" not in platform, "ExtensionPlatform must not expose inheritanceStabilityDelta")
addon = read(JAVA / "extension/AddonJsonCodec.java")
check("stability" not in addon.lower(), "AddonJsonCodec must not parse/emit stability")

# 9. Recipes / loot / tags / data JSON contain no removed ids.
banned_ids = ("genecore:gene_stabilizer", "genecore:stability_serum", "genecore:stability_catalyst")
for p in json_files(DATA):
    text = read(p)
    for banned in banned_ids:
        check(banned not in text, f"{p.relative_to(ROOT)} still references {banned}")
pickaxe = json.loads(read(RES / "data/minecraft/tags/block/mineable/pickaxe.json"))
check("genecore:gene_stabilizer" not in pickaxe.get("values", []), "pickaxe tag still includes stabilizer")
recipes = json_files(DATA / "recipe")
check(not any("stabil" in p.name.lower() for p in recipes), "a stability recipe file still exists")
for p in recipes:
    recipe = json.loads(read(p))
    result = recipe.get("result")
    if isinstance(result, dict):
        check(not any(b in str(result.get("id", "")) for b in banned_ids),
              f"{p.name} still outputs a removed stability item")

# 10. Language files symmetric clean (1357 keys each after v1.0 P1 data foundation).
zh = json.loads(read(ASSETS / "lang/zh_cn.json"))
en = json.loads(read(ASSETS / "lang/en_us.json"))
check(set(zh) == set(en), "zh_cn and en_us key sets must be identical")
check(len(zh) == 1357 and len(en) == 1357, f"lang key count must be 1357/1357, got {len(zh)}/{len(en)}")
for key in zh:
    check("stabil" not in key.lower() and "稳定" not in key, f"stability lang key remains: {key}")
for key in ("gui.genecore.integration.row.sys_dna.title", "gui.genecore.integration.row.sys_dna.detail"):
    check(key in zh and key in en, f"missing sys_dna lang key: {key}")
for key in list(zh) + list(en):
    value = str(zh.get(key, "")) + str(en.get(key, ""))
    check("stability" not in value.lower() and "稳定" not in value,
          f"stability wording remains in lang value: {key}")
for removed_key in ("item.genecore.stability_serum", "item.genecore.stability_catalyst",
                    "block.genecore.gene_stabilizer", "container.genecore.gene_stabilizer",
                    "gui.genecore.integration.row.sys_stability.title",
                    "gui.genecore.integration.row.sys_stability.detail"):
    check(removed_key not in zh and removed_key not in en, f"removed lang key still present: {removed_key}")

# 11. Old-save compatibility fixture remains tested (old stability field ignored by codecs).
stage19_test = read(TESTS / "GeneCoreStage19FoundationLogicTest.java")
check('\\"stability\\":90' in stage19_test and "still decode" in stage19_test,
      "Stage 19 test must keep the legacy stability JSON compatibility fixture")

# 12. No release JAR produced by this audit (informational check only: source zip is separate).
print(json.dumps({"errors": errors, "checks": checks, "status": "passed" if not errors else "failed"},
                 ensure_ascii=False))
raise SystemExit(1 if errors else 0)
