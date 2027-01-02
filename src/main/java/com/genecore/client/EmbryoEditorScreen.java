package com.genecore.client;

import com.genecore.compat.TextOverrides;

import java.util.ArrayList;
import java.util.List;

import com.genecore.genecore.EmbryoEditorPreview;
import com.genecore.items.CulturedEmbryoItem;
import com.genecore.items.DnaStacks;
import com.genecore.items.EmbryoItem;
import com.genecore.items.GeneCoreStacks;
import com.genecore.machine.EmbryoEditorBlockEntity;
import com.genecore.machine.MachineLayout;
import com.genecore.machine.MachineMenu;
import com.genecore.machine.MachineStatus;
import com.genecore.registry.ModAttachments;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Embryo Editor screen: the left 176x166 panel is the machine inventory (base/edited embryo, 1-3
 * DNA tubes, culture medium, output), and the right 184px panel lives-predicts the creature model
 * and expected functions from the embryo plus DNA genes.
 *
 * <p>Performance: the slot-derived signature is checked once per client tick (and lazily on the
 * first frame); the preview profile, wrapped function lines and dummy entity are only rebuilt when
 * the signature actually changes. Rendering itself allocates no per-frame profile or wrapped text,
 * and uses the vanilla inventory entity renderer with scissor clipping.</p>
 */
public class EmbryoEditorScreen extends AbstractContainerScreen<MachineMenu> {
    private static final int LEFT_WIDTH = 176;
    private static final int PANEL_WIDTH = 184;
    private static final int TOTAL_WIDTH = LEFT_WIDTH + PANEL_WIDTH;
    private static final int HEIGHT = 166;

    private static final int EX = 9, EY = 17, EW = 8, EH = 52;

    private static final int PANEL_OUTER = 0xFF090E17;
    private static final int PANEL_BODY = 0xFF141C29;
    private static final int PANEL_ALT = 0xFF0A1018;
    private static final int SLOT_BORDER = 0xFF3A4E66;
    private static final int SLOT_BG = 0xFF0C141F;
    private static final int SLOT_LIGHT = 0xFF5A738C;
    private static final int CYAN_MAIN = 0xFF2FB9C9;
    private static final int CYAN_LIGHT = 0xFF9FF3FA;
    private static final int CYAN_DARK = 0xFF1B6F7C;
    private static final int GREEN = 0xFF7DF0BE;
    private static final int MUTED = 0xFF9FB4C8;
    private static final int DIM = 0xFF708397;
    private static final int AMBER = 0xFFE8B757;
    private static final int RED = 0xFFE06B6B;
    private static final int TEXT = 0xFFE6F3F8;
    private static final int BODY_TEXT = 0xFFC4D4E0;

    // Coordinates relative to leftPos/topPos.
    private static final int VIEW_X = LEFT_WIDTH + 6;
    private static final int VIEW_Y = 16;
    private static final int VIEW_W = 78;
    private static final int VIEW_H = 54;
    private static final int INFO_X = LEFT_WIDTH + 88;
    private static final int INFO_W = 88;
    private static final int BOX_X = LEFT_WIDTH + 5;
    private static final int BOX_Y = 73;
    private static final int BOX_W = 174;
    private static final int BOX_H = 86;
    private static final int LIST_X = BOX_X + 4;
    private static final int LIST_Y = BOX_Y + 15;
    private static final int LIST_W = 162;
    private static final int LIST_H = 67;
    private static final int SCROLL_X = BOX_X + BOX_W - 6;

    private static final int LINE_HEIGHT = 9;
    private static final int SPACER_HEIGHT = 3;

    private final MachineLayout layout;

    private record PreviewLine(FormattedCharSequence text, int color, int height) {
        static PreviewLine spacer() {
            return new PreviewLine(null, 0, SPACER_HEIGHT);
        }
    }

    private record SlotState(String signature, String species, List<String> baseGenes,
            List<String> addedGenes, boolean invalidItem, boolean hasEmbryo) {
    }

    private String previewSignature = "";
    private EmbryoEditorPreview.Result preview;
    private LivingEntity previewEntity;
    private String previewEntitySpecies = "";
    private boolean modelAvailable;
    private int scrollPx;
    private int maxScroll;

