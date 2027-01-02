package com.genecore.genecore;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import com.genecore.foundation.phenotype.ResolvedMobEffect;
import com.genecore.foundation.phenotype.ResolvedPhenotype;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/** Generic periodic status-effect executor driven exclusively by resolved phenotype data. */
public final class MobEffectExecutor {
    private MobEffectExecutor() {
    }

    public static void pulse(LivingEntity entity, ResolvedPhenotype phenotype) {
        if (entity == null || phenotype == null) {
            return;
        }
        for (ResolvedMobEffect effect : phenotype.mobEffects()) {
            Holder<MobEffect> holder = holder(effect.target());
            if (holder == null) {
                continue;
            }
            entity.addEffect(new MobEffectInstance(holder, effect.durationTicks(), effect.amplifier(), true, false));
        }
    }

    /** Removes core-managed effects that disappeared from the new resolved phenotype. */
    public static void removeStale(LivingEntity entity, ResolvedPhenotype previous, ResolvedPhenotype next) {
        if (entity == null || previous == null) {
            return;
        }
        Set<String> nextTargets = new LinkedHashSet<>();
        if (next != null) {
            for (ResolvedMobEffect effect : next.mobEffects()) {
                nextTargets.add(effect.target());
            }
        }
        for (ResolvedMobEffect old : previous.mobEffects()) {
            if (nextTargets.contains(old.target())) {
                continue;
            }
            Holder<MobEffect> holder = holder(old.target());
            if (holder != null) {
                entity.removeEffect(holder);
            }
        }
    }

    public static Holder<MobEffect> holder(String target) {
        if (target == null || target.isBlank()) {
            return null;
        }
        String key = target.trim().toLowerCase(Locale.ROOT);
        ResourceLocation id = ResourceLocation.tryParse(key.indexOf(':') >= 0 ? key : "minecraft:" + key);
        if (id == null) {
            return null;
        }
        return BuiltInRegistries.MOB_EFFECT.getHolder(id).orElse(null);
    }
}
