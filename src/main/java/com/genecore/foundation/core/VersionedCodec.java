package com.genecore.foundation.core;

import java.util.function.ToIntFunction;
import java.util.stream.Stream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Encoder;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;

/**
 * Stage 21 codec helper. Mojang's {@code optionalFieldOf(key, defaultValue)} omits the field on
 * encode whenever it equals the default, which would drop the schema version from serialized DNA,
 * RNA and protein payloads. Payload contracts require the schema version to be present, while old
 * saves without the field must still decode.
 *
 * <p>{@link #schemaField(int)} is the preferred implementation: it is a normal map field built
 * through {@link RecordBuilder}, so it also survives Minecraft's item-stack network validation
 * (which re-encodes components with {@code NullOps}, where map inspection fails but map building
 * succeeds). {@link #alwaysWriteSchema(Codec, ToIntFunction)} is kept for addon compatibility and
 * includes a fallback for that validation-ops case.</p>
 */
public final class VersionedCodec {
    private VersionedCodec() {
    }

    /**
     * A required-on-encode, optional-on-decode integer field named {@code schema_version}.
     * Missing fields decode to {@code defaultVersion}; values below 1 are clamped to the default
     * on encode.
     */
    public static MapCodec<Integer> schemaField(int defaultVersion) {
        return new MapCodec<>() {
            @Override
            public <T> DataResult<Integer> decode(DynamicOps<T> ops, MapLike<T> input) {
                T raw = input.get("schema_version");
                if (raw == null) {
                    return DataResult.success(defaultVersion);
                }
                return Codec.INT.parse(ops, raw);
            }

            @Override
            public <T> RecordBuilder<T> encode(Integer input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                int value = input == null || input <= 0 ? defaultVersion : input;
                return prefix.add("schema_version", ops.createInt(value));
            }

            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.of(ops.createString("schema_version"));
            }
        };
    }

    /**
     * Wraps a map/record codec so encoded output always carries {@code schema_version}. Retained
     * for API compatibility; new payload codecs should use {@link #schemaField(int)} directly.
     */
    public static <A> Codec<A> alwaysWriteSchema(Codec<A> base, ToIntFunction<A> version) {
        Encoder<A> encoder = new Encoder<>() {
            @Override
            public <T> DataResult<T> encode(A input, DynamicOps<T> ops, T prefix) {
                return base.encodeStart(ops, input).flatMap(encoded -> {
                    DataResult<MapLike<T>> mapResult = ops.getMap(encoded);
                    if (mapResult.result().isEmpty() && encoded != null && encoded.equals(ops.empty())) {
                        // NullOps (used by vanilla ItemStack.validatedStreamCodec) collapses every
                        // value to its empty() singleton and rejects map inspection. Building a map
                        // through mapBuilder is supported there, so validate the schema field this
                        // way instead of failing with "Not a map".
                        return ops.mapBuilder()
                                .add("schema_version", ops.createInt(version.applyAsInt(input)))
                                .build(prefix);
                    }
                    return mapResult.flatMap(map -> {
                        T withVersion = ops.set(encoded, "schema_version", ops.createInt(version.applyAsInt(input)));
                        return ops.getMap(withVersion)
                                .flatMap(updated -> ops.mergeToMap(prefix, updated));
                    });
                });
            }
        };
        return Codec.of(encoder, base);
    }
}
