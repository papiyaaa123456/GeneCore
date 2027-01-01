package com.genecore.machine;

import java.util.List;

import com.genecore.foundation.dna.DnaCopyTier;
import com.genecore.foundation.dna.DnaData;
import com.genecore.foundation.dna.DnaService;
import com.genecore.genecore.GeneCatalog;
import com.genecore.items.DnaStacks;
import com.genecore.items.GeneCoreStacks;
import com.genecore.recipe.MachineRecipeInput;
import com.genecore.recipe.PcrRecipe;
import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModItems;
import com.genecore.registry.ModMenus;
import com.genecore.registry.ModRecipes;
import com.genecore.registry.ModTags;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;

/**
 * PCR cycler and DNA copy station. Slots: 0 DNA template, 1 PCR primer, 2 polymerase,
 * 3 buffer, 4 output.
 *
 * <ul>
 *   <li>Amplification mode (primer present in slot 1): a single-gene DNA template is amplified
 *       into a new single-gene DNA sample marked {@code pcr_amplification}. One template, primer,
 *       polymerase and buffer are consumed per cycle.</li>
 *   <li>Copy mode (slot 1 empty): duplicates any DNA payload (single-gene, multi-gene or complete
 *       genome) into slot 4 without consuming the original DNA in slot 0; consumes one polymerase
 *       and one buffer per copy. This replaces the former basic/advanced DNA replicators.</li>
 * </ul>
 *
 * Crude biological extract is never accepted here; extracts must be purified into DNA by the
 * Gene Scanner first.
 */
public class PcrCyclerBlockEntity extends AbstractMachineBlockEntity {
    public static final int SLOT_DNA = 0;
    public static final int SLOT_PRIMER = 1;
    public static final int SLOT_POLYMERASE = 2;
    public static final int SLOT_BUFFER = 3;
    public static final int SLOT_OUTPUT = 4;

    public static final int COPY_TICKS = 160;
    public static final int COPY_ENERGY = 2000;
    private static final DnaCopyTier COPY_TIER = DnaCopyTier.ADVANCED_MULTI_AND_GENOME;

    private PcrRecipe recipe;
    private String activeCopyKey = "";
    private boolean copyMode;

