package com.genecore.extension;

import com.genecore.api.MachineSpec;
import com.genecore.api.ProcessingRecipeSpec;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class MachineSimulator {
    private MachineSimulator() {
    }

    public static boolean start(MachineState state, ProcessingRecipeSpec recipe) {
        if (state == null || recipe == null || state.activeRecipe != null) {
            return false;
        }
        if (!recipe.machineId().equals(state.spec.id())) {
            return false;
        }
        if (!state.hasInputs(recipe)) {
            return false;
        }
        state.consumeInputs(recipe);
        state.activeRecipe = recipe;
        state.progressTicks = 0;
        return true;
    }

    public static TickResult tick(MachineState state) {
        return state == null ? TickResult.IDLE : state.tick();
    }

    public static boolean runCycle(MachineState state, ProcessingRecipeSpec recipe, int maxTicks) {
        boolean wasActive;
        if (state == null || recipe == null) {
            return false;
        }
        boolean bl = wasActive = state.activeRecipe != null;
        if (!wasActive && !MachineSimulator.start(state, recipe)) {
            return false;
        }
        for (int i = 0; i < Math.max(1, maxTicks); ++i) {
            TickResult result = MachineSimulator.tick(state);
            if (result == TickResult.COMPLETED) {
                return true;
            }
            if (result != TickResult.IDLE) continue;
            return false;
        }
        return false;
    }

    public static final class MachineState {
        private final MachineSpec spec;
        private final Map<String, Integer> inputs = new LinkedHashMap<String, Integer>();
        private final Map<String, Integer> outputs = new LinkedHashMap<String, Integer>();
        private int energyStored;
        private int progressTicks;
        private int completedCycles;
        private ProcessingRecipeSpec activeRecipe;

        public MachineState(MachineSpec spec) {
            this.spec = spec;
        }

        public MachineSpec spec() {
            return this.spec;
        }

        public int energyStored() {
            return this.energyStored;
        }

        public int progressTicks() {
            return this.progressTicks;
        }

        public int completedCycles() {
            return this.completedCycles;
        }

        public String activeRecipeId() {
            return this.activeRecipe == null ? "" : this.activeRecipe.id();
        }

        public Map<String, Integer> inputs() {
            return Collections.unmodifiableMap(this.inputs);
        }

        public Map<String, Integer> outputs() {
            return Collections.unmodifiableMap(this.outputs);
        }

        public int receiveEnergy(int amount) {
            if (amount <= 0) {
                return 0;
            }
            int accepted = Math.min(amount, Math.min(this.spec.maxReceivePerTick(), this.spec.energyCapacity() - this.energyStored));
            this.energyStored += Math.max(0, accepted);
            return Math.max(0, accepted);
        }

        public void insertInput(String itemId, int count) {
            if (itemId != null && !itemId.isBlank() && count > 0) {
                this.inputs.merge(itemId, count, Integer::sum);
            }
        }

        public boolean hasInputs(ProcessingRecipeSpec recipe) {
            for (Map.Entry<String, Integer> entry : recipe.inputs().entrySet()) {
                if (this.inputs.getOrDefault(entry.getKey(), 0) >= entry.getValue()) continue;
                return false;
            }
            return true;
        }

        private void consumeInputs(ProcessingRecipeSpec recipe) {
            for (Map.Entry<String, Integer> entry : recipe.inputs().entrySet()) {
                this.inputs.computeIfPresent(entry.getKey(), (key, value) -> value - (Integer)entry.getValue() <= 0 ? null : Integer.valueOf(value - (Integer)entry.getValue()));
            }
        }

        private void produceOutputs(ProcessingRecipeSpec recipe) {
            for (Map.Entry<String, Integer> entry : recipe.outputs().entrySet()) {
                this.outputs.merge(entry.getKey(), entry.getValue(), Integer::sum);
            }
        }

        private int perTickCost() {
            if (this.activeRecipe == null || this.activeRecipe.energyTotal() <= 0) {
                return 0;
            }
            int duration = Math.max(1, this.activeRecipe.durationTicks());
            return Math.max(1, (int)Math.ceil((double)this.activeRecipe.energyTotal() / (double)duration));
        }

        TickResult tick() {
            if (this.activeRecipe == null) {
                return TickResult.IDLE;
            }
            int cost = this.perTickCost();
            if (this.energyStored < cost) {
                return TickResult.PAUSED_NO_ENERGY;
            }
            this.energyStored -= cost;
            ++this.progressTicks;
            if (this.progressTicks >= this.activeRecipe.durationTicks()) {
                this.produceOutputs(this.activeRecipe);
                ++this.completedCycles;
                this.activeRecipe = null;
                this.progressTicks = 0;
                return TickResult.COMPLETED;
            }
            return TickResult.PROGRESSING;
        }
    }

    public static enum TickResult {
        IDLE,
        PAUSED_NO_ENERGY,
        PROGRESSING,
        COMPLETED;

    }
}

