package com.genecore.foundation.integrations;

/**
 * Cross-mod integration entry point. A mod that wants to integrate with GeneCore implements this
 * interface and registers it with {@link IntegrationRegistry} on mod construction; the registry
 * passes a fresh {@link IntegrationContext} the integration can use immediately.
 */
public interface GeneCoreIntegration {
    /** Unique integration id, usually the integrating mod id (e.g. {@code some_mod}). */
    String modId();

    void onRegister(IntegrationContext context);
}
