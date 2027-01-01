#!/usr/bin/env python3
"""GeneCore v1.0 P1 data-foundation static check (no Minecraft launch).

Verifies the 27 new genes, 27 internal proteins, 6 industrial enzymes, 17 special organs,
bio_mass/bio_fiber, 4 original-species samples, 4 spawn-egg placeholders, tags, language keys,
textures/models, creative-tab wiring and item-count constants against the source tree.
"""
import json
import re
import sys
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
JAVA = ROOT / "src/main/java/com/genecore"
RES = ROOT / "src/main/resources"
ASSETS = RES / "assets/genecore"
DATA = RES / "data/genecore"

errors = []
warnings = []
checks = 0


def check(ok, msg):
    global checks
    checks += 1
    if not ok:
        errors.append(msg)


def warn(ok, msg):
    if not ok:
        warnings.append(msg)


def read(path):
    return path.read_text(encoding="utf-8")


NEW_GENES = [
    "miniature", "hollow_bones", "climbing_claws", "aquatic_adaptation", "translucent_skin",
    "ruminant_stomach", "rapid_maturation", "prolific_breeder", "nocturnal_vision",
    "heat_tolerance", "toxin_filter", "pheromone_call", "magnetic_sense", "adrenal_gland",
    "emergency_molt",
    "silk_spinneret", "biomass_hyperplasia", "acid_gland", "bone_mineralization",
    "sulfur_gland", "mineral_bioaccumulation",
    "sonar_sac", "electric_organ", "vocal_sac", "tail_club", "impact_cushion", "venom_fang",
]
NEW_MUTATION_GENES = {"miniature", "aquatic_adaptation", "rapid_maturation", "toxin_filter", "electric_organ"}
NEW_VISIBLE_ORGANS = {
    "claw_ridge": ("limbs", "claw_ridge"),
    "fin_membrane": ("limbs", "fin_membrane"),
    "night_eye": ("head", "night_eye"),
    "magnetite_organ": ("head", "magnetite_organ"),
    "silk_gland": ("abdomen", "silk_gland"),
    "electric_organ": ("chest", "electric_organ"),
    "vocal_sac": ("neck", "vocal_sac"),
    "tail_club": ("tail", "tail_club"),
    "venom_fang": ("head", "venom_fang"),
}
NEW_DATA_ORGANS = {
    "ruminant_stomach": ("abdomen", ""),
    "brood_gland": ("abdomen", ""),
    "heat_exchanger": ("chest", ""),
    "detox_liver": ("abdomen", ""),
    "pheromone_gland": ("neck", ""),
    "acid_gland": ("abdomen", ""),
    "adrenal_gland": ("abdomen", ""),
    "sonar_sac": ("head", ""),
}
NEW_PRODUCTION = {
    "silk_spinneret": ("biofiber_spinning", "silk_fibroin", "genecore:bio_fiber", 1, 500, 2),
    "biomass_hyperplasia": ("biomass_growth", "biomass_amplifier", "genecore:bio_mass", 2, 400, 2),
    "acid_gland": ("bile_acid_secretion", "bile_acid_synthase", "minecraft:fermented_spider_eye", 1, 600, 2),
    "bone_mineralization": ("bone_deposition", "osteocalcin_analog", "minecraft:bone", 2, 500, 2),
    "sulfur_gland": ("sulfur_secretion", "sulfotransferase", "minecraft:gunpowder", 1, 600, 2),
    "mineral_bioaccumulation": ("iron_bioaccumulation", "ferritin_binding_protein", "minecraft:iron_nugget", 2, 1000, 2),
}
NEW_INDUSTRIAL = {
    "silk_fibroin": ("silk_spinneret", "genecore:bio_fiber"),
    "biomass_amplifier": ("biomass_hyperplasia", "genecore:bio_mass"),
    "bile_acid_synthase": ("acid_gland", "minecraft:fermented_spider_eye"),
    "osteocalcin_analog": ("bone_mineralization", "minecraft:bone"),
    "sulfotransferase": ("sulfur_gland", "minecraft:gunpowder"),
    "ferritin_binding_protein": ("mineral_bioaccumulation", "minecraft:iron_nugget"),
}
NEW_ITEMS = [
    "bio_mass", "bio_fiber",
    "frosthorn_ram_sample", "emberback_boar_sample", "crystalback_borer_sample", "lumen_weaver_sample",
    "frosthorn_ram_spawn_egg", "emberback_boar_spawn_egg", "crystalback_borer_spawn_egg", "lumen_weaver_spawn_egg",
]
NEW_SAMPLES = {
    "frosthorn_ram_sample": "SPECIES_FROSTHORN_RAM",
    "emberback_boar_sample": "SPECIES_EMBERBACK_BOAR",
    "crystalback_borer_sample": "SPECIES_CRYSTALBACK_BORER",
    "lumen_weaver_sample": "SPECIES_LUMEN_WEAVER",
}
NEW_SPECIES = ["frosthorn_ram", "emberback_boar", "crystalback_borer", "lumen_weaver"]

