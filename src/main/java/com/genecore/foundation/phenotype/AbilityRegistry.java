package com.genecore.foundation.phenotype;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.genecore.foundation.ability.AbilityExecutionRegistry;
import com.genecore.foundation.ability.AbilityTrigger;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;

/**
 * Central ability definitions. Every built-in ability now carries an explicit trigger, cooldown,
 * priority, event subscription set and parameters, and is backed by a registered executor.
 * Addons can still register declared-only abilities; the resolver honestly marks them
 * {@code ABILITY_NOT_EXECUTABLE} instead of pretending they work.
 */
public final class AbilityRegistry {
    private static final Map<String, AbilitySpec> ABILITIES = new LinkedHashMap<>();
    private static final Set<String> EXTENSION_IDS = new LinkedHashSet<>();
    private static final Map<String, String> CONTRIBUTIONS = new LinkedHashMap<>();
    private static final Map<String, String> OWNERS = new LinkedHashMap<>();
    private static volatile boolean frozen = false;
    private static volatile long version = 1;

    static {
        ContributionRegistry.registerCleanupHook(AbilityRegistry::removeExtension);
        ContributionRegistry.registerContributionCleanupHook(AbilityRegistry::removeContribution);
        ContributionRegistry.registerChangeListener(AbilityRegistry::bumpVersion);
        // --- core production / interaction / defense abilities ---
        registerBuiltin(AbilitySpec.builder("lay_egg", "genecore:lay_egg")
                .trigger(AbilityTrigger.PERIODIC).cooldown(200).priority(10)
                .param("chance", 0.08).param("item", "minecraft:egg")
                .param("sound", "minecraft:entity.chicken.egg").build());
        registerBuiltin(AbilitySpec.builder("milk_production", "genecore:milk_production")
                .trigger(AbilityTrigger.EVENT).event("player_interact").priority(30)
                .param("container", "minecraft:bucket").param("result", "minecraft:milk_bucket")
                .param("player_cooldown", 20).param("sound", "minecraft:entity.cow.milk").build());
        registerBuiltin(AbilitySpec.builder("wool_growth", "genecore:wool_growth")
                .trigger(AbilityTrigger.EVENT).event("player_interact").priority(20)
                .param("tool", "minecraft:shears").param("item", "minecraft:white_wool")
                .param("min_count", 1).param("max_count", 3).param("player_cooldown", 60)
                .param("sound", "minecraft:entity.sheep.shear").build());
        registerBuiltin(AbilitySpec.builder("trade", "genecore:trade")
                .trigger(AbilityTrigger.EVENT).event("player_interact").priority(10).build());
        registerBuiltin(AbilitySpec.builder("toxic_spines", "genecore:toxic_spines")
                .trigger(AbilityTrigger.EVENT).event("incoming_damage").priority(20)
                .param("effect", "minecraft:poison").param("duration", 80).param("amplifier", 0).build());
        registerBuiltin(AbilitySpec.builder("thorn_reflect", "genecore:thorn_reflect")
                .trigger(AbilityTrigger.EVENT).event("incoming_damage").priority(30)
                .param("damage", 1.0D).param("cap_by_incoming", true).build());
        registerBuiltin(AbilitySpec.builder("cold_resistance", "genecore:cold_resistance")
                .trigger(AbilityTrigger.PERIODIC).cooldown(40).priority(20)
                .param("effect", "minecraft:resistance").param("duration", 100).param("amplifier", 0)
                .param("freeze_reduction", 2).param("max_biome_temperature", 0.15D).build());
        registerBuiltin(AbilitySpec.builder("luminous_night_glow", "genecore:luminous_night_glow")
                .trigger(AbilityTrigger.PERIODIC).cooldown(60).priority(10)
                .param("particle", "minecraft:glow").param("count", 1).param("max_block_light", 7).build());
        registerBuiltin(AbilitySpec.builder("photosynthesis", "genecore:production_settlement")
                .trigger(AbilityTrigger.STATE_CHANGE).priority(10)
                .param("biomass_per_cycle", 2).param("water_per_cycle", 1).build());
        registerBuiltin(AbilitySpec.builder("water_fixation", "genecore:production_settlement")
                .trigger(AbilityTrigger.STATE_CHANGE).priority(10)
                .param("water_per_cycle", 0).build());

        // --- previously declared-only abilities, now all wired ---
        registerBuiltin(AbilitySpec.builder("wall_climb", "genecore:wall_climb")
                .trigger(AbilityTrigger.PERIODIC).cooldown(1).priority(10)
                .param("climb_velocity", 0.2D).build());
        registerBuiltin(AbilitySpec.builder("water_breathing", "genecore:water_breathing")
                .trigger(AbilityTrigger.PERIODIC).cooldown(100).priority(10)
                .param("effect", "minecraft:water_breathing").param("duration", 120).build());
        registerBuiltin(AbilitySpec.builder("dim_camouflage", "genecore:dim_camouflage")
                .trigger(AbilityTrigger.PERIODIC).cooldown(20).priority(10)
                .param("effect", "minecraft:invisibility").param("duration", 45)
                .param("require_crouch", true).build());
        registerBuiltin(AbilitySpec.builder("growth_rate", "genecore:growth_rate")
                .trigger(AbilityTrigger.PERIODIC).cooldown(20).priority(10)
                .param("extra_age_ticks", 1).build());
        registerBuiltin(AbilitySpec.builder("litter_size_plus_one", "genecore:litter_size_plus_one")
                .trigger(AbilityTrigger.EVENT).event("offspring_born").priority(50)
                .param("extra_offspring", 1).build());
        registerBuiltin(AbilitySpec.builder("heat_resistance", "genecore:heat_resistance")
                .trigger(AbilityTrigger.PERIODIC).cooldown(100).priority(10)
                .param("effect", "minecraft:fire_resistance").param("duration", 120).build());
        registerBuiltin(AbilitySpec.builder("poison_immunity", "genecore:poison_immunity")
                .trigger(AbilityTrigger.PERIODIC).cooldown(10).priority(10)
                .param("effect", "minecraft:poison").build());
        registerBuiltin(AbilitySpec.builder("pheromone_call", "genecore:pheromone_call")
                .trigger(AbilityTrigger.PERIODIC).cooldown(100).priority(10)
                .param("radius", 12.0D).param("speed", 1.0D).build());
        registerBuiltin(AbilitySpec.builder("ore_sense", "genecore:ore_sense")
                .trigger(AbilityTrigger.PERIODIC).cooldown(100).priority(10)
                .param("radius", 8.0D).build());
        registerBuiltin(AbilitySpec.builder("adrenaline_rush", "genecore:adrenaline_rush")
                .trigger(AbilityTrigger.EVENT).event("incoming_damage").cooldown(600).priority(5)
                .param("health_threshold", 0.5D).param("duration", 100).param("amplifier", 0)
                .param("effect", "minecraft:speed").param("secondary_effect", "minecraft:strength").build());
        registerBuiltin(AbilitySpec.builder("emergency_molt", "genecore:emergency_molt")
                .trigger(AbilityTrigger.EVENT).event("incoming_damage").cooldown(6000).priority(100)
                .param("heal", 4.0D).param("duration", 100)
                .param("effect", "minecraft:resistance").param("secondary_effect", "minecraft:speed").build());
        registerBuiltin(AbilitySpec.builder("echolocation", "genecore:echolocation")
                .trigger(AbilityTrigger.PERIODIC).cooldown(100).priority(10)
                .param("radius", 16.0D).param("glow_duration", 100).build());
        registerBuiltin(AbilitySpec.builder("static_discharge", "genecore:static_discharge")
                .trigger(AbilityTrigger.EVENT).event("incoming_damage").cooldown(60).priority(10)
                .param("chance", 0.35D).param("damage", 1.0D).build());
        registerBuiltin(AbilitySpec.builder("intimidate", "genecore:intimidate")
                .trigger(AbilityTrigger.EVENT).event("attack_landed").cooldown(200).priority(20)
                .param("effect", "minecraft:weakness").param("secondary_effect", "minecraft:slowness")
                .param("duration", 100).param("amplifier", 0).build());
        registerBuiltin(AbilitySpec.builder("fall_cushion", "genecore:fall_cushion")
                .trigger(AbilityTrigger.EVENT).event("incoming_damage").priority(60)
                .param("damage_multiplier", 0.5D).build());
        registerBuiltin(AbilitySpec.builder("venom_bite", "genecore:venom_bite")
                .trigger(AbilityTrigger.EVENT).event("attack_landed").cooldown(40).priority(30)
                .param("effect", "minecraft:poison").param("duration", 100).param("amplifier", 0).build());
        registerBuiltin(AbilitySpec.builder("hardy", "genecore:hardy")
                .trigger(AbilityTrigger.EVENT).event("incoming_damage").priority(40)
                .param("damage_multiplier", 0.9D).build());
    }

