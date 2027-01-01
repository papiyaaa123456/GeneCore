package com.genecore.client;

import java.util.List;

import com.genecore.foundation.biology.ProteinDefinition;
import com.genecore.foundation.biology.ProteinRegistry;
import com.genecore.machine.DnaTranscriberBlockEntity;
import com.genecore.machine.MachineLayout;
import com.genecore.machine.MachineMenu;
import com.genecore.machine.MachineStatus;
import com.genecore.machine.ProteinSynthesizerBlockEntity;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;

/**
 * Shared screen for the Stage 21 RNA/protein devices. The DNA transcriber shows its internal RNA
 * buffer; the protein synthesizer shows the protein dictated by the pulled RNA (never a player
 * selection). Neither device exposes RNA or DNA as an item slot beyond their documented inputs.
 */
public class BiologicalDeviceScreen extends AbstractContainerScreen<MachineMenu> {
    private final MachineLayout layout;

    public BiologicalDeviceScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.layout = menu.getLayout();
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        graphics.blit(this.layout.texture(), x, y, 0.0F, 0.0F, this.imageWidth, this.imageHeight, this.imageWidth, this.imageHeight);
        this.drawEnergy(graphics, x, y);
        this.drawProgress(graphics, x, y);
    }

    private void drawEnergy(GuiGraphics graphics, int x, int y) {
        int stored = this.menu.getEnergyStored();
        int capacity = this.menu.getEnergyCapacity();
        double ratio = Math.max(0.0, Math.min(1.0, stored / (double) capacity));
        int fill = (int) Math.round(52 * ratio);
        if (fill > 0) {
            int top = y + 17 + 52 - fill;
            graphics.fill(x + 9, top, x + 17, y + 69, 0xFF2FB9C9);
            graphics.fill(x + 9, top, x + 17, top + 1, 0xFF9FF3FA);
        }
    }

    private void drawProgress(GuiGraphics graphics, int x, int y) {
        double ratio = Math.max(0.0, Math.min(1.0,
                this.menu.getProgressValue() / (double) this.menu.getMaxProgressValue()));
        if (ratio <= 0.0) {
            return;
        }
        int bx = x + this.layout.barX() + 2;
        int by = y + this.layout.barY() + 2;
        int bw = this.layout.barW() - 4;
        int bh = this.layout.barH() - 4;
        int fill = Math.max(1, (int) Math.round(bw * ratio));
        graphics.fill(bx, by, bx + fill, by + bh, 0xFF2FB9C9);
        graphics.fill(bx, by, bx + fill, by + 1, 0xFF9FF3FA);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, this.titleLabelX, 6, 0xE6F3F8);
        int status = this.menu.getStatus();
        graphics.drawString(this.font, MachineStatus.describe(status), this.layout.statusX(), this.layout.statusY(),
                0xFF000000 | MachineStatus.color(status));
        if (this.layout == MachineLayout.DNA_TRANSCRIBER) {
            int count = this.menu.getData(DnaTranscriberBlockEntity.DATA_RNA_BUFFER);
            int cap = Math.max(1, this.menu.getData(DnaTranscriberBlockEntity.DATA_RNA_CAPACITY));
            graphics.drawString(this.font, Component.translatable("gui.genecore.dna_transcriber.buffer", count, cap),
                    62, 48, 0xFF9FF3FA);
            List<FormattedCharSequence> hintLines = this.font.split(
                    Component.translatable("gui.genecore.dna_transcriber.hint"), 108);
            for (int i = 0; i < Math.min(2, hintLines.size()); i++) {
                graphics.drawString(this.font, hintLines.get(i), 62, 58 + i * 10, 0xFF7FB4C4, false);
            }
        } else if (this.layout == MachineLayout.PROTEIN_SYNTHESIZER) {
            int index = this.menu.getData(ProteinSynthesizerBlockEntity.DATA_HELD_PROTEIN);
            int loaded = this.menu.getData(ProteinSynthesizerBlockEntity.DATA_RNA_LOADED);
            int usable = this.menu.getData(ProteinSynthesizerBlockEntity.DATA_RNA_USABLE);
            List<ProteinDefinition> list = ProteinRegistry.industrial();
            Component proteinName = index >= 1 && index <= list.size()
                    ? Component.translatable("protein.genecore." + list.get(index - 1).id())
                    : Component.translatable("gui.genecore.protein_synthesizer.idle");
            Component proteinLabel = Component.translatable("gui.genecore.protein_synthesizer.protein", proteinName);
            graphics.drawString(this.font, this.font.plainSubstrByWidth(proteinLabel.getString(), 110),
                    16, 44, 0xFF9FF3FA, false);
            String rnaKey = loaded == 0 ? "gui.genecore.protein_synthesizer.rna_none"
                    : usable == 1 ? "gui.genecore.protein_synthesizer.rna_ready"
                            : "gui.genecore.protein_synthesizer.rna_expired";
            graphics.drawString(this.font, Component.translatable(rnaKey), 16, 56, 0xFF7FB4C4);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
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
            int percent = (int) Math.round(100.0 * this.menu.getProgressValue() / (double) this.menu.getMaxProgressValue());
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.progress.tooltip", percent), mouseX, mouseY);
            return;
        }
        if (rx >= this.layout.statusX() - 3 && rx <= 172 && ry >= this.layout.statusY() - 2 && ry <= this.layout.statusY() + 9) {
            graphics.renderTooltip(this.font, MachineStatus.describe(this.menu.getStatus()), mouseX, mouseY);
            return;
        }
        if (this.layout == MachineLayout.DNA_TRANSCRIBER && rx >= 62 && rx <= 172 && ry >= 46 && ry <= 79) {
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.dna_transcriber.hint"), mouseX, mouseY);
        } else if (this.layout == MachineLayout.PROTEIN_SYNTHESIZER && rx >= 16 && rx <= 130 && ry >= 42 && ry <= 66) {
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.protein_synthesizer.hint"), mouseX, mouseY);
        }
    }
}
