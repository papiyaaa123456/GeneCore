package com.genecore.items;

import java.util.List;

import com.genecore.config.MutantVariantConfig;
import com.genecore.genecore.ExpressionEngine;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.MutantVariant;
import com.genecore.genecore.MutantVariantSettings;
import com.genecore.registry.ModAttachments;
import com.genecore.registry.ModEntities;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * Random mutant creature egg. Using it on a block hatches one juvenile member of the three
 * original native GeneCore species (luminous chicken, thorn cow or frost crystal sheep, selected
 * by the server RNG) carrying its natural signature gene in a synced {@link GeneticProfile}. From
 * that point breeding, sampling, gene editing and natural mutation all use the generic pathways.
 */
public class MutantCreatureEggItem extends Item {
    public MutantCreatureEggItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        Player player = context.getPlayer();
        if (player == null || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            player.displayClientMessage(Component.translatable("message.genecore.mutant_egg.cooldown")
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResult.FAIL;
        }
        BlockPos clicked = context.getClickedPos();
        Direction face = context.getClickedFace();
        BlockPos spawnPos = clicked.relative(face);
        if (!level.isInWorldBounds(spawnPos) || !level.getBlockState(spawnPos).isAir()
                || !level.getWorldBorder().isWithinBounds(spawnPos)) {
            return InteractionResult.FAIL;
        }
        MutantVariant[] variants = MutantVariant.values();
        MutantVariant variant = variants[serverLevel.random.nextInt(variants.length)];
        EntityType<?> type = switch (variant) {
            case LUMINOUS_CHICKEN -> ModEntities.LUMINOUS_CHICKEN.get();
            case THORN_COW -> ModEntities.THORN_COW.get();
            case FROST_CRYSTAL_SHEEP -> ModEntities.FROST_CRYSTAL_SHEEP.get();
        };
        Entity created = type.create(serverLevel);
        if (!(created instanceof LivingEntity living)) {
            return InteractionResult.FAIL;
        }
        GeneticProfile profile = new GeneticProfile();
        profile.addGene(variant.primaryTriggerGene(), variant.species());
        living.setData(ModAttachments.GENETIC_PROFILE.get(), profile);
        living.moveTo(spawnPos.getX() + 0.5D, spawnPos.getY(), spawnPos.getZ() + 0.5D, player.getYRot(), 0.0F);
        if (living instanceof AgeableMob ageable) {
            ageable.setBaby(true);
        }
        ExpressionEngine.refresh(living, profile, true);
        living.syncData(ModAttachments.GENETIC_PROFILE.get());
        if (!serverLevel.addFreshEntity(living)) {
            return InteractionResult.FAIL;
        }
        ItemStack stack = context.getItemInHand();
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        MutantVariantSettings settings = MutantVariantConfig.settings();
        if (settings.mutantEggCooldownTicks() > 0) {
            player.getCooldowns().addCooldown(this, settings.mutantEggCooldownTicks());
        }
        serverLevel.playSound(null, spawnPos, SoundEvents.CHICKEN_EGG, SoundSource.PLAYERS, 1.0F, 1.0F);
        player.displayClientMessage(Component.translatable("message.genecore.mutant_egg.spawned",
                Component.translatable(variant.nameKey())).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.genecore.mutant_creature_egg").withStyle(ChatFormatting.GRAY));
    }
}
