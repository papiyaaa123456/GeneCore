package com.genecore.genecore;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.foundation.core.EnvironmentRequirement;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneMetadata;
import com.genecore.foundation.gene.GeneRegistry;

/**
 * Built-in gene registry (legacy facade + bootstrapper of the unified foundation registry).
 *
 * <p>Stage 19: the built-in genes are authored once here, but every entry now carries its
 * full {@link GeneMetadata} (mutation candidacy, base expression effects, appearance,
 * production capabilities, environment needs) and {@link #register(Gene)} mirrors the gene into
 * the unified {@link GeneRegistry} as a {@link GeneDefinition}. Foundation services (expression,
 * DNA, production, proteins) resolve genes only through {@code GeneRegistry}.</p>
 */
public final class GeneCatalog {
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

    public static final List<String> ORIGINAL_SPECIES = List.of(
            SPECIES_LUMINOUS_CHICKEN, SPECIES_THORN_COW, SPECIES_FROST_CRYSTAL_SHEEP,
            SPECIES_FROSTHORN_RAM, SPECIES_EMBERBACK_BOAR, SPECIES_CRYSTALBACK_BORER, SPECIES_LUMEN_WEAVER);

    /** Vanilla hosts supported by the Stage 22 runtime paths; original species join in the species phase. */
    public static final List<String> SUPPORTED_SPECIES = List.of(
            SPECIES_CHICKEN, SPECIES_COW, SPECIES_SHEEP, SPECIES_HORSE, SPECIES_VILLAGER);

    /** All v1.0 host species: five vanilla hosts plus seven native GeneCore species. */
    public static final List<String> ALL_SPECIES = List.of(
            SPECIES_CHICKEN, SPECIES_COW, SPECIES_SHEEP, SPECIES_HORSE, SPECIES_VILLAGER,
            SPECIES_LUMINOUS_CHICKEN, SPECIES_THORN_COW, SPECIES_FROST_CRYSTAL_SHEEP,
            SPECIES_FROSTHORN_RAM, SPECIES_EMBERBACK_BOAR, SPECIES_CRYSTALBACK_BORER, SPECIES_LUMEN_WEAVER);

    // ---- gene ids ----
    public static final String CHICKEN_FEATHER = "chicken_feather";
    public static final String CHICKEN_LAY_EGG = "chicken_lay_egg";
    public static final String COW_MILK = "cow_milk";
    public static final String COW_HIDE = "cow_hide";
    public static final String SHEEP_WOOL = "sheep_wool";
    public static final String HORSE_SPEED = "horse_speed";
    public static final String HORSE_JUMP = "horse_jump";
    public static final String VILLAGER_TRADE = "villager_trade";
    public static final String BIOLUMINESCENCE = "bioluminescence";
    public static final String HARDY_CONSTITUTION = "hardy_constitution";
    public static final String HYPER_METABOLISM = "hyper_metabolism";
    public static final String TOXIC_SPINES = "toxic_spines";
    public static final String PHOTOSYNTHESIS = "photosynthesis";
    public static final String WATER_FIXATION = "water_fixation";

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


    // ---- Stage 3 core engineered genes (chicken / cow / sheep) ----
    public static final String CRYSTAL = "crystal";
    public static final String ARMOR = "armor";
    public static final String GIANT = "giant";
    public static final String GLOW = "glow";
    public static final String SWIFT = "swift";
    public static final String SPIKE = "spike";
    private static final Set<String> CORE_GENE_IDS = Set.of(
            CRYSTAL, ARMOR, GIANT, GLOW, SWIFT, SPIKE);

    // ---- Stage 13 transgenic variant genes (one host species each; obtainable by crafting, editing and mutation) ----
    public static final String LUMINOUS = "luminous";
    public static final String THORN_ARMOR = "thorn_armor";
    public static final String FROST_ADAPTATION = "frost_adaptation";
    public static final Set<String> STAGE13_GENE_IDS = Set.of(LUMINOUS, THORN_ARMOR, FROST_ADAPTATION);

