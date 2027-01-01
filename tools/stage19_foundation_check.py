#!/usr/bin/env python3
"""Stage 19 Foundation Refactor static check for the GeneCore mod (MC 1.21.1 / NeoForge 21 / Java 21).

Read-only: inspects src/main/java + src/main/resources + build.gradle, never launches Minecraft,
never runs Gradle and never mutates project files except writing the JSON report.

Default output: dist/stage19_foundation/stage19_static_check.json
"""
from __future__ import annotations

import argparse
import datetime as _dt
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC_JAVA = ROOT / "src/main/java"
JAVA = SRC_JAVA / "com/genecore"
FOUND = JAVA / "foundation"
RES = ROOT / "src/main/resources"
LANG = RES / "assets/genecore/lang"
RECIPE = RES / "data/genecore/recipe"
DEFAULT_OUT = ROOT / "dist/stage19_foundation/stage19_static_check.json"

PURE_EXTERNAL_ALLOW = ("java.", "com.mojang.serialization.")
ALLOWED_INDUSTRIAL_ITEMS = {
    "minecraft:amethyst_shard", "minecraft:glowstone_dust", "minecraft:glow_ink_sac", "genecore:protein",
}
EXPECTED_MODULE_DIRS = ["core", "gene", "biology", "dna", "expression", "animal", "production",
                        "bioindustry", "artificiallife", "integrations", "runtime"]


class Audit:
    def __init__(self) -> None:
        self.errors: list[str] = []
        self.warnings: list[str] = []
        self.checks = 0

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


def java_files(pkg: Path) -> list[Path]:
    return sorted(pkg.glob("*.java"))


def import_lines(text: str) -> list[str]:
    return re.findall(r"^\s*import\s+(?:static\s+)?([\w.*]+)\s*;", text, re.M)


def parse_module_enum(text: str) -> dict[str, dict]:
    modules: dict[str, dict] = {}
    pattern = re.compile(r"([A-Z_]+)\(\"com\.genecore\.foundation\.(\w+)\",\s*List\.of\(([^)]*)\)\)", re.S)
    for m in pattern.finditer(text):
        name, pkg, deps = m.group(1), m.group(2), m.group(3)
        deps_list = [d.strip() for d in deps.split(",") if d.strip()]
        modules[name] = {"package": pkg, "deps": deps_list}
    return modules


