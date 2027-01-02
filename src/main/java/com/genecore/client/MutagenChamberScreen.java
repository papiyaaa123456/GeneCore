package com.genecore.client;

import com.genecore.GeneCore;
import com.genecore.machine.AnimalSummaries;
import com.genecore.machine.MachineStatus;
import com.genecore.machine.MutagenChamberBlockEntity;
import com.genecore.machine.MutagenChamberMenu;
import com.genecore.network.Stage20ChamberActionPayload;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Mutagen Chamber screen: target, mutagen, individual input/output slots, progress/energy bars,
 * five action buttons and a live-individual overview. The old take button was removed; the live
 * animal is extracted into an empty Bio Container via the individual output slot or sneak-right-click.
 */
public class MutagenChamberScreen extends AbstractContainerScreen<MutagenChamberMenu> {
    private static final ResourceLocation BACKGROUND = TextureOverrides.gui(ResourceLocation.fromNamespaceAndPath(
            GeneCore.MODID, "textures/gui/mutagen_chamber.png"));
    private static final int PANEL_OUTER = 0xFF090E17;
    private static final int PANEL_BODY = 0xFF161E2B;
    private static final int SLOT_BORDER = 0xFF3A4E66;
    private static final int SLOT_BG = 0xFF0C141F;
    private static final int CYAN = 0xFF2FB9C9;
    private static final int CYAN_LIGHT = 0xFF9FF3FA;
    private static final int GREEN = 0xFF7DF0BE;
    private static final int MUTED = 0xFF9FB4C8;

    private static final int PROGRESS_X = 8;
    private static final int PROGRESS_Y = 52;
    private static final int PROGRESS_W = 76;
    private static final int PROGRESS_H = 6;
    private static final int ENERGY_X = 8;
    private static final int ENERGY_Y = 62;
    private static final int ENERGY_W = 76;
    private static final int ENERGY_H = 4;
    private static final int OVERVIEW_X = 102;
    private static final int OVERVIEW_Y = 20;
    private static final int OVERVIEW_W = 68;
    private static final int OVERVIEW_H = 28;

    public MutagenChamberScreen(MutagenChamberMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = MutagenChamberMenu.TEXTURE_WIDTH;
        this.imageHeight = MutagenChamberMenu.TEXTURE_HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        int x = this.leftPos;
        int y = this.topPos;
        int[] actions = {MutagenChamberBlockEntity.ACTION_START_CYCLE, MutagenChamberBlockEntity.ACTION_START_ACTIVE,
                MutagenChamberBlockEntity.ACTION_PAUSE, MutagenChamberBlockEntity.ACTION_RESUME,
                MutagenChamberBlockEntity.ACTION_STOP};
        String[] keys = {"gui.genecore.mutagen.start_cycle", "gui.genecore.mutagen.start_active",
                "gui.genecore.mutagen.pause", "gui.genecore.mutagen.resume", "gui.genecore.mutagen.stop"};
        for (int i = 0; i < actions.length; i++) {
            this.addRenderableWidget(button(x + 8 + i * 33, y + 70, 31, 12, keys[i], actions[i]));
        }
    }

    private Button button(int x, int y, int width, int height, String key, int action) {
        return Button.builder(Component.translatable(key), b -> PacketDistributor.sendToServer(
                new Stage20ChamberActionPayload(this.menu.getPos(), Stage20ChamberActionPayload.MACHINE_MUTAGEN, action)))
                .bounds(x, y, width, height).build();
    }

