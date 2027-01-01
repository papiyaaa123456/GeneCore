package com.genecore.items;

import java.util.ArrayList;
import java.util.List;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.cell.TotipotentCell;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.Genome;
import com.genecore.registry.ModDataComponents;
import com.genecore.registry.ModItems;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Stack helpers for the three Stage 20 generic data-bearing items. */
public final class Stage20Stacks {
    private Stage20Stacks() {
    }

    public static ItemStack bioContainer(AnimalData animal) {
        ItemStack stack = new ItemStack(ModItems.BIO_CONTAINER.get());
        if (animal != null && animal.hasIndividualId()) {
            stack.set(ModDataComponents.ANIMAL_DATA.get(), animal);
        }
        return stack;
    }

    public static AnimalData animalOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        AnimalData data = stack.get(ModDataComponents.ANIMAL_DATA.get());
        return data == null || !data.hasIndividualId() ? null : data;
    }

    public static ItemStack totipotentCell(TotipotentCell cell) {
        ItemStack stack = new ItemStack(ModItems.TOTIPOTENT_CELL.get());
        if (cell != null && cell.valid()) {
            stack.set(ModDataComponents.TOTIPOTENT_CELL.get(), cell);
        }
        return stack;
    }

    public static TotipotentCell cellOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        TotipotentCell cell = stack.get(ModDataComponents.TOTIPOTENT_CELL.get());
        return cell == null || !cell.valid() ? null : cell;
    }

    /** Builds a genome from legacy sample/embryo gene ids with inactive flags. */
    public static Genome genomeFromGenes(List<String> genes) {
        List<GeneAllele> alleles = new ArrayList<>();
        if (genes != null) {
            for (String geneId : genes) {
                if (geneId != null && !geneId.isBlank()) {
                    alleles.add(new GeneAllele(geneId, false));
                }
            }
        }
        return new Genome(alleles);
    }

    public static String itemName(String itemId) {
        ResourceLocation key = ResourceLocation.tryParse(itemId == null ? "" : itemId);
        if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) {
            return itemId == null ? "" : itemId;
        }
        Item item = BuiltInRegistries.ITEM.get(key);
        return item.getDescription().getString();
    }
}
