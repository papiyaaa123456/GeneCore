package com.genecore.client;

import java.util.ArrayList;
import java.util.List;

import com.genecore.GeneCore;
import com.genecore.automation.AutomationControllerBlockEntity;
import com.genecore.automation.AutomationControllerMenu;
import com.genecore.automation.AutomationSideMode;
import com.genecore.machine.MachineStatus;
import com.genecore.network.AutomationSidePayload;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Stage 9 Automation Controller screen. The GUI background PNG is 176x166; every label,
 * status line, face button, slot frame and bar is drawn by code so replacing the PNG later never
 * requires Java changes. The player inventory is placed in the extension below the texture.
 */
public class AutomationControllerScreen extends AbstractContainerScreen<AutomationControllerMenu> {
    private static final ResourceLocation BACKGROUND = TextureOverrides.gui(ResourceLocation.fromNamespaceAndPath(
            GeneCore.MODID, "textures/gui/automation_controller.png"));

    private static final int FACE_X = 8;
    private static final int FACE_Y = 32;
    private static final int FACE_W = 108;
    private static final int FACE_H = 11;
    private static final int FACE_STEP = 13;
    private static final int BUFFER_AREA_X = AutomationControllerMenu.BUFFER_X;
    private static final int BUFFER_AREA_Y = AutomationControllerMenu.BUFFER_Y;
    private static final int BUFFER_AREA_W = 52;
    private static final int BUFFER_AREA_H = 52;
    private static final int ENERGY_BAR_X = 8;
    private static final int ENERGY_BAR_Y = 146;
    private static final int ENERGY_BAR_W = 160;
    private static final int ENERGY_BAR_H = 5;

    private static final int PANEL_OUTER = 0xFF090E17;
    private static final int PANEL_BODY = 0xFF161E2B;
    private static final int SLOT_BORDER = 0xFF3A4E66;
    private static final int SLOT_BG = 0xFF0C141F;
    private static final int SLOT_LIGHT = 0xFF5A738C;
    private static final int CYAN_MAIN = 0xFF2FB9C9;
    private static final int CYAN_LIGHT = 0xFF9FF3FA;
    private static final int GREEN = 0xFF7DF0BE;
    private static final int RED = 0xFFFF7A6B;
    private static final int MUTED = 0xFFB8C4CE;

    public AutomationControllerScreen(AutomationControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = AutomationControllerMenu.TEXTURE_WIDTH;
        this.imageHeight = AutomationControllerMenu.EXTRA_HEIGHT;
    }

    private static boolean inRect(int rx, int ry, int x, int y, int w, int h) {
        return rx >= x && rx < x + w && ry >= y && ry < y + h;
    }

    private static String faceKey(Direction direction) {
        return switch (direction) {
            case NORTH -> "north";
            case EAST -> "east";
            case SOUTH -> "south";
            case WEST -> "west";
            case UP -> "up";
            case DOWN -> "down";
        };
    }

    private static int faceAt(int rx, int ry) {
        for (int i = 0; i < AutomationControllerBlockEntity.FACES.length; i++) {
            if (inRect(rx, ry, FACE_X, FACE_Y + i * FACE_STEP, FACE_W, FACE_H)) {
                return i;
            }
        }
        return -1;
    }

    private static int moduleAt(int rx, int ry) {
        for (int i = 0; i < 3; i++) {
            if (inRect(rx, ry, AutomationControllerMenu.MODULE_X + i * 18, AutomationControllerMenu.MODULE_Y, 18, 18)) {
                return i;
            }
        }
        return -1;
    }

    private boolean moduleInstalled(int index) {
        return switch (index) {
            case 0 -> this.menu.hasRoutingChip();
            case 1 -> this.menu.hasFilterModule();
            case 2 -> this.menu.hasEnergyRelay();
            default -> false;
        };
    }

    private static String moduleKey(int index) {
        return switch (index) {
            case 0 -> "routing_chip";
            case 1 -> "item_filter_module";
            default -> "energy_relay";
        };
    }

