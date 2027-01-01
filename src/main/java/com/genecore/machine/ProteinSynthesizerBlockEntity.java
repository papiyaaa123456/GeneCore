package com.genecore.machine;

import java.util.List;

import com.genecore.foundation.biology.ProteinDefinition;
import com.genecore.foundation.biology.ProteinRegistry;
import com.genecore.foundation.biology.ProteinSynthesis;
import com.genecore.foundation.biology.RnaData;
import com.genecore.foundation.biology.RnaTranscriptionService;
import com.genecore.items.ProteinStacks;
import com.genecore.registry.ModMenus;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Stage 21 protein synthesizer. Its direct input is RNA data pulled from an adjacent
 * {@link DnaTranscriberBlockEntity}; it never accepts DNA items and has no manual protein
 * selection. The RNA's target protein decides the output type, energy and time. Registered
 * internal-only proteins are rejected with explicit feedback instead of producing an item.
 */
public class ProteinSynthesizerBlockEntity extends AbstractMachineBlockEntity {
    public static final int SLOT_OUTPUT = 0;
    public static final int EXTRA_DATA_COUNT = 3;
    public static final int DATA_HELD_PROTEIN = DATA_COUNT;
    public static final int DATA_RNA_LOADED = DATA_COUNT + 1;
    public static final int DATA_RNA_USABLE = DATA_COUNT + 2;

    private RnaData heldRna;
    private int feedbackTicks;
    private int syncedProteinIndex;
    private int syncedRnaLoaded;
    private int syncedRnaUsable;

