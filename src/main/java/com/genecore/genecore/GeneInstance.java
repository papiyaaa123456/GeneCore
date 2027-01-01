package com.genecore.genecore;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * A single gene carried by a living entity.
 *
 * @param geneId gene id (path inside the {@code genecore} namespace)
 * @param active whether the gene is currently expressed
 */
public record GeneInstance(String geneId, boolean active) {
    public static final Codec<GeneInstance> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.fieldOf("gene").forGetter(GeneInstance::geneId),
            Codec.BOOL.optionalFieldOf("active", false).forGetter(GeneInstance::active)
    ).apply(inst, GeneInstance::new));

    public static final StreamCodec<FriendlyByteBuf, GeneInstance> STREAM_CODEC = StreamCodec.of(
            (buf, gi) -> {
                buf.writeUtf(gi.geneId());
                buf.writeBoolean(gi.active());
            },
            buf -> new GeneInstance(buf.readUtf(), buf.readBoolean()));

    public GeneInstance withActive(boolean value) {
        return new GeneInstance(this.geneId, value);
    }
}
