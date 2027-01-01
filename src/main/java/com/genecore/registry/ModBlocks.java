package com.genecore.registry;

import com.genecore.GeneCore;
import com.genecore.automation.AutomationControllerBlock;
import com.genecore.items.BatteryBlockItem;
import com.genecore.machine.BioProductionChamberBlock;
import com.genecore.machine.MachineBlock;
import com.genecore.machine.MatingChamberBlock;
import com.genecore.machine.MutagenChamberBlock;

import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Machine blocks. Block items are registered in the separate {@link #BLOCK_ITEMS} register
 * (both registers are attached to the mod event bus).
 */
public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(GeneCore.MODID);
    public static final DeferredRegister.Items BLOCK_ITEMS = DeferredRegister.createItems(GeneCore.MODID);

    public static final DeferredBlock<MachineBlock> GENE_EXTRACTOR = machine("gene_extractor");
    public static final DeferredBlock<MachineBlock> PCR_CYCLER = machine("pcr_cycler");
    public static final DeferredBlock<MachineBlock> REVERSE_TRANSCRIPTION_MACHINE = machine("reverse_transcription_machine");
    public static final DeferredBlock<MachineBlock> ELECTROPHORESIS_UNIT = machine("electrophoresis_unit");
    public static final DeferredBlock<MachineBlock> GENE_SCANNER = machine("gene_scanner");
    public static final DeferredBlock<MachineBlock> EMBRYO_CULTURE_CHAMBER = machine("embryo_culture_chamber");
    public static final DeferredBlock<MachineBlock> BIO_GENERATOR = machine("bio_generator");
    public static final DeferredBlock<MachineBlock> BATTERY = battery("battery");
    public static final DeferredBlock<AutomationControllerBlock> AUTOMATION_CONTROLLER = automationController("automation_controller");
    public static final DeferredBlock<BioProductionChamberBlock> BIO_PRODUCTION_CHAMBER = bioProductionChamber("bio_production_chamber");
    public static final DeferredBlock<MutagenChamberBlock> MUTAGEN_CHAMBER = mutagenChamber("mutagen_chamber");
    public static final DeferredBlock<MatingChamberBlock> MATING_CHAMBER = matingChamber("mating_chamber");
    // Registry id kept as cell_culture_chamber for save compatibility; display name is Embryo Editor.
    public static final DeferredBlock<MachineBlock> EMBRYO_EDITOR = machine("cell_culture_chamber");
    public static final DeferredBlock<MachineBlock> DNA_TRANSCRIBER = machine("dna_transcriber");
    public static final DeferredBlock<MachineBlock> PROTEIN_SYNTHESIZER = machine("protein_synthesizer");

    private ModBlocks() {
    }

    private static DeferredBlock<BioProductionChamberBlock> bioProductionChamber(String name) {
        DeferredBlock<BioProductionChamberBlock> block = BLOCKS.registerBlock(name, BioProductionChamberBlock::new, machineProperties());
        BLOCK_ITEMS.registerSimpleBlockItem(name, block);
        return block;
    }

    private static DeferredBlock<MutagenChamberBlock> mutagenChamber(String name) {
        DeferredBlock<MutagenChamberBlock> block = BLOCKS.registerBlock(name, MutagenChamberBlock::new, machineProperties());
        BLOCK_ITEMS.registerSimpleBlockItem(name, block);
        return block;
    }

    private static DeferredBlock<MatingChamberBlock> matingChamber(String name) {
        DeferredBlock<MatingChamberBlock> block = BLOCKS.registerBlock(name, MatingChamberBlock::new, machineProperties());
        BLOCK_ITEMS.registerSimpleBlockItem(name, block);
        return block;
    }

    private static BlockBehaviour.Properties machineProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(3.5f, 6.0f)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops();
    }

    private static DeferredBlock<AutomationControllerBlock> automationController(String name) {
        DeferredBlock<AutomationControllerBlock> block = BLOCKS.registerBlock(name, AutomationControllerBlock::new,
                BlockBehaviour.Properties.of()
                        .mapColor(MapColor.METAL)
                        .strength(3.5f, 6.0f)
                        .sound(SoundType.METAL)
                        .requiresCorrectToolForDrops());
        BLOCK_ITEMS.registerSimpleBlockItem(name, block);
        return block;
    }


    private static DeferredBlock<MachineBlock> machine(String name) {
        DeferredBlock<MachineBlock> block = BLOCKS.registerBlock(name, MachineBlock::new,
                BlockBehaviour.Properties.of()
                        .mapColor(MapColor.METAL)
                        .strength(3.5f, 6.0f)
                        .sound(SoundType.METAL)
                        .requiresCorrectToolForDrops());
        BLOCK_ITEMS.registerSimpleBlockItem(name, block);
        return block;
    }

    /** Battery uses a custom BlockItem so stored FE travels with the item in inventories. */
    private static DeferredBlock<MachineBlock> battery(String name) {
        DeferredBlock<MachineBlock> block = BLOCKS.registerBlock(name, MachineBlock::new,
                BlockBehaviour.Properties.of()
                        .mapColor(MapColor.METAL)
                        .strength(3.5f, 6.0f)
                        .sound(SoundType.METAL)
                        .requiresCorrectToolForDrops());
        BLOCK_ITEMS.register(name, () -> new BatteryBlockItem(block.get(), new Item.Properties().stacksTo(1)));
        return block;
    }
}
