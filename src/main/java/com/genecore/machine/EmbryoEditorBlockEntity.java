package com.genecore.machine;

import java.util.ArrayList;
import java.util.List;

import com.genecore.foundation.dna.DnaData;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.MutationRiskEngine;
import com.genecore.items.CulturedEmbryoItem;
import com.genecore.items.DnaStacks;
import com.genecore.items.GeneCoreStacks;
import com.genecore.recipe.EmbryoCultureRecipe;
import com.genecore.recipe.MachineRecipeInput;
import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModItems;
import com.genecore.registry.ModMenus;
import com.genecore.registry.ModRecipes;
import com.genecore.registry.ModTags;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Embryo Editor (block/layout id kept as {@code cell_culture_chamber} for save compatibility;
 * display name is Embryo Editor). It replaces the old culture/fusion half of the embryo chamber:
 *
 * <p>slot 0 = base embryo or already edited embryo, slots 1-3 = DNA sample tubes (single-gene,
 * multi-gene or whole-genome payloads), slot 4 = culture medium, slot 5 = output edited embryo.
 * Genes are validated for species compatibility, duplicates and conflicts before culture starts;
 * the 4% random mutation is rolled once per valid setup and cached with the planned genes.</p>
 */
public class EmbryoEditorBlockEntity extends AbstractMachineBlockEntity {
    public static final int SLOT_EMBRYO = 0;
    public static final int SLOT_GENE_START = 1;
    public static final int SLOT_GENE_END = 3;
    public static final int SLOT_MEDIUM = 4;
    public static final int SLOT_OUTPUT = 5;
    public static final int SLOT_COUNT = 6;

    private EmbryoCultureRecipe recipe;
    private List<String> plannedGenes = List.of();
    private String plannedInputSignature = "";
    private String plannedMutationGene = "";
    private String plannedMutationSource = "";

