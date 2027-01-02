package com.genecore.foundation.ability;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Transient per-profile execution state (cooldowns, last run result, last failure). It is never
 * serialised and is intentionally kept outside the genetics data model. Attached to
 * {@code GeneticProfile} as a transient field so it is released together with the entity profile.
 */
public final class AbilityRuntimeState {
    public record LastRun(AbilityTrigger trigger, String eventId, AbilityExecutionResult.Outcome outcome,
            String code, long gameTime) {
    }

    private final Map<String, Integer> cooldowns = new HashMap<>();
    private final Map<String, LastRun> lastRuns = new HashMap<>();
    private final Map<String, String> failures = new HashMap<>();
    private final Set<String> activeAbilities = new LinkedHashSet<>();
    private long lastTick = Long.MIN_VALUE;

    /** Updates the active ability set and drops stale cooldown/failure rows. */
    public void onPhenotypeChanged(Collection<String> abilityIds) {
        this.activeAbilities.clear();
        if (abilityIds != null) {
            this.activeAbilities.addAll(abilityIds);
        }
        this.cooldowns.keySet().retainAll(this.activeAbilities);
        this.lastRuns.keySet().retainAll(this.activeAbilities);
        this.failures.keySet().retainAll(this.activeAbilities);
    }

    public Set<String> activeAbilities() {
        return java.util.Collections.unmodifiableSet(this.activeAbilities);
    }

    /** Advances the cooldown clock to the profile tick counter and returns elapsed ticks. */
    public int advanceTo(long tickCounter) {
        if (this.lastTick == Long.MIN_VALUE) {
            this.lastTick = tickCounter;
            return 0;
        }
        long delta = tickCounter - this.lastTick;
        if (delta <= 0) {
            return 0;
        }
        this.lastTick = tickCounter;
        int elapsed = (int) Math.min(Integer.MAX_VALUE, delta);
        if (!this.cooldowns.isEmpty()) {
            this.cooldowns.entrySet().removeIf(entry -> {
                int left = entry.getValue() - elapsed;
                if (left <= 0) {
                    return true;
                }
                entry.setValue(left);
                return false;
            });
        }
        return elapsed;
    }

    public boolean isReady(String abilityId) {
        return this.cooldown(abilityId) <= 0;
    }

    public int cooldown(String abilityId) {
        Integer value = this.cooldowns.get(abilityId);
        return value == null ? 0 : Math.max(0, value);
    }

    public void setCooldown(String abilityId, int ticks) {
        if (abilityId == null || abilityId.isBlank()) {
            return;
        }
        if (ticks <= 0) {
            this.cooldowns.remove(abilityId);
        } else {
            this.cooldowns.put(abilityId, ticks);
        }
    }

    public void clearCooldown(String abilityId) {
        this.cooldowns.remove(abilityId);
    }

    public void clearAllCooldowns() {
        this.cooldowns.clear();
    }

    public void recordRun(String abilityId, AbilityTrigger trigger, String eventId, AbilityExecutionResult result,
            long gameTime) {
        if (abilityId == null || result == null) {
            return;
        }
        this.lastRuns.put(abilityId, new LastRun(trigger == null ? AbilityTrigger.ACTIVE : trigger,
                eventId == null ? "" : eventId, result.outcome(), result.code(), gameTime));
        if (result.failed()) {
            this.failures.put(abilityId, result.code().isEmpty() ? "ABILITY_EXECUTION_FAILED" : result.code());
        } else if (result.executed()) {
            this.failures.remove(abilityId);
        }
    }

    public LastRun lastRun(String abilityId) {
        return abilityId == null ? null : this.lastRuns.get(abilityId);
    }

    public String lastFailure(String abilityId) {
        return abilityId == null ? null : this.failures.get(abilityId);
    }

    public void recordFailure(String abilityId, String code) {
        if (abilityId != null) {
            this.failures.put(abilityId, code == null || code.isBlank() ? "ABILITY_EXECUTION_FAILED" : code);
        }
    }

    public Map<String, String> failures() {
        return java.util.Collections.unmodifiableMap(this.failures);
    }
}
