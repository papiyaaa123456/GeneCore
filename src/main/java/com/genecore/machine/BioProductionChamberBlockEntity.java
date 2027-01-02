package com.genecore.machine;

import java.util.ArrayList;
import java.util.List;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.biology.ProteinData;
import com.genecore.foundation.biology.ProteinRegistry;
import com.genecore.foundation.core.ItemAmount;
import com.genecore.foundation.core.ProductionCapability;
import com.genecore.foundation.core.ProductionState;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.production.ChamberLocation;
import com.genecore.foundation.production.HostedAnimalData;
import com.genecore.foundation.production.ProductionSettlement;
import com.genecore.foundation.runtime.HostedAnimalStore;
import com.genecore.foundation.runtime.HostingService;
import com.genecore.items.AnimalFeeds;
import com.genecore.items.SampleTubeStacks;
import com.genecore.items.Stage20Stacks;
import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Stage 20 Bio-Production Chamber. Hosts one animal through {@link HostingService} and settles
 * production from the gene-driven production line. Food is supplied either by universal feed or
 * the hosted species' preferred crop; water is an internal tank shown as a Thermal-style gauge
 * (refill by right-clicking with a water bucket or water bottle). Animals are loaded through the
 * individual input slot or a filled Bio Container right-click, and extracted into an empty Bio
 * Container through the individual output slot or sneak-right-click.
 */
public class BioProductionChamberBlockEntity extends AbstractMachineBlockEntity {
    public static final int SLOT_FOOD = 0;
    public static final int SLOT_OUTPUT_PRIMARY = 1;
    public static final int SLOT_OUTPUT_SECONDARY = 2;
    public static final int SLOT_ANIMAL_INPUT = 3;
    public static final int SLOT_ANIMAL_OUTPUT = 4;
    public static final int SLOT_COUNT = 5;
    public static final int MAX_FOOD_BUFFER = 64;
    public static final int WATER_PER_BUCKET = 16;
    public static final int WATER_PER_BOTTLE = 4;
    public static final int MAX_WATER_BUFFER = 64;
    public static final int ENERGY_PER_CYCLE = 200;
    public static final int SETTLE_INTERVAL = 20;

    // Indices >= 5 extend the base ContainerData (0 progress, 1 max, 2 energy, 3 capacity, 4 status).
    public static final int DATA_FOOD_BUFFER = 5;
    public static final int DATA_HAS_HOSTED = 6;
    public static final int DATA_WATER_BUFFER = 7;
    public static final int DATA_ANIMAL_TYPE = 8;
    public static final int DATA_ANIMAL_STAGE = 9;
    public static final int DATA_ANIMAL_GENES = 10;
    public static final int DATA_ANIMAL_MUTATIONS = 11;
    public static final int DATA_COUNT = 12;

    /** Legacy network action id; the GUI button is gone and extraction uses Bio Containers. */
    public static final int ACTION_RELEASE_ANIMAL = 1;

    private int foodBuffer;
    private int waterBuffer;
    private int settleCooldown = 5;
    private int syncedNutrientBuffer;
    private int syncedWaterBuffer;
    private int syncedHosted;
    private final int[] syncedExtra = new int[DATA_COUNT];
    private ContainerData baseData;
    private final ContainerData extendedData = new ContainerData() {
        @Override
        public int get(int index) {
            if (index < 0 || index >= DATA_COUNT) {
                return 0;
            }
            if (index < 5) {
                return BioProductionChamberBlockEntity.this.baseData.get(index);
            }
            return BioProductionChamberBlockEntity.this.isClientSide()
                    ? BioProductionChamberBlockEntity.this.syncedExtra[index]
                    : BioProductionChamberBlockEntity.this.serverValue(index);
        }

        @Override
        public void set(int index, int value) {
            if (index < 0 || index >= DATA_COUNT) {
                return;
            }
            if (index < 5) {
                BioProductionChamberBlockEntity.this.baseData.set(index, value);
                return;
            }
            BioProductionChamberBlockEntity.this.syncedExtra[index] = value;
            // Keep the legacy synced fields in sync for any external readers.
            switch (index) {
                case DATA_FOOD_BUFFER -> BioProductionChamberBlockEntity.this.syncedNutrientBuffer = value;
                case DATA_HAS_HOSTED -> BioProductionChamberBlockEntity.this.syncedHosted = value;
                case DATA_WATER_BUFFER -> BioProductionChamberBlockEntity.this.syncedWaterBuffer = value;
                default -> {
                }
            }
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    public BioProductionChamberBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BIO_PRODUCTION_CHAMBER.get(), pos, state, MachineLayout.BIO_PRODUCTION_CHAMBER);
        this.baseData = super.getContainerData();
    }

