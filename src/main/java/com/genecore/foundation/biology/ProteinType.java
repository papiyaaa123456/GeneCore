package com.genecore.foundation.biology;

/**
 * Functional role of a protein.
 *
 * <p>{@link #INTERNAL} proteins drive metabolism, organs and biological abilities and never need an
 * item registration. {@link #INDUSTRIAL} proteins are the only ones with player value (industrial
 * enzymes, biocatalysts) and are the output of gene-driven production capabilities.</p>
 */
public enum ProteinType {
    INTERNAL,
    INDUSTRIAL
}
