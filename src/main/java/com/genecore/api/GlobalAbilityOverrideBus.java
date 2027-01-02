package com.genecore.api;

import com.genecore.foundation.ability.AbilityExecutionRegistry;
import com.genecore.foundation.ability.AbilityExecutor;

/** Immediate global ability override bus used by lightweight integration mods. */
public final class GlobalAbilityOverrideBus implements AbilityOverrideBus {
    public static final GlobalAbilityOverrideBus INSTANCE = new GlobalAbilityOverrideBus();

    private GlobalAbilityOverrideBus() {
    }

    @Override
    public String owner() {
        return "genecore:api";
    }

    @Override
    public void replace(String abilityId, String executorId, int priority, AbilityExecutor executor) {
        if (abilityId == null || abilityId.isBlank() || executor == null) {
            throw new IllegalArgumentException("ability id and executor are required");
        }
        String id = executorId == null || executorId.isBlank()
                ? deriveExecutorId(abilityId) : executorId;
        AbilityExecutionRegistry.bindExternalReplace(this.owner(), abilityId, id, priority, executor);
    }

    @Override
    public void cancel(String abilityId, int priority, String reason) {
        if (abilityId == null || abilityId.isBlank()) {
            throw new IllegalArgumentException("ability id is required");
        }
        AbilityExecutionRegistry.cancelExternal(this.owner(), abilityId, priority,
                reason == null || reason.isBlank() ? "ABILITY_CANCELLED" : reason);
    }

    public static String deriveExecutorId(String abilityId) {
        String normalized = AbilityExecutionRegistry.normalizeAbilityId(abilityId).replace(':', '_');
        return "api:ability_" + normalized + "_override";
    }
}
