#!/usr/bin/env python3
"""Offline Stage-2 model geometry preview.

Parses the addBox definitions and PartPose hierarchy directly from the Java model sources,
reconstructs each cube in model space (applying parent part transforms such as the rotated
quadruped body), and renders simple shaded orthographic views using colours sampled from the
actual textures. It is explicitly an OFFLINE preview (no Minecraft launch, no game screenshot).
"""
from __future__ import annotations

import argparse
import math
import os
import re
from types import SimpleNamespace
from PIL import Image, ImageDraw

BOX_RE = re.compile(
    r"texOffs\(\s*(\d+)\s*,\s*(\d+)\s*\)\s*\.addBox\(\s*"
    r"(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*,\s*"
    r"(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*\)"
)
NAMED_BOX_RE = re.compile(
    r"\.addBox\(\s*\"([^\"]+)\"\s*,\s*"
    r"(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*,\s*"
    r"(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*,\s*(-?[\d.]+)F?\s*\)"
)
BUILDER_VAR_RE = re.compile(r"CubeListBuilder\s+(\w+)\s*=\s*CubeListBuilder\.create\(\)(.*?);", re.S)
TILES = {
    "chicken": {"parts": "crystal_chicken_parts.png", "glow": "crystal_chicken_glow.png", "base": "crystal_chicken.png",
                "tiles": {(0, 0): (16, 16), (16, 0): (16, 16), (32, 0): (16, 16),
                           (48, 0): (16, 16), (0, 16): (16, 16)},
                "glow_tile": (0, 0, 16, 16)},
    "cow": {"parts": "armored_cow_parts.png", "glow": "armored_cow_glow.png", "base": "armored_cow.png",
            "tiles": {(0, 0): (32, 16), (32, 0): (16, 16), (48, 0): (16, 16), (32, 16): (16, 16)},
            "glow_tile": (0, 0, 32, 16)},
    "sheep": {"parts": "crystal_sheep_parts.png", "glow": "crystal_sheep_glow.png", "base": "crystal_sheep.png",
              "tiles": {(0, 0): (16, 16), (16, 0): (16, 16), (32, 0): (16, 16),
                        (48, 0): (16, 16), (0, 16): (16, 16)},
              "glow_tile": (0, 0, 16, 16)},
}
MODEL_FILES = {
    "chicken": "MutantChickenModel.java",
    "cow": "MutantCowModel.java",
    "sheep": "MutantSheepModel.java",
}
BASE_GROUPS = {
    "head", "beak", "red_thing", "body", "right_leg", "left_leg", "right_wing", "left_wing",
    "right_hind_leg", "left_hind_leg", "right_front_leg", "left_front_leg",
}
# preview tint applied to addon groups (matches MobAppearance showcase colours)
TINTS = {
    "chicken": {"crystal_crest": (125, 227, 255), "crystal_back": (125, 227, 255),
                "crystal_tail": (56, 189, 248), "crystal_wing_shards": (56, 189, 248),
                "feather_plumes": (255, 255, 255), "wing_feathers": (255, 255, 255),
                "glow": (184, 245, 255)},
    "cow": {"glow": (184, 245, 255), "crystal_head": (34, 211, 238), "crystal_back": (34, 211, 238),
            "bone_horns": (255, 255, 255), "bone_spikes": (255, 255, 255),
            "armor_back": (255, 255, 255), "armor_shoulder": (255, 255, 255),
            "feather_plumes": (255, 255, 255)},
    "sheep": {"crystal_horns": (192, 132, 252), "crystal_forehead_shards": (103, 232, 249),
              "crystal_back_cluster": (192, 132, 252), "crystal_back_accent": (103, 232, 249),
              "crystal_wool_primary": (192, 132, 252), "crystal_wool_accent": (103, 232, 249),
              "glow": (233, 213, 255)},
}


def is_glow_group(name: str) -> bool:
    return name.endswith("_core") or "glow" in name


def split_top_level(s: str) -> list[str]:
    parts, depth, cur = [], 0, []
    for ch in s:
        if ch == "(":
            depth += 1
        elif ch == ")":
            depth -= 1
        if ch == "," and depth == 0:
            parts.append("".join(cur))
            cur = []
        else:
            cur.append(ch)
    if "".join(cur).strip():
        parts.append("".join(cur))
    return parts


def eval_expr(expr: str) -> float:
    expr = expr.strip().replace("F", "").replace("(float)", "")
    ns = {"Math": SimpleNamespace(PI=math.pi), "__builtins__": {}}
    return float(eval(expr, ns))


