package com.genecore.foundation.ability;

/**
 * Side policy for ability execution. Gameplay abilities are strictly server-authoritative; the
 * logical client may only read synced resolved phenotypes/status data and never runs executors.
 */
public final class AbilityPolicy {
    private AbilityPolicy() {
    }

    public static boolean canExecuteOnSide(boolean clientSide) {
        return !clientSide;
    }

    public static boolean canReadStatusOnSide(boolean clientSide) {
        return true;
    }
}
