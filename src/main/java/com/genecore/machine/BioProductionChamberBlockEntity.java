package com.genecore.machine;

import java.util.ArrayList;
import java.util.List;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.biology.ProteinData;
import com.genecore.foundation.biology.ProteinDefinition;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Stage 20 Bio-Production Chamber. Hosts exactly one animal through {@link HostingService}
 * (data hosting, unique individual UUID, global SavedData persistence), settles production every
 * second using the gene-driven {@link ProductionSettlement}, and drains stored outputs into its
 * two output slots. Direction is decided only by the animal's expressed genes - the GUI has no
 * production selection at all.
 */
public class BioProductionChamberBlockEntity extends AbstractMachineBlockEntity {
    public static final int SLOT_NUTRIENT = 0;
    public static final int SLOT_OUTPUT_PRIMARY = 1;
    public static final int SLOT_OUTPUT_SECONDARY = 2;
    public static final int SLOT_WATER = 3;
    public static final int SLOT_COUNT = 4;
    public static final int NUTRIENTS_PER_MEDIUM = 16;
    public static final int MAX_NUTRIENT_BUFFER = 64;
    public static final int WATER_PER_BUCKET = 16;
    public static final int WATER_PER_BOTTLE = 4;
    public static final int MAX_WATER_BUFFER = 64;
    public static final int ENERGY_PER_CYCLE = 200;
    public static final int SETTLE_INTERVAL = 20;

    public static final int DATA_STATUS = 0;
    public static final int DATA_PROGRESS = 1;
    public static final int DATA_MAX_PROGRESS = 2;
    public static final int DATA_ENERGY = 3;
    public static final int DATA_CAPACITY = 4;
    public static final int DATA_NUTRIENT_BUFFER = 5;
    public static final int DATA_HAS_HOSTED = 6;
    public static final int DATA_WATER_BUFFER = 7;
    public static final int DATA_COUNT = 8;

    public static final int ACTION_RELEASE_ANIMAL = 1;

    private int nutrientBuffer;
    private int waterBuffer;
    private int settleCooldown = 5;
    private int syncedNutrientBuffer;
    private int syncedWaterBuffer;
    private int syncedHosted;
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
            return switch (index) {
                case DATA_NUTRIENT_BUFFER -> BioProductionChamberBlockEntity.this.isClientSide()
                        ? BioProductionChamberBlockEntity.this.syncedNutrientBuffer
                        : BioProductionChamberBlockEntity.this.nutrientBuffer;
                case DATA_HAS_HOSTED -> BioProductionChamberBlockEntity.this.isClientSide()
                        ? BioProductionChamberBlockEntity.this.syncedHosted
                        : BioProductionChamberBlockEntity.this.hostedFlag();
                case DATA_WATER_BUFFER -> BioProductionChamberBlockEntity.this.isClientSide()
                        ? BioProductionChamberBlockEntity.this.syncedWaterBuffer
                        : BioProductionChamberBlockEntity.this.waterBuffer;
                default -> 0;
            };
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
            switch (index) {
                case DATA_NUTRIENT_BUFFER -> BioProductionChamberBlockEntity.this.syncedNutrientBuffer = value;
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
        if (slot == SLOT_NUTRIENT) {
            return stack.is(ModItems.CULTURE_MEDIUM.get());
        }
        if (slot == SLOT_WATER) {
            return waterUnitsOf(stack) > 0;
        }
        return false;
    }

