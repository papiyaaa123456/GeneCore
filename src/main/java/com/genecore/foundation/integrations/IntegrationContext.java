package com.genecore.foundation.integrations;

import java.util.List;

import com.genecore.foundation.artificiallife.GenomeTemplate;
import com.genecore.foundation.core.ProductionCapability;

/**
 * Capabilities the core exposes to optional integration modules. An integration receives this
 * context while registering and may add production lines or genome templates; it cannot remove or
 * mutate the fixed gene library.
 */
public interface IntegrationContext {
    /** Adds an additional production line (bio-industry style add-ons). */
    boolean registerProductionLine(ProductionCapability capability);

    /** Adds a synthetic genome template (artificial-life style add-ons). */
    boolean registerGenomeTemplate(GenomeTemplate template);

    List<ProductionCapability> productionLines();

    List<GenomeTemplate> genomeTemplates();
}
