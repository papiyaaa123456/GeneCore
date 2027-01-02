package com.example.genecoreaddon;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.genecore.api.AddonDescriptor;
import com.genecore.api.AddonInfo;
import com.genecore.api.GeneCoreApi;
import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.extension.ExtensionHooks;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.phenotype.AbilityRegistry;
import com.genecore.foundation.phenotype.AppearanceTraitRegistry;
import com.genecore.foundation.phenotype.EffectTypeRegistry;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.foundation.phenotype.ResolvedEffect;
import com.genecore.foundation.phenotype.ResolvedPhenotype;

/**
 * Runnable headless verification for {@link Stage01AddonExample}. No Minecraft client is started.
 */
public final class Stage01AddonExampleDemo {
    private Stage01AddonExampleDemo() {
    }

    public static void main(String[] args) {
        ExtensionPlatform.getInstance().resetForTesting();
        boolean staged = GeneCoreApi.registerAddon(AddonDescriptor.builder(Stage01AddonExample.NAMESPACE, "1.0.0")
                .name("Stage01 Addon Example").authors("GeneCore").build(), new Stage01AddonExample());
        check(staged, "addon staged");
        ExtensionPlatform.getInstance().freeze();
        AddonInfo info = GeneCoreApi.addons().stream()
                .filter(addon -> addon.id().equals(Stage01AddonExample.NAMESPACE)).findFirst().orElse(null);
        check(info != null && info.status() == AddonInfo.Status.LOADED, "addon loaded");
        check(EffectTypeRegistry.contains(Stage01AddonExample.EFFECT_TYPE_ID), "custom effect type registered");
        check(AbilityRegistry.get(Stage01AddonExample.ABILITY_ID) != null, "custom ability registered");
        check(AppearanceTraitRegistry.contains(Stage01AddonExample.TRAIT_ID), "custom appearance trait registered");

        List<GeneAllele> alleles = new ArrayList<>();
        alleles.add(new GeneAllele(Stage01AddonExample.GENE_ID, true));
        ExpressionInput input = new ExpressionInput("minecraft:cow", new Genome(alleles), "adult", 1.0f, "", 1);
        ExpressionResult expression = ExpressionService.evaluate(input);
        ResolvedPhenotype phenotype = PhenotypeResolver.resolve(input, expression);
        ResolvedEffect resonance = phenotype.customEffects().stream()
                .filter(effect -> effect.typeId().equals(Stage01AddonExample.EFFECT_TYPE_ID)).findFirst().orElse(null);
        check(resonance != null, "custom effect resolved");
        check(Math.abs(resonance.value() - 4.0f) < 0.001f, "custom combiner produced 4.0");
        check(phenotype.isAbilityExecutable(Stage01AddonExample.ABILITY_ID), "custom ability is executable");
        check(phenotype.hasTrait(Stage01AddonExample.TRAIT_ID), "custom trait expressed in resolved appearance");

        MechanicOutcome energy = ExtensionHooks.mechanic(MechanicPoint.MACHINE_ENERGY,
                Stage01AddonExample.MACHINE_ID, Map.of(), 500);
        check(energy.replaced() && Integer.valueOf(0).equals(energy.value()), "replacement hook overrode machine energy");
        System.out.println("Stage01 addon example passed: loaded, custom effect=" + resonance.value()
                + ", ability executable=" + phenotype.isAbilityExecutable(Stage01AddonExample.ABILITY_ID)
                + ", trait=" + phenotype.hasTrait(Stage01AddonExample.TRAIT_ID)
                + ", energy=" + energy.value());
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Stage01 example failed: " + message);
        }
    }
}
