package com.genecore;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.genecore.api.AddonDescriptor;
import com.genecore.api.AddonInfo;
import com.genecore.api.GeneCoreApi;
import com.genecore.api.GeneEffectContribution;
import com.genecore.api.GeneSpec;
import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicResult;
import com.genecore.compat.CompatibilityRule;
import com.genecore.compat.GeneCompatibility;
import com.genecore.compat.GeneCompatibilityRules;
import com.genecore.extension.ExtensionHooks;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.OverrideRegistry;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.phenotype.AbilityRegistry;
import com.genecore.foundation.phenotype.AbilitySpec;
import com.genecore.foundation.phenotype.AppearanceTraitRegistry;
import com.genecore.foundation.phenotype.AppearanceTraitSpec;
import com.genecore.foundation.phenotype.EffectCombineRule;
import com.genecore.foundation.phenotype.EffectCombinerRegistry;
import com.genecore.foundation.phenotype.EffectContribution;
import com.genecore.foundation.phenotype.EffectExecutorRegistry;
import com.genecore.foundation.phenotype.EffectTypeRegistry;
import com.genecore.foundation.phenotype.EffectTypeSpec;
import com.genecore.foundation.phenotype.PhenotypeContributors;
import com.genecore.foundation.phenotype.PhenotypeDiagnostic;
import com.genecore.foundation.phenotype.PhenotypeRegistries;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.foundation.phenotype.PhenotypeWireCodec;
import com.genecore.foundation.phenotype.PhenotypeVersions;
import com.genecore.foundation.phenotype.ResolvedEffect;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.genecore.EmbryoEditorPreview;
import com.genecore.genecore.ExpressionEngine;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.PhenotypeRuntime;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Regression checks for the four ChatGPT Stage 01 review fixes:
 * addon conflicts in the unified compatibility system, atomic addon commit/rollback,
 * phenotype cache validity, and bounded phenotype wire decoding.
 */
public final class GeneCoreStage01ReviewFixesLogicTest {
    private static int checks = 0;

