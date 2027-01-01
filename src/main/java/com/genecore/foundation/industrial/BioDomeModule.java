package com.genecore.foundation.industrial;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** One placed dome module: its block id and the functional role it provides. */
public record BioDomeModule(String blockId, BioDomeModuleType type) {
    public static final Codec<BioDomeModule> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.fieldOf("block").forGetter(BioDomeModule::blockId),
            Codec.STRING.xmap(BioDomeModuleType::byId, BioDomeModuleType::id).fieldOf("type")
                    .forGetter(BioDomeModule::type)
    ).apply(inst, BioDomeModule::new));

    public BioDomeModule {
        blockId = blockId == null ? "" : blockId.trim();
        if (type == null) {
            type = BioDomeModuleType.LOGISTICS;
        }
    }
}
