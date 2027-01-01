package com.genecore.items;

import java.util.List;

import com.genecore.foundation.dna.BiologicalExtractData;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Crude extract item: tooltip and display name are derived solely from its extract_data component. */
public class BiologicalExtractItem extends Item {
    public BiologicalExtractItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        BiologicalExtractData data = ExtractStacks.dataOf(stack);
        if (data == null) {
            return super.getName(stack);
        }
        return Component.translatable("tooltip.genecore.extract.name", geneComponent(data.geneId()));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        BiologicalExtractData data = ExtractStacks.dataOf(stack);
        if (data == null) {
            tooltip.add(Component.translatable("tooltip.genecore.extract.empty").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        Gene gene = GeneCatalog.get(data.geneId());
        if (gene != null) {
            tooltip.add(Component.translatable("tooltip.genecore.extract.gene_with_class", geneComponent(data.geneId()),
                    Component.translatable(gene.phenotypeClass().labelKey())).withStyle(ChatFormatting.AQUA));
        } else {
            tooltip.add(Component.translatable("tooltip.genecore.extract.gene", geneComponent(data.geneId()))
                    .withStyle(ChatFormatting.AQUA));
        }
        if (!data.sourceSpecies().isEmpty()) {
            tooltip.add(Component.translatable("tooltip.genecore.extract.species",
                    GeneCoreStacks.speciesName(data.sourceSpecies())).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("tooltip.genecore.extract.source", data.sourceKind())
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tooltip.genecore.extract.hint").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component geneComponent(String geneId) {
        Gene gene = GeneCatalog.get(geneId);
        if (gene != null) {
            return Component.translatable(gene.nameKey());
        }
        return Component.literal(geneId == null ? "" : geneId);
    }
}
