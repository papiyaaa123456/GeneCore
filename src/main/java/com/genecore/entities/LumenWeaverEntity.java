package com.genecore.entities;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.level.Level;

/**
 * Lumen weaver: uses the exact vanilla spider AI (wall climbing, dark-ambush neutrality and
 * melee leap) with a custom eight-legged glowing weaver model and silk-spinneret abdomen.
 */
public class LumenWeaverEntity extends Spider {
    public LumenWeaverEntity(EntityType<? extends LumenWeaverEntity> entityType, Level level) {
        super(entityType, level);
    }
}
