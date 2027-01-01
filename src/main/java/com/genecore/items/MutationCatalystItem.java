package com.genecore.items;

import java.util.List;

import com.genecore.genecore.ExpressionEngine;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.MutationRiskEngine;
import com.genecore.registry.ModAttachments;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Stage 13 mutation catalyst. Right-clicking a living creature with a non-empty genetic profile
 * forces exactly one server-authoritative mutation roll using the existing
 * {@link MutationRiskEngine} against the existing mutation pool.
 * Unlike natural spawn/breeding rolls this is a deliberate player action, so it is one explicit
 * 10% event per use with no cooldown; it never rolls in a tick loop. Without any eligible candidate
 * gene the catalyst is not consumed.
 */
public class MutationCatalystItem extends Item {
    public MutationCatalystItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (player.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!target.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            player.displayClientMessage(Component.translatable("message.genecore.mutation_catalyst.no_profile")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        GeneticProfile profile = target.getData(ModAttachments.GENETIC_PROFILE.get());
        if (profile.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.genecore.mutation_catalyst.no_profile")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        String species = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
        List<String> genes = profile.allGeneIds();
        if (genes.size() >= MutationRiskEngine.MAX_GENES
                || MutationRiskEngine.eligiblePool(species, genes).isEmpty()) {
            player.displayClientMessage(Component.translatable("message.genecore.mutation_catalyst.no_candidates")
                    .withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.FAIL;
        }
        MutationRiskEngine.Result risk = MutationRiskEngine.roll(species, genes,
                MutationRiskEngine.SOURCE_MUTATION_CATALYST, player.level().random);
        boolean mutated = false;
        if (risk.mutated() && !profile.hasGene(risk.geneId()) && profile.addInherited(risk.geneId())) {
            mutated = true;
            profile.addMutationCount(1);
            profile.recordMutationResult(risk.geneId(), risk.source());
            ExpressionEngine.refresh(target, profile, true);
            target.setData(ModAttachments.GENETIC_PROFILE.get(), profile);
            target.syncData(ModAttachments.GENETIC_PROFILE.get());
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        if (mutated) {
            player.displayClientMessage(Component.translatable("message.genecore.mutation_catalyst.mutated",
                    target.getDisplayName(), GeneCoreStacks.geneLabel(risk.geneId()))
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        } else {
            player.displayClientMessage(Component.translatable("message.genecore.mutation_catalyst.no_mutation",
                    Math.round(risk.chance() * 100.0D)).withStyle(ChatFormatting.GRAY), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.genecore.mutation_catalyst").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.genecore.mutation_catalyst.usage").withStyle(ChatFormatting.DARK_GRAY));
    }
}
