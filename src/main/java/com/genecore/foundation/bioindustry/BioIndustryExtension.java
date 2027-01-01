package com.genecore.foundation.bioindustry;

/**
 * Extension point reserved for the future {@code GeneCore: Bio-Industry} add-on module. An
 * extension registers additional production lines (bio-industrial machines, catalysts, enzymes)
 * without modifying the core genecore jar.
 */
public interface BioIndustryExtension {
    String id();

    void register(BioIndustryRegistry registry);
}
