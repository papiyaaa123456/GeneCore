package com.genecore.registry;

import com.genecore.GeneCore;
import com.genecore.automation.AutomationControllerMenu;
import com.genecore.machine.MachineLayout;
import com.genecore.machine.MachineMenu;
import com.genecore.machine.MatingChamberMenu;
import com.genecore.machine.MutagenChamberMenu;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Menu types for all machines. The block position is sent as extra data when the menu is opened,
 * the factory lambda reads it on the client.
 */
public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, GeneCore.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> GENE_EXTRACTOR = register("gene_extractor", MachineLayout.GENE_EXTRACTOR);
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> PCR_CYCLER = register("pcr_cycler", MachineLayout.PCR_CYCLER);
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> REVERSE_TRANSCRIPTION = register("reverse_transcription_machine", MachineLayout.REVERSE_TRANSCRIPTION);
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> ELECTROPHORESIS = register("electrophoresis_unit", MachineLayout.ELECTROPHORESIS);
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> GENE_SCANNER = register("gene_scanner", MachineLayout.GENE_SCANNER);
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> EMBRYO_CULTURE = register("embryo_culture_chamber", MachineLayout.EMBRYO_CULTURE);
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> BIO_GENERATOR = register("bio_generator", MachineLayout.BIO_GENERATOR);
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> BATTERY = register("battery", MachineLayout.BATTERY);
    public static final DeferredHolder<MenuType<?>, MenuType<AutomationControllerMenu>> AUTOMATION_CONTROLLER = registerAutomationController("automation_controller");
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> BIO_PRODUCTION_CHAMBER = register("bio_production_chamber", MachineLayout.BIO_PRODUCTION_CHAMBER);
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> EMBRYO_EDITOR = register("cell_culture_chamber", MachineLayout.EMBRYO_EDITOR);
    public static final DeferredHolder<MenuType<?>, MenuType<MutagenChamberMenu>> MUTAGEN_CHAMBER = registerMutagen("mutagen_chamber");
    public static final DeferredHolder<MenuType<?>, MenuType<MatingChamberMenu>> MATING_CHAMBER = registerMating("mating_chamber");
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> DNA_TRANSCRIBER = register("dna_transcriber", MachineLayout.DNA_TRANSCRIBER);
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> PROTEIN_SYNTHESIZER = register("protein_synthesizer", MachineLayout.PROTEIN_SYNTHESIZER);

    private ModMenus() {
    }

    @SuppressWarnings("unchecked")
    private static DeferredHolder<MenuType<?>, MenuType<MutagenChamberMenu>> registerMutagen(String name) {
        DeferredHolder<MenuType<?>, MenuType<MutagenChamberMenu>>[] ref = new DeferredHolder[1];
        ref[0] = MENUS.register(name, () -> IMenuTypeExtension.create(
                (id, inv, buf) -> new MutagenChamberMenu(ref[0].get(), id, inv, buf.readBlockPos())));
        return ref[0];
    }

    @SuppressWarnings("unchecked")
    private static DeferredHolder<MenuType<?>, MenuType<MatingChamberMenu>> registerMating(String name) {
        DeferredHolder<MenuType<?>, MenuType<MatingChamberMenu>>[] ref = new DeferredHolder[1];
        ref[0] = MENUS.register(name, () -> IMenuTypeExtension.create(
                (id, inv, buf) -> new MatingChamberMenu(ref[0].get(), id, inv, buf.readBlockPos())));
        return ref[0];
    }

    @SuppressWarnings("unchecked")
    private static DeferredHolder<MenuType<?>, MenuType<MachineMenu>> register(String name, MachineLayout layout) {
        DeferredHolder<MenuType<?>, MenuType<MachineMenu>>[] ref = new DeferredHolder[1];
        ref[0] = MENUS.register(name, () -> IMenuTypeExtension.create(
                (id, inv, buf) -> new MachineMenu(ref[0].get(), id, inv, buf.readBlockPos(), layout)));
        return ref[0];
    }

    @SuppressWarnings("unchecked")
    private static DeferredHolder<MenuType<?>, MenuType<AutomationControllerMenu>> registerAutomationController(String name) {
        DeferredHolder<MenuType<?>, MenuType<AutomationControllerMenu>>[] ref = new DeferredHolder[1];
        ref[0] = MENUS.register(name, () -> IMenuTypeExtension.create(
                (id, inv, buf) -> new AutomationControllerMenu(ref[0].get(), id, inv, buf.readBlockPos())));
        return ref[0];
    }
}
