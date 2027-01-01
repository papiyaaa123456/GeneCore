package com.genecore.items;

import java.util.List;

import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.SampleGeneProfile;
import com.genecore.registry.ModAttachments;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Tissue sampler. Right-click a naturally occurring mutant species to obtain its dedicated
 * biological sample. Sampling is invasive and deals 2 damage (one heart) to the target on a
 * successful collection. Vanilla hosts are rejected because they no longer carry samples; DNA
 * itself is produced only by processing biological samples/extracts.
 */
public class SamplerItem extends Item {
    /** 2 health points = one red heart, matching the sampling injury shown in-game. */
    public static final float SAMPLING_DAMAGE = 2.0F;

    public SamplerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (player.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            player.displayClientMessage(Component.translatable("message.genecore.sampler.cooldown")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        String species = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
        GeneticProfile profile = target.hasData(ModAttachments.GENETIC_PROFILE.get())
                ? target.getData(ModAttachments.GENETIC_PROFILE.get()) : null;
        List<String> capturedGenes = SampleGeneProfile.capture(species,
                profile == null ? List.of() : profile.allGeneIds());
        ItemStack result = GeneCoreStacks.sampleOf(species, capturedGenes);
        if (result.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.genecore.sampler.unsupported")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        if (!player.getInventory().add(result)) {
            player.drop(result, false);
        }
        target.hurt(target.damageSources().generic(), SAMPLING_DAMAGE);
        player.getCooldowns().addCooldown(this, 40);
        player.playSound(SoundEvents.BOTTLE_FILL, 1.0F, 1.0F);
        player.displayClientMessage(Component.translatable("message.genecore.sampler.success",
                GeneCoreStacks.speciesName(species)).withStyle(ChatFormatting.GREEN), true);
        return InteractionResult.SUCCESS;
    }

}
