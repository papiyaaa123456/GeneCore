package com.genecore.items;

import java.util.List;

import com.genecore.compat.CombinationEngine;
import com.genecore.compat.CombinationGene;
import com.genecore.compat.CombinationGeneRegistry;
import com.genecore.genecore.ExpressionEngine;
import com.genecore.genecore.GeneticProfile;
import com.genecore.registry.ModAttachments;
import com.genecore.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * Edited embryo. It can no longer hatch directly from the hotbar: the player must insert it into
 * the Embryo Growth Chamber ({@code genecore:embryo_culture_chamber}) together with culture medium
 * and energy, which grows and hatches a juvenile creature above the machine.
 */
public class CulturedEmbryoItem extends Item {
    public CulturedEmbryoItem(Properties properties) {
        super(properties);
    }

    /** Traceable source stored on combinations created by hatching this embryo type. */
    protected String combinationSource() {
        return CombinationEngine.SOURCE_EMBRYO_INCUBATION;
    }

    /** Real profile data read from an embryo stack and applied to a spawned creature. */
    public record EmbryoProfileData(boolean hasMutation, String mutationGene, String mutationSource) {
    }

    /**
     * Stage 18: single shared hatching profile path used by the Embryo Growth Chamber. Preserves
     * the embryo's mutation trace and combination source.
     */
    public static EmbryoProfileData applyEmbryoProfile(Entity entity, ItemStack embryo, String species,
            List<String> genes, String combinationSource) {
        List<String> safeGenes = genes == null ? List.of() : genes;
        String mutationSource = embryo.get(ModDataComponents.MUTATION_SOURCE.get());
        String mutationGene = embryo.get(ModDataComponents.MUTATION_GENE.get());
        boolean hasMutation = mutationSource != null && !mutationSource.isBlank()
                && mutationGene != null && !mutationGene.isBlank();
        if (entity instanceof LivingEntity living) {
            GeneticProfile profile = ExpressionEngine.buildFromGenes(species, safeGenes, combinationSource);
            if (!profile.isEmpty()) {
                CombinationEngine.apply(profile, combinationSource);
                if (hasMutation) {
                    profile.addMutationCount(1);
                    profile.recordMutationResult(mutationGene, mutationSource);
                }
                living.setData(ModAttachments.GENETIC_PROFILE.get(), profile);
                ExpressionEngine.refresh(living, profile, false);
            }
        }
        return new EmbryoProfileData(hasMutation,
                mutationGene == null ? "" : mutationGene, mutationSource == null ? "" : mutationSource);
    }

    @Override
    public Component getName(ItemStack stack) {
        String species = stack.get(ModDataComponents.SPECIES.get());
        if (species != null) {
            return Component.translatable(this.getDescriptionId() + ".named", GeneCoreStacks.speciesName(species));
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        String species = stack.get(ModDataComponents.SPECIES.get());
        if (species != null) {
            tooltip.add(Component.translatable("tooltip.genecore.embryo.species", GeneCoreStacks.speciesName(species))
                    .withStyle(ChatFormatting.GRAY));
        }
        List<String> genes = GeneCoreStacks.genesOf(stack);
        tooltip.add(Component.translatable("tooltip.genecore.embryo.genes", GeneCoreStacks.geneList(genes))
                .withStyle(ChatFormatting.GRAY));
        List<CombinationGene> combinations = CombinationGeneRegistry.matchAll(genes);
        if (!combinations.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.genecore.embryo.combination",
                    GeneCoreStacks.combinationNames(genes)).withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.translatable("tooltip.genecore.embryo.hatch").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static InteractionResultHolder<ItemStack> requireGrowthChamber(Level level, Player player,
            InteractionHand hand) {
        if (player != null && !level.isClientSide) {
            player.displayClientMessage(Component.translatable("message.genecore.embryo.use_chamber")
                    .withStyle(ChatFormatting.RED), true);
        }
        return InteractionResultHolder.fail(player == null ? ItemStack.EMPTY : player.getItemInHand(hand));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return requireGrowthChamber(level, player, hand);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player != null && !context.getLevel().isClientSide) {
            player.displayClientMessage(Component.translatable("message.genecore.embryo.use_chamber")
                    .withStyle(ChatFormatting.RED), true);
        }
        return InteractionResult.FAIL;
    }
}