    @Override
    public ContainerData getContainerData() {
        return this.extendedData;
    }

    private int hostedFlag() {
        return this.level instanceof ServerLevel server && HostingService.isHosted(server, this.worldPosition) ? 1 : 0;
    }

    private AnimalData hostedAnimal() {
        if (this.level instanceof ServerLevel server) {
            HostedAnimalData record = HostingService.recordAt(server, this.worldPosition);
            return record == null ? null : record.animal();
        }
        return null;
    }

    private String hostedSpecies() {
        AnimalData animal = this.hostedAnimal();
        return animal == null ? "" : animal.speciesId();
    }

    private int serverValue(int index) {
        AnimalData animal = this.hostedAnimal();
        return switch (index) {
            case DATA_FOOD_BUFFER -> this.foodBuffer;
            case DATA_HAS_HOSTED -> this.hostedFlag();
            case DATA_WATER_BUFFER -> this.waterBuffer;
            case DATA_ANIMAL_TYPE -> animal == null ? -1 : AnimalSummaries.typeId(animal.speciesId());
            case DATA_ANIMAL_STAGE -> animal == null ? -1 : AnimalSummaries.stageOrdinal(animal.growthStage());
            case DATA_ANIMAL_GENES -> animal == null ? 0 : animal.genome().size();
            case DATA_ANIMAL_MUTATIONS -> animal == null ? 0 : animal.mutationCount();
            default -> 0;
        };
    }

