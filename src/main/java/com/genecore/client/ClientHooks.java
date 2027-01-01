package com.genecore.client;

import com.genecore.genecore.GrowthSnapshot;

import net.minecraft.client.Minecraft;

/** Entry points called from common code only when running on the physical client. */
public final class ClientHooks {
    private ClientHooks() {
    }

    public static void openTutorialBook() {
        Minecraft.getInstance().setScreen(new TutorialBookScreen());
    }

    /** Stage 8: opens the read-only growth monitor for a server-produced snapshot. */
    public static void openGrowthMonitor(GrowthSnapshot snapshot) {
        Minecraft.getInstance().setScreen(new GrowthMonitorScreen(snapshot));
    }
}
