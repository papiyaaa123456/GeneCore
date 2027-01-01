package com.example.templateaddon;

import com.genecore.api.AddonContext;
import com.genecore.api.AddonDescriptor;
import com.genecore.api.GeneCoreAddon;
import com.genecore.api.GeneCoreApi;
import com.genecore.api.GeneSpec;
import com.genecore.api.OrganSpec;
import com.genecore.api.SpeciesSpec;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Minimal GeneCore addon template (API 1.0.0).
 *
 * <p>Copy this package and the JSON resource into your own NeoForge mod. It registers one Java gene,
 * one organ, one species and one JSON gene through the public Extension API only.</p>
 */
public final class TemplateAddon implements GeneCoreAddon {
    public static final String ADDON_ID = "templateaddon";

    public static void bootstrap() {
        AddonDescriptor descriptor = AddonDescriptor.builder(ADDON_ID, "1.0.0")
                .name("Template Addon")
                .authors("Your Name")
                .description("Template GeneCore addon")
                .apiRange("1.0.0", "1.9.9")
                .dependsOn("genecore", "1.0.0")
                .build();
        boolean accepted = GeneCoreApi.registerAddon(descriptor, new TemplateAddon());
        if (!accepted) {
            // In a real mod, log GeneCoreApi.diagnostics() for the reason (frozen/duplicate/invalid id).
        }
    }

    @Override
    public void register(AddonContext ctx) {
        ctx.registerOrgan(new OrganSpec(
                "templateaddon:example_gland",
                "organ.templateaddon.example_gland",
                "body",
                "example_gland",
                "template_function",
                Set.of("templateaddon:example_species"),
                1));

        ctx.registerGene(GeneSpec.builder("templateaddon:example_gene", "physical")
                .sourceSpecies("templateaddon:example_species")
                .band(40, 0x44AAFF)
                .compatibleWith("templateaddon:example_species")
                .effect("ABILITY", "template_ability", 1.0f, "template effect")
                .build());

        ctx.registerSpecies(SpeciesSpec.builder("templateaddon:example_species", "templateaddon:example_species")
                .displayNameKey("species.templateaddon.example_species")
                .defaultGene("templateaddon:example_gene")
                .organ("templateaddon:example_gland")
                .growthStages("baby", "adult")
                .build());

        // Optional JSON route: data/templateaddon/genecore/example_gene.json
        try (InputStream in = TemplateAddon.class.getResourceAsStream(
                "/data/templateaddon/genecore/example_gene.json")) {
            if (in != null) {
                String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                ctx.registerJson("example_gene.json", json);
            }
        } catch (IOException ex) {
            ctx.report(com.genecore.api.Diagnostic.warn("TEMPLATE_RESOURCE_ERROR", ADDON_ID, ex.getMessage()));
        }
    }

    @Override
    public void ready(AddonContext ctx) {
        // Called once after all addons have registered and content has been validated/committed.
    }
}
