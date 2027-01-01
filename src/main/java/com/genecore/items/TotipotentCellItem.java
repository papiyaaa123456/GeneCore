package com.genecore.items;

import java.util.List;
import java.util.Locale;

import com.genecore.foundation.cell.TotipotentCell;
import com.genecore.foundation.gene.GeneAllele;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Stage 20 totipotent cell item: carries a species-bound, editable genome as a data component. */
public class TotipotentCellItem extends Item {
    public TotipotentCellItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        TotipotentCell cell = Stage20Stacks.cellOf(stack);
        if (cell == null) {
            tooltip.add(Component.translatable("tooltip.genecore.totipotent_cell.empty").withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.add(Component.translatable("tooltip.genecore.totipotent_cell.species",
                Stage20Stacks.itemName(cell.speciesId())).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.genecore.totipotent_cell.origin",
                Component.translatable("cell_origin.genecore." + cell.origin().name().toLowerCase(Locale.ROOT)))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.genecore.totipotent_cell.genome",
                cell.genome().size()).withStyle(ChatFormatting.GRAY));
        StringBuilder genes = new StringBuilder();
        for (GeneAllele allele : cell.genome().alleles()) {
            if (genes.length() > 0) {
                genes.append(", ");
            }
            genes.append(allele.geneId());
        }
        tooltip.add(Component.literal(genes.toString()).withStyle(ChatFormatting.DARK_AQUA));
    }
}
