package com.genecore.machine;

import com.genecore.GeneCore;

import net.minecraft.resources.ResourceLocation;

/**
 * Client/server shared description of a machine GUI: slot positions/roles, progress bar,
 * animation window, status line and energy capacity. Coordinates match the generated GUI textures.
 */
public enum MachineLayout {
    GENE_EXTRACTOR("gene_extractor", new int[]{24, 124, 124, 124, 146, 146, 146},
            new int[]{34, 16, 38, 60, 16, 38, 60},
            new int[]{0, 1, 1, 1, 1, 1, 1}, 52, 34, 34, 14, false,
            -1, -1, 0, 0, 34, 73, Visual.EXTRACTOR, 50000),
    PCR_CYCLER("pcr_cycler", new int[]{22, 22, 44, 44, 134}, new int[]{18, 42, 18, 42, 30},
            new int[]{0, 0, 0, 0, 1}, 72, 22, 56, 12, false,
            72, 38, 56, 28, 34, 73, Visual.PCR, 60000),
    REVERSE_TRANSCRIPTION("reverse_transcription_machine", new int[]{22, 22, 44, 134}, new int[]{20, 44, 20, 30},
            new int[]{0, 0, 0, 1}, 72, 22, 56, 12, false,
            72, 38, 56, 28, 34, 73, Visual.RT, 40000),
    ELECTROPHORESIS("electrophoresis_unit", new int[]{20, 20, 134}, new int[]{18, 46, 40},
            new int[]{0, 0, 1}, 62, 58, 56, 12, false,
            62, 10, 56, 44, 34, 73, Visual.GEL, 40000),
    GENE_SCANNER("gene_scanner", new int[]{20, 134}, new int[]{30, 30},
            new int[]{0, 1}, 56, 58, 56, 12, false,
            56, 12, 56, 42, 34, 73, Visual.SCANNER, 40000),
    EMBRYO_CULTURE("embryo_culture_chamber", new int[]{26, 26}, new int[]{24, 48},
            new int[]{0, 0}, 66, 58, 58, 12, false,
            86, 12, 58, 36, 66, 73, Visual.EMBRYO, 80000),
    BIO_GENERATOR("bio_generator", new int[]{24}, new int[]{38},
            new int[]{2}, 92, 16, 14, 48, true,
            58, 22, 28, 28, 34, 73, Visual.GENERATOR, 60000),
    BATTERY("battery", new int[]{}, new int[]{},
            new int[]{}, 92, 16, 14, 48, true,
            -1, -1, 0, 0, 34, 73, Visual.BATTERY, 1000000),
    BIO_PRODUCTION_CHAMBER("bio_production_chamber", new int[]{22, 146, 146, 22, 44}, new int[]{20, 40, 60, 44, 44},
            new int[]{0, 1, 1, 0, 1}, 114, 22, 46, 8, false,
            -1, -1, 0, 0, 64, 26, Visual.GENERATOR, 60000),
    MUTAGEN_CHAMBER("mutagen_chamber", new int[]{8, 32, 56, 80}, new int[]{28, 28, 28, 28},
            new int[]{0, 0, 0, 1}, 8, 52, 76, 6, false,
            -1, -1, 0, 0, 56, 58, Visual.ANALYZER, 60000),
    MATING_CHAMBER("mating_chamber", new int[]{12, 146, 12, 34}, new int[]{22, 64, 44, 44},
            new int[]{0, 1, 0, 1}, 58, 66, 48, 6, false,
            -1, -1, 0, 0, 56, 58, Visual.INCUBATOR, 40000),
    EMBRYO_EDITOR("cell_culture_chamber", new int[]{24, 48, 48, 48, 24, 136}, new int[]{22, 22, 42, 62, 48, 32},
            new int[]{0, 0, 0, 0, 0, 1}, 74, 52, 56, 12, false,
            -1, -1, 0, 0, 72, 72, Visual.EDITOR, 80000),
    // ---- Stage 21 unified DNA -> RNA -> protein machinery ----
    DNA_TRANSCRIBER("dna_transcriber", new int[]{26}, new int[]{30},
            new int[]{0}, 56, 34, 34, 10, false,
            -1, -1, 0, 0, 96, 24, Visual.RT, 60000),
    PROTEIN_SYNTHESIZER("protein_synthesizer", new int[]{134}, new int[]{30},
            new int[]{1}, 56, 34, 34, 10, false,
            -1, -1, 0, 0, 16, 24, Visual.VECTOR, 80000);

    public static final int ROLE_INPUT = 0;
    public static final int ROLE_OUTPUT = 1;
    public static final int ROLE_FUEL = 2;

    public enum Visual {
        EDITOR, EXTRACTOR, PCR, RT, GEL, VECTOR, SCANNER, EMBRYO, INCUBATOR, GENERATOR, ANALYZER, BATTERY
    }

    private final String id;
    private final int[] slotXs;
    private final int[] slotYs;
    private final int[] roles;
    private final int barX;
    private final int barY;
    private final int barW;
    private final int barH;
    private final boolean verticalBar;
    private final int winX;
    private final int winY;
    private final int winW;
    private final int winH;
    private final int statusX;
    private final int statusY;
    private final Visual visual;
    private final int energyCapacity;

    MachineLayout(String id, int[] slotXs, int[] slotYs, int[] roles, int barX, int barY, int barW, int barH,
            boolean verticalBar, int winX, int winY, int winW, int winH, int statusX, int statusY, Visual visual,
            int energyCapacity) {
        this.id = id;
        this.slotXs = slotXs;
        this.slotYs = slotYs;
        this.roles = roles;
        this.barX = barX;
        this.barY = barY;
        this.barW = barW;
        this.barH = barH;
        this.verticalBar = verticalBar;
        this.winX = winX;
        this.winY = winY;
        this.winW = winW;
        this.winH = winH;
        this.statusX = statusX;
        this.statusY = statusY;
        this.visual = visual;
        this.energyCapacity = energyCapacity;
    }

    public String id() {
        return this.id;
    }

    public int slotCount() {
        return this.slotXs.length;
    }

    public int slotX(int index) {
        return this.slotXs[index];
    }

    public int slotY(int index) {
        return this.slotYs[index];
    }

    public int role(int index) {
        return this.roles[index];
    }

    public boolean isOutput(int index) {
        return this.roles[index] == ROLE_OUTPUT;
    }

    public int barX() {
        return this.barX;
    }

    public int barY() {
        return this.barY;
    }

    public int barW() {
        return this.barW;
    }

    public int barH() {
        return this.barH;
    }

    public boolean verticalBar() {
        return this.verticalBar;
    }

    public boolean hasWindow() {
        return this.winW > 0;
    }

    public int winX() {
        return this.winX;
    }

    public int winY() {
        return this.winY;
    }

    public int winW() {
        return this.winW;
    }

    public int winH() {
        return this.winH;
    }

    public int statusX() {
        return this.statusX;
    }

    public int statusY() {
        return this.statusY;
    }

    public Visual visual() {
        return this.visual;
    }

    public int energyCapacity() {
        return this.energyCapacity;
    }

    public ResourceLocation texture() {
        String fallback = "genecore:textures/gui/" + this.id + ".png";
        String resolved = com.genecore.extension.ExtensionHooks.texture(
                com.genecore.api.TextureTarget.GUI, fallback, fallback);
        try {
            return ResourceLocation.parse(resolved);
        } catch (RuntimeException ignored) {
            return ResourceLocation.fromNamespaceAndPath(GeneCore.MODID, "textures/gui/" + this.id + ".png");
        }
    }

    public String titleKey() {
        return "container.genecore." + this.id;
    }
}