    public EmbryoEditorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EMBRYO_EDITOR.get(), pos, state, MachineLayout.EMBRYO_EDITOR);
    }

    private void clearPlan() {
        this.plannedGenes = List.of();
        this.plannedInputSignature = "";
        this.plannedMutationGene = "";
        this.plannedMutationSource = "";
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_EMBRYO -> stack.is(ModTags.Items.BASE_EMBRYOS) || stack.is(ModItems.CULTURED_EMBRYO.get());
            case SLOT_GENE_START, 2, SLOT_GENE_END -> DnaStacks.isDna(stack) && DnaStacks.dataOf(stack) != null;
            case SLOT_MEDIUM -> stack.is(ModItems.CULTURE_MEDIUM.get());
            default -> false;
        };
    }

    @Override
    protected void tickServer(ServerLevel level) {
        if (this.shouldRecheckRecipe()) {
            EmbryoCultureRecipe newRecipe = findRecipe(level);
            if (newRecipe != this.recipe) {
                this.progress = 0;
                this.clearPlan();
            }
            this.recipe = newRecipe;
        }
        boolean anyInput = false;
        for (int i = 0; i <= SLOT_MEDIUM; i++) {
            if (!this.inventory.getStackInSlot(i).isEmpty()) {
                anyInput = true;
                break;
            }
        }
        if (!anyInput) {
            this.progress = 0;
            this.clearPlan();
            this.status = MachineStatus.IDLE;
            return;
        }
        if (this.recipe == null) {
            this.progress = 0;
            this.clearPlan();
            this.status = MachineStatus.NO_RECIPE;
            return;
        }
        ItemStack embryoStack = this.inventory.getStackInSlot(SLOT_EMBRYO);
        String species = GeneCoreStacks.speciesOf(embryoStack);
        if (species == null || species.isBlank()) {
            this.progress = 0;
            this.clearPlan();
            this.status = MachineStatus.INVALID_INPUT;
            return;
        }

        List<String> baseGenes = new ArrayList<>();
        if (embryoStack.getItem() instanceof CulturedEmbryoItem) {
            for (String stored : GeneCoreStacks.genesOf(embryoStack)) {
                Gene gene = GeneCatalog.get(stored);
                if (gene != null && !baseGenes.contains(gene.id())) {
                    baseGenes.add(gene.id());
                }
            }
        }
        List<String> incomingGenes = new ArrayList<>();
        int error = 0;
        List<String> combined = new ArrayList<>(baseGenes);
        for (int slot = SLOT_GENE_START; slot <= SLOT_GENE_END; slot++) {
            ItemStack vector = this.inventory.getStackInSlot(slot);
            if (vector.isEmpty()) {
                continue;
            }
            List<String> incoming = new ArrayList<>();
            if (DnaStacks.isDna(vector)) {
                DnaData data = DnaStacks.dataOf(vector);
                if (data == null || data.isEmpty()) {
                    error = MachineStatus.INVALID_INPUT;
                    break;
                }
                incoming.addAll(data.geneIds());
            } else {
                String geneId = GeneCoreStacks.geneOf(vector);
                if (geneId != null) {
                    incoming.add(geneId);
                }
            }
            if (incoming.isEmpty()) {
                error = MachineStatus.INVALID_INPUT;
                break;
            }
            for (String geneId : incoming) {
                Gene gene = GeneCatalog.get(geneId);
                if (gene == null) {
                    error = MachineStatus.INVALID_INPUT;
                    break;
                }
                if (!gene.isCompatibleWith(species)) {
                    error = MachineStatus.INCOMPATIBLE;
                    break;
                }
                if (combined.contains(gene.id())) {
                    error = MachineStatus.CONFLICT;
                    break;
                }
                for (String other : combined) {
                    if (GeneticProfile.conflicts(other, gene.id())) {
                        error = MachineStatus.CONFLICT;
                        break;
                    }
                }
                if (error != 0) {
                    break;
                }
                incomingGenes.add(gene.id());
                combined.add(gene.id());
            }
            if (error != 0) {
                break;
            }
        }
        if (error != 0) {
            this.progress = 0;
            this.clearPlan();
            this.status = error;
            return;
        }
        if (incomingGenes.isEmpty()) {
            this.progress = 0;
            this.clearPlan();
            this.status = MachineStatus.NO_VECTOR;
            return;
        }

        // Roll the 4% random mutation once when a valid setup is first planned; cache and persist
        // it so blocked output or missing FE never rerolls the dice on later ticks.
        String inputSignature = species + "|" + String.join(",", combined);
        if (this.plannedGenes.isEmpty() || !this.plannedInputSignature.equals(inputSignature)) {
            if (!this.plannedInputSignature.isEmpty() && !this.plannedInputSignature.equals(inputSignature)) {
                this.progress = 0;
            }
            MutationRiskEngine.Result risk = MutationRiskEngine.roll(species, combined,
                    MutationRiskEngine.SOURCE_EMBRYO_CULTURE, level.random);
            this.plannedInputSignature = inputSignature;
            this.plannedGenes = risk.genes();
            if (risk.mutated()) {
                this.plannedMutationGene = risk.geneId();
                this.plannedMutationSource = risk.source();
            } else {
                this.plannedMutationGene = "";
                this.plannedMutationSource = "";
            }
        }
        ItemStack result = GeneCoreStacks.culturedEmbryo(ModItems.CULTURED_EMBRYO.get(), species,
                this.plannedGenes, this.plannedMutationSource, this.plannedMutationGene);
        if (!this.canInsertOutput(SLOT_OUTPUT, result)) {
            this.status = MachineStatus.OUTPUT_BLOCKED;
            return;
        }
        int baseTime = Math.max(1, this.recipe.time());
        int time = this.scaledTime(baseTime);
        if (this.progress == 0) {
            this.maxProgress = time;
        }
        int totalEnergy = (int) Math.ceil(this.recipe.energy());
        if (!this.consumeCycleEnergy(level, totalEnergy, time)) {
            return;
        }
        this.progress++;
        if (this.progress >= time) {
            this.inventory.extractItem(SLOT_EMBRYO, 1, false);
            this.inventory.extractItem(SLOT_MEDIUM, this.recipe.medium(), false);
            for (int slot = SLOT_GENE_START; slot <= SLOT_GENE_END; slot++) {
                if (!this.inventory.getStackInSlot(slot).isEmpty()) {
                    this.inventory.extractItem(slot, 1, false);
                }
            }
            this.insertOutput(SLOT_OUTPUT, result);
            this.clearPlan();
            this.progress = 0;
            this.status = MachineStatus.COMPLETE;
            this.inventoryChanged = true;
            this.setChanged();
            return;
        }
        this.status = MachineStatus.WORKING;
        this.setChanged();
    }

    private EmbryoCultureRecipe findRecipe(ServerLevel level) {
        if (this.inventory.getStackInSlot(SLOT_EMBRYO).isEmpty()) {
            return null;
        }
        MachineRecipeInput input = new MachineRecipeInput(List.of(
                this.inventory.getStackInSlot(SLOT_EMBRYO), this.inventory.getStackInSlot(SLOT_MEDIUM)));
        for (RecipeHolder<EmbryoCultureRecipe> holder : level.getRecipeManager()
                .getAllRecipesFor(ModRecipes.EMBRYO_CULTURE_TYPE.get())) {
            if (holder.value().matches(input, level)) {
                return holder.value();
            }
        }
        return null;
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(ModMenus.EMBRYO_EDITOR.get(), containerId, inventory, this.getBlockPos(), this.layout);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!this.plannedGenes.isEmpty()) {
            tag.putString("planned_input_signature", this.plannedInputSignature);
            ListTag list = new ListTag();
            for (String geneId : this.plannedGenes) {
                list.add(StringTag.valueOf(geneId));
            }
            tag.put("planned_genes", list);
            tag.putString("planned_mutation_gene", this.plannedMutationGene);
            tag.putString("planned_mutation_source", this.plannedMutationSource);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.clearPlan();
        if (tag.contains("planned_genes", Tag.TAG_LIST)) {
            List<String> loaded = new ArrayList<>();
            ListTag list = tag.getList("planned_genes", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                loaded.add(list.getString(i));
            }
            if (!loaded.isEmpty()) {
                this.plannedGenes = List.copyOf(loaded);
                this.plannedInputSignature = tag.getString("planned_input_signature");
                this.plannedMutationGene = tag.getString("planned_mutation_gene");
                this.plannedMutationSource = tag.getString("planned_mutation_source");
            }
        }
    }
}
