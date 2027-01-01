package com.genecore.api;

import java.util.Locale;
import java.util.Set;

public record InheritanceRuleSpec(String id, String displayNameKey, Set<String> speciesIds, Set<String> geneIds, String breedingMode, float chanceDelta, String requiredGuideChapterId) {
    public InheritanceRuleSpec {
        id = id == null ? "" : id.trim();
        displayNameKey = displayNameKey == null || ((String)displayNameKey).isBlank() ? "inheritance." + id.replace(':', '.') : ((String)displayNameKey).trim();
        speciesIds = speciesIds == null ? Set.of() : Set.copyOf(speciesIds);
        geneIds = geneIds == null ? Set.of() : Set.copyOf(geneIds);
        breedingMode = breedingMode == null || breedingMode.isBlank() ? "default" : breedingMode.trim().toLowerCase(Locale.ROOT);
        requiredGuideChapterId = requiredGuideChapterId == null ? "" : requiredGuideChapterId.trim();
    }
}

