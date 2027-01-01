package com.genecore.foundation.production;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.mojang.serialization.Codec;

/**
 * Authoritative in-memory index of hosted (production chamber) animals, with a bidirectional map:
 * chamber -> record and biological unique id -> chamber.
 *
 * <p>Invariants enforced here: one biological unique id can exist in at most one chamber at a time
 * (duplicate host attempts are rejected with {@link HostStatus#DUPLICATE_UUID}); a chamber holds at
 * most one animal; releasing is atomic (the record leaves both maps together); decoding a backing
 * store drops duplicate ids instead of duplicating animals.</p>
 */
public final class HostingRegistry {
    public enum HostStatus {
        OK,
        /** Another chamber already hosts an animal with the same biological unique id. */
        DUPLICATE_UUID,
        /** The target chamber already hosts an animal. */
        CHAMBER_OCCUPIED,
        /** Record is missing its chamber or individual id. */
        INVALID_DATA
    }

    public record HostResult(HostStatus status, HostedAnimalData hosted) {
        public boolean ok() {
            return this.status == HostStatus.OK;
        }
    }

    private final Map<ChamberLocation, HostedAnimalData> byChamber = new LinkedHashMap<>();
    private final Map<String, ChamberLocation> byIndividual = new HashMap<>();

    public static final Codec<HostingRegistry> CODEC = Codec.unboundedMap(Codec.STRING, HostedAnimalData.CODEC)
            .xmap(HostingRegistry::fromMap, HostingRegistry::toMap);

    private static Map<String, HostedAnimalData> toMap(HostingRegistry registry) {
        Map<String, HostedAnimalData> map = new LinkedHashMap<>();
        for (HostedAnimalData data : registry.byChamber.values()) {
            map.put(data.chamber().toEncodedKey(), data);
        }
        return map;
    }

    private static HostingRegistry fromMap(Map<String, HostedAnimalData> map) {
        HostingRegistry registry = new HostingRegistry();
        if (map == null) {
            return registry;
        }
        for (HostedAnimalData data : map.values()) {
            if (data == null || !data.isValid()) {
                continue;
            }
            registry.tryHost(data.chamber(), data);
        }
        return registry;
    }

    /** Attempts to host an animal at a chamber; rejects duplicates and occupied chambers. */
    public synchronized HostResult tryHost(ChamberLocation chamber, HostedAnimalData data) {
        if (chamber == null || data == null || data.chamber() == null || !data.animal().hasIndividualId()
                || !chamber.equals(data.chamber())) {
            return new HostResult(HostStatus.INVALID_DATA, null);
        }
        String individualId = data.animal().individualId();
        ChamberLocation existing = this.byIndividual.get(individualId);
        if (existing != null) {
            return new HostResult(HostStatus.DUPLICATE_UUID, this.byChamber.get(existing));
        }
        HostedAnimalData occupant = this.byChamber.get(chamber);
        if (occupant != null) {
            return new HostResult(HostStatus.CHAMBER_OCCUPIED, occupant);
        }
        this.byChamber.put(chamber, data);
        this.byIndividual.put(individualId, chamber);
        return new HostResult(HostStatus.OK, data);
    }

    public synchronized HostedAnimalData get(ChamberLocation chamber) {
        return chamber == null ? null : this.byChamber.get(chamber);
    }

    public synchronized boolean isHosted(String individualId) {
        return individualId != null && this.byIndividual.containsKey(individualId);
    }

    public synchronized ChamberLocation locationOf(String individualId) {
        return individualId == null ? null : this.byIndividual.get(individualId);
    }

    /** Atomically removes the record from both indexes and returns it (null when nothing hosted). */
    public synchronized HostedAnimalData release(ChamberLocation chamber) {
        if (chamber == null) {
            return null;
        }
        HostedAnimalData data = this.byChamber.remove(chamber);
        if (data != null) {
            this.byIndividual.remove(data.animal().individualId(), chamber);
        }
        return data;
    }

    /** Replaces the hosted snapshot of an existing chamber; the biological unique id cannot change. */
    public synchronized boolean update(ChamberLocation chamber, HostedAnimalData updated) {
        if (chamber == null || updated == null || updated.chamber() == null || !chamber.equals(updated.chamber())) {
            return false;
        }
        HostedAnimalData current = this.byChamber.get(chamber);
        if (current == null) {
            return false;
        }
        String oldId = current.animal().individualId();
        String newId = updated.animal().individualId();
        if (!Objects.equals(oldId, newId)) {
            return false;
        }
        this.byChamber.put(chamber, updated);
        return true;
    }

    public synchronized Collection<HostedAnimalData> all() {
        return Collections.unmodifiableList(new java.util.ArrayList<>(this.byChamber.values()));
    }

    public synchronized Collection<ChamberLocation> chambers() {
        return Collections.unmodifiableList(new java.util.ArrayList<>(this.byChamber.keySet()));
    }

    public synchronized int size() {
        return this.byChamber.size();
    }

    public synchronized int indexSize() {
        return this.byIndividual.size();
    }

    public synchronized boolean isConsistent() {
        if (this.byChamber.size() != this.byIndividual.size()) {
            return false;
        }
        for (Map.Entry<ChamberLocation, HostedAnimalData> entry : this.byChamber.entrySet()) {
            ChamberLocation indexed = this.byIndividual.get(entry.getValue().animal().individualId());
            if (!entry.getKey().equals(indexed)) {
                return false;
            }
        }
        return true;
    }

    public synchronized void clear() {
        this.byChamber.clear();
        this.byIndividual.clear();
    }
}
