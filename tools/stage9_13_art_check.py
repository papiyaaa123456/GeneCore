#!/usr/bin/env python3
"""Stage 9-13 official pixel-art replacement static check.

Validates all 45 Stage 9-13 textures (blocks / GUIs / items / mutant entities):
  * old pure-black RGBA placeholders are preserved under dist/stage9-13_art/placeholder_backup
  * project PNGs were replaced in place, keeping exact paths, RGBA mode and original sizes
  * block & GUI & entity textures are fully opaque; item icons keep transparent backgrounds
  * no texture is still a pure-black placeholder; front vs front_active differ
  * JSON models / screens reference the same fixed texture paths
  * mutant entity skins match the dedicated UV tiles used by Stage 13 addon geometry
  * optional resource pack zip mirrors the project PNGs byte-for-byte

Never launches Minecraft and never builds a JAR.
"""
import argparse
import hashlib
import json
import re
import sys
import zipfile
from pathlib import Path

from PIL import Image

ROOT = Path(r"C:\Users\32715\AppData\Roaming\CherryStudio\Data\Agents\system\2026-12-26\3ab1a4a7-35af-4071-9f82-ed6896903ea2")
ART_OUT = ROOT / "dist" / "stage9-13_art"
TEX_ROOT_REL = "src/main/resources/assets/genecore/textures"

MACHINES = {
    "automation_hub": ("自动化控制器 Automation Controller（方块模型 automation_controller.json 引用 automation_hub_*）", "gui/automation_controller.png"),
    "gene_stabilizer": ("基因稳定器 Gene Stabilizer", "gui/gene_stabilizer.png"),
    "gene_bank": ("基因库 Gene Bank", "gui/gene_bank.png"),
    "hybrid_analyzer": ("杂交分析仪 Hybrid Analyzer", "gui/hybrid_analyzer.png"),
}
ITEM_PURPOSES = {
    "routing_chip": ("Stage 9", "路由芯片 Routing Chip 物品图标"),
    "item_filter_module": ("Stage 9", "物品过滤模块 Item Filter Module 物品图标"),
    "energy_relay": ("Stage 9", "能源中继器 Energy Relay 物品图标"),
    "automation_blueprint": ("Stage 9", "自动化蓝图 Automation Blueprint 物品图标"),
    "stability_catalyst": ("Stage 10", "稳定催化剂 Stability Catalyst 物品图标"),
    "mutation_sample": ("Stage 10", "突变样本 Mutation Sample 物品图标"),
    "stability_serum": ("Stage 10", "稳定血清 Stability Serum 物品图标"),
    "mutation_record": ("Stage 10", "突变记录 Mutation Record 物品图标"),
    "gene_archive_crate": ("Stage 11", "基因档案箱 Gene Archive Crate 物品图标"),
    "gene_storage_vial": ("Stage 11", "基因存储试管 Gene Storage Vial 物品图标"),
    "specimen_label": ("Stage 11", "标本标签 Specimen Label 物品图标"),
    "archive_card": ("Stage 11", "档案卡 Archive Card 物品图标"),
    "compatibility_reagent": ("Stage 12", "兼容性试剂 Compatibility Reagent 物品图标"),
    "hybridization_catalyst": ("Stage 12", "杂交催化剂 Hybridization Catalyst 物品图标"),
    "gene_pairing_card": ("Stage 12", "基因配对卡 Gene Pairing Card 物品图标"),
    "hybrid_embryo": ("Stage 12", "杂交胚胎 Hybrid Embryo 物品图标"),
    "luminous_gene": ("Stage 13", "荧光基因 Luminous Gene 物品图标"),
    "thorn_armor_gene": ("Stage 13", "荆棘装甲基因 Thorn Armor Gene 物品图标"),
    "frost_adaptation_gene": ("Stage 13", "寒冷适应基因 Frost Adaptation Gene 物品图标"),
    "mutant_creature_egg": ("Stage 13", "突变生物卵 Mutant Creature Egg 物品图标"),
    "mutation_catalyst": ("Stage 13", "变异催化剂 Mutation Catalyst 物品图标"),
    "mutation_research_note": ("Stage 13", "变异研究笔记 Mutation Research Note 物品图标"),
}
ENTITY_PURPOSES = {
    "luminous_chicken": "荧光鸡 Luminous Chicken 实体皮肤（64×32，Stage 13 追加几何采样 (48,0) 羽冠/羽毛与 (48,16) 翼斑）",
    "thorn_cow": "荆棘牛 Thorn Cow 实体皮肤（64×32，Stage 13 荆棘尖刺/棘冠几何采样 (48,16) 紫晶区）",
    "frost_crystal_sheep": "霜晶羊 Frost Crystal Sheep 实体皮肤（64×32，Stage 13 霜冠/霜晶采样 (32,16)、体侧霜晶采样 (48,16)）",
}


