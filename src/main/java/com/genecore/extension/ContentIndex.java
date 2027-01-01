package com.genecore.extension;

import com.genecore.api.AddonInfo;
import com.genecore.api.ContentOrigin;
import com.genecore.api.ContentQuery;
import com.genecore.api.ContentType;
import com.genecore.api.Diagnostic;
import com.genecore.api.GeneSpec;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.GuidePageSpec;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.ExtensionRegistries;
import com.genecore.extension.Sourced;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class ContentIndex
implements ContentQuery {
    private static final Set<String> CORE_SPECIES = Set.of("minecraft:chicken", "minecraft:cow", "minecraft:sheep");
    private final ExtensionPlatform platform;

    ContentIndex(ExtensionPlatform platform) {
        this.platform = platform;
    }

    @Override
    public List<AddonInfo> addons() {
        return this.platform.addonInfos();
    }

    @Override
    public Optional<AddonInfo> addon(String id) {
        for (AddonInfo info : this.addons()) {
            if (!info.id().equals(id)) continue;
            return Optional.of(info);
        }
        return Optional.empty();
    }

    @Override
    public List<String> ids(ContentType type) {
        LinkedHashSet<String> ids = new LinkedHashSet<String>();
        ExtensionRegistries r = this.platform.registries();
        switch (type) {
            case GENE: {
                ids.addAll(GeneRegistry.ids());
                ids.addAll(r.genes().keySet());
                break;
            }
            case GENE_CATEGORY: {
                ids.addAll(r.geneCategories().keySet());
                break;
            }
            case GENE_EFFECT: {
                ids.addAll(r.geneContributions().keySet());
                break;
            }
            case SPECIES: {
                ids.addAll(CORE_SPECIES);
                ids.addAll(r.species().keySet());
                break;
            }
            case ORGAN: {
                ids.addAll(r.organs().keySet());
                break;
            }
            case DATA_TYPE: {
                ids.addAll(r.dataTypes().keySet());
                break;
            }
            case BEHAVIOR: {
                ids.addAll(r.behaviors().keySet());
                break;
            }
            case INHERITANCE_RULE: {
                ids.addAll(r.inheritanceRules().keySet());
                break;
            }
            case MACHINE: {
                ids.addAll(r.machines().keySet());
                break;
            }
            case PROCESSING_RECIPE: {
                ids.addAll(r.recipes().keySet());
                break;
            }
            case GUIDE_CHAPTER: {
                ids.addAll(r.guideChapters().keySet());
                break;
            }
            case GUIDE_PAGE: {
                for (GuideChapterSpec chapter : r.guideChapterValues()) {
                    for (GuidePageSpec page : chapter.pages()) {
                        ids.add(page.id());
                    }
                }
                break;
            }
            case WORLDGEN: {
                ids.addAll(r.worldgen().keySet());
                break;
            }
            case CONFIG_SCHEMA: {
                ids.addAll(this.platform.configRegistry().schemas().keySet());
                break;
            }
            case SCRIPT: {
                ids.addAll(r.scripts().keySet());
            }
        }
        ArrayList<String> sorted = new ArrayList<String>(ids);
        Collections.sort(sorted);
        return Collections.unmodifiableList(sorted);
    }

    @Override
    public int count(ContentType type) {
        return this.ids(type).size();
    }

    @Override
    public boolean contains(ContentType type, String id) {
        return this.ids(type).contains(id);
    }

    @Override
    public Optional<ContentOrigin> originOf(ContentType type, String id) {
        if (id == null || id.isBlank() || type == null) {
            return Optional.empty();
        }
        ExtensionRegistries r = this.platform.registries();
        Sourced<?> source = null;
        switch (type) {
            case GENE: {
                source = r.genes().get(id);
                if (source == null) {
                    GeneDefinition core = GeneRegistry.get(id);
                    if (core != null) {
                        source = new Sourced<GeneDefinition>(core, ContentOrigin.coreOrigin());
                    }
                }
                break;
            }
            case GENE_CATEGORY:
                source = r.geneCategories().get(id);
                break;
            case GENE_EFFECT:
                source = r.geneContributions().get(id);
                break;
            case SPECIES:
                source = r.species().get(id);
                break;
            case ORGAN:
                source = r.organs().get(id);
                break;
            case DATA_TYPE:
                source = r.dataTypes().get(id);
                break;
            case BEHAVIOR:
                source = r.behaviors().get(id);
                break;
            case INHERITANCE_RULE:
                source = r.inheritanceRules().get(id);
                break;
            case MACHINE:
                source = r.machines().get(id);
                break;
            case PROCESSING_RECIPE:
                source = r.recipes().get(id);
                break;
            case GUIDE_CHAPTER:
                source = r.guideChapters().get(id);
                break;
            case GUIDE_PAGE: {
                for (Sourced<GuideChapterSpec> chapter : r.guideChapters().values()) {
                    if (chapter.value().pages().stream().anyMatch(page -> page.id().equals(id))) {
                        source = chapter;
                        break;
                    }
                }
                break;
            }
            case WORLDGEN:
                source = r.worldgen().get(id);
                break;
            case CONFIG_SCHEMA:
                source = this.platform.configRegistry().schemas().get(id);
                break;
            case SCRIPT:
                source = r.scripts().get(id);
                break;
            default:
                break;
        }
        if (source != null) {
            return Optional.of(source.origin());
        }
        if (type == ContentType.SPECIES && CORE_SPECIES.contains(id)) {
            return Optional.of(ContentOrigin.coreOrigin());
        }
        if (id.startsWith("genecore:")) {
            return Optional.of(ContentOrigin.coreOrigin());
        }
        return Optional.empty();
    }

    @Override
    public List<Diagnostic> diagnostics() {
        return this.platform.diagnostics();
    }

    @Override
    public List<String> tags() {
        return List.copyOf(this.platform.registries().tags().keySet());
    }

    @Override
    public List<String> tagsFor(String contentId) {
        ArrayList<String> result = new ArrayList<String>();
        for (Map.Entry<String, Sourced<Set<String>>> entry : this.platform.registries().tags().entrySet()) {
            if (!entry.getValue().value().contains(contentId)) continue;
            result.add(entry.getKey());
        }
        Collections.sort(result);
        return Collections.unmodifiableList(result);
    }
}

