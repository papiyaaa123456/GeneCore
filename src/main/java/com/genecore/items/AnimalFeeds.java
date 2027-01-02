package com.genecore.items;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import com.genecore.registry.ModItems;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Feed rules for animal-hosting machines. Culture medium is laboratory material and is never
 * accepted as animal feed. A chamber accepts either the universal feed item or the real preferred
 * food of the hosted species (pig -> carrot, sheep -> wheat, chicken -> seeds, ...).
 */
public final class AnimalFeeds {
    public static final int SPECIFIC_FOOD_UNITS = 4;
    public static final int GENERAL_FEED_UNITS = 16;

    private static final Map<String, Set<Item>> SPECIFIC = new HashMap<>();
    private static final Set<Item> ALL_SPECIFIC;

    static {
        // Vanilla ageable / common animals.
        register("minecraft:cow", Items.WHEAT);
        register("minecraft:mooshroom", Items.WHEAT);
        register("minecraft:sheep", Items.WHEAT);
        register("minecraft:pig", Items.CARROT, Items.POTATO, Items.BEETROOT);
        register("minecraft:chicken", Items.WHEAT_SEEDS, Items.BEETROOT_SEEDS, Items.MELON_SEEDS,
                Items.PUMPKIN_SEEDS);
        register("minecraft:rabbit", Items.CARROT, Items.GOLDEN_CARROT, Items.DANDELION);
        register("minecraft:horse", Items.WHEAT, Items.APPLE, Items.GOLDEN_CARROT, Items.HAY_BLOCK);
        register("minecraft:donkey", Items.WHEAT, Items.APPLE, Items.GOLDEN_CARROT, Items.HAY_BLOCK);
        register("minecraft:mule", Items.WHEAT, Items.APPLE, Items.GOLDEN_CARROT, Items.HAY_BLOCK);
        register("minecraft:llama", Items.WHEAT, Items.HAY_BLOCK);
        register("minecraft:trader_llama", Items.WHEAT, Items.HAY_BLOCK);
        register("minecraft:camel", Items.CACTUS);
        register("minecraft:wolf", Items.BEEF, Items.PORKCHOP, Items.CHICKEN, Items.MUTTON, Items.RABBIT,
                Items.COD, Items.SALMON, Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_CHICKEN,
                Items.COOKED_MUTTON, Items.COOKED_RABBIT, Items.COOKED_COD, Items.COOKED_SALMON);
        register("minecraft:cat", Items.COD, Items.SALMON, Items.COOKED_COD, Items.COOKED_SALMON);
        register("minecraft:ocelot", Items.COD, Items.SALMON);
        register("minecraft:fox", Items.SWEET_BERRIES, Items.GLOW_BERRIES);
        register("minecraft:panda", Items.BAMBOO);
        register("minecraft:polar_bear", Items.COD, Items.SALMON, Items.COOKED_COD, Items.COOKED_SALMON);
        register("minecraft:turtle", Items.SEAGRASS);
        register("minecraft:bee", Items.DANDELION, Items.POPPY, Items.BLUE_ORCHID, Items.ALLIUM,
                Items.AZURE_BLUET, Items.RED_TULIP, Items.ORANGE_TULIP, Items.WHITE_TULIP, Items.PINK_TULIP,
                Items.OXEYE_DAISY, Items.CORNFLOWER, Items.LILY_OF_THE_VALLEY, Items.SUNFLOWER, Items.LILAC,
                Items.ROSE_BUSH, Items.PEONY);
        register("minecraft:strider", Items.WARPED_FUNGUS);
        register("minecraft:frog", Items.SLIME_BALL);
        register("minecraft:armadillo", Items.SPIDER_EYE);
        register("minecraft:sniffer", Items.TORCHFLOWER_SEEDS, Items.PITCHER_POD);
        register("minecraft:villager", Items.BREAD, Items.CARROT, Items.POTATO, Items.BEETROOT);

        // GeneCore native species.
        register("genecore:emberback_boar", Items.CARROT, Items.POTATO, Items.BEETROOT);
        register("genecore:frosthorn_ram", Items.WHEAT);
        register("genecore:frost_crystal_sheep", Items.WHEAT);
        register("genecore:thorn_cow", Items.WHEAT);
        register("genecore:luminous_chicken", Items.WHEAT_SEEDS, Items.BEETROOT_SEEDS, Items.MELON_SEEDS,
                Items.PUMPKIN_SEEDS);
        register("genecore:lumen_weaver", Items.ROTTEN_FLESH, Items.SPIDER_EYE, Items.FERMENTED_SPIDER_EYE);
        register("genecore:crystalback_borer", Items.AMETHYST_SHARD);
        Set<Item> all = new java.util.HashSet<>();
        for (Set<Item> foods : SPECIFIC.values()) {
            all.addAll(foods);
        }
        ALL_SPECIFIC = Set.copyOf(all);
    }

    private AnimalFeeds() {
    }

    private static void register(String speciesId, Item... foods) {
        SPECIFIC.put(speciesId, Set.of(foods));
    }

    public static boolean isGeneralFeed(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModItems.GENERAL_FEED.get());
    }

    /** True when the item is a food explicitly associated with the given species. */
    public static boolean isSpeciesFood(ItemStack stack, String speciesId) {
        if (stack == null || stack.isEmpty() || speciesId == null) {
            return false;
        }
        Set<Item> foods = SPECIFIC.get(speciesId);
        return foods != null && foods.contains(stack.getItem());
    }

    /** Universal feed or the species' preferred food. */
    public static boolean isFoodFor(ItemStack stack, String speciesId) {
        return isGeneralFeed(stack) || isSpeciesFood(stack, speciesId);
    }

    /** True when this item is any feed/food item known to the feed table (general feed included). */
    public static boolean isAnyFood(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return isGeneralFeed(stack) || ALL_SPECIFIC.contains(stack.getItem());
    }

    /** Food units supplied to the bio-production chamber: general feed is concentrated, crops are 4 units. */
    public static int productionUnits(ItemStack stack) {
        if (isGeneralFeed(stack)) {
            return GENERAL_FEED_UNITS;
        }
        return isAnyFood(stack) ? SPECIFIC_FOOD_UNITS : 0;
    }

    /** Feed items that can be shown/used for a species, for future recipe-viewer integration. */
    public static Set<Item> foodsFor(String speciesId) {
        return speciesId == null ? Set.of() : SPECIFIC.getOrDefault(speciesId, Set.of());
    }
}