# ---------------------------------------------------------------- genes
catalog_src = read(JAVA / "genecore/GeneCatalog.java")
ids_src = read(JAVA / "foundation/gene/GeneIds.java")
constants = dict(re.findall(r'public static final String\s+(\w+)\s*=\s*"([^"]+)"\s*;', catalog_src))
for m in re.finditer(r'public static final String\s+(\w+)\s*=\s*"([^"]+)"\s*;', ids_src):
    constants.setdefault(m.group(1), m.group(2))

for sid in NEW_SPECIES:
    full = "genecore:" + sid
    check(full in constants.values(), f"species id missing from GeneCatalog constants: {full}")
    check(f'"{sid}"' in ids_src or f'"{full}"' in ids_src, f"species constant missing in GeneIds: {sid}")
check(len(re.findall(r'SPECIES_(FROSTHORN_RAM|EMBERBACK_BOAR|CRYSTALBACK_BORER|LUMEN_WEAVER)', catalog_src)) >= 4,
      "original species constants exist in GeneCatalog")
all_species_block = re.search(r'ALL_SPECIES\s*=\s*List\.of\((.*?)\);', catalog_src, re.S)
check(all_species_block is not None and len(re.findall(r'SPECIES_', all_species_block.group(1))) == 9,
      "ALL_SPECIES lists 9 species")
check("SUPPORTED_SPECIES" in catalog_src and "List.of(\n            SPECIES_CHICKEN, SPECIES_COW, SPECIES_SHEEP, SPECIES_HORSE, SPECIES_VILLAGER)" in catalog_src,
      "vanilla SUPPORTED_SPECIES stays at five hosts for existing runtime paths")

boot_start = catalog_src.index("bootstrapped = true;")
boot = catalog_src[boot_start:]
starts = [m.start() for m in re.finditer(r'register\(new Gene\(', boot)]
blocks = []
for i, start in enumerate(starts):
    end = starts[i + 1] if i + 1 < len(starts) else len(boot)
    blocks.append(boot[start:end])

check(len(blocks) == 48, f"expected 48 gene registration blocks, found {len(blocks)}")
gene_info = {}
sequences = {}
for block in blocks:
    m = re.match(r'register\(new Gene\((\w+),\s*(\w+),\s*GeneType\.(\w+),\s*(true|false),\s*([\d.]+)f,', block)
    check(m is not None, f"unparseable gene block: {block[:60]!r}")
    if not m:
        continue
    const, source_const, gtype, dominant, exp = m.groups()
    gid = constants.get(const)
    check(gid is not None, f"gene constant has no string value: {const}")
    if gid is None:
        continue
    check(gid not in gene_info, f"duplicate gene registration: {gid}")
    tail = re.search(r'0x[0-9A-Fa-f]+,\s*(true|false),\s*"([ACGT]+)"\)', block)
    check(tail is not None, f"gene missing sequence/mutation flags: {gid}")
    if not tail:
        continue
    mutation, seq = tail.group(1) == "true", tail.group(2)
    if gid in NEW_GENES:
        check(len(seq) == 24, f"new gene must use a 24bp sequence ({len(seq)}): {gid}")
    check(len(seq) >= 24 and set(seq) <= set("ACGT"), f"invalid ACGT sequence for {gid}: {seq}")
    check(seq not in sequences, f"duplicate sequence {seq} shared by {sequences.get(seq)} and {gid}")
    sequences[seq] = gid
    # organ metadata
    organs = []
    for om in re.finditer(r'\.organ\(\s*(?:"([^"]+)"|([A-Z0-9_]+))\s*,\s*"([^"]+)"\s*,\s*"([^"]*)"\s*\)', block):
        literal, ident, slot, appearance = om.groups()
        oid = literal if literal is not None else constants.get(ident)
        check(bool(oid), f"unresolved organ constant in {gid}: {ident}")
        if oid:
            organs.append((oid, slot, appearance))
    # production metadata
    prods = []
    for pm in re.finditer(
            r'\.production\("([^"]+)",\s*"([^"]+)",\s*"([^"]+)",\s*(\d+),\s*(\d+),\s*(\d+),\s*"([^"]+)"\)', block):
        cap, protein, out, count, cycle, nutrient, env = pm.groups()
        prods.append((cap, protein, out, int(count), int(cycle), int(nutrient), env))
    gene_info[gid] = {
        "const": const, "source": constants.get(source_const, source_const), "type": gtype,
        "dominant": dominant == "true", "mutation": mutation, "seq": seq,
        "organs": organs, "production": prods, "block": block,
    }

