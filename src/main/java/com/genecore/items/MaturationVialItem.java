package com.genecore.items;

import java.util.List;

import com.genecore.genecore.GrowthSystem;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Stage 8 maturation vial: advances a supported juvenile/adolescent creature by 4000 vanilla
 * growth ticks and immediately refreshes its synced growth stage + stage-scaled gene attributes.
 * Adults and unsupported creatures reject the vial without consuming it.
 */
public class MaturationVialItem extends Item {
    /** One vial accelerates the vanilla age counter by this many ticks (about 1/6 of baby growth). */
    public static final int MATURATION_TICKS = 4000;
    public static final int USE_COOLDOWN_TICKS = 20;

    public MaturationVialItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (player.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(target instanceof AgeableMob mob) || !GrowthSystem.isSupportedSpecies(mob.getType())) {
            player.displayClientMessage(Component.translatable("message.genecore.maturation.unsupported")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.PASS;
        }
        if (mob.getAge() >= 0) {
            player.displayClientMessage(Component.translatable("message.genecore.maturation.adult", mob.getDisplayName())
                    .withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.CONSUME;
        }
        mob.setAge(Math.min(0, mob.getAge() + MATURATION_TICKS));
        if (mob.level() instanceof ServerLevel serverLevel) {
            GrowthSystem.syncIfChanged(serverLevel, mob);
            serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    mob.getX(), mob.getY() + mob.getBbHeight() * 0.6D, mob.getZ(),
                    12, 0.35D, 0.35D, 0.35D, 0.02D);
        }
        mob.level().playSound(null, mob.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 0.8F, 1.25F);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        player.getCooldowns().addCooldown(this, USE_COOLDOWN_TICKS);
        player.displayClientMessage(Component.translatable("message.genecore.maturation.success",
                mob.getDisplayName(), GrowthSystem.growthPercent(mob.getAge())).withStyle(ChatFormatting.GREEN), true);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.genecore.maturation_vial.hint").withStyle(ChatFormatting.GRAY));
    }
}