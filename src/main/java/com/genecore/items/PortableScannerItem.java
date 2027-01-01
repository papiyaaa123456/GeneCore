package com.genecore.items;

import java.util.ArrayList;
import java.util.List;

import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.GrowthSnapshot;
import com.genecore.genecore.MutantVariant;
import com.genecore.genecore.MutantVariantEngine;
import com.genecore.network.GrowthInfoPayload;
import com.genecore.registry.ModAttachments;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Portable gene scanner. Right-click a creature to analyse its genome and display its genes,
 * species, variant and growth state. Research/codex progression and quest events were removed in
 * v1.0 P2 in favour of the tutorial book.
 */
public class PortableScannerItem extends Item {
    public PortableScannerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (player.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        String species = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
        GeneticProfile profile = target.hasData(ModAttachments.GENETIC_PROFILE.get())
                ? target.getData(ModAttachments.GENETIC_PROFILE.get()) : null;
        List<String> genes = profile == null ? List.of() : profile.allGeneIds();
        List<String> toDisplay = new ArrayList<>(genes);
        if (genes.isEmpty()) {
            for (Gene gene : GeneCatalog.naturalGenesOf(species)) {
                toDisplay.add(gene.id());
            }
        }
        if (profile != null) {
            MutantVariant variant = MutantVariantEngine.variantOf(target);
            if (variant != null) {
                player.displayClientMessage(Component.translatable("message.genecore.scanner.variant",
                        Component.translatable(variant.nameKey())).withStyle(ChatFormatting.LIGHT_PURPLE), false);
            }
        }
        player.displayClientMessage(Component.translatable("message.genecore.scanner.result",
                target.getDisplayName(), GeneCoreStacks.speciesName(species)).withStyle(ChatFormatting.GREEN), false);
        if (!toDisplay.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.genecore.scanner.genes",
                    GeneCoreStacks.geneList(toDisplay)).withStyle(ChatFormatting.GRAY), false);
        }
        player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F, 1.4F);
        player.getCooldowns().addCooldown(this, 15);

        GrowthSnapshot snapshot = GrowthSnapshot.capture(target, profile);
        if (player instanceof ServerPlayer serverPlayer) {
            PacketDistributor.sendToPlayer(serverPlayer, new GrowthInfoPayload(snapshot));
        }
        return InteractionResult.SUCCESS;
    }
}
