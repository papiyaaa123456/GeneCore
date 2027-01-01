package com.genecore.automation;

/**
 * Per-face interaction mode of the Automation Controller. Each face is deliberately one-way
 * (PULL or PUSH, never both) so the controller can never shuttle the same item straight back to
 * the inventory it just came from.
 */
public enum AutomationSideMode {
    DISABLED("disabled"),
    PULL("pull"),
    PUSH("push");

    private final String id;

    AutomationSideMode(String id) {
        this.id = id;
    }

    public String id() {
        return this.id;
    }

    public String translationKey() {
        return "gui.genecore.automation.mode." + this.id;
    }

    public boolean pullsItems() {
        return this == PULL;
    }

    public boolean pushesItems() {
        return this == PUSH;
    }

    public AutomationSideMode next() {
        return switch (this) {
            case DISABLED -> PULL;
            case PULL -> PUSH;
            case PUSH -> DISABLED;
        };
    }

    public static AutomationSideMode fromOrdinal(int ordinal) {
        AutomationSideMode[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : DISABLED;
    }
}
