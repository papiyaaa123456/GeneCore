package com.genecore.api;

/** Result of a Stage 06 creature/gene/ability compatibility query with a stable reason code. */
public record CreatureCompatibilityResult(boolean compatible, String code, String detail) {
    public CreatureCompatibilityResult {
        code = code == null ? "" : code;
        detail = detail == null ? "" : detail;
    }

    public static CreatureCompatibilityResult allow() {
        return new CreatureCompatibilityResult(true, "", "");
    }

    public static CreatureCompatibilityResult deny(String code, String detail) {
        return new CreatureCompatibilityResult(false, code == null ? "UNSUPPORTED" : code,
                detail == null ? "" : detail);
    }
}
