package com.genecore.genecore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.genecore.GeneCore;
import com.genecore.foundation.ability.AbilityDiagnosticEntry;
import com.genecore.foundation.ability.AbilityDiagnosticLog;
import com.genecore.foundation.ability.AbilityExecutionContext;
import com.genecore.foundation.ability.AbilityExecutionRegistry;
import com.genecore.foundation.ability.AbilityExecutionResult;
import com.genecore.foundation.ability.AbilityRuntimeState;
import com.genecore.foundation.ability.AbilityState;
import com.genecore.foundation.ability.AbilityStatus;
import com.genecore.foundation.ability.AbilityStatusResolver;
import com.genecore.foundation.ability.AbilityTrigger;
import com.genecore.foundation.ability.AbilityPolicy;
import com.genecore.foundation.ability.SpeciesAbilityAdapterRegistry;
import com.genecore.foundation.phenotype.AbilityRegistry;
import com.genecore.foundation.phenotype.AbilitySpec;
import com.genecore.foundation.phenotype.EffectCombineRule;
import com.genecore.foundation.phenotype.EffectExecutionContext;
import com.genecore.foundation.phenotype.EffectExecutorRegistry;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.foundation.phenotype.PhenotypeDiagnostic;
import com.genecore.foundation.phenotype.ResolvedAbility;
import com.genecore.foundation.phenotype.ResolvedEffect;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.registry.ModAttachments;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

/**
 * Stage 02 unified server-authoritative ability execution system.
 *
 * <p>Data flow: Genotype -> GeneRegistry -> ExpressionService -> PhenotypeResolver ->
 * ResolvedPhenotype -> this system -> AbilityExecutor -> AbilityHost (Minecraft effects). All
 * execution paths (events, periodic tick, state change, active trigger) go through one dispatcher;
 * executors never inspect raw genes and never hardcode species types.</p>
 */
public final class AbilityExecutionSystem {
    private static final Set<String> RUNTIME_DISABLED = new LinkedHashSet<>();
    private static final Map<String, Object> EMPTY_DATA = Map.of();

    private AbilityExecutionSystem() {
    }

    public static synchronized void setAbilityEnabled(String abilityId, boolean enabled) {
        String id = AbilityExecutionRegistry.normalizeAbilityId(abilityId);
        if (id.isEmpty()) {
            return;
        }
        if (enabled) {
            RUNTIME_DISABLED.remove(id);
        } else {
            RUNTIME_DISABLED.add(id);
        }
    }

    public static synchronized boolean isAbilityEnabled(String abilityId) {
        return !RUNTIME_DISABLED.contains(AbilityExecutionRegistry.normalizeAbilityId(abilityId));
    }

    public static synchronized void resetRuntimeForTesting() {
        RUNTIME_DISABLED.clear();
        AbilityDiagnosticLog.clear();
    }

    public static AbilityStatus status(LivingEntity entity, String abilityId) {
        String id = AbilityExecutionRegistry.normalizeAbilityId(abilityId);
        if (entity == null) {
            return new AbilityStatus(id, AbilityState.REGISTERED, false, false, "", "NO_ENTITY", "", List.of());
        }
        GeneticProfile profile = entity.hasData(ModAttachments.GENETIC_PROFILE.get())
                ? entity.getData(ModAttachments.GENETIC_PROFILE.get()) : null;
        ResolvedPhenotype phenotype = PhenotypeRuntime.of(entity, profile);
        return statusFor(entity, profile, phenotype, id);
    }

