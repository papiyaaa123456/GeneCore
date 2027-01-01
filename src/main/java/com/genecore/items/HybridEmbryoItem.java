package com.genecore.items;

import java.util.List;

import com.genecore.compat.CombinationEngine;
import com.genecore.genecore.GeneticProfile;
import com.genecore.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Stage 12 legacy hybrid embryo. It reuses the cultured embryo data/validation path and must be
 * processed in the Embryo Growth Chamber; direct hotbar hatching is disabled for all edited
 * embryos. Adds a traceable hybrid source plus the real parent summary stored on the stack.
 */
public class HybridEmbryoItem extends CulturedEmbryoItem {
    public HybridEmbryoItem(Properties properties) {
        super(properties);
    }

    @Override
    protected String combinationSource() {
        return CombinationEngine.SOURCE_HYBRID_EMBRYO;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        String parents = stack.get(ModDataComponents.HYBRID_PARENTS.get());
        if (parents != null && !parents.isBlank()) {
            tooltip.add(Component.translatable("tooltip.genecore.hybrid_embryo.parents", parents)
                    .withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.genecore.hybrid_embryo.source").withStyle(ChatFormatting.DARK_GRAY));
    }
}
