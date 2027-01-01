package com.genecore.machine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.genecore.foundation.biology.RnaData;
import com.genecore.foundation.biology.RnaTranscriptionService;
import com.genecore.foundation.biology.RnaTypeRegistry;
import com.genecore.foundation.dna.DnaData;
import com.genecore.items.DnaStacks;
import com.genecore.registry.ModMenus;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Stage 21 DNA transcription device. Reads unified {@code genecore:dna_sample_tube} payloads and produces
 * registered natural {@link RnaData} into an internal buffer (never an item). A neighbouring
 * {@link ProteinSynthesizerBlockEntity} pulls RNA directly from this buffer, forming the device-to-
 * device RNA data link required by the Stage 21 flow.
 */
public class DnaTranscriberBlockEntity extends AbstractMachineBlockEntity {
    public static final int SLOT_DNA = 0;
    public static final int MAX_RNA = 64;
    public static final int RNA_TTL_TICKS = RnaTypeRegistry.DEFAULT_TTL_TICKS;
    public static final int EXTRA_DATA_COUNT = 2;
    public static final int DATA_RNA_BUFFER = DATA_COUNT;
    public static final int DATA_RNA_CAPACITY = DATA_COUNT + 1;

    private final List<RnaData> rnaBuffer = new ArrayList<>();
    private int syncedRnaCount;
    private int syncedCapacity = MAX_RNA;
    private String activePlanKey = "";

