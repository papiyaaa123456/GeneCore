package com.genecore.foundation.biology;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Stage 21 per-protein synthesis profiles (energy and time). Different natural proteins can be
 * configured independently; the synthesizer never asks the player to select a protein - it reads
 * the RNA and looks the profile up by the resulting protein id.
 */
public final class ProteinSynthesis {
    public record Profile(String proteinId, int energy, int ticks) {
        public Profile {
            proteinId = proteinId == null ? "" : proteinId.trim();
            energy = Math.max(1, energy);
            ticks = Math.max(1, ticks);
        }
    }

    private static final int DEFAULT_ENERGY = 1200;
    private static final int DEFAULT_TICKS = 100;
    private static final Map<String, Profile> PROFILES = new LinkedHashMap<>();

    static {
        register("crystal_nucleation_enzyme", 1200, 100);
        register("biofluorescein_synthase", 1600, 140);
        register("luminous_photoprotein", 1000, 80);
        register("cryo_industrial_enzyme", 1800, 150);
        register("thermostable_industrial_enzyme", 2000, 160);
        register("venom_industrial_enzyme", 1500, 120);
        // Any future registered materializable protein gets a deterministic profile derived from
        // its definition, so adding genes/proteins never requires editing machine code.
        for (ProteinDefinition protein : ProteinRegistry.all()) {
            if (ProteinRegistry.materializable(protein)) {
                PROFILES.computeIfAbsent(protein.id(), id -> derivedProfile(id));
            }
        }
    }

    private ProteinSynthesis() {
    }

    public static synchronized void register(String proteinId, int energy, int ticks) {
        String id = proteinId == null ? "" : proteinId.trim();
        if (id.isEmpty()) {
            return;
        }
        PROFILES.put(id, new Profile(id, energy, ticks));
    }

    public static synchronized Profile profileOf(String proteinId) {
        String id = proteinId == null ? "" : proteinId.trim();
        Profile configured = PROFILES.get(id);
        if (configured != null) {
            return configured;
        }
        ProteinDefinition protein = ProteinRegistry.get(id);
        if (protein == null) {
            return null;
        }
        return PROFILES.computeIfAbsent(id, ProteinSynthesis::derivedProfile);
    }

    public static int energy(String proteinId) {
        Profile profile = profileOf(proteinId);
        return profile == null ? DEFAULT_ENERGY : profile.energy();
    }

    public static int ticks(String proteinId) {
        Profile profile = profileOf(proteinId);
        return profile == null ? DEFAULT_TICKS : profile.ticks();
    }

    public static synchronized Map<String, Profile> all() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(PROFILES));
    }

    private static Profile derivedProfile(String proteinId) {
        int hash = Math.floorMod(proteinId.hashCode(), 5);
        return new Profile(proteinId, 1200 + hash * 100, 100 + hash * 10);
    }
}