def parse_model(java_path: str) -> dict:
    src = open(java_path, encoding="utf-8").read()
    start = src.find("public static LayerDefinition createBodyLayer()")
    end = src.find("return LayerDefinition.create", start)
    layer = src[start:end]
    # reusable CubeListBuilder variables (legs in all three vanilla models)
    builder_vars = {}
    for bv in BUILDER_VAR_RE.finditer(layer):
        builder_vars[bv.group(1)] = bv.group(2)
    parts = {}  # name -> {parent, pose(tuple), boxes:[(u,v,x,y,z,dx,dy,dz)]}
    var_to_name = {}
    pos = 0
    while True:
        idx = layer.find(".addOrReplaceChild(", pos)
        if idx < 0:
            break
        # receiver variable + optional LHS variable before it
        before = layer[:idx]
        mrecv = re.search(r"(\w+)\s*$", before)
        recv = mrecv.group(1) if mrecv else ""
        prefix = before[:mrecv.start()] if mrecv else before
        mlhs = re.search(r"PartDefinition\s+(\w+)\s*=\s*$", prefix.strip())
        # find matching closing paren for the call
        i = idx + len(".addOrReplaceChild(")
        depth = 1
        while i < len(layer) and depth > 0:
            if layer[i] == "(":
                depth += 1
            elif layer[i] == ")":
                depth -= 1
            i += 1
        call_args = layer[idx + len(".addOrReplaceChild("): i - 1]
        pos = i
        mname = re.match(r'\s*"([^"]+)"', call_args)
        if not mname:
            continue
        name = mname.group(1)
        pose_idx = call_args.rfind("PartPose.")
        if pose_idx < 0:
            continue
        pose_text = call_args[pose_idx + len("PartPose."):].strip()
        if pose_text.startswith("ZERO"):
            pose = (0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        else:
            m = re.match(r"(offsetAndRotation|offset)\((.*)\)\s*$", pose_text, re.S)
            if not m:
                continue
            vals = [eval_expr(v) for v in split_top_level(m.group(2))]
            if m.group(1) == "offset":
                pose = (vals[0], vals[1], vals[2], 0.0, 0.0, 0.0)
            else:
                pose = tuple(vals[:6])
        builder_text = call_args[:pose_idx].rstrip()
        if builder_text.endswith(","):
            builder_text = builder_text[:-1]
        # resolve either inline CubeListBuilder.create()... or a builder variable
        inline = "CubeListBuilder.create()" in builder_text
        if inline:
            builder_src = builder_text[builder_text.find("CubeListBuilder.create()"):]
        else:
            tokens = [t.strip() for t in split_top_level(call_args) if t.strip()]
            builder_src = builder_vars.get(tokens[1], "") if len(tokens) > 1 else ""
        boxes = []
        for bm in BOX_RE.finditer(builder_src):
            u, v = int(bm.group(1)), int(bm.group(2))
            x, y, z, dx, dy, dz = [float(bm.group(k).rstrip("F")) for k in range(3, 9)]
            boxes.append((u, v, x, y, z, dx, dy, dz))
        for bm in NAMED_BOX_RE.finditer(builder_src):
            # named vanilla boxes (cow head horns) use the same head texOffs(22,0)
            u, v = 0, 0
            x, y, z, dx, dy, dz = [float(bm.group(k).rstrip("F")) for k in range(2, 8)]
            boxes.append((u, v, x, y, z, dx, dy, dz))
        parent = None if recv == "root" else var_to_name.get(recv)
        key = name if name not in parts else f"{name}#{len(parts)}"
        parts[key] = {"name": name, "parent": parent, "pose": pose, "boxes": boxes}
        if mlhs:
            var_to_name[mlhs.group(1)] = key
    return parts


def mat_mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(4)) for j in range(4)] for i in range(4)]


def identity():
    return [[1.0 if i == j else 0.0 for j in range(4)] for i in range(4)]


def translate(x, y, z):
    return [[1, 0, 0, x], [0, 1, 0, y], [0, 0, 1, z], [0, 0, 0, 1]]


def rot_x(a):
    c, s = math.cos(a), math.sin(a)
    return [[1, 0, 0, 0], [0, c, -s, 0], [0, s, c, 0], [0, 0, 0, 1]]


def rot_y(a):
    c, s = math.cos(a), math.sin(a)
    return [[c, 0, s, 0], [0, 1, 0, 0], [-s, 0, c, 0], [0, 0, 0, 1]]


