package com.genecore.foundation.phenotype;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.genecore.foundation.biology.MetabolismProfile;
import com.genecore.foundation.biology.ProteinAmount;
import com.genecore.foundation.core.EnvironmentRequirement;
import com.genecore.foundation.core.ProductionCapability;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Compact network wire codec for {@link ResolvedPhenotype}. Used by the server to sync the
 * authoritative resolved result to clients; contains no client-only classes.
 *
 * <p>Every collection count read from the wire is validated against a fixed upper bound before
 * any list is allocated or any element is consumed. Malformed or oversized payloads are rejected
 * with a {@link DecoderException} instead of truncating the stream or allocating unbounded
 * collections.</p>
 */
public final class PhenotypeWireCodec {
    private static final int MAX_STRINGS = 4096;
    private static final int MAX_ATTRIBUTES = 1024;
    private static final int MAX_MOB_EFFECTS = 1024;
    private static final int MAX_ABILITIES = 1024;
    private static final int MAX_PRODUCTION = 512;
    private static final int MAX_ENVIRONMENT = 256;
    private static final int MAX_PROTEINS = 512;
    private static final int MAX_CUSTOM_EFFECTS = 1024;
    private static final int MAX_APPEARANCE_LAYERS = 1024;
    private static final int MAX_DIAGNOSTICS = 2048;

    private PhenotypeWireCodec() {
    }

    public static void encode(FriendlyByteBuf buf, ResolvedPhenotype p) {
        buf.writeVarInt(p.schemaVersion());
        buf.writeVarLong(p.resolutionId());
        buf.writeUtf(p.genomeFingerprint(), 256);
        buf.writeVarInt(p.expressionVersion());
        buf.writeUtf(p.speciesId(), 128);
        buf.writeUtf(p.growthStage(), 32);
        buf.writeFloat(p.growthFactor());
        buf.writeUtf(p.combinationId(), 64);
        writeStrings(buf, new ArrayList<>(p.activeGenes()));
        writeStrings(buf, p.suppressedGenes());
        buf.writeVarInt(p.attributes().size());
        for (ResolvedAttributeEffect a : p.attributes()) {
            buf.writeUtf(a.target(), 64);
            buf.writeUtf(a.operation(), 32);
            buf.writeFloat(a.amount());
            buf.writeVarInt(a.priority());
            writeStrings(buf, a.sources());
            buf.writeUtf(a.note(), 128);
        }
        buf.writeVarInt(p.mobEffects().size());
        for (ResolvedMobEffect m : p.mobEffects()) {
            buf.writeUtf(m.target(), 64);
            buf.writeVarInt(m.amplifier());
            buf.writeVarInt(m.durationTicks());
            buf.writeVarInt(m.priority());
            writeStrings(buf, m.sources());
        }
        buf.writeVarInt(p.resolvedAbilities().size());
        for (ResolvedAbility a : p.resolvedAbilities()) {
            buf.writeUtf(a.id(), 128);
            buf.writeBoolean(a.expressed());
            buf.writeBoolean(a.executable());
            buf.writeUtf(a.executorId(), 128);
            buf.writeUtf(a.displayKey(), 160);
            writeStrings(buf, a.sources());
            buf.writeUtf(a.diagnostic(), 128);
        }
        writeStrings(buf, p.abilities());
        buf.writeFloat(p.metabolism().rate());
        buf.writeFloat(p.metabolism().nutrientDemand());
        buf.writeFloat(p.metabolism().energyDemand());
        buf.writeVarInt(p.productionCapabilities().size());
        for (ProductionCapability cap : p.productionCapabilities()) {
            buf.writeUtf(cap.id(), 128);
            buf.writeUtf(cap.sourceGene(), 128);
            buf.writeUtf(cap.proteinId(), 128);
            buf.writeUtf(cap.outputItemId(), 160);
            buf.writeVarInt(cap.outputCount());
            buf.writeVarInt(cap.cycleTicks());
            buf.writeVarInt(cap.nutrientCost());
            buf.writeUtf(cap.environmentRequirementId(), 128);
        }
        buf.writeVarInt(p.environmentNeeds().size());
        for (EnvironmentRequirement env : p.environmentNeeds()) {
            buf.writeUtf(env.id(), 128);
            buf.writeEnum(env.kind());
            buf.writeFloat(env.minInclusive());
            buf.writeFloat(env.maxInclusive());
        }
        buf.writeVarInt(p.proteins().size());
        for (ProteinAmount protein : p.proteins()) {
            buf.writeUtf(protein.proteinId(), 128);
            buf.writeFloat(protein.amount());
        }
        buf.writeVarInt(p.customEffects().size());
        for (ResolvedEffect e : p.customEffects()) {
            buf.writeUtf(e.typeId(), 128);
            buf.writeUtf(e.target(), 128);
            buf.writeFloat(e.value());
            buf.writeEnum(e.rule());
            buf.writeVarInt(e.priority());
            writeStrings(buf, e.sources());
            buf.writeUtf(e.note(), 128);
        }
        encodeAppearance(buf, p.appearance());
        encodeDiagnostics(buf, p.diagnostics());
    }

