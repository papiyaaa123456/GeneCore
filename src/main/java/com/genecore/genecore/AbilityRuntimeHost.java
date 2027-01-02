package com.genecore.genecore;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.genecore.config.MutantVariantConfig;
import com.genecore.foundation.ability.AbilityHost;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.registry.ModAttachments;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Server-side {@link AbilityHost} implementation. Every method here is generic across living
 * entities, vanilla or modded: no concrete species class or EntityType is referenced. It is only
 * constructed by {@code AbilityExecutionSystem} on the logical server.
 */
public final class AbilityRuntimeHost implements AbilityHost {
    private static final ThreadLocal<Set<Integer>> REFLECTION_GUARD = ThreadLocal.withInitial(HashSet::new);

    private final LivingEntity entity;
    private final ServerLevel level;
    private final GeneticProfile profile;
    private final ResolvedPhenotype phenotype;
    private final Object event;
    private final Map<String, Object> data;

    AbilityRuntimeHost(LivingEntity entity, ServerLevel level, GeneticProfile profile,
            ResolvedPhenotype phenotype, Object event, Map<String, Object> data) {
        this.entity = entity;
        this.level = level;
        this.profile = profile;
        this.phenotype = phenotype;
        this.event = event;
        this.data = data == null ? Map.of() : new LinkedHashMap<>(data);
    }

    private Player player() {
        Object value = this.data.get("player");
        return value instanceof Player p ? p : null;
    }

    private InteractionHand hand() {
        Object value = this.data.get("hand");
        return value instanceof InteractionHand h ? h : InteractionHand.MAIN_HAND;
    }

    private LivingIncomingDamageEvent damageEvent() {
        return this.event instanceof LivingIncomingDamageEvent e ? e : null;
    }

    private PlayerInteractEvent.EntityInteract interactEvent() {
        return this.event instanceof PlayerInteractEvent.EntityInteract e ? e : null;
    }

    private static ResourceLocation rl(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim().toLowerCase(java.util.Locale.ROOT);
        return ResourceLocation.tryParse(trimmed.indexOf(':') >= 0 ? trimmed : "minecraft:" + trimmed);
    }

