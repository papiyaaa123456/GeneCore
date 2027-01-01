package com.genecore.registry;

import java.util.ArrayList;
import java.util.List;

import com.genecore.GeneCore;
import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.biology.ProteinData;
import com.genecore.foundation.biology.RnaData;
import com.genecore.foundation.cell.TotipotentCell;
import com.genecore.foundation.dna.BiologicalExtractData;
import com.genecore.foundation.dna.DnaData;
import com.mojang.serialization.Codec;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Item data components used to store genetic information on items (DNA, RNA, fragments, vectors,
 * cultured embryos, scan reports ...).
 */
public final class ModDataComponents {
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, GeneCore.MODID);

    /** String list stream codec (bounded to avoid abusive packets). */
    public static final StreamCodec<FriendlyByteBuf, List<String>> STRING_LIST_STREAM = StreamCodec.of(
            (buf, list) -> {
                int n = Math.max(0, Math.min(list.size(), 256));
                buf.writeVarInt(n);
                for (int i = 0; i < n; i++) {
                    buf.writeUtf(list.get(i), 128);
                }
            },
            buf -> {
                // Stage 18: clamp negative varints to 0 and always consume every encoded string
                // so an oversized list cannot desynchronise the component stream.
                int raw = buf.readVarInt();
                if (raw <= 0) {
                    return new ArrayList<>(0);
                }
                int keep = Math.min(raw, 256);
                List<String> list = new ArrayList<>(keep);
                for (int i = 0; i < raw; i++) {
                    String value = buf.readUtf(128);
                    if (i < keep) {
                        list.add(value);
                    }
                }
                return list;
            });

    /** Gene id (path in the genecore namespace), e.g. {@code chicken_feather}. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> GENE =
            DATA_COMPONENTS.registerComponentType("gene",
                    b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** Species id (full entity type id, e.g. {@code minecraft:sheep}). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> SPECIES =
            DATA_COMPONENTS.registerComponentType("species",
                    b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** Multiple gene ids (cultured embryos, scan reports). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<String>>> GENES =
            DATA_COMPONENTS.registerComponentType("genes",
                    b -> b.persistent(Codec.STRING.listOf()).networkSynchronized(STRING_LIST_STREAM));

    /** Stage 10 traceability metadata for an edited sample or cultured embryo created by a mutation event. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> MUTATION_SOURCE =
            DATA_COMPONENTS.registerComponentType("mutation_source",
                    b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> MUTATION_GENE =
            DATA_COMPONENTS.registerComponentType("mutation_gene",
                    b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** Stage 12 hybrid embryo parent summary (for display/tooltips; inheritance already baked in). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> HYBRID_PARENTS =
            DATA_COMPONENTS.registerComponentType("hybrid_parents",
                    b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** Stage 20 complete hosted/captured animal record (bio container, chamber outputs). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AnimalData>> ANIMAL_DATA =
            DATA_COMPONENTS.registerComponentType("animal_data",
                    b -> b.persistent(AnimalData.CODEC).networkSynchronized(nbtStream(AnimalData.CODEC)));

    /** Stage 20 totipotent cell payload (species identity + editable genome + origin). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TotipotentCell>> TOTIPOTENT_CELL =
            DATA_COMPONENTS.registerComponentType("totipotent_cell",
                    b -> b.persistent(TotipotentCell.CODEC).networkSynchronized(nbtStream(TotipotentCell.CODEC)));

    /** Crude extract payload produced only by the Gene Extractor and purified into DNA by the PCR cycler. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BiologicalExtractData>> EXTRACT_DATA =
            DATA_COMPONENTS.registerComponentType("extract_data",
                    b -> b.persistent(BiologicalExtractData.CODEC).networkSynchronized(nbtStream(BiologicalExtractData.CODEC)));

    /** Stage 21 unified DNA payload: single gene, multi-gene combination or complete genome. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DnaData>> DNA_DATA =
            DATA_COMPONENTS.registerComponentType("dna_data",
                    b -> b.persistent(DnaData.CODEC).networkSynchronized(nbtStream(DnaData.CODEC)));

    /** Stage 21 unified protein payload identifying one registered natural protein type. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ProteinData>> PROTEIN_DATA =
            DATA_COMPONENTS.registerComponentType("protein_data",
                    b -> b.persistent(ProteinData.CODEC).networkSynchronized(nbtStream(ProteinData.CODEC)));

    /**
     * Stage 21 reserved RNA sample tube payload: RNA type, source gene, target protein and validity.
     * Regular RNA remains temporary device data; this component only backs the optional RNA tube
     * item and the shared sample-tube data interface.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<RnaData>> RNA_DATA =
            DATA_COMPONENTS.registerComponentType("rna_data",
                    b -> b.persistent(RnaData.CODEC).networkSynchronized(nbtStream(RnaData.CODEC)));

    /**
     * Stage 28 battery block charge carried by the item stack. The in-world block stores energy in
     * its block entity; breaking/placing transfers the amount through this component so the charge
     * survives item form (and the inventory tooltip / bar can show it without the block entity).
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> BATTERY_ENERGY =
            DATA_COMPONENTS.registerComponentType("battery_energy",
                    b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    private ModDataComponents() {
    }

    private static <T> StreamCodec<FriendlyByteBuf, T> nbtStream(Codec<T> codec) {
        return StreamCodec.of(
                (buf, value) -> buf.writeNbt((CompoundTag) codec.encodeStart(NbtOps.INSTANCE, value).getOrThrow()),
                buf -> {
                    CompoundTag tag = buf.readNbt();
                    return codec.parse(NbtOps.INSTANCE, tag).getOrThrow();
                });
    }
}
