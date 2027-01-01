package com.genecore.client;

import com.genecore.compat.TextOverrides;

import com.genecore.GeneCore;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.GuidePageSpec;
import com.genecore.tutorial.TutorialCatalog;
import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Tinkers/Ars/Botania-style handbook screen: chapter list on the left, one page at a time on the
 * right, with item icons and prev/next navigation. It contains no research tree, research points,
 * tasks or reward claiming UI.
 */
public class TutorialBookScreen extends Screen {
    private static final ResourceLocation TEXTURE = TextureOverrides.gui(ResourceLocation.fromNamespaceAndPath(
            GeneCore.MODID, "textures/gui/tutorial_book.png"));
    private static final int W = 256;
    private static final int H = 220;
    // Both columns stay inside the painted wells of tutorial_book.png (left x9..114, right x123..247, y37..194/210).
    private static final int CHAPTER_TOP = 40;
    private static final int CHAPTER_ROW = 17;
    private static final int MAX_CHAPTER_ROWS = 9;
    private static final int PAGE_X = 126;
    private static final int PAGE_WIDTH = 118;
    private static final int PREV_X = 126;
    private static final int NEXT_X = 204;
    private static final int NAV_Y = 194;

    private int leftPos;
    private int topPos;
    private int chapterIndex;
    private int chapterScroll;
    private int pageIndex;
    private List<GuideChapterSpec> chapters;