def rot_z(a):
    c, s = math.cos(a), math.sin(a)
    return [[c, -s, 0, 0], [s, c, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]]


def apply(m, p):
    return [sum(m[i][k] * p[k] for k in range(3)) + m[i][3] for i in range(3)]


def avg_color(im: Image.Image, rect: tuple[int, int, int, int] | None = None) -> tuple[int, int, int]:
    if rect is None:
        rect = (0, 0, im.width, im.height)
    x0, y0, w, h = rect
    rs = gs = bs = n = 0
    for y in range(max(0, y0), min(im.height, y0 + h)):
        for x in range(max(0, x0), min(im.width, x0 + w)):
            r, g, b, a = im.getpixel((x, y))
            if a > 32:
                rs += r; gs += g; bs += b; n += 1
    if n == 0:
        return (128, 128, 128)
    return (rs // n, gs // n, bs // n)


def tint_mul(c, t):
    return (min(255, c[0] * t[0] // 255), min(255, c[1] * t[1] // 255), min(255, c[2] * t[2] // 255))


def build_scene_polys(parts: dict, species: str, tex_dir: str):
    cfg = TILES[species]
    base_im = Image.open(os.path.join(tex_dir, cfg["base"])).convert("RGBA")
    parts_im = Image.open(os.path.join(tex_dir, cfg["parts"])).convert("RGBA")
    glow_im = Image.open(os.path.join(tex_dir, cfg["glow"])).convert("RGBA")
    base_col = avg_color(base_im)
    tile_colors = {}
    for (u, v), (tw, th) in cfg["tiles"].items():
        tile_colors[(u, v)] = avg_color(parts_im, (u, v, tw, th))
    gx, gy, gw, gh = cfg["glow_tile"]
    glow_col = avg_color(glow_im, (gx, gy, gw, gh))
    # transforms
    worlds = {}
    def world_of(name: str):
        if name in worlds:
            return worlds[name]
        p = parts[name]
        px, py, pz, rx, ry, rz = p["pose"]
        local = mat_mul(translate(px / 16.0, py / 16.0, pz / 16.0),
                        mat_mul(rot_z(rz), mat_mul(rot_y(ry), rot_x(rx))))
        w = local if p["parent"] is None else mat_mul(world_of(p["parent"]), local)
        worlds[name] = w
        return w
    polys = []
    # face definitions: (corner indices, local normal)
    corners = [(0, 0, 0), (1, 0, 0), (0, 1, 0), (1, 1, 0), (0, 0, 1), (1, 0, 1), (0, 1, 1), (1, 1, 1)]
    faces = [
        ((0, 1, 3, 2), (-1, 0, 0)), ((4, 5, 7, 6), (1, 0, 0)),
        ((0, 1, 5, 4), (0, -1, 0)), ((2, 3, 7, 6), (0, 1, 0)),
        ((0, 2, 6, 4), (0, 0, -1)), ((1, 3, 7, 5), (0, 0, 1)),
    ]
    for name, p in parts.items():
        if not p["boxes"]:
            continue
        group = p["name"]
        wm = world_of(name)
        is_base = group in BASE_GROUPS
        glow = (not is_base) and is_glow_group(group)
        tint = (255, 255, 255)
        if not is_base:
            if glow:
                tint = TINTS[species].get("glow", (255, 255, 255))
            else:
                tint = TINTS[species].get(group, (255, 255, 255))
        for (u, v, x, y, z, dx, dy, dz) in p["boxes"]:
            if is_base:
                col = base_col
            elif glow:
                col = tint_mul(glow_col, tint)
            else:
                col = tint_mul(tile_colors.get((u, v), (128, 128, 128)), tint)
            # 8 world corners in model-block units
            wpts = []
            for cx, cy, cz in corners:
                lp = ((x + cx * dx) / 16.0, (y + cy * dy) / 16.0, (z + cz * dz) / 16.0)
                wp = apply(wm, lp)
                # display: flip model Y (y down -> up), keep block units * 16 for pixel scale
                wpts.append((wp[0] * 16.0, -wp[1] * 16.0, wp[2] * 16.0))
            for idxs, nrm in faces:
                # world normal using rotation part of wm
                nw = [sum(wm[i][k] * nrm[k] for k in range(3)) for i in range(3)]
                nw = (nw[0], -nw[1], nw[2])
                ln = math.sqrt(sum(c * c for c in nw)) or 1.0
                nw = tuple(c / ln for c in nw)
                # light dir
                ld = (0.35, 0.80, 0.48)
                ll = math.sqrt(sum(c * c for c in ld))
                dot = sum(nw[i] * ld[i] / ll for i in range(3))
                shade = 0.62 + 0.48 * max(0.0, dot)
                if glow:
                    shade = 1.0
                c = tuple(min(255, int(v * shade)) for v in col)
                face_pts = [wpts[i] for i in idxs]
                polys.append({"pts": face_pts, "color": c, "glow": glow, "part": name})
    # model bounds center & height from all vertices
    xs = [p[0] for poly in polys for p in poly["pts"]]
    ys = [p[1] for poly in polys for p in poly["pts"]]
    zs = [p[2] for poly in polys for p in poly["pts"]]
    center = ((min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2, (min(zs) + max(zs)) / 2)
    size = max(max(xs) - min(xs), max(ys) - min(ys), max(zs) - min(zs))
    return polys, center, size


def render_view(polys, center, size, yaw_deg, pitch_deg, canvas_size=(420, 300), label="", bg=(22, 25, 31)):
    W, H = canvas_size
    im = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(im)
    yaw, pitch = math.radians(yaw_deg), math.radians(pitch_deg)
    cy, sy = math.cos(yaw), math.sin(yaw)
    cp, sp = math.cos(pitch), math.sin(pitch)
    scale = 7.4 * 24.0 / max(size, 24.0)  # fit roughly 24-30px models into 300px height
    scale = min(scale, 9.0)
    def proj(p):
        x, y, z = p[0] - center[0], p[1] - center[1], p[2] - center[2]
        x1 = x * cy + z * sy
        z1 = -x * sy + z * cy
        y2 = y * cp - z1 * sp
        z2 = y * sp + z1 * cp
        return (W / 2 + x1 * scale, H / 2 - y2 * scale, z2)
    items = []
    for poly in polys:
        p2 = [proj(p) for p in poly["pts"]]
        # draw all faces far-to-near; painter's algorithm hides back faces behind front faces
        depth = sum(q[2] for q in p2) / len(p2)
        items.append((depth, poly["color"], [(q[0], q[1]) for q in p2], poly["glow"]))
    # painter: far first; z2 larger means closer to camera (view space) -> sort ascending
    items.sort(key=lambda t: t[0])
    for depth, color, pts, glow in items:
        d.polygon(pts, fill=color, outline=tuple(int(c * 0.82) for c in color))
    if label:
        d.text((10, 8), label, fill=(215, 220, 230))
    return im


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--title", default="GeneCore Stage 2 - OFFLINE model geometry preview (parsed from Java model sources; NOT an in-game screenshot)")
    args = ap.parse_args()
    models_dir = os.path.join(args.root, "src", "main", "java", "com", "genecore", "client", "model")
    tex_dir = os.path.join(args.root, "src", "main", "resources", "assets", "genecore", "textures", "entity")

    # camera sits on +Z side by default; entity front is -Z, so yaw ~180 views the face
    views = [(145, 14, "3/4 front"), (90, 8, "side"), (35, 14, "3/4 back")]
    canvas = Image.new("RGB", (1320, 1110), (14, 16, 20))
    dc = ImageDraw.Draw(canvas)
    dc.text((16, 10), args.title, fill=(240, 240, 245))
    titles = {"chicken": "Mutant Chicken - crystal + armor + spikes + glow + feather (all addons showcase)",
              "cow": "Mutant Cow - armor + horns + spikes + crystal + glow (all addons showcase)",
              "sheep": "Mutant Sheep - crystal + armor + spikes + glow (all addons showcase)"}
    for row, species in enumerate(("chicken", "cow", "sheep")):
        parts = parse_model(os.path.join(models_dir, MODEL_FILES[species]))
        polys, center, size = build_scene_polys(parts, species, tex_dir)
        y0 = 44 + row * 352
        dc.text((16, y0), f"{titles[species]}  |  parts={len(parts)} boxes={sum(len(p['boxes']) for p in parts.values())} size={size:.1f}px", fill=(150, 230, 255))
        for col, (yaw, pitch, vlabel) in enumerate(views):
            panel = render_view(polys, center, size, yaw, pitch, label=vlabel)
            canvas.paste(panel, (16 + col * 432, y0 + 22))
    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    canvas.save(args.out)
    print("saved", args.out, canvas.size)


if __name__ == "__main__":
    main()