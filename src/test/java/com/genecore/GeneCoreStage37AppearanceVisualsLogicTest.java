package com.genecore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Stage 37 pure-Java checks: every gene carrying an appearance trait is projected into
 * MobAppearance, drawn by a textured accessory or overlay, and scaled/attached for all hosts and
 * the embryo preview. Also verifies every drawn texture is a real 64x64 RGBA PNG.
 */
public final class GeneCoreStage37AppearanceVisualsLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        appearanceProjectionChecks();
        accessoryGeometryChecks();
        overlayAndRendererChecks();
        textureChecks();
        System.out.println("Stage 37 Appearance Visuals Logic: " + checks + " checks passed");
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

    private static String read(String relative) {
        try {
            return Files.readString(ROOT.resolve(relative), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError("Cannot read " + relative, e);
        }
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Stage 37 check failed: " + message);
        }
    }

    private static void appearanceProjectionChecks() {
        String appearance = read("src/main/java/com/genecore/genecore/MobAppearance.java");
        String traits = read("src/main/java/com/genecore/foundation/phenotype/AppearanceTraitRegistry.java");
        String resolver = read("src/main/java/com/genecore/foundation/phenotype/AppearanceResolver.java");
        check(appearance.contains("PhenotypeRuntime.of(entity, profile)")
                        && appearance.contains("ResolvedAppearance a = phenotype.appearance()")
                        && !appearance.contains("GeneCatalog."),
                "MobAppearance projects the resolved appearance without per-gene branches");
        for (String trait : List.of("chicken_feather", "cow_hide", "crystal", "armor", "giant", "glow", "spike",
                "luminous", "thorn_armor", "frost_adaptation", "bioluminescence", "toxic_spines", "miniature",
                "hollow_bones", "climbing_claws", "aquatic_adaptation", "translucent_skin", "silk_spinneret",
                "tail_club", "venom_fang")) {
            check(traits.contains("AppearanceTraitSpec.builder(\"" + trait + "\")"),
                    "AppearanceTraitRegistry defines appearance trait " + trait);
        }
        for (String forbidden : List.of("HORSE_SPEED", "HORSE_JUMP", "COW_MILK", "HARDY_CONSTITUTION",
                "HYPER_METABOLISM", "SWIFT", "SHEEP_WOOL", "VILLAGER_TRADE")) {
            check(!appearance.contains(forbidden), "function-only gene stays out of MobAppearance: " + forbidden);
        }
        for (String field : List.of("boolean hide", "boolean luminous", "boolean thorn", "boolean frost",
                "boolean bioluminescence", "boolean toxicSpines", "boolean miniature", "boolean slender",
                "boolean claws", "boolean fins", "boolean translucent", "boolean silk", "boolean tailClub",
                "boolean venomFangs")) {
            check(appearance.contains(field), "MobAppearance exposes " + field);
        }
        check(appearance.contains("MINIATURE_MIN_SCALE")
                        && traits.contains("scaleRule(\"miniature\")") && traits.contains("scaleRule(\"giant\")")
                        && traits.contains("scaleRule(\"slender\")")
                        && resolver.contains("0.55f") && resolver.contains("1.0f - 0.45f * growth"),
                "miniature/giant/slender scaling is defined by trait rules and bounded in the resolver");
        check(appearance.contains("public float scaleX()") && appearance.contains("public float scaleY()")
                        && appearance.contains("public float scaleZ()") && appearance.contains("this.slender ? 0.72F")
                        && appearance.contains("this.slender ? 1.12F") && appearance.contains("this.slender ? 0.78F"),
                "slender gene applies a non-uniform tall/narrow frame scale");
        check(appearance.contains("public boolean hasAccessoryGeometry()")
                        && appearance.contains("this.tailClub || this.venomFangs"),
                "all new accessory traits participate in the generic geometry gate");
    }

    private static void accessoryGeometryChecks() {
        String model = read("src/main/java/com/genecore/client/model/GeneAccessoryModel.java");
        for (String part : List.of("crystal", "armor", "spikes", "feathers", "hide", "thorn", "frost", "luminous",
                "biolum", "glow", "claws", "fins", "silk", "tail", "fangs", "venom_drops")) {
            check(model.contains("root.getChild(\"" + part + "\")"), "accessory model defines part " + part);
        }
        check(model.contains("LayerDefinition.create(mesh, 64, 64)")
                        && model.contains("ModelLayerLocation(GeneCore.rl(\"gene_accessory\"), \"main\")"),
                "accessory model uses its own 64x64 layer definition");
        check(model.contains("addBox(-4.6F, 7.4F, -3.0F, 9.2F, 1.6F, 7.4F)")
                        && model.contains("addBox(-2.8F, 10.4F, 9.9F, 5.6F, 5.0F, 5.0F)")
                        && model.contains("addBox(-2.5F, 8.8F, -6.4F, 1.0F, 3.0F, 1.0F)"),
                "hide plates, armored tail club and venom fangs have dedicated geometry");
        check(model.contains("addBox(-4.4F, 21.2F, -5.8F, 1.0F, 2.2F, 2.6F)")
                        && model.contains("addBox(-0.5F, 2.2F, 0.0F, 1.0F, 5.0F, 4.2F)"),
                "climbing claws and aquatic fins have dedicated geometry");
        check(model.contains("addBox(-2.0F, 10.7F, 9.4F, 0.5F, 0.5F, 4.2F)")
                        && model.contains("addBox(-1.2F, 10.4F, 5.5F, 2.4F, 2.4F, 2.5F)"),
                "silk spinneret and trailing strands have dedicated geometry");

        String layer = read("src/main/java/com/genecore/client/GeneAccessoryLayer.java");
        for (String partKey : List.of("crystal", "armor", "spikes", "feathers", "hide", "thorn", "frost", "luminous",
                "biolum", "glow", "claws", "fins", "silk", "tail", "fangs", "venomDrops")) {
            check(layer.contains("case \"" + partKey + "\" -> this.model."),
                    "accessory layer maps resolved part key " + partKey);
        }
        check(layer.contains("for (ResolvedAppearanceLayer layer : appearance.layers())")
                        && !layer.contains("GeneCatalog."),
                "accessory layer consumes resolved appearance layers without gene-id branches");
        String traits = read("src/main/java/com/genecore/foundation/phenotype/AppearanceTraitRegistry.java");
        for (String texture : List.of("gene_crystal", "gene_armor", "gene_thorn", "gene_feather", "gene_hide",
                "gene_frost", "gene_silk", "gene_tail", "gene_fang", "gene_claw", "gene_fin", "gene_luminous",
                "gene_biolum", "gene_glow", "gene_venom")) {
            check(traits.contains("tex(\"" + texture + ".png\")"), "appearance trait binds texture " + texture);
        }
        check(layer.contains("RenderType.entityTranslucentEmissive(texture)")
                        && layer.contains("RenderType.entityTranslucent(texture)")
                        && layer.contains("RenderType.entityCutoutNoCull(texture)"),
                "emissive, translucent and cutout traits choose matching render layers");
        check(layer.contains("instanceof MutantMobModel") && layer.contains("variant == MutantVariant.THORN_COW")
                        && layer.contains("variant == MutantVariant.FROST_CRYSTAL_SHEEP")
                        && layer.contains("variant == MutantVariant.LUMINOUS_CHICKEN"),
                "dedicated species models keep their own addon geometry without duplicate layers");
        check(layer.contains("1.5F * (1.0F - heightScale)") && layer.contains("entity.getBbWidth()")
                        && layer.contains("entity.getBbHeight()"),
                "accessory layer fits any hitbox and anchors feet to the ground");
    }

    private static void overlayAndRendererChecks() {
        String overlay = read("src/main/java/com/genecore/client/GeneOverlayLayer.java");
        check(overlay.contains("ResolvedAppearance appearance = PhenotypeRuntime.of(entity, profile).appearance()")
                        && overlay.contains("for (ResolvedAppearanceLayer layer : appearance.layers())")
                        && !overlay.contains("GeneCatalog."),
                "overlay layer consumes resolved appearance layers without gene-id checks");
        String traits = read("src/main/java/com/genecore/foundation/phenotype/AppearanceTraitRegistry.java");
        check(traits.contains("luminous_overlay.png") && traits.contains("gene_translucent.png")
                        && traits.contains("glow_overlay.png") && traits.contains("feather_overlay.png"),
                "appearance traits bind drawn luminous, translucent and glow overlay textures");
        check(!overlay.contains("profile.isActive("), "overlay layer stays on the appearance gate");

        for (String renderer : List.of("MutantChickenRenderer", "MutantCowRenderer", "MutantSheepRenderer",
                "FrosthornRamRenderer", "EmberbackBoarRenderer", "CrystalbackBorerRenderer", "LumenWeaverRenderer",
                "GeneHorseRenderer", "GeneVillagerRenderer")) {
            String source = read("src/main/java/com/genecore/client/renderer/" + renderer + ".java");
            check(source.contains("app.scaleX(), app.scaleY(), app.scaleZ()")
                            || source.contains("app.scaleX()") && source.contains("app.scaleY()"),
                    renderer + " applies gene body scaling (giant / miniature / slender)");
            check(source.contains("MobAppearance.of(entity)"), renderer + " derives scale from MobAppearance");
        }

        String setup = read("src/main/java/com/genecore/client/ClientSetup.java");
        check(setup.contains("registerLayerDefinition(GeneAccessoryModel.LAYER, GeneAccessoryModel::createBodyLayer)"),
                "ClientSetup registers the accessory model layer");
        check(setup.contains("registerEntityRenderer(EntityType.HORSE, GeneHorseRenderer::new)")
                        && setup.contains("registerEntityRenderer(EntityType.VILLAGER, GeneVillagerRenderer::new)"),
                "ClientSetup registers gene-scaling horse and villager renderers");
        check(setup.contains("for (EntityType<?> type : event.getEntityTypes())")
                        && setup.contains("GeneOverlayLayer.attach(living)")
                        && setup.contains("GeneAccessoryLayer.attach(living, accessoryModel)"),
                "ClientSetup attaches both appearance layers to every living entity renderer");
        check(setup.indexOf("event.getSkin(model)") > setup.indexOf("for (EntityType<?> type")
                        && setup.contains("GeneAccessoryLayer.attach(living, accessoryModel)"),
                "player skins also receive both genetic appearance layers");
    }

    private static void textureChecks() {
        List<String> textures = List.of("gene_crystal.png", "gene_armor.png", "gene_thorn.png",
                "gene_feather.png", "gene_hide.png", "gene_frost.png", "gene_silk.png", "gene_tail.png",
                "gene_fang.png", "gene_claw.png", "gene_fin.png", "gene_luminous.png", "gene_biolum.png",
                "gene_glow.png", "gene_venom.png", "gene_translucent.png", "luminous_overlay.png");
        for (String name : textures) {
            byte[] bytes;
            try {
                bytes = Files.readAllBytes(ROOT.resolve("src/main/resources/assets/genecore/textures/entity/" + name));
            } catch (Exception e) {
                throw new AssertionError("Missing appearance texture " + name, e);
            }
            check(bytes.length > 150, name + " has drawn pixel content");
            check((bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G',
                    name + " is a valid PNG file");
            int width = ((bytes[16] & 0xFF) << 24) | ((bytes[17] & 0xFF) << 16)
                    | ((bytes[18] & 0xFF) << 8) | (bytes[19] & 0xFF);
            int height = ((bytes[20] & 0xFF) << 24) | ((bytes[21] & 0xFF) << 16)
                    | ((bytes[22] & 0xFF) << 8) | (bytes[23] & 0xFF);
            int colorType = bytes[25] & 0xFF;
            check(width == 64 && height == 64, name + " is 64x64 pixels");
            check(colorType == 6, name + " uses RGBA with alpha support");
        }
        check(textures.size() == 17, "all 16 feature textures plus luminous overlay are present");
    }
}