    private static Item item(String id) {
        ResourceLocation key = rl(id);
        if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) {
            return null;
        }
        Item item = BuiltInRegistries.ITEM.get(key);
        return item == Items.AIR ? null : item;
    }

    private void sound(String soundId, float volume, float pitch) {
        ResourceLocation key = rl(soundId);
        if (key == null) {
            return;
        }
        Optional<Holder.Reference<SoundEvent>> holder = BuiltInRegistries.SOUND_EVENT.getHolder(key);
        holder.ifPresent(ref -> this.level.playSound(null, this.entity.blockPosition(), ref.value(),
                SoundSource.NEUTRAL, volume, pitch));
    }

    @Override
    public long gameTime() {
        return this.level.getGameTime();
    }

    @Override
    public float healthFraction() {
        return this.entity.getMaxHealth() <= 0.0F ? 0.0F : this.entity.getHealth() / this.entity.getMaxHealth();
    }

    @Override
    public boolean isBaby() {
        return this.entity instanceof AgeableMob ageable && ageable.isBaby();
    }

    @Override
    public boolean isCrouching() {
        return this.entity.isCrouching();
    }

    @Override
    public boolean isColdEnvironment(double maxBiomeTemperature) {
        return this.level.getBiome(this.entity.blockPosition()).value().getBaseTemperature() <= maxBiomeTemperature;
    }

    @Override
    public boolean isNightAndDark(int maxBlockLight) {
        long timeOfDay = Math.floorMod(this.level.getDayTime(), 24000L);
        boolean night = this.level.isNight() || timeOfDay >= 13000L && timeOfDay <= 23000L;
        return night && this.level.getMaxLocalRawBrightness(this.entity.blockPosition()) <= maxBlockLight;
    }

    @Override
    public double randomDouble() {
        return this.entity.getRandom().nextDouble();
    }

    @Override
    public boolean isFeatureEnabled(String feature) {
        var settings = MutantVariantConfig.settings();
        if (feature == null) {
            return true;
        }
        return switch (feature.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "luminous" -> settings.luminousEnabled();
            case "frost" -> settings.coldAdaptationActive();
            case "thorn" -> settings.reflectsThorns();
            default -> true;
        };
    }

    @Override
    public String parameterOverride(String abilityId, String key) {
        if (abilityId == null || key == null) {
            return null;
        }
        var settings = MutantVariantConfig.settings();
        String id = abilityId.trim().toLowerCase(java.util.Locale.ROOT);
        String param = key.trim().toLowerCase(java.util.Locale.ROOT);
        return switch (id) {
            case "luminous_night_glow" -> switch (param) {
                case "max_block_light" -> Integer.toString(settings.luminousMaxBlockLight());
                case "count" -> Integer.toString(settings.luminousParticleCount());
                default -> null;
            };
            case "cold_resistance" -> switch (param) {
                case "duration" -> Integer.toString(settings.frostResistanceDurationTicks());
                case "amplifier" -> Integer.toString(settings.frostResistanceAmplifier());
                case "freeze_reduction" -> Integer.toString(settings.frostFreezeReduction());
                case "max_biome_temperature" -> Double.toString(settings.frostMaxBiomeTemperature());
                default -> null;
            };
            case "thorn_reflect" -> switch (param) {
                case "damage" -> Double.toString(settings.thornReflectDamage());
                default -> null;
            };
            default -> null;
        };
    }

    @Override
    public int cooldownOverride(String abilityId, int fallback) {
        if (abilityId == null) {
            return fallback;
        }
        var settings = MutantVariantConfig.settings();
        return switch (abilityId.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "luminous_night_glow" -> settings.luminousIntervalTicks();
            case "cold_resistance" -> settings.frostPulseIntervalTicks();
            default -> fallback;
        };
    }

    @Override
    public boolean dropItem(String itemId, int minCount, int maxCount) {
        Item item = item(itemId);
        if (item == null) {
            return false;
        }
        int lo = Math.max(1, minCount);
        int hi = Math.max(lo, maxCount);
        int count = lo + (hi > lo ? this.entity.getRandom().nextInt(hi - lo + 1) : 0);
        ItemEntity drop = new ItemEntity(this.level, this.entity.getX(), this.entity.getY() + 0.3D,
                this.entity.getZ(), new ItemStack(item, count));
        drop.setPickUpDelay(10);
        this.level.addFreshEntity(drop);
        return true;
    }

    @Override
    public void playSound(String soundId, float volume, float pitch) {
        this.sound(soundId, volume, pitch);
    }

    @Override
    public boolean spawnParticles(String particleId, int count) {
        ResourceLocation key = rl(particleId);
        if (key == null) {
            return false;
        }
        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.get(key);
        if (!(type instanceof ParticleOptions options)) {
            return false;
        }
        this.level.sendParticles(options, this.entity.getX(),
                this.entity.getY() + this.entity.getBbHeight() * 0.70D, this.entity.getZ(),
                Math.max(1, count), 0.22D, 0.16D, 0.22D, 0.0D);
        return true;
    }

    @Override
    public boolean applyMobEffect(String effectId, int durationTicks, int amplifier) {
        Holder<MobEffect> holder = MobEffectExecutor.holder(effectId);
        if (holder == null) {
            return false;
        }
        this.entity.addEffect(new MobEffectInstance(holder, Math.max(1, durationTicks), Math.max(0, amplifier),
                true, true));
        return true;
    }

    @Override
    public boolean removeMobEffect(String effectId) {
        Holder<MobEffect> holder = MobEffectExecutor.holder(effectId);
        if (holder == null || !this.entity.hasEffect(holder)) {
            return false;
        }
        this.entity.removeEffect(holder);
        return true;
    }

    @Override
    public boolean reduceFrozenTicks(int amount) {
        if (this.entity.getTicksFrozen() <= 0 || amount <= 0) {
            return false;
        }
        this.entity.setTicksFrozen(Math.max(0, this.entity.getTicksFrozen() - amount));
        return true;
    }

    @Override
    public boolean accelerateGrowth(int extraTicks) {
        if (!(this.entity instanceof AgeableMob ageable) || !ageable.isBaby() || extraTicks <= 0) {
            return false;
        }
        int age = ageable.getAge();
        if (age >= 0) {
            return false;
        }
        int next = Math.min(0, age + extraTicks);
        if (next == age) {
            return false;
        }
        ageable.setAge(next);
        return true;
    }

    @Override
    public boolean climbWall(double upwardVelocity) {
        if (!this.entity.horizontalCollision || upwardVelocity <= 0.0D) {
            return false;
        }
        Vec3 delta = this.entity.getDeltaMovement();
        if (delta.y >= upwardVelocity) {
            return false;
        }
        this.entity.setDeltaMovement(delta.x, upwardVelocity, delta.z);
        this.entity.resetFallDistance();
        return true;
    }

    @Override
    public int attractNearbySpecies(double radius, double speed) {
        double r = Math.max(1.0D, Math.min(32.0D, radius));
        double s = Math.max(0.1D, Math.min(4.0D, speed));
        int moved = 0;
        for (Mob other : this.level.getEntitiesOfClass(Mob.class, this.entity.getBoundingBox().inflate(r),
                other -> other != this.entity && other.isAlive() && other.getType() == this.entity.getType())) {
            if (other.getNavigation().moveTo(this.entity, s)) {
                moved++;
            }
        }
        return moved;
    }

    @Override
    public int highlightNearbyOres(double radius) {
        int r = (int) Math.max(1.0D, Math.min(12.0D, radius));
        BlockPos center = this.entity.blockPosition();
        int found = 0;
        for (int dx = -r; dx <= r && found < 32; dx++) {
            for (int dy = -r; dy <= r && found < 32; dy++) {
                for (int dz = -r; dz <= r && found < 32; dz++) {
                    BlockPos pos = center.offset(dx, dy, dz);
                    var state = this.level.getBlockState(pos);
                    if (state.isAir()) {
                        continue;
                    }
                    ResourceLocation key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                    if (key == null || !key.getPath().endsWith("_ore")) {
                        continue;
                    }
                    this.level.sendParticles(net.minecraft.core.particles.ParticleTypes.GLOW,
                            pos.getX() + 0.5D, pos.getY() + 0.8D, pos.getZ() + 0.5D, 2, 0.12D, 0.12D, 0.12D, 0.0D);
                    found++;
                }
            }
        }
        return found;
    }

    @Override
    public int echolocate(double radius) {
        double r = Math.max(1.0D, Math.min(32.0D, radius));
        int pinged = 0;
        for (LivingEntity other : this.level.getEntitiesOfClass(LivingEntity.class,
                this.entity.getBoundingBox().inflate(r), other -> other != this.entity && other.isAlive())) {
            other.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, true, false));
            pinged++;
        }
        this.sound("minecraft:entity.bat.takeoff", 0.7F, 1.2F);
        return pinged;
    }

    @Override
    public boolean milkWithBucket(String requiredItemId, String resultItemId, int cooldownTicks, String soundId) {
        Player player = this.player();
        PlayerInteractEvent.EntityInteract interact = this.interactEvent();
        if (player == null || interact == null || interact.isCanceled()) {
            return false;
        }
        Item required = item(requiredItemId);
        Item result = item(resultItemId);
        if (required == null || result == null) {
            return false;
        }
        ItemStack stack = player.getItemInHand(this.hand());
        if (!stack.is(required) || player.getCooldowns().isOnCooldown(required)) {
            return false;
        }
        this.sound(soundId, 1.0F, 1.0F);
        if (!player.getAbilities().instabuild) {
            ItemStack product = new ItemStack(result);
            if (stack.getCount() == 1) {
                player.setItemInHand(this.hand(), product);
            } else {
                stack.shrink(1);
                if (!player.getInventory().add(product)) {
                    player.drop(product, false);
                }
            }
        }
        if (cooldownTicks > 0) {
            player.getCooldowns().addCooldown(required, cooldownTicks);
        }
        interact.setCanceled(true);
        interact.setCancellationResult(InteractionResult.SUCCESS);
        return true;
    }

    @Override
    public boolean shearWool(String toolItemId, String woolItemId, int minCount, int maxCount,
            int cooldownTicks, String soundId) {
        Player player = this.player();
        PlayerInteractEvent.EntityInteract interact = this.interactEvent();
        if (player == null || interact == null || interact.isCanceled()) {
            return false;
        }
        Item tool = item(toolItemId);
        Item wool = item(woolItemId);
        if (tool == null || wool == null) {
            return false;
        }
        ItemStack stack = player.getItemInHand(this.hand());
        if (!stack.is(tool) || player.getCooldowns().isOnCooldown(tool)) {
            return false;
        }
        int lo = Math.max(1, minCount);
        int hi = Math.max(lo, maxCount);
        int count = lo + (hi > lo ? this.level.getRandom().nextInt(hi - lo + 1) : 0);
        ItemEntity drop = new ItemEntity(this.level, this.entity.getX(), this.entity.getY() + 0.4D,
                this.entity.getZ(), new ItemStack(wool, count));
        drop.setDeltaMovement((this.level.getRandom().nextDouble() - 0.5D) * 0.15D, 0.15D,
                (this.level.getRandom().nextDouble() - 0.5D) * 0.15D);
        drop.setDefaultPickUpDelay();
        this.level.addFreshEntity(drop);
        stack.hurtAndBreak(1, player, this.hand() == InteractionHand.MAIN_HAND
                ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        this.sound(soundId, 1.0F, 1.0F);
        if (cooldownTicks > 0) {
            player.getCooldowns().addCooldown(tool, cooldownTicks);
        }
        interact.setCanceled(true);
        interact.setCancellationResult(InteractionResult.SUCCESS);
        return true;
    }

    @Override
    public boolean openTradeMenu() {
        Player player = this.player();
        PlayerInteractEvent.EntityInteract interact = this.interactEvent();
        if (player == null || interact == null || interact.isCanceled() || player.isShiftKeyDown()
                || player == this.entity) {
            return false;
        }
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) {
            return false;
        }
        HybridMerchant merchant = new HybridMerchant(this.entity);
        merchant.openTradingScreen(player,
                Component.translatable("container.genecore.trade", this.entity.getDisplayName()), 1);
        interact.setCanceled(true);
        interact.setCancellationResult(InteractionResult.SUCCESS);
        return true;
    }

    @Override
    public boolean requestExtraOffspring(int count) {
        if (!(this.event instanceof BabyEntitySpawnEvent spawn)) {
            return false;
        }
        Object sharedObj = this.data.get("shared");
        if (sharedObj instanceof Map<?, ?> sharedRaw) {
            @SuppressWarnings("unchecked")
            Map<String, Object> shared = (Map<String, Object>) sharedRaw;
            if (shared.containsKey("litter_bonus_applied")) {
                return false;
            }
            shared.put("litter_bonus_applied", Boolean.TRUE);
        }
        AgeableMob child = spawn.getChild();
        if (child == null) {
            return false;
        }
        EntityType<?> type = child.getType();
        Entity created = type.create(this.level);
        if (!(created instanceof AgeableMob extra)) {
            return false;
        }
        if (child.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            GeneticProfile childProfile = child.getData(ModAttachments.GENETIC_PROFILE.get());
            extra.setData(ModAttachments.GENETIC_PROFILE.get(), childProfile.copy());
        }
        extra.setBaby(true);
        extra.moveTo(child.getX(), child.getY(), child.getZ(), child.getYRot(), child.getXRot());
        this.level.addFreshEntity(extra);
        return true;
    }

    @Override
    public boolean isEventCanceled() {
        LivingIncomingDamageEvent damage = this.damageEvent();
        if (damage != null) {
            return damage.isCanceled();
        }
        PlayerInteractEvent.EntityInteract interact = this.interactEvent();
        return interact != null && interact.isCanceled();
    }

    @Override
    public boolean isFallDamage() {
        LivingIncomingDamageEvent damage = this.damageEvent();
        return damage != null && damage.getSource().is(DamageTypeTags.IS_FALL);
    }

    @Override
    public boolean isLethalDamage() {
        LivingIncomingDamageEvent damage = this.damageEvent();
        return damage != null && !damage.isCanceled() && damage.getAmount() >= this.entity.getHealth();
    }

    @Override
    public boolean preventLethalDamage() {
        LivingIncomingDamageEvent damage = this.damageEvent();
        if (damage == null) {
            return false;
        }
        damage.setCanceled(true);
        return true;
    }

    @Override
    public boolean heal(double amount) {
        if (amount <= 0.0D || this.entity.getHealth() >= this.entity.getMaxHealth()) {
            return false;
        }
        this.entity.setHealth((float) Math.min(this.entity.getMaxHealth(), this.entity.getHealth() + amount));
        return true;
    }

    @Override
    public boolean scaleIncomingDamage(double multiplier) {
        LivingIncomingDamageEvent damage = this.damageEvent();
        if (damage == null || damage.isCanceled() || damage.getAmount() <= 0.0F) {
            return false;
        }
        double clamped = Math.max(0.0D, Math.min(1.0D, multiplier));
        float next = (float) (damage.getAmount() * clamped);
        if (next >= damage.getAmount()) {
            return false;
        }
        damage.setAmount(next);
        return true;
    }

    @Override
    public boolean reflectMeleeDamage(double maxDamage, boolean capByIncoming) {
        LivingIncomingDamageEvent damage = this.damageEvent();
        if (damage == null || damage.isCanceled() || damage.getAmount() <= 0.0F) {
            return false;
        }
        MutantVariantSettings settings = MutantVariantConfig.settings();
        if (!settings.reflectsThorns()) {
            return false;
        }
        if (!(damage.getSource().getDirectEntity() instanceof LivingEntity attacker) || attacker == this.entity) {
            return false;
        }
        if (!attacker.isAlive() || attacker.isSpectator()
                || (attacker instanceof Player player && player.getAbilities().instabuild)) {
            return false;
        }
        Set<Integer> guard = REFLECTION_GUARD.get();
        int victimId = this.entity.getId();
        int attackerId = attacker.getId();
        if (guard.contains(victimId) || guard.contains(attackerId)) {
            return false;
        }
        double wanted = Math.min(settings.thornReflectDamage(), Math.max(0.0D, maxDamage));
        float amount = (float) (capByIncoming ? Math.min(wanted, damage.getAmount()) : wanted);
        if (amount <= 0.0F) {
            return false;
        }
        guard.add(victimId);
        guard.add(attackerId);
        try {
            attacker.hurt(this.level.damageSources().thorns(this.entity), amount);
            return true;
        } finally {
            guard.remove(victimId);
            guard.remove(attackerId);
            if (guard.isEmpty()) {
                REFLECTION_GUARD.remove();
            }
        }
    }

    @Override
    public boolean effectAttacker(String effectId, int durationTicks, int amplifier, boolean directMeleeOnly) {
        LivingIncomingDamageEvent damage = this.damageEvent();
        if (damage == null || damage.isCanceled()) {
            return false;
        }
        Entity source = directMeleeOnly ? damage.getSource().getDirectEntity() : damage.getSource().getEntity();
        if (!(source instanceof LivingEntity attacker) || attacker == this.entity || !attacker.isAlive()
                || attacker.isSpectator()
                || (attacker instanceof Player player && player.getAbilities().instabuild)) {
            return false;
        }
        Holder<MobEffect> holder = MobEffectExecutor.holder(effectId);
        if (holder == null) {
            return false;
        }
        attacker.addEffect(new MobEffectInstance(holder, Math.max(1, durationTicks), Math.max(0, amplifier), true, true));
        return true;
    }

    @Override
    public boolean damageAttacker(double amount) {
        LivingIncomingDamageEvent damage = this.damageEvent();
        if (damage == null || damage.isCanceled() || amount <= 0.0D) {
            return false;
        }
        Entity source = damage.getSource().getEntity();
        if (!(source instanceof LivingEntity attacker) || attacker == this.entity || !attacker.isAlive()
                || attacker.isSpectator()
                || (attacker instanceof Player player && player.getAbilities().instabuild)) {
            return false;
        }
        boolean hurt = attacker.hurt(this.level.damageSources().magic(), (float) amount);
        if (hurt) {
            this.level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,
                    attacker.getX(), attacker.getY() + attacker.getBbHeight() * 0.5D, attacker.getZ(),
                    8, 0.25D, 0.25D, 0.25D, 0.02D);
        }
        return hurt;
    }

    @Override
    public boolean effectVictim(String effectId, int durationTicks, int amplifier) {
        LivingIncomingDamageEvent damage = this.damageEvent();
        if (damage == null || damage.isCanceled()) {
            return false;
        }
        if (damage.getSource().getEntity() != this.entity && damage.getSource().getDirectEntity() != this.entity) {
            return false;
        }
        LivingEntity victim = damage.getEntity();
        if (victim == this.entity || victim == null || !victim.isAlive()) {
            return false;
        }
        Holder<MobEffect> holder = MobEffectExecutor.holder(effectId);
        if (holder == null) {
            return false;
        }
        victim.addEffect(new MobEffectInstance(holder, Math.max(1, durationTicks), Math.max(0, amplifier), true, true));
        return true;
    }
}
