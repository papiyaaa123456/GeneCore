package com.genecore.genecore;

import javax.annotation.Nullable;

import com.genecore.registry.ModAttachments;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Sheep;

/**
 * Unified, client-safe appearance projection derived from the synced {@link GeneticProfile}.
 *
 * <p>The appearance itself is intentionally not stored separately: the genetic profile is persisted
 * to entity NBT and synchronised to tracking clients by NeoForge's attachment system, so deriving
 * the visual traits deterministically on both sides avoids stale or duplicated state. Entity state
 * (baby, sheep sheared) is applied by the renderer/model on top of this projection.</p>
 *
 * <p>Every gene whose metadata carries an appearance trait is projected here. The renderer layers
 * and models consume these flags so no appearance-changing gene remains purely cosmetic data:
 * crystal, armor, hide, horn, spikes/toxic spines, glow, bioluminescence, luminous patches,
 * feathers, giant/miniature/slender body proportions, thorn armor, frost armor, claws, fins,
 * translucent skin, silk spinneret, armored tail and venom fangs.</p>
 */
public record MobAppearance(
        boolean crystal,
        boolean armor,
        boolean heavyArmor,
        boolean horn,
        boolean spike,
        boolean glow,
        boolean feather,
        boolean giant,
        boolean hide,
        boolean luminous,
        boolean thorn,
        boolean frost,
        boolean bioluminescence,
        boolean toxicSpines,
        boolean miniature,
        boolean slender,
        boolean claws,
        boolean fins,
        boolean translucent,
        boolean silk,
        boolean tailClub,
        boolean venomFangs,
        int crystalPrimary,
        int crystalAccent,
        int glowColor,
        float bodyScale,
        GrowthStage stage) {

    /** Adult giant size hard cap; growth-stage scaling can only lower it, never exceed it. */
    public static final float MAX_BODY_SCALE = 1.40F;
    /** Adult miniature floor so tiny creatures remain readable and never vanish. */
    public static final float MINIATURE_MIN_SCALE = 0.55F;

    public static final MobAppearance NONE = new MobAppearance(false, false, false, false, false, false, false,
            false, false, false, false, false, false, false, false, false, false, false, false, false, false,
            false, 0xFF7DE3FF, 0xFF38BDF8, 0xFFB8F5FF, 1.0F, GrowthStage.ADULT);

    public static MobAppearance of(LivingEntity entity) {
        if (entity == null || !entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return NONE;
        }
        return from(entity, entity.getData(ModAttachments.GENETIC_PROFILE.get()));
    }

    public static MobAppearance from(LivingEntity entity, @Nullable GeneticProfile profile) {
        if (entity == null || profile == null || profile.isEmpty()) {
            return NONE;
        }
        // Every appearance-changing gene in GeneCatalog is projected here; function-only genes
        // never alter the embryo preview or a living model because only isAppearanceActive is used.
        boolean crystal = profile.isAppearanceActive(GeneCatalog.CRYSTAL);
        boolean armor = profile.isAppearanceActive(GeneCatalog.ARMOR);
        boolean hide = profile.isAppearanceActive(GeneCatalog.COW_HIDE);
        boolean giant = profile.isAppearanceActive(GeneCatalog.GIANT);
        boolean heavyArmor = armor && giant;
        boolean isCow = entity instanceof Cow;
        boolean isSheep = entity instanceof Sheep;
        boolean horn = isCow && armor;
        boolean spike = profile.isAppearanceActive(GeneCatalog.SPIKE)
                || profile.isAppearanceActive(GeneCatalog.TOXIC_SPINES);
        boolean toxicSpines = profile.isAppearanceActive(GeneCatalog.TOXIC_SPINES);
        boolean glow = profile.isAppearanceActive(GeneCatalog.GLOW)
                || profile.isAppearanceActive(GeneCatalog.BIOLUMINESCENCE);
        boolean bioluminescence = profile.isAppearanceActive(GeneCatalog.BIOLUMINESCENCE);
        boolean luminous = profile.isAppearanceActive(GeneCatalog.LUMINOUS);
        boolean feather = profile.isAppearanceActive(GeneCatalog.CHICKEN_FEATHER);
        boolean thorn = profile.isAppearanceActive(GeneCatalog.THORN_ARMOR);
        boolean frost = profile.isAppearanceActive(GeneCatalog.FROST_ADAPTATION);
        boolean miniature = profile.isAppearanceActive(GeneCatalog.MINIATURE);
        boolean slender = profile.isAppearanceActive(GeneCatalog.HOLLOW_BONES);
        boolean claws = profile.isAppearanceActive(GeneCatalog.CLIMBING_CLAWS);
        boolean fins = profile.isAppearanceActive(GeneCatalog.AQUATIC_ADAPTATION);
        boolean translucent = profile.isAppearanceActive(GeneCatalog.TRANSLUCENT_SKIN);
        boolean silk = profile.isAppearanceActive(GeneCatalog.SILK_SPINNERET);
        boolean tailClub = profile.isAppearanceActive(GeneCatalog.TAIL_CLUB);
        boolean venomFangs = profile.isAppearanceActive(GeneCatalog.VENOM_FANG);

        // Primary / accent crystal colours by species; mutation genes shift the palette so crystal
        // colour is also gene-controlled. Values are ARGB with opaque alpha for vertex tinting.
        int primary;
        int accent;
        if (isSheep) {
            primary = 0xFFC084FC; // amethyst
            accent = 0xFF67E8F9;  // cyan
        } else if (isCow) {
            primary = 0xFF22D3EE; // energy cyan
            accent = 0xFFA5F3FC;  // ice cyan
        } else {
            primary = 0xFF7DE3FF; // ice blue
            accent = 0xFF38BDF8;  // deep sky
        }
        int glowColor = isSheep ? 0xFFE9D5FF : 0xFFB8F5FF;
        if (toxicSpines) {
            primary = 0xFF86EFAC; // toxic green
            accent = 0xFFA78BFA;  // violet
            glowColor = 0xFFB5FFD1;
        }
        if (bioluminescence) {
            primary = 0xFF4FE3C1;
            accent = 0xFF99F6E4;
            glowColor = 0xFF5EEAD4;
        }
        if (luminous) {
            glowColor = 0xFF9DFF57;
        }
        if (frost) {
            primary = 0xFFBAE6FD;
            accent = 0xFFFFFFFF;
        }
        GrowthStage stage = GrowthSystem.stageOrAdult(entity);
        float giantAdultScale = heavyArmor ? 1.40F : 1.30F;
        float scale = giant ? Math.max(1.0F,
                Math.min(MAX_BODY_SCALE, 1.0F + (giantAdultScale - 1.0F) * stage.expressionFactor())) : 1.0F;
        if (miniature && !giant) {
            scale = Math.max(MINIATURE_MIN_SCALE, 1.0F - 0.45F * stage.expressionFactor());
        }
        return new MobAppearance(crystal, armor, heavyArmor, horn, spike, glow, feather, giant,
                hide, luminous, thorn, frost, bioluminescence, toxicSpines,
                miniature, slender, claws, fins, translucent, silk, tailClub, venomFangs,
                primary, accent, glowColor, scale, stage);
    }

    /** Non-uniform horizontal body scale: hollow bones make the frame narrower. */
    public float scaleX() {
        return this.bodyScale * (this.slender ? 0.72F : 1.0F);
    }

    /** Taller slender frame; giant/miniature remain the base uniform scale. */
    public float scaleY() {
        return this.bodyScale * (this.slender ? 1.12F : 1.0F);
    }

    /** Slightly compressed depth keeps the slender silhouette readable from the side. */
    public float scaleZ() {
        return this.bodyScale * (this.slender ? 0.78F : 1.0F);
    }

    public float maxScale() {
        return Math.max(this.scaleX(), Math.max(this.scaleY(), this.scaleZ()));
    }

    public boolean hasAnyFeature() {
        return this.crystal || this.armor || this.horn || this.spike || this.glow || this.feather || this.giant
                || this.hide || this.luminous || this.thorn || this.frost || this.bioluminescence || this.toxicSpines
                || this.miniature || this.slender || this.claws || this.fins || this.translucent || this.silk
                || this.tailClub || this.venomFangs;
    }

    /** Whether a gene needs the generic world-space accessory geometry layer. */
    public boolean hasAccessoryGeometry() {
        return this.crystal || this.armor || this.horn || this.spike || this.glow || this.feather
                || this.hide || this.luminous || this.thorn || this.frost || this.bioluminescence
                || this.toxicSpines || this.claws || this.fins || this.silk || this.tailClub
                || this.venomFangs;
    }
}
