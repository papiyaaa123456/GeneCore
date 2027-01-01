package com.genecore.client;

import com.genecore.GeneCore;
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

/** Stage 20 Mutagen Chamber screen: two slots, progress/energy bars and six action buttons. */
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

    private static final int PROGRESS_X = 96;
    private static final int PROGRESS_Y = 32;
    private static final int PROGRESS_W = 68;
    private static final int PROGRESS_H = 6;
    private static final int ENERGY_X = 96;
    private static final int ENERGY_Y = 42;
    private static final int ENERGY_W = 68;
    private static final int ENERGY_H = 4;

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
        this.addRenderableWidget(button(x + 8, y + 52, 38, 13, "gui.genecore.mutagen.start_cycle",
                MutagenChamberBlockEntity.ACTION_START_CYCLE));
        this.addRenderableWidget(button(x + 48, y + 52, 38, 13, "gui.genecore.mutagen.start_active",
                MutagenChamberBlockEntity.ACTION_START_ACTIVE));
        this.addRenderableWidget(button(x + 88, y + 52, 36, 13, "gui.genecore.mutagen.pause",
                MutagenChamberBlockEntity.ACTION_PAUSE));
        this.addRenderableWidget(button(x + 126, y + 52, 42, 13, "gui.genecore.mutagen.resume",
                MutagenChamberBlockEntity.ACTION_RESUME));
        this.addRenderableWidget(button(x + 8, y + 68, 42, 13, "gui.genecore.mutagen.stop",
                MutagenChamberBlockEntity.ACTION_STOP));
        this.addRenderableWidget(button(x + 52, y + 68, 52, 13, "gui.genecore.mutagen.take_animal",
                MutagenChamberBlockEntity.ACTION_TAKE_ANIMAL));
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
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slotFrame(graphics, x + 8 + col * 18, y + MutagenChamberMenu.PLAYER_INV_Y + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            slotFrame(graphics, x + 8 + col * 18, y + MutagenChamberMenu.HOTBAR_Y);
        }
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
        graphics.pose().pushPose();
        graphics.pose().translate(8.0F, 33.0F, 0.0F);
        graphics.pose().scale(0.75F, 0.75F, 1.0F);
        graphics.drawString(this.font, phase, 0, 0, 0xFF9FB4C8, false);
        graphics.pose().popPose();
    }
}


