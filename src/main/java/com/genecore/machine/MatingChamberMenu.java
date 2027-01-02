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

/** Stage 20 Automated Mating Chamber menu: food, offspring output, individual input/output slots. */
public class MatingChamberMenu extends AbstractContainerMenu {
    public static final int TEXTURE_WIDTH = 176;
    public static final int TEXTURE_HEIGHT = 166;
    public static final int FOOD_X = 12;
    public static final int FOOD_Y = 22;
    public static final int OUTPUT_X = 146;
    public static final int OUTPUT_Y = 64;
    public static final int ANIMAL_INPUT_X = 12;
    public static final int ANIMAL_INPUT_Y = 44;
    public static final int ANIMAL_OUTPUT_X = 34;
    public static final int ANIMAL_OUTPUT_Y = 44;
    public static final int PLAYER_INV_Y = 84;
    public static final int HOTBAR_Y = 142;

    private final BlockPos pos;
    private final ContainerData data;

    public MatingChamberMenu(MenuType<MatingChamberMenu> type, int containerId, Inventory playerInventory, BlockPos pos) {
        super(type, containerId);
        this.pos = pos;
        BlockEntity be = playerInventory.player.level().getBlockEntity(pos);
        IItemHandler handler;
        ContainerData containerData;
        if (be instanceof MatingChamberBlockEntity chamber) {
            handler = chamber.getRawInventory();
            containerData = chamber.getContainerData();
        } else {
            handler = new ItemStackHandler(MatingChamberBlockEntity.SLOT_COUNT);
            containerData = new SimpleContainerData(MatingChamberBlockEntity.DATA_COUNT);
        }
        this.data = containerData;
        this.addSlot(new SlotItemHandler(handler, MatingChamberBlockEntity.SLOT_FOOD, FOOD_X, FOOD_Y));
        this.addSlot(new SlotItemHandler(handler, MatingChamberBlockEntity.SLOT_OUTPUT, OUTPUT_X, OUTPUT_Y));
        this.addSlot(new SlotItemHandler(handler, MatingChamberBlockEntity.SLOT_ANIMAL_INPUT, ANIMAL_INPUT_X, ANIMAL_INPUT_Y));
        this.addSlot(new SlotItemHandler(handler, MatingChamberBlockEntity.SLOT_ANIMAL_OUTPUT, ANIMAL_OUTPUT_X, ANIMAL_OUTPUT_Y));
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

    public int getBreedingStatus() { return this.data(MatingChamberBlockEntity.DATA_STATUS); }
    public int getProgress() { return this.data(MatingChamberBlockEntity.DATA_PROGRESS); }
    public int getMaxProgress() { return Math.max(1, this.data(MatingChamberBlockEntity.DATA_MAX_PROGRESS)); }
    public int getFoodUnits() { return this.data(MatingChamberBlockEntity.DATA_FOOD); }
    public int getCooldownA() { return this.data(MatingChamberBlockEntity.DATA_COOLDOWN_A); }
    public int getCooldownB() { return this.data(MatingChamberBlockEntity.DATA_COOLDOWN_B); }
    public boolean hasParentA() { return this.data(MatingChamberBlockEntity.DATA_HAS_A) > 0; }
    public boolean hasParentB() { return this.data(MatingChamberBlockEntity.DATA_HAS_B) > 0; }
    public int getOffspringCount() { return this.data(MatingChamberBlockEntity.DATA_OFFSPRING); }
    public int getParentAGenes() { return this.data(MatingChamberBlockEntity.DATA_A_GENES); }
    public int getParentBGenes() { return this.data(MatingChamberBlockEntity.DATA_B_GENES); }
    public int getParentAMutations() { return this.data(MatingChamberBlockEntity.DATA_A_MUTATIONS); }
    public int getParentBMutations() { return this.data(MatingChamberBlockEntity.DATA_B_MUTATIONS); }
    public int getParentAType() { return this.data(MatingChamberBlockEntity.DATA_A_TYPE); }
    public int getParentAStage() { return this.data(MatingChamberBlockEntity.DATA_A_STAGE); }
    public int getParentBType() { return this.data(MatingChamberBlockEntity.DATA_B_TYPE); }
    public int getParentBStage() { return this.data(MatingChamberBlockEntity.DATA_B_STAGE); }
    public int getCycles() { return this.data(MatingChamberBlockEntity.DATA_CYCLES); }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int machineSlots = MatingChamberBlockEntity.SLOT_COUNT;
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
        return player.level().getBlockEntity(this.pos) instanceof MatingChamberBlockEntity
                && player.distanceToSqr(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5) <= 64.0;
    }
}
