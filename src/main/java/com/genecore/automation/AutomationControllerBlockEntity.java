package com.genecore.automation;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import com.genecore.machine.AbstractMachineBlockEntity;
import com.genecore.machine.MachineEnergyStorage;
import com.genecore.machine.MachineStatus;
import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModItems;
import com.genecore.registry.ModMenus;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Stage 9 Automation Controller. It pulls items from adjacent inventories on faces configured as
 * PULL into a 9-slot buffer and pushes matching items into adjacent inventories on faces
 * configured as PUSH, using the standard NeoForge item capability. A Routing Chip is required
 * for any transfer; an Item Filter Module enables per-face item whitelists; an Energy Relay
 * shuttles FE through the controller buffer. The controller never invents items or energy and
 * uses simulate -> extract -> insert with a safe return path to avoid duplication or loss.
 */
public class AutomationControllerBlockEntity extends BlockEntity implements MenuProvider {
    public static final int BUFFER_START = 0;
    public static final int BUFFER_COUNT = 9;
    public static final int FILTER_START = 9;
    public static final int FILTER_COUNT = 6;
    public static final int SLOT_ROUTING_CHIP = 15;
    public static final int SLOT_FILTER_MODULE = 16;
    public static final int SLOT_ENERGY_RELAY = 17;
    public static final int SLOT_COUNT = 18;

    public static final int ENERGY_CAPACITY = 60000;
    public static final int ENERGY_TRANSFER = 256;
    public static final int MAX_TRANSFERS_PER_TICK = 8;
    /** Internal pseudo-side used by the loop guard for the controller buffer. */
    public static final int INTERNAL_SIDE = 6;

    public static final Direction[] FACES = {
            Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN
    };

    public static final int MODULE_ROUTING_CHIP = 1;
    public static final int MODULE_FILTER = 2;
    public static final int MODULE_ENERGY_RELAY = 4;

    public static final int DATA_STATUS = 0;
    public static final int DATA_ENERGY = 1;
    public static final int DATA_CAPACITY = 2;
    public static final int DATA_LINKED_MASK = 3;
    public static final int DATA_MODULES = 4;
    public static final int DATA_BUFFER_COUNT = 5;
    public static final int DATA_MOVED = 6;
    public static final int DATA_MODE_BASE = 7;
    public static final int DATA_COUNT = DATA_MODE_BASE + 6;

    private final Map<Direction, AutomationSideMode> sideModes = new EnumMap<>(Direction.class);
    private final ItemStackHandler inventory;
    private final MachineEnergyStorage energy;
    private final IItemHandler bufferHandler;
    private final AutomationLoopGuard loopGuard = new AutomationLoopGuard();

    private int status = MachineStatus.IDLE;
    private int linkedMask;
    private boolean lastMovedThisTick;
    /** Stage 15: last player who placed or opened this controller (quest event attribution only). */
    @Nullable
    private UUID owner;

    // Client-side caches written by ContainerData sync packets.
    private int syncedStatus = MachineStatus.IDLE;
    private int syncedEnergy;
    private int syncedCapacity = ENERGY_CAPACITY;
    private int syncedLinkedMask;
    private int syncedModules;
    private int syncedBufferCount;
    private int syncedMoved;
    private final int[] syncedModes = new int[6];

