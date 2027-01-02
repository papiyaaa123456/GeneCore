package com.genecore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.genecore.api.AddonDescriptor;
import com.genecore.api.GeneCoreApi;
import com.genecore.api.MechanicContext;
import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicResult;
import com.genecore.extension.ExtensionHooks;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.OverrideRegistry;
import com.genecore.foundation.expression.AppearanceProfile;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.phenotype.AbilityRegistry;
import com.genecore.foundation.phenotype.AbilitySpec;
import com.genecore.foundation.phenotype.AppearanceAdapterRegistry;
import com.genecore.foundation.phenotype.AppearanceLayerSpec;
import com.genecore.foundation.phenotype.AppearanceResolver;
import com.genecore.foundation.phenotype.AppearanceTraitRegistry;
import com.genecore.foundation.phenotype.AppearanceTraitSpec;
import com.genecore.foundation.phenotype.EffectCombineRule;
import com.genecore.foundation.phenotype.EffectContribution;
import com.genecore.foundation.phenotype.EffectExecutorRegistry;
import com.genecore.foundation.phenotype.EffectResolution;
import com.genecore.foundation.phenotype.EffectResolver;
import com.genecore.foundation.phenotype.EffectTypeRegistry;
import com.genecore.foundation.phenotype.EffectTypeSpec;
import com.genecore.foundation.phenotype.PhenotypeCache;
import com.genecore.foundation.phenotype.PhenotypeContext;
import com.genecore.foundation.phenotype.PhenotypeContributors;
import com.genecore.foundation.phenotype.PhenotypeDiagnostic;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.foundation.phenotype.PhenotypeVersions;
import com.genecore.foundation.phenotype.ResolvedAbility;
import com.genecore.foundation.phenotype.ResolvedAppearance;
import com.genecore.foundation.phenotype.ResolvedAppearanceLayer;
import com.genecore.foundation.phenotype.ResolvedAttributeEffect;
import com.genecore.foundation.phenotype.ResolvedEffect;
import com.genecore.foundation.phenotype.ResolvedMobEffect;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec;
import com.genecore.genecore.EmbryoEditorPreview;
import com.genecore.genecore.ExpressionEngine;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.PhenotypeRuntime;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Stage 01 unified genetic architecture logic test. Runs without a Minecraft client and verifies
 * the five architecture pillars: unified gene source, unified effect execution, unified
 * appearance, unified phenotype preview, and host appearance adaptation, plus extension/replacement,
 * wire/server isolation, and caching performance.
 */