    private static AbilityStatus statusFor(LivingEntity entity, GeneticProfile profile,
            ResolvedPhenotype phenotype, String abilityId) {
        Set<String> genotypeGenes = new LinkedHashSet<>();
        String failureCode = "";
        String failureMessage = "";
        if (profile != null) {
            genotypeGenes.addAll(profile.allGeneIds());
            String failure = profile.abilityRuntime().lastFailure(abilityId);
            if (failure != null && !failure.isBlank()) {
                failureCode = failure;
                AbilityRuntimeState.LastRun last = profile.abilityRuntime().lastRun(abilityId);
                failureMessage = last == null ? failure : failure + " @tick " + last.gameTime();
            }
        }
        String species = phenotype == null ? "" : phenotype.speciesId();
        boolean runtimeDisabled = !isAbilityEnabled(abilityId);
        AbilityStatus status = AbilityStatusResolver.resolve(new AbilityStatusResolver.Query(species,
                genotypeGenes, phenotype, abilityId, runtimeDisabled, failureCode, failureMessage));
        return status;
    }

    public static List<AbilityStatus> statuses(LivingEntity entity) {
        Set<String> ids = new LinkedHashSet<>(AbilityRegistry.ids());
        if (entity != null) {
            GeneticProfile profile = entity.hasData(ModAttachments.GENETIC_PROFILE.get())
                    ? entity.getData(ModAttachments.GENETIC_PROFILE.get()) : null;
            ResolvedPhenotype phenotype = PhenotypeRuntime.of(entity, profile);
            if (phenotype != null) {
                for (ResolvedAbility ability : phenotype.resolvedAbilities()) {
                    ids.add(ability.id());
                }
            }
        }
        List<AbilityStatus> result = new ArrayList<>();
        for (String id : ids) {
            result.add(status(entity, id));
        }
        return result;
    }

    public static List<String> expressedAbilities(LivingEntity entity) {
        if (entity == null || !entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return List.of();
        }
        ResolvedPhenotype phenotype = PhenotypeRuntime.of(entity);
        return phenotype == null ? List.of() : List.copyOf(phenotype.abilities());
    }

    public static List<String> effectiveAbilities(LivingEntity entity) {
        List<String> result = new ArrayList<>();
        for (AbilityStatus status : statuses(entity)) {
            if (status.state() == AbilityState.IMPLEMENTED) {
                result.add(status.abilityId());
            }
        }
        return result;
    }

    public static String diagnose(LivingEntity entity, String abilityId) {
        return status(entity, abilityId).summary();
    }

    public static boolean isAbilityImplemented(String abilityId) {
        return AbilityStatusResolver.isImplemented(abilityId);
    }

    /** State-change pass invoked after ExpressionEngine refreshes a profile. */
    public static void onPhenotypeChanged(LivingEntity entity, GeneticProfile profile,
            ResolvedPhenotype previous, ResolvedPhenotype phenotype) {
        if (!serverSide(entity) || profile == null || phenotype == null) {
            return;
        }
        AbilityRuntimeState state = profile.abilityRuntime();
        Set<String> active = new LinkedHashSet<>();
        for (ResolvedAbility ability : phenotype.resolvedAbilities()) {
            if (ability.expressed()) {
                active.add(ability.id());
            }
        }
        state.onPhenotypeChanged(active);
        for (ResolvedAbility ability : phenotype.resolvedAbilities()) {
            if (!ability.expressed() || !ability.executedByExecutor()) {
                continue;
            }
            AbilitySpec spec = AbilityRegistry.get(ability.id());
            if (spec == null || spec.trigger() != AbilityTrigger.STATE_CHANGE) {
                continue;
            }
            executeInternal(entity, profile, phenotype, ability, spec, AbilityTrigger.STATE_CHANGE,
                    "state_change", null, EMPTY_DATA, false);
        }
    }