    // volatile: read by GeneRegistry.ensureBootstrapped without holding the GeneCatalog monitor
    private static volatile boolean bootstrapped = false;

    static {
        // Stage 19: foundation registry gets its built-in gene library from this catalog.
        GeneRegistry.setBootstrapper(GeneCatalog::bootstrapGenes);
        bootstrapGenes();
        // Complete the foundation bootstrap once and capture the immutable core baseline.
        GeneRegistry.size();
    }

    private GeneCatalog() {
    }

    /**
     * Registers all built-in genes (21 legacy + 27 v1.0 P1) into the legacy map and registry.
     * Idempotent: the foundation bootstrapper may call it while this class is still initializing.
     */
    private static synchronized void bootstrapGenes() {
        if (bootstrapped) {
            return;
        }
        bootstrapped = true;
        // ---------------- natural genes ----------------
        register(new Gene(CHICKEN_FEATHER, SPECIES_CHICKEN, GeneType.PHYSICAL, Set.of(), Set.of(COW_HIDE, TOXIC_SPINES), 420, 0xF2E8D0, false)
                .withMetadata(GeneMetadata.of()
                        .effect("mob_effect", "slow_falling", 0.0f, "pulse")
                        .appearance("feather")));
        register(new Gene(CHICKEN_LAY_EGG, SPECIES_CHICKEN, GeneType.PRODUCTION, Set.of(), Set.of(), 310, 0xFFE9A8, false)
                .withMetadata(GeneMetadata.of().ability("lay_egg")));
        register(new Gene(COW_MILK, SPECIES_COW, GeneType.PRODUCTION, Set.of(), Set.of(), 560, 0xFAFAFA, false)
                .withMetadata(GeneMetadata.of().ability("milk_production")));
        register(new Gene(COW_HIDE, SPECIES_COW, GeneType.PHYSICAL, Set.of(), Set.of(CHICKEN_FEATHER), 680, 0x9C6B3F, false)
                .withMetadata(GeneMetadata.of()
                        .effect("attribute", "max_health", 4.0f, "")
                        .effect("attribute", "knockback_resistance", 0.20f, "")
                        .appearance("hide")));
        // sheep wool cannot be hosted by chickens (compatibility example)
        register(new Gene(SHEEP_WOOL, SPECIES_SHEEP, GeneType.PRODUCTION, Set.of(SPECIES_COW, SPECIES_SHEEP, SPECIES_HORSE, SPECIES_VILLAGER,
                SPECIES_THORN_COW, SPECIES_FROST_CRYSTAL_SHEEP,
                SPECIES_FROSTHORN_RAM, SPECIES_EMBERBACK_BOAR, SPECIES_CRYSTALBACK_BORER), Set.of(), 740, 0xE8E8E8, false)
                .withMetadata(GeneMetadata.of().ability("wool_growth")));
        register(new Gene(HORSE_SPEED, SPECIES_HORSE, GeneType.PHYSICAL, Set.of(), Set.of(), 830, 0xC98A4B, false)
                .withMetadata(GeneMetadata.of().effect("attribute", "movement_speed", 0.35f, "")));
        register(new Gene(HORSE_JUMP, SPECIES_HORSE, GeneType.PHYSICAL, Set.of(), Set.of(), 610, 0xB06A3C, false)
                .withMetadata(GeneMetadata.of().effect("attribute", "jump_strength", 0.12f, "")));
        register(new Gene(VILLAGER_TRADE, SPECIES_VILLAGER, GeneType.BEHAVIOR, Set.of(), Set.of(), 900, 0x5FA85F, false)
                .withMetadata(GeneMetadata.of().ability("trade")));

        // ---------------- Stage 3 engineered core genes ----------------
        // Shared by chicken, cow and sheep; v1.0 planning extension appends original species
        // compatibility only (no legacy effect or legacy conflict is removed).
        // Crystal + Glow may coexist; Armor + Spike may coexist.
        // Armor conflicts with Swift: an armored animal can carry Swift without expressing it,
        // and offspring that lose Armor can express Swift again.
        // v1.0 adds new conflict counterparts: Armor/Emergency Molt, Giant/Miniature and
        // Glow/Translucent skin.
        Set<String> crystalSpecies = Set.of(SPECIES_CHICKEN, SPECIES_COW, SPECIES_SHEEP,
                SPECIES_LUMINOUS_CHICKEN, SPECIES_THORN_COW, SPECIES_FROST_CRYSTAL_SHEEP,
                SPECIES_FROSTHORN_RAM, SPECIES_EMBERBACK_BOAR, SPECIES_CRYSTALBACK_BORER);
        Set<String> armorSpecies = Set.of(SPECIES_CHICKEN, SPECIES_COW, SPECIES_SHEEP,
                SPECIES_LUMINOUS_CHICKEN, SPECIES_THORN_COW, SPECIES_FROST_CRYSTAL_SHEEP,
                SPECIES_EMBERBACK_BOAR, SPECIES_CRYSTALBACK_BORER);
        Set<String> giantSpecies = Set.of(SPECIES_CHICKEN, SPECIES_COW, SPECIES_SHEEP,
                SPECIES_LUMINOUS_CHICKEN, SPECIES_THORN_COW, SPECIES_FROST_CRYSTAL_SHEEP,
                SPECIES_FROSTHORN_RAM, SPECIES_EMBERBACK_BOAR, SPECIES_CRYSTALBACK_BORER);
        Set<String> glowSpecies = Set.of(SPECIES_CHICKEN, SPECIES_COW, SPECIES_SHEEP,
                SPECIES_LUMINOUS_CHICKEN, SPECIES_THORN_COW, SPECIES_FROST_CRYSTAL_SHEEP,
                SPECIES_LUMEN_WEAVER, SPECIES_CRYSTALBACK_BORER);
        Set<String> spikeSpecies = Set.of(SPECIES_CHICKEN, SPECIES_COW, SPECIES_SHEEP,
                SPECIES_LUMINOUS_CHICKEN, SPECIES_THORN_COW, SPECIES_FROST_CRYSTAL_SHEEP,
                SPECIES_EMBERBACK_BOAR, SPECIES_CRYSTALBACK_BORER);
        register(new Gene(CRYSTAL, SPECIES_ENGINEERED, GeneType.PHYSICAL, crystalSpecies, Set.of(), 860, 0x38BDF8, false)
                .withMetadata(GeneMetadata.of().asMutationCandidate()
                        .appearance("crystal")
                        .production("mineral_crystallization", "crystal_nucleation_enzyme",
                                "minecraft:amethyst_shard", 1, 600, 2, "any")));
        register(new Gene(ARMOR, SPECIES_ENGINEERED, GeneType.PHYSICAL, armorSpecies, Set.of(SWIFT, EMERGENCY_MOLT), 940, 0x94A3B8, false)
                .withMetadata(GeneMetadata.of().asMutationCandidate()
                        .effect("attribute", "armor", 6.0f, "growth_scaled")
                        .effect("attribute", "armor_toughness", 4.0f, "growth_scaled")
                        .effect("attribute", "knockback_resistance", 0.25f, "growth_scaled")
                        .appearance("armor")));
        register(new Gene(GIANT, SPECIES_ENGINEERED, GeneType.PHYSICAL, giantSpecies, Set.of(MINIATURE), 1120, 0xF59E0B, false)
                .withMetadata(GeneMetadata.of().asMutationCandidate()
                        .effect("attribute", "max_health", 0.50f, "multiplied_base_growth_scaled")
                        .effect("metabolism", "nutrient_demand", 0.25f, "")
                        .appearance("giant")));
        register(new Gene(GLOW, SPECIES_ENGINEERED, GeneType.PHYSICAL, glowSpecies, Set.of(TRANSLUCENT_SKIN), 780, 0x5EEAD4, false)
                .withMetadata(GeneMetadata.of().asMutationCandidate()
                        .effect("mob_effect", "glowing", 0.0f, "pulse")
                        .effect("metabolism", "energy_demand", 0.05f, "")
                        .appearance("glow")));
        // swift conflicts with armor
        register(new Gene(SWIFT, SPECIES_ENGINEERED, GeneType.PHYSICAL, Set.of(), Set.of(ARMOR), 700, 0x22D3EE, false)
                .withMetadata(GeneMetadata.of().asMutationCandidate()
                        .effect("attribute", "movement_speed", 0.30f, "growth_scaled")));
        register(new Gene(SPIKE, SPECIES_ENGINEERED, GeneType.PHYSICAL, spikeSpecies, Set.of(), 1020, 0xE7D8B8, false)
                .withMetadata(GeneMetadata.of().asMutationCandidate()
                        .effect("attribute", "armor", 4.0f, "growth_scaled")
                        .appearance("spike")));

        // ---------------- Stage 13 native mutant species genes ----------------
        // Each gene is now the natural signature gene of one of the original three native species
        // and stays obtainable from that species' dedicated sample/extraction recipe, gene editing
        // and the existing mutation pool. All carried genes express unless conflict-suppressed.
        register(new Gene(LUMINOUS, SPECIES_LUMINOUS_CHICKEN, GeneType.PHYSICAL, Set.of(), Set.of(TRANSLUCENT_SKIN), 840, 0x9DFF57, false)
                .withMetadata(GeneMetadata.of().asMutationCandidate()
                        .ability("luminous_night_glow")
                        .appearance("luminous")
                        .environment(EnvironmentRequirement.light("dim_light", 0.0f, 10.0f))
                        .production("photoprotein_secretion", "luminous_photoprotein",
                                "minecraft:glow_ink_sac", 1, 500, 2, "dim_light")));
        register(new Gene(THORN_ARMOR, SPECIES_THORN_COW, GeneType.PHYSICAL, Set.of(), Set.of(), 960, 0xC084FC, false)
                .withMetadata(GeneMetadata.of().asMutationCandidate()
                        .ability("thorn_reflect")
                        .appearance("thorn_armor")));
        register(new Gene(FROST_ADAPTATION, SPECIES_FROST_CRYSTAL_SHEEP, GeneType.PHYSICAL, Set.of(), Set.of(HEAT_TOLERANCE), 900, 0xA5E9FF, false)
                .withMetadata(GeneMetadata.of().asMutationCandidate()
                        .ability("cold_resistance")
                        .appearance("frost")
                        .environment(EnvironmentRequirement.temperature("cold", -0.5f, 0.2f))
                        .production("cryo_enzyme_secretion", "cryo_industrial_enzyme",
                                "genecore:protein_sample_tube", 1, 500, 2, "cold")));

        // ---------------- mutation-only genes ----------------
        register(new Gene(BIOLUMINESCENCE, SPECIES_MUTATION, GeneType.MUTATION, Set.of(), Set.of(TRANSLUCENT_SKIN), 1020, 0x4FE3C1, true)
                .withMetadata(GeneMetadata.of()
                        .effect("mob_effect", "glowing", 0.0f, "pulse")
                        .appearance("bioluminescence")
                        .environment(EnvironmentRequirement.light("dark", 0.0f, 7.0f))
                        .production("biofluorescein_synthesis", "biofluorescein_synthase",
                                "minecraft:glowstone_dust", 1, 600, 2, "dark")));
        register(new Gene(HARDY_CONSTITUTION, SPECIES_MUTATION, GeneType.MUTATION, Set.of(), Set.of(HOLLOW_BONES), 1150, 0xD9574B, true)
                .withMetadata(GeneMetadata.of()
                        .effect("attribute", "max_health", 6.0f, "")
                        .effect("attribute", "knockback_resistance", 0.35f, "")
                        .ability("hardy")));
        register(new Gene(HYPER_METABOLISM, SPECIES_MUTATION, GeneType.MUTATION, Set.of(), Set.of(), 1250, 0xFF9A3C, true)
                .withMetadata(GeneMetadata.of()
                        .effect("attribute", "movement_speed", 0.12f, "")
                        .effect("mob_effect", "regeneration", 0.0f, "pulse")
                        .effect("metabolism", "rate", 0.50f, "")
                        .effect("metabolism", "energy_demand", 0.25f, "")
                        .production("thermostable_enzyme_secretion", "thermostable_industrial_enzyme",
                                "genecore:protein_sample_tube", 2, 400, 4, "any")));
        register(new Gene(TOXIC_SPINES, SPECIES_MUTATION, GeneType.MUTATION, Set.of(), Set.of(CHICKEN_FEATHER, VENOM_FANG), 1380, 0x9B4DFF, true)
                .withMetadata(GeneMetadata.of()
                        .appearance("toxic_spines")
                        .ability("toxic_spines")
                        .production("venom_enzyme_secretion", "venom_industrial_enzyme",
                                "genecore:protein_sample_tube", 1, 500, 2, "any")));
        // Bio-production chamber support genes: photosynthesis turns water into biomass without
        // feed; water fixation removes both the water and feed requirements.
        register(new Gene(PHOTOSYNTHESIS, SPECIES_MUTATION, GeneType.MUTATION, Set.of(), Set.of(), 770, 0x22C55E, true)
                .withMetadata(GeneMetadata.of()
                        .ability("photosynthesis")
                        .production("photosynthetic_biomass", "photosynthetic_biomass_complex",
                                "genecore:bio_mass", 2, 400, 0, "any")));
        register(new Gene(WATER_FIXATION, SPECIES_MUTATION, GeneType.MUTATION, Set.of(), Set.of(), 660, 0x0EA5E9, true)
                .withMetadata(GeneMetadata.of()
                        .ability("water_fixation")));

        // =====================================================================================
        // v1.0 data foundation: 27 new genes (blueprint 2.1.3). All effects are declarative
        // metadata; runtime adapters for the new ability keys arrive in later phases.
        // Empty compatibleSpecies means all nine v1.0 host species.
        // =====================================================================================
        Set<String> ruminantHosts = Set.of(SPECIES_COW, SPECIES_SHEEP, SPECIES_HORSE, SPECIES_VILLAGER,
                SPECIES_THORN_COW, SPECIES_FROST_CRYSTAL_SHEEP,
                SPECIES_FROSTHORN_RAM, SPECIES_EMBERBACK_BOAR);

        // ---- A. appearance / constitution (5) ----
        register(new Gene(MINIATURE, SPECIES_MUTATION, GeneType.MUTATION, Set.of(), Set.of(GIANT), 500, 0xE0B38A, true)
                .withMetadata(GeneMetadata.of()
                        .effect("attribute", "max_health", -0.20f, "multiplied_base")
                        .effect("attribute", "movement_speed", 0.15f, "")
                        .appearance("miniature")));
        register(new Gene(HOLLOW_BONES, SPECIES_CRYSTALBACK_BORER, GeneType.PHYSICAL, Set.of(), Set.of(HARDY_CONSTITUTION), 540, 0xD9CBB8, false)
                .withMetadata(GeneMetadata.of()
                        .effect("attribute", "max_health", -4.0f, "")
                        .effect("attribute", "movement_speed", 0.10f, "")
                        .effect("attribute", "jump_strength", 0.25f, "")
                        .appearance("slender")));
        register(new Gene(CLIMBING_CLAWS, SPECIES_LUMEN_WEAVER, GeneType.PHYSICAL, Set.of(), Set.of(), 650, 0x7DD3FC, false)
                .withMetadata(GeneMetadata.of()
                        .effect("attribute", "movement_speed", -0.10f, "")
                        .ability("wall_climb")
                        .appearance("claws")));
        register(new Gene(AQUATIC_ADAPTATION, SPECIES_MUTATION, GeneType.MUTATION, Set.of(), Set.of(), 730, 0x38BDF8, true)
                .withMetadata(GeneMetadata.of()
                        .effect("attribute", "movement_speed", -0.05f, "")
                        .effect("attribute", "swim_speed", 0.35f, "")
                        .ability("water_breathing")
                        .appearance("fins")));
        register(new Gene(TRANSLUCENT_SKIN, SPECIES_LUMEN_WEAVER, GeneType.PHYSICAL, Set.of(), Set.of(GLOW, LUMINOUS, BIOLUMINESCENCE), 600, 0xBFE9F5, false)
                .withMetadata(GeneMetadata.of()
                        .ability("dim_camouflage")
                        .appearance("translucent")));

        // ---- B. physiology / metabolism / behavior (10) ----
        register(new Gene(RUMINANT_STOMACH, SPECIES_COW, GeneType.METABOLIC, ruminantHosts, Set.of(), 810, 0x86EFAC, false)
                .withMetadata(GeneMetadata.of()
                        .effect("metabolism", "nutrient_demand", -0.30f, "")));
        register(new Gene(RAPID_MATURATION, SPECIES_MUTATION, GeneType.MUTATION, Set.of(), Set.of(), 670, 0xA3E635, true)
                .withMetadata(GeneMetadata.of()
                        .ability("growth_rate")
                        .effect("metabolism", "nutrient_demand", 0.15f, "")));
        register(new Gene(PROLIFIC_BREEDER, SPECIES_SHEEP, GeneType.METABOLIC, ruminantHosts, Set.of(), 760, 0xFDE68A, false)
                .withMetadata(GeneMetadata.of()
                        .ability("litter_size_plus_one")
                        .effect("metabolism", "energy_demand", 0.15f, "")));
        register(new Gene(NOCTURNAL_VISION, SPECIES_LUMEN_WEAVER, GeneType.METABOLIC, Set.of(), Set.of(), 700, 0x818CF8, false)
                .withMetadata(GeneMetadata.of()
                        .effect("mob_effect", "night_vision", 0.0f, "pulse")));
        register(new Gene(HEAT_TOLERANCE, SPECIES_EMBERBACK_BOAR, GeneType.METABOLIC, Set.of(), Set.of(FROST_ADAPTATION), 790, 0xF97316, false)
                .withMetadata(GeneMetadata.of()
                        .ability("heat_resistance")));
        register(new Gene(TOXIN_FILTER, SPECIES_MUTATION, GeneType.MUTATION, Set.of(), Set.of(), 860, 0x84CC16, true)
                .withMetadata(GeneMetadata.of()
                        .ability("poison_immunity")));
        register(new Gene(PHEROMONE_CALL, SPECIES_EMBERBACK_BOAR, GeneType.BEHAVIOR, Set.of(), Set.of(), 620, 0xF472B6, false)
                .withMetadata(GeneMetadata.of()
                        .ability("pheromone_call")));
        register(new Gene(MAGNETIC_SENSE, SPECIES_CRYSTALBACK_BORER, GeneType.BEHAVIOR, Set.of(), Set.of(), 920, 0x22D3EE, false)
                .withMetadata(GeneMetadata.of()
                        .ability("ore_sense")));
        register(new Gene(ADRENAL_GLAND, SPECIES_EMBERBACK_BOAR, GeneType.METABOLIC, Set.of(), Set.of(), 750, 0xFB7185, false)
                .withMetadata(GeneMetadata.of()
                        .ability("adrenaline_rush")
                        .effect("metabolism", "energy_demand", 0.10f, "")));
        register(new Gene(EMERGENCY_MOLT, SPECIES_CRYSTALBACK_BORER, GeneType.PHYSICAL, Set.of(), Set.of(ARMOR), 880, 0xA8A29E, false)
                .withMetadata(GeneMetadata.of()
                        .ability("emergency_molt")));

        // ---- C. production (6) ----
        register(new Gene(SILK_SPINNERET, SPECIES_LUMEN_WEAVER, GeneType.PRODUCTION, Set.of(), Set.of(), 980, 0x5EEAD4, false)
                .withMetadata(GeneMetadata.of()
                        .appearance("silk_spinneret")
                        .production("biofiber_spinning", "silk_fibroin",
                                "genecore:bio_fiber", 1, 500, 2, "any")));
        register(new Gene(BIOMASS_HYPERPLASIA, SPECIES_EMBERBACK_BOAR, GeneType.PRODUCTION, Set.of(), Set.of(), 940, 0xD97706, false)
                .withMetadata(GeneMetadata.of()
                        .production("biomass_growth", "biomass_amplifier",
                                "genecore:bio_mass", 2, 400, 2, "any")));
        register(new Gene(ACID_GLAND, SPECIES_EMBERBACK_BOAR, GeneType.PRODUCTION, Set.of(), Set.of(), 900, 0xBEF264, false)
                .withMetadata(GeneMetadata.of()
                        .production("bile_acid_secretion", "bile_acid_synthase",
                                "minecraft:fermented_spider_eye", 1, 600, 2, "any")));
        register(new Gene(BONE_MINERALIZATION, SPECIES_CRYSTALBACK_BORER, GeneType.PRODUCTION, Set.of(), Set.of(), 1040, 0xE7E5E4, false)
                .withMetadata(GeneMetadata.of()
                        .production("bone_deposition", "osteocalcin_analog",
                                "minecraft:bone", 2, 500, 2, "any")));
        register(new Gene(SULFUR_GLAND, SPECIES_EMBERBACK_BOAR, GeneType.PRODUCTION, Set.of(), Set.of(), 1080, 0xFACC15, false)
                .withMetadata(GeneMetadata.of()
                        .production("sulfur_secretion", "sulfotransferase",
                                "minecraft:gunpowder", 1, 600, 2, "any")));
        register(new Gene(MINERAL_BIOACCUMULATION, SPECIES_CRYSTALBACK_BORER, GeneType.PRODUCTION, Set.of(), Set.of(), 1120, 0x94A3B8, false)
                .withMetadata(GeneMetadata.of()
                        .production("iron_bioaccumulation", "ferritin_binding_protein",
                                "minecraft:iron_nugget", 2, 1000, 2, "any")));

        // ---- D. organ / combat (6) ----
        register(new Gene(SONAR_SAC, SPECIES_LUMEN_WEAVER, GeneType.PHYSICAL, Set.of(), Set.of(), 840, 0xC4B5FD, false)
                .withMetadata(GeneMetadata.of()
                        .ability("echolocation")));
        register(new Gene(ELECTRIC_ORGAN, SPECIES_MUTATION, GeneType.MUTATION, Set.of(), Set.of(), 960, 0x60A5FA, true)
                .withMetadata(GeneMetadata.of()
                        .ability("static_discharge")));
        register(new Gene(VOCAL_SAC, SPECIES_FROSTHORN_RAM, GeneType.PHYSICAL, Set.of(), Set.of(), 720, 0xFCA5A5, false)
                .withMetadata(GeneMetadata.of()
                        .ability("intimidate")));
        register(new Gene(TAIL_CLUB, SPECIES_CRYSTALBACK_BORER, GeneType.PHYSICAL, Set.of(), Set.of(), 1160, 0x78716C, false)
                .withMetadata(GeneMetadata.of()
                        .appearance("armored_tail")
                        .effect("attribute", "attack_damage", 3.0f, "")
                        .effect("attribute", "movement_speed", -0.05f, "")));
        register(new Gene(IMPACT_CUSHION, SPECIES_CRYSTALBACK_BORER, GeneType.PHYSICAL, Set.of(), Set.of(), 680, 0xA5B4FC, false)
                .withMetadata(GeneMetadata.of()
                        .effect("attribute", "knockback_resistance", 0.15f, "")
                        .ability("fall_cushion")));
        register(new Gene(VENOM_FANG, SPECIES_LUMEN_WEAVER, GeneType.PHYSICAL, Set.of(), Set.of(TOXIC_SPINES), 820, 0x7C3AED, false)
                .withMetadata(GeneMetadata.of()
                        .appearance("venom_fangs")
                        .ability("venom_bite")));
    }

