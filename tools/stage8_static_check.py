#!/usr/bin/env python3
"""Stage 8 static resource / source / UV verification (no Minecraft launch, no JAR packaging)."""
import argparse
import hashlib
import json
import re
import sys
from pathlib import Path

from PIL import Image

GUI_TEXTURE = "gui/growth_monitor.png"
STAGE_ICONS = ["growth_juvenile", "growth_adolescent", "growth_adult"]
PHENOTYPE_ICONS = ["phenotype_crystal", "phenotype_armor", "phenotype_glow", "phenotype_swift", "phenotype_spike"]
NEW_ITEM_TEXTURES = ["growth_record", "maturation_vial"]
GUI_ONLY_ICONS = STAGE_ICONS + PHENOTYPE_ICONS
NEW_ITEMS = NEW_ITEM_TEXTURES
SPECIES_SUPPORTED = "minecraft:chicken minecraft:cow minecraft:sheep".split()

REQUIRED_CLASSES = [
    "genecore/GrowthStage.java", "genecore/GrowthOrigin.java", "genecore/PhenotypeTrait.java",
    "genecore/GrowthSnapshot.java", "genecore/GrowthSystem.java", "items/GrowthRecordItem.java",
    "items/MaturationVialItem.java", "client/GrowthMonitorScreen.java", "network/GrowthInfoPayload.java",
]

STAGE8_LANG_KEYS = [
    "item.genecore.growth_record", "item.genecore.maturation_vial",
    "tooltip.genecore.growth_record.empty", "tooltip.genecore.growth_record.species",
    "tooltip.genecore.growth_record.stage", "tooltip.genecore.growth_record.origin",
    "tooltip.genecore.growth_record.traits_none", "tooltip.genecore.growth_record.traits",
    "tooltip.genecore.growth_record.genes_none", "tooltip.genecore.growth_record.genes",
    "tooltip.genecore.growth_record.open", "tooltip.genecore.maturation_vial.hint",
    "message.genecore.scanner.record_saved", "message.genecore.maturation.unsupported",
    "message.genecore.maturation.adult", "message.genecore.maturation.success",
    "growth.genecore.stage.juvenile", "growth.genecore.stage.adolescent", "growth.genecore.stage.adult",
    "growth.genecore.stage.unsupported", "growth.genecore.stage.juvenile.desc",
    "growth.genecore.stage.adolescent.desc", "growth.genecore.stage.adult.desc",
    "growth.genecore.origin.wild", "growth.genecore.origin.natural", "growth.genecore.origin.experimental",
    "growth.genecore.gui.progress", "growth.genecore.gui.percent", "growth.genecore.gui.page",
    "growth.genecore.gui.intensity", "growth.genecore.gui.dominant", "growth.genecore.gui.recessive",
    "growth.genecore.gui.gene_active", "growth.genecore.gui.gene_inactive",
    "growth.genecore.gui.origin_tooltip",
    "gui.genecore.growth_monitor.title_generic", "gui.genecore.growth_monitor.title",
    "gui.genecore.growth_monitor.tab_traits", "gui.genecore.growth_monitor.tab_genes",
    "gui.genecore.growth_monitor.next", "gui.genecore.growth_monitor.close",
    "gui.genecore.growth_monitor.no_traits", "gui.genecore.growth_monitor.no_genes",
]
for _key in ["crystal", "armor", "glow", "swift", "spike", "giant"]:
    STAGE8_LANG_KEYS += [f"growth.genecore.phenotype.{_key}", f"growth.genecore.phenotype.{_key}.desc"]


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest().upper()


def placeholder_count(text: str) -> int:
    return text.replace("%%", "").count("%s")


