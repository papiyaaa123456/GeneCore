package com.genecore.machine;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.compat.TextOverrides;
import com.genecore.config.MachineEnergyConfig;
import com.genecore.energy.EnergyBalance;
import com.genecore.energy.EnergyBalanceMath;
import com.genecore.energy.MachineEnergyProfile;
import com.genecore.energy.MachineEnergyRegistry;
import com.genecore.extension.ExtensionHooks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Shared behaviour of all GeneCore machines: inventory, FE energy storage, progress/status
 * synchronised through {@link ContainerData}, NBT persistence, block-entity update packets and
 * capability accessors.
 */
public abstract class AbstractMachineBlockEntity extends BlockEntity implements MenuProvider {
    public static final int DATA_PROGRESS = 0;
    public static final int DATA_MAX_PROGRESS = 1;
    public static final int DATA_ENERGY = 2;
    public static final int DATA_CAPACITY = 3;
    public static final int DATA_STATUS = 4;
    public static final int DATA_COUNT = 5;
    /** FAIL_CLOSED safe outcome: effectively never completes processing instead of using base time. */
    public static final int FAIL_CLOSED_PROCESSING_TICKS = Integer.MAX_VALUE;
    /** FAIL_CLOSED safe outcome: effectively requires impossible FE instead of using base energy. */
    public static final int FAIL_CLOSED_CYCLE_ENERGY = Integer.MAX_VALUE;

    protected final MachineLayout layout;
    protected final ItemStackHandler inventory;
    protected final MachineEnergyStorage energy;
    private final IItemHandler automationHandler;

    protected int progress;
    protected int maxProgress = 200;
    protected int status = MachineStatus.IDLE;
    protected boolean inventoryChanged = true;
    protected int recipeCheckCooldown;
    @Nullable
    protected UUID owner;

    private int syncedEnergy;
    private int syncedCapacity;

