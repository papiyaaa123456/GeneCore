package com.genecore.machine;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.cell.TotipotentCell;
import com.genecore.foundation.dna.DnaSample;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.mutation.MutagenesisChamber;
import com.genecore.foundation.mutation.MutagenesisEngine;
import com.genecore.foundation.mutation.MutagenesisMode;
import com.genecore.foundation.mutation.MutagenesisState;
import com.genecore.foundation.mutation.MutationSource;
import com.genecore.foundation.mutation.MutationTargetType;
import com.genecore.items.GeneCoreStacks;
import com.genecore.items.Stage20Stacks;
import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModDataComponents;
import com.genecore.registry.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Stage 20 Mutagen Chamber. Raises mutation frequency without ever steering mutation direction.
 * Supports live animals (via Bio Container), DNA samples and totipotent cells. Live animals enter
 * through the individual input slot or a filled Bio Container right-click and leave through the
 * individual output slot or sneak-right-click with an empty Bio Container; the GUI shows a live
 * individual overview instead of a take button.
 */
public class MutagenChamberBlockEntity extends AbstractMachineBlockEntity {
    public static final int SLOT_TARGET = 0;
    public static final int SLOT_MUTAGEN = 1;
    public static final int SLOT_ANIMAL_INPUT = 2;
    public static final int SLOT_ANIMAL_OUTPUT = 3;
    public static final int SLOT_COUNT = 4;

    public static final int DATA_STATUS = 0;
    public static final int DATA_PROGRESS = 1;
    public static final int DATA_MAX_PROGRESS = 2;
    public static final int DATA_ENERGY = 3;
    public static final int DATA_CAPACITY = 4;
    public static final int DATA_PHASE = 5;
    public static final int DATA_MODE = 6;
    public static final int DATA_TARGET_TYPE = 7;
    public static final int DATA_CYCLES = 8;
    public static final int DATA_MUTATIONS = 9;
    public static final int DATA_ACTIVE_REMAINING = 10;
    public static final int DATA_HISTORY = 11;
    public static final int DATA_HAS_LIVE = 12;
    public static final int DATA_LAST_MUTATED = 13;
    public static final int DATA_LIVE_TYPE = 14;
    public static final int DATA_LIVE_STAGE = 15;
    public static final int DATA_LIVE_GENES = 16;
    public static final int DATA_LIVE_MUTATIONS = 17;
    public static final int DATA_COUNT = 18;

    public static final int ACTION_START_CYCLE = 1;
    public static final int ACTION_START_ACTIVE = 2;
    public static final int ACTION_PAUSE = 3;
    public static final int ACTION_RESUME = 4;
    public static final int ACTION_STOP = 5;

    private MutagenesisState state = MutagenesisState.INITIAL;
    private AnimalData liveTarget;
    private final int[] synced = new int[DATA_COUNT];

    private final ContainerData extendedData = new ContainerData() {
        @Override
        public int get(int index) {
            if (index < 0 || index >= DATA_COUNT) {
                return 0;
            }
            return MutagenChamberBlockEntity.this.isClientSide() ? MutagenChamberBlockEntity.this.synced[index]
                    : MutagenChamberBlockEntity.this.serverValue(index);
        }

        @Override
        public void set(int index, int value) {
            if (index >= 0 && index < DATA_COUNT) {
                MutagenChamberBlockEntity.this.synced[index] = value;
            }
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    public MutagenChamberBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MUTAGEN_CHAMBER.get(), pos, state, MachineLayout.MUTAGEN_CHAMBER);
    }

    @Override
    public ContainerData getContainerData() {
        return this.extendedData;
    }

