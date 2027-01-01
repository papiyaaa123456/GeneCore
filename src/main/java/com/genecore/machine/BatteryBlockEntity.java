package com.genecore.machine;

import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModBlocks;
import com.genecore.registry.ModMenus;
import com.genecore.items.BatteryBlockItem;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Energy cell battery block: stores FE (1,000,000 capacity, 2,048 FE/t transfer) and pushes
 * stored energy into adjacent machines. Its GUI progress bar doubles as a charge gauge.
 */
public class BatteryBlockEntity extends AbstractMachineBlockEntity {
    public static final int CAPACITY = 1_000_000;
    public static final int MAX_TRANSFER = 2_048;
    private static final int GAUGE_SCALE = 1_000;

    public BatteryBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BATTERY.get(), pos, state, MachineLayout.BATTERY, MAX_TRANSFER);
    }

    /** Restores or transfers a charge (used when the block is placed from a charged item). */
    public void setStoredEnergy(int energy) {
        this.energy.setEnergy(energy);
        this.maxProgress = GAUGE_SCALE;
        this.progress = (int) Math.round(GAUGE_SCALE
                * (this.energy.getEnergyStored() / (double) this.energy.getMaxEnergyStored()));
        this.setChanged();
    }

    public int getStoredEnergy() {
        return this.energy.getEnergyStored();
    }

    @Override
    public void saveToItem(ItemStack stack, HolderLookup.Provider registries) {
        super.saveToItem(stack, registries);
        BatteryBlockItem.setEnergy(stack, this.energy.getEnergyStored());
    }

    @Override
    protected void tickServer(ServerLevel level) {
        int stored = this.energy.getEnergyStored();
        this.maxProgress = GAUGE_SCALE;
        this.progress = (int) Math.round(GAUGE_SCALE * (stored / (double) this.energy.getMaxEnergyStored()));
        this.status = MachineStatus.IDLE;
        if (stored <= 0) {
            return;
        }
        int budget = MAX_TRANSFER;
        BlockPos pos = this.getBlockPos();
        for (Direction direction : Direction.values()) {
            if (budget <= 0 || this.energy.getEnergyStored() <= 0) {
                break;
            }
            BlockPos neighborPos = pos.relative(direction);
            // Skip generators and other batteries: the generator pushes into this battery, and
            // battery-to-battery hopping would only waste ticks.
            if (level.getBlockState(neighborPos).is(ModBlocks.BIO_GENERATOR.get())
                    || level.getBlockState(neighborPos).is(ModBlocks.BATTERY.get())) {
                continue;
            }
            IEnergyStorage target = level.getCapability(Capabilities.EnergyStorage.BLOCK, neighborPos,
                    direction.getOpposite());
            if (target == null || !target.canReceive()) {
                continue;
            }
            int toSend = Math.min(budget, this.energy.getEnergyStored());
            int accepted = target.receiveEnergy(toSend, false);
            if (accepted > 0) {
                this.energy.extractEnergy(accepted, false);
                budget -= accepted;
            }
        }
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        return false;
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(ModMenus.BATTERY.get(), containerId, inventory, this.getBlockPos(), this.layout);
    }
}
