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

/** Stage 20 Mutagen Chamber menu: target, mutagen, individual input/output slots and data. */
public class MutagenChamberMenu extends AbstractContainerMenu {
    public static final int TEXTURE_WIDTH = 176;
    public static final int TEXTURE_HEIGHT = 166;
    public static final int TARGET_X = 8;
    public static final int TARGET_Y = 28;
    public static final int MUTAGEN_X = 32;
    public static final int MUTAGEN_Y = 28;
    public static final int ANIMAL_INPUT_X = 56;
    public static final int ANIMAL_INPUT_Y = 28;
    public static final int ANIMAL_OUTPUT_X = 80;
    public static final int ANIMAL_OUTPUT_Y = 28;
    public static final int PLAYER_INV_Y = 84;
    public static final int HOTBAR_Y = 142;

    private final BlockPos pos;
    private final ContainerData data;

    public MutagenChamberMenu(MenuType<MutagenChamberMenu> type, int containerId, Inventory playerInventory, BlockPos pos) {
        super(type, containerId);
        this.pos = pos;
        BlockEntity be = playerInventory.player.level().getBlockEntity(pos);
        IItemHandler handler;
        ContainerData containerData;
        if (be instanceof MutagenChamberBlockEntity chamber) {
            handler = chamber.getRawInventory();
            containerData = chamber.getContainerData();
        } else {
            handler = new ItemStackHandler(MutagenChamberBlockEntity.SLOT_COUNT);
            containerData = new SimpleContainerData(MutagenChamberBlockEntity.DATA_COUNT);
        }
        this.data = containerData;
        this.addSlot(new SlotItemHandler(handler, MutagenChamberBlockEntity.SLOT_TARGET, TARGET_X, TARGET_Y));
        this.addSlot(new SlotItemHandler(handler, MutagenChamberBlockEntity.SLOT_MUTAGEN, MUTAGEN_X, MUTAGEN_Y));
        this.addSlot(new SlotItemHandler(handler, MutagenChamberBlockEntity.SLOT_ANIMAL_INPUT, ANIMAL_INPUT_X, ANIMAL_INPUT_Y));
        this.addSlot(new SlotItemHandler(handler, MutagenChamberBlockEntity.SLOT_ANIMAL_OUTPUT, ANIMAL_OUTPUT_X, ANIMAL_OUTPUT_Y));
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

    private int data(int index) {
        return this.data.get(index);
    }

    public int getStatus() { return this.data(MutagenChamberBlockEntity.DATA_STATUS); }
    public int getProgress() { return this.data(MutagenChamberBlockEntity.DATA_PROGRESS); }
    public int getMaxProgress() { return Math.max(1, this.data(MutagenChamberBlockEntity.DATA_MAX_PROGRESS)); }
    public int getEnergyStored() { return this.data(MutagenChamberBlockEntity.DATA_ENERGY); }
    public int getEnergyCapacity() { return Math.max(1, this.data(MutagenChamberBlockEntity.DATA_CAPACITY)); }
    public int getPhase() { return this.data(MutagenChamberBlockEntity.DATA_PHASE); }
    public int getMode() { return this.data(MutagenChamberBlockEntity.DATA_MODE); }
    public int getTargetType() { return this.data(MutagenChamberBlockEntity.DATA_TARGET_TYPE); }
    public int getCycles() { return this.data(MutagenChamberBlockEntity.DATA_CYCLES); }
    public int getMutations() { return this.data(MutagenChamberBlockEntity.DATA_MUTATIONS); }
    public int getActiveRemaining() { return this.data(MutagenChamberBlockEntity.DATA_ACTIVE_REMAINING); }
    public int getHistoryCount() { return this.data(MutagenChamberBlockEntity.DATA_HISTORY); }
    public boolean hasLiveTarget() { return this.data(MutagenChamberBlockEntity.DATA_HAS_LIVE) > 0; }
    public boolean lastMutated() { return this.data(MutagenChamberBlockEntity.DATA_LAST_MUTATED) > 0; }
    public int getLiveType() { return this.data(MutagenChamberBlockEntity.DATA_LIVE_TYPE); }
    public int getLiveStage() { return this.data(MutagenChamberBlockEntity.DATA_LIVE_STAGE); }
    public int getLiveGenes() { return this.data(MutagenChamberBlockEntity.DATA_LIVE_GENES); }
    public int getLiveMutations() { return this.data(MutagenChamberBlockEntity.DATA_LIVE_MUTATIONS); }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int machineSlots = MutagenChamberBlockEntity.SLOT_COUNT;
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
        return player.level().getBlockEntity(this.pos) instanceof MutagenChamberBlockEntity
                && player.distanceToSqr(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5) <= 64.0;
    }
}