def audit_modules(audit: Audit, details: dict) -> None:
    dirs = [d.name for d in FOUND.iterdir() if d.is_dir()] if FOUND.exists() else []
    audit.check(sorted(dirs) == sorted(EXPECTED_MODULE_DIRS), "foundation package layout matches expected 11 modules",
                f"found={sorted(dirs)}")
    stats = {}
    for d in EXPECTED_MODULE_DIRS:
        pkg_dir = FOUND / d
        files = java_files(pkg_dir) if pkg_dir.exists() else []
        audit.check(len(files) > 0, f"foundation module package non-empty: {d}", str(len(files)))
        stats[d] = {"files": len(files), "lines": sum(len(read(f).splitlines()) for f in files),
                    "java_files": [f.name for f in files]}

    module_src = read(FOUND / "core/FoundationModule.java")
    modules = parse_module_enum(module_src)
    audit.check(len(modules) == 10, "FoundationModule declares 10 pure modules", str(sorted(modules)))
    details["modules"] = modules
    audit.check("runtime" not in [m["package"] for m in modules.values()],
                "runtime adapter is not declared as a pure module")

    pkg_of_dir = {d: f"com.genecore.foundation.{d}" for d in EXPECTED_MODULE_DIRS}
    declared = {}
    for name, info in modules.items():
        audit.check(info["package"] in pkg_of_dir, f"module {name} package root exists", info["package"])
        audit.check(name not in info["deps"], f"module {name} does not depend on itself")
        cap = "core" if name == "CORE" else info["package"].split(".")[-1]
        declared[cap] = {"name": name, "deps": {modules[d]["package"].split(".")[-1] for d in info["deps"] if d in modules}}

    # acyclic check (DFS with colouring)
    colour: dict[str, int] = {}
    cycle = []

    def dfs(node: str, stack: list[str]) -> None:
        colour[node] = 1
        stack.append(node)
        for nxt in declared.get(node, {}).get("deps", set()):
            if colour.get(nxt) == 1:
                cycle.append(" -> ".join(stack + [nxt]))
            elif colour.get(nxt, 0) == 0 and nxt in declared:
                dfs(nxt, stack)
        stack.pop()
        colour[node] = 2

    for node in declared:
        if colour.get(node, 0) == 0:
            dfs(node, [])
    audit.check(not cycle, "FoundationModule dependency graph is acyclic", "; ".join(cycle))

    # pure modules: no Minecraft / legacy imports, only declared module dependencies
    pure_files = 0
    pure_lines = 0
    for d in EXPECTED_MODULE_DIRS:
        if d == "runtime":
            continue
        pkg_dir = FOUND / d
        if not pkg_dir.exists():
            continue
        allowed_dirs = {d} | declared.get(d, {}).get("deps", set())
        for f in java_files(pkg_dir):
            pure_files += 1
            text = read(f)
            pure_lines += len(text.splitlines())
            rel = f.name
            audit.check("net.minecraft." not in text and "net.neoforged." not in text,
                        f"pure module free of Minecraft/NeoForge references: {d}/{rel}")
            for imp in import_lines(text):
                if imp.startswith("com.genecore.foundation."):
                    target = imp.split(".")[3] if len(imp.split(".")) > 3 else ""
                    audit.check(target in allowed_dirs,
                                f"{d}/{rel} import {imp} respects declared module dependencies",
                                f"allowed={sorted(allowed_dirs)}")
                elif imp.startswith("com.genecore."):
                    audit.check(False, f"pure module {d}/{rel} must not import legacy mod code", imp)
                elif imp.startswith(PURE_EXTERNAL_ALLOW):
                    pass
                else:
                    audit.check(False, f"pure module {d}/{rel} imports unexpected external type", imp)
    details["pure_file_count"] = pure_files
    details["pure_line_count"] = pure_lines

    # runtime adapter: only layer allowed to touch Minecraft + legacy code
    runtime_dir = FOUND / "runtime"
    runtime_files = java_files(runtime_dir) if runtime_dir.exists() else []
    audit.check(len(runtime_files) == 4, "runtime adapter holds the 4 bridge classes", str(len(runtime_files)))
    runtime_imports = set()
    for f in runtime_files:
        text = read(f)
        for imp in import_lines(text):
            runtime_imports.add(imp)
            audit.check(not imp.startswith("com.genecore.client"),
                        f"runtime {f.name} must not depend on client package", imp)
    audit.check(any(i.startswith("net.minecraft.") for i in runtime_imports),
                "runtime adapter is the Minecraft-facing layer")
    details["runtime_imports"] = sorted(runtime_imports)
    details["module_stats"] = stats


