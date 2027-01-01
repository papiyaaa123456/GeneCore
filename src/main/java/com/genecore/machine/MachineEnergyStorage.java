package com.genecore.machine;

import net.neoforged.neoforge.energy.EnergyStorage;

/** Energy storage for machines that notifies the block entity whenever energy changes. */
public class MachineEnergyStorage extends EnergyStorage {
    private final Runnable onChange;

    public MachineEnergyStorage(int capacity, int transfer, Runnable onChange) {
        this(capacity, transfer, transfer, onChange);
    }

    public MachineEnergyStorage(int capacity, int maxReceive, int maxExtract, Runnable onChange) {
        super(capacity, maxReceive, maxExtract, 0);
        this.onChange = onChange;
    }

    public void setEnergy(int energy) {
        this.energy = Math.max(0, Math.min(this.capacity, energy));
    }

    @Override
    public int receiveEnergy(int toReceive, boolean simulate) {
        int received = super.receiveEnergy(toReceive, simulate);
        if (received > 0 && !simulate) {
            this.onChange.run();
        }
        return received;
    }

    @Override
    public int extractEnergy(int toExtract, boolean simulate) {
        int extracted = super.extractEnergy(toExtract, simulate);
        if (extracted > 0 && !simulate) {
            this.onChange.run();
        }
        return extracted;
    }
}
