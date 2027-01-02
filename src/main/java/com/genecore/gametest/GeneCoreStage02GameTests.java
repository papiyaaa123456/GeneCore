package com.genecore.gametest;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.genecore.GeneCore;
import com.genecore.api.GeneCoreApi;
import com.genecore.foundation.ability.AbilityExecutionRegistry;
import com.genecore.foundation.ability.AbilityExecutionResult;
import com.genecore.foundation.ability.AbilityPolicy;
import com.genecore.foundation.ability.AbilityState;
import com.genecore.foundation.ability.AbilityStatus;
import com.genecore.foundation.ability.AbilityStatusResolver;
import com.genecore.foundation.ability.SpeciesAbilityAdapterRegistry;
import com.genecore.foundation.ability.SpeciesAbilityAdapterSpec;
import com.genecore.foundation.phenotype.AbilityRegistry;
import com.genecore.foundation.phenotype.AbilitySpec;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.genecore.AbilityExecutionSystem;
import com.genecore.genecore.ExpressionEngine;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneticProfile;
import com.genecore.registry.ModAttachments;

import io.netty.buffer.Unpooled;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Stage 02 real-game GameTests (run with {@code gradlew runGameTestServer}): real damage events,
 * real mob effects, real profile sync wire data, override bindings and species adapters on a
 * dedicated server.
 */
@GameTestHolder(GeneCore.MODID)
@PrefixGameTestTemplate(false)
public class GeneCoreStage02GameTests {
    private static final String TEMPLATE = "genecore_platform";

    private static String speciesOf(LivingEntity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    private static GeneticProfile equip(LivingEntity entity, String... geneIds) {
        GeneticProfile profile = ExpressionEngine.buildFromGenes(speciesOf(entity), List.of(geneIds));
        entity.setData(ModAttachments.GENETIC_PROFILE.get(), profile);
        ExpressionEngine.refresh(entity, profile, false);
        return profile;
    }

    private static Zombie spawnZombie(GameTestHelper helper, int x, int z) {
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, x, 1, z);
        zombie.setNoAi(true);
        return zombie;
    }

    private static float health(LivingEntity entity) {
        return entity.getHealth();
    }

    private static void attack(GameTestHelper helper, LivingEntity attacker, LivingEntity victim) {
        victim.hurt(helper.getLevel().damageSources().mobAttack(attacker), 2.0F);
    }

