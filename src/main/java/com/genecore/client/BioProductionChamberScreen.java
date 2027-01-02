package com.genecore.client;

import com.genecore.GeneCore;
import com.genecore.machine.AnimalSummaries;
import com.genecore.machine.BioProductionChamberBlockEntity;
import com.genecore.machine.MachineLayout;
import com.genecore.machine.MachineMenu;
import com.genecore.machine.MachineStatus;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * Bio-Production Chamber screen. Food sits in the former raw-material slot, water is drawn as a
 * Thermal-style vertical tank gauge (refilled by right-clicking the block with a bucket/bottle),
 * and the hosted individual is shown as a simple species/growth overview.
 * Animals enter via the individual input slot or a filled Bio Container right-click, and leave
 * via the individual output slot or sneak-right-click with an empty Bio Container.
 */
public class BioProductionChamberScreen extends AbstractContainerScreen<MachineMenu> {
    private static final ResourceLocation BACKGROUND = TextureOverrides.gui(ResourceLocation.fromNamespaceAndPath(
            GeneCore.MODID, "textures/gui/bio_production_chamber.png"));
    private static final int PANEL_OUTER = 0xFF090E17;
    private static final int PANEL_BODY = 0xFF161E2B;
    private static final int SLOT_BORDER = 0xFF3A4E66;
    private static final int SLOT_BG = 0xFF0C141F;
    private static final int CYAN = 0xFF2FB9C9;
    private static final int CYAN_LIGHT = 0xFF9FF3FA;
    private static final int GREEN = 0xFF7DF0BE;
    private static final int MUTED = 0xFF9FB4C8;
    private static final int WATER = 0xFF3B9BE8;
    private static final int WATER_LIGHT = 0xFF9ED8FF;

    private static final int ENERGY_X = 8;
    private static final int ENERGY_Y = 18;
    private static final int ENERGY_W = 6;
    private static final int ENERGY_H = 52;
    private static final int WATER_X = 44;
    private static final int WATER_Y = 20;
    private static final int WATER_W = 12;
    private static final int WATER_H = 20;
    private static final int PREVIEW_X = 66;
    private static final int PREVIEW_Y = 20;
    private static final int PREVIEW_W = 46;
    private static final int PREVIEW_H = 52;

    private final MachineLayout layout;