    private int serverValue(int index) {
        boolean live = this.hasLiveTarget();
        return switch (index) {
            case DATA_STATUS -> this.status;
            case DATA_PROGRESS -> this.state.progressTicks();
            case DATA_MAX_PROGRESS -> Math.max(1, this.state.cycleTicks());
            case DATA_ENERGY -> this.energy.getEnergyStored();
            case DATA_CAPACITY -> this.energy.getMaxEnergyStored();
            case DATA_PHASE -> this.state.phase().ordinal();
            case DATA_MODE -> this.state.mode().ordinal();
            case DATA_TARGET_TYPE -> this.state.targetType() == null ? -1 : this.state.targetType().ordinal();
            case DATA_CYCLES -> this.state.cyclesCompleted();
            case DATA_MUTATIONS -> this.state.mutationCount();
            case DATA_ACTIVE_REMAINING -> this.state.activeCyclesRemaining();
            case DATA_HISTORY -> this.state.history().size();
            case DATA_HAS_LIVE -> live ? 1 : 0;
            case DATA_LAST_MUTATED -> this.state.lastCycleMutated() ? 1 : 0;
            case DATA_LIVE_TYPE -> live ? AnimalSummaries.typeId(this.liveTarget.speciesId()) : -1;
            case DATA_LIVE_STAGE -> live ? AnimalSummaries.stageOrdinal(this.liveTarget.growthStage()) : -1;
            case DATA_LIVE_GENES -> live ? this.liveTarget.genome().size() : 0;
            case DATA_LIVE_MUTATIONS -> live ? this.liveTarget.mutationCount() : 0;
            default -> 0;
        };
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        if (slot == SLOT_MUTAGEN) {
            return stack.is(ModItems.MUTATION_CATALYST.get());
        }
        if (slot == SLOT_TARGET) {
            return Stage20Stacks.cellOf(stack) != null || isDnaSample(stack);
        }
        if (slot == SLOT_ANIMAL_INPUT) {
            return Stage20Stacks.animalOf(stack) != null && !this.hasLiveTarget();
        }
        if (slot == SLOT_ANIMAL_OUTPUT) {
            return Stage20Stacks.isEmptyBioContainer(stack);
        }
        return false;
    }

    private static boolean isDnaSample(ItemStack stack) {
        DnaSample sample = GeneCoreStacks.dnaSampleOf(stack);
        return sample != null && sample.geneCount() > 0 && !sample.speciesId().isBlank();
    }

    private record Target(MutationTargetType type, String speciesId, Genome genome) {
    }

    private Target resolveTarget() {
        if (this.hasLiveTarget()) {
            return new Target(MutationTargetType.LIVE_ANIMAL, this.liveTarget.speciesId(), this.liveTarget.genome());
        }
        ItemStack stack = this.inventory.getStackInSlot(SLOT_TARGET);
        if (stack.isEmpty()) {
            return null;
        }
        TotipotentCell cell = Stage20Stacks.cellOf(stack);
        if (cell != null) {
            return new Target(MutationTargetType.TOTIPOTENT_CELL, cell.speciesId(), cell.genome());
        }
        DnaSample sample = GeneCoreStacks.dnaSampleOf(stack);
        if (sample != null && sample.geneCount() > 0 && !sample.speciesId().isBlank()) {
            return new Target(MutationTargetType.DNA_SAMPLE, sample.speciesId(), sample.toGenome());
        }
        return null;
    }

    public boolean hasLiveTarget() {
        return this.liveTarget != null && this.liveTarget.hasIndividualId();
    }

    @Override
    protected void tickServer(ServerLevel level) {
        this.processAnimalSlots(level);
        Target target = this.resolveTarget();
        if (this.state.running()) {
            if (target == null) {
                this.state = MutagenesisChamber.stop(this.state);
                this.status = MachineStatus.INVALID_INPUT;
                return;
            }
            if (this.energy.getEnergyStored() < 1) {
                this.status = MachineStatus.NO_ENERGY;
                return;
            }
            this.energy.extractEnergy(1, false);
            MutagenesisChamber.TickResult tick = MutagenesisChamber.tick(this.state, target.speciesId(), target.genome(),
                    () -> level.random.nextDouble());
            this.state = tick.state();
            if (tick.cycleCompleted() && tick.outcome() != null) {
                this.applyOutcome(target, tick.outcome(), tick.state().mode().source());
            }
            this.status = MachineStatus.WORKING;
            this.progress = this.state.progressTicks();
            this.maxProgress = Math.max(1, this.state.cycleTicks());
            if (!this.state.running()) {
                this.status = MachineStatus.IDLE;
            }
            this.setChanged();
        } else {
            this.progress = this.state.progressTicks();
            this.maxProgress = Math.max(1, this.state.cycleTicks());
            if (target == null) {
                this.status = MachineStatus.INVALID_INPUT;
            } else {
                this.status = MachineStatus.IDLE;
            }
        }
    }

