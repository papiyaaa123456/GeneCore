package com.genecore.foundation.production;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.core.FoundationVersion;

/**
 * A fully captured animal held by a production chamber (托管记录): chamber address, the complete
 * individual snapshot ({@link AnimalData} with its biological unique id, genome, growth, derived
 * organs/appearance, expression version and production state) and the game time the animal was
 * captured.
 *
 * <p>While hosted, the original world entity is removed; the chamber only keeps this record (plus
 * a lightweight display model in the future chamber block). The record is versioned and every
 * field decodes with safe defaults.</p>
 */
public record HostedAnimalData(int schemaVersion, ChamberLocation chamber, AnimalData animal, long hostedAtGameTime) {

    public static final Codec<HostedAnimalData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.INT.optionalFieldOf("schema", FoundationVersion.HOSTED_ANIMAL_SCHEMA)
                    .forGetter(HostedAnimalData::schemaVersion),
            Codec.STRING.optionalFieldOf("chamber", "").forGetter(HostedAnimalData::chamberKey),
            Codec.LONG.optionalFieldOf("hosted_at", 0L).forGetter(HostedAnimalData::hostedAtGameTime),
            AnimalData.CODEC.optionalFieldOf("animal", AnimalData.empty()).forGetter(HostedAnimalData::animal)
    ).apply(inst, HostedAnimalData::create));

    public HostedAnimalData {
        schemaVersion = schemaVersion <= 0 ? FoundationVersion.HOSTED_ANIMAL_SCHEMA : schemaVersion;
        animal = animal == null ? AnimalData.empty() : animal;
    }

    private static HostedAnimalData create(int schemaVersion, String chamberKey, long hostedAtGameTime,
            AnimalData animal) {
        return new HostedAnimalData(schemaVersion, ChamberLocation.decodeKey(chamberKey), animal, hostedAtGameTime);
    }

    public static HostedAnimalData of(ChamberLocation chamber, AnimalData animal, long hostedAtGameTime) {
        return new HostedAnimalData(FoundationVersion.HOSTED_ANIMAL_SCHEMA, chamber, animal, hostedAtGameTime);
    }

    /** Map-key form of the chamber location ("" for an invalid record). */
    public String chamberKey() {
        return this.chamber == null ? "" : this.chamber.toEncodedKey();
    }

    public boolean isValid() {
        return this.chamber != null && this.animal != null && this.animal.hasIndividualId();
    }

    /** Replaces the animal snapshot (e.g. after settlement) keeping the hosting metadata. */
    public HostedAnimalData withAnimal(AnimalData newAnimal) {
        return new HostedAnimalData(this.schemaVersion, this.chamber, newAnimal, this.hostedAtGameTime);
    }
}
