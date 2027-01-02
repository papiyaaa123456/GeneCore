package com.genecore.foundation.adaptation;

import com.genecore.api.CreatureDataHandle;
import com.genecore.foundation.core.FoundationVersion;
import com.genecore.genecore.GeneticProfile;
import com.genecore.registry.ModAttachments;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * Server-safe Stage 06 data handle bridging a live {@link LivingEntity} and its existing
 * {@code genecore:genetic_profile} attachment. No client renderer/class is referenced here; the
 * handle is safe to load on a Dedicated Server and delegates synchronization to the entity's
 * existing server-authoritative attachment sync.
 */
public final class EntityCreatureDataHandle implements CreatureDataHandle {
    private final LivingEntity entity;
    private final String entityTypeId;
    private final String speciesId;

    private EntityCreatureDataHandle(LivingEntity entity) {
        this.entity = entity;
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        this.entityTypeId = key == null ? "" : key.toString();
        this.speciesId = CreatureAdaptationService.runtimeSpeciesId(this.entityTypeId);
    }

    public static EntityCreatureDataHandle of(LivingEntity entity) {
        return entity == null ? null : new EntityCreatureDataHandle(entity);
    }

    public LivingEntity entity() {
        return this.entity;
    }

    @Override
    public String instanceId() {
        return this.entity.getUUID().toString();
    }

    @Override
    public String entityTypeId() {
        return this.entityTypeId;
    }

    @Override
    public String speciesId() {
        return this.speciesId;
    }

    @Override
    public int schemaVersion() {
        GeneticProfile profile = profileOrNull();
        return profile == null ? FoundationVersion.GENETIC_PROFILE_SCHEMA : profile.schemaVersion();
    }

    private GeneticProfile profileOrNull() {
        return this.entity.hasData(ModAttachments.GENETIC_PROFILE.get())
                ? this.entity.getData(ModAttachments.GENETIC_PROFILE.get()) : null;
    }

    @Override
    public GeneticProfile profile() {
        GeneticProfile profile = profileOrNull();
        return profile == null ? new GeneticProfile() : profile;
    }

    @Override
    public void setProfile(GeneticProfile profile) {
        if (profile != null) {
            this.entity.setData(ModAttachments.GENETIC_PROFILE.get(), profile);
        }
    }

    @Override
    public boolean clientSide() {
        return this.entity.level() != null && this.entity.level().isClientSide();
    }

    @Override
    public void requestSync() {
        if (!clientSide() && this.entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            this.entity.syncData(ModAttachments.GENETIC_PROFILE.get());
        }
    }
}
