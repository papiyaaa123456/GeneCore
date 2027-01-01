package com.genecore.network;

import com.genecore.GeneCore;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: update one face mode of the open Automation Controller. */
public record AutomationSidePayload(BlockPos pos, int direction, int modeOrdinal) implements CustomPacketPayload {
    public static final Type<AutomationSidePayload> TYPE = new Type<>(GeneCore.rl("automation_side"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AutomationSidePayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeBlockPos(payload.pos());
                buf.writeVarInt(payload.direction());
                buf.writeVarInt(payload.modeOrdinal());
            },
            buf -> new AutomationSidePayload(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
