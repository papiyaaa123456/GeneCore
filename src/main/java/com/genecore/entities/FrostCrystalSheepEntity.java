package com.genecore.entities;

import com.genecore.registry.ModEntities;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.level.Level;

/**
 * Frost crystal sheep: a native GeneCore species extending the vanilla Sheep class, so grazing,
 * following, shearing and breeding AI are inherited. Its own species carries the natural
 * frost-adaptation gene and uses the frost crystal model/texture.
 */
public class FrostCrystalSheepEntity extends Sheep {
    public FrostCrystalSheepEntity(EntityType<? extends FrostCrystalSheepEntity> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    public FrostCrystalSheepEntity getBreedOffspring(ServerLevel level, AgeableMob otherParent) {
        FrostCrystalSheepEntity baby = ModEntities.FROST_CRYSTAL_SHEEP.get().create(level);
        if (baby != null) {
            baby.setBaby(true);
        }
        return baby;
    }
}
