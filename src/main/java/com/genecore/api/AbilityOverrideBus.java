package com.genecore.api;

import com.genecore.foundation.ability.AbilityExecutor;

/**
 * Bus for replacing or cancelling ability executors with priority. Higher priority wins; equal
 * priorities follow later registration. A replacement owns the ability so the default executor is
 * never run twice; a cancellation disables the ability at that priority.
 *
 * <p>Addon-scoped buses are obtained from {@link AddonContext#abilityExecutors()} and are staged
 * until the addon passes platform validation. The always-available global bus is
 * {@code GeneCoreApi.abilityExecutors()} and applies immediately.</p>
 */
public interface AbilityOverrideBus {
    AbilityOverrideBus NONE = new AbilityOverrideBus() {
        @Override
        public String owner() {
            return "";
        }

        @Override
        public void replace(String abilityId, String executorId, int priority, AbilityExecutor executor) {
        }

        @Override
        public void cancel(String abilityId, int priority, String reason) {
        }
    };

    String owner();

    /** Replaces the default executor for {@code abilityId} when this binding has the highest priority. */
    void replace(String abilityId, String executorId, int priority, AbilityExecutor executor);

    default void replace(String abilityId, int priority, AbilityExecutor executor) {
        this.replace(abilityId, "", priority, executor);
    }

    default void replace(String abilityId, String executorId, AbilityExecutor executor) {
        this.replace(abilityId, executorId, 0, executor);
    }

    /** Cancels execution of {@code abilityId} when this binding has the highest priority. */
    void cancel(String abilityId, int priority, String reason);

    default void cancel(String abilityId, String reason) {
        this.cancel(abilityId, 0, reason);
    }

    default void cancel(String abilityId) {
        this.cancel(abilityId, 0, "ABILITY_CANCELLED");
    }
}
