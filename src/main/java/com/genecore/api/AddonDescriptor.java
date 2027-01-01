package com.genecore.api;

import com.genecore.api.ApiVersion;
import com.genecore.api.GeneCoreApi;
import java.util.ArrayList;
import java.util.List;

public record AddonDescriptor(String id, String version, String name, List<String> authors, String description, String minApiVersion, String maxApiVersion, List<Dependency> dependencies) {
    public AddonDescriptor {
        id = id == null ? "" : id.trim();
        version = version == null ? "" : version.trim();
        name = name == null || name.isBlank() ? id : name.trim();
        authors = authors == null ? List.of() : List.copyOf(authors);
        description = description == null ? "" : description;
        minApiVersion = minApiVersion == null || minApiVersion.isBlank() ? GeneCoreApi.API_VERSION.toString() : minApiVersion.trim();
        maxApiVersion = maxApiVersion == null ? "" : maxApiVersion.trim();
        dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
    }

    public static Builder builder(String id, String version) {
        return new Builder(id, version);
    }

    public List<String> dependencyIds() {
        ArrayList<String> ids = new ArrayList<String>(this.dependencies.size());
        for (Dependency dependency : this.dependencies) {
            ids.add(dependency.id());
        }
        return ids;
    }

    public boolean apiCompatibleWith(ApiVersion host) {
        ApiVersion max;
        ApiVersion min = ApiVersion.parseOrNull(this.minApiVersion);
        ApiVersion apiVersion = max = this.maxApiVersion.isEmpty() ? null : ApiVersion.parseOrNull(this.maxApiVersion);
        if (min == null) {
            return false;
        }
        if (!this.maxApiVersion.isEmpty() && max == null) {
            return false;
        }
        return host.supports(min, max);
    }

    public static final class Builder {
        private final String id;
        private final String version;
        private String name;
        private final List<String> authors = new ArrayList<String>();
        private String description = "";
        private String minApiVersion = GeneCoreApi.API_VERSION.toString();
        private String maxApiVersion = "";
        private final List<Dependency> dependencies = new ArrayList<Dependency>();

        private Builder(String id, String version) {
            this.id = id;
            this.version = version;
        }

        public Builder name(String value) {
            this.name = value;
            return this;
        }

        public Builder authors(String ... values) {
            if (values != null) {
                for (String value : values) {
                    if (value == null || value.isBlank()) continue;
                    this.authors.add(value.trim());
                }
            }
            return this;
        }

        public Builder description(String value) {
            this.description = value;
            return this;
        }

        public Builder apiVersion(String minVersion) {
            this.minApiVersion = minVersion;
            return this;
        }

        public Builder apiRange(String minVersion, String maxVersion) {
            this.minApiVersion = minVersion;
            this.maxApiVersion = maxVersion;
            return this;
        }

        public Builder dependsOn(String addonId) {
            this.dependencies.add(Dependency.on(addonId));
            return this;
        }

        public Builder dependsOn(String addonId, String minVersion) {
            this.dependencies.add(Dependency.on(addonId, minVersion));
            return this;
        }

        public Builder dependsOn(String addonId, String minVersion, String maxVersion) {
            this.dependencies.add(Dependency.on(addonId, minVersion, maxVersion));
            return this;
        }

        public AddonDescriptor build() {
            return new AddonDescriptor(this.id, this.version, this.name, this.authors, this.description, this.minApiVersion, this.maxApiVersion, this.dependencies);
        }
    }

    public record Dependency(String id, String minVersion, String maxVersion) {
        public Dependency {
            id = id == null ? "" : id.trim();
            minVersion = minVersion == null ? "" : minVersion.trim();
            maxVersion = maxVersion == null ? "" : maxVersion.trim();
        }

        public static Dependency on(String id) {
            return new Dependency(id, "", "");
        }

        public static Dependency on(String id, String minVersion) {
            return new Dependency(id, minVersion, "");
        }

        public static Dependency on(String id, String minVersion, String maxVersion) {
            return new Dependency(id, minVersion, maxVersion);
        }

        public boolean satisfiedBy(String version) {
            ApiVersion max;
            ApiVersion actual = ApiVersion.parseOrNull(version);
            if (actual == null) {
                return false;
            }
            ApiVersion min = this.minVersion.isEmpty() ? null : ApiVersion.parseOrNull(this.minVersion);
            ApiVersion apiVersion = max = this.maxVersion.isEmpty() ? null : ApiVersion.parseOrNull(this.maxVersion);
            if (!this.minVersion.isEmpty() && min == null) {
                return false;
            }
            if (!this.maxVersion.isEmpty() && max == null) {
                return false;
            }
            return !(min != null && actual.compareTo(min) < 0 || max != null && actual.compareTo(max) > 0);
        }
    }
}

