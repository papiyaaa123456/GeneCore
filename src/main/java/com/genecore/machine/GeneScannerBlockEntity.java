package com.genecore.machine;

import java.util.List;

import com.genecore.foundation.dna.BiologicalExtractData;
import com.genecore.items.DnaStacks;
import com.genecore.items.ExtractStacks;
import com.genecore.recipe.GeneScanRecipe;
import com.genecore.recipe.MachineRecipeInput;
import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModMenus;
import com.genecore.registry.ModRecipes;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Gene scanner / extract purifier: consumes one crude biological extract and converts its candidate
 * gene into a unified single-gene DNA sample tube. This is the only path from Gene Extractor output
 * to DNA; the PCR cycler amplifies existing DNA templates and never accepts crude extract.
 */
public class GeneScannerBlockEntity extends AbstractMachineBlockEntity {
    private GeneScanRecipe recipe;

    public GeneScannerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.GENE_SCANNER.get(), pos, state, MachineLayout.GENE_SCANNER);
    }

    @Override
    protected void tickServer(ServerLevel level) {
        if (this.shouldRecheckRecipe()) {
            GeneScanRecipe newRecipe = findRecipe(level);
            if (newRecipe != this.recipe) {
                this.progress = 0;
            }
            this.recipe = newRecipe;
        }
        ItemStack input = this.inventory.getStackInSlot(0);
        if (input.isEmpty()) {
            this.progress = 0;
            this.status = MachineStatus.IDLE;
            return;
        }
        if (this.recipe == null) {
            this.progress = 0;
            this.status = MachineStatus.NO_RECIPE;
            return;
        }
        BiologicalExtractData extract = ExtractStacks.dataOf(input);
        if (extract == null) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
            return;
        }
        ItemStack dna = DnaStacks.ofGene(extract.geneId(), "extract_purification",
                extract.sourceSpecies(), extract.sourceDetail());
        if (dna.isEmpty()) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
            return;
        }
        if (!this.canInsertOutput(1, dna)) {
            this.status = MachineStatus.OUTPUT_BLOCKED;
            return;
        }
        int time = this.scaledTime(Math.max(1, this.recipe.time()));
        if (this.progress == 0) {
            this.maxProgress = time;
        }
        if (!this.consumeCycleEnergy(level, this.recipe.energy(), time)) {
            return;
        }
        this.progress++;
        if (this.progress >= time) {
            this.inventory.extractItem(0, 1, false);
            this.insertOutput(1, dna);
            this.progress = 0;
            this.status = MachineStatus.COMPLETE;
            this.inventoryChanged = true;
            this.setChanged();
            return;
        }
        this.status = MachineStatus.WORKING;
        this.setChanged();
    }

    private GeneScanRecipe findRecipe(ServerLevel level) {
        ItemStack input = this.inventory.getStackInSlot(0);
        if (input.isEmpty()) {
            return null;
        }
        MachineRecipeInput recipeInput = new MachineRecipeInput(List.of(input));
        for (RecipeHolder<GeneScanRecipe> holder : level.getRecipeManager().getAllRecipesFor(ModRecipes.GENE_SCAN_TYPE.get())) {
            if (holder.value().matches(recipeInput, level)) {
                return holder.value();
            }
        }
        return null;
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        return slot == 0 && ExtractStacks.isExtract(stack);
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(ModMenus.GENE_SCANNER.get(), containerId, inventory, this.getBlockPos(), this.layout);
    }
}