    private final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            if (index >= DATA_MODE_BASE && index < DATA_MODE_BASE + 6) {
                int face = index - DATA_MODE_BASE;
                return AutomationControllerBlockEntity.this.isClientSide()
                        ? AutomationControllerBlockEntity.this.syncedModes[face]
                        : AutomationControllerBlockEntity.this.sideModes.get(FACES[face]).ordinal();
            }
            return switch (index) {
                case DATA_STATUS -> AutomationControllerBlockEntity.this.isClientSide()
                        ? AutomationControllerBlockEntity.this.syncedStatus
                        : AutomationControllerBlockEntity.this.status;
                case DATA_ENERGY -> AutomationControllerBlockEntity.this.isClientSide()
                        ? AutomationControllerBlockEntity.this.syncedEnergy
                        : AutomationControllerBlockEntity.this.energy.getEnergyStored();
                case DATA_CAPACITY -> AutomationControllerBlockEntity.this.isClientSide()
                        ? AutomationControllerBlockEntity.this.syncedCapacity
                        : AutomationControllerBlockEntity.this.energy.getMaxEnergyStored();
                case DATA_LINKED_MASK -> AutomationControllerBlockEntity.this.isClientSide()
                        ? AutomationControllerBlockEntity.this.syncedLinkedMask
                        : AutomationControllerBlockEntity.this.linkedMask;
                case DATA_MODULES -> AutomationControllerBlockEntity.this.isClientSide()
                        ? AutomationControllerBlockEntity.this.syncedModules
                        : AutomationControllerBlockEntity.this.moduleFlags();
                case DATA_BUFFER_COUNT -> AutomationControllerBlockEntity.this.isClientSide()
                        ? AutomationControllerBlockEntity.this.syncedBufferCount
                        : AutomationControllerBlockEntity.this.countBufferItems();
                case DATA_MOVED -> AutomationControllerBlockEntity.this.isClientSide()
                        ? AutomationControllerBlockEntity.this.syncedMoved
                        : (AutomationControllerBlockEntity.this.lastMovedThisTick ? 1 : 0);
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            if (index >= DATA_MODE_BASE && index < DATA_MODE_BASE + 6) {
                int face = index - DATA_MODE_BASE;
                AutomationControllerBlockEntity.this.syncedModes[face] = AutomationSideMode.fromOrdinal(value).ordinal();
                return;
            }
            switch (index) {
                case DATA_STATUS -> AutomationControllerBlockEntity.this.syncedStatus = value;
                case DATA_ENERGY -> AutomationControllerBlockEntity.this.syncedEnergy = value;
                case DATA_CAPACITY -> AutomationControllerBlockEntity.this.syncedCapacity = Math.max(1, value);
                case DATA_LINKED_MASK -> AutomationControllerBlockEntity.this.syncedLinkedMask = value;
                case DATA_MODULES -> AutomationControllerBlockEntity.this.syncedModules = value;
                case DATA_BUFFER_COUNT -> AutomationControllerBlockEntity.this.syncedBufferCount = Math.max(0, value);
                case DATA_MOVED -> AutomationControllerBlockEntity.this.syncedMoved = value == 0 ? 0 : 1;
                default -> {
                }
            }
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    private record FaceLink(Direction direction, AutomationSideMode mode,
            @Nullable IItemHandler items, @Nullable IEnergyStorage energy) {
    }

    public AutomationControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AUTOMATION_CONTROLLER.get(), pos, state);
        for (Direction direction : Direction.values()) {
            this.sideModes.put(direction, AutomationSideMode.DISABLED);
        }
        this.inventory = new ItemStackHandler(SLOT_COUNT) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return AutomationControllerBlockEntity.this.isItemValid(slot, stack);
            }

            @Override
            public int getSlotLimit(int slot) {
                return slot >= FILTER_START ? 1 : 64;
            }

            @Override
            protected void onContentsChanged(int slot) {
                AutomationControllerBlockEntity.this.setChanged();
            }
        };
        this.energy = new MachineEnergyStorage(ENERGY_CAPACITY, ENERGY_TRANSFER, this::setChanged);
        this.bufferHandler = new AutomationBufferItemHandler();
    }

    /** Maps a face direction to the stable 0..5 index used by ContainerData, filters and loop guard. */
    public static int faceIndex(Direction direction) {
        return switch (direction) {
            case NORTH -> 0;
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            case UP -> 4;
            case DOWN -> 5;
        };
    }

    public static Direction faceDirection(int index) {
        return FACES[Math.floorMod(index, FACES.length)];
    }

    private boolean isClientSide() {
        return this.level != null && this.level.isClientSide;
    }

    private boolean isItemValid(int slot, ItemStack stack) {
        if (slot >= BUFFER_START && slot < BUFFER_START + BUFFER_COUNT) {
            return true;
        }
        if (slot >= FILTER_START && slot < FILTER_START + FILTER_COUNT) {
            return true;
        }
        if (slot == SLOT_ROUTING_CHIP) {
            return stack.is(ModItems.ROUTING_CHIP.get());
        }
        if (slot == SLOT_FILTER_MODULE) {
            return stack.is(ModItems.ITEM_FILTER_MODULE.get());
        }
        if (slot == SLOT_ENERGY_RELAY) {
            return stack.is(ModItems.ENERGY_RELAY.get());
        }
        return false;
    }

    // ------------------------------------------------------------------ modules & face config
    public boolean hasRoutingChip() {
        return this.inventory.getStackInSlot(SLOT_ROUTING_CHIP).is(ModItems.ROUTING_CHIP.get());
    }

    public boolean hasFilterModule() {
        return this.inventory.getStackInSlot(SLOT_FILTER_MODULE).is(ModItems.ITEM_FILTER_MODULE.get());
    }

    public boolean hasEnergyRelay() {
        return this.inventory.getStackInSlot(SLOT_ENERGY_RELAY).is(ModItems.ENERGY_RELAY.get());
    }

    public int moduleFlags() {
        return (this.hasRoutingChip() ? MODULE_ROUTING_CHIP : 0)
                | (this.hasFilterModule() ? MODULE_FILTER : 0)
                | (this.hasEnergyRelay() ? MODULE_ENERGY_RELAY : 0);
    }

    public AutomationSideMode getSideMode(Direction direction) {
        return this.sideModes.getOrDefault(direction, AutomationSideMode.DISABLED);
    }

    public boolean setSideMode(Direction direction, AutomationSideMode mode) {
        if (direction == null || mode == null) {
            return false;
        }
        AutomationSideMode previous = this.sideModes.put(direction, mode);
        if (previous != mode) {
            this.loopGuard.clear();
            this.setChanged();
            return true;
        }
        return false;
    }

    public int getStatus() {
        return this.status;
    }

    public ItemStackHandler getRawInventory() {
        return this.inventory;
    }

    public IItemHandler getBufferHandler() {
        return this.bufferHandler;
    }

    public MachineEnergyStorage getEnergyStorage() {
        return this.energy;
    }

    public ContainerData getContainerData() {
        return this.dataAccess;
    }

    public int countBufferItems() {
        int total = 0;
        for (int slot = BUFFER_START; slot < BUFFER_START + BUFFER_COUNT; slot++) {
            total += this.inventory.getStackInSlot(slot).getCount();
        }
        return total;
    }

    public boolean isBufferFull() {
        for (int slot = BUFFER_START; slot < BUFFER_START + BUFFER_COUNT; slot++) {
            ItemStack stack = this.inventory.getStackInSlot(slot);
            if (stack.isEmpty()) {
                return false;
            }
            int limit = Math.min(stack.getMaxStackSize(), this.inventory.getSlotLimit(slot));
            if (stack.getCount() < limit) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ ticking
    public void serverTick(ServerLevel level) {
        long gameTime = level.getGameTime();
        boolean configValid = this.hasRoutingChip();
        boolean missingLink = false;
        int linked = 0;
        FaceLink[] links = new FaceLink[FACES.length];
        for (int i = 0; i < FACES.length; i++) {
            Direction direction = FACES[i];
            AutomationSideMode mode = this.sideModes.get(direction);
            IItemHandler items = null;
            IEnergyStorage fe = null;
            if (mode != AutomationSideMode.DISABLED) {
                BlockPos neighborPos = this.worldPosition.relative(direction);
                items = level.getCapability(Capabilities.ItemHandler.BLOCK, neighborPos, direction.getOpposite());
                fe = level.getCapability(Capabilities.EnergyStorage.BLOCK, neighborPos, direction.getOpposite());
                if (items == null) {
                    missingLink = true;
                } else {
                    linked |= (1 << i);
                }
            }
            links[i] = new FaceLink(direction, mode, items, fe);
        }

        boolean itemMoved = false;
        boolean energyMoved = false;
        int transferOps = 0;
        boolean relayInstalled = this.hasEnergyRelay();
        if (configValid && !missingLink) {
            ServerPlayer ownerPlayer = this.owner == null || level.getServer() == null
                    ? null : level.getServer().getPlayerList().getPlayer(this.owner);
            // Stage 17: attribute unattended machine output (tech-gated recipes, codex RP, quests)
            // to the controller owner without overriding an owner already recorded on the machine.
            if (ownerPlayer != null) {
                for (FaceLink link : links) {
                    if (link.mode() == AutomationSideMode.DISABLED) {
                        continue;
                    }
                    BlockEntity adjacent = level.getBlockEntity(this.worldPosition.relative(link.direction()));
                    if (adjacent instanceof AbstractMachineBlockEntity machine) {
                        machine.adoptOwnerIfAbsent(ownerPlayer);
                    }
                }
            }
            int budget = MAX_TRANSFERS_PER_TICK;
            for (FaceLink link : links) {
                if (!link.mode().pullsItems() || link.items() == null) {
                    continue;
                }
                while (budget > 0 && this.pullOnce(level, link, gameTime)) {
                    itemMoved = true;
                    transferOps++;
                    budget--;
                }
            }
            for (FaceLink link : links) {
                if (!link.mode().pushesItems() || link.items() == null) {
                    continue;
                }
                while (budget > 0 && this.pushOnce(level, link, gameTime)) {
                    itemMoved = true;
                    transferOps++;
                    budget--;
                }
            }
            if (relayInstalled) {
                for (FaceLink link : links) {
                    if (link.mode() != AutomationSideMode.DISABLED && this.relayEnergy(link)) {
                        energyMoved = true;
                        transferOps++;
                    }
                }
            }
            for (FaceLink link : links) {
                if (link.mode() != AutomationSideMode.DISABLED) {
                    this.tryAutoStart(level, link, ownerPlayer);
                }
            }
        }

        boolean anyOutputBlocked = false;
        boolean anyNoEnergy = false;
        boolean anyMissing = false;
        boolean anyWorking = false;
        boolean hasLinkedMachine = false;
        boolean hasIdleMachine = false;
        boolean hasEnergyPushTarget = false;
        for (FaceLink link : links) {
            if (link.mode() == AutomationSideMode.DISABLED) {
                continue;
            }
            if (link.mode().pushesItems() && link.energy() != null && link.energy().canReceive()) {
                hasEnergyPushTarget = true;
            }
            BlockEntity neighbor = level.getBlockEntity(this.worldPosition.relative(link.direction()));
            if (neighbor instanceof AbstractMachineBlockEntity machine) {
                hasLinkedMachine = true;
                int machineStatus = machine.getStatus();
                if (machineStatus == MachineStatus.IDLE) {
                    hasIdleMachine = true;
                }
                if (AutomationStatusLogic.isOutputBlockedStatus(machineStatus)) {
                    anyOutputBlocked = true;
                }
                if (AutomationStatusLogic.isNoEnergyStatus(machineStatus)) {
                    anyNoEnergy = true;
                }
                if (AutomationStatusLogic.isWorkingStatus(machineStatus)) {
                    anyWorking = true;
                }
                if (AutomationStatusLogic.isMissingMaterialStatus(machineStatus)) {
                    anyMissing = true;
                }
            }
        }

        int bufferCount = this.countBufferItems();
        boolean bufferFull = this.isBufferFull();
        boolean bufferStuck = bufferCount > 0 && !itemMoved;
        if (bufferStuck) {
            anyOutputBlocked = true;
        }
        if (relayInstalled && this.energy.getEnergyStored() <= 0 && hasEnergyPushTarget && !energyMoved) {
            anyNoEnergy = true;
        }
        if (hasLinkedMachine && hasIdleMachine && bufferCount == 0 && !itemMoved && !anyWorking
                && !anyOutputBlocked && !anyNoEnergy) {
            anyMissing = true;
        }

        boolean movedThisTick = itemMoved || energyMoved;
        int resolved = AutomationStatusLogic.resolve(configValid, missingLink, movedThisTick,
                anyWorking, bufferFull, anyOutputBlocked, anyNoEnergy, anyMissing);
        boolean changed = this.status != resolved || this.lastMovedThisTick != movedThisTick
                || this.linkedMask != linked;
        this.status = resolved;
        this.lastMovedThisTick = movedThisTick;
        this.linkedMask = linked;
        if (changed) {
            this.setChanged();
        }
        this.syncActiveAppearance(level, resolved == MachineStatus.WORKING);
    }

    private void syncActiveAppearance(ServerLevel level, boolean active) {
        BlockState state = this.getBlockState();
        if (state.hasProperty(AutomationControllerBlock.ACTIVE)
                && state.getValue(AutomationControllerBlock.ACTIVE) != active) {
            level.setBlock(this.worldPosition, state.setValue(AutomationControllerBlock.ACTIVE, active), Block.UPDATE_ALL);
        }
    }

    private void tryAutoStart(ServerLevel level, FaceLink link, @Nullable ServerPlayer ownerPlayer) {
        BlockEntity neighbor = level.getBlockEntity(this.worldPosition.relative(link.direction()));
        if (neighbor instanceof AbstractMachineBlockEntity machine) {
            machine.adoptOwnerIfAbsent(ownerPlayer);
        }
    }

    // ------------------------------------------------------------------ item transport
    private String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private boolean faceAllows(FaceLink link, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        boolean filterEnabled = this.hasFilterModule();
        int slot = FILTER_START + faceIndex(link.direction());
        ItemStack filter = this.inventory.getStackInSlot(slot);
        String filterId = filter.isEmpty() ? "" : this.itemId(filter);
        return AutomationFilter.allows(filterEnabled, filterId, this.itemId(stack));
    }

    private boolean pullOnce(ServerLevel level, FaceLink link, long gameTime) {
        IItemHandler source = link.items();
        if (source == null) {
            return false;
        }
        int fromSide = faceIndex(link.direction());
        for (int slot = 0; slot < source.getSlots(); slot++) {
            ItemStack simulated = source.extractItem(slot, 64, true);
            if (simulated.isEmpty() || !this.faceAllows(link, simulated)) {
                continue;
            }
            String id = this.itemId(simulated);
            if (this.loopGuard.isBlocked(id, fromSide, INTERNAL_SIDE, gameTime)) {
                continue;
            }
            int accepted = this.simulateBufferInsert(simulated);
            if (accepted <= 0) {
                continue;
            }
            ItemStack taken = source.extractItem(slot, accepted, false);
            if (taken.isEmpty()) {
                continue;
            }
            ItemStack leftover = this.insertBuffer(taken, false);
            int moved = taken.getCount() - leftover.getCount();
            if (!leftover.isEmpty()) {
                this.returnToSource(level, source, leftover);
            }
            if (moved > 0) {
                this.loopGuard.record(id, fromSide, INTERNAL_SIDE, gameTime);
                return true;
            }
        }
        return false;
    }

    private boolean pushOnce(ServerLevel level, FaceLink link, long gameTime) {
        IItemHandler target = link.items();
        if (target == null) {
            return false;
        }
        int toSide = faceIndex(link.direction());
        for (int slot = BUFFER_START; slot < BUFFER_START + BUFFER_COUNT; slot++) {
            ItemStack stack = this.inventory.getStackInSlot(slot);
            if (stack.isEmpty() || !this.faceAllows(link, stack)) {
                continue;
            }
            String id = this.itemId(stack);
            if (this.loopGuard.isBlocked(id, INTERNAL_SIDE, toSide, gameTime)) {
                continue;
            }
            int accepted = this.simulateInsertInto(target, stack);
            if (accepted <= 0) {
                continue;
            }
            ItemStack extracted = this.inventory.extractItem(slot, accepted, false);
            if (extracted.isEmpty()) {
                continue;
            }
            ItemStack leftover = this.insertIntoHandler(target, extracted, false);
            int moved = extracted.getCount() - leftover.getCount();
            if (!leftover.isEmpty()) {
                ItemStack returned = this.insertBuffer(leftover, false);
                if (!returned.isEmpty()) {
                    this.dropAtController(level, returned);
                }
            }
            if (moved > 0) {
                this.loopGuard.record(id, INTERNAL_SIDE, toSide, gameTime);
                return true;
            }
        }
        return false;
    }

    private int simulateBufferInsert(ItemStack stack) {
        ItemStack remainder = this.insertBuffer(stack, true);
        return AutomationStatusLogic.acceptedCount(stack.getCount(), remainder.getCount());
    }

    private ItemStack insertBuffer(ItemStack stack, boolean simulate) {
        ItemStack remainder = stack.copy();
        for (int slot = BUFFER_START; slot < BUFFER_START + BUFFER_COUNT && !remainder.isEmpty(); slot++) {
            remainder = this.inventory.insertItem(slot, remainder, simulate);
        }
        return remainder;
    }

    private int simulateInsertInto(IItemHandler target, ItemStack stack) {
        ItemStack remainder = this.insertIntoHandler(target, stack, true);
        return AutomationStatusLogic.acceptedCount(stack.getCount(), remainder.getCount());
    }

    private ItemStack insertIntoHandler(IItemHandler target, ItemStack stack, boolean simulate) {
        ItemStack remainder = stack.copy();
        for (int slot = 0; slot < target.getSlots() && !remainder.isEmpty(); slot++) {
            remainder = target.insertItem(slot, remainder, simulate);
        }
        return remainder;
    }

    private void returnToSource(ServerLevel level, IItemHandler source, ItemStack leftover) {
        ItemStack rest = this.insertIntoHandler(source, leftover, false);
        if (!rest.isEmpty()) {
            this.dropAtController(level, rest);
        }
    }

    private void dropAtController(ServerLevel level, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        Containers.dropItemStack(level, this.worldPosition.getX() + 0.5D, this.worldPosition.getY() + 1.0D,
                this.worldPosition.getZ() + 0.5D, stack.copy());
    }

    private boolean relayEnergy(FaceLink link) {
        IEnergyStorage neighbor = link.energy();
        if (neighbor == null) {
            return false;
        }
        if (link.mode().pullsItems()) {
            int available = neighbor.extractEnergy(ENERGY_TRANSFER, true);
            if (available <= 0) {
                return false;
            }
            int accepted = this.energy.receiveEnergy(available, true);
            int amount = Math.min(available, accepted);
            if (amount <= 0) {
                return false;
            }
            int extracted = neighbor.extractEnergy(amount, false);
            if (extracted <= 0) {
                return false;
            }
            int received = this.energy.receiveEnergy(extracted, false);
            if (received < extracted) {
                neighbor.receiveEnergy(extracted - received, false);
            }
            return received > 0;
        }
        if (link.mode().pushesItems()) {
            int available = this.energy.extractEnergy(ENERGY_TRANSFER, true);
            if (available <= 0) {
                return false;
            }
            int accepted = neighbor.receiveEnergy(available, true);
            int amount = Math.min(available, accepted);
            if (amount <= 0) {
                return false;
            }
            int extracted = this.energy.extractEnergy(amount, false);
            if (extracted <= 0) {
                return false;
            }
            int received = neighbor.receiveEnergy(extracted, false);
            if (received < extracted) {
                this.energy.receiveEnergy(extracted - received, false);
            }
            return received > 0;
        }
        return false;
    }

    // ------------------------------------------------------------------ menu provider
    @Override
    public Component getDisplayName() {
        return Component.translatable("container.genecore.automation_controller");
    }

    /** Records the last player who placed or opened this controller for Stage 15 event attribution. */
    public void setOwner(Player player) {
        if (player == null) {
            return;
        }
        UUID next = player.getUUID();
        if (!next.equals(this.owner)) {
            this.owner = next;
            this.setChanged();
        }
    }

    @Nullable
    public UUID owner() {
        return this.owner;
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            this.setOwner(serverPlayer);
        }
        return new com.genecore.automation.AutomationControllerMenu(ModMenus.AUTOMATION_CONTROLLER.get(), containerId,
                inventory, this.getBlockPos());
    }

    // ------------------------------------------------------------------ buffer capability view
    private final class AutomationBufferItemHandler implements IItemHandler {
        @Override
        public int getSlots() {
            return BUFFER_COUNT;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return AutomationControllerBlockEntity.this.inventory.getStackInSlot(this.map(slot));
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return AutomationControllerBlockEntity.this.inventory.insertItem(this.map(slot), stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return AutomationControllerBlockEntity.this.inventory.extractItem(this.map(slot), amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return AutomationControllerBlockEntity.this.inventory.getSlotLimit(this.map(slot));
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return AutomationControllerBlockEntity.this.inventory.isItemValid(this.map(slot), stack);
        }

        private int map(int slot) {
            return BUFFER_START + Math.floorMod(slot, BUFFER_COUNT);
        }
    }

    // ------------------------------------------------------------------ persistence
    public void dropAllContents(Level level, BlockPos pos) {
        for (int slot = 0; slot < this.inventory.getSlots(); slot++) {
            ItemStack stack = this.inventory.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, stack.copy());
                this.inventory.setStackInSlot(slot, ItemStack.EMPTY);
            }
        }
        this.loopGuard.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("inventory", this.inventory.serializeNBT(registries));
        tag.putInt("energy", this.energy.getEnergyStored());
        tag.putInt("status", this.status);
        int[] modes = new int[FACES.length];
        for (int i = 0; i < FACES.length; i++) {
            modes[i] = this.sideModes.get(FACES[i]).ordinal();
        }
        tag.putIntArray("side_modes", modes);
        if (this.owner != null) {
            tag.putUUID("owner", this.owner);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("inventory")) {
            this.inventory.deserializeNBT(registries, tag.getCompound("inventory"));
        }
        this.energy.setEnergy(tag.getInt("energy"));
        this.status = Math.max(0, tag.getInt("status"));
        this.owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        int[] modes = tag.getIntArray("side_modes");
        for (int i = 0; i < FACES.length; i++) {
            int ordinal = i < modes.length ? modes[i] : AutomationSideMode.DISABLED.ordinal();
            this.sideModes.put(FACES[i], AutomationSideMode.fromOrdinal(ordinal));
            this.syncedModes[i] = AutomationSideMode.fromOrdinal(ordinal).ordinal();
        }
        this.loopGuard.clear();
        this.linkedMask = 0;
        this.lastMovedThisTick = false;
        this.syncedStatus = this.status;
        this.syncedEnergy = this.energy.getEnergyStored();
        this.syncedCapacity = this.energy.getMaxEnergyStored();
        this.syncedModules = this.moduleFlags();
        this.syncedBufferCount = this.countBufferItems();
        this.syncedMoved = 0;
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
