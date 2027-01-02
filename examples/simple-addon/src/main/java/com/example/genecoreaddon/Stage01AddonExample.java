package com.example.genecoreaddon;

import java.util.List;
import java.util.Set;

import com.genecore.api.AddonContext;
import com.genecore.api.GeneCoreAddon;
import com.genecore.api.GeneSpec;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicResult;
import com.genecore.foundation.phenotype.AbilitySpec;
import com.genecore.foundation.phenotype.AppearanceLayerSpec;
import com.genecore.foundation.phenotype.AppearanceTraitSpec;
import com.genecore.foundation.phenotype.EffectCombineRule;
import com.genecore.foundation.phenotype.EffectContribution;
import com.genecore.foundation.phenotype.EffectTypeSpec;
import com.genecore.foundation.phenotype.ResolvedEffect;
import com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec;

/**
 * Stage 01 complete addon example.
 *
 * <p>Shows every extension point added by the unified phenotype architecture:
 * a custom effect type with its own combiner and executor, a custom executable ability,
 * a synthetic phenotype contributor attached to a gene, an appearance trait with a visual
 * layer, a third-party species appearance adapter, a capability extension, and a scoped
 * replacement hook that fully owns {@link MechanicPoint#MACHINE_ENERGY} for one machine id.</p>
 *
 * <p>This class uses public API and foundation data types only; it never references client
 * renderer classes or optional mod entity classes.</p>
 */
public final class Stage01AddonExample implements GeneCoreAddon {
    public static final String NAMESPACE = "stage01example";
    public static final String GENE_ID = NAMESPACE + ":resonance_gland";
    public static final String EFFECT_TYPE_ID = NAMESPACE + ":resonance";
    public static final String EXECUTOR_ID = NAMESPACE + ":resonance_executor";
    public static final String COMBINER_ID = NAMESPACE + ":soft_cap_combiner";
    public static final String ABILITY_ID = NAMESPACE + ":resonance_pulse";
    public static final String TRAIT_ID = NAMESPACE + ":crystal_crest";
    public static final String MACHINE_ID = NAMESPACE + ":resonance_press";
    public static final String THIRD_PARTY_ENTITY_ID = "thirdparty:crystal_hound";

    @Override
    public void register(AddonContext context) {
        // 1) Executor and combiner are staged before the effect type that references them.
        context.registerEffectExecutor(EXECUTOR_ID, (execution, effect) -> {
            // A real addon would apply the effect to execution.platformContext() here.
            // The executor receives the immutable resolved target/value/sources, never raw genes.
        });
        context.registerEffectCombiner(COMBINER_ID, (typeId, target, contributions, spec, diagnostics) -> {
            float sum = 0.0f;
            List<String> sources = new java.util.ArrayList<>();
            int priority = Integer.MIN_VALUE;
            for (EffectContribution contribution : contributions) {
                sum += contribution.amount();
                sources.add(contribution.sourceGene());
                priority = Math.max(priority, contribution.priority());
            }
            // Explicit custom rule: sum all contributions and double the result (soft cap at 10).
            float value = Math.min(10.0f, sum * 2.0f);
            return new ResolvedEffect(typeId, target, value, EffectCombineRule.ADD,
                    priority == Integer.MIN_VALUE ? 0 : priority, sources, "soft_cap");
        });
        context.registerEffectType(new EffectTypeSpec("resonance",
                Set.of(EffectCombineRule.ADD, EffectCombineRule.MAX, EffectCombineRule.OVERRIDE),
                EffectCombineRule.ADD, "resonance_executor", "soft_cap_combiner"));

        // 2) Executable ability: the executor id is wired, so the resolved ability is executable.
        context.registerAbility(AbilitySpec.implemented("resonance_pulse", EXECUTOR_ID));

        // 3) Synthetic phenotype contributor: maps the addon gene to its custom effect type.
        context.registerPhenotypeContributor("resonance_bonus", 10, phenotype -> {
            if (!phenotype.activeGenes().contains(GENE_ID)) {
                return List.of();
            }
            return List.of(new EffectContribution(NAMESPACE + ":resonance_bonus", EFFECT_TYPE_ID,
                    "pulse", 2.0f, EffectCombineRule.ADD, 0, "", 0));
        });

        // 4) Appearance trait with one visual accessory layer and palette metadata.
        context.registerAppearanceTrait(AppearanceTraitSpec.builder("crystal_crest")
                .priority(30)
                .paletteOrder(30)
                .capability(AppearanceLayerSpec.CAP_ACCESSORY)
                .layer(AppearanceLayerSpec.accessory("stage01example:crystal_crest.accessory",
                        AppearanceLayerSpec.CAP_ACCESSORY, "crest",
                        "stage01example:textures/entity/crystal_crest.png", 30, "primary", 0xFFFFFFFF, true, false))
                .flag("crystal_crest")
                .palette(0xFF9BE7FF, 0xFF4FC3F7, 0xFFB8F5FF)
                .scaleRule("none")
                .build());

        // 5) A gene expresses the trait and the ability; its custom effect comes from the contributor.
        context.registerGene(GeneSpec.builder(GENE_ID, "physical")
                .sourceSpecies("minecraft:cow")
                .compatibleWith("minecraft:cow")
                .band(70, 0x7DD3FC)
                .trait(TRAIT_ID)
                .effect("ABILITY", ABILITY_ID, 0.0f, "")
                .build());

        // 6) Third-party species adapter: the core never links against the optional mod's entity class.
        context.registerSpeciesAppearanceAdapter(new SpeciesAppearanceAdapterSpec(THIRD_PARTY_ENTITY_ID, 1,
                AppearanceLayerSpec.BUILTIN_CAPABILITIES, 0xFF9BE7FF, 0xFF4FC3F7, 0xFFB8F5FF,
                List.of(SpeciesAppearanceAdapterSpec.deriveFlag(TRAIT_ID, "crystal_crest"),
                        SpeciesAppearanceAdapterSpec.deriveLayer(TRAIT_ID,
                                AppearanceLayerSpec.accessory("skin.crystal_hound.crest",
                                        AppearanceLayerSpec.CAP_ACCESSORY, "crest",
                                        "stage01example:textures/entity/crystal_crest.png", 30, "primary",
                                        0xFFFFFFFF, true, false)))));
        context.extendSpeciesAppearanceCapabilities(THIRD_PARTY_ENTITY_ID,
                Set.of(AppearanceLayerSpec.CAP_GLOW));

        // 7) Replacement mechanism example: this hook takes ownership of MACHINE_ENERGY at priority 200.
        //    For the addon's own machine it returns a complete replacement (0 FE).
        //    For every other machine it passes through the current base value unchanged.
        context.extensions().replaceMechanic(MechanicPoint.MACHINE_ENERGY,
                "stage01example:zero_resonance_energy", 200, mechanic -> {
                    if (MACHINE_ID.equals(mechanic.targetId())) {
                        return MechanicResult.replace(0);
                    }
                    return MechanicResult.pass();
                });
    }
}
