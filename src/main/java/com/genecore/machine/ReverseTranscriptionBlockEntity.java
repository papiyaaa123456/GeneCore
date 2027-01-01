package com.genecore.machine;

import java.util.List;

import com.genecore.genecore.GeneCatalog;
import com.genecore.items.DnaStacks;
import com.genecore.items.SampleTubeStacks;
import com.genecore.recipe.MachineRecipeInput;
import com.genecore.recipe.ReverseTranscriptionRecipe;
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

/** Reverse transcription machine: RNA sample tube + reverse transcriptase + buffer -> DNA sample tube (cDNA merged into DNA). */
public class ReverseTranscriptionBlockEntity extends AbstractMachineBlockEntity {
    private ReverseTranscriptionRecipe recipe;

    public ReverseTranscriptionBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REVERSE_TRANSCRIPTION_MACHINE.get(), pos, state, MachineLayout.REVERSE_TRANSCRIPTION);
    }

    @Override
    protected void tickServer(ServerLevel level) {
        if (this.shouldRecheckRecipe()) {
            ReverseTranscriptionRecipe newRecipe = findRecipe(level);
            if (newRecipe != this.recipe) {
                this.progress = 0;
            }
            this.recipe = newRecipe;
        }
        boolean anyInput = false;
        for (int i = 0; i < 3; i++) {
            if (!this.inventory.getStackInSlot(i).isEmpty()) {
                anyInput = true;
                break;
            }
        }
        if (!anyInput) {
            this.progress = 0;
            this.status = MachineStatus.IDLE;
            return;
        }
        if (this.recipe == null) {
            this.progress = 0;
            this.status = MachineStatus.NO_RECIPE;
            return;
        }
        String gene = SampleTubeStacks.rnaGeneId(this.inventory.getStackInSlot(0));
        if (gene == null || !GeneCatalog.exists(gene)) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
            return;
        }
        ItemStack result = DnaStacks.ofGene(gene, "reverse_transcription", "", "");
        if (!this.canInsertOutput(3, result)) {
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
            for (int i = 0; i < 3; i++) {
                this.inventory.extractItem(i, 1, false);
            }
            this.insertOutput(3, result);
            this.progress = 0;
            this.status = MachineStatus.IDLE;
            this.inventoryChanged = true;
            this.setChanged();
            return;
        }
        this.status = MachineStatus.WORKING;
        this.setChanged();
    }

    private ReverseTranscriptionRecipe findRecipe(ServerLevel level) {
        MachineRecipeInput input = new MachineRecipeInput(List.of(
                this.inventory.getStackInSlot(0), this.inventory.getStackInSlot(1), this.inventory.getStackInSlot(2)));
        if (input.isEmpty()) {
            return null;
        }
        for (RecipeHolder<ReverseTranscriptionRecipe> holder : level.getRecipeManager().getAllRecipesFor(ModRecipes.REVERSE_TRANSCRIPTION_TYPE.get())) {
            if (holder.value().matches(input, level)) {
                return holder.value();
            }
        }
        return null;
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        return switch (slot) {
            case 0 -> SampleTubeStacks.isRnaTube(stack) && SampleTubeStacks.rnaData(stack) != null;
            case 1 -> stack.is(ModItems.REVERSE_TRANSCRIPTASE.get());
            case 2 -> stack.is(ModItems.BUFFER.get());
            default -> false;
        };
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(ModMenus.REVERSE_TRANSCRIPTION.get(), containerId, inventory, this.getBlockPos(), this.layout);
    }
}