    public ProteinSynthesizerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, MachineLayout.PROTEIN_SYNTHESIZER);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        // Slot 0 is output-only; RNA is device data, never an item input.
        return false;
    }

    @Override
    protected void tickServer(ServerLevel level) {
        long now = level.getGameTime();
        if (this.heldRna != null) {
            RnaTranscriptionService.Validation check = RnaTranscriptionService.validate(this.heldRna, now, false);
            if (!check.ok()) {
                rejectHeld(check.status() == RnaTranscriptionService.RnaStatus.EXPIRED
                        ? MachineStatus.RNA_EXPIRED : MachineStatus.PROTEIN_NOT_DEFINED, now);
                return;
            }
            if (!ProteinRegistry.materializable(check.protein())) {
                rejectHeld(MachineStatus.PROTEIN_NOT_MATERIALIZABLE, now);
                return;
            }
        }
        if (this.heldRna == null) {
            if (this.feedbackTicks > 0) {
                this.feedbackTicks--;
                this.progress = 0;
                syncExtra(now);
                return;
            }
            this.heldRna = pullFromAdjacentTranscriber(level, now);
            if (this.heldRna == null) {
                this.progress = 0;
                this.status = MachineStatus.RNA_UNAVAILABLE;
                syncExtra(now);
                return;
            }
            this.setChanged();
        }
        RnaTranscriptionService.Validation validation = RnaTranscriptionService.validate(this.heldRna, now, false);
        if (!validation.ok()) {
            rejectHeld(validation.status() == RnaTranscriptionService.RnaStatus.EXPIRED
                    ? MachineStatus.RNA_EXPIRED : MachineStatus.PROTEIN_NOT_DEFINED, now);
            return;
        }
        ProteinDefinition protein = validation.protein();
        if (!ProteinRegistry.materializable(protein)) {
            rejectHeld(MachineStatus.PROTEIN_NOT_MATERIALIZABLE, now);
            return;
        }
        ItemStack output = ProteinStacks.of(protein.id(), 1);
        if (output.isEmpty()) {
            rejectHeld(MachineStatus.PROTEIN_NOT_DEFINED, now);
            return;
        }
        if (!this.canInsertOutput(SLOT_OUTPUT, output)) {
            this.status = MachineStatus.OUTPUT_BLOCKED;
            syncExtra(now);
            return;
        }
        ProteinSynthesis.Profile profile = ProteinSynthesis.profileOf(protein.id());
        if (profile == null) {
            rejectHeld(MachineStatus.PROTEIN_NOT_DEFINED, now);
            return;
        }
        this.maxProgress = Math.max(1, this.scaledTime(profile.ticks()));
        if (!this.consumeCycleEnergy(level, profile.energy(), this.maxProgress)) {
            this.status = MachineStatus.NO_ENERGY;
            syncExtra(now);
            return;
        }
        this.progress++;
        this.status = MachineStatus.WORKING;
        if (this.progress < this.maxProgress) {
            syncExtra(now);
            return;
        }
        // Final validation before emitting the single protein item.
        RnaTranscriptionService.Validation finalCheck =
                RnaTranscriptionService.validate(this.heldRna, now, true);
        if (!finalCheck.ok()) {
            rejectHeld(finalCheck.status() == RnaTranscriptionService.RnaStatus.EXPIRED
                    ? MachineStatus.RNA_EXPIRED
                    : finalCheck.status() == RnaTranscriptionService.RnaStatus.NOT_MATERIALIZABLE
                            ? MachineStatus.PROTEIN_NOT_MATERIALIZABLE : MachineStatus.PROTEIN_NOT_DEFINED, now);
            return;
        }
        ItemStack finalOutput = ProteinStacks.of(finalCheck.protein().id(), 1);
        if (finalOutput.isEmpty()) {
            rejectHeld(MachineStatus.PROTEIN_NOT_DEFINED, now);
            return;
        }
        if (!this.canInsertOutput(SLOT_OUTPUT, finalOutput)) {
            this.progress = 0;
            this.status = MachineStatus.OUTPUT_BLOCKED;
            syncExtra(now);
            return;
        }
        this.insertOutput(SLOT_OUTPUT, finalOutput);
        this.heldRna = null;
        this.progress = 0;
        this.status = MachineStatus.COMPLETE;
        this.feedbackTicks = 0;
        this.setChanged();
        syncExtra(now);
    }

    private void rejectHeld(int status, long now) {
        this.heldRna = null;
        this.progress = 0;
        this.status = status;
        this.feedbackTicks = 60;
        this.setChanged();
        syncExtra(now);
    }

    private RnaData pullFromAdjacentTranscriber(ServerLevel level, long now) {
        for (Direction direction : Direction.values()) {
            BlockEntity be = level.getBlockEntity(this.worldPosition.relative(direction));
            if (be instanceof DnaTranscriberBlockEntity transcriber) {
                RnaData pulled = transcriber.extractRnaForTransfer(now);
                if (pulled != null) {
                    return pulled;
                }
            }
        }
        return null;
    }

    /** Exposed for diagnostics/tests: currently held RNA payload, may be null. */
    public RnaData heldRna() {
        return this.heldRna;
    }

    private List<ProteinDefinition> materializableProteins() {
        return ProteinRegistry.industrial();
    }

    private void syncExtra(long now) {
        this.syncedRnaLoaded = this.heldRna == null ? 0 : 1;
        boolean usable = this.heldRna != null && this.heldRna.usable(now);
        this.syncedRnaUsable = usable ? 1 : 0;
        this.syncedProteinIndex = 0;
        if (this.heldRna != null) {
            List<ProteinDefinition> list = materializableProteins();
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).id().equals(this.heldRna.proteinId())) {
                    this.syncedProteinIndex = i + 1;
                    break;
                }
            }
        }
    }

    @Override
    public ContainerData getContainerData() {
        ContainerData base = super.getContainerData();
        return new ContainerData() {
            @Override
            public int get(int index) {
                if (index < DATA_COUNT) {
                    return base.get(index);
                }
                boolean client = ProteinSynthesizerBlockEntity.this.level != null
                        && ProteinSynthesizerBlockEntity.this.level.isClientSide;
                if (client) {
                    return switch (index) {
                        case DATA_HELD_PROTEIN -> ProteinSynthesizerBlockEntity.this.syncedProteinIndex;
                        case DATA_RNA_LOADED -> ProteinSynthesizerBlockEntity.this.syncedRnaLoaded;
                        case DATA_RNA_USABLE -> ProteinSynthesizerBlockEntity.this.syncedRnaUsable;
                        default -> 0;
                    };
                }
                RnaData rna = ProteinSynthesizerBlockEntity.this.heldRna;
                if (index == DATA_HELD_PROTEIN) {
                    if (rna == null) {
                        return 0;
                    }
                    List<ProteinDefinition> list = ProteinSynthesizerBlockEntity.this.materializableProteins();
                    for (int i = 0; i < list.size(); i++) {
                        if (list.get(i).id().equals(rna.proteinId())) {
                            return i + 1;
                        }
                    }
                    return 0;
                }
                if (index == DATA_RNA_LOADED) {
                    return rna == null ? 0 : 1;
                }
                if (index == DATA_RNA_USABLE) {
                    return rna != null && rna.usable(ProteinSynthesizerBlockEntity.this.level.getGameTime()) ? 1 : 0;
                }
                return 0;
            }

            @Override
            public void set(int index, int value) {
                if (index < DATA_COUNT) {
                    base.set(index, value);
                    return;
                }
                switch (index) {
                    case DATA_HELD_PROTEIN -> ProteinSynthesizerBlockEntity.this.syncedProteinIndex = value;
                    case DATA_RNA_LOADED -> ProteinSynthesizerBlockEntity.this.syncedRnaLoaded = value;
                    case DATA_RNA_USABLE -> ProteinSynthesizerBlockEntity.this.syncedRnaUsable = value;
                    default -> {
                    }
                }
            }

            @Override
            public int getCount() {
                return DATA_COUNT + EXTRA_DATA_COUNT;
            }
        };
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (this.heldRna != null) {
            RnaData.CODEC.encodeStart(NbtOps.INSTANCE, this.heldRna).result()
                    .ifPresent(t -> tag.put("held_rna", t));
        }
        tag.putInt("feedback_ticks", this.feedbackTicks);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.heldRna = null;
        if (tag.contains("held_rna")) {
            RnaData.CODEC.parse(NbtOps.INSTANCE, tag.get("held_rna")).result().ifPresent(r -> this.heldRna = r);
        }
        this.feedbackTicks = Math.max(0, tag.getInt("feedback_ticks"));
        long now = this.level == null ? 0L : this.level.getGameTime();
        syncExtra(now);
    }

    @Override
    public void dropAllContents(Level level, BlockPos pos) {
        this.heldRna = null;
        super.dropAllContents(level, pos);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(this.layout.titleKey());
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(ModMenus.PROTEIN_SYNTHESIZER.get(), containerId, inventory, this.getBlockPos(), this.layout);
    }
}
