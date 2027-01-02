package com.genecore.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.breeding.BreedingRules;
import com.genecore.foundation.breeding.BreedingStatus;
import com.genecore.foundation.breeding.MatingChamberLogic;
import com.genecore.foundation.breeding.MatingChamberState;
import com.genecore.items.AnimalFeeds;
import com.genecore.items.Stage20Stacks;
import com.genecore.registry.ModBlockEntities;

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
 * Stage 20 Automated Mating Chamber: holds two parent records, consumes feed (universal feed or
 * the parents' actual food), runs one breeding cycle every {@link BreedingRules#CHAMBER_CYCLE_TICKS}
 * ticks and moves offspring into the offspring output slot as Bio Containers. Parents enter through
 * the individual input slot (filled Bio Container) or right-click, and leave through the individual
 * output slot (empty Bio Container) or sneak-right-click with an empty container.
 */
public class MatingChamberBlockEntity extends AbstractMachineBlockEntity {
    public static final int SLOT_FOOD = 0;
    public static final int SLOT_OUTPUT = 1;
    public static final int SLOT_ANIMAL_INPUT = 2;
    public static final int SLOT_ANIMAL_OUTPUT = 3;
    public static final int SLOT_COUNT = 4;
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
    public static final int DATA_A_TYPE = 14;
    public static final int DATA_A_STAGE = 15;
    public static final int DATA_B_TYPE = 16;
    public static final int DATA_B_STAGE = 17;
    public static final int DATA_COUNT = 18;

    /** Legacy network action ids; the old take buttons were removed in favour of Bio Container I/O. */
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
            case DATA_A_TYPE -> this.state.hasParentA() ? AnimalSummaries.typeId(this.state.parentA().speciesId()) : -1;
            case DATA_A_STAGE -> this.state.hasParentA() ? AnimalSummaries.stageOrdinal(this.state.parentA().growthStage()) : -1;
            case DATA_B_TYPE -> this.state.hasParentB() ? AnimalSummaries.typeId(this.state.parentB().speciesId()) : -1;
            case DATA_B_STAGE -> this.state.hasParentB() ? AnimalSummaries.stageOrdinal(this.state.parentB().growthStage()) : -1;
            default -> 0;
        };
    }

    private String currentFoodSpecies() {
        if (this.state.hasParentA()) {
            return this.state.parentA().speciesId();
        }
        if (this.state.hasParentB()) {
            return this.state.parentB().speciesId();
        }
        return "";
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        if (slot == SLOT_FOOD) {
            if (!AnimalFeeds.isAnyFood(stack)) {
                return false;
            }
            String species = this.currentFoodSpecies();
            return species.isEmpty() || AnimalFeeds.isFoodFor(stack, species);
        }
        if (slot == SLOT_ANIMAL_INPUT) {
            return Stage20Stacks.animalOf(stack) != null
                    && (!this.state.hasParentA() || !this.state.hasParentB());
        }
        if (slot == SLOT_ANIMAL_OUTPUT) {
            return Stage20Stacks.isEmptyBioContainer(stack);
        }
        return false;
    }

    @Override
    protected void tickServer(ServerLevel level) {
        this.processAnimalSlots(level);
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

    /**
     * Individual input slot consumes a filled Bio Container into parent A (then B) and leaves an
     * empty container; individual output slot fills an empty container with parent A (then B).
     */
    private void processAnimalSlots(ServerLevel level) {
        ItemStack output = this.inventory.getStackInSlot(SLOT_ANIMAL_OUTPUT);
        if (Stage20Stacks.isEmptyBioContainer(output)) {
            AnimalData parent = null;
            boolean parentA = false;
            if (this.state.hasParentA()) {
                parent = this.state.parentA();
                parentA = true;
            } else if (this.state.hasParentB()) {
                parent = this.state.parentB();
            }
            if (parent != null) {
                this.state = parentA ? MatingChamberLogic.removeParentA(this.state)
                        : MatingChamberLogic.removeParentB(this.state);
                this.state = this.state.withProgress(0);
                this.inventory.setStackInSlot(SLOT_ANIMAL_OUTPUT, Stage20Stacks.bioContainer(parent));
                this.setChanged();
            }
        }
        ItemStack input = this.inventory.getStackInSlot(SLOT_ANIMAL_INPUT);
        AnimalData animal = Stage20Stacks.animalOf(input);
        if (animal != null && this.insertParentInternal(animal, null)) {
            this.inventory.setStackInSlot(SLOT_ANIMAL_INPUT, Stage20Stacks.bioContainer(null));
            this.setChanged();
        }
    }

    private void pullFood() {
        if (this.state.foodUnits() >= MAX_FOOD_UNITS) {
            return;
        }
        ItemStack food = this.inventory.getStackInSlot(SLOT_FOOD);
        if (food.isEmpty() || !AnimalFeeds.isAnyFood(food)) {
            return;
        }
        String species = this.currentFoodSpecies();
        boolean allowed = species.isEmpty() ? AnimalFeeds.isGeneralFeed(food) : AnimalFeeds.isFoodFor(food, species);
        if (!allowed) {
            return;
        }
        int room = MAX_FOOD_UNITS - this.state.foodUnits();
        int use = Math.min(food.getCount(), room);
        if (use <= 0) {
            return;
        }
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
        if (this.state.hasParentA() && this.state.hasParentB()) {
            this.message(player, "message.genecore.mating.full", ChatFormatting.RED);
            return false;
        }
        if (this.state.hasParentA() && animal.individualId().equals(this.state.parentA().individualId())) {
            this.message(player, "message.genecore.mating.duplicate_parent", ChatFormatting.RED);
            return false;
        }
        if (this.state.hasParentB() && animal.individualId().equals(this.state.parentB().individualId())) {
            this.message(player, "message.genecore.mating.duplicate_parent", ChatFormatting.RED);
            return false;
        }
        this.insertParentInternal(animal, player);
        return true;
    }

    private boolean insertParentInternal(AnimalData animal, Player player) {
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

    /**
     * Sneak-right-click with an empty Bio Container: parent A (then B) is packed into the held
     * container as the exact same individual.
     */
    public boolean extractParentToHand(Player player, InteractionHand hand) {
        if (!(this.level instanceof ServerLevel)) {
            return false;
        }
        ItemStack held = player.getItemInHand(hand);
        if (!Stage20Stacks.isEmptyBioContainer(held)) {
            return false;
        }
        AnimalData parent;
        boolean parentA;
        if (this.state.hasParentA()) {
            parent = this.state.parentA();
            parentA = true;
        } else if (this.state.hasParentB()) {
            parent = this.state.parentB();
            parentA = false;
        } else {
            this.message(player, "message.genecore.chamber.no_animal", ChatFormatting.GRAY);
            return false;
        }
        Stage20Stacks.replaceHeldStack(player, hand, held, Stage20Stacks.bioContainer(parent));
        this.state = parentA ? MatingChamberLogic.removeParentA(this.state) : MatingChamberLogic.removeParentB(this.state);
        this.state = this.state.withProgress(0);
        this.message(player, "message.genecore.chamber.animal_taken", ChatFormatting.GREEN,
                Stage20Stacks.itemName(parent.speciesId()));
        this.setChanged();
        return true;
    }

    /** Legacy network action entry; kept as a no-op because extraction now uses Bio Containers. */
    public void handleAction(int action, Player player) {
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
