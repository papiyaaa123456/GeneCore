package com.genecore.registry;

import com.genecore.GeneCore;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.GrowthStage;

import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, GeneCore.MODID);

    /**
     * Genetic profile of a living entity. Serialised to NBT and automatically synchronised to
     * tracking clients (used by rendering layers). Mutable updates call {@code entity.syncData(...)}.
     */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<GeneticProfile>> GENETIC_PROFILE =
            ATTACHMENT_TYPES.register("genetic_profile", () -> AttachmentType.builder(GeneticProfile::new)
                    .serialize(GeneticProfile.CODEC)
                    .sync(GeneticProfile.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    /**
     * Stage 8 synced growth stage derived from the vanilla age field. Persisted for reload safety
     * and always re-derived/overwritten on the server when an entity joins or crosses a boundary.
     */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<GrowthStage>> GROWTH_STAGE =
            ATTACHMENT_TYPES.register("growth_stage", () -> AttachmentType.builder(() -> GrowthStage.ADULT)
                    .serialize(GrowthStage.CODEC)
                    .sync(GrowthStage.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    // Research point / codex / quest player attachments were removed in v1.0 P2.
    // The tutorial book is a stateless handbook catalog (TutorialCatalog) and needs no attachment.

    private ModAttachments() {
    }
}