    // 1. chicken carrying thorn_armor reflects melee damage
    @GameTest(template = TEMPLATE)
    public static void thorn_armor_reflects_on_chicken(GameTestHelper helper) {
        Chicken chicken = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2);
        equip(chicken, GeneCatalog.THORN_ARMOR);
        Zombie zombie = spawnZombie(helper, 3, 2);
        AbilityStatus status = GeneCoreApi.abilityStatus(chicken, "thorn_reflect");
        helper.assertTrue(status.state() == AbilityState.IMPLEMENTED, "chicken thorn_reflect status: " + status.summary());
        float before = health(zombie);
        attack(helper, zombie, chicken);
        helper.assertTrue(health(zombie) < before, "thorn_armor chicken must reflect damage to melee attacker, zombie "
                + before + " -> " + health(zombie));
        helper.succeed();
    }

    // 2. cow carrying thorn_armor reflects melee damage
    @GameTest(template = TEMPLATE)
    public static void thorn_armor_reflects_on_cow(GameTestHelper helper) {
        Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, 2, 1, 2);
        equip(cow, GeneCatalog.THORN_ARMOR);
        Zombie zombie = spawnZombie(helper, 3, 2);
        float before = health(zombie);
        attack(helper, zombie, cow);
        helper.assertTrue(health(zombie) < before, "thorn_armor cow must reflect damage to melee attacker, zombie "
                + before + " -> " + health(zombie));
        helper.succeed();
    }

    // 3. chicken without thorn_armor does not reflect
    @GameTest(template = TEMPLATE)
    public static void chicken_without_thorn_does_not_reflect(GameTestHelper helper) {
        Chicken chicken = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2);
        equip(chicken, GeneCatalog.GLOW);
        AbilityStatus status = GeneCoreApi.abilityStatus(chicken, "thorn_reflect");
        helper.assertTrue(status.reasonCode().equals("NO_GENE"), "chicken without thorn_armor must be NO_GENE, got " + status.summary());
        Zombie zombie = spawnZombie(helper, 3, 2);
        float before = health(zombie);
        attack(helper, zombie, chicken);
        helper.assertTrue(Math.abs(health(zombie) - before) < 1.0E-5F,
                "chicken without thorn_armor must not reflect, zombie " + before + " -> " + health(zombie));
        helper.succeed();
    }

    // 4. luminous works on different species without chicken restriction
    @GameTest(template = TEMPLATE)
    public static void luminous_works_across_species(GameTestHelper helper) {
        try {
            GeneCoreApi.registerSpeciesAbilityAdapter(SpeciesAbilityAdapterSpec.builder("minecraft:chicken")
                    .parameter("luminous_night_glow.max_block_light", 15).build());
            GeneCoreApi.registerSpeciesAbilityAdapter(SpeciesAbilityAdapterSpec.builder("minecraft:cow")
                    .parameter("luminous_night_glow.max_block_light", 15).build());
            helper.getLevel().setDayTime(18000L);
            Chicken chicken = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2);
            GeneticProfile chickenProfile = equip(chicken, GeneCatalog.LUMINOUS);
            Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, 4, 1, 2);
            GeneticProfile cowProfile = equip(cow, GeneCatalog.LUMINOUS);
            AbilityExecutionResult chickenRun = AbilityExecutionSystem.executeNow(chicken, "luminous_night_glow");
            AbilityExecutionResult cowRun = AbilityExecutionSystem.executeNow(cow, "luminous_night_glow");
            helper.assertTrue(chickenRun.executed(), "luminous must execute on chicken: " + chickenRun
                    + " night=" + helper.getLevel().isNight() + " time=" + helper.getLevel().getDayTime());
            helper.assertTrue(cowRun.executed(), "luminous must execute on cow (not just chickens): " + cowRun
                    + " night=" + helper.getLevel().isNight() + " time=" + helper.getLevel().getDayTime());
            helper.assertTrue(chickenProfile.abilityRuntime().lastRun("luminous_night_glow") != null
                            && chickenProfile.abilityRuntime().lastRun("luminous_night_glow").outcome()
                                    == AbilityExecutionResult.Outcome.SUCCESS,
                    "chicken luminous last-run recorded as SUCCESS");
            helper.assertTrue(cowProfile.abilityRuntime().lastRun("luminous_night_glow") != null
                            && cowProfile.abilityRuntime().lastRun("luminous_night_glow").outcome()
                                    == AbilityExecutionResult.Outcome.SUCCESS,
                    "cow luminous last-run recorded as SUCCESS");
        } finally {
            SpeciesAbilityAdapterRegistry.resetExtensionsForTesting();
            PhenotypeResolver.clearCache();
        }
        helper.succeed();
    }

    // 5. cold adaptation works on different species without sheep restriction
    @GameTest(template = TEMPLATE)
    public static void cold_adaptation_works_across_species(GameTestHelper helper) {
        try {
            GeneCoreApi.registerSpeciesAbilityAdapter(SpeciesAbilityAdapterSpec.builder("minecraft:chicken")
                    .parameter("cold_resistance.max_biome_temperature", 2.0d).build());
            GeneCoreApi.registerSpeciesAbilityAdapter(SpeciesAbilityAdapterSpec.builder("minecraft:cow")
                    .parameter("cold_resistance.max_biome_temperature", 2.0d).build());
            for (LivingEntity host : List.of(helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2),
                    helper.spawnWithNoFreeWill(EntityType.COW, 4, 1, 2))) {
                GeneticProfile profile = equip(host, GeneCatalog.FROST_ADAPTATION);
                AbilityExecutionResult result = AbilityExecutionSystem.executeNow(host, "cold_resistance");
                helper.assertTrue(result.executed(), "cold adaptation should execute on "
                        + speciesOf(host) + ": " + result);
                helper.assertTrue(host.hasEffect(MobEffects.DAMAGE_RESISTANCE),
                        "cold adaptation should apply resistance to " + speciesOf(host));
                helper.assertTrue(profile.abilityRuntime().lastRun("cold_resistance").code().equals("COLD_ADAPTATION"),
                        "cold adaptation run code recorded for " + speciesOf(host));
            }
        } finally {
            SpeciesAbilityAdapterRegistry.resetExtensionsForTesting();
        }
        helper.succeed();
    }

    // 6. disabled ability no longer executes and reports DISABLED
    @GameTest(template = TEMPLATE)
    public static void disabled_ability_does_not_execute(GameTestHelper helper) {
        Chicken chicken = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2);
        equip(chicken, GeneCatalog.THORN_ARMOR);
        Zombie zombie = spawnZombie(helper, 3, 2);
        try {
            AbilityExecutionSystem.setAbilityEnabled("thorn_reflect", false);
            AbilityStatus status = GeneCoreApi.abilityStatus(chicken, "thorn_reflect");
            helper.assertTrue(status.state() == AbilityState.DISABLED, "disabled ability status: " + status.summary());
            float before = health(zombie);
            attack(helper, zombie, chicken);
            helper.assertTrue(Math.abs(health(zombie) - before) < 1.0E-5F,
                    "disabled thorn_reflect must not damage attacker");
            AbilityExecutionResult manual = AbilityExecutionSystem.executeNow(chicken, "thorn_reflect");
            helper.assertTrue(manual.code().equals("ABILITY_DISABLED"), "manual disabled execution skipped: " + manual);
        } finally {
            AbilityExecutionSystem.setAbilityEnabled("thorn_reflect", true);
        }
        helper.assertTrue(GeneCoreApi.abilityStatus(chicken, "thorn_reflect").state() == AbilityState.IMPLEMENTED,
                "re-enabled ability returns to IMPLEMENTED");
        helper.succeed();
    }

    // 7. addon/global replacement owns the ability; default executor never runs alongside it
    @GameTest(template = TEMPLATE)
    public static void addon_overrides_executor_without_duplicate_default(GameTestHelper helper) {
        AtomicInteger customCalls = new AtomicInteger();
        try {
            GeneCoreApi.abilityExecutors().replace("genecore:thorn_reflect", "genecore:test_override", 500,
                    context -> {
                        customCalls.incrementAndGet();
                        return AbilityExecutionResult.success("TEST_OVERRIDE");
                    });
            PhenotypeResolver.clearCache();
            Chicken chicken = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2);
            GeneticProfile profile = equip(chicken, GeneCatalog.THORN_ARMOR);
            Zombie zombie = spawnZombie(helper, 3, 2);
            float before = health(zombie);
            attack(helper, zombie, chicken);
            helper.assertTrue(customCalls.get() == 1, "replacement executor must run once, ran " + customCalls.get());
            helper.assertTrue(profile.abilityRuntime().lastRun("thorn_reflect") != null
                            && profile.abilityRuntime().lastRun("thorn_reflect").code().equals("TEST_OVERRIDE"),
                    "replacement executor result recorded: " + profile.abilityRuntime().lastRun("thorn_reflect"));
            helper.assertTrue(Math.abs(health(zombie) - before) < 1.0E-5F,
                    "default reflection executor must not run when replacement owns the ability");
        } finally {
            AbilityExecutionRegistry.clearBindingsForTesting();
            PhenotypeResolver.clearCache();
        }
        helper.succeed();
    }

    // 8. multiple abilities coexist without overwriting each other
    @GameTest(template = TEMPLATE)
    public static void multiple_abilities_coexist_without_overwrite(GameTestHelper helper) {
        Chicken chicken = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2);
        GeneticProfile profile = equip(chicken, GeneCatalog.THORN_ARMOR, GeneCatalog.TOXIC_SPINES);
        helper.assertTrue(GeneCoreApi.abilityStatus(chicken, "thorn_reflect").state() == AbilityState.IMPLEMENTED,
                "thorn_reflect active in multi-ability host");
        helper.assertTrue(GeneCoreApi.abilityStatus(chicken, "toxic_spines").state() == AbilityState.IMPLEMENTED,
                "toxic_spines active in multi-ability host");
        Pig pigAttacker = helper.spawnWithNoFreeWill(EntityType.PIG, 3, 1, 2);
        pigAttacker.setNoAi(true);
        float before = health(pigAttacker);
        attack(helper, pigAttacker, chicken);
        helper.assertTrue(health(pigAttacker) < before, "multi-ability host still reflects thorns damage");
        helper.assertTrue(pigAttacker.hasEffect(MobEffects.POISON), "multi-ability host still poisons attacker; lastRun="
                + profile.abilityRuntime().lastRun("toxic_spines") + " attackerAlive=" + pigAttacker.isAlive()
                + " attackerHealth=" + pigAttacker.getHealth() + " status=" + GeneCoreApi.abilityStatus(chicken, "toxic_spines"));
        helper.assertTrue(profile.abilityRuntime().lastRun("thorn_reflect") != null
                        && profile.abilityRuntime().lastRun("thorn_reflect").outcome()
                                == AbilityExecutionResult.Outcome.SUCCESS,
                "thorn_reflect last run recorded alongside toxic_spines");
        helper.assertTrue(profile.abilityRuntime().lastRun("toxic_spines") != null
                        && profile.abilityRuntime().lastRun("toxic_spines").outcome()
                                == AbilityExecutionResult.Outcome.SUCCESS,
                "toxic_spines last run recorded alongside thorn_reflect");
        helper.succeed();
    }

    // 9. phenotype change refreshes ability availability in both directions
    @GameTest(template = TEMPLATE)
    public static void phenotype_change_updates_abilities(GameTestHelper helper) {
        Chicken chicken = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2);
        equip(chicken, GeneCatalog.GLOW);
        AbilityStatus before = GeneCoreApi.abilityStatus(chicken, "thorn_reflect");
        helper.assertTrue(before.reasonCode().equals("NO_GENE"), "initial chicken has no thorn_reflect: " + before.summary());

        GeneticProfile withThorn = equip(chicken, GeneCatalog.THORN_ARMOR);
        helper.assertTrue(withThorn.hasGene(GeneCatalog.THORN_ARMOR), "mutated profile now has thorn_armor");
        AbilityStatus after = GeneCoreApi.abilityStatus(chicken, "thorn_reflect");
        helper.assertTrue(after.state() == AbilityState.IMPLEMENTED, "thorn_reflect becomes available after refresh: " + after.summary());
        helper.assertTrue(withThorn.resolvedPhenotype() != null && withThorn.resolvedPhenotype().hasAbility("thorn_reflect"),
                "cached resolved phenotype updated after refresh");
        Zombie zombie = spawnZombie(helper, 3, 2);
        float beforeHealth = health(zombie);
        attack(helper, zombie, chicken);
        helper.assertTrue(health(zombie) < beforeHealth, "newly gained thorn_reflect executes immediately");

        equip(chicken, GeneCatalog.GLOW);
        AbilityStatus removed = GeneCoreApi.abilityStatus(chicken, "thorn_reflect");
        helper.assertTrue(removed.reasonCode().equals("NO_GENE"), "removed gene also removes ability: " + removed.summary());
        Zombie second = spawnZombie(helper, 5, 5);
        float secondBefore = health(second);
        attack(helper, second, chicken);
        helper.assertTrue(Math.abs(health(second) - secondBefore) < 1.0E-5F, "lost thorn_reflect no longer reflects");
        helper.succeed();
    }

    // 10. unimplemented / unknown abilities are never reported implemented
    @GameTest(template = TEMPLATE)
    public static void declared_only_not_reported_implemented(GameTestHelper helper) {
        helper.assertFalse(GeneCoreApi.isAbilityImplemented("genecore:not_a_real_ability"),
                "unknown ability is never implemented");
        for (AbilitySpec spec : AbilityRegistry.all()) {
            helper.assertTrue(GeneCoreApi.isAbilityImplemented(spec.id()),
                    "built-in ability has a wired executor: " + spec.id());
        }
        Chicken chicken = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2);
        equip(chicken, GeneCatalog.THORN_ARMOR);
        for (AbilityStatus status : GeneCoreApi.abilityStatuses(chicken)) {
            helper.assertFalse(status.state() == AbilityState.DECLARED_ONLY,
                    "no built-in ability may report DECLARED_ONLY: " + status.summary());
        }
        helper.succeed();
    }

    // 11. client/server execution isolation policy
    @GameTest(template = TEMPLATE)
    public static void client_server_isolation_policy(GameTestHelper helper) {
        helper.assertFalse(helper.getLevel().isClientSide, "GameTest runs on logical server");
        helper.assertTrue(AbilityPolicy.canExecuteOnSide(false), "server side can execute abilities");
        helper.assertFalse(AbilityPolicy.canExecuteOnSide(true), "client side never executes abilities");
        helper.assertTrue(AbilityPolicy.canReadStatusOnSide(true), "client side may read synced status");
        Chicken chicken = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2);
        equip(chicken, GeneCatalog.HEAT_TOLERANCE);
        helper.assertTrue(chicken.level() instanceof net.minecraft.server.level.ServerLevel,
                "ability execution host requires a ServerLevel");
        helper.assertTrue(AbilityExecutionSystem.executeNow(chicken, "heat_resistance").executed(),
                "server-side ability executes normally");
        helper.assertTrue(chicken.hasEffect(MobEffects.FIRE_RESISTANCE),
                "server-side execution applies the real Minecraft effect");
        helper.succeed();
    }

    // 12. network-synced phenotype produces identical ability status
    @GameTest(template = TEMPLATE)
    public static void network_sync_preserves_ability_state(GameTestHelper helper) {
        Chicken chicken = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2);
        GeneticProfile profile = equip(chicken, GeneCatalog.THORN_ARMOR);
        AbilityStatus before = AbilityStatusResolver.resolve(profile.resolvedPhenotype(), speciesOf(chicken), "thorn_reflect");
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        GeneticProfile.STREAM_CODEC.encode(buffer, profile);
        GeneticProfile decoded = GeneticProfile.STREAM_CODEC.decode(buffer);
        ResolvedPhenotype synced = decoded.resolvedPhenotype();
        helper.assertTrue(synced != null, "stream codec transports resolved phenotype");
        AbilityStatus after = AbilityStatusResolver.resolve(synced, speciesOf(chicken), "thorn_reflect");
        helper.assertTrue(before.state() == AbilityState.IMPLEMENTED && after.state() == AbilityState.IMPLEMENTED,
                "ability status stays IMPLEMENTED after network round-trip: " + before.summary() + " -> " + after.summary());
        helper.assertTrue(before.executorId().equals(after.executorId()), "executor id preserved over network");
        helper.assertTrue(before.reasonCode().equals(after.reasonCode()), "diagnostic reason preserved over network");
        helper.assertTrue(synced.hasAbility("thorn_reflect") && synced.isAbilityExecutable("thorn_reflect"),
                "synced phenotype keeps expressed + executable ability");
        buffer.release();
        helper.succeed();
    }

    // 13. unsupported species adapter blocks ability execution
    @GameTest(template = TEMPLATE)
    public static void unsupported_species_does_not_execute(GameTestHelper helper) {
        try {
            GeneCoreApi.registerSpeciesAbilityAdapter(SpeciesAbilityAdapterSpec.builder("minecraft:pig")
                    .support("lay_egg").block("thorn_reflect").build());
            Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2, 1, 2);
            GeneticProfile profile = equip(pig, GeneCatalog.THORN_ARMOR);
            AbilityStatus status = GeneCoreApi.abilityStatus(pig, "thorn_reflect");
            helper.assertTrue(status.state() == AbilityState.UNSUPPORTED, "blocked species must report UNSUPPORTED: " + status.summary());
            helper.assertTrue(status.reasonCode().equals("SPECIES_ABILITY_BLOCKED"),
                    "blocked species reason code: " + status.reasonCode());
            Zombie zombie = spawnZombie(helper, 3, 2);
            float before = health(zombie);
            attack(helper, zombie, pig);
            helper.assertTrue(Math.abs(health(zombie) - before) < 1.0E-5F,
                    "unsupported species must not execute thorn_reflect");
            helper.assertFalse(profile.abilityRuntime().lastRun("thorn_reflect") != null
                            && profile.abilityRuntime().lastRun("thorn_reflect").outcome()
                                    == AbilityExecutionResult.Outcome.SUCCESS,
                    "unsupported species must not record an executed run");
        } finally {
            SpeciesAbilityAdapterRegistry.resetExtensionsForTesting();
            PhenotypeResolver.clearCache();
        }
        helper.succeed();
    }

    // 14. every built-in ability has a corresponding status check
    @GameTest(template = TEMPLATE)
    public static void all_builtin_abilities_have_status(GameTestHelper helper) {
        List<String> ids = AbilityRegistry.ids();
        helper.assertTrue(ids.size() == 27, "expected 27 built-in abilities, got " + ids.size());
        Chicken chicken = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2);
        equip(chicken, GeneCatalog.THORN_ARMOR);
        for (String id : ids) {
            AbilityStatus status = GeneCoreApi.abilityStatus(chicken, id);
            helper.assertTrue(status.state() != AbilityState.DECLARED_ONLY,
                    "built-in ability status must not be DECLARED_ONLY: " + status.summary());
            helper.assertTrue(GeneCoreApi.isAbilityImplemented(id),
                    "built-in ability implementation query true: " + id);
        }
        helper.succeed();
    }

    // 15. prolific breeder spawns one genuinely extra offspring through the unified executor
    @GameTest(template = TEMPLATE)
    public static void litter_size_spawns_extra_offspring(GameTestHelper helper) {
        Sheep parentA = helper.spawnWithNoFreeWill(EntityType.SHEEP, 2, 1, 2);
        Sheep parentB = helper.spawnWithNoFreeWill(EntityType.SHEEP, 3, 1, 2);
        equip(parentA, GeneCatalog.PROLIFIC_BREEDER);
        equip(parentB, GeneCatalog.GLOW);
        helper.assertTrue(GeneCoreApi.abilityStatus(parentA, "litter_size_plus_one").state() == AbilityState.IMPLEMENTED,
                "parent A expresses litter_size_plus_one");
        Sheep child = EntityType.SHEEP.create(helper.getLevel());
        helper.assertTrue(child != null, "could create conceptual child");
        child.setBaby(true);
        var abs = helper.absolutePos(new net.minecraft.core.BlockPos(2, 1, 2));
        child.moveTo(abs.getX(), abs.getY(), abs.getZ(), 0.0F, 0.0F);
        int before = helper.getEntities(EntityType.SHEEP, new net.minecraft.core.BlockPos(2, 1, 2), 4.0).size();
        NeoForge.EVENT_BUS.post(new BabyEntitySpawnEvent(parentA, parentB, child));
        List<Sheep> after = helper.getEntities(EntityType.SHEEP, new net.minecraft.core.BlockPos(2, 1, 2), 4.0);
        helper.assertTrue(after.size() == before + 1, "litter_size_plus_one should add exactly one extra offspring, before="
                + before + " after=" + after.size());
        boolean foundExtra = false;
        for (Sheep sheep : after) {
            if (sheep != parentA && sheep != parentB) {
                foundExtra = true;
                helper.assertTrue(sheep.isBaby(), "extra offspring should spawn as a baby");
                helper.assertTrue(sheep.hasData(ModAttachments.GENETIC_PROFILE.get()),
                        "extra offspring should inherit the child's genetic profile");
            }
        }
        helper.assertTrue(foundExtra, "expected to find the extra offspring among spawned sheep");
        helper.succeed();
    }

    // 16. a throwing executor is diagnosed as FAILED, never crashes the server or silently falls back
    @GameTest(template = TEMPLATE)
    public static void executor_exception_is_diagnosed_without_fallback(GameTestHelper helper) {
        try {
            GeneCoreApi.abilityExecutors().replace("genecore:thorn_reflect", "genecore:test_throwing", 600,
                    context -> {
                        throw new IllegalStateException("stage02 test boom");
                    });
            PhenotypeResolver.clearCache();
            Chicken chicken = helper.spawnWithNoFreeWill(EntityType.CHICKEN, 2, 1, 2);
            equip(chicken, GeneCatalog.THORN_ARMOR);
            Zombie zombie = spawnZombie(helper, 3, 2);
            float before = health(zombie);
            attack(helper, zombie, chicken);
            AbilityStatus status = GeneCoreApi.abilityStatus(chicken, "thorn_reflect");
            helper.assertTrue(status.state() == AbilityState.FAILED, "throwing executor must report FAILED: " + status.summary());
            helper.assertTrue(status.reasonCode().equals("ABILITY_EXECUTOR_EXCEPTION"),
                    "failure reason code must be preserved: " + status.reasonCode());
            helper.assertTrue(Math.abs(health(zombie) - before) < 1.0E-5F,
                    "failed override must not fall back to the default reflection executor");
            boolean diagnosed = GeneCoreApi.abilityDiagnostics().stream()
                    .anyMatch(entry -> entry.code().equals("ABILITY_EXECUTOR_EXCEPTION")
                            && entry.abilityId().equals("thorn_reflect"));
            helper.assertTrue(diagnosed, "throwing executor must be recorded in the diagnostic buffer");
        } finally {
            AbilityExecutionRegistry.clearBindingsForTesting();
            AbilityExecutionSystem.setAbilityEnabled("thorn_reflect", true);
            AbilityExecutionSystem.resetRuntimeForTesting();
            PhenotypeResolver.clearCache();
        }
        helper.succeed();
    }
}
