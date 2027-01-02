package com.genecore.machine;

import com.genecore.foundation.animal.GrowthStageId;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

/** Small client/server shared helpers for the machine animal overview (synced as registry ids). */
public final class AnimalSummaries {
    public static final int STAGE_JUVENILE = 0;
    public static final int STAGE_ADOLESCENT = 1;
    public static final int STAGE_ADULT = 2;

    private AnimalSummaries() {
    }

    /** Raw registry id of an entity type, safe to send through ContainerData; -1 when unknown. */
    public static int typeId(String speciesId) {
        ResourceLocation key = ResourceLocation.tryParse(speciesId == null ? "" : speciesId);
        if (key == null) {
            return -1;
        }
        return BuiltInRegistries.ENTITY_TYPE.getOptional(key)
                .map(type -> BuiltInRegistries.ENTITY_TYPE.getId(type)).orElse(-1);
    }

    public static int stageOrdinal(String growthStage) {
        return switch (GrowthStageId.normalize(growthStage)) {
            case GrowthStageId.JUVENILE -> STAGE_JUVENILE;
            case GrowthStageId.ADOLESCENT -> STAGE_ADOLESCENT;
            default -> STAGE_ADULT;
        };
    }

    public static Component stageName(int ordinal) {
        return switch (ordinal) {
            case STAGE_JUVENILE -> Component.translatable("growth.genecore.stage.juvenile");
            case STAGE_ADOLESCENT -> Component.translatable("growth.genecore.stage.adolescent");
            default -> Component.translatable("growth.genecore.stage.adult");
        };
    }

    public static Component speciesName(int typeId) {
        if (typeId < 0) {
            return Component.empty();
        }
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.byId(typeId);
        return type == null ? Component.empty() : type.getDescription();
    }

    /** "Species（Stage）" line, or "No creature" when empty. */
    public static Component speciesStageLine(int typeId, int stageOrdinal) {
        if (typeId < 0) {
            return Component.translatable("gui.genecore.chamber.no_animal");
        }
        return Component.translatable("gui.genecore.chamber.summary_species", speciesName(typeId),
                stageName(stageOrdinal));
    }
}