    /** Periodic pass invoked once per server tick by ExpressionEngine.tick (never parses genes). */
    public static void tick(LivingEntity entity, GeneticProfile profile) {
        if (!serverSide(entity) || profile == null || profile.isEmpty()) {
            return;
        }
        ResolvedPhenotype phenotype = PhenotypeRuntime.of(entity, profile);
        if (phenotype == null) {
            return;
        }
        AbilityRuntimeState state = profile.abilityRuntime();
        state.advanceTo(profile.tickCounter);
        for (ResolvedAbility ability : phenotype.resolvedAbilities()) {
            if (!ability.expressed() || !ability.executedByExecutor()) {
                continue;
            }
            AbilitySpec spec = AbilityRegistry.get(ability.id());
            if (spec == null || spec.trigger() != AbilityTrigger.PERIODIC) {
                continue;
            }
            if (!state.isReady(ability.id())) {
                continue;
            }
            executeInternal(entity, profile, phenotype, ability, spec, AbilityTrigger.PERIODIC,
                    "periodic", null, EMPTY_DATA, false);
        }
    }

    /**
     * Event entry point. Only resolved abilities whose definition subscribes to {@code eventId}
     * are considered; abilities run in priority order (higher first) and stop if the event was
     * cancelled by a higher-priority ability.
     */
    public static int handleEvent(String eventId, LivingEntity entity, GeneticProfile profile,
            Object event, Map<String, Object> eventData) {
        if (!serverSide(entity) || profile == null || profile.isEmpty()) {
            return 0;
        }
        ResolvedPhenotype phenotype = PhenotypeRuntime.of(entity, profile);
        if (phenotype == null) {
            return 0;
        }
        String normalizedEvent = eventId == null ? "" : eventId.trim().toLowerCase(Locale.ROOT);
        List<ResolvedAbility> candidates = new ArrayList<>();
        for (ResolvedAbility ability : phenotype.resolvedAbilities()) {
            if (!ability.expressed() || !ability.executedByExecutor()) {
                continue;
            }
            AbilitySpec spec = AbilityRegistry.get(ability.id());
            if (spec == null || spec.trigger() != AbilityTrigger.EVENT || !spec.handlesEvent(normalizedEvent)) {
                continue;
            }
            candidates.add(ability);
        }
        if (candidates.isEmpty()) {
            return 0;
        }
        candidates.sort(Comparator.comparingInt((ResolvedAbility ability) -> {
            AbilitySpec spec = AbilityRegistry.get(ability.id());
            return spec == null ? 0 : spec.priority();
        }).reversed());
        int attempted = 0;
        Map<String, Object> data = eventData == null ? EMPTY_DATA : eventData;
        for (ResolvedAbility ability : candidates) {
            AbilitySpec spec = AbilityRegistry.get(ability.id());
            if (spec == null) {
                continue;
            }
            AbilityExecutionResult result = executeInternal(entity, profile, phenotype, ability, spec,
                    AbilityTrigger.EVENT, normalizedEvent, event, data, false);
            if (!result.code().equals("COOLDOWN") && !result.code().equals("CLIENT_SIDE")) {
                attempted++;
            }
            if (isEventCancelled(event)) {
                break;
            }
        }
        return attempted;
    }

    /** Active/explicit trigger API honoring cooldowns. */
    public static AbilityExecutionResult triggerActive(LivingEntity entity, String abilityId,
            Map<String, Object> data) {
        AbilityExecutionResult result = executeById(entity, abilityId, AbilityTrigger.ACTIVE, "active",
                data == null ? EMPTY_DATA : data, false);
        return result;
    }

    public static AbilityExecutionResult triggerActive(LivingEntity entity, String abilityId) {
        return triggerActive(entity, abilityId, EMPTY_DATA);
    }

    /** Test/admin helper: invokes one expressed ability once, bypassing cooldown. */
    public static AbilityExecutionResult executeNow(LivingEntity entity, String abilityId) {
        return executeById(entity, abilityId, AbilityTrigger.ACTIVE, "forced", EMPTY_DATA, true);
    }