    private AbilityRegistry() {
    }

    private static synchronized void bumpVersion() {
        version++;
    }

    private static boolean active(String id) {
        String contribution = CONTRIBUTIONS.get(id);
        if (contribution != null && !contribution.isEmpty()) {
            return ContributionRegistry.isActive(contribution);
        }
        String extension = OWNERS.get(id);
        return extension == null || extension.isEmpty() || ExtensionRegistry.isActive(extension);
    }

    public static synchronized void removeExtension(String extensionId) {
        boolean changed = false;
        for (String id : new ArrayList<>(EXTENSION_IDS)) {
            if (extensionId.equals(OWNERS.get(id))) {
                ABILITIES.remove(id);
                EXTENSION_IDS.remove(id);
                CONTRIBUTIONS.remove(id);
                OWNERS.remove(id);
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    public static synchronized void removeContribution(String contributionId) {
        boolean changed = false;
        for (String id : new ArrayList<>(EXTENSION_IDS)) {
            if (contributionId.equals(CONTRIBUTIONS.get(id))) {
                ABILITIES.remove(id);
                EXTENSION_IDS.remove(id);
                CONTRIBUTIONS.remove(id);
                OWNERS.remove(id);
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    private static synchronized void registerBuiltin(AbilitySpec spec) {
        ABILITIES.put(spec.id(), spec);
    }

    public static synchronized AbilitySpec registerExtension(String ownerNamespace, AbilitySpec spec) {
        return registerExtension(ownerNamespace, "", "", spec);
    }

    public static synchronized AbilitySpec registerExtension(String ownerNamespace, String extensionId,
            String contributionId, AbilitySpec spec) {
        if (frozen) {
            throw new IllegalStateException("ability registry is frozen");
        }
        if (spec == null) {
            throw new IllegalArgumentException("ability spec must not be null");
        }
        String owner = ownerNamespace == null ? "" : ownerNamespace.trim().toLowerCase(Locale.ROOT);
        String id = spec.id();
        if (id.indexOf(':') < 0 && !owner.isBlank()) {
            id = owner + ":" + id;
            spec = spec.withDisplayKeys(
                    spec.displayKey().equals("ability.genecore." + spec.id()) ? "ability." + owner + "." + spec.id()
                            : spec.displayKey(),
                    spec.descriptionKey().equals("ability.genecore." + spec.id() + ".desc")
                            ? "ability." + owner + "." + spec.id() + ".desc" : spec.descriptionKey());
        }
        if (id.indexOf(':') < 0) {
            throw new IllegalArgumentException("extension ability id must be namespaced: " + id);
        }
        if (ABILITIES.containsKey(id)) {
            throw new IllegalArgumentException("ability already registered: " + id);
        }
        String executorId = spec.executorId();
        if (!executorId.isEmpty() && executorId.indexOf(':') < 0 && !owner.isBlank()) {
            executorId = owner + ":" + executorId;
        }
        AbilitySpec normalized = new AbilitySpec(id, spec.displayKey(), spec.descriptionKey(), spec.executable(),
                executorId, spec.trigger(), spec.cooldownTicks(), spec.priority(), spec.eventIds(), spec.parameters());
        ABILITIES.put(id, normalized);
        EXTENSION_IDS.add(id);
        if (extensionId != null && !extensionId.isBlank()) {
            OWNERS.put(id, extensionId);
        }
        if (contributionId != null && !contributionId.isBlank()) {
            CONTRIBUTIONS.put(id, contributionId);
        }
        version++;
        return normalized;
    }

    public static synchronized AbilitySpec get(String id) {
        if (id == null) {
            return null;
        }
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        return active(normalized) ? ABILITIES.get(normalized) : null;
    }

    public static synchronized Collection<AbilitySpec> all() {
        ArrayList<AbilitySpec> result = new ArrayList<>();
        for (Map.Entry<String, AbilitySpec> entry : ABILITIES.entrySet()) {
            if (active(entry.getKey())) {
                result.add(entry.getValue());
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static synchronized List<String> ids() {
        ArrayList<String> result = new ArrayList<>();
        for (String id : ABILITIES.keySet()) {
            if (active(id)) {
                result.add(id);
            }
        }
        return List.copyOf(result);
    }

    public static synchronized long version() {
        return version;
    }

    /** Builds the final resolved ability for an expressed ability id. */
    public static ResolvedAbility resolve(String abilityId, List<String> sources,
            List<PhenotypeDiagnostic> diagnostics) {
        String id = abilityId == null ? "" : abilityId.trim().toLowerCase(Locale.ROOT);
        AbilitySpec spec = get(id);
        if (spec == null) {
            if (diagnostics != null) {
                diagnostics.add(new PhenotypeDiagnostic("ABILITY_UNREGISTERED", id,
                        "ability is not registered; expressed as data but has no executor", id));
            }
            return new ResolvedAbility(id, true, false, "", "ability.genecore." + id,
                    sources, "ABILITY_UNREGISTERED");
        }
        boolean executable = spec.executable();
        String diagnostic = executable ? "" : "ABILITY_NOT_EXECUTABLE";
        if (executable) {
            AbilityExecutionRegistry.Binding binding = AbilityExecutionRegistry.effectiveBinding(id);
            if (binding != null && binding.kind() == AbilityExecutionRegistry.BindingKind.CANCEL) {
                executable = false;
                diagnostic = "ABILITY_CANCELLED";
            } else if (!AbilityExecutionRegistry.hasAvailableExecutor(id, spec.executorId())) {
                executable = false;
                diagnostic = "ABILITY_EXECUTOR_MISSING";
            }
        }
        if (!executable && diagnostics != null) {
            diagnostics.add(new PhenotypeDiagnostic(diagnostic, id,
                    "ABILITY_NOT_EXECUTABLE".equals(diagnostic)
                            ? "ability is defined but no runtime executor is wired"
                            : "ABILITY_CANCELLED".equals(diagnostic)
                                    ? "ability execution was cancelled by an extension override"
                                    : "ability executor is not registered",
                    id));
        }
        return new ResolvedAbility(id, true, executable, spec.executorId(), spec.displayKey(),
                sources, diagnostic);
    }

    public static synchronized void freeze() {
        frozen = true;
    }

    public static synchronized void resetExtensions() {
        for (String id : EXTENSION_IDS) {
            ABILITIES.remove(id);
        }
        EXTENSION_IDS.clear();
        CONTRIBUTIONS.clear();
        OWNERS.clear();
        frozen = false;
        version++;
    }

    static final class Snapshot {
        private final Map<String, AbilitySpec> abilities;
        private final Set<String> extensionIds;
        private final Map<String, String> contributions;
        private final Map<String, String> owners;
        private final boolean frozen;
        private final long version;

        private Snapshot(Map<String, AbilitySpec> abilities, Set<String> extensionIds,
                Map<String, String> contributions, Map<String, String> owners, boolean frozen, long version) {
            this.abilities = new LinkedHashMap<>(abilities);
            this.extensionIds = new LinkedHashSet<>(extensionIds);
            this.contributions = new LinkedHashMap<>(contributions);
            this.owners = new LinkedHashMap<>(owners);
            this.frozen = frozen;
            this.version = version;
        }
    }

    static synchronized Snapshot snapshotState() {
        return new Snapshot(ABILITIES, EXTENSION_IDS, CONTRIBUTIONS, OWNERS, frozen, version);
    }

    static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        ABILITIES.clear();
        ABILITIES.putAll(snapshot.abilities);
        EXTENSION_IDS.clear();
        EXTENSION_IDS.addAll(snapshot.extensionIds);
        CONTRIBUTIONS.clear();
        CONTRIBUTIONS.putAll(snapshot.contributions);
        OWNERS.clear();
        OWNERS.putAll(snapshot.owners);
        frozen = snapshot.frozen;
        version = snapshot.version;
    }
}
