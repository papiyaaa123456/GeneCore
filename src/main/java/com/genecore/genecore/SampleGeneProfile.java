package com.genecore.genecore;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java rules for the gene list stored on a sampled tissue stack.
 *
 * <p>A sample always starts from the species' natural gene catalog and then adds every gene
 * actually carried by the sampled individual's synced {@link GeneticProfile}. Natural genes stay
 * first in catalog order; profile-only genes (mutations, engineered edits, inherited foreign genes)
 * are appended in profile order and de-duplicated. Unknown or blank ids are ignored so old or
 * malformed data can never leak into a sample.</p>
 */
public final class SampleGeneProfile {
    private SampleGeneProfile() {
    }

    /**
     * Captures the complete carried gene list for a sampled creature.
     *
     * @param speciesId target entity type id such as {@code minecraft:chicken}
     * @param profileGeneIds all gene ids from the target's genetic profile (may be null/empty)
     * @return immutable, de-duplicated gene list: natural genes first, then extra profile genes
     */
    public static List<String> capture(String speciesId, Collection<String> profileGeneIds) {
        Set<String> captured = new LinkedHashSet<>();
        if (speciesId != null && !speciesId.isBlank()) {
            for (Gene gene : GeneCatalog.naturalGenesOf(speciesId)) {
                captured.add(gene.id());
            }
        }
        if (profileGeneIds != null) {
            for (String raw : profileGeneIds) {
                Gene gene = GeneCatalog.get(raw);
                if (gene != null) {
                    captured.add(gene.id());
                }
            }
        }
        return List.copyOf(captured);
    }
}
