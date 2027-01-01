package com.genecore.machine;

import com.genecore.energy.EnergyBalanceMath;
import com.genecore.energy.MachineEnergyRegistry;
import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModMenus;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Bio generator: burns biological matter to produce FE and pushes it into adjacent blocks. */
public class BioGeneratorBlockEntity extends AbstractMachineBlockEntity {
    private static final int PUSH_PER_TICK = 200;

    private int burnTime;
    private int burnTotal;

    public BioGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BIO_GENERATOR.get(), pos, state, MachineLayout.BIO_GENERATOR);
    }

    @Override
    protected void tickServer(ServerLevel level) {
        if (this.burnTime > 0) {
            // Stage 18: do not waste active burn ticks while the internal buffer is full and no
            // adjacent consumer accepts FE. Push first; only pause if storage still has no space.
            if (this.energy.getEnergyStored() >= this.energy.getMaxEnergyStored()) {
                this.pushEnergy(level);
                if (this.energy.getEnergyStored() >= this.energy.getMaxEnergyStored()) {
                    this.progress = this.burnTime;
                    this.maxProgress = Math.max(1, this.burnTotal);
                    this.status = MachineStatus.IDLE;
                    this.setChanged();
                    return;
                }
            }
            this.burnTime--;
            this.energy.receiveEnergy(EnergyBalanceMath.generatorFePerTick(MachineEnergyRegistry.BIO_GENERATOR,
                    BioFuel.BASE_FE_PER_TICK, this.energySettings()), false);
            this.progress = this.burnTime;
            this.maxProgress = Math.max(1, this.burnTotal);
            this.status = MachineStatus.WORKING;
            this.pushEnergy(level);
            this.setChanged();
            return;
        }
        ItemStack fuel = this.inventory.getStackInSlot(0);
        boolean hasSpace = this.energy.getEnergyStored() < this.energy.getMaxEnergyStored();
        if (!fuel.isEmpty() && hasSpace) {
            int baseBurn = BioFuel.burnTime(fuel);
            if (baseBurn > 0) {
                int burn = EnergyBalanceMath.generatorBurnTicks(MachineEnergyRegistry.BIO_GENERATOR,
                        baseBurn, this.energySettings());
                this.inventory.extractItem(0, 1, false);
                this.burnTime = burn;
                this.burnTotal = burn;
                this.progress = burn;
                this.maxProgress = burn;
                this.status = MachineStatus.WORKING;
                this.setChanged();
                return;
            }
        }
        this.progress = 0;
        this.maxProgress = 1;
        this.status = fuel.isEmpty() || !hasSpace ? MachineStatus.IDLE : MachineStatus.NO_RECIPE;
        this.pushEnergy(level);
    }

    /** Pushes buffered FE into every adjacent block that exposes an energy receiver capability. */
    private void pushEnergy(ServerLevel level) {
        if (this.energy.getEnergyStored() <= 0) {
            return;
        }
        BlockPos pos = this.getBlockPos();
        for (Direction direction : Direction.values()) {
            if (this.energy.getEnergyStored() <= 0) {
                break;
            }
            IEnergyStorage target = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos.relative(direction), direction.getOpposite());
            if (target == null || !target.canReceive()) {
                continue;
            }
            int toSend = Math.min(PUSH_PER_TICK, this.energy.getEnergyStored());
            int accepted = target.receiveEnergy(toSend, false);
            if (accepted > 0) {
                this.energy.extractEnergy(accepted, false);
            }
        }
    }

    @Override
    protected boolean isItemValid(int slot, ItemStack stack) {
        return slot == 0 && BioFuel.burnTime(stack) > 0;
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(ModMenus.BIO_GENERATOR.get(), containerId, inventory, this.getBlockPos(), this.layout);
    }
}
