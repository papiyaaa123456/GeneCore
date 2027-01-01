package com.genecore;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.genecore.api.AddonContext;
import com.genecore.api.AddonDescriptor;
import com.genecore.api.AddonInfo;
import com.genecore.api.ApiVersion;
import com.genecore.api.BehaviorSpec;
import com.genecore.api.ConfigEntryView;
import com.genecore.api.ConfigSchemaSpec;
import com.genecore.api.ContentOrigin;
import com.genecore.api.ContentQuery;
import com.genecore.api.ContentType;
import com.genecore.api.DataService;
import com.genecore.api.DeprecationInfo;
import com.genecore.api.Diagnostic;
import com.genecore.api.ExtensionDataType;
import com.genecore.api.GeneEffectContribution;
import com.genecore.api.GeneSpec;
import com.genecore.api.GeneCoreAddon;
import com.genecore.api.GeneCoreApi;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.GuidePageSpec;
import com.genecore.api.InheritanceRuleSpec;
import com.genecore.api.MachineSpec;
import com.genecore.api.OrganSpec;
import com.genecore.api.ProcessingRecipeSpec;
import com.genecore.api.ScriptExtensionSpec;
import com.genecore.api.SpeciesSpec;
import com.genecore.api.ValidationResult;
import com.genecore.api.WorldgenSpec;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.MachineSimulator;
import com.genecore.extension.MachineSimulator.MachineState;
import com.genecore.extension.MachineSimulator.TickResult;
import com.genecore.foundation.core.GeneEffect;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Stage 22 pure-Java logic tests for the Extension Platform. Runs without Minecraft launch.
 * Covers the ten acceptance scenarios from the Stage 22 task plus JSON, config, data and behaviour details.
 */
public final class GeneCoreStage22ExtensionLogicTest {
    private static int checks;
    private static final List<String> failures = new ArrayList<>();

    private GeneCoreStage22ExtensionLogicTest() {
    }

    public static void main(String[] args) {
        run("01 core-only baseline", GeneCoreStage22ExtensionLogicTest::coreOnlyBaseline);
        run("02 simple addon gene", GeneCoreStage22ExtensionLogicTest::simpleAddonGene);
        run("03 species addon integration", GeneCoreStage22ExtensionLogicTest::speciesAddonIntegration);
        run("04 additive gene effects from two addons", GeneCoreStage22ExtensionLogicTest::additiveEffectsCombine);
        run("05 dependencies and cycles", GeneCoreStage22ExtensionLogicTest::dependencyHandling);
        run("06 extension data type", GeneCoreStage22ExtensionLogicTest::extensionDataType);
        run("07 machine and research", GeneCoreStage22ExtensionLogicTest::machineAndResearch);
        run("08 conflicts and core protection", GeneCoreStage22ExtensionLogicTest::conflictsAndCoreProtection);
        run("09 api versioning", GeneCoreStage22ExtensionLogicTest::apiVersioning);
        run("10 multi-addon core protection", GeneCoreStage22ExtensionLogicTest::multiAddonCoreProtection);
        run("11 JSON and script/worldgen registration", GeneCoreStage22ExtensionLogicTest::jsonScriptAndWorldgen);
        run("12 config system", GeneCoreStage22ExtensionLogicTest::configSystem);
        run("13 no destructive API surface", GeneCoreStage22ExtensionLogicTest::noDestructiveApi);

        System.out.println("GeneCore Stage22 Extension Logic Test: " + checks + " checks, " + failures.size() + " failures");
        for (String failure : failures) {
            System.out.println("  FAIL: " + failure);
        }
        if (!failures.isEmpty()) {
            System.exit(1);
        }
    }

