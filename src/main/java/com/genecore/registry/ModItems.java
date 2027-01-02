package com.genecore.registry;

import com.genecore.GeneCore;
import com.genecore.foundation.biology.SampleTubeKind;
import com.genecore.genecore.GeneCatalog;
import com.genecore.items.AutomationComponentItem;
import com.genecore.items.BioContainerItem;
import com.genecore.items.BiologicalExtractItem;
import com.genecore.items.CulturedEmbryoItem;
import com.genecore.items.EmbryoCapsuleItem;
import com.genecore.items.EmbryoItem;
import com.genecore.items.HybridEmbryoItem;
import com.genecore.items.MaturationVialItem;
import com.genecore.items.MutantCreatureEggItem;
import com.genecore.items.MutationCatalystItem;
import com.genecore.items.PortableScannerItem;
import com.genecore.items.SampleItem;
import com.genecore.items.SampleTubeItem;
import com.genecore.items.SamplerItem;
import com.genecore.items.TotipotentCellItem;
import com.genecore.items.TutorialBookItem;

import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(GeneCore.MODID);

    /** The single fixed tutorial book item; all legacy guide/codex/journal ids are aliased here. */
    public static final DeferredItem<TutorialBookItem> TUTORIAL_BOOK = ITEMS.register("tutorial_book",
            () -> new TutorialBookItem(new Item.Properties().stacksTo(1)));

    // ---- lab materials ----
    /**
     * Three independent, fixed sample-tube items sharing the same container class. DNA content is
     * always stored on {@code genecore:dna_sample_tube} via the {@code dna_data} component, no
     * matter whether it holds one gene, multiple genes or a complete genome.
     */
    public static final DeferredItem<SampleTubeItem> DNA_SAMPLE_TUBE = ITEMS.register("dna_sample_tube",
            () -> new SampleTubeItem(SampleTubeKind.DNA, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<SampleTubeItem> RNA_SAMPLE_TUBE = ITEMS.register("rna_sample_tube",
            () -> new SampleTubeItem(SampleTubeKind.RNA, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<SampleTubeItem> PROTEIN_SAMPLE_TUBE = ITEMS.register("protein_sample_tube",
            () -> new SampleTubeItem(SampleTubeKind.PROTEIN, new Item.Properties().stacksTo(16)));
    /** Crude extract from the Gene Extractor; purified into DNA by the Gene Scanner. */
    public static final DeferredItem<BiologicalExtractItem> BIOLOGICAL_EXTRACT = ITEMS.register("biological_extract",
            () -> new BiologicalExtractItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<Item> PCR_PRIMER = ITEMS.registerSimpleItem("pcr_primer");
    public static final DeferredItem<Item> POLYMERASE = ITEMS.registerSimpleItem("polymerase");
    public static final DeferredItem<Item> BUFFER = ITEMS.registerSimpleItem("buffer");
    public static final DeferredItem<Item> REVERSE_TRANSCRIPTASE = ITEMS.registerSimpleItem("reverse_transcriptase");
    public static final DeferredItem<Item> DNA_LIGASE = ITEMS.registerSimpleItem("dna_ligase");
    /** Universal animal feed accepted by all animal-hosting machines. */
    public static final DeferredItem<Item> GENERAL_FEED = ITEMS.registerSimpleItem("general_feed");
    public static final DeferredItem<Item> CULTURE_MEDIUM = ITEMS.registerSimpleItem("culture_medium");
    // v1.0 data-foundation bio-industry resources (textures: item/bio_mass.png, item/bio_fiber.png)
    public static final DeferredItem<Item> BIO_MASS = ITEMS.registerSimpleItem("bio_mass");
    public static final DeferredItem<Item> BIO_FIBER = ITEMS.registerSimpleItem("bio_fiber");

    // v1.0 P2 consolidation: removed guide/journal/codex item ids all resolve to the one tutorial
    // book item. The old research tree, quest journal and codex screens are gone.
    static {
        ITEMS.addAlias(GeneCore.rl("gene_codex"), GeneCore.rl("tutorial_book"));
        ITEMS.addAlias(GeneCore.rl("research_codex"), GeneCore.rl("tutorial_book"));
        ITEMS.addAlias(GeneCore.rl("tutorial_guide"), GeneCore.rl("tutorial_book"));
        ITEMS.addAlias(GeneCore.rl("quest_journal"), GeneCore.rl("tutorial_book"));
        ITEMS.addAlias(GeneCore.rl("quest_scroll"), GeneCore.rl("tutorial_book"));
        // Legacy save migration: removed carrier ids are aliased to the fixed sample-tube ids. Old DNA,
        // cDNA, sequenced DNA and gene-vector stacks become DNA sample tubes (their legacy gene
        // component is read by DnaStacks); old RNA stacks become RNA tubes; old protein stacks become
        // protein tubes. No legacy carrier remains in any current recipe or machine flow.
        ITEMS.addAlias(GeneCore.rl("sample_tube"), GeneCore.rl("dna_sample_tube"));
        ITEMS.addAlias(GeneCore.rl("dna"), GeneCore.rl("dna_sample_tube"));
        ITEMS.addAlias(GeneCore.rl("cdna"), GeneCore.rl("dna_sample_tube"));
        ITEMS.addAlias(GeneCore.rl("sequenced_dna"), GeneCore.rl("dna_sample_tube"));
        ITEMS.addAlias(GeneCore.rl("gene_vector"), GeneCore.rl("dna_sample_tube"));
        ITEMS.addAlias(GeneCore.rl("rna"), GeneCore.rl("rna_sample_tube"));
        ITEMS.addAlias(GeneCore.rl("protein"), GeneCore.rl("protein_sample_tube"));
        // Legacy vanilla-host sample ids are no longer provided: only the naturally occurring
        // mutant species keep independent biological samples in the current data pack.
        // Legacy base-embryo aliases stay so existing vanilla-species embryos still resolve.
        ITEMS.addAlias(GeneCore.rl("chicken_embryo"), GeneCore.rl("embryo"));
        ITEMS.addAlias(GeneCore.rl("cow_embryo"), GeneCore.rl("embryo"));
        ITEMS.addAlias(GeneCore.rl("sheep_embryo"), GeneCore.rl("embryo"));
        ITEMS.addAlias(GeneCore.rl("horse_embryo"), GeneCore.rl("embryo"));
        ITEMS.addAlias(GeneCore.rl("villager_embryo"), GeneCore.rl("embryo"));
        // Removed Stage-3/Stage-13 standalone gene-injector items: old stacks resolve to the unified DNA
        // sample tube item (content is not recoverable through an id alias; see migration report).
        for (String legacyGene : new String[]{"gene_crystal", "gene_armor", "gene_giant", "gene_glow",
                "gene_swift", "gene_spike", "luminous_gene", "thorn_armor_gene", "frost_adaptation_gene"}) {
            ITEMS.addAlias(GeneCore.rl(legacyGene), GeneCore.rl("dna_sample_tube"));
        }
    }

    // ---- Stage 3 core gene items (icons: textures/item/gene_*.png) ----

    // ---- biological samples ----
    /**
     * Only naturally occurring mutant species (the original three plus the four later native
     * species) have independent biological sample items. Vanilla hosts no longer provide samples.
     */
    public static final DeferredItem<SampleItem> LUMINOUS_CHICKEN_SAMPLE = ITEMS.register("luminous_chicken_sample",
            () -> new SampleItem(new Item.Properties(), GeneCatalog.SPECIES_LUMINOUS_CHICKEN));
    public static final DeferredItem<SampleItem> THORN_COW_SAMPLE = ITEMS.register("thorn_cow_sample",
            () -> new SampleItem(new Item.Properties(), GeneCatalog.SPECIES_THORN_COW));
    public static final DeferredItem<SampleItem> FROST_CRYSTAL_SHEEP_SAMPLE = ITEMS.register("frost_crystal_sheep_sample",
            () -> new SampleItem(new Item.Properties(), GeneCatalog.SPECIES_FROST_CRYSTAL_SHEEP));
    public static final DeferredItem<SampleItem> FROSTHORN_RAM_SAMPLE = ITEMS.register("frosthorn_ram_sample",
            () -> new SampleItem(new Item.Properties(), GeneCatalog.SPECIES_FROSTHORN_RAM));
    public static final DeferredItem<SampleItem> EMBERBACK_BOAR_SAMPLE = ITEMS.register("emberback_boar_sample",
            () -> new SampleItem(new Item.Properties(), GeneCatalog.SPECIES_EMBERBACK_BOAR));
    public static final DeferredItem<SampleItem> CRYSTALBACK_BORER_SAMPLE = ITEMS.register("crystalback_borer_sample",
            () -> new SampleItem(new Item.Properties(), GeneCatalog.SPECIES_CRYSTALBACK_BORER));
    public static final DeferredItem<SampleItem> LUMEN_WEAVER_SAMPLE = ITEMS.register("lumen_weaver_sample",
            () -> new SampleItem(new Item.Properties(), GeneCatalog.SPECIES_LUMEN_WEAVER));
    public static final DeferredItem<DeferredSpawnEggItem> LUMINOUS_CHICKEN_SPAWN_EGG = ITEMS.register("luminous_chicken_spawn_egg",
            () -> new DeferredSpawnEggItem(() -> ModEntities.LUMINOUS_CHICKEN.get(), 0x2F7F6E, 0x9DFF57, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> THORN_COW_SPAWN_EGG = ITEMS.register("thorn_cow_spawn_egg",
            () -> new DeferredSpawnEggItem(() -> ModEntities.THORN_COW.get(), 0x5B4B5A, 0xC084FC, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> FROST_CRYSTAL_SHEEP_SPAWN_EGG = ITEMS.register("frost_crystal_sheep_spawn_egg",
            () -> new DeferredSpawnEggItem(() -> ModEntities.FROST_CRYSTAL_SHEEP.get(), 0xBFE9FF, 0x67E8F9, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> FROSTHORN_RAM_SPAWN_EGG = ITEMS.register("frosthorn_ram_spawn_egg",
            () -> new DeferredSpawnEggItem(() -> ModEntities.FROSTHORN_RAM.get(), 0x9FD8FF, 0x3E6FA8, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> EMBERBACK_BOAR_SPAWN_EGG = ITEMS.register("emberback_boar_spawn_egg",
            () -> new DeferredSpawnEggItem(() -> ModEntities.EMBERBACK_BOAR.get(), 0xB84A2A, 0xF2A65A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> CRYSTALBACK_BORER_SPAWN_EGG = ITEMS.register("crystalback_borer_spawn_egg",
            () -> new DeferredSpawnEggItem(() -> ModEntities.CRYSTALBACK_BORER.get(), 0x5C4A8F, 0xB79CFF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> LUMEN_WEAVER_SPAWN_EGG = ITEMS.register("lumen_weaver_spawn_egg",
            () -> new DeferredSpawnEggItem(() -> ModEntities.LUMEN_WEAVER.get(), 0x2F6F70, 0xF2E97A, new Item.Properties()));

    // ---- embryos ----
    /**
     * One unified base-embryo item for all regular hosts; the species id lives in the
     * {@code genecore:species} data component, mirroring the unified DNA sample tube.
     */
    public static final DeferredItem<EmbryoItem> EMBRYO = ITEMS.register("embryo",
            () -> new EmbryoItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<CulturedEmbryoItem> CULTURED_EMBRYO = ITEMS.registerItem("cultured_embryo", CulturedEmbryoItem::new);
    /** Stage 5 optional Embryo Incubator material (texture: item/embryo_capsule.png). */
    public static final DeferredItem<EmbryoCapsuleItem> EMBRYO_CAPSULE = ITEMS.registerItem("embryo_capsule", EmbryoCapsuleItem::new);
    // ---- tools ----
    public static final DeferredItem<SamplerItem> SAMPLER = ITEMS.registerItem("sampler", SamplerItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<PortableScannerItem> PORTABLE_SCANNER = ITEMS.registerItem("portable_scanner", PortableScannerItem::new,
            new Item.Properties().stacksTo(1));

    // ---- Stage 8 growth monitor tools (textures + item models from Stage 8 package) ----
    public static final DeferredItem<MaturationVialItem> MATURATION_VIAL = ITEMS.registerItem("maturation_vial",
            MaturationVialItem::new, new Item.Properties().stacksTo(16));

    // ---- Stage 9 automation components (item textures present) ----
    public static final DeferredItem<AutomationComponentItem> ROUTING_CHIP = ITEMS.registerItem("routing_chip",
            props -> new AutomationComponentItem(props, "tooltip.genecore.automation.routing_chip"),
            new Item.Properties().stacksTo(16));
    public static final DeferredItem<AutomationComponentItem> ITEM_FILTER_MODULE = ITEMS.registerItem("item_filter_module",
            props -> new AutomationComponentItem(props, "tooltip.genecore.automation.item_filter_module"),
            new Item.Properties().stacksTo(16));
    public static final DeferredItem<AutomationComponentItem> ENERGY_RELAY = ITEMS.registerItem("energy_relay",
            props -> new AutomationComponentItem(props, "tooltip.genecore.automation.energy_relay"),
            new Item.Properties().stacksTo(16));
    public static final DeferredItem<AutomationComponentItem> AUTOMATION_BLUEPRINT = ITEMS.registerItem("automation_blueprint",
            props -> new AutomationComponentItem(props, "tooltip.genecore.automation.automation_blueprint"),
            new Item.Properties().stacksTo(16));

    // ---- Stage 10 mutation item ----
    public static final DeferredItem<AutomationComponentItem> MUTATION_SAMPLE = ITEMS.registerItem("mutation_sample",
            props -> new AutomationComponentItem(props, "tooltip.genecore.mutation_sample"),
            new Item.Properties().stacksTo(16));

    // ---- Stage 12 legacy inert hybrid embryo (uncraftable and hidden; kept for old save decoding) ----
    /** Legacy inert item kept only so old saves containing it still decode; uncraftable and hidden. */
    public static final DeferredItem<HybridEmbryoItem> HYBRID_EMBRYO =
            ITEMS.registerItem("hybrid_embryo", HybridEmbryoItem::new,
                    new Item.Properties().stacksTo(1));

    // ---- Stage 13 mutant creature items (art textures present) ----
    public static final DeferredItem<MutantCreatureEggItem> MUTANT_CREATURE_EGG = ITEMS.registerItem("mutant_creature_egg",
            MutantCreatureEggItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<MutationCatalystItem> MUTATION_CATALYST = ITEMS.registerItem("mutation_catalyst",
            MutationCatalystItem::new, new Item.Properties().stacksTo(16));

    // ---- Stage 14 energy cell (calibrator chain removed in v1.0 P2) ----
    public static final DeferredItem<Item> ENERGY_CELL = ITEMS.registerSimpleItem("energy_cell");

    // ---- Stage 20 unified living systems items (organ sample removed in v1.0 P2) ----
    public static final DeferredItem<BioContainerItem> BIO_CONTAINER = ITEMS.register(
            "bio_container", () -> new BioContainerItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<TotipotentCellItem> TOTIPOTENT_CELL = ITEMS.register(
            "totipotent_cell", () -> new TotipotentCellItem(new Item.Properties().stacksTo(1)));

    private ModItems() {
    }

    /**
     * Returns the dedicated sample item for a naturally occurring mutant species id, or null.
     * Vanilla hosts return null because they no longer carry biological samples.
     */
    public static Item sampleForSpecies(String speciesId) {
        return switch (speciesId) {
            case GeneCatalog.SPECIES_LUMINOUS_CHICKEN -> LUMINOUS_CHICKEN_SAMPLE.get();
            case GeneCatalog.SPECIES_THORN_COW -> THORN_COW_SAMPLE.get();
            case GeneCatalog.SPECIES_FROST_CRYSTAL_SHEEP -> FROST_CRYSTAL_SHEEP_SAMPLE.get();
            case GeneCatalog.SPECIES_FROSTHORN_RAM -> FROSTHORN_RAM_SAMPLE.get();
            case GeneCatalog.SPECIES_EMBERBACK_BOAR -> EMBERBACK_BOAR_SAMPLE.get();
            case GeneCatalog.SPECIES_CRYSTALBACK_BORER -> CRYSTALBACK_BORER_SAMPLE.get();
            case GeneCatalog.SPECIES_LUMEN_WEAVER -> LUMEN_WEAVER_SAMPLE.get();
            default -> null;
        };
    }
}