    public PcrCyclerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PCR_CYCLER.get(), pos, state, MachineLayout.PCR_CYCLER);
    }

    @Override
    protected void tickServer(ServerLevel level) {
        boolean anyInput = false;
        for (int i = SLOT_DNA; i <= SLOT_BUFFER; i++) {
            if (!this.inventory.getStackInSlot(i).isEmpty()) {
                anyInput = true;
                break;
            }
        }
        if (!anyInput) {
            this.progress = 0;
            this.status = MachineStatus.IDLE;
            this.recipe = null;
            this.activeCopyKey = "";
            this.copyMode = false;
            return;
        }

        // Primer slot present -> PCR amplification; primer slot empty -> DNA copy mode.
        boolean nextCopyMode = !this.inventory.getStackInSlot(SLOT_DNA).isEmpty()
                && this.inventory.getStackInSlot(SLOT_PRIMER).isEmpty();
        if (nextCopyMode != this.copyMode) {
            this.progress = 0;
            this.copyMode = nextCopyMode;
            this.activeCopyKey = "";
            this.recipe = null;
            this.inventoryChanged = true;
        }
        if (this.copyMode) {
            this.tickCopy(level);
        } else {
            this.activeCopyKey = "";
            this.tickAmplify(level);
        }
    }

    private void tickAmplify(ServerLevel level) {
        if (this.shouldRecheckRecipe()) {
            PcrRecipe newRecipe = findRecipe(level);
            if (newRecipe != this.recipe) {
                this.progress = 0;
            }
            this.recipe = newRecipe;
        }
        if (this.recipe == null) {
            this.progress = 0;
            this.status = MachineStatus.NO_RECIPE;
            return;
        }
        ItemStack template = this.inventory.getStackInSlot(SLOT_DNA);
        if (!DnaStacks.isDna(template)) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
            return;
        }
        String gene = GeneCoreStacks.geneOf(template);
        DnaData dna = DnaStacks.dataOf(template);
        if (dna != null && dna.distinctGenes() > 1) {
            // PCR amplifies one gene at a time; multi-gene / whole-genome DNA is not a PCR template.
            gene = null;
        }
        if (gene == null || !GeneCatalog.exists(gene)) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
            return;
        }
        String sourceSpecies = dna == null ? "" : dna.sourceSpecies();
        String sourceDetail = dna == null ? "" : dna.sourceDetail();
        ItemStack result = DnaStacks.ofGene(gene, "pcr_amplification", sourceSpecies, sourceDetail);
        if (result.isEmpty()) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
            return;
        }
        if (!this.canInsertOutput(SLOT_OUTPUT, result)) {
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
            for (int i = SLOT_DNA; i <= SLOT_BUFFER; i++) {
                this.inventory.extractItem(i, 1, false);
            }
            this.insertOutput(SLOT_OUTPUT, result);
            this.progress = 0;
            this.status = MachineStatus.IDLE;
            this.inventoryChanged = true;
            this.setChanged();
            return;
        }
        this.status = MachineStatus.WORKING;
        this.setChanged();
    }

    private void tickCopy(ServerLevel level) {
        ItemStack input = this.inventory.getStackInSlot(SLOT_DNA);
        if (input.isEmpty()) {
            this.progress = 0;
            this.status = MachineStatus.IDLE;
            this.activeCopyKey = "";
            return;
        }
        DnaData data = DnaStacks.dataOf(input);
        if (data == null) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
            this.activeCopyKey = "";
            return;
        }
        DnaService.Result copied = DnaService.copy(data, COPY_TIER);
        if (!copied.ok()) {
            this.progress = 0;
            this.status = DnaMachineStatus.mapStatus(copied.status());
            this.activeCopyKey = "";
            return;
        }
        ItemStack result = DnaStacks.of(copied.data());
        if (result.isEmpty() || !DnaService.sameContent(data, DnaStacks.dataOf(result))) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
            this.activeCopyKey = "";
            return;
        }
        if (!this.hasCopyReagents()) {
            this.progress = 0;
            this.status = MachineStatus.MISSING_MATERIAL;
            this.activeCopyKey = "";
            return;
        }
        if (!this.canInsertOutput(SLOT_OUTPUT, result)) {
            this.progress = 0;
            this.status = MachineStatus.OUTPUT_BLOCKED;
            this.activeCopyKey = "";
            return;
        }
        String key = data.fingerprint() + "|copy";
        if (this.progress > 0 && !key.equals(this.activeCopyKey)) {
            this.progress = 0;
        }
        this.activeCopyKey = key;
        int time = this.scaledTime(COPY_TICKS);
        this.maxProgress = Math.max(1, time);
        if (!this.consumeCycleEnergy(level, COPY_ENERGY, this.maxProgress)) {
            this.status = MachineStatus.NO_ENERGY;
            return;
        }
        this.progress++;
        this.status = MachineStatus.WORKING;
        if (this.progress < this.maxProgress) {
            this.setChanged();
            return;
        }

        // Re-validate the complete transaction before touching any item.
        DnaData currentData = DnaStacks.dataOf(this.inventory.getStackInSlot(SLOT_DNA));
        DnaService.Result finalCopy = currentData == null ? DnaService.Result.fail(DnaService.Status.EMPTY)
                : DnaService.copy(currentData, COPY_TIER);
        if (!finalCopy.ok() || currentData == null || !key.equals(currentData.fingerprint() + "|copy")) {
            this.progress = 0;
            this.activeCopyKey = "";
            this.status = finalCopy.ok() ? MachineStatus.INVALID_INPUT
                    : DnaMachineStatus.mapStatus(finalCopy.status());
            return;
        }
        ItemStack output = DnaStacks.of(finalCopy.data());
        if (output.isEmpty() || !this.hasCopyReagents()) {
            this.progress = 0;
            this.status = MachineStatus.MISSING_MATERIAL;
            this.activeCopyKey = "";
            return;
        }
        if (!this.canInsertOutput(SLOT_OUTPUT, output)) {
            this.progress = 0;
            this.status = MachineStatus.OUTPUT_BLOCKED;
            this.activeCopyKey = "";
            return;
        }
        this.inventory.extractItem(SLOT_POLYMERASE, 1, false);
        this.inventory.extractItem(SLOT_BUFFER, 1, false);
        // The original DNA slot is deliberately untouched.
        this.insertOutput(SLOT_OUTPUT, output);
        this.progress = 0;
        this.status = MachineStatus.COMPLETE;
        this.activeCopyKey = "";
        this.inventoryChanged = true;
        this.setChanged();
    }

    private boolean hasCopyReagents() {
        return this.inventory.getStackInSlot(SLOT_POLYMERASE).is(ModItems.POLYMERASE.get())
                && this.inventory.getStackInSlot(SLOT_BUFFER).is(ModItems.BUFFER.get());
    }

    private PcrRecipe findRecipe(ServerLevel level) {
        MachineRecipeInput input = new MachineRecipeInput(List.of(
                this.inventory.getStackInSlot(SLOT_DNA), this.inventory.getStackInSlot(SLOT_PRIMER),
                this.inventory.getStackInSlot(SLOT_POLYMERASE), this.inventory.getStackInSlot(SLOT_BUFFER)));
        if (input.isEmpty()) {
            return null;
        }
        for (RecipeHolder<PcrRecipe> holder : level.getRecipeManager().getAllRecipesFor(ModRecipes.PCR_TYPE.get())) {
            if (holder.value().matches(input, level)) {
                return holder.value();
            }
        }
        return null;
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_DNA -> stack.is(ModTags.Items.PCR_TEMPLATES) && DnaStacks.isDna(stack);
            case SLOT_PRIMER -> stack.is(ModItems.PCR_PRIMER.get());
            case SLOT_POLYMERASE -> stack.is(ModItems.POLYMERASE.get());
            case SLOT_BUFFER -> stack.is(ModItems.BUFFER.get());
            default -> false;
        };
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(ModMenus.PCR_CYCLER.get(), containerId, inventory, this.getBlockPos(), this.layout);
    }
}