public final class GeneCoreStage01UnifiedArchitectureLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        resetAll();
        dataIntegrityAndLifecycle();
        effectExecutionAndCombination();
        abilityStagesAndMetabolism();
        appearancePipeline();
        previewUnifiedAndReadOnly();
        addonExtensionAndReplacement();
        wireAndLegacyCompatibility();
        serverClientIsolation();
        performanceAndCache();
        resetAll();
        System.out.println("GeneCore Stage01 unified architecture checks passed: " + checks);
    }

    private static Path locateRoot() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.exists(p.resolve("src/main/java/com/genecore"))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("Cannot locate project root");
        }
        return p;
    }

    private static void resetAll() {
        ExtensionPlatform.getInstance().resetForTesting();
        PhenotypeResolver.clearCache();
    }

    private static AddonDescriptor descriptor(String id) {
        return AddonDescriptor.builder(id, "1.0.0").name(id + " Addon").authors("Test").build();
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Stage01 check failed: " + message);
        }
    }

    private static void near(float actual, float expected, float eps, String message) {
        check(Math.abs(actual - expected) <= eps, message + " expected=" + expected + " actual=" + actual);
    }

    private static Genome genome(String... ids) {
        List<GeneAllele> alleles = new ArrayList<>();
        for (String id : ids) {
            alleles.add(new GeneAllele(id, true));
        }
        return new Genome(alleles);
    }

    private static ExpressionInput input(String species, String stage, float growth, String... ids) {
        return new ExpressionInput(species, genome(ids), stage, growth, "", 1);
    }

    private static ResolvedPhenotype resolve(String species, String stage, float growth, String... ids) {
        ExpressionInput in = input(species, stage, growth, ids);
        ExpressionResult expression = ExpressionService.evaluate(in);
        return PhenotypeResolver.resolve(in, expression);
    }

    private static ResolvedPhenotype resolveFresh(String species, String stage, float growth, String... ids) {
        PhenotypeResolver.clearCache();
        return resolve(species, stage, growth, ids);
    }

    private static int diagnosticsWithCode(List<PhenotypeDiagnostic> diagnostics, String code) {
        int count = 0;
        for (PhenotypeDiagnostic diagnostic : diagnostics) {
            if (diagnostic.code().equals(code)) {
                count++;
            }
        }
        return count;
    }

    private static String read(String relative) {
        try {
            return Files.readString(ROOT.resolve(relative));
        } catch (Exception ex) {
            throw new AssertionError("Cannot read " + relative, ex);
        }
    }

    // ------------------------------------------------------------------ data source
    private static void dataIntegrityAndLifecycle() {
        check(GeneRegistry.size() == 50 && GeneCatalog.all().size() == 50, "core gene source unified at 50");
        check(GeneCatalog.get("crystal") != null && GeneRegistry.get("crystal") != null, "legacy short id resolves through registry");
        check(GeneCatalog.get("crystal").id().equals(GeneRegistry.get("genecore:crystal").id()),
                "GeneCatalog view and GeneDefinition agree on canonical id");
        check(GeneCatalog.get("crystal").nameKey().equals("gene.genecore.crystal"),
                "legacy name key stays stable after unified definition source");
        check(GeneRegistry.get("genecore:does_not_exist") == null, "unknown gene returns null without throwing");
        ResolvedPhenotype unknown = resolveFresh("minecraft:cow", "adult", 1.0f, "genecore:does_not_exist");
        check(unknown.activeGenes().isEmpty(), "unknown genome id is ignored safely");
        check(!ExpressionService.evaluate(input("minecraft:cow", "adult", 1.0f, "genecore:fixture_missing")).hasGene("genecore:fixture_missing"),
                "expression tolerates unknown/stale gene ids");

        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(descriptor("arctest"), ctx -> {
            check(ctx.registerGene(com.genecore.api.GeneSpec.builder("arctest:test_gene", "physical")
                    .sourceSpecies("minecraft:cow").band(51, 0x112233)
                    .effect("ATTRIBUTE", "armor", 1.5f, "")
                    .trait("horns").build()), "addon gene staged");
        }), "addon staged");
        check(GeneCoreApi.registerAddon(descriptor("arctestbad"), ctx -> {
            ctx.registerGene(com.genecore.api.GeneSpec.builder("genecore:crystal", "physical")
                    .sourceSpecies("minecraft:cow").band(50, 0x112233).build());
            ctx.registerGene(com.genecore.api.GeneSpec.builder("arctestbad:dup_gene", "physical")
                    .sourceSpecies("minecraft:cow").band(50, 0x112233).build());
            ctx.registerGene(com.genecore.api.GeneSpec.builder("arctestbad:dup_gene", "physical")
                    .sourceSpecies("minecraft:cow").band(50, 0x112233).build());
        }), "bad addon staged for rejection checks");
        platform.freeze();
        check(GeneRegistry.isFrozen() && EffectTypeRegistry.isFrozen(), "gene and phenotype registries frozen after commit");
        check(platform.addonInfos().stream().anyMatch(info -> info.id().equals("arctest")
                && info.status() == com.genecore.api.AddonInfo.Status.LOADED), "arctest loaded");
        check(platform.addonInfos().stream().anyMatch(info -> info.id().equals("arctestbad")
                && info.status() == com.genecore.api.AddonInfo.Status.REJECTED), "addon with reserved/duplicate ids rejected");
        check(GeneRegistry.size() == 51 && GeneRegistry.get("arctest:test_gene") != null, "addon gene visible after freeze");
        check(GeneRegistry.get("arctestbad:dup_gene") == null, "rejected addon contributes no genes");
        ResolvedPhenotype addon = resolveFresh("minecraft:cow", "adult", 1.0f, "arctest:test_gene");
        ResolvedAttributeEffect armor = addon.attribute("armor");
        check(armor != null && Math.abs(armor.amount() - 1.5f) < 1e-4f, "addon attribute gene executes through unified resolver");
        check(addon.hasGene("arctest:test_gene"), "addon gene is active");
        check(diagnosticsWithCode(addon.appearance().diagnostics(), "UNKNOWN_APPEARANCE_TRAIT") >= 1,
                "unknown trait on addon gene is diagnosed and degraded, gene retained");
        check(!addon.appearance().adapterId().isBlank(), "appearance adapter resolved for cow");

        resetAll();
        check(GeneRegistry.size() == 50 && !GeneRegistry.isFrozen(), "extension reset returns to 50 core genes and unfreezes");
        check(GeneRegistry.get("arctest:test_gene") == null, "addon gene removed on reset");
        check(!EffectTypeRegistry.isFrozen(), "phenotype registries unfrozen after reset");
    }

    // ------------------------------------------------------------------ effects
    private static void effectExecutionAndCombination() {
        ResolvedPhenotype horse = resolveFresh("minecraft:horse", "adult", 1.0f, "horse_speed");
        ResolvedAttributeEffect speed = horse.attribute("movement_speed");
        check(speed != null && speed.isMultipliedBase(), "movement_speed uses ADD_MULTIPLIED_BASE");
        near(speed.amount(), 0.35f, 1e-4f, "horse_speed value preserved");
        check(speed.sources().contains("horse_speed"), "source gene preserved");

        ResolvedPhenotype lowered = resolveFresh("minecraft:cow", "adult", 1.0f, "hollow_bones");
        check(lowered.attribute("max_health") != null && lowered.attribute("max_health").amount() < 0, "negative attribute preserved");
        near(lowered.attribute("max_health").amount(), -4.0f, 1e-4f, "hollow bones health");
        near(lowered.attribute("movement_speed").amount(), 0.10f, 1e-4f, "hollow bones speed");

        ResolvedPhenotype stacked = resolveFresh("minecraft:horse", "adult", 1.0f,
                "horse_speed", "hyper_metabolism", "swift");
        ResolvedAttributeEffect stackedSpeed = stacked.attribute("movement_speed");
        near(stackedSpeed.amount(), 0.35f + 0.12f + 0.30f, 1e-3f, "three movement speed sources stack additively");
        check(stackedSpeed.sources().size() == 3, "stacked sources tracked");
        ResolvedMobEffect regen = stacked.mobEffect("regeneration");
        check(regen != null && regen.durationTicks() == 60, "mob effect resolved from declarative metadata");
        near(stacked.metabolism().rate(), 1.5f, 1e-4f, "metabolism rate preserved");
        near(stacked.metabolism().energyDemand(), 1.25f, 1e-4f, "metabolism energy demand preserved");

        ResolvedPhenotype juvenile = resolveFresh("minecraft:horse", "juvenile", 0.30f,
                "horse_speed", "hyper_metabolism", "swift");
        near(juvenile.attribute("movement_speed").amount(), 0.35f + 0.12f + 0.30f * 0.30f, 1e-3f,
                "growth_scaled contribution scales in juvenile, unscaled stays fixed");

        ResolvedPhenotype mixed = resolveFresh("minecraft:cow", "adult", 1.0f,
                "cow_hide", "hardy_constitution", "giant");
        List<ResolvedAttributeEffect> healthEffects = mixed.attributes().stream()
                .filter(effect -> effect.target().equals("max_health")).toList();
        check(healthEffects.size() == 2, "flat health and multiplied-base health stay separate final effects");
        ResolvedAttributeEffect flat = healthEffects.stream().filter(e -> !e.isMultipliedBase()).findFirst().orElse(null);
        ResolvedAttributeEffect mult = healthEffects.stream().filter(ResolvedAttributeEffect::isMultipliedBase).findFirst().orElse(null);
        check(flat != null && mult != null, "both operations present");
        near(flat.amount(), 10.0f, 1e-4f, "flat health contributions sum (4 + 6)");
        near(mult.amount(), 0.50f, 1e-4f, "multiplied base contribution kept intact");
        check(flat.sources().containsAll(List.of("cow_hide", "hardy_constitution")), "flat sources merged");
        near(mixed.metabolism().nutrientDemand(), 1.25f, 1e-4f, "giant nutrient demand applies");

        ResolvedPhenotype duplicateGlow = resolveFresh("minecraft:cow", "adult", 1.0f, "glow", "bioluminescence");
        long glowCount = duplicateGlow.mobEffects().stream().filter(effect -> effect.target().equals("glowing")).count();
        check(glowCount == 1, "same vanilla effect from multiple genes resolves once");
        ResolvedMobEffect glowing = duplicateGlow.mobEffect("glowing");
        check(glowing.sources().containsAll(List.of("glow", "bioluminescence")), "duplicate effect sources merged");

        ResolvedPhenotype youngGlow = resolveFresh("minecraft:cow", "juvenile", 0.30f, "glow", "bioluminescence");
        check(youngGlow.mobEffect("glowing") == null, "juvenile glowing pulse stage-restricted");
        check(youngGlow.hasDiagnostic("EFFECT_STAGE_RESTRICTED"), "stage restriction recorded");

        PhenotypeContext ctx = new PhenotypeContext("minecraft:cow", "adult", 1.0f, "", List.of());
        EffectResolution override = EffectResolver.resolveContributions(List.of(
                new EffectContribution("a", "attribute", "max_health", 2.0f, EffectCombineRule.ADD, 0, "", 1),
                new EffectContribution("b", "attribute", "max_health", 10.0f, EffectCombineRule.OVERRIDE, 5, "", 2),
                new EffectContribution("c", "attribute", "max_health", 4.0f, EffectCombineRule.ADD, 10, "", 3)), ctx);
        near(override.attributes().get(0).amount(), 10.0f, 1e-4f, "OVERRIDE picks override contribution, not additive sum");
        check(override.attributes().get(0).sources().equals(List.of("b")), "override source recorded");
        check(diagnosticsWithCode(override.diagnostics(), "EFFECT_OVERRIDDEN") >= 2, "override diagnostics present");

        EffectResolution unique = EffectResolver.resolveContributions(List.of(
                new EffectContribution("a", "mob_effect", "slow_falling", 1.0f, EffectCombineRule.UNIQUE, 2, "", 1),
                new EffectContribution("b", "mob_effect", "slow_falling", 3.0f, EffectCombineRule.UNIQUE, 1, "", 2)), ctx);
        check(unique.mobEffects().size() == 1 && unique.mobEffects().get(0).amplifier() == 1, "UNIQUE keeps highest priority contribution");
        check(diagnosticsWithCode(unique.diagnostics(), "EFFECT_DUPLICATE_IGNORED") == 1, "duplicate unique diagnosed");

        EffectResolution multiply = EffectResolver.resolveContributions(List.of(
                new EffectContribution("a", "attribute", "armor", 2.0f, EffectCombineRule.ADD, 0, "", 1),
                new EffectContribution("b", "attribute", "armor", 0.5f, EffectCombineRule.MULTIPLY, 0, "", 2),
                new EffectContribution("c", "attribute", "armor", 1.0f, EffectCombineRule.MULTIPLY, 0, "", 3)), ctx);
        near(multiply.attributes().get(0).amount(), 6.0f, 1e-4f, "ADD sum multiplied by all MULTIPLY factors");

        EffectResolution maxMin = EffectResolver.resolveContributions(List.of(
                new EffectContribution("a", "mob_effect", "slow_falling", 1.0f, EffectCombineRule.MAX, 0, "", 1),
                new EffectContribution("b", "mob_effect", "slow_falling", 3.0f, EffectCombineRule.MAX, 0, "", 2),
                new EffectContribution("c", "attribute", "max_health", 5.0f, EffectCombineRule.MIN, 0, "", 3),
                new EffectContribution("d", "attribute", "max_health", 3.0f, EffectCombineRule.MIN, 0, "", 4)), ctx);
        check(maxMin.mobEffects().get(0).amplifier() == 3, "MAX picks maximum");
        near(maxMin.attributes().get(0).amount(), 3.0f, 1e-4f, "MIN picks minimum");

        EffectResolution illegal = EffectResolver.resolveContributions(List.of(
                new EffectContribution("a", "ability", "lay_egg", 0.0f, EffectCombineRule.ADD, 0, "", 1)), ctx);
        check(illegal.abilities().size() == 1, "illegal rule falls back to explicit type default");
        check(diagnosticsWithCode(illegal.diagnostics(), "EFFECT_RULE_NOT_ALLOWED") == 1, "illegal rule diagnosed");

        EffectResolution unknownType = EffectResolver.resolveContributions(List.of(
                new EffectContribution("a", "no_such_type", "x", 1.0f, EffectCombineRule.ADD, 0, "", 1)), ctx);
        check(diagnosticsWithCode(unknownType.diagnostics(), "UNKNOWN_EFFECT_TYPE") == 1, "unknown effect type diagnosed");

        // Mechanic hook replacement/cancel on the unified effect resolver domain.
        resetAll();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(descriptor("arceffect"), ctxAddon -> {
            ctxAddon.extensions().replaceMechanic(MechanicPoint.EFFECT_RESOLUTION, "arceffect:effects", 50, mc -> {
                if ("replace".equals(mc.targetId())) {
                    EffectResolution replaced = new EffectResolution(List.of(), List.of(), List.of(), List.of(),
                            com.genecore.foundation.biology.MetabolismProfile.BASE, List.of(),
                            List.of(new PhenotypeDiagnostic("TEST_REPLACED", "effects", "replaced", "test")));
                    return MechanicResult.replace(replaced);
                }
                if ("cancel".equals(mc.targetId())) {
                    return MechanicResult.cancel();
                }
                return MechanicResult.pass();
            });
            ctxAddon.extensions().replaceMechanic(MechanicPoint.PHENOTYPE_RESOLUTION,
                    "arceffect:phenotype", 10, mc -> {
                        if ("phenotype_cancel".equals(mc.targetId())) {
                            return MechanicResult.cancel();
                        }
                        return MechanicResult.pass();
                    });
        }), "mechanic replacement addon staged");
        platform.freeze();
        check(platform.addonInfos().stream().anyMatch(info -> info.id().equals("arceffect")
                && info.status() == com.genecore.api.AddonInfo.Status.LOADED), "arceffect loaded");
        ResolvedPhenotype replaced = resolveFresh("replace", "adult", 1.0f, "glow");
        check(replaced.attributes().isEmpty() && replaced.mobEffects().isEmpty(), "EFFECT_RESOLUTION replacement replaces original result");
        check(replaced.hasDiagnostic("TEST_REPLACED"), "replacement diagnostic visible");
        ResolvedPhenotype cancelled = resolveFresh("cancel", "adult", 1.0f, "cow_hide", "glow");
        check(cancelled.attributes().isEmpty() && cancelled.mobEffects().isEmpty(), "EFFECT_RESOLUTION cancel suppresses default effects");
        check(cancelled.hasDiagnostic("MECHANIC_CANCELLED"), "cancel diagnostic recorded");
        near(cancelled.metabolism().rate(), 1.0f, 1e-4f, "cancelled effect resolution uses base metabolism");
        ResolvedPhenotype phenotypeCancelled = resolveFresh("phenotype_cancel", "adult", 1.0f, "cow_hide", "glow");
        check(phenotypeCancelled.activeGenes().isEmpty() && phenotypeCancelled.attributes().isEmpty()
                && phenotypeCancelled.mobEffects().isEmpty() && phenotypeCancelled.customEffects().isEmpty(),
                "PHENOTYPE_RESOLUTION cancel returns neutral phenotype");
        check(phenotypeCancelled.appearance().isEmpty(), "PHENOTYPE_RESOLUTION cancel strips default appearance");
        check(phenotypeCancelled.hasDiagnostic("MECHANIC_CANCELLED"),
                "PHENOTYPE_RESOLUTION cancel diagnostic recorded");
        resetAll();
    }

    // ------------------------------------------------------------------ abilities/metabolism
    private static void abilityStagesAndMetabolism() {
        ResolvedPhenotype laying = resolveFresh("minecraft:chicken", "adult", 1.0f, "chicken_lay_egg");
        check(laying.hasAbility("lay_egg") && laying.isAbilityExecutable("lay_egg"), "lay_egg executable");
        check(laying.ability("lay_egg").executorId().equals("genecore:lay_egg"), "lay_egg wired executor id");
        ResolvedPhenotype milk = resolveFresh("minecraft:cow", "adult", 1.0f, "cow_milk");
        check(milk.isAbilityExecutable("milk_production"), "milk executable");
        ResolvedPhenotype wool = resolveFresh("minecraft:sheep", "adult", 1.0f, "sheep_wool");
        check(wool.isAbilityExecutable("wool_growth"), "wool executable");
        ResolvedPhenotype trade = resolveFresh("minecraft:villager", "adult", 1.0f, "villager_trade");
        check(trade.isAbilityExecutable("trade"), "trade executable");
        ResolvedPhenotype spines = resolveFresh("minecraft:cow", "adult", 1.0f, "toxic_spines");
        check(spines.isAbilityExecutable("toxic_spines"), "toxic_spines executable");

        ResolvedPhenotype claws = resolveFresh("minecraft:cow", "adult", 1.0f, "climbing_claws");
        ResolvedAbility climb = claws.ability("wall_climb");
        check(climb != null && climb.expressed(), "wall_climb ability is expressed");
        check(climb.executedByExecutor() && claws.isAbilityExecutable("wall_climb"),
                "Stage 02 wires wall_climb through a real executor");
        check(!claws.hasDiagnostic("ABILITY_NOT_EXECUTABLE"),
                "implemented wall_climb no longer reports missing executor diagnostic");

        ResolvedPhenotype photosyn = resolveFresh("minecraft:cow", "adult", 1.0f, "photosynthesis");
        check(photosyn.isAbilityExecutable("photosynthesis"), "new v1.0 ability has wired executor");

        ResolvedPhenotype hyper = resolveFresh("minecraft:cow", "adult", 1.0f, "hyper_metabolism");
        ExpressionInput hyperInput = input("minecraft:cow", "adult", 1.0f, "hyper_metabolism");
        ExpressionResult hyperExpression = ExpressionService.evaluate(hyperInput);
        check(hyper.metabolism().equals(hyperExpression.metabolism()), "phenotype metabolism identical to expression result");
        near(hyper.metabolism().rate(), hyperExpression.metabolism().rate(), 1e-5f, "metabolism rate unchanged");
        near(hyper.metabolism().nutrientDemand(), hyperExpression.metabolism().nutrientDemand(), 1e-5f, "nutrient unchanged");
        near(hyper.metabolism().energyDemand(), hyperExpression.metabolism().energyDemand(), 1e-5f, "energy unchanged");

        ResolvedPhenotype noMetabolism = resolveFresh("minecraft:cow", "adult", 1.0f);
        near(noMetabolism.metabolism().rate(), 1.0f, 1e-4f, "base metabolism rate preserved");
    }

    // ------------------------------------------------------------------ appearance
    private static void appearancePipeline() {
        ResolvedPhenotype glow = resolveFresh("minecraft:cow", "adult", 1.0f, "glow");
        ResolvedAppearance ga = glow.appearance();
        check(ga.adapterId().equals("minecraft:cow") && ga.adapterVersion() == 2, "cow adapter selected with version");
        check(ga.hasTrait("glow"), "glow trait expressed");
        check(ga.layers().stream().anyMatch(layer -> layer.renderType().equals("aura")), "glow contributes aura layer");
        check(ga.layers().stream().anyMatch(layer -> layer.partKey().equals("glow")), "glow accessory part");
        check(ga.hasFlag("glow"), "glow flag preserved for legacy visuals");

        ResolvedPhenotype giant = resolveFresh("minecraft:cow", "adult", 1.0f, "giant");
        near(giant.appearance().bodyScale(), 1.30f, 1e-4f, "giant body scale");
        check(giant.appearance().hasCapability(AppearanceLayerSpec.CAP_SCALE), "cow supports body_scale");

        ResolvedPhenotype heavyGiant = resolveFresh("minecraft:cow", "adult", 1.0f, "giant", "armor", "cow_hide");
        ResolvedAppearance hga = heavyGiant.appearance();
        near(hga.bodyScale(), 1.40f, 1e-4f, "heavy armor sets heavy scale over giant");
        check(hga.hasTrait("giant") && hga.hasTrait("armor") && hga.hasTrait("cow_hide"), "multiple traits coexist");
        check(hga.hasFlag("heavyArmor") && hga.hasFlag("horn"), "cow adapter derives horn flag from armor");
        check(hga.layers().stream().anyMatch(layer -> layer.partKey().equals("armor")), "armor accessory layer present");

        // Appearance conflict: manually constructed expression with both giant and miniature (breeding scenario).
        ExpressionInput conflictInput = input("minecraft:cow", "adult", 1.0f, "giant", "miniature", "glow");
        ExpressionResult conflictExpression = new ExpressionResult(PhenotypeVersions.PHENOTYPE_SCHEMA, 1L, 1,
                "conflict-fingerprint", Set.of("giant", "miniature", "glow"), List.of(),
                AppearanceProfile.of(List.of("giant", "miniature", "glow")), List.of(), List.of(),
                com.genecore.foundation.biology.MetabolismProfile.BASE, List.of(), List.of("miniature"));
        ResolvedAppearance conflict = AppearanceResolver.resolve(conflictExpression, conflictInput);
        check(conflict.hasTrait("giant") && conflict.hasTrait("glow"), "higher-priority traits accepted");
        check(!conflict.hasTrait("miniature") && conflict.suppressedTraits().contains("miniature"), "conflicting trait suppressed");
        check(!conflict.hasFlag("miniature"), "suppressed trait does not leak flag");
        check(conflict.suppressedTraits().size() == 1, "only conflicting trait suppressed");
        near(conflict.bodyScale(), 1.30f, 1e-4f, "miniature does not reduce giant scale when suppressed");

        // Unknown species falls back safely with diagnostics, never deleting genes.
        ResolvedPhenotype fallback = resolveFresh("thirdparty:unknown_mob", "adult", 1.0f, "glow", "giant");
        check(fallback.appearance().adapterId().equals(SpeciesAppearanceAdapterSpec.FALLBACK_ID), "fallback adapter selected");
        check(fallback.appearance().diagnostics().stream().anyMatch(d -> d.code().equals("APPEARANCE_ADAPTER_MISSING")),
                "missing adapter diagnosed");
        check(fallback.hasTrait("glow") && fallback.hasTrait("giant"), "traits retained even without adapter");
        near(fallback.appearance().bodyScale(), 1.30f, 1e-4f, "fallback still supports body_scale");
        check(fallback.appearance().layers().stream().noneMatch(layer -> layer.partKey().equals("glow")),
                "unsupported glow accessory omitted on fallback host");
        check(fallback.appearance().diagnostics().stream().anyMatch(d -> d.code().equals("APPEARANCE_CAPABILITY_UNSUPPORTED")),
                "unsupported capability diagnosed");

        ResolvedPhenotype known = resolveFresh("minecraft:cow", "adult", 1.0f, "glow");
        ExpressionResult fakeMystery = new ExpressionResult(PhenotypeVersions.PHENOTYPE_SCHEMA, 2L, 1,
                "mystery-fingerprint", Set.of("made_up_gene"), List.of(),
                AppearanceProfile.of(List.of("mystery_trait")), List.of(), List.of(),
                com.genecore.foundation.biology.MetabolismProfile.BASE, List.of(), List.of());
        ResolvedAppearance mysteryResolved = AppearanceResolver.resolve(fakeMystery, input("minecraft:cow", "adult", 1.0f));
        check(diagnosticsWithCode(mysteryResolved.diagnostics(), "UNKNOWN_APPEARANCE_TRAIT") == 1, "unknown trait diagnosed");
        check(!mysteryResolved.hasTrait("mystery_trait"), "unknown trait not applied");
        check(known.hasTrait("glow"), "known trait unaffected");

        String facadeSource = read("src/main/java/com/genecore/genecore/MobAppearance.java");
        check(facadeSource.contains("ResolvedAppearance") && !facadeSource.contains("GeneCatalog.get(")
                && !facadeSource.contains("isAppearanceActive"), "MobAppearance only projects ResolvedAppearance");
    }

    // ------------------------------------------------------------------ preview
    private static void previewUnifiedAndReadOnly() {
        List<String> added = List.of("glow", "giant");
        List<String> base = List.of("cow_hide");
        EmbryoEditorPreview.Result preview = EmbryoEditorPreview.compute("minecraft:cow", base, added);
        check(preview.ok() && preview.phenotype() != null, "preview succeeds for valid genes");
        ResolvedPhenotype p1 = preview.phenotype();

        GeneticProfile liveProfile = ExpressionEngine.buildFromGenes("minecraft:cow", List.of("cow_hide", "glow", "giant"));
        ExpressionInput liveInput = new ExpressionInput("minecraft:cow", liveProfile.genome(), "adult", 1.0f,
                liveProfile.combinationId(), liveProfile.expressionVersion());
        ExpressionResult liveExpression = ExpressionService.evaluate(liveInput);
        ResolvedPhenotype live = PhenotypeResolver.resolve(liveInput, liveExpression);

        check(p1.activeGenes().equals(live.activeGenes()), "preview and live active genes identical");
        check(p1.suppressedGenes().equals(live.suppressedGenes()), "suppressed genes identical");
        check(p1.attributes().equals(live.attributes()), "attribute effects identical");
        check(p1.mobEffects().equals(live.mobEffects()), "mob effects identical");
        check(p1.resolvedAbilities().equals(live.resolvedAbilities()), "abilities identical");
        check(p1.metabolism().equals(live.metabolism()), "metabolism identical");
        check(p1.productionCapabilities().equals(live.productionCapabilities()), "production identical");
        check(p1.environmentNeeds().equals(live.environmentNeeds()), "environment needs identical");
        check(p1.proteins().equals(live.proteins()), "proteins identical");
        check(p1.appearance().equals(live.appearance()), "adapted appearance identical");
        check(p1.customEffects().equals(live.customEffects()), "custom effects identical");
        check(preview.appearance().equals(live.appearance()), "preview Result convenience appearance matches");
        check(preview.attributeEffects().equals(live.attributes()), "preview convenience attributes match");
        check(preview.mobEffects().equals(live.mobEffects()) && preview.abilities().equals(live.resolvedAbilities()),
                "preview convenience effects/abilities match");

        int genesBefore = GeneRegistry.size();
        long registryVersion = GeneRegistry.version();
        EmbryoEditorPreview.Result preview2 = EmbryoEditorPreview.compute("minecraft:cow", base, added);
        check(preview2.ok() && preview2.phenotype() == p1, "identical preview reuses cached immutable phenotype");
        check(GeneRegistry.size() == genesBefore && GeneRegistry.version() == registryVersion, "preview does not mutate gene registry");
        check(preview.genes().size() == 3 && preview.activeGenes().size() == 3, "preview gene lists contain all accepted genes");

        EmbryoEditorPreview.Result conflict = EmbryoEditorPreview.compute("minecraft:cow",
                List.of("giant", "miniature"), List.of());
        check(conflict.ok() && conflict.phenotype() != null, "conflicting base genome still models");
        check(conflict.phenotype().hasGene("giant"), "higher priority giant stays active");
        check(conflict.phenotype().hasSuppressedGene("miniature"), "miniature suppressed in preview");
        check(conflict.activeGenes().contains("giant") && !conflict.activeGenes().contains("miniature"),
                "preview active list excludes suppressed gene");
        near(conflict.phenotype().appearance().bodyScale(), 1.30f, 1e-4f, "conflict appearance uses giant scale");
        check(conflict.functions().stream().anyMatch(fn -> fn.geneId().equals("miniature") && !fn.active()),
                "preview function view marks suppressed gene inactive");

        EmbryoEditorPreview.Result invalid = EmbryoEditorPreview.compute("minecraft:cow", base, List.of("genecore:no_such_gene"));
        check(invalid.status() == EmbryoEditorPreview.Status.INVALID_INPUT, "unknown added gene reports invalid input");
        check(invalid.activeGenes().equals(List.of("cow_hide")), "invalid added gene never enters preview; base embryo remains visible");
        check(invalid.phenotype() != null && invalid.phenotype().hasGene("cow_hide")
                && !invalid.phenotype().hasGene("genecore:no_such_gene"), "invalid added gene has no phenotype contribution");
        EmbryoEditorPreview.Result invalidEmpty = EmbryoEditorPreview.compute("minecraft:cow", List.of(),
                List.of("genecore:no_such_gene"));
        check(invalidEmpty.status() == EmbryoEditorPreview.Status.INVALID_INPUT && invalidEmpty.phenotype() == null,
                "invalid added gene on empty base has no phenotype/model");

        EmbryoEditorPreview.Result empty = EmbryoEditorPreview.compute("minecraft:cow", List.of(), List.of());
        check(empty.status() == EmbryoEditorPreview.Status.NO_GENE && empty.phenotype() == null, "empty preview has no genes");

        String screenSource = read("src/main/java/com/genecore/client/EmbryoEditorScreen.java");
        check(screenSource.contains("appendPhenotypeSummary") && screenSource.contains("result.phenotype()")
                && screenSource.contains("gui.genecore.embryo_editor.phenotype.limits"),
                "embryo editor GUI displays the unified phenotype summary and diagnostic limits");

        PhenotypeResolver.clearCache();
        PhenotypeCache cache = new PhenotypeCache(64);
        ExpressionInput cachedInput = input("minecraft:cow", "adult", 1.0f, "glow", "giant");
        ExpressionResult cachedExpression = ExpressionService.evaluate(cachedInput);
        ResolvedPhenotype first = PhenotypeResolver.resolve(cache, cachedInput, cachedExpression);
        ResolvedPhenotype second = PhenotypeResolver.resolve(cache, cachedInput, cachedExpression);
        check(first == second, "phenotype cache hit returns identical immutable instance");
        PhenotypeCache.Stats stats = cache.stats();
        check(stats.phenotypeHits() >= 1 && stats.phenotypeMisses() == 1, "cache hit/miss counters advance");
    }

    // ------------------------------------------------------------------ addons & replacement
    private static void addonExtensionAndReplacement() {
        resetAll();
        AtomicInteger executorCalls = new AtomicInteger();
        AtomicInteger combinerCalls = new AtomicInteger();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(descriptor("arcaddon"), ctx -> {
            check(ctx.registerEffectExecutor("arc_exec", (context, effect) -> executorCalls.incrementAndGet()),
                    "effect executor staged");
            check(ctx.registerEffectCombiner("arc_combiner", (typeId, target, contributions, spec, diagnostics) -> {
                combinerCalls.incrementAndGet();
                float sum = 0.0f;
                List<String> sources = new ArrayList<>();
                for (EffectContribution c : contributions) {
                    sum += c.amount();
                    sources.add(c.sourceGene());
                }
                return new ResolvedEffect(typeId, target, sum * 2.0f, EffectCombineRule.ADD, 0, sources, "");
            }), "custom combiner staged");
            check(ctx.registerEffectType(new EffectTypeSpec("arc_shield", Set.of(EffectCombineRule.ADD),
                    EffectCombineRule.ADD, "arc_exec", "arc_combiner")), "custom effect type staged");
            check(ctx.registerAbility(new AbilitySpec("arc_pulse", "ability.arcaddon.arc_pulse",
                    "ability.arcaddon.arc_pulse.desc", true, "arc_exec")), "custom executable ability staged");
            check(ctx.registerPhenotypeContributor("arc_contrib", 10, context -> {
                if (!context.activeGenes().contains("arcaddon:arc_gene")) {
                    return List.of();
                }
                return List.of(new EffectContribution("arcaddon:arc_contrib", "arcaddon:arc_shield", "ward",
                        3.0f, EffectCombineRule.ADD, 0, "", 0));
            }), "phenotype contributor staged");
            check(ctx.registerAppearanceTrait(AppearanceTraitSpec.builder("arc_high")
                    .priority(90).flag("arc_high").excludes("arc_low")
                    .layer(AppearanceLayerSpec.accessory("arc_high.accessory", AppearanceLayerSpec.CAP_ACCESSORY,
                            "arc_horns", "arcaddon:textures/entity/arc_horns.png", 10, "primary", 0, false, false))
                    .build()), "high trait staged");
            check(ctx.registerAppearanceTrait(AppearanceTraitSpec.builder("arc_low")
                    .priority(10).flag("arc_low")
                    .layer(AppearanceLayerSpec.accessory("arc_low.accessory", AppearanceLayerSpec.CAP_ACCESSORY,
                            "arc_tail", "arcaddon:textures/entity/arc_tail.png", 5, "accent", 0, false, false))
                    .build()), "low trait staged");
            check(ctx.registerAppearanceTrait(AppearanceTraitSpec.builder("arc_ring_hi")
                    .priority(80).layer(AppearanceLayerSpec.overlay("arcaddon:ring",
                            "arcaddon:textures/entity/ring_hi.png", 5, false, false)).build()), "ring hi staged");
            check(ctx.registerAppearanceTrait(AppearanceTraitSpec.builder("arc_ring_lo")
                    .priority(20).layer(AppearanceLayerSpec.overlay("arcaddon:ring",
                            "arcaddon:textures/entity/ring_lo.png", 1, false, false)).build()), "ring lo staged");
            check(ctx.registerGene(com.genecore.api.GeneSpec.builder("arcaddon:arc_gene", "physical")
                    .sourceSpecies("minecraft:cow").band(70, 0xAA33CC)
                    .effect("ATTRIBUTE", "armor", 2.0f, "")
                    .effect("ABILITY", "arcaddon:arc_pulse", 0.0f, "")
                    .trait("arcaddon:arc_high").trait("arcaddon:arc_ring_hi")
                    .build()), "addon app+effect+ability gene staged");
            check(ctx.registerGene(com.genecore.api.GeneSpec.builder("arcaddon:arc_gene_low", "physical")
                    .sourceSpecies("minecraft:cow").band(60, 0xAA33CC)
                    .trait("arcaddon:arc_low").trait("arcaddon:arc_ring_lo").build()), "low appearance gene staged");
            check(ctx.registerGene(com.genecore.api.GeneSpec.builder("arcaddon:arc_unknown_ability_gene", "physical")
                    .sourceSpecies("minecraft:cow").band(61, 0xAA33CC)
                    .effect("ABILITY", "arcaddon:missing_ability", 0.0f, "").build()), "unknown ability gene staged");
            check(ctx.registerSpeciesAppearanceAdapter(new SpeciesAppearanceAdapterSpec("thirdparty:mob", 1,
                    AppearanceLayerSpec.BUILTIN_CAPABILITIES, 0xFF112233, 0xFF445566, 0xFF778899,
                    List.of(SpeciesAppearanceAdapterSpec.deriveFlag("arcaddon:arc_high", "arc_derived"),
                            SpeciesAppearanceAdapterSpec.deriveLayer("arcaddon:arc_high",
                                    AppearanceLayerSpec.skin("skin.arc_mob", "arcaddon:textures/entity/arc_mob.png", 60))))),
                    "species adapter staged");
            check(ctx.extendSpeciesAppearanceCapabilities("minecraft:pig", Set.of(AppearanceLayerSpec.CAP_OVERLAY)),
                    "capability extension staged");
        }), "arcaddon staged");
        platform.freeze();
        check(platform.addonInfos().stream().anyMatch(info -> info.id().equals("arcaddon")
                && info.status() == com.genecore.api.AddonInfo.Status.LOADED), "arcaddon loaded");
        check(EffectExecutorRegistry.contains("arcaddon:arc_exec"), "executor namespaced and registered");
        check(EffectTypeRegistry.get("arcaddon:arc_shield") != null, "effect type registered");
        check(EffectTypeRegistry.get("arcaddon:arc_shield").executorId().equals("arcaddon:arc_exec"),
                "effect type executor id namespaced");
        check(EffectTypeRegistry.get("arcaddon:arc_shield").combinerId().equals("arcaddon:arc_combiner"),
                "effect type combiner id namespaced");
        check(PhenotypeContributors.contains("arcaddon:arc_contrib"), "contributor registered");
        check(AbilityRegistry.get("arcaddon:arc_pulse") != null, "ability registered");

        ResolvedPhenotype added = resolveFresh("minecraft:cow", "adult", 1.0f, "arcaddon:arc_gene");
        ResolvedAttributeEffect armor = added.attribute("armor");
        check(armor != null && Math.abs(armor.amount() - 2.0f) < 1e-4f, "addon gene attribute merged through resolver");
        check(added.customEffects().size() == 1, "custom effect resolved");
        ResolvedEffect ward = added.customEffects().get(0);
        check(ward.typeId().equals("arcaddon:arc_shield") && ward.target().equals("ward"), "custom effect type/target");
        near(ward.value(), 6.0f, 1e-4f, "custom combiner transformed sum (3 * 2)");
        check(ward.sources().contains("arcaddon:arc_contrib"), "contributor source preserved");
        check(combinerCalls.get() >= 1, "custom combiner invoked during resolution");
        check(added.ability("arcaddon:arc_pulse") != null && added.ability("arcaddon:arc_pulse").executedByExecutor(),
                "custom executable ability resolves executable");
        int dispatched = PhenotypeRuntime.executeCustomEffects("test-context", added);
        check(dispatched == 2, "custom effect + executable ability dispatched through registered executor");
        check(executorCalls.get() == 2, "registered executor actually invoked");

        ResolvedPhenotype unknownAbility = resolveFresh("minecraft:cow", "adult", 1.0f, "arcaddon:arc_unknown_ability_gene");
        ResolvedAbility missing = unknownAbility.ability("arcaddon:missing_ability");
        check(missing != null && missing.expressed() && !missing.executedByExecutor(), "unregistered ability expressed but not executable");
        check(unknownAbility.hasDiagnostic("ABILITY_UNREGISTERED"), "unregistered ability diagnosed");

        ResolvedPhenotype both = resolveFresh("minecraft:cow", "adult", 1.0f, "arcaddon:arc_gene", "arcaddon:arc_gene_low");
        ResolvedAppearance ba = both.appearance();
        check(ba.hasTrait("arcaddon:arc_high"), "higher priority addon trait expressed");
        check(!ba.hasTrait("arcaddon:arc_low") && ba.suppressedTraits().contains("arcaddon:arc_low"),
                "lower priority conflicting addon trait suppressed");
        check(ba.layers().stream().filter(layer -> layer.layerId().equals("arcaddon:ring")).count() == 1,
                "duplicate layer id collapsed");
        ResolvedAppearanceLayer ring = ba.layers().stream().filter(layer -> layer.layerId().equals("arcaddon:ring"))
                .findFirst().orElse(null);
        check(ring != null && ring.priority() == 5, "higher priority layer kept");
        check(ring.textureKey().equals("arcaddon:textures/entity/ring_hi.png"), "higher priority layer texture kept");
        check(ring.sourceTraits().containsAll(List.of("arcaddon:arc_ring_hi", "arcaddon:arc_ring_lo")),
                "merged layer keeps all contributing trait sources");
        check(ba.layers().stream().noneMatch(layer -> layer.partKey().equals("arc_tail")),
                "suppressed trait layer not rendered");

        // Third-party species adapter registered by addon.
        ResolvedPhenotype third = resolveFresh("thirdparty:mob", "adult", 1.0f, "arcaddon:arc_gene");
        check(third.appearance().adapterId().equals("thirdparty:mob"), "third-party adapter used when registered");
        check(third.appearance().diagnostics().stream().noneMatch(d -> d.code().equals("APPEARANCE_ADAPTER_MISSING")),
                "registered adapter has no missing diagnostic");
        check(third.appearance().hasCapability(AppearanceLayerSpec.CAP_ACCESSORY),
                "third-party adapter exposes accessories");
        check(third.appearance().hasFlag("arc_derived"), "third-party adapter derived rule applied");
        ResolvedPhenotype thirdGlow = resolveFresh("thirdparty:mob", "adult", 1.0f, "glow");
        check(thirdGlow.appearance().adapterId().equals("thirdparty:mob") && thirdGlow.appearance().hasTrait("glow"),
                "third-party host resolves core trait without core dependency");

        check(AppearanceAdapterRegistry.get("minecraft:pig") != null
                && AppearanceAdapterRegistry.get("minecraft:pig").supports(AppearanceLayerSpec.CAP_OVERLAY),
                "capability extension creates/merges adapter for pig");

        // Replacement: two addons compete for the same mechanic point; deterministic winner, fallback on exception.
        resetAll();
        AtomicReference<String> order = new AtomicReference<>("");
        ExtensionPlatform p2 = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(descriptor("racea"), ctx -> {
            ctx.extensions().replaceMechanic(MechanicPoint.ABILITY_EXECUTION, "racea:ability", 20, (MechanicContext mc) -> {
                order.updateAndGet(prev -> prev + "A");
                return MechanicResult.replace(Boolean.FALSE);
            });
            ctx.extensions().replaceMechanic(MechanicPoint.EFFECT_RESOLUTION, "racea:effects", 10, (MechanicContext mc) -> {
                throw new IllegalStateException("boom");
            });
        }), "racea staged");
        check(GeneCoreApi.registerAddon(descriptor("raceb"), ctx -> {
            ctx.extensions().replaceMechanic(MechanicPoint.ABILITY_EXECUTION, "raceb:ability", 40, (MechanicContext mc) -> {
                order.updateAndGet(prev -> prev + "B");
                return MechanicResult.replace(Boolean.TRUE);
            });
        }), "raceb staged");
        p2.freeze();
        MechanicOutcome winner = ExtensionHooks.mechanic(MechanicPoint.ABILITY_EXECUTION, "lay_egg", Map.of(), true);
        check(winner.replaced() && Boolean.TRUE.equals(winner.value()), "higher priority provider wins deterministically");
        check("B".equals(order.get()), "only winning provider executes");
        check(OverrideRegistry.trace().size() >= 1, "mechanic trace recorded");
        boolean resolvedAgain;
        try {
            ResolvedPhenotype afterError = resolveFresh("minecraft:cow", "adult", 1.0f, "cow_hide");
            resolvedAgain = afterError.attribute("max_health") != null;
        } catch (RuntimeException ex) {
            resolvedAgain = false;
        }
        check(resolvedAgain, "throwing provider falls back safely to default implementation");
        check(OverrideRegistry.hookErrorCount() >= 1, "provider exception counted in hook diagnostics");
    }

    // ------------------------------------------------------------------ wire + legacy
    private static void wireAndLegacyCompatibility() {
        resetAll();
        GeneticProfile profile = ExpressionEngine.buildFromGenes("minecraft:cow", List.of("cow_hide", "glow", "giant"));
        ExpressionInput in = new ExpressionInput("minecraft:cow", profile.genome(), "adult", 1.0f,
                profile.combinationId(), profile.expressionVersion());
        ExpressionResult expression = ExpressionService.evaluate(in);
        ResolvedPhenotype resolved = PhenotypeResolver.resolve(in, expression);
        profile.setResolvedPhenotype(resolved);

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            GeneticProfile.STREAM_CODEC.encode(buf, profile);
            GeneticProfile decoded = GeneticProfile.STREAM_CODEC.decode(buf);
            check(decoded.genome().size() == profile.genome().size(), "stream round-trip keeps genome");
            check(decoded.resolvedPhenotype() != null, "resolved phenotype synced over stream");
            check(decoded.resolvedPhenotype().equals(resolved), "resolved phenotype wire round-trip equal");
            check(decoded.resolvedPhenotype().appearance().equals(resolved.appearance()), "appearance wire round-trip equal");
        } finally {
            buf.release();
        }

        CompoundTag legacyTag = new CompoundTag();
        legacyTag.put("genes", new ListTag());
        var parsed = GeneticProfile.CODEC.parse(NbtOps.INSTANCE, legacyTag);
        check(parsed.result().isPresent(), "legacy profile NBT without new fields still decodes");
        GeneticProfile legacy = parsed.result().get();
        check(legacy.resolvedPhenotype() == null, "legacy profile has no cached phenotype and lazily resolves");
        check(legacy.schemaVersion() >= 1, "legacy profile migrated schema");

        ExpressionInput shortId = input("minecraft:cow", "adult", 1.0f, "cow_hide");
        ExpressionInput namespaced = input("minecraft:cow", "adult", 1.0f, "genecore:cow_hide");
        ResolvedPhenotype a = PhenotypeResolver.resolve(shortId, ExpressionService.evaluate(shortId));
        ResolvedPhenotype b = PhenotypeResolver.resolve(namespaced, ExpressionService.evaluate(namespaced));
        check(a.activeGenes().equals(b.activeGenes()) && a.attributes().equals(b.attributes()),
                "short and namespaced legacy ids resolve identically");
    }

    // ------------------------------------------------------------------ server/client isolation
    private static void serverClientIsolation() {
        int scanned = 0;
        try (var stream = Files.walk(ROOT.resolve("src/main/java/com/genecore/foundation/phenotype"))) {
            for (Path path : stream.filter(p -> p.toString().endsWith(".java")).toList()) {
                scanned++;
                String source = Files.readString(path);
                check(!source.contains("net.minecraft.client") && !source.contains("EntityRenderer")
                        && !source.contains("RenderLayer") && !source.contains("GuiGraphics")
                        && !source.contains("com.mojang.blaze3d") && !source.contains("ClientLevel"),
                        "foundation/phenotype has no client render imports: " + path.getFileName());
            }
        } catch (java.io.IOException ex) {
            throw new AssertionError("failed to scan foundation/phenotype sources", ex);
        }
        check(scanned >= 30, "scanned phenotype foundation classes: " + scanned);

        String runtime = read("src/main/java/com/genecore/genecore/PhenotypeRuntime.java");
        check(runtime.contains("EffectExecutorRegistry") && runtime.contains("executeCustomEffects"),
                "runtime dispatches registered custom executors");
        check(runtime.contains("ExtensionHooks.mechanicLazy(MechanicPoint.ABILITY_EXECUTION")
                || runtime.contains("ExtensionHooks.mechanic(MechanicPoint.ABILITY_EXECUTION"),
                "ability execution hook retained");
        String engine = read("src/main/java/com/genecore/genecore/ExpressionEngine.java");
        check(engine.contains("PhenotypeResolver.resolve") && engine.contains("AttributeEffectExecutor.apply")
                && engine.contains("MobEffectExecutor.removeStale"), "entity refresh consumes unified phenotype");
        String preview = read("src/main/java/com/genecore/genecore/EmbryoEditorPreview.java");
        check(preview.contains("PhenotypeResolver.resolve") && preview.contains("ExpressionService.evaluate"),
                "preview consumes the same ExpressionService + PhenotypeResolver pipeline");
        String attr = read("src/main/java/com/genecore/genecore/AttributeEffectExecutor.java");
        check(attr.contains("addOrUpdateTransientModifier") && attr.contains("removeModifier")
                && attr.contains("modifierId(effect.target(), effect.operation())"),
                "attribute lifecycle uses stable ids and removes stale modifiers");
    }

    // ------------------------------------------------------------------ performance/cache
    private static void performanceAndCache() {
        resetAll();
        PhenotypeCache shared = new PhenotypeCache(128);
        String[] genes = {"cow_hide", "glow", "giant", "horse_speed", "hyper_metabolism", "swift", "armor", "crystal"};
        ExpressionInput multi = input("minecraft:cow", "adult", 1.0f, genes);
        ExpressionResult expression = ExpressionService.evaluate(multi);
        long resBefore = PhenotypeResolver.resolutionCount();
        ResolvedPhenotype warm = PhenotypeResolver.resolve(shared, multi, expression);
        check(warm != null, "multi-gene phenotype resolves");
        check(PhenotypeResolver.resolutionCount() == resBefore + 1, "first resolve increments resolution count once");
        long resAfterWarm = PhenotypeResolver.resolutionCount();
        int iterations = 4000;
        long t0 = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            PhenotypeResolver.resolve(shared, multi, expression);
        }
        long hitNanos = System.nanoTime() - t0;
        PhenotypeCache.Stats s = shared.stats();
        check(s.phenotypeHits() >= iterations, "repeated identical resolve hits phenotype cache");
        check(s.phenotypeMisses() == 1, "identical input causes exactly one phenotype miss");
        check(PhenotypeResolver.resolutionCount() == resAfterWarm, "cache hits never re-resolve phenotype");

        // Layer isolation: trait registry change invalidates appearance but effect layer hits.
        PhenotypeCache layered = new PhenotypeCache(64);
        ExpressionInput in = input("minecraft:cow", "adult", 1.0f, "cow_hide", "glow");
        ExpressionResult expr = ExpressionService.evaluate(in);
        PhenotypeResolver.resolve(layered, in, expr);
        long effectComputedBefore = PhenotypeResolver.effectLayerResolutionCount();
        long appearanceComputedBefore = PhenotypeResolver.appearanceLayerResolutionCount();
        AppearanceTraitRegistry.registerExtension("perf", AppearanceTraitSpec.builder("perf_unused").build());
        PhenotypeResolver.resolve(layered, in, expr);
        check(PhenotypeResolver.appearanceLayerResolutionCount() == appearanceComputedBefore + 1,
                "trait config change recomputes appearance layer");
        check(PhenotypeResolver.effectLayerResolutionCount() == effectComputedBefore,
                "trait-only change reuses effect layer cache");
        long effectComputed2 = PhenotypeResolver.effectLayerResolutionCount();
        long appearanceComputed2 = PhenotypeResolver.appearanceLayerResolutionCount();
        EffectTypeRegistry.registerExtension("perf", new EffectTypeSpec("perf_dummy",
                Set.of(EffectCombineRule.ADD), EffectCombineRule.ADD, "perf:exec", ""));
        PhenotypeResolver.resolve(layered, in, expr);
        check(PhenotypeResolver.effectLayerResolutionCount() == effectComputed2 + 1,
                "effect rule change recomputes effect layer");
        check(PhenotypeResolver.appearanceLayerResolutionCount() == appearanceComputed2,
                "effect-only change reuses appearance layer cache");

        // Benchmark: multiple genomes repeated; cached calls should avoid per-call allocations beyond key.
        resetAll();
        PhenotypeCache bench = new PhenotypeCache(512);
        List<ExpressionInput> inputs = new ArrayList<>();
        List<ExpressionResult> exprs = new ArrayList<>();
        String[][] sets = {
                {"cow_hide"}, {"glow"}, {"giant"}, {"horse_speed", "swift"}, {"armor", "crystal", "spike"},
                {"cow_hide", "hardy_constitution", "giant"}, {"glow", "bioluminescence"}, {"miniature", "cow_hide"}
        };
        for (String[] set : sets) {
            ExpressionInput ei = input("minecraft:cow", "adult", 1.0f, set);
            inputs.add(ei);
            exprs.add(ExpressionService.evaluate(ei));
        }
        int rounds = 200;
        long start = System.nanoTime();
        for (int r = 0; r < rounds; r++) {
            for (int i = 0; i < inputs.size(); i++) {
                PhenotypeResolver.resolve(bench, inputs.get(i), exprs.get(i));
            }
        }
        long elapsed = System.nanoTime() - start;
        int totalCalls = rounds * inputs.size();
        double perCallMicros = (elapsed / 1_000.0) / totalCalls;
        PhenotypeCache.Stats bs = bench.stats();
        double hitRatio = (bs.phenotypeHits() * 100.0) / Math.max(1, bs.phenotypeHits() + bs.phenotypeMisses());
        long bytes = bench.estimatedBytes();
        check(bs.phenotypeHits() >= totalCalls - 8, "benchmark cache hit ratio near 100% (" + hitRatio + "%)");
        check(perCallMicros < 100.0, "cached resolve per call under 100us, actual=" + perCallMicros);
        System.out.println("[Stage01Perf] repeatedIterations=" + iterations + " repeatedTotalNanos=" + hitNanos
                + " repeatedHits=" + s.phenotypeHits() + " repeatedMisses=" + s.phenotypeMisses()
                + " singleResolutionDelta=" + (resAfterWarm - resBefore)
                + " benchCalls=" + totalCalls + " benchHits=" + bs.phenotypeHits()
                + " benchMisses=" + bs.phenotypeMisses()
                + " benchHitPercent=" + String.format(java.util.Locale.ROOT, "%.2f", hitRatio)
                + " cachedResolveMicros=" + String.format(java.util.Locale.ROOT, "%.3f", perCallMicros)
                + " benchmarkCacheEstimatedBytes=" + bytes
                + " sharedCacheSize=" + shared.size());
    }
}
