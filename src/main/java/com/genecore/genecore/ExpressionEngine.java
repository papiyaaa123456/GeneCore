package com.genecore.genecore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.GeneCore;
import com.genecore.compat.CombinationEngine;
import com.genecore.compat.CombinationGeneRegistry;
import com.genecore.compat.GeneCompatibilityRules;
import com.genecore.compat.HybridInheritanceLogic;
import com.genecore.foundation.expression.ExpressionCache;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.runtime.AnimalDataService;
import com.genecore.registry.ModAttachments;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Server-authoritative gene expression. Applies attributes, periodic effects and production
 * behaviours to ANY living entity carrying a {@link GeneticProfile}. All logic is keyed by gene id,
 * never by entity type, so genes are fully cross-species.
 */
public final class ExpressionEngine {
    public static final float MUTATION_CHANCE = 0.04f;

    // attribute modifier ids (transient, re-applied whenever the profile refreshes)
    private static final ResourceLocation MOD_SPEED = GeneCore.rl("gene_horse_speed");
    private static final ResourceLocation MOD_HYPER_SPEED = GeneCore.rl("gene_hyper_metabolism_speed");
    private static final ResourceLocation MOD_JUMP = GeneCore.rl("gene_horse_jump");
    private static final ResourceLocation MOD_COW_HIDE_HEALTH = GeneCore.rl("gene_cow_hide_health");
    private static final ResourceLocation MOD_COW_HIDE_KB = GeneCore.rl("gene_cow_hide_kb");
    private static final ResourceLocation MOD_HARDY_HEALTH = GeneCore.rl("gene_hardy_health");
    private static final ResourceLocation MOD_HARDY_KB = GeneCore.rl("gene_hardy_kb");
    // Stage 3 core gene modifiers
    private static final ResourceLocation MOD_SWIFT_SPEED = GeneCore.rl("gene_swift_speed");
    private static final ResourceLocation MOD_GIANT_HEALTH = GeneCore.rl("gene_giant_health");
    private static final ResourceLocation MOD_ARMOR_DEFENSE = GeneCore.rl("gene_armor_defense");
    private static final ResourceLocation MOD_ARMOR_TOUGHNESS = GeneCore.rl("gene_armor_toughness");
    private static final ResourceLocation MOD_ARMOR_KB = GeneCore.rl("gene_armor_kb");
    private static final ResourceLocation MOD_SPIKE_DEFENSE = GeneCore.rl("gene_spike_defense");
    // Stage 12 combination modifiers
    private static final ResourceLocation MOD_COMBO_ARMOR = GeneCore.rl("combination_prismatic_armor");
    private static final ResourceLocation MOD_COMBO_TOUGHNESS = GeneCore.rl("combination_prismatic_toughness");
    private static final ResourceLocation MOD_COMBO_KB = GeneCore.rl("combination_prismatic_kb");
    private static final ResourceLocation MOD_COMBO_SPEED = GeneCore.rl("combination_tempest_speed");
    private static final ResourceLocation MOD_COMBO_JUMP = GeneCore.rl("combination_tempest_jump");

    private ExpressionEngine() {
    }

    /**
     * Called every server tick for a living entity that has a profile attachment.
     *
     * <p>Stage 19 performance: the old periodic full refresh every 100 ticks is gone. Expression is
     * recomputed only on real events: an explicit {@code forceRefresh} (gene edit, mutation,
     * combination change, growth stage transition) or an expression version bump. The
     * unified {@link ExpressionService} then serves the result from its bounded cache whenever the
     * genome/stage/version key is unchanged.</p>
     */
    public static void tick(LivingEntity entity, GeneticProfile profile) {
        if (entity.level().isClientSide || profile.isEmpty()) {
            return;
        }
        int t = ++profile.tickCounter;
        if (profile.forceRefresh) {
            profile.forceRefresh = false;
            refresh(entity, profile, true);
        }
        if (t % 60 == 30) {
            pulseEffects(entity, profile);
        }
        if (t % 200 == 0) {
            periodicProduction(entity, profile);
        }
    }