    public static ResolvedPhenotype decode(FriendlyByteBuf buf) {
        if (buf == null) {
            throw new DecoderException("phenotype payload buffer is null");
        }
        try {
            return decodePayload(buf);
        } catch (DecoderException decoderException) {
            throw decoderException;
        } catch (RuntimeException malformed) {
            // Truncated or structurally invalid payloads are rejected uniformly at the protocol boundary.
            throw new DecoderException("malformed phenotype payload: " + malformed.getClass().getSimpleName(), malformed);
        }
    }

    private static ResolvedPhenotype decodePayload(FriendlyByteBuf buf) {
        int schema = buf.readVarInt();
        long resolutionId = buf.readVarLong();
        String fingerprint = buf.readUtf(256);
        int expressionVersion = buf.readVarInt();
        String species = buf.readUtf(128);
        String stage = buf.readUtf(32);
        float growthFactor = buf.readFloat();
        String combinationId = buf.readUtf(64);
        Set<String> active = new LinkedHashSet<>(readStrings(buf));
        List<String> suppressed = readStrings(buf);
        int attrCount = readCount(buf, MAX_ATTRIBUTES, "attributes");
        List<ResolvedAttributeEffect> attributes = new ArrayList<>(attrCount);
        for (int i = 0; i < attrCount; i++) {
            attributes.add(new ResolvedAttributeEffect(buf.readUtf(64), buf.readUtf(32), buf.readFloat(),
                    buf.readVarInt(), readStrings(buf), buf.readUtf(128)));
        }
        int mobCount = readCount(buf, MAX_MOB_EFFECTS, "mob_effects");
        List<ResolvedMobEffect> mobEffects = new ArrayList<>(mobCount);
        for (int i = 0; i < mobCount; i++) {
            mobEffects.add(new ResolvedMobEffect(buf.readUtf(64), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), readStrings(buf)));
        }
        int abilityCount = readCount(buf, MAX_ABILITIES, "abilities");
        List<ResolvedAbility> abilities = new ArrayList<>(abilityCount);
        for (int i = 0; i < abilityCount; i++) {
            abilities.add(new ResolvedAbility(buf.readUtf(128), buf.readBoolean(), buf.readBoolean(),
                    buf.readUtf(128), buf.readUtf(160), readStrings(buf), buf.readUtf(128)));
        }
        List<String> abilityIds = readStrings(buf);
        float rate = buf.readFloat();
        float nutrient = buf.readFloat();
        float energy = buf.readFloat();
        int prodCount = readCount(buf, MAX_PRODUCTION, "production_capabilities");
        List<ProductionCapability> production = new ArrayList<>(prodCount);
        for (int i = 0; i < prodCount; i++) {
            production.add(new ProductionCapability(buf.readUtf(128), buf.readUtf(128), buf.readUtf(128),
                    buf.readUtf(160), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(128)));
        }
        int envCount = readCount(buf, MAX_ENVIRONMENT, "environment_needs");
        List<EnvironmentRequirement> environment = new ArrayList<>(envCount);
        for (int i = 0; i < envCount; i++) {
            environment.add(new EnvironmentRequirement(buf.readUtf(128), buf.readEnum(EnvironmentRequirement.Kind.class),
                    buf.readFloat(), buf.readFloat()));
        }
        int proteinCount = readCount(buf, MAX_PROTEINS, "proteins");
        List<ProteinAmount> proteins = new ArrayList<>(proteinCount);
        for (int i = 0; i < proteinCount; i++) {
            proteins.add(new ProteinAmount(buf.readUtf(128), buf.readFloat()));
        }
        int customCount = readCount(buf, MAX_CUSTOM_EFFECTS, "custom_effects");
        List<ResolvedEffect> custom = new ArrayList<>(customCount);
        for (int i = 0; i < customCount; i++) {
            custom.add(new ResolvedEffect(buf.readUtf(128), buf.readUtf(128), buf.readFloat(),
                    buf.readEnum(EffectCombineRule.class), buf.readVarInt(), readStrings(buf), buf.readUtf(128)));
        }
        ResolvedAppearance appearance = decodeAppearance(buf);
        List<PhenotypeDiagnostic> diagnostics = decodeDiagnostics(buf);
        return new ResolvedPhenotype(schema, resolutionId, fingerprint, expressionVersion, species, stage,
                growthFactor, combinationId, active, suppressed, attributes, mobEffects, abilities, abilityIds,
                new MetabolismProfile(rate, nutrient, energy), production, environment, proteins, appearance,
                custom, diagnostics);
    }

    private static void encodeAppearance(FriendlyByteBuf buf, ResolvedAppearance a) {
        buf.writeVarInt(a.schemaVersion());
        buf.writeUtf(a.speciesId(), 128);
        buf.writeUtf(a.adapterId(), 128);
        buf.writeVarInt(a.adapterVersion());
        writeStrings(buf, a.expressedTraits());
        writeStrings(buf, a.suppressedTraits());
        writeStrings(buf, new ArrayList<>(a.capabilities()));
        writeStrings(buf, new ArrayList<>(a.flags()));
        buf.writeVarInt(a.layers().size());
        for (ResolvedAppearanceLayer layer : a.layers()) {
            buf.writeUtf(layer.layerId(), 128);
            buf.writeUtf(layer.capability(), 64);
            buf.writeUtf(layer.partKey(), 64);
            buf.writeUtf(layer.renderType(), 32);
            buf.writeUtf(layer.textureKey(), 192);
            buf.writeVarInt(layer.priority());
            buf.writeInt(layer.tintArgb());
            buf.writeBoolean(layer.emissive());
            buf.writeBoolean(layer.translucent());
            writeStrings(buf, layer.sourceTraits());
        }
        buf.writeInt(a.primaryColor());
        buf.writeInt(a.accentColor());
        buf.writeInt(a.glowColor());
        buf.writeFloat(a.bodyScale());
        buf.writeFloat(a.scaleX());
        buf.writeFloat(a.scaleY());
        buf.writeFloat(a.scaleZ());
        encodeDiagnostics(buf, a.diagnostics());
    }

    private static ResolvedAppearance decodeAppearance(FriendlyByteBuf buf) {
        int schema = buf.readVarInt();
        String species = buf.readUtf(128);
        String adapter = buf.readUtf(128);
        int adapterVersion = buf.readVarInt();
        List<String> expressed = readStrings(buf);
        List<String> suppressed = readStrings(buf);
        Set<String> capabilities = new LinkedHashSet<>(readStrings(buf));
        Set<String> flags = new LinkedHashSet<>(readStrings(buf));
        int layerCount = readCount(buf, MAX_APPEARANCE_LAYERS, "appearance_layers");
        List<ResolvedAppearanceLayer> layers = new ArrayList<>(layerCount);
        for (int i = 0; i < layerCount; i++) {
            layers.add(new ResolvedAppearanceLayer(buf.readUtf(128), buf.readUtf(64), buf.readUtf(64),
                    buf.readUtf(32), buf.readUtf(192), buf.readVarInt(), buf.readInt(), buf.readBoolean(),
                    buf.readBoolean(), readStrings(buf)));
        }
        int primary = buf.readInt();
        int accent = buf.readInt();
        int glow = buf.readInt();
        float bodyScale = buf.readFloat();
        float sx = buf.readFloat();
        float sy = buf.readFloat();
        float sz = buf.readFloat();
        List<PhenotypeDiagnostic> diagnostics = decodeDiagnostics(buf);
        return new ResolvedAppearance(schema, species, adapter, adapterVersion, expressed, suppressed,
                capabilities, flags, layers, primary, accent, glow, bodyScale, sx, sy, sz, diagnostics);
    }

    private static void encodeDiagnostics(FriendlyByteBuf buf, List<PhenotypeDiagnostic> diagnostics) {
        buf.writeVarInt(diagnostics.size());
        for (PhenotypeDiagnostic d : diagnostics) {
            buf.writeUtf(d.code(), 96);
            buf.writeUtf(d.subject(), 160);
            buf.writeUtf(d.message(), 320);
            buf.writeUtf(d.source(), 160);
        }
    }

    private static List<PhenotypeDiagnostic> decodeDiagnostics(FriendlyByteBuf buf) {
        int n = readCount(buf, MAX_DIAGNOSTICS, "diagnostics");
        List<PhenotypeDiagnostic> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(new PhenotypeDiagnostic(buf.readUtf(96), buf.readUtf(160), buf.readUtf(320), buf.readUtf(160)));
        }
        return out;
    }

    private static int readCount(FriendlyByteBuf buf, int max, String field) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) {
            throw new DecoderException("phenotype payload " + field + " count out of bounds: " + n
                    + " (max " + max + ")");
        }
        return n;
    }

    private static void writeStrings(FriendlyByteBuf buf, List<String> values) {
        buf.writeVarInt(values.size());
        for (String value : values) {
            buf.writeUtf(value == null ? "" : value, 256);
        }
    }

    private static List<String> readStrings(FriendlyByteBuf buf) {
        int n = readCount(buf, MAX_STRINGS, "strings");
        List<String> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(buf.readUtf(256));
        }
        return out;
    }
}
