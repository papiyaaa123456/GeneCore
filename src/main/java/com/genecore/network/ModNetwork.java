package com.genecore.network;

import com.genecore.automation.AutomationControllerBlockEntity;
import com.genecore.automation.AutomationControllerMenu;
import com.genecore.automation.AutomationSideMode;
import com.genecore.machine.BioProductionChamberBlockEntity;
import com.genecore.machine.MachineMenu;
import com.genecore.machine.MatingChamberBlockEntity;
import com.genecore.machine.MatingChamberMenu;
import com.genecore.machine.MutagenChamberBlockEntity;
import com.genecore.machine.MutagenChamberMenu;
import com.genecore.registry.ModMenus;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private ModNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(AutomationSidePayload.TYPE, AutomationSidePayload.STREAM_CODEC, ModNetwork::handleAutomationSide);
        registrar.playToServer(Stage20ChamberActionPayload.TYPE, Stage20ChamberActionPayload.STREAM_CODEC,
                ModNetwork::handleStage20ChamberAction);
        registrar.playToClient(GrowthInfoPayload.TYPE, GrowthInfoPayload.STREAM_CODEC, ModNetwork::handleGrowthInfo);
        // Research unlock/tree, codex sync, quest journal, energy calibrator, hybrid analyzer,
        // DNA editor and the removed integration diagnostic console payloads are no longer registered.
        // The tutorial book is a static client/server catalog and needs no packet round-trip.
    }

    private static void handleStage20ChamberAction(Stage20ChamberActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (payload.machine() == Stage20ChamberActionPayload.MACHINE_MUTAGEN
                    && player.containerMenu instanceof MutagenChamberMenu menu
                    && menu.getPos().equals(payload.pos())
                    && menu.stillValid(player)
                    && player.level().getBlockEntity(payload.pos()) instanceof MutagenChamberBlockEntity chamber) {
                chamber.handleAction(payload.action(), player);
            } else if (payload.machine() == Stage20ChamberActionPayload.MACHINE_MATING
                    && player.containerMenu instanceof MatingChamberMenu menu
                    && menu.getPos().equals(payload.pos())
                    && menu.stillValid(player)
                    && player.level().getBlockEntity(payload.pos()) instanceof MatingChamberBlockEntity chamber) {
                chamber.handleAction(payload.action(), player);
            } else if (payload.machine() == Stage20ChamberActionPayload.MACHINE_BIO_PRODUCTION
                    && player.containerMenu instanceof MachineMenu menu
                    && menu.getType() == ModMenus.BIO_PRODUCTION_CHAMBER.get()
                    && menu.getPos().equals(payload.pos())
                    && menu.stillValid(player)
                    && player.level().getBlockEntity(payload.pos()) instanceof BioProductionChamberBlockEntity chamber) {
                chamber.handleAction(payload.action(), player);
            }
        });
    }

    private static void handleAutomationSide(AutomationSidePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player
                    && player.containerMenu instanceof AutomationControllerMenu menu
                    && menu.getPos().equals(payload.pos())
                    && menu.stillValid(player)
                    && player.level().getBlockEntity(payload.pos()) instanceof AutomationControllerBlockEntity controller) {
                if (payload.direction() < 0 || payload.direction() >= Direction.values().length) {
                    return;
                }
                Direction direction = Direction.from3DDataValue(payload.direction());
                controller.setSideMode(direction, AutomationSideMode.fromOrdinal(payload.modeOrdinal()));
            }
        });
    }

    private static void handleGrowthInfo(GrowthInfoPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.genecore.client.ClientHooks.openGrowthMonitor(payload.snapshot()));
    }
}
