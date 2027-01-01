package com.genecore;

import com.genecore.config.MachineEnergyConfig;
import com.genecore.config.MutantVariantConfig;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.genecore.GeneCoreEvents;
import com.genecore.network.ModNetwork;
import com.genecore.registry.ModAttachments;
import com.genecore.registry.ModBlockEntities;
import com.genecore.registry.ModBlocks;
import com.genecore.registry.ModCreativeTab;
import com.genecore.registry.ModDataComponents;
import com.genecore.registry.ModEntities;
import com.genecore.registry.ModItems;
import com.genecore.registry.ModMenus;
import com.genecore.registry.ModRecipes;
import com.mojang.logging.LogUtils;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(GeneCore.MODID)
public class GeneCore {
    public static final String MODID = "genecore";
    public static final Logger LOGGER = LogUtils.getLogger();

    public GeneCore(IEventBus modEventBus, ModContainer modContainer) {
        // registries
        ModEntities.ENTITIES.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlocks.BLOCK_ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModMenus.MENUS.register(modEventBus);
        ModDataComponents.DATA_COMPONENTS.register(modEventBus);
        ModAttachments.ATTACHMENT_TYPES.register(modEventBus);
        ModRecipes.SERIALIZERS.register(modEventBus);
        ModRecipes.TYPES.register(modEventBus);
        ModCreativeTab.TABS.register(modEventBus);

        // Stage 13 common config (transgenic variant ability tunables).
        // NeoForge defaults every COMMON config to "<modid>-common.toml", so each additional spec
        // needs its own file name or ModConfig registration fails with a config file conflict.
        modContainer.registerConfig(ModConfig.Type.COMMON, MutantVariantConfig.SPEC, "genecore-mutant-variant-common.toml");
        // Machine energy/speed config (calibrator-chain tunables removed in v1.0 P2).
        modContainer.registerConfig(ModConfig.Type.COMMON, MachineEnergyConfig.SPEC, "genecore-machine-energy-common.toml");

        // mod bus listeners
        modEventBus.addListener(GeneCore::registerCapabilities);
        modEventBus.addListener(ModEntities::onRegisterAttributes);
        modEventBus.addListener(ModNetwork::register);
        modEventBus.addListener(GeneCore::onLoadComplete);

        // Stage 22 extension platform: register built-in config metadata so addons can query it;
        // freeze runs after all mods have constructed and registered their addons.
        ExtensionPlatform.getInstance().bootstrapCore();

        // game bus listeners (world spawn stays vanilla; no custom natural-mutation spawn hook)
        NeoForge.EVENT_BUS.register(GeneCoreEvents.class);

        // client-only registration
        if (FMLEnvironment.dist == Dist.CLIENT) {
            com.genecore.client.ClientSetup.init(modEventBus);
        }
        LOGGER.info("GeneCore {} loading ({} genes registered)", MODID, com.genecore.genecore.GeneCatalog.all().size());
    }

    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    private static void onLoadComplete(FMLLoadCompleteEvent event) {
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        platform.freeze();
        LOGGER.info("GeneCore extension platform ready (API {}, {})", com.genecore.api.GeneCoreApi.API_VERSION, platform.summary());
        for (com.genecore.api.Diagnostic diagnostic : platform.diagnostics()) {
            if (diagnostic.isError()) {
                LOGGER.error("GeneCore extension diagnostic: {}", diagnostic);
            } else if (diagnostic.severity() == com.genecore.api.Diagnostic.Severity.WARN) {
                LOGGER.warn("GeneCore extension diagnostic: {}", diagnostic);
            }
        }
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // energy
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.GENE_EXTRACTOR.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.PCR_CYCLER.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.REVERSE_TRANSCRIPTION_MACHINE.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.ELECTROPHORESIS_UNIT.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.GENE_SCANNER.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.EMBRYO_CULTURE_CHAMBER.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.BIO_GENERATOR.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.BATTERY.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.AUTOMATION_CONTROLLER.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.BIO_PRODUCTION_CHAMBER.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.MUTAGEN_CHAMBER.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.MATING_CHAMBER.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.EMBRYO_EDITOR.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.DNA_TRANSCRIBER.get(), (be, side) -> be.getEnergyStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ModBlockEntities.PROTEIN_SYNTHESIZER.get(), (be, side) -> be.getEnergyStorage());

        // item automation (hoppers / pipes)
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.GENE_EXTRACTOR.get(), (be, side) -> be.getAutomationHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.PCR_CYCLER.get(), (be, side) -> be.getAutomationHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.REVERSE_TRANSCRIPTION_MACHINE.get(), (be, side) -> be.getAutomationHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.ELECTROPHORESIS_UNIT.get(), (be, side) -> be.getAutomationHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.GENE_SCANNER.get(), (be, side) -> be.getAutomationHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.EMBRYO_CULTURE_CHAMBER.get(), (be, side) -> be.getAutomationHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.BIO_GENERATOR.get(), (be, side) -> be.getAutomationHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.AUTOMATION_CONTROLLER.get(), (be, side) -> be.getBufferHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.BIO_PRODUCTION_CHAMBER.get(), (be, side) -> be.getAutomationHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.MUTAGEN_CHAMBER.get(), (be, side) -> be.getAutomationHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.MATING_CHAMBER.get(), (be, side) -> be.getAutomationHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.EMBRYO_EDITOR.get(), (be, side) -> be.getAutomationHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.DNA_TRANSCRIBER.get(), (be, side) -> be.getAutomationHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.PROTEIN_SYNTHESIZER.get(), (be, side) -> be.getAutomationHandler());
    }
}