    /**
     * Individual input/output slots behave like fluid-container slots: a loaded Bio Container
     * unloads its animal into the live target slot; an empty Bio Container is filled with the
     * current live target and the chamber stops mutation on it.
     */
    private void processAnimalSlots(ServerLevel level) {
        ItemStack output = this.inventory.getStackInSlot(SLOT_ANIMAL_OUTPUT);
        if (Stage20Stacks.isEmptyBioContainer(output) && this.hasLiveTarget()) {
            AnimalData animal = this.liveTarget;
            this.liveTarget = null;
            this.state = MutagenesisChamber.stop(this.state);
            this.progress = 0;
            this.inventory.setStackInSlot(SLOT_ANIMAL_OUTPUT, Stage20Stacks.bioContainer(animal));
            this.setChanged();
        }
        ItemStack input = this.inventory.getStackInSlot(SLOT_ANIMAL_INPUT);
        AnimalData animal = Stage20Stacks.animalOf(input);
        if (animal != null && !this.hasLiveTarget()) {
            this.liveTarget = animal;
            this.state = MutagenesisChamber.stop(this.state);
            this.progress = 0;
            this.inventory.setStackInSlot(SLOT_ANIMAL_INPUT, Stage20Stacks.bioContainer(null));
            this.setChanged();
        }
    }

    private void applyOutcome(Target target, MutagenesisEngine.Outcome outcome, MutationSource source) {
        if (!outcome.mutated() || outcome.genome() == null) {
            return;
        }
        switch (target.type()) {
            case LIVE_ANIMAL -> {
                if (this.hasLiveTarget()) {
                    this.liveTarget = MutagenesisEngine.applyToAnimal(this.liveTarget, outcome, source);
                }
            }
            case TOTIPOTENT_CELL -> {
                ItemStack stack = this.inventory.getStackInSlot(SLOT_TARGET);
                TotipotentCell cell = Stage20Stacks.cellOf(stack);
                if (cell != null) {
                    stack.set(ModDataComponents.TOTIPOTENT_CELL.get(), cell.withGenome(outcome.genome()));
                    this.inventory.setStackInSlot(SLOT_TARGET, stack);
                }
            }
            case DNA_SAMPLE -> {
                ItemStack stack = this.inventory.getStackInSlot(SLOT_TARGET);
                DnaSample sample = GeneCoreStacks.dnaSampleOf(stack);
                if (sample != null) {
                    DnaSample updated = sample.withAlleles(outcome.genome().alleles())
                            .withMutationTrace(source.id(), outcome.geneId());
                    this.inventory.setStackInSlot(SLOT_TARGET, GeneCoreStacks.withDnaSample(stack, updated));
                }
            }
        }
        this.setChanged();
    }

