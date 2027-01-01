package com.genecore.network;

import com.genecore.GeneCore;
import com.genecore.genecore.GrowthSnapshot;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: authoritative growth/gene snapshot opened in the growth monitor screen. */
public record GrowthInfoPayload(GrowthSnapshot snapshot) implements CustomPacketPayload {
    public static final Type<GrowthInfoPayload> TYPE = new Type<>(GeneCore.rl("growth_info"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GrowthInfoPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> GrowthSnapshot.STREAM_CODEC.encode(buf, payload.snapshot()),
            buf -> new GrowthInfoPayload(GrowthSnapshot.STREAM_CODEC.decode(buf)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}