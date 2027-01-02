package com.genecore.foundation.biology;

import com.genecore.foundation.gene.GeneIds;

/**
 * Built-in protein library, one internal protein per gene plus the industrial proteins that back
 * the gene-driven production capabilities. Internal proteins never get item registrations; the
 * industrial ones reference existing items only (vanilla items or {@code genecore:protein_sample_tube}).
 */
final class BuiltinProteins {
    private BuiltinProteins() {
    }

    static void registerAll() {
        // ---- internal functional proteins (metabolism / organ / ability) ----
        ProteinRegistry.register(ProteinDefinition.internal("feather_keratin", GeneIds.CHICKEN_FEATHER,
                "feather_coat", ""));
        ProteinRegistry.register(ProteinDefinition.internal("oviposition_factor", GeneIds.CHICKEN_LAY_EGG,
                "", "lay_egg"));
        ProteinRegistry.register(ProteinDefinition.internal("lactalbumin_synthase", GeneIds.COW_MILK,
                "", "milk_production"));
        ProteinRegistry.register(ProteinDefinition.internal("dermal_collagen", GeneIds.COW_HIDE,
                "hide_plates", ""));
        ProteinRegistry.register(ProteinDefinition.internal("wool_fiber_protein", GeneIds.SHEEP_WOOL,
                "", "wool_growth"));
        ProteinRegistry.register(ProteinDefinition.internal("fast_twitch_myosin", GeneIds.HORSE_SPEED,
                "", "speed"));
        ProteinRegistry.register(ProteinDefinition.internal("elastic_tendon_protein", GeneIds.HORSE_JUMP,
                "", "jump"));
        ProteinRegistry.register(ProteinDefinition.internal("bargain_neuropeptide", GeneIds.VILLAGER_TRADE,
                "", "trade"));
        ProteinRegistry.register(ProteinDefinition.internal("crystal_lattice_protein", GeneIds.CRYSTAL,
                "crystal_shell", ""));
        ProteinRegistry.register(ProteinDefinition.internal("chitin_plating_protein", GeneIds.ARMOR,
                "armor_plates", ""));
        ProteinRegistry.register(ProteinDefinition.internal("growth_hormone_analog", GeneIds.GIANT,
                "", "giant_frame"));
        ProteinRegistry.register(ProteinDefinition.internal("photophore_glow_protein", GeneIds.GLOW,
                "glow_glands", ""));
        ProteinRegistry.register(ProteinDefinition.internal("streamlined_actin", GeneIds.SWIFT,
                "", "swift"));
        ProteinRegistry.register(ProteinDefinition.internal("spike_keratin", GeneIds.SPIKE,
                "spike_ridge", ""));
        ProteinRegistry.register(ProteinDefinition.internal("luminous_luciferase", GeneIds.LUMINOUS,
                "luminous_glands", ""));
        ProteinRegistry.register(ProteinDefinition.internal("thorn_chitin", GeneIds.THORN_ARMOR,
                "thorn_plates", ""));
        ProteinRegistry.register(ProteinDefinition.internal("antifreeze_glycoprotein", GeneIds.FROST_ADAPTATION,
                "frost_insulation", ""));
        ProteinRegistry.register(ProteinDefinition.internal("bioluminescence_luciferase", GeneIds.BIOLUMINESCENCE,
                "bio_lantern", ""));
        ProteinRegistry.register(ProteinDefinition.internal("stress_resilience_peptide", GeneIds.HARDY_CONSTITUTION,
                "", "hardy"));
        ProteinRegistry.register(ProteinDefinition.internal("thermogenic_metabolic_enzyme", GeneIds.HYPER_METABOLISM,
                "", "hyper_metabolism"));
        ProteinRegistry.register(ProteinDefinition.internal("venom_spine_peptide", GeneIds.TOXIC_SPINES,
                "toxic_spines", ""));

        // ---- v1.0 data-foundation internal proteins (27 new genes, "<gene_id>_protein") ----
        ProteinRegistry.register(ProteinDefinition.internal("miniature_protein", GeneIds.MINIATURE, "", ""));
        ProteinRegistry.register(ProteinDefinition.internal("hollow_bones_protein", GeneIds.HOLLOW_BONES, "", ""));
        ProteinRegistry.register(ProteinDefinition.internal("climbing_claws_protein", GeneIds.CLIMBING_CLAWS,
                "claw_ridge", "wall_climb"));
        ProteinRegistry.register(ProteinDefinition.internal("aquatic_adaptation_protein", GeneIds.AQUATIC_ADAPTATION,
                "fin_membrane", "water_breathing"));
        ProteinRegistry.register(ProteinDefinition.internal("translucent_skin_protein", GeneIds.TRANSLUCENT_SKIN,
                "", "dim_camouflage"));
        ProteinRegistry.register(ProteinDefinition.internal("ruminant_stomach_protein", GeneIds.RUMINANT_STOMACH,
                "ruminant_stomach", ""));
        ProteinRegistry.register(ProteinDefinition.internal("rapid_maturation_protein", GeneIds.RAPID_MATURATION,
                "", "growth_rate"));
        ProteinRegistry.register(ProteinDefinition.internal("prolific_breeder_protein", GeneIds.PROLIFIC_BREEDER,
                "brood_gland", "litter_size_plus_one"));
        ProteinRegistry.register(ProteinDefinition.internal("nocturnal_vision_protein", GeneIds.NOCTURNAL_VISION,
                "night_eye", ""));
        ProteinRegistry.register(ProteinDefinition.internal("heat_tolerance_protein", GeneIds.HEAT_TOLERANCE,
                "heat_exchanger", "heat_resistance"));
        ProteinRegistry.register(ProteinDefinition.internal("toxin_filter_protein", GeneIds.TOXIN_FILTER,
                "detox_liver", "poison_immunity"));
        ProteinRegistry.register(ProteinDefinition.internal("pheromone_call_protein", GeneIds.PHEROMONE_CALL,
                "pheromone_gland", "pheromone_call"));
        ProteinRegistry.register(ProteinDefinition.internal("magnetic_sense_protein", GeneIds.MAGNETIC_SENSE,
                "magnetite_organ", "ore_sense"));
        ProteinRegistry.register(ProteinDefinition.internal("adrenal_gland_protein", GeneIds.ADRENAL_GLAND,
                "adrenal_gland", "adrenaline_rush"));
        ProteinRegistry.register(ProteinDefinition.internal("emergency_molt_protein", GeneIds.EMERGENCY_MOLT,
                "", "emergency_molt"));
        ProteinRegistry.register(ProteinDefinition.internal("silk_spinneret_protein", GeneIds.SILK_SPINNERET,
                "silk_gland", ""));
        ProteinRegistry.register(ProteinDefinition.internal("biomass_hyperplasia_protein", GeneIds.BIOMASS_HYPERPLASIA,
                "", ""));
        ProteinRegistry.register(ProteinDefinition.internal("acid_gland_protein", GeneIds.ACID_GLAND,
                "acid_gland", ""));
        ProteinRegistry.register(ProteinDefinition.internal("bone_mineralization_protein", GeneIds.BONE_MINERALIZATION,
                "", ""));
        ProteinRegistry.register(ProteinDefinition.internal("sulfur_gland_protein", GeneIds.SULFUR_GLAND,
                "", ""));
        ProteinRegistry.register(ProteinDefinition.internal("mineral_bioaccumulation_protein",
                GeneIds.MINERAL_BIOACCUMULATION, "", ""));
        ProteinRegistry.register(ProteinDefinition.internal("sonar_sac_protein", GeneIds.SONAR_SAC,
                "sonar_sac", "echolocation"));
        ProteinRegistry.register(ProteinDefinition.internal("electric_organ_protein", GeneIds.ELECTRIC_ORGAN,
                "electric_organ", "static_discharge"));
        ProteinRegistry.register(ProteinDefinition.internal("vocal_sac_protein", GeneIds.VOCAL_SAC,
                "vocal_sac", "intimidate"));
        ProteinRegistry.register(ProteinDefinition.internal("tail_club_protein", GeneIds.TAIL_CLUB,
                "tail_club", ""));
        ProteinRegistry.register(ProteinDefinition.internal("impact_cushion_protein", GeneIds.IMPACT_CUSHION,
                "", "fall_cushion"));
        ProteinRegistry.register(ProteinDefinition.internal("photosynthetic_light_protein", GeneIds.PHOTOSYNTHESIS,
                "photosynthetic_gland", "photosynthesis"));
        ProteinRegistry.register(ProteinDefinition.internal("water_fixation_protein", GeneIds.WATER_FIXATION,
                "water_fixation_gland", "water_fixation"));
        ProteinRegistry.register(ProteinDefinition.internal("venom_fang_protein", GeneIds.VENOM_FANG,
                "venom_fang", "venom_bite"));

        // ---- industrial proteins (player-facing products, existing items only) ----
        ProteinRegistry.register(ProteinDefinition.industrial("crystal_nucleation_enzyme", GeneIds.CRYSTAL,
                "minecraft:amethyst_shard"));
        ProteinRegistry.register(ProteinDefinition.industrial("biofluorescein_synthase", GeneIds.BIOLUMINESCENCE,
                "minecraft:glowstone_dust"));
        ProteinRegistry.register(ProteinDefinition.industrial("luminous_photoprotein", GeneIds.LUMINOUS,
                "minecraft:glow_ink_sac"));
        ProteinRegistry.register(ProteinDefinition.industrial("cryo_industrial_enzyme", GeneIds.FROST_ADAPTATION,
                "genecore:protein_sample_tube"));
        ProteinRegistry.register(ProteinDefinition.industrial("thermostable_industrial_enzyme", GeneIds.HYPER_METABOLISM,
                "genecore:protein_sample_tube"));
        ProteinRegistry.register(ProteinDefinition.industrial("venom_industrial_enzyme", GeneIds.TOXIC_SPINES,
                "genecore:protein_sample_tube"));

        // ---- v1.0 data-foundation industrial enzymes (6 new producer genes) ----
        ProteinRegistry.register(ProteinDefinition.industrial("silk_fibroin", GeneIds.SILK_SPINNERET,
                "genecore:bio_fiber"));
        ProteinRegistry.register(ProteinDefinition.industrial("biomass_amplifier", GeneIds.BIOMASS_HYPERPLASIA,
                "genecore:bio_mass"));
        ProteinRegistry.register(ProteinDefinition.industrial("bile_acid_synthase", GeneIds.ACID_GLAND,
                "minecraft:fermented_spider_eye"));
        ProteinRegistry.register(ProteinDefinition.industrial("osteocalcin_analog", GeneIds.BONE_MINERALIZATION,
                "minecraft:bone"));
        ProteinRegistry.register(ProteinDefinition.industrial("sulfotransferase", GeneIds.SULFUR_GLAND,
                "minecraft:gunpowder"));
        ProteinRegistry.register(ProteinDefinition.industrial("ferritin_binding_protein",
                GeneIds.MINERAL_BIOACCUMULATION, "minecraft:iron_nugget"));
        ProteinRegistry.register(ProteinDefinition.industrial("photosynthetic_biomass_complex",
                GeneIds.PHOTOSYNTHESIS, "genecore:bio_mass"));
    }
}