    private final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case DATA_PROGRESS -> AbstractMachineBlockEntity.this.progress;
                case DATA_MAX_PROGRESS -> AbstractMachineBlockEntity.this.maxProgress;
                case DATA_ENERGY -> AbstractMachineBlockEntity.this.isClientSide()
                        ? AbstractMachineBlockEntity.this.syncedEnergy
                        : AbstractMachineBlockEntity.this.energy.getEnergyStored();
                case DATA_CAPACITY -> AbstractMachineBlockEntity.this.isClientSide()
                        ? AbstractMachineBlockEntity.this.syncedCapacity
                        : AbstractMachineBlockEntity.this.energy.getMaxEnergyStored();
                case DATA_STATUS -> AbstractMachineBlockEntity.this.status;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case DATA_PROGRESS -> AbstractMachineBlockEntity.this.progress = value;
                case DATA_MAX_PROGRESS -> AbstractMachineBlockEntity.this.maxProgress = Math.max(1, value);
                case DATA_ENERGY -> AbstractMachineBlockEntity.this.syncedEnergy = value;
                case DATA_CAPACITY -> AbstractMachineBlockEntity.this.syncedCapacity = value;
                case DATA_STATUS -> AbstractMachineBlockEntity.this.status = value;
                default -> {
                }
            }
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    protected AbstractMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, MachineLayout layout) {
        this(type, pos, state, layout, 256);
    }

    protected AbstractMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, MachineLayout layout,
            int energyTransfer) {
        super(type, pos, state);
        this.layout = layout;
        this.energy = new MachineEnergyStorage(layout.energyCapacity(), energyTransfer, this::setChanged);
        this.inventory = new ItemStackHandler(layout.slotCount()) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return AbstractMachineBlockEntity.this.isItemValid(slot, stack);
            }

            @Override
            protected void onContentsChanged(int slot) {
                AbstractMachineBlockEntity.this.inventoryChanged = true;
                AbstractMachineBlockEntity.this.onInventorySlotChanged(slot);
                AbstractMachineBlockEntity.this.setChanged();
            }

            @Override
            protected void onLoad() {
                super.onLoad();
                // NeoForge's ItemStackHandler.deserializeNBT resizes to the NBT "Size" value.
                // Older saves (e.g. Stage 16 GeneAnalyzer with 2 slots) must be expanded to the
                // current layout without dropping the already-loaded items, otherwise slot 3
                // (SLOT_REAGENT) would be out of range on the next tick or menu open.
                int expected = AbstractMachineBlockEntity.this.layout.slotCount();
                if (this.stacks.size() != expected) {
                    NonNullList<ItemStack> resized = NonNullList.withSize(expected, ItemStack.EMPTY);
                    for (int i = 0; i < Math.min(this.stacks.size(), expected); i++) {
                        resized.set(i, this.stacks.get(i));
                    }
                    this.stacks = resized;
                }
            }
        };
        int[] roles = new int[layout.slotCount()];
        for (int i = 0; i < roles.length; i++) {
            roles[i] = layout.role(i);
        }
        this.automationHandler = new AutomationItemHandler(this.inventory, roles, this::canAutomationExtract);
    }

    /**
     * Whether the automation-facing handler may extract this slot. Output slots are always
     * extractable; machines whose input item is not consumed (Gene Analyzer / Gene Scanner) can
     * override this to release the finished sample after a completed cycle.
     */
    protected boolean canAutomationExtract(int slot) {
        return slot >= 0 && slot < this.layout.slotCount() && this.layout.isOutput(slot);
    }

    /** Optional hook for subclasses to reset per-slot state (e.g. completed non-consumed inputs). */
    protected void onInventorySlotChanged(int slot) {
    }

    // ------------------------------------------------------------------ ticking
    public void serverTick() {
        if (this.level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            this.tickServer(serverLevel);
            this.syncActiveAppearance();
        }
    }

    /** Mirrors the WORKING status into the appearance-only blockstate used by active front textures. */
    private void syncActiveAppearance() {
        if (this.level == null) {
            return;
        }
        BlockState state = this.getBlockState();
        if (!state.hasProperty(MachineBlock.ACTIVE)) {
            return;
        }
        boolean active = this.status == MachineStatus.WORKING;
        if (state.getValue(MachineBlock.ACTIVE) != active) {
            this.level.setBlock(this.worldPosition, state.setValue(MachineBlock.ACTIVE, active), Block.UPDATE_ALL);
        }
    }

    protected abstract void tickServer(net.minecraft.server.level.ServerLevel level);

    /** Returns true if recipes should be re-evaluated this tick (inventory changed or every 20 ticks). */
    protected boolean shouldRecheckRecipe() {
        if (this.inventoryChanged) {
            this.inventoryChanged = false;
            this.recipeCheckCooldown = 20;
            return true;
        }
        if (this.recipeCheckCooldown <= 0) {
            this.recipeCheckCooldown = 20;
            return true;
        }
        this.recipeCheckCooldown--;
        return false;
    }

    // ------------------------------------------------------------------ helpers
    protected boolean isClientSide() {
        return this.level != null && this.level.isClientSide;
    }

    protected boolean isItemValid(int slot, ItemStack stack) {
        return this.layout.role(slot) != MachineLayout.ROLE_OUTPUT;
    }

    protected static int energyPerTick(int totalEnergy, int time) {
        int ticks = Math.max(1, time);
        return Math.max(1, (Math.max(0, totalEnergy) + ticks - 1) / ticks);
    }

    // ------------------------------------------------------------------ unified energy
    /** Stable energy profile id. */
    public String energyMachineId() {
        return this.layout.id();
    }

    public MachineEnergyProfile energyProfile() {
        MachineEnergyProfile profile = MachineEnergyRegistry.profile(this.layout.id());
        if (profile != null) {
            return profile;
        }
        return new MachineEnergyProfile(this.layout.id(), MachineEnergyProfile.Kind.PROCESSOR,
                this.layout.energyCapacity(), 256, 0, 0, 0);
    }

    protected EnergyBalance energySettings() {
        return MachineEnergyConfig.settings();
    }

    /** Effective cycle time after global/per-machine speed multipliers and addon mechanic hooks. */
    protected int scaledTime(int baseTime) {
        return resolveScaledTime(this.energyMachineId(), baseTime, this.energySettings());
    }

    static int resolveScaledTime(String machineId, int baseTime, EnergyBalance settings) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("machine", machineId);
        data.put("baseTime", baseTime);
        final int[] holder = new int[] { Integer.MIN_VALUE };
        java.util.function.Supplier<Integer> original = () -> {
            if (holder[0] == Integer.MIN_VALUE) {
                holder[0] = EnergyBalanceMath.effectiveTime(machineId, baseTime, settings);
            }
            return holder[0];
        };
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.MACHINE_PROCESSING, machineId, data,
                () -> original.get());
        if (outcome.failed()) {
            return FAIL_CLOSED_PROCESSING_TICKS;
        }
        int hooked;
        if (outcome.cancelled()) {
            hooked = original.get();
        } else if (outcome.value() instanceof Number number) {
            hooked = number.intValue();
        } else {
            hooked = original.get();
        }
        return Math.max(1, hooked);
    }

    /** Total FE for a complete cycle after global/per-machine multipliers and addon mechanic hooks. */
    protected int effectiveCycleEnergy(net.minecraft.server.level.ServerLevel level, int baseTotalEnergy) {
        return resolveCycleEnergy(this.energyMachineId(), baseTotalEnergy, this.energySettings());
    }

    static int resolveCycleEnergy(String machineId, int baseTotalEnergy, EnergyBalance settings) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("machine", machineId);
        data.put("baseEnergy", baseTotalEnergy);
        final int[] holder = new int[] { Integer.MIN_VALUE };
        java.util.function.Supplier<Integer> original = () -> {
            if (holder[0] == Integer.MIN_VALUE) {
                holder[0] = EnergyBalanceMath.scaledCycleEnergy(machineId, baseTotalEnergy, settings);
            }
            return holder[0];
        };
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.MACHINE_ENERGY, machineId, data,
                () -> original.get());
        if (outcome.failed()) {
            return FAIL_CLOSED_CYCLE_ENERGY;
        }
        int hooked;
        if (outcome.cancelled()) {
            hooked = original.get();
        } else if (outcome.value() instanceof Number number) {
            hooked = number.intValue();
        } else {
            hooked = original.get();
        }
        return Math.max(0, hooked);
    }

    /**
     * Consumes one tick of a cycle from the unified energy formula. At progress == 0 the optional
     * startup cost plus the first running tick are charged atomically; if FE is insufficient the
     * status becomes NO_ENERGY, nothing is deducted and progress/inputs/pending results are kept.
     */
    protected boolean consumeCycleEnergy(net.minecraft.server.level.ServerLevel level, int baseTotalEnergy, int effectiveTime) {
        if (baseTotalEnergy <= 0) {
            return true;
        }
        EnergyBalance settings = this.energySettings();
        int tickCost = EnergyBalanceMath.runningTickCostForWindow(this.energyMachineId(), baseTotalEnergy,
                effectiveTime, settings);
        int startup = this.progress == 0
                ? EnergyBalanceMath.startupCost(this.energyProfile(), settings)
                : 0;
        int required = tickCost + startup;
        if (required <= 0) {
            return true;
        }
        if (this.energy.extractEnergy(required, true) < required) {
            this.status = MachineStatus.NO_ENERGY;
            return false;
        }
        this.energy.extractEnergy(required, false);
        return true;
    }

    /** Per-tick energy entry point routed through global/per-machine multipliers. */
    protected boolean consumeEnergy(int amount) {
        if (amount <= 0) {
            return true;
        }
        int cost = EnergyBalanceMath.effectiveTickCost(this.energyMachineId(), amount, this.energySettings());
        if (this.energy.extractEnergy(cost, true) < cost) {
            this.status = MachineStatus.NO_ENERGY;
            return false;
        }
        this.energy.extractEnergy(cost, false);
        return true;
    }

    protected boolean canInsertOutput(int slot, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        ItemStack existing = this.inventory.getStackInSlot(slot);
        if (existing.isEmpty()) {
            return stack.getCount() <= Math.min(stack.getMaxStackSize(), this.inventory.getSlotLimit(slot));
        }
        if (!ItemStack.isSameItemSameComponents(existing, stack)) {
            return false;
        }
        return existing.getCount() + stack.getCount() <= Math.min(existing.getMaxStackSize(), this.inventory.getSlotLimit(slot));
    }

    protected void insertOutput(int slot, ItemStack stack) {
        ItemStack existing = this.inventory.getStackInSlot(slot);
        if (existing.isEmpty()) {
            this.inventory.setStackInSlot(slot, stack);
        } else {
            existing.grow(stack.getCount());
            this.inventory.setStackInSlot(slot, existing);
        }
    }

    protected void resetCycle() {
        this.progress = 0;
        this.inventoryChanged = true;
    }

    protected void dropAll(Level level, BlockPos pos, double yOffset) {
        for (int i = 0; i < this.inventory.getSlots(); i++) {
            ItemStack stack = this.inventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + yOffset, pos.getZ() + 0.5, stack.copy());
                this.inventory.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    // ------------------------------------------------------------------ accessors
    public MachineLayout getLayout() {
        return this.layout;
    }

    public ItemStackHandler getRawInventory() {
        return this.inventory;
    }

    public MachineEnergyStorage getEnergyStorage() {
        return this.energy;
    }

    public IItemHandler getAutomationHandler() {
        return this.automationHandler;
    }

    public ContainerData getContainerData() {
        return this.dataAccess;
    }

    public int getStatus() {
        return this.status;
    }

    public int getProgress() {
        return this.progress;
    }

    public int getMaxProgress() {
        return this.maxProgress;
    }

    public void dropAllContents(Level level, BlockPos pos) {
        this.dropAll(level, pos, 0.5);
    }

    public void onMenuOpened(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            this.owner = serverPlayer.getUUID();
            this.setChanged();
        }
    }

    /**
     * Stage 17: allows a linked Automation Controller to attribute this machine's unattended work
     * (tech-gated extraction recipes, codex research points and quest events) to its owner.
     * An owner already recorded by opening the machine is never overwritten.
     */
    public void adoptOwnerIfAbsent(@Nullable ServerPlayer player) {
        if (player != null && this.owner == null) {
            this.owner = player.getUUID();
            this.setChanged();
        }
    }

    @Nullable
    protected ServerPlayer getOwnerPlayer(net.minecraft.server.level.ServerLevel level) {
        if (this.owner == null || level.getServer() == null) {
            return null;
        }
        return level.getServer().getPlayerList().getPlayer(this.owner);
    }

    // ------------------------------------------------------------------ MenuProvider
    @Override
    public Component getDisplayName() {
        return TextOverrides.component(this.layout.titleKey());
    }

    // ------------------------------------------------------------------ persistence
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("inventory", this.inventory.serializeNBT(registries));
        tag.putInt("energy", this.energy.getEnergyStored());
        tag.putInt("progress", this.progress);
        tag.putInt("max_progress", this.maxProgress);
        tag.putInt("status", this.status);
        if (this.owner != null) {
            tag.putString("owner", this.owner.toString());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("inventory")) {
            this.inventory.deserializeNBT(registries, tag.getCompound("inventory"));
        }
        this.energy.setEnergy(tag.getInt("energy"));
        this.progress = tag.getInt("progress");
        this.maxProgress = Math.max(1, tag.getInt("max_progress"));
        this.status = tag.getInt("status");
        this.owner = parseUuid(tag.getString("owner"));
        this.syncedEnergy = this.energy.getEnergyStored();
        this.syncedCapacity = this.energy.getMaxEnergyStored();
        this.inventoryChanged = true;
        this.recipeCheckCooldown = 0;
    }

    @Nullable
    private static UUID parseUuid(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return this.saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
