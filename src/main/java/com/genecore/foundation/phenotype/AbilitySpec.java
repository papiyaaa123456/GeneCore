package com.genecore.foundation.phenotype;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.genecore.foundation.ability.AbilityTrigger;

/**
 * Definition of a biological ability. {@code executable} must only be true when
 * {@code executorId} names an executor that actually handles the ability at runtime.
 *
 * <p>Stage 02 extends the original 5-column definition with explicit trigger, cooldown, priority,
 * event ids and typed-string parameters while keeping the original 5-argument constructor and the
 * {@link #implemented(String, String)} / {@link #declared(String)} helpers source-compatible.</p>
 */
public record AbilitySpec(String id, String displayKey, String descriptionKey, boolean executable,
        String executorId, AbilityTrigger trigger, int cooldownTicks, int priority, Set<String> eventIds,
        Map<String, String> parameters) {

    public AbilitySpec {
        id = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
        if (id.isEmpty()) {
            throw new IllegalArgumentException("ability id must not be blank");
        }
        displayKey = displayKey == null || displayKey.isBlank() ? "ability.genecore." + id : displayKey;
        descriptionKey = descriptionKey == null ? displayKey + ".desc" : descriptionKey;
        executorId = executorId == null ? "" : executorId.trim();
        executable = executable && !executorId.isEmpty();
        trigger = trigger == null ? AbilityTrigger.STATE_CHANGE : trigger;
        cooldownTicks = Math.max(0, cooldownTicks);
        Set<String> normalizedEvents = new LinkedHashSet<>();
        if (eventIds != null) {
            for (String event : eventIds) {
                if (event != null && !event.isBlank()) {
                    normalizedEvents.add(event.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        eventIds = Set.copyOf(normalizedEvents);
        Map<String, String> normalizedParameters = new LinkedHashMap<>();
        if (parameters != null) {
            for (Map.Entry<String, String> entry : parameters.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null) {
                    normalizedParameters.put(entry.getKey().trim().toLowerCase(Locale.ROOT), entry.getValue().trim());
                }
            }
        }
        parameters = Map.copyOf(normalizedParameters);
    }

    /** Backwards-compatible constructor: legacy state-change/passive ability with no extra params. */
    public AbilitySpec(String id, String displayKey, String descriptionKey, boolean executable, String executorId) {
        this(id, displayKey, descriptionKey, executable, executorId, AbilityTrigger.STATE_CHANGE, 0, 0,
                Set.of(), Map.of());
    }

    public static AbilitySpec implemented(String id, String executorId) {
        return new AbilitySpec(id, "ability.genecore." + id, "ability.genecore." + id + ".desc", true, executorId);
    }

    public static AbilitySpec declared(String id) {
        return new AbilitySpec(id, "ability.genecore." + id, "ability.genecore." + id + ".desc", false, "");
    }

    public static Builder builder(String id, String executorId) {
        return new Builder(id, executorId);
    }

    public boolean handlesEvent(String eventId) {
        if (eventId == null || eventId.isBlank()) {
            return this.eventIds.isEmpty();
        }
        return this.eventIds.isEmpty() || this.eventIds.contains(eventId.trim().toLowerCase(Locale.ROOT));
    }

    public String param(String key, String fallback) {
        if (key == null) {
            return fallback;
        }
        String value = this.parameters.get(key.trim().toLowerCase(Locale.ROOT));
        return value == null ? fallback : value;
    }

    public int intParam(String key, int fallback) {
        String value = param(key, null);
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    public double doubleParam(String key, double fallback) {
        String value = param(key, null);
        if (value == null) {
            return fallback;
        }
        try {
            double parsed = Double.parseDouble(value.trim());
            return Double.isFinite(parsed) ? parsed : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    public boolean booleanParam(String key, boolean fallback) {
        String value = param(key, null);
        if (value == null) {
            return fallback;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "true", "1", "yes", "on" -> true;
            case "false", "0", "no", "off" -> false;
            default -> fallback;
        };
    }

    public AbilitySpec withDisplayKeys(String newDisplayKey, String newDescriptionKey) {
        return new AbilitySpec(this.id, newDisplayKey, newDescriptionKey, this.executable, this.executorId,
                this.trigger, this.cooldownTicks, this.priority, this.eventIds, this.parameters);
    }

    public static final class Builder {
        private final String id;
        private final String executorId;
        private String displayKey;
        private String descriptionKey;
        private AbilityTrigger trigger = AbilityTrigger.STATE_CHANGE;
        private int cooldownTicks = 0;
        private int priority = 0;
        private final Set<String> eventIds = new LinkedHashSet<>();
        private final Map<String, String> parameters = new LinkedHashMap<>();
        private boolean declaredOnly = false;

        private Builder(String id, String executorId) {
            this.id = id;
            this.executorId = executorId == null ? "" : executorId;
            this.displayKey = "ability.genecore." + (id == null ? "" : id.trim().toLowerCase(Locale.ROOT));
            this.descriptionKey = this.displayKey + ".desc";
        }

        public Builder keys(String displayKey, String descriptionKey) {
            this.displayKey = displayKey;
            this.descriptionKey = descriptionKey;
            return this;
        }

        public Builder trigger(AbilityTrigger trigger) {
            this.trigger = trigger == null ? AbilityTrigger.STATE_CHANGE : trigger;
            return this;
        }

        public Builder cooldown(int ticks) {
            this.cooldownTicks = Math.max(0, ticks);
            return this;
        }

        public Builder priority(int priority) {
            this.priority = priority;
            return this;
        }

        public Builder event(String eventId) {
            if (eventId != null && !eventId.isBlank()) {
                this.eventIds.add(eventId.trim().toLowerCase(Locale.ROOT));
            }
            return this;
        }

        public Builder param(String key, Object value) {
            if (key != null && !key.isBlank() && value != null) {
                this.parameters.put(key.trim().toLowerCase(Locale.ROOT), String.valueOf(value));
            }
            return this;
        }

        public Builder param(String key, double value) {
            if (Double.isFinite(value)) {
                this.parameters.put(key.trim().toLowerCase(Locale.ROOT), Double.toString(value));
            }
            return this;
        }

        public Builder param(String key, int value) {
            this.parameters.put(key.trim().toLowerCase(Locale.ROOT), Integer.toString(value));
            return this;
        }

        public Builder param(String key, boolean value) {
            this.parameters.put(key.trim().toLowerCase(Locale.ROOT), Boolean.toString(value));
            return this;
        }

        public Builder declaredOnly() {
            this.declaredOnly = true;
            return this;
        }

        public AbilitySpec build() {
            boolean executable = !this.declaredOnly && !this.executorId.isBlank();
            return new AbilitySpec(this.id, this.displayKey, this.descriptionKey, executable, this.executorId,
                    this.trigger, this.cooldownTicks, this.priority, this.eventIds, this.parameters);
        }
    }
}
