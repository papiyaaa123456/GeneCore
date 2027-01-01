package com.genecore.foundation.integrations;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.foundation.artificiallife.GenomeTemplate;
import com.genecore.foundation.core.ProductionCapability;

/**
 * Registry of optional cross-mod integrations (reserved for the future {@code GeneCore
 * Integrations} module). No third-party mod is registered in the base jar; Create is explicitly
 * not an integration target.
 */
public final class IntegrationRegistry {
    private static final IntegrationRegistry SHARED = new IntegrationRegistry();
    private final Map<String, GeneCoreIntegration> integrations = new LinkedHashMap<>();
    private final Map<String, ProductionCapability> productionLines = new LinkedHashMap<>();
    private final Map<String, GenomeTemplate> genomeTemplates = new LinkedHashMap<>();

    private final IntegrationContext context = new IntegrationContext() {
        @Override
        public boolean registerProductionLine(ProductionCapability capability) {
            return IntegrationRegistry.this.putLine(capability);
        }

        @Override
        public boolean registerGenomeTemplate(GenomeTemplate template) {
            return IntegrationRegistry.this.putTemplate(template);
        }

        @Override
        public List<ProductionCapability> productionLines() {
            return IntegrationRegistry.this.lines();
        }

        @Override
        public List<GenomeTemplate> genomeTemplates() {
            return IntegrationRegistry.this.templates();
        }
    };

    private synchronized boolean putLine(ProductionCapability capability) {
        if (capability == null || capability.id().isBlank() || this.productionLines.containsKey(capability.id())) {
            return false;
        }
        this.productionLines.put(capability.id(), capability);
        return true;
    }

    private synchronized boolean putTemplate(GenomeTemplate template) {
        if (template == null || template.id().isBlank() || !template.referencesOnlyKnownGenes()
                || this.genomeTemplates.containsKey(template.id())) {
            return false;
        }
        this.genomeTemplates.put(template.id(), template);
        return true;
    }

    private synchronized List<ProductionCapability> lines() {
        return Collections.unmodifiableList(new ArrayList<>(this.productionLines.values()));
    }

    private synchronized List<GenomeTemplate> templates() {
        return Collections.unmodifiableList(new ArrayList<>(this.genomeTemplates.values()));
    }

    public synchronized boolean register(GeneCoreIntegration integration) {
        if (integration == null || integration.modId() == null || integration.modId().isBlank()
                || this.integrations.containsKey(integration.modId())) {
            return false;
        }
        this.integrations.put(integration.modId(), integration);
        integration.onRegister(this.context);
        return true;
    }

    public synchronized Collection<GeneCoreIntegration> integrations() {
        return Collections.unmodifiableList(new ArrayList<>(this.integrations.values()));
    }

    public synchronized boolean isRegistered(String modId) {
        return modId != null && this.integrations.containsKey(modId);
    }

    public static IntegrationRegistry shared() {
        return SHARED;
    }
}
