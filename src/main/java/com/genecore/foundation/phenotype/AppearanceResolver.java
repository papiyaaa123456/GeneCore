package com.genecore.foundation.phenotype;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.extension.ExtensionHooks;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;

/**
 * Resolves multiple appearance-gene traits into one immutable host-adapted appearance result.
 * No per-gene branches exist here: trait definitions supply layers/palette/flags/scaling, and the
 * species adapter supplies capability filtering, palette defaults and derived host layers.
 */
public final class AppearanceResolver {
    private AppearanceResolver() {
    }

    public static ResolvedAppearance resolve(ExpressionResult expression, ExpressionInput input) {
        ExpressionResult safeExpression = expression == null ? ExpressionResult.empty() : expression;
        ExpressionInput safeInput = input == null ? ExpressionInput.of("", null, "adult", 1.0f) : input;
        List<PhenotypeDiagnostic> diagnostics = new ArrayList<>();
        String species = safeInput.speciesId();
        final SpeciesAppearanceAdapterSpec[] adapterHolder = new SpeciesAppearanceAdapterSpec[1];
        java.util.function.Supplier<SpeciesAppearanceAdapterSpec> original = () -> {
            if (adapterHolder[0] == null) {
                adapterHolder[0] = AppearanceAdapterRegistry.resolveSpec(species);
            }
            return adapterHolder[0];
        };
        Map<String, Object> adapterData = new LinkedHashMap<>();
        adapterData.put("species", species);
        MechanicOutcome adapterOutcome = ExtensionHooks.mechanicLazy(MechanicPoint.APPEARANCE_ADAPTATION,
                species, adapterData, () -> original.get());
        SpeciesAppearanceAdapterSpec adapter;
        if (adapterOutcome.failed()) {
            adapter = SpeciesAppearanceAdapterSpec.fallback();
            diagnostics.add(new PhenotypeDiagnostic("MECHANIC_FAILED", "appearance_adapter",
                    "default appearance adapter resolution failed under FAIL_CLOSED; using conservative fallback",
                    species));
        } else if (adapterOutcome.cancelled()) {
            adapter = SpeciesAppearanceAdapterSpec.fallback();
        } else if (adapterOutcome.value() instanceof SpeciesAppearanceAdapterSpec replacedAdapter) {
            adapter = replacedAdapter;
        } else {
            adapter = original.get();
        }
        if (!species.isEmpty() && !AppearanceAdapterRegistry.isRegistered(species)) {
            diagnostics.add(new PhenotypeDiagnostic("APPEARANCE_ADAPTER_MISSING", species,
                    "no species appearance adapter registered; using conservative fallback capabilities", species));
        }
        List<String> rawTraits = new ArrayList<>(safeExpression.appearance().orderedTraits());
        List<AppearanceTraitSpec> known = new ArrayList<>();
        Set<String> knownIds = new LinkedHashSet<>();
        for (String traitId : rawTraits) {
            AppearanceTraitSpec spec = AppearanceTraitRegistry.get(traitId);
            if (spec == null) {
                diagnostics.add(new PhenotypeDiagnostic("UNKNOWN_APPEARANCE_TRAIT", traitId,
                        "gene expresses an appearance trait with no registered visual definition; keeping trait data only",
                        traitId));
            } else if (knownIds.add(spec.id())) {
                known.add(spec);
            }
        }
        // Conflict resolution: higher priority trait wins; ties follow deterministic registry order.
        List<AppearanceTraitSpec> byPriority = new ArrayList<>(known);
        byPriority.sort((a, b) -> {
            int cmp = Integer.compare(b.priority(), a.priority());
            return cmp != 0 ? cmp : Integer.compare(registryIndex(a.id()), registryIndex(b.id()));
        });
        Set<String> accepted = new LinkedHashSet<>();
        List<String> suppressed = new ArrayList<>();
        for (AppearanceTraitSpec candidate : byPriority) {
            boolean conflict = false;
            String blocker = "";
            for (String activeId : accepted) {
                AppearanceTraitSpec active = AppearanceTraitRegistry.get(activeId);
                if (active == null) {
                    continue;
                }
                if (candidate.excludes().contains(activeId) || active.excludes().contains(candidate.id())) {
                    conflict = true;
                    blocker = activeId;
                    break;
                }
            }
            if (conflict) {
                suppressed.add(candidate.id());
                diagnostics.add(new PhenotypeDiagnostic("APPEARANCE_TRAIT_SUPPRESSED", candidate.id(),
                        "suppressed by higher-priority appearance trait " + blocker, candidate.id()));
            } else {
                accepted.add(candidate.id());
            }
        }
        List<String> expressed = new ArrayList<>();
        for (String rawTrait : rawTraits) {
            AppearanceTraitSpec spec = AppearanceTraitRegistry.get(rawTrait);
            if (spec != null && accepted.contains(spec.id()) && !expressed.contains(spec.id())) {
                expressed.add(spec.id());
            }
        }
        // Flags from accepted traits + adapter-derived flags.
        Set<String> flags = new LinkedHashSet<>();
        List<AppearanceLayerSpec> traitLayers = new ArrayList<>();
        List<String> layerSources = new ArrayList<>();
        for (String traitId : expressed) {
            AppearanceTraitSpec spec = AppearanceTraitRegistry.requireForResolver(traitId);
            flags.addAll(spec.flags());
            for (AppearanceLayerSpec layer : spec.layers()) {
                traitLayers.add(layer);
                layerSources.add(traitId);
            }
        }
        List<DerivedLayerWithSource> derivedLayers = new ArrayList<>();
        for (SpeciesAppearanceAdapterSpec.DerivedRule rule : adapter.derivedRules()) {
            String ruleTrait = AppearanceTraitRegistry.resolveTraitId(rule.whenTrait());
            if (!accepted.contains(ruleTrait)) {
                continue;
            }
            if (!rule.flag().isEmpty()) {
                flags.add(rule.flag());
            }
            if (rule.layer() != null) {
                derivedLayers.add(new DerivedLayerWithSource(ruleTrait, rule.layer()));
            }
        }
        if (flags.contains("armor") && flags.contains("giant")) {
            flags.add("heavyArmor");
        }
        // Palette: adapter defaults then trait palette overrides in explicit paletteOrder.
        int primary = adapter.palettePrimary();
        int accent = adapter.paletteAccent();
        int glow = adapter.paletteGlow();
        List<AppearanceTraitSpec> paletteSpecs = new ArrayList<>();
        for (String traitId : expressed) {
            AppearanceTraitSpec spec = AppearanceTraitRegistry.requireForResolver(traitId);
            if (spec.paletteOrder() > 0) {
                paletteSpecs.add(spec);
            }
        }
        paletteSpecs.sort(Comparator.comparingInt(AppearanceTraitSpec::paletteOrder));
        for (AppearanceTraitSpec spec : paletteSpecs) {
            if (spec.primaryColor() != 0) {
                primary = spec.primaryColor();
            }
            if (spec.accentColor() != 0) {
                accent = spec.accentColor();
            }
            if (spec.glowColor() != 0) {
                glow = spec.glowColor();
            }
        }
        // Layers with capability filtering and deterministic layer-id deduplication.
        Map<String, ChosenLayer> chosen = new LinkedHashMap<>();
        int order = 0;
        for (int i = 0; i < traitLayers.size(); i++) {
            order++;
            considerLayer(chosen, traitLayers.get(i), layerSources.get(i), order, adapter, primary, accent, glow, diagnostics);
        }
        for (DerivedLayerWithSource derived : derivedLayers) {
            order++;
            considerLayer(chosen, derived.layer(), derived.sourceTrait(), order, adapter, primary, accent, glow, diagnostics);
        }
        // Aura layers are synthesized from accepted trait definitions after capability filtering.
        for (String traitId : expressed) {
            AppearanceTraitSpec spec = AppearanceTraitRegistry.requireForResolver(traitId);
            if (spec.auraColor() == 0) {
                continue;
            }
            order++;
            String capability = spec.auraEmissive() ? AppearanceLayerSpec.CAP_GLOW : AppearanceLayerSpec.CAP_TINT;
            AppearanceLayerSpec aura = new AppearanceLayerSpec("aura." + traitId, capability, "model",
                    AppearanceLayerSpec.TYPE_AURA, "", 10, "fixed", spec.auraColor(), spec.auraEmissive(), false);
            considerLayer(chosen, aura, traitId, order, adapter, primary, accent, glow, diagnostics);
        }
        List<ResolvedAppearanceLayer> layers = new ArrayList<>();
        for (ChosenLayer value : chosen.values()) {
            layers.add(value.layer);
        }
        layers.sort(Comparator.comparingInt(ResolvedAppearanceLayer::priority)
                .thenComparing(ResolvedAppearanceLayer::layerId));
        // Scale rules (giant / miniature / slender), gated by adapter capabilities.
        float growth = Math.max(0.0f, Math.min(2.0f, safeInput.growthFactor()));
        float bodyScale = 1.0f;
        if (flags.contains("giant")) {
            if (adapter.supports(AppearanceLayerSpec.CAP_SCALE)) {
                float adult = flags.contains("heavyArmor") ? 1.40f : 1.30f;
                bodyScale = Math.max(1.0f, Math.min(1.40f, 1.0f + (adult - 1.0f) * growth));
            } else {
                diagnostics.add(new PhenotypeDiagnostic("APPEARANCE_CAPABILITY_UNSUPPORTED", "body_scale",
                        "host does not support body_scale; giant scaling ignored", species));
            }
        } else if (flags.contains("miniature")) {
            if (adapter.supports(AppearanceLayerSpec.CAP_SCALE)) {
                bodyScale = Math.max(0.55f, 1.0f - 0.45f * growth);
            } else {
                diagnostics.add(new PhenotypeDiagnostic("APPEARANCE_CAPABILITY_UNSUPPORTED", "body_scale",
                        "host does not support body_scale; miniature scaling ignored", species));
            }
        }
        float sx = bodyScale;
        float sy = bodyScale;
        float sz = bodyScale;
        if (flags.contains("slender")) {
            if (adapter.supports(AppearanceLayerSpec.CAP_PROPORTION)) {
                sx *= 0.72f;
                sy *= 1.12f;
                sz *= 0.78f;
            } else {
                diagnostics.add(new PhenotypeDiagnostic("APPEARANCE_CAPABILITY_UNSUPPORTED", "body_proportion",
                        "host does not support body_proportion; slender scaling ignored", species));
            }
        }
        return new ResolvedAppearance(PhenotypeVersions.PHENOTYPE_SCHEMA, species, adapter.entityTypeId(),
                adapter.version(), expressed, List.copyOf(suppressed), adapter.capabilities(), flags,
                layers, primary, accent, glow, bodyScale, sx, sy, sz, diagnostics);
    }

