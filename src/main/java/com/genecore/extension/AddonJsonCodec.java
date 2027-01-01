package com.genecore.extension;

import com.genecore.api.ConfigSchemaSpec;
import com.genecore.api.GeneEffectContribution;
import com.genecore.api.GeneSpec;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.GuidePageSpec;
import com.genecore.api.OrganSpec;
import com.genecore.api.ProcessingRecipeSpec;
import com.genecore.api.ScriptExtensionSpec;
import com.genecore.api.SpeciesSpec;
import com.genecore.api.WorldgenSpec;
import com.genecore.extension.AddonSession;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AddonJsonCodec {
    public static final int SCHEMA_VERSION = 1;

    private AddonJsonCodec() {
    }

    public static boolean decode(AddonSession session, String fileName, JsonObject data) {
        String type;
        String source;
        String string = source = fileName == null ? "<json>" : fileName;
        if (data == null) {
            throw new IllegalArgumentException(source + ": document is null");
        }
        int version = AddonJsonCodec.optInt(data, "schema_version", -1);
        if (version != 1) {
            throw new IllegalArgumentException(source + ": unsupported schema_version " + version + " (expected 1)");
        }
        return switch (type = AddonJsonCodec.requiredString(data, "type").toLowerCase(Locale.ROOT)) {
            case "gene" -> AddonJsonCodec.decodeGene(session, source, data);
            case "gene_effect" -> AddonJsonCodec.decodeGeneEffect(session, source, data);
            case "species" -> AddonJsonCodec.decodeSpecies(session, source, data);
            case "organ" -> AddonJsonCodec.decodeOrgan(session, source, data);
            case "recipe" -> AddonJsonCodec.decodeRecipe(session, source, data);
            case "guide_chapter" -> AddonJsonCodec.decodeGuideChapter(session, source, data);
            case "worldgen" -> AddonJsonCodec.decodeWorldgen(session, source, data);
            case "config" -> AddonJsonCodec.decodeConfig(session, source, data);
            case "script" -> AddonJsonCodec.decodeScript(session, source, data);
            case "tag" -> AddonJsonCodec.decodeTag(session, source, data);
            default -> throw new IllegalArgumentException(source + ": unknown JSON content type: " + type);
        };
    }

    private static boolean decodeGene(AddonSession session, String source, JsonObject o) {
        String id = AddonJsonCodec.requiredString(o, "id");
        String category = AddonJsonCodec.optString(o, "category", "physical");
        GeneSpec.Builder builder = GeneSpec.builder(id, category).sourceSpecies(AddonJsonCodec.optString(o, "source_species", "")).mutationOnly(AddonJsonCodec.optBool(o, "mutation_only", false)).band(AddonJsonCodec.optInt(o, "band_size", 50), AddonJsonCodec.optInt(o, "band_color", 9234687));
        for (String species : AddonJsonCodec.stringList(o, "compatible_species")) {
            builder.compatibleWith(species);
        }
        for (String conflict : AddonJsonCodec.stringList(o, "conflicts")) {
            builder.conflictsWith(conflict);
        }
        for (String trait : AddonJsonCodec.stringList(o, "appearance_traits")) {
            builder.trait(trait);
        }
        for (JsonElement element : AddonJsonCodec.arrayOrEmpty(o, "effects")) {
            JsonObject effect = AddonJsonCodec.asObject(element, source + ": effects[]");
            builder.effect(AddonJsonCodec.optString(effect, "kind", "ABILITY"), AddonJsonCodec.optString(effect, "target", ""), (float)AddonJsonCodec.optDouble(effect, "amount", 0.0), AddonJsonCodec.optString(effect, "note", ""));
        }
        for (JsonElement element : AddonJsonCodec.arrayOrEmpty(o, "organs")) {
            JsonObject organ = AddonJsonCodec.asObject(element, source + ": organs[]");
            builder.organ(AddonJsonCodec.requiredString(organ, "organ_id"), AddonJsonCodec.optString(organ, "slot", "body"), AddonJsonCodec.optString(organ, "appearance_key", ""));
        }
        for (JsonElement element : AddonJsonCodec.arrayOrEmpty(o, "production")) {
            JsonObject production = AddonJsonCodec.asObject(element, source + ": production[]");
            builder.production(AddonJsonCodec.requiredString(production, "id"), AddonJsonCodec.requiredString(production, "protein_id"), AddonJsonCodec.requiredString(production, "output_item_id"), AddonJsonCodec.optInt(production, "output_count", 1), AddonJsonCodec.optInt(production, "cycle_ticks", 100), AddonJsonCodec.optInt(production, "nutrient_cost", 1), AddonJsonCodec.optString(production, "environment_requirement_id", "any"));
        }
        return session.registerGene(builder.build());
    }

    private static boolean decodeGeneEffect(AddonSession session, String source, JsonObject o) {
        return session.addGeneEffect(GeneEffectContribution.of(AddonJsonCodec.requiredString(o, "id"), AddonJsonCodec.requiredString(o, "target_gene"), AddonJsonCodec.optString(o, "kind", "ABILITY"), AddonJsonCodec.optString(o, "target", ""), (float)AddonJsonCodec.optDouble(o, "amount", 0.0), AddonJsonCodec.optString(o, "note", "")));
    }

    private static boolean decodeSpecies(AddonSession session, String source, JsonObject o) {
        String id = AddonJsonCodec.requiredString(o, "id");
        String entityType = AddonJsonCodec.requiredString(o, "entity_type");
        SpeciesSpec.Builder builder = SpeciesSpec.builder(id, entityType).displayNameKey(AddonJsonCodec.optString(o, "display_name_key", "")).inheritanceRule(AddonJsonCodec.optString(o, "inheritance_rule", "")).sampleItem(AddonJsonCodec.optString(o, "sample_item", ""));
        for (String gene : AddonJsonCodec.requiredStringList(o, "default_genes")) {
            builder.defaultGene(gene);
        }
        String[] stages = (String[])AddonJsonCodec.stringList(o, "growth_stages").toArray(String[]::new);
        if (stages.length > 0) {
            builder.growthStages(stages);
        }
        for (String organ : AddonJsonCodec.stringList(o, "organs")) {
            builder.organ(organ);
        }
        for (String behavior : AddonJsonCodec.stringList(o, "behaviors")) {
            builder.behavior(behavior);
        }
        for (String tag : AddonJsonCodec.stringList(o, "tags")) {
            builder.tag(tag);
        }
        return session.registerSpecies(builder.build());
    }

    private static boolean decodeOrgan(AddonSession session, String source, JsonObject o) {
        return session.registerOrgan(new OrganSpec(AddonJsonCodec.requiredString(o, "id"), AddonJsonCodec.optString(o, "display_name_key", ""), AddonJsonCodec.optString(o, "slot", "body"), AddonJsonCodec.optString(o, "appearance_key", ""), AddonJsonCodec.optString(o, "function", ""), new LinkedHashSet<String>(AddonJsonCodec.stringList(o, "compatible_species")), AddonJsonCodec.optInt(o, "schema_version", 1)));
    }

    private static boolean decodeRecipe(AddonSession session, String source, JsonObject o) {
        Map<String, Integer> inputs = AddonJsonCodec.intMap(o, "inputs", source);
        Map<String, Integer> outputs = AddonJsonCodec.intMap(o, "outputs", source);
        return session.registerProcessingRecipe(new ProcessingRecipeSpec(AddonJsonCodec.requiredString(o, "id"), AddonJsonCodec.requiredString(o, "machine"), inputs, outputs, AddonJsonCodec.optInt(o, "energy_total", 0), AddonJsonCodec.optInt(o, "duration_ticks", 100), AddonJsonCodec.optString(o, "required_guide_chapter", ""), AddonJsonCodec.optString(o, "category", "default")));
    }

    private static boolean decodeGuideChapter(AddonSession session, String source, JsonObject o) {
        String id = AddonJsonCodec.requiredString(o, "id");
        ArrayList<GuidePageSpec> pages = new ArrayList<GuidePageSpec>();
        for (JsonElement element : AddonJsonCodec.arrayOrEmpty(o, "pages")) {
            JsonObject page = AddonJsonCodec.asObject(element, source + ": pages[]");
            pages.add(new GuidePageSpec(AddonJsonCodec.requiredString(page, "id"),
                    AddonJsonCodec.optString(page, "title_key", ""),
                    AddonJsonCodec.optString(page, "body_key", ""),
                    AddonJsonCodec.stringList(page, "icon_items")));
        }
        return session.registerGuideChapter(new GuideChapterSpec(id,
                AddonJsonCodec.optString(o, "title_key", ""),
                AddonJsonCodec.optString(o, "icon_item", ""),
                AddonJsonCodec.optInt(o, "order", 1000),
                AddonJsonCodec.stringList(o, "prerequisites"), pages));
    }

    private static boolean decodeWorldgen(AddonSession session, String source, JsonObject o) {
        LinkedHashMap<String, String> settings = new LinkedHashMap<String, String>();
        if (o.has("settings") && o.get("settings").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : o.getAsJsonObject("settings").entrySet()) {
                if (!entry.getValue().isJsonPrimitive()) continue;
                settings.put(entry.getKey(), entry.getValue().getAsString());
            }
        }
        return session.registerWorldgen(new WorldgenSpec(AddonJsonCodec.requiredString(o, "id"), AddonJsonCodec.optString(o, "kind", "FEATURE"), AddonJsonCodec.optString(o, "biome", ""), AddonJsonCodec.optString(o, "structure", ""), AddonJsonCodec.optInt(o, "weight", 1), settings));
    }

    private static boolean decodeConfig(AddonSession session, String source, JsonObject o) {
        String schemaId = AddonJsonCodec.requiredString(o, "schema_id");
        int version = AddonJsonCodec.optInt(o, "version", 1);
        ArrayList<ConfigSchemaSpec.EntrySpec> entries = new ArrayList<ConfigSchemaSpec.EntrySpec>();
        for (JsonElement element : AddonJsonCodec.arrayOrEmpty(o, "entries")) {
            ConfigSchemaSpec.ValueType type;
            JsonObject entry = AddonJsonCodec.asObject(element, source + ": entries[]");
            String key = AddonJsonCodec.requiredString(entry, "key");
            try {
                type = ConfigSchemaSpec.ValueType.valueOf(AddonJsonCodec.requiredString(entry, "type").toUpperCase(Locale.ROOT));
            }
            catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException(source + ": invalid config type for " + key);
            }
            entries.add(new ConfigSchemaSpec.EntrySpec(key, type, AddonJsonCodec.optString(entry, "default", ""), AddonJsonCodec.optDouble(entry, "min", -1.7976931348623157E308), AddonJsonCodec.optDouble(entry, "max", Double.MAX_VALUE), AddonJsonCodec.optString(entry, "description", ""), AddonJsonCodec.optBool(entry, "core_mechanic", false)));
        }
        return session.registerConfig(new ConfigSchemaSpec(schemaId, version, entries, List.of()));
    }

    private static boolean decodeScript(AddonSession session, String source, JsonObject o) {
        return session.registerScript(new ScriptExtensionSpec(AddonJsonCodec.requiredString(o, "id"), AddonJsonCodec.optString(o, "language", "unknown"), AddonJsonCodec.requiredString(o, "entrypoint"), AddonJsonCodec.optString(o, "description", "")));
    }

    private static boolean decodeTag(AddonSession session, String source, JsonObject o) {
        return session.registerTag(AddonJsonCodec.requiredString(o, "id"), new LinkedHashSet<String>(AddonJsonCodec.requiredStringList(o, "content")));
    }

    private static String requiredString(JsonObject o, String key) {
        String value = AddonJsonCodec.optString(o, key, "");
        if (value.isBlank()) {
            throw new IllegalArgumentException("missing required string field: " + key);
        }
        return value;
    }

    private static String optString(JsonObject o, String key, String fallback) {
        if (!o.has(key) || o.get(key).isJsonNull() || !o.get(key).isJsonPrimitive()) {
            return fallback;
        }
        return o.get(key).getAsString();
    }

    private static boolean optBool(JsonObject o, String key, boolean fallback) {
        if (!o.has(key) || o.get(key).isJsonNull() || !o.get(key).isJsonPrimitive()) {
            return fallback;
        }
        return o.get(key).getAsBoolean();
    }

    private static int optInt(JsonObject o, String key, int fallback) {
        if (!o.has(key) || o.get(key).isJsonNull() || !o.get(key).isJsonPrimitive()) {
            return fallback;
        }
        return o.get(key).getAsInt();
    }

    private static double optDouble(JsonObject o, String key, double fallback) {
        if (!o.has(key) || o.get(key).isJsonNull() || !o.get(key).isJsonPrimitive()) {
            return fallback;
        }
        return o.get(key).getAsDouble();
    }

    private static List<String> stringList(JsonObject o, String key) {
        ArrayList<String> result = new ArrayList<String>();
        for (JsonElement element : AddonJsonCodec.arrayOrEmpty(o, key)) {
            String value;
            if (!element.isJsonPrimitive() || (value = element.getAsString().trim()).isEmpty()) continue;
            result.add(value);
        }
        return result;
    }

    private static List<String> requiredStringList(JsonObject o, String key) {
        List<String> list = AddonJsonCodec.stringList(o, key);
        if (list.isEmpty()) {
            throw new IllegalArgumentException("missing required non-empty array: " + key);
        }
        return list;
    }

    private static JsonArray arrayOrEmpty(JsonObject o, String key) {
        if (!o.has(key) || o.get(key).isJsonNull()) {
            return new JsonArray();
        }
        if (!o.get(key).isJsonArray()) {
            throw new IllegalArgumentException("field must be an array: " + key);
        }
        return o.getAsJsonArray(key);
    }

    private static JsonObject asObject(JsonElement element, String context) {
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException(context + " must be an object");
        }
        return element.getAsJsonObject();
    }

    private static Map<String, Integer> intMap(JsonObject o, String key, String source) {
        if (!o.has(key) || !o.get(key).isJsonObject()) {
            throw new IllegalArgumentException(source + ": missing object field: " + key);
        }
        LinkedHashMap<String, Integer> map = new LinkedHashMap<String, Integer>();
        for (Map.Entry<String, JsonElement> entry : o.getAsJsonObject(key).entrySet()) {
            if (!entry.getValue().isJsonPrimitive()) {
                throw new IllegalArgumentException(source + ": " + key + "." + entry.getKey() + " must be an integer");
            }
            map.put(entry.getKey().trim(), entry.getValue().getAsInt());
        }
        return map;
    }
}

