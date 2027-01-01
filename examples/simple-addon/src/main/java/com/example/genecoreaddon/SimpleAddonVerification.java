package com.example.genecoreaddon;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.api.AddonDescriptor;
import com.genecore.api.AddonInfo;
import com.genecore.api.ContentType;
import com.genecore.api.GeneCoreApi;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.foundation.gene.GeneRegistry;

/** Standalone verification entry point for the example addon (no Minecraft launch). */
public final class SimpleAddonVerification {
    private static int checks;
    private static final List<String> failures = new ArrayList<>();

    private SimpleAddonVerification() {
    }

    public static void main(String[] args) {
        ExtensionPlatform extensionPlatform = ExtensionPlatform.getInstance();
        extensionPlatform.resetForTesting();
        extensionPlatform.bootstrapCore();
        SimpleAddon.SimpleAddonState.readyCallCount = 0;
        AddonDescriptor descriptor = AddonDescriptor.builder("simpleaddon", "1.0.0")
                .name("Simple Addon")
                .authors("Example Author")
                .description("Reference GeneCore extension addon")
                .dependsOn("genecore", "1.0.0")
                .build();
        check(GeneCoreApi.registerAddon(descriptor, new SimpleAddon()), "example addon registered");
        extensionPlatform.freeze();
        check(GeneCoreApi.isFrozen(), "platform frozen");
        check(GeneRegistry.exists("simpleaddon:glow_fin"), "Java gene registered");
        check(GeneRegistry.exists("simpleaddon:spore_veil"), "JSON gene registered");
        check(GeneRegistry.exists("glow"), "core glow still exists");
        check(GeneRegistry.get("glow").effects().stream().anyMatch(e -> e.target().equals("addon_glow_aura")),
                "contribution appended to core gene");
        check(ExtensionPlatform.isSpeciesSupported("simpleaddon:glowcap"), "example species supported");
        check(SimpleAddon.SimpleAddonState.readyCallCount == 1, "ready called once");
        check(GeneCoreApi.content().originOf(ContentType.GENE, "simpleaddon:glow_fin")
                .map(o -> o.id().equals("simpleaddon")).orElse(false), "origin tracked");
        check(GeneCoreApi.content().originOf(ContentType.GENE, "genecore:glow")
                .map(o -> o.core()).orElse(false), "core origin tracked");
        check(GeneCoreApi.content().count(ContentType.MACHINE) == 1, "one machine registered");
        check(GeneCoreApi.content().count(ContentType.GUIDE_CHAPTER) == 1, "one guide chapter registered");
        AddonInfo info = GeneCoreApi.content().addon("simpleaddon").orElseThrow();
        check(info.status() == AddonInfo.Status.LOADED, "addon status loaded");
        check(info.contentCounts().getOrDefault("description_override", 0) == 1,
                "example description override counted");
        check(GeneCoreApi.extensions() != null, "open extension bus available");
        Map<String, Object> state = new LinkedHashMap<>();
        int executed = extensionPlatform.runBehaviors("simpleaddon:glowcap",
                java.util.Set.of("simpleaddon:glow_fin"), 1L, state);
        check(executed == 1, "example behavior executed");
        check(GeneCoreApi.diagnostics().stream().noneMatch(d -> d.isError()), "no errors");
        System.out.println("SimpleAddon verification: " + checks + " checks, " + failures.size() + " failures");
        for (com.genecore.api.Diagnostic diagnostic : GeneCoreApi.diagnostics()) {
            System.out.println("  DIAG " + diagnostic);
        }
        for (String failure : failures) {
            System.out.println("  FAIL: " + failure);
        }
        if (!failures.isEmpty()) {
            System.exit(1);
        }
    }

    private static void check(boolean condition, String name) {
        checks++;
        if (!condition) {
            failures.add(name);
        }
    }
}