def audit_gene_layer(audit: Audit, details: dict) -> None:
    catalog = read(JAVA / "genecore/GeneCatalog.java")
    reg_calls = re.findall(r"register\(new Gene\(", catalog)
    audit.check(len(reg_calls) == 21, "GeneCatalog registers exactly 21 genes", str(len(reg_calls)))
    segments = catalog.split("register(new Gene(")[1:]
    audit.check(len(segments) == 21, "GeneCatalog has 21 registration blocks", str(len(segments)))
    with_meta = sum(1 for s in segments if ".withMetadata(GeneMetadata.of(" in s)
    audit.check(with_meta == 21, "all 21 GeneCatalog entries carry unified GeneMetadata", f"{with_meta}/21")
    const_ids = [m.group(1) for m in re.finditer(r"register\(new Gene\(([A-Z][A-Z0-9_]*),", catalog)]
    audit.check(len(set(const_ids)) == 21, "GeneCatalog gene id constants are distinct", str(len(set(const_ids))))
    audit.check("GeneRegistry.setBootstrapper(" in catalog and "GeneRegistry.register(gene.definition())" in catalog,
                "GeneCatalog installs the GeneRegistry bootstrapper and mirrors definitions")

    prod = re.findall(
        r'\.production\(\s*"([^"]+)",\s*"([^"]+)",\s*"([^"]+)",\s*(\d+),\s*(\d+),\s*(\d+),\s*"([^"]+)"\)', catalog)
    audit.check(len(prod) == 6, "GeneCatalog declares 6 gene-driven production capabilities", str(len(prod)))
    caps = []
    for cap_id, protein_id, item_id, count, cycle, nutrient, env_id in prod:
        audit.check(item_id in ALLOWED_INDUSTRIAL_ITEMS, f"production {cap_id} outputs a whitelisted industrial item",
                    item_id)
        audit.check(int(cycle) >= 20, f"production {cap_id} cycle respects MIN_CYCLE_TICKS", cycle)
        audit.check(int(count) >= 1 and int(nutrient) >= 1, f"production {cap_id} has positive count/nutrient")
        audit.check(bool(env_id.strip()), f"production {cap_id} names an environment requirement")
        caps.append({"id": cap_id, "protein": protein_id, "item": item_id, "count": int(count),
                     "cycleTicks": int(cycle), "nutrientCost": int(nutrient), "environment": env_id})
    details["production_capabilities"] = caps

    proteins = read(FOUND / "biology/BuiltinProteins.java")
    industrial_ids = re.findall(r'ProteinDefinition\.industrial\("([^"]+)",\s*GeneIds\.([A-Z_0-9]+)', proteins)
    internal_count = len(re.findall(r"ProteinDefinition\.internal\(", proteins))
    audit.check(len(industrial_ids) == 6, "BuiltinProteins registers 6 industrial proteins", str(len(industrial_ids)))
    audit.check(internal_count == 21, "BuiltinProteins registers 21 internal proteins", str(internal_count))
    cap_proteins = {c["protein"] for c in caps}
    reg_industrial = {p[0] for p in industrial_ids}
    audit.check(cap_proteins == reg_industrial, "production capability proteins match BuiltinProteins industrial set",
                f"cap={sorted(cap_proteins)} reg={sorted(reg_industrial)}")
    details["industrial_proteins"] = sorted(reg_industrial)

    gene = read(JAVA / "genecore/Gene.java")
    for token in ("GeneMetadata metadata", "withMetadata(", "definition()", "withOwner("):
        audit.check(token in gene, f"Gene record carries foundation bridge token: {token}")
    audit.check("record Gene(" in gene, "Gene stays a record")
    gc = read(JAVA / "genecore/GeneCatalog.java")
    audit.check("public static synchronized void register(Gene gene)" in gc, "GeneCatalog.register signature preserved")

    definition = read(FOUND / "gene/GeneDefinition.java")
    for token in ("GeneMetadata metadata", "conflictsWith(", "isCompatibleWith(", "stabilityImpact()",
                  "productionCapabilities()", "organs()", "appearanceTraits", "environmentRequirement("):
        audit.check(token in definition, f"GeneDefinition exposes {token}")
    audit.check("record GeneDefinition(" in definition, "GeneDefinition is a stable record")

    registry = read(FOUND / "gene/GeneRegistry.java")
    for token in ("setBootstrapper(", "ensureBootstrapped(", "public static synchronized GeneDefinition get(",
                  "all()", "mutationPool()", "compatibleWith(", "byCategory("):
        audit.check(token in registry, f"GeneRegistry exposes {token}")
    audit.check("private static void ensureBootstrapped()" in registry,
                "GeneRegistry bootstraps outside the registry lock")

    meta = read(FOUND / "gene/GeneMetadata.java")
    for token in ("EnvironmentRequirement", "ProductionCapability", "OrganDescriptor", "GeneEffect"):
        audit.check(token in meta, f"GeneMetadata covers {token}")
    ids = read(FOUND / "gene/GeneIds.java")
    for const in ("CHICKEN_FEATHER", "CRYSTAL", "ARMOR", "GIANT", "GLOW", "SWIFT", "SPIKE", "LUMINOUS",
                  "THORN_ARMOR", "FROST_ADAPTATION", "BIOLUMINESCENCE", "HARDY_CONSTITUTION", "HYPER_METABOLISM",
                  "TOXIC_SPINES"):
        audit.check(f"String {const} " in ids, f"GeneIds declares {const}")
    fv = read(FOUND / "core/FoundationVersion.java")
    for const in ("FOUNDATION", "LEGACY_PROFILE_SCHEMA", "GENETIC_PROFILE_SCHEMA", "ANIMAL_DATA_SCHEMA",
                  "HOSTED_ANIMAL_SCHEMA", "HOSTING_INDEX_SCHEMA", "DNA_SAMPLE_SCHEMA", "EXPRESSION_SCHEMA"):
        audit.check(const in fv, f"FoundationVersion declares {const}")
    details["gene_catalog_constants"] = const_ids