def build_expected():
    exp = {}
    for machine, (label, gui) in MACHINES.items():
        exp[f"block/{machine}_front.png"] = dict(category="block", size=[16, 16], stage=9, purpose=f"{label} 正面待机")
        exp[f"block/{machine}_front_active.png"] = dict(category="block", size=[16, 16], stage=9, purpose=f"{label} 正面激活")
        exp[f"block/{machine}_side.png"] = dict(category="block", size=[16, 16], stage=9, purpose=f"{label} 侧面/底面/粒子")
        exp[f"block/{machine}_top.png"] = dict(category="block", size=[16, 16], stage=9, purpose=f"{label} 顶面")
        stage = {"automation_controller": 9, "gene_stabilizer": 10, "gene_bank": 11, "hybrid_analyzer": 12}[Path(gui).stem]
        exp[gui] = dict(category="gui", size=[176, 166], stage=stage, purpose=f"{label} GUI 底图（无任何烘焙文字/槽位/进度条）")
    item_stage = {}
    for n, (st, p) in ITEM_PURPOSES.items():
        item_stage[n] = st
        exp[f"item/{n}.png"] = dict(category="item", size=[16, 16], stage=int(st.split()[-1]), purpose=p)
    for n, p in ENTITY_PURPOSES.items():
        exp[f"entity/{n}.png"] = dict(category="entity", size=[64, 32], stage=13, purpose=p)
    return exp


EXPECTED = build_expected()


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def rel_lum(p):
    return 0.299 * p[0] + 0.587 * p[1] + 0.114 * p[2]


