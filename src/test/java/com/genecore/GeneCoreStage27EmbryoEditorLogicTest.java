package com.genecore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.genecore.compat.CombinationGeneRegistry;
import com.genecore.genecore.EmbryoEditorPreview;
import com.genecore.genecore.GeneCatalog;

/**
 * Stage 27 pure-Java checks: the Embryo Editor prediction (model/function/combination/validation)
 * matches the unified expression rules, the old cell-culture chamber is now the embryo editor,
 * the embryo growth chamber only grows edited embryos, the 6/2-slot workflows and GUI wiring are
 * consistent, and the guide/localization/JEI/EMI reflect the new split. No Minecraft is launched.
 */
public final class GeneCoreStage27EmbryoEditorLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        GeneCatalog.all();
        previewChecks();
        wiringChecks();
        System.out.println("Stage 27 Embryo Editor Logic: " + checks + " checks passed");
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
            throw new AssertionError("Stage 27 check failed: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Stage 27 check failed: " + message
                    + " (expected " + expected + ", got " + actual + ")");
        }
    }

    private static void previewChecks() {
        EmbryoEditorPreview.Result none = EmbryoEditorPreview.compute("", List.of(), List.of());
        eq(EmbryoEditorPreview.Status.NO_EMBRYO, none.status(), "blank species needs an embryo");

        EmbryoEditorPreview.Result noGene = EmbryoEditorPreview.compute("minecraft:sheep", List.of(), List.of());
        eq(EmbryoEditorPreview.Status.NO_GENE, noGene.status(), "base embryo without DNA asks for gene DNA");

        EmbryoEditorPreview.Result invalid = EmbryoEditorPreview.compute("minecraft:sheep", List.of(),
                List.of("no_such_gene"));
        eq(EmbryoEditorPreview.Status.INVALID_INPUT, invalid.status(), "unknown gene id is invalid input");

        EmbryoEditorPreview.Result incompatible = EmbryoEditorPreview.compute("minecraft:chicken", List.of(),
                List.of(GeneCatalog.SHEEP_WOOL));
        eq(EmbryoEditorPreview.Status.INCOMPATIBLE, incompatible.status(), "sheep_wool is incompatible with chicken");

        EmbryoEditorPreview.Result conflict = EmbryoEditorPreview.compute("minecraft:cow", List.of(),
                List.of(GeneCatalog.CHICKEN_FEATHER, GeneCatalog.COW_HIDE));
        eq(EmbryoEditorPreview.Status.CONFLICT, conflict.status(), "chicken_feather conflicts with cow_hide");
        check(conflict.functions().isEmpty() && conflict.profile() == null,
                "an invalid new-gene combination never shows a misleading partial model/functions");
        EmbryoEditorPreview.Result conflictWithBase = EmbryoEditorPreview.compute("minecraft:chicken",
                List.of(GeneCatalog.CHICKEN_FEATHER), List.of(GeneCatalog.SHEEP_WOOL));
        eq(EmbryoEditorPreview.Status.INCOMPATIBLE, conflictWithBase.status(), "rejected incoming gene keeps error status");
        eq(List.of(GeneCatalog.CHICKEN_FEATHER), conflictWithBase.genes(), "error preview falls back to the existing embryo genes only");
        check(conflictWithBase.functions().size() == 1 && conflictWithBase.functions().get(0).active(),
                "existing embryo function remains previewed after rejecting a bad incoming gene");

        EmbryoEditorPreview.Result duplicate = EmbryoEditorPreview.compute("minecraft:sheep", List.of(),
                List.of(GeneCatalog.HORSE_SPEED, GeneCatalog.HORSE_SPEED));
        eq(EmbryoEditorPreview.Status.CONFLICT, duplicate.status(), "duplicate incoming genes are rejected");

        EmbryoEditorPreview.Result duplicateBase = EmbryoEditorPreview.compute("minecraft:sheep",
                List.of(GeneCatalog.HORSE_SPEED), List.of(GeneCatalog.HORSE_SPEED));
        eq(EmbryoEditorPreview.Status.CONFLICT, duplicateBase.status(), "incoming gene duplicating an existing embryo gene is rejected");

        EmbryoEditorPreview.Result valid = EmbryoEditorPreview.compute("minecraft:sheep", List.of(),
                List.of(GeneCatalog.CHICKEN_FEATHER, GeneCatalog.HORSE_SPEED));
        eq(EmbryoEditorPreview.Status.OK, valid.status(), "valid sheep combination previews OK");
        eq(List.of(GeneCatalog.CHICKEN_FEATHER, GeneCatalog.HORSE_SPEED), valid.genes(), "preview preserves gene order");
        eq(List.of(GeneCatalog.CHICKEN_FEATHER, GeneCatalog.HORSE_SPEED), valid.activeGenes(), "both non-conflicting genes are active");
        check(valid.profile() != null && valid.profile().isActive(GeneCatalog.CHICKEN_FEATHER)
                && valid.profile().isActive(GeneCatalog.HORSE_SPEED), "preview profile carries active states for renderers");
        eq(2, valid.functions().size(), "one function entry per gene");
        check(valid.functions().get(0).nameKey().equals(GeneCatalog.get(GeneCatalog.CHICKEN_FEATHER).nameKey())
                && valid.functions().get(0).descriptionKey().equals(GeneCatalog.get(GeneCatalog.CHICKEN_FEATHER).descriptionKey())
                && valid.functions().get(0).active(), "function entry exposes gene name/description and active state");
        check(valid.hasModel(), "valid preview has a model");

        EmbryoEditorPreview.Result existing = EmbryoEditorPreview.compute("minecraft:sheep",
                List.of(GeneCatalog.HORSE_SPEED), List.of(GeneCatalog.CHICKEN_FEATHER));
        eq(EmbryoEditorPreview.Status.OK, existing.status(), "existing edited embryo plus one new gene previews OK");
        eq(List.of(GeneCatalog.HORSE_SPEED, GeneCatalog.CHICKEN_FEATHER), existing.genes(),
                "existing embryo genes stay before newly added genes");
        eq(2, existing.functions().size(), "existing embryo functions are listed with new ones");

        EmbryoEditorPreview.Result existingAlone = EmbryoEditorPreview.compute("minecraft:sheep",
                List.of(GeneCatalog.HORSE_SPEED), List.of());
        eq(EmbryoEditorPreview.Status.OK, existingAlone.status(), "edited embryo alone can still be previewed");
        eq(1, existingAlone.functions().size(), "edited embryo alone lists its own function");

        EmbryoEditorPreview.Result combo = EmbryoEditorPreview.compute("minecraft:sheep", List.of(),
                List.of(GeneCatalog.CRYSTAL, GeneCatalog.GLOW));
        eq(EmbryoEditorPreview.Status.OK, combo.status(), "crystal + glow is a valid combination");
        eq(CombinationGeneRegistry.RADIANT_VEIL, combo.combinationId(), "preview detects radiant_veil combination");
        check(combo.hasCombination(), "combination flag is set");

        for (EmbryoEditorPreview.Status status : EmbryoEditorPreview.Status.values()) {
            check(status.translationKey().startsWith("gui.genecore.embryo_editor.status."),
                    "status key prefix for " + status);
        }
    }

    private static void wiringChecks() {
        check(!Files.exists(ROOT.resolve("src/main/java/com/genecore/machine/CellCultureChamberBlock.java")),
                "old cell culture block class is removed");
        check(!Files.exists(ROOT.resolve("src/main/java/com/genecore/machine/CellCultureChamberBlockEntity.java")),
                "old cell culture block entity class is removed");

        String blocks = read("src/main/java/com/genecore/registry/ModBlocks.java");
        check(blocks.contains("EMBRYO_EDITOR = machine(\"cell_culture_chamber\")"),
                "embryo editor keeps the legacy block id for save compatibility");
        check(!blocks.contains("CellCultureChamberBlock"), "mod blocks no longer reference the old class");

        String layout = read("src/main/java/com/genecore/machine/MachineLayout.java");
        check(layout.contains("EMBRYO_EDITOR(\"cell_culture_chamber\", new int[]{24, 48, 48, 48, 24, 136}, new int[]{22, 22, 42, 62, 48, 32}"),
                "embryo editor layout exists with its legacy machine id");
        check(layout.contains("EMBRYO_CULTURE(\"embryo_culture_chamber\", new int[]{26, 26}, new int[]{24, 48}"),
                "embryo growth chamber layout only has 2 slots");
        check(!layout.contains("CELL_CULTURE_CHAMBER"), "old layout enum is gone");

        String editor = read("src/main/java/com/genecore/machine/EmbryoEditorBlockEntity.java");
        check(editor.contains("SLOT_COUNT = 6"), "embryo editor has 6 slots");
        check(editor.contains("EmbryoCultureRecipe"), "embryo editor owns embryo culture/fusion recipe");
        check(editor.contains("MutationRiskEngine.roll"), "embryo editor owns the one-time mutation roll");
        check(editor.contains("CulturedEmbryoItem"), "embryo editor accepts/emits edited embryos");
        check(editor.contains("ModTags.Items.BASE_EMBRYOS"), "embryo editor accepts base embryos");

        String growth = read("src/main/java/com/genecore/machine/EmbryoCultureBlockEntity.java");
        check(growth.contains("SLOT_COUNT = 2"), "growth chamber has 2 slots");
        check(growth.contains("IncubationRecipe"), "growth chamber only uses incubation recipe");
        check(!growth.contains("EmbryoCultureRecipe"), "growth chamber no longer fuses genes");
        check(!growth.contains("DnaStacks"), "growth chamber no longer accepts DNA directly");
        check(!growth.contains("MutationRiskEngine"), "growth chamber does not reroll mutations");
        check(growth.contains("ModItems.CULTURED_EMBRYO.get()"), "growth chamber only accepts edited embryos");

        String screen = read("src/main/java/com/genecore/client/EmbryoEditorScreen.java");
        check(screen.contains("EmbryoEditorPreview.compute"), "editor GUI uses shared preview computation");
        check(screen.contains("renderEntityInInventoryFollowsAngle"), "editor GUI renders predicted living model");
        check(screen.contains("enableScissor"), "model/list render regions are clipped");
        check(screen.contains("previewSignature"), "editor GUI caches preview by slot signature");
        check(screen.contains("mouseScrolled"), "function list supports mouse wheel scrolling");
        check(screen.contains("this.functionLines = List.copyOf(lines)"), "function lines are cached when preview changes");
        String machineScreen = read("src/main/java/com/genecore/client/MachineScreen.java");
        check(!machineScreen.contains("CELL_CULTURE_CHAMBER"), "generic MachineScreen no longer references old cell culture");
        check(machineScreen.contains("MachineLayout.EMBRYO_CULTURE"), "generic MachineScreen handles growth chamber");

        String clientSetup = read("src/main/java/com/genecore/client/ClientSetup.java");
        check(clientSetup.contains("ModMenus.EMBRYO_EDITOR.get(), EmbryoEditorScreen::new"), "editor screen is registered");
        check(clientSetup.contains("ModMenus.EMBRYO_CULTURE.get(), MachineScreen::new"), "growth chamber uses generic machine screen");

        check(Files.exists(ROOT.resolve("src/main/resources/assets/genecore/textures/gui/cell_culture_chamber.png")),
                "embryo editor GUI texture exists");
        check(Files.exists(ROOT.resolve("src/main/resources/data/genecore/recipe/embryo_edit_cultured.json")),
                "recipe to further edit an already edited embryo exists");
        String reedit = read("src/main/resources/data/genecore/recipe/embryo_edit_cultured.json");
        check(reedit.contains("genecore:cultured_embryo") && reedit.contains("genecore:embryo_culture"),
                "re-edit recipe uses cultured embryo input and embryo editor recipe type");
        String catalyst = read("src/main/java/com/genecore/compat/jei/GeneCoreJeiPlugin.java");
        check(catalyst.contains("new ItemStack(ModBlocks.EMBRYO_EDITOR.get()), EMBRYO_CULTURE"),
                "JEI embryo culture catalyst is the embryo editor");
        check(catalyst.contains("new ItemStack(ModBlocks.EMBRYO_CULTURE_CHAMBER.get()), INCUBATION"),
                "JEI incubation catalyst remains the growth chamber");
        String emi = read("src/main/java/com/genecore/compat/emi/GeneCoreEmiPlugin.java");
        check(emi.contains("category(\"embryo_culture\", ModBlocks.EMBRYO_EDITOR.get())"),
                "EMI embryo culture category uses the embryo editor");
        check(emi.contains("category(\"incubation\", ModBlocks.EMBRYO_CULTURE_CHAMBER.get())"),
                "EMI incubation category uses the growth chamber");

        String guide = read("src/main/java/com/genecore/tutorial/TutorialCatalog.java");
        check(guide.contains("page(\"embryos_1\", \"genecore:cell_culture_chamber\""),
                "guide embryo page 1 points to the embryo editor item icon");
        check(guide.contains("page(\"embryos_2\", \"genecore:embryo_culture_chamber\""),
                "guide embryo page 2 points to the growth chamber icon");
        check(!guide.contains("page(\"bioindustry_1\", \"genecore:cell_culture_chamber\""),
                "bioindustry page no longer advertises the cell culture chamber");

        String zh = read("src/main/resources/assets/genecore/lang/zh_cn.json");
        String en = read("src/main/resources/assets/genecore/lang/en_us.json");
        check(zh.contains("\"block.genecore.cell_culture_chamber\": \"胚胎编辑器\"")
                && en.contains("\"block.genecore.cell_culture_chamber\": \"Embryo Editor\""),
                "block display name is Embryo Editor");
        check(zh.contains("\"block.genecore.embryo_culture_chamber\": \"胚胎培养仓\"")
                && en.contains("\"block.genecore.embryo_culture_chamber\": \"Embryo Growth Chamber\""),
                "growth chamber display name is Embryo Growth Chamber");
        check(zh.contains("\"item.genecore.cultured_embryo\": \"编辑完成的胚胎\"")
                && en.contains("\"item.genecore.cultured_embryo\": \"Edited Embryo\""),
                "edited embryo display name is updated");
        check(zh.contains("\"guide.genecore.page.embryos_1.title\": \"胚胎编辑器\"")
                && en.contains("\"guide.genecore.page.embryos_1.title\": \"Embryo Editor\""),
                "guide page 1 title is Embryo Editor");
        check(zh.contains("\"guide.genecore.page.embryos_2.title\": \"胚胎培养仓成长\"")
                && en.contains("\"guide.genecore.page.embryos_2.title\": \"Embryo Growth Chamber\""),
                "guide page 2 title is Embryo Growth Chamber");
        check(!zh.contains("细胞培养舱用于培养全能细胞") && !en.contains("Cell Culture Chamber grows totipotent cells"),
                "old cell-culture guide text is removed");
        for (EmbryoEditorPreview.Status status : EmbryoEditorPreview.Status.values()) {
            check(zh.contains("\"" + status.translationKey() + "\"") && en.contains("\"" + status.translationKey() + "\""),
                    "status localization both languages: " + status.translationKey());
        }
        List<String> required = new ArrayList<>(List.of(
                "gui.genecore.embryo_editor.preview_title", "gui.genecore.embryo_editor.functions_title",
                "gui.genecore.embryo_editor.random_note", "gui.genecore.embryo_editor.species",
                "gui.genecore.embryo_editor.gene_count", "gui.genecore.embryo_editor.suppressed",
                "gui.genecore.embryo_editor.placeholder.embryo", "gui.genecore.embryo_editor.placeholder.gene",
                "gui.genecore.embryo_editor.slot_hint.embryo", "gui.genecore.embryo_editor.slot_hint.dna",
                "gui.genecore.embryo_editor.slot_hint.medium", "gui.genecore.embryo_editor.slot_hint.output",
                "gui.genecore.embryo_growth.slot_hint.embryo", "gui.genecore.embryo_growth.slot_hint.medium"));
        for (String key : required) {
            check(zh.contains("\"" + key + "\"") && en.contains("\"" + key + "\""), "localization both languages: " + key);
        }
        String editorScreen = read("src/main/java/com/genecore/client/EmbryoEditorScreen.java");
        for (String key : List.of("gui.genecore.embryo_editor.preview_title", "gui.genecore.embryo_editor.functions_title",
                "gui.genecore.embryo_editor.random_note", "gui.genecore.embryo_editor.placeholder.embryo",
                "gui.genecore.embryo_editor.hint.fill_embryo", "gui.genecore.embryo_editor.hint.fill_gene")) {
            check(editorScreen.contains(key), "editor screen references localization key " + key);
        }
    }

    private static String read(String relative) {
        try {
            return Files.readString(ROOT.resolve(relative), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError("Cannot read " + relative, e);
        }
    }
}