    @Override
    protected void tickServer(ServerLevel level) {
        if (this.settleCooldown-- > 0) {
            return;
        }
        this.settleCooldown = SETTLE_INTERVAL;
        this.pullNutrients();
        this.pullWater();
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
                this.nutrientBuffer, this.waterBuffer);
        ProductionSettlement.Result result = HostingService.settle(level, this.worldPosition, environment);
        if (result == null) {
            this.status = MachineStatus.IDLE;
            return;
        }
        if (result.cycles() > 0) {
            this.energy.extractEnergy(Math.min(this.energy.getEnergyStored(), result.cycles() * ENERGY_PER_CYCLE), false);
            this.nutrientBuffer = Math.max(0, this.nutrientBuffer - Math.max(0, result.nutrientsConsumed()));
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

    private void pullNutrients() {
        if (this.nutrientBuffer >= MAX_NUTRIENT_BUFFER) {
            return;
        }
        ItemStack nutrient = this.inventory.getStackInSlot(SLOT_NUTRIENT);
        if (nutrient.isEmpty() || !nutrient.is(ModItems.CULTURE_MEDIUM.get())) {
            return;
        }
        int space = MAX_NUTRIENT_BUFFER - this.nutrientBuffer;
        int use = Math.min(nutrient.getCount(), Math.max(1, (space + NUTRIENTS_PER_MEDIUM - 1) / NUTRIENTS_PER_MEDIUM));
        nutrient.shrink(use);
        this.nutrientBuffer = Math.min(MAX_NUTRIENT_BUFFER, this.nutrientBuffer + use * NUTRIENTS_PER_MEDIUM);
        this.inventory.setStackInSlot(SLOT_NUTRIENT, nutrient);
    }

    /** Pulls water from water buckets / water bottles into the internal water buffer. */
    private void pullWater() {
        if (this.waterBuffer >= MAX_WATER_BUFFER) {
            return;
        }
        ItemStack water = this.inventory.getStackInSlot(SLOT_WATER);
        int units = waterUnitsOf(water);
        if (units <= 0 || this.waterBuffer + units > MAX_WATER_BUFFER) {
            return;
        }
        if (water.is(Items.WATER_BUCKET)) {
            water.shrink(1);
            ItemStack remainder = new ItemStack(Items.BUCKET);
            this.inventory.setStackInSlot(SLOT_WATER, water.isEmpty() ? remainder : water);
        } else if (water.is(Items.POTION)) {
            water.shrink(1);
            ItemStack remainder = new ItemStack(Items.GLASS_BOTTLE);
            this.inventory.setStackInSlot(SLOT_WATER, water.isEmpty() ? remainder : water);
        } else {
            return;
        }
        this.waterBuffer = Math.min(MAX_WATER_BUFFER, this.waterBuffer + units);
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
                // Production outputs the fixed protein_sample_tube item; materialize the animal's
                // natural protein payload so drains never create an untyped/empty tube.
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

    /** Hosts a captured animal record (from a bio container). Direction is never selectable. */
    public boolean insertAnimal(ServerLevel level, AnimalData animal, Player player) {
        HostingService.Outcome outcome = HostingService.hostData(level, this.worldPosition, animal);
        if (!outcome.ok()) {
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.genecore.production.host_failed",
                        Component.translatable("message.genecore.hosting." + outcome.status().name().toLowerCase(java.util.Locale.ROOT)))
                        .withStyle(net.minecraft.ChatFormatting.RED), true);
            }
            return false;
        }
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable("message.genecore.production.hosted",
                    Stage20Stacks.itemName(animal.speciesId())).withStyle(net.minecraft.ChatFormatting.GREEN), true);
        }
        this.setChanged();
        return true;
    }

    /** Releases the hosted individual back to the world, triggered by the GUI button or sneak-use. */
    public void handleAction(int action, Player player) {
        if (action != ACTION_RELEASE_ANIMAL || !(this.level instanceof ServerLevel server)) {
            return;
        }
        HostingService.Outcome outcome = HostingService.release(server, this.worldPosition);
        if (player instanceof ServerPlayer sp) {
            if (outcome.ok()) {
                sp.displayClientMessage(Component.translatable("message.genecore.production.released")
                        .withStyle(ChatFormatting.GREEN), true);
            } else if (!HostingService.isHosted(server, this.worldPosition)) {
                sp.displayClientMessage(Component.translatable("message.genecore.production.empty")
                        .withStyle(ChatFormatting.GRAY), true);
            } else {
                sp.displayClientMessage(Component.translatable("message.genecore.production.release_blocked")
                        .withStyle(ChatFormatting.RED), true);
            }
        }
        if (!HostingService.isHosted(server, this.worldPosition)) {
            this.status = MachineStatus.IDLE;
            this.progress = 0;
        }
        this.setChanged();
    }

    public int getNutrientBuffer() {
        return this.nutrientBuffer;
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
        tag.putInt("nutrient_buffer", this.nutrientBuffer);
        tag.putInt("water_buffer", this.waterBuffer);
        tag.putInt("settle_cooldown", this.settleCooldown);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.nutrientBuffer = Math.max(0, Math.min(MAX_NUTRIENT_BUFFER, tag.getInt("nutrient_buffer")));
        this.waterBuffer = Math.max(0, Math.min(MAX_WATER_BUFFER, tag.getInt("water_buffer")));
        this.settleCooldown = Math.max(0, tag.getInt("settle_cooldown"));
    }

    /**
     * Safe block removal: first try to evacuate the hosted animal into the world; if that fails
     * (e.g. no space / entity type unavailable) it is packed into a bio container item instead of
     * being lost or duplicated, because hosting data is removed only after the container is built.
     */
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
