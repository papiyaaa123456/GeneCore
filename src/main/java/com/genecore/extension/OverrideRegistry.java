package com.genecore.extension;

import com.genecore.api.ExtensionOverrides;
import com.genecore.api.MechanicContext;
import com.genecore.api.MechanicDecision;
import com.genecore.api.MechanicHook;
import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicResult;
import com.genecore.api.TextureTarget;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Runtime registry behind {@link ExtensionOverrides}. Pure Java so all override rules can be
 * verified without launching Minecraft. Thread-safe: textures/descriptions/mechanic tables are
 * guarded by the class monitor and mechanic hooks are invoked on an immutable snapshot.
 */
public final class OverrideRegistry {
    private static final int EXTERNAL_ORDER = 1_000_000;
    private static final AtomicLong SEQUENCE = new AtomicLong();
    private static final AtomicLong EXTERNAL_ORDER_SEQUENCE = new AtomicLong(2_000_000L);
    private static final Map<TextureTarget, Map<String, TextureEntry>> TEXTURES = new EnumMap<>(TextureTarget.class);
    private static final Map<String, DescriptionEntry> DESCRIPTIONS = new HashMap<>();
    private static final Map<MechanicPoint, List<MechanicEntry>> MECHANICS = new EnumMap<>(MechanicPoint.class);
    private static int hookErrors;

    private OverrideRegistry() {
    }

    public record TextureEntry(String owner, int order, long sequence, int priority, String replacement) {
    }

    public record DescriptionEntry(String owner, int order, long sequence, int priority, String text) {
    }

    public record MechanicEntry(String owner, int order, long sequence, String hookId, int priority,
            boolean replacesDefault, MechanicHook hook) {
    }

    private static final Comparator<TextureEntry> TEXTURE_COMPARATOR = Comparator
            .comparingInt(TextureEntry::priority).reversed()
            .thenComparing(Comparator.comparingInt(TextureEntry::order).reversed())
            .thenComparing(Comparator.comparingLong(TextureEntry::sequence).reversed());

    private static final Comparator<DescriptionEntry> DESCRIPTION_COMPARATOR = Comparator
            .comparingInt(DescriptionEntry::priority).reversed()
            .thenComparing(Comparator.comparingInt(DescriptionEntry::order).reversed())
            .thenComparing(Comparator.comparingLong(DescriptionEntry::sequence).reversed());

    private static final Comparator<MechanicEntry> MECHANIC_COMPARATOR = Comparator
            .comparingInt(MechanicEntry::priority).reversed()
            .thenComparing(Comparator.comparingInt(MechanicEntry::order).reversed())
            .thenComparing(Comparator.comparingLong(MechanicEntry::sequence).reversed())
            .thenComparing(MechanicEntry::hookId);

    // ------------------------------------------------------------------ mutation (addons / API)

    static synchronized void registerTexture(String owner, int order, TextureTarget target, String targetKey,
            String replacement, int priority) {
        if (target == null || targetKey == null || targetKey.isBlank() || replacement == null
                || replacement.isBlank()) {
            return;
        }
        TextureEntry candidate = new TextureEntry(owner == null ? "" : owner, order,
                SEQUENCE.incrementAndGet(), priority, replacement);
        Map<String, TextureEntry> byKey = TEXTURES.computeIfAbsent(target, ignored -> new HashMap<>());
        TextureEntry existing = byKey.get(targetKey);
        if (existing == null || TEXTURE_COMPARATOR.compare(candidate, existing) <= 0) {
            byKey.put(targetKey, candidate);
        }
    }

    static synchronized void registerDescription(String owner, int order, String translationKey, String text,
            int priority) {
        if (translationKey == null || translationKey.isBlank() || text == null) {
            return;
        }
        DescriptionEntry candidate = new DescriptionEntry(owner == null ? "" : owner, order,
                SEQUENCE.incrementAndGet(), priority, text);
        DescriptionEntry existing = DESCRIPTIONS.get(translationKey);
        if (existing == null || DESCRIPTION_COMPARATOR.compare(candidate, existing) <= 0) {
            DESCRIPTIONS.put(translationKey, candidate);
        }
    }

    static synchronized void registerMechanic(String owner, int order, MechanicPoint point, String hookId,
            int priority, boolean replacesDefault, MechanicHook hook) {
        if (point == null || hookId == null || hookId.isBlank() || hook == null) {
            return;
        }
        MechanicEntry entry = new MechanicEntry(owner == null ? "" : owner, order,
                SEQUENCE.incrementAndGet(), hookId, priority, replacesDefault, hook);
        List<MechanicEntry> list = MECHANICS.computeIfAbsent(point, ignored -> new ArrayList<>());
        list.add(entry);
        list.sort(MECHANIC_COMPARATOR);
    }

