package com.genecore.machine;

import net.minecraft.core.BlockPos;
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
 * Generic machine menu driven by a {@link MachineLayout}. Works for every machine: machine slots
 * first (in layout order), then the 27 player inventory slots and the 9 hotbar slots.
 */
public class MachineMenu extends AbstractContainerMenu {
    private final MachineLayout layout;
    private final BlockPos pos;
    private final ContainerData data;

    public MachineMenu(MenuType<MachineMenu> type, int containerId, Inventory playerInventory, BlockPos pos, MachineLayout layout) {
        super(type, containerId);
        this.layout = layout;
        this.pos = pos;
        BlockEntity be = playerInventory.player.level().getBlockEntity(pos);
        IItemHandler handler;
        ContainerData containerData;
        if (be instanceof AbstractMachineBlockEntity machine) {
            handler = machine.getRawInventory();
            containerData = machine.getContainerData();
            machine.onMenuOpened(playerInventory.player);
        } else {
            handler = new ItemStackHandler(layout.slotCount());
            containerData = new SimpleContainerData(AbstractMachineBlockEntity.DATA_COUNT);
        }
        this.data = containerData;
        for (int i = 0; i < layout.slotCount(); i++) {
            this.addSlot(new SlotItemHandler(handler, i, layout.slotX(i), layout.slotY(i)));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 142));
        }
        this.addDataSlots(containerData);
    }

    public MachineLayout getLayout() {
        return this.layout;
    }

    public BlockPos getPos() {
        return this.pos;
    }

    public int getProgressValue() {
        return this.data.get(AbstractMachineBlockEntity.DATA_PROGRESS);
    }

    public int getMaxProgressValue() {
        return Math.max(1, this.data.get(AbstractMachineBlockEntity.DATA_MAX_PROGRESS));
    }

    public int getEnergyStored() {
        return this.data.get(AbstractMachineBlockEntity.DATA_ENERGY);
    }

    public int getEnergyCapacity() {
        return Math.max(1, this.data.get(AbstractMachineBlockEntity.DATA_CAPACITY));
    }

    public int getStatus() {
        return this.data.get(AbstractMachineBlockEntity.DATA_STATUS);
    }

    /** Reads an extra synchronized ContainerData index used by Stage 21 RNA/protein devices. */
    public int getData(int index) {
        return index >= 0 && index < this.data.getCount() ? this.data.get(index) : 0;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int machineSlots = this.layout.slotCount();
        if (index < machineSlots) {
            if (!this.moveItemStackTo(stack, machineSlots, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(stack, 0, machineSlots, false)) {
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
        return player.level().getBlockEntity(this.pos) instanceof AbstractMachineBlockEntity
                && player.distanceToSqr(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5) <= 64.0;
    }
}
