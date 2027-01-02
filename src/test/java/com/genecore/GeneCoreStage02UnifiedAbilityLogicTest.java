package com.genecore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.api.AbilityOverrideBus;
import com.genecore.api.AddonDescriptor;
import com.genecore.api.GeneCoreApi;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.foundation.ability.AbilityDiagnosticEntry;
import com.genecore.foundation.ability.AbilityDiagnosticLog;
import com.genecore.foundation.ability.AbilityExecutionContext;
import com.genecore.foundation.ability.AbilityExecutionRegistry;
import com.genecore.foundation.ability.AbilityExecutionResult;
import com.genecore.foundation.ability.AbilityHost;
import com.genecore.foundation.ability.AbilityPolicy;
import com.genecore.foundation.ability.AbilityRuntimeState;
import com.genecore.foundation.ability.AbilityState;
import com.genecore.foundation.ability.AbilityStatus;
import com.genecore.foundation.ability.AbilityStatusResolver;
import com.genecore.foundation.ability.AbilityTrigger;
import com.genecore.foundation.ability.SpeciesAbilityAdapterRegistry;
import com.genecore.foundation.ability.SpeciesAbilityAdapterSpec;
import com.genecore.foundation.core.GeneCategory;
import com.genecore.foundation.core.GeneEffect;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneMetadata;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.phenotype.AbilityRegistry;
import com.genecore.foundation.phenotype.AbilitySpec;
import com.genecore.foundation.phenotype.PhenotypeRegistries;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.foundation.phenotype.PhenotypeWireCodec;
import com.genecore.foundation.phenotype.ResolvedAbility;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.genecore.GeneCatalog;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Stage 02 pure-Java checks: unified ability registry statuses, all built-in executor behaviors
 * through a recording AbilityHost, cross-species compatibility, adapter support, declared-only /
 * disabled / missing / failed diagnostics, addon replace/cancel bindings, snapshot rollback,
 * cache invalidation, network round-trip consistency and hardcoded-species source audit.
 */
