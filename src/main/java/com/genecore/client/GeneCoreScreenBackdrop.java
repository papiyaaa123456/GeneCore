package com.genecore.client;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Full-screen opaque backdrop for GeneCore' custom code-drawn screens.
 *
 * <p>The Stage 15/16 screens originally overrode {@code renderBackground} with an empty body.
 * That left the world, HUD and any other GUI underneath visible around (and through translucent
 * parts of) the custom panels, which made text and borders hard to read. Every custom screen now
 * paints this opaque lab backdrop first so the screen owns the whole viewport.</p>
 */
final class GeneCoreScreenBackdrop {
    private static final int COL_BASE = 0xFF070D16;
    private static final int COL_TOP_BAND = 0xFF0D1A2B;
    private static final int COL_BOTTOM_BAND = 0xFF0A1422;
    private static final int COL_LINE = 0xFF1C3A52;

    private GeneCoreScreenBackdrop() {
    }

    static void render(GuiGraphics graphics, int width, int height) {
        graphics.fill(0, 0, width, height, COL_BASE);
        int band = Math.max(16, height / 10);
        graphics.fill(0, 0, width, band, COL_TOP_BAND);
        graphics.fill(0, height - band, width, height, COL_BOTTOM_BAND);
        graphics.fill(0, band, width, band + 1, COL_LINE);
        graphics.fill(0, height - band - 1, width, height - band, COL_LINE);
    }

    /** Draws a dark drop shadow and thin frame around a custom panel so its edges stay readable. */
    static void frame(GuiGraphics graphics, int lx, int ty, int w, int h) {
        graphics.fill(lx - 4, ty - 4, lx + w + 4, ty + h + 4, 0xFF05090F);
        graphics.fill(lx - 3, ty - 3, lx + w + 3, ty + h + 3, 0xFF1C3A52);
        graphics.fill(lx - 2, ty - 2, lx + w + 2, ty + h + 2, 0xFF05090F);
    }
}