    public BioProductionChamberScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.layout = menu.getLayout();
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    private static void slotFrame(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, SLOT_BORDER);
        g.fill(x + 1, y + 1, x + 17, y + 17, SLOT_BG);
    }

    private static void verticalBar(GuiGraphics g, int x, int y, int w, int h, double ratio, int color, int light) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, SLOT_BORDER);
        g.fill(x, y, x + w, y + h, SLOT_BG);
        int fill = (int) Math.round(h * Math.max(0.0D, Math.min(1.0D, ratio)));
        if (fill > 0) {
            int top = y + h - fill;
            g.fill(x, top, x + w, y + h, color);
            g.fill(x, top, x + w, top + 1, light);
        }
    }

    private static void drawScaled(GuiGraphics g, net.minecraft.client.gui.Font font, Component text,
            int x, int y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        graphics.fill(x, y, x + this.imageWidth, y + this.imageHeight, PANEL_OUTER);
        graphics.fill(x + 2, y + 2, x + this.imageWidth - 2, y + this.imageHeight - 2, PANEL_BODY);
        graphics.blit(BACKGROUND, x, y, 0.0F, 0.0F, this.imageWidth, this.imageHeight,
                this.imageWidth, this.imageHeight);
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
        double energyRatio = this.menu.getEnergyStored() / (double) this.menu.getEnergyCapacity();
        verticalBar(graphics, x + ENERGY_X, y + ENERGY_Y, ENERGY_W, ENERGY_H, energyRatio, GREEN, 0xFFB8F8D4);
        int water = this.menu.getData(BioProductionChamberBlockEntity.DATA_WATER_BUFFER);
        verticalBar(graphics, x + WATER_X, y + WATER_Y, WATER_W, WATER_H,
                water / (double) BioProductionChamberBlockEntity.MAX_WATER_BUFFER, WATER, WATER_LIGHT);
        int food = this.menu.getData(BioProductionChamberBlockEntity.DATA_FOOD_BUFFER);
        // Food buffer pip next to the food slot (the actual food item still sits in the slot).
        int foodRatioX = x + 22;
        int foodRatioY = y + 40;
        graphics.fill(foodRatioX, foodRatioY, foodRatioX + 18, foodRatioY + 2, SLOT_BORDER);
        int foodFill = (int) Math.round(18.0D * Math.max(0.0D, Math.min(1.0D,
                food / (double) BioProductionChamberBlockEntity.MAX_FOOD_BUFFER)));
        if (foodFill > 0) {
            graphics.fill(foodRatioX, foodRatioY, foodRatioX + foodFill, foodRatioY + 2, 0xFFD6A85A);
        }
        graphics.fill(x + PREVIEW_X - 1, y + PREVIEW_Y - 1, x + PREVIEW_X + PREVIEW_W + 1,
                y + PREVIEW_Y + PREVIEW_H + 1, SLOT_BORDER);
        graphics.fill(x + PREVIEW_X, y + PREVIEW_Y, x + PREVIEW_X + PREVIEW_W,
                y + PREVIEW_Y + PREVIEW_H, SLOT_BG);
        double ratio = Math.max(0.0D, Math.min(1.0D,
                this.menu.getProgressValue() / (double) this.menu.getMaxProgressValue()));
        int progressColor = this.menu.getStatus() == MachineStatus.NO_ENERGY ? 0xFF8A3A32 : CYAN;
        int progressLight = this.menu.getStatus() == MachineStatus.NO_ENERGY ? 0xFFC97A6B : CYAN_LIGHT;
        int barX = x + this.layout.barX() + 1;
        int barY = y + this.layout.barY() + 1;
        int barW = Math.max(1, this.layout.barW() - 2);
        int barH = Math.max(1, this.layout.barH() - 2);
        graphics.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, SLOT_BORDER);
        graphics.fill(barX, barY, barX + barW, barY + barH, SLOT_BG);
        int fill = (int) Math.round(barW * ratio);
        if (fill > 0) {
            graphics.fill(barX, barY, barX + fill, barY + barH, progressColor);
            graphics.fill(barX, barY, barX + fill, barY + 1, progressLight);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, 8, 5, 0xFFE6F3F8, false);
        int status = this.menu.getStatus();
        graphics.drawString(this.font, MachineStatus.describe(status), 8, 15,
                0xFF000000 | MachineStatus.color(status), false);

        int type = this.menu.getData(BioProductionChamberBlockEntity.DATA_ANIMAL_TYPE);
        int stage = this.menu.getData(BioProductionChamberBlockEntity.DATA_ANIMAL_STAGE);
        int px = PREVIEW_X + 3;
        if (type < 0) {
            drawScaled(graphics, this.font, Component.translatable("gui.genecore.chamber.no_animal"),
                    px, PREVIEW_Y + 6, 0.72F, MUTED);
        } else {
            drawScaled(graphics, this.font, AnimalSummaries.speciesStageLine(type, stage),
                    px, PREVIEW_Y + 5, 0.68F, 0xFFE6F3F8);
        }
        int food = this.menu.getData(BioProductionChamberBlockEntity.DATA_FOOD_BUFFER);
        int water = this.menu.getData(BioProductionChamberBlockEntity.DATA_WATER_BUFFER);
        drawScaled(graphics, this.font, Component.translatable("gui.genecore.chamber.food",
                food, BioProductionChamberBlockEntity.MAX_FOOD_BUFFER), px, PREVIEW_Y + 28, 0.70F, 0xFFD6A85A);
        drawScaled(graphics, this.font, Component.translatable("gui.genecore.chamber.water",
                water, BioProductionChamberBlockEntity.MAX_WATER_BUFFER), px, PREVIEW_Y + 39, 0.70F, WATER_LIGHT);

        Component primary = Component.translatable("gui.genecore.bio_production.output_primary");
        graphics.drawString(this.font, primary, 140 - this.font.width(primary), 45, MUTED, false);
        Component secondary = Component.translatable("gui.genecore.bio_production.output_secondary");
        graphics.drawString(this.font, secondary, 140 - this.font.width(secondary), 65, MUTED, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
        if (this.hoveredSlot != null && this.hoveredSlot.hasItem()) {
            return;
        }
        int rx = mouseX - this.leftPos;
        int ry = mouseY - this.topPos;
        if (rx >= ENERGY_X - 2 && rx <= ENERGY_X + ENERGY_W + 2
                && ry >= ENERGY_Y - 2 && ry <= ENERGY_Y + ENERGY_H + 2) {
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.energy.tooltip",
                    this.menu.getEnergyStored(), this.menu.getEnergyCapacity()), mouseX, mouseY);
            return;
        }
        if (rx >= WATER_X - 2 && rx <= WATER_X + WATER_W + 2
                && ry >= WATER_Y - 2 && ry <= WATER_Y + WATER_H + 2) {
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.chamber.water",
                    this.menu.getData(BioProductionChamberBlockEntity.DATA_WATER_BUFFER),
                    BioProductionChamberBlockEntity.MAX_WATER_BUFFER), mouseX, mouseY);
            return;
        }
        if (rx >= this.layout.barX() && rx <= this.layout.barX() + this.layout.barW()
                && ry >= this.layout.barY() && ry <= this.layout.barY() + this.layout.barH()) {
            int percent = (int) Math.round(100.0D * this.menu.getProgressValue()
                    / (double) this.menu.getMaxProgressValue());
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.progress.tooltip", percent),
                    mouseX, mouseY);
            return;
        }
        if (this.hoveredSlot != null) {
            int slotIndex = this.hoveredSlot.index;
            if (slotIndex == BioProductionChamberBlockEntity.SLOT_ANIMAL_INPUT) {
                graphics.renderTooltip(this.font,
                        Component.translatable("gui.genecore.chamber.animal_input"), mouseX, mouseY);
                return;
            }
            if (slotIndex == BioProductionChamberBlockEntity.SLOT_ANIMAL_OUTPUT) {
                graphics.renderTooltip(this.font,
                        Component.translatable("gui.genecore.chamber.animal_output"), mouseX, mouseY);
                return;
            }
            if (slotIndex == BioProductionChamberBlockEntity.SLOT_FOOD) {
                graphics.renderTooltip(this.font, Component.translatable("gui.genecore.chamber.food",
                        this.menu.getData(BioProductionChamberBlockEntity.DATA_FOOD_BUFFER),
                        BioProductionChamberBlockEntity.MAX_FOOD_BUFFER), mouseX, mouseY);
            }
        }
    }
}
