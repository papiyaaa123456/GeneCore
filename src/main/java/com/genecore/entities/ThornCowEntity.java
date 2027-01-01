package com.genecore.entities;

import com.genecore.registry.ModEntities;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.Level;

/**
 * Thorn cow: a native GeneCore species extending the vanilla Cow class. It inherits vanilla cow
 * AI, breeding, milking and movement, while its own species carries the natural thorn-armor gene,
 * heavier base armor and custom thorn model/texture.
 */
public class ThornCowEntity extends Cow {
    public ThornCowEntity(EntityType<? extends ThornCowEntity> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    public ThornCowEntity getBreedOffspring(ServerLevel level, AgeableMob otherParent) {
        ThornCowEntity baby = ModEntities.THORN_COW.get().create(level);
        if (baby != null) {
            baby.setBaby(true);
        }
        return baby;
    }
}