def audit_dna_rna_protein(audit: Audit, details: dict) -> None:
    dna = read(FOUND / "dna/DnaSample.java")
    for token in ("schemaVersion", "CODEC", "public static DnaSample extract(", "toGenome(", "withMutationTrace",
                  "withAlleles", "withStability"):
        audit.check(token in dna, f"DnaSample exposes {token}")
    svc = read(FOUND / "dna/DnaSampleService.java")
    for status in ("OK", "UNKNOWN_GENE", "DUPLICATE_GENE", "INCOMPATIBLE_SPECIES", "CONFLICT",
                   "GENE_LIMIT_REACHED", "GENE_ABSENT"):
        audit.check(status in svc, f"DnaSampleService.EditStatus declares {status}")
    audit.check("MAX_GENES = 8" in svc, "DnaSampleService limits a genome to 8 genes")
    stacks = read(JAVA / "items/GeneCoreStacks.java")
    for token in ("dnaSampleOf(", "withDnaSample(", "applySampleEdit(", "writeDnaSample("):
        audit.check(token in stacks, f"GeneCoreStacks bridges {token}")
    per_gene_items = [p.name for p in (JAVA / "items").glob("*.java")
                      if "Dna" in p.name or "Rna" in p.name or "RNA" in p.name or "DNA" in p.name]
    audit.check(not per_gene_items, "no per-gene/per-RNA item classes exist", str(per_gene_items))
    item_files = sorted(p.name for p in (JAVA / "items").glob("*.java"))
    audit.check(len(item_files) == 31, "items package unchanged: 30 item classes + GeneCoreStacks",
                str(len(item_files)))
    details["item_class_count"] = len(item_files) - 1

    rna = read(FOUND / "biology/RnaTransientPool.java")
    for token in ("ttlTicks", "releaseAll(", "sweep(", "transcribeGenome(", "transcribeIds(",
                  "translateAll(", "ArrayDeque", "maxTranscripts"):
        audit.check(token in rna, f"RnaTransientPool exposes {token}")
    transcript = read(FOUND / "biology/RnaTranscript.java")
    audit.check("record RnaTranscript(" in transcript or "final class RnaTranscript" in transcript,
                "RnaTranscript transient data type exists")

    pr = read(FOUND / "biology/ProteinRegistry.java")
    audit.check("translate(" in pr and "INTERNAL" in pr, "ProteinRegistry translates only internal proteins")
    audit.check("industrial(" in pr and "internal(" in pr, "ProteinRegistry separates internal and industrial proteins")
    ptype = read(FOUND / "biology/ProteinType.java")
    audit.check("INTERNAL" in ptype and "INDUSTRIAL" in ptype, "ProteinType declares INTERNAL and INDUSTRIAL")
    # industrial protein items must be pre-existing items, never newly registered per protein
    mod_items = read(JAVA / "registry/ModItems.java")
    for bad in ("crystal_nucleation_enzyme", "biofluorescein_synthase", "luminous_photoprotein",
                "cryo_industrial_enzyme", "thermostable_industrial_enzyme", "venom_industrial_enzyme"):
        audit.check(bad not in mod_items, f"no dedicated item is registered for industrial protein {bad}")
    details["dna_sample_service_max_genes"] = 8


