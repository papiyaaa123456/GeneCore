package com.genecore.network;

import com.genecore.GeneCore;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: a button press inside the Stage 20 Mutagen / Mating chamber screens. */
public record Stage20ChamberActionPayload(BlockPos pos, int machine, int action) implements CustomPacketPayload {
    public static final int MACHINE_MUTAGEN = 0;
    public static final int MACHINE_MATING = 1;
    public static final int MACHINE_BIO_PRODUCTION = 2;
    public static final Type<Stage20ChamberActionPayload> TYPE = new Type<>(GeneCore.rl("stage20_chamber_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Stage20ChamberActionPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeBlockPos(payload.pos());
                buf.writeVarInt(payload.machine());
                buf.writeVarInt(payload.action());
            },
            buf -> new Stage20ChamberActionPayload(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