public final class GeneCoreStage02UnifiedAbilityLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        resetAll();
        registryAndStatuses();
        builtinExecutorBehaviors();
        crossSpeciesAndAppearanceSeparation();
        declaredOnlyAndDiagnostics();
        speciesAdaptersAndParameters();
        overrideBindingsAndAtomicity();
        runtimeStateCooldownAndDiagnostics();
        cacheInvalidationAndNetworkConsistency();
        sourceAuditChecks();
        System.out.println("Stage 02 Unified Ability Logic: " + checks + " checks passed");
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

    private static void resetAll() {
        ExtensionPlatform.getInstance().resetForTesting();
        AbilityExecutionSystemBridge.reset();
        PhenotypeRegistries.resetExtensionsForTesting();
        PhenotypeResolver.clearCache();
    }

    /** Keeps the pure test independent of the server runtime class while clearing the global switch. */
    private static final class AbilityExecutionSystemBridge {
        private static void reset() {
            AbilityExecutionRegistry.clearBindingsForTesting();
            AbilityDiagnosticLog.clear();
        }
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Stage 02 check failed: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Stage 02 check failed: " + message + " (expected " + expected + ", got " + actual + ")");
        }
    }

    private static String read(String relative) {
        try {
            return Files.readString(ROOT.resolve(relative), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError("Cannot read " + relative, e);
        }
    }

    private static Genome genome(String... ids) {
        List<GeneAllele> alleles = new ArrayList<>();
        for (String id : ids) {
            alleles.add(new GeneAllele(id, true));
        }
        return new Genome(alleles);
    }

    private static ResolvedPhenotype resolve(String species, String... ids) {
        ExpressionInput in = new ExpressionInput(species, genome(ids), "adult", 1.0f, "", 1);
        ExpressionResult expression = ExpressionService.evaluate(in);
        return PhenotypeResolver.resolve(in, expression);
    }

    private static String speciesForGene(String geneId) {
        GeneDefinition def = GeneRegistry.get(geneId);
        if (def == null || def.compatibleSpecies().isEmpty()) {
            return "minecraft:cow";
        }
        for (String species : def.compatibleSpecies()) {
            return species;
        }
        return "minecraft:cow";
    }

    private static String geneForAbility(String abilityId) {
        Set<String> genes = com.genecore.foundation.ability.AbilityGeneIndex.grantingGenes(abilityId);
        check(!genes.isEmpty(), "ability must be granted by at least one gene: " + abilityId);
        return genes.iterator().next();
    }

    private static ResolvedPhenotype phenotypeForAbility(String abilityId) {
        String gene = geneForAbility(abilityId);
        return resolve(speciesForGene(gene), gene);
    }

    private static AbilityExecutionContext contextFor(String abilityId, ResolvedPhenotype phenotype, AbilityHost host) {
        ResolvedAbility resolved = phenotype.ability(abilityId);
        check(resolved != null && resolved.expressed(), "resolved ability present: " + abilityId);
        AbilitySpec spec = AbilityRegistry.get(abilityId);
        Map<String, String> params = SpeciesAbilityAdapterRegistry.mergedParameters(phenotype.speciesId(), abilityId, spec);
        return new AbilityExecutionContext(host, phenotype, resolved, spec, AbilityTrigger.ACTIVE, "test", params, 42L);
    }

    private static AbilityExecutionResult invoke(String abilityId, ResolvedPhenotype phenotype, AbilityHost host) {
        AbilityExecutionContext context = contextFor(abilityId, phenotype, host);
        AbilityExecutionRegistry.ResolvedExecutor exec = AbilityExecutionRegistry.resolveExecutor(
                abilityId, AbilityRegistry.get(abilityId));
        check(exec.executor() != null, "executor resolved for " + abilityId + ": " + exec.kind());
        return exec.executor().execute(context);
    }

    // ------------------------------------------------------------------ registry & statuses
    private static void registryAndStatuses() {
        List<String> expected = List.of("lay_egg", "milk_production", "wool_growth", "trade", "luminous_night_glow",
                "thorn_reflect", "cold_resistance", "hardy", "toxic_spines", "photosynthesis", "water_fixation",
                "wall_climb", "water_breathing", "dim_camouflage", "growth_rate", "litter_size_plus_one",
                "heat_resistance", "poison_immunity", "pheromone_call", "ore_sense", "adrenaline_rush",
                "emergency_molt", "echolocation", "static_discharge", "intimidate", "fall_cushion", "venom_bite");
        eq(27, expected.size(), "expected built-in ability count");
        check(AbilityRegistry.ids().containsAll(expected), "AbilityRegistry contains all 27 built-in abilities");
        for (String id : expected) {
            AbilitySpec spec = AbilityRegistry.get(id);
            check(spec != null, "registered ability " + id);
            check(spec.executable() && !spec.executorId().isBlank(), "built-in ability has executor: " + id);
            check(spec.trigger() != null, "built-in ability has explicit trigger: " + id);
            check(AbilityStatusResolver.isImplemented(id), "built-in ability honestly implemented: " + id);
            AbilityExecutionRegistry.ResolvedExecutor resolved = AbilityExecutionRegistry.resolveExecutor(id, spec);
            check(resolved.available() && resolved.executor() != null, "executor available: " + id + " -> " + resolved.kind());
            check(!geneForAbility(id).isBlank(), "gene declares ability " + id);
            ResolvedPhenotype phenotype = phenotypeForAbility(id);
            AbilityStatus status = AbilityStatusResolver.resolve(phenotype, phenotype.speciesId(), id);
            eq(AbilityState.IMPLEMENTED, status.state(), "status IMPLEMENTED for " + id + ": " + status.summary());
            check(status.expressed() && status.executable(), "status flags expressed/executable for " + id);
            check(status.executorId().equals(spec.executorId()), "status reports wired executor for " + id);
            check(spec.cooldownTicks() >= 0 && spec.priority() >= -1000, "cooldown/priority valid for " + id);
            if ("EVENT".equals(spec.trigger().name())) {
                check(!spec.eventIds().isEmpty(), "event ability declares event subscription: " + id);
            }
        }
        check(AbilityRegistry.get("wall_climb").trigger() == AbilityTrigger.PERIODIC, "wall_climb is periodic");
        check(AbilityRegistry.get("thorn_reflect").priority() > AbilityRegistry.get("toxic_spines").priority(),
                "thorn_reflect priority exceeds toxic_spines");
        check(AbilityRegistry.get("emergency_molt").priority() > AbilityRegistry.get("hardy").priority(),
                "emergency_molt runs before generic mitigation");
    }

    // ------------------------------------------------------------------ all built-in executors
    private static final class FakeHost implements AbilityHost {
        boolean baby;
        boolean crouching;
        boolean cold;
        boolean nightDark;
        boolean featureEnabled = true;
        boolean climb;
        boolean fallDamage;
        boolean lethal;
        boolean reflect = true;
        int attractCount = 2;
        int oreCount = 2;
        int echoCount = 2;
        double random = 0.0d;
        float healthFraction = 1.0f;
        final List<String> actions = new ArrayList<>();
        final List<String> effects = new ArrayList<>();
        String lastEventEffect = "";
        boolean removedEffect;

        @Override public float healthFraction() { return healthFraction; }
        @Override public boolean isBaby() { return baby; }
        @Override public boolean isCrouching() { return crouching; }
        @Override public boolean isColdEnvironment(double maxBiomeTemperature) { return cold; }
        @Override public boolean isNightAndDark(int maxBlockLight) { return nightDark; }
        @Override public double randomDouble() { return random; }
        @Override public boolean isFeatureEnabled(String feature) { return featureEnabled; }
        @Override public boolean dropItem(String itemId, int minCount, int maxCount) { actions.add("drop:" + itemId); return true; }
        @Override public void playSound(String soundId, float volume, float pitch) { actions.add("sound:" + soundId); }
        @Override public boolean spawnParticles(String particleId, int count) { actions.add("particles:" + particleId + ":" + count); return true; }
        @Override public boolean applyMobEffect(String effectId, int d, int a) { effects.add(effectId + ":" + d + ":" + a); return true; }
        @Override public boolean removeMobEffect(String effectId) { actions.add("removeEffect:" + effectId); return removedEffect; }
        @Override public boolean reduceFrozenTicks(int amount) { actions.add("frozen:" + amount); return true; }
        @Override public boolean accelerateGrowth(int extraTicks) { actions.add("growth:" + extraTicks); return true; }
        @Override public boolean climbWall(double upwardVelocity) { actions.add("climb:" + upwardVelocity); return climb; }
        @Override public int attractNearbySpecies(double radius, double speed) { actions.add("attract:" + radius); return attractCount; }
        @Override public int highlightNearbyOres(double radius) { actions.add("ores:" + radius); return oreCount; }
        @Override public int echolocate(double radius) { actions.add("echo:" + radius); return echoCount; }
        @Override public boolean milkWithBucket(String req, String res, int cd, String snd) { actions.add("milk:" + req + ">" + res); return true; }
        @Override public boolean shearWool(String tool, String wool, int lo, int hi, int cd, String snd) { actions.add("wool:" + tool + ">" + wool); return true; }
        @Override public boolean openTradeMenu() { actions.add("trade"); return true; }
        @Override public boolean requestExtraOffspring(int count) { actions.add("offspring:" + count); return true; }
        @Override public boolean isEventCanceled() { return false; }
        @Override public boolean isFallDamage() { return fallDamage; }
        @Override public boolean isLethalDamage() { return lethal; }
        @Override public boolean preventLethalDamage() { actions.add("preventLethal"); return true; }
        @Override public boolean heal(double amount) { actions.add("heal:" + amount); return true; }
        @Override public boolean scaleIncomingDamage(double multiplier) { actions.add("scale:" + multiplier); return true; }
        @Override public boolean reflectMeleeDamage(double maxDamage, boolean capByIncoming) { actions.add("reflect:" + maxDamage + ":" + capByIncoming); return reflect; }
        @Override public boolean effectAttacker(String effectId, int d, int a, boolean direct) { lastEventEffect = effectId; return true; }
        @Override public boolean damageAttacker(double amount) { actions.add("shock:" + amount); return true; }
        @Override public boolean effectVictim(String effectId, int d, int a) { lastEventEffect = effectId; return true; }
    }

    private static void builtinExecutorBehaviors() {
        // lay_egg: chance roll / drop / skip
        FakeHost host = new FakeHost();
        ResolvedPhenotype lay = phenotypeForAbility("lay_egg");
        host.random = 0.0d;
        check(invoke("lay_egg", lay, host).executed(), "lay_egg succeeds when chance rolls");
        check(host.actions.contains("drop:minecraft:egg"), "lay_egg drops configured egg item");
        host = new FakeHost();
        host.random = 0.99d;
        check(invoke("lay_egg", lay, host).code().equals("CHANCE_NOT_ROLLED"), "lay_egg skips failed chance roll");

        // milk / wool / trade
        host = new FakeHost();
        check(invoke("milk_production", phenotypeForAbility("milk_production"), host).executed(), "milk executor uses host interaction");
        check(host.actions.contains("milk:minecraft:bucket>minecraft:milk_bucket"), "milk producer fills a bucket generically");
        host = new FakeHost(); host.baby = true;
        check(invoke("milk_production", phenotypeForAbility("milk_production"), host).code().equals("JUVENILE"), "milk skipped on juvenile");
        host = new FakeHost();
        check(invoke("wool_growth", phenotypeForAbility("wool_growth"), host).executed(), "wool executor uses host shearing");
        check(host.actions.contains("wool:minecraft:shears>minecraft:white_wool"), "wool growth shears configured tool/item");
        host = new FakeHost();
        check(invoke("trade", phenotypeForAbility("trade"), host).executed() && host.actions.contains("trade"), "trade opens merchant menu");

        // toxic_spines / thorn_reflect
        host = new FakeHost();
        check(invoke("toxic_spines", phenotypeForAbility("toxic_spines"), host).executed(), "toxic spines applies poison to attacker");
        eq("minecraft:poison", host.lastEventEffect, "toxic spines effect parameter");
        host = new FakeHost();
        check(invoke("thorn_reflect", phenotypeForAbility("thorn_reflect"), host).executed(), "thorn reflect invokes host reflection");
        check(host.actions.contains("reflect:1.0:true"), "thorn reflect passes damage/cap params");
        host = new FakeHost(); host.featureEnabled = false;
        check(invoke("thorn_reflect", phenotypeForAbility("thorn_reflect"), host).code().equals("FEATURE_DISABLED"), "thorn respects feature switch");
        host = new FakeHost(); host.reflect = false;
        check(invoke("thorn_reflect", phenotypeForAbility("thorn_reflect"), host).code().equals("NO_MELEE_ATTACKER"), "thorn skip without melee attacker");

        // cold_resistance / luminous_night_glow
        host = new FakeHost(); host.cold = true;
        check(invoke("cold_resistance", phenotypeForAbility("cold_resistance"), host).executed(), "cold adaptation executes in cold environment");
        check(host.effects.contains("minecraft:resistance:100:0"), "cold adaptation applies configured resistance");
        check(host.actions.contains("frozen:2"), "cold adaptation reduces frozen ticks");
        host = new FakeHost(); host.cold = false;
        check(invoke("cold_resistance", phenotypeForAbility("cold_resistance"), host).code().equals("NOT_COLD"), "cold adaptation skips warm biome");
        host = new FakeHost(); host.nightDark = true;
        check(invoke("luminous_night_glow", phenotypeForAbility("luminous_night_glow"), host).executed(), "luminous executes in dark night");
        check(host.actions.contains("particles:minecraft:glow:1"), "luminous emits configured particles");
        host = new FakeHost(); host.nightDark = false;
        check(invoke("luminous_night_glow", phenotypeForAbility("luminous_night_glow"), host).code().equals("NOT_DARK_NIGHT"), "luminous skips bright/day");

        // production passives
        host = new FakeHost();
        ResolvedPhenotype photosyn = phenotypeForAbility("photosynthesis");
        check(invoke("photosynthesis", photosyn, host).executed(), "photosynthesis passive executes against resolved phenotype");
        check(invoke("water_fixation", phenotypeForAbility("water_fixation"), host).executed(), "water fixation passive executes");

        // wall_climb / water_breathing / dim_camouflage / growth_rate
        host = new FakeHost(); host.climb = true;
        check(invoke("wall_climb", phenotypeForAbility("wall_climb"), host).executed(), "wall climb applies upward impulse");
        check(host.actions.contains("climb:0.2"), "wall climb velocity parameter");
        host = new FakeHost(); host.climb = false;
        check(invoke("wall_climb", phenotypeForAbility("wall_climb"), host).code().equals("NOT_AGAINST_WALL"), "wall climb skip without wall");
        host = new FakeHost();
        check(invoke("water_breathing", phenotypeForAbility("water_breathing"), host).executed()
                && host.effects.contains("minecraft:water_breathing:120:0"), "water breathing applies effect");
        host = new FakeHost(); host.crouching = false;
        check(invoke("dim_camouflage", phenotypeForAbility("dim_camouflage"), host).code().equals("NOT_CROUCHING"), "dim camouflage requires crouch");
        host = new FakeHost(); host.crouching = true;
        check(invoke("dim_camouflage", phenotypeForAbility("dim_camouflage"), host).executed()
                && host.effects.contains("minecraft:invisibility:45:0"), "dim camouflage applies invisibility when crouching");
        host = new FakeHost();
        check(invoke("growth_rate", phenotypeForAbility("growth_rate"), host).executed()
                && host.actions.contains("growth:1"), "growth rate accelerates growth through host");

        // litter_size_plus_one / heat_resistance / poison_immunity
        host = new FakeHost();
        check(invoke("litter_size_plus_one", phenotypeForAbility("litter_size_plus_one"), host).executed()
                && host.actions.contains("offspring:1"), "litter size requests extra offspring");
        host = new FakeHost();
        check(invoke("heat_resistance", phenotypeForAbility("heat_resistance"), host).executed()
                && host.effects.contains("minecraft:fire_resistance:120:0"), "heat resistance applies fire resistance");
        host = new FakeHost(); host.removedEffect = true;
        check(invoke("poison_immunity", phenotypeForAbility("poison_immunity"), host).executed(), "poison immunity clears poison");
        host = new FakeHost(); host.removedEffect = false;
        check(invoke("poison_immunity", phenotypeForAbility("poison_immunity"), host).code().equals("NO_POISON"), "poison immunity skips when no poison");

        // pheromone / ore sense / echolocation
        host = new FakeHost();
        check(invoke("pheromone_call", phenotypeForAbility("pheromone_call"), host).executed(), "pheromone call attracts nearby species");
        host = new FakeHost(); host.attractCount = 0;
        check(invoke("pheromone_call", phenotypeForAbility("pheromone_call"), host).code().equals("NO_NEARBY_SPECIES"), "pheromone skips without nearby mobs");
        host = new FakeHost();
        check(invoke("ore_sense", phenotypeForAbility("ore_sense"), host).executed(), "ore sense highlights ores");
        host = new FakeHost();
        check(invoke("echolocation", phenotypeForAbility("echolocation"), host).executed(), "echolocation glows targets");

        // adrenaline / emergency_molt / static_discharge / intimidate / fall_cushion / venom_bite / hardy
        host = new FakeHost(); host.healthFraction = 0.3f;
        check(invoke("adrenaline_rush", phenotypeForAbility("adrenaline_rush"), host).executed()
                && host.effects.contains("minecraft:speed:100:0") && host.effects.contains("minecraft:strength:100:0"),
                "adrenaline rush applies speed+strength at low health");
        host = new FakeHost(); host.healthFraction = 1.0f;
        check(invoke("adrenaline_rush", phenotypeForAbility("adrenaline_rush"), host).code().equals("NOT_STRAINED"), "adrenaline skips healthy host");
        host = new FakeHost(); host.lethal = true;
        check(invoke("emergency_molt", phenotypeForAbility("emergency_molt"), host).executed(), "emergency molt prevents lethal damage");
        check(host.actions.contains("preventLethal") && host.actions.contains("heal:4.0"), "emergency molt cancels damage and heals");
        check(host.effects.contains("minecraft:resistance:100:0") && host.effects.contains("minecraft:speed:100:0"), "emergency molt applies survival effects");
        host = new FakeHost(); host.random = 0.1d;
        check(invoke("static_discharge", phenotypeForAbility("static_discharge"), host).executed()
                && host.actions.contains("shock:1.0"), "static discharge damages attacker on proc");
        host = new FakeHost(); host.random = 0.9d;
        check(invoke("static_discharge", phenotypeForAbility("static_discharge"), host).code().equals("CHANCE_NOT_ROLLED"), "static discharge chance gate");
        host = new FakeHost();
        check(invoke("intimidate", phenotypeForAbility("intimidate"), host).executed()
                && host.lastEventEffect.equals("minecraft:slowness"), "intimidate applies weakness/slowness to victim");
        host = new FakeHost(); host.fallDamage = true;
        check(invoke("fall_cushion", phenotypeForAbility("fall_cushion"), host).executed()
                && host.actions.contains("scale:0.5"), "fall cushion scales fall damage");
        host = new FakeHost(); host.fallDamage = false;
        check(invoke("fall_cushion", phenotypeForAbility("fall_cushion"), host).code().equals("NOT_FALL_DAMAGE"), "fall cushion ignores non-fall damage");
        host = new FakeHost();
        check(invoke("venom_bite", phenotypeForAbility("venom_bite"), host).executed()
                && host.lastEventEffect.equals("minecraft:poison"), "venom bite poisons victim");
        host = new FakeHost();
        check(invoke("hardy", phenotypeForAbility("hardy"), host).executed()
                && host.actions.contains("scale:0.9"), "hardy mitigates incoming damage");
    }

    // ------------------------------------------------------------------ cross species
    private static void crossSpeciesAndAppearanceSeparation() {
        for (String species : List.of("minecraft:chicken", "minecraft:cow", "minecraft:sheep", "minecraft:pig")) {
            ResolvedPhenotype thorn = resolve(species, GeneCatalog.THORN_ARMOR);
            AbilityStatus thornStatus = AbilityStatusResolver.resolve(thorn, species, "thorn_reflect");
            eq(AbilityState.IMPLEMENTED, thornStatus.state(), "thorn armor works on " + species + ": " + thornStatus.summary());
            FakeHost host = new FakeHost();
            check(invoke("thorn_reflect", thorn, host).executed(), "thorn executor accepts " + species);
            check(host.actions.contains("reflect:1.0:true"), "thorn reflection is independent of species on " + species);

            ResolvedPhenotype luminous = resolve(species, GeneCatalog.LUMINOUS);
            eq(AbilityState.IMPLEMENTED, AbilityStatusResolver.resolve(luminous, species, "luminous_night_glow").state(),
                    "luminous ability resolves on " + species);
            FakeHost glowHost = new FakeHost(); glowHost.nightDark = true;
            check(invoke("luminous_night_glow", luminous, glowHost).executed(), "luminous executor works on " + species);
            check(glowHost.actions.contains("particles:minecraft:glow:1"), "luminous emits particles on " + species);

            ResolvedPhenotype frost = resolve(species, GeneCatalog.FROST_ADAPTATION);
            eq(AbilityState.IMPLEMENTED, AbilityStatusResolver.resolve(frost, species, "cold_resistance").state(),
                    "cold adaptation resolves on " + species);
            FakeHost frostHost = new FakeHost(); frostHost.cold = true;
            check(invoke("cold_resistance", frost, frostHost).executed(), "cold adaptation executor works on " + species);
            check(frostHost.effects.contains("minecraft:resistance:100:0"), "cold adaptation applies resistance on " + species);
        }
        // Appearance separation: armor trait alone grants neither thorn_reflect ability nor reflection.
        ResolvedPhenotype armorOnly = resolve("minecraft:cow", GeneCatalog.ARMOR);
        check(armorOnly.hasTrait("armor"), "armor appearance trait is present");
        check(!armorOnly.hasAbility("thorn_reflect"), "armor appearance does not grant thorn_reflect ability");
        AbilityStatus noGene = AbilityStatusResolver.resolve(armorOnly, "minecraft:cow", "thorn_reflect");
        eq(AbilityState.REGISTERED, noGene.state(), "armor-only host has no thorn_reflect gene");
        eq("NO_GENE", noGene.reasonCode(), "armor-only host reason is NO_GENE, not trait-based");
        // Empty species restriction set follows open semantics.
        SpeciesAbilityAdapterSpec builtinCow = SpeciesAbilityAdapterRegistry.get("minecraft:cow");
        check(builtinCow != null && builtinCow.supportedAbilities().isEmpty() && builtinCow.blockedAbilities().isEmpty(),
                "builtin cow adapter uses empty open restriction set");
        check(SpeciesAbilityAdapterRegistry.checkSupport("minecraft:cow", "thorn_reflect",
                List.of(GeneCatalog.THORN_ARMOR)).supported(), "empty adapter restriction allows all compatible abilities");
        // Unknown species also falls back to open semantics.
        check(SpeciesAbilityAdapterRegistry.checkSupport("test:unknown_species", "luminous_night_glow",
                List.of(GeneCatalog.LUMINOUS)).supported(), "species without adapter falls back to open default");
    }

    // ------------------------------------------------------------------ declared / diagnostics
    private static void declaredOnlyAndDiagnostics() {
        resetAll();
        PhenotypeRegistries.resetExtensionsForTesting();
        PhenotypeResolver.clearCache();
        try {
            GeneDefinition declaredGene = GeneDefinition.of("testaddon:declared_gene", "", GeneCategory.PHYSICAL,
                    Set.of(), Set.of(), 120, 0, false, GeneMetadata.of().ability("testaddon:test_declared"));
            check(GeneRegistry.registerExternal(declaredGene), "synthetic declared gene registered");
            AbilitySpec declared = AbilityRegistry.registerExtension("testaddon",
                    AbilitySpec.declared("testaddon:test_declared"));
            check(!declared.executable(), "declared addon ability is not executable");

            ResolvedPhenotype phenotype = resolve("minecraft:cow", "testaddon:declared_gene");
            ResolvedAbility resolved = phenotype.ability("testaddon:test_declared");
            check(resolved != null && resolved.expressed() && !resolved.executedByExecutor(),
                    "declared-only ability is expressed but not falsely executable");
            check(phenotype.hasDiagnostic("ABILITY_NOT_EXECUTABLE"), "declared-only diagnostic present");
            AbilityStatus status = AbilityStatusResolver.resolve(phenotype, "minecraft:cow", "testaddon:test_declared");
            eq(AbilityState.DECLARED_ONLY, status.state(), "declared-only status");
            eq("ABILITY_NOT_EXECUTABLE", status.reasonCode(), "declared-only reason code");
            check(!AbilityStatusResolver.isImplemented("testaddon:test_declared"),
                    "declared-only ability is never reported implemented");

            // Executable spec with a missing executor must fail honestly, not claim IMPLEMENTED.
            GeneDefinition missingGene = GeneDefinition.of("testaddon:missing_gene", "", GeneCategory.PHYSICAL,
                    Set.of(), Set.of(), 121, 0, false, GeneMetadata.of().ability("testaddon:missing_ability"));
            check(GeneRegistry.registerExternal(missingGene), "synthetic missing-executor gene registered");
            AbilityRegistry.registerExtension("testaddon",
                    AbilitySpec.builder("testaddon:missing_ability", "testaddon:no_such_exec").build());
            ResolvedPhenotype missingPhenotype = resolve("minecraft:cow", "testaddon:missing_gene");
            check(missingPhenotype.hasDiagnostic("ABILITY_EXECUTOR_MISSING"), "missing executor diagnostic present");
            AbilityStatus missingStatus = AbilityStatusResolver.resolve(missingPhenotype, "minecraft:cow",
                    "testaddon:missing_ability");
            eq(AbilityState.FAILED, missingStatus.state(), "missing executor status is FAILED");
            eq("ABILITY_EXECUTOR_MISSING", missingStatus.reasonCode(), "missing executor reason code");
            check(!AbilityStatusResolver.isImplemented("testaddon:missing_ability"),
                    "missing executor ability is not reported implemented");

            // Unregistered ability expressed by a gene is FAILED / ABILITY_UNREGISTERED.
            GeneDefinition ghostGene = GeneDefinition.of("testaddon:ghost_gene", "", GeneCategory.PHYSICAL,
                    Set.of(), Set.of(), 122, 0, false, GeneMetadata.of().ability("testaddon:ghost_ability"));
            check(GeneRegistry.registerExternal(ghostGene), "synthetic unregistered-ability gene registered");
            ResolvedPhenotype ghostPhenotype = resolve("minecraft:cow", "testaddon:ghost_gene");
            AbilityStatus ghost = AbilityStatusResolver.resolve(ghostPhenotype, "minecraft:cow", "testaddon:ghost_ability");
            eq(AbilityState.FAILED, ghost.state(), "unregistered ability status is FAILED");
            eq("ABILITY_UNREGISTERED", ghost.reasonCode(), "unregistered ability reason code");

            // Distinguish no gene / not expressed / disabled / runtime failure.
            ResolvedPhenotype emptyPhenotype = resolve("minecraft:cow", GeneCatalog.GLOW);
            AbilityStatus noGene = AbilityStatusResolver.resolve(emptyPhenotype, "minecraft:cow", "thorn_reflect");
            eq(AbilityState.REGISTERED, noGene.state(), "no gene state is REGISTERED");
            eq("NO_GENE", noGene.reasonCode(), "no gene reason code");

            AbilityStatus notExpressed = AbilityStatusResolver.resolve(new AbilityStatusResolver.Query(
                    "minecraft:cow", Set.of(GeneCatalog.THORN_ARMOR), emptyPhenotype, "thorn_reflect",
                    false, "", ""));
            eq(AbilityState.REGISTERED, notExpressed.state(), "present but not expressed state is REGISTERED");
            eq("NOT_EXPRESSED", notExpressed.reasonCode(), "not expressed reason code");

            ResolvedPhenotype thornPhenotype = resolve("minecraft:cow", GeneCatalog.THORN_ARMOR);
            AbilityStatus disabled = AbilityStatusResolver.resolve(new AbilityStatusResolver.Query(
                    "minecraft:cow", Set.of(GeneCatalog.THORN_ARMOR), thornPhenotype, "thorn_reflect",
                    true, "", ""));
            eq(AbilityState.DISABLED, disabled.state(), "runtime disabled state");
            eq("ABILITY_DISABLED", disabled.reasonCode(), "runtime disabled reason code");

            AbilityStatus failed = AbilityStatusResolver.resolve(new AbilityStatusResolver.Query(
                    "minecraft:cow", Set.of(GeneCatalog.THORN_ARMOR), thornPhenotype, "thorn_reflect",
                    false, "BOOM", "executor exploded"));
            eq(AbilityState.FAILED, failed.state(), "runtime failure state");
            eq("BOOM", failed.reasonCode(), "runtime failure reason code preserved");
            check(failed.summary().contains("BOOM"), "failure summary exposes reason code");

            AbilityStatus ready = AbilityStatusResolver.resolve(thornPhenotype, "minecraft:cow", "thorn_reflect");
            eq(AbilityState.IMPLEMENTED, ready.state(), "baseline ready status");
            eq("READY", ready.reasonCode(), "ready reason code");
            check(ready.effective(), "ready status is effective");
        } finally {
            resetAll();
        }
    }

    private static void speciesAdaptersAndParameters() {
        resetAll();
        SpeciesAbilityAdapterSpec pigAdapter = SpeciesAbilityAdapterSpec.builder("minecraft:pig")
                .support("lay_egg").block("thorn_reflect").parameter("cold_resistance.max_biome_temperature", 2.0d)
                .parameter("lay_egg.chance", 0.75d).build();
        check(GeneCoreApi.registerSpeciesAbilityAdapter(pigAdapter), "external species ability adapter registered");
        SpeciesAbilityAdapterRegistry.SupportResult blocked = SpeciesAbilityAdapterRegistry.checkSupport(
                "minecraft:pig", "thorn_reflect", List.of(GeneCatalog.THORN_ARMOR));
        check(!blocked.supported() && blocked.code().equals("SPECIES_ABILITY_BLOCKED"), "adapter block returns UNSUPPORTED reason");
        SpeciesAbilityAdapterRegistry.SupportResult notListed = SpeciesAbilityAdapterRegistry.checkSupport(
                "minecraft:pig", "luminous_night_glow", List.of(GeneCatalog.LUMINOUS));
        check(!notListed.supported() && notListed.code().equals("SPECIES_ABILITY_NOT_SUPPORTED"), "whitelist rejects unlisted ability");
        SpeciesAbilityAdapterRegistry.SupportResult allowed = SpeciesAbilityAdapterRegistry.checkSupport(
                "minecraft:pig", "lay_egg", List.of(GeneCatalog.CHICKEN_LAY_EGG));
        check(allowed.supported(), "whitelisted ability passes adapter");
        Map<String, String> merged = SpeciesAbilityAdapterRegistry.mergedParameters("minecraft:pig", "cold_resistance",
                AbilityRegistry.get("cold_resistance"));
        eq("2.0", merged.get("max_biome_temperature"), "adapter ability-scoped parameter overrides spec parameter");
        Map<String, String> mergedLay = SpeciesAbilityAdapterRegistry.mergedParameters("minecraft:pig", "lay_egg",
                AbilityRegistry.get("lay_egg"));
        eq("0.75", mergedLay.get("chance"), "adapter override merges with default params");
        ResolvedPhenotype pigThorn = resolve("minecraft:pig", GeneCatalog.THORN_ARMOR);
        AbilityStatus status = AbilityStatusResolver.resolve(pigThorn, "minecraft:pig", "thorn_reflect");
        eq(AbilityState.UNSUPPORTED, status.state(), "adapter-blocked species reports UNSUPPORTED");
        eq("SPECIES_ABILITY_BLOCKED", status.reasonCode(), "adapter-blocked reason code");
        // Gene species incompatibility even without adapter block.
        resetAll();
        SpeciesAbilityAdapterSpec chickenAdapter = SpeciesAbilityAdapterSpec.builder("minecraft:chicken").build();
        SpeciesAbilityAdapterRegistry.registerExternal("test", chickenAdapter);
        ResolvedPhenotype chicken = resolve("minecraft:chicken", "sheep_wool");
        AbilityStatus incompatible = AbilityStatusResolver.resolve(new AbilityStatusResolver.Query("minecraft:chicken",
                Set.of("sheep_wool"), chicken, "wool_growth", false, "", ""));
        eq(AbilityState.UNSUPPORTED, incompatible.state(), "gene-declared incompatibility reports UNSUPPORTED");
        eq("GENE_SPECIES_INCOMPATIBLE", incompatible.reasonCode(), "gene incompatibility reason code");
        resetAll();
    }

    // ------------------------------------------------------------------ overrides & atomicity
    private static void overrideBindingsAndAtomicity() {
        resetAll();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        AddonDescriptor descriptor = AddonDescriptor.builder("overaddon", "1.0.0").name("Override Addon")
                .authors("Test").build();
        check(GeneCoreApi.registerAddon(descriptor, ctx -> {
            check(ctx.registerAbilityExecutor("custom_exec", c -> AbilityExecutionResult.success("CUSTOM_EXEC")),
                    "addon ability executor staged");
            check(ctx.registerAbility(ctx_ability("overaddon:custom_ability", "overaddon:custom_exec")),
                    "addon ability definition staged");
            ctx.abilityExecutors().replace("thorn_reflect", "custom_thorn", 100, c -> AbilityExecutionResult.success("CUSTOM_THORN"));
            ctx.abilityExecutors().cancel("venom_bite", 50, "test cancel");
        }), "override addon registered");
        platform.freeze();
        check(AbilityExecutionRegistry.contains("overaddon:custom_exec"), "addon ability executor committed");
        AbilitySpec customThorn = AbilityRegistry.get("thorn_reflect");
        AbilityExecutionRegistry.ResolvedExecutor resolved = AbilityExecutionRegistry.resolveExecutor("thorn_reflect", customThorn);
        check(resolved.kind() == AbilityExecutionRegistry.ResolutionKind.OVERRIDE, "replacement binding owns thorn_reflect");
        eq("overaddon:custom_thorn", resolved.executorId(), "replacement executor id recorded");
        eq("CUSTOM_THORN", resolved.executor().execute(null).code(), "replacement executor is the one selected");
        check(AbilityExecutionRegistry.isCancelled("venom_bite"), "cancel binding disables venom_bite");
        AbilityExecutionRegistry.ResolvedExecutor cancelled = AbilityExecutionRegistry.resolveExecutor("venom_bite",
                AbilityRegistry.get("venom_bite"));
        check(cancelled.kind() == AbilityExecutionRegistry.ResolutionKind.CANCELED, "cancel resolution kind");
        ResolvedPhenotype thorn = resolve("minecraft:chicken", GeneCatalog.THORN_ARMOR);
        AbilityStatus overridden = AbilityStatusResolver.resolve(thorn, "minecraft:chicken", "thorn_reflect");
        eq(AbilityState.IMPLEMENTED, overridden.state(), "replaced ability stays IMPLEMENTED via override");
        ResolvedPhenotype venom = resolve("minecraft:chicken", GeneCatalog.VENOM_FANG);
        AbilityStatus cancelledStatus = AbilityStatusResolver.resolve(venom, "minecraft:chicken", "venom_bite");
        eq(AbilityState.DISABLED, cancelledStatus.state(), "cancelled ability reports DISABLED");
        eq("ABILITY_CANCELLED", cancelledStatus.reasonCode(), "cancelled reason code");
        check(!AbilityStatusResolver.isImplemented("venom_bite"), "cancelled ability not reported implemented");

        // Stage 02 registry snapshot/restore covers ability executors, bindings and species adapters.
        resetAll();
        PhenotypeRegistries.Snapshot baseline = PhenotypeRegistries.snapshotState();
        long before = PhenotypeRegistries.version();
        AbilityExecutionRegistry.registerExtensionExecutor("atomicaddon", "atomic_exec", c -> AbilityExecutionResult.success("X"));
        AbilityExecutionRegistry.registerExtensionBinding("atomicaddon", "venom_bite",
                AbilityExecutionRegistry.BindingKind.CANCEL, 10, "", null, "atomic cancel");
        SpeciesAbilityAdapterRegistry.registerExtension("atomicaddon",
                SpeciesAbilityAdapterSpec.builder("minecraft:cow").block("wool_growth").build());
        check(PhenotypeRegistries.version() != before, "registry version changes on ability registry updates");
        PhenotypeRegistries.restoreState(baseline);
        PhenotypeRegistries.freeze();
        check(!AbilityExecutionRegistry.contains("atomicaddon:atomic_exec"), "snapshot restore removes extension executor");
        check(!AbilityExecutionRegistry.isCancelled("venom_bite"), "snapshot restore removes binding");
        check(SpeciesAbilityAdapterRegistry.checkSupport("minecraft:cow", "wool_growth", List.of(GeneCatalog.SHEEP_WOOL)).supported(),
                "snapshot restore removes species ability adapter");
        resetAll();
    }

    private static AbilitySpec ctx_ability(String id, String executorId) {
        return AbilitySpec.builder(id, executorId).trigger(AbilityTrigger.STATE_CHANGE).build();
    }

    // ------------------------------------------------------------------ runtime state / diagnostics
    private static void runtimeStateCooldownAndDiagnostics() {
        AbilityRuntimeState state = new AbilityRuntimeState();
        state.onPhenotypeChanged(List.of("thorn_reflect", "lay_egg"));
        check(state.isReady("thorn_reflect"), "new ability ready");
        state.setCooldown("thorn_reflect", 40);
        eq(40, state.cooldown("thorn_reflect"), "cooldown recorded");
        state.advanceTo(100);
        state.advanceTo(110);
        eq(30, state.cooldown("thorn_reflect"), "cooldown decrements with tick delta");
        state.advanceTo(140);
        check(state.isReady("thorn_reflect"), "cooldown expires at zero");
        state.setCooldown("lay_egg", 20);
        state.onPhenotypeChanged(List.of("thorn_reflect"));
        check(state.isReady("lay_egg"), "removed ability cooldown is dropped on phenotype change");
        state.recordRun("thorn_reflect", AbilityTrigger.EVENT, "incoming_damage",
                AbilityExecutionResult.failed("BOOM", "bad"), 10);
        eq("BOOM", state.lastFailure("thorn_reflect"), "failure recorded per ability");
        state.recordRun("thorn_reflect", AbilityTrigger.EVENT, "incoming_damage",
                AbilityExecutionResult.success("OK"), 11);
        check(state.lastFailure("thorn_reflect") == null, "success clears prior failure");
        check(AbilityPolicy.canExecuteOnSide(false), "server side executes abilities");
        check(!AbilityPolicy.canExecuteOnSide(true), "client side never executes abilities");
        check(AbilityPolicy.canReadStatusOnSide(true), "client may read synced status");
        AbilityDiagnosticLog.clear();
        check(AbilityDiagnosticLog.shouldLog("k", 0, 200), "first diagnostic logs");
        check(!AbilityDiagnosticLog.shouldLog("k", 10, 200), "repeated diagnostic suppressed within interval");
        check(AbilityDiagnosticLog.shouldLog("k", 210, 200), "diagnostic logs again after interval");
        for (int i = 0; i < 300; i++) {
            AbilityDiagnosticLog.record(new AbilityDiagnosticEntry("C", "a", "#1", "m" + i, i));
        }
        eq(AbilityDiagnosticLog.MAX_ENTRIES, AbilityDiagnosticLog.entries().size(), "diagnostic buffer is bounded");
        AbilityDiagnosticLog.clear();
    }

    // ------------------------------------------------------------------ cache & wire
    private static void cacheInvalidationAndNetworkConsistency() {
        resetAll();
        ExtensionPlatform.getInstance().resetForTesting();
        ResolvedPhenotype first = resolve("minecraft:chicken", GeneCatalog.THORN_ARMOR);
        check(first.isAbilityExecutable("thorn_reflect"), "baseline thorn_reflect executable");
        AbilityExecutionRegistry.cancelExternal("test", "thorn_reflect", 100, "test cancel");
        ResolvedPhenotype afterCancel = resolve("minecraft:chicken", GeneCatalog.THORN_ARMOR);
        check(afterCancel != first, "ability registry version change invalidates phenotype cache");
        check(!afterCancel.isAbilityExecutable("thorn_reflect"), "cancelled ability resolves non-executable");
        check(afterCancel.hasDiagnostic("ABILITY_CANCELLED"), "cancelled diagnostic attached to phenotype");
        AbilityExecutionRegistry.clearBindingsForTesting();
        PhenotypeResolver.clearCache();
        ResolvedPhenotype normal = resolve("minecraft:chicken", GeneCatalog.THORN_ARMOR);
        AbilityStatus beforeStatus = AbilityStatusResolver.resolve(normal, "minecraft:chicken", "thorn_reflect");
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        PhenotypeWireCodec.encode(buffer, normal);
        ResolvedPhenotype decoded = PhenotypeWireCodec.decode(buffer);
        AbilityStatus afterStatus = AbilityStatusResolver.resolve(decoded, "minecraft:chicken", "thorn_reflect");
        eq(beforeStatus.state(), afterStatus.state(), "network-decoded phenotype preserves ability state");
        eq(beforeStatus.executorId(), afterStatus.executorId(), "network-decoded phenotype preserves executor id");
        eq(beforeStatus.reasonCode(), afterStatus.reasonCode(), "network-decoded phenotype preserves diagnostic reason");
        check(decoded.isAbilityExecutable("thorn_reflect"), "network-decoded phenotype keeps executable flag");
        eq(normal.resolvedAbilities().size(), decoded.resolvedAbilities().size(), "network round-trip preserves ability count");
        eq("thorn_reflect", decoded.resolvedAbilities().get(0).id(), "network round-trip preserves ability id");
        eq("READY", afterStatus.reasonCode(), "client can derive identical READY status from synced phenotype");
    }

    // ------------------------------------------------------------------ source audit
    private static void sourceAuditChecks() {
        String builtin = read("src/main/java/com/genecore/foundation/ability/BuiltinAbilityExecutors.java");
        check(!builtin.contains("instanceof"), "builtin ability executors contain no instanceof species checks");
        check(!builtin.contains("EntityType"), "builtin ability executors contain no EntityType checks");
        check(!builtin.contains("net.minecraft.client"), "builtin ability executors contain no client classes");
        for (String species : List.of("Chicken", "Cow", "Sheep", "ThornCowEntity", "LuminousChickenEntity", "FrostCrystalSheepEntity")) {
            check(!builtin.contains(species), "builtin executor has no species class reference: " + species);
        }
        String host = read("src/main/java/com/genecore/genecore/AbilityRuntimeHost.java");
        check(!host.contains("net.minecraft.client"), "ability runtime host is server-only (no client imports)");
        for (String species : List.of("EntityType.CHICKEN", "EntityType.COW", "EntityType.SHEEP",
                "instanceof Chicken", "instanceof Cow", "instanceof Sheep", "ThornCowEntity",
                "LuminousChickenEntity", "FrostCrystalSheepEntity")) {
            check(!host.contains(species), "runtime host contains no concrete species branch: " + species);
        }
        String system = read("src/main/java/com/genecore/genecore/AbilityExecutionSystem.java");
        check(system.contains("isClientSide") && system.contains("AbilityPolicy.canExecuteOnSide"),
                "execution system enforces client/server isolation");
        check(!system.contains("instanceof Chicken") && !system.contains("instanceof Cow") && !system.contains("instanceof Sheep"),
                "execution system has no species checks");
        check(!system.contains("profile.isActive("), "execution system never reads raw active gene flags");
        String events = read("src/main/java/com/genecore/genecore/GeneCoreEvents.java");
        for (String forbidden : List.of("instanceof Chicken", "instanceof Cow", "instanceof Sheep", "EntityType.",
                "AbstractVillager", "ShearsItem", "HybridMerchant", "MobEffects.")) {
            check(!events.contains(forbidden), "event router contains no old ability logic: " + forbidden);
        }
        check(events.contains("AbilityExecutionSystem.handleEvent("), "event router delegates to unified system");
        String engine = read("src/main/java/com/genecore/genecore/ExpressionEngine.java");
        check(!engine.contains("periodicProduction") && !engine.contains("instanceof Chicken"),
                "ExpressionEngine has no inline ability/species logic");
        check(engine.contains("AbilityExecutionSystem.tick("), "ExpressionEngine delegates periodic abilities");
        String effects = read("src/main/java/com/genecore/genecore/MutantVariantEffects.java");
        check(!effects.contains("profile.isActive("), "facade has no raw gene checks");
        for (String forbidden : List.of("instanceof LuminousChickenEntity", "instanceof FrostCrystalSheepEntity",
                "instanceof ThornCowEntity", "EntityType.CHICKEN", "EntityType.COW", "EntityType.SHEEP")) {
            check(!effects.contains(forbidden), "old mutant species ability branch removed: " + forbidden);
        }
        for (String path : List.of("src/main/java/com/genecore/foundation/ability/AbilityState.java",
                "src/main/java/com/genecore/foundation/ability/AbilityStatusResolver.java",
                "src/main/java/com/genecore/foundation/ability/AbilityExecutionRegistry.java",
                "src/main/java/com/genecore/foundation/ability/AbilityHost.java")) {
            check(!read(path).contains("net.minecraft.client"), "ability foundation has no client import: " + path);
        }
        String api = read("src/main/java/com/genecore/api/GeneCoreApi.java");
        for (String forbidden : List.of(" remove", " replace", " unregister", " disable", " delete", " override")) {
            for (java.lang.reflect.Method method : GeneCoreApi.class.getDeclaredMethods()) {
                check(!method.getName().toLowerCase(java.util.Locale.ROOT).contains(forbidden.trim()),
                        "GeneCoreApi keeps additive naming: " + method.getName());
            }
        }
        check(api.contains("abilityExecutors()") && api.contains("registerSpeciesAbilityAdapter(")
                        && api.contains("abilityStatus(") && api.contains("abilityDiagnostics()"),
                "GeneCoreApi exposes Stage 02 ability API surface");
    }
}
