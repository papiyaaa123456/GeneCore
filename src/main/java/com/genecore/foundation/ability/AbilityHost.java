package com.genecore.foundation.ability;

/**
 * Platform boundary used by built-in ability executors. The Minecraft server implementation
 * ({@code AbilityRuntimeHost}) is created only on the logical server; pure unit tests can inject a
 * recording host without loading a world. All default methods are safe no-ops so test hosts only
 * override what they assert.
 */
public interface AbilityHost {
    default long gameTime() {
        return 0L;
    }

    default float healthFraction() {
        return 1.0F;
    }

    default boolean isBaby() {
        return false;
    }

    default boolean isCrouching() {
        return false;
    }

    default boolean isColdEnvironment(double maxBiomeTemperature) {
        return false;
    }

    default boolean isNightAndDark(int maxBlockLight) {
        return false;
    }

    default double randomDouble() {
        return 0.0D;
    }

    /** Feature switches mirrored from existing common config; default enabled. */
    default boolean isFeatureEnabled(String feature) {
        return true;
    }

    /**
     * Optional runtime config override for one ability parameter. Adapter-specific overrides take
     * precedence over this hook; returning null keeps the spec parameter.
     */
    default String parameterOverride(String abilityId, String key) {
        return null;
    }

    /** Optional runtime config override for the ability cooldown/interval. */
    default int cooldownOverride(String abilityId, int fallback) {
        return fallback;
    }

    default boolean dropItem(String itemId, int minCount, int maxCount) {
        return false;
    }

    default void playSound(String soundId, float volume, float pitch) {
    }

    default boolean spawnParticles(String particleId, int count) {
        return false;
    }

    default boolean applyMobEffect(String effectId, int durationTicks, int amplifier) {
        return false;
    }

    default boolean removeMobEffect(String effectId) {
        return false;
    }

    default boolean reduceFrozenTicks(int amount) {
        return false;
    }

    default boolean accelerateGrowth(int extraTicks) {
        return false;
    }

    default boolean climbWall(double upwardVelocity) {
        return false;
    }

    default int attractNearbySpecies(double radius, double speed) {
        return 0;
    }

    default int highlightNearbyOres(double radius) {
        return 0;
    }

    default int echolocate(double radius) {
        return 0;
    }

    default boolean milkWithBucket(String requiredItemId, String resultItemId, int cooldownTicks, String soundId) {
        return false;
    }

    default boolean shearWool(String toolItemId, String woolItemId, int minCount, int maxCount,
            int cooldownTicks, String soundId) {
        return false;
    }

    default boolean openTradeMenu() {
        return false;
    }

    default boolean requestExtraOffspring(int count) {
        return false;
    }

    default boolean isEventCanceled() {
        return false;
    }

    default boolean isFallDamage() {
        return false;
    }

    default boolean isLethalDamage() {
        return false;
    }

    default boolean preventLethalDamage() {
        return false;
    }

    default boolean heal(double amount) {
        return false;
    }

    default boolean scaleIncomingDamage(double multiplier) {
        return false;
    }

    default boolean reflectMeleeDamage(double maxDamage, boolean capByIncoming) {
        return false;
    }

    default boolean effectAttacker(String effectId, int durationTicks, int amplifier, boolean directMeleeOnly) {
        return false;
    }

    default boolean damageAttacker(double amount) {
        return false;
    }

    default boolean effectVictim(String effectId, int durationTicks, int amplifier) {
        return false;
    }
}
