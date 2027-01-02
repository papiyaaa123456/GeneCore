package com.genecore.extension;

import com.genecore.api.ExtensionDescriptor;
import com.genecore.api.ExtensionReplacementPolicy;
import com.genecore.api.GenePatch;
import com.genecore.api.GeneSpec;
import com.genecore.foundation.extension.ExtensionRegistry;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;

/** Stage 03: validation and application helpers for gene override/patch/disable extensions. */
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
        boolean ok = GeneRegistry.replaceDefinition(id, definition, descriptor.ownerModId(), true);
        if (ok) {
            ExtensionRegistry.markActive(descriptor.extensionId());
        }
        return ok;
    }

    static boolean applyPatchExternal(ExtensionDescriptor descriptor, GenePatch patch) {
        if (patch == null || patch.geneId().isBlank() || !eligible(descriptor, true)) {
            return false;
        }
        boolean ok = GeneRegistry.patchDefinition(patch.geneId(), patch, descriptor.ownerModId(), true);
        if (ok) {
            ExtensionRegistry.markActive(descriptor.extensionId());
        }
        return ok;
    }

    static boolean applyDisableExternal(ExtensionDescriptor descriptor, String geneId) {
        if (geneId == null || geneId.isBlank() || !eligible(descriptor, true)) {
            return false;
        }
        boolean ok = GeneRegistry.disableGene(geneId, descriptor.ownerModId());
        if (ok) {
            ExtensionRegistry.markActive(descriptor.extensionId());
        }
        return ok;
    }
}
