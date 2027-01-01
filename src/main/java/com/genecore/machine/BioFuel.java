package com.genecore.machine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.config.MachineEnergyConfig;
import com.genecore.energy.EnergyBalance;
import com.genecore.energy.EnergyBalanceMath;
import com.genecore.energy.MachineEnergyRegistry;
import com.genecore.registry.ModItems;
import com.genecore.registry.ModTags;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Burn times (ticks) for the bio generator. Extra fuels can be added through the {@code genecore:bio_fuel} tag. */
public final class BioFuel {
    /** Base output per burning tick before the machine energy multiplier. */
    public static final int BASE_FE_PER_TICK = 60;
    /** Burn time for items declared by the {@code genecore:bio_fuel} tag. */
    public static final int TAG_BURN_TIME = 400;

    private static final Map<Item, Integer> BURN_TIMES = new LinkedHashMap<>();

    static {
        // Stage 14 balance: 120 ticks * 60 FE/t = 7200 FE, below the 12000 FE gene-extraction cost
        // of the cheapest protein-producing recipes (egg / chicken sample), closing the FE-positive loop.
        BURN_TIMES.put(ModItems.PROTEIN_SAMPLE_TUBE.get(), 120);
        BURN_TIMES.put(Items.SUGAR, 200);
        BURN_TIMES.put(Items.WHEAT, 200);
        BURN_TIMES.put(Items.EGG, 150);
        BURN_TIMES.put(Items.FEATHER, 80);
        BURN_TIMES.put(Items.LEATHER, 250);
        BURN_TIMES.put(Items.WHITE_WOOL, 200);
        BURN_TIMES.put(Items.ROTTEN_FLESH, 150);
        BURN_TIMES.put(Items.BEEF, 180);
        BURN_TIMES.put(Items.PORKCHOP, 180);
        BURN_TIMES.put(Items.MUTTON, 180);
        BURN_TIMES.put(Items.CHICKEN, 180);
        BURN_TIMES.put(Items.RABBIT, 150);
        BURN_TIMES.put(Items.BREAD, 250);
        BURN_TIMES.put(Items.COOKIE, 120);
        BURN_TIMES.put(Items.APPLE, 200);
        BURN_TIMES.put(Items.MELON_SLICE, 120);
        BURN_TIMES.put(Items.BONE, 150);
    }

    /**
     * One JEI/EMI bio-generator fuel entry. {@code burnTicks}/{@code fePerTick}/{@code totalFe} are
     * the live values after the machine speed and energy multipliers; {@code maxTotalFe} is the
     * largest fuel total in the same list, used to draw a comparable energy bar.
     */
    public record FuelView(ItemStack input, int baseBurnTicks, int burnTicks, int fePerTick, int totalFe,
            int maxTotalFe) {
    }

    private BioFuel() {
    }

    public static int burnTime(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        if (stack.is(ModTags.Items.BIO_FUEL)) {
            return TAG_BURN_TIME;
        }
        return BURN_TIMES.getOrDefault(stack.getItem(), 0);
    }

    /**
     * Lists every item that the bio generator accepts as fuel (built-in table plus the
     * {@code genecore:bio_fuel} tag, including fuels added by other mods), sorted from highest to
     * lowest total FE so JEI/EMI let players compare biomass energy yields at a glance.
     */
    public static List<FuelView> displayFuels() {
        EnergyBalance settings = MachineEnergyConfig.settings();
        int fePerTick = EnergyBalanceMath.generatorFePerTick(MachineEnergyRegistry.BIO_GENERATOR,
                BASE_FE_PER_TICK, settings);
        int maxBaseBurn = TAG_BURN_TIME;
        for (int burn : BURN_TIMES.values()) {
            maxBaseBurn = Math.max(maxBaseBurn, burn);
        }
        int maxTotalFe = Math.max(1, EnergyBalanceMath.generatorBurnTicks(MachineEnergyRegistry.BIO_GENERATOR,
                maxBaseBurn, settings) * fePerTick);

        List<FuelView> fuels = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = new ItemStack(item);
            if (stack.isEmpty()) {
                continue;
            }
            int baseBurn = burnTime(stack);
            if (baseBurn <= 0) {
                continue;
            }
            int burnTicks = EnergyBalanceMath.generatorBurnTicks(MachineEnergyRegistry.BIO_GENERATOR,
                    baseBurn, settings);
            fuels.add(new FuelView(stack, baseBurn, burnTicks, fePerTick, burnTicks * fePerTick, maxTotalFe));
        }
        fuels.sort((a, b) -> {
            int byTotal = Integer.compare(b.totalFe(), a.totalFe());
            if (byTotal != 0) {
                return byTotal;
            }
            return BuiltInRegistries.ITEM.getKey(a.input().getItem()).toString()
                    .compareTo(BuiltInRegistries.ITEM.getKey(b.input().getItem()).toString());
        });
        return fuels;
    }
}
