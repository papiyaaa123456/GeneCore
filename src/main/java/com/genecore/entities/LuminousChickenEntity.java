package com.genecore.entities;

import com.genecore.registry.ModEntities;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.level.Level;

/**
 * Luminous chicken: a native GeneCore species (not a reskinned vanilla chicken). It extends the
 * vanilla Chicken class so egg laying, panic, tempt/follow-parent and breeding AI stay inherited;
 * only offspring type and the species' natural luminous gene differ.
 */
public class LuminousChickenEntity extends Chicken {
    public LuminousChickenEntity(EntityType<? extends LuminousChickenEntity> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    public LuminousChickenEntity getBreedOffspring(ServerLevel level, AgeableMob otherParent) {
        LuminousChickenEntity baby = ModEntities.LUMINOUS_CHICKEN.get().create(level);
        if (baby != null) {
            baby.setBaby(true);
        }
        return baby;
    }
}