    /**
     * Recomputes which genes are expressed and applies attributes.
     *
     * <p>Stage 19: the expression decision itself (deterministic expression with conflict
     * suppression) is delegated to the single unified {@link ExpressionService} and cached by
     * owner + expression version + genome fingerprint + species + growth stage + combination.
     * This adapter only applies the resulting active set and attribute modifiers to the entity.</p>
     */
    public static void refresh(LivingEntity entity, GeneticProfile profile, boolean sync) {
        String oldCombination = profile.combinationId();
        String oldCombinationSource = profile.combinationSource();
        CombinationEngine.refresh(profile, CombinationEngine.SOURCE_LEGACY_LOAD);
        boolean combinationChanged = !oldCombination.equals(profile.combinationId())
                || !oldCombinationSource.equals(profile.combinationSource());

        AnimalDataService.ensureIdentity(entity, profile);
        ExpressionInput input = AnimalDataService.expressionInput(entity, profile);
        ExpressionResult result = ExpressionService.evaluateCached(ExpressionCache.shared(),
                profile.individualId(), input);
        Set<String> active = new LinkedHashSet<>(result.activeGenes());

        boolean changed = profile.updateActiveStates(active);
        applyAttributes(entity, profile, active);
        if ((changed || combinationChanged) && sync) {
            entity.syncData(ModAttachments.GENETIC_PROFILE.get());
        }
        // The refresh request is consumed here; later genetic changes set it again.
        profile.forceRefresh = false;
    }

