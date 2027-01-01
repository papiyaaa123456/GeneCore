package com.genecore.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.breeding.BreedingRules;
import com.genecore.foundation.breeding.BreedingStatus;
import com.genecore.foundation.breeding.MatingChamberLogic;
import com.genecore.foundation.breeding.MatingChamberState;
import com.genecore.foundation.runtime.HostingService;
import com.genecore.items.Stage20Stacks;
import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Stage 20 Automated Mating Chamber: holds two parent records, consumes breeding food, runs one
 * breeding cycle every {@link BreedingRules#CHAMBER_CYCLE_TICKS} ticks through
 * {@link MatingChamberLogic} (simple random inheritance from the fixed gene pool + breeding
 * mutation roll), enforces both parents' cooldown and the bounded offspring queue. Offspring are
 * moved one-by-one into the output slot as bio containers; neither parents nor offspring can be
 * duplicated because every transfer goes through the single logical record / queue.
 */
public class MatingChamberBlockEntity extends AbstractMachineBlockEntity {
    public static final int SLOT_FOOD = 0;
    public static final int SLOT_OUTPUT = 1;
    public static final int SLOT_COUNT = 2;
    public static final int MAX_FOOD_UNITS = 16;
    public static final int DATA_STATUS = 0;
    public static final int DATA_PROGRESS = 1;
    public static final int DATA_MAX_PROGRESS = 2;
    public static final int DATA_FOOD = 3;
    public static final int DATA_COOLDOWN_A = 4;
    public static final int DATA_COOLDOWN_B = 5;
    public static final int DATA_HAS_A = 6;
    public static final int DATA_HAS_B = 7;
    public static final int DATA_OFFSPRING = 8;
    public static final int DATA_A_GENES = 9;
    public static final int DATA_B_GENES = 10;
    public static final int DATA_A_MUTATIONS = 11;
    public static final int DATA_B_MUTATIONS = 12;
    public static final int DATA_CYCLES = 13;
    public static final int DATA_COUNT = 14;

    public static final int ACTION_TAKE_A = 1;
    public static final int ACTION_TAKE_B = 2;

    private MatingChamberState state = MatingChamberState.EMPTY;
    private final int[] synced = new int[DATA_COUNT];

    private final ContainerData extendedData = new ContainerData() {
        @Override
        public int get(int index) {
            if (index < 0 || index >= DATA_COUNT) {
                return 0;
            }
            return MatingChamberBlockEntity.this.isClientSide() ? MatingChamberBlockEntity.this.synced[index]
                    : MatingChamberBlockEntity.this.serverValue(index);
        }

        @Override
        public void set(int index, int value) {
            if (index >= 0 && index < DATA_COUNT) {
                MatingChamberBlockEntity.this.synced[index] = value;
            }
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    public MatingChamberBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MATING_CHAMBER.get(), pos, state, MachineLayout.MATING_CHAMBER);
    }

    @Override
    public ContainerData getContainerData() {
        return this.extendedData;
    }

    private int serverValue(int index) {
        BreedingStatus eval = MatingChamberLogic.evaluate(this.state);
        return switch (index) {
            case DATA_STATUS -> eval.ordinal();
            case DATA_PROGRESS -> eval.ready() ? this.state.progressTicks() : 0;
            case DATA_MAX_PROGRESS -> BreedingRules.CHAMBER_CYCLE_TICKS;
            case DATA_FOOD -> this.state.foodUnits();
            case DATA_COOLDOWN_A -> this.state.cooldownA();
            case DATA_COOLDOWN_B -> this.state.cooldownB();
            case DATA_HAS_A -> this.state.hasParentA() ? 1 : 0;
            case DATA_HAS_B -> this.state.hasParentB() ? 1 : 0;
            case DATA_OFFSPRING -> this.state.offspring().size();
            case DATA_A_GENES -> this.state.parentA().genome().size();
            case DATA_B_GENES -> this.state.parentB().genome().size();
            case DATA_A_MUTATIONS -> this.state.parentA().mutationCount();
            case DATA_B_MUTATIONS -> this.state.parentB().mutationCount();
            case DATA_CYCLES -> this.state.cyclesCompleted();
            default -> 0;
        };
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        if (slot == SLOT_FOOD) {
            return stack.has(DataComponents.FOOD) || stack.is(ModItems.CULTURE_MEDIUM.get());
        }
        return false;
    }

    @Override
    protected void tickServer(ServerLevel level) {
        this.pullFood();
        if (!this.state.offspring().isEmpty() && this.inventory.getStackInSlot(SLOT_OUTPUT).isEmpty()) {
            MatingChamberLogic.OffspringTake take = MatingChamberLogic.takeOffspring(this.state);
            if (take != null) {
                this.state = take.state();
                this.inventory.setStackInSlot(SLOT_OUTPUT, Stage20Stacks.bioContainer(take.offspring()));
                this.setChanged();
            }
        }
        if (this.state.hasParentA() || this.state.hasParentB()) {
            MatingChamberLogic.TickResult result = MatingChamberLogic.tick(this.state, () -> level.random.nextDouble(),
                    () -> UUID.randomUUID().toString());
            if (result.produced() || result.state() != this.state) {
                this.state = result.state();
                this.status = result.status().ready() ? MachineStatus.WORKING : MachineStatus.IDLE;
                this.progress = this.state.progressTicks();
                this.maxProgress = BreedingRules.CHAMBER_CYCLE_TICKS;
                this.setChanged();
            }
            if (!this.state.offspring().isEmpty() && this.inventory.getStackInSlot(SLOT_OUTPUT).isEmpty()) {
                MatingChamberLogic.OffspringTake take = MatingChamberLogic.takeOffspring(this.state);
                if (take != null) {
                    this.state = take.state();
                    this.inventory.setStackInSlot(SLOT_OUTPUT, Stage20Stacks.bioContainer(take.offspring()));
                    this.setChanged();
                }
            }
        } else {
            this.status = MachineStatus.IDLE;
            this.progress = 0;
        }
    }

    private void pullFood() {
        if (this.state.foodUnits() >= MAX_FOOD_UNITS) {
            return;
        }
        ItemStack food = this.inventory.getStackInSlot(SLOT_FOOD);
        if (food.isEmpty() || !this.isItemValid(SLOT_FOOD, food)) {
            return;
        }
        int room = MAX_FOOD_UNITS - this.state.foodUnits();
        int use = Math.min(food.getCount(), room);
        food.shrink(use);
        this.inventory.setStackInSlot(SLOT_FOOD, food);
        this.state = this.state.withFood(this.state.foodUnits() + use);
        this.setChanged();
    }

    private void message(Player player, String key, ChatFormatting color, Object... args) {
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable(key, args).withStyle(color), true);
        }
    }

    /** Inserts a captured animal as parent A or B; rejects duplicates and a full chamber. */
    public boolean insertParent(AnimalData animal, Player player) {
        if (animal == null || !animal.hasIndividualId()) {
            return false;
        }
        if (!this.state.hasParentA()) {
            this.state = this.state.withParents(animal, AnimalData.empty()).withProgress(0);
        } else if (!this.state.hasParentB()) {
            if (animal.individualId().equals(this.state.parentA().individualId())) {
                this.message(player, "message.genecore.mating.duplicate_parent", ChatFormatting.RED);
                return false;
            }
            this.state = this.state.withParents(this.state.parentA(), animal).withProgress(0);
        } else {
            this.message(player, "message.genecore.mating.full", ChatFormatting.RED);
            return false;
        }
        this.message(player, "message.genecore.mating.parent_inserted", ChatFormatting.GREEN,
                Stage20Stacks.itemName(animal.speciesId()));
        this.setChanged();
        return true;
    }

    /** Releases parent A, parent B or (when both are gone) all queued offspring back to the world. */
    public void handleAction(int action, Player player) {
        if (!(this.level instanceof ServerLevel level)) {
            return;
        }
        if (action == ACTION_TAKE_A) {
            this.releaseParent(level, player, true);
        } else if (action == ACTION_TAKE_B) {
            this.releaseParent(level, player, false);
        }
    }

    private void releaseParent(ServerLevel level, Player player, boolean parentA) {
        AnimalData data = parentA ? this.state.parentA() : this.state.parentB();
        boolean present = parentA ? this.state.hasParentA() : this.state.hasParentB();
        if (!present) {
            return;
        }
        HostingService.Outcome outcome = HostingService.spawnIndividual(level, data,
                net.minecraft.world.phys.Vec3.atBottomCenterOf(this.worldPosition.above()));
        if (!outcome.ok()) {
            this.message(player, "message.genecore.mating.release_blocked", ChatFormatting.RED);
            return;
        }
        this.state = parentA ? MatingChamberLogic.removeParentA(this.state) : MatingChamberLogic.removeParentB(this.state);
        this.state = this.state.withProgress(0);
        this.message(player, "message.genecore.mating.parent_released", ChatFormatting.GREEN);
        this.setChanged();
    }

    /** Shift-right-click helper: releases the first present parent (A before B). */
    public boolean releaseOneParent(Player player) {
        if (this.state.hasParentA()) {
            if (this.level instanceof ServerLevel level) {
                this.releaseParent(level, player, true);
                return true;
            }
        } else if (this.state.hasParentB()) {
            if (this.level instanceof ServerLevel level) {
                this.releaseParent(level, player, false);
                return true;
            }
        }
        return false;
    }

    @Override
    public void dropAllContents(net.minecraft.world.level.Level level, BlockPos pos) {
        List<ItemStack> drops = new ArrayList<>();
        if (this.state.hasParentA()) {
            drops.add(Stage20Stacks.bioContainer(this.state.parentA()));
        }
        if (this.state.hasParentB()) {
            drops.add(Stage20Stacks.bioContainer(this.state.parentB()));
        }
        for (AnimalData offspring : this.state.offspring()) {
            drops.add(Stage20Stacks.bioContainer(offspring));
        }
        for (ItemStack stack : drops) {
            net.minecraft.world.Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
        }
        this.state = MatingChamberState.EMPTY;
        this.dropAll(level, pos, 0.5);
    }

    @Override
    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int containerId,
            net.minecraft.world.entity.player.Inventory inventory, net.minecraft.world.entity.player.Player player) {
        return new MatingChamberMenu(com.genecore.registry.ModMenus.MATING_CHAMBER.get(), containerId, inventory,
                this.getBlockPos());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("mating", MatingChamberState.CODEC.encodeStart(NbtOps.INSTANCE, this.state).getOrThrow());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("mating")) {
            this.state = MatingChamberState.CODEC.parse(NbtOps.INSTANCE, tag.get("mating")).result()
                    .orElse(MatingChamberState.EMPTY);
        }
        this.progress = this.state.progressTicks();
        this.maxProgress = BreedingRules.CHAMBER_CYCLE_TICKS;
    }
}
