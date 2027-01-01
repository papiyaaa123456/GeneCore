package com.genecore.registry;

import com.genecore.GeneCore;
import com.genecore.entities.CrystalbackBorerEntity;
import com.genecore.entities.EmberbackBoarEntity;
import com.genecore.entities.FrostCrystalSheepEntity;
import com.genecore.entities.FrosthornRamEntity;
import com.genecore.entities.LumenWeaverEntity;
import com.genecore.entities.LuminousChickenEntity;
import com.genecore.entities.ThornCowEntity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.monster.Spider;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Entity types for the seven native GeneCore species; each extends a vanilla mob and inherits its AI. */
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, GeneCore.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<LuminousChickenEntity>> LUMINOUS_CHICKEN =
            register("luminous_chicken", 0.4F, 0.7F, LuminousChickenEntity::new);
    public static final DeferredHolder<EntityType<?>, EntityType<ThornCowEntity>> THORN_COW =
            register("thorn_cow", 0.9F, 1.4F, ThornCowEntity::new);
    public static final DeferredHolder<EntityType<?>, EntityType<FrostCrystalSheepEntity>> FROST_CRYSTAL_SHEEP =
            register("frost_crystal_sheep", 0.9F, 1.3F, FrostCrystalSheepEntity::new);
    public static final DeferredHolder<EntityType<?>, EntityType<FrosthornRamEntity>> FROSTHORN_RAM =
            register("frosthorn_ram", 0.9F, 1.25F, FrosthornRamEntity::new);
    public static final DeferredHolder<EntityType<?>, EntityType<EmberbackBoarEntity>> EMBERBACK_BOAR =
            register("emberback_boar", 0.9F, 0.9F, EmberbackBoarEntity::new);
    public static final DeferredHolder<EntityType<?>, EntityType<CrystalbackBorerEntity>> CRYSTALBACK_BORER =
            register("crystalback_borer", 0.9F, 0.8F, CrystalbackBorerEntity::new);
    public static final DeferredHolder<EntityType<?>, EntityType<LumenWeaverEntity>> LUMEN_WEAVER =
            register("lumen_weaver", 1.4F, 0.9F, LumenWeaverEntity::new);

    private ModEntities() {
    }

    private static <T extends Entity> DeferredHolder<EntityType<?>, EntityType<T>> register(
            String name, float width, float height, EntityType.EntityFactory<T> factory) {
        return ENTITIES.register(name, () -> EntityType.Builder.of(factory, MobCategory.CREATURE)
                .sized(width, height)
                .clientTrackingRange(10)
                .build(GeneCore.MODID + ":" + name));
    }

    public static void onRegisterAttributes(EntityAttributeCreationEvent event) {
        event.put(LUMINOUS_CHICKEN.get(), Chicken.createAttributes()
                .add(Attributes.MAX_HEALTH, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.27F)
                .build());
        event.put(THORN_COW.get(), Cow.createAttributes()
                .add(Attributes.MAX_HEALTH, 16.0)
                .add(Attributes.MOVEMENT_SPEED, 0.23F)
                .add(Attributes.ARMOR, 4.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.15F)
                .build());
        event.put(FROST_CRYSTAL_SHEEP.get(), Sheep.createAttributes()
                .add(Attributes.MAX_HEALTH, 12.0)
                .add(Attributes.MOVEMENT_SPEED, 0.22F)
                .add(Attributes.ARMOR, 2.0)
                .build());
        event.put(FROSTHORN_RAM.get(), Sheep.createAttributes()
                .add(Attributes.MAX_HEALTH, 16.0)
                .add(Attributes.MOVEMENT_SPEED, 0.23F)
                .build());
        event.put(EMBERBACK_BOAR.get(), Pig.createAttributes()
                .add(Attributes.MAX_HEALTH, 14.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                // Defensive gore damage: 4.0 per hit (modded wild boar reference value).
                .add(Attributes.ATTACK_DAMAGE, EmberbackBoarEntity.ATTACK_DAMAGE)
                .build());
        event.put(CRYSTALBACK_BORER.get(), Armadillo.createAttributes()
                .add(Attributes.MAX_HEALTH, 16.0)
                .build());
        event.put(LUMEN_WEAVER.get(), Spider.createAttributes()
                .add(Attributes.MAX_HEALTH, 18.0F)
                .build());
    }
}
