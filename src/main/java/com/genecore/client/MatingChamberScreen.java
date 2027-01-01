package com.genecore.client;

import com.genecore.GeneCore;
import com.genecore.machine.MachineStatus;
import com.genecore.machine.MatingChamberBlockEntity;
import com.genecore.machine.MatingChamberMenu;
import com.genecore.network.Stage20ChamberActionPayload;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** Stage 20 Automated Mating Chamber screen: parents info, progress bar, food/cooldown and take buttons. */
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

    private static final int PROGRESS_X = 74;
    private static final int PROGRESS_Y = 38;
    private static final int PROGRESS_W = 36;
    private static final int PROGRESS_H = 6;

    public MatingChamberScreen(MatingChamberMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = MatingChamberMenu.TEXTURE_WIDTH;
        this.imageHeight = MatingChamberMenu.TEXTURE_HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        this.addRenderableWidget(button(this.leftPos + 8, this.topPos + 70, 42, 12,
                "gui.genecore.mating.take_a", MatingChamberBlockEntity.ACTION_TAKE_A));
        this.addRenderableWidget(button(this.leftPos + 52, this.topPos + 70, 42, 12,
                "gui.genecore.mating.take_b", MatingChamberBlockEntity.ACTION_TAKE_B));
    }

    private Button button(int x, int y, int w, int h, String key, int action) {
        return Button.builder(Component.translatable(key), b -> PacketDistributor.sendToServer(
                new Stage20ChamberActionPayload(this.menu.getPos(), Stage20ChamberActionPayload.MACHINE_MATING, action)))
                .bounds(x, y, w, h).build();
    }

    private static void slotFrame(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, SLOT_BORDER);
        g.fill(x + 1, y + 1, x + 17, y + 17, SLOT_BG);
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
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slotFrame(graphics, x + 8 + col * 18, y + MatingChamberMenu.PLAYER_INV_Y + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            slotFrame(graphics, x + 8 + col * 18, y + MatingChamberMenu.HOTBAR_Y);
        }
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
        graphics.drawString(this.font, status, 8, 16, color, false);
        Component parentA = parentLine("A", this.menu.hasParentA(), this.menu.getParentAGenes(),
                this.menu.getParentAMutations(), this.menu.getCooldownA());
        graphics.drawString(this.font, this.font.plainSubstrByWidth(parentA.getString(), 160), 8, 25,
                this.menu.hasParentA() ? 0xFFD9ECF5 : MUTED, false);
        Component parentB = parentLine("B", this.menu.hasParentB(), this.menu.getParentBGenes(),
                this.menu.getParentBMutations(), this.menu.getCooldownB());
        graphics.drawString(this.font, this.font.plainSubstrByWidth(parentB.getString(), 160), 8, 59,
                this.menu.hasParentB() ? 0xFFD9ECF5 : MUTED, false);
        Component food = Component.translatable("gui.genecore.mating.food",
                this.menu.getFoodUnits(), this.menu.getOffspringCount(), this.menu.getCycles());
        graphics.drawString(this.font, this.font.plainSubstrByWidth(food.getString(), 70), 98, 72, MUTED, false);
    }

    private static Component parentLine(String tag, boolean present, int genes, int mutations,
            int cooldown) {
        if (!present) {
            return Component.translatable("gui.genecore.mating.parent_empty", tag);
        }
        return Component.translatable("gui.genecore.mating.parent_info", tag, genes, mutations,
                Math.max(0, cooldown / 20));
    }
}
