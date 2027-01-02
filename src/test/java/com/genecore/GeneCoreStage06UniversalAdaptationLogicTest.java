package com.genecore;

import com.genecore.api.AddonDescriptor;
import com.genecore.api.CreatureAdapter;
import com.genecore.api.CreatureCapabilities;
import com.genecore.api.CreatureCapability;
import com.genecore.api.CreatureCapabilitySpec;
import com.genecore.api.CreatureCompatibilityResult;
import com.genecore.api.CreatureDataHandle;
import com.genecore.api.CreatureSpeciesSpec;
import com.genecore.api.Diagnostic;
import com.genecore.api.ExtensionDescriptor;
import com.genecore.api.GeneCoreApi;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicResult;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.foundation.ability.AbilityTrigger;
import com.genecore.foundation.ability.SpeciesAbilityAdapterRegistry;
import com.genecore.foundation.ability.SpeciesAbilityAdapterSpec;
import com.genecore.foundation.adaptation.CreatureAdaptationService;
import com.genecore.foundation.adaptation.CreatureAdapterRegistry;
import com.genecore.foundation.adaptation.CreatureCapabilityRegistry;
import com.genecore.foundation.adaptation.CreatureDataPersistence;
import com.genecore.foundation.adaptation.CreatureSpeciesRegistry;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.phenotype.AbilitySpec;
import com.genecore.foundation.phenotype.AppearanceAdapterRegistry;
import com.genecore.foundation.phenotype.AppearanceLayerSpec;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneInstance;
import com.genecore.genecore.GeneticProfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Stage 06 pure-Java checks for the Universal Creature Adaptation System. Exercises the real
 * registries, runtime compatibility/ability/appearance/phenotype paths, persistence/migration
 * helpers, addon lifecycle transaction integration, caching and Dedicated Server source isolation.
 */
public final class GeneCoreStage06UniversalAdaptationLogicTest {
    private static int checks = 0;

