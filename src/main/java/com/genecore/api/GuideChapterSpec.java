package com.genecore.api;

import java.util.List;

/**
 * One chapter registered with the tutorial book. Addons may add chapters through
 * {@link AddonContext#registerGuideChapter(GuideChapterSpec)}; chapters only add pages and never
 * replace or hide core chapters.
 */
public record GuideChapterSpec(String id, String titleKey, String iconItemId, int order,
        List<String> prerequisiteChapterIds, List<GuidePageSpec> pages) {
    public GuideChapterSpec {
        id = id == null ? "" : id.trim();
        titleKey = titleKey == null || titleKey.isBlank() ? "guide.chapter." + id.replace(':', '.') + ".title" : titleKey.trim();
        iconItemId = iconItemId == null ? "" : iconItemId.trim();
        order = Math.max(0, order);
        prerequisiteChapterIds = prerequisiteChapterIds == null ? List.of() : List.copyOf(prerequisiteChapterIds);
        pages = pages == null ? List.of() : List.copyOf(pages);
    }

    public static GuideChapterSpec of(String id, String titleKey, String iconItemId, int order, List<GuidePageSpec> pages) {
        return new GuideChapterSpec(id, titleKey, iconItemId, order, List.of(), pages);
    }
}