    private static AbilityExecutionResult executeById(LivingEntity entity, String abilityId,
            AbilityTrigger trigger, String eventId, Map<String, Object> data, boolean ignoreCooldown) {
        if (!serverSide(entity)) {
            return AbilityExecutionResult.skipped("CLIENT_SIDE");
        }
        if (entity == null || !entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return AbilityExecutionResult.skipped("NO_PROFILE");
        }
        GeneticProfile profile = entity.getData(ModAttachments.GENETIC_PROFILE.get());
        ResolvedPhenotype phenotype = PhenotypeRuntime.of(entity, profile);
        if (phenotype == null) {
            return AbilityExecutionResult.skipped("NO_PHENOTYPE");
        }
        String id = AbilityExecutionRegistry.normalizeAbilityId(abilityId);
        ResolvedAbility resolved = phenotype.ability(id);
        AbilitySpec spec = AbilityRegistry.get(id);
        if (resolved == null || !resolved.expressed()) {
            return AbilityExecutionResult.skipped("NOT_EXPRESSED");
        }
        if (spec == null) {
            return AbilityExecutionResult.failed("ABILITY_UNREGISTERED");
        }
        return executeInternal(entity, profile, phenotype, resolved, spec, trigger, eventId, null, data,
                ignoreCooldown);
    }

    private static AbilityExecutionResult executeInternal(LivingEntity entity, GeneticProfile profile,
            ResolvedPhenotype phenotype, ResolvedAbility resolved, AbilitySpec spec, AbilityTrigger trigger,
            String eventId, Object event, Map<String, Object> data, boolean ignoreCooldown) {
        if (!AbilityPolicy.canExecuteOnSide(entity.level().isClientSide())) {
            return AbilityExecutionResult.skipped("CLIENT_SIDE");
        }
        if (resolved == null || !resolved.expressed()) {
            return AbilityExecutionResult.skipped("NOT_EXPRESSED");
        }
        String id = spec.id();
        if (!isAbilityEnabled(id)) {
            return AbilityExecutionResult.skipped("ABILITY_DISABLED");
        }
        AbilityExecutionRegistry.ResolvedExecutor resolvedExecutor = AbilityExecutionRegistry.resolveExecutor(id, spec);
        if (resolvedExecutor.kind() == AbilityExecutionRegistry.ResolutionKind.CANCELED) {
            return AbilityExecutionResult.skipped("ABILITY_CANCELLED");
        }
        SpeciesAbilityAdapterRegistry.SupportResult support = SpeciesAbilityAdapterRegistry.checkSupport(
                phenotype.speciesId(), id, resolved.sources());
        if (!support.supported()) {
            recordThrottledDiagnostic(support.code(), id, entity, support.detail());
            return AbilityExecutionResult.skipped(support.code());
        }
        if (!PhenotypeRuntime.canExecute(entity, profile, id)) {
            return AbilityExecutionResult.skipped("ABILITY_HOOK_BLOCKED");
        }
        AbilityRuntimeState state = profile.abilityRuntime();
        if (!ignoreCooldown && !state.isReady(id)) {
            return AbilityExecutionResult.skipped("COOLDOWN");
        }
        ServerLevel level = entity.level() instanceof ServerLevel serverLevel ? serverLevel : null;
        if (level == null) {
            return AbilityExecutionResult.skipped("CLIENT_SIDE");
        }
        long gameTime = level.getGameTime();
        AbilityRuntimeHost host = new AbilityRuntimeHost(entity, level, profile, phenotype, event, data);
        Map<String, String> parameters = new LinkedHashMap<>(SpeciesAbilityAdapterRegistry.mergedParameters(
                phenotype.speciesId(), id, spec));
        // Existing common config values remain authoritative unless a species adapter explicitly
        // overrode that parameter for this host.
        for (Map.Entry<String, String> entry : new ArrayList<>(parameters.entrySet())) {
            if (!java.util.Objects.equals(entry.getValue(), spec.param(entry.getKey(), null))) {
                continue;
            }
            String configValue = host.parameterOverride(id, entry.getKey());
            if (configValue != null) {
                parameters.put(entry.getKey(), configValue);
            }
        }
        AbilityExecutionContext context = new AbilityExecutionContext(host, phenotype, resolved, spec, trigger,
                eventId, java.util.Collections.unmodifiableMap(parameters), gameTime);
        AbilityExecutionResult result;
        if (resolvedExecutor.kind() == AbilityExecutionRegistry.ResolutionKind.MISSING) {
            result = AbilityExecutionResult.failed("ABILITY_EXECUTOR_MISSING");
        } else if (resolvedExecutor.kind() == AbilityExecutionRegistry.ResolutionKind.LEGACY_EFFECT) {
            result = executeLegacyEffect(entity, resolvedExecutor, resolved, id, data);
        } else {
            try {
                result = resolvedExecutor.executor().execute(context);
                if (result == null) {
                    result = AbilityExecutionResult.failed("NULL_RESULT");
                }
            } catch (Throwable throwable) {
                result = AbilityExecutionResult.failed("ABILITY_EXECUTOR_EXCEPTION",
                        throwable.getClass().getSimpleName() + ": " + throwable.getMessage());
            }
        }
        int cooldownTicks = host.cooldownOverride(id, spec.cooldownTicks());
        if (result.failed()) {
            state.recordRun(id, trigger, eventId, result, gameTime);
            state.setCooldown(id, Math.max(cooldownTicks, 20));
            recordThrottledDiagnostic(result.code(), id, entity, result.message());
        } else {
            state.recordRun(id, trigger, eventId, result, gameTime);
            if (cooldownTicks > 0) {
                state.setCooldown(id, cooldownTicks);
            }
        }
        return result;
    }

