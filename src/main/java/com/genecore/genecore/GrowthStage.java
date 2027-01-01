package com.genecore.genecore;

import java.util.Locale;

import com.mojang.serialization.Codec;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * Three logical growth stages shared by chicken, cow and sheep. The stage is derived from the
 * vanilla {@code AgeableMob} age (negative = growing, 0+ = adult); no separate growth timer is
 * stored. The first two thirds of the negative age range are juvenile, the final third is
 * adolescent and non-negative ages are adult.
 */
public enum GrowthStage {
    JUVENILE(0.30F, 0.60F),
    ADOLESCENT(0.65F, 0.82F),
    ADULT(1.0F, 1.0F);

    /** Mirrors {@code AgeableMob.BABY_START_AGE}; duplicated to keep this enum usable in pure tests. */
    public static final int BABY_START_AGE = -24000;
    /** Final third of the baby growth period (vanilla age climbs from -24000 to 0). */
    public static final int ADOLESCENT_START_AGE = -8000;

    public static final Codec<GrowthStage> CODEC = Codec.STRING.xmap(
            name -> {
                GrowthStage stage = byName(name);
                return stage == null ? ADULT : stage;
            },
            GrowthStage::name);

    public static final StreamCodec<FriendlyByteBuf, GrowthStage> STREAM_CODEC = StreamCodec.of(
            (buf, stage) -> buf.writeVarInt(stage.ordinal()),
            buf -> {
                int ordinal = buf.readVarInt();
                GrowthStage[] values = values();
                return values[Math.max(0, Math.min(ordinal, values.length - 1))];
            });

    private final float expressionFactor;
    private final float visualAlpha;

    GrowthStage(float expressionFactor, float visualAlpha) {
        this.expressionFactor = expressionFactor;
        this.visualAlpha = visualAlpha;
    }

    /** Stable derivation from the vanilla age value (works on the logical server side). */
    public static GrowthStage fromAge(int age) {
        if (age >= 0) {
            return ADULT;
        }
        if (age >= ADOLESCENT_START_AGE) {
            return ADOLESCENT;
        }
        return JUVENILE;
    }

    /** Maps a stored stage name; returns null for unknown names such as {@code unsupported}. */
    public static GrowthStage byName(String name) {
        if (name == null) {
            return null;
        }
        for (GrowthStage stage : values()) {
            if (stage.name().equalsIgnoreCase(name)) {
                return stage;
            }
        }
        return null;
    }

    /** Attribute / efficacy factor: juvenile 30%, adolescent 65%, adult 100%. */
    public float expressionFactor() {
        return this.expressionFactor;
    }

    /** Additive model layer alpha: juvenile 60%, adolescent 82%, adult 100%. */
    public float visualAlpha() {
        return this.visualAlpha;
    }

    /** Scales an adult core-gene attribute bonus for this stage, bounded to [0, adultValue]. */
    public double scaleCoreBonus(double adultValue) {
        if (adultValue <= 0.0D) {
            return adultValue;
        }
        return Math.max(0.0D, Math.min(adultValue, adultValue * this.expressionFactor));
    }

    /** Visible fraction of a trait at this stage (0..1). */
    public float traitIntensity() {
        return this.expressionFactor;
    }

    public String translationKey() {
        return "growth.genecore.stage." + this.name().toLowerCase(Locale.ROOT);
    }

    /** Texture file name inside {@code textures/item/} used as the GUI stage portrait icon. */
    public String iconName() {
        return switch (this) {
            case JUVENILE -> "growth_juvenile";
            case ADOLESCENT -> "growth_adolescent";
            case ADULT -> "growth_adult";
        };
    }

    public int alphaByte() {
        return Math.max(0, Math.min(255, Math.round(this.visualAlpha * 255.0F)));
    }
}