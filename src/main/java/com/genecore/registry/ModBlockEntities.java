package com.genecore.registry;

import com.genecore.GeneCore;
import com.genecore.automation.AutomationControllerBlockEntity;
import com.genecore.machine.BatteryBlockEntity;
import com.genecore.machine.BioGeneratorBlockEntity;
import com.genecore.machine.BioProductionChamberBlockEntity;
import com.genecore.machine.DnaTranscriberBlockEntity;
import com.genecore.machine.ElectrophoresisBlockEntity;
import com.genecore.machine.EmbryoCultureBlockEntity;
import com.genecore.machine.EmbryoEditorBlockEntity;
import com.genecore.machine.GeneExtractorBlockEntity;
import com.genecore.machine.GeneScannerBlockEntity;
import com.genecore.machine.MatingChamberBlockEntity;
import com.genecore.machine.MutagenChamberBlockEntity;
import com.genecore.machine.PcrCyclerBlockEntity;
import com.genecore.machine.ProteinSynthesizerBlockEntity;
import com.genecore.machine.ReverseTranscriptionBlockEntity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, GeneCore.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GeneExtractorBlockEntity>> GENE_EXTRACTOR =
            BLOCK_ENTITIES.register("gene_extractor", () -> BlockEntityType.Builder.of(
                    GeneExtractorBlockEntity::new, ModBlocks.GENE_EXTRACTOR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PcrCyclerBlockEntity>> PCR_CYCLER =
            BLOCK_ENTITIES.register("pcr_cycler", () -> BlockEntityType.Builder.of(
                    PcrCyclerBlockEntity::new, ModBlocks.PCR_CYCLER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReverseTranscriptionBlockEntity>> REVERSE_TRANSCRIPTION_MACHINE =
            BLOCK_ENTITIES.register("reverse_transcription_machine", () -> BlockEntityType.Builder.of(
                    ReverseTranscriptionBlockEntity::new, ModBlocks.REVERSE_TRANSCRIPTION_MACHINE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ElectrophoresisBlockEntity>> ELECTROPHORESIS_UNIT =
            BLOCK_ENTITIES.register("electrophoresis_unit", () -> BlockEntityType.Builder.of(
                    ElectrophoresisBlockEntity::new, ModBlocks.ELECTROPHORESIS_UNIT.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GeneScannerBlockEntity>> GENE_SCANNER =
            BLOCK_ENTITIES.register("gene_scanner", () -> BlockEntityType.Builder.of(
                    GeneScannerBlockEntity::new, ModBlocks.GENE_SCANNER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EmbryoCultureBlockEntity>> EMBRYO_CULTURE_CHAMBER =
            BLOCK_ENTITIES.register("embryo_culture_chamber", () -> BlockEntityType.Builder.of(
                    EmbryoCultureBlockEntity::new, ModBlocks.EMBRYO_CULTURE_CHAMBER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BioGeneratorBlockEntity>> BIO_GENERATOR =
            BLOCK_ENTITIES.register("bio_generator", () -> BlockEntityType.Builder.of(
                    BioGeneratorBlockEntity::new, ModBlocks.BIO_GENERATOR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatteryBlockEntity>> BATTERY =
            BLOCK_ENTITIES.register("battery", () -> BlockEntityType.Builder.of(
                    BatteryBlockEntity::new, ModBlocks.BATTERY.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AutomationControllerBlockEntity>> AUTOMATION_CONTROLLER =
            BLOCK_ENTITIES.register("automation_controller", () -> BlockEntityType.Builder.of(
                    AutomationControllerBlockEntity::new, ModBlocks.AUTOMATION_CONTROLLER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BioProductionChamberBlockEntity>> BIO_PRODUCTION_CHAMBER =
            BLOCK_ENTITIES.register("bio_production_chamber", () -> BlockEntityType.Builder.of(
                    BioProductionChamberBlockEntity::new, ModBlocks.BIO_PRODUCTION_CHAMBER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MutagenChamberBlockEntity>> MUTAGEN_CHAMBER =
            BLOCK_ENTITIES.register("mutagen_chamber", () -> BlockEntityType.Builder.of(
                    MutagenChamberBlockEntity::new, ModBlocks.MUTAGEN_CHAMBER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MatingChamberBlockEntity>> MATING_CHAMBER =
            BLOCK_ENTITIES.register("mating_chamber", () -> BlockEntityType.Builder.of(
                    MatingChamberBlockEntity::new, ModBlocks.MATING_CHAMBER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EmbryoEditorBlockEntity>> EMBRYO_EDITOR =
            BLOCK_ENTITIES.register("cell_culture_chamber", () -> BlockEntityType.Builder.of(
                    EmbryoEditorBlockEntity::new, ModBlocks.EMBRYO_EDITOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DnaTranscriberBlockEntity>> DNA_TRANSCRIBER =
            BLOCK_ENTITIES.register("dna_transcriber", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new DnaTranscriberBlockEntity(ModBlockEntities.DNA_TRANSCRIBER.get(), pos, state),
                    ModBlocks.DNA_TRANSCRIBER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ProteinSynthesizerBlockEntity>> PROTEIN_SYNTHESIZER =
            BLOCK_ENTITIES.register("protein_synthesizer", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new ProteinSynthesizerBlockEntity(ModBlockEntities.PROTEIN_SYNTHESIZER.get(), pos, state),
                    ModBlocks.PROTEIN_SYNTHESIZER.get()).build(null));

    private ModBlockEntities() {
    }
}