    public static void main(String[] args) {
        resetAll();
        addonConflictsUseUnifiedCompatibility();
        resetAll();
        failedAddonCommitRollsBackAtomically();
        resetAll();
        phenotypeRuntimeRejectsStaleCachedResult();
        wireCodecRejectsOversizedAndMalformedCollections();
        resetAll();
        System.out.println("GeneCore Stage01 review fixes checks passed: " + checks);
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
            throw new AssertionError("Stage01 review-fix check failed: " + message);
        }
    }

    private static Genome genome(String... ids) {
        List<GeneAllele> alleles = new ArrayList<>();
        for (String id : ids) {
            alleles.add(new GeneAllele(id, true));
        }
        return new Genome(alleles);
    }

    private static ResolvedPhenotype resolve(String species, String... ids) {
        ExpressionInput input = new ExpressionInput(species, genome(ids), "adult", 1.0f, "", 1);
        ExpressionResult expression = ExpressionService.evaluate(input);
        return PhenotypeResolver.resolve(input, expression);
    }

    // ------------------------------------------------------------------ 1. addon conflicts
    private static void addonConflictsUseUnifiedCompatibility() {
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(descriptor("fixa"), ctx -> {
            check(ctx.registerGene(GeneSpec.builder("fixa:alpha", "physical")
                    .sourceSpecies("minecraft:cow").compatibleWith("minecraft:cow")
                    .band(52, 0x33AA55).conflictsWith("fixa:beta").build()), "fixa alpha staged");
            check(ctx.registerGene(GeneSpec.builder("fixa:beta", "physical")
                    .sourceSpecies("minecraft:cow").compatibleWith("minecraft:cow")
                    .band(53, 0x33AA55).build()), "fixa beta staged");
            check(ctx.registerGene(GeneSpec.builder("fixa:gamma", "physical")
                    .sourceSpecies("minecraft:cow").compatibleWith("minecraft:cow")
                    .band(54, 0x33AA55).conflictsWith("cow_hide").build()), "fixa gamma staged");
        }), "fixa staged");
        platform.freeze();
        check(platform.addonInfos().stream().anyMatch(info -> info.id().equals("fixa")
                && info.status() == AddonInfo.Status.LOADED), "fixa loaded");
        check(GeneRegistry.get("fixa:alpha") != null && GeneCatalog.get("fixa:alpha") != null,
                "addon gene visible through registry and legacy adapter");
        check(GeneCatalog.get("fixa:alpha").fullId().equals("fixa:alpha"), "addon full id keeps namespace");
        check(GeneCatalog.get("fixa:alpha").nameKey().equals("gene.fixa.alpha"), "addon name key uses addon namespace");
        check(GeneCatalog.get("fixa:alpha").descriptionKey().equals("gene.fixa.alpha.desc"),
                "addon description key uses addon namespace");
        check(GeneCatalog.get("fixa:alpha").rl().getNamespace().equals("fixa")
                && GeneCatalog.get("fixa:alpha").rl().getPath().equals("alpha"), "addon resource location keeps namespace");
        check(GeneCatalog.get("cow_hide").nameKey().equals("gene.genecore.cow_hide")
                && GeneCatalog.get("cow_hide").fullId().equals("genecore:cow_hide"),
                "core gene legacy key/id unchanged");

        check(GeneCompatibilityRules.relation("fixa:alpha", "fixa:beta") == GeneCompatibility.CONFLICT,
                "addon-to-addon declared conflict detected");
        check(GeneCompatibilityRules.isConflict("fixa:beta", "fixa:alpha"),
                "addon-to-addon conflict is symmetric");
        check(GeneCompatibilityRules.relation("cow_hide", "fixa:gamma") == GeneCompatibility.CONFLICT,
                "addon-to-core declared conflict detected (core first)");
        check(GeneCompatibilityRules.isConflict("genecore:cow_hide", "fixa:gamma"),
                "addon-to-core conflict resolves namespaced core id");
        CompatibilityRule rule = GeneCompatibilityRules.rule("fixa:alpha", "fixa:beta");
        check(rule != null && rule.isConflict(), "rule() returns addon conflict");
        check(GeneCompatibilityRules.allRules().stream().anyMatch(r -> r.matches("fixa:alpha", "fixa:beta")),
                "allRules() includes addon conflict");
        check(GeneCompatibilityRules.allRules().stream().anyMatch(r -> r.matches("cow_hide", "fixa:gamma")),
                "allRules() includes addon-core conflict");
        check(GeneCompatibilityRules.conflictsIn(List.of("fixa:alpha", "fixa:beta", "cow_hide", "fixa:gamma")).size() == 2,
                "conflictsIn() finds both addon conflict pairs");
        check(GeneCompatibilityRules.relation("crystal", "glow") == GeneCompatibility.COMPATIBLE,
                "existing curated synergy preserved");
        check(GeneCompatibilityRules.relation("chicken_feather", "cow_hide") == GeneCompatibility.CONFLICT,
                "existing core conflict preserved");

        GeneticProfile first = ExpressionEngine.buildFromGenes("minecraft:cow", List.of());
        check(first.addGene("fixa:alpha", "minecraft:cow"), "genetic profile accepts addon gene");
        check(!first.addGene("fixa:beta", "minecraft:cow"), "genetic profile rejects conflicting addon gene");
        check(first.hasGene("fixa:alpha") && !first.hasGene("fixa:beta"),
                "rejected addon gene not added to profile");
        check(!first.addGene("fixa:alpha", "minecraft:sheep"), "duplicate addon gene rejected");
        GeneticProfile reverse = ExpressionEngine.buildFromGenes("minecraft:cow", List.of());
        check(reverse.addGene("cow_hide", "minecraft:cow") && !reverse.addGene("fixa:gamma", "minecraft:cow"),
                "genetic profile rejects addon gene conflicting with core gene");
        GeneticProfile speciesCheck = ExpressionEngine.buildFromGenes("minecraft:cow", List.of());
        check(speciesCheck.addGene("fixa:alpha", "minecraft:cow"), "addon gene accepts declared species");
        GeneticProfile wrongSpecies = ExpressionEngine.buildFromGenes("minecraft:sheep", List.of());
        check(!wrongSpecies.addGene("fixa:alpha", "minecraft:sheep"), "addon gene compatibility species enforced");

        EmbryoEditorPreview.Result conflictPreview = EmbryoEditorPreview.compute("minecraft:cow",
                List.of(), List.of("fixa:alpha", "fixa:beta"));
        check(conflictPreview.status() == EmbryoEditorPreview.Status.CONFLICT,
                "embryo preview detects addon conflict");
        EmbryoEditorPreview.Result coreConflictPreview = EmbryoEditorPreview.compute("minecraft:cow",
                List.of("cow_hide"), List.of("fixa:gamma"));
        check(coreConflictPreview.status() == EmbryoEditorPreview.Status.CONFLICT,
                "embryo preview detects addon-core conflict");
        EmbryoEditorPreview.Result validPreview = EmbryoEditorPreview.compute("minecraft:cow",
                List.of(), List.of("fixa:alpha"));
        check(validPreview.ok() && validPreview.phenotype() != null, "embryo preview accepts non-conflicting addon gene");
        check(validPreview.functions().stream().anyMatch(fn -> fn.geneId().equals("fixa:alpha")
                && fn.nameKey().equals("gene.fixa.alpha") && fn.descriptionKey().equals("gene.fixa.alpha.desc")),
                "embryo preview function labels use addon namespace");
    }

    // ------------------------------------------------------------------ 2. atomic rollback
    private static void failedAddonCommitRollsBackAtomically() {
        // Pre-existing global state that must survive the failed addon's rollback untouched.
        EffectTypeRegistry.registerExtension("prebaseline",
                new EffectTypeSpec("pre_type", Set.of(EffectCombineRule.ADD), EffectCombineRule.ADD, "", ""));
        AbilityRegistry.registerExtension("fixbad",
                new AbilitySpec("dup", "ability.fixbad.dup", "ability.fixbad.dup.desc", false, ""));
        AppearanceTraitRegistry.registerExtension("prebaseline",
                AppearanceTraitSpec.builder("pre_trait").priority(5).build());
        OverrideRegistry.externalOverrides().mechanic(MechanicPoint.GENE_CONFLICT, "prebaseline:hook",
                1, mc -> MechanicResult.pass(), false);
        check(EffectTypeRegistry.contains("prebaseline:pre_type"), "baseline effect type registered");
        check(AbilityRegistry.get("fixbad:dup") != null, "conflicting baseline ability registered");
        check(AppearanceTraitRegistry.contains("prebaseline:pre_trait"), "baseline trait registered");
        check(OverrideRegistry.summary().contains("mechanic_hooks=1"), "baseline override hook registered");

        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(descriptor("fixgood"), ctx -> {
            check(ctx.registerEffectExecutor("good_exec", (context, effect) -> {
            }), "fixgood executor staged");
            check(ctx.registerEffectType(new EffectTypeSpec("good_type", Set.of(EffectCombineRule.ADD),
                    EffectCombineRule.ADD, "good_exec", "")), "fixgood effect type staged");
            check(ctx.registerAbility(new AbilitySpec("good_ability", "ability.fixgood.good_ability",
                    "ability.fixgood.good_ability.desc", false, "")), "fixgood ability staged");
            check(ctx.registerAppearanceTrait(AppearanceTraitSpec.builder("good_trait").priority(20).build()),
                    "fixgood trait staged");
            check(ctx.registerPhenotypeContributor("good_contrib", 10, context -> {
                if (!context.activeGenes().contains("fixgood:gene")) {
                    return List.of();
                }
                return List.of(new EffectContribution("fixgood:good_contrib", "fixgood:good_type", "ward",
                        2.0f, EffectCombineRule.ADD, 0, "", 0));
            }), "fixgood contributor staged");
            check(ctx.registerGene(GeneSpec.builder("fixgood:gene", "physical")
                    .sourceSpecies("minecraft:cow").compatibleWith("minecraft:cow").band(55, 0x4488CC)
                    .effect("ATTRIBUTE", "armor", 1.0f, "").build()), "fixgood gene staged");
            check(ctx.addGeneEffect(GeneEffectContribution.of("fixgood:bonus", "fixgood:gene",
                    "ATTRIBUTE", "max_health", 2.0f, "")), "fixgood contribution staged");
            ctx.extensions().mechanic(MechanicPoint.ABILITY_EXECUTION, "fixgood:hook", 5, mc ->
                    "fixgood_hook".equals(mc.targetId()) ? MechanicResult.replace(Boolean.TRUE) : MechanicResult.pass(), false);
        }), "fixgood staged");

        check(GeneCoreApi.registerAddon(descriptor("fixbad"), ctx -> {
            check(ctx.registerEffectExecutor("bad_exec", (context, effect) -> {
            }), "fixbad executor staged");
            check(ctx.registerEffectCombiner("bad_comb", (typeId, target, contributions, spec, diagnostics) -> {
                float sum = 0.0f;
                List<String> sources = new ArrayList<>();
                for (EffectContribution c : contributions) {
                    sum += c.amount();
                    sources.add(c.sourceGene());
                }
                return new ResolvedEffect(typeId, target, sum, EffectCombineRule.ADD, 0, sources, "");
            }), "fixbad combiner staged");
            check(ctx.registerEffectType(new EffectTypeSpec("bad_type", Set.of(EffectCombineRule.ADD),
                    EffectCombineRule.ADD, "bad_exec", "bad_comb")), "fixbad effect type staged");
            check(ctx.registerAbility(new AbilitySpec("dup", "ability.fixbad.dup",
                    "ability.fixbad.dup.desc", false, "")), "fixbad duplicate ability staged");
            check(ctx.registerAppearanceTrait(AppearanceTraitSpec.builder("bad_trait").priority(15).build()),
                    "fixbad trait staged");
            check(ctx.registerPhenotypeContributor("bad_contrib", 5, context -> List.of()),
                    "fixbad contributor staged");
            check(ctx.registerGene(GeneSpec.builder("fixbad:gene", "physical")
                    .sourceSpecies("minecraft:cow").compatibleWith("minecraft:cow").band(56, 0xCC8844)
                    .effect("ATTRIBUTE", "armor", 5.0f, "").build()), "fixbad gene staged");
            check(ctx.addGeneEffect(GeneEffectContribution.of("fixbad:bonus", "fixbad:gene",
                    "ATTRIBUTE", "max_health", 9.0f, "")), "fixbad contribution staged");
            ctx.extensions().mechanic(MechanicPoint.GENE_COMPATIBILITY, "fixbad:hook", 5, mc -> MechanicResult.pass(), false);
        }), "fixbad staged");

        platform.freeze();

        check(platform.addonInfos().stream().anyMatch(info -> info.id().equals("fixgood")
                && info.status() == AddonInfo.Status.LOADED), "healthy addon survives retry after sibling rollback");
        check(platform.addonInfos().stream().anyMatch(info -> info.id().equals("fixbad")
                && info.status() == AddonInfo.Status.REJECTED), "mid-commit failing addon rejected");
        check(platform.diagnostics().stream().anyMatch(d -> d.source().equals("fixbad")
                && d.code().equals("PHENOTYPE_COMMIT_EXCEPTION")),
                "failure occurred during the phenotype commit phase (rollback path exercised)");

        // Failed addon must leave no traces in any registry or content index.
        check(GeneRegistry.get("fixbad:gene") == null && GeneCatalog.get("fixbad:gene") == null,
                "failed addon gene rolled back");
        check(!platform.registries().genes().containsKey("fixbad:gene"), "failed addon gene content rolled back");
        check(!platform.registries().geneContributions().containsKey("fixbad:bonus"),
                "failed addon effect contribution rolled back");
        check(!EffectExecutorRegistry.contains("fixbad:bad_exec"), "failed addon executor rolled back");
        check(!EffectCombinerRegistry.ids().contains("fixbad:bad_comb"), "failed addon combiner rolled back");
        check(!EffectTypeRegistry.contains("fixbad:bad_type"), "failed addon effect type rolled back");
        check(!PhenotypeContributors.contains("fixbad:bad_contrib"), "failed addon phenotype contributor rolled back");
        check(!AppearanceTraitRegistry.contains("fixbad:bad_trait"), "failed addon appearance trait rolled back");

        // Pre-existing baseline state (including the conflicting ability) must be restored, not wiped.
        check(EffectTypeRegistry.contains("prebaseline:pre_type"), "baseline effect type preserved after rollback");
        check(AbilityRegistry.get("fixbad:dup") != null, "baseline ability preserved after rollback");
        check(AppearanceTraitRegistry.contains("prebaseline:pre_trait"), "baseline trait preserved after rollback");
        check(OverrideRegistry.summary().contains("mechanic_hooks=2"),
                "only baseline + healthy addon override hooks remain (healthy hook committed exactly once): "
                        + OverrideRegistry.summary());
        MechanicOutcome goodHook = ExtensionHooks.mechanic(MechanicPoint.ABILITY_EXECUTION, "fixgood_hook", Map.of(), false);
        check(goodHook.replaced() && Boolean.TRUE.equals(goodHook.value()),
                "healthy addon override hook active after retry commit");
        MechanicOutcome badHook = ExtensionHooks.mechanic(MechanicPoint.GENE_COMPATIBILITY, "fixbad:gene|minecraft:cow",
                Map.of(), true);
        check(badHook.value() instanceof Boolean value && value, "failed addon override hook not active");

        // Healthy addon was retried from clean baseline and every phase is present exactly once.
        check(GeneRegistry.get("fixgood:gene") != null, "healthy addon gene present after retry");
        check(EffectExecutorRegistry.contains("fixgood:good_exec"), "healthy addon executor present after retry");
        check(EffectTypeRegistry.contains("fixgood:good_type"), "healthy addon effect type present after retry");
        check(AbilityRegistry.get("fixgood:good_ability") != null, "healthy addon ability present after retry");
        check(AppearanceTraitRegistry.contains("fixgood:good_trait"), "healthy addon trait present after retry");
        check(PhenotypeContributors.contains("fixgood:good_contrib"), "healthy addon contributor present after retry");
        ResolvedPhenotype phenotype = resolve("minecraft:cow", "fixgood:gene");
        check(phenotype.attribute("armor") != null && Math.abs(phenotype.attribute("armor").amount() - 1.0f) < 1e-4f,
                "healthy addon gene effect resolves");
        check(phenotype.attribute("max_health") != null && Math.abs(phenotype.attribute("max_health").amount() - 2.0f) < 1e-4f,
                "healthy addon additive contribution resolves once");
        check(phenotype.customEffects().size() == 1 && phenotype.customEffects().get(0).typeId().equals("fixgood:good_type"),
                "healthy addon contributor custom effect resolves");
    }

    // ------------------------------------------------------------------ 3. phenotype runtime cache
    private static void phenotypeRuntimeRejectsStaleCachedResult() {
        ExpressionInput baseInput = new ExpressionInput("minecraft:cow", genome("cow_hide", "glow"),
                "adult", 1.0f, "", 1);
        ResolvedPhenotype cached = PhenotypeResolver.resolve(baseInput, ExpressionService.evaluate(baseInput));
        check(PhenotypeRuntime.isCurrent(cached, baseInput), "identical context reuses cached phenotype");

        check(!PhenotypeRuntime.isCurrent(null, baseInput), "null cached phenotype rejected");
        check(!PhenotypeRuntime.isCurrent(cached, null), "null current input rejected");

        ExpressionInput changedGenome = new ExpressionInput("minecraft:cow", genome("cow_hide"),
                "adult", 1.0f, "", 1);
        check(!PhenotypeRuntime.isCurrent(cached, changedGenome), "genome/fingerprint change invalidates cache");

        ExpressionInput changedVersion = new ExpressionInput("minecraft:cow", genome("cow_hide", "glow"),
                "adult", 1.0f, "", 2);
        check(!PhenotypeRuntime.isCurrent(cached, changedVersion), "expression version change invalidates cache");

        ExpressionInput changedSpecies = new ExpressionInput("minecraft:sheep", genome("cow_hide", "glow"),
                "adult", 1.0f, "", 1);
        check(!PhenotypeRuntime.isCurrent(cached, changedSpecies), "species change invalidates cache");

        ExpressionInput changedStage = new ExpressionInput("minecraft:cow", genome("cow_hide", "glow"),
                "baby", 0.5f, "", 1);
        check(!PhenotypeRuntime.isCurrent(cached, changedStage), "growth stage/factor change invalidates cache");

        ExpressionInput changedFactor = new ExpressionInput("minecraft:cow", genome("cow_hide", "glow"),
                "adult", 1.25f, "", 1);
        check(!PhenotypeRuntime.isCurrent(cached, changedFactor), "growth factor change invalidates cache");

        ExpressionInput nearFactor = new ExpressionInput("minecraft:cow", genome("cow_hide", "glow"),
                "adult", 1.00005f, "", 1);
        check(PhenotypeRuntime.isCurrent(cached, nearFactor), "growth factor within tolerance reuses cache");

        ExpressionInput changedCombination = new ExpressionInput("minecraft:cow", genome("cow_hide", "glow"),
                "adult", 1.0f, "other_combination", 1);
        check(!PhenotypeRuntime.isCurrent(cached, changedCombination), "combination change invalidates cache");

        GeneticProfile profile = ExpressionEngine.buildFromGenes("minecraft:cow", List.of("cow_hide", "glow"));
        ExpressionInput profileInput = new ExpressionInput("minecraft:cow", profile.genome(), "adult", 1.0f,
                profile.combinationId(), profile.expressionVersion());
        ResolvedPhenotype profileCached = PhenotypeResolver.resolve(profileInput, ExpressionService.evaluate(profileInput));
        profile.setResolvedPhenotype(profileCached);
        check(PhenotypeRuntime.isCurrent(profileCached, profileInput), "profile cached phenotype valid for matching profile");
        profile.addGene("giant", "minecraft:cow");
        ExpressionInput mutatedInput = new ExpressionInput("minecraft:cow", profile.genome(), "adult", 1.0f,
                profile.combinationId(), profile.expressionVersion());
        check(!PhenotypeRuntime.isCurrent(profileCached, mutatedInput),
                "profile mutation with still-cached old phenotype is detected as stale");
    }

    // ------------------------------------------------------------------ 4. wire codec collection bounds
    private static void wireCodecRejectsOversizedAndMalformedCollections() {
        // Round trip a real resolved phenotype first.
        ResolvedPhenotype resolved = resolve("minecraft:cow", "cow_hide", "glow", "giant", "hyper_metabolism");
        FriendlyByteBuf roundTrip = new FriendlyByteBuf(Unpooled.buffer());
        try {
            PhenotypeWireCodec.encode(roundTrip, resolved);
            ResolvedPhenotype decoded = PhenotypeWireCodec.decode(roundTrip);
            check(decoded.equals(resolved), "valid phenotype wire round-trip remains intact");
        } finally {
            roundTrip.release();
        }

        expectMalformed("active genes oversized", buf -> {
            header(buf);
            buf.writeVarInt(4097);
        });
        expectMalformed("suppressed genes oversized", buf -> {
            header(buf);
            buf.writeVarInt(0);
            buf.writeVarInt(4097);
        });
        expectMalformed("attributes oversized", buf -> {
            header(buf);
            writeEmptyStrings(buf, 2);
            buf.writeVarInt(1025);
        });
        expectMalformed("mob effects oversized", buf -> {
            header(buf);
            writeEmptyStrings(buf, 2);
            buf.writeVarInt(0);
            buf.writeVarInt(1025);
        });
        expectMalformed("abilities oversized", buf -> {
            header(buf);
            writeEmptyStrings(buf, 2);
            buf.writeVarInt(0);
            buf.writeVarInt(0);
            buf.writeVarInt(1025);
        });
        expectMalformed("ability id list oversized", buf -> {
            writeBeforeAbilityIds(buf);
            buf.writeVarInt(0);
            buf.writeVarInt(4097);
        });
        expectMalformed("production oversized", buf -> {
            writeBeforeProduction(buf);
            buf.writeFloat(1.0f);
            buf.writeFloat(1.0f);
            buf.writeFloat(1.0f);
            buf.writeVarInt(513);
        });
        expectMalformed("environment oversized", buf -> {
            writeBeforeProduction(buf);
            buf.writeFloat(1.0f);
            buf.writeFloat(1.0f);
            buf.writeFloat(1.0f);
            buf.writeVarInt(0);
            buf.writeVarInt(257);
        });
        expectMalformed("proteins oversized", buf -> {
            writeBeforeProduction(buf);
            buf.writeFloat(1.0f);
            buf.writeFloat(1.0f);
            buf.writeFloat(1.0f);
            buf.writeVarInt(0);
            buf.writeVarInt(0);
            buf.writeVarInt(513);
        });
        expectMalformed("custom effects oversized", buf -> {
            writeBeforeProduction(buf);
            buf.writeFloat(1.0f);
            buf.writeFloat(1.0f);
            buf.writeFloat(1.0f);
            buf.writeVarInt(0);
            buf.writeVarInt(0);
            buf.writeVarInt(0);
            buf.writeVarInt(1025);
        });
        expectMalformed("appearance layers oversized", buf -> {
            writeBeforeAppearance(buf);
            writeAppearanceHeader(buf);
            buf.writeVarInt(1025);
        });
        expectMalformed("appearance diagnostics oversized", buf -> {
            writeBeforeAppearance(buf);
            writeAppearanceHeader(buf);
            buf.writeVarInt(0);
            writeAppearanceColors(buf);
            buf.writeVarInt(2049);
        });
        expectMalformed("top-level diagnostics oversized", buf -> {
            writeBeforeAppearance(buf);
            writeAppearanceHeader(buf);
            buf.writeVarInt(0);
            writeAppearanceColors(buf);
            buf.writeVarInt(0);
            buf.writeVarInt(2049);
        });
        expectMalformed("negative collection count", buf -> {
            header(buf);
            buf.writeVarInt(-1);
        });
        expectMalformed("truncated payload", buf -> header(buf));
    }

    private static void expectMalformed(String label, Consumer<FriendlyByteBuf> writer) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        boolean rejected = false;
        try {
            writer.accept(buf);
            try {
                PhenotypeWireCodec.decode(buf);
            } catch (DecoderException expected) {
                rejected = true;
            }
            check(rejected, "wire codec rejects " + label);
        } finally {
            buf.release();
        }
    }

    private static void header(FriendlyByteBuf buf) {
        buf.writeVarInt(PhenotypeVersions.PHENOTYPE_SCHEMA);
        buf.writeVarLong(1L);
        buf.writeUtf("fingerprint", 256);
        buf.writeVarInt(1);
        buf.writeUtf("minecraft:cow", 128);
        buf.writeUtf("adult", 32);
        buf.writeFloat(1.0f);
        buf.writeUtf("", 64);
    }

    private static void writeEmptyStrings(FriendlyByteBuf buf, int count) {
        for (int i = 0; i < count; i++) {
            buf.writeVarInt(0);
        }
    }

    private static void writeBeforeAbilityIds(FriendlyByteBuf buf) {
        header(buf);
        writeEmptyStrings(buf, 2);
        buf.writeVarInt(0);
        buf.writeVarInt(0);
        buf.writeVarInt(0);
    }

    private static void writeBeforeProduction(FriendlyByteBuf buf) {
        writeBeforeAbilityIds(buf);
        buf.writeVarInt(0);
    }

    private static void writeBeforeAppearance(FriendlyByteBuf buf) {
        writeBeforeProduction(buf);
        buf.writeFloat(1.0f);
        buf.writeFloat(1.0f);
        buf.writeFloat(1.0f);
        buf.writeVarInt(0);
        buf.writeVarInt(0);
        buf.writeVarInt(0);
        buf.writeVarInt(0);
    }

    private static void writeAppearanceHeader(FriendlyByteBuf buf) {
        buf.writeVarInt(1);
        buf.writeUtf("minecraft:cow", 128);
        buf.writeUtf("minecraft:cow", 128);
        buf.writeVarInt(2);
        writeEmptyStrings(buf, 4);
    }

    private static void writeAppearanceColors(FriendlyByteBuf buf) {
        buf.writeInt(0);
        buf.writeInt(0);
        buf.writeInt(0);
        buf.writeFloat(1.0f);
        buf.writeFloat(1.0f);
        buf.writeFloat(1.0f);
        buf.writeFloat(1.0f);
    }
}
