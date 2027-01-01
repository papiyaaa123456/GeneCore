package com.genecore.foundation.artificiallife;

/**
 * Extension point reserved for the future artificial-life module (synthetic genomes, designer
 * embryos, custom organ/expression paths). Extensions can register genome templates and new
 * expression effect kinds without changing the core gene registry.
 */
public interface ArtificialLifeExtension {
    String id();

    void register(ArtificialLifeRegistry registry);
}
