package com.genecore.automation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * Menu for the Stage 9 Automation Controller. Uses the 176x166 controller texture for the main
 * panel and extends below it with the standard player inventory (same pattern as the Gene Editor
 * and Embryo Incubator menus). Slots: 9 routing buffer + 6 per-face filter slots + 3 module slots.
 */
public class AutomationControllerMenu extends AbstractContainerMenu {
    public static final int TEXTURE_WIDTH = 176;
    public static final int TEXTURE_HEIGHT = 166;
    public static final int PLAYER_INV_Y = 180;
    public static final int HOTBAR_Y = 238;
    public static final int EXTRA_HEIGHT = 260;

    public static final int BUFFER_X = 120;
    public static final int BUFFER_Y = 58;
    public static final int FILTER_X = 8;
    public static final int FILTER_Y = 124;
    public static final int MODULE_X = 120;
    public static final int MODULE_Y = 34;

    private final BlockPos pos;
    private final ContainerData data;

    public AutomationControllerMenu(MenuType<AutomationControllerMenu> type, int containerId, Inventory playerInventory, BlockPos pos) {
        super(type, containerId);
        this.pos = pos;
        BlockEntity be = playerInventory.player.level().getBlockEntity(pos);
        IItemHandler handler;
        ContainerData containerData;
        if (be instanceof AutomationControllerBlockEntity controller) {
            handler = controller.getRawInventory();
            containerData = controller.getContainerData();
        } else {
            handler = new ItemStackHandler(AutomationControllerBlockEntity.SLOT_COUNT);
            containerData = new SimpleContainerData(AutomationControllerBlockEntity.DATA_COUNT);
        }
        this.data = containerData;

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int index = AutomationControllerBlockEntity.BUFFER_START + row * 3 + col;
                this.addSlot(new SlotItemHandler(handler, index, BUFFER_X + col * 18, BUFFER_Y + row * 18));
            }
        }
        for (int col = 0; col < AutomationControllerBlockEntity.FILTER_COUNT; col++) {
            int index = AutomationControllerBlockEntity.FILTER_START + col;
            this.addSlot(new SlotItemHandler(handler, index, FILTER_X + col * 18, FILTER_Y));
        }
        for (int i = 0; i < 3; i++) {
            int index = AutomationControllerBlockEntity.SLOT_ROUTING_CHIP + i;
            this.addSlot(new SlotItemHandler(handler, index, MODULE_X + i * 18, MODULE_Y));
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, PLAYER_INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, HOTBAR_Y));
        }
        this.addDataSlots(containerData);
    }

    public BlockPos getPos() {
        return this.pos;
    }

    public int getStatus() {
        return this.data.get(AutomationControllerBlockEntity.DATA_STATUS);
    }

    public int getEnergyStored() {
        return this.data.get(AutomationControllerBlockEntity.DATA_ENERGY);
    }

    public int getEnergyCapacity() {
        return Math.max(1, this.data.get(AutomationControllerBlockEntity.DATA_CAPACITY));
    }

    public boolean isLinked(Direction direction) {
        int bit = 1 << AutomationControllerBlockEntity.faceIndex(direction);
        return (this.data.get(AutomationControllerBlockEntity.DATA_LINKED_MASK) & bit) != 0;
    }

    public AutomationSideMode getSideMode(Direction direction) {
        int index = AutomationControllerBlockEntity.DATA_MODE_BASE + AutomationControllerBlockEntity.faceIndex(direction);
        return AutomationSideMode.fromOrdinal(this.data.get(index));
    }

    public boolean hasRoutingChip() {
        return (this.data.get(AutomationControllerBlockEntity.DATA_MODULES)
                & AutomationControllerBlockEntity.MODULE_ROUTING_CHIP) != 0;
    }

    public boolean hasFilterModule() {
        return (this.data.get(AutomationControllerBlockEntity.DATA_MODULES)
                & AutomationControllerBlockEntity.MODULE_FILTER) != 0;
    }

    public boolean hasEnergyRelay() {
        return (this.data.get(AutomationControllerBlockEntity.DATA_MODULES)
                & AutomationControllerBlockEntity.MODULE_ENERGY_RELAY) != 0;
    }

    public int getBufferItemCount() {
        return this.data.get(AutomationControllerBlockEntity.DATA_BUFFER_COUNT);
    }

    public boolean hasMoved() {
        return this.data.get(AutomationControllerBlockEntity.DATA_MOVED) != 0;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int machineSlots = AutomationControllerBlockEntity.SLOT_COUNT;
        if (index < machineSlots) {
            if (!this.moveItemStackTo(stack, machineSlots, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(stack, AutomationControllerBlockEntity.BUFFER_START,
                AutomationControllerBlockEntity.BUFFER_START + AutomationControllerBlockEntity.BUFFER_COUNT, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.level().getBlockEntity(this.pos) instanceof AutomationControllerBlockEntity
                && player.distanceToSqr(this.pos.getX() + 0.5, this.pos.getY() + 0.5,
                        this.pos.getZ() + 0.5) <= 64.0;
    }
}
