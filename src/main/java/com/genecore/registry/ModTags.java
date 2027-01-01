package com.genecore.registry;

import com.genecore.GeneCore;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

public final class ModTags {
    private ModTags() {
    }

    public static final class Items {
        public static final TagKey<Item> PCR_TEMPLATES = create("pcr_templates");
        public static final TagKey<Item> SCAN_TARGETS = create("scan_targets");
        public static final TagKey<Item> BIO_FUEL = create("bio_fuel");
        public static final TagKey<Item> BASE_EMBRYOS = create("base_embryos");
        public static final TagKey<Item> SAMPLE_TUBES = create("sample_tubes");

        private Items() {
        }

        private static TagKey<Item> create(String path) {
            return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(GeneCore.MODID, path));
        }
    }
}