    /**
     * Legacy authoring entry point. The built-in library is authored once as {@link Gene} literals
     * during bootstrap, but no legacy map is kept: every register/get/all call reads or writes the
     * single authoritative {@link GeneRegistry}.
     */
    public static synchronized void register(Gene gene) {
        if (gene == null) {
            return;
        }
        GeneRegistry.register(gene.definition());
    }

    /** Adapts an authoritative definition into the legacy read-only {@link Gene} view. */
    public static Gene toGene(GeneDefinition definition) {
        if (definition == null) {
            return null;
        }
        return new Gene(definition.id(), definition.sourceSpecies(),
                GeneType.byKey(definition.category().name()), definition.compatibleSpecies(),
                definition.conflicts(), definition.bandSize(), definition.bandColor(),
                definition.mutationOnly(), definition.metadata());
    }

    /** Resolves a gene by path id or full id ({@code genecore:chicken_feather}). */
    public static Gene get(String id) {
        return toGene(GeneRegistry.get(id));
    }

    public static boolean exists(String id) {
        return GeneRegistry.exists(id);
    }

    public static String normalize(String id) {
        return GeneRegistry.normalize(id);
    }

    public static Collection<Gene> all() {
        List<Gene> list = new ArrayList<>();
        for (GeneDefinition definition : GeneRegistry.all()) {
            list.add(toGene(definition));
        }
        return Collections.unmodifiableList(list);
    }