def audit_expression(audit: Audit, details: dict) -> None:
    svc = read(FOUND / "expression/ExpressionService.java")
    for token in ("evaluateCached(", "evaluate(", "RnaTransientPool", "ProteinRegistry.translate(", "withActive(true)",
                  "ExpressionResult", "ExpressionCacheKey"):
        audit.check(token in svc, f"ExpressionService exposes {token}")
    res = read(FOUND / "expression/ExpressionResult.java")
    for token in ("activeGenes", "abilities", "organs", "appearance", "productionCapabilities", "environmentNeeds",
                  "metabolism", "proteins", "stability", "suppressedGenes", "primaryProductionCapability()"):
        audit.check(token in res, f"ExpressionResult exposes {token}")
    cache = read(FOUND / "expression/ExpressionCache.java")
    for token in ("DEFAULT_CAPACITY = 2048", "LinkedHashMap", "removeEldestEntry", "invalidateOwner(", "evictions",
                  "hitRate()"):
        audit.check(token in cache, f"ExpressionCache exposes {token}")
    key = read(FOUND / "expression/ExpressionCacheKey.java")
    for token in ("ownerId", "expressionVersion", "genomeFingerprint", "combinationId", "growthStage"):
        audit.check(token in key, f"ExpressionCacheKey includes {token}")
    engine = read(JAVA / "genecore/ExpressionEngine.java")
    audit.check("ExpressionService.evaluateCached(" in engine and "ExpressionCache.shared()" in engine,
                "ExpressionEngine.refresh delegates to unified ExpressionService + shared cache")
    audit.check(re.search(r"tickCounter\s*%\s*100", engine) is None,
                "ExpressionEngine no longer performs a periodic % 100 full refresh")
    audit.check("profile.forceRefresh" in engine, "ExpressionEngine refreshes only on forceRefresh events")
    stability = read(FOUND / "expression/StabilityReport.java")
    audit.check("mutationChanceFor(" in stability and "bandOf(" in stability, "StabilityReport computes band and chance")
    if "cache" not in details:
        details["cache"] = {}
    details["cache"].update({"default_capacity": 2048, "key_fields": ["ownerId", "expressionVersion", "speciesId",
                                                                       "growthStage", "genomeFingerprint",
                                                                       "combinationId"]})


