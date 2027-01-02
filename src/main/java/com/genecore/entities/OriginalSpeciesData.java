package com.genecore.entities;

import com.genecore.extension.ExtensionPlatform;
import com.genecore.foundation.adaptation.SpeciesAdapterRegistry;
import com.genecore.foundation.runtime.AnimalDataService;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneticProfile;
import com.genecore.registry.ModAttachments;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/** Writes species-default natural genes onto wild native species when they first enter a level. */
public final class OriginalSpeciesData {
    private OriginalSpeciesData() {
    }

    public static String speciesIdOf(LivingEntity entity) {
        if (entity instanceof LuminousChickenEntity) {
            return GeneCatalog.SPECIES_LUMINOUS_CHICKEN;
        }
        if (entity instanceof ThornCowEntity) {
            return GeneCatalog.SPECIES_THORN_COW;
        }
        if (entity instanceof FrostCrystalSheepEntity) {
            return GeneCatalog.SPECIES_FROST_CRYSTAL_SHEEP;
        }
        if (entity instanceof FrosthornRamEntity) {
            return GeneCatalog.SPECIES_FROSTHORN_RAM;
        }
        if (entity instanceof EmberbackBoarEntity) {
            return GeneCatalog.SPECIES_EMBERBACK_BOAR;
        }
        if (entity instanceof CrystalbackBorerEntity) {
            return GeneCatalog.SPECIES_CRYSTALBACK_BORER;
        }
        if (entity instanceof LumenWeaverEntity) {
            return GeneCatalog.SPECIES_LUMEN_WEAVER;
        }
        if (entity == null || entity.getType() == null) {
            return null;
        }
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (key == null) {
            return null;
        }
        String entityTypeId = key.toString();
        java.util.Optional<String> canonical =
                com.genecore.foundation.adaptation.CreatureAdaptationService.canonicalSpeciesId(entityTypeId);
        if (canonical.isPresent()) {
            return canonical.get();
        }
        if (SpeciesAdapterRegistry.isSupported(entityTypeId)
                || ExtensionPlatform.getInstance().speciesSpecForEntity(entityTypeId).isPresent()) {
            return entityTypeId;
        }
        return null;
    }

    public static void ensureProfile(LivingEntity entity) {
        String species = speciesIdOf(entity);
        if (species == null) {
            return;
        }
        GeneticProfile existing = entity.hasData(ModAttachments.GENETIC_PROFILE.get())
                ? entity.getData(ModAttachments.GENETIC_PROFILE.get()) : null;
        if (existing != null && !existing.isEmpty()) {
            return;
        }
        GeneticProfile profile = new GeneticProfile();
        List<String> defaultGenes = null;
        java.util.Set<String> creatureDefaults =
                com.genecore.foundation.adaptation.CreatureAdaptationService.defaultGenes(species);
        SpeciesAdapterRegistry.Resolved resolved = SpeciesAdapterRegistry.resolve(species);
        if (!creatureDefaults.isEmpty()) {
            defaultGenes = List.copyOf(creatureDefaults);
        } else if (resolved != null && resolved.species() != null) {
            defaultGenes = List.copyOf(resolved.species().defaultGenes());
        } else {
            var speciesSpec = ExtensionPlatform.getInstance().speciesSpecForEntity(species);
            if (speciesSpec.isPresent()) {
                defaultGenes = List.copyOf(speciesSpec.get().defaultGenes());
            }
        }
        if (defaultGenes != null) {
            for (String geneId : defaultGenes) {
                Gene gene = GeneCatalog.get(geneId);
                if (gene != null) {
                    profile.addGene(gene.id(), species);
                }
            }
        } else {
            for (Gene gene : GeneCatalog.naturalGenesOf(species)) {
                profile.addGene(gene.id(), species);
            }
        }
        if (profile.isEmpty()) {
            return;
        }
        AnimalDataService.ensureIdentity(entity, profile);
        entity.setData(ModAttachments.GENETIC_PROFILE.get(), profile);
        if (!entity.level().isClientSide()) {
            entity.syncData(ModAttachments.GENETIC_PROFILE.get());
        }
    }
}
