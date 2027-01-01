package com.genecore.client;

import com.genecore.GeneCore;
import com.genecore.compat.TextOverrides;
import com.genecore.client.model.CrystalbackBorerModel;
import com.genecore.client.model.EmberbackBoarModel;
import com.genecore.client.model.FrosthornRamModel;
import com.genecore.client.model.GeneAccessoryModel;
import com.genecore.client.model.LumenWeaverModel;
import com.genecore.client.model.MutantChickenModel;
import com.genecore.client.model.MutantCowModel;
import com.genecore.client.model.MutantSheepModel;
import com.genecore.client.renderer.CrystalbackBorerRenderer;
import com.genecore.client.renderer.EmberbackBoarRenderer;
import com.genecore.client.renderer.FrosthornRamRenderer;
import com.genecore.client.renderer.GeneHorseRenderer;
import com.genecore.client.renderer.GeneVillagerRenderer;
import com.genecore.client.renderer.LumenWeaverRenderer;
import com.genecore.client.renderer.MutantChickenRenderer;
import com.genecore.client.renderer.MutantCowRenderer;
import com.genecore.client.renderer.MutantSheepRenderer;
import com.genecore.registry.ModEntities;
import com.genecore.registry.ModMenus;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** Client-only registration: machine screens, mutant mob models/renderers and genetic overlay layers. */
public final class ClientSetup {
    private ClientSetup() {
    }

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(ClientSetup::onRegisterMenuScreens);
        modEventBus.addListener(ClientSetup::onRegisterLayerDefinitions);
        modEventBus.addListener(ClientSetup::onRegisterRenderers);
        modEventBus.addListener(ClientSetup::onAddLayers);
        NeoForge.EVENT_BUS.addListener(ClientSetup::onItemTooltip);
    }

    private static void onItemTooltip(ItemTooltipEvent event) {
        TextOverrides.resolveAll(event.getToolTip());
    }

    private static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.AUTOMATION_CONTROLLER.get(), AutomationControllerScreen::new);
        event.register(ModMenus.GENE_EXTRACTOR.get(), MachineScreen::new);
        event.register(ModMenus.PCR_CYCLER.get(), MachineScreen::new);
        event.register(ModMenus.REVERSE_TRANSCRIPTION.get(), MachineScreen::new);
        event.register(ModMenus.ELECTROPHORESIS.get(), MachineScreen::new);
        event.register(ModMenus.GENE_SCANNER.get(), MachineScreen::new);
        event.register(ModMenus.EMBRYO_CULTURE.get(), MachineScreen::new);
        event.register(ModMenus.BIO_GENERATOR.get(), MachineScreen::new);
        event.register(ModMenus.BATTERY.get(), MachineScreen::new);
        event.register(ModMenus.BIO_PRODUCTION_CHAMBER.get(), BioProductionChamberScreen::new);
        event.register(ModMenus.EMBRYO_EDITOR.get(), EmbryoEditorScreen::new);
        event.register(ModMenus.MUTAGEN_CHAMBER.get(), MutagenChamberScreen::new);
        event.register(ModMenus.MATING_CHAMBER.get(), MatingChamberScreen::new);
        event.register(ModMenus.DNA_TRANSCRIBER.get(), BiologicalDeviceScreen::new);
        event.register(ModMenus.PROTEIN_SYNTHESIZER.get(), BiologicalDeviceScreen::new);
    }

    private static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(MutantChickenModel.LAYER, MutantChickenModel::createBodyLayer);
        event.registerLayerDefinition(MutantCowModel.LAYER, MutantCowModel::createBodyLayer);
        event.registerLayerDefinition(MutantSheepModel.LAYER, MutantSheepModel::createBodyLayer);
        event.registerLayerDefinition(FrosthornRamRenderer.LAYER, FrosthornRamModel::createBodyLayer);
        event.registerLayerDefinition(EmberbackBoarRenderer.LAYER, EmberbackBoarModel::createBodyLayer);
        event.registerLayerDefinition(CrystalbackBorerRenderer.LAYER, CrystalbackBorerModel::createBodyLayer);
        event.registerLayerDefinition(LumenWeaverRenderer.LAYER, LumenWeaverModel::createBodyLayer);
        event.registerLayerDefinition(GeneAccessoryModel.LAYER, GeneAccessoryModel::createBodyLayer);
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // Replace the vanilla renderers for the three vanilla-hostable species; their models extend
        // the vanilla models and keep legacy vanilla animals with trigger genes working.
        event.registerEntityRenderer(EntityType.CHICKEN, MutantChickenRenderer::new);
        event.registerEntityRenderer(EntityType.COW, MutantCowRenderer::new);
        event.registerEntityRenderer(EntityType.SHEEP, MutantSheepRenderer::new);
        // Horse and villager keep vanilla rendering/layers but add genetic body scaling so
        // giant/miniature/slender genes work on every hostable species.
        event.registerEntityRenderer(EntityType.HORSE, GeneHorseRenderer::new);
        event.registerEntityRenderer(EntityType.VILLAGER, GeneVillagerRenderer::new);
        // Native mutant species reuse the same species models with class-based variant textures.
        event.registerEntityRenderer(ModEntities.LUMINOUS_CHICKEN.get(), MutantChickenRenderer::new);
        event.registerEntityRenderer(ModEntities.THORN_COW.get(), MutantCowRenderer::new);
        event.registerEntityRenderer(ModEntities.FROST_CRYSTAL_SHEEP.get(), MutantSheepRenderer::new);
        event.registerEntityRenderer(ModEntities.FROSTHORN_RAM.get(), FrosthornRamRenderer::new);
        event.registerEntityRenderer(ModEntities.EMBERBACK_BOAR.get(), EmberbackBoarRenderer::new);
        event.registerEntityRenderer(ModEntities.CRYSTALBACK_BORER.get(), CrystalbackBorerRenderer::new);
        event.registerEntityRenderer(ModEntities.LUMEN_WEAVER.get(), LumenWeaverRenderer::new);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        GeneAccessoryModel accessoryModel = new GeneAccessoryModel(
                event.getEntityModels().bakeLayer(GeneAccessoryModel.LAYER));
        // Every living renderer gets both the 2D skin/glow overlay and the 3D accessory geometry,
        // covering vanilla hosts, native mutant species and the embryo editor preview.
        for (EntityType<?> type : event.getEntityTypes()) {
            EntityRenderer<?> renderer = event.getRenderer((EntityType) type);
            if (renderer instanceof LivingEntityRenderer living) {
                GeneOverlayLayer.attach(living);
                GeneAccessoryLayer.attach(living, accessoryModel);
            }
        }
        for (PlayerSkin.Model model : new PlayerSkin.Model[]{PlayerSkin.Model.WIDE, PlayerSkin.Model.SLIM}) {
            EntityRenderer<?> renderer = event.getSkin(model);
            if (renderer instanceof LivingEntityRenderer living) {
                GeneOverlayLayer.attach(living);
                GeneAccessoryLayer.attach(living, accessoryModel);
            }
        }
        GeneCore.LOGGER.info("GeneCore: mutant mob renderers registered and appearance layers attached to all living renderers");
    }
}
