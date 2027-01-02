package com.genecore.registry;

import com.genecore.GeneCore;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModCreativeTab {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, GeneCore.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> GENECORE = TABS.register("genecore", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.genecore"))
            .icon(() -> new ItemStack(ModBlocks.GENE_EXTRACTOR.get()))
            .displayItems((params, output) -> {
                // tutorial book (single consolidated handbook item)
                output.accept(ModItems.TUTORIAL_BOOK.get());

                // machine blocks
                output.accept(ModBlocks.GENE_EXTRACTOR.get());
                output.accept(ModBlocks.PCR_CYCLER.get());
                output.accept(ModBlocks.REVERSE_TRANSCRIPTION_MACHINE.get());
                output.accept(ModBlocks.ELECTROPHORESIS_UNIT.get());
                output.accept(ModBlocks.GENE_SCANNER.get());
                output.accept(ModBlocks.EMBRYO_CULTURE_CHAMBER.get());
                output.accept(ModBlocks.BIO_GENERATOR.get());
                output.accept(ModBlocks.BATTERY.get());
                output.accept(ModBlocks.AUTOMATION_CONTROLLER.get());
                output.accept(ModBlocks.BIO_PRODUCTION_CHAMBER.get());
                output.accept(ModBlocks.MUTAGEN_CHAMBER.get());
                output.accept(ModBlocks.MATING_CHAMBER.get());
                output.accept(ModBlocks.EMBRYO_EDITOR.get());
                output.accept(ModBlocks.DNA_TRANSCRIBER.get());
                output.accept(ModBlocks.PROTEIN_SYNTHESIZER.get());

                // automation components & mutation inputs
                output.accept(ModItems.ROUTING_CHIP.get());
                output.accept(ModItems.ITEM_FILTER_MODULE.get());
                output.accept(ModItems.ENERGY_RELAY.get());
                output.accept(ModItems.AUTOMATION_BLUEPRINT.get());
                output.accept(ModItems.MUTATION_SAMPLE.get());

                // unified living systems items
                output.accept(ModItems.BIO_CONTAINER.get());
                output.accept(ModItems.TOTIPOTENT_CELL.get());

                // mutant creature items (standalone gene injectors were unified into the DNA sample tube)
                // First three native species spawn eggs use the same vanilla spawn-egg template as later species.
                output.accept(ModItems.MUTANT_CREATURE_EGG.get());
                output.accept(ModItems.LUMINOUS_CHICKEN_SPAWN_EGG.get());
                output.accept(ModItems.THORN_COW_SPAWN_EGG.get());
                output.accept(ModItems.FROST_CRYSTAL_SHEEP_SPAWN_EGG.get());
                output.accept(ModItems.MUTATION_CATALYST.get());

                // energy cell (calibrator chain removed)
                output.accept(ModItems.ENERGY_CELL.get());


                // main ingredients
                output.accept(ModItems.PCR_PRIMER.get());
                output.accept(ModItems.POLYMERASE.get());
                output.accept(ModItems.BUFFER.get());
                output.accept(ModItems.REVERSE_TRANSCRIPTASE.get());
                output.accept(ModItems.DNA_LIGASE.get());
                output.accept(ModItems.CULTURE_MEDIUM.get());
                output.accept(ModItems.GENERAL_FEED.get());
                output.accept(ModItems.BIO_MASS.get());
                output.accept(ModItems.BIO_FIBER.get());
                // Three fixed sample-tube items (shared container class, distinct payloads).
                // Single-gene, multi-gene and complete-genome DNA all use dna_sample_tube.
                output.accept(ModItems.DNA_SAMPLE_TUBE.get());
                output.accept(ModItems.RNA_SAMPLE_TUBE.get());
                output.accept(ModItems.PROTEIN_SAMPLE_TUBE.get());
                output.accept(ModItems.BIOLOGICAL_EXTRACT.get());
                output.accept(ModItems.SAMPLER.get());
                output.accept(ModItems.PORTABLE_SCANNER.get());

                // growth monitor tools
                output.accept(ModItems.MATURATION_VIAL.get());

                // animal samples and native-species spawn eggs
                output.accept(ModItems.FROSTHORN_RAM_SPAWN_EGG.get());
                output.accept(ModItems.EMBERBACK_BOAR_SPAWN_EGG.get());
                output.accept(ModItems.CRYSTALBACK_BORER_SPAWN_EGG.get());
                output.accept(ModItems.LUMEN_WEAVER_SPAWN_EGG.get());
                // Only naturally occurring mutant species keep independent biological samples.
                // The shared base embryo is listed untagged: species embryos are crafted from a
                // native species sample, culture medium and an egg.
                output.accept(ModItems.LUMINOUS_CHICKEN_SAMPLE.get());
                output.accept(ModItems.THORN_COW_SAMPLE.get());
                output.accept(ModItems.FROST_CRYSTAL_SHEEP_SAMPLE.get());
                output.accept(ModItems.FROSTHORN_RAM_SAMPLE.get());
                output.accept(ModItems.EMBERBACK_BOAR_SAMPLE.get());
                output.accept(ModItems.CRYSTALBACK_BORER_SAMPLE.get());
                output.accept(ModItems.LUMEN_WEAVER_SAMPLE.get());
                output.accept(ModItems.EMBRYO.get());
                output.accept(ModItems.CULTURED_EMBRYO.get());
                output.accept(ModItems.EMBRYO_CAPSULE.get());
            })
            .build());

    private ModCreativeTab() {
    }
}