    private static void run(String name, Runnable test) {
        try {
            test.run();
            System.out.println("PASS " + name);
        } catch (Throwable throwable) {
            failures.add(name + ": " + throwable);
            System.out.println("FAIL " + name + ": " + throwable);
        }
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            failures.add(message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        check(expected == null ? actual == null : expected.equals(actual),
                message + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static ExtensionPlatform reset() {
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        platform.resetForTesting();
        return platform;
    }

    private static AddonDescriptor descriptor(String id, String version) {
        return AddonDescriptor.builder(id, version).name(id + " Addon").authors("Test Author").build();
    }

    private static void freeze() {
        ExtensionPlatform.getInstance().freeze();
    }

    private static boolean hasDiag(String source, String code) {
        for (Diagnostic diagnostic : GeneCoreApi.diagnostics()) {
            if ((source == null || diagnostic.source().equals(source)) && diagnostic.code().equals(code)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasErrorFor(String source) {
        for (Diagnostic diagnostic : GeneCoreApi.diagnostics()) {
            if (diagnostic.source().equals(source) && diagnostic.isError()) {
                return true;
            }
        }
        return false;
    }

    private static AddonInfo info(String id) {
        return GeneCoreApi.content().addon(id).orElse(null);
    }

    private static GeneSpec gene(String id) {
        return GeneSpec.builder(id, "physical")
                .sourceSpecies("minecraft:chicken")
                .band(40, 0x55AAFF)
                .effect("ABILITY", "test_effect", 1.0f, "test")
                .build();
    }

    // Scenario 1: only GeneCore host content works without addons.
    private static void coreOnlyBaseline() {
        ExtensionPlatform platform = reset();
        check(!GeneCoreApi.isFrozen(), "platform starts unfrozen after reset");
        eq(0, GeneCoreApi.addons().size(), "no addons registered");
        eq(48, GeneRegistry.size(), "48 core genes bootstrapped for v1.0 P1");
        eq(48, GeneCoreApi.content().count(ContentType.GENE), "content index lists 48 core genes");
        check(GeneCoreApi.content().contains(ContentType.GENE, "glow"), "core glow gene exists");
        check(GeneCoreApi.content().originOf(ContentType.GENE, "genecore:glow").map(ContentOrigin::core).orElse(false),
                "core gene prefixed lookup resolves core origin");
        check(GeneCoreApi.content().originOf(ContentType.GENE, "glow").map(ContentOrigin::core).orElse(false),
                "core gene origin is core");
        for (String species : List.of("minecraft:chicken", "minecraft:cow", "minecraft:sheep")) {
            check(ExtensionPlatform.isSpeciesSupported(species), "core species supported: " + species);
            check(GeneCoreApi.content().originOf(ContentType.SPECIES, species).map(ContentOrigin::core).orElse(false),
                    "core species origin: " + species);
        }
        check(!ExtensionPlatform.isSpeciesSupported("minecraft:horse"), "horse sample remains unsupported (Stage4 contract)");
        check(!ExtensionPlatform.isSpeciesSupported("minecraft:villager"), "villager sample remains unsupported (Stage4 contract)");
        check(!ExtensionPlatform.isSpeciesSupported("unknown:species"), "unknown species unsupported");
        Optional<ConfigEntryView> coreSwitch = GeneCoreApi.config().find("genecore:core.genecore_system_enabled");
        check(coreSwitch.isPresent(), "core config exposed");
        check(coreSwitch.isPresent() && coreSwitch.get().coreMechanic(), "core switch flagged coreMechanic");
        check(GeneCoreApi.diagnostics().stream().noneMatch(Diagnostic::isError), "no core bootstrap errors");
        freeze();
        check(GeneCoreApi.isFrozen(), "freeze locks platform");
        check(GeneCoreApi.diagnostics().stream().noneMatch(Diagnostic::isError), "core-only freeze has no errors");
        ExtensionPlatform.verifyCoreProtection();
        check(!GeneCoreApi.registerAddon(descriptor("lateaddon", "1.0.0"), ctx -> {
        }), "late addon rejected after freeze");
        check(hasDiag("lateaddon", "PLATFORM_FROZEN"), "late addon reports PLATFORM_FROZEN");
        eq(48, GeneRegistry.coreSnapshot().size(), "core snapshot contains 48 genes");
    }

    // Scenario 2: simple addon registers a new gene recognised by host registry and content index.
    private static void simpleAddonGene() {
        reset();
        GeneCoreAddon addon = ctx -> {
            check(ctx.registerGene(gene("addonone:venom_gland")), "register new gene returns true");
            check(!ctx.registerGene(gene("addonone:venom_gland")), "duplicate gene rejected");
            check(!ctx.registerGene(gene("genecore:hijack")), "reserved namespace gene rejected");
            check(!ctx.registerGene(gene("other:gene")), "foreign namespace gene rejected");
        };
        check(GeneCoreApi.registerAddon(descriptor("addonone", "1.0.0"), addon), "addonone queued");
        // invalid registrations above intentionally produce diagnostics; use a clean addon for the happy path
        reset();
        check(GeneCoreApi.registerAddon(descriptor("addonone", "1.0.0"), ctx -> {
            check(ctx.registerGene(gene("addonone:venom_gland")), "clean gene registration accepted");
            check(ctx.registerGeneCategory(new com.genecore.api.GeneCategorySpec("addonone:venom", "gene.category.addonone.venom", "Venom genes", 10)),
                    "new gene category accepted");
        }), "addonone queued for happy path");
        freeze();
        AddonInfo info = info("addonone");
        check(info != null && info.status() == AddonInfo.Status.LOADED, "addonone loaded");
        check(GeneRegistry.exists("addonone:venom_gland"), "addon gene present in host GeneRegistry");
        GeneDefinition definition = GeneRegistry.get("addonone:venom_gland");
        check(definition != null, "addon gene resolved through host");
        if (definition != null) {
            eq("addonone:venom_gland", definition.id(), "addon gene keeps namespace");
            eq("addonone:venom_gland", definition.fullId(), "addon gene fullId");
            eq("gene.addonone.venom_gland", definition.nameKey(), "addon gene name key");
            eq("gene.addonone.venom_gland.desc", definition.descriptionKey(), "addon gene description key");
            eq(1, definition.effects().size(), "addon gene effect projected");
            check(definition.isCompatibleWith("minecraft:chicken"), "addon gene compatibility");
        }
        check(GeneRegistry.externalIds().contains("addonone:venom_gland"), "external id tracked");
        check(!GeneRegistry.coreSnapshot().containsKey("addonone:venom_gland"), "external gene not in core snapshot");
        check(GeneCoreApi.content().originOf(ContentType.GENE, "addonone:venom_gland")
                .map(origin -> origin.id().equals("addonone") && !origin.core()).orElse(false), "addon gene origin is addonone");
        check(GeneCoreApi.content().contains(ContentType.GENE_CATEGORY, "addonone:venom"), "addon category indexed");
        eq(49, GeneCoreApi.content().count(ContentType.GENE), "content index combines 48 core and 1 addon gene");
        eq("addonone:venom_gland", GeneRegistry.normalize("addonone:venom_gland"), "normalize keeps external namespace");
        eq("glow", GeneRegistry.normalize("genecore:glow"), "normalize still strips genecore prefix");
        check(GeneCoreApi.content().tagsFor("addonone:venom_gland").isEmpty(), "no unexpected tag");
    }

    // Scenario 3: new species wires into host species support, inheritance rules, behaviours and content.
    private static void speciesAddonIntegration() {
        reset();
        long[] seen = {0L};
        final Map<String, Object>[] observed = new Map[1];
        check(GeneCoreApi.registerAddon(descriptor("speciesaddon", "1.0.0"), ctx -> {
            check(ctx.registerOrgan(new OrganSpec("speciesaddon:wing", "organ.speciesaddon.wing", "back", "wing",
                    "flight", Set.of("speciesaddon:griffin"), 1)), "organ registered");
            check(ctx.registerGene(GeneSpec.builder("speciesaddon:feather", "physical")
                    .sourceSpecies("speciesaddon:griffin").compatibleWith("speciesaddon:griffin")
                    .build()), "species gene registered");
            check(ctx.registerBehavior(new BehaviorSpec("speciesaddon:soar", "behavior.speciesaddon.soar",
                    "soar", Set.of("speciesaddon:griffin"), Set.of("speciesaddon:feather"),
                    behavior -> {
                        seen[0] = behavior.gameTime();
                        observed[0] = behavior.state();
                        behavior.state().merge("flights", 1, (a, b) -> ((Integer) a) + ((Integer) b));
                    })), "behaviour registered");
            check(ctx.registerInheritanceRule(new InheritanceRuleSpec("speciesaddon:griffin_rule",
                    "inheritance.speciesaddon.griffin", Set.of("speciesaddon:griffin"), Set.of("speciesaddon:feather"),
                    "sexual", 0.2f, "")), "inheritance rule registered");
            check(ctx.registerSpecies(SpeciesSpec.builder("speciesaddon:griffin", "speciesaddon:griffin")
                    .defaultGene("speciesaddon:feather").organ("speciesaddon:wing")
                    .behavior("speciesaddon:soar").inheritanceRule("speciesaddon:griffin_rule")
                    .growthStages("chick", "adult").sampleItem("speciesaddon:griffin_sample")
                    .tag("speciesaddon:flyers").build()), "species registered");
            check(ctx.registerTag("speciesaddon:flyers", Set.of("speciesaddon:griffin")), "species tag registered");
        }), "speciesaddon queued");
        freeze();
        AddonInfo info = info("speciesaddon");
        check(info != null && info.status() == AddonInfo.Status.LOADED, "speciesaddon loaded");
        check(ExtensionPlatform.isSpeciesSupported("speciesaddon:griffin"), "host supports addon species");
        check(!ExtensionPlatform.isSpeciesSupported("speciesaddon:missing"), "unknown addon species not supported");
        check(GeneCoreApi.content().originOf(ContentType.SPECIES, "speciesaddon:griffin")
                .map(origin -> origin.id().equals("speciesaddon")).orElse(false), "species origin tracked");
        check(GeneCoreApi.content().contains(ContentType.ORGAN, "speciesaddon:wing"), "organ indexed");
        check(GeneCoreApi.content().contains(ContentType.BEHAVIOR, "speciesaddon:soar"), "behaviour indexed");
        check(GeneCoreApi.content().contains(ContentType.INHERITANCE_RULE, "speciesaddon:griffin_rule"), "rule indexed");
        check(GeneCoreApi.content().tagsFor("speciesaddon:griffin").contains("speciesaddon:flyers"), "species tag query");
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        eq(1, platform.matchingInheritanceRules("speciesaddon:griffin", "speciesaddon:feather", "sexual").size(), "addon rule matches addon species");
        check(platform.matchingInheritanceRules("minecraft:chicken", "speciesaddon:feather", "sexual").isEmpty(), "addon rule does not leak to core species");
        eq(0.2f, platform.inheritanceChanceDelta("speciesaddon:griffin", "speciesaddon:feather", "sexual"), "chance delta");
        eq(0.7f, platform.effectiveInheritanceChance(0.5f, "speciesaddon:griffin", "speciesaddon:feather", "sexual"), "effective inheritance chance");
        Map<String, Object> state = new LinkedHashMap<>();
        eq(1, platform.runBehaviors("speciesaddon:griffin", Set.of("speciesaddon:feather"), 0L, state), "behaviour runs on matching species");
        eq(0L, seen[0], "behaviour saw game time 0");
        eq(1, observed[0].get("flights"), "behaviour shared state updated");
        eq(1, platform.runBehaviors("speciesaddon:griffin", Set.of("speciesaddon:feather"), 77L, state), "behaviour matches again");
        eq(77L, seen[0], "behaviour saw game time 77");
        eq(1, observed[0].get("flights"), "each runBehaviors call starts from caller state copy");
        eq(0, platform.runBehaviors("minecraft:chicken", Set.of("speciesaddon:feather"), 0L, state), "behaviour not run on core species");
        eq(0, platform.runBehaviors("speciesaddon:griffin", Set.of("genecore:glow"), 0L, state), "behaviour requires matching gene");
        check(state.isEmpty(), "caller state map is not mutated by runBehaviors");
        eq(1, GeneCoreApi.content().count(ContentType.ORGAN), "one addon organ");
    }

    // Scenario 4: two addons attach effects to the same core gene without overwriting existing effects.
    private static void additiveEffectsCombine() {
        reset();
        GeneDefinition before = GeneRegistry.get("glow");
        List<GeneEffect> originalEffects = List.copyOf(before.effects());
        int originalCount = originalEffects.size();
        check(GeneCoreApi.registerAddon(descriptor("addona", "1.0.0"), ctx -> {
            check(ctx.addGeneEffect(GeneEffectContribution.of("addona:aura_a", "genecore:glow", "ABILITY",
                    "addon_aura_a", 1.5f, "A contribution")), "addon A contribution accepted");
        }), "addona queued");
        check(GeneCoreApi.registerAddon(descriptor("addonb", "1.0.0"), ctx -> {
            check(ctx.addGeneEffect(GeneEffectContribution.of("addonb:aura_b", "glow", "ATTRIBUTE",
                    "addon_aura_b", 2.0f, "B contribution")), "addon B contribution accepted");
        }), "addonb queued");
        freeze();
        check(info("addona") != null && info("addona").status() == AddonInfo.Status.LOADED, "addona loaded");
        check(info("addonb") != null && info("addonb").status() == AddonInfo.Status.LOADED, "addonb loaded");
        check(GeneCoreApi.diagnostics().stream().noneMatch(Diagnostic::isError), "no errors for additive contributions");
        GeneDefinition after = GeneRegistry.get("glow");
        check(after != null, "core glow remains");
        check(after.effects().containsAll(originalEffects), "all original core effects preserved");
        eq(originalCount + 2, after.effects().size(), "both contributions appended");
        check(after.effects().stream().anyMatch(e -> e.target().equals("addon_aura_a")), "addon A effect present");
        check(after.effects().stream().anyMatch(e -> e.target().equals("addon_aura_b")), "addon B effect present");
        check(after.effects().stream().filter(e -> e.target().equals("addon_aura_a")).count() == 1, "A effect not duplicated");
        check(after.effects().stream().filter(e -> e.target().equals("addon_aura_b")).count() == 1, "B effect not duplicated");
        check(GeneCoreApi.content().originOf(ContentType.GENE_EFFECT, "addona:aura_a")
                .map(origin -> origin.id().equals("addona")).orElse(false), "A contribution origin tracked");
        check(GeneCoreApi.content().originOf(ContentType.GENE_EFFECT, "addonb:aura_b")
                .map(origin -> origin.id().equals("addonb")).orElse(false), "B contribution origin tracked");
        eq(2, GeneCoreApi.content().count(ContentType.GENE_EFFECT), "two contributions indexed");
        eq(48, GeneRegistry.coreSnapshot().size(), "core snapshot size stable after contributions");
    }

    // Scenario 5: chain, version range, missing dependency, cycle and host dependency.
    private static void dependencyHandling() {
        reset();
        // register reverse order to prove topological sorting
        check(GeneCoreApi.registerAddon(AddonDescriptor.builder("deptop", "1.0.0").dependsOn("depmid", "1.0.0")
                .build(), ctx -> ctx.registerGene(gene("deptop:top_gene"))), "deptop queued");
        check(GeneCoreApi.registerAddon(AddonDescriptor.builder("depmid", "1.0.0").dependsOn("depbase", "1.0.0", "1.9.0")
                .build(), ctx -> ctx.registerSpecies(SpeciesSpec.builder("depmid:dep_species", "depmid:dep_species")
                        .defaultGene("depbase:base_gene").build())), "depmid queued");
        check(GeneCoreApi.registerAddon(AddonDescriptor.builder("depbase", "1.2.0").build(),
                ctx -> ctx.registerGene(gene("depbase:base_gene"))), "depbase queued");
        check(GeneCoreApi.registerAddon(AddonDescriptor.builder("depmissing", "1.0.0").dependsOn("ghostlib", "1.0.0").build(),
                ctx -> ctx.registerGene(gene("depmissing:gene"))), "depmissing queued");
        check(GeneCoreApi.registerAddon(AddonDescriptor.builder("depver", "1.0.0").dependsOn("depbase", "2.0.0").build(),
                ctx -> ctx.registerGene(gene("depver:gene"))), "depver queued");
        check(GeneCoreApi.registerAddon(AddonDescriptor.builder("cyca", "1.0.0").dependsOn("cycb", "1.0.0").build(),
                ctx -> ctx.registerGene(gene("cyca:gene"))), "cyca queued");
        check(GeneCoreApi.registerAddon(AddonDescriptor.builder("cycb", "1.0.0").dependsOn("cyca", "1.0.0").build(),
                ctx -> ctx.registerGene(gene("cycb:gene"))), "cycb queued");
        check(GeneCoreApi.registerAddon(AddonDescriptor.builder("hostdep", "1.0.0").dependsOn("genecore", "1.0.0").build(),
                ctx -> ctx.registerGene(gene("hostdep:good_gene"))), "hostdep queued");
        check(GeneCoreApi.registerAddon(AddonDescriptor.builder("badhost", "1.0.0").dependsOn("genecore", "2.0.0").build(),
                ctx -> ctx.registerGene(gene("badhost:gene"))), "badhost queued");
        freeze();

        check(info("depbase") != null && info("depbase").status() == AddonInfo.Status.LOADED, "depbase loaded");
        check(info("depmid") != null && info("depmid").status() == AddonInfo.Status.LOADED, "depmid loaded");
        check(info("deptop") != null && info("deptop").status() == AddonInfo.Status.LOADED, "deptop loaded");
        check(info("hostdep") != null && info("hostdep").status() == AddonInfo.Status.LOADED, "hostdep loaded");
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(platform.loadIndex("depbase") < platform.loadIndex("depmid"), "dependency loaded before dependent (mid)");
        check(platform.loadIndex("depmid") < platform.loadIndex("deptop"), "dependency loaded before dependent (top)");
        check(info("depmid") != null && info("depmid").dependencies().contains("depbase"), "dependency metadata recorded");
        check(GeneCoreApi.content().contains(ContentType.SPECIES, "depmid:dep_species"), "dependent addon species indexed");

        check(info("depmissing") != null && info("depmissing").status() == AddonInfo.Status.REJECTED, "missing dependency rejected");
        check(hasDiag("depmissing", "DEPENDENCY_MISSING"), "DEPENDENCY_MISSING reported");
        check(info("depver") != null && info("depver").status() == AddonInfo.Status.REJECTED, "version mismatch rejected");
        check(hasDiag("depver", "DEPENDENCY_VERSION"), "DEPENDENCY_VERSION reported");
        check(info("cyca") != null && info("cyca").status() == AddonInfo.Status.REJECTED, "cycle A rejected");
        check(info("cycb") != null && info("cycb").status() == AddonInfo.Status.REJECTED, "cycle B rejected");
        check(hasDiag("cyca", "DEPENDENCY_CYCLE") || hasDiag("cycb", "DEPENDENCY_CYCLE"), "DEPENDENCY_CYCLE reported");
        check(info("badhost") != null && info("badhost").status() == AddonInfo.Status.REJECTED, "host version mismatch rejected");
        check(hasDiag("badhost", "HOST_VERSION_MISMATCH"), "HOST_VERSION_MISMATCH reported");
        check(!GeneRegistry.exists("depmissing:gene"), "rejected addon content not committed");
        check(!GeneRegistry.exists("cyca:gene"), "cycle addon content not committed");
        check(!GeneRegistry.exists("badhost:gene"), "bad host addon content not committed");
    }

    // Scenario 6: addon-defined data type validation, JSON envelope export/import and migration.
    public record TestStrain(String label, int level) {
    }

    static final class TestStrainType implements ExtensionDataType<TestStrain> {
        @Override
        public String id() {
            return "dataaddon:strain_record";
        }

        @Override
        public int currentVersion() {
            return 2;
        }

        @Override
        public ValidationResult validate(TestStrain value) {
            if (value == null) {
                return ValidationResult.fail("NULL_STRAIN", "strain is null");
            }
            if (value.label() == null || value.label().isBlank()) {
                return ValidationResult.fail("BAD_STRAIN_LABEL", "strain label is blank");
            }
            if (value.level() < 0) {
                return ValidationResult.fail("BAD_STRAIN_LEVEL", "strain level is negative");
            }
            return ValidationResult.OK;
        }

        @Override
        public JsonObject encode(TestStrain value) {
            JsonObject object = new JsonObject();
            object.addProperty("label", value.label());
            object.addProperty("level", value.level());
            object.addProperty("v", 2);
            return object;
        }

        @Override
        public TestStrain decode(JsonObject payload) {
            return new TestStrain(payload.get("label").getAsString(), payload.get("level").getAsInt());
        }

        @Override
        public JsonObject migrate(int fromVersion, JsonObject oldPayload) {
            if (fromVersion == 1) {
                JsonObject migrated = new JsonObject();
                migrated.addProperty("label", oldPayload.get("name").getAsString());
                migrated.addProperty("level", oldPayload.get("level").getAsInt() + 1);
                migrated.addProperty("v", 2);
                return migrated;
            }
            throw new IllegalArgumentException("unsupported version " + fromVersion);
        }
    }

    private static void extensionDataType() {
        reset();
        TestStrainType type = new TestStrainType();
        check(GeneCoreApi.registerAddon(descriptor("dataaddon", "1.0.0"), ctx -> {
            check(ctx.registerDataType(type), "data type registered");
            check(!ctx.registerDataType(type), "duplicate data type rejected in session");
        }), "dataaddon queued");
        // duplicate registration intentionally failed: reset to clean diagnostics and load normally
        reset();
        check(GeneCoreApi.registerAddon(descriptor("dataaddon", "1.0.0"), ctx -> check(ctx.registerDataType(type), "clean data type registered")), "dataaddon queued clean");
        freeze();
        AddonInfo info = info("dataaddon");
        check(info != null && info.status() == AddonInfo.Status.LOADED, "dataaddon loaded");
        check(GeneCoreApi.content().contains(ContentType.DATA_TYPE, "dataaddon:strain_record"), "data type indexed");
        check(GeneCoreApi.content().originOf(ContentType.DATA_TYPE, "dataaddon:strain_record")
                .map(origin -> origin.id().equals("dataaddon")).orElse(false), "data type origin tracked");
        DataService data = GeneCoreApi.data();
        eq(ValidationResult.OK, data.put("dataaddon:strain_record", "s1", new TestStrain("alpha", 3)), "valid value stored");
        eq(Optional.of(new TestStrain("alpha", 3)), data.get("dataaddon:strain_record", "s1"), "value round trip");
        eq(Optional.of(2), data.storedVersion("dataaddon:strain_record", "s1"), "stored version is current");
        ValidationResult invalid = data.put("dataaddon:strain_record", "bad", new TestStrain(" ", 1));
        check(invalid.failed() && invalid.code().equals("BAD_STRAIN_LABEL"), "type validation rejects invalid value");
        check(data.get("dataaddon:strain_record", "bad").isEmpty(), "invalid value not stored");
        check(data.put("unknown:type", "k", "v").failed(), "unknown data type rejected");
        check(data.put("dataaddon:strain_record", " ", new TestStrain("alpha", 1)).failed(), "blank key rejected");
        JsonObject exported = data.exportData();
        eq(1, exported.get("format_version").getAsInt(), "export envelope format version");
        JsonObject s1 = exported.getAsJsonObject("data").getAsJsonObject("dataaddon:strain_record").getAsJsonObject("s1");
        eq(2, s1.get("version").getAsInt(), "exported envelope version");
        eq("alpha", s1.getAsJsonObject("payload").get("label").getAsString(), "exported payload");

        JsonObject root = new JsonObject();
        root.addProperty("format_version", 1);
        JsonObject dataObject = new JsonObject();
        JsonObject strainEntries = new JsonObject();
        JsonObject legacy = new JsonObject();
        legacy.addProperty("version", 1);
        JsonObject legacyPayload = new JsonObject();
        legacyPayload.addProperty("name", "old");
        legacyPayload.addProperty("level", 1);
        legacy.add("payload", legacyPayload);
        strainEntries.add("legacy", legacy);
        JsonObject future = new JsonObject();
        future.addProperty("version", 99);
        JsonObject futurePayload = new JsonObject();
        futurePayload.addProperty("label", "x");
        futurePayload.addProperty("level", 1);
        future.add("payload", futurePayload);
        strainEntries.add("future", future);
        JsonObject missing = new JsonObject();
        JsonObject missingPayload = new JsonObject();
        missingPayload.addProperty("label", "x");
        missing.add("payload", missingPayload);
        strainEntries.add("missing", missing);
        dataObject.add("dataaddon:strain_record", strainEntries);
        JsonObject unknownType = new JsonObject();
        unknownType.add("entry", legacy);
        dataObject.add("unknown:type", unknownType);
        root.add("data", dataObject);
        DataService.ImportResult result = data.importData(root);
        eq(1, result.loaded(), "one legacy record loaded");
        eq(1, result.migrated(), "one legacy record migrated");
        eq(3, result.skipped(), "future, missing payload and unknown type entries skipped");
        check(result.errors().stream().anyMatch(e -> e.contains("newer")), "future version error recorded");
        check(result.errors().stream().anyMatch(e -> e.contains("unknown data type")), "unknown type error recorded");
        eq(Optional.of(new TestStrain("old", 2)), data.get("dataaddon:strain_record", "legacy"), "v1 payload migrated to v2");
        check(data.get("dataaddon:strain_record", "future").isEmpty(), "future version not loaded");
        check(data.get("dataaddon:strain_record", "missing").isEmpty(), "missing payload not loaded");
        check(data.remove("dataaddon:strain_record", "s1"), "remove existing key");
        check(data.get("dataaddon:strain_record", "s1").isEmpty(), "removed key absent");
        check(data.keys("dataaddon:strain_record").contains("legacy"), "keys lists imported record");
    }

    // Scenario 7: addon registers an independent machine, recipe and tutorial guide chapter using host interfaces.
    private static void machineAndResearch() {
        reset();
        final MachineSpec[] machineRef = new MachineSpec[1];
        final ProcessingRecipeSpec[] recipeRef = new ProcessingRecipeSpec[1];
        check(GeneCoreApi.registerAddon(descriptor("techaddon", "1.0.0"), ctx -> {
            GuideChapterSpec chapter = GuideChapterSpec.of("techaddon:field_guide", "guide.techaddon.field.title",
                    "techaddon:grinder", 100, List.of(
                            GuidePageSpec.of("techaddon:field_basics", "guide.techaddon.field_basics.title",
                                    "guide.techaddon.field_basics.body", "techaddon:grinder"),
                            GuidePageSpec.of("techaddon:field_adv", "guide.techaddon.field_adv.title",
                                    "guide.techaddon.field_adv.body", "techaddon:dust")));
            check(ctx.registerGuideChapter(chapter), "guide chapter registered");
            MachineSpec machine = new MachineSpec("techaddon:processor", "machine.techaddon.processor", "grinder", 1000, 50, 0, 2, 1,
                    "techaddon:field_guide", Set.of("techaddon:grind"));
            ProcessingRecipeSpec recipe = new ProcessingRecipeSpec("techaddon:grind", "techaddon:processor",
                    Map.of("techaddon:ore", 2), Map.of("techaddon:dust", 1), 100, 4, "techaddon:field_guide", "grinding");
            machineRef[0] = machine;
            recipeRef[0] = recipe;
            check(ctx.registerMachine(machine), "machine registered");
            check(ctx.registerProcessingRecipe(recipe), "recipe registered");
        }), "techaddon queued");
        freeze();
        AddonInfo info = info("techaddon");
        check(info != null && info.status() == AddonInfo.Status.LOADED, "techaddon loaded");
        check(GeneCoreApi.diagnostics().stream().noneMatch(Diagnostic::isError), "no errors for tech addon");
        check(GeneCoreApi.content().contains(ContentType.MACHINE, "techaddon:processor"), "machine indexed");
        check(GeneCoreApi.content().contains(ContentType.PROCESSING_RECIPE, "techaddon:grind"), "recipe indexed");
        check(GeneCoreApi.content().contains(ContentType.GUIDE_CHAPTER, "techaddon:field_guide"), "guide chapter indexed");
        check(GeneCoreApi.content().contains(ContentType.GUIDE_PAGE, "techaddon:field_basics"), "guide page indexed");
        check(GeneCoreApi.content().originOf(ContentType.GUIDE_CHAPTER, "techaddon:field_guide")
                .map(origin -> origin.id().equals("techaddon")).orElse(false), "chapter origin is owning addon");

        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(platform.registries().guideChapters().containsKey("techaddon:field_guide"), "guide chapter registry lookup");
        eq(2, platform.registries().guideChapters().get("techaddon:field_guide").value().pages().size(),
                "guide chapter page count");
        eq("techaddon:field_guide", machineRef[0].requiredGuideChapterId(), "machine references addon chapter");
        eq("techaddon:field_guide", recipeRef[0].requiredGuideChapterId(), "recipe references addon chapter");

        MachineSpec machine = machineRef[0];
        ProcessingRecipeSpec recipe = recipeRef[0];
        eq(machine, platform.registries().machines().get("techaddon:processor").value(), "machine retrievable from registry");
        MachineState state = new MachineState(machine);
        eq(50, state.receiveEnergy(70), "receive cap per tick");
        eq(50, state.receiveEnergy(70), "receive cap per tick again");
        eq(0, state.receiveEnergy(0), "zero energy rejected");
        eq(100, state.energyStored(), "energy stored after two accepts");
        state.insertInput("techaddon:ore", 2);
        check(MachineSimulator.start(state, recipe), "recipe starts with inputs");
        eq("techaddon:grind", state.activeRecipeId(), "active recipe id");
        check(state.inputs().isEmpty(), "inputs consumed on start");
        eq(TickResult.PROGRESSING, MachineSimulator.tick(state), "tick 1 progressing");
        eq(75, state.energyStored(), "energy deducted per tick (ceil 100/4)");
        eq(TickResult.PROGRESSING, MachineSimulator.tick(state), "tick 2 progressing");
        eq(TickResult.PROGRESSING, MachineSimulator.tick(state), "tick 3 progressing");
        eq(TickResult.COMPLETED, MachineSimulator.tick(state), "4th tick completes");
        eq(0, state.energyStored(), "total energy consumed");
        eq(1, state.completedCycles(), "one completed cycle");
        eq(1, state.outputs().get("techaddon:dust"), "output produced");
        eq(TickResult.IDLE, MachineSimulator.tick(state), "idle without active recipe");

        MachineState paused = new MachineState(machine);
        paused.insertInput("techaddon:ore", 2);
        check(MachineSimulator.start(paused, recipe), "paused-state recipe starts");
        eq(TickResult.PAUSED_NO_ENERGY, MachineSimulator.tick(paused), "no energy pauses recipe");
        eq(0, paused.progressTicks(), "paused progress unchanged");
        paused.receiveEnergy(25);
        eq(TickResult.PROGRESSING, MachineSimulator.tick(paused), "resumes with exact per-tick energy");
        eq(1, paused.progressTicks(), "progress resumes");
        eq(TickResult.PAUSED_NO_ENERGY, MachineSimulator.tick(paused), "pauses again when energy empty");

        MachineState wrongMachine = new MachineState(new MachineSpec("techaddon:other", "k", "other", 100, 10, 0, 1, 1, "", Set.of()));
        wrongMachine.insertInput("techaddon:ore", 2);
        check(!MachineSimulator.start(wrongMachine, recipe), "recipe cannot start in wrong machine");
        MachineState noInput = new MachineState(machine);
        check(!MachineSimulator.start(noInput, recipe), "recipe cannot start without inputs");
        check(!MachineSimulator.start(noInput, recipe), "start still false without inputs");
        MachineState cycle = new MachineState(machine);
        cycle.insertInput("techaddon:ore", 2);
        cycle.receiveEnergy(50);
        cycle.receiveEnergy(50);
        check(MachineSimulator.runCycle(cycle, recipe, 10), "runCycle completes");
        eq(1, cycle.outputs().get("techaddon:dust"), "runCycle output");
    }

    // Scenario 8: conflicts are detected and reported, core mechanism cannot be overwritten.
    private static void conflictsAndCoreProtection() {
        reset();
        check(GeneCoreApi.registerAddon(descriptor("conflictaddon", "1.0.0"), ctx -> {
            check(!ctx.registerGene(gene("genecore:hijack")), "core namespace rejected");
            check(!ctx.registerGene(gene("other:gene")), "foreign namespace rejected");
            check(ctx.registerGene(gene("conflictaddon:dup")), "first own gene accepted");
            check(!ctx.registerGene(gene("conflictaddon:dup")), "duplicate own gene rejected");
            check(!ctx.registerMachine(new MachineSpec("conflictaddon:bad_machine", "k", "bad", 0, 10, 0, 1, 1, "", Set.of())),
                    "invalid machine rejected");
        }), "conflictaddon queued");
        check(GeneCoreApi.registerAddon(descriptor("corehijack", "1.0.0"), ctx -> {
            check(ctx.registerInheritanceRule(new InheritanceRuleSpec("corehijack:rule", "rule",
                    Set.of("minecraft:chicken"), Set.of(), "sexual", 0.5f, "")), "rule registered in session");
        }), "corehijack queued");
        check(GeneCoreApi.registerAddon(descriptor("refaddon", "1.0.0"), ctx -> {
            check(ctx.registerProcessingRecipe(new ProcessingRecipeSpec("refaddon:bad_recipe", "refaddon:no_machine",
                    Map.of("refaddon:in", 1), Map.of("refaddon:out", 1), 10, 5, "", "default")),
                    "recipe with unknown machine accepted in session and rejected on validation");
        }), "refaddon queued");
        check(!GeneCoreApi.registerAddon(descriptor("conflictaddon", "1.0.0"), ctx -> {
        }), "duplicate addon id rejected");
        freeze();
        AddonInfo bad = info("conflictaddon");
        check(bad != null && bad.status() == AddonInfo.Status.REJECTED, "conflicted addon rejected");
        check(hasDiag("conflictaddon", "CORE_NAMESPACE_PROTECTED"), "CORE_NAMESPACE_PROTECTED reported");
        check(hasDiag("conflictaddon", "FOREIGN_NAMESPACE"), "FOREIGN_NAMESPACE reported");
        check(hasDiag("conflictaddon", "DUPLICATE_ID"), "DUPLICATE_ID reported");
        check(hasDiag("conflictaddon", "INVALID_MACHINE"), "INVALID_MACHINE reported");
        check(hasDiag("conflictaddon", "DUPLICATE_ADDON"), "duplicate addon id diagnostic reported");
        look("conflictaddon", bad);
        check(bad != null && bad.diagnosticCodes().contains("CORE_NAMESPACE_PROTECTED"), "AddonInfo lists diagnostic codes");
        check(!GeneRegistry.exists("conflictaddon:dup"), "rejected addon gene not committed");
        check(!GeneRegistry.exists("genecore:hijack"), "core gene not overwritten");
        AddonInfo hijack = info("corehijack");
        check(hijack != null && hijack.status() == AddonInfo.Status.REJECTED, "core species rule addon rejected");
        check(hasDiag("corehijack", "CORE_SPECIES_PROTECTED"), "CORE_SPECIES_PROTECTED reported");
        AddonInfo ref = info("refaddon");
        check(ref != null && ref.status() == AddonInfo.Status.REJECTED, "unknown machine reference addon rejected");
        check(hasDiag("refaddon", "UNKNOWN_MACHINE_REFERENCE"), "UNKNOWN_MACHINE_REFERENCE reported");
        eq(0, ExtensionPlatform.getInstance().matchingInheritanceRules("minecraft:chicken", "", "sexual").size(),
                "core species inheritance rules unchanged");
        check(GeneCoreApi.diagnostics().stream().anyMatch(Diagnostic::isError), "diagnostics contain errors");
    }

    private static void look(String id, AddonInfo info) {
        if (info == null) {
            failures.add("missing addon info " + id);
        }
    }

    // Scenario 9: API version parsing, range compatibility and deprecation policy.
    @SuppressWarnings("removal")
    private static void apiVersioning() {
        eq(ApiVersion.of(1, 0, 0), GeneCoreApi.API_VERSION, "host API version");
        eq("1.0.0", GeneCoreApi.API_VERSION.toString(), "API version string");
        eq("1.0.0", GeneCoreApi.HOST_VERSION, "host version string");
        check(ApiVersion.parse("1.2.3").compareTo(ApiVersion.of(1, 2, 2)) > 0, "version ordering");
        check(ApiVersion.parseOrNull("v1.0.0") == null, "v prefix rejected by parser");
        check(ApiVersion.parseOrNull("1.0") != null && ApiVersion.parse("1.0").equals(new ApiVersion(1, 0, 0)), "minor-only version parsed");
        check(ApiVersion.parseOrNull("not-a-version") == null, "invalid version null");
        check(!ApiVersion.of(2, 0, 0).supports(ApiVersion.of(1, 9, 9)), "different major not supported");
        check(ApiVersion.of(1, 2, 0).supports(ApiVersion.of(1, 2, 0), ApiVersion.of(1, 3, 0)), "range support");
        check(!ApiVersion.of(1, 4, 0).supports(ApiVersion.of(1, 2, 0), ApiVersion.of(1, 3, 0)), "above max not supported");
        check(apiDescriptor("1.0.0", "").apiCompatibleWith(GeneCoreApi.API_VERSION), "same API compatible");
        check(apiDescriptor("1.0.0", "1.5.0").apiCompatibleWith(GeneCoreApi.API_VERSION), "upper range compatible");
        check(!apiDescriptor("1.1.0", "").apiCompatibleWith(GeneCoreApi.API_VERSION), "newer minimum incompatible");
        check(!apiDescriptor("0.9.0", "").apiCompatibleWith(GeneCoreApi.API_VERSION), "older major incompatible");
        check(!apiDescriptor("2.0.0", "").apiCompatibleWith(GeneCoreApi.API_VERSION), "newer major incompatible");
        check(!apiDescriptor("1.0.0", "2.0.0").apiCompatibleWith(GeneCoreApi.API_VERSION), "range across major incompatible");
        check(!apiDescriptor("v1.0.0", "").apiCompatibleWith(GeneCoreApi.API_VERSION), "v-prefixed minimum incompatible");

        reset();
        check(GeneCoreApi.registerAddon(descriptorForApi("oldapi", "0.9.0", ""), ctx -> ctx.registerGene(gene("oldapi:gene"))), "oldapi queued");
        check(GeneCoreApi.registerAddon(descriptorForApi("futureapi", "2.0.0", ""), ctx -> ctx.registerGene(gene("futureapi:gene"))), "futureapi queued");
        freeze();
        check(info("oldapi") != null && info("oldapi").status() == AddonInfo.Status.REJECTED, "old API addon rejected");
        check(hasDiag("oldapi", "API_INCOMPATIBLE"), "old API addon reports API_INCOMPATIBLE");
        check(info("futureapi") != null && info("futureapi").status() == AddonInfo.Status.REJECTED, "future API addon rejected");
        check(hasDiag("futureapi", "API_INCOMPATIBLE"), "future API addon reports API_INCOMPATIBLE");
        List<DeprecationInfo> deprecations = GeneCoreApi.deprecations();
        check(!deprecations.isEmpty(), "deprecation table published");
        check(deprecations.stream().anyMatch(d -> d.api().contains("legacyVersionString")), "legacyVersionString listed as deprecated");
        eq("1.0.0", GeneCoreApi.legacyVersionString(), "legacy helper still returns version");
        try {
            Method method = GeneCoreApi.class.getMethod("legacyVersionString");
            Deprecated annotation = method.getAnnotation(Deprecated.class);
            check(annotation != null && annotation.forRemoval(), "legacy helper marked for removal");
        } catch (NoSuchMethodException ex) {
            failures.add("legacyVersionString method missing");
        }
    }

    private static AddonDescriptor apiDescriptor(String min, String max) {
        return descriptorForApi("apitest", min, max);
    }

    private static AddonDescriptor descriptorForApi(String id, String min, String max) {
        AddonDescriptor.Builder builder = AddonDescriptor.builder(id, "1.0.0").apiVersion(min);
        if (!max.isEmpty()) {
            builder.apiRange(min, max);
        }
        return builder.build();
    }

    // Scenario 10: installing multiple addons never removes, disables or replaces core mechanics.
    private static void multiAddonCoreProtection() {
        reset();
        Map<String, Integer> before = new LinkedHashMap<>();
        for (GeneDefinition definition : GeneRegistry.all()) {
            before.put(definition.id(), definition.effects().size());
        }
        String[] addons = {"protecta", "protectb", "protectc"};
        for (int i = 0; i < addons.length; i++) {
            String id = addons[i];
            int index = i;
            check(GeneCoreApi.registerAddon(descriptor(id, "1.0.0"), ctx -> {
                check(ctx.registerGene(GeneSpec.builder(id + ":extra_gene", "physical").build()), "extra gene " + id);
                check(ctx.addGeneEffect(GeneEffectContribution.of(id + ":extra_effect", i18nTarget(index), "ABILITY",
                        "extra_" + id, 1.0f, "additive")), "extra effect " + id);
                check(ctx.registerSpecies(SpeciesSpec.builder(id + ":extra_species", id + ":extra_species")
                        .defaultGene(id + ":extra_gene").build()), "extra species " + id);
            }), "protect addon queued " + id);
        }
        freeze();
        for (String id : addons) {
            check(info(id) != null && info(id).status() == AddonInfo.Status.LOADED, "protect addon loaded " + id);
        }
        ExtensionPlatform.verifyCoreProtection();
        eq(48, GeneRegistry.coreSnapshot().size(), "core snapshot count still 48");
        for (Map.Entry<String, Integer> entry : before.entrySet()) {
            GeneDefinition definition = GeneRegistry.get(entry.getKey());
            check(definition != null, "core gene still exists: " + entry.getKey());
            if (definition != null) {
                check(definition.effects().size() >= entry.getValue(), "core effects never removed: " + entry.getKey());
            }
        }
        check(GeneCoreApi.content().count(ContentType.GENE) == 51, "48 core plus 3 addon genes indexed");
        check(GeneRegistry.coreSnapshot().keySet().stream().noneMatch(id -> id.contains(":")), "core snapshot contains only core ids");
        check(GeneRegistry.externalIds().size() == 3, "three external ids tracked");
        check(GeneCoreApi.diagnostics().stream().noneMatch(Diagnostic::isError), "multi-addon load has no errors");

        ValidationResult disabled = GeneCoreApi.config().setValue("genecore:core.genecore_system_enabled", "false");
        check(disabled.failed() && disabled.code().equals("CORE_MECHANIC_PROTECTED"), "core switch cannot be disabled");
        ValidationResult additiveOff = GeneCoreApi.config().setValue("genecore:core.additive_only", "off");
        check(additiveOff.failed() && additiveOff.code().equals("CORE_MECHANIC_PROTECTED"), "additive_only cannot be disabled");
        eq("true", GeneCoreApi.config().find("genecore:core.genecore_system_enabled").map(ConfigEntryView::value).orElse(""),
                "core switch value remained true");
        // core config set and reset
        eq(ValidationResult.OK, GeneCoreApi.config().setValue("genecore:energy.global_energy_cost_multiplier", "0.25"), "core config tunable changed");
        eq("0.25", GeneCoreApi.config().find("genecore:energy.global_energy_cost_multiplier").map(ConfigEntryView::value).orElse(""), "core config reflects new value");
        ValidationResult outOfRange = GeneCoreApi.config().setValue("genecore:energy.global_energy_cost_multiplier", "99.0");
        check(outOfRange.failed() && outOfRange.code().equals("OUT_OF_RANGE"), "core config range enforced");
        check(GeneCoreApi.config().setValue("genecore:nope.value", "1").failed(), "unknown config key rejected");
        check(GeneCoreApi.config().resetValue("genecore:energy.global_energy_cost_multiplier").valid(), "config reset works");
        eq("1.0", GeneCoreApi.config().find("genecore:energy.global_energy_cost_multiplier").map(ConfigEntryView::value).orElse(""), "reset restores default");
    }

    private static String i18nTarget(int index) {
        return index % 2 == 0 ? "genecore:glow" : "genecore:crystal";
    }

    // Extra scenario: JSON route, script descriptor, worldgen and tags.
    private static void jsonScriptAndWorldgen() {
        reset();
        check(GeneCoreApi.registerAddon(descriptor("jsonaddon", "1.0.0"), ctx -> {
            String geneJson = "{\"schema_version\":1,\"type\":\"gene\",\"id\":\"jsonaddon:json_gene\",\"category\":\"physical\","
                    + "\"source_species\":\"minecraft:chicken\",\"band_size\":30,\"band_color\":123,\"effects\":[{\"kind\":\"ABILITY\",\"target\":\"json_fx\",\"amount\":2.0}],"
                    + "\"appearance_traits\":[\"json_trait\"]}";
            check(ctx.registerJson("gene.json", geneJson), "JSON gene registered");
            String speciesJson = "{\"schema_version\":1,\"type\":\"species\",\"id\":\"jsonaddon:json_species\","
                    + "\"entity_type\":\"jsonaddon:json_species\",\"default_genes\":[\"jsonaddon:json_gene\"],"
                    + "\"growth_stages\":[\"baby\",\"adult\"],\"tags\":[\"json_tag\"]}";
            check(ctx.registerJson("species.json", speciesJson), "JSON species registered");
            String organJson = "{\"schema_version\":1,\"type\":\"organ\",\"id\":\"jsonaddon:json_organ\",\"slot\":\"head\","
                    + "\"compatible_species\":[\"jsonaddon:json_species\"]}";
            check(ctx.registerJson("organ.json", organJson), "JSON organ registered");
            String worldgenJson = "{\"schema_version\":1,\"type\":\"worldgen\",\"id\":\"jsonaddon:json_grove\",\"kind\":\"FEATURE\","
                    + "\"biome\":\"minecraft:plains\",\"weight\":7,\"settings\":{\"size\":\"3\"}}";
            check(ctx.registerJson("worldgen.json", worldgenJson), "JSON worldgen registered");
            check(ctx.registerWorldgen(new WorldgenSpec("jsonaddon:java_ruin", "STRUCTURE", "minecraft:plains", "jsonaddon:ruin", 2, Map.of())),
                    "Java worldgen registered");
            check(ctx.registerTag("jsonaddon:json_tag", Set.of("jsonaddon:json_gene")), "tag registered");
        }), "jsonaddon queued");
        check(GeneCoreApi.registerAddon(descriptor("tagbad", "1.0.0"), ctx -> {
            check(!ctx.registerTag("other:tag", Set.of()), "foreign tag rejected");
            check(ctx.registerTag("tagbad:dup", Set.of()), "own tag accepted");
            check(!ctx.registerTag("tagbad:dup", Set.of()), "duplicate tag rejected");
        }), "tagbad queued");
        check(GeneCoreApi.registerAddon(descriptor("scriptaddon", "1.0.0"), ctx -> {
            check(ctx.registerScript(new ScriptExtensionSpec("scriptaddon:demo", "js", "scripts/demo.js", "reserved script")),
                    "script descriptor accepted");
        }), "scriptaddon queued");
        freeze();
        check(info("jsonaddon") != null && info("jsonaddon").status() == AddonInfo.Status.LOADED, "jsonaddon loaded");
        check(info("scriptaddon") != null && info("scriptaddon").status() == AddonInfo.Status.LOADED, "scriptaddon loaded with warning");
        check(info("scriptaddon").diagnosticCodes().contains("SCRIPT_ENGINE_UNAVAILABLE"), "script unavailable warning listed");
        check(info("tagbad") != null && info("tagbad").status() == AddonInfo.Status.REJECTED, "tagbad rejected");
        check(hasDiag("tagbad", "FOREIGN_NAMESPACE"), "tag foreign namespace reported");
        check(hasDiag("tagbad", "DUPLICATE_TAG"), "duplicate tag reported");
        check(!GeneCoreApi.content().tags().contains("tagbad:dup"), "rejected tag not committed");
        check(GeneRegistry.exists("jsonaddon:json_gene"), "JSON gene exists in registry");
        check(ExtensionPlatform.isSpeciesSupported("jsonaddon:json_species"), "JSON species supported");
        check(GeneCoreApi.content().contains(ContentType.ORGAN, "jsonaddon:json_organ"), "JSON organ indexed");
        check(GeneCoreApi.content().contains(ContentType.WORLDGEN, "jsonaddon:json_grove"), "JSON worldgen indexed");
        check(GeneCoreApi.content().contains(ContentType.WORLDGEN, "jsonaddon:java_ruin"), "Java worldgen indexed");
        check(GeneCoreApi.content().contains(ContentType.SCRIPT, "scriptaddon:demo"), "script descriptor indexed");
        eq(2, GeneCoreApi.content().count(ContentType.WORLDGEN), "two worldgen entries");
        check(GeneCoreApi.content().tagsFor("jsonaddon:json_gene").contains("jsonaddon:json_tag"), "tag attached to JSON gene");
        check(GeneCoreApi.content().tags().contains("jsonaddon:json_tag"), "tag listed");

        // invalid JSON handling on a fresh platform
        reset();
        check(GeneCoreApi.registerAddon(descriptor("jsonbad", "1.0.0"), ctx -> {
            check(!ctx.registerJson("broken.json", "{not valid json"), "malformed JSON rejected");
            check(!ctx.registerJsonData("schema2.json", JsonParser.parseString("{\"schema_version\":2,\"type\":\"gene\",\"id\":\"jsonbad:x\"}").getAsJsonObject()),
                    "unsupported schema_version rejected");
            check(!ctx.registerJsonData("badgene.json", JsonParser.parseString("{\"schema_version\":1,\"type\":\"gene\",\"id\":\"jsonbad:bad\",\"band_size\":0}").getAsJsonObject()),
                    "invalid gene JSON rejected");
            check(!ctx.registerJsonData("badtype.json", JsonParser.parseString("{\"schema_version\":1,\"type\":\"unknown\"}").getAsJsonObject()),
                    "unknown JSON type rejected");
        }), "jsonbad queued");
        freeze();
        check(info("jsonbad") != null && info("jsonbad").status() == AddonInfo.Status.REJECTED, "jsonbad rejected");
        check(hasDiag("jsonbad", "JSON_PARSE_ERROR"), "JSON_PARSE_ERROR reported");
        check(hasDiag("jsonbad", "JSON_INVALID"), "JSON_INVALID reported");
        check(!GeneRegistry.exists("jsonbad:bad"), "invalid JSON gene not committed");
    }

    // Extra scenario: unified config search, origin, migration and core protection.
    private static void configSystem() {
        reset();
        check(GeneCoreApi.registerAddon(descriptor("cfgaddon", "1.0.0"), ctx -> {
            ConfigSchemaSpec schema = ConfigSchemaSpec.builder("cfgaddon:config", 2)
                    .integer("threshold", 4, 1, 10, "Threshold for addon processing")
                    .migration(1, 2, "v1 threshold was zero based; add one", values -> {
                        Map<String, String> next = new LinkedHashMap<>(values);
                        if (next.containsKey("threshold")) {
                            next.put("threshold", Integer.toString(Integer.parseInt(next.get("threshold")) + 1));
                        }
                        return next;
                    })
                    .build();
            check(ctx.registerConfig(schema), "addon config schema registered");
            check(!ctx.registerConfig(schema), "duplicate config schema rejected");
        }), "cfgaddon queued");
        // duplicate above creates a diagnostic -> reset and redo cleanly
        reset();
        check(GeneCoreApi.registerAddon(descriptor("cfgaddon", "1.0.0"), ctx -> {
            ConfigSchemaSpec schema = ConfigSchemaSpec.builder("cfgaddon:config", 2)
                    .integer("threshold", 4, 1, 10, "Threshold for addon processing")
                    .migration(1, 2, "v1 threshold was zero based; add one", values -> {
                        Map<String, String> next = new LinkedHashMap<>(values);
                        if (next.containsKey("threshold")) {
                            next.put("threshold", Integer.toString(Integer.parseInt(next.get("threshold")) + 1));
                        }
                        return next;
                    })
                    .build();
            check(ctx.registerConfig(schema), "clean addon config schema registered");
            check(!ctx.registerConfig(ConfigSchemaSpec.builder("genecore:evil", 1).bool("x", true, "bad", false).build()),
                    "addon cannot use core config namespace");
        }), "cfgaddon queued clean");
        // last invalid registration intentionally produces error -> reset again for clean config tests
        reset();
        check(GeneCoreApi.registerAddon(descriptor("cfgaddon", "1.0.0"), ctx -> {
            ConfigSchemaSpec schema = ConfigSchemaSpec.builder("cfgaddon:config", 2)
                    .integer("threshold", 4, 1, 10, "Threshold for addon processing")
                    .migration(1, 2, "v1 threshold was zero based; add one", values -> {
                        Map<String, String> next = new LinkedHashMap<>(values);
                        if (next.containsKey("threshold")) {
                            next.put("threshold", Integer.toString(Integer.parseInt(next.get("threshold")) + 1));
                        }
                        return next;
                    })
                    .build();
            check(ctx.registerConfig(schema), "addon config schema registered for config tests");
        }), "cfgaddon queued final");
        freeze();
        check(info("cfgaddon") != null && info("cfgaddon").status() == AddonInfo.Status.LOADED, "cfgaddon loaded");
        check(GeneCoreApi.config().conflicts().isEmpty(), "no config conflicts");
        Optional<ConfigEntryView> threshold = GeneCoreApi.config().find("cfgaddon:config.threshold");
        check(threshold.isPresent(), "addon config visible through unified entry");
        if (threshold.isPresent()) {
            eq("cfgaddon", threshold.get().origin().id(), "config origin addon");
            eq("4", threshold.get().defaultValue(), "config default");
            eq(2, threshold.get().schemaVersion(), "config schema version");
            check(threshold.get().description().contains("Threshold"), "config description exposed");
        }
        List<ConfigEntryView> search = GeneCoreApi.config().search("threshold");
        check(search.stream().anyMatch(v -> v.fullKey().equals("cfgaddon:config.threshold")), "config search finds addon entry");
        check(GeneCoreApi.config().search("genecore").stream().anyMatch(v -> v.fullKey().startsWith("genecore:")), "config search includes core");
        check(GeneCoreApi.config().all().stream().anyMatch(v -> v.fullKey().equals("genecore:core.additive_only")), "all() includes core entries");
        eq(ValidationResult.OK, GeneCoreApi.config().setValue("cfgaddon:config.threshold", "7"), "addon config accepts in-range value");
        eq("7", GeneCoreApi.config().find("cfgaddon:config.threshold").map(ConfigEntryView::value).orElse(""), "addon config stores value");
        ValidationResult bad = GeneCoreApi.config().setValue("cfgaddon:config.threshold", "100");
        check(bad.failed() && bad.code().equals("OUT_OF_RANGE"), "addon config enforces range");
        eq("7", GeneCoreApi.config().find("cfgaddon:config.threshold").map(ConfigEntryView::value).orElse(""), "invalid set leaves value unchanged");
        check(GeneCoreApi.config().resetValue("cfgaddon:config.threshold").valid(), "addon config reset");
        eq("4", GeneCoreApi.config().find("cfgaddon:config.threshold").map(ConfigEntryView::value).orElse(""), "addon config reset to default");

        JsonObject export = GeneCoreApi.config().exportValues();
        check(export.has("cfgaddon:config") && export.has("genecore:core"), "config export includes addon and core schemas");
        JsonObject importRoot = JsonParser.parseString("{\"cfgaddon:config\":{\"version\":1,\"values\":{\"threshold\":\"2\"}}}").getAsJsonObject();
        eq(1, GeneCoreApi.config().importValues(importRoot), "config migration import accepted");
        eq("3", GeneCoreApi.config().find("cfgaddon:config.threshold").map(ConfigEntryView::value).orElse(""), "config import migrated v1 to v2");

        // core protection and validation
        eq(ValidationResult.OK, GeneCoreApi.config().setValue("genecore:energy.global_energy_cost_multiplier", "1.5"), "core energy multiplier accepted");
        eq("1.5", GeneCoreApi.config().find("genecore:energy.global_energy_cost_multiplier").map(ConfigEntryView::value).orElse(""), "core energy multiplier stored");
        ValidationResult coreOff = GeneCoreApi.config().setValue("genecore:core.genecore_system_enabled", "disabled");
        check(coreOff.failed() && coreOff.code().equals("CORE_MECHANIC_PROTECTED"), "core switch protected in final config system");
        check(GeneCoreApi.config().validateAll().isEmpty(), "validateAll clean");
    }

    // Extra scenario: reflective check that public API only exposes additive operations.
    private static void noDestructiveApi() {
        for (Method method : AddonContext.class.getMethods()) {
            String name = method.getName().toLowerCase();
            check(!(name.contains("remove") || name.contains("replace") || name.contains("unregister")
                    || name.contains("disable") || name.contains("delete") || name.contains("override")),
                    "AddonContext has no destructive method: " + method.getName());
        }
        for (Method method : com.genecore.api.GeneCoreApi.class.getMethods()) {
            String name = method.getName().toLowerCase();
            check(!(name.contains("remove") || name.contains("replace") || name.contains("unregister")
                    || name.contains("disable") || name.contains("delete") || name.contains("override")),
                    "GeneCoreApi has no destructive method: " + method.getName());
        }
        check(AddonContext.class.getMethods().length >= 16, "AddonContext exposes registration surface");
    }
}
