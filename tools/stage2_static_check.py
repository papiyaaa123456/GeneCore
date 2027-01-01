#!/usr/bin/env python3
"""Static checks for the Stage-2 mutant mob models, textures and registrations.

Checks performed:
  1. Addon model UV footprints stay inside their intended 16x16 / 32x16 tiles (from Java sources).
  2. Every texture referenced by the new model/renderer classes exists, is 64x32 RGBA and has
     sensible alpha (no accidental partial alpha / pure magenta error pixels).
  3. Re-validates base-skin masks against vanilla (chicken/sheep match 100%, rebuilt cow full UV).
  4. Registration checks: custom layer definitions + renderers registered; chicken/cow/sheep removed
     from the legacy overlay attach array.
  5. Gene ids used by MobAppearance exist in GeneCatalog; attachment serialization/sync present.
Outputs a JSON summary and prints a concise table.
"""
from __future__ import annotations

import argparse
import json
import os
import re
from PIL import Image

TILES = {
    "MutantChickenModel.java": {
        "texture": "crystal_chicken_parts.png",
        "tiles": {(0, 0): (16, 16), (16, 0): (16, 16), (32, 0): (16, 16),
                  (48, 0): (16, 16), (0, 16): (16, 16)},
    },
    "MutantCowModel.java": {
        "texture": "armored_cow_parts.png",
        "tiles": {(0, 0): (32, 16), (32, 0): (16, 16), (48, 0): (16, 16), (32, 16): (16, 16)},
    },
    "MutantSheepModel.java": {
        "texture": "crystal_sheep_parts.png",
        "tiles": {(0, 0): (16, 16), (16, 0): (16, 16), (32, 0): (16, 16),
                  (48, 0): (16, 16), (0, 16): (16, 16)},
    },
}
GLOW_TILES = {
    "MutantChickenModel.java": ("crystal_chicken_glow.png", (16, 16)),
    "MutantCowModel.java": ("armored_cow_glow.png", (32, 16)),
    "MutantSheepModel.java": ("crystal_sheep_glow.png", (16, 16)),
}
BOX_RE = re.compile(
    r"texOffs\(\s*(\d+)\s*,\s*(\d+)\s*\)\s*\.addBox\(\s*"
    r"(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*,\s*"
    r"(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*\)"
)
GLOW_BOX_RE = re.compile(
    r"texOffs\(\s*(\d+)\s*,\s*(\d+)\s*\)\s*\.addBox\(\s*"
    r"(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*,\s*"
    r"(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*\)"
)
ADDON_GROUP_RE = re.compile(
    r'addOrReplaceChild\("([^"]+)",\s*CubeListBuilder\.create\(\)(.*?),\s*PartPose\.',
    re.S,
)
BASE_GROUPS = {
    "head", "beak", "red_thing", "body", "right_leg", "left_leg", "right_wing", "left_wing",
    "right_hind_leg", "left_hind_leg", "right_front_leg", "left_front_leg",
}


def is_glow_group(name: str) -> bool:
    return name.endswith("_core") or "glow" in name
RL_RE = re.compile(r'GeneCore\.rl\("(textures/[^"]+)"\)')
GENE_RE = re.compile(r"profile\.isActive\(GeneCatalog\.([A-Z0-9_]+)\)")


def opaque_mask(im: Image.Image) -> set[tuple[int, int]]:
    return {(x, y) for y in range(im.height) for x in range(im.width) if im.getpixel((x, y))[3] > 0}


