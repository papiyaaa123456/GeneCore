package com.example.genecoreaddon;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.api.AddonContext;
import com.genecore.api.BehaviorSpec;
import com.genecore.api.ConfigSchemaSpec;
import com.genecore.api.GeneEffectContribution;
import com.genecore.api.GeneSpec;
import com.genecore.api.GeneCoreAddon;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.GuidePageSpec;
import com.genecore.api.InheritanceRuleSpec;
import com.genecore.api.MachineSpec;
import com.genecore.api.OrganSpec;
import com.genecore.api.ProcessingRecipeSpec;
import com.genecore.api.SpeciesSpec;

/**
 * Example third-party addon showing the public Extension API only (no GeneCore internals):
 * Java registrations for a gene, species, organ, behaviour, inheritance rule, machine, recipe,
 * tutorial guide chapter and config schema, plus one JSON-registered gene loaded from mod resources.
 */
public final class SimpleAddon implements GeneCoreAddon {
    public static final String NAMESPACE = "simpleaddon";

    @Override
    public void register(AddonContext context) {
        context.registerOrgan(new OrganSpec("simpleaddon:glow_sac", "organ.simpleaddon.glow_sac",
                "back", "glow_sac", "bioluminescence", Set.of("simpleaddon:glowcap"), 1));

        context.registerGene(GeneSpec.builder("simpleaddon:glow_fin", "physical")
                .sourceSpecies("simpleaddon:glowcap")
                .compatibleWith("simpleaddon:glowcap")
                .band(60, 0x7DFFA8)
                .effect("ABILITY", "addon_glow", 1.0f, "example base effect")
                .organ("simpleaddon:glow_sac", "back", "glow_sac")
                .trait("glow_fin")
                .build());

        // Additive contribution to a core gene: original core effects stay untouched.
        context.addGeneEffect(GeneEffectContribution.of("simpleaddon:glow_fin_aura", "genecore:glow",
                "ABILITY", "addon_glow_aura", 1.0f, "Simple Addon additive aura"));

        context.registerBehavior(new BehaviorSpec("simpleaddon:pulse", "behavior.simpleaddon.pulse",
                "Example species behaviour", Set.of("simpleaddon:glowcap"), Set.of("simpleaddon:glow_fin"),
                ctx -> ctx.state().merge("simpleaddon:pulse_count", 1, (a, b) -> ((Integer) a) + 1)));

        context.registerInheritanceRule(new InheritanceRuleSpec("simpleaddon:glowcap_rule",
                "inheritance.simpleaddon.glowcap_rule", Set.of("simpleaddon:glowcap"), Set.of(),
                "sexual", 0.25f, ""));

        context.registerSpecies(SpeciesSpec.builder("simpleaddon:glowcap", "simpleaddon:glowcap")
                .defaultGene("simpleaddon:glow_fin")
                .organ("simpleaddon:glow_sac")
                .behavior("simpleaddon:pulse")
                .inheritanceRule("simpleaddon:glowcap_rule")
                .growthStages("baby", "adult")
                .sampleItem("simpleaddon:glowcap_sample")
                .tag("addon_species")
                .build());

        context.registerGuideChapter(GuideChapterSpec.of("simpleaddon:core_chapter",
                "guide.simpleaddon.core.title", "simpleaddon:glow_fin", 100,
                List.of(GuidePageSpec.of("simpleaddon:glow_basics",
                        "guide.simpleaddon.glow_basics.title", "guide.simpleaddon.glow_basics.body",
                        "simpleaddon:glow_fin"))));

        context.registerMachine(new MachineSpec("simpleaddon:lumen_press", "machine.simpleaddon.lumen_press",
                "press", 10_000, 100, 0, 1, 1, "simpleaddon:core_chapter",
                Set.of("simpleaddon:press_glow_fin")));
        context.registerProcessingRecipe(new ProcessingRecipeSpec("simpleaddon:press_glow_fin",
                "simpleaddon:lumen_press", Map.of("simpleaddon:glow_fin_sample", 2),
                Map.of("simpleaddon:glow_fin_cell", 1), 100, 10, "simpleaddon:core_chapter", "pressing"));

        context.registerConfig(ConfigSchemaSpec.builder("simpleaddon:config", 2)
                .integer("threshold", 4, 1, 10, "Minimum glow-fin charge for example processing.")
                .migration(1, 2, "v1 threshold was stored zero-based; add one.", values -> {
                    Map<String, String> next = new LinkedHashMap<>(values);
                    String old = next.get("threshold");
                    if (old != null) {
                        try {
                            next.put("threshold", Integer.toString(Integer.parseInt(old) + 1));
                        } catch (NumberFormatException ignored) {
                            // leave invalid value for the normal validator to reject
                        }
                    }
                    return next;
                })
                .build());

        context.registerTag("simpleaddon:bioluminescent", Set.of("simpleaddon:glow_fin", "simpleaddon:glow_sac"));

        // Stage 38 open extension bus: staged override example (committed only if this addon loads).
        context.extensions().description("tooltip.simpleaddon.glow_fin", "Glow fin (Simple Addon override)", 10);

        // JSON registration route: one gene document read from the addon's own resources.
        String json = readResource("/data/simpleaddon/genecore/gene_spore_veil.json");
        if (!context.registerJson("gene_spore_veil.json", json)) {
            throw new IllegalStateException("example JSON gene failed validation");
        }
    }

    @Override
    public void ready(AddonContext context) {
        SimpleAddonState.readyCallCount++;
    }

    private static String readResource(String path) {
        try (InputStream stream = SimpleAddon.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalStateException("missing example resource " + path);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (java.io.IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Small observation helper used by the bundled verification main. */
    public static final class SimpleAddonState {
        public static int readyCallCount;

        private SimpleAddonState() {
        }
    }
}
