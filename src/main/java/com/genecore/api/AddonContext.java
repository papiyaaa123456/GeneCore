package com.genecore.api;

import com.genecore.api.AddonDescriptor;
import com.genecore.api.BehaviorSpec;
import com.genecore.api.ConfigQuery;
import com.genecore.api.ConfigSchemaSpec;
import com.genecore.api.ContentOrigin;
import com.genecore.api.ContentQuery;
import com.genecore.api.DataService;
import com.genecore.api.Diagnostic;
import com.genecore.api.ExtensionDataType;
import com.genecore.api.GeneCategorySpec;
import com.genecore.api.GeneEffectContribution;
import com.genecore.api.GeneSpec;
import com.genecore.api.InheritanceRuleSpec;
import com.genecore.api.MachineSpec;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.OrganSpec;
import com.genecore.api.ProcessingRecipeSpec;
import com.genecore.api.ScriptExtensionSpec;
import com.genecore.api.SpeciesSpec;
import com.genecore.api.WorldgenSpec;
import com.google.gson.JsonObject;
import java.util.Set;

public interface AddonContext {
    public String namespace();

    public AddonDescriptor descriptor();

    public ContentOrigin origin();

    public ContentQuery content();

    public ConfigQuery config();

    public DataService data();

    /**
     * Open override bus for this addon: replace runtime textures/descriptions and hook or replace
     * gameplay mechanics. Overrides registered during {@code register} are committed only after
     * the addon passes platform validation.
     */
    public default ExtensionOverrides extensions() {
        return ExtensionOverrides.NONE;
    }

    public boolean registerGeneCategory(GeneCategorySpec var1);

    public boolean registerGene(GeneSpec var1);

    public boolean addGeneEffect(GeneEffectContribution var1);

    public boolean registerSpecies(SpeciesSpec var1);

    public boolean registerOrgan(OrganSpec var1);

    public boolean registerDataType(ExtensionDataType<?> var1);

    public boolean registerBehavior(BehaviorSpec var1);

    public boolean registerInheritanceRule(InheritanceRuleSpec var1);

    public boolean registerMachine(MachineSpec var1);

    public boolean registerProcessingRecipe(ProcessingRecipeSpec var1);

    public boolean registerGuideChapter(GuideChapterSpec var1);

    public boolean registerWorldgen(WorldgenSpec var1);

    public boolean registerConfig(ConfigSchemaSpec var1);

    public boolean registerScript(ScriptExtensionSpec var1);

    public boolean registerTag(String var1, Set<String> var2);

    public boolean registerJsonData(String var1, JsonObject var2);

    public boolean registerJson(String var1, String var2);

    public void report(Diagnostic var1);
}

