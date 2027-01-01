package com.genecore.client;

import com.genecore.GeneCore;
import com.genecore.machine.BioProductionChamberBlockEntity;
import com.genecore.machine.MachineLayout;
import com.genecore.machine.MachineMenu;
import com.genecore.machine.MachineStatus;
import com.genecore.network.Stage20ChamberActionPayload;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Bio-Production Chamber screen. Draws the four machine slots (feed input, two outputs, water
 * input), the player inventory grid and the energy/progress bars on top of the minimal Stage-20
 * panel texture. Production direction is never selectable here: it is derived from the hosted
 * animal's genes. The only action is taking the hosted animal back out.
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

    private static final int ENERGY_X = 10;
    private static final int ENERGY_Y = 18;
    private static final int ENERGY_W = 6;
    private static final int ENERGY_H = 50;

    private final MachineLayout layout;
    private Button takeButton;

    public BioProductionChamberScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.layout = menu.getLayout();
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    @Override
    protected void init() {
        super.init();
        this.takeButton = Button.builder(Component.translatable("gui.genecore.bio_production.take_animal"),
                b -> PacketDistributor.sendToServer(new Stage20ChamberActionPayload(this.menu.getPos(),
                        Stage20ChamberActionPayload.MACHINE_BIO_PRODUCTION,
                        BioProductionChamberBlockEntity.ACTION_RELEASE_ANIMAL)))
                .bounds(this.leftPos + 112, this.topPos + 70, 54, 12).build();
        this.addRenderableWidget(this.takeButton);
    }

    private static void slotFrame(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, SLOT_BORDER);
        g.fill(x + 1, y + 1, x + 17, y + 17, SLOT_BG);
    }

    private static void bar(GuiGraphics g, int x, int y, int w, int h, double ratio, int color, int light) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, SLOT_BORDER);
        g.fill(x, y, x + w, y + h, SLOT_BG);
        int fill = (int) Math.round(h * Math.max(0.0D, Math.min(1.0D, ratio)));
        if (fill > 0) {
            int top = y + h - fill;
            g.fill(x, top, x + w, y + h, color);
            g.fill(x, top, x + w, top + 1, light);
        }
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
        bar(graphics, x + ENERGY_X, y + ENERGY_Y, ENERGY_W, ENERGY_H,
                this.menu.getEnergyStored() / (double) this.menu.getEnergyCapacity(), GREEN, 0xFFB8F8D4);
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
        graphics.drawString(this.font, MachineStatus.describe(status), 22, 16,
                0xFF000000 | MachineStatus.color(status), false);
        int hosted = this.menu.getData(BioProductionChamberBlockEntity.DATA_HAS_HOSTED);
        Component hostedText = Component.translatable("gui.genecore.bio_production.hosted",
                Component.translatable(hosted > 0 ? "gui.genecore.bio_production.hosted_yes"
                        : "gui.genecore.bio_production.hosted_no"));
        graphics.drawString(this.font, hostedText, 22, 26, hosted > 0 ? GREEN : MUTED, false);
        int nutrients = this.menu.getData(BioProductionChamberBlockEntity.DATA_NUTRIENT_BUFFER);
        Component nutrient = Component.translatable("gui.genecore.bio_production.nutrient",
                nutrients, BioProductionChamberBlockEntity.MAX_NUTRIENT_BUFFER);
        graphics.drawString(this.font, this.font.plainSubstrByWidth(nutrient.getString(), 94),
                22, 56, CYAN_LIGHT, false);
        int water = this.menu.getData(BioProductionChamberBlockEntity.DATA_WATER_BUFFER);
        Component waterText = Component.translatable("gui.genecore.bio_production.water",
                water, BioProductionChamberBlockEntity.MAX_WATER_BUFFER);
        graphics.drawString(this.font, this.font.plainSubstrByWidth(waterText.getString(), 94),
                22, 66, 0xFF7DD3FC, false);
        Component primary = Component.translatable("gui.genecore.bio_production.output_primary");
        graphics.drawString(this.font, primary, 168 - this.font.width(primary), 17, MUTED, false);
        Component secondary = Component.translatable("gui.genecore.bio_production.output_secondary");
        graphics.drawString(this.font, secondary, 172 - this.font.width(secondary), 56, MUTED, false);
        graphics.drawString(this.font, Component.translatable("gui.genecore.bio_production.hint_short"),
                8, 75, MUTED, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (this.takeButton != null) {
            this.takeButton.active = this.menu.getData(BioProductionChamberBlockEntity.DATA_HAS_HOSTED) > 0;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
        int rx = mouseX - this.leftPos;
        int ry = mouseY - this.topPos;
        if (rx >= 5 && rx <= 21 && ry >= 13 && ry <= 73) {
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.energy.tooltip",
                    this.menu.getEnergyStored(), this.menu.getEnergyCapacity()), mouseX, mouseY);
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
        if (rx >= 20 && rx <= 120 && ry >= 14 && ry <= 34) {
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.bio_production.hint"),
                    mouseX, mouseY);
            return;
        }
        if (rx >= 22 && rx <= 118 && ry >= 54 && ry <= 64) {
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.bio_production.hint"),
                    mouseX, mouseY);
            return;
        }
        if (rx >= 22 && rx <= 118 && ry >= 64 && ry <= 74) {
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.bio_production.water_hint"),
                    mouseX, mouseY);
            return;
        }
        if (rx >= 6 && rx <= 160 && ry >= 73 && ry <= 84) {
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.bio_production.hint"),
                    mouseX, mouseY);
        }
    }
}
