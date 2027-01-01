package com.genecore.genecore;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.genecore.items.GeneCoreStacks;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.LivingEntity;

/**
 * Immutable, server-produced snapshot of one creature's growth and gene expression, used by the
 * growth monitor screen, the S2C info payload and the {@code growth_record} item component. The
 * client never derives genes, stages or traits itself from this data.
 */
public record GrowthSnapshot(
        String species,
        String stage,
        int growthPercent,
        List<String> genes,
        List<String> activeGenes,
        List<String> traits,
        String origin,
        String naturalGene,
        String combinationId,
        String combinationSource) {

    public static final int MAX_LIST_SIZE = 64;

    public GrowthSnapshot(String species, String stage, int growthPercent, List<String> genes,
            List<String> activeGenes, List<String> traits, String origin, String naturalGene) {
        this(species, stage, growthPercent, genes, activeGenes, traits, origin, naturalGene, "", "");
    }

    public GrowthSnapshot(String species, String stage, int growthPercent, List<String> genes,
            List<String> activeGenes, List<String> traits, String origin, String naturalGene,
            String combinationId) {
        this(species, stage, growthPercent, genes, activeGenes, traits, origin, naturalGene, combinationId, "");
    }

    public static final Codec<GrowthSnapshot> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.fieldOf("species").forGetter(GrowthSnapshot::species),
            Codec.STRING.fieldOf("stage").forGetter(GrowthSnapshot::stage),
            Codec.INT.optionalFieldOf("growth_percent", 100).forGetter(GrowthSnapshot::growthPercent),
            Codec.STRING.listOf().optionalFieldOf("genes", List.of()).forGetter(GrowthSnapshot::genes),
            Codec.STRING.listOf().optionalFieldOf("active_genes", List.of()).forGetter(GrowthSnapshot::activeGenes),
            Codec.STRING.listOf().optionalFieldOf("traits", List.of()).forGetter(GrowthSnapshot::traits),
            Codec.STRING.optionalFieldOf("origin", "WILD").forGetter(GrowthSnapshot::origin),
            Codec.STRING.optionalFieldOf("natural_gene", "").forGetter(GrowthSnapshot::naturalGene),
            Codec.STRING.optionalFieldOf("combination_id", "").forGetter(GrowthSnapshot::combinationId),
            Codec.STRING.optionalFieldOf("combination_source", "").forGetter(GrowthSnapshot::combinationSource)
    ).apply(inst, GrowthSnapshot::new));

    public static final StreamCodec<FriendlyByteBuf, GrowthSnapshot> STREAM_CODEC = StreamCodec.of(
            (buf, snapshot) -> {
                buf.writeUtf(snapshot.species(), 128);
                buf.writeUtf(snapshot.stage(), 32);
                buf.writeVarInt(snapshot.growthPercent());
                writeList(buf, snapshot.genes());
                writeList(buf, snapshot.activeGenes());
                writeList(buf, snapshot.traits());
                buf.writeUtf(snapshot.origin(), 32);
                buf.writeUtf(snapshot.naturalGene(), 128);
                buf.writeUtf(snapshot.combinationId(), 64);
                buf.writeUtf(snapshot.combinationSource(), 64);
            },
            buf -> new GrowthSnapshot(
                    buf.readUtf(128),
                    buf.readUtf(32),
                    buf.readVarInt(),
                    readList(buf),
                    readList(buf),
                    readList(buf),
                    buf.readUtf(32),
                    buf.readUtf(128),
                    buf.readUtf(64),
                    buf.readUtf(64)));

    public GrowthSnapshot {
        species = safe(species);
        stage = safe(stage);
        growthPercent = Math.max(0, Math.min(100, growthPercent));
        genes = sanitize(genes);
        activeGenes = sanitize(activeGenes);
        traits = sanitize(traits);
        origin = safe(origin);
        naturalGene = safe(naturalGene);
        combinationId = combinationId != null
                && com.genecore.compat.CombinationGeneRegistry.exists(combinationId) ? combinationId : "";
        combinationSource = combinationId.isEmpty() ? "" : safe(combinationSource).trim();
    }

    public boolean hasCombination() {
        return !this.combinationId.isEmpty();
    }

    public Component combinationSourceName() {
        if (!this.hasCombination()) {
            return Component.empty();
        }
        String source = this.combinationSource.isEmpty() ? "unknown" : this.combinationSource;
        return Component.translatable("gui.genecore.growth.mutation_source." + source);
    }

    public Component combinationName() {
        if (this.combinationId.isEmpty()) {
            return Component.empty();
        }
        return Component.translatable("gui.genecore.combination." + this.combinationId + ".name");
    }

    public Component combinationEffect() {
        if (this.combinationId.isEmpty()) {
            return Component.empty();
        }
        return Component.translatable("gui.genecore.combination." + this.combinationId + ".effect");
    }

    private static String safe(@Nullable String value) {
        return value == null ? "" : value;
    }

    private static List<String> sanitize(@Nullable List<String> list) {
        if (list == null || list.isEmpty()) {
            return List.of();
        }
        List<String> out = new ArrayList<>(Math.min(list.size(), MAX_LIST_SIZE));
        for (String item : list) {
            if (out.size() >= MAX_LIST_SIZE) {
                break;
            }
            out.add(item == null ? "" : item);
        }
        return List.copyOf(out);
    }

    private static void writeList(FriendlyByteBuf buf, List<String> list) {
        int n = Math.min(list.size(), MAX_LIST_SIZE);
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) {
            buf.writeUtf(list.get(i), 128);
        }
    }

    private static List<String> readList(FriendlyByteBuf buf) {
        int n = Math.max(0, Math.min(buf.readVarInt(), MAX_LIST_SIZE));
        List<String> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(buf.readUtf(128));
        }
        return out;
    }

    /** Builds a snapshot on the logical server from the entity's live profile and vanilla age. */
    public static GrowthSnapshot capture(LivingEntity target, @Nullable GeneticProfile profile) {
        String species = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
        GrowthStage stage = GrowthSystem.stageOf(target);
        String stageName = stage == null ? "unsupported" : stage.name();
        int percent = target instanceof AgeableMob mob && GrowthSystem.isSupportedSpecies(mob.getType())
                ? GrowthSystem.growthPercent(mob.getAge()) : 100;
        List<String> genes = profile == null ? List.of() : profile.allGeneIds();
        List<String> active = new ArrayList<>();
        if (profile != null) {
            for (GeneInstance gi : profile.genes()) {
                if (gi.active()) {
                    active.add(gi.geneId());
                }
            }
        }
        List<String> traits = PhenotypeTrait.activeTraitNames(profile);
        GrowthOrigin origin = GrowthOrigin.classify(false,
                profile != null && !profile.isEmpty());
        String naturalGene = "";
        String combinationId = profile == null ? "" : profile.combinationId();
        String combinationSource = profile == null ? "" : profile.combinationSource();
        return new GrowthSnapshot(species, stageName, percent, genes, active, traits, origin.name(), naturalGene,
                combinationId, combinationSource);
    }

    /** Localized stage label key; unknown/unsupported stage maps to {@code growth.genecore.stage.unsupported}. */
    public String stageLabelKey() {
        GrowthStage parsed = GrowthStage.byName(this.stage);
        return parsed == null ? "growth.genecore.stage.unsupported" : parsed.translationKey();
    }

    public GrowthStage parsedStage() {
        GrowthStage parsed = GrowthStage.byName(this.stage);
        return parsed == null ? GrowthStage.ADULT : parsed;
    }

    public boolean supportedStage() {
        return GrowthStage.byName(this.stage) != null;
    }

    public Component speciesName() {
        return GeneCoreStacks.speciesName(this.species);
    }

    public Component stageName() {
        return Component.translatable(this.stageLabelKey());
    }

    public Component originName() {
        return Component.translatable(GrowthOrigin.byName(this.origin).translationKey());
    }
}