def audit_animal_data(audit: Audit, details: dict) -> None:
    profile = read(JAVA / "genecore/GeneticProfile.java")
    for token in ('"schema_version"', '"individual_id"', '"expression_version"', "bumpExpressionVersion(",
                  "setIndividualId(", "public Genome genome()", "public static GeneticProfile fromGenome(",
                  "AnimalMigration.", "optionalFieldOf(\"schema_version\"", "optionalFieldOf(\"individual_id\"",
                  "optionalFieldOf(\"expression_version\""):
        audit.check(token in profile, f"GeneticProfile exposes {token}")
    audit.check("LEGACY_PROFILE_SCHEMA" in profile and "rawSchemaVersion <" in profile,
                "GeneticProfile only derives legacy combinations for legacy-schema rows")
    for token in ("schemaVersion()", "individualId()", "expressionVersion()", "markGenomeChanged()"):
        audit.check(token in profile, f"GeneticProfile keeps {token}")

    animal = read(FOUND / "animal/AnimalData.java")
    for token in ("CODEC", "record AnimalData(", "withProductionState(", "deriveExpression(", "withDerivedExpression(",
                  "hasIndividualId(", "withGenome("):
        audit.check(token in animal, f"AnimalData exposes {token}")
    mig = read(FOUND / "animal/AnimalMigration.java")
    for token in ("isLegacy(", "migrateProfileSchema(", "resolveIndividualId(", "resolveExpressionVersion(",
                  "resolveGrowthStage(", "resolveGrowthFactor(", "resolveProductionState(", "resolveSpecies("):
        audit.check(token in mig, f"AnimalMigration exposes {token}")
    stage = read(FOUND / "animal/GrowthStageId.java")
    for token in ("JUVENILE", "ADOLESCENT", "ADULT", "expressionFactor"):
        audit.check(token in stage, f"GrowthStageId exposes {token}")
    attachments = read(JAVA / "registry/ModAttachments.java")
    for token in (".serialize(GeneticProfile.CODEC)", ".sync(GeneticProfile.STREAM_CODEC)", ".copyOnDeath()"):
        audit.check(token in attachments, f"ModAttachments keeps {token}")
    bridge = read(FOUND / "runtime/GenomeBridge.java")
    for token in ("genomeOf(", "profileOf(", "sampleOf("):
        audit.check(token in bridge, f"GenomeBridge exposes {token}")
    svc = read(FOUND / "runtime/AnimalDataService.java")
    for token in ("ensureIdentity(", "expressionInput(", "toAnimalData(", "restoreProfile(", "speciesIdOf(",
                  "stageIdOf(", "growthFactorOf("):
        audit.check(token in svc, f"AnimalDataService exposes {token}")
    details["animal_schema"] = 2


def audit_hosting(audit: Audit, details: dict) -> None:
    store = read(FOUND / "runtime/HostedAnimalStore.java")
    for token in ("extends SavedData", '"genecore_hosted_animals"', "computeIfAbsent(", "productionStateOf(",
                  "rememberProductionState(", "forgetProductionState(", "public static void flush("):
        audit.check(token in store, f"HostedAnimalStore exposes {token}")
    hosted = read(FOUND / "production/HostedAnimalData.java")
    for token in ("schemaVersion", "CODEC", "chamberKey()", "withAnimal("):
        audit.check(token in hosted, f"HostedAnimalData exposes {token}")
    registry = read(FOUND / "production/HostingRegistry.java")
    for token in ("DUPLICATE_UUID", "CHAMBER_OCCUPIED", "INVALID_DATA", "tryHost(", "release(", "isConsistent(",
                  "CODEC", "fromMap("):
        audit.check(token in registry, f"HostingRegistry exposes {token}")
    chamber = read(FOUND / "production/ChamberLocation.java")
    for token in ("fromKey(", "key()", "toEncodedKey(", "decodeKey("):
        audit.check(token in chamber, f"ChamberLocation exposes {token}")
    service = read(FOUND / "runtime/HostingService.java")
    host_body = service.split("public static Outcome host(")[1].split("public static Outcome release(")[0] \
        if "public static Outcome host(" in service else ""
    idx_try = host_body.find("tryHost(")
    idx_flush = host_body.find("HostedAnimalStore.flush(")
    idx_discard = host_body.find("entity.discard()")
    audit.check(idx_try >= 0 and idx_flush > idx_try and idx_discard > idx_flush,
                "host(): tryHost -> flush store -> discard entity (strict order)",
                f"try={idx_try} flush={idx_flush} discard={idx_discard}")
    audit.check("store.registry().release(chamber);" in host_body,
                "host() rolls the reservation back when flush fails")
    rel_body = service.split("private static Outcome releaseAt(")[1].split("private static LivingEntity createEntity(")[0] \
        if "private static Outcome releaseAt(" in service else ""
    audit.check("store.registry().release(chamber)" in rel_body,
                "release(): removes the hosted record before spawning")
    audit.check("addFreshEntity" in rel_body, "release(): spawns the restored entity into the world")
    audit.check("store.registry().tryHost(chamber, record)" in rel_body,
                "release(): rolls the reservation back when spawn fails")
    audit.check("setUUID(" in service and "restoreProfile(" in service,
                "release(): restores original UUID + profile data on the spawned entity")
    audit.check("release(" in service and "releaseAt(" in service and "evacuate(" in service,
                "release()/evacuate() delegate to the shared releaseAt path")
    for token in ("evacuate(", "settle(", "settleRecord(", "sampleEnvironment(", "isHosted(", "recordAt("):
        audit.check(token in service, f"HostingService exposes {token}")
    settle = read(FOUND / "production/ProductionSettlement.java")
    for token in ("MAX_CATCHUP_CYCLES = 64", "BLOCKED_NO_POWER", "BLOCKED_ENVIRONMENT", "BLOCKED_NO_NUTRIENTS",
                  "OUTPUT_FULL", "IDLE_NO_CAPABILITY", "nutrientCostPerCycle(", "requirementOf("):
        audit.check(token in settle, f"ProductionSettlement exposes {token}")
    env = read(FOUND / "production/ProductionEnvironment.java")
    audit.check("basic(" in env and "blockLight" in env and "biomeTemperature" in env and "night" in env,
                "ProductionEnvironment carries power/nutrient/light/temperature/night inputs")
    details["hosting"] = {"store": "genecore_hosted_animals (overworld SavedData)",
                          "statuses": ["OK", "NOT_GENETIC_ANIMAL", "INVALID", "DUPLICATE_UUID", "CHAMBER_OCCUPIED",
                                       "PERSIST_FAILED", "NOT_FOUND", "SPAWN_FAILED"]}


