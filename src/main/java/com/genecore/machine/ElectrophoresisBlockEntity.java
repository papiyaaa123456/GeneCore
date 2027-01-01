package com.genecore.machine;

import java.util.List;

import com.genecore.foundation.dna.DnaData;
import com.genecore.items.DnaStacks;
import com.genecore.recipe.ElectrophoresisRecipe;
import com.genecore.recipe.MachineRecipeInput;
import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModItems;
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
 * Gel electrophoresis display device (blueprint D8): reads any unified DNA sample tube
 * (single-gene, multi-gene or complete genome) plus buffer and FE, plays the band animation, and
 * produces no item output. The DNA tube is a non-consumed visual sample; only buffer and FE are
 * consumed. It is never a required prerequisite for any recipe or machine.
 */
public class ElectrophoresisBlockEntity extends AbstractMachineBlockEntity {
    private ElectrophoresisRecipe recipe;

    public ElectrophoresisBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ELECTROPHORESIS_UNIT.get(), pos, state, MachineLayout.ELECTROPHORESIS);
    }

    @Override
    protected void tickServer(ServerLevel level) {
        if (this.shouldRecheckRecipe()) {
            ElectrophoresisRecipe newRecipe = findRecipe(level);
            if (newRecipe != this.recipe) {
                this.progress = 0;
            }
            this.recipe = newRecipe;
        }
        if (this.inventory.getStackInSlot(0).isEmpty() && this.inventory.getStackInSlot(1).isEmpty()) {
            this.progress = 0;
            this.status = MachineStatus.IDLE;
            return;
        }
        if (this.recipe == null) {
            this.progress = 0;
            this.status = MachineStatus.NO_RECIPE;
            return;
        }
        DnaData data = DnaStacks.dataOf(this.inventory.getStackInSlot(0));
        if (data == null || data.isEmpty()) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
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
            // Display-only device: consume buffer, keep the DNA sample tube untouched, emit no item.
            this.inventory.extractItem(1, 1, false);
            this.progress = 0;
            this.status = MachineStatus.COMPLETE;
            this.inventoryChanged = true;
            this.setChanged();
            return;
        }
        this.status = MachineStatus.WORKING;
        this.setChanged();
    }

    private ElectrophoresisRecipe findRecipe(ServerLevel level) {
        MachineRecipeInput input = new MachineRecipeInput(List.of(
                this.inventory.getStackInSlot(0), this.inventory.getStackInSlot(1)));
        if (input.isEmpty()) {
            return null;
        }
        for (RecipeHolder<ElectrophoresisRecipe> holder : level.getRecipeManager().getAllRecipesFor(ModRecipes.ELECTROPHORESIS_TYPE.get())) {
            if (holder.value().matches(input, level)) {
                return holder.value();
            }
        }
        return null;
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        return switch (slot) {
            case 0 -> DnaStacks.isDna(stack) && DnaStacks.dataOf(stack) != null;
            case 1 -> stack.is(ModItems.BUFFER.get());
            default -> false;
        };
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(ModMenus.ELECTROPHORESIS.get(), containerId, inventory, this.getBlockPos(), this.layout);
    }
}