for gid in NEW_GENES:
    check(gid in gene_info, f"new gene not registered: {gid}")
    if gid in gene_info:
        check(gene_info[gid]["dominant"], f"new gene should be dominant in P1 planning data: {gid}")
        check(gene_info[gid]["type"] != "MUTATION" or gid in NEW_MUTATION_GENES,
              f"unexpected MUTATION type for non-mutation gene: {gid}")
mut_new = {g for g in NEW_GENES if gene_info.get(g, {}).get("mutation")}
check(mut_new == NEW_MUTATION_GENES, f"new mutation genes mismatch: {sorted(mut_new)}")
check(len(gene_info) == 48, f"registered gene IDs unique count {len(gene_info)} != 48")

# all 17 new organs exist with expected slot/appearance and exactly one owner gene
all_organs = {}
for gid, info in gene_info.items():
    for oid, slot, appearance in info["organs"]:
        all_organs.setdefault(oid, []).append((gid, slot, appearance))
for oid, (slot, appearance) in {**NEW_VISIBLE_ORGANS, **NEW_DATA_ORGANS}.items():
    check(oid in all_organs, f"new organ missing: {oid}")
    if oid in all_organs:
        check(len(all_organs[oid]) == 1, f"organ owned by multiple genes: {oid} -> {all_organs[oid]}")
        check(all_organs[oid][0][1] == slot, f"organ slot mismatch {oid}: {all_organs[oid][0][1]} != {slot}")
        check(all_organs[oid][0][2] == appearance,
              f"organ appearance mismatch {oid}: {all_organs[oid][0][2]!r} != {appearance!r}")
check(len(all_organs) == 28, f"expected 28 special organs projected from genes, found {len(all_organs)}")
check(len(all_organs) + 6 == 34, "expected 34 total organs (6 base + 28 special)")
visible_new = [o for o, (slot, app) in {**NEW_VISIBLE_ORGANS, **NEW_DATA_ORGANS}.items() if app]
check(len(visible_new) == 9, f"expected 9 visible new organs, found {len(visible_new)}")
check(len(NEW_DATA_ORGANS) == 8, "expected 8 data-only new organs")

prod_total = 0
for gid, info in gene_info.items():
    prod_total += len(info["production"])
    if gid in NEW_PRODUCTION:
        check(len(info["production"]) == 1, f"new production gene should declare exactly one line: {gid}")
        if info["production"]:
            check(info["production"][0] == NEW_PRODUCTION[gid] + ("any",),
                  f"production metadata mismatch {gid}: {info['production'][0]} != {NEW_PRODUCTION[gid] + ('any',)}")
    elif info["production"]:
        check(len(info["production"]) == 1, f"legacy production gene has >1 line: {gid}")
check(prod_total == 12, f"expected 12 production capabilities across genes, found {prod_total}")
for gid in NEW_PRODUCTION:
    check(gid in gene_info and len(gene_info[gid]["production"]) == 1, f"missing production line for {gid}")

