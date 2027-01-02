package com.genecore.api;

import com.genecore.genecore.GeneticProfile;

/**
 * Stage 06 data access boundary passed to {@link CreatureAdapter}. Implementations bridge the live
 * entity attachment / server-authoritative sync in Minecraft; pure-Java tests and hosted animals
 * can supply their own in-memory handle.
 */
public interface CreatureDataHandle {
    String instanceId();

    String entityTypeId();

    String speciesId();

    int schemaVersion();

    GeneticProfile profile();

    void setProfile(GeneticProfile profile);

    boolean clientSide();

    /** Requests server-authoritative profile synchronization to clients. */
    void requestSync();
}
