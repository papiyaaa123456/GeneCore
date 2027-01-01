package com.genecore.client;

import com.genecore.compat.TextOverrides;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.genecore.GeneCore;
import com.genecore.compat.CombinationGene;
import com.genecore.compat.CombinationGeneRegistry;
import com.genecore.items.GeneCoreStacks;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GrowthSnapshot;
import com.genecore.genecore.GrowthStage;
import com.genecore.genecore.MutantVariant;
import com.genecore.genecore.MutantVariantEngine;
import com.genecore.genecore.PhenotypeTrait;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;

/**
 * Stage 8 read-only growth monitor drawn over the 176x166 {@code growth_monitor.png} background.
 * Every label, stage name, percentage, button and tooltip is localized at runtime; the baked
 * placeholder bars/icon/buttons/dot area of the texture are cleared and redrawn from the
 * server-authored {@link GrowthSnapshot}. No game state is calculated client-side.
 */
public class GrowthMonitorScreen extends Screen {
    private static final ResourceLocation TEXTURE = TextureOverrides.gui(GeneCore.rl("textures/gui/growth_monitor.png"));
    private static final int W = 176;
    private static final int H = 166;
    private static final int ROWS = 4;
    private static final int ROW_HEIGHT = 14;

    // Palette sampled/derived from the supplied monitor texture.
    private static final int COL_PANEL_TITLE = 0xFF23303A;
    private static final int COL_PANEL_PORTRAIT = 0xFF1C2730;
    private static final int COL_PANEL_TRACK = 0xFF1F2B34;
    private static final int COL_PANEL_PROGRESS = 0xFF1C242C;
    private static final int COL_PANEL_FEATURES = 0xFF25313B;
    private static final int COL_SEPARATOR = 0xFF37424C;
    private static final int COL_TEXT = 0xFFD5E3E6;
    private static final int COL_TITLE = 0xFFD7E6EE;
    private static final int COL_MUTED = 0xFF7A8F97;
    private static final int COL_AQUA = 0xFF48D2CD;
    private static final int COL_GREEN = 0xFF53BE70;
    private static final int COL_HOVER = 0xFF2D3C48;
    private static final int COL_ROW_ACTIVE = 0xFF2E424E;
    private static final int COL_GOLD = 0xFFEBB745;
    private static final int COL_LAVENDER = 0xFFCAB2FF;
    private static final int COL_BAR_TRACK = 0xFF0D141B;
    private static final int COL_BAR_TEXT = 0xFFF2FAFF;

    // Footer button hit boxes (aligned to the four baked button frames at x13..37 / 56..80 / 99..123 / 142..166).
    private static final int BTN_Y = 143;
    private static final int BTN_W = 27;
    private static final int BTN_H = 13;
    private static final int[] BTN_X = {12, 55, 98, 141};

    private final GrowthSnapshot snapshot;
    private int leftPos;
    private int topPos;
    private boolean geneView;
    private int page;

    public GrowthMonitorScreen(GrowthSnapshot snapshot) {
        super(TextOverrides.component("gui.genecore.growth_monitor.title_generic"));
        this.snapshot = snapshot == null
                ? new GrowthSnapshot("", "unsupported", 100, List.of(), List.of(), List.of(), "WILD", "")
                : snapshot;
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - W) / 2;
        this.topPos = (this.height - H) / 2;
        this.clampPage();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Opaque lab backdrop: the monitor owns the viewport, so the HUD/world cannot show through.
        GeneCoreScreenBackdrop.render(graphics, this.width, this.height);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int lx = this.leftPos;
        int ty = this.topPos;
        int mx = mouseX - lx;
        int my = mouseY - ty;
        GeneCoreScreenBackdrop.frame(graphics, lx, ty, W, H);
        graphics.blit(TEXTURE, lx, ty, 0.0F, 0.0F, W, H, W, H);