    public TutorialBookScreen() {
        super(TextOverrides.component("item.genecore.tutorial_book"));
        this.chapters = TutorialCatalog.chapters();
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - W) / 2;
        this.topPos = (this.height - H) / 2;
        this.chapters = TutorialCatalog.chapters();
        if (this.chapters.isEmpty()) {
            this.chapterIndex = 0;
            this.pageIndex = 0;
            return;
        }
        this.chapterIndex = Math.max(0, Math.min(this.chapterIndex, this.chapters.size() - 1));
        this.pageIndex = Math.max(0, Math.min(this.pageIndex, this.currentChapter().pages().size() - 1));
        this.ensureChapterVisible();
    }

    private int maxChapterScroll() {
        return Math.max(0, this.chapters.size() - MAX_CHAPTER_ROWS);
    }

    private void ensureChapterVisible() {
        int max = this.maxChapterScroll();
        if (this.chapterIndex < this.chapterScroll) {
            this.chapterScroll = this.chapterIndex;
        } else if (this.chapterIndex >= this.chapterScroll + MAX_CHAPTER_ROWS) {
            this.chapterScroll = this.chapterIndex - MAX_CHAPTER_ROWS + 1;
        }
        this.chapterScroll = Math.max(0, Math.min(this.chapterScroll, max));
    }

    private GuideChapterSpec currentChapter() {
        return this.chapters.isEmpty() ? null : this.chapters.get(this.chapterIndex);
    }

    private GuidePageSpec currentPage() {
        GuideChapterSpec chapter = this.currentChapter();
        if (chapter == null || chapter.pages().isEmpty()) {
            return null;
        }
        return chapter.pages().get(Math.max(0, Math.min(this.pageIndex, chapter.pages().size() - 1)));
    }

    private void selectChapter(int index) {
        if (index < 0 || index >= this.chapters.size()) {
            return;
        }
        this.chapterIndex = index;
        this.pageIndex = 0;
        this.ensureChapterVisible();
    }

    private void turnPage(int delta) {
        GuideChapterSpec chapter = this.currentChapter();
        if (chapter == null || chapter.pages().isEmpty()) {
            return;
        }
        int next = this.pageIndex + delta;
        if (next >= 0 && next < chapter.pages().size()) {
            this.pageIndex = next;
            return;
        }
        if (delta > 0 && this.chapterIndex + 1 < this.chapters.size()) {
            this.chapterIndex++;
            this.pageIndex = 0;
            this.ensureChapterVisible();
        } else if (delta < 0 && this.chapterIndex > 0) {
            this.chapterIndex--;
            this.ensureChapterVisible();
            GuideChapterSpec previous = this.currentChapter();
            this.pageIndex = Math.max(0, previous.pages().size() - 1);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        int x = this.leftPos;
        int y = this.topPos;
        RenderSystem.enableBlend();
        graphics.blit(TEXTURE, x, y, 0, 0, W, H, W, H);
        graphics.drawCenteredString(this.font, this.title, x + W / 2, y + 9, 0xFFE6F3F8);
        if (this.chapters.isEmpty()) {
            graphics.drawCenteredString(this.font, TextOverrides.component("guide.genecore.empty"), x + W / 2, y + H / 2, 0xFF9FB6C8);
            return;
        }
        this.drawChapterList(graphics, x, y, mouseX, mouseY);
        this.drawPage(graphics, x, y, mouseX, mouseY);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawChapterList(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        this.ensureChapterVisible();
        for (int row = 0; row < MAX_CHAPTER_ROWS; row++) {
            int i = this.chapterScroll + row;
            if (i >= this.chapters.size()) {
                break;
            }
            GuideChapterSpec chapter = this.chapters.get(i);
            int rowY = y + CHAPTER_TOP + row * CHAPTER_ROW;
            boolean selected = i == this.chapterIndex;
            boolean hover = mouseX >= x + 10 && mouseX <= x + 112 && mouseY >= rowY && mouseY < rowY + CHAPTER_ROW - 1;
            if (selected) {
                graphics.fill(x + 10, rowY, x + 112, rowY + CHAPTER_ROW - 1, 0x802FB9C9);
                graphics.fill(x + 10, rowY, x + 11, rowY + CHAPTER_ROW - 1, 0xFF9FF3FA);
            } else if (hover) {
                graphics.fill(x + 10, rowY, x + 112, rowY + CHAPTER_ROW - 1, 0x402FB9C9);
            }
            graphics.drawString(this.font, TextOverrides.component(chapter.titleKey()), x + 13, rowY + 4,
                    selected ? 0xFFFFFFFF : 0xFFB8D4E3, false);
        }
    }

    private void drawPage(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        GuideChapterSpec chapter = this.currentChapter();
        GuidePageSpec page = this.currentPage();
        if (chapter == null || page == null) {
            graphics.drawCenteredString(this.font, TextOverrides.component("guide.genecore.empty"), x + 170, y + H / 2, 0xFF9FB6C8);
            return;
        }
        int panelX = x + PAGE_X;
        int panelY = y + CHAPTER_TOP;
        graphics.drawString(this.font, TextOverrides.component(page.titleKey()), panelX, panelY, 0xFFFFFFFF, false);
        String counter = (this.pageIndex + 1) + "/" + chapter.pages().size();
        graphics.drawString(this.font, counter, x + 244 - this.font.width(counter), panelY, 0xFF9FF3FA, false);
        int iconX = panelX;
        int iconY = panelY + 14;
        for (String itemId : page.iconItemIds()) {
            ItemStack stack = stackFor(itemId);
            if (stack.isEmpty()) {
                continue;
            }
            graphics.renderItem(stack, iconX, iconY);
            iconX += 18;
        }
        int textY = iconY + (iconX > panelX ? 22 : 2);
        List<net.minecraft.util.FormattedCharSequence> lines = this.font.split(
                TextOverrides.component(page.bodyKey()), PAGE_WIDTH);
        for (int i = 0; i < lines.size() && i < 11; i++) {
            graphics.drawString(this.font, lines.get(i), panelX, textY + i * 10, 0xFFD4E4EE, false);
        }
        boolean prevHover = mouseX >= x + PREV_X && mouseX <= x + PREV_X + 40 && mouseY >= y + NAV_Y && mouseY < y + NAV_Y + 14;
        boolean nextHover = mouseX >= x + NEXT_X && mouseX <= x + NEXT_X + 40 && mouseY >= y + NAV_Y && mouseY < y + NAV_Y + 14;
        graphics.fill(x + PREV_X, y + NAV_Y, x + PREV_X + 40, y + NAV_Y + 14, prevHover ? 0x802FB9C9 : 0x401D3245);
        graphics.fill(x + NEXT_X, y + NAV_Y, x + NEXT_X + 40, y + NAV_Y + 14, nextHover ? 0x802FB9C9 : 0x401D3245);
        graphics.drawCenteredString(this.font, TextOverrides.component("guide.genecore.prev"), x + PREV_X + 20, y + NAV_Y + 3, 0xFFE6F3F8);
        graphics.drawCenteredString(this.font, TextOverrides.component("guide.genecore.next"), x + NEXT_X + 20, y + NAV_Y + 3, 0xFFE6F3F8);
    }

    private static ItemStack stackFor(String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return ItemStack.EMPTY;
        }
        ResourceLocation rl = ResourceLocation.tryParse(itemId);
        if (rl == null) {
            return ItemStack.EMPTY;
        }
        Item item = BuiltInRegistries.ITEM.get(rl);
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        int localX = (int) mouseX - this.leftPos;
        int localY = (int) mouseY - this.topPos;
        if (localX >= 10 && localX <= 112 && localY >= CHAPTER_TOP && localY < CHAPTER_TOP + MAX_CHAPTER_ROWS * CHAPTER_ROW) {
            int row = (localY - CHAPTER_TOP) / CHAPTER_ROW;
            int index = this.chapterScroll + row;
            if (row >= 0 && row < MAX_CHAPTER_ROWS && index < this.chapters.size()) {
                this.selectChapter(index);
                return true;
            }
        }
        if (localY >= NAV_Y && localY < NAV_Y + 14) {
            if (localX >= PREV_X && localX <= PREV_X + 40) {
                this.turnPage(-1);
                return true;
            }
            if (localX >= NEXT_X && localX <= NEXT_X + 40) {
                this.turnPage(1);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int localX = (int) mouseX - this.leftPos;
        int localY = (int) mouseY - this.topPos;
        if (localX >= 10 && localX <= 112 && localY >= CHAPTER_TOP && localY < CHAPTER_TOP + MAX_CHAPTER_ROWS * CHAPTER_ROW) {
            int next = this.chapterScroll - (int) Math.signum(scrollY);
            this.chapterScroll = Math.max(0, Math.min(next, this.maxChapterScroll()));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