def audit_legacy_migrations(audit: Audit, details: dict) -> None:
    mutant = read(JAVA / "genecore/MutantVariantEffects.java")
    audit.check("profile.isActive(" in mutant, "MutantVariantEffects uses direct profile.isActive checks")
    audit.check("activeGeneIds" not in mutant, "MutantVariantEffects.tick no longer allocates activeGeneIds per tick")
    audit.check("variantFor" not in mutant, "MutantVariantEffects no longer resolves variant objects per tick")
    audit.check("EntityType.CHICKEN" in mutant, "MutantVariantEffects keeps legacy species gating constants")

    bioindustry = read(FOUND / "bioindustry/BioIndustryExtension.java")
    audit.check("interface BioIndustryExtension" in bioindustry, "BioIndustry extension interface reserved")
    registry = read(FOUND / "bioindustry/BioIndustryRegistry.java")
    audit.check("register(" in registry and "all()" in registry, "BioIndustryRegistry is an extension registry")
    al = read(FOUND / "artificiallife/ArtificialLifeExtension.java")
    audit.check("interface ArtificialLifeExtension" in al, "ArtificialLife extension interface reserved")
    integ = read(FOUND / "integrations/GeneCoreIntegration.java")
    audit.check("interface GeneCoreIntegration" in integ, "GeneCoreIntegration interface reserved")
    compat = sorted(p.name for p in (JAVA / "compat").glob("*.java")) if (JAVA / "compat").exists() else []
    audit.check("CombinationEngine.java" in compat and "CombinationGeneRegistry.java" in compat,
                "legacy combination compatibility engine kept", str(compat))
    gateway = read(JAVA / "genecore/MutationRiskEngine.java")
    audit.check("MutationRiskEngine" in gateway, "legacy MutationRiskEngine present")
    details["legacy_packages"] = sorted(p.name for p in JAVA.iterdir() if p.is_dir())