    private String cachedSpeciesLine = "";
    private String cachedCountLine = "";
    private String cachedComboName = "";
    private List<FormattedCharSequence> cachedStatusLines = List.of();
    private int cachedStatusColor = MUTED;
    private List<PreviewLine> functionLines = List.of();
    private int functionTotalHeight;
    private List<FormattedCharSequence> cachedPlaceholderLines = List.of();

    public EmbryoEditorScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.layout = menu.getLayout();
        this.imageWidth = TOTAL_WIDTH;
        this.imageHeight = HEIGHT;
    }

    private static void drawSlotFrame(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 18, y + 18, SLOT_BORDER);
        graphics.fill(x + 1, y + 1, x + 17, y + 17, SLOT_BG);
        graphics.fill(x + 1, y + 1, x + 6, y + 2, SLOT_LIGHT);
        graphics.fill(x + 1, y + 1, x + 2, y + 6, SLOT_LIGHT);
        graphics.fill(x + 1, y + 16, x + 17, y + 17, SLOT_LIGHT);
        graphics.fill(x + 16, y + 1, x + 17, y + 17, SLOT_LIGHT);
    }

    private static String joinGenes(List<String> genes) {
        return String.join(",", genes);
    }

    private SlotState readSlots() {
        ItemStack embryoStack = this.menu.getSlot(EmbryoEditorBlockEntity.SLOT_EMBRYO).getItem();
        boolean hasEmbryo = !embryoStack.isEmpty();
        boolean invalid = false;
        String species = "";
        List<String> base = new ArrayList<>();
        if (hasEmbryo) {
            boolean known = embryoStack.getItem() instanceof EmbryoItem
                    || embryoStack.getItem() instanceof CulturedEmbryoItem;
            if (!known) {
                invalid = true;
            } else {
                String id = GeneCoreStacks.speciesOf(embryoStack);
                species = id == null ? "" : id;
                if (embryoStack.getItem() instanceof CulturedEmbryoItem) {
                    base.addAll(GeneCoreStacks.genesOf(embryoStack));
                }
            }
        }
        List<String> added = new ArrayList<>();
        for (int slot = EmbryoEditorBlockEntity.SLOT_GENE_START; slot <= EmbryoEditorBlockEntity.SLOT_GENE_END; slot++) {
            ItemStack stack = this.menu.getSlot(slot).getItem();
            if (stack.isEmpty()) {
                continue;
            }
            if (DnaStacks.isDna(stack)) {
                var data = DnaStacks.dataOf(stack);
                if (data == null || data.isEmpty()) {
                    invalid = true;
                } else {
                    added.addAll(data.geneIds());
                }
            } else {
                String geneId = GeneCoreStacks.geneOf(stack);
                if (geneId == null) {
                    invalid = true;
                } else {
                    added.add(geneId);
                }
            }
        }
        String signature = species + "|" + joinGenes(base) + "|" + joinGenes(added) + "|"
                + invalid + "|" + hasEmbryo;
        return new SlotState(signature, species, base, added, invalid, hasEmbryo);
    }

    private void refreshPreviewIfNeeded() {
        SlotState state = this.readSlots();
        if (state.signature().equals(this.previewSignature) && this.preview != null) {
            return;
        }
        this.previewSignature = state.signature();
        EmbryoEditorPreview.Result result = EmbryoEditorPreview.compute(state.species(), state.baseGenes(),
                state.addedGenes());
        if (state.invalidItem() && (state.hasEmbryo() || !state.addedGenes().isEmpty() || !state.species().isBlank())) {
            result = new EmbryoEditorPreview.Result(EmbryoEditorPreview.Status.INVALID_INPUT,
                    result.species(), result.baseGenes(), result.addedGenes(), result.genes(),
                    result.activeGenes(), result.functions(), result.combinationId(), result.profile());
        } else if (!state.hasEmbryo() && result.status() == EmbryoEditorPreview.Status.NO_EMBRYO) {
            result = new EmbryoEditorPreview.Result(EmbryoEditorPreview.Status.NO_EMBRYO, result.species(),
                    result.baseGenes(), result.addedGenes(), result.genes(), result.activeGenes(),
                    result.functions(), result.combinationId(), result.profile());
        } else if (state.hasEmbryo() && state.species().isBlank() && !state.invalidItem()) {
            result = new EmbryoEditorPreview.Result(EmbryoEditorPreview.Status.INVALID_INPUT, result.species(),
                    result.baseGenes(), result.addedGenes(), result.genes(), result.activeGenes(),
                    result.functions(), result.combinationId(), result.profile());
        }
        this.preview = result;
        this.scrollPx = 0;
        this.rebuildCachedText(state);
        this.updatePreviewEntity();
    }

    private void rebuildCachedText(SlotState state) {
        EmbryoEditorPreview.Result result = this.preview;
        if (result == null) {
            return;
        }
        this.cachedSpeciesLine = this.clip(TextOverrides.component("gui.genecore.embryo_editor.species",
                GeneCoreStacks.speciesName(result.species())).getString(), INFO_W);
        this.cachedCountLine = this.clip(TextOverrides.component("gui.genecore.embryo_editor.gene_count",
                result.genes().size(), result.activeGenes().size()).getString(), INFO_W);
        this.cachedComboName = result.hasCombination()
                ? TextOverrides.component("gui.genecore.combination." + result.combinationId() + ".name").getString()
                : "";

        if (result.status() == EmbryoEditorPreview.Status.OK) {
            this.cachedStatusLines = this.font.split(
                    TextOverrides.component("gui.genecore.embryo_editor.status.ok"), INFO_W);
            this.cachedStatusColor = GREEN;
        } else {
            this.cachedStatusLines = this.font.split(TextOverrides.component(result.status().translationKey()), INFO_W);
            this.cachedStatusColor = switch (result.status()) {
                case NO_EMBRYO, NO_GENE -> MUTED;
                default -> RED;
            };
        }

        // Placeholder inside the model viewport when there is no valid preview model.
        String placeholderKey;
        if (result.status() == EmbryoEditorPreview.Status.NO_EMBRYO) {
            placeholderKey = "gui.genecore.embryo_editor.placeholder.embryo";
        } else if (result.status() == EmbryoEditorPreview.Status.NO_GENE) {
            placeholderKey = "gui.genecore.embryo_editor.placeholder.gene";
        } else if (result.status() != EmbryoEditorPreview.Status.OK) {
            placeholderKey = result.status().translationKey();
        } else {
            placeholderKey = "gui.genecore.embryo_editor.placeholder.no_model";
        }
        this.cachedPlaceholderLines = this.font.split(TextOverrides.component(placeholderKey), VIEW_W - 10);

        this.rebuildFunctionLines();
    }

    private void rebuildFunctionLines() {
        List<PreviewLine> lines = new ArrayList<>();
        EmbryoEditorPreview.Result result = this.preview;
        if (result == null) {
            this.functionLines = List.of();
            this.functionTotalHeight = 0;
            this.maxScroll = 0;
            return;
        }
        if (result.status() == EmbryoEditorPreview.Status.NO_EMBRYO) {
            this.addWrapped(lines, TextOverrides.component("gui.genecore.embryo_editor.hint.fill_embryo"), MUTED, 0);
        } else if (result.status() == EmbryoEditorPreview.Status.NO_GENE && result.genes().isEmpty()) {
            this.addWrapped(lines, TextOverrides.component("gui.genecore.embryo_editor.hint.fill_gene"), MUTED, 0);
        } else {
            if (result.hasCombination()) {
                this.addWrapped(lines, Component.literal("✦ ").append(TextOverrides.component(
                        "gui.genecore.combination." + result.combinationId() + ".name")), AMBER, 0);
                this.addWrapped(lines, TextOverrides.component(
                        "gui.genecore.combination." + result.combinationId() + ".effect"), 0xFFE8D6A0, 4);
                lines.add(PreviewLine.spacer());
            }
            this.appendPhenotypeSummary(lines, result);
            boolean first = true;
            for (EmbryoEditorPreview.FunctionView function : result.functions()) {
                if (!first) {
                    lines.add(PreviewLine.spacer());
                }
                first = false;
                MutableComponent name = Component.literal("• ").append(TextOverrides.component(function.nameKey()));
                if (!function.active()) {
                    name.append(TextOverrides.component("gui.genecore.embryo_editor.suppressed"));
                }
                this.addWrapped(lines, name, function.active() ? CYAN_LIGHT : DIM, 0);
                this.addWrapped(lines, TextOverrides.component(function.descriptionKey()),
                        function.active() ? BODY_TEXT : DIM, 4);
            }
            if (lines.isEmpty()) {
                this.addWrapped(lines, TextOverrides.component(result.status().translationKey()),
                        result.status() == EmbryoEditorPreview.Status.OK ? MUTED : RED, 0);
            }
        }
        int total = 0;
        for (PreviewLine line : lines) {
            total += line.height();
        }
        this.functionLines = List.copyOf(lines);
        this.functionTotalHeight = total;
        this.maxScroll = Math.max(0, total - LIST_H);
        if (this.scrollPx > this.maxScroll) {
            this.scrollPx = this.maxScroll;
        }
    }

    private void appendPhenotypeSummary(List<PreviewLine> lines, EmbryoEditorPreview.Result result) {
        com.genecore.foundation.phenotype.ResolvedPhenotype phenotype = result.phenotype();
        if (phenotype == null) {
            return;
        }
        if (!phenotype.attributes().isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (com.genecore.foundation.phenotype.ResolvedAttributeEffect effect : phenotype.attributes()) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(effect.target().replace('_', ' '));
                boolean multiplied = com.genecore.foundation.phenotype.ResolvedAttributeEffect.ADD_MULTIPLIED_BASE
                        .equals(effect.operation());
                sb.append(multiplied
                        ? String.format(java.util.Locale.ROOT, " %+.0f%%", effect.amount() * 100.0f)
                        : String.format(java.util.Locale.ROOT, " %+.2f", effect.amount()));
            }
            this.addWrapped(lines, TextOverrides.component(
                    "gui.genecore.embryo_editor.phenotype.attributes", sb), CYAN_LIGHT, 0);
        }
        if (!phenotype.mobEffects().isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (com.genecore.foundation.phenotype.ResolvedMobEffect effect : phenotype.mobEffects()) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(effect.target().replace('_', ' '));
                if (effect.amplifier() > 0) {
                    sb.append(' ').append(effect.amplifier() + 1);
                }
            }
            this.addWrapped(lines, TextOverrides.component(
                    "gui.genecore.embryo_editor.phenotype.effects", sb), BODY_TEXT, 0);
        }
        if (!phenotype.resolvedAbilities().isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (com.genecore.foundation.phenotype.ResolvedAbility ability : phenotype.resolvedAbilities()) {
                if (!ability.expressed()) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(ability.id().replace('_', ' '));
                if (!ability.executedByExecutor()) {
                    sb.append(" (!)");
                }
            }
            if (sb.length() > 0) {
                this.addWrapped(lines, TextOverrides.component(
                        "gui.genecore.embryo_editor.phenotype.abilities", sb), GREEN, 0);
            }
        }
        if (!phenotype.productionCapabilities().isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (com.genecore.foundation.core.ProductionCapability capability : phenotype.productionCapabilities()) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                String item = capability.outputItemId();
                int colon = item.indexOf(':');
                sb.append(colon >= 0 ? item.substring(colon + 1).replace('_', ' ') : item)
                        .append(" ×").append(capability.outputCount());
            }
            this.addWrapped(lines, TextOverrides.component(
                    "gui.genecore.embryo_editor.phenotype.production", sb), AMBER, 0);
        }
        com.genecore.foundation.phenotype.ResolvedAppearance appearance = phenotype.appearance();
        StringBuilder appearanceText = new StringBuilder();
        appearanceText.append(String.format(java.util.Locale.ROOT, "×%.2f", appearance.bodyScale()));
        if (appearance.scaleX() != appearance.scaleY() || appearance.scaleY() != appearance.scaleZ()) {
            appearanceText.append(String.format(java.util.Locale.ROOT, " (%.2f/%.2f/%.2f)",
                    appearance.scaleX(), appearance.scaleY(), appearance.scaleZ()));
        }
        if (!appearance.expressedTraits().isEmpty()) {
            appearanceText.append(" · ").append(appearance.expressedTraits().size()).append(" traits");
        }
        if (!appearance.layers().isEmpty()) {
            appearanceText.append(" · ").append(appearance.layers().size()).append(" layers");
        }
        this.addWrapped(lines, TextOverrides.component(
                "gui.genecore.embryo_editor.phenotype.appearance", appearanceText), BODY_TEXT, 0);
        StringBuilder limits = new StringBuilder();
        for (com.genecore.foundation.phenotype.PhenotypeDiagnostic diagnostic : phenotype.diagnostics()) {
            if (diagnostic.code().contains("UNSUPPORTED") || diagnostic.code().contains("NOT_EXECUTABLE")
                    || diagnostic.code().contains("STAGE_RESTRICTED") || diagnostic.code().contains("MISSING")
                    || diagnostic.code().contains("UNKNOWN_APPEARANCE")) {
                if (limits.length() > 0) {
                    limits.append(", ");
                }
                limits.append(diagnostic.code().toLowerCase(java.util.Locale.ROOT).replace('_', ' '))
                        .append(' ').append(diagnostic.subject());
            }
        }
        if (!appearance.suppressedTraits().isEmpty()) {
            if (limits.length() > 0) {
                limits.append(", ");
            }
            limits.append("suppressed ").append(String.join("/", appearance.suppressedTraits()));
        }
        if (limits.length() > 0) {
            this.addWrapped(lines, TextOverrides.component(
                    "gui.genecore.embryo_editor.phenotype.limits", limits), DIM, 0);
        }
        lines.add(PreviewLine.spacer());
    }

    private void addWrapped(List<PreviewLine> lines, Component text, int color, int indent) {        int width = Math.max(20, LIST_W - 2 - indent);
        List<FormattedCharSequence> wrapped = this.font.split(text, width);
        if (wrapped.isEmpty()) {
            lines.add(PreviewLine.spacer());
            return;
        }
        for (FormattedCharSequence sequence : wrapped) {
            lines.add(new PreviewLine(sequence, color, LINE_HEIGHT));
        }
    }

    private String clip(Component text, int width) {
        return this.clip(text.getString(), width);
    }

    private String clip(String text, int width) {
        if (this.font.width(text) <= width) {
            return text;
        }
        return this.font.plainSubstrByWidth(text, Math.max(4, width - 6)) + "…";
    }

    private void updatePreviewEntity() {
        EmbryoEditorPreview.Result result = this.preview;
        String species = result == null ? "" : result.species();
        boolean model = result != null && result.hasModel();
        if (!model) {
            this.clearPreviewEntity();
            this.modelAvailable = false;
            return;
        }
        if (this.minecraft == null || this.minecraft.level == null) {
            this.modelAvailable = false;
            return;
        }
        if (!species.equals(this.previewEntitySpecies) || this.previewEntity == null) {
            this.clearPreviewEntity();
            ResourceLocation key = ResourceLocation.tryParse(species);
            EntityType<?> type = key == null ? null : BuiltInRegistries.ENTITY_TYPE.get(key);
            Entity created = type == null ? null : type.create(this.minecraft.level);
            if (created instanceof LivingEntity living) {
                this.previewEntity = living;
                this.previewEntitySpecies = species;
                if (living instanceof Mob mob) {
                    mob.setNoAi(true);
                    mob.setSilent(true);
                    mob.setBaby(false);
                }
            } else {
                this.previewEntitySpecies = "";
            }
        }
        if (this.previewEntity != null) {
            this.previewEntity.setData(ModAttachments.GENETIC_PROFILE.get(), result.profile());
            this.modelAvailable = true;
        } else {
            this.modelAvailable = false;
        }
    }

    private void clearPreviewEntity() {
        this.previewEntity = null;
        this.previewEntitySpecies = "";
    }

    @Override
    protected void init() {
        super.init();
        this.previewSignature = "";
        this.preview = null;
        this.refreshPreviewIfNeeded();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        this.refreshPreviewIfNeeded();
        if (this.previewEntity != null) {
            this.previewEntity.tickCount++;
        }
    }

    @Override
    public void removed() {
        super.removed();
        this.clearPreviewEntity();
    }

    private int progressPercent() {
        return (int) Math.round(100.0 * this.menu.getProgressValue() / (double) this.menu.getMaxProgressValue());
    }

    private double progressRatio() {
        return Math.max(0.0, Math.min(1.0,
                this.menu.getProgressValue() / (double) this.menu.getMaxProgressValue()));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        // Preview is refreshed once per client tick (and on init); renderBg only lazily
        // computes it if the first frame arrives before a tick, avoiding per-frame allocations.
        if (this.preview == null) {
            this.refreshPreviewIfNeeded();
        }
        if (this.preview != null && this.preview.hasModel() && !this.modelAvailable) {
            this.updatePreviewEntity();
        }
        int x = this.leftPos;
        int y = this.topPos;
        // Full widget frame (right analysis panel extends the fixed 176px left panel).
        graphics.fill(x, y, x + this.imageWidth, y + this.imageHeight, PANEL_OUTER);
        graphics.fill(x + 2, y + 2, x + this.imageWidth - 2, y + this.imageHeight - 2, PANEL_BODY);
        // Left machine panel texture is 176x166.
        graphics.blit(this.layout.texture(), x, y, 0.0F, 0.0F, LEFT_WIDTH, HEIGHT, LEFT_WIDTH, HEIGHT);

        // Slot frames for machine slots and the player inventory (the plain texture has no frames).
        for (int i = 0; i < this.layout.slotCount(); i++) {
            drawSlotFrame(graphics, x + this.layout.slotX(i) - 1, y + this.layout.slotY(i) - 1);
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotFrame(graphics, x + 8 + col * 18 - 1, y + 84 + row * 18 - 1);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlotFrame(graphics, x + 8 + col * 18 - 1, y + 142 - 1);
        }

        // Energy bar and progress bar frames.
        graphics.fill(x + EX - 1, y + EY - 1, x + EX + EW + 1, y + EY + EH + 1, SLOT_BORDER);
        graphics.fill(x + EX, y + EY, x + EX + EW, y + EY + EH, SLOT_BG);
        int stored = this.menu.getEnergyStored();
        int capacity = this.menu.getEnergyCapacity();
        double energyRatio = Math.max(0.0, Math.min(1.0, stored / (double) Math.max(1, capacity)));
        int energyFill = (int) Math.round(EH * energyRatio);
        if (energyFill > 0) {
            int top = y + EY + EH - energyFill;
            graphics.fill(x + EX, top, x + EX + EW, y + EY + EH, CYAN_MAIN);
            graphics.fill(x + EX, top, x + EX + EW, top + 1, CYAN_LIGHT);
            for (int sy = top + 4; sy < y + EY + EH; sy += 8) {
                graphics.fill(x + EX, sy, x + EX + EW, sy + 1, CYAN_DARK);
            }
        }
        int bx = this.layout.barX();
        int by = this.layout.barY();
        graphics.fill(x + bx - 1, y + by - 1, x + bx + this.layout.barW() + 1,
                y + by + this.layout.barH() + 1, SLOT_BORDER);
        graphics.fill(x + bx, y + by, x + bx + this.layout.barW(),
                y + by + this.layout.barH(), SLOT_BG);
        double progress = this.progressRatio();
        if (progress > 0.0) {
            boolean noEnergy = this.menu.getStatus() == MachineStatus.NO_ENERGY;
            int barW = Math.max(1, (int) Math.round((this.layout.barW() - 4) * progress));
            int barX = x + bx + 2;
            int barY = y + by + 2;
            int barH = this.layout.barH() - 4;
            graphics.fill(barX, barY, barX + barW, barY + barH, noEnergy ? 0xFF8A3A32 : CYAN_MAIN);
            graphics.fill(barX, barY, barX + barW, barY + 1, noEnergy ? 0xFFC97A6B : CYAN_LIGHT);
        }

        // Right preview panel body.
        int px = x + LEFT_WIDTH;
        graphics.fill(px, y, x + this.imageWidth, y + this.imageHeight, PANEL_OUTER);
        graphics.fill(px + 1, y + 2, x + this.imageWidth - 1, y + this.imageHeight - 2, PANEL_BODY);
        graphics.fill(px + 1, y + 2, px + 2, y + this.imageHeight - 2, CYAN_MAIN);

        // Header text: title left, fixed note right.
        graphics.drawString(this.font, TextOverrides.component("gui.genecore.embryo_editor.preview_title"),
                px + 6, y + 5, CYAN_LIGHT, false);
        String note = TextOverrides.component("gui.genecore.embryo_editor.random_note").getString();
        graphics.drawString(this.font, note, px + PANEL_WIDTH - 6 - this.font.width(note), y + 5, DIM, false);

        // Viewport frame.
        int vx = x + VIEW_X;
        int vy = y + VIEW_Y;
        graphics.fill(vx - 1, vy - 1, vx + VIEW_W + 1, vy + VIEW_H + 1, SLOT_BORDER);
        graphics.fill(vx, vy, vx + VIEW_W, vy + VIEW_H, PANEL_ALT);
        this.renderModel(graphics, vx, vy, mouseX, mouseY);

        // Info column beside the viewport.
        int ix = x + INFO_X;
        graphics.drawString(this.font, this.cachedSpeciesLine, ix, y + 17, TEXT, false);
        graphics.drawString(this.font, this.cachedCountLine, ix, y + 28, MUTED, false);
        int statusY = y + 39;
        for (FormattedCharSequence line : this.cachedStatusLines) {
            graphics.drawString(this.font, line, ix, statusY, this.cachedStatusColor, false);
            statusY += LINE_HEIGHT;
            if (statusY > y + 62) {
                break;
            }
        }

        // Functions box.
        int boxX = x + BOX_X;
        int boxY = y + BOX_Y;
        graphics.fill(boxX - 1, boxY - 1, boxX + BOX_W + 1, boxY + BOX_H + 1, SLOT_BORDER);
        graphics.fill(boxX, boxY, boxX + BOX_W, boxY + BOX_H, PANEL_ALT);
        graphics.drawString(this.font, TextOverrides.component("gui.genecore.embryo_editor.functions_title"),
                boxX + 4, boxY + 4, CYAN_LIGHT, false);
        if (this.cachedComboName != null && !this.cachedComboName.isBlank()) {
            String comboClip = this.clip(this.cachedComboName, 92);
            graphics.drawString(this.font, comboClip, boxX + BOX_W - 4 - this.font.width(comboClip), boxY + 4,
                    AMBER, false);
        }
        this.renderFunctionList(graphics, x, y);
    }

    private void renderModel(GuiGraphics graphics, int vx, int vy, int mouseX, int mouseY) {
        if (this.modelAvailable && this.previewEntity != null && this.preview != null && this.preview.hasModel()) {
            LivingEntity entity = this.previewEntity;
            int innerX1 = vx + 1;
            int innerY1 = vy + 1;
            int innerX2 = vx + VIEW_W - 1;
            int innerY2 = vy + VIEW_H - 1;
            int scale = (int) Math.max(14.0, Math.min(36.0, 21.0 / Math.max(0.35, entity.getBbWidth())));
            float centerX = (innerX1 + innerX2) / 2.0F;
            float centerY = (innerY1 + innerY2) / 2.0F;
            float angleX = (float) Math.max(-0.55, Math.min(0.55, Math.atan((centerX - mouseX) / 90.0)));
            float angleY = (float) Math.max(-0.35, Math.min(0.35, Math.atan((centerY - mouseY) / 90.0)));
            InventoryScreen.renderEntityInInventoryFollowsAngle(graphics, innerX1, innerY1, innerX2, innerY2,
                    scale, 0.0F, angleX, angleY, entity);
            return;
        }
        int textY = vy + (VIEW_H - this.cachedPlaceholderLines.size() * LINE_HEIGHT) / 2;
        int centerX = vx + VIEW_W / 2;
        for (FormattedCharSequence line : this.cachedPlaceholderLines) {
            int width = this.font.width(line);
            graphics.drawString(this.font, line, centerX - width / 2, textY, MUTED, false);
            textY += LINE_HEIGHT;
        }
    }

    private void renderFunctionList(GuiGraphics graphics, int x, int y) {
        int listX = x + LIST_X;
        int listY = y + LIST_Y;
        if (this.functionLines.isEmpty() || this.functionTotalHeight <= 0) {
            return;
        }
        graphics.enableScissor(listX, listY, listX + LIST_W, listY + LIST_H);
        int drawY = listY - this.scrollPx;
        for (PreviewLine line : this.functionLines) {
            if (drawY + line.height() > listY && drawY < listY + LIST_H) {
                if (line.text() != null) {
                    graphics.drawString(this.font, line.text(), listX, drawY, line.color(), false);
                }
            }
            drawY += line.height();
            if (drawY >= listY + LIST_H) {
                break;
            }
        }
        graphics.disableScissor();
        if (this.maxScroll > 0) {
            int barX = x + SCROLL_X;
            int barY = listY;
            graphics.fill(barX, barY, barX + 2, barY + LIST_H, 0xFF22303C);
            int thumbH = Math.max(8, (int) Math.round(LIST_H * (LIST_H / (double) this.functionTotalHeight)));
            int thumbY = barY + (int) Math.round((LIST_H - thumbH) * (this.scrollPx / (double) this.maxScroll));
            graphics.fill(barX, thumbY, barX + 2, thumbY + thumbH, CYAN_MAIN);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, 8, 5, TEXT, false);
        int status = this.menu.getStatus();
        String statusText = MachineStatus.describe(status).getString();
        graphics.drawString(this.font, this.clip(statusText, 98), this.layout.statusX(), this.layout.statusY(),
                0xFF000000 | MachineStatus.color(status), false);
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
        if (rx >= 5 && rx <= 21 && ry >= 13 && ry <= 73) {
            graphics.renderTooltip(this.font, TextOverrides.component("gui.genecore.energy.tooltip",
                    this.menu.getEnergyStored(), this.menu.getEnergyCapacity()), mouseX, mouseY);
            return;
        }
        if (rx >= this.layout.barX() && rx <= this.layout.barX() + this.layout.barW()
                && ry >= this.layout.barY() && ry <= this.layout.barY() + this.layout.barH()) {
            graphics.renderTooltip(this.font, TextOverrides.component("gui.genecore.progress.tooltip",
                    this.progressPercent()), mouseX, mouseY);
            return;
        }
        int status = this.menu.getStatus();
        int statusWidth = this.font.width(MachineStatus.describe(status));
        if (rx >= this.layout.statusX() - 2 && rx <= this.layout.statusX() + statusWidth + 2
                && ry >= this.layout.statusY() - 2 && ry <= this.layout.statusY() + 9) {
            graphics.renderTooltip(this.font, MachineStatus.describe(status), mouseX, mouseY);
            return;
        }
        if (this.hoveredSlot != null) {
            String key = this.slotHintKey(this.hoveredSlot.index);
            if (key != null) {
                graphics.renderTooltip(this.font, TextOverrides.component(key), mouseX, mouseY);
            }
        }
    }

    private String slotHintKey(int slot) {
        return switch (slot) {
            case EmbryoEditorBlockEntity.SLOT_EMBRYO -> "gui.genecore.embryo_editor.slot_hint.embryo";
            case EmbryoEditorBlockEntity.SLOT_GENE_START, 2, EmbryoEditorBlockEntity.SLOT_GENE_END
                    -> "gui.genecore.embryo_editor.slot_hint.dna";
            case EmbryoEditorBlockEntity.SLOT_MEDIUM -> "gui.genecore.embryo_editor.slot_hint.medium";
            case EmbryoEditorBlockEntity.SLOT_OUTPUT -> "gui.genecore.embryo_editor.slot_hint.output";
            default -> null;
        };
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int listX = this.leftPos + LIST_X;
        int listY = this.topPos + LIST_Y;
        if (mouseX >= listX && mouseX < listX + LIST_W && mouseY >= listY && mouseY < listY + LIST_H) {
            if (this.maxScroll > 0 && scrollY != 0.0) {
                int delta = (int) Math.round(-scrollY * 27.0);
                int next = Math.max(0, Math.min(this.maxScroll, this.scrollPx + delta));
                if (next != this.scrollPx) {
                    this.scrollPx = next;
                    return true;
                }
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
