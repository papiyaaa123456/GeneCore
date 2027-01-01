package com.genecore.automation;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Small transient anti-loop guard for automated item transfers. If an item id was just moved
 * from side A to side B (or controller buffer to side B), the reverse move B -> A is blocked for
 * a few ticks so adjacent hoppers/pipes/controllers cannot ping-pong one stack forever.
 * It is intentionally transient: reloading the world simply resets the short cooldown.
 */
public final class AutomationLoopGuard {
    public static final int DEFAULT_COOLDOWN_TICKS = 4;
    public static final int MAX_ENTRIES = 128;

    private record Key(String itemId, int fromSide, int toSide) {
    }

    private final int cooldownTicks;
    private final Map<Key, Long> recent = new HashMap<>();

    public AutomationLoopGuard() {
        this(DEFAULT_COOLDOWN_TICKS);
    }

    public AutomationLoopGuard(int cooldownTicks) {
        this.cooldownTicks = Math.max(1, cooldownTicks);
    }

    public boolean isBlocked(String itemId, int fromSide, int toSide, long gameTime) {
        if (itemId == null || itemId.isEmpty()) {
            return false;
        }
        Long recorded = this.recent.get(new Key(itemId, toSide, fromSide));
        return recorded != null && gameTime >= recorded && gameTime - recorded < this.cooldownTicks;
    }

    public void record(String itemId, int fromSide, int toSide, long gameTime) {
        if (itemId == null || itemId.isEmpty()) {
            return;
        }
        this.prune(gameTime);
        this.recent.put(new Key(itemId, fromSide, toSide), gameTime);
    }

    public void clear() {
        this.recent.clear();
    }

    public int trackedEntries() {
        return this.recent.size();
    }

    public int cooldownTicks() {
        return this.cooldownTicks;
    }

    private void prune(long gameTime) {
        if (this.recent.size() < MAX_ENTRIES) {
            return;
        }
        Iterator<Map.Entry<Key, Long>> iterator = this.recent.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Key, Long> entry = iterator.next();
            long age = gameTime - entry.getValue();
            if (age < 0 || age >= this.cooldownTicks) {
                iterator.remove();
            }
        }
        if (this.recent.size() >= MAX_ENTRIES) {
            this.recent.clear();
        }
    }
}
