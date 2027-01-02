package com.genecore.foundation.gene;

import java.util.List;

/**
 * Canonical string ids of the built-in gene library (feature set: fixed gene library, plan A).
 * The legacy {@code GeneCatalog} re-exports these constants so existing code keeps compiling.
 */
public final class GeneIds {
    // ---- species ids ----
    public static final String SPECIES_CHICKEN = "minecraft:chicken";
    public static final String SPECIES_COW = "minecraft:cow";
    public static final String SPECIES_SHEEP = "minecraft:sheep";
    public static final String SPECIES_HORSE = "minecraft:horse";
    public static final String SPECIES_VILLAGER = "minecraft:villager";
    public static final String SPECIES_LUMINOUS_CHICKEN = "genecore:luminous_chicken";
    public static final String SPECIES_THORN_COW = "genecore:thorn_cow";
    public static final String SPECIES_FROST_CRYSTAL_SHEEP = "genecore:frost_crystal_sheep";
    public static final String SPECIES_FROSTHORN_RAM = "genecore:frosthorn_ram";
    public static final String SPECIES_EMBERBACK_BOAR = "genecore:emberback_boar";
    public static final String SPECIES_CRYSTALBACK_BORER = "genecore:crystalback_borer";
    public static final String SPECIES_LUMEN_WEAVER = "genecore:lumen_weaver";
    public static final String SPECIES_MUTATION = "genecore:mutation";
    public static final String SPECIES_ENGINEERED = "genecore:engineered";

    /** Native GeneCore species (the three original mutant species plus the four later species). */
    public static final List<String> ORIGINAL_SPECIES = List.of(
            SPECIES_LUMINOUS_CHICKEN, SPECIES_THORN_COW, SPECIES_FROST_CRYSTAL_SHEEP,
            SPECIES_FROSTHORN_RAM, SPECIES_EMBERBACK_BOAR, SPECIES_CRYSTALBACK_BORER, SPECIES_LUMEN_WEAVER);

    public static final List<String> SUPPORTED_SPECIES = List.of(
            SPECIES_CHICKEN, SPECIES_COW, SPECIES_SHEEP, SPECIES_HORSE, SPECIES_VILLAGER);

    /** All v1.0 host species: five vanilla hosts plus seven native GeneCore species. */
    public static final List<String> ALL_SPECIES = List.of(
            SPECIES_CHICKEN, SPECIES_COW, SPECIES_SHEEP, SPECIES_HORSE, SPECIES_VILLAGER,
            SPECIES_LUMINOUS_CHICKEN, SPECIES_THORN_COW, SPECIES_FROST_CRYSTAL_SHEEP,
            SPECIES_FROSTHORN_RAM, SPECIES_EMBERBACK_BOAR, SPECIES_CRYSTALBACK_BORER, SPECIES_LUMEN_WEAVER);

    // ---- natural genes ----
    public static final String CHICKEN_FEATHER = "chicken_feather";
    public static final String CHICKEN_LAY_EGG = "chicken_lay_egg";
    public static final String COW_MILK = "cow_milk";
    public static final String COW_HIDE = "cow_hide";
    public static final String SHEEP_WOOL = "sheep_wool";
    public static final String HORSE_SPEED = "horse_speed";
    public static final String HORSE_JUMP = "horse_jump";
    public static final String VILLAGER_TRADE = "villager_trade";

    // ---- engineered core genes ----
    public static final String CRYSTAL = "crystal";
    public static final String ARMOR = "armor";
    public static final String GIANT = "giant";
    public static final String GLOW = "glow";
    public static final String SWIFT = "swift";
    public static final String SPIKE = "spike";

    // ---- Stage 13 transgenic variant genes ----
    public static final String LUMINOUS = "luminous";
    public static final String THORN_ARMOR = "thorn_armor";
    public static final String FROST_ADAPTATION = "frost_adaptation";

    // ---- mutation-only genes ----
    public static final String BIOLUMINESCENCE = "bioluminescence";
    public static final String HARDY_CONSTITUTION = "hardy_constitution";
    public static final String HYPER_METABOLISM = "hyper_metabolism";
    public static final String TOXIC_SPINES = "toxic_spines";

    // ---- v1.0 data-foundation genes: appearance / constitution ----
    public static final String MINIATURE = "miniature";
    public static final String HOLLOW_BONES = "hollow_bones";
    public static final String CLIMBING_CLAWS = "climbing_claws";
    public static final String AQUATIC_ADAPTATION = "aquatic_adaptation";
    public static final String TRANSLUCENT_SKIN = "translucent_skin";

    // ---- v1.0 data-foundation genes: physiology / metabolism / behavior ----
    public static final String RUMINANT_STOMACH = "ruminant_stomach";
    public static final String RAPID_MATURATION = "rapid_maturation";
    public static final String PROLIFIC_BREEDER = "prolific_breeder";
    public static final String NOCTURNAL_VISION = "nocturnal_vision";
    public static final String HEAT_TOLERANCE = "heat_tolerance";
    public static final String TOXIN_FILTER = "toxin_filter";
    public static final String PHEROMONE_CALL = "pheromone_call";
    public static final String MAGNETIC_SENSE = "magnetic_sense";
    public static final String ADRENAL_GLAND = "adrenal_gland";
    public static final String EMERGENCY_MOLT = "emergency_molt";

    // ---- v1.0 data-foundation genes: production ----
    public static final String SILK_SPINNERET = "silk_spinneret";
    public static final String BIOMASS_HYPERPLASIA = "biomass_hyperplasia";
    public static final String ACID_GLAND = "acid_gland";
    public static final String BONE_MINERALIZATION = "bone_mineralization";
    public static final String SULFUR_GLAND = "sulfur_gland";
    public static final String MINERAL_BIOACCUMULATION = "mineral_bioaccumulation";

    // ---- v1.0 data-foundation genes: organ / combat ----
    public static final String SONAR_SAC = "sonar_sac";
    public static final String ELECTRIC_ORGAN = "electric_organ";
    public static final String VOCAL_SAC = "vocal_sac";
    public static final String TAIL_CLUB = "tail_club";
    public static final String IMPACT_CUSHION = "impact_cushion";
    public static final String VENOM_FANG = "venom_fang";
    public static final String PHOTOSYNTHESIS = "photosynthesis";
    public static final String WATER_FIXATION = "water_fixation";

    private GeneIds() {
    }
}
