package com.genecore.machine;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.dna.BiologicalExtractData;
import com.genecore.foundation.dna.DnaService;
import com.genecore.genecore.SampleExtractionLogic;
import com.genecore.items.ExtractStacks;
import com.genecore.items.GeneCoreStacks;
import com.genecore.items.SampleItem;
import com.genecore.items.Stage20Stacks;
import com.genecore.recipe.GeneExtractionRecipe;
import com.genecore.recipe.GeneExtractionSelection;
import com.genecore.recipe.MachineRecipeInput;
import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModDataComponents;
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
 * Gene Extractor: biological samples / tissues / live animals -> crude biological extract only.
 * DNA, RNA and proteins are produced by downstream processing (PCR purifier / transcription /
 * translation machines), never directly by extraction.
 */
public class GeneExtractorBlockEntity extends AbstractMachineBlockEntity {
    private GeneExtractionRecipe recipe;

    public GeneExtractorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.GENE_EXTRACTOR.get(), pos, state, MachineLayout.GENE_EXTRACTOR);
    }

    /** Stage 21: live animal in a Bio Container -> one randomly selected gene as crude extract. */
    private static final int LIVE_EXTRACTION_TICKS = 80;
    private static final int LIVE_EXTRACTION_ENERGY = 800;

    @Override
    protected void tickServer(ServerLevel level) {
        ItemStack inputStack = this.inventory.getStackInSlot(0);
        if (inputStack.isEmpty()) {
            this.progress = 0;
            this.status = MachineStatus.IDLE;
            return;
        }
        AnimalData liveAnimal = Stage20Stacks.animalOf(inputStack);
        if (liveAnimal != null) {
            this.recipe = null;
            tickLiveExtraction(level);
            return;
        }
        if (this.shouldRecheckRecipe()) {
            GeneExtractionRecipe newRecipe = findRecipe(level);
            if (newRecipe != this.recipe) {
                this.progress = 0;
            }
            this.recipe = newRecipe;
        }
        if (this.inventory.getStackInSlot(0).isEmpty()) {
            this.progress = 0;
            this.status = MachineStatus.IDLE;
            return;
        }
        if (this.recipe == null) {
            this.progress = 0;
            this.status = MachineStatus.NO_RECIPE;
            return;
        }
        if (!this.hasOutputSpace()) {
            this.status = MachineStatus.OUTPUT_BLOCKED;
            this.setChanged();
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
            this.completeExtraction(level);
            return;
        }
        this.status = MachineStatus.WORKING;
        this.setChanged();
    }

    /** Output slots 1..6 (two columns of three); the larger storage keeps multi-gene extracts inside the machine. */
    private static final int OUTPUT_SLOT_FIRST = 1;
    private static final int OUTPUT_SLOT_LAST = 6;

    private boolean hasOutputSpace() {
        if (this.recipe == null) {
            return true;
        }
        // Simulate all outputs of this batch together so two stacks competing for the same empty
        // slot are both counted instead of passing the check individually and overflowing.
        List<ItemStack> simulated = new ArrayList<>(OUTPUT_SLOT_LAST - OUTPUT_SLOT_FIRST + 1);
        for (int slot = OUTPUT_SLOT_FIRST; slot <= OUTPUT_SLOT_LAST; slot++) {
            simulated.add(this.inventory.getStackInSlot(slot).copy());
        }
        for (GeneExtractionRecipe.Output output : effectiveOutputs(this.inventory.getStackInSlot(0), this.recipe)) {
            ItemStack remaining = normalizeOutput(output.stack());
            if (remaining.isEmpty()) {
                continue;
            }
            int limit = Math.min(remaining.getMaxStackSize(), 64);
            for (int i = 0; i < simulated.size() && !remaining.isEmpty(); i++) {
                ItemStack existing = simulated.get(i);
                if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, remaining)
                        && existing.getCount() < limit) {
                    int move = Math.min(remaining.getCount(), limit - existing.getCount());
                    existing.grow(move);
                    remaining.shrink(move);
                }
            }
            for (int i = 0; i < simulated.size() && !remaining.isEmpty(); i++) {
                if (simulated.get(i).isEmpty()) {
                    int move = Math.min(remaining.getCount(), limit);
                    ItemStack placed = remaining.copyWithCount(move);
                    simulated.set(i, placed);
                    remaining.shrink(move);
                }
            }
            if (!remaining.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private GeneExtractionRecipe findRecipe(ServerLevel level) {
        ItemStack input = this.inventory.getStackInSlot(0);
        if (input.isEmpty()) {
            return null;
        }
        MachineRecipeInput recipeInput = new MachineRecipeInput(List.of(input));
        List<GeneExtractionRecipe> matched = new ArrayList<>();
        for (RecipeHolder<GeneExtractionRecipe> holder : level.getRecipeManager().getAllRecipesFor(ModRecipes.GENE_EXTRACTION_TYPE.get())) {
            if (holder.value().matches(recipeInput, level)) {
                matched.add(holder.value());
            }
        }
        return GeneExtractionSelection.select(matched, GeneExtractionRecipe::requiredTech,
                tech -> true);
    }

    /**
     * Effective extraction outputs for the current input stack. Baseline recipe outputs and their
     * chances stay unchanged for normal tissue and for natural genes. If the input is a sample
     * carrying an explicit {@code genecore:genes} list, acquired non-natural genes (mutations,
     * engineered edits or inherited foreign genes) are prepended as guaranteed crude extracts, and
     * any baseline output for such a gene is raised to 100%. Mutant genes are therefore emitted
     * before baseline outputs so they always claim one of the six output slots.
     */
    private List<GeneExtractionRecipe.Output> effectiveOutputs(ItemStack input, GeneExtractionRecipe base) {
        if (base == null) {
            return List.of();
        }
        List<GeneExtractionRecipe.Output> normalizedBase = new ArrayList<>();
        Set<String> baseGenes = new LinkedHashSet<>();
        for (GeneExtractionRecipe.Output output : base.outputs()) {
            ItemStack normalized = normalizeOutput(output.stack());
            if (normalized.isEmpty()) {
                continue;
            }
            normalizedBase.add(new GeneExtractionRecipe.Output(normalized, output.chance()));
            BiologicalExtractData data = ExtractStacks.dataOf(normalized);
            if (data != null) {
                baseGenes.add(data.geneId());
            }
        }
        if (!(input.getItem() instanceof SampleItem)) {
            return normalizedBase;
        }
        List<String> storedGenes = input.get(ModDataComponents.GENES.get());
        if (storedGenes == null || storedGenes.isEmpty()) {
            return normalizedBase;
        }
        String species = GeneCoreStacks.speciesOf(input);
        List<String> extraGenes = SampleExtractionLogic.extraGeneIds(species, storedGenes, baseGenes);
        Set<String> guaranteed = SampleExtractionLogic.guaranteedGeneIds(species, storedGenes);
        List<GeneExtractionRecipe.Output> result = new ArrayList<>(normalizedBase.size() + extraGenes.size());
        for (String geneId : extraGenes) {
            ItemStack stack = ExtractStacks.ofGene(geneId, species == null ? "" : species, "gene_extraction", "");
            if (!stack.isEmpty()) {
                result.add(new GeneExtractionRecipe.Output(stack, 1.0F));
            }
        }
        for (GeneExtractionRecipe.Output output : normalizedBase) {
            float chance = output.chance();
            BiologicalExtractData data = ExtractStacks.dataOf(output.stack());
            if (data != null && guaranteed.contains(data.geneId())) {
                chance = 1.0F;
            }
            result.add(new GeneExtractionRecipe.Output(output.stack(), chance));
        }
        return result;
    }

    private void completeExtraction(ServerLevel level) {
        GeneExtractionRecipe current = this.recipe;
        ItemStack inputSnapshot = this.inventory.getStackInSlot(0).copy();
        this.inventory.extractItem(0, 1, false);
        if (current != null) {
            for (GeneExtractionRecipe.Output output : effectiveOutputs(inputSnapshot, current)) {
                if (level.random.nextFloat() > output.chance()) {
                    continue;
                }
                ItemStack stack = normalizeOutput(output.stack());
                if (stack.isEmpty()) {
                    continue;
                }
                boolean stored = false;
                for (int slot = OUTPUT_SLOT_FIRST; slot <= OUTPUT_SLOT_LAST; slot++) {
                    if (canInsertOutput(slot, stack)) {
                        insertOutput(slot, stack);
                        stored = true;
                        break;
                    }
                }
                if (!stored) {
                    // hasOutputSpace() reserves room for every output before the cycle starts, so this
                    // is only a defensive fallback: never eject items into the world.
                    for (int slot = OUTPUT_SLOT_FIRST; slot <= OUTPUT_SLOT_LAST && !stored; slot++) {
                        ItemStack existing = this.inventory.getStackInSlot(slot);
                        if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, stack)
                                && existing.getCount() < existing.getMaxStackSize()) {
                            int move = Math.min(stack.getCount(), existing.getMaxStackSize() - existing.getCount());
                            existing.grow(move);
                            stack.shrink(move);
                            stored = stack.isEmpty();
                        }
                    }
                }
            }
        }
        this.progress = 0;
        this.status = MachineStatus.IDLE;
        this.inventoryChanged = true;
        this.setChanged();
    }

    /**
     * Extractor output gate: only a valid {@code genecore:biological_extract} payload may leave the
     * machine. Old datapack recipes that still point at finished DNA/RNA/protein tubes are rejected
     * instead of silently bypassing the downstream processing chain.
     */
    private static ItemStack normalizeOutput(ItemStack raw) {
        if (raw == null || raw.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return ExtractStacks.sanitizeOutput(raw);
    }

    private void tickLiveExtraction(ServerLevel level) {
        if (!this.hasLiveOutputRoom()) {
            this.progress = 0;
            this.status = MachineStatus.OUTPUT_BLOCKED;
            return;
        }
        int time = this.scaledTime(LIVE_EXTRACTION_TICKS);
        if (this.progress == 0) {
            this.maxProgress = time;
        }
        if (!this.consumeCycleEnergy(level, LIVE_EXTRACTION_ENERGY, time)) {
            return;
        }
        this.progress++;
        if (this.progress >= time) {
            completeLiveExtraction(level);
            return;
        }
        this.status = MachineStatus.WORKING;
        this.setChanged();
    }

    private boolean hasLiveOutputRoom() {
        for (int slot = OUTPUT_SLOT_FIRST; slot <= OUTPUT_SLOT_LAST; slot++) {
            ItemStack out = this.inventory.getStackInSlot(slot);
            if (out.isEmpty() || (ExtractStacks.isExtract(out) && out.getCount() < out.getMaxStackSize())) {
                return true;
            }
        }
        return false;
    }

    private void completeLiveExtraction(ServerLevel level) {
        ItemStack inputStack = this.inventory.getStackInSlot(0);
        AnimalData animal = Stage20Stacks.animalOf(inputStack);
        if (animal == null) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
            return;
        }
        java.util.Random rng = new java.util.Random(level.random.nextLong());
        DnaService.Extraction extraction = DnaService.extractRandom(animal.genome(), animal.speciesId(),
                animal.individualId(), rng);
        if (!extraction.ok() || extraction.data() == null || extraction.data().genes().isEmpty()) {
            this.progress = 0;
            this.status = extraction.status() == DnaService.Status.EMPTY
                    ? MachineStatus.INVALID_INPUT : DnaMachineStatus.mapStatus(extraction.status());
            this.setChanged();
            return;
        }
        String geneId = extraction.data().genes().get(0).geneId();
        ItemStack output = ExtractStacks.ofGene(geneId, animal.speciesId(), "live_extraction", animal.individualId());
        if (output.isEmpty()) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
            return;
        }
        boolean stored = false;
        for (int slot = OUTPUT_SLOT_FIRST; slot <= OUTPUT_SLOT_LAST; slot++) {
            if (this.canInsertOutput(slot, output)) {
                this.insertOutput(slot, output);
                stored = true;
                break;
            }
        }
        if (!stored) {
            this.progress = 0;
            this.status = MachineStatus.OUTPUT_BLOCKED;
            return;
        }
        // The Bio Container is intentionally not consumed: the same individual can be sampled again.
        this.progress = 0;
        this.status = MachineStatus.COMPLETE;
        this.inventoryChanged = true;
        this.setChanged();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(ModMenus.GENE_EXTRACTOR.get(), containerId, inventory, this.getBlockPos(), this.layout);
    }
}