        this.renderTitle(graphics, lx, ty);
        this.renderPortrait(graphics, lx, ty, mx, my);
        this.renderStageTracker(graphics, lx, ty);
        this.renderProgress(graphics, lx, ty);
        int hoverRow = this.renderFeaturePanel(graphics, lx, ty, mx, my);
        this.renderFooter(graphics, lx, ty, mx, my);
        this.renderHoverTooltip(graphics, lx, ty, mx, my, hoverRow, mouseX, mouseY);
    }

    private void renderTitle(GuiGraphics graphics, int lx, int ty) {
        // Clear the baked cyan placeholder bar in the title strip.
        graphics.fill(lx + 9, ty + 9, lx + 167, ty + 25, COL_PANEL_TITLE);
        Component title = TextOverrides.component("gui.genecore.growth_monitor.title", this.snapshot.speciesName());
        String text = this.font.plainSubstrByWidth(title.getString(), 150);
        graphics.drawString(this.font, text, lx + 12, ty + 12, COL_TITLE, false);
    }

    private void renderPortrait(GuiGraphics graphics, int lx, int ty, int mx, int my) {
        // Clear the baked green creature silhouette and draw the stage icon / name / origin.
        graphics.fill(lx + 10, ty + 32, lx + 65, ty + 91, COL_PANEL_PORTRAIT);
        GrowthStage stage = this.snapshot.supportedStage() ? this.snapshot.parsedStage() : null;
        ResourceLocation icon = TextureOverrides.other(GeneCore.rl("textures/item/"
                + (stage == null ? "growth_adult" : stage.iconName()) + ".png"));
        graphics.blit(icon, lx + 21, ty + 35, 0.0F, 0.0F, 32, 32, 16, 16);
        int stageColor = stage == null ? COL_MUTED : (stage == GrowthStage.ADULT ? COL_GREEN : COL_AQUA);
        this.drawScaledCentered(graphics, this.snapshot.stageName().getString(), lx + 37, ty + 70, stageColor, 0.85F, 50);
        if (this.snapshot.hasCombination()) {
            // Stage 12: show the active special combination name in the portrait strip.
            this.drawScaledCentered(graphics, this.snapshot.combinationName().getString(), lx + 37, ty + 80,
                    COL_AQUA, 0.70F, 54);
        } else {
            this.drawScaledCentered(graphics, this.snapshot.originName().getString(), lx + 37, ty + 80,
                    COL_LAVENDER, 0.75F, 54);
        }
    }

    private void renderStageTracker(GuiGraphics graphics, int lx, int ty) {
        // Clear the baked three dot placeholders and redraw the three localized stage labels.
        graphics.fill(lx + 73, ty + 34, lx + 163, ty + 54, COL_PANEL_TRACK);
        GrowthStage current = this.snapshot.supportedStage() ? this.snapshot.parsedStage() : null;
        GrowthStage[] stages = GrowthStage.values();
        int[] colCenters = {88, 118, 148};
        for (int i = 0; i < stages.length; i++) {
            int color;
            if (current == null) {
                color = COL_MUTED;
            } else if (i < current.ordinal()) {
                color = COL_GREEN;
            } else if (i == current.ordinal()) {
                color = COL_AQUA;
            } else {
                color = COL_MUTED;
            }
            graphics.drawCenteredString(this.font, TextOverrides.component(stages[i].translationKey()),
                    lx + colCenters[i], ty + 39, color);
            if (current != null && i == current.ordinal()) {
                graphics.fill(lx + colCenters[i] - 8, ty + 50, lx + colCenters[i] + 8, ty + 52, COL_AQUA);
            }
        }
    }

    private void renderProgress(GuiGraphics graphics, int lx, int ty) {
        // Clear the baked green progress bar placeholder.
        graphics.fill(lx + 74, ty + 62, lx + 163, ty + 73, COL_PANEL_PROGRESS);
        int percent = this.snapshot.growthPercent();
        int barX = lx + 76;
        int barY = ty + 64;
        int barW = 84;
        int barH = 6;
        graphics.fill(barX, barY, barX + barW, barY + barH, COL_BAR_TRACK);
        int fillW = Math.max(0, Math.min(barW, Math.round(barW * percent / 100.0F)));
        if (fillW > 0) {
            graphics.fill(barX, barY, barX + fillW, barY + barH, COL_GREEN);
            graphics.fill(barX, barY, barX + fillW, barY + 1, 0xFF9BE8B0);
        }
        String text = TextOverrides.component("growth.genecore.gui.progress", percent).getString();
        this.drawScaledText(graphics, text, barX + 2, barY, COL_BAR_TEXT, 0.66F);
    }

    private int renderFeaturePanel(GuiGraphics graphics, int lx, int ty, int mx, int my) {
        int x0 = lx + 73;
        int y0 = ty + 82;
        int x1 = lx + 163;
        int y1 = ty + 140;
        // Clear the baked feature rows and separators for this frame.
        graphics.fill(x0, y0, x1, y1, COL_PANEL_FEATURES);

        List<PhenotypeTrait> traits = this.traits();
        List<String> genes = this.snapshot.genes();
        int size = this.geneView ? genes.size() : traits.size();
        int pages = Math.max(1, (size + ROWS - 1) / ROWS);
        int safePage = Math.max(0, Math.min(this.page, pages - 1));
        if (size == 0) {
            graphics.drawCenteredString(this.font,
                    TextOverrides.component(this.geneView ? "gui.genecore.growth_monitor.no_genes"
                            : "gui.genecore.growth_monitor.no_traits"),
                    lx + 118, y0 + 24, COL_MUTED);
            return -1;
        }
        GrowthStage stage = this.snapshot.supportedStage() ? this.snapshot.parsedStage() : GrowthStage.ADULT;
        int hoverRow = -1;
        for (int row = 0; row < ROWS; row++) {
            int index = safePage * ROWS + row;
            if (index >= size) {
                break;
            }
            int rowY = y0 + row * ROW_HEIGHT;
            boolean hover = inside(mx, my, 74, 82 + row * ROW_HEIGHT, 88, ROW_HEIGHT - 1);
            if (hover) {
                hoverRow = row;
                graphics.fill(x0 + 1, rowY, x1 - 1, rowY + ROW_HEIGHT - 1, COL_HOVER);
            }
            if (row > 0) {
                graphics.fill(x0 + 2, rowY, x1 - 2, rowY + 1, COL_SEPARATOR);
            }
            if (this.geneView) {
                this.drawGeneRow(graphics, genes.get(index), lx, rowY);
            } else {
                this.drawTraitRow(graphics, traits.get(index), stage, lx, rowY);
            }
        }
        return hoverRow;
    }

    private void drawTraitRow(GuiGraphics graphics, PhenotypeTrait trait, GrowthStage stage, int lx, int rowY) {
        graphics.blit(trait.iconTexture(), lx + 75, rowY + 1, 0.0F, 0.0F, 12, 12, 16, 16);
        String name = this.font.plainSubstrByWidth(TextOverrides.component(trait.nameKey()).getString(), 42);
        graphics.drawString(this.font, name, lx + 90, rowY + 3, COL_TEXT, false);
        int intensity = Math.round(stage.traitIntensity() * 100.0F);
        String pct = TextOverrides.component("growth.genecore.gui.percent", intensity).getString();
        graphics.drawString(this.font, pct, lx + 161 - this.font.width(pct), rowY + 3,
                intensity >= 100 ? COL_GREEN : COL_AQUA, false);
    }

    private void drawGeneRow(GuiGraphics graphics, String geneId, int lx, int rowY) {
        boolean active = this.snapshot.activeGenes().contains(geneId);
        // Active / inactive indicator block.
        graphics.fill(lx + 76, rowY + 4, lx + 80, rowY + 8, active ? COL_GREEN : COL_MUTED);
        if (active) {
            graphics.fill(lx + 77, rowY + 5, lx + 79, rowY + 7, 0xFFB9F5C7);
        }
        Gene gene = GeneCatalog.get(geneId);
        Component name = gene == null ? Component.literal(String.valueOf(geneId)) : TextOverrides.component(gene.nameKey());
        String text = this.font.plainSubstrByWidth(name.getString(), 76);
        graphics.drawString(this.font, text, lx + 84, rowY + 3, active ? COL_TEXT : COL_MUTED, false);
    }

    private void renderFooter(GuiGraphics graphics, int lx, int ty, int mx, int my) {
        int pages = this.pageCount();
        int safePage = Math.max(0, Math.min(this.page, pages - 1));
        this.renderButton(graphics, lx, ty, mx, my, 0,
                TextOverrides.component("gui.genecore.growth_monitor.tab_traits"), !this.geneView);
        this.renderButton(graphics, lx, ty, mx, my, 1,
                TextOverrides.component("gui.genecore.growth_monitor.tab_genes"), this.geneView);
        this.renderButton(graphics, lx, ty, mx, my, 2,
                TextOverrides.component("gui.genecore.growth_monitor.next"), false);
        this.renderButton(graphics, lx, ty, mx, my, 3,
                TextOverrides.component("gui.genecore.growth_monitor.close"), false);
        // Page counter in the gap between the "genes" and "next" buttons.
        if (pages > 1) {
            String pageText = TextOverrides.component("growth.genecore.gui.page", safePage + 1, pages).getString();
            this.drawScaledCentered(graphics, pageText, lx + 90, ty + 147, COL_MUTED, 0.75F, 15);
        }
    }

    private void renderButton(GuiGraphics graphics, int lx, int ty, int mx, int my, int index,
            Component label, boolean active) {
        int bx = BTN_X[index];
        int by = BTN_Y;
        boolean hover = inside(mx, my, bx, by, BTN_W, BTN_H);
        if (hover) {
            graphics.fill(lx + bx + 1, ty + by + 1, lx + bx + BTN_W - 1, ty + by + BTN_H - 1, COL_ROW_ACTIVE);
        }
        if (active) {
            graphics.fill(lx + bx + 3, ty + by + BTN_H - 2, lx + bx + BTN_W - 3, ty + by + BTN_H - 1, COL_AQUA);
        }
        String text = this.font.plainSubstrByWidth(label.getString(), BTN_W - 2);
        int color = active ? COL_AQUA : (hover ? 0xFFEDF8FA : COL_TEXT);
        graphics.drawString(this.font, text, lx + bx + (BTN_W - this.font.width(text)) / 2, ty + by + 4, color, false);
    }

    private void renderHoverTooltip(GuiGraphics graphics, int lx, int ty, int mx, int my, int hoverRow,
            int mouseX, int mouseY) {
        if (hoverRow >= 0) {
            int index = this.page * ROWS + hoverRow;
            List<Component> lines = new ArrayList<>();
            if (this.geneView) {
                if (index >= 0 && index < this.snapshot.genes().size()) {
                    String geneId = this.snapshot.genes().get(index);
                    Gene gene = GeneCatalog.get(geneId);
                    if (gene != null) {
                        lines.add(TextOverrides.component(gene.nameKey())
                                .withStyle(style -> style.withColor(TextColor.fromRgb(0xEBB745))));
                        boolean active = this.snapshot.activeGenes().contains(geneId);
                        lines.add(TextOverrides.component(active ? "growth.genecore.gui.gene_active"
                                : "growth.genecore.gui.gene_inactive").withStyle(style -> style.withColor(TextColor.fromRgb(active ? 0x53BE70 : 0x7A8F97))));
                        lines.add(TextOverrides.component(gene.descriptionKey()).withStyle(style -> style.withColor(TextColor.fromRgb(0xB2C4C7))));
                    } else {
                        lines.add(Component.literal(geneId));
                    }
                }
            } else {
                List<PhenotypeTrait> traits = this.traits();
                if (index >= 0 && index < traits.size()) {
                    PhenotypeTrait trait = traits.get(index);
                    GrowthStage stage = this.snapshot.supportedStage() ? this.snapshot.parsedStage() : GrowthStage.ADULT;
                    lines.add(TextOverrides.component(trait.nameKey()).withStyle(style -> style.withColor(TextColor.fromRgb(0x48D2CD))));
                    lines.add(TextOverrides.component(trait.descriptionKey()).withStyle(style -> style.withColor(TextColor.fromRgb(0xB2C4C7))));
                    lines.add(TextOverrides.component("growth.genecore.gui.intensity",
                            Math.round(stage.traitIntensity() * 100.0F)).withStyle(style -> style.withColor(TextColor.fromRgb(0x53BE70))));
                }
            }
            if (!lines.isEmpty()) {
                graphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
                return;
            }
        }
        // Portrait panel tooltip explains the current stage.
        if (inside(mx, my, 10, 32, 55, 59)) {
            List<Component> lines = new ArrayList<>();
            GrowthStage stage = this.snapshot.supportedStage() ? this.snapshot.parsedStage() : null;
            lines.add(this.snapshot.stageName().copy().withStyle(style -> style.withColor(TextColor.fromRgb(0x48D2CD))));
            if (stage != null) {
                lines.add(TextOverrides.component("growth.genecore.stage." + stage.name().toLowerCase(Locale.ROOT) + ".desc")
                        .withStyle(style -> style.withColor(TextColor.fromRgb(0xB2C4C7))));
                lines.add(TextOverrides.component("growth.genecore.gui.intensity",
                        Math.round(stage.traitIntensity() * 100.0F)).withStyle(style -> style.withColor(TextColor.fromRgb(0x53BE70))));
            }
            lines.add(TextOverrides.component("growth.genecore.gui.origin_tooltip", this.snapshot.originName())
                    .withStyle(style -> style.withColor(TextColor.fromRgb(0xCAB2FF))));
            // Stage 13: derive the real mutant variant from this creature's synced species/active genes.
            MutantVariant variant = MutantVariantEngine.variantFor(this.snapshot.species(), this.snapshot.activeGenes());
            if (variant != null) {
                lines.add(TextOverrides.component("growth.genecore.gui.variant",
                        TextOverrides.component(variant.nameKey())).withStyle(style -> style.withColor(TextColor.fromRgb(0x9DFF57))));
                lines.add(TextOverrides.component("gui.genecore.growth.variant_trigger",
                        GeneCoreStacks.geneList(variant.triggerGenes())).withStyle(style -> style.withColor(TextColor.fromRgb(0xB2C4C7))));
                lines.add(TextOverrides.component(variant.effectKey()).withStyle(style -> style.withColor(TextColor.fromRgb(0xB2C4C7))));
            }
            if (this.snapshot.hasCombination()) {
                lines.add(this.snapshot.combinationName().copy().withStyle(style -> style.withColor(TextColor.fromRgb(0x48D2CD))));
                CombinationGene combo = CombinationGeneRegistry.get(this.snapshot.combinationId());
                if (combo != null) {
                    lines.add(TextOverrides.component("gui.genecore.growth.combination_required",
                            GeneCoreStacks.geneList(combo.requiredGenes())).withStyle(style -> style.withColor(TextColor.fromRgb(0xB2C4C7))));
                }
                lines.add(this.snapshot.combinationEffect().copy().withStyle(style -> style.withColor(TextColor.fromRgb(0xB2C4C7))));
                lines.add(TextOverrides.component("growth.genecore.gui.combination_source",
                        this.snapshot.combinationSourceName()).withStyle(style -> style.withColor(TextColor.fromRgb(0xCAB2FF))));
            }
            graphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        double mx = mouseX - this.leftPos;
        double my = mouseY - this.topPos;
        if (inside(mx, my, BTN_X[0], BTN_Y, BTN_W, BTN_H)) {
            if (this.geneView) {
                this.geneView = false;
                this.page = 0;
            }
            return true;
        }
        if (inside(mx, my, BTN_X[1], BTN_Y, BTN_W, BTN_H)) {
            if (!this.geneView) {
                this.geneView = true;
                this.page = 0;
            }
            return true;
        }
        if (inside(mx, my, BTN_X[2], BTN_Y, BTN_W, BTN_H)) {
            this.page = (this.page + 1) % this.pageCount();
            this.clampPage();
            return true;
        }
        if (inside(mx, my, BTN_X[3], BTN_Y, BTN_W, BTN_H)) {
            this.onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private List<PhenotypeTrait> traits() {
        List<PhenotypeTrait> out = new ArrayList<>();
        for (String name : this.snapshot.traits()) {
            PhenotypeTrait trait = PhenotypeTrait.byName(name);
            if (trait != null && !out.contains(trait)) {
                out.add(trait);
            }
        }
        return out;
    }

    private int pageCount() {
        int size = this.geneView ? this.snapshot.genes().size() : this.traits().size();
        return Math.max(1, (size + ROWS - 1) / ROWS);
    }

    private void clampPage() {
        int pages = this.pageCount();
        if (this.page >= pages) {
            this.page = pages - 1;
        }
        if (this.page < 0) {
            this.page = 0;
        }
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void drawScaledCentered(GuiGraphics graphics, String text, int centerX, int y, int color,
            float scale, int maxWidth) {
        String clipped = this.font.plainSubstrByWidth(text, Math.max(1, Math.round(maxWidth / scale)));
        int textWidth = this.font.width(clipped);
        graphics.pose().pushPose();
        graphics.pose().translate(centerX - textWidth * scale / 2.0F, y, 0.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(this.font, clipped, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private void drawScaledText(GuiGraphics graphics, String text, int x, int y, int color, float scale) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(this.font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }
}