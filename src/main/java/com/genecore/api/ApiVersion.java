package com.genecore.api;

import java.util.Locale;
import java.util.Objects;

public record ApiVersion(int major, int minor, int patch) implements Comparable<ApiVersion>
{
    public ApiVersion {
        if (major < 0 || minor < 0 || patch < 0) {
            throw new IllegalArgumentException("version components must be >= 0");
        }
    }

    public static ApiVersion of(int major, int minor, int patch) {
        return new ApiVersion(major, minor, patch);
    }

    public static ApiVersion parse(String raw) {
        String[] parts;
        int dash;
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("version is blank");
        }
        String core = raw.trim();
        int plus = core.indexOf(43);
        if (plus >= 0) {
            core = core.substring(0, plus);
        }
        if ((dash = core.indexOf(45)) >= 0) {
            core = core.substring(0, dash);
        }
        if ((parts = core.split("\\.")).length == 0 || parts.length > 3) {
            throw new IllegalArgumentException("invalid version: " + raw);
        }
        int major = ApiVersion.parsePart(parts[0], raw);
        int minor = parts.length > 1 ? ApiVersion.parsePart(parts[1], raw) : 0;
        int patch = parts.length > 2 ? ApiVersion.parsePart(parts[2], raw) : 0;
        return new ApiVersion(major, minor, patch);
    }

    public static ApiVersion parseOrNull(String raw) {
        try {
            return ApiVersion.parse(raw);
        }
        catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static int parsePart(String part, String raw) {
        try {
            int value = Integer.parseInt(part.trim());
            if (value < 0) {
                throw new IllegalArgumentException("invalid version: " + raw);
            }
            return value;
        }
        catch (NumberFormatException ex) {
            throw new IllegalArgumentException("invalid version: " + raw, ex);
        }
    }

    public boolean sameMajor(ApiVersion other) {
        return other != null && this.major == other.major;
    }

    public boolean supports(ApiVersion minimum) {
        return minimum != null && this.sameMajor(minimum) && this.compareTo(minimum) >= 0;
    }

    public boolean supports(ApiVersion minimum, ApiVersion maximum) {
        if (!this.supports(minimum)) {
            return false;
        }
        if (maximum == null) {
            return true;
        }
        return this.sameMajor(maximum) && this.compareTo(maximum) <= 0;
    }

    @Override
    public int compareTo(ApiVersion other) {
        Objects.requireNonNull(other, "other");
        int result = Integer.compare(this.major, other.major);
        if (result != 0) {
            return result;
        }
        result = Integer.compare(this.minor, other.minor);
        return result != 0 ? result : Integer.compare(this.patch, other.patch);
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "%d.%d.%d", this.major, this.minor, this.patch);
    }
}