    private void message(Player player, String key, ChatFormatting color, Object... args) {
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable(key, args).withStyle(color), true);
        }
    }

    /** Handles the five remaining GUI buttons (start cycle/active, pause, resume, stop). */
    public void handleAction(int action, Player player) {
        Target target = this.resolveTarget();
        switch (action) {
            case ACTION_START_CYCLE -> {
                if (target == null) {
                    this.message(player, "message.genecore.mutagen.no_target", ChatFormatting.RED);
                    return;
                }
                MutagenesisChamber.StartResult result = MutagenesisChamber.start(this.state, MutagenesisMode.CYCLE,
                        target.type(), 0);
                this.reportStart(result, player);
            }
            case ACTION_START_ACTIVE -> {
                if (target == null) {
                    this.message(player, "message.genecore.mutagen.no_target", ChatFormatting.RED);
                    return;
                }
                if (this.state.paused() && this.state.mode() == MutagenesisMode.ACTIVE
                        && this.state.activeCyclesRemaining() > 0) {
                    this.state = MutagenesisChamber.resume(this.state);
                    this.status = MachineStatus.WORKING;
                    this.setChanged();
                    this.message(player, "message.genecore.mutagen.started", ChatFormatting.GREEN);
                    return;
                }
                ItemStack mutagen = this.inventory.getStackInSlot(SLOT_MUTAGEN);
                if (mutagen.isEmpty() || !mutagen.is(ModItems.MUTATION_CATALYST.get())) {
                    this.message(player, "message.genecore.mutagen.no_mutagen", ChatFormatting.RED);
                    return;
                }
                MutagenesisChamber.StartResult result = MutagenesisChamber.start(this.state, MutagenesisMode.ACTIVE,
                        target.type(), 1);
                if (result.accepted()) {
                    mutagen.shrink(1);
                    this.inventory.setStackInSlot(SLOT_MUTAGEN, mutagen);
                }
                this.reportStart(result, player);
            }
            case ACTION_PAUSE -> {
                if (!this.state.running()) {
                    return;
                }
                this.state = MutagenesisChamber.pause(this.state);
                this.status = MachineStatus.IDLE;
                this.setChanged();
            }
            case ACTION_RESUME -> {
                MutagenesisChamber.StartResult result = MutagenesisChamber.start(this.state, this.state.mode(),
                        this.state.targetType() == null ? MutationTargetType.LIVE_ANIMAL : this.state.targetType(),
                        this.state.activeCyclesRemaining());
                if (result.accepted()) {
                    this.state = result.state();
                    this.setChanged();
                } else {
                    this.message(player, "message.genecore.mutagen.resume_rejected", ChatFormatting.RED);
                }
            }
            case ACTION_STOP -> {
                this.state = MutagenesisChamber.stop(this.state);
                this.status = MachineStatus.IDLE;
                this.progress = 0;
                this.setChanged();
            }
            default -> {
            }
        }
    }

    private void reportStart(MutagenesisChamber.StartResult result, Player player) {
        if (result.accepted()) {
            this.state = result.state();
            this.status = MachineStatus.WORKING;
            this.setChanged();
            this.message(player, "message.genecore.mutagen.started", ChatFormatting.GREEN);
        } else {
            this.message(player, "message.genecore.mutagen.start_rejected", ChatFormatting.RED,
                    Component.translatable("message.genecore.mutagen.reason." + result.reason()));
        }
    }

    /** Places a captured live animal into the chamber as the current mutagenesis subject. */
    public boolean insertLiveAnimal(AnimalData animal, Player player) {
        if (this.hasLiveTarget()) {
            this.message(player, "message.genecore.mutagen.live_occupied", ChatFormatting.RED);
            return false;
        }
        if (animal == null || !animal.hasIndividualId()) {
            return false;
        }
        this.liveTarget = animal;
        this.state = MutagenesisChamber.stop(this.state);
        this.progress = 0;
        this.message(player, "message.genecore.mutagen.live_inserted", ChatFormatting.GREEN,
                Stage20Stacks.itemName(animal.speciesId()));
        this.setChanged();
        return true;
    }

    /**
     * Sneak-right-click with an empty Bio Container: packs the live subject into the held
     * container as the exact same individual (same stage/genome/UUID).
     */
    public boolean extractLiveTargetToHand(Player player, InteractionHand hand) {
        if (!(this.level instanceof ServerLevel)) {
            return false;
        }
        ItemStack held = player.getItemInHand(hand);
        if (!Stage20Stacks.isEmptyBioContainer(held)) {
            return false;
        }
        if (!this.hasLiveTarget()) {
            this.message(player, "message.genecore.chamber.no_animal", ChatFormatting.GRAY);
            return false;
        }
        AnimalData animal = this.liveTarget;
        this.liveTarget = null;
        this.state = MutagenesisChamber.stop(this.state);
        this.progress = 0;
        Stage20Stacks.replaceHeldStack(player, hand, held, Stage20Stacks.bioContainer(animal));
        this.message(player, "message.genecore.chamber.animal_taken", ChatFormatting.GREEN,
                Stage20Stacks.itemName(animal.speciesId()));
        this.setChanged();
        return true;
    }

    @Override
    public void dropAllContents(net.minecraft.world.level.Level level, BlockPos pos) {
        if (this.hasLiveTarget()) {
            ItemStack container = Stage20Stacks.bioContainer(this.liveTarget);
            net.minecraft.world.Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, container);
            this.liveTarget = null;
        }
        this.dropAll(level, pos, 0.5);
    }

    @Override
    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int containerId,
            net.minecraft.world.entity.player.Inventory inventory, net.minecraft.world.entity.player.Player player) {
        return new MutagenChamberMenu(com.genecore.registry.ModMenus.MUTAGEN_CHAMBER.get(), containerId, inventory,
                this.getBlockPos());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("mutagenesis", MutagenesisState.CODEC.encodeStart(NbtOps.INSTANCE, this.state).getOrThrow());
        if (this.hasLiveTarget()) {
            tag.put("live_target", AnimalData.CODEC.encodeStart(NbtOps.INSTANCE, this.liveTarget).getOrThrow());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("mutagenesis")) {
            this.state = MutagenesisState.CODEC.parse(NbtOps.INSTANCE, tag.get("mutagenesis")).result()
                    .orElse(MutagenesisState.INITIAL);
        }
        if (tag.contains("live_target")) {
            this.liveTarget = AnimalData.CODEC.parse(NbtOps.INSTANCE, tag.get("live_target")).result().orElse(null);
        }
        this.progress = this.state.progressTicks();
        this.maxProgress = Math.max(1, this.state.cycleTicks());
    }
}
