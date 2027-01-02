package com.genecore.items;

import java.util.List;
import java.util.Locale;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.runtime.AnimalDataService;
import com.genecore.foundation.runtime.HostingService;
import com.genecore.genecore.GeneticProfile;
import com.genecore.registry.ModAttachments;
import com.genecore.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Stage 20 bio container: captures one live genetic animal into a portable data record and can
 * release the exact same individual again. Used to move animals into production / mutagen / mating
 * chambers without spawning duplicates.
 */
public class BioContainerItem extends Item {
    public BioContainerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (target instanceof Player) {
            return InteractionResult.PASS;
        }
        if (player.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (Stage20Stacks.animalOf(stack) != null) {
            return InteractionResult.PASS;
        }
        if (player.level() instanceof ServerLevel server) {
            // Every living creature can be captured, including wild animals without a genetic
            // profile. Non-genetic creatures receive a stable individual record with an empty
            // genome; their vanilla age-derived growth stage is preserved on release.
            GeneticProfile profile = target.hasData(ModAttachments.GENETIC_PROFILE.get())
                    ? target.getData(ModAttachments.GENETIC_PROFILE.get()) : new GeneticProfile();
            if (profile == null) {
                profile = new GeneticProfile();
            }
            AnimalDataService.ensureIdentity(target, profile);
            AnimalData data = AnimalDataService.toAnimalData(target, profile);
            if (!data.hasIndividualId()) {
                player.displayClientMessage(Component.translatable("message.genecore.bio_container.failed")
                        .withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            }
            // Replace the held stack instead of only mutating the passed reference: the server
            // must broadcast the new component to the client before the entity is discarded,
            // otherwise the container looks empty on the client and cannot be used to release.
            ItemStack filled = stack.copy();
            filled.set(ModDataComponents.ANIMAL_DATA.get(), data);
            player.setItemInHand(hand, filled);
            player.getInventory().setChanged();
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.containerMenu.broadcastChanges();
            }
            target.discard();
            player.displayClientMessage(Component.translatable("message.genecore.bio_container.captured",
                    Stage20Stacks.itemName(data.speciesId())).withStyle(ChatFormatting.GREEN), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        AnimalData data = Stage20Stacks.animalOf(stack);
        if (data == null) {
            return InteractionResultHolder.pass(stack);
        }
        if (!(level instanceof ServerLevel server)) {
            return InteractionResultHolder.success(stack);
        }
        boolean released = release(server, player, stack, hand, player.position());
        return released ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        ItemStack stack = context.getItemInHand();
        if (Stage20Stacks.animalOf(stack) == null) {
            return InteractionResult.PASS;
        }
        if (!(context.getLevel() instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }
        Direction face = context.getClickedFace();
        BlockPos spawnPos = context.getClickedPos().relative(face);
        boolean released = release(server, player, stack, context.getHand(), Vec3.atBottomCenterOf(spawnPos));
        return released ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    private static boolean release(ServerLevel server, Player player, ItemStack stack, InteractionHand hand, Vec3 spawn) {
        AnimalData data = Stage20Stacks.animalOf(stack);
        if (data == null) {
            return false;
        }
        HostingService.Outcome outcome = HostingService.spawnIndividual(server, data, spawn);
        if (!outcome.ok()) {
            player.displayClientMessage(Component.translatable("message.genecore.bio_container.release_blocked")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        ItemStack emptied = stack.copy();
        emptied.remove(ModDataComponents.ANIMAL_DATA.get());
        player.setItemInHand(hand, emptied);
        player.getInventory().setChanged();
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.containerMenu.broadcastChanges();
        }
        player.displayClientMessage(Component.translatable("message.genecore.bio_container.released",
                Stage20Stacks.itemName(data.speciesId())).withStyle(ChatFormatting.GREEN), true);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        AnimalData data = Stage20Stacks.animalOf(stack);
        if (data == null) {
            tooltip.add(Component.translatable("tooltip.genecore.bio_container.empty").withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.add(Component.translatable("tooltip.genecore.bio_container.species",
                Stage20Stacks.itemName(data.speciesId())).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("growth.genecore.stage." + data.growthStage().toLowerCase(Locale.ROOT))
                .withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.translatable("tooltip.genecore.bio_container.personality",
                Component.translatable("personality.genecore." + data.personality().name().toLowerCase(Locale.ROOT)))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.genecore.bio_container.id",
                data.individualId().substring(0, Math.min(8, data.individualId().length()))).withStyle(ChatFormatting.DARK_GRAY));
    }
}
