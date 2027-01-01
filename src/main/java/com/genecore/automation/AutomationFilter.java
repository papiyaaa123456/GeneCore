package com.genecore.automation;

/**
 * Pure item-filter rule for a controller face. Filtering is only active while an Item Filter
 * Module is installed: an empty face filter accepts any item, a non-empty filter matches only the
 * exact item id placed in the matching filter slot. No blueprint/codex unlocks are required.
 */
public final class AutomationFilter {
    private AutomationFilter() {
    }

    public static boolean allows(boolean moduleInstalled, String filterItemId, String candidateItemId) {
        if (!moduleInstalled) {
            return true;
        }
        if (filterItemId == null || filterItemId.isEmpty()) {
            return true;
        }
        return candidateItemId != null && filterItemId.equals(candidateItemId);
    }
}