def mask_iou(a: set[tuple[int, int]], b: set[tuple[int, int]]) -> tuple[float, int, int, int]:
    inter = len(a & b)
    union = len(a | b)
    return (100.0 * inter / union if union else 100.0), len(a), len(b), inter


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", required=True)
    ap.add_argument("--vanilla", required=True, help="Directory with vanilla chicken/cow/sheep PNGs")
    ap.add_argument("--stage2", required=True, help="Extracted Stage2 ZIP root")
    ap.add_argument("--json-out", required=True)
    args = ap.parse_args()

    root = args.root
    models_dir = os.path.join(root, "src", "main", "java", "com", "genecore", "client", "model")
    renderers_dir = os.path.join(root, "src", "main", "java", "com", "genecore", "client", "renderer")
    client_dir = os.path.join(root, "src", "main", "java", "com", "genecore", "client")
    res_entities = os.path.join(root, "src", "main", "resources", "assets", "genecore", "textures", "entity")

    report: dict = {"uv": {}, "textures": {}, "masks": {}, "registrations": {}, "genes": {}, "errors": []}

    # ---------- 1. UV footprint checks from Java sources ----------
    for fname, cfg in TILES.items():
        src = open(os.path.join(models_dir, fname), encoding="utf-8").read()
        layer_src = src.split("public void renderToBuffer")[0]
        boxes = []
        glow_boxes = []
        bad = []
        glow_tex, (gw, gh) = GLOW_TILES[fname]
        for gm in ADDON_GROUP_RE.finditer(layer_src):
            gname, gbody = gm.group(1), gm.group(2)
            if gname in BASE_GROUPS:
                continue  # vanilla base geometry is checked separately via texture masks
            if is_glow_group(gname):
                for m in GLOW_BOX_RE.finditer(gbody):
                    u, v = int(m.group(1)), int(m.group(2))
                    x, y, z, dx, dy, dz = [float(m.group(i).rstrip("F")) for i in range(3, 9)]
                    uw, uh = 2.0 * (dx + dz), dy + dz
                    ok = (u == 0 and v == 0 and uw <= gw + 1e-4 and uh <= gh + 1e-4)
                    glow_boxes.append({"group": gname, "u": u, "v": v, "dx": dx, "dy": dy, "dz": dz,
                                       "uv_w": round(uw, 2), "uv_h": round(uh, 2), "tile": [gw, gh], "ok": ok})
                    if not ok:
                        bad.append({"group": gname, "glow": True, "u": u, "v": v, "uv_w": round(uw, 2), "uv_h": round(uh, 2)})
            else:
                for m in BOX_RE.finditer(gbody):
                    u, v = int(m.group(1)), int(m.group(2))
                    x, y, z, dx, dy, dz = [float(m.group(i).rstrip("F")) for i in range(3, 9)]
                    if (u, v) not in cfg["tiles"]:
                        bad.append({"group": gname, "u": u, "v": v, "reason": "no such tile origin"})
                        continue
                    tw, th = cfg["tiles"][(u, v)]
                    uw, uh = 2.0 * (dx + dz), dy + dz
                    ok = (uw <= tw + 1e-4) and (uh <= th + 1e-4)
                    boxes.append({"group": gname, "u": u, "v": v, "dx": dx, "dy": dy, "dz": dz,
                                  "uv_w": round(uw, 2), "uv_h": round(uh, 2), "tile": [tw, th], "ok": ok})
                    if not ok:
                        bad.append({"group": gname, "u": u, "v": v, "uv_w": round(uw, 2), "uv_h": round(uh, 2), "tile": [tw, th]})
        report["uv"][fname] = {
            "texture": cfg["texture"], "solid_boxes": len(boxes), "glow_boxes": len(glow_boxes),
            "all_ok": len(bad) == 0, "bad": bad, "max_uv": [max([b["uv_w"] for b in boxes], default=0),
                                                             max([b["uv_h"] for b in boxes], default=0)],
            "boxes": boxes, "glow_boxes": glow_boxes,
        }
        if bad:
            report["errors"].append(f"UV footprint overflow in {fname}: {bad}")

    # ---------- 2. Texture checks ----------
    referenced = set()
    for d in (models_dir, renderers_dir, client_dir):
        for fn in os.listdir(d):
            if fn.endswith(".java") and (fn.startswith("Mutant") or fn in ("CreatureTextures.java", "ClientSetup.java")):
                src = open(os.path.join(d, fn), encoding="utf-8").read()
                referenced.update(RL_RE.findall(src))
    for rel in sorted(referenced):
        p = os.path.join(root, "src", "main", "resources", "assets", "genecore", rel)
        exists = os.path.exists(p)
        info = {"path": rel, "exists": exists}
        if exists:
            im = Image.open(p).convert("RGBA")
            data = list(im.getdata())
            opaque = sum(1 for r, g, b, a in data if a == 255)
            partial = sum(1 for r, g, b, a in data if 0 < a < 255)
            magenta = sum(1 for r, g, b, a in data if a > 0 and r > 235 and g < 25 and b > 235)
            colors = len({(r, g, b, a) for r, g, b, a in data if a > 0})
            info.update({"size": list(im.size), "mode": im.mode, "opaque_px": opaque, "partial_alpha_px": partial,
                         "error_magenta_px": magenta, "unique_colors": colors})
            if im.size != (64, 32) or partial > 0 or magenta > 0:
                report["errors"].append(f"Texture check failed for {rel}: {info}")
        else:
            report["errors"].append(f"Missing referenced texture: {rel}")
        report["textures"][rel] = info

    # ---------- 3. Base-skin mask comparison with vanilla ----------
    pairs = {
        "crystal_chicken.png": "chicken.png",
        "crystal_sheep.png": "sheep.png",
        "armored_cow.png": "cow.png",
    }
    for new_name, vanilla_name in pairs.items():
        new_im = Image.open(os.path.join(res_entities, new_name)).convert("RGBA")
        van_im = Image.open(os.path.join(args.vanilla, vanilla_name)).convert("RGBA")
        nmask, vmask = opaque_mask(new_im), opaque_mask(van_im)
        iou, n, v, inter = mask_iou(nmask, vmask)
        report["masks"][new_name] = {"opaque_new": n, "opaque_vanilla": v, "intersection": inter, "iou": round(iou, 2)}
        if iou < 99.99:
            report["errors"].append(f"{new_name} opaque mask != vanilla {vanilla_name} (IoU {iou:.2f}%)")
    raw_cow_path = os.path.join(args.stage2, "assets", "genecore", "textures", "entity", "armored_cow.png")
    if os.path.exists(raw_cow_path):
        raw_mask = opaque_mask(Image.open(raw_cow_path).convert("RGBA"))
        van_mask = opaque_mask(Image.open(os.path.join(args.vanilla, "cow.png")).convert("RGBA"))
        iou, n, v, inter = mask_iou(raw_mask, van_mask)
        report["masks"]["stage2_raw_armored_cow.png"] = {
            "opaque_stage2_raw": n, "opaque_vanilla_cow": v, "intersection": inter, "iou": round(iou, 2),
            "overlap_of_stage2_pct": round(100.0 * inter / n, 2) if n else 0,
            "note": "supplied candidate only covers the 516-pixel chicken-style mask; not used directly"}

    # ---------- 4. Registration checks ----------
    csetup = open(os.path.join(client_dir, "ClientSetup.java"), encoding="utf-8").read()
    reg = {
        "layer_definitions": all(s in csetup for s in (
            "MutantChickenModel.LAYER, MutantChickenModel::createBodyLayer",
            "MutantCowModel.LAYER, MutantCowModel::createBodyLayer",
            "MutantSheepModel.LAYER, MutantSheepModel::createBodyLayer")),
        "renderers": all(s in csetup for s in (
            "EntityType.CHICKEN, MutantChickenRenderer::new",
            "EntityType.COW, MutantCowRenderer::new",
            "EntityType.SHEEP, MutantSheepRenderer::new")),
        "legacy_attach_array": None,
    }
    m = re.search(r"new EntityType<\?>\[]\{(.*?)\}\)", csetup, re.S)
    if m:
        arr = m.group(1)
        reg["legacy_attach_array"] = [t.strip() for t in re.findall(r"EntityType\.[A-Z_]+", arr)]
        reg["legacy_excludes_targets"] = not any(x in arr for x in ("EntityType.CHICKEN", "EntityType.COW", "EntityType.SHEEP"))
    else:
        reg["legacy_excludes_targets"] = False
    if not (reg["layer_definitions"] and reg["renderers"] and reg["legacy_excludes_targets"]):
        report["errors"].append(f"Registration check failed: {reg}")
    report["registrations"] = reg

    # ---------- 5. Genes & attachment sync ----------
    mob_src = open(os.path.join(root, "src", "main", "java", "com", "genecore", "genecore", "MobAppearance.java"), encoding="utf-8").read()
    cat_src = open(os.path.join(root, "src", "main", "java", "com", "genecore", "genecore", "GeneCatalog.java"), encoding="utf-8").read()
    genes = sorted(set(GENE_RE.findall(mob_src)))
    missing_genes = [g for g in genes if not re.search(rf"\b{re.escape(g)}\b", cat_src)]
    report["genes"] = {"used": genes, "missing_in_catalog": missing_genes}
    if missing_genes:
        report["errors"].append(f"MobAppearance references unknown genes: {missing_genes}")
    attach_src = open(os.path.join(root, "src", "main", "java", "com", "genecore", "registry", "ModAttachments.java"), encoding="utf-8").read()
    report["attachment"] = {
        "has_codec": ".serialize(GeneticProfile.CODEC)" in attach_src,
        "has_stream_codec_sync": ".sync(GeneticProfile.STREAM_CODEC)" in attach_src,
        "copy_on_death": ".copyOnDeath()" in attach_src,
    }
    if not all(report["attachment"].values()):
        report["errors"].append(f"Attachment persistence/sync check failed: {report['attachment']}")

    os.makedirs(os.path.dirname(args.json_out), exist_ok=True)
    with open(args.json_out, "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)

    print("=== UV ===")
    for k, v in report["uv"].items():
        print(f"{k}: solid={v['solid_boxes']} glow={v['glow_boxes']} maxUV={v['max_uv']} ok={v['all_ok']}")
    print("=== masks ===")
    for k, v in report["masks"].items():
        print(k, v)
    print("=== registers ===", report["registrations"])
    print("=== genes ===", report["genes"], "attachment=", report["attachment"])
    print("=== textures referenced:", len(report["textures"]), "missing:", [k for k, v in report["textures"].items() if not v["exists"]])
    print("=== errors:", len(report["errors"]))
    for e in report["errors"]:
        print("ERROR:", e)


if __name__ == "__main__":
    main()