package com.genecore.api;

import java.util.List;

/**
 * One page of an addon tutorial chapter. Pages are shown inside the built-in GeneCore guide book
 * ({@code genecore:tutorial_book}); no research points, tasks or tech-tree nodes are involved.
 */
public record GuidePageSpec(String id, String titleKey, String bodyKey, List<String> iconItemIds) {
    public GuidePageSpec {
        id = id == null ? "" : id.trim();
        titleKey = titleKey == null || titleKey.isBlank() ? "guide.page." + id.replace(':', '.') + ".title" : titleKey.trim();
        bodyKey = bodyKey == null || bodyKey.isBlank() ? "guide.page." + id.replace(':', '.') + ".body" : bodyKey.trim();
        iconItemIds = iconItemIds == null ? List.of() : List.copyOf(iconItemIds);
    }

    public static GuidePageSpec of(String id, String titleKey, String bodyKey, String... iconItemIds) {
        return new GuidePageSpec(id, titleKey, bodyKey, List.of(iconItemIds));
    }
}