# ---------------------------------------------------------------- proteins
prot_src = read(JAVA / "foundation/biology/BuiltinProteins.java")
internal = {}
for m in re.finditer(
        r'ProteinDefinition\.internal\(\s*"([^"]+)"\s*,\s*GeneIds\.(\w+)\s*,\s*"([^"]*)"\s*,\s*"([^"]*)"\s*\)',
        prot_src, re.S):
    pid, gene_const, organ_role, ability = m.groups()
    gid = constants.get(gene_const, gene_const)
    check(pid not in internal, f"duplicate internal protein: {pid}")
    internal[pid] = (gid, organ_role, ability)
check(len(internal) == 48, f"expected 48 internal proteins, found {len(internal)}")
internal_by_gene = {}
for pid, (gid, organ_role, ability) in internal.items():
    check(gid in gene_info, f"internal protein {pid} references unknown gene {gid}")
    check(gid not in internal_by_gene, f"gene {gid} has multiple internal proteins: {pid} and {internal_by_gene.get(gid)}")
    internal_by_gene[gid] = (pid, organ_role, ability)
for gid, info in gene_info.items():
    check(gid in internal_by_gene, f"missing internal protein for gene {gid}")
    if gid not in internal_by_gene:
        continue
    pid, organ_role, _ = internal_by_gene[gid]
    if gid in NEW_GENES:
        check(pid == gid + "_protein", f"new internal protein must be {gid}_protein, found {pid}")
    expected_organ = info["organs"][0][0] if info["organs"] else ""
    check(organ_role == expected_organ,
          f"internal protein {pid} organRole {organ_role!r} != gene first organ {expected_organ!r}")

industrial = {}
for m in re.finditer(
        r'ProteinDefinition\.industrial\(\s*"([^"]+)"\s*,\s*GeneIds\.(\w+)\s*,\s*"([^"]+)"\s*\)',
        prot_src, re.S):
    pid, gene_const, item = m.groups()
    gid = constants.get(gene_const, gene_const)
    check(pid not in industrial, f"duplicate industrial protein: {pid}")
    industrial[pid] = (gid, item)
check(len(industrial) == 12, f"expected 12 industrial proteins, found {len(industrial)}")
for pid, (gid, item) in NEW_INDUSTRIAL.items():
    check(pid in industrial, f"missing new industrial protein: {pid}")
    if pid in industrial:
        check(industrial[pid] == (gid, item), f"industrial protein mismatch {pid}: {industrial[pid]}")
for pid, (gid, item) in industrial.items():
    info = gene_info.get(gid)
    check(info is not None, f"industrial protein {pid} references unknown gene {gid}")
    if info is not None:
        check(any(p[1] == pid and p[2] == item for p in info["production"]),
              f"industrial protein {pid} does not match any production line of {gid}")

# ---------------------------------------------------------------- items / tags / integration
items_src = read(JAVA / "registry/ModItems.java")
tab_src = read(JAVA / "registry/ModCreativeTab.java")
item_ids = set(re.findall(r'ITEMS\.register(?:SimpleItem)?\(\s*"([^"]+)"', items_src))
for iid in NEW_ITEMS:
    check(iid in item_ids, f"new item not registered in ModItems: {iid}")
    check(f"ModItems.{iid.upper()}.get()" in tab_src, f"new item missing from ModCreativeTab: {iid}")
for sample, species_const in NEW_SAMPLES.items():
    pat = rf'ITEMS\.register\(\s*"{sample}"\s*,\s*\(\)\s*->\s*new SampleItem\(new Item\.Properties\(\),\s*GeneCatalog\.{species_const}\)\s*\)'
    check(re.search(pat, items_src, re.S) is not None, f"sample item {sample} must bind to {species_const}")
    check(f"case GeneCatalog.{species_const} -> {sample.upper()}.get();" in items_src,
          f"sampleForSpecies missing case for {species_const}")
for iid in [n for n in NEW_ITEMS if n.endswith("_spawn_egg")]:
    pat = rf'DeferredItem<Item>\s+{iid.upper()}\s*=\s*ITEMS\.registerSimpleItem\(\s*"{iid}"\s*\)'
    check(re.search(pat, items_src) is not None, f"spawn egg placeholder must be a plain DeferredItem<Item>: {iid}")
check("SpawnEggItem" not in items_src, "P1 keeps spawn-egg placeholders as plain items until P2 entities exist")
check("genecore:bio_mass" in read(DATA / "tags/item/bio_fuel.json"), "bio_fuel tag must include genecore:bio_mass")
scan = json.loads(read(DATA / "tags/item/scan_targets.json"))
for sample in NEW_SAMPLES:
    check(f"genecore:{sample}" in scan.get("values", []), f"scan_targets missing genecore:{sample}")
