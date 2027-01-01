package com.genecore.energy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Single source of truth for every active machine's reference energy profile (used by config and
 * diagnostics). Removed machines (gene editor, gene analyzer, gene bank, energy calibrator) are no
 * longer listed.
 */
public final class MachineEnergyRegistry {
    public static final String GENE_EXTRACTOR = "gene_extractor";
    public static final String PCR_CYCLER = "pcr_cycler";
    public static final String REVERSE_TRANSCRIPTION = "reverse_transcription_machine";
    public static final String ELECTROPHORESIS = "electrophoresis_unit";
    public static final String GENE_SCANNER = "gene_scanner";
    public static final String EMBRYO_CULTURE = "embryo_culture_chamber";
    public static final String BIO_GENERATOR = "bio_generator";
    public static final String BATTERY = "battery";
    public static final String AUTOMATION_CONTROLLER = "automation_controller";
    public static final String BIO_PRODUCTION_CHAMBER = "bio_production_chamber";
    public static final String MUTAGEN_CHAMBER = "mutagen_chamber";
    public static final String MATING_CHAMBER = "mating_chamber";
    public static final String EMBRYO_EDITOR = "cell_culture_chamber";
    public static final String DNA_TRANSCRIBER = "dna_transcriber";
    public static final String PROTEIN_SYNTHESIZER = "protein_synthesizer";

    private static final List<MachineEnergyProfile> PROFILES;
    private static final Map<String, MachineEnergyProfile> BY_ID;

    static {
        List<MachineEnergyProfile> list = new ArrayList<>();
        list.add(new MachineEnergyProfile(GENE_EXTRACTOR, MachineEnergyProfile.Kind.PROCESSOR, 50000, 256, 12000, 200, 0));
        list.add(new MachineEnergyProfile(PCR_CYCLER, MachineEnergyProfile.Kind.PROCESSOR, 60000, 256, 14400, 240, 0));
        list.add(new MachineEnergyProfile(REVERSE_TRANSCRIPTION, MachineEnergyProfile.Kind.PROCESSOR, 40000, 256, 8000, 160, 0));
        list.add(new MachineEnergyProfile(ELECTROPHORESIS, MachineEnergyProfile.Kind.PROCESSOR, 40000, 256, 8000, 200, 0));
        list.add(new MachineEnergyProfile(GENE_SCANNER, MachineEnergyProfile.Kind.PROCESSOR, 40000, 256, 6000, 120, 0));
        list.add(new MachineEnergyProfile(EMBRYO_CULTURE, MachineEnergyProfile.Kind.PROCESSOR, 80000, 256, 30000, 500, 0));
        list.add(new MachineEnergyProfile(BIO_GENERATOR, MachineEnergyProfile.Kind.GENERATOR, 60000, 200, 0, 0, 0));
        list.add(new MachineEnergyProfile(BATTERY, MachineEnergyProfile.Kind.LOGISTICS, 1000000, 2048, 0, 0, 0));
        list.add(new MachineEnergyProfile(AUTOMATION_CONTROLLER, MachineEnergyProfile.Kind.LOGISTICS, 60000, 256, 0, 0, 0));
        list.add(new MachineEnergyProfile(BIO_PRODUCTION_CHAMBER, MachineEnergyProfile.Kind.PROCESSOR, 50000, 256, 12000, 200, 0));
        list.add(new MachineEnergyProfile(MUTAGEN_CHAMBER, MachineEnergyProfile.Kind.PROCESSOR, 40000, 256, 8000, 160, 0));
        list.add(new MachineEnergyProfile(MATING_CHAMBER, MachineEnergyProfile.Kind.PROCESSOR, 40000, 256, 8000, 200, 0));
        list.add(new MachineEnergyProfile(EMBRYO_EDITOR, MachineEnergyProfile.Kind.PROCESSOR, 80000, 256, 24000, 300, 0));
        list.add(new MachineEnergyProfile(DNA_TRANSCRIBER, MachineEnergyProfile.Kind.PROCESSOR, 40000, 256, 6000, 140, 0));
        list.add(new MachineEnergyProfile(PROTEIN_SYNTHESIZER, MachineEnergyProfile.Kind.PROCESSOR, 40000, 256, 6000, 140, 0));
        PROFILES = List.copyOf(list);

        Map<String, MachineEnergyProfile> byId = new LinkedHashMap<>();
        for (MachineEnergyProfile profile : PROFILES) {
            if (byId.put(profile.id(), profile) != null) {
                throw new IllegalStateException("duplicate machine energy profile: " + profile.id());
            }
        }
        BY_ID = Collections.unmodifiableMap(byId);
    }

    private MachineEnergyRegistry() {
    }

    public static List<MachineEnergyProfile> all() {
        return PROFILES;
    }

    public static MachineEnergyProfile profile(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public static boolean exists(String id) {
        return id != null && BY_ID.containsKey(id);
    }
}
