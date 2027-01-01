package com.genecore.foundation.artificiallife;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Registry of synthetic genome templates and artificial-life extensions. Empty in the base mod;
 * the extension interfaces exist so a future add-on never has to modify the gene registry.
 */
public final class ArtificialLifeRegistry {
    private static final ArtificialLifeRegistry BUILTIN_VIEW = new ArtificialLifeRegistry();
    private final Map<String, ArtificialLifeExtension> extensions = new LinkedHashMap<>();
    private final Map<String, GenomeTemplate> templates = new LinkedHashMap<>();

    public synchronized boolean registerExtension(ArtificialLifeExtension extension) {
        if (extension == null || extension.id() == null || extension.id().isBlank()
                || this.extensions.containsKey(extension.id())) {
            return false;
        }
        this.extensions.put(extension.id(), extension);
        extension.register(this);
        return true;
    }

    public synchronized boolean registerTemplate(GenomeTemplate template) {
        if (template == null || template.id().isBlank() || this.templates.containsKey(template.id())
                || !template.referencesOnlyKnownGenes()) {
            return false;
        }
        this.templates.put(template.id(), template);
        return true;
    }

    public synchronized GenomeTemplate template(String id) {
        return id == null ? null : this.templates.get(id);
    }

    public synchronized List<GenomeTemplate> templates() {
        return Collections.unmodifiableList(new ArrayList<>(this.templates.values()));
    }

    public synchronized Collection<ArtificialLifeExtension> extensions() {
        return Collections.unmodifiableList(new ArrayList<>(this.extensions.values()));
    }

    public static ArtificialLifeRegistry builtin() {
        return BUILTIN_VIEW;
    }
}