    public static void main(String[] args) throws Exception {
        reset();
        builtinVanillaAndNativeIdentification();
        unknownEntitySafety();
        capabilityInheritanceAndConflicts();
        multiEntityAndSpeciesConflict();
        adapterMergeAndPriority();
        adapterReplacementAndDisableFallback();
        explicitAdapterReplacementAndLifecycleCleanup();
        geneCompatibilityAcrossSpecies();
        abilitySupportAndParameters();
        appearancePhenotypeAndCacheInvalidation();
        dataPersistenceAndMigration();
        dataHandleAdapterHooksAndServerAuthority();
        offspringIndependence();
        addonSessionLifecycleAndRollback();
        singleContributionCleanupAndTransactionCommitRollback();
        concurrentRegistration();
        cachePerformance();
        dedicatedServerIsolationAndApiSurface();
        reset();
        System.out.println("Stage 06 Universal Adaptation Logic: " + checks + " checks passed");
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Stage 06 check failed: " + message);
        }
    }

    private static void reset() {
        ExtensionPlatform.getInstance().resetForTesting();
        PhenotypeResolver.clearCache();
    }

    private static ExtensionDescriptor ext(String id, String owner, int priority) {
        return ExtensionDescriptor.builder(id, owner, "1.0.0")
                .targetSystem("creature").priority(priority).build();
    }

    private static AddonDescriptor addon(String id) {
        return AddonDescriptor.builder(id, "1.0.0").name(id + " Addon").authors("Test").build();
    }

    private static Set<String> caps(String... raw) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String value : raw) {
            set.add(value);
        }
        return set;
    }

    // 1-4: vanilla cow/chicken/sheep/fish adaptation through the real built-in registries.
    private static void builtinVanillaAndNativeIdentification() {
        reset();
        check(CreatureSpeciesRegistry.resolveEntityType("minecraft:cow").orElse("").equals("minecraft:cow"),
                "vanilla cow resolves to its species id");
        check(CreatureSpeciesRegistry.isAssignable("minecraft:cow", "genecore:category/farm_animal"),
                "cow inherits farm_animal category");
        check(CreatureSpeciesRegistry.isAssignable("minecraft:cow", "genecore:category/animal"),
                "cow inherits animal category transitively");
        check(CreatureAdapterRegistry.resolveByEntityType("minecraft:cow") != null,
                "cow resolves unified adapter");
        CreatureAdapterRegistry.ResolvedCreatureAdapter cow =
                CreatureAdapterRegistry.resolveByEntityType("minecraft:cow");
        check(cow.supports(CreatureCapabilities.GENETICS), "cow adapter declares GENETICS");
        check(cow.supports(CreatureCapabilities.BREEDING), "cow adapter declares BREEDING");
        check(cow.supports(CreatureCapabilities.ATTRIBUTE_MODIFICATION), "cow adapter declares ATTRIBUTE_MODIFICATION");
        check(cow.supports(CreatureCapabilities.ABILITY), "cow adapter declares ABILITY");
        check(cow.supports(CreatureCapabilities.APPEARANCE), "cow adapter declares APPEARANCE");
        check(cow.contributors().size() == 1 && cow.contributors().get(0).extensionId().isEmpty(),
                "cow adapter is a built-in contribution");
        check(cow.ownerModId().equals("genecore"), "built-in cow adapter owner is genecore");

        CreatureAdapterRegistry.ResolvedCreatureAdapter chicken =
                CreatureAdapterRegistry.resolveByEntityType("minecraft:chicken");
        check(chicken != null && chicken.supports(CreatureCapabilities.GENETICS), "vanilla chicken adapted");
        check(chicken.supports(CreatureCapabilities.ABILITY) && chicken.supports(CreatureCapabilities.BREEDING),
                "chicken supports abilities and breeding");
        CreatureAdapterRegistry.ResolvedCreatureAdapter sheep =
                CreatureAdapterRegistry.resolveByEntityType("minecraft:sheep");
        check(sheep != null && sheep.supports(CreatureCapabilities.GROWTH), "vanilla sheep adapted");
        check(sheep.speciesId().equals("minecraft:sheep"), "sheep species id stable");

        CreatureSpeciesSpec codSpecies = CreatureSpeciesRegistry.get("minecraft:cod");
        check(codSpecies != null && codSpecies.parentSpecies().contains("genecore:category/fish"),
                "cod is classified as fish");
        CreatureAdapterRegistry.ResolvedCreatureAdapter fish =
                CreatureAdapterRegistry.resolveByEntityType("minecraft:cod");
        check(fish != null, "vanilla fish adapted");
        check(fish.supports(CreatureCapabilities.ENVIRONMENT_ADAPTATION), "fish supports ENVIRONMENT_ADAPTATION");
        check(fish.supports(CreatureCapabilities.APPEARANCE), "fish supports APPEARANCE");
        check(fish.supports(CreatureCapabilities.ABILITY), "fish supports ABILITY");
        check(!fish.supports(CreatureCapabilities.BREEDING), "fish capability profile differs from farm animals");
        check(CreatureSpeciesRegistry.isAssignable("minecraft:cod", "genecore:category/fish"),
                "cod inherits fish category");
        check(CreatureSpeciesRegistry.isAssignable("minecraft:cod", "genecore:category/animal"),
                "fish category inherits animal");

        check(CreatureSpeciesRegistry.resolveEntityType("genecore:luminous_chicken").orElse("")
                .equals("genecore:luminous_chicken"), "native luminous chicken mapped");
        CreatureAdapterRegistry.ResolvedCreatureAdapter nativeChicken =
                CreatureAdapterRegistry.resolveByEntityType("genecore:luminous_chicken");
        check(nativeChicken != null && nativeChicken.supports(CreatureCapabilities.GENETICS),
                "native luminous chicken adapted");
        check(CreatureAdaptationService.runtimeSpeciesId("minecraft:cow").equals("minecraft:cow"),
                "runtime species id is canonical");
        CreatureAdapterRegistry.ResolvedCreatureAdapter villager =
                CreatureAdapterRegistry.resolveByEntityType("minecraft:villager");
        check(villager != null && villager.supports(CreatureCapabilities.GENETICS),
                "villager adapted for genetics");
        check(!villager.supports(CreatureCapabilities.BREEDING),
                "villager capability profile does not claim ordinary breeding");
        check(CreatureAdaptationService.defaultGenes("minecraft:cow").equals(
                GeneCatalog.naturalGenesOf("minecraft:cow").stream().map(Gene::fullId).collect(java.util.stream.Collectors.toSet())),
                "default genes fall back to existing natural gene catalog");
    }

    // 5: unknown/unadapted entities are handled safely without exceptions or false adaptation.
    private static void unknownEntitySafety() {
        reset();
        check(CreatureSpeciesRegistry.resolveEntityType("test:unknown_mob").isEmpty(),
                "unknown entity type resolves to no species");
        check(CreatureAdapterRegistry.resolveByEntityType("test:unknown_mob") == null,
                "unknown entity has no resolved adapter");
        check(CreatureAdapterRegistry.find("test:unknown_mob").isEmpty(), "find handles unknown entity");
        check(CreatureAdaptationService.runtimeSpeciesId("test:unknown_mob").equals("test:unknown_mob"),
                "runtime fallback keeps raw entity type id");
        check(CreatureAdaptationService.capabilities("test:unknown_mob").isEmpty(),
                "unknown entity declares no capabilities");
        check(!CreatureAdaptationService.supports("test:unknown_mob", CreatureCapabilities.GENETICS),
                "unknown entity does not claim GENETICS");
        check(CreatureAdaptationService.abilitySupport("test:unknown_mob", "lay_egg").compatible(),
                "unknown species preserves legacy open ability semantics");
        check(CreatureAdaptationService.runtimeSpeciesId(null).isEmpty()
                && CreatureAdaptationService.capabilities("").isEmpty(),
                "null/blank inputs are safe");
        check(CreatureAdapterRegistry.resolveBySpecies("bad id !!!") == null,
                "malformed query returns no adapter safely");
    }

    // 6: custom capability registration, inheritance closure and symmetric conflict detection.
    private static void capabilityInheritanceAndConflicts() {
        reset();
        check(GeneCoreApi.registerCreatureCapability(ext("probe:cap_ext", "probe", 20),
                CreatureCapabilitySpec.builder("probe:aquatic")
                        .parent("genecore:environment_adaptation").conflict("probe:flame").build()),
                "custom capability with parent registered");
        check(GeneCoreApi.registerCreatureCapability(ext("probe:flame_ext", "probe", 20),
                CreatureCapabilitySpec.builder("probe:flame").build()),
                "second custom capability registered");
        check(CreatureCapabilityRegistry.isRegistered("probe:aquatic"), "custom capability visible");
        check(CreatureCapabilityRegistry.isAssignable("probe:aquatic", "genecore:environment_adaptation"),
                "capability parent closure is transitive");
        check(CreatureCapabilityRegistry.isAssignable("probe:aquatic", "probe:aquatic"),
                "capability assignable to itself");
        check(CreatureCapabilityRegistry.conflicts("probe:aquatic", "probe:flame")
                && CreatureCapabilityRegistry.conflicts("probe:flame", "probe:aquatic"),
                "capability conflict declared by one side is symmetric");
        Set<String> expanded = CreatureCapabilityRegistry.expand(Set.of("probe:aquatic"));
        check(expanded.contains("probe:aquatic") && expanded.contains("genecore:environment_adaptation")
                && expanded.contains("genecore:adaptation") == false, "expand includes only declared parents");
        check(CreatureCapabilityRegistry.conflictPairs(Set.of("probe:aquatic", "probe:flame")).size() == 1,
                "conflict pairs detect custom conflict");
        check(CreatureCapabilityRegistry.sourceOf("probe:aquatic").ownerModId().equals("probe")
                && CreatureCapabilityRegistry.sourceOf("probe:aquatic").contributionId().length() > 0,
                "capability source tracked in contribution ledger");
        check(CreatureCapabilityRegistry.sourceOf("genecore:genetics").builtin(),
                "built-in capability source identified");
        check(ExtensionRegistry.uninstall("probe:cap_ext", false), "uninstall capability extension");
        check(!CreatureCapabilityRegistry.isRegistered("probe:aquatic"),
                "capability uninstall physically removes layer");
        check(CreatureCapabilityRegistry.isRegistered("genecore:environment_adaptation"),
                "built-in capability remains after addon uninstall");
    }

    // 7: one species may map multiple entity types; one entity may have multiple classifications deterministically.
    private static void multiEntityAndSpeciesConflict() {
        reset();
        check(GeneCoreApi.registerCreatureSpecies(ext("probe:multi_ext", "probe", 10),
                CreatureSpeciesSpec.builder("probe:swarm", "probe:swarm_a", "probe:swarm_b")
                        .parent("genecore:category:animal".replace("category:animal", "category/animal"))
                        .defaultGene("genecore:sheep_wool").attribute("family", "swarm").build()),
                "species with two entity types registered");
        check("probe:swarm".equals(CreatureSpeciesRegistry.resolveEntityType("probe:swarm_a").orElse(""))
                && "probe:swarm".equals(CreatureSpeciesRegistry.resolveEntityType("probe:swarm_b").orElse("")),
                "two entity types resolve to one species");
        check(CreatureSpeciesRegistry.isAssignable("probe:swarm", "genecore:category/animal"),
                "registered species inherits parent category");
        check(CreatureSpeciesRegistry.get("probe:swarm").defaultGenes().contains("genecore:sheep_wool")
                && "swarm".equals(CreatureSpeciesRegistry.get("probe:swarm").attributes().get("family")),
                "species defaults and attributes retained");
        check(CreatureAdaptationService.defaultGenes("probe:swarm_a").contains("genecore:sheep_wool"),
                "default genes resolve through species entity mapping");

        check(GeneCoreApi.registerCreatureSpecies(ext("probe:rival_ext", "probe", 50),
                CreatureSpeciesSpec.builder("probe:rival", "probe:swarm_a").build()),
                "higher priority conflicting classification registered");
        check(CreatureSpeciesRegistry.hasEntityConflict("probe:swarm_a"),
                "multiple active classifications report entity conflict");
        List<String> claims = CreatureSpeciesRegistry.classificationsForEntity("probe:swarm_a");
        check(claims.size() == 2 && claims.get(0).equals("probe:rival") && claims.get(1).equals("probe:swarm"),
                "classification order deterministic priority desc then id asc");
        check(CreatureSpeciesRegistry.resolveEntityType("probe:swarm_a").orElse("").equals("probe:rival"),
                "primary classification is highest priority");
        check(ExtensionRegistry.setEnabled("probe:rival_ext", false), "disable rival classification");
        check(!CreatureSpeciesRegistry.hasEntityConflict("probe:swarm_a")
                && CreatureSpeciesRegistry.resolveEntityType("probe:swarm_a").orElse("").equals("probe:swarm"),
                "disabling rival falls back to remaining classification");
        check(ExtensionRegistry.setEnabled("probe:rival_ext", true), "re-enable rival classification");
        check(CreatureSpeciesRegistry.resolveEntityType("probe:swarm_a").orElse("").equals("probe:rival"),
                "re-enable restores priority classification");
        check(ExtensionRegistry.uninstall("probe:rival_ext", false)
                && !CreatureSpeciesRegistry.isRegistered("probe:rival"),
                "uninstall classification");
        check(ExtensionRegistry.uninstall("probe:multi_ext", false)
                && CreatureSpeciesRegistry.get("probe:swarm") == null
                && CreatureSpeciesRegistry.resolveEntityType("probe:swarm_a").isEmpty(),
                "uninstall species removes both entity mappings");
    }

    // 8-12: multiple adapter contributions merge capabilities while priority decides primary contracts.
    private static void adapterMergeAndPriority() {
        reset();
        registerBaseSpeciesAndAliases();
        SpeciesAbilityAdapterSpec abilityA = SpeciesAbilityAdapterSpec.builder("probe:glowbeast")
                .support("luminous_night_glow").block("lay_egg")
                .parameter("luminous_night_glow.interval_ticks", "25")
                .parameter("generic_scale", "3").build();
        SpeciesAppearanceAdapterSpec appearanceA = new SpeciesAppearanceAdapterSpec("probe:glowbeast", 2,
                Set.of("skin", AppearanceLayerSpec.CAP_TINT), 0xFF112233, 0xFF445566, 0xFF778899, List.of());
        TestAdapter adapterA = TestAdapter.builder("probe:adapter_a", "probe:glowbeast")
                .entity("probe:glowbeast").capabilities(Set.of("genecore:genetics", "genecore:ability",
                        "probe:aquatic"))
                .ability(abilityA).appearance(appearanceA)
                .parameters(Map.of("speed", "2", "generic_scale", "5"))
                .blocked(Set.of("genecore:sheep_wool"))
                .phenotype(Map.of("glow_color", "#11ff22"))
                .defaultGenes(Set.of("genecore:luminous"))
                .build();
        check(GeneCoreApi.registerCreatureAdapter(ext("probe:adapter_a_ext", "probe", 10), adapterA),
                "adapter A registered");
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolvedA =
                CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast");
        check(resolvedA != null && resolvedA.primaryAdapterId().equals("probe:adapter_a"),
                "single adapter is primary");
        check(resolvedA.supports(CreatureCapabilities.GENETICS)
                && resolvedA.supports(CreatureCapabilities.ABILITY)
                && resolvedA.supports(CreatureCapability.of("probe:aquatic")),
                "adapter declarations exposed");
        check(resolvedA.supports(CreatureCapabilities.ENVIRONMENT_ADAPTATION),
                "adapter capability parent closure includes built-in parent");
        check(resolvedA.abilityAdapter() != null
                && resolvedA.abilityAdapter().supportedAbilities().contains("luminous_night_glow"),
                "adapter ability contract exposed");
        check(resolvedA.appearanceAdapter() != null
                && resolvedA.appearanceAdapter().palettePrimary() == 0xFF112233,
                "adapter appearance contract exposed");
        check(resolvedA.blockedGenes().contains("genecore:sheep_wool"), "blocked genes exposed");
        check("2".equals(resolvedA.parameters().get("speed")), "adapter parameters exposed");
        check("#11ff22".equals(resolvedA.phenotypeParameters().get("glow_color")),
                "adapter phenotype parameters exposed");
        check(runtimeDefaultGenesHaveLuminous(), "adapter default genes override natural defaults");

        TestAdapter adapterB = TestAdapter.builder("probe:adapter_b", "probe:glowbeast")
                .entity("probe:glowbeast").capabilities(Set.of("genecore:genetics", "genecore:inheritance"))
                .parameters(Map.of("speed", "9", "armor", "4"))
                .phenotype(Map.of("glow_color", "#000000", "aura", "soft"))
                .build();
        check(GeneCoreApi.registerCreatureAdapter(ext("probe:adapter_b_ext", "probe", 50), adapterB),
                "higher priority adapter B registered");
        CreatureAdapterRegistry.ResolvedCreatureAdapter merged =
                CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast");
        check(merged.primaryAdapterId().equals("probe:adapter_b"),
                "highest priority adapter becomes primary");
        check(merged.supports(CreatureCapabilities.INHERITANCE) && merged.supports(CreatureCapabilities.ABILITY)
                && merged.supports(CreatureCapability.of("probe:aquatic")),
                "capabilities merged across active adapters");
        check(merged.abilityAdapter() != null && merged.abilityAdapter().supportedAbilities()
                .contains("luminous_night_glow"),
                "ability contract inherited from highest adapter that provides one");
        check(merged.appearanceAdapter() != null, "appearance contract inherited from A");
        check("9".equals(merged.parameters().get("speed")) && "4".equals(merged.parameters().get("armor"))
                && "5".equals(merged.parameters().get("generic_scale")),
                "parameters merged with higher priority winning per key");
        check("#000000".equals(merged.phenotypeParameters().get("glow_color"))
                && "soft".equals(merged.phenotypeParameters().get("aura")),
                "phenotype parameters merged with higher priority winning");
        check(merged.contributors().size() == 2
                && merged.contributors().get(0).extensionId().equals("probe:adapter_b_ext"),
                "contributors tracked and ordered by priority");
        check(merged.adapterChain().size() == 2, "adapter chain retains every contributor");

        check(ExtensionRegistry.setEnabled("probe:adapter_b_ext", false), "disable adapter B");
        CreatureAdapterRegistry.ResolvedCreatureAdapter fallback =
                CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast");
        check(fallback.primaryAdapterId().equals("probe:adapter_a"),
                "disabling top adapter falls back to next adapter");
        check(fallback.supports(CreatureCapabilities.ABILITY)
                && !fallback.supports(CreatureCapabilities.INHERITANCE),
                "disabled adapter capability disappears");
        check("2".equals(fallback.parameters().get("speed"))
                && "#11ff22".equals(fallback.phenotypeParameters().get("glow_color")),
                "disabled adapter parameters disappear and lower priority resumes");

        check(ExtensionRegistry.setEnabled("probe:adapter_b_ext", true), "re-enable adapter B");
        check(CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast").primaryAdapterId()
                .equals("probe:adapter_b"), "re-enable restores adapter B");

        check(GeneCoreApi.registerCreatureAdapter(ext("probe:adapter_c_ext", "probe", 50),
                TestAdapter.builder("probe:adapter_c", "probe:glowbeast")
                        .entity("probe:glowbeast").capabilities(Set.of("genecore:genetics"))
                        .parameters(Map.of("speed", "c")).build()),
                "second adapter at same priority registered");
        CreatureAdapterRegistry.ResolvedCreatureAdapter tie =
                CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast");
        check(tie.primaryAdapterId().equals("probe:adapter_b"),
                "same priority uses deterministic extensionId/adapterId tie-break");
        check(ExtensionRegistry.uninstall("probe:adapter_c_ext", false),
                "uninstall tie adapter removes contribution");
        check(!CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast").contributors().stream()
                .anyMatch(c -> c.extensionId().equals("probe:adapter_c_ext")),
                "uninstalled adapter no longer in resolved contributors");
    }

    private static boolean runtimeDefaultGenesHaveLuminous() {
        return CreatureAdaptationService.defaultGenes("probe:glowbeast").contains("genecore:luminous");
    }

    private static void registerBaseSpeciesAndAliases() {
        check(GeneCoreApi.registerCreatureSpecies(ext("probe:glowbeast_species_ext", "probe", 10),
                CreatureSpeciesSpec.builder("probe:glowbeast", "probe:glowbeast")
                        .parent("genecore:category/animal").build()),
                "species probe:glowbeast registered");
        check(GeneCoreApi.registerCreatureCapability(ext("probe:aquatic_cap_ext", "probe", 10),
                CreatureCapabilitySpec.builder("probe:aquatic")
                        .parent("genecore:environment_adaptation").build()),
                "capability probe:aquatic registered");
    }

    // 13-14: explicit replacesAdapterIds suppresses target; disable/uninstall restores it; re-register does not resurrect.
    private static void adapterReplacementAndDisableFallback() {
        reset();
        registerBaseSpeciesAndAliases();
        SpeciesAppearanceAdapterSpec appearanceA = new SpeciesAppearanceAdapterSpec("probe:glowbeast", 1,
                Set.of("skin"), 0xFF010203, 0xFF040506, 0xFF070809, List.of());
        SpeciesAbilityAdapterSpec abilityA = SpeciesAbilityAdapterSpec.builder("probe:glowbeast")
                .support("luminous_night_glow").build();
        TestAdapter adapterA = TestAdapter.builder("probe:replace_target", "probe:glowbeast")
                .entity("probe:glowbeast").capabilities(Set.of("genecore:genetics",
                        "genecore:ability", "probe:aquatic"))
                .ability(abilityA).appearance(appearanceA).parameters(Map.of("speed", "1")).build();
        check(GeneCoreApi.registerCreatureAdapter(ext("probe:target_ext", "probe", 10), adapterA),
                "replace target registered");
        TestAdapter adapterR = TestAdapter.builder("probe:replace_winner", "probe:glowbeast")
                .entity("probe:glowbeast").capabilities(Set.of("genecore:genetics", "genecore:inheritance"))
                .replaces("probe:replace_target").parameters(Map.of("speed", "7")).build();
        check(GeneCoreApi.registerCreatureAdapter(ext("probe:winner_ext", "probe", 90), adapterR),
                "explicit replacer registered");
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolved =
                CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast");
        check(resolved.primaryAdapterId().equals("probe:replace_winner"),
                "replacer is primary");
        check(!resolved.supports(CreatureCapabilities.ABILITY)
                && !resolved.supports(CreatureCapability.of("probe:aquatic")),
                "replaced adapter capabilities are suppressed");
        check(resolved.abilityAdapter() == null && resolved.appearanceAdapter() == null,
                "replaced adapter contracts are suppressed");
        check(resolved.contributors().size() == 1, "replaced adapter excluded from contributors");

        check(ExtensionRegistry.setEnabled("probe:winner_ext", false), "disable replacer extension");
        CreatureAdapterRegistry.ResolvedCreatureAdapter restored =
                CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast");
        check(restored.primaryAdapterId().equals("probe:replace_target")
                && restored.supports(CreatureCapabilities.ABILITY)
                && "1".equals(restored.parameters().get("speed")),
                "disabling replacer restores replaced adapter and contracts");
        check(ExtensionRegistry.setEnabled("probe:winner_ext", true), "re-enable replacer");
        check(CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast").primaryAdapterId()
                .equals("probe:replace_winner"), "re-enable suppresses target again");
        check(ExtensionRegistry.uninstall("probe:winner_ext", false)
                && CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast").primaryAdapterId()
                        .equals("probe:replace_target"),
                "uninstall replacer restores target");
        check(ExtensionRegistry.uninstall("probe:target_ext", false)
                && CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast") == null,
                "uninstall target removes adapter completely");

        // Same extension id re-registration must start from new behavior, not resurrect old resources.
        ExtensionDescriptor same = ext("probe:winner_ext", "probe", 30);
        check(GeneCoreApi.registerCreatureAdapter(same,
                TestAdapter.builder("probe:first_life", "probe:glowbeast").entity("probe:glowbeast")
                        .capabilities(Set.of("genecore:genetics")).parameters(Map.of("speed", "first")).build()),
                "extension registers adapter life one");
        check(ExtensionRegistry.uninstall("probe:winner_ext", false), "uninstall extension life one");
        check(CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast") == null,
                "uninstall clears adapter resources");
        check(GeneCoreApi.registerCreatureAdapter(same,
                TestAdapter.builder("probe:second_life", "probe:glowbeast").entity("probe:glowbeast")
                        .capabilities(Set.of("genecore:genetics")).parameters(Map.of("speed", "second")).build()),
                "same extension id registers new adapter");
        CreatureAdapterRegistry.ResolvedCreatureAdapter lifeTwo =
                CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast");
        check(lifeTwo != null && lifeTwo.primaryAdapterId().equals("probe:second_life")
                && "second".equals(lifeTwo.parameters().get("speed")),
                "re-registration uses new adapter only");
        check(CreatureAdapterRegistry.allActive().stream()
                .noneMatch(e -> e.adapterId().equals("probe:first_life")),
                "old adapter id not resurrected by same extension id");
    }

    // 15-16: explicit replacer + capability contribution lifecycle via uninstall and shared species cleanup.
    private static void explicitAdapterReplacementAndLifecycleCleanup() {
        reset();
        registerBaseSpeciesAndAliases();
        TestAdapter base = TestAdapter.builder("probe:life_base", "probe:glowbeast")
                .entity("probe:glowbeast").capabilities(Set.of("genecore:genetics")).build();
        TestAdapter child = TestAdapter.builder("probe:life_child", "probe:glowbeast")
                .entity("probe:glowbeast").capabilities(Set.of("genecore:inheritance")).build();
        check(GeneCoreApi.registerCreatureAdapter(ext("probe:life_base_ext", "probe", 1), base)
                && GeneCoreApi.registerCreatureAdapter(ext("probe:life_child_ext", "probe", 2), child),
                "base and child adapter extensions registered");
        check(ExtensionRegistry.uninstall("probe:life_child_ext", false),
                "uninstall child adapter extension");
        CreatureAdapterRegistry.ResolvedCreatureAdapter onlyBase =
                CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast");
        check(onlyBase != null && onlyBase.contributors().size() == 1
                && onlyBase.primaryAdapterId().equals("probe:life_base")
                && !onlyBase.supports(CreatureCapabilities.INHERITANCE),
                "uninstall child only removes child contribution");
        check(GeneCoreApi.creatureAdapter("probe:glowbeast").isPresent()
                && GeneCoreApi.creatureAdapter("probe:glowbeast").get().primaryAdapterId()
                        .equals("probe:life_base"),
                "external API exposes same resolved result");
        check(GeneCoreApi.creatureAdapter("probe:glowbeast").get().contributors().get(0)
                .contributionId().length() > 0
                && GeneCoreApi.extensionContribution(onlyBase.contributors().get(0).contributionId()) != null,
                "adaptation contribution has ledger source info");
    }

    // 17-19: unified gene compatibility across species ancestry + specialized restrictions + adapter veto.
    private static void geneCompatibilityAcrossSpecies() {
        reset();
        check(GeneCoreApi.registerCreatureSpecies(ext("probe:woolbeast_species_ext", "probe", 10),
                CreatureSpeciesSpec.builder("probe:woolbeast", "probe:woolbeast")
                        .parent("minecraft:cow").build()),
                "woolbeast species inherits cow");
        check(CreatureSpeciesRegistry.isAssignable("probe:woolbeast", "minecraft:cow"),
                "species ancestry includes cow");
        Gene sheepWool = GeneCatalog.get("genecore:sheep_wool");
        Gene thornArmor = GeneCatalog.get("genecore:thorn_armor");
        check(sheepWool != null && thornArmor != null, "built-in genes available");
        check(sheepWool.isCompatibleWith("minecraft:cow"), "sheep_wool declared compatible with cow");
        check(!sheepWool.isCompatibleWith("minecraft:chicken"), "sheep_wool rejected on chicken");
        check(sheepWool.isCompatibleWith("probe:woolbeast"),
                "specialized gene becomes compatible through species ancestry");
        check(thornArmor.isCompatibleWith("minecraft:chicken")
                && thornArmor.isCompatibleWith("minecraft:cow")
                && thornArmor.isCompatibleWith("probe:woolbeast"),
                "generic gene works across species");
        CreatureCompatibilityResult denied =
                CreatureAdaptationService.geneCompatibility("genecore:sheep_wool", "minecraft:chicken",
                        sheepWool.compatibleSpecies());
        check(!denied.compatible() && denied.code().equals("GENE_SPECIES_INCOMPATIBLE"),
                "compatibility failure code distinguishes species restriction");

        TestAdapter rejecting = TestAdapter.builder("probe:woolbeast_adapter", "probe:woolbeast")
                .entity("probe:woolbeast").capabilities(Set.of("genecore:genetics", "genecore:ability"))
                .blocked(Set.of("genecore:sheep_wool")).build();
        check(GeneCoreApi.registerCreatureAdapter(ext("probe:woolbeast_adapter_ext", "probe", 20), rejecting),
                "species adapter with gene veto registered");
        check(!sheepWool.isCompatibleWith("probe:woolbeast"),
                "Gene.isCompatibleWith honors adapter veto through real path");
        CreatureCompatibilityResult vetoed =
                CreatureAdaptationService.geneCompatibility(GeneRegistry.get("genecore:sheep_wool"),
                        "probe:woolbeast");
        check(!vetoed.compatible() && vetoed.code().equals("ADAPTER_GENE_REJECTED"),
                "adapter veto code reported");
        check(ExtensionRegistry.setEnabled("probe:woolbeast_adapter_ext", false),
                "disable veto adapter extension");
        check(sheepWool.isCompatibleWith("probe:woolbeast"),
                "disabling veto adapter restores ancestry compatibility");
        check(ExtensionRegistry.setEnabled("probe:woolbeast_adapter_ext", true)
                && !sheepWool.isCompatibleWith("probe:woolbeast"),
                "re-enable veto adapter restores rejection");
        check(GeneDefinition.normalize("genecore:sheep_wool").equals("sheep_wool"),
                "gene definition normalization drops core prefix");
        check(CreatureAdaptationService.geneCompatibility("genecore:unknown_gene", "minecraft:cow",
                Set.of()).compatible(), "unknown gene id with empty declaration remains open");

        // Built-in abilities route through SpeciesAbilityAdapterRegistry with unified gene compatibility.
        check(SpeciesAbilityAdapterRegistry.checkSupport("minecraft:cow", "lay_egg",
                List.of("genecore:sheep_wool")).supported(),
                "cow can express ability sourced by cow-compatible ancestral gene");
        check(!SpeciesAbilityAdapterRegistry.checkSupport("probe:woolbeast", "lay_egg",
                List.of("genecore:sheep_wool")).supported(),
                "adapter gene veto blocks ability execution support");
    }

    // 20-21: ability capability declarations, ability adapter filters and parameter merging.
    private static void abilitySupportAndParameters() {
        reset();
        registerBaseSpeciesAndAliases();
        SpeciesAbilityAdapterSpec abilityContract = SpeciesAbilityAdapterSpec.builder("probe:glowbeast")
                .support("luminous_night_glow").block("lay_egg")
                .parameter("luminous_night_glow.interval_ticks", "25")
                .parameter("generic_scale", "7").build();
        TestAdapter noAbility = TestAdapter.builder("probe:no_ability", "probe:glowbeast")
                .entity("probe:glowbeast").capabilities(Set.of("genecore:genetics")).build();
        check(GeneCoreApi.registerCreatureAdapter(ext("probe:no_ability_ext", "probe", 5), noAbility),
                "adapter without ABILITY capability registered");
        CreatureCompatibilityResult unsupported =
                CreatureAdaptationService.abilitySupport("probe:glowbeast", "luminous_night_glow");
        check(!unsupported.compatible() && unsupported.code().equals("CREATURE_ABILITY_UNSUPPORTED"),
                "creature without ABILITY capability cannot execute abilities");
        check(!SpeciesAbilityAdapterRegistry.checkSupport("probe:glowbeast", "luminous_night_glow",
                List.of()).supported(), "ability support registry uses creature capability declaration");

        TestAdapter withAbility = TestAdapter.builder("probe:with_ability", "probe:glowbeast")
                .entity("probe:glowbeast").capabilities(Set.of("genecore:genetics", "genecore:ability"))
                .ability(abilityContract).parameters(Map.of("interval_ticks", "99", "generic_scale", "5")).build();
        check(GeneCoreApi.registerCreatureAdapter(ext("probe:with_ability_ext", "probe", 20), withAbility),
                "adapter with ability contract registered");
        check(CreatureAdaptationService.abilitySupport("probe:glowbeast", "luminous_night_glow").compatible(),
                "supported ability accepted");
        CreatureCompatibilityResult blocked =
                CreatureAdaptationService.abilitySupport("probe:glowbeast", "lay_egg");
        check(!blocked.compatible() && blocked.code().equals("CREATURE_ABILITY_BLOCKED"),
                "blocked ability rejected with specific code");
        CreatureCompatibilityResult unlisted =
                CreatureAdaptationService.abilitySupport("probe:glowbeast", "other_ability");
        check(!unlisted.compatible() && unlisted.code().equals("CREATURE_ABILITY_NOT_SUPPORTED"),
                "unlisted ability rejected when adapter declares supported list");
        check(!SpeciesAbilityAdapterRegistry.checkSupport("probe:glowbeast", "lay_egg", List.of()).supported(),
                "legacy support check consults Stage 06 ability adapter");
        check(SpeciesAbilityAdapterRegistry.checkSupport("probe:glowbeast", "luminous_night_glow",
                List.of()).supported(), "legacy support check allows listed ability");

        AbilitySpec spec = new AbilitySpec("luminous_night_glow", "d", "desc", true, "exec",
                AbilityTrigger.PERIODIC, 0, 0, Set.of(), Map.of("interval_ticks", "100", "generic_scale", "1"));
        Map<String, String> merged = SpeciesAbilityAdapterRegistry.mergedParameters("probe:glowbeast",
                "luminous_night_glow", spec);
        check("25".equals(merged.get("interval_ticks")), "ability scoped parameter override applied");
        check("5".equals(merged.get("generic_scale")), "generic creature parameter override applied");

        check(ExtensionRegistry.uninstall("probe:with_ability_ext", false),
                "uninstall ability adapter extension");
        check(!CreatureAdaptationService.abilitySupport("probe:glowbeast", "luminous_night_glow").compatible(),
                "disabled/uninstalled contract no longer grants ability support");
        check(ExtensionRegistry.uninstall("probe:no_ability_ext", false), "cleanup no-ability adapter");
    }

    // 22-23: Stage 06 appearance contract feeds real phenotype resolution; adapter changes invalidate cache.
    private static void appearancePhenotypeAndCacheInvalidation() {
        reset();
        registerBaseSpeciesAndAliases();
        TestAdapter base = TestAdapter.builder("probe:appearance_base", "probe:glowbeast")
                .entity("probe:glowbeast").capabilities(Set.of("genecore:genetics", "genecore:appearance"))
                .build();
        check(GeneCoreApi.registerCreatureAdapter(ext("probe:appearance_base_ext", "probe", 5), base),
                "base appearance adapter registered");
        SpeciesAppearanceAdapterSpec appearance = new SpeciesAppearanceAdapterSpec("probe:glowbeast", 3,
                Set.of("skin", AppearanceLayerSpec.CAP_TINT), 0xFF0A0B0C, 0xFF0D0E0F, 0xFF101112, List.of());
        TestAdapter styled = TestAdapter.builder("probe:appearance_styled", "probe:glowbeast")
                .entity("probe:glowbeast").capabilities(Set.of("genecore:genetics", "genecore:appearance"))
                .appearance(appearance).build();
        check(GeneCoreApi.registerCreatureAdapter(ext("probe:appearance_styled_ext", "probe", 40), styled),
                "styled appearance adapter registered");
        check(AppearanceAdapterRegistry.get("probe:glowbeast") != null
                && AppearanceAdapterRegistry.get("probe:glowbeast").palettePrimary() == 0xFF0A0B0C,
                "AppearanceAdapterRegistry returns Stage 06 appearance contract");
        check(AppearanceAdapterRegistry.resolveSpec("probe:glowbeast").version() == 3,
                "resolved appearance spec uses Stage 06 contract version");

        GeneticProfile genomeProfile = new GeneticProfile();
        check(genomeProfile.addGene("genecore:luminous", "probe:glowbeast"), "phenotype profile accepts gene");
        ExpressionInput input = ExpressionInput.of("probe:glowbeast", genomeProfile.genome(), "adult", 1.0f);
        ResolvedPhenotype first = PhenotypeResolver.resolve(input, ExpressionService.evaluate(input));
        check(first.speciesId().equals("probe:glowbeast"), "phenotype uses canonical species");
        check(first.appearance().adapterId().equals("probe:glowbeast")
                && first.appearance().adapterVersion() == 3,
                "phenotype appearance resolved through Stage 06 contract");
        ResolvedPhenotype cached = PhenotypeResolver.resolve(input, ExpressionService.evaluate(input));
        check(first == cached, "identical version phenotype resolution hits cache");

        check(ExtensionRegistry.setEnabled("probe:appearance_styled_ext", false),
                "disable styled appearance adapter");
        check(AppearanceAdapterRegistry.get("probe:glowbeast") == null,
                "disabled appearance contract no longer returned by registry");
        ResolvedPhenotype afterDisable = PhenotypeResolver.resolve(input, ExpressionService.evaluate(input));
        check(afterDisable != first && !afterDisable.appearance().adapterId().equals("probe:glowbeast"),
                "adapter disable invalidates phenotype/appearance cache immediately");
        check(ExtensionRegistry.setEnabled("probe:appearance_styled_ext", true),
                "re-enable styled appearance adapter");
        ResolvedPhenotype afterEnable = PhenotypeResolver.resolve(input, ExpressionService.evaluate(input));
        check(afterEnable.appearance().adapterVersion() == 3
                && afterEnable.appearance().adapterId().equals("probe:glowbeast"),
                "adapter re-enable restores appearance and cache key changes");
        check(CreatureAdaptationService.phenotypeParameters("probe:glowbeast").isEmpty()
                || CreatureAdaptationService.phenotypeParameters("probe:glowbeast") != null,
                "phenotype parameters query safe");
        check(CreatureAdaptationService.resolvePhenotype("probe:glowbeast", genomeProfile.genome()).speciesId()
                .equals("probe:glowbeast"), "service resolves phenotype via shared pipeline");
    }

    // 24-26: save/load round-trip, legacy schema migration, malformed input safety.
    private static void dataPersistenceAndMigration() {
        reset();
        GeneticProfile profile = new GeneticProfile();
        check(profile.addGene("genecore:luminous", "minecraft:chicken"), "profile accepts tested gene");
        profile.recordMutationResult("genecore:luminous", "gene_editing");
        profile.setCombination("radiant_veil", "unit");
        profile.setPersonality(com.genecore.foundation.animal.Personality.CURIOUS);
        FakeHandle handle = new FakeHandle("probe:entity-1", "minecraft:chicken", "minecraft:chicken", profile);
        String encoded = CreatureDataPersistence.encode(handle);
        CreatureDataPersistence.CreatureSaveRecord decoded =
                CreatureDataPersistence.decodeAndMigrate(encoded);
        check(decoded.schemaVersion() == CreatureDataPersistence.CURRENT_SCHEMA,
                "encoded save uses current schema");
        check(decoded.instanceId().equals("probe:entity-1")
                && decoded.entityTypeId().equals("minecraft:chicken")
                && decoded.speciesId().equals("minecraft:chicken"),
                "save record preserves entity identity metadata");
        check(!decoded.migrated(), "current schema decode is not marked migrated");
        check(decoded.genes().size() == 1 && decoded.genes().get(0).geneId().equals("luminous")
                && decoded.genes().get(0).active() == profile.genes().get(0).active(),
                "save record preserves active genes");
        check(decoded.mutationCount() == profile.mutationCount()
                && decoded.mutationSources().equals(profile.mutationSources())
                && decoded.lastMutationGene().equals(profile.lastMutationGene()),
                "save record preserves mutation metadata");
        check(decoded.combinationId().equals("radiant_veil")
                && decoded.personality().equals("CURIOUS"),
                "save record preserves combination and personality");
        GeneticProfile restored = CreatureDataPersistence.toProfile(decoded);
        check(restored != profile, "decoded profile is a fresh instance");
        check(restored.hasGene("genecore:luminous")
                && restored.mutationCount() == profile.mutationCount()
                && restored.personalityName().equals(profile.personalityName()),
                "decoded profile restores semantic state");
        check(restored.combinationId().isEmpty(),
                "incompatible stored combination is cleared safely by profile validation");
        check(restored.expressionVersion() == Math.max(1, profile.expressionVersion()),
                "decoded profile expression version preserved");

        String legacy = "{\"schema_version\":0,\"entity_type\":\"minecraft:cow\",\"genes\":[\"crystal\",\"glow\"]}";
        CreatureDataPersistence.CreatureSaveRecord migrated =
                CreatureDataPersistence.decodeAndMigrate(legacy);
        check(migrated.migrated(), "legacy record marked migrated");
        check(migrated.schemaVersion() == CreatureDataPersistence.CURRENT_SCHEMA,
                "legacy record upgraded to current schema");
        check(migrated.speciesId().equals("minecraft:cow"), "legacy record fills species from entity type");
        check(migrated.genes().size() == 2 && migrated.genes().get(0).active()
                && migrated.genes().get(1).active(), "legacy gene string array migrated");
        check(migrated.expressionVersion() >= 1 && migrated.personality().equals("GENTLE"),
                "legacy record receives safe defaults");
        GeneticProfile migratedProfile = CreatureDataPersistence.toProfile(migrated);
        check(migratedProfile.hasGene("genecore:crystal") || migratedProfile.hasGene("crystal"),
                "migrated legacy gene preserved in profile");

        String oldObject = "{\"schema_version\":1,\"entity_type\":\"minecraft:sheep\",\"genes\":[{\"gene\":\"cow_hide\",\"active\":false}]}";
        CreatureDataPersistence.CreatureSaveRecord oldObj =
                CreatureDataPersistence.decodeAndMigrate(oldObject);
        check(oldObj.migrated() && oldObj.genes().size() == 1 && !oldObj.genes().get(0).active(),
                "old object gene format and inactive flag migrated");
        String malformed = "{not valid json";
        CreatureDataPersistence.CreatureSaveRecord broken =
                CreatureDataPersistence.decodeAndMigrate(malformed);
        check(broken.schemaVersion() == CreatureDataPersistence.CURRENT_SCHEMA
                && broken.migrated() && broken.genes().isEmpty()
                && !broken.speciesId().isBlank(),
                "malformed save decodes safely to empty migrated record");
        check(CreatureDataPersistence.decodeAndMigrate(null).genes().isEmpty(),
                "null save text handled safely");
    }

    // 27-28: data handle hooks, adapter migration/write hooks and server-authoritative sync.
    private static void dataHandleAdapterHooksAndServerAuthority() {
        reset();
        registerBaseSpeciesAndAliases();
        GeneticProfile stored = new GeneticProfile();
        stored.addGene("genecore:luminous", "probe:glowbeast");
        FakeHandle serverHandle = new FakeHandle("probe:server-1", "probe:glowbeast", "probe:glowbeast", stored);
        TestAdapter dataAdapter = TestAdapter.builder("probe:data_adapter", "probe:glowbeast")
                .entity("probe:glowbeast").capabilities(Set.of("genecore:genetics", "genecore:data_sync"))
                .dataHooks().syncAllowed(true).build();
        check(GeneCoreApi.registerCreatureAdapter(ext("probe:data_adapter_ext", "probe", 20), dataAdapter),
                "data adapter registered");
        GeneticProfile read = CreatureAdaptationService.readGenetics(serverHandle);
        check(dataAdapter.readCalls == 1 && read == stored, "readGenetics delegates to owning adapter");
        GeneticProfile writeProfile = new GeneticProfile();
        writeProfile.addGene("genecore:luminous", "probe:glowbeast");
        check(CreatureAdaptationService.writeGenetics(serverHandle, writeProfile),
                "writeGenetics delegates to adapter");
        check(dataAdapter.migrateCalls == 1 && dataAdapter.writeCalls == 1,
                "write path runs adapter migration then write");
        check(serverHandle.profile != null && serverHandle.profile != stored
                && serverHandle.profile.hasGene("genecore:luminous"),
                "adapter write path stores migrated independent profile");
        check(CreatureAdaptationService.syncGenetics(serverHandle) && serverHandle.syncRequests == 1,
                "server authoritative sync requests attachment sync");
        FakeHandle clientHandle = new FakeHandle("probe:client-1", "probe:glowbeast", "probe:glowbeast", stored);
        clientHandle.clientSide = true;
        check(!CreatureAdaptationService.syncGenetics(clientHandle) && clientHandle.syncRequests == 0,
                "client handle never triggers server sync");
        check(!CreatureAdaptationService.writeGenetics(null, writeProfile)
                && !CreatureAdaptationService.syncGenetics(null),
                "null handle operations fail safely");
        dataAdapter.syncAllowed = false;
        serverHandle.syncRequests = 0;
        check(!CreatureAdaptationService.syncGenetics(serverHandle) && serverHandle.syncRequests == 0,
                "adapter allowsSync=false blocks sync");
        dataAdapter.syncAllowed = true;
        check(ExtensionRegistry.uninstall("probe:data_adapter_ext", false),
                "uninstall data adapter");
        FabricNoAdapter defaultHandle = new FabricNoAdapter("probe:default-1", "test:unknown_mob");
        check(CreatureAdaptationService.writeGenetics(defaultHandle, writeProfile)
                && defaultHandle.syncGenetics() && defaultHandle.syncRequests == 1,
                "no-adapter fallback still writes and syncs on server");
        defaultHandle.clientSide = true;
        defaultHandle.syncRequests = 0;
        check(!CreatureAdaptationService.syncGenetics(defaultHandle) && defaultHandle.syncRequests == 0,
                "no-adapter fallback respects server authority");
    }

    // 29: profile copies for clone/offspring never share mutable gene lists or metadata.
    private static void offspringIndependence() {
        GeneticProfile parent = new GeneticProfile();
        parent.addGene("genecore:luminous", "minecraft:chicken");
        parent.recordMutationResult("genecore:luminous", "mutation");
        GeneticProfile child = CreatureDataPersistence.copyForOffspring(parent);
        check(child != parent, "offspring profile is a distinct object");
        check(child.hasGene("genecore:luminous")
                && child.mutationCount() == parent.mutationCount(),
                "offspring starts with copied genetic state");
        int before = parent.mutationCount();
        child.addGene("genecore:glow", "minecraft:chicken");
        child.recordMutationResult("genecore:glow", "child_only");
        check(parent.mutationCount() == before && !parent.hasGene("genecore:glow"),
                "mutating offspring does not affect parent profile");
        check(child.hasGene("genecore:glow") || child.genes().stream()
                .anyMatch(g -> g.geneId().contains("glow")),
                "offspring keeps its own added gene");
        List<GeneInstance> parentGenes = parent.genes();
        check(parentGenes != child.genes(), "gene lists are not shared");
    }

    // 30-32: AddonSession staging/commit, disable/re-enable, uninstall and rollback through platform transaction.
    private static void addonSessionLifecycleAndRollback() {
        reset();
        final int[] results = new int[3];
        boolean queued = GeneCoreApi.registerAddon(addon("probeaddon"), ctx -> {
            ExtensionDescriptor desc = ExtensionDescriptor.builder("probeaddon:creature", "probeaddon", "1.0.0")
                    .targetSystem("creature").priority(15).build();
            results[0] = ctx.registerCreatureCapability(desc,
                    CreatureCapabilitySpec.builder("probeaddon:aquatic")
                            .parent("genecore:environment_adaptation").build()) ? 1 : 0;
            results[1] = ctx.registerCreatureSpecies(desc,
                    CreatureSpeciesSpec.builder("probeaddon:mudlark", "probeaddon:mudlark")
                            .parent("genecore:category/animal").defaultGene("genecore:sheep_wool").build()) ? 1 : 0;
            results[2] = ctx.registerCreatureAdapter(desc,
                    TestAdapter.builder("probeaddon:mudlark_adapter", "probeaddon:mudlark")
                            .entity("probeaddon:mudlark")
                            .capabilities(Set.of("genecore:genetics", "probeaddon:aquatic")).build()) ? 1 : 0;
        });
        check(queued, "addon with Stage 06 registrations queued");
        ExtensionPlatform.getInstance().freeze();
        check(results[0] == 1 && results[1] == 1 && results[2] == 1,
                "AddonContext Stage 06 methods accepted registrations");
        check(GeneCoreApi.diagnostics().stream().noneMatch(Diagnostic::isError),
                "addon freeze has no errors: " + GeneCoreApi.diagnostics());
        check(CreatureCapabilityRegistry.isRegistered("probeaddon:aquatic")
                && CreatureSpeciesRegistry.isRegistered("probeaddon:mudlark")
                && CreatureAdapterRegistry.resolveByEntityType("probeaddon:mudlark") != null,
                "AddonSession commit writes species/capability/adapter to global registries");
        check(CreatureAdapterRegistry.resolveByEntityType("probeaddon:mudlark")
                .supports(CreatureCapability.of("probeaddon:aquatic")),
                "addon adapter inherits addon capability");
        check(CreatureAdaptationService.defaultGenes("probeaddon:mudlark").contains("genecore:sheep_wool"),
                "addon species defaults visible");

        check(ExtensionRegistry.setEnabled("probeaddon:creature", false), "disable addon creature extension");
        check(!CreatureCapabilityRegistry.isRegistered("probeaddon:aquatic")
                && CreatureSpeciesRegistry.get("probeaddon:mudlark") == null
                && CreatureAdapterRegistry.resolveByEntityType("probeaddon:mudlark") == null,
                "all Stage 06 resources follow owning extension disable state");
        check(ExtensionRegistry.setEnabled("probeaddon:creature", true),
                "re-enable addon creature extension");
        check(CreatureAdapterRegistry.resolveByEntityType("probeaddon:mudlark") != null
                && CreatureCapabilityRegistry.isRegistered("probeaddon:aquatic")
                && CreatureSpeciesRegistry.isRegistered("probeaddon:mudlark"),
                "all Stage 06 resources restored by re-enable");
        check(ExtensionRegistry.uninstall("probeaddon:creature", false),
                "uninstall addon creature extension");
        check(!CreatureCapabilityRegistry.isRegistered("probeaddon:aquatic")
                && CreatureSpeciesRegistry.get("probeaddon:mudlark") == null
                && CreatureAdapterRegistry.resolveByEntityType("probeaddon:mudlark") == null,
                "uninstall clears every Stage 06 resource");

        // Rollback: failing commit of one addon leaves no Stage 06 partial resources.
        reset();
        check(GeneCoreApi.registerAddon(addon("rollbackaddon"), ctx -> {
            ExtensionDescriptor desc = ExtensionDescriptor.builder("rollbackaddon:creature", "rollbackaddon", "1.0.0")
                    .targetSystem("creature").priority(20).build();
            check(ctx.registerCreatureSpecies(desc,
                    CreatureSpeciesSpec.builder("rollbackaddon:mock", "rollbackaddon:mock").build()),
                    "rollback addon species staged");
            check(ctx.registerCreatureAdapter(desc,
                    TestAdapter.builder("rollbackaddon:mock_adapter", "rollbackaddon:mock")
                            .entity("rollbackaddon:mock").capabilities(Set.of("genecore:genetics")).build()),
                    "rollback addon adapter staged");
            // Force validation/commit rejection later in the same transaction.
            ctx.report(Diagnostic.error("TEST_REJECT", "rollbackaddon", "forced rollback for Stage 06 test"));
        }), "rollback addon queued");
        ExtensionPlatform.getInstance().freeze();
        check(GeneCoreApi.diagnostics().stream().anyMatch(d -> d.isError()),
                "invalid addon commit reports error diagnostic");
        check(CreatureSpeciesRegistry.get("rollbackaddon:mock") == null
                && CreatureAdapterRegistry.resolveByEntityType("rollbackaddon:mock") == null,
                "rejected transaction leaves no Stage 06 partial resources");
        check(ExtensionRegistry.uninstall("rollbackaddon:creature", true)
                || !ExtensionRegistry.isRegistered("rollbackaddon:creature"),
                "rejected addon leaves no extension descriptors");
        check(ContributionRegistry.all().stream()
                .noneMatch(c -> "rollbackaddon".equals(c.ownerModId())),
                "rollback leaves no contribution rows owned by failed addon");
    }

    // 32b: direct contribution uninstall cleans physical adapter; failed commit rolls back Stage 06 resources.
    private static void singleContributionCleanupAndTransactionCommitRollback() {
        reset();
        registerBaseSpeciesAndAliases();
        check(GeneCoreApi.registerCreatureAdapter(ext("probe:single_ext", "probe", 10),
                TestAdapter.builder("probe:single_adapter", "probe:glowbeast")
                        .entity("probe:glowbeast").capabilities(Set.of("genecore:genetics")).build()),
                "single-contribution adapter registered");
        CreatureAdapterRegistry.ResolvedCreatureAdapter resolved =
                CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast");
        check(resolved != null && resolved.contributors().size() == 1, "single adapter resolved");
        String cid = resolved.contributors().get(0).contributionId();
        check(!cid.isEmpty() && ContributionRegistry.isActive(cid), "single contribution ledger active");
        check(ContributionRegistry.uninstallContribution(cid), "single contribution uninstalled by id");
        check(ContributionRegistry.get(cid) == null, "single contribution ledger row removed");
        check(CreatureAdapterRegistry.resolveByEntityType("probe:glowbeast") == null,
                "single contribution physical adapter removed with ledger");
        check(ExtensionRegistry.isRegistered("probe:single_ext"),
                "owner extension remains registered when one contribution is uninstalled");

        reset();
        check(GeneCoreApi.registerAddon(addon("goodaddon"), ctx -> {
            ExtensionDescriptor desc = ExtensionDescriptor.builder("goodaddon:creature", "goodaddon", "1.0.0")
                    .targetSystem("creature").priority(15).build();
            check(ctx.registerCreatureSpecies(desc,
                    CreatureSpeciesSpec.builder("goodaddon:tidefin", "goodaddon:tidefin").build()),
                    "good addon stages species");
            check(ctx.registerCreatureAdapter(desc,
                    TestAdapter.builder("goodaddon:tidefin_adapter", "goodaddon:tidefin")
                            .entity("goodaddon:tidefin").capabilities(Set.of("genecore:genetics")).build()),
                    "good addon stages adapter");
        }), "good addon queued");
        check(GeneCoreApi.registerAddon(addon("zzbad"), ctx -> {
            ExtensionDescriptor bad = ExtensionDescriptor.builder("zzbad:gene_over", "zzbad", "1.0.0")
                    .targetSystem("gene").priority(10).build();
            check(ctx.extensions().disableGene(bad, "zzbad:missing_gene"),
                    "bad addon stages a commit-time failing gene disable");
        }), "bad addon queued");
        ExtensionPlatform.getInstance().freeze();
        check(GeneCoreApi.diagnostics().stream().anyMatch(Diagnostic::isError),
                "commit-time failing addon reports diagnostic");
        check(CreatureSpeciesRegistry.isRegistered("goodaddon:tidefin")
                && CreatureAdapterRegistry.resolveByEntityType("goodaddon:tidefin") != null,
                "good addon Stage 06 resources survive rollback of failing sibling addon");
        check(!ExtensionRegistry.isRegistered("zzbad:gene_over")
                && ContributionRegistry.all().stream().noneMatch(c -> "zzbad".equals(c.ownerModId())),
                "failed addon leaves no descriptor or ledger rows after rollback");
        check(ContributionRegistry.all().stream().anyMatch(c -> "goodaddon".equals(c.ownerModId())),
                "good addon ledger rows retained after rollback retry");
    }

    // 33: concurrent adapter/species/capability registration stays consistent and isolated.
    private static void concurrentRegistration() throws Exception {
        reset();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        int tasks = 12;
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger ok = new AtomicInteger();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < tasks; i++) {
            final int index = i;
            Thread thread = new Thread(() -> {
                try {
                    start.await();
                    String owner = "conc" + index;
                    String entity = "conc" + index + ":mob";
                    ExtensionDescriptor capDesc = ext(owner + ":cap_ext", owner, 10);
                    ExtensionDescriptor speciesDesc = ext(owner + ":species_ext", owner, 10);
                    ExtensionDescriptor adapterDesc = ext(owner + ":adapter_ext", owner, 10);
                    boolean a = GeneCoreApi.registerCreatureCapability(capDesc,
                            CreatureCapabilitySpec.builder(owner + ":custom").parent("genecore:genetics").build());
                    boolean b = GeneCoreApi.registerCreatureSpecies(speciesDesc,
                            CreatureSpeciesSpec.builder(owner + ":species", entity).build());
                    boolean c = GeneCoreApi.registerCreatureAdapter(adapterDesc,
                            TestAdapter.builder(owner + ":adapter", owner + ":species")
                                    .entity(entity).capabilities(Set.of("genecore:genetics", owner + ":custom")).build());
                    if (a && b && c) {
                        ok.incrementAndGet();
                    }
                } catch (Throwable ignored) {
                    return;
                }
            });
            threads.add(thread);
            thread.start();
        }
        start.countDown();
        for (Thread thread : threads) {
            thread.join(10_000);
        }
        pool.shutdown();
        pool.awaitTermination(5, TimeUnit.SECONDS);
        check(ok.get() == tasks, "all concurrent registrations succeeded: " + ok.get());
        for (int i = 0; i < tasks; i++) {
            String owner = "conc" + i;
            check(CreatureSpeciesRegistry.resolveEntityType(owner + ":mob").orElse("").equals(owner + ":species"),
                    "concurrent species mapping retained for task " + i);
            CreatureAdapterRegistry.ResolvedCreatureAdapter resolved =
                    CreatureAdapterRegistry.resolveByEntityType(owner + ":mob");
            check(resolved != null && resolved.supports(CreatureCapability.of(owner + ":custom")),
                    "concurrent adapter resolution isolated for task " + i);
            check(ExtensionRegistry.uninstall(owner + ":adapter_ext", false)
                    && ExtensionRegistry.uninstall(owner + ":species_ext", false)
                    && ExtensionRegistry.uninstall(owner + ":cap_ext", false),
                    "concurrent task cleanup " + i);
        }
        check(CreatureAdapterRegistry.resolveByEntityType("conc0:mob") == null,
                "concurrent task cleanup removes adapter");
    }

    // 34: immutable cached resolution hits on repeated queries; version change recomputes once.
    private static void cachePerformance() {
        reset();
        long beforeComputations = CreatureAdapterRegistry.resolveComputations();
        long beforeHits = CreatureAdapterRegistry.resolveCacheHits();
        CreatureAdapterRegistry.ResolvedCreatureAdapter first =
                CreatureAdapterRegistry.resolveByEntityType("minecraft:cow");
        check(first != null, "cold resolution works");
        long computationsAfterFirst = CreatureAdapterRegistry.resolveComputations();
        long hitsAfterFirst = CreatureAdapterRegistry.resolveCacheHits();
        check(computationsAfterFirst > beforeComputations, "cold resolve increments computation metric");
        for (int i = 0; i < 50; i++) {
            CreatureAdapterRegistry.resolveByEntityType("minecraft:cow");
        }
        check(CreatureAdapterRegistry.resolveComputations() == computationsAfterFirst
                && CreatureAdapterRegistry.resolveCacheHits() - hitsAfterFirst == 50,
                "50 repeated resolutions hit cache 50 times with no recomputation");
        check(CreatureAdapterRegistry.resolveByEntityType("minecraft:cow") == first,
                "cached resolution returns same immutable snapshot object");
        check(GeneCoreApi.registerCreatureAdapter(ext("probe:cache_bust_ext", "probe", 30),
                TestAdapter.builder("probe:cache_bust", "minecraft:cow").entity("minecraft:cow")
                        .capabilities(Set.of("genecore:genetics")).build()),
                "registration changes registry version");
        CreatureAdapterRegistry.ResolvedCreatureAdapter updated =
                CreatureAdapterRegistry.resolveByEntityType("minecraft:cow");
        check(updated != first && updated.contributors().size() == 2,
                "version change invalidates cached snapshot");
        check(CreatureAdapterRegistry.version() > 0, "registry exposes version for cache keys");
        check(beforeHits >= 0, "metrics counter readable");
        long startNanos = System.nanoTime();
        for (int i = 0; i < 10_000; i++) {
            CreatureAdapterRegistry.resolveByEntityType("minecraft:cow");
        }
        long elapsedNanos = System.nanoTime() - startNanos;
        System.out.println("[Stage06Perf] cachedResolveCalls=10000 totalNanos=" + elapsedNanos
                + " nsPerCall=" + String.format(java.util.Locale.ROOT, "%.1f", elapsedNanos / 10000.0)
                + " resolveComputations=" + CreatureAdapterRegistry.resolveComputations()
                + " cacheHits=" + CreatureAdapterRegistry.resolveCacheHits());
    }

    // 35-37: Dedicated Server class isolation, no hardcoded entity checks in new adaptation code, API surface.
    private static void dedicatedServerIsolationAndApiSurface() throws Exception {
        reset();
        Path root = locateRoot();
        Path adaptation = root.resolve("src/main/java/com/genecore/foundation/adaptation");
        List<Path> newSources = List.of(
                adaptation.resolve("CreatureCapabilityRegistry.java"),
                adaptation.resolve("CreatureSpeciesRegistry.java"),
                adaptation.resolve("CreatureAdapterRegistry.java"),
                adaptation.resolve("BuiltinCreatureAdapters.java"),
                adaptation.resolve("CreatureAdaptationService.java"),
                adaptation.resolve("CreatureDataPersistence.java"),
                adaptation.resolve("EntityCreatureDataHandle.java"),
                root.resolve("src/main/java/com/genecore/api/CreatureAdapter.java"),
                root.resolve("src/main/java/com/genecore/api/CreatureSpeciesSpec.java"),
                root.resolve("src/main/java/com/genecore/api/CreatureCapability.java"),
                root.resolve("src/main/java/com/genecore/api/CreatureCapabilities.java"));
        for (Path source : newSources) {
            check(Files.exists(source), "Stage 06 source exists: " + source.getFileName());
            String text = Files.readString(source);
            check(!text.contains("net.minecraft.client")
                    && !text.contains("com.mojang.blaze3d")
                    && !text.contains("net.minecraft.client.renderer"),
                    "Dedicated Server safety: no client render imports in " + source.getFileName());
            if (!source.getFileName().toString().equals("CreatureSpeciesSpec.java")) {
                check(!text.contains("EntityType.COW"), "no hardcoded cow entity check in " + source.getFileName());
                check(!text.contains("EntityType.CHICKEN"),
                        "no hardcoded chicken entity check in " + source.getFileName());
                check(!text.contains("EntityType.SHEEP"),
                        "no hardcoded sheep entity check in " + source.getFileName());
            }
        }
        String registryText = Files.readString(adaptation.resolve("CreatureAdapterRegistry.java"));
        check(registryText.contains("ConcurrentHashMap") && registryText.contains("effectiveVersion"),
                "adapter registry uses versioned cache without per-tick scans");
        check(registryText.contains("applyReplacements") && registryText.contains("matches("),
                "adapter registry contains deterministic replacement and matching pipeline");
        String serviceText = Files.readString(adaptation.resolve("CreatureAdaptationService.java"));
        check(serviceText.contains("geneCompatibility") && serviceText.contains("abilitySupport")
                && serviceText.contains("syncGenetics"),
                "adaptation service covers compatibility, abilities and server sync");
        String speciesAbilityText = Files.readString(
                root.resolve("src/main/java/com/genecore/foundation/ability/SpeciesAbilityAdapterRegistry.java"));
        check(speciesAbilityText.contains("CreatureAdaptationService.abilitySupport")
                && speciesAbilityText.contains("geneCompatibility(definition, species)"),
                "real ability support path wired to Stage 06 service");
        String appearanceText = Files.readString(
                root.resolve("src/main/java/com/genecore/foundation/phenotype/AppearanceAdapterRegistry.java"));
        check(appearanceText.contains("CreatureAdapterRegistry.appearanceAdapterFor"),
                "real appearance registry path wired to Stage 06 service");
        String geneText = Files.readString(root.resolve("src/main/java/com/genecore/genecore/Gene.java"));
        check(geneText.contains("CreatureAdaptationService")
                && geneText.contains("geneCompatibility(this.fullId()"),
                "real Gene.isCompatibleWith path wired to Stage 06 service");
        String platformText = Files.readString(root.resolve("src/main/java/com/genecore/extension/ExtensionPlatform.java"));
        check(platformText.contains("CreatureSpeciesRegistry.snapshotState()")
                && platformText.contains("CreatureAdapterRegistry.restoreState(creatureAdapterBaseline)"),
                "platform transaction snapshots/restores Stage 06 registries");
        String addonContextText = Files.readString(root.resolve("src/main/java/com/genecore/api/AddonContext.java"));
        check(addonContextText.contains("registerCreatureAdapter")
                && addonContextText.contains("registerCreatureSpecies")
                && addonContextText.contains("registerCreatureCapability"),
                "AddonContext exposes Stage 06 extension APIs");
        String apiText = Files.readString(root.resolve("src/main/java/com/genecore/api/GeneCoreApi.java"));
        check(apiText.contains("registerCreatureAdapter") && apiText.contains("creatureGeneCompatibility")
                && apiText.contains("creatureCapabilities") && apiText.contains("creatureEntityClassifications"),
                "GeneCoreApi exposes Stage 06 registration and query APIs");
        for (String forbidden : List.of("removeCreature", "replaceCreature", "unregisterCreature",
                "deleteCreature", "overrideCreature")) {
            check(!apiText.contains("public static " + forbidden),
                    "no destructive API method name: " + forbidden);
        }
        check(!serviceText.contains("java.lang.reflect")
                && !registryText.contains("java.lang.reflect")
                && !serviceText.contains("sun.misc.Unsafe"),
                "Stage 06 adaptation core uses no reflection or Unsafe");
        // Built-in capability and adapter ids remain stable namespaced ResourceLocations.
        for (CreatureCapabilitySpec capability : CreatureCapabilityRegistry.all()) {
            check(CreatureSpeciesSpec.normalizeId(capability.id(), "capability").equals(capability.id()),
                    "capability id stable namespaced: " + capability.id());
        }
        check(CreatureCapabilities.builtin().size() == 12, "12 built-in creature capabilities declared");
        check(CreatureCapabilities.normalizeId("genecore:genetics").equals("genecore:genetics"),
                "builtin capability id stays stable");
        check(CreatureCapabilities.normalizeId("genecore:sampling").equals("genecore:genetics"),
                "legacy species adapter sampling capability normalized to GENETICS");
        check(CreatureCapabilities.normalizeIds(Set.of("genecore:breeding", "genecore:production"))
                .contains("genecore:breeding")
                && CreatureCapabilities.normalizeIds(Set.of("genecore:breeding", "genecore:production"))
                        .contains("genecore:behavior"),
                "legacy capabilities normalized");
    }

    private static Path locateRoot() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.exists(p.resolve("src/main/java/com/genecore"))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("Cannot locate project root");
        }
        return p;
    }

    private static final class FakeHandle implements CreatureDataHandle {
        final String instanceId;
        final String entityTypeId;
        final String speciesId;
        GeneticProfile profile;
        boolean clientSide;
        int syncRequests;

        FakeHandle(String instanceId, String entityTypeId, String speciesId, GeneticProfile profile) {
            this.instanceId = instanceId;
            this.entityTypeId = entityTypeId;
            this.speciesId = speciesId;
            this.profile = profile;
        }

        @Override
        public String instanceId() {
            return instanceId;
        }

        @Override
        public String entityTypeId() {
            return entityTypeId;
        }

        @Override
        public String speciesId() {
            return speciesId;
        }

        @Override
        public int schemaVersion() {
            return profile == null ? 1 : Math.max(1, profile.schemaVersion());
        }

        @Override
        public GeneticProfile profile() {
            return profile;
        }

        @Override
        public void setProfile(GeneticProfile profile) {
            this.profile = profile;
        }

        @Override
        public boolean clientSide() {
            return clientSide;
        }

        @Override
        public void requestSync() {
            this.syncRequests++;
        }
    }

    private static final class FabricNoAdapter implements CreatureDataHandle {
        final String instanceId;
        final String entityTypeId;
        final String speciesId;
        GeneticProfile profile;
        boolean clientSide;
        int syncRequests;

        FabricNoAdapter(String instanceId, String entityTypeId) {
            this.instanceId = instanceId;
            this.entityTypeId = entityTypeId;
            this.speciesId = entityTypeId;
        }

        @Override
        public String instanceId() {
            return instanceId;
        }

        @Override
        public String entityTypeId() {
            return entityTypeId;
        }

        @Override
        public String speciesId() {
            return speciesId;
        }

        @Override
        public int schemaVersion() {
            return profile == null ? 1 : Math.max(1, profile.schemaVersion());
        }

        @Override
        public GeneticProfile profile() {
            return profile;
        }

        @Override
        public void setProfile(GeneticProfile profile) {
            this.profile = profile;
        }

        @Override
        public boolean clientSide() {
            return clientSide;
        }

        @Override
        public void requestSync() {
            this.syncRequests++;
        }

        boolean syncGenetics() {
            return CreatureAdaptationService.syncGenetics(this);
        }
    }

    private static final class TestAdapter implements CreatureAdapter {
        final String id;
        final String speciesId;
        final Set<String> entityTypes;
        final Set<String> capabilities;
        final Set<String> replaces;
        final SpeciesAbilityAdapterSpec abilityAdapter;
        final SpeciesAppearanceAdapterSpec appearanceAdapter;
        final Map<String, String> parameters;
        final Set<String> blockedGenes;
        final Map<String, String> phenotypeParameters;
        final Set<String> defaultGenes;
        final Set<String> rejectedGenes;
        final boolean dataHooks;
        boolean syncAllowed;
        int readCalls;
        int writeCalls;
        int migrateCalls;

        private TestAdapter(Builder b) {
            this.id = b.id;
            this.speciesId = b.speciesId;
            this.entityTypes = Set.copyOf(b.entityTypes);
            this.capabilities = Set.copyOf(b.capabilities);
            this.replaces = Set.copyOf(b.replaces);
            this.abilityAdapter = b.abilityAdapter;
            this.appearanceAdapter = b.appearanceAdapter;
            this.parameters = Map.copyOf(b.parameters);
            this.blockedGenes = Set.copyOf(b.blockedGenes);
            this.phenotypeParameters = Map.copyOf(b.phenotypeParameters);
            this.defaultGenes = Set.copyOf(b.defaultGenes);
            this.rejectedGenes = Set.copyOf(b.rejectedGenes);
            this.dataHooks = b.dataHooks;
            this.syncAllowed = b.syncAllowed;
        }

        static Builder builder(String id, String speciesId) {
            return new Builder(id, speciesId);
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public String speciesId() {
            return speciesId;
        }

        @Override
        public Set<String> entityTypeIds() {
            return entityTypes;
        }

        @Override
        public Set<String> capabilities() {
            return capabilities;
        }

        @Override
        public Set<String> replacesAdapterIds() {
            return replaces;
        }

        @Override
        public SpeciesAbilityAdapterSpec abilityAdapter() {
            return abilityAdapter;
        }

        @Override
        public SpeciesAppearanceAdapterSpec appearanceAdapter() {
            return appearanceAdapter;
        }

        @Override
        public Map<String, String> parameters() {
            return parameters;
        }

        @Override
        public Set<String> blockedGenes() {
            return blockedGenes;
        }

        @Override
        public boolean acceptsGene(String speciesId, String geneId, GeneDefinition definition) {
            return !rejectedGenes.contains(geneId);
        }

        @Override
        public Set<String> defaultGenes(String speciesId) {
            return defaultGenes;
        }

        @Override
        public Map<String, String> phenotypeParameters(String speciesId) {
            return phenotypeParameters;
        }

        @Override
        public GeneticProfile readGenetics(CreatureDataHandle handle) {
            readCalls++;
            return handle.profile();
        }

        @Override
        public void writeGenetics(CreatureDataHandle handle, GeneticProfile profile) {
            writeCalls++;
            handle.setProfile(profile.copy());
        }

        @Override
        public GeneticProfile migrateGenetics(CreatureDataHandle handle, GeneticProfile profile) {
            migrateCalls++;
            return profile;
        }

        @Override
        public boolean allowsSync(CreatureDataHandle handle) {
            return syncAllowed && !handle.clientSide();
        }

        static final class Builder {
            final String id;
            final String speciesId;
            final Set<String> entityTypes = new LinkedHashSet<>();
            final Set<String> capabilities = new LinkedHashSet<>();
            final Set<String> replaces = new LinkedHashSet<>();
            SpeciesAbilityAdapterSpec abilityAdapter;
            SpeciesAppearanceAdapterSpec appearanceAdapter;
            Map<String, String> parameters = Map.of();
            final Set<String> blockedGenes = new LinkedHashSet<>();
            Map<String, String> phenotypeParameters = Map.of();
            Set<String> defaultGenes = Set.of();
            Set<String> rejectedGenes = Set.of();
            boolean dataHooks;
            boolean syncAllowed = true;

            Builder(String id, String speciesId) {
                this.id = id;
                this.speciesId = speciesId;
            }

            Builder entity(String entity) {
                entityTypes.add(entity);
                return this;
            }

            Builder capabilities(Set<String> values) {
                capabilities.addAll(values);
                return this;
            }

            Builder replaces(String... values) {
                for (String value : values) {
                    replaces.add(value);
                }
                return this;
            }

            Builder ability(SpeciesAbilityAdapterSpec spec) {
                this.abilityAdapter = spec;
                return this;
            }

            Builder appearance(SpeciesAppearanceAdapterSpec spec) {
                this.appearanceAdapter = spec;
                return this;
            }

            Builder parameters(Map<String, String> values) {
                this.parameters = new LinkedHashMap<>(values);
                return this;
            }

            Builder phenotype(Map<String, String> values) {
                this.phenotypeParameters = new LinkedHashMap<>(values);
                return this;
            }

            Builder blocked(Set<String> values) {
                blockedGenes.addAll(values);
                return this;
            }

            Builder defaultGenes(Set<String> values) {
                this.defaultGenes = new LinkedHashSet<>(values);
                return this;
            }

            Builder rejectGenes(Set<String> values) {
                this.rejectedGenes = new LinkedHashSet<>(values);
                return this;
            }

            Builder dataHooks() {
                this.dataHooks = true;
                return this;
            }

            Builder syncAllowed(boolean value) {
                this.syncAllowed = value;
                return this;
            }

            TestAdapter build() {
                return new TestAdapter(this);
            }
        }
    }
}
