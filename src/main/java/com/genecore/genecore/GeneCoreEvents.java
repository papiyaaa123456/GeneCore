package com.genecore.genecore;

import com.genecore.items.GeneCoreStacks;
import com.genecore.entities.OriginalSpeciesData;
import com.genecore.registry.ModAttachments;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Game bus listeners tying the genetic system into vanilla entities. All gene behaviour is generic
 * (keyed by gene id) so it works on any living entity, never on a hardcoded species.
 *
 * <p>v1.0 P2: natural mutation on world spawn (FinalizeSpawnEvent) was removed together with the
 * natural mutation spawning system. Mod animals use vanilla AI and vanilla spawning rules. Research,
 * codex and quest bookkeeping were removed in favour of the tutorial book.</p>
 */
public final class GeneCoreEvents {
    private GeneCoreEvents() {
    }

    /** Server-side genetic tick for entities carrying a profile. */
    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        if (living.level().isClientSide()) {
            return;
        }
        OriginalSpeciesData.ensureProfile(living);
        if (living instanceof AgeableMob ageable && living.level() instanceof ServerLevel serverLevel) {
            GrowthSystem.syncIfChanged(serverLevel, ageable);
        }
        if (!living.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return;
        }
        GeneticProfile profile = living.getData(ModAttachments.GENETIC_PROFILE.get());
        if (!profile.isEmpty()) {
            ExpressionEngine.tick(living, profile);
            if (living.level() instanceof ServerLevel serverLevel) {
                MutantVariantEffects.tick(living, profile, serverLevel);
            }
        }
    }

    /** Re-applies transient attribute modifiers after the entity (re)enters a level. */
    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        OriginalSpeciesData.ensureProfile(living);
        if (living instanceof AgeableMob ageable) {
            GrowthSystem.syncIfChanged(serverLevel, ageable);
        }
        if (!living.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return;
        }
        GeneticProfile profile = living.getData(ModAttachments.GENETIC_PROFILE.get());
        if (!profile.isEmpty()) {
            profile.forceRefresh = true;
            ExpressionEngine.refresh(living, profile, true);
        }
    }

    /** Inheritance when two modified animals breed: Mendelian transmission, compatibility, mutations. */
    @SubscribeEvent
    public static void onBabySpawn(BabyEntitySpawnEvent event) {
        AgeableMob child = event.getChild();
        if (child == null) {
            return;
        }
        LivingEntity parentA = event.getParentA();
        LivingEntity parentB = event.getParentB();
        GeneticProfile pa = parentA != null && parentA.hasData(ModAttachments.GENETIC_PROFILE.get())
                ? parentA.getData(ModAttachments.GENETIC_PROFILE.get()) : null;
        GeneticProfile pb = parentB != null && parentB.hasData(ModAttachments.GENETIC_PROFILE.get())
                ? parentB.getData(ModAttachments.GENETIC_PROFILE.get()) : null;
        if ((pa == null || pa.isEmpty()) && (pb == null || pb.isEmpty())) {
            return;
        }
        GeneticProfile childProfile = ExpressionEngine.inherit(pa, pb, child);
        if (childProfile.isEmpty()) {
            return;
        }
        child.setData(ModAttachments.GENETIC_PROFILE.get(), childProfile);
        ExpressionEngine.refresh(child, childProfile, false);
        Player player = event.getCausedByPlayer();
        if (player != null) {
            player.displayClientMessage(Component.translatable("message.genecore.breeding.inherited",
                    child.getDisplayName(), GeneCoreStacks.geneList(childProfile.allGeneIds())).withStyle(ChatFormatting.GRAY), false);
        }
    }

    /** Interaction-driven genes: milking, shearing and trading. */
    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Level level = event.getLevel();
        if (level.isClientSide()) {
            return;
        }
        Entity target = event.getTarget();
        if (!(target instanceof LivingEntity living)) {
            return;
        }
        Player player = event.getEntity();
        InteractionHand hand = event.getHand();
        ItemStack stack = event.getItemStack();

        if (!living.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return;
        }
        GeneticProfile profile = living.getData(ModAttachments.GENETIC_PROFILE.get());
        if (profile.isEmpty()) {
            return;
        }

        // 1) milking with an empty bucket (cow_milk gene)
        if (stack.is(Items.BUCKET) && profile.isFunctionActive(GeneCatalog.COW_MILK) && !(living instanceof Cow)
                && !player.getCooldowns().isOnCooldown(Items.BUCKET)) {
            if (living instanceof AgeableMob ageable && ageable.isBaby()) {
                return;
            }
            level.playSound(null, living.blockPosition(), SoundEvents.COW_MILK, SoundSource.NEUTRAL, 1.0F, 1.0F);
            if (!player.getAbilities().instabuild) {
                ItemStack milk = new ItemStack(Items.MILK_BUCKET);
                if (stack.getCount() == 1) {
                    player.setItemInHand(hand, milk);
                } else {
                    stack.shrink(1);
                    if (!player.getInventory().add(milk)) {
                        player.drop(milk, false);
                    }
                }
            }
            player.getCooldowns().addCooldown(Items.BUCKET, 20);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }

        // 2) shearing with shears (sheep_wool gene)
        if (stack.getItem() instanceof ShearsItem && profile.isFunctionActive(GeneCatalog.SHEEP_WOOL) && !(living instanceof Sheep)
                && !player.getCooldowns().isOnCooldown(Items.SHEARS)) {
            if (living instanceof AgeableMob ageable && ageable.isBaby()) {
                return;
            }
            RandomSource random = level.getRandom();
            int count = 1 + random.nextInt(3);
            ItemEntity drop = new ItemEntity(level, living.getX(), living.getY() + 0.4, living.getZ(),
                    new ItemStack(Items.WHITE_WOOL, count));
            drop.setDeltaMovement((random.nextDouble() - 0.5) * 0.15, 0.15, (random.nextDouble() - 0.5) * 0.15);
            drop.setDefaultPickUpDelay();
            level.addFreshEntity(drop);
            stack.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND
                    ? net.minecraft.world.entity.EquipmentSlot.MAINHAND : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
            level.playSound(null, living.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.NEUTRAL, 1.0F, 1.0F);
            player.getCooldowns().addCooldown(Items.SHEARS, 60);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }

        // 3) trading with an empty hand (villager_trade gene)
        if (stack.isEmpty() && !player.isShiftKeyDown() && profile.isFunctionActive(GeneCatalog.VILLAGER_TRADE)
                && !(living instanceof AbstractVillager) && !(living instanceof Player)) {
            if (living instanceof AgeableMob ageable && ageable.isBaby()) {
                return;
            }
            HybridMerchant merchant = new HybridMerchant(living);
            merchant.openTradingScreen(player, Component.translatable("container.genecore.trade", living.getDisplayName()), 1);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /** Toxic spines mutation: attackers are poisoned. */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        if (!entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return;
        }
        GeneticProfile profile = entity.getData(ModAttachments.GENETIC_PROFILE.get());
        if (profile.isFunctionActive(GeneCatalog.TOXIC_SPINES)) {
            Entity source = event.getSource().getEntity();
            if (source instanceof LivingEntity attacker && attacker != entity
                    && !(attacker instanceof Player player && player.getAbilities().instabuild)) {
                attacker.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0, true, true));
            }
        }
        if (entity.level() instanceof ServerLevel serverLevel) {
            MutantVariantEffects.reflectMeleeDamage(entity, profile, event, serverLevel);
        }
    }
}
