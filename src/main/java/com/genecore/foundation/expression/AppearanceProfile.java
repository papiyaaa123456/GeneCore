package com.genecore.foundation.expression;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Appearance configuration derived from expressed genes: an immutable, ordered set of visual trait
 * keys (e.g. {@code crystal}, {@code glow}, {@code giant}). The client renderer keeps translating
 * these keys to models/textures; the foundation only decides which traits are expressed.
 */
public record AppearanceProfile(Set<String> traits) {
    public static final AppearanceProfile EMPTY = new AppearanceProfile(Set.of());

    public AppearanceProfile {
        if (traits == null || traits.isEmpty()) {
            traits = Set.of();
        } else {
            traits = Collections.unmodifiableSet(new LinkedHashSet<>(traits));
        }
    }

    public static AppearanceProfile of(Collection<String> traits) {
        return new AppearanceProfile(traits == null ? Set.of() : new LinkedHashSet<>(traits));
    }

    public boolean isEmpty() {
        return this.traits.isEmpty();
    }

    public int size() {
        return this.traits.size();
    }

    public boolean has(String trait) {
        return trait != null && this.traits.contains(trait);
    }

    public List<String> orderedTraits() {
        return Collections.unmodifiableList(new ArrayList<>(this.traits));
    }
}
