package com.genecore.extension;

import com.genecore.api.ExtensionDescriptor;
import com.genecore.api.ExtensionReplacementPolicy;
import com.genecore.api.TextureTarget;
import com.genecore.foundation.extension.ContributionRegistry;

/**
 * Test-only bridge in the extension package for deterministic structured override rollback checks.
 * It seeds a tracked entry with a blank extension id (the only descriptor id that ContributionRegistry
 * always rejects), so a subsequent structured registration for the same id must fail while preserving
 * the existing physical entry and ledger row.
 */
public final class Stage05ReviewFixTestSupport {
    private Stage05ReviewFixTestSupport() {
    }

    public static String seedBlankExtensionTexture(TextureTarget target, String key, String replacement, int priority) {
        String contributionId = "reviewfix/old-texture";
        ContributionRegistry.registerExplicit(contributionId, "", "reviewfix", "texture", "texture_override",
                target.name() + ":" + key, priority, ExtensionReplacementPolicy.ALLOW);
        OverrideRegistry.registerTrackedTexture("reviewfix", 0, target, key, replacement, priority, "",
                contributionId, true);
        return contributionId;
    }

    public static boolean attemptFailingStructuredTexture(TextureTarget target, String key, String replacement,
            int priority) {
        ExtensionDescriptor descriptor = ExtensionDescriptor.builder("", "reviewfix", "1.0.0")
                .targetSystem("texture").priority(priority).build();
        return OverrideRegistry.registerStructuredTexture(descriptor, 0, target, key, replacement, priority);
    }

    public static String seedBlankExtensionDescription(String translationKey, String text, int priority) {
        String contributionId = "reviewfix/old-description";
        ContributionRegistry.registerExplicit(contributionId, "", "reviewfix", "description",
                "description_override", translationKey, priority, ExtensionReplacementPolicy.ALLOW);
        OverrideRegistry.registerTrackedDescription("reviewfix", 0, translationKey, text, priority, "",
                contributionId, true);
        return contributionId;
    }

    public static boolean attemptFailingStructuredDescription(String translationKey, String text, int priority) {
        ExtensionDescriptor descriptor = ExtensionDescriptor.builder("", "reviewfix", "1.0.0")
                .targetSystem("description").priority(priority).build();
        return OverrideRegistry.registerStructuredDescription(descriptor, 0, translationKey, text, priority);
    }

    public static Object captureOverrideSnapshot() {
        return OverrideRegistry.snapshotState();
    }

    public static void restoreOverrideSnapshot(Object token) {
        if (token instanceof OverrideRegistry.Snapshot snapshot) {
            OverrideRegistry.restoreState(snapshot);
        }
    }
}
