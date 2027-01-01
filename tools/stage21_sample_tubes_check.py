"""Static checks for Stage 21 sample tubes (no Minecraft launch)."""
import json
import re
import sys
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "src/main/resources"
JAVA = ROOT / "src/main/java/com/genecore"
DIST = ROOT / "dist/stage21_sample_tubes"
NAMES = ["dna_sample_tube", "rna_sample_tube", "protein_sample_tube"]

errors = []
warnings = []
checks = 0
details = {}


def check(cond, msg):
    global checks
    checks += 1
    if not cond:
        errors.append(msg)


def read(path):
    return path.read_text(encoding="utf-8")


# 1 textures
alpha_ref = None
palettes = {}
for name in NAMES:
    p = RES / "assets/genecore/textures/item" / f"{name}.png"
    check(p.is_file(), f"missing texture {name}.png")
    if not p.is_file():
        continue
    im = Image.open(p).convert("RGBA")
    check(im.size == (16, 16), f"{name}.png must be 16x16 project item standard, got {im.size}")
    px = list(im.getdata())
    check(all(a in (0, 255) for _, _, _, a in px), f"{name}.png has semi-transparent/anti-aliased pixels")
    check(px[0][3] == 0 and px[-1][3] == 0, f"{name}.png corners not transparent")
    opaque = [(r, g, b) for r, g, b, a in px if a == 255]
    check(80 <= len(opaque) <= 190, f"{name}.png opaque count out of range: {len(opaque)}")
    white = sum(1 for r, g, b in opaque if r >= 250 and g >= 250 and b >= 250)
    check(white >= 3, f"{name}.png missing white biological motif (white={white})")
    colors = set(opaque)
    check(len(colors) >= 8, f"{name}.png needs >=8 shades, got {len(colors)}")
    mask = [(a == 255) for _, _, _, a in px]
    if alpha_ref is None:
        alpha_ref = mask
    else:
        check(mask == alpha_ref, f"{name}.png silhouette/alpha mask differs from DNA tube")
    palettes[name] = colors
    details[name] = {"size": list(im.size), "opaque_pixels": len(opaque), "white_motif_pixels": white,
                     "unique_colors": len(colors)}
check(palettes.get("dna_sample_tube") != palettes.get("rna_sample_tube")
      and palettes.get("dna_sample_tube") != palettes.get("protein_sample_tube")
      and palettes.get("rna_sample_tube") != palettes.get("protein_sample_tube"),
      "tube palettes are not distinct")

# 2 models
for name in NAMES:
    mp = RES / "assets/genecore/models/item" / f"{name}.json"
    check(mp.is_file(), f"missing model {name}.json")
    if mp.is_file():
        m = json.loads(read(mp))
        check(m.get("parent") == "minecraft:item/generated", f"{name} model parent")
        check(m.get("textures", {}).get("layer0") == f"genecore:item/{name}", f"{name} model layer0")

# 3 static tags (only item-type level)
tag_file = RES / "data/genecore/tags/item/sample_tubes.json"
check(tag_file.is_file(), "missing sample_tubes item tag")
if tag_file.is_file():
    values = json.loads(read(tag_file)).get("values", [])
    check(sorted(values) == sorted(f"genecore:{n}" for n in NAMES), "sample_tubes tag values")
for kind, name in [("dna", "dna_sample_tube"), ("rna", "rna_sample_tube"), ("protein", "protein_sample_tube")]:
    tp = RES / f"data/genecore/tags/item/{kind}_sample_tubes.json"
    check(tp.is_file(), f"missing {kind}_sample_tubes tag")
    if tp.is_file():
        check(json.loads(read(tp)).get("values") == [f"genecore:{name}"], f"{kind}_sample_tubes value")
tag_dir = RES / "data/genecore/tags/item"
for gene in ["crystal", "glow", "photosynthesis", "cow_milk"]:
    check(not (tag_dir / f"{gene}.json").exists(), f"dynamic gene classification leaked into static tag {gene}.json")

# 4 language
en = json.loads(read(RES / "assets/genecore/lang/en_us.json"))
zh = json.loads(read(RES / "assets/genecore/lang/zh_cn.json"))
check(set(en) == set(zh), "EN/ZH lang key sets differ")
check(len(en) == 1244 and len(zh) == 1244, f"expected 1244 lang keys, got {len(en)}/{len(zh)}")
for name in NAMES:
    for suffix in ["", ".empty"]:
        key = f"item.genecore.{name}{suffix}"
        check(key in en and key in zh, f"missing lang key {key}")
