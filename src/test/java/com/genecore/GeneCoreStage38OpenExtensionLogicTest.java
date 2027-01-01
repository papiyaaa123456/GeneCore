package com.genecore;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import com.genecore.api.AddonContext;
import com.genecore.api.AddonDescriptor;
import com.genecore.api.AddonInfo;
import com.genecore.api.Diagnostic;
import com.genecore.api.ExtensionOverrides;
import com.genecore.api.GeneCoreApi;
import com.genecore.api.MechanicContext;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicResult;
import com.genecore.api.TextureTarget;
import com.genecore.compat.GeneCompatibility;
import com.genecore.compat.GeneCompatibilityRules;
import com.genecore.compat.TextOverrides;
import com.genecore.extension.ExtensionHooks;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.OverrideRegistry;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.Genome;
import com.genecore.genecore.EmbryoEditorPreview;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.MutationRiskEngine;
import com.genecore.genecore.SampleExtractionLogic;
import net.minecraft.network.chat.Component;

/**
 * Stage 38 pure-Java checks: the open extension override bus (textures, descriptions, mechanic
 * hooks), its priority/load-order rules, staged commit/rejection, runtime wiring into core
 * mechanics and text helpers, and preservation of the Stage 22 additive-only API naming contract.
 */
public final class GeneCoreStage38OpenExtensionLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        overrideResolutionAndPriority();
        externalBusAndValidation();
        addonStagingAndCounts();
        mechanicPipelineSemantics();
        coreMechanicIntegration();
        textOverridesRuntime();
        wiringAndContractChecks();
        System.out.println("Stage 38 Open Extension Logic: " + checks + " checks passed");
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

    private static String read(String relative) {
        try {
            return Files.readString(ROOT.resolve(relative), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError("Cannot read " + relative, e);
        }
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Stage 38 check failed: " + message);
        }
    }

    private static ExtensionPlatform reset() {
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        platform.resetForTesting();
        return platform;
    }

    private static AddonDescriptor descriptor(String id) {
        return AddonDescriptor.builder(id, "1.0.0").name(id + " Addon").authors("Test").build();
    }

    private static boolean hasDiag(String source, String code) {
        for (Diagnostic diagnostic : GeneCoreApi.diagnostics()) {
            if ((source == null || diagnostic.source().equals(source)) && diagnostic.code().equals(code)) {
                return true;
            }
        }
        return false;
    }

    /** Override priority, sequence ties and per-target isolation. */
    private static void overrideResolutionAndPriority() {
        ExtensionPlatform platform = reset();
        AtomicInteger lowCalls = new AtomicInteger();
        AtomicInteger highCalls = new AtomicInteger();
        check(GeneCoreApi.registerAddon(descriptor("overlow"), ctx -> {
            ctx.extensions().texture(TextureTarget.GUI, "genecore:textures/gui/test.png",
                    "overlow:textures/gui/test.png", 1);
            ctx.extensions().texture(TextureTarget.GUI, "genecore:textures/gui/only_low.png",
                    "overlow:textures/gui/only_low.png");
            ctx.extensions().description("tooltip.test.key", "Low text", 1);
            ctx.extensions().description("tooltip.test.keep", "Keep low", 5);
            ctx.extensions().mechanic(MechanicPoint.GENE_COMPATIBILITY, "overlow:compat", 1,
                    c -> {
                        lowCalls.incrementAndGet();
                        return MechanicResult.pass();
                    });
        }), "overlow registered");
        check(GeneCoreApi.registerAddon(descriptor("overhigh"), ctx -> {
            ctx.extensions().texture(TextureTarget.GUI, "genecore:textures/gui/test.png",
                    "overhigh:textures/gui/test.png", 10);
            ctx.extensions().description("tooltip.test.key", "High text", 10);
            ctx.extensions().mechanic(MechanicPoint.GENE_COMPATIBILITY, "overhigh:compat", 10,
                    c -> {
                        highCalls.incrementAndGet();
                        c.put("seen", "high");
                        return MechanicResult.replace(false);
                    });
        }), "overhigh registered");
        platform.freeze();

        check("overlow:textures/gui/only_low.png".equals(
                ExtensionHooks.texture(TextureTarget.GUI, "genecore:textures/gui/only_low.png", "fallback")),
                "lower-priority texture override still resolves when uncontested");
        check("overhigh:textures/gui/test.png".equals(
                ExtensionHooks.texture(TextureTarget.GUI, "genecore:textures/gui/test.png", "fallback")),
                "higher-priority texture override wins");
        check("fallback".equals(ExtensionHooks.texture(TextureTarget.ENTITY, "genecore:textures/gui/test.png",
                "fallback")), "texture targets are isolated");
        check("fallback".equals(ExtensionHooks.texture(TextureTarget.GUI, "genecore:textures/gui/missing.png",
                "fallback")), "missing key returns fallback");
        check("High text".equals(ExtensionHooks.descriptionOrNull("tooltip.test.key")),
                "higher-priority description wins");
        check("Keep low".equals(ExtensionHooks.descriptionOrNull("tooltip.test.keep")),
                "uncontested description resolves");
        check(ExtensionHooks.descriptionOrNull("tooltip.test.missing") == null,
                "missing description returns null");

        boolean result = GeneCatalog.get("glow").isCompatibleWith("minecraft:chicken");
        check(!result, "higher-priority mechanic hook (replace false) wins");
        check(highCalls.get() == 1, "higher-priority hook invoked once");
        check(lowCalls.get() == 0, "lower-priority hook skipped after REPLACE returns");
        check(GeneCoreApi.extensionPoints().contains(MechanicPoint.EMBRYO_PREVIEW),
                "extensionPoints exposes hook points");
        check(GeneCoreApi.textureTargets().containsAll(List.of(TextureTarget.ENTITY, TextureTarget.GUI,
                TextureTarget.OVERLAY, TextureTarget.OTHER)), "textureTargets exposes all slot families");

        // Equal priority: later-loaded addon wins (load order).
        reset();
        GeneCoreApi.registerAddon(descriptor("orderone"), ctx -> ctx.extensions()
                .description("tooltip.same.priority", "Order one", 5));
        GeneCoreApi.registerAddon(descriptor("ordertwo"), ctx -> ctx.extensions()
                .description("tooltip.same.priority", "Order two", 5));
        platform.freeze();
        check("Order two".equals(ExtensionHooks.descriptionOrNull("tooltip.same.priority")),
                "equal priority resolved by later addon load order");
    }

    /** Always-available global bus and validation of resource ids. */
    private static void externalBusAndValidation() {
        ExtensionPlatform platform = reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        check(ext != null && ext.owner().equals("genecore:api"), "external bus owner");
        ext.texture(TextureTarget.OVERLAY, "genecore:textures/entity/feather_overlay.png",
                "integration:textures/entity/custom_feather.png", 3);
        check("integration:textures/entity/custom_feather.png".equals(ExtensionHooks.texture(
                TextureTarget.OVERLAY, "genecore:textures/entity/feather_overlay.png", "fallback")),
                "external bus texture resolves immediately");
        ext.description("tooltip.external", "External %s", 3);
        check("External text".equals(TextOverrides.component("tooltip.external", "text").getString()),
                "external bus description is used by TextOverrides");
        boolean thrown = false;
        try {
            ext.texture(TextureTarget.GUI, "not_namespaced", "integration:textures/gui/a.png", 1);
        } catch (IllegalArgumentException expected) {
            thrown = true;
        }
        check(thrown, "external texture target key must be namespaced");
        thrown = false;
        try {
            ext.description(" ", "x", 1);
        } catch (IllegalArgumentException expected) {
            thrown = true;
        }
        check(thrown, "external description requires key");
        thrown = false;
        try {
            ext.mechanic(MechanicPoint.GENE_EXPRESSION, "bad:hook", 1, null);
        } catch (IllegalArgumentException expected) {
            thrown = true;
        }
        check(thrown, "external mechanic requires hook");

        ext.description("tooltip.external.low", "low", 1);
        ext.description("tooltip.external.low", "high", 8);
        ext.description("tooltip.external.low", "low-again", 2);
        check("high".equals(ExtensionHooks.descriptionOrNull("tooltip.external.low")),
                "higher external priority survives later lower registration");
        platform.freeze();
        check(ExtensionHooks.overrideSummary().contains("texture_overrides"),
                "override summary reports counts");
    }

    /** Addon overrides are staged, committed only for accepted addons and counted on AddonInfo. */
    private static void addonStagingAndCounts() {
        ExtensionPlatform platform = reset();
        check(GeneCoreApi.registerAddon(descriptor("badoverride"), ctx -> {
            ctx.extensions().description("tooltip.bad", "must not apply", 99);
            ctx.extensions().texture(TextureTarget.GUI, "not_namespaced", "badoverride:textures/gui/a.png", 1);
        }), "bad override addon queued");
        check(GeneCoreApi.registerAddon(descriptor("goodoverride"), ctx -> {
            ctx.extensions().description("tooltip.bad", "good applied", 1);
            ctx.extensions().texture(TextureTarget.ENTITY, "genecore:textures/entity/lumen_weaver.png",
                    "goodoverride:textures/entity/lumen_weaver_custom.png", 2);
            ctx.extensions().mechanic(MechanicPoint.MACHINE_PROCESSING, "goodoverride:fast", 2,
                    c -> MechanicResult.pass());
        }), "good override addon queued");
        platform.freeze();
        check("good applied".equals(ExtensionHooks.descriptionOrNull("tooltip.bad")),
                "rejected addon override not committed; accepted addon override applied");
        check("goodoverride:textures/entity/lumen_weaver_custom.png".equals(ExtensionHooks.texture(
                TextureTarget.ENTITY, "genecore:textures/entity/lumen_weaver.png", "fallback")),
                "accepted addon texture override committed");
        AddonInfo bad = GeneCoreApi.content().addon("badoverride").orElseThrow();
        check(bad.status() == AddonInfo.Status.REJECTED, "invalid override rejects addon");
        check(hasDiag("badoverride", "INVALID_TEXTURE_OVERRIDE"), "invalid texture override diagnostic");
        AddonInfo good = GeneCoreApi.content().addon("goodoverride").orElseThrow();
        check(good.status() == AddonInfo.Status.LOADED, "good override addon loaded");
        check(good.contentCounts().getOrDefault("texture_override", 0) == 1, "texture_override count");
        check(good.contentCounts().getOrDefault("description_override", 0) == 1, "description_override count");
        check(good.contentCounts().getOrDefault("mechanic_hook", 0) == 1, "mechanic_hook count");
        check(!bad.contentCounts().containsKey("description_override"), "rejected addon has no override counts");

        // Late registration after freeze is rejected by session close.
        boolean late = GeneCoreApi.registerAddon(descriptor("lateoverride"), ctx -> {
        });
        check(!late, "late addon rejected after freeze");
    }

    /** PASS/REPLACE/CANCEL/replacesDefault, ordering, exception isolation. */
    private static void mechanicPipelineSemantics() {
        ExtensionPlatform platform = reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        List<String> order = new ArrayList<>();
        ext.mechanic(MechanicPoint.EMBRYO_PREVIEW, "test:low", 1,
                c -> {
                    order.add("low");
                    return MechanicResult.pass();
                });
        ext.mechanic(MechanicPoint.EMBRYO_PREVIEW, "test:throws", 5,
                c -> {
                    order.add("throws");
                    throw new IllegalStateException("hook boom");
                });
        ext.mechanic(MechanicPoint.EMBRYO_PREVIEW, "test:high", 10,
                c -> {
                    order.add("high");
                    c.put("marked", true);
                    return MechanicResult.pass();
                });
        var outcome = ExtensionHooks.mechanic(MechanicPoint.EMBRYO_PREVIEW, "target", Map.of("base", 1), "base");
        check(order.equals(List.of("high", "throws", "low")), "hooks run priority descending");
        check(outcome.passed() && "base".equals(outcome.value()), "PASS keeps base value");
        check(ExtensionHooks.mechanicHookErrors() == 1, "hook exception isolated and counted");

        reset();
        ext = GeneCoreApi.extensions();
        ext.mechanic(MechanicPoint.MUTATION_RESULT, "test:owner", 3,
                c -> {
                    c.setValue("owned");
                    return MechanicResult.pass();
                }, true);
        ext.mechanic(MechanicPoint.MUTATION_RESULT, "test:ignored", 1,
                c -> {
                    throw new AssertionError("lower hook must not run after replacesDefault PASS");
                });
        var owned = ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "target", Map.of(), "base");
        check(owned.replaced() && "owned".equals(owned.value()), "replacesDefault PASS uses context value");
        check(ExtensionHooks.mechanicHookErrors() == 0, "skipped lower hook not invoked");

        reset();
        ext = GeneCoreApi.extensions();
        ext.mechanic(MechanicPoint.SAMPLE_EXTRACTION, "test:cancel", 5, c -> MechanicResult.cancel());
        var cancelled = ExtensionHooks.mechanic(MechanicPoint.SAMPLE_EXTRACTION, "target", Map.of(), "base");
        check(cancelled.cancelled(), "CANCEL decision propagated");
        check(!ExtensionHooks.booleanMechanic(MechanicPoint.SAMPLE_EXTRACTION, "target", Map.of(), true, false),
                "booleanMechanic uses onCancel value");
        check(ExtensionHooks.intMechanic(MechanicPoint.SAMPLE_EXTRACTION, "target", Map.of(), 7, -1) == -1,
                "intMechanic uses onCancel value");
    }

    /** Each core mechanic point actually consults the override bus. */
    private static void coreMechanicIntegration() {
        ExtensionPlatform platform = reset();
        ExtensionHooksOverride.clear();
        ExtensionOverrides ext = GeneCoreApi.extensions();

        // GENE_COMPATIBILITY
        Gene glow = GeneCatalog.get("glow");
        check(glow != null && glow.isCompatibleWith("minecraft:chicken"), "baseline glow compatible");
        ext.mechanic(MechanicPoint.GENE_COMPATIBILITY, "test:compat", 5, ctx -> MechanicResult.replace(false));
        check(!glow.isCompatibleWith("minecraft:chicken"), "GENE_COMPATIBILITY hook can block species");
        reset();
        ext = GeneCoreApi.extensions();
        ext.mechanic(MechanicPoint.GENE_COMPATIBILITY, "test:compat-cancel", 5, ctx -> MechanicResult.cancel());
        check(!glow.isCompatibleWith("minecraft:chicken"), "GENE_COMPATIBILITY cancel uses false fallback");
        reset();
        ext = GeneCoreApi.extensions();
        ext.mechanic(MechanicPoint.GENE_COMPATIBILITY, "test:compat-pass", 5, ctx -> {
            check("genecore:glow".equals(ctx.data().get("gene")), "compat hook sees gene id");
            check("minecraft:chicken".equals(ctx.data().get("species")), "compat hook sees species id");
            return MechanicResult.pass();
        });
        check(glow.isCompatibleWith("minecraft:chicken"), "GENE_COMPATIBILITY pass keeps default");

        // GENE_CONFLICT
        reset();
        ext = GeneCoreApi.extensions();
        GeneCompatibility baseRelation = GeneCompatibilityRules.relation("glow", "crystal");
        ext.mechanic(MechanicPoint.GENE_CONFLICT, "test:conflict", 5,
                ctx -> MechanicResult.replace(GeneCompatibility.CONFLICT));
        check(GeneCompatibilityRules.relation("glow", "crystal") == GeneCompatibility.CONFLICT,
                "GENE_CONFLICT hook can force conflict");
        check(GeneCompatibilityRules.isConflict("glow", "crystal"), "isConflict uses hooked relation");
        reset();
        ext = GeneCoreApi.extensions();
        ext.mechanic(MechanicPoint.GENE_CONFLICT, "test:conflict-cancel", 5, ctx -> MechanicResult.cancel());
        check(GeneCompatibilityRules.relation("glow", "crystal") == GeneCompatibility.NEUTRAL,
                "GENE_CONFLICT cancel falls back neutral");

        // MUTATION_RESULT
        reset();
        ext = GeneCoreApi.extensions();
        MutationRiskEngine.Result mutation = MutationRiskEngine.resolve("minecraft:chicken", List.of(), "mutagen",
                0.0, 0);
        check(mutation.mutated(), "baseline mutation roll mutates");
        ext.mechanic(MechanicPoint.MUTATION_RESULT, "test:mutation", 5,
                ctx -> MechanicResult.replace(new MutationRiskEngine.Result(List.of("glow"), 0.25, false, "",
                        "custom")));
        MutationRiskEngine.Result replaced = MutationRiskEngine.resolve("minecraft:chicken", List.of(), "mutagen",
                0.0, 0);
        check(!replaced.mutated() && replaced.genes().equals(List.of("glow")) && "custom".equals(replaced.source()),
                "MUTATION_RESULT hook replaces result");
        reset();
        ext = GeneCoreApi.extensions();
        ext.mechanic(MechanicPoint.MUTATION_RESULT, "test:mutation-cancel", 5, ctx -> MechanicResult.cancel());
        MutationRiskEngine.Result cancelled = MutationRiskEngine.resolve("minecraft:chicken", List.of("glow"),
                "mutagen", 0.0, 0);
        check(!cancelled.mutated() && cancelled.genes().equals(List.of("glow")),
                "MUTATION_RESULT cancel returns no-mutation result");

        // SAMPLE_EXTRACTION
        reset();
        ext = GeneCoreApi.extensions();
        List<String> extra = SampleExtractionLogic.extraGeneIds("minecraft:chicken", List.of("glow"), List.of());
        check(extra.contains("glow"), "baseline sample extra genes include stored glow");
        ext.mechanic(MechanicPoint.SAMPLE_EXTRACTION, "test:sample", 5,
                ctx -> MechanicResult.replace(List.of("crystal")));
        check(SampleExtractionLogic.extraGeneIds("minecraft:chicken", List.of("glow"), List.of())
                .equals(List.of("crystal")), "SAMPLE_EXTRACTION hook replaces extra genes");
        Set<String> guaranteed = SampleExtractionLogic.guaranteedGeneIds("minecraft:chicken", List.of("glow"));
        check(guaranteed.equals(Set.of("crystal")), "SAMPLE_EXTRACTION hook replaces guaranteed genes");
        reset();
        ext = GeneCoreApi.extensions();
        ext.mechanic(MechanicPoint.SAMPLE_EXTRACTION, "test:sample-cancel", 5, ctx -> MechanicResult.cancel());
        check(SampleExtractionLogic.extraGeneIds("minecraft:chicken", List.of("glow"), List.of()).isEmpty(),
                "SAMPLE_EXTRACTION cancel empties extra genes");
        check(SampleExtractionLogic.guaranteedGeneIds("minecraft:chicken", List.of("glow")).isEmpty(),
                "SAMPLE_EXTRACTION cancel empties guaranteed genes");

        // GENE_EXPRESSION
        reset();
        ext = GeneCoreApi.extensions();
        ExpressionInput input = ExpressionInput.of("minecraft:chicken",
                new Genome(List.of(new GeneAllele("glow", true))), "adult", 1.0F);
        ExpressionResult expression = ExpressionService.evaluate(input);
        check(expression.hasGene("glow"), "baseline expression activates glow");
        ext.replaceMechanic(MechanicPoint.GENE_EXPRESSION, "test:expression", 5, ctx -> {
            ExpressionResult base = (ExpressionResult) ctx.value();
            ctx.setValue(new ExpressionResult(base.schemaVersion(), base.evaluationId(), base.expressionVersion(),
                    base.inputFingerprint(), Set.of("crystal"), base.abilities(), base.appearance(),
                    base.productionCapabilities(), base.environmentNeeds(), base.metabolism(), base.proteins(),
                    base.suppressedGenes()));
            return MechanicResult.pass();
        });
        ExpressionResult expressionReplaced = ExpressionService.evaluate(input);
        check(expressionReplaced.activeGenes().equals(Set.of("crystal")),
                "GENE_EXPRESSION replacing hook changes active genes");
        reset();
        ext = GeneCoreApi.extensions();
        ext.mechanic(MechanicPoint.GENE_EXPRESSION, "test:expression-cancel", 5, ctx -> MechanicResult.cancel());
        check(ExpressionService.evaluate(input).activeGenes().isEmpty(),
                "GENE_EXPRESSION cancel returns empty active set");

        // EMBRYO_PREVIEW
        reset();
        ext = GeneCoreApi.extensions();
        EmbryoEditorPreview.Result preview = EmbryoEditorPreview.compute("minecraft:chicken",
                List.of("glow"), List.of("crystal"));
        check(preview.species().equals("minecraft:chicken"), "baseline embryo preview computes");
        EmbryoEditorPreview.Result forced = new EmbryoEditorPreview.Result(EmbryoEditorPreview.Status.CONFLICT,
                "minecraft:chicken", List.of("glow"), List.of("crystal"), preview.genes(), preview.activeGenes(),
                preview.functions(), "", null);
        ext.mechanic(MechanicPoint.EMBRYO_PREVIEW, "test:preview", 5, ctx -> MechanicResult.replace(forced));
        check(EmbryoEditorPreview.compute("minecraft:chicken", List.of("glow"), List.of("crystal"))
                .status() == EmbryoEditorPreview.Status.CONFLICT, "EMBRYO_PREVIEW hook replaces preview result");
        reset();
        ext = GeneCoreApi.extensions();
        ext.mechanic(MechanicPoint.EMBRYO_PREVIEW, "test:preview-cancel", 5, ctx -> MechanicResult.cancel());
        check(EmbryoEditorPreview.compute("minecraft:chicken", List.of("glow"), List.of("crystal")).status()
                == preview.status(), "EMBRYO_PREVIEW cancel keeps core result");

        // MACHINE_PROCESSING / MACHINE_ENERGY via pure intMechanic
        reset();
        ext = GeneCoreApi.extensions();
        ext.mechanic(MechanicPoint.MACHINE_PROCESSING, "test:time", 5, ctx -> MechanicResult.replace(42));
        ext.mechanic(MechanicPoint.MACHINE_ENERGY, "test:energy", 5, ctx -> MechanicResult.replace(1234));
        check(ExtensionHooks.intMechanic(MechanicPoint.MACHINE_PROCESSING, "genecore:pcr_cycler", Map.of(), 200,
                200) == 42, "MACHINE_PROCESSING hook returns custom time");
        check(ExtensionHooks.intMechanic(MechanicPoint.MACHINE_ENERGY, "genecore:pcr_cycler", Map.of(), 5000,
                5000) == 1234, "MACHINE_ENERGY hook returns custom energy");
        reset();
    }

    private static final class ExtensionHooksOverride {
        private static void clear() {
            // resetForTesting already clears the override registry.
        }
    }

    /** Runtime description replacement through TextOverrides, including placeholders and nesting. */
    private static void textOverridesRuntime() {
        ExtensionPlatform platform = reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        Component baseComponent = Component.translatable("tooltip.genecore.test", "world");
        check(TextOverrides.resolve(baseComponent) instanceof Component resolvedBase
                && resolvedBase.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                && "tooltip.genecore.test".equals(t.getKey()),
                "unoverridden component keeps its translatable contents");
        ext.description("tooltip.genecore.test", "Hello %s!", 5);
        check("Hello world!".equals(TextOverrides.component("tooltip.genecore.test", "world").getString()),
                "description override formats placeholders");
        check("Hello world!".equals(TextOverrides.resolve(baseComponent).getString()),
                "resolve rewrites existing translatable component");
        Component nested = Component.translatable("tooltip.genecore.test", "world")
                .append(Component.literal(" / "));
        ext.description("tooltip.genecore.extra", "EXTRA", 1);
        Component tree = Component.literal("").append(nested).append(Component.translatable("tooltip.genecore.extra"));
        String treeText = TextOverrides.resolve(tree).getString();
        check(treeText.contains("Hello world!") && treeText.contains("EXTRA"),
                "nested siblings are recursively overridden");
        Component plainSiblings = Component.literal("A").append(Component.literal("B"));
        check("AB".equals(TextOverrides.resolve(plainSiblings).getString()),
                "non-translatable sibling tree preserves exact text without duplication");
        List<Component> lines = new ArrayList<>(List.of(Component.literal("first"),
                Component.translatable("tooltip.genecore.test", "world")));
        TextOverrides.resolveAll(lines);
        check("Hello world!".equals(lines.get(1).getString()), "resolveAll rewrites tooltip lines in place");
        check(TextOverrides.resolve(Component.translatable("tooltip.genecore.missing")) != null,
                "missing key still returns a component");
        platform.freeze();
    }

    /** Static wiring and API compatibility checks. */
    private static void wiringAndContractChecks() {
        String clientSetup = read("src/main/java/com/genecore/client/ClientSetup.java");
        check(clientSetup.contains("NeoForge.EVENT_BUS.addListener(ClientSetup::onItemTooltip)"),
                "ClientSetup registers ItemTooltipEvent listener");
        check(clientSetup.contains("TextOverrides.resolveAll(event.getToolTip())"),
                "tooltip listener resolves description overrides");
        String machine = read("src/main/java/com/genecore/machine/AbstractMachineBlockEntity.java");
        check(machine.contains("MechanicPoint.MACHINE_PROCESSING") && machine.contains("MechanicPoint.MACHINE_ENERGY"),
                "machine timing and energy use mechanic hooks");
        check(machine.contains("TextOverrides.component(this.layout.titleKey())"), "machine display name is override-aware");
        String layout = read("src/main/java/com/genecore/machine/MachineLayout.java");
        check(layout.contains("ExtensionHooks.texture(") && layout.contains("TextureTarget.GUI"),
                "MachineLayout GUI texture resolves override");
        String preview = read("src/main/java/com/genecore/genecore/EmbryoEditorPreview.java");
        check(preview.contains("MechanicPoint.EMBRYO_PREVIEW"), "embryo preview uses hook point");
        String mutation = read("src/main/java/com/genecore/genecore/MutationRiskEngine.java");
        check(mutation.contains("MechanicPoint.MUTATION_RESULT"), "mutation engine uses hook point");
        String extraction = read("src/main/java/com/genecore/genecore/SampleExtractionLogic.java");
        check(extraction.contains("MechanicPoint.SAMPLE_EXTRACTION"), "sample extraction uses hook point");
        String expression = read("src/main/java/com/genecore/foundation/expression/ExpressionService.java");
        check(expression.contains("MechanicPoint.GENE_EXPRESSION"), "expression service uses hook point");
        String compat = read("src/main/java/com/genecore/compat/GeneCompatibilityRules.java");
        check(compat.contains("MechanicPoint.GENE_CONFLICT"), "compatibility rules use hook point");
        String gene = read("src/main/java/com/genecore/genecore/Gene.java");
        check(gene.contains("MechanicPoint.GENE_COMPATIBILITY"), "gene compatibility uses hook point");
        String tutorial = read("src/main/java/com/genecore/client/TutorialBookScreen.java");
        check(tutorial.contains("TextOverrides.component("), "guide screen uses TextOverrides");
        String embryo = read("src/main/java/com/genecore/client/EmbryoEditorScreen.java");
        check(embryo.contains("TextOverrides.component("), "embryo editor uses TextOverrides");
        String sheepFur = read("src/main/java/com/genecore/client/renderer/MutantSheepFurLayer.java");
        check(sheepFur.contains("TextureOverrides.entity("), "sheep fur layer uses entity texture override");
        String geneAccessory = read("src/main/java/com/genecore/client/GeneAccessoryLayer.java");
        check(geneAccessory.contains("TextureOverrides.overlay("), "accessory layer uses overlay texture override");
        String geneOverlay = read("src/main/java/com/genecore/client/GeneOverlayLayer.java");
        check(geneOverlay.contains("TextureOverrides.overlay("), "overlay layer uses overlay texture override");
        String horse = read("src/main/java/com/genecore/client/renderer/GeneHorseRenderer.java");
        check(horse.contains("TextureOverrides.entity("), "horse renderer uses entity texture override");
        String villager = read("src/main/java/com/genecore/client/renderer/GeneVillagerRenderer.java");
        check(villager.contains("TextureOverrides.entity(super.getTextureLocation(entity))"),
                "villager renderer uses entity texture override");
        String cowModel = read("src/main/java/com/genecore/client/model/MutantCowModel.java");
        check(cowModel.contains("TextureOverrides.overlay(PARTS_TEXTURE)")
                && cowModel.contains("TextureOverrides.overlay(GLOW_TEXTURE)"),
                "mutant cow model textures resolve runtime overrides");
        String egg = read("src/main/java/com/genecore/genecore/EmbryoEditorPreview.java");
        check(egg.contains("computeDefault("), "embryo preview splits default computation from hook dispatch");

        // Stage 22 negative naming contract for the original additive registration surface.
        List<String> forbidden = List.of("remove", "replace", "unregister", "disable", "delete", "override");
        for (Class<?> type : List.of(AddonContext.class, GeneCoreApi.class)) {
            for (Method method : type.getDeclaredMethods()) {
                if (method.isSynthetic() || method.isBridge()) {
                    continue;
                }
                String lower = method.getName().toLowerCase(java.util.Locale.ROOT);
                for (String bad : forbidden) {
                    check(!lower.contains(bad), "original API keeps additive naming: " + type.getSimpleName()
                            + "." + method.getName());
                }
            }
        }
        int addonMethods = AddonContext.class.getDeclaredMethods().length;
        check(addonMethods >= 16, "AddonContext still exposes full registration surface");
        check(GeneCoreApi.API_VERSION.toString().equals("1.0.0"), "API_VERSION remains backwards compatible");
        check(GeneCoreApi.HOST_VERSION.equals("1.0.0"), "HOST_VERSION unchanged");
        check(ExtensionHooks.mechanicHookErrors() >= 0 && OverrideRegistry.summary() != null,
                "extension hook diagnostics available");
    }
}