    public static synchronized void clear() {
        TEXTURES.clear();
        DESCRIPTIONS.clear();
        MECHANICS.clear();
        SEQUENCE.set(0L);
        hookErrors = 0;
    }

    // ------------------------------------------------------------------ resolution

    public static synchronized String resolveTexture(TextureTarget target, String targetKey, String fallback) {
        if (target == null || targetKey == null) {
            return fallback;
        }
        Map<String, TextureEntry> byKey = TEXTURES.get(target);
        if (byKey == null) {
            return fallback;
        }
        TextureEntry entry = byKey.get(targetKey);
        return entry == null ? fallback : entry.replacement();
    }

    public static synchronized String resolveDescription(String translationKey) {
        if (translationKey == null) {
            return null;
        }
        DescriptionEntry entry = DESCRIPTIONS.get(translationKey);
        return entry == null ? null : entry.text();
    }

    public static MechanicOutcome runMechanic(MechanicPoint point, String targetId, Map<String, Object> data,
            Object baseValue) {
        List<MechanicEntry> hooks;
        synchronized (OverrideRegistry.class) {
            List<MechanicEntry> registered = MECHANICS.get(point);
            hooks = registered == null || registered.isEmpty() ? List.of() : List.copyOf(registered);
        }
        MechanicContext context = new MechanicContext(point, targetId, data, baseValue);
        for (MechanicEntry entry : hooks) {
            MechanicResult result;
            try {
                result = entry.hook().apply(context);
            } catch (RuntimeException ex) {
                synchronized (OverrideRegistry.class) {
                    hookErrors++;
                }
                continue;
            }
            if (result == null) {
                result = MechanicResult.pass();
            }
            MechanicDecision decision = result.decision();
            if (decision == MechanicDecision.REPLACE) {
                Object value = result.value() != null ? result.value() : context.value();
                return new MechanicOutcome(MechanicDecision.REPLACE, value);
            }
            if (decision == MechanicDecision.CANCEL) {
                return new MechanicOutcome(MechanicDecision.CANCEL, null);
            }
            if (entry.replacesDefault()) {
                return new MechanicOutcome(MechanicDecision.REPLACE, context.value());
            }
        }
        return new MechanicOutcome(MechanicDecision.PASS, context.value());
    }

    public static synchronized int hookErrorCount() {
        return hookErrors;
    }

    public static synchronized String summary() {
        int textureCount = TEXTURES.values().stream().mapToInt(Map::size).sum();
        int mechanicCount = MECHANICS.values().stream().mapToInt(List::size).sum();
        return "texture_overrides=" + textureCount + ", description_overrides=" + DESCRIPTIONS.size()
                + ", mechanic_hooks=" + mechanicCount + ", hook_errors=" + hookErrors;
    }

    /** Always-available global bus exposed through {@code GeneCoreApi.extensions()}. */
    public static ExtensionOverrides externalOverrides() {
        return ExternalOverrides.INSTANCE;
    }

    private enum ExternalOverrides implements ExtensionOverrides {
        INSTANCE;

        @Override
        public String owner() {
            return "genecore:api";
        }

        @Override
        public void texture(TextureTarget target, String targetKey, String replacementKey, int priority) {
            if (target == null || targetKey == null || !ExtensionPlatform.isNamespacedId(targetKey)) {
                throw new IllegalArgumentException("invalid texture target key: " + targetKey);
            }
            if (replacementKey == null || !ExtensionPlatform.isNamespacedId(replacementKey)) {
                throw new IllegalArgumentException("invalid replacement texture key: " + replacementKey);
            }
            EXTERNAL_ORDER_SEQUENCE.incrementAndGet();
            registerTexture(this.owner(), EXTERNAL_ORDER, target, targetKey.trim(), replacementKey.trim(), priority);
        }

        @Override
        public void description(String translationKey, String text, int priority) {
            if (translationKey == null || translationKey.isBlank() || text == null) {
                throw new IllegalArgumentException("description key and text are required");
            }
            registerDescription(this.owner(), EXTERNAL_ORDER, translationKey.trim(), text, priority);
        }

        @Override
        public void mechanic(MechanicPoint point, String hookId, int priority, MechanicHook hook,
                boolean replacesDefault) {
            if (point == null || hookId == null || hookId.isBlank() || hook == null) {
                throw new IllegalArgumentException("mechanic point, hook id and hook are required");
            }
            registerMechanic(this.owner(), EXTERNAL_ORDER, point, hookId.trim(), priority, replacesDefault, hook);
        }
    }
}