check("genecore:dna_sample_tube" in scan.get("values", []), "scan_targets must keep unified dna_sample_tube")
integ = read(JAVA / "integration/IntegrationService.java")
check("EXPECTED_MOD_ITEMS = 98" in integ, "IntegrationService EXPECTED_MOD_ITEMS should be 98")
check('"115"' in integ, "IntegrationService expected total item count should be 115")

# ---------------------------------------------------------------- language
zh = json.loads(read(ASSETS / "lang/zh_cn.json"))
en = json.loads(read(ASSETS / "lang/en_us.json"))
check(len(zh) == 1357 and len(en) == 1357, f"lang key counts zh={len(zh)} en={len(en)}, expected 1357")
check(set(zh) == set(en), "zh_cn and en_us key sets differ")
for gid in NEW_GENES:
    for suffix in ("", ".desc"):
        key = f"gene.genecore.{gid}{suffix}"
        check(key in zh and key in en and bool(zh.get(key, "").strip()) and bool(en.get(key, "").strip()),
              f"missing gene translation: {key}")
for sid in NEW_SPECIES:
    check(f"species.genecore.{sid}" in zh and f"species.genecore.{sid}" in en, f"missing species translation: {sid}")
for iid in NEW_ITEMS:
    check(f"item.genecore.{iid}" in zh and f"item.genecore.{iid}" in en, f"missing item translation: {iid}")
for oid in {**NEW_VISIBLE_ORGANS, **NEW_DATA_ORGANS}:
    check(f"organ.genecore.{oid}" in zh and f"organ.genecore.{oid}" in en, f"missing organ translation: {oid}")
for pid in [g + "_protein" for g in NEW_GENES] + list(NEW_INDUSTRIAL):
    for suffix in ("", ".desc"):
        key = f"protein.genecore.{pid}{suffix}"
        check(key in zh and key in en and bool(zh.get(key, "").strip()) and bool(en.get(key, "").strip()),
              f"missing protein translation: {key}")
check(len(list(zh.keys())) == 1357, "final lang key integrity")

# ---------------------------------------------------------------- textures / models
for iid in NEW_ITEMS:
    tex = ASSETS / "textures/item" / f"{iid}.png"
    model = ASSETS / "models/item" / f"{iid}.json"
    check(tex.exists(), f"missing texture: {iid}.png")
    check(model.exists(), f"missing item model: {iid}.json")
    if model.exists():
        try:
            data = json.loads(read(model))
            check(data.get("parent") == "minecraft:item/generated", f"model parent mismatch: {iid}")
            check(data.get("textures", {}).get("layer0") == f"genecore:item/{iid}", f"model layer0 mismatch: {iid}")
        except Exception as exc:
            check(False, f"invalid model JSON {iid}: {exc}")
    if tex.exists():
        im = Image.open(tex).convert("RGBA")
        check(im.size == (16, 16), f"texture not 16x16: {iid} {im.size}")
        colors = im.getcolors(9999) or []
        opaque = sum(c for c, rgba in colors if rgba[3] > 0)
        check(len(colors) >= 6, f"texture looks like flat placeholder ({len(colors)} colors): {iid}")
        check(opaque > 20, f"texture has too few opaque pixels: {iid}")
        check(any(rgba[3] < 255 for _, rgba in colors), f"texture has no transparent pixels: {iid}")

# ---------------------------------------------------------------- report
print(f"P1_DATA_FOUNDATION_CHECK checks={checks} errors={len(errors)} warnings={len(warnings)}")
print(f"genes={len(gene_info)} internal_proteins={len(internal)} industrial_proteins={len(industrial)} "
      f"special_organs={len(all_organs)} total_organs={len(all_organs) + 6} production_capabilities={prod_total}")
print("new_items=" + ",".join(NEW_ITEMS))
print("lang_keys=" + str(len(zh)) + "/" + str(len(en)))
if errors:
    print("ERRORS:")
    for e in errors:
        print("  - " + e)
if warnings:
    print("WARNINGS:")
    for w in warnings:
        print("  - " + w)
sys.exit(1 if errors else 0)
