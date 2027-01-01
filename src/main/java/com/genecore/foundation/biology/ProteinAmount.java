package com.genecore.foundation.biology;

/**
 * Amount of a functional protein produced by one expression pass (or one production cycle).
 */
public record ProteinAmount(String proteinId, float amount) {
    public ProteinAmount {
        proteinId = proteinId == null ? "" : proteinId.trim();
        amount = Math.max(0.0f, amount);
    }

    public boolean isEmpty() {
        return this.proteinId.isEmpty() || this.amount <= 0.0f;
    }
}
