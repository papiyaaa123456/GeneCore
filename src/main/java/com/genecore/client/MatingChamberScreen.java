package com.genecore.client;

import com.genecore.GeneCore;
import com.genecore.machine.AnimalSummaries;
import com.genecore.machine.MachineStatus;
import com.genecore.machine.MatingChamberBlockEntity;
import com.genecore.machine.MatingChamberMenu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * Automated Mating Chamber screen: food slot, individual input/output slots, offspring output
 * slot, progress bar and a two-parent overview (species, growth stage, cooldown).
 * The old take buttons and instructional hints were removed; parents are extracted into empty Bio
 * Containers through the individual output slot or sneak-right-click on the block.
 */
public class MatingChamberScreen extends AbstractContainerScreen<MatingChamberMenu> {
    private static final ResourceLocation BACKGROUND = TextureOverrides.gui(ResourceLocation.fromNamespaceAndPath(
            GeneCore.MODID, "textures/gui/mating_chamber.png"));
    private static final int PANEL_OUTER = 0xFF090E17;
    private static final int PANEL_BODY = 0xFF161E2B;
    private static final int SLOT_BORDER = 0xFF3A4E66;
    private static final int SLOT_BG = 0xFF0C141F;
    private static final int PINK = 0xFFE07FB8;
    private static final int PINK_LIGHT = 0xFFFFD3EC;
    private static final int MUTED = 0xFF9FB4C8;
    private static final int GOOD = 0xFF7DF0BE;

    private static final int PROGRESS_X = 58;
    private static final int PROGRESS_Y = 66;
    private static final int PROGRESS_W = 48;
    private static final int PROGRESS_H = 6;
    private static final int PARENT_A_X = 58;
    private static final int PARENT_A_Y = 20;
    private static final int PARENT_B_X = 58;
    private static final int PARENT_B_Y = 42;
    private static final int PARENT_W = 108;
    private static final int PARENT_H = 20;

    public MatingChamberScreen(MatingChamberMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = MatingChamberMenu.TEXTURE_WIDTH;
        this.imageHeight = MatingChamberMenu.TEXTURE_HEIGHT;
    }