    public static List<Gene> mutations() {
        List<Gene> list = new ArrayList<>();
        for (GeneDefinition definition : GeneRegistry.mutations()) {
            list.add(toGene(definition));
        }
        return Collections.unmodifiableList(list);
    }

    /** Canonical foundation definition of a gene (resolved through the unified registry). */
    public static GeneDefinition definition(String id) {
        return GeneRegistry.get(id);
    }

    /**
     * Pool used by the 4% random mutation roll during breeding: mutation-only genes plus the six
     * Stage-3 core genes and Stage-13 variant genes. Derived from the unified registry on demand.
     */
    public static List<Gene> mutationPool() {
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
        for (GeneDefinition definition : GeneRegistry.mutations()) {
            ids.add(definition.id());
        }
        ids.addAll(CORE_GENE_IDS);
        ids.addAll(STAGE13_GENE_IDS);
        List<Gene> pool = new ArrayList<>();
        for (String id : ids) {
            Gene gene = get(id);
            if (gene != null) {
                pool.add(gene);
            }
        }
        return pool;
    }

    public static boolean isMutationCandidate(String geneId) {
        Gene gene = get(geneId);
        return gene != null && (gene.mutation() || CORE_GENE_IDS.contains(gene.id())
                || STAGE13_GENE_IDS.contains(gene.id()));
    }

    /** Natural (non-mutation) genes whose source species matches the given entity type id. */
    public static List<Gene> naturalGenesOf(String speciesId) {
        List<Gene> list = new ArrayList<>();
        for (GeneDefinition definition : GeneRegistry.naturalGenesOf(speciesId)) {
            list.add(toGene(definition));
        }
        return list;
    }

    public static int indexOf(String id) {
        return GeneRegistry.indexOf(id);
    }
}