    private static int registryIndex(String traitId) {
        List<String> ids = AppearanceTraitRegistry.ids();
        int idx = ids.indexOf(traitId);
        return idx < 0 ? Integer.MAX_VALUE : idx;
    }

    private record DerivedLayerWithSource(String sourceTrait, AppearanceLayerSpec layer) {
    }

    private record ChosenLayer(ResolvedAppearanceLayer layer, int order, List<String> sources) {
        ChosenLayer withSources(List<String> merged) {
            return new ChosenLayer(this.layer, this.order, List.copyOf(merged));
        }

        ChosenLayer withLayer(ResolvedAppearanceLayer next, int nextOrder, List<String> merged) {
            return new ChosenLayer(next, nextOrder, List.copyOf(merged));
        }
    }

    private static void considerLayer(Map<String, ChosenLayer> chosen, AppearanceLayerSpec spec, String sourceTrait,
            int order, SpeciesAppearanceAdapterSpec adapter, int primary, int accent, int glow,
            List<PhenotypeDiagnostic> diagnostics) {
        if (!adapter.supports(spec.capability())) {
            diagnostics.add(new PhenotypeDiagnostic("APPEARANCE_CAPABILITY_UNSUPPORTED", spec.layerId(),
                    "host " + adapter.entityTypeId() + " lacks capability " + spec.capability()
                            + "; trait kept, layer degraded", sourceTrait));
            return;
        }
        int tint = switch (spec.tintMode()) {
            case "primary" -> primary;
            case "accent" -> accent;
            case "glow" -> glow;
            case "fixed" -> spec.fixedTint();
            default -> 0xFFFFFFFF;
        };
        ResolvedAppearanceLayer resolved = new ResolvedAppearanceLayer(spec.layerId(), spec.capability(),
                spec.partKey(), spec.renderType(), spec.textureKey(), spec.priority(), tint,
                spec.emissive(), spec.translucent(), List.of(sourceTrait));
        ChosenLayer existing = chosen.get(spec.layerId());
        if (existing == null) {
            chosen.put(spec.layerId(), new ChosenLayer(resolved, order, new ArrayList<>(List.of(sourceTrait))));
            return;
        }
        List<String> merged = new ArrayList<>(existing.sources());
        if (!merged.contains(sourceTrait)) {
            merged.add(sourceTrait);
        }
        if (spec.priority() > existing.layer().priority()
                || (spec.priority() == existing.layer().priority() && order > existing.order())) {
            chosen.put(spec.layerId(), new ChosenLayer(
                    new ResolvedAppearanceLayer(resolved.layerId(), resolved.capability(), resolved.partKey(),
                            resolved.renderType(), resolved.textureKey(), resolved.priority(), resolved.tintArgb(),
                            resolved.emissive(), resolved.translucent(), List.copyOf(merged)),
                    order, merged));
        } else {
            ResolvedAppearanceLayer old = existing.layer();
            chosen.put(spec.layerId(), existing.withLayer(
                    new ResolvedAppearanceLayer(old.layerId(), old.capability(), old.partKey(), old.renderType(),
                            old.textureKey(), old.priority(), old.tintArgb(), old.emissive(), old.translucent(),
                            List.copyOf(merged)),
                    existing.order(), merged));
        }
    }
}
