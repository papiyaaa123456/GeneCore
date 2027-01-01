package com.genecore.api;

import com.genecore.api.AddonDescriptor;
import com.genecore.api.AddonInfo;
import com.genecore.api.ApiVersion;
import com.genecore.api.ConfigQuery;
import com.genecore.api.ContentQuery;
import com.genecore.api.DataService;
import com.genecore.api.DeprecationInfo;
import com.genecore.api.Diagnostic;
import com.genecore.api.ExtensionOverrides;
import com.genecore.api.GeneCoreAddon;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.MechanicPoint;
import com.genecore.api.TextureTarget;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.OverrideRegistry;
import com.genecore.tutorial.TutorialCatalog;
import java.util.List;

public final class GeneCoreApi {
    public static final String MOD_ID = "genecore";
    public static final String API_GROUP = "genecore";
    public static final ApiVersion API_VERSION = new ApiVersion(1, 0, 0);
    public static final String HOST_VERSION = "1.0.0";
    private static final List<DeprecationInfo> DEPRECATIONS = List.of(new DeprecationInfo("GeneCoreApi.legacyVersionString()", "1.0.0", "2.0.0", "GeneCoreApi.API_VERSION", "Use structured ApiVersion; string helper is retained for 1.x."), new DeprecationInfo("AddonDescriptor.minApiVersion decoration with 'v' prefix", "1.0.0", "2.0.0", "ApiVersion.parse(\"1.0.0\")", "Leading 'v' prefixes are rejected by the 1.x parser."));

    private GeneCoreApi() {
    }

    public static boolean registerAddon(AddonDescriptor descriptor, GeneCoreAddon addon) {
        return ExtensionPlatform.getInstance().registerAddon(descriptor, addon);
    }

    public static ContentQuery content() {
        return ExtensionPlatform.getInstance().content();
    }

    public static ConfigQuery config() {
        return ExtensionPlatform.getInstance().config();
    }

    public static DataService data() {
        return ExtensionPlatform.getInstance().data();
    }

    /**
     * Always-available open override bus for integration mods: replace runtime-drawn textures,
     * translated descriptions and gameplay mechanics without going through addon load-order
     * freezing. Safe to call from any mod constructor/setup; entries are resolved immediately by
     * priority (higher wins, later registration wins on ties).
     */
    public static ExtensionOverrides extensions() {
        return OverrideRegistry.externalOverrides();
    }

    /** Every mechanic hook point exposed by the host, for integration mod discovery/UI. */
    public static List<MechanicPoint> extensionPoints() {
        return List.of(MechanicPoint.values());
    }

    /** Every runtime texture slot family that can be re-skinned. */
    public static List<TextureTarget> textureTargets() {
        return List.of(TextureTarget.values());
    }

    public static List<Diagnostic> diagnostics() {
        return ExtensionPlatform.getInstance().diagnostics();
    }

    public static List<AddonInfo> addons() {
        return ExtensionPlatform.getInstance().content().addons();
    }

    public static boolean isFrozen() {
        return ExtensionPlatform.getInstance().isFrozen();
    }

    /** All handbook chapters in display order: core chapters first by order, then addon chapters. */
    public static List<GuideChapterSpec> guideChapters() {
        return TutorialCatalog.chapters();
    }

    /** Looks up one handbook chapter by namespaced id, or null when absent. */
    public static GuideChapterSpec guideChapter(String id) {
        return TutorialCatalog.chapter(id);
    }

    public static List<DeprecationInfo> deprecations() {
        return DEPRECATIONS;
    }

    @Deprecated(forRemoval=true)
    public static String legacyVersionString() {
        return API_VERSION.toString();
    }
}