    private static void applyAttributes(LivingEntity entity, GeneticProfile profile, Set<String> active) {
        // Stage 8: core-gene bonuses scale with the authoritative growth stage (30% / 65% / 100%).
        // Legacy Stage 1/2 gene modifiers stay unchanged, and every core bonus is capped at its
        // adult value so speed / size / health cannot exceed the established limits.
        GrowthStage growth = GrowthSystem.stageOrAdult(entity);
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(MOD_SPEED);
            speed.removeModifier(MOD_HYPER_SPEED);
            speed.removeModifier(MOD_SWIFT_SPEED);
            speed.removeModifier(MOD_COMBO_SPEED);
            if (profile.isFunctionActive(GeneCatalog.HORSE_SPEED)) {
                speed.addOrUpdateTransientModifier(new AttributeModifier(MOD_SPEED, 0.35,
                        AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
            if (profile.isFunctionActive(GeneCatalog.HYPER_METABOLISM)) {
                speed.addOrUpdateTransientModifier(new AttributeModifier(MOD_HYPER_SPEED, 0.12,
                        AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
            if (profile.isFunctionActive(GeneCatalog.SWIFT)) {
                speed.addOrUpdateTransientModifier(new AttributeModifier(MOD_SWIFT_SPEED, growth.scaleCoreBonus(0.30),
                        AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
            if (profile.hasCombination(CombinationGeneRegistry.TEMPEST_STRIDE)) {
                speed.addOrUpdateTransientModifier(new AttributeModifier(MOD_COMBO_SPEED,
                        growth.scaleCoreBonus(0.08), AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
        }
        AttributeInstance jump = entity.getAttribute(Attributes.JUMP_STRENGTH);
        if (jump != null) {
            jump.removeModifier(MOD_JUMP);
            jump.removeModifier(MOD_COMBO_JUMP);
            if (profile.isFunctionActive(GeneCatalog.HORSE_JUMP)) {
                jump.addOrUpdateTransientModifier(new AttributeModifier(MOD_JUMP, 0.12,
                        AttributeModifier.Operation.ADD_VALUE));
            }
            if (profile.hasCombination(CombinationGeneRegistry.TEMPEST_STRIDE)) {
                jump.addOrUpdateTransientModifier(new AttributeModifier(MOD_COMBO_JUMP,
                        growth.scaleCoreBonus(0.04), AttributeModifier.Operation.ADD_VALUE));
            }
        }
        boolean healthTouched = false;
        AttributeInstance maxHealth = entity.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.removeModifier(MOD_COW_HIDE_HEALTH);
            maxHealth.removeModifier(MOD_HARDY_HEALTH);
            maxHealth.removeModifier(MOD_GIANT_HEALTH);
            healthTouched = true;
            if (profile.isFunctionActive(GeneCatalog.COW_HIDE)) {
                maxHealth.addOrUpdateTransientModifier(new AttributeModifier(MOD_COW_HIDE_HEALTH, 4.0,
                        AttributeModifier.Operation.ADD_VALUE));
            }
            if (profile.isFunctionActive(GeneCatalog.HARDY_CONSTITUTION)) {
                maxHealth.addOrUpdateTransientModifier(new AttributeModifier(MOD_HARDY_HEALTH, 6.0,
                        AttributeModifier.Operation.ADD_VALUE));
            }
            if (profile.isFunctionActive(GeneCatalog.GIANT)) {
                maxHealth.addOrUpdateTransientModifier(new AttributeModifier(MOD_GIANT_HEALTH, growth.scaleCoreBonus(0.50),
                        AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
        }
        AttributeInstance knockback = entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (knockback != null) {
            knockback.removeModifier(MOD_COW_HIDE_KB);
            knockback.removeModifier(MOD_HARDY_KB);
            knockback.removeModifier(MOD_ARMOR_KB);
            knockback.removeModifier(MOD_COMBO_KB);
            if (profile.isFunctionActive(GeneCatalog.COW_HIDE)) {
                knockback.addOrUpdateTransientModifier(new AttributeModifier(MOD_COW_HIDE_KB, 0.20,
                        AttributeModifier.Operation.ADD_VALUE));
            }
            if (profile.isFunctionActive(GeneCatalog.HARDY_CONSTITUTION)) {
                knockback.addOrUpdateTransientModifier(new AttributeModifier(MOD_HARDY_KB, 0.35,
                        AttributeModifier.Operation.ADD_VALUE));
            }
            if (profile.isFunctionActive(GeneCatalog.ARMOR)) {
                knockback.addOrUpdateTransientModifier(new AttributeModifier(MOD_ARMOR_KB, growth.scaleCoreBonus(0.25),
                        AttributeModifier.Operation.ADD_VALUE));
            }
            if (profile.hasCombination(CombinationGeneRegistry.PRISMATIC_SHELL)) {
                knockback.addOrUpdateTransientModifier(new AttributeModifier(MOD_COMBO_KB,
                        growth.scaleCoreBonus(0.10), AttributeModifier.Operation.ADD_VALUE));
            }
        }
        // Defense: Armor gene adds plating + toughness; Spike gene adds a smaller spiky armor bonus.
        AttributeInstance armor = entity.getAttribute(Attributes.ARMOR);
        if (armor != null) {
            armor.removeModifier(MOD_ARMOR_DEFENSE);
            armor.removeModifier(MOD_SPIKE_DEFENSE);
            armor.removeModifier(MOD_COMBO_ARMOR);
            if (profile.isFunctionActive(GeneCatalog.ARMOR)) {
                armor.addOrUpdateTransientModifier(new AttributeModifier(MOD_ARMOR_DEFENSE, growth.scaleCoreBonus(6.0),
                        AttributeModifier.Operation.ADD_VALUE));
            }
            if (profile.isFunctionActive(GeneCatalog.SPIKE)) {
                armor.addOrUpdateTransientModifier(new AttributeModifier(MOD_SPIKE_DEFENSE, growth.scaleCoreBonus(4.0),
                        AttributeModifier.Operation.ADD_VALUE));
            }
            if (profile.hasCombination(CombinationGeneRegistry.PRISMATIC_SHELL)) {
                armor.addOrUpdateTransientModifier(new AttributeModifier(MOD_COMBO_ARMOR,
                        growth.scaleCoreBonus(2.0), AttributeModifier.Operation.ADD_VALUE));
            }
        }
        AttributeInstance toughness = entity.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (toughness != null) {
            toughness.removeModifier(MOD_ARMOR_TOUGHNESS);
            toughness.removeModifier(MOD_COMBO_TOUGHNESS);
            if (profile.isFunctionActive(GeneCatalog.ARMOR)) {
                toughness.addOrUpdateTransientModifier(new AttributeModifier(MOD_ARMOR_TOUGHNESS, growth.scaleCoreBonus(4.0),
                        AttributeModifier.Operation.ADD_VALUE));
            }
            if (profile.hasCombination(CombinationGeneRegistry.PRISMATIC_SHELL)) {
                toughness.addOrUpdateTransientModifier(new AttributeModifier(MOD_COMBO_TOUGHNESS,
                        growth.scaleCoreBonus(1.0), AttributeModifier.Operation.ADD_VALUE));
            }
        }
        if (healthTouched && entity.getHealth() > entity.getMaxHealth()) {
            entity.setHealth(entity.getMaxHealth());
        }
    }

    private static void pulseEffects(LivingEntity entity, GeneticProfile profile) {
        if (profile.isFunctionActive(GeneCatalog.CHICKEN_FEATHER)) {
            // feather coat slows falling
            entity.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, true, false));
        }
        if (profile.isFunctionActive(GeneCatalog.HYPER_METABOLISM)) {
            entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, false));
        }
        if ((profile.isFunctionActive(GeneCatalog.BIOLUMINESCENCE) || profile.isFunctionActive(GeneCatalog.GLOW))
                && GrowthSystem.stageOrAdult(entity) != GrowthStage.JUVENILE) {
            // Stage 8: glowing only from adolescence onward; juveniles keep only the dim eye glow.
            entity.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, true, false));
        }
        if (profile.hasCombination(CombinationGeneRegistry.RADIANT_VEIL)
                && GrowthSystem.stageOrAdult(entity) != GrowthStage.JUVENILE) {
            // Stage 12 radiant veil: crystal + glow grants night vision.
            entity.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 80, 0, true, false));
        }
    }

    private static void periodicProduction(LivingEntity entity, GeneticProfile profile) {
        if (profile.isFunctionActive(GeneCatalog.CHICKEN_LAY_EGG) && !(entity instanceof Chicken)) {
            if (entity.getRandom().nextFloat() < 0.08f) {
                ItemEntity drop = new ItemEntity(entity.level(), entity.getX(), entity.getY() + 0.3, entity.getZ(),
                        new ItemStack(Items.EGG));
                drop.setPickUpDelay(10);
                entity.level().addFreshEntity(drop);
                entity.level().playSound(null, entity.blockPosition(), SoundEvents.CHICKEN_EGG,
                        SoundSource.NEUTRAL, 0.8F, 1.0F);
            }
        }
    }

    /** Creates the genetic profile of a child from two parents (50% per parental allele, compatibility filtering and fixed mutation risk). */
    public static GeneticProfile inherit(GeneticProfile parentA, GeneticProfile parentB, LivingEntity child) {
        String species = BuiltInRegistries.ENTITY_TYPE.getKey(child.getType()).toString();
        RandomSource random = child.getRandom();
        HybridInheritanceLogic.Parent a = toParent(parentA);
        HybridInheritanceLogic.Parent b = toParent(parentB);
        HybridInheritanceLogic.Rolls rolls = new HybridInheritanceLogic.Rolls() {
            @Override
            public double nextDouble() {
                return random.nextDouble();
            }

            @Override
            public int nextInt(int bound) {
                return bound <= 0 ? 0 : random.nextInt(bound);
            }
        };
        // Stage 12 advanced inheritance (Stage 30: neutral Mendelian transmission), centralized
        // compatibility, conflict handling, max gene cap and exactly one mutation roll.
        HybridInheritanceLogic.Outcome outcome = HybridInheritanceLogic.inherit(species, a, b,
                MutationRiskEngine.SOURCE_BREEDING, rolls);
        GeneticProfile result = new GeneticProfile();
        for (String geneId : outcome.genes()) {
            result.addInherited(geneId);
        }
        if (outcome.hasMutation()) {
            result.addMutationCount(1);
            result.recordMutationResult(outcome.mutationGene(), outcome.mutationSource());
        }
        CombinationEngine.apply(result, CombinationEngine.SOURCE_BREEDING);
        return result;
    }

    private static HybridInheritanceLogic.Parent toParent(GeneticProfile profile) {
        if (profile == null || profile.isEmpty()) {
            return new HybridInheritanceLogic.Parent(List.of());
        }
        return HybridInheritanceLogic.Parent.ofGenes(profile.allGeneIds());
    }

    /** Builds a profile for a given species from a list of gene ids (used by embryo items). */
    public static GeneticProfile buildFromGenes(String species, List<String> geneIds) {
        return buildFromGenes(species, geneIds, CombinationEngine.SOURCE_EMBRYO_INCUBATION);
    }

    /** Stage 12 overload allowing the caller to store the real combination discovery source. */
    public static GeneticProfile buildFromGenes(String species, List<String> geneIds,
            String combinationSource) {
        GeneticProfile profile = new GeneticProfile();
        for (String id : geneIds) {
            Gene gene = GeneCatalog.get(id);
            if (gene != null && gene.isCompatibleWith(species)) {
                profile.addInherited(gene.id());
            }
        }
        CombinationEngine.apply(profile, combinationSource);
        return profile;
    }

    public static boolean isActive(LivingEntity entity, String geneId) {
        return entity.hasData(ModAttachments.GENETIC_PROFILE.get())
                && entity.getData(ModAttachments.GENETIC_PROFILE.get()).isActive(geneId);
    }
}
