package com.genecore.genecore;

import java.util.Locale;
import java.util.Map;

import com.genecore.GeneCore;
import com.genecore.foundation.phenotype.ResolvedAttributeEffect;
import com.genecore.foundation.phenotype.ResolvedPhenotype;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Generic attribute executor. Modifier ids are derived only from {@code target + operation}, so
 * any number of genes contributing to the same attribute are merged by the phenotype resolver into
 * one transient modifier, applied idempotently and removed when the resolved phenotype changes.
 */
public final class AttributeEffectExecutor {
    private static final Map<String, String> ATTRIBUTE_IDS = Map.ofEntries(
            Map.entry("max_health", "minecraft:max_health"),
            Map.entry("knockback_resistance", "minecraft:knockback_resistance"),
            Map.entry("movement_speed", "minecraft:movement_speed"),
            Map.entry("jump_strength", "minecraft:jump_strength"),
            Map.entry("armor", "minecraft:armor"),
            Map.entry("armor_toughness", "minecraft:armor_toughness"),
            Map.entry("attack_damage", "minecraft:attack_damage"),
            Map.entry("attack_speed", "minecraft:attack_speed"),
            Map.entry("entity_interaction_range", "minecraft:entity_interaction_range"),
            Map.entry("block_interaction_range", "minecraft:block_interaction_range"),
            Map.entry("swim_speed", "neoforge:swim_speed"));

    private AttributeEffectExecutor() {
    }

    public static void apply(LivingEntity entity, ResolvedPhenotype next, ResolvedPhenotype previous) {
        remove(entity, previous);
        if (next == null) {
            return;
        }
        boolean maxHealthTouched = false;
        for (ResolvedAttributeEffect effect : next.attributes()) {
            Holder<Attribute> attribute = resolve(effect.target());
            if (attribute == null) {
                continue;
            }
            AttributeInstance instance = entity.getAttribute(attribute);
            if (instance == null) {
                continue;
            }
            AttributeModifier.Operation operation = effect.isMultipliedBase()
                    ? AttributeModifier.Operation.ADD_MULTIPLIED_BASE
                    : AttributeModifier.Operation.ADD_VALUE;
            instance.addOrUpdateTransientModifier(new AttributeModifier(modifierId(effect.target(), effect.operation()),
                    effect.amount(), operation));
            if ("max_health".equals(effect.target())) {
                maxHealthTouched = true;
            }
        }
        if (maxHealthTouched && entity.getHealth() > entity.getMaxHealth()) {
            entity.setHealth(entity.getMaxHealth());
        }
    }

    public static void remove(LivingEntity entity, ResolvedPhenotype previous) {
        if (entity == null || previous == null) {
            return;
        }
        for (ResolvedAttributeEffect effect : previous.attributes()) {
            Holder<Attribute> attribute = resolve(effect.target());
            if (attribute == null) {
                continue;
            }
            AttributeInstance instance = entity.getAttribute(attribute);
            if (instance != null) {
                instance.removeModifier(modifierId(effect.target(), effect.operation()));
            }
        }
    }

    public static ResourceLocation modifierId(String target, String operation) {
        String safeTarget = target == null ? "unknown" : target.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        String safeOp = operation == null ? "add_value" : operation.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        return GeneCore.rl("gene_attr/" + safeTarget + "/" + safeOp);
    }

    public static Holder<Attribute> resolve(String target) {
        if (target == null || target.isBlank()) {
            return null;
        }
        String key = target.trim().toLowerCase(Locale.ROOT);
        // 1.21.1 vanilla attribute registry keys still use the generic./player. prefixes; use the
        // typed Attributes holders directly so phenotype attribute targets resolve on every mapping.
        Holder<Attribute> vanilla = switch (key) {
            case "max_health" -> Attributes.MAX_HEALTH;
            case "knockback_resistance" -> Attributes.KNOCKBACK_RESISTANCE;
            case "movement_speed" -> Attributes.MOVEMENT_SPEED;
            case "jump_strength" -> Attributes.JUMP_STRENGTH;
            case "armor" -> Attributes.ARMOR;
            case "armor_toughness" -> Attributes.ARMOR_TOUGHNESS;
            case "attack_damage" -> Attributes.ATTACK_DAMAGE;
            case "attack_speed" -> Attributes.ATTACK_SPEED;
            case "entity_interaction_range" -> Attributes.ENTITY_INTERACTION_RANGE;
            case "block_interaction_range" -> Attributes.BLOCK_INTERACTION_RANGE;
            default -> null;
        };
        if (vanilla != null) {
            return vanilla;
        }
        String id = ATTRIBUTE_IDS.getOrDefault(key, key.indexOf(':') >= 0 ? key : "minecraft:" + key);
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(rl).orElse(null);
    }
}
