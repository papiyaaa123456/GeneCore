package com.genecore.client;

import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.items.GeneCoreStacks;
import com.genecore.machine.EmbryoCultureBlockEntity;
import com.genecore.machine.MachineLayout;
import com.genecore.machine.MachineMenu;
import com.genecore.machine.MachineStatus;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Generic machine screen driven by {@link MachineLayout}. Draws the per-machine background, energy
 * bar, progress bar, status line, tooltips and a dedicated animated visual per machine type.
 */
public class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    private static final int EX = 9, EY = 17, EW = 8, EH = 52;
    private static final int CYAN_MAIN = 0xFF2FB9C9, CYAN_LIGHT = 0xFF9FF3FA, CYAN_DARK = 0xFF1B6F7C;
    private static final int AMBER_MAIN = 0xFFE09A2E, AMBER_LIGHT = 0xFFFFD98A, RED_MAIN = 0xFF8A3A32;
    private static final int SLOT_BORDER = 0xFF3A4E66, SLOT_BG = 0xFF0C141F;

    private final MachineLayout layout;

    public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.layout = menu.getLayout();
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    /** Stage 20 production/culture textures are plain panels; draw slot frames in code for them. */
    private boolean needsDrawnSlotFrames() {
        return this.layout == MachineLayout.BIO_PRODUCTION_CHAMBER
                || this.layout == MachineLayout.EMBRYO_CULTURE;
    }

    private static void slotFrame(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, SLOT_BORDER);
        g.fill(x + 1, y + 1, x + 17, y + 17, SLOT_BG);
    }

    private void drawSlotFrames(GuiGraphics graphics, int x, int y) {
        for (int i = 0; i < this.layout.slotCount(); i++) {
            slotFrame(graphics, x + this.layout.slotX(i) - 1, y + this.layout.slotY(i) - 1);
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slotFrame(graphics, x + 8 + col * 18 - 1, y + 84 + row * 18 - 1);
            }
        }
        for (int col = 0; col < 9; col++) {
            slotFrame(graphics, x + 8 + col * 18 - 1, y + 142 - 1);
        }
    }

    private int progressPercent() {
        return (int) Math.round(100.0 * this.menu.getProgressValue() / (double) this.menu.getMaxProgressValue());
    }

    private double progressRatio() {
        return Math.max(0.0, Math.min(1.0, this.menu.getProgressValue() / (double) this.menu.getMaxProgressValue()));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        // explicit texture dimensions: the GUI PNG is 176x166 (the 7-arg blit overload assumes 256x256)
        graphics.blit(this.layout.texture(), x, y, 0.0F, 0.0F, this.imageWidth, this.imageHeight, this.imageWidth, this.imageHeight);
        if (this.needsDrawnSlotFrames()) {
            this.drawSlotFrames(graphics, x, y);
        }
        if (this.layout == MachineLayout.GENE_EXTRACTOR) {
            // The gene extractor texture only bakes the first output column; the added second
            // column (6 outputs total) gets matching frames drawn in code.
            for (int i = 0; i < this.layout.slotCount(); i++) {
                if (this.layout.slotX(i) >= 140) {
                    slotFrame(graphics, x + this.layout.slotX(i) - 1, y + this.layout.slotY(i) - 1);
                }
            }
        }
        if (this.layout == MachineLayout.EMBRYO_CULTURE) {
            // The plain growth-chamber panel has no baked bar frames; draw them before the fills.
            graphics.fill(x + EX - 1, y + EY - 1, x + EX + EW + 1, y + EY + EH + 1, SLOT_BORDER);
            graphics.fill(x + EX, y + EY, x + EX + EW, y + EY + EH, SLOT_BG);
            int bx = this.layout.barX();
            int by = this.layout.barY();
            graphics.fill(x + bx - 1, y + by - 1, x + bx + this.layout.barW() + 1,
                    y + by + this.layout.barH() + 1, SLOT_BORDER);
            graphics.fill(x + bx, y + by, x + bx + this.layout.barW(),
                    y + by + this.layout.barH(), SLOT_BG);
            if (this.layout.hasWindow()) {
                int wx = this.layout.winX();
                int wy = this.layout.winY();
                graphics.fill(x + wx - 1, y + wy - 1, x + wx + this.layout.winW() + 1,
                        y + wy + this.layout.winH() + 1, SLOT_BORDER);
                graphics.fill(x + wx, y + wy, x + wx + this.layout.winW(),
                        y + wy + this.layout.winH(), SLOT_BG);
            }
        }
        this.drawEnergy(graphics, x, y);
        this.drawProgress(graphics, x, y);
        if (this.layout.hasWindow()) {
            this.drawVisual(graphics, x, y);
        }
    }

    private void drawEnergy(GuiGraphics graphics, int x, int y) {
        int stored = this.menu.getEnergyStored();
        int capacity = this.menu.getEnergyCapacity();
        double ratio = Math.max(0.0, Math.min(1.0, stored / (double) capacity));
        int fill = (int) Math.round(EH * ratio);
        if (fill > 0) {
            int top = y + EY + EH - fill;
            int bottom = y + EY + EH;
            graphics.fill(x + EX, top, x + EX + EW, bottom, CYAN_MAIN);
            graphics.fill(x + EX, top, x + EX + EW, top + 1, CYAN_LIGHT);
            for (int sy = top + 4; sy < bottom; sy += 8) {
                graphics.fill(x + EX, sy, x + EX + EW, sy + 1, CYAN_DARK);
            }
        }
    }

    private void drawProgress(GuiGraphics graphics, int x, int y) {
        double ratio = this.progressRatio();
        int bx = x + this.layout.barX() + 2;
        int by = y + this.layout.barY() + 2;
        int bw = this.layout.barW() - 4;
        int bh = this.layout.barH() - 4;
        boolean generator = this.layout.visual() == MachineLayout.Visual.GENERATOR;
        boolean noEnergy = this.menu.getStatus() == MachineStatus.NO_ENERGY;
        int main = noEnergy ? RED_MAIN : (generator ? AMBER_MAIN : CYAN_MAIN);
        int light = noEnergy ? 0xFFC97A6B : (generator ? AMBER_LIGHT : CYAN_LIGHT);
        if (ratio <= 0.0) {
            return;
        }
        if (this.layout.verticalBar()) {
            int h = Math.max(1, (int) Math.round(bh * ratio));
            graphics.fill(bx, by + bh - h, bx + bw, by + bh, main);
            graphics.fill(bx, by + bh - h, bx + bw, by + bh - h + 1, light);
        } else {
            int w = Math.max(1, (int) Math.round(bw * ratio));
            graphics.fill(bx, by, bx + w, by + bh, main);
            graphics.fill(bx, by, bx + w, by + 1, light);
        }
    }

    // ------------------------------------------------------------------ animated machine visuals
    private void drawVisual(GuiGraphics graphics, int x, int y) {
        int wx = x + this.layout.winX() + 2;
        int wy = y + this.layout.winY() + 2;
        int ww = this.layout.winW() - 4;
        int wh = this.layout.winH() - 4;
        long t = this.minecraft != null && this.minecraft.level != null ? this.minecraft.level.getGameTime() : 0L;
        boolean working = this.menu.getStatus() == MachineStatus.WORKING;
        double ratio = this.progressRatio();
        switch (this.layout.visual()) {
            case PCR -> this.drawPcrVisual(graphics, wx, wy, ww, wh, t, working);
            case RT -> this.drawRtVisual(graphics, wx, wy, ww, wh, t, working);
            case GEL -> this.drawGelVisual(graphics, wx, wy, ww, wh, t, working, ratio);
            case VECTOR -> this.drawVectorVisual(graphics, wx, wy, ww, wh, t, working, ratio);
            case SCANNER -> this.drawScannerVisual(graphics, wx, wy, ww, wh, t, working);
            case EMBRYO -> this.drawEmbryoVisual(graphics, wx, wy, ww, wh, t, working, ratio);
            case INCUBATOR -> this.drawIncubatorVisual(graphics, wx, wy, ww, wh, t, working, ratio);
            case GENERATOR -> this.drawGeneratorVisual(graphics, wx, wy, ww, wh, t, working);
            default -> {
                // EXTRACTOR has no visual window
            }
        }
    }

    private void drawPcrVisual(GuiGraphics graphics, int wx, int wy, int ww, int wh, long t, boolean working) {
        int phaseW = ww / 3;
        int active = working ? (int) ((t / 30L) % 3L) : -1;
        int[] colors = {0xFFE0523E, 0xFFE0A93C, 0xFF35C6D6};
        int[] heights = {8, 5, 6};
        for (int i = 0; i < 3; i++) {
            int px = wx + i * phaseW + 2;
            int ph = heights[i];
            int bottom = wy + wh - 8;
            boolean on = active == i || (!working && active == -1);
            int c = on ? colors[i] : (colors[i] & 0xFFFFFF) | 0x55000000;
            graphics.fill(px, bottom - ph, px + phaseW - 4, bottom, c);
            if (on) {
                graphics.fill(px, bottom - ph, px + phaseW - 4, bottom - ph + 1, 0xFFFFFFFF);
            }
        }
        if (working) {
            int mx = wx + (int) ((t % 90L) / 90.0 * Math.max(1, ww - 2));
            graphics.fill(mx, wy + 1, mx + 2, wy + 5, CYAN_LIGHT);
        }
        graphics.fill(wx, wy + wh - 5, wx + ww, wy + wh - 4, 0xFF22303C);
        int cycles = working ? (int) ((t / 20L) % 6L) : 0;
        for (int i = 0; i < 6; i++) {
            int dx = wx + 3 + i * 8;
            graphics.fill(dx, wy + wh - 3, dx + 5, wy + wh - 1, i < cycles ? CYAN_MAIN : 0xFF243040);
        }
    }

    private void drawRtVisual(GuiGraphics graphics, int wx, int wy, int ww, int wh, long t, boolean working) {
        int rna = working ? 0xFFE0A93C : 0xFF7A5C22;
        for (int i = 0; i < 4; i++) {
            int y0 = wy + 2 + (int) ((t / 4L + i * 7L) % Math.max(1, wh - 4));
            graphics.fill(wx + 3 + (i % 2) * 2, y0, wx + 5 + (i % 2) * 2, y0 + 2, rna);
        }
        int ex = wx + ww / 2 - 4;
        int ey = wy + wh / 2 - 5;
        graphics.fill(ex, ey, ex + 8, ey + 10, working ? 0xFFD6A040 : 0xFF6F5A2A);
        graphics.fill(ex + 1, ey + 1, ex + 3, ey + 3, working ? 0xFFFFE2B0 : 0xFF8A7440);
        int dx = wx + ww - 10;
        graphics.fill(dx, wy + 2, dx + 2, wy + wh - 2, working ? CYAN_LIGHT : 0xFF1E5A66);
        graphics.fill(dx + 5, wy + 2, dx + 7, wy + wh - 2, working ? 0xFF5B82E8 : 0xFF22386E);
        for (int ry = wy + 4; ry < wy + wh - 3; ry += 4) {
            graphics.fill(dx + 2, ry, dx + 5, ry + 1, working ? 0xFF3E8F9C : 0xFF1D3E48);
        }
    }

    private void drawGelVisual(GuiGraphics graphics, int wx, int wy, int ww, int wh, long t, boolean working, double ratio) {
        graphics.fill(wx, wy, wx + ww, wy + wh, 0xFF0E1A29);
        graphics.fill(wx + 3, wy + 1, wx + 7, wy + 2, 0xFFE0523E);
        graphics.fill(wx + ww - 7, wy + 1, wx + ww - 3, wy + 2, 0xFF9AA4AD);
        // ladder lane
        for (int i = 0; i < 5; i++) {
            int ly = Math.min(wy + wh - 4, wy + 6 + i * 8);
            graphics.fill(wx + 5, ly, wx + 9, ly + 2, i % 2 == 0 ? 0xFF9AA4AD : 0xFF5F6A75);
        }
        // running buffer front
        int frontY = working ? wy + 4 + (int) (ratio * (wh - 10)) : wy + wh - 5;
        frontY = Math.max(wy + 3, Math.min(wy + wh - 3, frontY));
        graphics.fill(wx + 11, frontY, wx + ww - 2, frontY + 1, 0x8035C6D6);
        // sample lane: hide the final band until a powered run has made progress or completed
        ItemStack sample = this.menu.slots.get(0).getItem();
        Gene gene = GeneCatalog.get(GeneCoreStacks.geneOf(sample));
        boolean showBand = working || this.menu.getProgressValue() > 0
                || this.menu.getStatus() == MachineStatus.COMPLETE;
        if (gene != null && showBand) {
            int laneX1 = wx + ww / 2 - 9;
            int laneX2 = wx + ww / 2 + 9;
            int finalY = wy + 5 + (int) (gene.bandPosition() * (wh - 13));
            boolean moving = working || this.menu.getProgressValue() > 0;
            int curY = moving ? wy + 4 + (int) (ratio * (finalY - wy - 4)) : finalY;
            curY = Math.max(wy + 3, Math.min(wy + wh - 5, curY));
            int color = 0xFF000000 | gene.bandColor();
            if (working) {
                for (int k = 1; k <= 3; k++) {
                    int sy = Math.max(wy + 3, curY - k * 3);
                    graphics.fill(laneX1 + 3, sy, laneX2 - 3, sy + 1, (gene.bandColor() & 0xFFFFFF) | 0x50000000);
                }
            }
            graphics.fill(laneX1, curY, laneX2, curY + 3, color);
            graphics.fill(laneX1, curY, laneX2, curY + 1, (gene.bandColor() & 0xFFFFFF) | 0xFF000000 | 0x00FFFFFF);
            if (!working || this.menu.getStatus() == MachineStatus.COMPLETE) {
                graphics.fill(laneX1 + 3, curY + 1, laneX2 - 3, curY + 2, 0xFFFFFFFF);
            }
            int smearY = Math.min(wy + wh - 4, curY + 6);
            graphics.fill(laneX1 + 4, smearY, laneX2 - 4, smearY + 1, (gene.bandColor() & 0xFFFFFF) | 0x70000000);
        } else {
            int pulse = (int) (Math.sin(t / 8.0) * 2 + 2);
            graphics.fill(wx + ww / 2 - 6, wy + wh / 2 - 1, wx + ww / 2 + 6, wy + wh / 2 + 1 + pulse, 0x4035C6D6);
        }
    }

    private void drawVectorVisual(GuiGraphics graphics, int wx, int wy, int ww, int wh, long t, boolean working, double ratio) {
        int midY = wy + wh / 2;
        int gap = working ? (int) ((1.0 - ratio) * 16.0) : 0;
        int leftX = wx + ww / 2 - 22 - gap;
        int rightX = wx + ww / 2 + 8 + gap;
        // target gene fragment (amber)
        graphics.fill(Math.max(wx + 1, leftX), midY - 2, Math.max(wx + 1, leftX) + 12, midY + 3, 0xFFE0A93C);
        graphics.fill(Math.max(wx + 1, leftX), midY - 2, Math.max(wx + 1, leftX) + 12, midY - 1, AMBER_LIGHT);
        // plasmid ring (cyan, simple square ring)
        int ringSize = 18;
        int rx = Math.min(wx + ww - ringSize - 1, rightX);
        int ry = midY - ringSize / 2;
        graphics.fill(rx, ry, rx + ringSize, ry + 3, CYAN_MAIN);
        graphics.fill(rx, ry + ringSize - 3, rx + ringSize, ry + ringSize, CYAN_MAIN);
        graphics.fill(rx, ry, rx + 3, ry + ringSize, CYAN_MAIN);
        graphics.fill(rx + ringSize - 3, ry, rx + ringSize, ry + ringSize, CYAN_MAIN);
        graphics.fill(rx + 3, ry + 3, rx + ringSize - 3, ry + ringSize - 3, 0xFF10161C);
        if (working && gap == 0) {
            int pulse = (int) (t % 8L);
            if (pulse < 4) {
                graphics.fill(wx + ww / 2 - 2, midY - 6, wx + ww / 2 + 2, midY + 7, 0xCCFFF2B0);
            }
        }
        if (ratio >= 1.0 && !working && this.menu.getStatus() == MachineStatus.COMPLETE) {
            graphics.fill(rx + ringSize / 2 - 2, ry + ringSize / 2 - 2, rx + ringSize / 2 + 2, ry + ringSize / 2 + 2, 0xFF7DF0BE);
        }
    }

    private void drawScannerVisual(GuiGraphics graphics, int wx, int wy, int ww, int wh, long t, boolean working) {
        int cx = wx + ww / 2;
        int cy = wy + wh / 2;
        // grid dots
        for (int gx = wx + 6; gx < wx + ww - 4; gx += 10) {
            for (int gy = wy + 5; gy < wy + wh - 4; gy += 10) {
                graphics.fill(gx, gy, gx + 1, gy + 1, 0x6635C6D6);
            }
        }
        // crosshair rings
        int r = 10;
        graphics.fill(cx - r, cy, cx - r + 3, cy + 1, 0xAA1E7F8C);
        graphics.fill(cx + r - 3, cy, cx + r, cy + 1, 0xAA1E7F8C);
        graphics.fill(cx, cy - r, cx + 1, cy - r + 3, 0xAA1E7F8C);
        graphics.fill(cx, cy + r - 3, cx + 1, cy + r, 0xAA1E7F8C);
        if (working) {
            int sweep = wy + 2 + (int) ((t % 40L) / 40.0 * (wh - 4));
            graphics.fill(wx + 2, sweep, wx + ww - 2, sweep + 2, 0xFF35C6D6);
            graphics.fill(wx + 2, sweep, wx + ww - 2, sweep + 1, 0xFFB8F8FF);
            int blipX = wx + 8 + (int) ((Math.sin(t / 11.0) * 0.5 + 0.5) * (ww - 16));
            graphics.fill(blipX, cy - 3, blipX + 2, cy - 1, 0xFF7DF0BE);
        }
        graphics.fill(cx - 1, cy - 1, cx + 2, cy + 2, working ? 0xFF7FE9F2 : 0xFF1E7F8C);
    }

    private void drawEmbryoVisual(GuiGraphics graphics, int wx, int wy, int ww, int wh, long t, boolean working, double ratio) {
        int stage = working ? Math.min(3, (int) (ratio * 4.0)) : (this.menu.getStatus() == MachineStatus.COMPLETE ? 3 : 0);
        int cx = wx + ww / 2;
        int cy = wy + wh / 2 - 3;
        int size = 4 + stage * 5;
        int half = size / 2;
        graphics.fill(cx - half, cy - half, cx + half, cy + half, 0xFF3E2652);
        graphics.fill(cx - half + 2, cy - half + 2, cx + half - 2, cy + half - 2, 0xFF7A4B9C);
        graphics.fill(cx - half + 3, cy - half + 3, cx - half + 6, cy - half + 6, 0xFFC9A6E8);
        if (working) {
            int bubble = (int) (Math.sin(t / 6.0) * 0.5 + 0.5);
            graphics.fill(wx + 5, wy + wh - 14 - bubble * 4, wx + 7, wy + wh - 12 - bubble * 4, 0xFF7DF0BE);
            graphics.fill(wx + ww - 9, wy + 8 + bubble * 5, wx + ww - 7, wy + 10 + bubble * 5, 0xFF7DF0BE);
        }
        // 4 growth stage dots
        for (int i = 0; i < 4; i++) {
            int dx = wx + ww / 2 - 18 + i * 10;
            int dy = wy + wh - 6;
            graphics.fill(dx, dy, dx + 6, dy + 3, i <= stage ? 0xFF7DF0BE : 0xFF243040);
        }
    }

    private void drawIncubatorVisual(GuiGraphics graphics, int wx, int wy, int ww, int wh, long t, boolean working, double ratio) {
        int cx = wx + ww / 2;
        int top = wy + 8;
        // egg silhouette
        int bodyW = 12;
        int bodyH = 16;
        int ex = cx - bodyW / 2;
        graphics.fill(ex + 2, top, ex + bodyW - 2, top + 3, 0xFFF0E6D2);
        graphics.fill(ex, top + 3, ex + bodyW, top + bodyH, 0xFFF0E6D2);
        graphics.fill(ex + 2, top + bodyH, ex + bodyW - 2, top + bodyH + 2, 0xFFF0E6D2);
        graphics.fill(ex + bodyW - 3, top + 3, ex + bodyW, top + bodyH, 0xFFD3C3A6);
        graphics.fill(ex + 3, top + 4, ex + 5, top + 7, 0xFFFFFFFF);
        // heat pad glow
        int glow = working ? (int) (Math.sin(t / 4.0) * 0.5 + 0.5) : 0;
        graphics.fill(wx + 4, wy + wh - 8, wx + ww - 4, wy + wh - 5, working ? (glow == 1 ? 0xFFFFB648 : 0xFFE09A2E) : 0xFF5A4526);
        graphics.fill(wx + 8, wy + wh - 12, wx + ww - 8, wy + wh - 10, working ? 0x80E0523E : 0x405A3526);
        if (ratio >= 0.70 || this.menu.getStatus() == MachineStatus.COMPLETE) {
            graphics.fill(cx - 2, top + 7, cx, top + 9, 0xFF6B5B4B);
            graphics.fill(cx, top + 9, cx + 2, top + 11, 0xFF6B5B4B);
            graphics.fill(cx + 2, top + 6, cx + 4, top + 8, 0xFF6B5B4B);
        }
        if (working) {
            int sx = wx + 6 + (int) ((t / 2L) % Math.max(1, ww - 12));
            graphics.fill(sx, top - 3, sx + 1, top - 1, 0xFFFFE2A8);
        }
    }

    private void drawGeneratorVisual(GuiGraphics graphics, int wx, int wy, int ww, int wh, long t, boolean working) {
        int cx = wx + ww / 2;
        int base = wy + wh - 2;
        int flick = (int) (Math.sin(t / 2.5) * 2.0);
        int h = working ? 14 + flick : 5;
        int w = working ? 8 : 4;
        graphics.fill(cx - w, base - 4, cx + w, base, working ? 0xFF38B88A : 0xFF1D6B55);
        graphics.fill(cx - w + 2, base - 4 - h / 2, cx + w - 2, base - 4, working ? 0xFF7DF0BE : 0xFF2A7A62);
        graphics.fill(cx - 2, base - 4 - h, cx + 2, base - 4 - h / 2, working ? 0xFFB8F8D4 : 0xFF3E8E76);
        if (working) {
            graphics.fill(cx - w, base - 2, cx - w + 3, base, AMBER_MAIN);
            graphics.fill(cx + w - 3, base - 2, cx + w, base, AMBER_MAIN);
        }
    }

    // ------------------------------------------------------------------ labels & tooltips
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, this.titleLabelX, 5, 0xE6F3F8);
        int status = this.menu.getStatus();
        graphics.drawString(this.font, MachineStatus.describe(status), this.layout.statusX(), this.layout.statusY(),
                0xFF000000 | MachineStatus.color(status));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
        // Never stack our bar/status hints on top of a hovered item's own tooltip.
        if (this.hoveredSlot != null && this.hoveredSlot.hasItem()) {
            return;
        }
        int rx = mouseX - this.leftPos;
        int ry = mouseY - this.topPos;
        if (rx >= 5 && rx <= 21 && ry >= 13 && ry <= 73) {
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.energy.tooltip",
                    this.menu.getEnergyStored(), this.menu.getEnergyCapacity()), mouseX, mouseY);
            return;
        }
        if (rx >= this.layout.barX() && rx <= this.layout.barX() + this.layout.barW()
                && ry >= this.layout.barY() && ry <= this.layout.barY() + this.layout.barH()) {
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.progress.tooltip", this.progressPercent()),
                    mouseX, mouseY);
            return;
        }
        int status = this.menu.getStatus();
        int statusWidth = this.font.width(MachineStatus.describe(status));
        if (rx >= this.layout.statusX() - 2 && rx <= this.layout.statusX() + statusWidth + 2
                && ry >= this.layout.statusY() - 2 && ry <= this.layout.statusY() + 9) {
            graphics.renderTooltip(this.font, MachineStatus.describe(status), mouseX, mouseY);
            return;
        }
        if (this.layout.hasWindow() && rx >= this.layout.winX() && rx <= this.layout.winX() + this.layout.winW()
                && ry >= this.layout.winY() && ry <= this.layout.winY() + this.layout.winH()) {
            Component tip = this.visualTooltip();
            if (tip != null) {
                graphics.renderTooltip(this.font, tip, mouseX, mouseY);
            }
            return;
        }
        if (this.layout == MachineLayout.EMBRYO_CULTURE && this.hoveredSlot != null) {
            String key = switch (this.hoveredSlot.index) {
                case EmbryoCultureBlockEntity.SLOT_EMBRYO -> "gui.genecore.embryo_growth.slot_hint.embryo";
                case EmbryoCultureBlockEntity.SLOT_MEDIUM -> "gui.genecore.embryo_growth.slot_hint.medium";
                default -> null;
            };
            if (key != null) {
                graphics.renderTooltip(this.font, Component.translatable(key), mouseX, mouseY);
            }
        }
    }

    private Component visualTooltip() {
        return switch (this.layout.visual()) {
            case PCR -> Component.translatable("gui.genecore.hint.pcr");
            case RT -> Component.translatable("gui.genecore.hint.rt");
            case GEL -> {
                Gene gene = GeneCatalog.get(GeneCoreStacks.geneOf(this.menu.slots.get(0).getItem()));
                yield gene == null ? Component.translatable("gui.genecore.hint.gel_empty")
                        : Component.translatable("gui.genecore.hint.gel", Component.translatable(gene.nameKey()), gene.bandSize());
            }
            case VECTOR -> Component.translatable("gui.genecore.hint.vector");
            case SCANNER -> Component.translatable("gui.genecore.hint.scanner");
            case EMBRYO -> Component.translatable("gui.genecore.hint.embryo");
            case GENERATOR -> Component.translatable("gui.genecore.hint.generator");
            default -> null;
        };
    }
}