    public DnaTranscriberBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, MachineLayout.DNA_TRANSCRIBER);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slot == SLOT_DNA && DnaStacks.isDna(stack);
    }

    @Override
    protected void tickServer(ServerLevel level) {
        long now = level.getGameTime();
        pruneExpired(now);
        ItemStack input = this.inventory.getStackInSlot(SLOT_DNA);
        if (input.isEmpty()) {
            this.progress = 0;
            this.status = MachineStatus.IDLE;
            this.activePlanKey = "";
            syncExtra();
            return;
        }
        DnaData data = DnaStacks.dataOf(input);
        if (data == null) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
            this.activePlanKey = "";
            syncExtra();
            return;
        }
        int room = MAX_RNA - this.rnaBuffer.size();
        RnaTranscriptionService.Result plan = RnaTranscriptionService.transcribe(data, now, RNA_TTL_TICKS, room);
        if (!plan.ok()) {
            this.progress = 0;
            this.status = transcriptionStatus(plan.status());
            this.activePlanKey = "";
            syncExtra();
            return;
        }
        int rnaCount = plan.rna().size();
        String key = data.fingerprint() + "|" + rnaCount + "|room:" + room;
        if (this.progress > 0 && !key.equals(this.activePlanKey)) {
            this.progress = 0;
        }
        this.activePlanKey = key;
        int baseTicks = 60 + 20 * rnaCount;
        int baseEnergy = 600 + 150 * rnaCount;
        this.maxProgress = Math.max(1, this.scaledTime(baseTicks));
        if (!this.consumeCycleEnergy(level, baseEnergy, this.maxProgress)) {
            this.status = MachineStatus.NO_ENERGY;
            syncExtra();
            return;
        }
        this.progress++;
        this.status = MachineStatus.WORKING;
        if (this.progress < this.maxProgress) {
            syncExtra();
            return;
        }
        // Complete atomically: re-read current DNA, transcribe, store RNA, then consume one DNA item.
        DnaData current = DnaStacks.dataOf(this.inventory.getStackInSlot(SLOT_DNA));
        if (current == null) {
            this.progress = 0;
            this.status = MachineStatus.INVALID_INPUT;
            syncExtra();
            return;
        }
        RnaTranscriptionService.Result finished = RnaTranscriptionService.transcribe(current, now, RNA_TTL_TICKS,
                MAX_RNA - this.rnaBuffer.size());
        if (!finished.ok()) {
            this.progress = 0;
            this.status = transcriptionStatus(finished.status());
            syncExtra();
            return;
        }
        if (this.rnaBuffer.size() + finished.rna().size() > MAX_RNA) {
            this.progress = 0;
            this.status = MachineStatus.OUTPUT_BLOCKED;
            syncExtra();
            return;
        }
        this.rnaBuffer.addAll(finished.rna());
        this.inventory.extractItem(SLOT_DNA, 1, false);
        this.progress = 0;
        this.status = MachineStatus.COMPLETE;
        this.activePlanKey = "";
        this.setChanged();
        syncExtra();
    }

    static int transcriptionStatus(RnaTranscriptionService.Status status) {
        return switch (status) {
            case UNKNOWN_GENE -> MachineStatus.UNKNOWN_GENE;
            case CAPACITY_EXCEEDED -> MachineStatus.OUTPUT_BLOCKED;
            case EMPTY_DNA, INVALID_DNA, NO_NATURAL_RNA -> MachineStatus.INVALID_INPUT;
            default -> MachineStatus.INVALID_INPUT;
        };
    }

    private void pruneExpired(long now) {
        boolean removed = this.rnaBuffer.removeIf(rna -> !rna.usable(now));
        if (removed) {
            this.setChanged();
        }
    }

    /** Called by an adjacent protein synthesizer to pull one usable RNA payload. */
    public RnaData extractRnaForTransfer(long now) {
        pruneExpired(now);
        if (this.rnaBuffer.isEmpty()) {
            syncExtra();
            return null;
        }
        RnaData rna = this.rnaBuffer.remove(0);
        this.setChanged();
        syncExtra();
        return rna;
    }

    public List<RnaData> snapshotRna() {
        return Collections.unmodifiableList(new ArrayList<>(this.rnaBuffer));
    }

    public int rnaBufferCount() {
        return this.rnaBuffer.size();
    }

    public int rnaCapacity() {
        return MAX_RNA;
    }

    private void syncExtra() {
        this.syncedRnaCount = this.rnaBuffer.size();
        this.syncedCapacity = MAX_RNA;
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
                boolean client = DnaTranscriberBlockEntity.this.level != null
                        && DnaTranscriberBlockEntity.this.level.isClientSide;
                return switch (index) {
                    case DATA_RNA_BUFFER -> client
                            ? DnaTranscriberBlockEntity.this.syncedRnaCount
                            : DnaTranscriberBlockEntity.this.rnaBuffer.size();
                    case DATA_RNA_CAPACITY -> client
                            ? DnaTranscriberBlockEntity.this.syncedCapacity : MAX_RNA;
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
                if (index < DATA_COUNT) {
                    base.set(index, value);
                    return;
                }
                if (index == DATA_RNA_BUFFER) {
                    DnaTranscriberBlockEntity.this.syncedRnaCount = value;
                } else if (index == DATA_RNA_CAPACITY) {
                    DnaTranscriberBlockEntity.this.syncedCapacity = Math.max(1, value);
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
        ListTag list = new ListTag();
        for (RnaData rna : this.rnaBuffer) {
            RnaData.CODEC.encodeStart(NbtOps.INSTANCE, rna).result().ifPresent(list::add);
        }
        tag.put("rna_buffer", list);
        tag.putString("active_plan", this.activePlanKey);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.rnaBuffer.clear();
        ListTag list = tag.getList("rna_buffer", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            RnaData.CODEC.parse(NbtOps.INSTANCE, entry).result().ifPresent(this.rnaBuffer::add);
        }
        this.activePlanKey = tag.getString("active_plan");
        syncExtra();
    }

    @Override
    public void dropAllContents(Level level, BlockPos pos) {
        this.rnaBuffer.clear();
        super.dropAllContents(level, pos);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(this.layout.titleKey());
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(ModMenus.DNA_TRANSCRIBER.get(), containerId, inventory, this.getBlockPos(), this.layout);
    }
}
