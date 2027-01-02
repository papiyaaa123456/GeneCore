package com.genecore.genecore;

import java.util.HashMap;
import java.util.Map;

import com.genecore.entities.OriginalSpeciesData;
import com.genecore.registry.ModAttachments;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Game bus listeners. Stage 02: every listener is a thin event router into the single
 * {@link AbilityExecutionSystem}; it contains no species checks, no gene-id branches and no
 * gameplay ability code. Abilities are resolved exclusively from the cached ResolvedPhenotype.
 */
public final class GeneCoreEvents {
    private GeneCoreEvents() {
    }

    /** Server-side genetic tick for entities carrying a profile. */
    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        if (living.level().isClientSide()) {
            return;
        }
        OriginalSpeciesData.ensureProfile(living);
        if (living instanceof AgeableMob ageable && living.level() instanceof ServerLevel serverLevel) {
            GrowthSystem.syncIfChanged(serverLevel, ageable);
        }
        if (!living.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return;
        }
        GeneticProfile profile = living.getData(ModAttachments.GENETIC_PROFILE.get());
        if (!profile.isEmpty()) {
            // ExpressionEngine.tick updates the profile tick counter and invokes AbilityExecutionSystem.tick.
            ExpressionEngine.tick(living, profile);
            // Stage 03 behavior runtime: throttled (1 Hz) so event/passive extension behaviors have a
            // real call site without a per-tick registry scan; zero cost when no behaviors exist.
            if (living.tickCount % 20 == 0 && com.genecore.extension.ExtensionPlatform.getInstance().hasBehaviors()) {
                String species = OriginalSpeciesData.speciesIdOf(living);
                if (species != null) {
                    Map<String, Object> behaviorState = new HashMap<>();
                    behaviorState.put("entity", living);
                    behaviorState.put("level", living.level());
                    behaviorState.put("profile", profile);
                    com.genecore.extension.ExtensionPlatform.getInstance().runBehaviors(species,
                            new java.util.LinkedHashSet<>(profile.activeGeneIds()), living.level().getGameTime(),
                            behaviorState);
                }
            }
        }
    }

    /** Re-applies transient attribute modifiers after the entity (re)enters a level. */
    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        OriginalSpeciesData.ensureProfile(living);
        if (living instanceof AgeableMob ageable) {
            GrowthSystem.syncIfChanged(serverLevel, ageable);
        }
        if (!living.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return;
        }
        GeneticProfile profile = living.getData(ModAttachments.GENETIC_PROFILE.get());
        if (!profile.isEmpty()) {
            profile.forceRefresh = true;
            ExpressionEngine.refresh(living, profile, true);
        }
    }

    /** Inheritance when two modified animals breed: Mendelian transmission, compatibility, mutations. */
    @SubscribeEvent
    public static void onBabySpawn(BabyEntitySpawnEvent event) {
        AgeableMob child = event.getChild();
        if (child == null) {
            return;
        }
        LivingEntity parentA = event.getParentA();
        LivingEntity parentB = event.getParentB();
        GeneticProfile pa = parentA != null && parentA.hasData(ModAttachments.GENETIC_PROFILE.get())
                ? parentA.getData(ModAttachments.GENETIC_PROFILE.get()) : null;
        GeneticProfile pb = parentB != null && parentB.hasData(ModAttachments.GENETIC_PROFILE.get())
                ? parentB.getData(ModAttachments.GENETIC_PROFILE.get()) : null;
        if ((pa == null || pa.isEmpty()) && (pb == null || pb.isEmpty())) {
            return;
        }
        GeneticProfile childProfile = ExpressionEngine.inherit(pa, pb, child);
        // Always attach the (possibly empty) inherited profile so extra-offspring abilities and
        // clients observe a consistent genetic attachment; empty profiles behave as gene-less.
        child.setData(ModAttachments.GENETIC_PROFILE.get(), childProfile);
        if (!childProfile.isEmpty()) {
            ExpressionEngine.refresh(child, childProfile, false);
        }
        // Parent abilities triggered by the birth (for example litter_size_plus_one) must run even
        // when Mendelian sampling happened to leave the child with no inherited genes.
        Map<String, Object> shared = new HashMap<>();
        shared.put("shared", shared);
        if (pa != null && !pa.isEmpty()) {
            AbilityExecutionSystem.handleEvent("offspring_born", parentA, pa, event, shared);
        }
        if (pb != null && !pb.isEmpty()) {
            AbilityExecutionSystem.handleEvent("offspring_born", parentB, pb, event, shared);
        }
    }

    /** Interaction-driven abilities (milk / wool / trade) are executed by the unified dispatcher. */
    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (!(event.getTarget() instanceof LivingEntity living)) {
            return;
        }
        if (!living.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return;
        }
        GeneticProfile profile = living.getData(ModAttachments.GENETIC_PROFILE.get());
        if (profile.isEmpty()) {
            return;
        }
        Player player = event.getEntity();
        InteractionHand hand = event.getHand();
        Map<String, Object> data = new HashMap<>();
        data.put("player", player);
        data.put("hand", hand);
        AbilityExecutionSystem.handleEvent("player_interact", living, profile, event, data);
    }

    /**
     * Incoming damage event: damage reactions run on the victim, then on-hit abilities run on a
     * living attacker. Both always resolve through ResolvedPhenotype -> AbilityExecutionSystem.
     */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        if (entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            GeneticProfile profile = entity.getData(ModAttachments.GENETIC_PROFILE.get());
            if (!profile.isEmpty()) {
                AbilityExecutionSystem.handleEvent("incoming_damage", entity, profile, event, Map.of());
            }
        }
        if (!event.isCanceled() && event.getSource().getEntity() instanceof LivingEntity attacker
                && attacker != entity && attacker.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            GeneticProfile attackerProfile = attacker.getData(ModAttachments.GENETIC_PROFILE.get());
            if (!attackerProfile.isEmpty()) {
                AbilityExecutionSystem.handleEvent("attack_landed", attacker, attackerProfile, event, Map.of());
            }
        }
    }

    /**
     * Compatibility helper retained for API 1.x callers; the live listeners above no longer call
     * it directly. It delegates to the unified hook-aware check.
     */
    @Deprecated
    public static boolean canExecuteLegacy(LivingEntity entity, GeneticProfile profile, String abilityId) {
        return PhenotypeRuntime.canExecute(entity, profile, abilityId);
    }
}