def audit_resources(audit: Audit, details: dict) -> None:
    key_sets = {}
    for name in ("zh_cn.json", "en_us.json"):
        p = LANG / name
        audit.check(p.exists(), f"lang file exists: {name}")
        data = json.loads(read(p))
        key_sets[name] = set(data.keys())
        audit.check(len(data) == 998, f"{name} has 998 keys (stage18 baseline)", str(len(data)))
        blank = [k for k, v in data.items() if not isinstance(v, str) or not v.strip()]
        audit.check(not blank, f"{name} values are non-blank strings", str(blank[:5]))
    if len(key_sets) == 2:
        zh, en = key_sets["zh_cn.json"], key_sets["en_us.json"]
        audit.check(zh == en, "zh_cn and en_us carry identical key sets",
                    f"zh-only={sorted(zh - en)[:8]} en-only={sorted(en - zh)[:8]}")

    recipes = sorted(RECIPE.glob("*.json")) if RECIPE.exists() else []
    audit.check(len(recipes) == 83, "data/genecore/recipe holds 83 recipes (stage18 GUI merge baseline)",
                str(len(recipes)))
    bad_json = []
    json_count = 0
    for p in RES.rglob("*.json"):
        json_count += 1
        try:
            json.loads(read(p))
        except Exception as exc:  # noqa: BLE001
            bad_json.append(f"{p.relative_to(RES)}: {exc}")
    audit.check(not bad_json, "all resource JSON files parse", "; ".join(bad_json[:6]))
    details["resources"] = {"json_files": json_count, "recipes": len(recipes), "lang_keys": 998}

    gradle = read(ROOT / "build.gradle")
    audit.check("stage19LogicTest" in gradle and "GeneCoreStage19FoundationLogicTest" in gradle,
                "build.gradle registers the stage19LogicTest task")
    test_file = ROOT / "src/test/java/com/genecore/GeneCoreStage19FoundationLogicTest.java"
    audit.check(test_file.exists(), "Stage 19 logic test source exists")
    if test_file.exists():
        t = read(test_file)
        audit.check("Stage19FoundationLogicTest passed:" in t, "logic test prints a passed summary with check count")
    create_hits = []
    for f in SRC_JAVA.rglob("*.java"):
        txt = read(f)
        if "com.simibubi" in txt or "net.createmod" in txt:
            create_hits.append(str(f.relative_to(SRC_JAVA)))
    audit.check(not create_hits, "no Create integration was introduced", str(create_hits))
    audit.check(not (ROOT / "src/main/java/com/genecore/foundation").joinpath("runtime").joinpath("client").exists(),
                "no client-side foundation package exists")


def main() -> int:
    parser = argparse.ArgumentParser(description="Stage 19 foundation static check")
    parser.add_argument("--output", default=str(DEFAULT_OUT))
    args = parser.parse_args()

    audit = Audit()
    details: dict = {}
    audit_modules(audit, details)
    audit_gene_layer(audit, details)
    audit_dna_rna_protein(audit, details)
    audit_expression(audit, details)
    audit_animal_data(audit, details)
    audit_hosting(audit, details)
    audit_legacy_migrations(audit, details)
    audit_resources(audit, details)

    out = Path(args.output)
    out.parent.mkdir(parents=True, exist_ok=True)
    report = {
        "stage": "stage19_foundation",
        "generated_at": _dt.datetime.now().astimezone().isoformat(timespec="seconds"),
        "root": str(ROOT),
        "error_count": len(audit.errors),
        "warning_count": len(audit.warnings),
        "check_count": audit.checks,
        "errors": audit.errors,
        "warnings": audit.warnings,
        "details": details,
    }
    out.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Stage19 foundation static check: errors={len(audit.errors)} warnings={len(audit.warnings)} "
          f"checks={audit.checks} -> {out}")
    for err in audit.errors[:60]:
        print("  ERROR:", err)
    for warn in audit.warnings[:20]:
        print("  WARN:", warn)
    return 1 if audit.errors else 0


if __name__ == "__main__":
    sys.exit(main())
