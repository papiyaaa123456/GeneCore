#!/usr/bin/env python3
"""Stage 3 static checker (no Minecraft launch).

Checks the six core genes, their item registrations/models/textures/names, the expression and
conflict wiring, and the Stage-3 armor/spike geometry tiles added to the Stage-2 part atlases.
Run after `gradlew build`; writes a JSON report and exits non-zero on any error.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import sys
from PIL import Image

CORE = ["crystal", "armor", "giant", "glow", "swift", "spike"]
CORE_CONST = {"crystal": "CRYSTAL", "armor": "ARMOR", "giant": "GIANT",
              "glow": "GLOW", "swift": "SWIFT", "spike": "SPIKE"}


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", required=True)
    ap.add_argument("--json-out", required=True)
    args = ap.parse_args()
    root = args.root
    res = os.path.join(root, "src", "main", "resources", "assets", "genecore")
    java = os.path.join(root, "src", "main", "java", "com", "genecore")
    report: dict = {"core_genes": {}, "items": {}, "textures": {}, "checks": {}, "errors": []}

    catalog = open(os.path.join(java, "genecore", "GeneCatalog.java"), encoding="utf-8").read()
    mob = open(os.path.join(java, "genecore", "MobAppearance.java"), encoding="utf-8").read()
    engine = open(os.path.join(java, "genecore", "ExpressionEngine.java"), encoding="utf-8").read()
    events = open(os.path.join(java, "genecore", "GeneCoreEvents.java"), encoding="utf-8").read()
    items_src = open(os.path.join(java, "registry", "ModItems.java"), encoding="utf-8").read()
    tab_src = open(os.path.join(java, "registry", "ModCreativeTab.java"), encoding="utf-8").read()

    for gid in CORE:
        const = CORE_CONST[gid]
        entry = {
            "constant": f"public static final String {const} = \"{gid}\";" in catalog,
            "registered": bool(re.search(r"register\(new Gene\(" + const + r",", catalog)),
            "item_registered": f"ITEMS.register(\"gene_{gid}\"" in items_src,
            "creative_tab": f"ModItems.GENE_{const}.get()" in tab_src,
            "icon_item_helper": f"case GeneCatalog.{const} -> GENE_{const}.get();" in items_src,
            # swift is attribute-only (movement speed) and intentionally has no visual flag in MobAppearance
            "in_mob_appearance": True if gid == "swift" else f"GeneCatalog.{const}" in mob,
            "attribute_or_visual_wired": (f"GeneCatalog.{const}" in engine) or (f"GeneCatalog.{const}" in mob),
        }
        # translation keys in both language files
        for lang in ("zh_cn.json", "en_us.json"):
            data = json.load(open(os.path.join(res, "lang", lang), encoding="utf-8"))
            entry[lang] = all(k in data and data[k].strip() for k in (
                f"gene.genecore.{gid}", f"gene.genecore.{gid}.desc", f"item.genecore.gene_{gid}"))
        report["core_genes"][gid] = entry
        if not all([entry["constant"], entry["registered"], entry["item_registered"],
                    entry["creative_tab"], entry["icon_item_helper"], entry["in_mob_appearance"],
                    entry["attribute_or_visual_wired"], entry["zh_cn.json"], entry["en_us.json"]]):
            report["errors"].append(f"core gene wiring incomplete: {gid}: {entry}")

    # dominance / conflicts
    report["checks"]["armor_dominant"] = bool(re.search(r"register\(new Gene\(ARMOR,.*?\btrue,", catalog, re.S))
    report["checks"]["swift_recessive"] = bool(re.search(r"register\(new Gene\(SWIFT,.*?\bfalse,", catalog, re.S))
    report["checks"]["armor_conflicts_swift"] = "farmSpecies, Set.of(SWIFT)" in catalog
    report["checks"]["swift_conflicts_armor"] = "farmSpecies, Set.of(ARMOR)" in catalog
    report["checks"]["crystal_glow_coexist"] = bool(
        re.search(r"register\(new Gene\(CRYSTAL,[^;]*?farmSpecies, Set\.of\(\)", catalog, re.S)
        and re.search(r"register\(new Gene\(GLOW,[^;]*?farmSpecies, Set\.of\(\)", catalog, re.S))
    report["checks"]["armor_spike_coexist"] = bool(
        re.search(r"register\(new Gene\(SPIKE,[^;]*?farmSpecies, Set\.of\(\)", catalog, re.S))

    # expression attributes / glow effect
    report["checks"]["swift_speed_modifier"] = "MOD_SWIFT_SPEED" in engine and "GeneCatalog.SWIFT" in engine
    report["checks"]["giant_health_modifier"] = "MOD_GIANT_HEALTH" in engine and "GeneCatalog.GIANT" in engine
    report["checks"]["armor_defense_modifier"] = "MOD_ARMOR_DEFENSE" in engine and "GeneCatalog.ARMOR" in engine
    report["checks"]["armor_toughness_modifier"] = "MOD_ARMOR_TOUGHNESS" in engine
    report["checks"]["spike_defense_modifier"] = "MOD_SPIKE_DEFENSE" in engine and "GeneCatalog.SPIKE" in engine
    report["checks"]["glow_effect"] = "GeneCatalog.GLOW" in engine and "MobEffects.GLOWING" in engine
    report["checks"]["injection_handler"] = "instanceof GeneInjectorItem" in events
    report["checks"]["inheritance_mutation_chance"] = "MUTATION_CHANCE" in engine and "inherit(" in engine
    report["checks"]["mutation_pool_includes_core"] = "GeneCatalog.mutationPool()" in engine and "CORE_GENE_IDS" in catalog
    report["checks"]["attachment_serialize_sync"] = all(s in open(os.path.join(java, "registry", "ModAttachments.java"), encoding="utf-8").read() for s in (
        ".serialize(GeneticProfile.CODEC)", ".sync(GeneticProfile.STREAM_CODEC)", ".copyOnDeath()"))
    report["checks"]["independent_crystal_and_glow_flags"] = (
        "profile.isActive(GeneCatalog.CRYSTAL)" in mob and "profile.isActive(GeneCatalog.GLOW)" in mob)

    # item models + textures
    all_ok = True
    for gid in CORE:
        name = f"gene_{gid}"
        mp = os.path.join(res, "models", "item", f"{name}.json")
        tp = os.path.join(res, "textures", "item", f"{name}.png")
        m_ok = False
        tex_ref = None
        if os.path.exists(mp):
            try:
                model = json.load(open(mp, encoding="utf-8"))
                tex_ref = model.get("textures", {}).get("layer0")
                m_ok = model.get("parent") == "minecraft:item/generated" and tex_ref == f"genecore:item/{name}"
            except Exception as exc:  # noqa: BLE001
                report["errors"].append(f"bad model JSON {name}: {exc}")
        else:
            report["errors"].append(f"missing item model {name}.json")
        t_info = {"exists": os.path.exists(tp)}
        if os.path.exists(tp):
            im = Image.open(tp).convert("RGBA")
            px = list(im.getdata())
            t_info.update({
                "size": list(im.size), "mode": im.mode,
                "opaque": sum(1 for *_, a in px if a == 255),
                "partial_alpha": sum(1 for *_, a in px if 0 < a < 255),
                "transparent": sum(1 for *_, a in px if a == 0),
                "unique_colors": len(set(px)),
                "magenta_error": sum(1 for r, g, b, a in px if a > 0 and r == 255 and g == 0 and b == 255),
            })
            t_info["ok"] = (im.size == (16, 16) and t_info["partial_alpha"] == 0 and t_info["magenta_error"] == 0)
            if not t_info["ok"]:
                report["errors"].append(f"texture check failed: {name}: {t_info}")
        else:
            report["errors"].append(f"missing item texture {name}.png")
        report["items"][name] = {"model": m_ok, "layer0": tex_ref}
        report["textures"][name] = t_info
        if not (m_ok and t_info.get("ok")):
            all_ok = False

    # atlas tiles for new armor / bone geometry
    for atlas in ("crystal_chicken_parts.png", "crystal_sheep_parts.png"):
        p = os.path.join(res, "textures", "entity", atlas)
        im = Image.open(p).convert("RGBA")
        metal = sum(1 for y in range(0, 16) for x in range(48, 64) if im.getpixel((x, y))[3] == 255)
        bone = sum(1 for y in range(16, 32) for x in range(0, 16) if im.getpixel((x, y))[3] == 255)
        report["textures"][atlas] = {"size": list(im.size), "metal_tile_opaque": metal, "bone_tile_opaque": bone,
                                     "ok": im.size == (64, 32) and metal > 50 and bone > 50}
        if not report["textures"][atlas]["ok"]:
            report["errors"].append(f"atlas tiles missing in {atlas}")

    # all resource JSON valid and counts
    bad_json = []
    pngs = {"block": 0, "item": 0, "gui": 0, "entity": 0, "other": 0}
    for dp, _dn, fns in os.walk(res):
        for fn in fns:
            p = os.path.join(dp, fn)
            if fn.endswith(".json"):
                try:
                    json.load(open(p, encoding="utf-8"))
                except Exception as exc:  # noqa: BLE001
                    bad_json.append(f"{os.path.relpath(p, res)}: {exc}")
            elif fn.endswith(".png"):
                rel = os.path.relpath(p, os.path.join(res, "textures")).replace("\\", "/")
                cat = rel.split("/", 1)[0]
                pngs[cat if cat in pngs else "other"] += 1
    report["checks"]["bad_json"] = bad_json
    report["texture_counts"] = pngs
    if bad_json:
        report["errors"].append(f"invalid JSON: {bad_json}")

    # JAR contents (if built)
    jar = os.path.join(root, "build", "libs", "GeneCore-1.0.0.jar")
    jar_info = {"exists": os.path.exists(jar)}
    if os.path.exists(jar):
        import zipfile
        with zipfile.ZipFile(jar) as z:
            names = set(z.namelist())
        jar_info["entries"] = len(names)
        jar_info["new_classes"] = sorted(n for n in names if n.endswith(".class") and any(
            k in n for k in ("GeneInjectorItem", "MobAppearance", "ExpressionEngine", "MutantChickenModel",
                             "MutantCowModel", "MutantSheepModel")))
        jar_info["item_models"] = all(f"assets/genecore/models/item/gene_{g}.json" in names for g in CORE)
        jar_info["item_textures"] = all(f"assets/genecore/textures/item/gene_{g}.png" in names for g in CORE)
        jar_info["all_textures"] = sum(1 for n in names if n.startswith("assets/genecore/textures/") and n.endswith(".png"))
        if not (jar_info["item_models"] and jar_info["item_textures"]):
            report["errors"].append("JAR is missing Stage-3 item models or textures")
    report["jar"] = jar_info

    report["errors"] = list(dict.fromkeys(report["errors"]))
    os.makedirs(os.path.dirname(args.json_out), exist_ok=True)
    with open(args.json_out, "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)
    print(json.dumps({"core": report["core_genes"], "checks": report["checks"], "items": report["items"],
                      "jar": report["jar"], "texture_counts": report["texture_counts"],
                      "errors": report["errors"]}, ensure_ascii=False, indent=2))
    if report["errors"]:
        sys.exit(1)


if __name__ == "__main__":
    main()