for key in [
    "tooltip.genecore.sample_tube.genetic_info", "tooltip.genecore.sample_tube.transcription_info",
    "tooltip.genecore.sample_tube.protein_info", "tooltip.genecore.sample_tube.empty_dna",
    "tooltip.genecore.sample_tube.empty_rna", "tooltip.genecore.sample_tube.empty_protein",
    "tooltip.genecore.sample_tube.schema", "tooltip.genecore.sample_tube.contains_genes",
    "tooltip.genecore.sample_tube.more_genes", "tooltip.genecore.sample_tube.tags",
    "tooltip.genecore.sample_tube.rna_type", "tooltip.genecore.sample_tube.source_gene",
    "tooltip.genecore.sample_tube.target_protein", "tooltip.genecore.sample_tube.rna_inactive",
    "tooltip.genecore.sample_tube.protein_id", "tooltip.genecore.sample_tube.protein_name",
    "tooltip.genecore.sample_tube.function_role", "tooltip.genecore.sample_tube.function_ability",
    "tooltip.genecore.sample_tube.function_industrial", "tooltip.genecore.sample_tube.unknown_protein",
    "tooltip.genecore.sample_tube.unknown_gene",
]:
    check(key in en and key in zh, f"missing tooltip lang key {key}")
check(zh.get("item.genecore.dna_sample_tube") == "DNA 采样管", "ZH DNA tube name")
check(zh.get("item.genecore.rna_sample_tube") == "RNA 采样管", "ZH RNA tube name")
check(zh.get("item.genecore.protein_sample_tube") == "蛋白质采样管", "ZH protein tube name")
check(zh.get("item.genecore.dna_sample_tube.empty") == "空的 DNA 采样管", "ZH empty DNA tube name")

# 5 Java integration
items_src = read(JAVA / "registry/ModItems.java")
for name in NAMES:
    check(f'register("{name}"' in items_src, f"ModItems missing {name} registration")
check(items_src.count("new SampleTubeItem(") == 3, "three sample tube items must share SampleTubeItem")
check(len(re.findall(r'register\("[a-z0-9_]*_sample_tube"', items_src)) == 3,
      "exactly three sample tube item ids (no per-gene tube items)")
components = read(JAVA / "registry/ModDataComponents.java")
for comp in ["dna_data", "rna_data", "protein_data"]:
    check(f'registerComponentType("{comp}"' in components, f"missing component {comp}")
check('registerComponentType("rna_data",\n                    b -> b.persistent(RnaData.CODEC)'
      in components.replace("\r", ""), "rna_data must use RnaData.CODEC")
check('registerComponentType("dna_data"' in components or 'DATA_COMPONENTS.register("dna_data"' in components,
      "dna_data component registration")
item_src = read(JAVA / "items/SampleTubeItem.java")
check("gene.nameKey()" in item_src, "tooltip gene names must come through translation keys")
for forbidden in ["crystal", "hyper_metabolism", "cow_milk", "photosynthesis"]:
    check(forbidden not in item_src, f"SampleTubeItem hard-codes gene name/id {forbidden}")
stacks = read(JAVA / "items/SampleTubeStacks.java")
for method in ["isDnaTube", "isRnaTube", "isProteinTube", "dnaData", "rnaData", "proteinData",
               "dynamicTags", "hasDynamicTag", "dnaTube", "rnaTube", "proteinTube"]:
    check(method in stacks, f"SampleTubeStacks missing {method}")
for file in ["foundation/biology/SampleTubeKind.java", "foundation/biology/SampleTubeContent.java",
             "items/SampleTubeItem.java", "items/SampleTubeStacks.java"]:
    check((JAVA / file).is_file(), f"missing source {file}")
content_src = read(JAVA / "foundation/biology/SampleTubeContent.java")
check("DnaTags.tagsOf(data)" in content_src and "BiologicalTags.tagsForRna(type)" in content_src
      and "BiologicalTags.tagsForProtein(definition)" in content_src,
      "SampleTubeContent must reuse unified DNA/RNA/protein classification")
content_kind = read(JAVA / "foundation/biology/SampleTubeKind.java")
for kind in ["DNA", "RNA", "PROTEIN"]:
    check(kind in content_kind, f"SampleTubeKind missing {kind}")

# 6 test logs (evidence only; checks are still static)
logs = {}
for name, path in [
    ("sample_tube_test", ROOT / "build_stage21_sample_tube_logic_test.log"),
    ("stage21_central_dogma_test", ROOT / "build_stage21_logic_test.log"),
    ("regression", ROOT / "build_stage21_sample_tube_regression.log"),
    ("full_logic_suite", ROOT / "build_stage21_sample_tube_full_tests.log"),
    ("compile", ROOT / "build_stage21_sample_tube_compile.log"),
]:
    if path.is_file():
        txt = path.read_text(encoding="utf-8", errors="replace")
        logs[name] = {"exists": True, "build_successful": "BUILD SUCCESSFUL" in txt}
    else:
        logs[name] = {"exists": False, "build_successful": False}
        warnings.append(f"log not found yet: {path.name}")

result = {
    "stage": "21-sample-tubes",
    "checks": checks,
    "errors": errors,
    "warnings": warnings,
    "textures": details,
    "lang_keys": {"en_us": len(en), "zh_cn": len(zh)},
    "logs": logs,
    "status": "ok" if not errors else "failed",
}
DIST.mkdir(parents=True, exist_ok=True)
(DIST / "static_check.json").write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(json.dumps(result, ensure_ascii=False, indent=2))
sys.exit(1 if errors else 0)