    private static void slotFrame(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, SLOT_BORDER);
        g.fill(x + 1, y + 1, x + 17, y + 17, SLOT_BG);
    }

    private static void box(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, SLOT_BORDER);
        g.fill(x, y, x + w, y + h, SLOT_BG);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        graphics.fill(x, y, x + this.imageWidth, y + this.imageHeight, PANEL_OUTER);
        graphics.fill(x + 2, y + 2, x + this.imageWidth - 2, y + this.imageHeight - 2, PANEL_BODY);
        graphics.blit(BACKGROUND, x, y, 0.0F, 0.0F, MatingChamberMenu.TEXTURE_WIDTH,
                MatingChamberMenu.TEXTURE_HEIGHT, MatingChamberMenu.TEXTURE_WIDTH,
                MatingChamberMenu.TEXTURE_HEIGHT);
        slotFrame(graphics, x + MatingChamberMenu.FOOD_X - 1, y + MatingChamberMenu.FOOD_Y - 1);
        slotFrame(graphics, x + MatingChamberMenu.OUTPUT_X - 1, y + MatingChamberMenu.OUTPUT_Y - 1);
        slotFrame(graphics, x + MatingChamberMenu.ANIMAL_INPUT_X - 1, y + MatingChamberMenu.ANIMAL_INPUT_Y - 1);
        slotFrame(graphics, x + MatingChamberMenu.ANIMAL_OUTPUT_X - 1, y + MatingChamberMenu.ANIMAL_OUTPUT_Y - 1);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slotFrame(graphics, x + 8 + col * 18 - 1, y + MatingChamberMenu.PLAYER_INV_Y + row * 18 - 1);
            }
        }
        for (int col = 0; col < 9; col++) {
            slotFrame(graphics, x + 8 + col * 18 - 1, y + MatingChamberMenu.HOTBAR_Y - 1);
        }
        box(graphics, x + PARENT_A_X, y + PARENT_A_Y, PARENT_W, PARENT_H);
        box(graphics, x + PARENT_B_X, y + PARENT_B_Y, PARENT_W, PARENT_H);
        graphics.fill(x + PROGRESS_X - 1, y + PROGRESS_Y - 1, x + PROGRESS_X + PROGRESS_W + 1,
                y + PROGRESS_Y + PROGRESS_H + 1, SLOT_BORDER);
        graphics.fill(x + PROGRESS_X, y + PROGRESS_Y, x + PROGRESS_X + PROGRESS_W,
                y + PROGRESS_Y + PROGRESS_H, SLOT_BG);
        double ratio = this.menu.getProgress() / (double) this.menu.getMaxProgress();
        int fill = (int) Math.round(PROGRESS_W * Math.max(0.0D, Math.min(1.0D, ratio)));
        if (fill > 0) {
            graphics.fill(x + PROGRESS_X, y + PROGRESS_Y, x + PROGRESS_X + fill,
                    y + PROGRESS_Y + PROGRESS_H, PINK);
            graphics.fill(x + PROGRESS_X, y + PROGRESS_Y, x + PROGRESS_X + fill,
                    y + PROGRESS_Y + 1, PINK_LIGHT);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, 8, 5, 0xFFE6F3F8, false);
        int statusOrdinal = this.menu.getBreedingStatus();
        Component status = Component.translatable("gui.genecore.mating.status."
                + Math.max(0, Math.min(statusOrdinal, 7)));
        int color = statusOrdinal == 0 ? GOOD : MUTED;
        graphics.drawString(this.font, status, 8, 15, color, false);

        this.drawParent(graphics, "A", PARENT_A_X, PARENT_A_Y, this.menu.hasParentA(),
                this.menu.getParentAType(), this.menu.getParentAStage(), this.menu.getCooldownA());
        this.drawParent(graphics, "B", PARENT_B_X, PARENT_B_Y, this.menu.hasParentB(),
                this.menu.getParentBType(), this.menu.getParentBStage(), this.menu.getCooldownB());

        Component food = Component.translatable("gui.genecore.mating.food",
                this.menu.getFoodUnits(), this.menu.getOffspringCount(), this.menu.getCycles());
        graphics.drawString(this.font, this.font.plainSubstrByWidth(food.getString(), 82), 58, 74, MUTED, false);
    }

    private void drawParent(GuiGraphics graphics, String tag, int bx, int by, boolean present,
            int type, int stage, int cooldown) {
        if (!present) {
            graphics.drawString(this.font, Component.translatable("gui.genecore.mating.parent_empty", tag),
                    bx + 3, by + 6, MUTED, false);
            return;
        }
        Component species = AnimalSummaries.speciesStageLine(type, stage);
        graphics.drawString(this.font, this.font.plainSubstrByWidth(species.getString(), 100), bx + 3, by + 2,
                0xFFE6F3F8, false);
        Component info = Component.translatable("gui.genecore.mating.parent_info", tag,
                Math.max(0, cooldown / 20));
        graphics.drawString(this.font, this.font.plainSubstrByWidth(info.getString(), 100), bx + 3, by + 11,
                MUTED, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
        if (this.hoveredSlot != null && this.hoveredSlot.hasItem()) {
            return;
        }
        if (this.hoveredSlot != null) {
            int slotIndex = this.hoveredSlot.index;
            if (slotIndex == MatingChamberBlockEntity.SLOT_ANIMAL_INPUT) {
                graphics.renderTooltip(this.font,
                        Component.translatable("gui.genecore.chamber.animal_input"), mouseX, mouseY);
            } else if (slotIndex == MatingChamberBlockEntity.SLOT_ANIMAL_OUTPUT) {
                graphics.renderTooltip(this.font,
                        Component.translatable("gui.genecore.chamber.animal_output"), mouseX, mouseY);
            } else if (slotIndex == MatingChamberBlockEntity.SLOT_FOOD) {
                graphics.renderTooltip(this.font, Component.translatable("gui.genecore.chamber.food",
                        this.menu.getFoodUnits(), MatingChamberBlockEntity.MAX_FOOD_UNITS), mouseX, mouseY);
            }
        }
    }
}