def uv_audit(text: str, texture_w: int, texture_h: int):
    """Parse CubeListBuilder texOffs(x,y).addBox(..., w,h,d) chains and check box-UV bounds."""
    results = []
    pattern = re.compile(
        r"texOffs\((\d+),\s*(\d+)\)((?:\s*\.addBox\([^;]*?\))+)", re.S)
    box_pattern = re.compile(
        r"addBox\(([^)]*)\)", re.S)
    for m in pattern.finditer(text):
        u = int(m.group(1))
        v = int(m.group(2))
        for bm in box_pattern.finditer(m.group(3)):
            args = [a.strip().rstrip("Ff") for a in bm.group(1).split(",")]
            if len(args) != 6:
                continue
            try:
                w, h, d = int(float(args[3])), int(float(args[4])), int(float(args[5]))
            except ValueError:
                continue
            max_u = u + 2 * d + 2 * w
            max_v = v + d + h
            results.append({"texOffs": [u, v], "box": [w, h, d], "max_u": max_u, "max_v": max_v,
                            "ok": max_u <= texture_w and max_v <= texture_h})
    return results


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--input", required=True)
    ap.add_argument("--json-out", default=None)
    args = ap.parse_args()

    root = Path(args.root).resolve()
    src_input = Path(args.input).resolve()
    assets = root / "src/main/resources/assets/genecore"
    java = root / "src/main/java/com/genecore"
    errors: list[str] = []
    checks: dict = {}

    def check(ok: bool, msg: str) -> None:
        if not ok:
            errors.append(msg)

    def text_of(rel: str) -> str:
        p = java / rel
        if not p.is_file():
            return ""
        return p.read_text(encoding="utf-8")

    # 1. Supplied Stage 8 textures copied exactly; dimensions, alpha and magenta checks.
    texture_specs = {GUI_TEXTURE: (176, 166, "opaque")}
    for name in GUI_ONLY_ICONS + NEW_ITEM_TEXTURES:
        texture_specs[f"item/{name}.png"] = (16, 16, "allow_transparent")
    tex_report = {}
    input_textures = src_input / "assets/genecore/textures"
    if not (input_textures / "gui/growth_monitor.png").is_file():
        # allow input pointing at the extracted package root containing gui/ and item/ directly
        alt = src_input / "gui/growth_monitor.png"
        if alt.is_file():
            input_textures = src_input
    for rel, (ew, eh, mode) in texture_specs.items():
        supplied = input_textures / rel
        dst = assets / "textures" / rel
        check(supplied.is_file(), f"missing supplied input texture {rel} (looked in {input_textures})")
        check(dst.is_file(), f"missing resource texture {rel}")
        if not (supplied.is_file() and dst.is_file()):
            continue
        same = sha256(supplied) == sha256(dst)
        check(same, f"{rel} differs from supplied Stage 8 texture")
        im = Image.open(dst).convert("RGBA")
        px = list(im.getdata())
        partial = sum(1 for *_r, a in px if 0 < a < 255)
        transparent = sum(1 for *_r, a in px if a == 0)
        opaque = sum(1 for *_r, a in px if a == 255)
        magenta = sum(1 for r, g, b, a in px if a > 0 and r >= 250 and g <= 5 and b >= 250)
        check(im.size == (ew, eh), f"{rel} size {im.size} != {(ew, eh)}")
        check(partial == 0, f"{rel} has semi-transparent pixels ({partial})")
        check(magenta == 0, f"{rel} has magenta error pixels ({magenta})")
        if mode == "opaque":
            check(transparent == 0, f"{rel} has unexpected transparent pixels ({transparent})")
        else:
            check(opaque > 0, f"{rel} item icon is empty/fully transparent")
        tex_report[rel] = {"size": list(im.size), "partial": partial, "transparent": transparent,
                           "opaque": opaque, "magenta": magenta, "sha256_matches_input": same}
    checks["textures"] = tex_report

    # 2. All resource JSON parse; item models and texture wiring for the two registered items.
    json_files = sorted((root / "src/main/resources").rglob("*.json"))
    json_errors = []
    for jf in json_files:
        try:
            json.loads(jf.read_text(encoding="utf-8"))
        except Exception as exc:  # noqa: BLE001
            json_errors.append(f"{jf.relative_to(root)}: {exc}")
    check(not json_errors, "invalid resource JSON: " + "; ".join(json_errors))
    checks["json_files_parsed"] = len(json_files)

    for name in NEW_ITEMS:
        mp = assets / f"models/item/{name}.json"
        check(mp.is_file(), f"missing item model {name}.json")
        if not mp.is_file():
            continue
        model = json.loads(mp.read_text(encoding="utf-8"))
        check(model.get("parent") == "minecraft:item/generated", f"{name} item model parent wrong")
        layer0 = model.get("textures", {}).get("layer0")
        check(layer0 == f"genecore:item/{name}", f"{name} item model layer0 wrong: {layer0}")
        check((assets / f"textures/item/{name}.png").is_file(), f"{name} texture missing")
    # Stage icons and phenotype icons are GUI-only resources: present as textures, no item model.
    for name in GUI_ONLY_ICONS:
        check((assets / f"textures/item/{name}.png").is_file(), f"missing GUI icon texture {name}.png")
        check(not (assets / f"models/item/{name}.json").is_file(),
              f"{name} is a GUI-only icon and must not have an item model")
    check(not (assets / "textures/item/phenotype_giant.png").exists(),
          "phenotype_giant.png should not exist; giant trait reuses gene_giant.png")
    check((assets / "textures/item/gene_giant.png").is_file(), "missing existing gene_giant.png")
    check((assets / "textures/gui/growth_monitor.png").is_file(), "missing GUI growth_monitor.png")
    checks["models"] = {"item_models_checked": NEW_ITEMS, "gui_only_icons": len(GUI_ONLY_ICONS),
                        "gui_only_icons_without_item_model": True}

    # 3. Concept/reference images must not leak into resources.
    concept_leaks = [str(p.relative_to(root)) for p in (root / "src/main/resources").rglob("*")
                     if p.is_file() and ("concept" in p.name.lower() or "stage8_preview" in p.name.lower()
                                         or p.name.lower() == "stage8_preview.png")]
    check(not concept_leaks, "concept/reference image leaked into resources: " + ", ".join(concept_leaks))
    checks["concept_leaks"] = concept_leaks

    # 4. Language keys: equal sets, Stage 8 keys present/nonempty, placeholder parity.
    lang = {locale: json.loads((assets / f"lang/{locale}.json").read_text(encoding="utf-8"))
            for locale in ("zh_cn", "en_us")}
    check(set(lang["zh_cn"]) == set(lang["en_us"]), "zh_cn / en_us key sets differ")
    missing_lang = []
    placeholder_mismatch = []
    for key in STAGE8_LANG_KEYS:
        for locale in ("zh_cn", "en_us"):
            if key not in lang[locale] or not str(lang[locale][key]).strip():
                missing_lang.append(f"{locale}:{key}")
        if key in lang["zh_cn"] and key in lang["en_us"]:
            if placeholder_count(lang["zh_cn"][key]) != placeholder_count(lang["en_us"][key]):
                placeholder_mismatch.append(key)
    check(not missing_lang, "missing/empty Stage 8 lang keys: " + ", ".join(missing_lang))
    check(not placeholder_mismatch, "zh/en placeholder count mismatch: " + ", ".join(placeholder_mismatch))
    # Every literal Stage 8 language key used in Stage 8 Java must be present in both locales.
    used_literal_keys = set()
    for rel in REQUIRED_CLASSES + ["registry/ModItems.java", "registry/ModCreativeTab.java",
                                   "client/ClientHooks.java", "network/ModNetwork.java",
                                   "items/PortableScannerItem.java", "genecore/ExpressionEngine.java",
                                   "genecore/MobAppearance.java", "genecore/GeneCoreEvents.java"]:
        src = text_of(rel)
        for m in re.finditer(r'"(growth\.genecore\.[a-z0-9_.]*|gui\.genecore\.growth_monitor\.[a-z0-9_.]*|tooltip\.genecore\.(?:growth_record|maturation_vial)[a-z0-9_.]*|message\.genecore\.(?:maturation\.[a-z0-9_.]*|scanner\.record_saved))"', src):
            if not m.group(1).endswith("."):
                used_literal_keys.add(m.group(1))
    dynamic_ok = all(f"growth.genecore.phenotype.{k}" in lang["zh_cn"] for k in
                     ["crystal", "armor", "glow", "swift", "spike", "giant"])
    stage_dynamic_ok = all(f"growth.genecore.stage.{k}" in lang["zh_cn"] for k in
                           ["juvenile", "adolescent", "adult", "unsupported"])
    check(dynamic_ok and stage_dynamic_ok, "dynamic phenotype/stage lang keys missing")
    dynamic_used = {"growth.genecore.stage.juvenile", "growth.genecore.stage.adolescent",
                    "growth.genecore.stage.adult", "growth.genecore.stage.juvenile.desc",
                    "growth.genecore.stage.adolescent.desc", "growth.genecore.stage.adult.desc",
                    "growth.genecore.phenotype.crystal", "growth.genecore.phenotype.armor",
                    "growth.genecore.phenotype.glow", "growth.genecore.phenotype.swift",
                    "growth.genecore.phenotype.spike", "growth.genecore.phenotype.giant",
                    "growth.genecore.phenotype.crystal.desc", "growth.genecore.phenotype.armor.desc",
                    "growth.genecore.phenotype.glow.desc", "growth.genecore.phenotype.swift.desc",
                    "growth.genecore.phenotype.spike.desc", "growth.genecore.phenotype.giant.desc"}
    missing_used = [k for k in sorted(used_literal_keys | dynamic_used)
                    if not all(k in lang[loc] for loc in ("zh_cn", "en_us"))]
    check(not missing_used, "Stage 8 keys referenced in code but missing in lang: " + ", ".join(missing_used))
    checks["lang"] = {"zh_keys": len(lang["zh_cn"]), "en_keys": len(lang["en_us"]),
                      "stage8_required_keys": len(STAGE8_LANG_KEYS),
                      "stage8_referenced_keys": len(used_literal_keys | dynamic_used),
                      "placeholder_mismatch": placeholder_mismatch}
    used_all = used_literal_keys | dynamic_used

    # 5. Source classes and wiring checks.
    for rel in REQUIRED_CLASSES:
        check((java / rel).is_file(), f"missing Stage 8 source class {rel}")

    stage = text_of("genecore/GrowthStage.java")
    for token in ["JUVENILE", "ADOLESCENT", "ADULT", "BABY_START_AGE = -24000",
                  "ADOLESCENT_START_AGE = -8000", "0.30F, 0.60F", "0.65F, 0.82F", "1.0F, 1.0F",
                  "GrowthStage fromAge(int age)", "age >= 0", "age >= ADOLESCENT_START_AGE",
                  "expressionFactor()", "visualAlpha()", "scaleCoreBonus", "alphaByte()",
                  "CODEC", "STREAM_CODEC", '"growth.genecore.stage."', "growth_juvenile", "growth_adolescent",
                  "growth_adult"]:
        check(token in stage, f"GrowthStage missing {token}")

    origin = text_of("genecore/GrowthOrigin.java")
    for token in ["WILD", "NATURAL", "EXPERIMENTAL", "classify(boolean naturalMutant, boolean hasNonEmptyProfile)",
                  '"growth.genecore.origin."']:
        check(token in origin, f"GrowthOrigin missing {token}")

    trait = text_of("genecore/PhenotypeTrait.java")
    for token in ["CRYSTAL", "ARMOR", "GLOW", "SWIFT", "SPIKE", "GIANT",
                  "GeneCatalog.CRYSTAL", "GeneCatalog.BIOLUMINESCENCE", "GeneCatalog.COW_HIDE",
                  "GeneCatalog.TOXIC_SPINES", "GeneCatalog.HARDY_CONSTITUTION", "isExpressed",
                  "activeTraits", "activeTraitNames", '"growth.genecore.phenotype."', "iconTexture()",
                  '"phenotype_crystal"', '"phenotype_armor"', '"phenotype_glow"', '"phenotype_swift"',
                  '"phenotype_spike"', '"gene_giant"']:
        check(token in trait, f"PhenotypeTrait missing {token}")

    snapshot = text_of("genecore/GrowthSnapshot.java")
    for token in ["record GrowthSnapshot", "MAX_LIST_SIZE = 64", "Codec<GrowthSnapshot> CODEC",
                  "StreamCodec<FriendlyByteBuf, GrowthSnapshot> STREAM_CODEC", "writeUtf", "readUtf",
                  "List.copyOf", "Math.max(0, Math.min(100, growthPercent))",
                  "capture(LivingEntity target", "GrowthSystem.stageOf(target)", '"unsupported"',
                  "GrowthOrigin.classify", "NaturalMutationService.naturalMutationGene(target)",
                  "stageLabelKey()", "growth.genecore.stage.unsupported"]:
        check(token in snapshot, f"GrowthSnapshot missing {token}")

    system = text_of("genecore/GrowthSystem.java")
    for token in ["isSupportedSpecies(String speciesId)", "EntityType.CHICKEN", "EntityType.COW",
                  "EntityType.SHEEP", "stageOf(Entity entity)", "!entity.level().isClientSide()",
                  "GrowthStage.fromAge(mob.getAge())", "ModAttachments.GROWTH_STAGE.get()",
                  "stageOrAdult(Entity entity)", "expressionFactor(Entity entity)",
                  "growthPercent(int age)", "originOf(Entity entity", "syncIfChanged(ServerLevel level, AgeableMob mob)",
                  "mob.setData(ModAttachments.GROWTH_STAGE.get(), next)",
                  "mob.syncData(ModAttachments.GROWTH_STAGE.get())", "ExpressionEngine.refresh(mob, profile, true)",
                  "Math.min(99, percent)"]:
        check(token in system, f"GrowthSystem missing {token}")
    check("setAge(" not in system and "setAge(" not in text_of("genecore/GeneCoreEvents.java"),
          "growth stage sync must not modify vanilla age (no setAge in GrowthSystem/GeneCoreEvents)")

    attachments = text_of("registry/ModAttachments.java")
    for token in ['"growth_stage"', "AttachmentType.builder(() -> GrowthStage.ADULT)",
                  ".serialize(GrowthStage.CODEC)", ".sync(GrowthStage.STREAM_CODEC)", ".copyOnDeath()"]:
        check(token in attachments, f"ModAttachments missing {token}")

    components = text_of("registry/ModDataComponents.java")
    for token in ['"growth_snapshot"', "GrowthSnapshot.CODEC", "GrowthSnapshot.STREAM_CODEC", "networkSynchronized"]:
        check(token in components, f"ModDataComponents missing {token}")

    payload = text_of("network/GrowthInfoPayload.java")
    for token in ["record GrowthInfoPayload(GrowthSnapshot snapshot)", 'GeneCore.rl("growth_info")',
                  "GrowthSnapshot.STREAM_CODEC", "CustomPacketPayload"]:
        check(token in payload, f"GrowthInfoPayload missing {token}")

    network = text_of("network/ModNetwork.java")
    for token in ["registrar.playToClient(GrowthInfoPayload.TYPE, GrowthInfoPayload.STREAM_CODEC",
                  "handleGrowthInfo", "ClientHooks.openGrowthMonitor(payload.snapshot())",
                  "registrar.playToClient(CodexSyncPayload.TYPE"]:
        check(token in network, f"ModNetwork missing {token}")

    hooks = text_of("client/ClientHooks.java")
    for token in ["openGrowthMonitor(GrowthSnapshot snapshot)", "new GrowthMonitorScreen(snapshot)",
                  "openCodex()"]:
        check(token in hooks, f"ClientHooks missing {token}")

    events = text_of("genecore/GeneCoreEvents.java")
    check(events.count("GrowthSystem.syncIfChanged") >= 2,
          "GeneCoreEvents must call GrowthSystem.syncIfChanged on join and tick")
    for token in ["onEntityJoinLevel", "onEntityTick", "GrowthSystem.syncIfChanged(serverLevel, ageable)",
                  "GrowthSystem.syncIfChanged(serverLevel, ageable)"]:
        check(token in events, f"GeneCoreEvents missing Stage 8 token {token}")
    check("onBabySpawn" in events and "ExpressionEngine.inherit" in events,
          "Stage 8 must reuse existing breeding inheritance instead of replacing it")
    check("GrowthSystem" in events, "GeneCoreEvents missing GrowthSystem wiring")

    expression = text_of("genecore/ExpressionEngine.java")
    check(expression.count("growth.scaleCoreBonus(") >= 6,
          "ExpressionEngine core gene bonuses must all use stage-scaled growth.scaleCoreBonus")
    for token in ["GrowthStage growth = GrowthSystem.stageOrAdult(entity)", "scaleCoreBonus(0.30)",
                  "scaleCoreBonus(0.50)", "scaleCoreBonus(6.0)", "scaleCoreBonus(4.0)", "scaleCoreBonus(0.25)",
                  "!= GrowthStage.JUVENILE", "MOD_SWIFT_SPEED", "MOD_GIANT_HEALTH", "MOD_ARMOR_DEFENSE",
                  "MOD_ARMOR_TOUGHNESS", "MOD_ARMOR_KB", "MOD_SPIKE_DEFENSE", "MobEffects.GLOWING"]:
        check(token in expression, f"ExpressionEngine missing Stage 8 token {token}")

    appearance = text_of("genecore/MobAppearance.java")
    for token in ["GrowthStage stage)", "MAX_BODY_SCALE = 1.15F", "1.0F, GrowthStage.ADULT",
                  "GrowthSystem.stageOrAdult(entity)", "stage.expressionFactor()",
                  "Math.min(MAX_BODY_SCALE", "new MobAppearance(crystal, armor, heavyArmor, horn, spike, glow, feather, giant"]:
        check(token in appearance, f"MobAppearance missing Stage 8 token {token}")

    # Mutant models: stage-gated part subsets + alpha blending + glow preserved.
    model_expectations = {
        "client/model/MutantChickenModel.java": [
            "GrowthStage", "app.stage()", "stage.alphaByte()", "crystalCrest", "crystalBack",
            "crystalAccent", "featherBody", "featherWings", "app.crystal() && !juvenile",
            "app.crystal() && !juvenile && !adolescent", "app.feather() && !juvenile",
            "app.glow() && app.crystal() && !juvenile", 'getChild("crystal_crest")',
            'getChild("crystal_back")', 'getChild("feather_plumes")', "RenderType.entityTranslucent(PARTS_TEXTURE)",
            "RenderType.entityCutoutNoCull(PARTS_TEXTURE)", "entityTranslucentEmissive(GLOW_TEXTURE)",
            "LightTexture.FULL_BRIGHT", "LayerDefinition.create(mesh, 64, 32)", "tint(app.crystalPrimary(), alpha)",
            "tint(0xFFFFFF, alpha)", "finally {",
        ],
        "client/model/MutantCowModel.java": [
            "GrowthStage", "app.stage()", "stage.alphaByte()", "crystalHead", "crystalBack",
            "app.horn() && !juvenile", "app.armor() && !juvenile", "app.crystal() && !juvenile",
            "app.armor() && !juvenile, glowTint", "app.glow() && app.crystal() && !juvenile",
            'getChild("crystal_head")', 'getChild("crystal_back")', "RenderType.entityTranslucent(PARTS_TEXTURE)",
            "RenderType.entityCutoutNoCull(PARTS_TEXTURE)", "entityTranslucentEmissive(GLOW_TEXTURE)",
            "super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch)",
            "LayerDefinition.create(mesh, 64, 32)", "tint(app.crystalPrimary(), alpha)",
        ],
        "client/model/MutantSheepModel.java": [
            "GrowthStage", "app.stage()", "stage.alphaByte()", "boolean adult = stage == GrowthStage.ADULT",
            "showHorns && !juvenile", "app.crystal() && !juvenile", "app.crystal() && adult",
            "app.crystal() && woolVisible && !juvenile", "app.crystal() && woolVisible && adult",
            "showCrystalGlow && !juvenile", "showCrystalGlow && woolVisible && adult",
            "RenderType.entityTranslucent(PARTS_TEXTURE)", "RenderType.entityCutoutNoCull(PARTS_TEXTURE)",
            "entityTranslucentEmissive(GLOW_TEXTURE)", "LayerDefinition.create(mesh, 64, 32)",
            "tint(app.crystalPrimary(), alpha)", "tint(app.crystalAccent(), alpha)", "woolVisible = !entity.isSheared()",
        ],
    }
    uv_models = {}
    for rel, tokens in model_expectations.items():
        src = text_of(rel)
        for token in tokens:
            check(token in src, f"{rel} missing Stage 8 token {token}")
        check("super.renderToBuffer" in src and "renderAddons" in src, f"{rel} base/addon rendering wiring missing")
        audits = uv_audit(src, 64, 32)
        bad = [a for a in audits if not a["ok"]]
        check(not bad, f"{rel} UV out of 64x32 bounds: {bad[:3]}")
        uv_models[rel] = {"cubes_checked": len(audits), "out_of_bounds": len(bad)}
    checks["uv_audit"] = uv_models

    for rel in ["client/model/MutantChickenModel.java", "client/model/MutantCowModel.java",
                "client/model/MutantSheepModel.java"]:
        src = text_of(rel)
        for m in re.finditer(r'GeneCore\.rl\("textures/entity/([a-z0-9_]+)\.png"\)', src):
            check((assets / "textures/entity" / (m.group(1) + ".png")).is_file(),
                  f"{rel} references missing entity texture {m.group(1)}.png")
            im = Image.open(assets / "textures/entity" / (m.group(1) + ".png"))
            check(im.size == (64, 32), f"{m.group(1)}.png size {im.size} != (64, 32)")

    for rel, checks_tokens in {
        "client/renderer/MutantChickenRenderer.java": [
            "if (app.crystal() && app.stage() == GrowthStage.ADULT)", "CreatureTextures.CRYSTAL_CHICKEN",
            "CreatureTextures.skinFor", "MobAppearance.of(entity).bodyScale()"],
        "client/renderer/MutantCowRenderer.java": [
            "if (app.armor() && app.stage() == GrowthStage.ADULT)", "CreatureTextures.ARMORED_COW",
            "CreatureTextures.skinFor", "MobAppearance.of(entity).bodyScale()"],
        "client/renderer/MutantSheepRenderer.java": [
            "if (app.crystal() && app.stage() == GrowthStage.ADULT)", "CreatureTextures.CRYSTAL_SHEEP",
            "CreatureTextures.skinFor", "MobAppearance.of(entity).bodyScale()",
            "new MutantSheepFurLayer", "new MutantAddonLayer"],
        "client/renderer/MutantSheepFurLayer.java": [
            "if ((app.crystal() || app.armor()) && app.stage() == GrowthStage.ADULT)",
            "Stage 8", "MobAppearance.of(entity)"],
    }.items():
        src = text_of(rel)
        for token in checks_tokens:
            check(token in src, f"{rel} missing Stage 8 token {token}")

    scanner = text_of("items/PortableScannerItem.java")
    for token in ["GrowthSnapshot snapshot = GrowthSnapshot.capture(target, profile)", "player.isShiftKeyDown()",
                  "new ItemStack(ModItems.GROWTH_RECORD.get())", "ModDataComponents.GROWTH_SNAPSHOT.get()",
                  "player.getInventory().add(record)", "player.drop(record, false)",
                  "new GrowthInfoPayload(snapshot)", "PacketDistributor.sendToPlayer(serverPlayer",
                  "message.genecore.scanner.record_saved", "addCooldown(this, 15)",
                  "NaturalMutationService.isNaturalMutant(target)", "ResearchService.recordMutation(codex, gene.id())"]:
        check(token in scanner, f"PortableScannerItem missing Stage 8 token {token}")
    check(scanner.find("addCooldown(this, 15)") < scanner.find("GrowthSnapshot.capture(target, profile)"),
          "scanner growth snapshot should be built after existing codex scan/cooldown logic")
    check(scanner.find("new GrowthInfoPayload(snapshot)") > scanner.find("if (player.isShiftKeyDown())"),
          "chat/GUI branch ordering check in scanner")
    check("if (player.level().isClientSide)" in scanner, "scanner client-side early return missing")

    record_item = text_of("items/GrowthRecordItem.java")
    for token in ["extends Item", "ModDataComponents.GROWTH_SNAPSHOT.get()", "ClientHooks.openGrowthMonitor(snapshot)",
                  "level.isClientSide", "appendHoverText", "tooltip.genecore.growth_record.empty",
                  "tooltip.genecore.growth_record.species", "tooltip.genecore.growth_record.stage",
                  "tooltip.genecore.growth_record.origin", "tooltip.genecore.growth_record.open"]:
        check(token in record_item, f"GrowthRecordItem missing {token}")

    vial = text_of("items/MaturationVialItem.java")
    for token in ["MATURATION_TICKS = 4000", "USE_COOLDOWN_TICKS = 20", "mob.getAge() >= 0",
                  "GrowthSystem.isSupportedSpecies(mob.getType())", "mob.setAge(Math.min(0, mob.getAge() + MATURATION_TICKS))",
                  "GrowthSystem.syncIfChanged(serverLevel, mob)", "HAPPY_VILLAGER", "EXPERIENCE_ORB_PICKUP",
                  "player.getAbilities().instabuild", "stack.shrink(1)", "message.genecore.maturation.unsupported",
                  "message.genecore.maturation.adult", "message.genecore.maturation.success",
                  "InteractionResult.PASS", "appendHoverText"]:
        check(token in vial, f"MaturationVialItem missing {token}")
    check(vial.find("mob.getAge() >= 0") < vial.find("mob.setAge("),
          "maturation vial must reject adults before calling setAge")
    check(vial.find("stack.shrink(1)") > vial.find("if (mob.level() instanceof ServerLevel serverLevel)"),
          "maturation vial must consume only after successful server-side advance")

    screen = text_of("client/GrowthMonitorScreen.java")
    for token in ['GeneCore.rl("textures/gui/growth_monitor.png")', "W = 176", "H = 166", "isPauseScreen()",
                  "renderBackground(GuiGraphics graphics", "mouseClicked", "renderComponentTooltip",
                  "gui.genecore.growth_monitor.title", "gui.genecore.growth_monitor.tab_traits",
                  "gui.genecore.growth_monitor.tab_genes", "gui.genecore.growth_monitor.next",
                  "gui.genecore.growth_monitor.close", "gui.genecore.growth_monitor.no_traits",
                  "gui.genecore.growth_monitor.no_genes", "growth.genecore.gui.progress",
                  "growth.genecore.gui.percent", "growth.genecore.gui.page", "growth.genecore.gui.intensity",
                  "growth.genecore.gui.dominant", "growth.genecore.gui.recessive",
                  "growth.genecore.gui.gene_active", "growth.genecore.gui.gene_inactive",
                  "growth.genecore.gui.origin_tooltip", "stage.iconName()", "trait.iconTexture()",
                  "graphics.blit(TEXTURE", "graphics.fill(lx + 9, ty + 9", "graphics.fill(lx + 10, ty + 32",
                  "graphics.fill(lx + 73, ty + 34", "graphics.fill(lx + 74, ty + 62",
                  "graphics.fill(x0, y0, x1, y1", "final GrowthSnapshot snapshot"]:
        check(token in screen, f"GrowthMonitorScreen missing {token}")
    check("PacketDistributor" not in screen and "new ItemStack" not in screen,
          "GrowthMonitorScreen must be read-only (no packets / item fabrication)")
    check("this.onClose()" in screen, "GrowthMonitorScreen close button must call onClose")
    for baked in ["幼年", "亚成年", "成年", "特征", "基因", "关闭", "下页", "成长进度"]:
        check(baked not in screen, f"GrowthMonitorScreen contains hardcoded UI text {baked}")
    check("drawString(this.font, text" in screen or "drawString(this.font, clipped" in screen
          or "drawCenteredString" in screen, "screen text drawing missing")

    items = text_of("registry/ModItems.java")
    for token in ['GROWTH_RECORD', 'registerItem("growth_record"', 'GrowthRecordItem::new',
                  'MATURATION_VIAL', 'registerItem("maturation_vial"', 'MaturationVialItem::new',
                  'stacksTo(16)']:
        check(token in items, f"ModItems missing Stage 8 token {token}")
    for gui_icon in GUI_ONLY_ICONS:
        check(f'"{gui_icon}"' not in items, f"GUI-only icon {gui_icon} must not be registered as an item")
    creative = text_of("registry/ModCreativeTab.java")
    for token in ["ModItems.GROWTH_RECORD.get()", "ModItems.MATURATION_VIAL.get()"]:
        check(token in creative, f"ModCreativeTab missing {token}")

    gradle = (root / "build.gradle").read_text(encoding="utf-8")
    for token in ["stage8LogicTest", "com.genecore.GeneCoreStage8LogicTest", "stage8LogicTest"]:
        check(token in gradle, f"build.gradle missing {token}")
    test_file = root / "src/test/java/com/genecore/GeneCoreStage8LogicTest.java"
    check(test_file.is_file(), "missing GeneCoreStage8LogicTest.java")
    if test_file.is_file():
        test_src = test_file.read_text(encoding="utf-8")
        for token in ["GrowthStage.fromAge(-24000)", "GrowthStage.fromAge(-8000)", "GrowthStage.fromAge(0)",
                      "newborn progress 0%", "scaleCoreBonus", "PhenotypeTrait.values().length",
                      "GrowthSnapshot.CODEC", "GrowthSnapshot.STREAM_CODEC",
                      "MaturationVialItem.MATURATION_TICKS", "GrowthSystem.growthPercent"]:
            check(token in test_src, f"Stage 8 test missing {token}")
    # No forbidden launch tasks anywhere in Stage 8 commands/files.
    for rel in REQUIRED_CLASSES:
        src = text_of(rel)
        for forbidden in ["runClient", "runServer", "runGameTestServer", "Minecraft.getInstance()"]:
            if rel == "client/GrowthMonitorScreen.java" and forbidden == "Minecraft.getInstance()":
                continue
            check(forbidden not in src, f"{rel} contains forbidden launch/client token {forbidden}")

    # Static summary facts.
    jar_dir = root / "build/libs"
    jars = []
    if jar_dir.is_dir():
        for jf in sorted(jar_dir.glob("*.jar")):
            jars.append({"name": jf.name, "size": jf.stat().st_size, "mtime": jf.stat().st_mtime})
    checks["source_wiring"] = {
        "required_classes": len(REQUIRED_CLASSES),
        "stage8_lang_keys": len(STAGE8_LANG_KEYS),
        "stage8_used_lang_keys": len(used_all),
        "supported_species": SPECIES_SUPPORTED,
        "existing_jars_not_stage8_deliverable": jars,
    }
    report = {"stage": 8, "errors": errors, "error_count": len(errors), "checks": checks,
              "note": "Static check only; compile/test results are recorded separately. Does not prove in-game "
                      "rendering, animation, saving or multiplayer behavior. Minecraft was not launched and no JAR was built."}
    out = args.json_out
    if out:
        out_path = Path(out)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"errors": errors, "error_count": len(errors), "texture_count": len(tex_report),
                      "uv_audit": uv_models, "lang": checks["lang"], "json_files_parsed": checks["json_files_parsed"],
                      "source_wiring": checks["source_wiring"]}, ensure_ascii=False))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())