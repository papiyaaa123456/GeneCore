package com.genecore.entities;

import com.genecore.registry.ModEntities;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.level.Level;

/**
 * Crystalback borer: no exact vanilla equivalent, so it uses the vanilla armadillo AI (skittish,
 * curls up when threatened, brushes along ground) as its closest analog, with a custom low
 * armored burrowing model, crystal back plates and digging claws.
 */
public class CrystalbackBorerEntity extends Armadillo {
    public CrystalbackBorerEntity(EntityType<? extends Animal> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    public CrystalbackBorerEntity getBreedOffspring(ServerLevel level, AgeableMob otherParent) {
        return ModEntities.CRYSTALBACK_BORER.get().create(level);
    }
}