    /** Water units carried by one input item: water bucket -> 16, water bottle -> 4, otherwise 0. */
    public static int waterUnitsOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        if (stack.is(Items.WATER_BUCKET)) {
            return WATER_PER_BUCKET;
        }
        if (stack.is(Items.POTION)) {
            PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
            if (contents != null && contents.is(Potions.WATER)) {
                return WATER_PER_BOTTLE;
            }
        }
        return 0;
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        if (slot == SLOT_FOOD) {
            if (!AnimalFeeds.isAnyFood(stack)) {
                return false;
            }
            String species = this.hostedSpecies();
            return species.isEmpty() || AnimalFeeds.isFoodFor(stack, species);
        }
        if (slot == SLOT_ANIMAL_INPUT) {
            return Stage20Stacks.animalOf(stack) != null && !this.hasHostedAnimal();
        }
        if (slot == SLOT_ANIMAL_OUTPUT) {
            return Stage20Stacks.isEmptyBioContainer(stack);
        }
        return false;
    }

    public boolean hasHostedAnimal() {
        return this.level instanceof ServerLevel server && HostingService.isHosted(server, this.worldPosition);
    }

    @Override
    protected void tickServer(ServerLevel level) {
        // Container I/O runs every tick so placing a filled container or an empty container reacts
        // immediately even while the production settle cooldown is counting down.
        this.processAnimalSlots(level);
        if (this.settleCooldown-- > 0) {
            return;
        }
        this.settleCooldown = SETTLE_INTERVAL;
        this.pullFood(level);
        if (!HostingService.isHosted(level, this.worldPosition)) {
            this.status = MachineStatus.IDLE;
            this.progress = 0;
            this.maxProgress = 200;
            return;
        }
        if (this.energy.getEnergyStored() < ENERGY_PER_CYCLE) {
            this.status = MachineStatus.NO_ENERGY;
            this.updateProgress(level, null);
            return;
        }
        var environment = HostingService.sampleEnvironment(level, this.worldPosition, true,
                this.foodBuffer, this.waterBuffer);
        ProductionSettlement.Result result = HostingService.settle(level, this.worldPosition, environment);
        if (result == null) {
            this.status = MachineStatus.IDLE;
            return;
        }
        if (result.cycles() > 0) {
            this.energy.extractEnergy(Math.min(this.energy.getEnergyStored(), result.cycles() * ENERGY_PER_CYCLE), false);
            this.foodBuffer = Math.max(0, this.foodBuffer - Math.max(0, result.nutrientsConsumed()));
            this.waterBuffer = Math.max(0, this.waterBuffer - Math.max(0, result.waterConsumed()));
            this.drainStoredOutputs(level);
        }
        this.status = switch (result.status()) {
            case SETTLED, CLOCK_ANCHORED -> MachineStatus.WORKING;
            case IDLE_NO_CAPABILITY -> MachineStatus.NO_RECIPE;
            case BLOCKED_NO_POWER -> MachineStatus.NO_ENERGY;
            case BLOCKED_ENVIRONMENT -> MachineStatus.CONFLICT;
            case BLOCKED_NO_NUTRIENTS, BLOCKED_NO_WATER -> MachineStatus.MISSING_MATERIAL;
            case OUTPUT_FULL -> MachineStatus.OUTPUT_BLOCKED;
        };
        this.updateProgress(level, result);
        this.setChanged();
    }

    /**
     * Individual input slot: a loaded Bio Container puts its animal into the chamber and leaves
     * an empty container behind. Individual output slot: an empty Bio Container is filled with
     * the hosted animal and its record is removed (same pattern as a fluid container output slot).
     */
    private void processAnimalSlots(ServerLevel level) {
        ItemStack output = this.inventory.getStackInSlot(SLOT_ANIMAL_OUTPUT);
        if (Stage20Stacks.isEmptyBioContainer(output) && HostingService.isHosted(level, this.worldPosition)) {
            HostingService.ExtractResult extracted = HostingService.extractToItem(level, this.worldPosition);
            if (extracted.ok() && extracted.animal() != null) {
                this.inventory.setStackInSlot(SLOT_ANIMAL_OUTPUT, Stage20Stacks.bioContainer(extracted.animal()));
                this.status = MachineStatus.IDLE;
                this.progress = 0;
                this.setChanged();
            }
        }
        ItemStack input = this.inventory.getStackInSlot(SLOT_ANIMAL_INPUT);
        AnimalData animal = Stage20Stacks.animalOf(input);
        if (animal != null && !HostingService.isHosted(level, this.worldPosition)) {
            HostingService.Outcome outcome = HostingService.hostData(level, this.worldPosition, animal);
            if (outcome.ok()) {
                this.inventory.setStackInSlot(SLOT_ANIMAL_INPUT, Stage20Stacks.bioContainer(null));
                this.setChanged();
            }
        }
    }

    private void updateProgress(ServerLevel level, ProductionSettlement.Result result) {
        HostedAnimalData record = HostingService.recordAt(level, this.worldPosition);
        if (record == null) {
            this.progress = 0;
            return;
        }
        AnimalData animal = record.animal();
        ExpressionResult expression = AnimalData.deriveExpression(animal.speciesId(), animal.genome(),
                animal.growthStage(), animal.growthFactor(), animal.combinationId(), animal.expressionVersion());
        ProductionCapability capability = ProductionSettlement.productionCapability(expression);
        if (capability == null) {
            this.progress = 0;
            this.maxProgress = 200;
            return;
        }
        this.maxProgress = Math.max(1, capability.cycleTicks());
        long last = animal.productionState().lastSettleGameTime();
        if (last < 0L) {
            this.progress = 0;
            return;
        }
        long elapsed = Math.max(0L, level.getGameTime() - last);
        this.progress = (int) (elapsed % this.maxProgress);
    }

    /** Consumes universal feed or the hosted species' real food into the internal food buffer. */
    private void pullFood(ServerLevel level) {
        if (this.foodBuffer >= MAX_FOOD_BUFFER) {
            return;
        }
        AnimalData animal = this.hostedAnimal();
        if (animal == null) {
            return;
        }
        ItemStack food = this.inventory.getStackInSlot(SLOT_FOOD);
        if (food.isEmpty() || !AnimalFeeds.isFoodFor(food, animal.speciesId())) {
            return;
        }
        int perItem = AnimalFeeds.productionUnits(food);
        if (perItem <= 0) {
            return;
        }
        int space = MAX_FOOD_BUFFER - this.foodBuffer;
        int use = Math.min(food.getCount(), Math.max(1, (space + perItem - 1) / perItem));
        food.shrink(use);
        this.foodBuffer = Math.min(MAX_FOOD_BUFFER, this.foodBuffer + use * perItem);
        this.inventory.setStackInSlot(SLOT_FOOD, food);
    }

    /**
     * Fills the internal water tank from a held water bucket or water bottle (Thermal-style tank
     * behaviour: fluid goes into the bar, the empty bucket/bottle is returned).
     */
    public boolean fillWaterFrom(ItemStack stack, Player player, InteractionHand hand) {
        int units = waterUnitsOf(stack);
        if (units <= 0) {
            return false;
        }
        if (this.waterBuffer + units > MAX_WATER_BUFFER) {
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("gui.genecore.chamber.water_full")
                        .withStyle(ChatFormatting.RED), true);
            }
            return false;
        }
        if (!player.getAbilities().instabuild) {
            if (stack.is(Items.WATER_BUCKET)) {
                Stage20Stacks.replaceHeldStack(player, hand, stack, new ItemStack(Items.BUCKET));
            } else if (stack.is(Items.POTION)) {
                Stage20Stacks.replaceHeldStack(player, hand, stack, new ItemStack(Items.GLASS_BOTTLE));
            }
        }
        this.waterBuffer = Math.min(MAX_WATER_BUFFER, this.waterBuffer + units);
        this.setChanged();
        return true;
    }

    /**
     * Moves stored outputs from the hosted animal's bounded production buffer into the two output
     * slots; anything that does not fit stays saved on the animal record (never voided).
     */
    private void drainStoredOutputs(ServerLevel level) {
        HostedAnimalStore store = HostedAnimalStore.get(level);
        ChamberLocation chamber = HostingService.chamberOf(level, this.worldPosition);
        HostedAnimalData record = store.registry().get(chamber);
        if (record == null) {
            return;
        }
        ProductionState state = record.animal().productionState();
        if (state.storedOutputs().isEmpty()) {
            return;
        }
        String proteinId = this.productionProteinId(record.animal());
        List<ItemAmount> remaining = new ArrayList<>();
        for (ItemAmount amount : state.storedOutputs()) {
            ResourceLocation key = ResourceLocation.tryParse(amount.itemId());
            Item item = key == null ? null : BuiltInRegistries.ITEM.get(key);
            if (item == null || item == Items.AIR) {
                remaining.add(amount);
                continue;
            }
            ItemStack template = new ItemStack(item);
            if (item == ModItems.PROTEIN_SAMPLE_TUBE.get()) {
                if (!proteinId.isEmpty()) {
                    template = SampleTubeStacks.proteinTube(ProteinData.of(proteinId, "bio_production_chamber"));
                }
            }
            int left = amount.count();
            for (int slot = SLOT_OUTPUT_PRIMARY; slot <= SLOT_OUTPUT_SECONDARY && left > 0; slot++) {
                left = mergeIntoSlot(slot, template, left);
            }
            if (left > 0) {
                remaining.add(new ItemAmount(amount.itemId(), left));
            }
        }
        if (remaining.size() == state.storedOutputs().size()) {
            boolean same = true;
            for (int i = 0; i < remaining.size(); i++) {
                if (!remaining.get(i).equals(state.storedOutputs().get(i))) {
                    same = false;
                    break;
                }
            }
            if (same) {
                return;
            }
        }
        ProductionState updated = new ProductionState(state.lastSettleGameTime(), state.completedCycles(), remaining);
        store.registry().update(chamber, record.withAnimal(record.animal().withProductionState(updated)));
        store.rememberProductionState(record.animal().individualId(), updated);
        store.setDirty();
    }

    private String productionProteinId(AnimalData animal) {
        ExpressionResult expression = AnimalData.deriveExpression(animal.speciesId(), animal.genome(),
                animal.growthStage(), animal.growthFactor(), animal.combinationId(), animal.expressionVersion());
        for (ProductionCapability capability : expression.productionCapabilities()) {
            if ("genecore:protein_sample_tube".equals(capability.outputItemId())
                    && !capability.proteinId().isBlank()
                    && ProteinRegistry.get(capability.proteinId()) != null) {
                return capability.proteinId();
            }
        }
        return "";
    }

    private int mergeIntoSlot(int slot, ItemStack template, int count) {
        if (count <= 0 || template.isEmpty()) {
            return count;
        }
        ItemStack existing = this.inventory.getStackInSlot(slot);
        int limit = Math.min(64, this.inventory.getSlotLimit(slot));
        if (existing.isEmpty()) {
            int put = Math.min(count, Math.min(limit, template.getMaxStackSize()));
            ItemStack placed = template.copyWithCount(put);
            this.inventory.setStackInSlot(slot, placed);
            return count - put;
        }
        if (!ItemStack.isSameItemSameComponents(existing, template)) {
            return count;
        }
        int space = Math.min(limit, existing.getMaxStackSize()) - existing.getCount();
        if (space <= 0) {
            return count;
        }
        int put = Math.min(count, space);
        existing.grow(put);
        this.inventory.setStackInSlot(slot, existing);
        return count - put;
    }

    /** Hosts a captured animal record (from a bio container) via right-click. */
    public boolean insertAnimal(ServerLevel level, AnimalData animal, Player player) {
        HostingService.Outcome outcome = HostingService.hostData(level, this.worldPosition, animal);
        if (!outcome.ok()) {
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.genecore.production.host_failed",
                        Component.translatable("message.genecore.hosting." + outcome.status().name().toLowerCase(java.util.Locale.ROOT)))
                        .withStyle(ChatFormatting.RED), true);
            }
            return false;
        }
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable("message.genecore.production.hosted",
                    Stage20Stacks.itemName(animal.speciesId())).withStyle(ChatFormatting.GREEN), true);
        }
        this.setChanged();
        return true;
    }

    /**
     * Sneak-right-click with an empty Bio Container: removes the hosted record and puts the same
     * individual (same stage, genome, UUID) into the held container.
     */
    public boolean extractHostedToHand(Player player, InteractionHand hand) {
        if (!(this.level instanceof ServerLevel server)) {
            return false;
        }
        ItemStack held = player.getItemInHand(hand);
        if (!Stage20Stacks.isEmptyBioContainer(held)) {
            return false;
        }
        HostingService.ExtractResult outcome = HostingService.extractToItem(server, this.worldPosition);
        if (!outcome.ok() || outcome.animal() == null) {
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.genecore.chamber.no_animal")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            return false;
        }
        Stage20Stacks.replaceHeldStack(player, hand, held, Stage20Stacks.bioContainer(outcome.animal()));
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable("message.genecore.chamber.animal_taken",
                    Stage20Stacks.itemName(outcome.animal().speciesId())).withStyle(ChatFormatting.GREEN), true);
        }
        this.status = MachineStatus.IDLE;
        this.progress = 0;
        this.setChanged();
        return true;
    }

    /** Legacy action entry kept for network compatibility; the GUI no longer exposes a release button. */
    public void handleAction(int action, Player player) {
        if (action == ACTION_RELEASE_ANIMAL) {
            // Deliberately no-op: animals are extracted through the individual output slot or by
            // sneak-right-clicking with an empty Bio Container.
        }
    }

    public int getFoodBuffer() {
        return this.foodBuffer;
    }

    /** @deprecated use {@link #getFoodBuffer()}; kept for older callers. */
    @Deprecated
    public int getNutrientBuffer() {
        return this.foodBuffer;
    }

    public int getWaterBuffer() {
        return this.waterBuffer;
    }

    @Override
    public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int containerId,
            net.minecraft.world.entity.player.Inventory inventory, net.minecraft.world.entity.player.Player player) {
        return new MachineMenu(com.genecore.registry.ModMenus.BIO_PRODUCTION_CHAMBER.get(), containerId, inventory,
                this.getBlockPos(), this.layout);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("food_buffer", this.foodBuffer);
        tag.putInt("water_buffer", this.waterBuffer);
        tag.putInt("settle_cooldown", this.settleCooldown);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int storedFood = tag.contains("food_buffer") ? tag.getInt("food_buffer") : tag.getInt("nutrient_buffer");
        this.foodBuffer = Math.max(0, Math.min(MAX_FOOD_BUFFER, storedFood));
        this.waterBuffer = Math.max(0, Math.min(MAX_WATER_BUFFER, tag.getInt("water_buffer")));
        this.settleCooldown = Math.max(0, tag.getInt("settle_cooldown"));
    }

    @Override
    public void dropAllContents(net.minecraft.world.level.Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) {
            HostingService.Outcome evac = HostingService.evacuate(server, pos, pos.above());
            if (!evac.ok()) {
                HostingService.ExtractResult extracted = HostingService.extractToItem(server, pos);
                if (extracted.ok() && extracted.animal() != null) {
                    ItemStack container = Stage20Stacks.bioContainer(extracted.animal());
                    net.minecraft.world.Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, container);
                }
            }
        }
        this.dropAll(level, pos, 0.5);
    }
}
