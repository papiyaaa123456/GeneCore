package com.genecore.machine;

import java.util.function.IntPredicate;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Automation-facing view of a machine inventory: hoppers may only insert into input/fuel slots
 * and extract from output slots by default. Machines with non-consumed inputs (analyzer/scanner)
 * can supply a dynamic extract predicate so a finished sample can leave after its cycle completes.
 * The GUI uses the raw handler instead.
 */
public class AutomationItemHandler implements IItemHandler {
    private final IItemHandler inner;
    private final int[] roles;
    private final IntPredicate extractable;

    public AutomationItemHandler(IItemHandler inner, int[] roles) {
        this(inner, roles, slot -> roles[slot] == MachineLayout.ROLE_OUTPUT);
    }

    public AutomationItemHandler(IItemHandler inner, int[] roles, IntPredicate extractable) {
        this.inner = inner;
        this.roles = roles;
        this.extractable = extractable;
    }

    @Override
    public int getSlots() {
        return this.inner.getSlots();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return this.inner.getStackInSlot(slot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (this.roles[slot] == MachineLayout.ROLE_OUTPUT) {
            return stack;
        }
        return this.inner.insertItem(slot, stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot < 0 || slot >= this.roles.length || !this.extractable.test(slot)) {
            return ItemStack.EMPTY;
        }
        return this.inner.extractItem(slot, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return this.inner.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return this.roles[slot] != MachineLayout.ROLE_OUTPUT && this.inner.isItemValid(slot, stack);
    }
}
