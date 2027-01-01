package com.genecore.genecore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.annotation.Nullable;

import com.genecore.GeneCore;

import net.minecraft.resources.ResourceLocation;

/**
 * Unified mapping from the six Stage 3 core genes (plus legacy aliases that already drive the
 * Stage 2 appearance layers) to the trait rows shown in the growth monitor. Rendering and
 * attribute code stay keyed by gene ids; this enum provides the single display/icon mapping.
 */
public enum PhenotypeTrait {
    CRYSTAL("crystal", "phenotype_crystal", GeneCatalog.CRYSTAL, GeneCatalog.BIOLUMINESCENCE),
    ARMOR("armor", "phenotype_armor", GeneCatalog.ARMOR, GeneCatalog.COW_HIDE),
    GLOW("glow", "phenotype_glow", GeneCatalog.GLOW, GeneCatalog.BIOLUMINESCENCE),
    SWIFT("swift", "phenotype_swift", GeneCatalog.SWIFT, null),
    SPIKE("spike", "phenotype_spike", GeneCatalog.SPIKE, GeneCatalog.TOXIC_SPINES),
    GIANT("giant", "gene_giant", GeneCatalog.GIANT, GeneCatalog.HARDY_CONSTITUTION);

    private final String key;
    private final String iconName;
    private final String primaryGene;
    @Nullable
    private final String legacyAlias;

    PhenotypeTrait(String key, String iconName, String primaryGene, @Nullable String legacyAlias) {
        this.key = key;
        this.iconName = iconName;
        this.primaryGene = primaryGene;
        this.legacyAlias = legacyAlias;
    }

    public String key() {
        return this.key;
    }

    public String primaryGene() {
        return this.primaryGene;
    }

    @Nullable
    public String legacyAlias() {
        return this.legacyAlias;
    }

    public boolean isExpressed(GeneticProfile profile) {
        if (profile == null) {
            return false;
        }
        return profile.isActive(this.primaryGene)
                || (this.legacyAlias != null && profile.isActive(this.legacyAlias));
    }

    /** All currently expressed traits in stable enum order. */
    public static List<PhenotypeTrait> activeTraits(@Nullable GeneticProfile profile) {
        if (profile == null || profile.isEmpty()) {
            return List.of();
        }
        List<PhenotypeTrait> result = new ArrayList<>();
        for (PhenotypeTrait trait : values()) {
            if (trait.isExpressed(profile)) {
                result.add(trait);
            }
        }
        return List.copyOf(result);
    }

    public static List<String> activeTraitNames(@Nullable GeneticProfile profile) {
        return activeTraits(profile).stream().map(Enum::name).toList();
    }

    @Nullable
    public static PhenotypeTrait byName(String name) {
        if (name == null) {
            return null;
        }
        for (PhenotypeTrait trait : values()) {
            if (trait.name().equalsIgnoreCase(name)) {
                return trait;
            }
        }
        return null;
    }

    public String nameKey() {
        return "growth.genecore.phenotype." + this.key;
    }

    public String descriptionKey() {
        return "growth.genecore.phenotype." + this.key + ".desc";
    }

    public ResourceLocation iconTexture() {
        return GeneCore.rl("textures/item/" + this.iconName + ".png");
    }

    public String iconName() {
        return this.iconName;
    }

    public String keyLower() {
        return this.key.toLowerCase(Locale.ROOT);
    }
}