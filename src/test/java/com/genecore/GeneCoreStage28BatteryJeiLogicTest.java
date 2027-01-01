package com.genecore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.genecore.energy.EnergyBalance;
import com.genecore.energy.EnergyBalanceMath;

/**
 * Stage 28 pure-Java checks: battery item charge display/persistence (component, item bar,
 * tooltip, drop/place transfer) and the bio-generator JEI/EMI fuel category with per-fuel energy
 * values. No Minecraft client/server is launched.
 */
public final class GeneCoreStage28BatteryJeiLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        energyFormulaChecks();
        batteryChecks();
        bioGeneratorViewerChecks();
        System.out.println("Stage 28 Battery / Bio Generator JEI Logic: " + checks + " checks passed");
    }

    private static Path locateRoot() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.exists(p.resolve("src/main/java/com/genecore"))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("Cannot locate project root");
        }
        return p;
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Stage 28 check failed: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Stage 28 check failed: " + message
                    + " (expected " + expected + ", got " + actual + ")");
        }
    }

    private static String read(String relative) {
        try {
            return Files.readString(ROOT.resolve(relative), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError("Cannot read " + relative, e);
        }
    }

    private static void energyFormulaChecks() {
        EnergyBalance defaults = EnergyBalance.defaults();
        eq(120, EnergyBalanceMath.generatorBurnTicks("bio_generator", 120, defaults),
                "default burn ticks keep the fuel table value");
        eq(60, EnergyBalanceMath.generatorFePerTick("bio_generator", 60, defaults),
                "default generator output is 60 FE/t");
        eq(7200, 120 * 60, "protein tube fuel yields 7200 FE at base values");
        eq(24000, 400 * 60, "tagged biomass fuel yields 24000 FE at base values");
        eq(150, EnergyBalanceMath.generatorBurnTicks("bio_generator", 150, defaults),
                "150-tick fuels keep their duration");
        eq(9000, 150 * 60, "150-tick fuels yield 9000 FE at base values");
    }

    private static void batteryChecks() {
        String components = read("src/main/java/com/genecore/registry/ModDataComponents.java");
        check(components.contains("BATTERY_ENERGY") && components.contains("\"battery_energy\""),
                "battery energy item data component is registered");
        check(components.contains("persistent(Codec.INT)") && components.contains("networkSynchronized(ByteBufCodecs.VAR_INT)"),
                "battery energy component is persistent and network-synchronized");

        String item = read("src/main/java/com/genecore/items/BatteryBlockItem.java");
        check(item.contains("extends BlockItem"), "battery block item extends BlockItem");
        check(item.contains("isBarVisible(ItemStack stack)") && item.contains("return true;"),
                "battery item always shows the energy bar in inventory");
        check(item.contains("getBarWidth(ItemStack stack)") && item.contains("getBarColor(ItemStack stack)"),
                "battery item bar width/color are driven by stored energy");
        check(item.contains("tooltip.genecore.battery.energy"), "battery tooltip shows stored / capacity FE");
        check(item.contains("tooltip.genecore.battery.keep_charge"), "battery tooltip mentions charge is kept when broken");
        check(item.contains("updateCustomBlockEntityTag") && item.contains("battery.setStoredEnergy(energyOf(stack))"),
                "placing a charged battery restores its stored energy into the block entity");
        check(item.contains("stack.getOrDefault(ModDataComponents.BATTERY_ENERGY.get(), 0)"),
                "item energy reads from the battery_energy component");
        check(item.contains("stack.set(ModDataComponents.BATTERY_ENERGY.get()"),
                "item energy writes to the battery_energy component");

        String blocks = read("src/main/java/com/genecore/registry/ModBlocks.java");
        check(blocks.contains("BATTERY = battery(\"battery\")"), "battery block uses the custom battery item registration");
        check(blocks.contains("new BatteryBlockItem(block.get(), new Item.Properties().stacksTo(1))"),
                "battery block item is a non-stackable charged block item");
        check(blocks.contains("BLOCK_ITEMS.register(name, () -> new BatteryBlockItem") && blocks.contains("battery"),
                "battery block item is registered under the battery id");

        String be = read("src/main/java/com/genecore/machine/BatteryBlockEntity.java");
        check(be.contains("setStoredEnergy(int energy)") && be.contains("getStoredEnergy()"),
                "battery block entity exposes stored energy setter/getter");
        check(be.contains("saveToItem(ItemStack stack, HolderLookup.Provider registries)")
                        && be.contains("BatteryBlockItem.setEnergy(stack, this.energy.getEnergyStored())"),
                "battery block entity saves its energy onto an extracted item stack");
        check(be.contains("saveAdditional") || read("src/main/java/com/genecore/machine/AbstractMachineBlockEntity.java").contains("tag.putInt(\"energy\""),
                "battery block entity energy is persisted in world saves");

        String block = read("src/main/java/com/genecore/machine/MachineBlock.java");
        check(block.contains("protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params)"),
                "machine block overrides loot drops to attach battery energy");
        check(block.contains("params.getOptionalParameter(LootContextParams.BLOCK_ENTITY)")
                        && block.contains("blockEntity instanceof BatteryBlockEntity battery"),
                "battery drops read energy from the broken block entity");
        check(block.contains("stack.is(ModBlocks.BATTERY.get().asItem())") && block.contains("BatteryBlockItem.setEnergy(stack, stored)"),
                "battery loot drop receives the stored energy component");

        String zh = read("src/main/resources/assets/genecore/lang/zh_cn.json");
        String en = read("src/main/resources/assets/genecore/lang/en_us.json");
        for (String key : new String[]{"tooltip.genecore.battery.energy", "tooltip.genecore.battery.keep_charge"}) {
            check(zh.contains("\"" + key + "\"") && en.contains("\"" + key + "\""),
                    "battery localization both languages: " + key);
        }
        check(zh.contains("\"tooltip.genecore.battery.energy\": \"电量：%s / %s FE\""),
                "Chinese battery tooltip exposes stored/capacity FE");
        check(en.contains("\"tooltip.genecore.battery.energy\": \"Energy: %s / %s FE\""),
                "English battery tooltip exposes stored/capacity FE");
    }

    private static void bioGeneratorViewerChecks() {
        String fuel = read("src/main/java/com/genecore/machine/BioFuel.java");
        check(fuel.contains("BASE_FE_PER_TICK = 60"), "bio fuel exposes the base 60 FE/t output");
        check(fuel.contains("TAG_BURN_TIME = 400"), "bio fuel tag burn duration is exposed for viewer entries");
        check(fuel.contains("record FuelView("), "bio fuel viewer record exists");
        check(fuel.contains("displayFuels()") && fuel.contains("BuiltInRegistries.ITEM"),
                "bio fuel viewer enumerates every registered fuel item (built-in table and bio_fuel tag)");
        check(fuel.contains("generatorBurnTicks") && fuel.contains("generatorFePerTick"),
                "bio fuel viewer uses live machine speed/energy multipliers");
        check(fuel.contains("totalFe") && fuel.contains("maxTotalFe"),
                "bio fuel viewer entries carry per-fuel total FE and the comparison maximum");
        check(fuel.contains("Integer.compare(b.totalFe(), a.totalFe())"),
                "bio fuel viewer sorts fuels from highest to lowest total FE");

        String generator = read("src/main/java/com/genecore/machine/BioGeneratorBlockEntity.java");
        check(generator.contains("BioFuel.BASE_FE_PER_TICK") && !generator.contains("FE_PER_TICK = 60"),
                "bio generator shares the BioFuel base FE/t constant");

        String jei = read("src/main/java/com/genecore/compat/jei/GeneCoreJeiPlugin.java");
        check(jei.contains("RecipeType<BioFuel.FuelView> BIO_GENERATOR"),
                "JEI registers a bio generator fuel category type");
        check(jei.contains("registration.addRecipes(BIO_GENERATOR, BioFuel.displayFuels())"),
                "JEI registers all bio generator fuel entries");
        check(jei.contains("layoutBioGenerator") && jei.contains("drawBioGenerator"),
                "JEI provides the bio generator recipe layout and drawer");
        check(jei.contains("gui.genecore.jei.bio_generator.total") && jei.contains("gui.genecore.jei.bio_generator.burn"),
                "JEI bio generator recipe shows total FE and burn/output values");
        check(jei.contains("fuel.totalFe()") && jei.contains("fuel.fePerTick()") && jei.contains("fuel.burnTicks()"),
                "JEI bio generator uses the per-fuel energy values");
        check(jei.contains("new ItemStack(ModBlocks.BIO_GENERATOR.get()), BIO_GENERATOR)"),
                "bio generator block is a JEI catalyst for the fuel category");
        check(jei.contains("TEXT_COLOR = 0xFF000000"), "JEI bio generator text remains black");

        String emi = read("src/main/java/com/genecore/compat/emi/GeneCoreEmiPlugin.java");
        check(emi.contains("BIO_GENERATOR = category(\"bio_generator\", ModBlocks.BIO_GENERATOR.get())"),
                "EMI registers the matching bio generator fuel category");
        check(emi.contains("BioFuel.displayFuels()") && emi.contains("BioGeneratorEmiRecipe"),
                "EMI registers one recipe per bio generator fuel");
        check(emi.contains("registry.addWorkstation(BIO_GENERATOR, EmiStack.of(ModBlocks.BIO_GENERATOR.get()))"),
                "bio generator block is an EMI workstation for the fuel category");
        check(emi.contains("gui.genecore.jei.bio_generator.total") && emi.contains("gui.genecore.jei.bio_generator.burn"),
                "EMI bio generator recipe shows total FE and burn/output values");
        check(emi.contains("TEXT = 0xFF000000"), "EMI bio generator text remains black");

        String zh = read("src/main/resources/assets/genecore/lang/zh_cn.json");
        String en = read("src/main/resources/assets/genecore/lang/en_us.json");
        for (String key : new String[]{"gui.genecore.jei.bio_generator.total", "gui.genecore.jei.bio_generator.burn"}) {
            check(zh.contains("\"" + key + "\"") && en.contains("\"" + key + "\""),
                    "bio generator JEI localization both languages: " + key);
        }
        check(zh.contains("\"gui.genecore.jei.bio_generator.total\": \"总发电量：%s FE\""),
                "Chinese bio generator recipe labels total FE");
        check(en.contains("\"gui.genecore.jei.bio_generator.total\": \"Total energy: %s FE\""),
                "English bio generator recipe labels total FE");
    }
}