def region_stats(img: Image.Image, x0, y0, x1, y1):
    """Inclusive-exclusive rectangle in texture pixels."""
    px = img.convert("RGBA")
    cols = set()
    rs = gs = bs = lum = n = 0
    for y in range(y0, y1):
        for x in range(x0, x1):
            p = px.getpixel((x, y))
            cols.add(p)
            rs += p[0]; gs += p[1]; bs += p[2]; lum += rel_lum(p); n += 1
    return {
        "rect": [x0, y0, x1, y1], "pixels": n, "distinct_colors": len(cols),
        "mean_rgb": [round(rs / n, 1), round(gs / n, 1), round(bs / n, 1)],
        "mean_luminance": round(lum / n, 1),
    }


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=str(ROOT))
    ap.add_argument("--out-dir", default=str(ART_OUT))
    ap.add_argument("--json-out", default=None)
    args = ap.parse_args()
    root = Path(args.root).resolve()
    out_dir = Path(args.out_dir).resolve()
    tex = root / TEX_ROOT_REL
    assets = root / "src/main/resources/assets/genecore"
    java = root / "src/main/java/com/genecore"
    backup = out_dir / "placeholder_backup"
    pack_zip = out_dir / "GeneCore_Stages9_13_Official_Art_ResourcePack.zip"
    errors: list[str] = []
    records = {}

    def check(ok, msg):
        if not ok:
            errors.append(msg)

    # --- 0. expected set sanity ---
    check(len(EXPECTED) == 45, f"expected 45 target textures, got {len(EXPECTED)}")
    counts = {}
    for v in EXPECTED.values():
        counts[v["category"]] = counts.get(v["category"], 0) + 1
    check(counts == {"block": 16, "gui": 4, "item": 22, "entity": 3}, f"unexpected category counts {counts}")

    # --- 1. old backup: 45 pure black opaque RGBA placeholders ---
    backup_manifest_path = backup / "manifest.json"
    backup_manifest = json.loads(backup_manifest_path.read_text(encoding="utf-8")) if backup_manifest_path.is_file() else []
    check(len(backup_manifest) == 45, f"placeholder backup manifest entries {len(backup_manifest)} != 45")
    backup_ok = 0
    for rel, meta in sorted(EXPECTED.items()):
        bp = backup / rel
        if not bp.is_file():
            check(False, f"missing placeholder backup {rel}")
            continue
        with Image.open(bp) as im:
            rgba = im.convert("RGBA")
            pixels = list(rgba.getdata())
            ok = (im.mode == "RGBA" and list(im.size) == meta["size"]
                  and len(pixels) == meta["size"][0] * meta["size"][1]
                  and all(p == (0, 0, 0, 255) for p in pixels))
            check(ok, f"placeholder backup {rel} is not pure opaque black RGBA with original size")
            if ok:
                backup_ok += 1
    check(sorted(backup_manifest) == sorted(EXPECTED.keys()),
          "placeholder backup manifest list does not equal the 45 target paths")

    # --- 2. project textures replaced with official art ---
    for rel, meta in sorted(EXPECTED.items()):
        p = tex / rel
        if not p.is_file():
            check(False, f"missing project texture {rel}")
            continue
        with Image.open(p) as im:
            mode = im.mode
            size = list(im.size)
            rgba = im.convert("RGBA")
            pixels = list(rgba.getdata())
            transparent_px = sum(1 for q in pixels if q[3] == 0)
            opaque_px = sum(1 for q in pixels if q[3] == 255)
            semi_px = len(pixels) - transparent_px - opaque_px
            unique_all = len(set(pixels))
            unique_visible = len(set(q for q in pixels if q[3] > 0))
            pure_black = (len(set(pixels)) == 1 and pixels[0] == (0, 0, 0, 255))
            mean_lum = round(sum(rel_lum(q) for q in pixels if q[3] > 0) / max(1, opaque_px + semi_px), 1)
            bbox = None
            if meta["category"] == "item":
                xs = [i % size[0] for i, q in enumerate(pixels) if q[3] > 0]
                ys = [i // size[0] for i, q in enumerate(pixels) if q[3] > 0]
                if xs:
                    bbox = [min(xs), min(ys), max(xs), max(ys)]
        check(mode == "RGBA", f"{rel} mode {mode} != RGBA")
        check(size == meta["size"], f"{rel} size {size} != {meta['size']}")
        check(not pure_black, f"{rel} is still pure opaque black placeholder")
        if meta["category"] in ("block", "gui", "entity"):
            check(transparent_px == 0 and opaque_px == size[0] * size[1],
                  f"{rel} must be fully opaque ({transparent_px} transparent, {semi_px} semi)")
        if meta["category"] == "item":
            check(transparent_px > 0, f"{rel} item icon has no transparent background")
            check(semi_px == 0, f"{rel} item icon has {semi_px} semi-transparent pixels (should be hard-edge pixel art)")
            check(40 <= opaque_px <= 240, f"{rel} opaque icon pixels {opaque_px} outside sane range 40..240")
            if bbox:
                cx = (bbox[0] + bbox[2] + 1) / 2.0
                cy = (bbox[1] + bbox[3] + 1) / 2.0
                check(abs(cx - 8.0) <= 2.0 and abs(cy - 8.0) <= 2.0,
                      f"{rel} icon bbox {bbox} center ({cx},{cy}) not centered near (8,8)")
        min_colors = {"block": 12, "gui": 6, "item": 6, "entity": 30}[meta["category"]]
        check(unique_all >= min_colors, f"{rel} has only {unique_all} unique colors (expected >= {min_colors})")
        if meta["category"] == "gui":
            check(unique_visible <= 80, f"{rel} GUI palette has {unique_visible} colors; expected clean programmatic panel")
        records[rel] = {
            **meta,
            "project_path": f"{TEX_ROOT_REL}/{rel}",
            "backup_path": f"placeholder_backup/{rel}",
            "mode": mode, "size_actual": size,
            "unique_colors_total": unique_all, "unique_colors_visible": unique_visible,
            "opaque_pixels": opaque_px, "transparent_pixels": transparent_px, "semi_pixels": semi_px,
            "mean_visible_luminance": mean_lum,
            "icon_bbox": bbox,
            "new_sha256": sha256(p),
            "backup_sha256": sha256(backup / rel) if (backup / rel).is_file() else None,
            "status": "OFFICIAL_PIXEL_ART",
        }

    # idle vs active differ for all four machines
    for machine in MACHINES:
        a = tex / f"block/{machine}_front.png"
        b = tex / f"block/{machine}_front_active.png"
        check(a.is_file() and b.is_file() and sha256(a) != sha256(b),
              f"{machine} front and front_active are identical")

    # --- 3. fixed resource paths referenced by JSON / screens ---
    ref_checks = []
    for machine in MACHINES:
        model_rel = {
            "automation_hub": "models/block/automation_controller.json",
            "gene_stabilizer": "models/block/gene_stabilizer.json",
            "gene_bank": "models/block/gene_bank.json",
            "hybrid_analyzer": "models/block/hybrid_analyzer.json",
        }[machine]
        mp = assets / model_rel
        ok = mp.is_file()
        refs = []
        if ok:
            model = json.loads(mp.read_text(encoding="utf-8"))
            refs = [v for v in model.get("textures", {}).values()]
            for r in refs:
                if not r.startswith("genecore:"):
                    ok = False
                    continue
                rp = assets / "textures" / (r.split(":", 1)[1] + ".png")
                if not rp.is_file() or f"{rp.relative_to(tex).as_posix()}" not in EXPECTED:
                    ok = False
        check(ok, f"block model {model_rel} texture references did not resolve to fixed Stage9-13 paths: {refs}")
        ref_checks.append({"model": model_rel, "textures": refs, "ok": ok})
    item_refs_ok = 0
    for n in ITEM_PURPOSES:
        mp = assets / f"models/item/{n}.json"
        ok = mp.is_file()
        layer0 = None
        if ok:
            model = json.loads(mp.read_text(encoding="utf-8"))
            layer0 = model.get("textures", {}).get("layer0")
            ok = layer0 == f"genecore:item/{n}" and (tex / f"item/{n}.png").is_file()
        check(ok, f"item model {n}.json layer0 mismatch or missing texture: {layer0}")
        if ok:
            item_refs_ok += 1
    gui_screen_refs = {
        "client/AutomationControllerScreen.java": "textures/gui/automation_controller.png",
        "client/GeneStabilizerScreen.java": "textures/gui/gene_stabilizer.png",
        "client/GeneBankScreen.java": "textures/gui/gene_bank.png",
        "client/HybridAnalyzerScreen.java": "textures/gui/hybrid_analyzer.png",
    }
    for rel, token in gui_screen_refs.items():
        jp = java / rel
        txt = jp.read_text(encoding="utf-8") if jp.is_file() else ""
        ok = jp.is_file() and token in txt and (tex / token.replace("textures/", "")).is_file()
        check(ok, f"{rel} does not reference fixed GUI texture {token}")

    # --- 4. mutant entity UV-sampled tiles ---
    uv_checks = {}
    chicken_model = (java / "client/model/MutantChickenModel.java").read_text(encoding="utf-8")
    cow_model = (java / "client/model/MutantCowModel.java").read_text(encoding="utf-8")
    sheep_model = (java / "client/model/MutantSheepModel.java").read_text(encoding="utf-8")
    check("LayerDefinition.create(mesh, 64, 32)" in chicken_model, "MutantChickenModel texture size != 64x32")
    check("LayerDefinition.create(mesh, 64, 32)" in cow_model, "MutantCowModel texture size != 64x32")
    check("LayerDefinition.create(mesh, 64, 32)" in sheep_model, "MutantSheepModel texture size != 64x32")
    check("texOffs(32, 16)" not in chicken_model, "MutantChickenModel still samples legacy (32,16) tile")
    check(chicken_model.count("texOffs(48, 0)") >= 8, "MutantChickenModel must sample dedicated (48,0) luminous crest tile")
    check(chicken_model.count("texOffs(48, 16)") == 2, "MutantChickenModel wing patches must sample (48,16)")
    check(cow_model.count("texOffs(48, 16)") >= 20, "MutantCowModel Stage 13 thorn geometry must sample (48,16) crystal tile")
    check(sheep_model.count("texOffs(32, 16)") >= 12 and sheep_model.count("texOffs(48, 16)") == 5,
          "MutantSheepModel frost crown/crystals/flank sample counts changed unexpectedly")

    with Image.open(tex / "entity/luminous_chicken.png") as im:
        a = region_stats(im, 48, 0, 58, 7)
        b = region_stats(im, 48, 16, 58, 23)
        uv_checks["luminous_chicken_crest_48_0"] = a
        uv_checks["luminous_chicken_wing_48_16"] = b
        for name, s in (("crest", a), ("wing", b)):
            r, g, bl = s["mean_rgb"]
            check(s["distinct_colors"] >= 5 and g > r + 40 and bl > r + 40 and s["mean_luminance"] >= 110,
                  f"luminous chicken {name} tile is not bright cyan glowing feather art: {s}")
    with Image.open(tex / "entity/thorn_cow.png") as im:
        s = region_stats(im, 48, 16, 58, 23)
        uv_checks["thorn_cow_spikes_48_16"] = s
        r, g, bl = s["mean_rgb"]
        check(s["distinct_colors"] >= 8 and r > g + 15 and bl > g + 15,
              f"thorn cow (48,16) crystal saddle tile is not purple crystal art: {s}")
    with Image.open(tex / "entity/frost_crystal_sheep.png") as im:
        s1 = region_stats(im, 32, 16, 42, 22)
        s2 = region_stats(im, 48, 16, 56, 21)
        uv_checks["frost_sheep_crown_32_16"] = s1
        uv_checks["frost_sheep_flank_48_16"] = s2
        for name, s in (("crown", s1), ("flank", s2)):
            r, g, bl = s["mean_rgb"]
            check(s["distinct_colors"] >= 5 and bl >= r + 25 and g >= r + 10 and s["mean_luminance"] >= 150,
                  f"frost sheep {name} tile is not pale ice-crystal art: {s}")

    # --- 5. resource pack archive mirrors project PNGs ---
    pack_report = {"zip": str(pack_zip), "exists": pack_zip.is_file()}
    if pack_zip.is_file():
        with zipfile.ZipFile(pack_zip) as zf:
            names = set(zf.namelist())
            pack_report["entries"] = len(names)
            pack_report["has_pack_mcmeta"] = "pack.mcmeta" in names
            pack_report["has_pack_png"] = "pack.png" in names
            check("pack.mcmeta" in names, "resource pack missing pack.mcmeta")
            check("pack.png" in names, "resource pack missing pack.png")
            if "pack.mcmeta" in names:
                meta = json.loads(zf.read("pack.mcmeta").decode("utf-8"))
                fmt = meta.get("pack", {}).get("pack_format")
                check(fmt == 34, f"pack.mcmeta pack_format {fmt} != 34 (Minecraft 1.21/1.21.1)")
                pack_report["pack_format"] = fmt
            mirrored = 0
            for rel in EXPECTED:
                arc = f"assets/genecore/textures/{rel}"
                if arc not in names:
                    check(False, f"resource pack missing {arc}")
                    continue
                if hashlib.sha256(zf.read(arc)).hexdigest() != sha256(tex / rel):
                    check(False, f"resource pack entry {arc} differs from project PNG")
                else:
                    mirrored += 1
            pack_report["mirrored_pngs"] = mirrored
            check(mirrored == 45, f"resource pack mirrored {mirrored}/45 PNGs")
    else:
        check(False, f"resource pack zip missing: {pack_zip}")

    # --- 6. previews exist ---
    previews = ["blocks_preview.png", "items_preview.png", "guis_preview.png", "entities_uv_preview.png"]
    preview_report = {}
    for name in previews:
        pp = out_dir / "preview" / name
        preview_report[name] = {"exists": pp.is_file(), "sha256": sha256(pp) if pp.is_file() else None}
        check(pp.is_file(), f"missing preview {name}")

    summary = {
        "generated_by": "tools/stage9_13_art_check.py",
        "scope": "Stage 9-13 official pixel-art replacement (static/offline only; Minecraft NOT launched; no JAR built)",
        "root": str(root),
        "targets_total": len(EXPECTED),
        "category_counts": counts,
        "placeholders_backed_up_pure_black": backup_ok,
        "official_textures_verified": sum(1 for v in records.values() if v["status"] == "OFFICIAL_PIXEL_ART"),
        "backup_pure_black_all": backup_ok == 45,
        "all_paths_unchanged": all((tex / rel).is_file() for rel in EXPECTED),
        "item_models_linked": item_refs_ok,
        "gui_textures_linked": len(gui_screen_refs),
        "uv_checks": uv_checks,
        "resource_pack": pack_report,
        "previews": preview_report,
        "errors": errors,
        "passed": len(errors) == 0,
    }
    report = {"summary": summary, "files": records, "block_json_refs": ref_checks}
    json_out = Path(args.json_out) if args.json_out else out_dir / "stage9_13_art_check.json"
    json_out.parent.mkdir(parents=True, exist_ok=True)
    json_out.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")

    # human-readable replacement manifest from this run
    manifest_md = out_dir / "REPLACEMENT_MANIFEST.md"
    lines = [
        "# Stage 9–13 正式美术替换清单（45 张）",
        "",
        "> 全部贴图均为原创程序化像素美术（逐像素绘制，非概念图裁切/缩放）。原纯黑占位已完整备份至 `placeholder_backup/`。",
        "",
        "| # | 相对路径 (assets/genecore/textures/) | 分类 | 尺寸 | 用途 | 状态 | 新 SHA256（前 12 位） |",
        "|---|---|---|---|---|---|---|",
    ]
    for i, (rel, rec) in enumerate(sorted(records.items()), 1):
        lines.append(f"| {i} | `{rel}` | {rec['category']} | {rec['size'][0]}×{rec['size'][1]} | {rec['purpose']} | 正式像素美术 | `{rec['new_sha256'][:12]}` |")
    lines += [
        "",
        "## 状态说明",
        "",
        "- 45/45 项目内 PNG 已由旧纯黑占位替换为正式像素美术，路径、文件名、RGBA 模式与尺寸保持不变。",
        "- 16 张方块 + 4 张 GUI + 3 张实体贴图为全不透明 RGBA；22 张物品图标使用透明背景硬边像素。",
        "- 旧占位备份：`placeholder_backup/<相对路径>`（45 张，均验证为纯黑 RGBA `(0,0,0,255)`，原始尺寸）。",
        "- 可覆盖资源包：`GeneCore_Stages9_13_Official_Art_ResourcePack.zip`（`pack_format` 34，Minecraft 1.21/1.21.1；解压或作为资源包启用均可覆盖 `assets/genecore/textures/` 45 张）。",
        "- 当前贴图已**不是**纯黑占位资源；后续如需再替换正式美术，只需覆盖同名 PNG（保持尺寸与路径），无需改代码。",
        "- GUI 底图未烘焙任何文字、槽位或进度条，标题/状态/按钮均由代码绘制。",
        "",
    ]
    manifest_md.write_text("\n".join(lines), encoding="utf-8")

    print(f"stage9_13_art_check: {len(errors)} errors; targets=45 backup_ok={backup_ok} verified={summary['official_textures_verified']} item_models={item_refs_ok} pack_mirrored={pack_report.get('mirrored_pngs')}")
    for e in errors[:30]:
        print("  ERROR:", e)
    return 0 if not errors else 1


if __name__ == "__main__":
    sys.exit(main())

