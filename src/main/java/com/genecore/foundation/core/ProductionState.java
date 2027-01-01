package com.genecore.foundation.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Per-individual production state (event-driven settlement, no per-tick metabolism simulation).
 *
 * @param lastSettleGameTime game time of the last completed settlement; {@link #NEVER} (-1) means
 *                           "not started yet, start counting from the first settlement call"
 * @param completedCycles    total completed production cycles since hosting
 * @param storedOutputs      bounded output buffer waiting to be extracted (merged per item)
 */
public record ProductionState(long lastSettleGameTime, int completedCycles, List<ItemAmount> storedOutputs) {
    /** Sentinel: production has never been settled; the first settlement anchors the clock. */
    public static final long NEVER = -1L;
    /** Hard cap of distinct item entries kept in the output buffer (bounded, never unbounded). */
    public static final int MAX_OUTPUT_ENTRIES = 16;
    /** Hard cap per stored item stack so an unvisited chamber cannot accumulate unbounded items. */
    public static final int MAX_COUNT_PER_ITEM = 64;

    public static final ProductionState INITIAL = new ProductionState(NEVER, 0, List.of());

    public static final Codec<ProductionState> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.LONG.optionalFieldOf("last_settle", NEVER).forGetter(ProductionState::lastSettleGameTime),
            Codec.INT.optionalFieldOf("completed_cycles", 0).forGetter(ProductionState::completedCycles),
            ItemAmount.CODEC.listOf().optionalFieldOf("stored_outputs", List.of())
                    .forGetter(ProductionState::storedOutputs)
    ).apply(inst, ProductionState::new));

    public ProductionState {
        completedCycles = Math.max(0, completedCycles);
        List<ItemAmount> safe = new ArrayList<>();
        if (storedOutputs != null) {
            for (ItemAmount amount : storedOutputs) {
                if (amount != null && !amount.isEmpty() && safe.size() < MAX_OUTPUT_ENTRIES) {
                    safe.add(new ItemAmount(amount.itemId(), Math.min(amount.count(), MAX_COUNT_PER_ITEM)));
                }
            }
        }
        storedOutputs = List.copyOf(safe);
    }

    public boolean started() {
        return this.lastSettleGameTime != NEVER;
    }

    public ProductionState withLastSettle(long gameTime) {
        return new ProductionState(Math.max(NEVER, gameTime), this.completedCycles, this.storedOutputs);
    }

    public ProductionState withCycleProgress(long newLastSettle, int extraCycles, List<ItemAmount> outputs) {
        return new ProductionState(newLastSettle, this.completedCycles + Math.max(0, extraCycles),
                mergeOutputs(this.storedOutputs, outputs));
    }

    public int totalStored() {
        int total = 0;
        for (ItemAmount amount : this.storedOutputs) {
            total += amount.count();
        }
        return total;
    }

    public int storedCount(String itemId) {
        int total = 0;
        for (ItemAmount amount : this.storedOutputs) {
            if (amount.itemId().equals(itemId)) {
                total += amount.count();
            }
        }
        return total;
    }

    public boolean isOutputFull(String itemId) {
        return this.storedCount(itemId) >= MAX_COUNT_PER_ITEM;
    }

    /** Merges new outputs into the bounded buffer (per-item cap, distinct-entry cap). */
    public static List<ItemAmount> mergeOutputs(List<ItemAmount> existing, List<ItemAmount> added) {
        Map<String, Integer> merged = new LinkedHashMap<>();
        if (existing != null) {
            for (ItemAmount amount : existing) {
                if (amount != null && !amount.isEmpty()) {
                    merged.merge(amount.itemId(), amount.count(), Integer::sum);
                }
            }
        }
        if (added != null) {
            for (ItemAmount amount : added) {
                if (amount == null || amount.isEmpty()) {
                    continue;
                }
                merged.merge(amount.itemId(), amount.count(), Integer::sum);
            }
        }
        List<ItemAmount> result = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : merged.entrySet()) {
            int count = Math.min(entry.getValue(), MAX_COUNT_PER_ITEM);
            if (count > 0 && result.size() < MAX_OUTPUT_ENTRIES) {
                result.add(new ItemAmount(entry.getKey(), count));
            }
        }
        return List.copyOf(result);
    }
}
