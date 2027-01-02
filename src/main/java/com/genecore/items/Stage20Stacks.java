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

    /** True for an empty Bio Container (the item is the container, but it carries no animal record). */
    public static boolean isEmptyBioContainer(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModItems.BIO_CONTAINER.get()) && animalOf(stack) == null;
    }

    /**
     * Replaces the container held by the player: one held container becomes the new stack; if a
     * stacked container was somehow held (commands/legacy), one is consumed and the result is
     * added to the inventory or dropped.
     */
    public static void replaceHeldStack(net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand, ItemStack original, ItemStack result) {
        if (player == null || hand == null || result == null) {
            return;
        }
        if (original == null || original.getCount() <= 1) {
            player.setItemInHand(hand, result);
        } else {
            original.shrink(1);
            if (!player.getInventory().add(result)) {
                player.drop(result, false);
            }
        }
        player.getInventory().setChanged();
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            serverPlayer.containerMenu.broadcastChanges();
        }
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