    private static AbilityExecutionResult executeLegacyEffect(LivingEntity entity,
            AbilityExecutionRegistry.ResolvedExecutor resolvedExecutor, ResolvedAbility resolved,
            String abilityId, Map<String, Object> data) {
        try {
            ResolvedEffect synthetic = new ResolvedEffect("ability", abilityId, 1.0F, EffectCombineRule.UNIQUE, 0,
                    resolved.sources(), resolvedExecutor.executorId());
            Map<String, Object> contextData = new LinkedHashMap<>();
            if (data != null) {
                contextData.putAll(data);
            }
            contextData.put("ability", abilityId);
            contextData.put("effect", synthetic);
            boolean dispatched = EffectExecutorRegistry.execute(resolvedExecutor.executorId(),
                    new EffectExecutionContext(entity, contextData), synthetic);
            return dispatched ? AbilityExecutionResult.success("LEGACY_EFFECT_EXECUTED")
                    : AbilityExecutionResult.failed("ABILITY_EXECUTOR_MISSING");
        } catch (Throwable throwable) {
            return AbilityExecutionResult.failed("ABILITY_EXECUTOR_EXCEPTION",
                    throwable.getClass().getSimpleName() + ": " + throwable.getMessage());
        }
    }

    private static boolean serverSide(LivingEntity entity) {
        return entity != null && AbilityPolicy.canExecuteOnSide(entity.level().isClientSide());
    }

    private static boolean isEventCancelled(Object event) {
        if (event instanceof net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent damage) {
            return damage.isCanceled();
        }
        if (event instanceof net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract interact) {
            return interact.isCanceled();
        }
        return false;
    }

    private static void recordThrottledDiagnostic(String code, String abilityId, LivingEntity entity,
            String message) {
        long gameTime = entity.level() == null ? 0L : entity.level().getGameTime();
        String ref = "#" + entity.getId();
        if (AbilityDiagnosticLog.shouldLog(code + "|" + abilityId + "|" + ref, gameTime, 200L)) {
            AbilityDiagnosticLog.record(new AbilityDiagnosticEntry(code, abilityId, ref,
                    message == null ? "" : message, gameTime));
            if ("ABILITY_EXECUTOR_EXCEPTION".equals(code) || "NULL_RESULT".equals(code)
                    || "DROP_FAILED".equals(code)) {
                GeneCore.LOGGER.warn("Ability {} failed on {}: {} {}", abilityId, ref, code, message);
            }
        }
    }
}
