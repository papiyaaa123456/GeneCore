package com.genecore.entities;

import com.genecore.registry.ModEntities;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;

/**
 * Frosthorn ram: uses the vanilla sheep AI (browse grass, follow parent, breed with wheat) and
 * carries a custom frost ram model with curled horns. Not a hostile mob.
 */
public class FrosthornRamEntity extends Sheep {
    public FrosthornRamEntity(EntityType<? extends FrosthornRamEntity> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    public FrosthornRamEntity getBreedOffspring(ServerLevel level, AgeableMob otherParent) {
        FrosthornRamEntity baby = ModEntities.FROSTHORN_RAM.get().create(level);
        if (baby != null) {
            baby.setBaby(true);
        }
        return baby;
    }
}
