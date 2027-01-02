package com.genecore.foundation.phenotype;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;

/**
 * Registry of appearance trait definitions. Built-ins describe all 20 existing appearance genes
 * (palette, layering, aura, scaling and legacy visual flags); addons register new traits through
 * the safe extension API and never need to modify any renderer.
 */
public final class AppearanceTraitRegistry {
    private static final Map<String, AppearanceTraitSpec> TRAITS = new LinkedHashMap<>();
    private static final Set<String> EXTENSION_IDS = new LinkedHashSet<>();
    private static final Map<String, String> CONTRIBUTIONS = new LinkedHashMap<>();
    private static final Map<String, String> OWNERS = new LinkedHashMap<>();
    private static volatile boolean frozen = false;
    private static volatile long version = 1;

    private AppearanceTraitRegistry() {
    }

    private static synchronized void bumpVersion() {
        version++;
    }

    private static boolean active(String id) {
        String contribution = CONTRIBUTIONS.get(id);
        if (contribution != null && !contribution.isEmpty()) {
            return ContributionRegistry.isActive(contribution);
        }
        String extension = OWNERS.get(id);
        return extension == null || extension.isEmpty() || ExtensionRegistry.isActive(extension);
    }

    public static synchronized void removeExtension(String extensionId) {
        boolean changed = false;
        for (String id : new ArrayList<>(EXTENSION_IDS)) {
            if (extensionId.equals(OWNERS.get(id))) {
                TRAITS.remove(id);
                EXTENSION_IDS.remove(id);
                CONTRIBUTIONS.remove(id);
                OWNERS.remove(id);
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    public static synchronized void removeContribution(String contributionId) {
        boolean changed = false;
        for (String id : new ArrayList<>(EXTENSION_IDS)) {
            if (contributionId.equals(CONTRIBUTIONS.get(id))) {
                TRAITS.remove(id);
                EXTENSION_IDS.remove(id);
                CONTRIBUTIONS.remove(id);
                OWNERS.remove(id);
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    private static String tex(String name) {
        return "genecore:textures/entity/" + name;
    }

    private static void registerBuiltin(AppearanceTraitSpec spec) {
        TRAITS.put(spec.id(), spec);
    }

    static {
        ContributionRegistry.registerCleanupHook(AppearanceTraitRegistry::removeExtension);
        ContributionRegistry.registerContributionCleanupHook(AppearanceTraitRegistry::removeContribution);
        ContributionRegistry.registerChangeListener(AppearanceTraitRegistry::bumpVersion);
        registerBuiltin(AppearanceTraitSpec.builder("chicken_feather").priority(40)
                .flag("feather")
                .layer(AppearanceLayerSpec.overlay("overlay.feather", tex("feather_overlay.png"), 20, false, true))
                .layer(AppearanceLayerSpec.accessory("accessory.feather", AppearanceLayerSpec.CAP_ACCESSORY,
                        "feathers", tex("gene_feather.png"), 40, "white", 0xFFFFFFFF, false, false))
                .aura(0x60F2E8D0, false).build());
        registerBuiltin(AppearanceTraitSpec.builder("cow_hide").priority(40)
                .flag("hide")
                .layer(AppearanceLayerSpec.accessory("accessory.hide", AppearanceLayerSpec.CAP_ACCESSORY,
                        "hide", tex("gene_hide.png"), 30, "white", 0xFFFFFFFF, false, false))
                .aura(0x607A4F2A, false).build());
        registerBuiltin(AppearanceTraitSpec.builder("crystal").priority(40)
                .flag("crystal")
                .layer(AppearanceLayerSpec.accessory("accessory.crystal", AppearanceLayerSpec.CAP_ACCESSORY,
                        "crystal", tex("gene_crystal.png"), 40, "primary", 0xFFFFFFFF, false, false))
                .aura(0x5538BDF8, true).build());
        registerBuiltin(AppearanceTraitSpec.builder("armor").priority(45)
                .flag("armor")
                .layer(AppearanceLayerSpec.accessory("accessory.armor", AppearanceLayerSpec.CAP_ACCESSORY,
                        "armor", tex("gene_armor.png"), 42, "white", 0xFFFFFFFF, false, false))
                .aura(0x5594A3B8, false).build());
        registerBuiltin(AppearanceTraitSpec.builder("giant").priority(80)
                .excludes("miniature").scaleRule("giant").flag("giant").build());
        registerBuiltin(AppearanceTraitSpec.builder("glow").priority(50)
                .flag("glow")
                .layer(AppearanceLayerSpec.overlay("overlay.glow", tex("glow_overlay.png"), 30, true, true))
                .layer(AppearanceLayerSpec.accessory("accessory.glow", AppearanceLayerSpec.CAP_GLOW,
                        "glow", tex("gene_glow.png"), 50, "glow", 0xFFFFFFFF, true, false))
                .aura(0x60B8F5FF, true).build());
        registerBuiltin(AppearanceTraitSpec.builder("spike").priority(40)
                .flag("spike")
                .layer(AppearanceLayerSpec.accessory("accessory.spikes", AppearanceLayerSpec.CAP_ACCESSORY,
                        "spikes", tex("gene_fang.png"), 40, "white", 0xFFFFFFFF, false, false))
                .aura(0x55E7D8B8, false).build());
        registerBuiltin(AppearanceTraitSpec.builder("toxic_spines").priority(55).paletteOrder(10)
                .flag("toxicSpines", "spike")
                .palette(0xFF86EFAC, 0xFFA78BFA, 0xFFB5FFD1)
                .layer(AppearanceLayerSpec.accessory("accessory.spikes", AppearanceLayerSpec.CAP_ACCESSORY,
                        "spikes", tex("gene_fang.png"), 95, "fixed", 0xFF86EFAC, false, false))
                .aura(0x6086EFAC, true).build());
        registerBuiltin(AppearanceTraitSpec.builder("bioluminescence").priority(55).paletteOrder(20)
                .flag("bioluminescence", "glow")
                .palette(0xFF4FE3C1, 0xFF99F6E4, 0xFF5EEAD4)
                .layer(AppearanceLayerSpec.overlay("overlay.glow", tex("glow_overlay.png"), 35, true, true))
                .layer(AppearanceLayerSpec.accessory("accessory.biolum", AppearanceLayerSpec.CAP_GLOW,
                        "biolum", tex("gene_biolum.png"), 55, "fixed", 0xFF9FF7E8, true, false))
                .layer(AppearanceLayerSpec.accessory("accessory.glow", AppearanceLayerSpec.CAP_GLOW,
                        "glow", tex("gene_glow.png"), 55, "glow", 0xFFFFFFFF, true, false))
                .aura(0x604FE3C1, true).build());
        registerBuiltin(AppearanceTraitSpec.builder("luminous").priority(55).paletteOrder(30)
                .flag("luminous")
                .palette(0, 0, 0xFF9DFF57)
                .layer(AppearanceLayerSpec.overlay("overlay.luminous", tex("luminous_overlay.png"), 40, true, false))
                .layer(AppearanceLayerSpec.accessory("accessory.luminous", AppearanceLayerSpec.CAP_GLOW,
                        "luminous", tex("gene_luminous.png"), 50, "white", 0xFFFFFFFF, true, false))
                .aura(0x709DFF57, true).build());
        registerBuiltin(AppearanceTraitSpec.builder("thorn_armor").priority(45)
                .flag("thorn")
                .layer(AppearanceLayerSpec.accessory("accessory.thorn", AppearanceLayerSpec.CAP_ACCESSORY,
                        "thorn", tex("gene_thorn.png"), 50, "fixed", 0xFFA855F7, false, false))
                .aura(0x60C084FC, false).build());
        registerBuiltin(AppearanceTraitSpec.builder("frost_adaptation").priority(55).paletteOrder(40)
                .flag("frost")
                .palette(0xFFBAE6FD, 0xFFFFFFFF, 0)
                .layer(AppearanceLayerSpec.accessory("accessory.frost", AppearanceLayerSpec.CAP_ACCESSORY,
                        "frost", tex("gene_frost.png"), 45, "primary", 0xFFFFFFFF, false, false))
                .aura(0x70BAE6FD, true).build());
        registerBuiltin(AppearanceTraitSpec.builder("miniature").priority(70)
                .excludes("giant").scaleRule("miniature").flag("miniature").build());
        registerBuiltin(AppearanceTraitSpec.builder("hollow_bones").priority(50)
                .scaleRule("slender").flag("slender").build());
        registerBuiltin(AppearanceTraitSpec.builder("climbing_claws").priority(45)
                .flag("claws")
                .layer(AppearanceLayerSpec.accessory("accessory.claws", AppearanceLayerSpec.CAP_ACCESSORY,
                        "claws", tex("gene_claw.png"), 50, "fixed", 0xFFD6F3FF, false, false))
                .aura(0x557DD3FC, false).build());
        registerBuiltin(AppearanceTraitSpec.builder("aquatic_adaptation").priority(45)
                .flag("fins")
                .layer(AppearanceLayerSpec.accessory("accessory.fins", AppearanceLayerSpec.CAP_ACCESSORY,
                        "fins", tex("gene_fin.png"), 45, "fixed", 0xFF7DD3FC, false, true))
                .aura(0x607DD3FC, false).build());
        registerBuiltin(AppearanceTraitSpec.builder("translucent_skin").priority(55)
                .flag("translucent")
                .layer(new AppearanceLayerSpec("overlay.translucent", AppearanceLayerSpec.CAP_TRANSPARENCY,
                        "model", AppearanceLayerSpec.TYPE_OVERLAY, tex("gene_translucent.png"), 60,
                        "white", 0xFFFFFFFF, false, true))
                .aura(0x45BFE9F5, true).build());
        registerBuiltin(AppearanceTraitSpec.builder("silk_spinneret").priority(45)
                .flag("silk")
                .layer(AppearanceLayerSpec.accessory("accessory.silk", AppearanceLayerSpec.CAP_ACCESSORY,
                        "silk", tex("gene_silk.png"), 45, "fixed", 0xFFB5F5EC, false, false))
                .aura(0x555EEAD4, false).build());
        registerBuiltin(AppearanceTraitSpec.builder("tail_club").priority(45)
                .flag("tailClub")
                .layer(AppearanceLayerSpec.accessory("accessory.tail", AppearanceLayerSpec.CAP_ACCESSORY,
                        "tail", tex("gene_tail.png"), 45, "white", 0xFFFFFFFF, false, false))
                .aura(0x6078716C, false).build());
        registerBuiltin(AppearanceTraitSpec.builder("venom_fang").priority(45)
                .flag("venomFangs")
                .layer(AppearanceLayerSpec.accessory("accessory.fangs", AppearanceLayerSpec.CAP_ACCESSORY,
                        "fangs", tex("gene_fang.png"), 45, "fixed", 0xFFE9D5FF, false, false))
                .layer(AppearanceLayerSpec.accessory("accessory.venom_drops", AppearanceLayerSpec.CAP_GLOW,
                        "venomDrops", tex("gene_venom.png"), 46, "white", 0xFFFFFFFF, true, false))
                .aura(0x557C3AED, true).build());
    }

    public static synchronized AppearanceTraitSpec registerExtension(String ownerNamespace, AppearanceTraitSpec spec) {
        return registerExtension(ownerNamespace, "", "", spec);
    }

    public static synchronized AppearanceTraitSpec registerExtension(String ownerNamespace, String extensionId,
            String contributionId, AppearanceTraitSpec spec) {
        if (frozen) {
            throw new IllegalStateException("appearance trait registry is frozen");
        }
        if (spec == null) {
            throw new IllegalArgumentException("appearance trait spec must not be null");
        }
        String id = spec.id();
        if (id.indexOf(':') < 0 && ownerNamespace != null && !ownerNamespace.isBlank()) {
            id = ownerNamespace.trim().toLowerCase(Locale.ROOT) + ":" + id;
            spec = new AppearanceTraitSpec(id, spec.priority(), spec.paletteOrder(), spec.capabilities(),
                    spec.excludes(), spec.layers(), spec.flags(), spec.primaryColor(), spec.accentColor(),
                    spec.glowColor(), spec.auraColor(), spec.auraEmissive(), spec.scaleRule(),
                    spec.descriptionKey().startsWith("trait.genecore.") ? "trait." + ownerNamespace.trim().toLowerCase(Locale.ROOT)
                            + "." + spec.id() : spec.descriptionKey());
        }
        if (id.indexOf(':') < 0 && !TRAITS.containsKey(id)) {
            throw new IllegalArgumentException("extension trait id must be namespaced: " + id);
        }
        if (EXTENSION_IDS.contains(id) || (TRAITS.containsKey(id) && !isBuiltin(id))) {
            throw new IllegalArgumentException("appearance trait already registered: " + id);
        }
        if (TRAITS.containsKey(id)) {
            throw new IllegalArgumentException("cannot replace core appearance trait: " + id);
        }
        TRAITS.put(id, spec);
        EXTENSION_IDS.add(id);
        if (extensionId != null && !extensionId.isBlank()) {
            OWNERS.put(id, extensionId);
        }
        if (contributionId != null && !contributionId.isBlank()) {
            CONTRIBUTIONS.put(id, contributionId);
        }
        version++;
        return spec;
    }

    private static boolean isBuiltin(String id) {
        return !EXTENSION_IDS.contains(id) && TRAITS.containsKey(id);
    }

    /**
     * Legacy gene-metadata trait names kept for save/data compatibility. Core gene definitions and
     * old saves refer to these short names while the canonical trait definitions use descriptive
     * ids; resolution always maps to the canonical registered trait id.
     */
    private static final Map<String, String> LEGACY_ALIASES = Map.of(
            "feather", "chicken_feather",
            "hide", "cow_hide",
            "slender", "hollow_bones",
            "claws", "climbing_claws",
            "fins", "aquatic_adaptation",
            "translucent", "translucent_skin",
            "frost", "frost_adaptation",
            "armored_tail", "tail_club",
            "venom_fangs", "venom_fang");

    /** Maps a legacy short trait name (or canonical id) to the canonical trait id when registered. */
    public static synchronized String resolveTraitId(String id) {
        if (id == null) {
            return "";
        }
        String key = id.trim().toLowerCase(Locale.ROOT);
        String alias = LEGACY_ALIASES.get(key);
        if (alias != null && TRAITS.containsKey(alias)) {
            return alias;
        }
        return key;
    }

    public static synchronized AppearanceTraitSpec get(String id) {
        if (id == null) {
            return null;
        }
        String key = resolveTraitId(id);
        return active(key) ? TRAITS.get(key) : null;
    }

    public static synchronized boolean contains(String id) {
        return get(id) != null;
    }

    /** Internal resolver helper: returns the spec for an already accepted trait id. */
    public static synchronized AppearanceTraitSpec requireForResolver(String id) {
        AppearanceTraitSpec spec = get(id);
        if (spec == null) {
            throw new IllegalArgumentException("Unknown appearance trait: " + id);
        }
        return spec;
    }

    public static synchronized Collection<AppearanceTraitSpec> all() {
        ArrayList<AppearanceTraitSpec> result = new ArrayList<>();
        for (Map.Entry<String, AppearanceTraitSpec> entry : TRAITS.entrySet()) {
            if (active(entry.getKey())) {
                result.add(entry.getValue());
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static synchronized List<String> ids() {
        ArrayList<String> result = new ArrayList<>();
        for (String id : TRAITS.keySet()) {
            if (active(id)) {
                result.add(id);
            }
        }
        return List.copyOf(result);
    }

    public static synchronized long version() {
        return version;
    }

    public static synchronized void freeze() {
        frozen = true;
    }

    public static synchronized void resetExtensions() {
        for (String id : EXTENSION_IDS) {
            TRAITS.remove(id);
        }
        EXTENSION_IDS.clear();
        CONTRIBUTIONS.clear();
        OWNERS.clear();
        frozen = false;
        version++;
    }

    static final class Snapshot {
        private final Map<String, AppearanceTraitSpec> traits;
        private final Set<String> extensionIds;
        private final Map<String, String> contributions;
        private final Map<String, String> owners;
        private final boolean frozen;
        private final long version;

        private Snapshot(Map<String, AppearanceTraitSpec> traits, Set<String> extensionIds,
                Map<String, String> contributions, Map<String, String> owners, boolean frozen, long version) {
            this.traits = new LinkedHashMap<>(traits);
            this.extensionIds = new LinkedHashSet<>(extensionIds);
            this.contributions = new LinkedHashMap<>(contributions);
            this.owners = new LinkedHashMap<>(owners);
            this.frozen = frozen;
            this.version = version;
        }
    }

    static synchronized Snapshot snapshotState() {
        return new Snapshot(TRAITS, EXTENSION_IDS, CONTRIBUTIONS, OWNERS, frozen, version);
    }

    static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        TRAITS.clear();
        TRAITS.putAll(snapshot.traits);
        EXTENSION_IDS.clear();
        EXTENSION_IDS.addAll(snapshot.extensionIds);
        CONTRIBUTIONS.clear();
        CONTRIBUTIONS.putAll(snapshot.contributions);
        OWNERS.clear();
        OWNERS.putAll(snapshot.owners);
        frozen = snapshot.frozen;
        version = snapshot.version;
    }
}
