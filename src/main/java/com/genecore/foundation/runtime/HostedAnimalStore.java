package com.genecore.foundation.runtime;

import java.util.LinkedHashMap;
import java.util.Map;

import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.core.ProductionState;
import com.genecore.foundation.production.HostingRegistry;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.util.datafix.DataFixTypes;

/**
 * Persistent global store (world {@link SavedData}) of hosted production-chamber animals.
 *
 * <p>Stored once per world under {@code data/genecore_hosted_animals.dat} through the overworld's
 * {@link DimensionDataStorage}, so records survive chunk unload, dimension unload and full server
 * restarts. The payload is two codec-encoded trees:</p>
 * <ul>
 *   <li>{@code hosted}: chamber-key -> {@link com.genecore.foundation.production.HostedAnimalData}
 *       (decoded through {@link HostingRegistry#CODEC}, duplicate ids are dropped);</li>
 *   <li>{@code production_states}: individual id -> {@link ProductionState}, remembering the
 *       individual production progress across host -> release -> host cycles.</li>
 * </ul>
 *
 * <p>Only the runtime adapter touches Minecraft classes; the data itself stays in the pure
 * foundation layer.</p>
 */
public final class HostedAnimalStore extends SavedData {
    public static final String DATA_NAME = "genecore_hosted_animals";
    private static final String TAG_SCHEMA = "schema";
    private static final String TAG_HOSTED = "hosted";
    private static final String TAG_PRODUCTION_STATES = "production_states";

    private static final Codec<Map<String, ProductionState>> PRODUCTION_STATES_CODEC =
            Codec.unboundedMap(Codec.STRING, ProductionState.CODEC);

    private static final SavedData.Factory<HostedAnimalStore> FACTORY = new SavedData.Factory<>(
            HostedAnimalStore::new, HostedAnimalStore::load, DataFixTypes.SAVED_DATA_RANDOM_SEQUENCES);

    private HostingRegistry registry = new HostingRegistry();
    private final Map<String, ProductionState> productionStates = new LinkedHashMap<>();

    public HostedAnimalStore() {
    }

    public HostingRegistry registry() {
        return this.registry;
    }

    public synchronized ProductionState productionStateOf(String individualId) {
        ProductionState state = individualId == null ? null : this.productionStates.get(individualId);
        return state == null ? ProductionState.INITIAL : state;
    }

    public synchronized void rememberProductionState(String individualId, ProductionState state) {
        if (individualId == null || individualId.isEmpty()) {
            return;
        }
        this.productionStates.put(individualId, state == null ? ProductionState.INITIAL : state);
        this.setDirty();
    }

    public synchronized void forgetProductionState(String individualId) {
        if (individualId != null && this.productionStates.remove(individualId) != null) {
            this.setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt(TAG_SCHEMA, FoundationVersion.HOSTING_INDEX_SCHEMA);
        Tag hosted = encode(HostingRegistry.CODEC, this.registry);
        if (hosted != null) {
            tag.put(TAG_HOSTED, hosted);
        }
        synchronized (this) {
            Tag states = encode(PRODUCTION_STATES_CODEC, new LinkedHashMap<>(this.productionStates));
            if (states != null) {
                tag.put(TAG_PRODUCTION_STATES, states);
            }
        }
        return tag;
    }

    private static HostedAnimalStore load(CompoundTag tag, HolderLookup.Provider registries) {
        HostedAnimalStore store = new HostedAnimalStore();
        if (tag == null) {
            return store;
        }
        if (tag.contains(TAG_HOSTED)) {
            decode(HostingRegistry.CODEC, tag.get(TAG_HOSTED)).ifPresent(loaded -> store.registry = loaded);
        }
        if (tag.contains(TAG_PRODUCTION_STATES)) {
            decode(PRODUCTION_STATES_CODEC, tag.get(TAG_PRODUCTION_STATES)).ifPresent(loaded -> {
                store.productionStates.clear();
                store.productionStates.putAll(loaded);
            });
        }
        return store;
    }

    private static <T> Tag encode(Codec<T> codec, T value) {
        DataResult<Tag> encoded = codec.encodeStart(NbtOps.INSTANCE, value);
        return encoded.result().orElse(null);
    }

    private static <T> java.util.Optional<T> decode(Codec<T> codec, Tag raw) {
        if (raw == null) {
            return java.util.Optional.empty();
        }
        // Partial results keep every valid record even when one entry is corrupt or duplicated.
        return codec.parse(NbtOps.INSTANCE, raw).resultOrPartial(message -> {
        });
    }

    /** The world-wide store instance (created on first access, loaded from disk when present). */
    public static HostedAnimalStore get(MinecraftServer server) {
        if (server == null) {
            return new HostedAnimalStore();
        }
        DimensionDataStorage storage = server.overworld().getDataStorage();
        return storage.computeIfAbsent(FACTORY, DATA_NAME);
    }

    /** Convenience overload for any level: the store itself is world-global. */
    public static HostedAnimalStore get(net.minecraft.server.level.ServerLevel level) {
        return get(level == null ? null : level.getServer());
    }

    /** Marks the store dirty and forces the region file to be written right now. */
    public static void flush(HostedAnimalStore store, MinecraftServer server) {
        if (store == null) {
            return;
        }
        store.setDirty();
        if (server != null) {
            server.overworld().getDataStorage().save();
        }
    }
}
