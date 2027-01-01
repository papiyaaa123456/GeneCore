#!/usr/bin/env python3
"""Stage 22 static checks for the GeneCore Extension Platform (no Minecraft launch)."""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "src" / "main" / "java"

checks = 0
errors = []
warnings = []


def check(condition: bool, message: str) -> None:
    global checks
    checks += 1
    if not condition:
        errors.append(message)


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def main() -> int:
    global checks
    api_dir = SRC / "com" / "genecore" / "api"
    ext_dir = SRC / "com" / "genecore" / "extension"

    expected_api = {
        "ApiVersion.java", "ValidationResult.java", "Diagnostic.java", "ContentOrigin.java",
        "ContentType.java", "AddonDescriptor.java", "GeneSpec.java", "GeneCategorySpec.java",
        "GeneEffectContribution.java", "SpeciesSpec.java", "OrganSpec.java", "BehaviorSpec.java",
        "InheritanceRuleSpec.java", "MachineSpec.java", "ProcessingRecipeSpec.java",
        "ResearchTreeSpec.java", "WorldgenSpec.java", "ConfigSchemaSpec.java", "ConfigEntryView.java",
        "ConfigQuery.java", "ExtensionDataType.java", "DataService.java", "ScriptExtensionSpec.java",
        "DeprecationInfo.java", "AddonInfo.java", "ContentQuery.java", "AddonContext.java",
        "GeneCoreAddon.java", "GeneCoreApi.java",
    }
    expected_ext = {
        "Sourced.java", "ExtensionDiagnostics.java", "ExtensionRegistries.java", "ConfigRegistry.java",
        "DataTypeRuntime.java", "AddonSession.java", "AddonJsonCodec.java", "DependencyResolver.java",
        "MachineSimulator.java", "ResearchResolver.java", "ContentIndex.java", "ExtensionPlatform.java",
    }
    api_files = {p.name for p in api_dir.glob("*.java")}
    ext_files = {p.name for p in ext_dir.glob("*.java")}
    check(api_files == expected_api, f"API file set mismatch: missing={sorted(expected_api - api_files)} extra={sorted(api_files - expected_api)}")
    check(ext_files == expected_ext, f"extension file set mismatch: missing={sorted(expected_ext - ext_files)} extra={sorted(ext_files - expected_ext)}")
    check(len(api_files) == 29, "API must contain 29 files")
    check(len(ext_files) == 12, "extension must contain 12 files")

    # Pure-Java boundary: no Minecraft/NeoForge imports or legacy Minecraft-coupled packages.
    for path in sorted(list(api_dir.glob("*.java")) + list(ext_dir.glob("*.java"))):
        text = read(path)
        check("net.minecraft" not in text, f"pure Java violation (net.minecraft) in {path.name}")
        check("net.neoforged" not in text, f"pure Java violation (net.neoforged) in {path.name}")
        check("com.genecore.client" not in text, f"client package referenced in {path.name}")
        check("com.genecore.registry" not in text, f"registry package referenced in {path.name}")

    # Additive-only surface: AddonContext/GeneCoreApi expose no destructive operations.
    addon_ctx = read(api_dir / "AddonContext.java")
    genecore_api = read(api_dir / "GeneCoreApi.java")
    for banned in ("remove", "replace", "unregister", "disable", "delete", "override"):
        check(not re.search(rf"\bboolean\s+{banned}\w*\s*\(", addon_ctx), f"AddonContext exposes destructive method containing {banned}")
        check(not re.search(rf"\bboolean\s+{banned}\w*\s*\(", genecore_api), f"GeneCoreApi exposes destructive method containing {banned}")
    for required in ("registerGene(", "addGeneEffect(", "registerSpecies(", "registerOrgan(",
                     "registerDataType(", "registerBehavior(", "registerInheritanceRule(",
                     "registerMachine(", "registerProcessingRecipe(", "registerResearchTree(",
                     "registerWorldgen(", "registerConfig(", "registerScript(", "registerTag(",
                     "registerJsonData(", "registerJson("):
        check(required in addon_ctx, f"AddonContext missing {required}")

    # Every AddonContext method is implemented by AddonSession.
    addon_session = read(ext_dir / "AddonSession.java")
    ctx_methods = re.findall(r"^\s+(?:public\s+)?(?:boolean|void|String|AddonDescriptor|ContentOrigin|ContentQuery|ConfigQuery|DataService)\s+(\w+)\s*\(", addon_ctx, re.M)
    check(len(ctx_methods) >= 20, f"AddonContext method extraction found only {len(ctx_methods)} methods")
    for method in sorted(set(ctx_methods)):
        check(re.search(rf"\bpublic\s+[\w<>?,\s]+\s+{method}\s*\(", addon_session) is not None,
              f"AddonSession missing implementation of AddonContext.{method}")

    # Core protection markers.
    platform = read(ext_dir / "ExtensionPlatform.java")
    content_index = read(ext_dir / "ContentIndex.java")
    gene_registry = read(SRC / "com" / "genecore" / "foundation" / "gene" / "GeneRegistry.java")
    for code in ("CORE_NAMESPACE_PROTECTED", "CORE_SPECIES_PROTECTED", "CORE_MECHANIC_PROTECTED"):
        combined = platform + read(ext_dir / "AddonSession.java") + read(api_dir / "ConfigSchemaSpec.java")
        check(code in combined, f"missing core protection diagnostic code {code}")
    for species in ("minecraft:chicken", "minecraft:cow", "minecraft:sheep"):
        check(species in platform, f"ExtensionPlatform missing core species {species}")
        check(species in content_index, f"ContentIndex missing core species {species}")
    check("CORE_SPECIES_PROTECTED" in platform, "ExtensionPlatform missing CORE_SPECIES_PROTECTED validation")
    check("registerExternal" in gene_registry, "GeneRegistry missing registerExternal")
    check("addEffectsAdditive" in gene_registry, "GeneRegistry missing addEffectsAdditive")
    check("coreSnapshot" in gene_registry, "GeneRegistry missing coreSnapshot")
    check("resetExtensions" in gene_registry, "GeneRegistry missing resetExtensions")

    # Commit path: categories and data types must reach the content index registries.
    check("putGeneCategory" in platform, "ExtensionPlatform commit missing putGeneCategory")
    check("putDataType" in platform, "ExtensionPlatform commit missing putDataType")
    check("addEffectsAdditive" in platform, "ExtensionPlatform commit missing addEffectsAdditive")

    # Host bootstrap and freeze lifecycle.
    genecore = read(SRC / "com" / "genecore" / "GeneCore.java")
    check("ExtensionPlatform.getInstance().bootstrapCore()" in genecore, "GeneCore missing bootstrapCore call")
    check("FMLLoadCompleteEvent" in genecore, "GeneCore missing FMLLoadCompleteEvent listener")
    check("platform.freeze()" in genecore, "GeneCore missing platform.freeze()")

    # Species fallback in six host validator classes.
    species_validators = [
        SRC / "com" / "genecore" / "genecore" / "GeneAnalyzerLogic.java",
        SRC / "com" / "genecore" / "genecore" / "GeneEditingLogic.java",
        SRC / "com" / "genecore" / "genecore" / "EmbryoIncubationLogic.java",
        SRC / "com" / "genecore" / "genecore" / "NaturalMutationEngine.java",
        SRC / "com" / "genecore" / "genecore" / "GrowthSystem.java",
        SRC / "com" / "genecore" / "compat" / "HybridAnalyzerLogic.java",
    ]
    for path in species_validators:
        check(path.exists(), f"missing species validator {path.name}")
        if path.exists():
            text = read(path)
            check("com.genecore.extension.ExtensionPlatform" in text, f"{path.name} missing ExtensionPlatform import")
            check("isSpeciesSupported" in text, f"{path.name} missing isSpeciesSupported fallback")

    # JSON codec types and required schema version.
    codec = read(ext_dir / "AddonJsonCodec.java")
    for json_type in ('"gene"', '"gene_effect"', '"species"', '"organ"', '"recipe"',
                      '"research_tree"', '"worldgen"', '"config"', '"script"', '"tag"'):
        check(json_type in codec, f"AddonJsonCodec missing type {json_type}")
    check('"schema_version"' in codec and "SCHEMA_VERSION = 1" in codec, "AddonJsonCodec schema_version check missing")

    # Core config schemas and protected entries.
    for token in ('"genecore:core"', '"genecore:natural_mutation"', '"genecore:energy"',
                  "genecore_system_enabled", "additive_only", "max_extension_gene_effects"):
        check(token in platform, f"core config bootstrap missing {token}")

    # Simulator / research presence facts used by docs/tests.
    simulator = read(ext_dir / "MachineSimulator.java")
    check("PAUSED_NO_ENERGY" in simulator and "COMPLETED" in simulator, "MachineSimulator states incomplete")
    check("Math.ceil" in simulator, "MachineSimulator per-tick energy formula missing")
    research = read(ext_dir / "ResearchResolver.java")
    for token in ("UNKNOWN_RESEARCH_NODE", "ALREADY_UNLOCKED", "PREREQUISITE_MISSING", "INSUFFICIENT_RESEARCH_POINTS"):
        check(token in research, f"ResearchResolver missing code {token}")

    # Version and deprecation policy.
    check('API_VERSION = new ApiVersion(1, 0, 0)' in genecore_api, "GeneCoreApi API_VERSION mismatch")
    check("@Deprecated(forRemoval=true)" in genecore_api, "GeneCoreApi legacy helper missing forRemoval deprecation")
    check("deprecations()" in genecore_api, "GeneCoreApi deprecations() missing")

    # Gradle tasks and example sourceSet.
    gradle = read(ROOT / "build.gradle")
    for token in ("stage22LogicTest", "stage22ExampleAddonRun", "exampleAddon", "examples/simple-addon/src/main/java"):
        check(token in gradle, f"build.gradle missing {token}")

    # Logic test and example files.
    logic_test = ROOT / "src" / "test" / "java" / "com" / "genecore" / "GeneCoreStage22ExtensionLogicTest.java"
    check(logic_test.exists(), "Stage22 logic test class missing")
    if logic_test.exists():
        test_text = read(logic_test)
        check("GeneCore Stage22 Extension Logic Test" in test_text, "logic test banner missing")
        check("verifyCoreProtection" in test_text, "logic test missing core protection check")
        for scenario in ("coreOnlyBaseline", "simpleAddonGene", "speciesAddonIntegration", "additiveEffectsCombine",
                         "dependencyHandling", "extensionDataType", "machineAndResearch", "conflictsAndCoreProtection",
                         "apiVersioning", "multiAddonCoreProtection", "jsonScriptAndWorldgen", "configSystem",
                         "noDestructiveApi"):
            check(scenario in test_text, f"logic test missing scenario {scenario}")

    example_files = [
        ROOT / "examples" / "simple-addon" / "src" / "main" / "java" / "com" / "example" / "genecoreaddon" / "SimpleAddon.java",
        ROOT / "examples" / "simple-addon" / "src" / "main" / "java" / "com" / "example" / "genecoreaddon" / "SimpleAddonVerification.java",
        ROOT / "examples" / "simple-addon" / "src" / "main" / "resources" / "data" / "simpleaddon" / "genecore" / "gene_spore_veil.json",
        ROOT / "examples" / "simple-addon" / "README.md",
    ]
    for path in example_files:
        check(path.exists(), f"missing example file {path.relative_to(ROOT)}")
    check("simpleaddon:glow_fin" in read(example_files[0]), "example addon missing glow_fin gene")
    check("simpleaddon:lumen_press" in read(example_files[0]), "example addon missing lumen_press machine")
    check("SimpleAddon verification" in read(example_files[1]), "example verification entry missing")

    # Template files.
    template_root = ROOT / "examples" / "addon-template"
    for rel in ("README.md", "build.gradle",
                "src/main/java/com/example/templateaddon/TemplateMod.java",
                "src/main/java/com/example/templateaddon/TemplateAddon.java",
                "src/main/resources/data/templateaddon/genecore/example_gene.json"):
        check((template_root / rel).exists(), f"missing addon template file {rel}")
    template_readme = read(template_root / "README.md")
    check("GeneCoreApi.registerAddon" in template_readme, "template README missing registration guidance")
    template_mod = read(template_root / "src/main/java/com/example/templateaddon/TemplateMod.java")
    check('@Mod("templateaddon")' in template_mod and "TemplateAddon.bootstrap()" in template_mod,
          "template mod entry incomplete")

    # Docs.
    docs = [
        "README.md", "API_REFERENCE.md", "JSON_DATA_FORMAT.md", "DEPENDENCIES_AND_CONFLICTS.md",
        "CONFIG_SYSTEM.md", "VERSIONING_AND_DEPRECATION.md", "DEVELOPER_TOOLS.md", "EXAMPLE_ADDON.md",
    ]
    docs_dir = ROOT / "docs" / "extension"
    for name in docs:
        path = docs_dir / name
        check(path.exists(), f"missing extension doc {name}")
        if path.exists():
            check(len(read(path)) > 300, f"extension doc too short: {name}")
    json_doc = read(docs_dir / "JSON_DATA_FORMAT.md") if (docs_dir / "JSON_DATA_FORMAT.md").exists() else ""
    for token in ("schema_version", "gene_effect", "species", "organ", "recipe", "research_tree", "worldgen", "config", "script", "tag"):
        check(token in json_doc, f"JSON format doc missing {token}")

    # JSON resource validation for example/template.
    json_files = [
        ROOT / "examples" / "simple-addon" / "src" / "main" / "resources" / "data" / "simpleaddon" / "genecore" / "gene_spore_veil.json",
        template_root / "src" / "main" / "resources" / "data" / "templateaddon" / "genecore" / "example_gene.json",
    ]
    allowed_types = {"gene", "gene_effect", "species", "organ", "recipe", "research_tree", "worldgen", "config", "script", "tag"}
    for path in json_files:
        check(path.exists(), f"missing JSON {path}")
        if path.exists():
            try:
                data = json.loads(read(path))
                check(data.get("schema_version") == 1, f"{path.name}: schema_version must be 1")
                check(data.get("type") in allowed_types, f"{path.name}: invalid type")
                check(isinstance(data.get("id"), str) and ":" in data.get("id", ""), f"{path.name}: id must be namespaced")
            except Exception as exc:  # noqa: BLE001
                errors.append(f"{path.name}: invalid JSON: {exc}")
            checks += 1

    # Warn if docs mention unimplemented scripts as if available.
    index_doc = read(docs_dir / "README.md") if (docs_dir / "README.md").exists() else ""
    check("SCRIPT_ENGINE_UNAVAILABLE" in index_doc, "README must document script engine boundary")

    print(f"stage22_extension_check: errors={len(errors)} warnings={len(warnings)} checks={checks}")
    for warning in warnings:
        print(f"  WARN: {warning}")
    for error in errors:
        print(f"  ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