    private static void slotFrame(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, SLOT_BORDER);
        g.fill(x + 1, y + 1, x + 17, y + 17, SLOT_BG);
    }

    private static void bar(GuiGraphics g, int x, int y, int w, int h, double ratio, int color) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, SLOT_BORDER);
        g.fill(x, y, x + w, y + h, SLOT_BG);
        int fill = (int) Math.round(w * Math.max(0.0D, Math.min(1.0D, ratio)));
        if (fill > 0) {
            g.fill(x, y, x + fill, y + h, color);
            g.fill(x, y, x + fill, y + 1, CYAN_LIGHT);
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
        graphics.blit(BACKGROUND, x, y, 0.0F, 0.0F, MutagenChamberMenu.TEXTURE_WIDTH,
                MutagenChamberMenu.TEXTURE_HEIGHT, MutagenChamberMenu.TEXTURE_WIDTH,
                MutagenChamberMenu.TEXTURE_HEIGHT);
        slotFrame(graphics, x + MutagenChamberMenu.TARGET_X - 1, y + MutagenChamberMenu.TARGET_Y - 1);
        slotFrame(graphics, x + MutagenChamberMenu.MUTAGEN_X - 1, y + MutagenChamberMenu.MUTAGEN_Y - 1);
        slotFrame(graphics, x + MutagenChamberMenu.ANIMAL_INPUT_X - 1, y + MutagenChamberMenu.ANIMAL_INPUT_Y - 1);
        slotFrame(graphics, x + MutagenChamberMenu.ANIMAL_OUTPUT_X - 1, y + MutagenChamberMenu.ANIMAL_OUTPUT_Y - 1);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slotFrame(graphics, x + 8 + col * 18 - 1, y + MutagenChamberMenu.PLAYER_INV_Y + row * 18 - 1);
            }
        }
        for (int col = 0; col < 9; col++) {
            slotFrame(graphics, x + 8 + col * 18 - 1, y + MutagenChamberMenu.HOTBAR_Y - 1);
        }
        graphics.fill(x + OVERVIEW_X - 1, y + OVERVIEW_Y - 1, x + OVERVIEW_X + OVERVIEW_W + 1,
                y + OVERVIEW_Y + OVERVIEW_H + 1, SLOT_BORDER);
        graphics.fill(x + OVERVIEW_X, y + OVERVIEW_Y, x + OVERVIEW_X + OVERVIEW_W,
                y + OVERVIEW_Y + OVERVIEW_H, SLOT_BG);
        bar(graphics, x + PROGRESS_X, y + PROGRESS_Y, PROGRESS_W, PROGRESS_H,
                this.menu.getProgress() / (double) this.menu.getMaxProgress(), CYAN);
        bar(graphics, x + ENERGY_X, y + ENERGY_Y, ENERGY_W, ENERGY_H,
                this.menu.getEnergyStored() / (double) this.menu.getEnergyCapacity(), GREEN);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, 8, 5, 0xFFE6F3F8, false);
        Component stats = Component.translatable("gui.genecore.mutagen.stats",
                this.menu.getCycles(), this.menu.getMutations(), this.menu.getHistoryCount());
        graphics.drawString(this.font, stats, 170 - this.font.width(stats), 5, MUTED, false);
        int status = this.menu.getStatus();
        graphics.drawString(this.font, MachineStatus.describe(status), 8, 16,
                0xFF000000 | MachineStatus.color(status), false);
        Component energy = Component.translatable("gui.genecore.mutagen.energy",
                this.menu.getEnergyStored(), this.menu.getEnergyCapacity());
        graphics.drawString(this.font, energy, 170 - this.font.width(energy), 16, MUTED, false);

        Component phase = Component.translatable("gui.genecore.mutagen.phase." + this.menu.getPhase());
        drawScaled(graphics, this.font, phase, OVERVIEW_X + 3, OVERVIEW_Y + 3, 0.72F, MUTED);
        if (this.menu.hasLiveTarget()) {
            drawScaled(graphics, this.font,
                    AnimalSummaries.speciesStageLine(this.menu.getLiveType(), this.menu.getLiveStage()),
                    OVERVIEW_X + 3, OVERVIEW_Y + 11, 0.62F, 0xFFE6F3F8);
        } else {
            drawScaled(graphics, this.font, Component.translatable("gui.genecore.chamber.no_animal"),
                    OVERVIEW_X + 3, OVERVIEW_Y + 15, 0.68F, MUTED);
        }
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
        if (rx >= PROGRESS_X - 2 && rx <= PROGRESS_X + PROGRESS_W + 2
                && ry >= PROGRESS_Y - 2 && ry <= PROGRESS_Y + PROGRESS_H + 2) {
            int percent = (int) Math.round(100.0D * this.menu.getProgress()
                    / (double) this.menu.getMaxProgress());
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.progress.tooltip", percent),
                    mouseX, mouseY);
            return;
        }
        if (this.hoveredSlot != null) {
            int slotIndex = this.hoveredSlot.index;
            if (slotIndex == MutagenChamberBlockEntity.SLOT_ANIMAL_INPUT) {
                graphics.renderTooltip(this.font,
                        Component.translatable("gui.genecore.chamber.animal_input"), mouseX, mouseY);
            } else if (slotIndex == MutagenChamberBlockEntity.SLOT_ANIMAL_OUTPUT) {
                graphics.renderTooltip(this.font,
                        Component.translatable("gui.genecore.chamber.animal_output"), mouseX, mouseY);
            }
        }
    }
}
