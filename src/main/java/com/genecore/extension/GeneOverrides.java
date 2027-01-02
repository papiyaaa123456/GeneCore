package com.genecore.extension;

import com.genecore.api.ExtensionDescriptor;
import com.genecore.api.ExtensionReplacementPolicy;
import com.genecore.api.GenePatch;
import com.genecore.api.GeneSpec;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;

/** Stage 03/04 validation and ledger-bound application helpers for gene overrides. */
public final class GeneOverrides {
    private GeneOverrides() {
    }

    private static boolean eligible(ExtensionDescriptor descriptor, boolean destructive) {
        if (descriptor == null) {
            return false;
        }
        if (!ExtensionRegistry.isRegistered(descriptor.extensionId())
                && !ExtensionRegistry.register(descriptor)) {
            return false;
        }
        if (!ExtensionRegistry.isActive(descriptor.extensionId())) {
            return false;
        }
        if (destructive && descriptor.replacementPolicy() == ExtensionReplacementPolicy.ADDITIVE_ONLY) {
            return false;
        }
        String owner = descriptor.ownerModId();
        return !owner.isBlank() && !owner.equals("genecore") && !owner.equals("minecraft");
    }

    static boolean applyReplaceExternal(ExtensionDescriptor descriptor, GeneSpec replacement) {
        if (replacement == null || replacement.id().isBlank() || !eligible(descriptor, true)) {
            return false;
        }
        String id = GeneDefinition.normalize(replacement.id());
        if (id.isEmpty()) {
            return false;
        }
        GeneDefinition definition = ExtensionPlatform.toGeneDefinition(replacement);
        String contributionId = ContributionRegistry.register(descriptor, "gene", "gene_replace", id,
                descriptor.priority());
        boolean ok = GeneRegistry.replaceDefinition(id, definition, descriptor.ownerModId(), true,
                descriptor.extensionId(), contributionId, descriptor.priority());
        if (!ok) {
            ContributionRegistry.uninstallContribution(contributionId);
            return false;
        }
        ExtensionRegistry.markActive(descriptor.extensionId());
        return true;
    }

    static boolean applyPatchExternal(ExtensionDescriptor descriptor, GenePatch patch) {
        if (patch == null || patch.geneId().isBlank() || !eligible(descriptor, true)) {
            return false;
        }
        String id = GeneDefinition.normalize(patch.geneId());
        String contributionId = ContributionRegistry.register(descriptor, "gene", "gene_patch", id,
                descriptor.priority());
        boolean ok = GeneRegistry.patchDefinition(patch.geneId(), patch, descriptor.ownerModId(), true,
                descriptor.extensionId(), contributionId, descriptor.priority());
        if (!ok) {
            ContributionRegistry.uninstallContribution(contributionId);
            return false;
        }
        ExtensionRegistry.markActive(descriptor.extensionId());
        return true;
    }

    static boolean applyDisableExternal(ExtensionDescriptor descriptor, String geneId) {
        if (geneId == null || geneId.isBlank() || !eligible(descriptor, true)) {
            return false;
        }
        String id = GeneDefinition.normalize(geneId);
        String contributionId = ContributionRegistry.register(descriptor, "gene", "gene_disable", id,
                descriptor.priority());
        boolean ok = GeneRegistry.disableGene(geneId, descriptor.ownerModId(), descriptor.extensionId(),
                contributionId, descriptor.priority());
        if (!ok) {
            ContributionRegistry.uninstallContribution(contributionId);
            return false;
        }
        ExtensionRegistry.markActive(descriptor.extensionId());
        return true;
    }
}
