package com.genecore.foundation.phenotype;

import java.util.Locale;

import com.genecore.foundation.core.GeneEffect;

/**
 * One immutable effect contribution from a gene (or a registered phenotype contributor) before
 * conflict/combination resolution.
 *
 * @param sourceGene gene id that contributed the effect, or a synthetic contributor id
 * @param typeId     effect type id ({@code attribute}, {@code mob_effect}, {@code ability},
 *                   {@code metabolism} or an addon-registered type)
 * @param target     effect target, e.g. {@code movement_speed}, {@code slow_falling}, {@code lay_egg}
 * @param amount     numeric amount; zero for pulse-level effects like vanilla status effects
 * @param rule       requested combination rule; validated against the registered type spec
 * @param priority   explicit priority for OVERRIDE / tie resolution (higher wins)
 * @param note       original metadata note (growth scaling, multiplied-base, pulse, ...)
 * @param sequence   registration/collection order used as deterministic tie breaker
 */
public record EffectContribution(String sourceGene, String typeId, String target, float amount,
        EffectCombineRule rule, int priority, String note, int sequence) {

    public EffectContribution {
        sourceGene = sourceGene == null ? "" : sourceGene;
        typeId = typeId == null ? "" : typeId.trim().toLowerCase(Locale.ROOT);
        target = target == null ? "" : target.trim();
        amount = Float.isNaN(amount) ? 0.0f : amount;
        rule = rule == null ? EffectCombineRule.ADD : rule;
        note = note == null ? "" : note;
    }

    /** Default rule for the four legacy effect kinds; never an ambiguous implicit fallback. */
    public static EffectCombineRule defaultRule(String typeId) {
        return switch (typeId == null ? "" : typeId.trim().toLowerCase(Locale.ROOT)) {
            case "attribute", "metabolism" -> EffectCombineRule.ADD;
            case "mob_effect" -> EffectCombineRule.MAX;
            case "ability" -> EffectCombineRule.UNIQUE;
            default -> EffectCombineRule.ADD;
        };
    }

    public static EffectContribution fromGeneEffect(String geneId, GeneEffect effect, int sequence) {
        String type = effect.kind().name().toLowerCase(Locale.ROOT);
        return new EffectContribution(geneId, type, effect.target(), effect.amount(),
                defaultRule(type), 0, effect.note(), sequence);
    }

    public EffectContribution withRule(EffectCombineRule nextRule) {
        return new EffectContribution(this.sourceGene, this.typeId, this.target, this.amount,
                nextRule == null ? this.rule : nextRule, this.priority, this.note, this.sequence);
    }

    public EffectContribution withPriority(int nextPriority) {
        return new EffectContribution(this.sourceGene, this.typeId, this.target, this.amount,
                this.rule, nextPriority, this.note, this.sequence);
    }

    public EffectContribution withAmount(float nextAmount) {
        return new EffectContribution(this.sourceGene, this.typeId, this.target, nextAmount,
                this.rule, this.priority, this.note, this.sequence);
    }

    public EffectContribution withSequence(int nextSequence) {
        return new EffectContribution(this.sourceGene, this.typeId, this.target, this.amount,
                this.rule, this.priority, this.note, nextSequence);
    }

    /** Applies the legacy growth-stage scaling convention encoded in the metadata note. */
    public EffectContribution scaledForGrowth(float growthFactor) {
        if (!this.note.contains("growth_scaled") || this.amount <= 0.0f) {
            return this;
        }
        float factor = Math.max(0.0f, Math.min(1.0f, growthFactor));
        return this.withAmount(this.amount * factor);
    }
}