    private void drawSlotFrame(GuiGraphics graphics, int sx, int sy) {
        graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, SLOT_BORDER);
        graphics.fill(sx, sy, sx + 16, sy + 16, SLOT_BG);
        graphics.fill(sx, sy + 16, sx + 17, sy + 17, SLOT_LIGHT);
        graphics.fill(sx + 16, sy, sx + 17, sy + 17, SLOT_LIGHT);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        graphics.fill(x, y, x + this.imageWidth, y + this.imageHeight, PANEL_OUTER);
        graphics.fill(x + 2, y + AutomationControllerMenu.TEXTURE_HEIGHT, x + this.imageWidth - 2,
                y + this.imageHeight - 2, PANEL_BODY);
        graphics.fill(x, y + this.imageHeight - 2, x + this.imageWidth, y + this.imageHeight, PANEL_OUTER);
        graphics.blit(BACKGROUND, x, y, 0.0F, 0.0F, AutomationControllerMenu.TEXTURE_WIDTH,
                AutomationControllerMenu.TEXTURE_HEIGHT, AutomationControllerMenu.TEXTURE_WIDTH,
                AutomationControllerMenu.TEXTURE_HEIGHT);

        // machine slot frames
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                this.drawSlotFrame(graphics, x + AutomationControllerMenu.BUFFER_X + col * 18,
                        y + AutomationControllerMenu.BUFFER_Y + row * 18);
            }
        }
        for (int col = 0; col < AutomationControllerBlockEntity.FILTER_COUNT; col++) {
            this.drawSlotFrame(graphics, x + AutomationControllerMenu.FILTER_X + col * 18,
                    y + AutomationControllerMenu.FILTER_Y);
        }
        for (int i = 0; i < 3; i++) {
            this.drawSlotFrame(graphics, x + AutomationControllerMenu.MODULE_X + i * 18,
                    y + AutomationControllerMenu.MODULE_Y);
        }

        // player inventory frames
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.drawSlotFrame(graphics, x + 8 + col * 18, y + AutomationControllerMenu.PLAYER_INV_Y + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            this.drawSlotFrame(graphics, x + 8 + col * 18, y + AutomationControllerMenu.HOTBAR_Y);
        }

        // energy bar
        int stored = this.menu.getEnergyStored();
        int capacity = this.menu.getEnergyCapacity();
        double ratio = Math.max(0.0D, Math.min(1.0D, stored / (double) capacity));
        graphics.fill(x + ENERGY_BAR_X - 1, y + ENERGY_BAR_Y - 1, x + ENERGY_BAR_X + ENERGY_BAR_W + 1,
                y + ENERGY_BAR_Y + ENERGY_BAR_H + 1, SLOT_BORDER);
        graphics.fill(x + ENERGY_BAR_X, y + ENERGY_BAR_Y, x + ENERGY_BAR_X + ENERGY_BAR_W,
                y + ENERGY_BAR_Y + ENERGY_BAR_H, SLOT_BG);
        int fill = (int) Math.round(ENERGY_BAR_W * ratio);
        if (fill > 0) {
            graphics.fill(x + ENERGY_BAR_X, y + ENERGY_BAR_Y, x + ENERGY_BAR_X + fill,
                    y + ENERGY_BAR_Y + ENERGY_BAR_H, CYAN_MAIN);
            graphics.fill(x + ENERGY_BAR_X, y + ENERGY_BAR_Y, x + ENERGY_BAR_X + fill,
                    y + ENERGY_BAR_Y + 1, CYAN_LIGHT);
        }
    }

    private void drawFaceButtons(GuiGraphics graphics, int mouseX, int mouseY) {
        int rx = mouseX - this.leftPos;
        int ry = mouseY - this.topPos;
        for (int i = 0; i < AutomationControllerBlockEntity.FACES.length; i++) {
            Direction direction = AutomationControllerBlockEntity.FACES[i];
            AutomationSideMode mode = this.menu.getSideMode(direction);
            boolean linked = this.menu.isLinked(direction);
            int bx = this.leftPos + FACE_X;
            int by = this.topPos + FACE_Y + i * FACE_STEP;
            boolean hovered = inRect(rx, ry, FACE_X, FACE_Y + i * FACE_STEP, FACE_W, FACE_H);
            int border;
            int fill;
            int textColor;
            if (mode == AutomationSideMode.DISABLED) {
                border = hovered ? 0xFF6FB3CE : 0xFF455A70;
                fill = hovered ? 0xFF1E3044 : 0xFF152131;
                textColor = MUTED;
            } else if (linked) {
                border = hovered ? CYAN_LIGHT : 0xFF3E8F9C;
                fill = hovered ? 0xFF1D4F5E : 0xFF163C48;
                textColor = 0xFFFFFFFF;
            } else {
                border = RED;
                fill = 0xFF3A1E22;
                textColor = 0xFFFFD4CE;
            }
            graphics.fill(bx, by, bx + FACE_W, by + FACE_H, border);
            graphics.fill(bx + 1, by + 1, bx + FACE_W - 1, by + FACE_H - 1, fill);
            Component label = Component.translatable("gui.genecore.automation.face_button",
                    Component.translatable("gui.genecore.automation.face." + faceKey(direction)),
                    Component.translatable(mode.translationKey()));
            graphics.drawString(this.font, label, bx + 4, by + 1, textColor, false);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, 8, 5, 0xFFE6F3F8, false);
        int status = this.menu.getStatus();
        graphics.drawString(this.font, MachineStatus.describe(status), 8, 17, 0xFF000000 | MachineStatus.color(status), false);
        graphics.drawString(this.font, Component.translatable("gui.genecore.automation.modules_label"),
                AutomationControllerMenu.MODULE_X, 23, 0xFF9FB4C8, false);
        graphics.drawString(this.font, Component.translatable("gui.genecore.automation.filter_label"),
                AutomationControllerMenu.FILTER_X, 111, 0xFF9FB4C8, false);
        graphics.drawString(this.font, Component.translatable("gui.genecore.automation.energy_short",
                this.menu.getEnergyStored(), this.menu.getEnergyCapacity()), 8, 154, 0xFF9FB4C8, false);
        graphics.drawString(this.font, Component.translatable("container.inventory"), 8, 169, 0xFF9FB4C8, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.drawFaceButtons(graphics, mouseX, mouseY);
        int rx = mouseX - this.leftPos;
        int ry = mouseY - this.topPos;

        int face = faceAt(rx, ry);
        if (face >= 0) {
            Direction direction = AutomationControllerBlockEntity.FACES[face];
            AutomationSideMode mode = this.menu.getSideMode(direction);
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("gui.genecore.automation.face.tooltip.title",
                    Component.translatable("gui.genecore.automation.face." + faceKey(direction))));
            lines.add(Component.translatable("gui.genecore.automation.face.tooltip." + mode.id()).withStyle(ChatFormatting.GRAY));
            if (mode != AutomationSideMode.DISABLED) {
                lines.add(Component.translatable(this.menu.isLinked(direction)
                        ? "gui.genecore.automation.link.connected" : "gui.genecore.automation.link.missing")
                        .withStyle(this.menu.isLinked(direction) ? ChatFormatting.GREEN : ChatFormatting.RED));
            }
            graphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
            return;
        }
        int module = moduleAt(rx, ry);
        if (module >= 0) {
            String key = moduleKey(module);
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("gui.genecore.automation.module." + key + ".title"));
            lines.add(Component.translatable("tooltip.genecore.automation." + key).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable(this.moduleInstalled(module)
                    ? "gui.genecore.automation.module.installed.yes" : "gui.genecore.automation.module.installed.no")
                    .withStyle(this.moduleInstalled(module) ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
            graphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
            return;
        }
        if (inRect(rx, ry, AutomationControllerMenu.FILTER_X, AutomationControllerMenu.FILTER_Y,
                AutomationControllerBlockEntity.FILTER_COUNT * 18, 18)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("gui.genecore.automation.filter.tooltip.1"));
            lines.add(Component.translatable("gui.genecore.automation.filter.tooltip.2").withStyle(ChatFormatting.GRAY));
            graphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
            return;
        }
        if (inRect(rx, ry, BUFFER_AREA_X, BUFFER_AREA_Y, BUFFER_AREA_W, BUFFER_AREA_H)) {
            graphics.renderTooltip(this.font, Component.translatable("gui.genecore.automation.buffer.tooltip",
                    this.menu.getBufferItemCount()), mouseX, mouseY);
            return;
        }
        if (inRect(rx, ry, ENERGY_BAR_X, ENERGY_BAR_Y - 2, ENERGY_BAR_W, 22)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("gui.genecore.automation.energy.tooltip",
                    this.menu.getEnergyStored(), this.menu.getEnergyCapacity()));
            lines.add(Component.translatable("gui.genecore.automation.energy.module_tip").withStyle(ChatFormatting.GRAY));
            graphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
            return;
        }
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int rx = (int) (mouseX - this.leftPos);
            int ry = (int) (mouseY - this.topPos);
            int face = faceAt(rx, ry);
            if (face >= 0) {
                Direction direction = AutomationControllerBlockEntity.FACES[face];
                AutomationSideMode next = this.menu.getSideMode(direction).next();
                PacketDistributor.sendToServer(new AutomationSidePayload(this.menu.getPos(),
                        direction.get3DDataValue(), next.ordinal()));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
