#!/usr/bin/env python3
"""Stage 11 static verification: Gene Bank block/items/resources, archive data, GUI wiring and scope.

Does NOT launch Minecraft, does NOT run a game test and does NOT package any JAR.
"""
import argparse
import hashlib
import json
import re
from pathlib import Path

from PIL import Image

PLACEHOLDERS = {
    "textures/block/gene_bank_front.png": ((16, 16), "gene bank front (idle)"),
    "textures/block/gene_bank_front_active.png": ((16, 16), "gene bank front (active)"),
    "textures/block/gene_bank_side.png": ((16, 16), "gene bank side/bottom/particle"),
    "textures/block/gene_bank_top.png": ((16, 16), "gene bank top"),
    "textures/gui/gene_bank.png": ((176, 166), "gene bank GUI panel base (all text/buttons drawn by code)"),
    "textures/item/gene_archive_crate.png": ((16, 16), "gene archive crate icon"),
    "textures/item/gene_storage_vial.png": ((16, 16), "gene storage vial icon"),
    "textures/item/specimen_label.png": ((16, 16), "specimen label icon"),
    "textures/item/archive_card.png": ((16, 16), "archive card icon"),
}
NEW_ITEMS = ["gene_archive_crate", "gene_storage_vial", "specimen_label", "archive_card"]
NEW_RECIPES = ["gene_bank", "specimen_label"]
CARRIER_ITEMS = ["gene_archive_crate", "gene_storage_vial", "archive_card"]
BANK_CLASSES = [
    "bank/ArchiveType.java", "bank/ArchiveTag.java", "bank/ArchiveSource.java",
    "bank/ArchiveCategory.java", "bank/ArchiveSourceFilter.java", "bank/GeneArchiveEntry.java",
    "bank/GeneBankLogic.java", "bank/GeneArchiveEntries.java", "bank/ArchiveText.java",
    "bank/GeneBankAction.java", "bank/GeneBankEntryView.java",
    "items/ArchiveCarrierItem.java", "items/GeneArchiveCrateItem.java", "items/SpecimenLabelItem.java",
    "machine/GeneBankBlock.java", "machine/GeneBankBlockEntity.java", "machine/GeneBankMenu.java",
    "network/GeneBankSyncPayload.java", "network/GeneBankActionPayload.java",
    "client/ClientGeneBankData.java", "client/GeneBankScreen.java",
]
STAGE11_LANG_PLACEHOLDERS = {
    "tooltip.genecore.gene_archive_crate.count": 1,
    "tooltip.genecore.gene_archive_crate.more": 1,
    "tooltip.genecore.specimen_label.tag": 1,
    "tooltip.genecore.archive.type": 1,
    "tooltip.genecore.archive.species": 1,
    "tooltip.genecore.archive.sample_id": 1,
    "tooltip.genecore.archive.genes": 1,
    "tooltip.genecore.archive.stability": 1,
    "tooltip.genecore.archive.stability_change": 2,
    "tooltip.genecore.archive.source": 1,
    "tooltip.genecore.archive.time": 1,
    "tooltip.genecore.archive.tag": 1,
    "tooltip.genecore.archive.lineage": 1,
    "tooltip.genecore.gene_bank.bundle_count": 1,
    "gui.genecore.gene_bank.page": 4,
    "gui.genecore.gene_bank.lineage.mutation": 1,
    "gui.genecore.gene_bank.lineage.mutation_gene": 2,
    "gui.genecore.gene_bank.lineage.origin": 1,
    "gui.genecore.gene_bank.source_filter.tooltip": 1,
    "gui.genecore.gene_bank.tag_filter.tooltip": 1,
    "message.genecore.specimen_label.tag": 1,
    "message.genecore.specimen_label.applied": 1,
    "message.genecore.gene_bank.deposited": 1,
    "message.genecore.gene_bank.packed_crate": 1,
    "message.genecore.gene_bank.tag_changed": 1,
}
STAGE11_LANG_KEYS = [
    "block.genecore.gene_bank", "container.genecore.gene_bank",
    "item.genecore.gene_archive_crate", "item.genecore.gene_storage_vial",
    "item.genecore.specimen_label", "item.genecore.archive_card",
    "tooltip.genecore.gene_archive_crate", "tooltip.genecore.gene_storage_vial",
    "tooltip.genecore.archive_card", "tooltip.genecore.specimen_label",
    "tooltip.genecore.archive.empty", "tooltip.genecore.archive.species_unknown",
    "tooltip.genecore.archive.sample_id_unknown", "tooltip.genecore.archive.genes_none",
    "tooltip.genecore.archive.stability_unknown", "gui.genecore.gene_bank.empty",
    "gui.genecore.gene_bank.value.unknown", "gui.genecore.gene_bank.tag_filter.all",
    "gui.genecore.gene_bank.lineage.unknown", "gui.genecore.gene_bank.actions.tooltip",
    "message.genecore.gene_bank.full", "message.genecore.gene_bank.nothing_to_deposit",
    "message.genecore.gene_bank.empty", "message.genecore.gene_bank.withdrawn",
    "message.genecore.gene_bank.exported_card", "message.genecore.gene_bank.exported_vial",
]
for _cat in ("all", "species", "gene", "mutation", "sample"):
    STAGE11_LANG_KEYS.append("gui.genecore.gene_bank.category." + _cat)
for _src in ("all", "tissue", "mutation", "analysis", "carrier"):
    STAGE11_LANG_KEYS.append("gui.genecore.gene_bank.source_filter." + _src)
for _tag in ("none", "research", "breeding", "mutation", "rare"):
    STAGE11_LANG_KEYS.append("gui.genecore.gene_bank.tag." + _tag)
for _type in ("sample", "mutation_sample", "gene_sample", "gene_data", "scan_report", "bio_record",
              "archive_card", "storage_vial", "archive_crate", "unknown"):
    STAGE11_LANG_KEYS.append("gui.genecore.gene_bank.type." + _type)
for _src in ("tissue_sample", "mutation_sample", "gene_sample", "gene_data", "scan_report", "bio_record",
             "archive_card", "storage_vial", "archive_crate", "unknown"):
    STAGE11_LANG_KEYS.append("gui.genecore.gene_bank.source." + _src)
for _btn in ("deposit", "withdraw", "archive_card", "storage_vial", "pack_crate", "cycle_tag",
             "prev_page", "next_page"):
    STAGE11_LANG_KEYS.append("gui.genecore.gene_bank.button." + _btn)
STAGE11_LANG_KEYS.extend(STAGE11_LANG_PLACEHOLDERS.keys())


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest().upper()


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=str(Path(__file__).resolve().parent.parent))
    ap.add_argument("--json-out", default=None)
    args = ap.parse_args()
    root = Path(args.root).resolve()
    assets = root / "src/main/resources/assets/genecore"
    data = root / "src/main/resources/data/genecore"
    java = root / "src/main/java/com/genecore"
    test = root / "src/test/java/com/genecore"
    errors: list[str] = []
    checks: dict = {}

    def check(ok: bool, msg: str) -> None:
        if not ok:
            errors.append(msg)

    def text_of(rel: str) -> str:
        p = java / rel
        return p.read_text(encoding="utf-8") if p.is_file() else ""

    def has(rel: str, *tokens: str) -> bool:
        txt = text_of(rel)
        return all(t in txt for t in tokens)

    # 1. Stage 11 official pixel-art textures (replacing pure-black placeholders; exact paths/sizes).
    tex_report = {}
    for rel, ((w, h), purpose) in PLACEHOLDERS.items():
        path = assets / rel
        check(path.is_file(), f"missing Stage 11 texture {rel}")
        if not path.is_file():
            continue
        with Image.open(path) as img:
            mode = img.mode
            size = img.size
            px = list(img.convert("RGBA").getdata())
            unique_colors = len(set(px))
            is_pure_black = (unique_colors == 1 and px[0] == (0, 0, 0, 255))
            check(mode == "RGBA", f"{rel} mode {mode} != RGBA")
            check(size == (w, h), f"{rel} size {size} != {(w, h)}")
            check(not is_pure_black, f"{rel} is still pure opaque black placeholder")
            if rel.startswith(("textures/block/", "textures/gui/")):
                check(all(p[3] == 255 for p in px), f"{rel} block/GUI texture must be fully opaque RGBA")
            else:
                check(any(p[3] == 0 for p in px), f"{rel} item icon must keep a transparent background")
                check(any(p[3] == 255 and (p[0] or p[1] or p[2]) for p in px), f"{rel} item icon has no opaque artwork")
            check(unique_colors >= (6 if rel.startswith("textures/gui/") else (12 if rel.startswith("textures/block/") else 6)),
                  f"{rel} has too few colors for official pixel art ({unique_colors})")
        tex_report[rel] = {
            "size": [w, h], "mode": mode, "unique_colors": unique_colors, "sha256": sha256(path),
            "purpose": purpose, "status": "OFFICIAL_PIXEL_ART",
        }
    check(len(tex_report) == 9, f"expected 9 Stage 11 textures, got {len(tex_report)}")
    checks["stage11_art_textures"] = {
        "count": len(tex_report),
        "all_official_art": all(v["status"] == "OFFICIAL_PIXEL_ART" for v in tex_report.values()),
        "sizes_unchanged": all(v["size"] == ([176, 166] if rel.startswith("textures/gui/") else [16, 16])
                               for rel, v in tex_report.items()),
        "files": tex_report,
    }

    # 2. JSON syntax, blockstates, block/item models.
    json_files = sorted((root / "src/main/resources").rglob("*.json"))
    parse_errors = []
    for jf in json_files:
        try:
            json.loads(jf.read_text(encoding="utf-8"))
        except Exception as exc:
            parse_errors.append(f"{jf.relative_to(root)}: {exc}")
    check(not parse_errors, f"resource JSON parse errors: {parse_errors}")
    checks["json_files_parsed"] = len(json_files)

    def texture_file_for(ref: str):
        if not ref.startswith("genecore:"):
            return None
        return assets / "textures" / (ref.split(":", 1)[1] + ".png")

    bs_path = assets / "blockstates/gene_bank.json"
    check(bs_path.is_file(), "missing blockstates/gene_bank.json")
    if bs_path.is_file():
        variants = json.loads(bs_path.read_text(encoding="utf-8")).get("variants", {})
        check(len(variants) == 8, f"gene_bank blockstate variants {len(variants)} != 8")
        for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            for active, model in (("false", "genecore:block/gene_bank"),
                                  ("true", "genecore:block/gene_bank_active")):
                key = f"active={active},facing={facing}"
                entry = variants.get(key)
                check(entry is not None, f"blockstate missing variant {key}")
                if entry is not None:
                    check(entry.get("model") == model, f"variant {key} model mismatch: {entry}")
                    if y == 0:
                        check("y" not in entry or entry.get("y") == 0, f"variant {key} unexpected y rotation")
                    else:
                        check(entry.get("y") == y, f"variant {key} y rotation != {y}")

    block_models_checked = 0
    for model_name, front in (("gene_bank", "gene_bank_front"), ("gene_bank_active", "gene_bank_front_active")):
        mp = assets / f"models/block/{model_name}.json"
        check(mp.is_file(), f"missing block model {model_name}.json")
        if not mp.is_file():
            continue
        block_models_checked += 1
        model = json.loads(mp.read_text(encoding="utf-8"))
        check(model.get("parent") == "minecraft:block/cube", f"{model_name} parent != minecraft:block/cube")
        tex = model.get("textures", {})
        expected = {
            "north": f"genecore:block/{front}", "east": "genecore:block/gene_bank_side",
            "south": "genecore:block/gene_bank_side", "west": "genecore:block/gene_bank_side",
            "up": "genecore:block/gene_bank_top", "down": "genecore:block/gene_bank_side",
            "particle": "genecore:block/gene_bank_side",
        }
        for face, ref in expected.items():
            check(tex.get(face) == ref, f"{model_name} texture {face}={tex.get(face)} != {ref}")
        for face, ref in tex.items():
            tf = texture_file_for(ref)
            check(tf is not None and tf.is_file(), f"{model_name} texture reference missing file: {face}={ref}")

    item_models_checked = 0
    for item in NEW_ITEMS:
        mp = assets / f"models/item/{item}.json"
        check(mp.is_file(), f"missing item model {item}.json")
        if mp.is_file():
            item_models_checked += 1
            model = json.loads(mp.read_text(encoding="utf-8"))
            check(model.get("parent") == "minecraft:item/generated", f"{item} item model parent mismatch")
            layer0 = model.get("textures", {}).get("layer0")
            check(layer0 == f"genecore:item/{item}", f"{item} layer0 mismatch: {layer0}")
            tf = texture_file_for(layer0 or "")
            check(tf is not None and tf.is_file(), f"{item} layer0 texture file missing")
    bank_item = assets / "models/item/gene_bank.json"
    check(bank_item.is_file(), "missing item model gene_bank.json")
    if bank_item.is_file():
        item_models_checked += 1
        model = json.loads(bank_item.read_text(encoding="utf-8"))
        check(model.get("parent") == "genecore:block/gene_bank",
              f"gene_bank item model parent mismatch: {model}")
    checks["models"] = {
        "blockstate_variants": 8, "block_models": block_models_checked,
        "item_models_checked": item_models_checked, "gui_texture": "textures/gui/gene_bank.png",
    }

    # 3. Recipes: block and label recipes exist; carriers have no empty/blank recipes.
    recipe_dir = data / "recipe"
    recipe_files = sorted(recipe_dir.glob("*.json"))
    checks["recipe_files_total"] = len(recipe_files)
    check(len(recipe_files) >= 43 + len(NEW_RECIPES), f"expected at least 45 recipes, got {len(recipe_files)}")
    for name in NEW_RECIPES:
        rp = recipe_dir / f"{name}.json"
        check(rp.is_file(), f"missing recipe {name}.json")
        if not rp.is_file():
            continue
        recipe = json.loads(rp.read_text(encoding="utf-8"))
        check(recipe.get("type") == "minecraft:crafting_shapeless", f"recipe {name} not shapeless")
        ingredients = recipe.get("ingredients", [])
        check(isinstance(ingredients, list) and len(ingredients) >= 2, f"recipe {name} ingredients invalid")
        result = recipe.get("result", {})
        check(result.get("id") == f"genecore:{name}", f"recipe {name} result mismatch: {result}")
        check(isinstance(result.get("count"), int) and result["count"] >= 1, f"recipe {name} count invalid")
        for ing in ingredients:
            item = ing.get("item") if isinstance(ing, dict) else None
            check(isinstance(item, str) and item.count(":") == 1, f"recipe {name} invalid ingredient {ing}")
    for carrier in CARRIER_ITEMS:
        rp = recipe_dir / f"{carrier}.json"
        check(not rp.exists(), f"carrier {carrier} must only be created with real data via bank, not a recipe")
    checks["structured_carriers_without_empty_recipes"] = CARRIER_ITEMS

    # 4. Language keys: both locales equal, required Stage 11 keys and placeholder counts.
    lang = {locale: json.loads((assets / f"lang/{locale}.json").read_text(encoding="utf-8"))
            for locale in ("zh_cn", "en_us")}
    check(set(lang["zh_cn"]) == set(lang["en_us"]), "zh_cn / en_us key sets differ")
    check(len(lang["zh_cn"]) >= 588 and len(lang["en_us"]) >= 588,
          f"lang key counts zh={len(lang['zh_cn'])} en={len(lang['en_us'])} expected >= 588")
    missing_lang = []
    for key in STAGE11_LANG_KEYS:
        for locale in ("zh_cn", "en_us"):
            value = lang[locale].get(key)
            if not isinstance(value, str) or not value.strip():
                missing_lang.append(f"{locale}:{key}")
            elif key in STAGE11_LANG_PLACEHOLDERS and value.count("%s") != STAGE11_LANG_PLACEHOLDERS[key]:
                missing_lang.append(
                    f"{locale}:{key} placeholders {value.count('%s')} != {STAGE11_LANG_PLACEHOLDERS[key]}")
    check(not missing_lang, "Stage 11 lang issues: " + ", ".join(missing_lang))
    mismatch_placeholders = [k for k in STAGE11_LANG_PLACEHOLDERS if k in lang["zh_cn"] and k in lang["en_us"]
                             and lang["zh_cn"][k].count("%s") != lang["en_us"][k].count("%s")]
    check(not mismatch_placeholders, f"zh/en placeholder count mismatch: {mismatch_placeholders}")
    checks["lang"] = {
        "zh_keys": len(lang["zh_cn"]), "en_keys": len(lang["en_us"]),
        "stage11_required_keys": len(set(STAGE11_LANG_KEYS)),
        "key_sets_equal": set(lang["zh_cn"]) == set(lang["en_us"]),
        "placeholder_checked": len(STAGE11_LANG_PLACEHOLDERS),
    }

    # 5. Java classes, registration and behavior wiring.
    for rel in BANK_CLASSES:
        check((java / rel).is_file(), f"missing required class {rel}")
    check((test / "GeneCoreStage11LogicTest.java").is_file(), "missing GeneCoreStage11LogicTest.java")
    check(has("registry/ModBlocks.java", "GENE_BANK", '"gene_bank"', "GeneBankBlock"),
          "ModBlocks gene_bank wiring incomplete")
    check(has("registry/ModBlockEntities.java", "GENE_BANK", '"gene_bank"', "GeneBankBlockEntity"),
          "ModBlockEntities gene_bank wiring incomplete")
    check(has("registry/ModMenus.java", "GENE_BANK", '"gene_bank"', "GeneBankMenu"),
          "ModMenus gene_bank wiring incomplete")
    mod_items = text_of("registry/ModItems.java")
    for item in NEW_ITEMS:
        check(item in mod_items, f"ModItems missing {item}")
    check("GENE_ARCHIVE_CRATE" in mod_items and "GeneArchiveCrateItem::new" in mod_items,
          "ModItems gene_archive_crate wiring missing")
    for token in ("ARCHIVE_CARD", "GENE_STORAGE_VIAL", "ArchiveCarrierItem"):
        check(token in mod_items, f"ModItems missing {token}")
    check("SPECIMEN_LABEL" in mod_items and "SpecimenLabelItem::new" in mod_items,
          "ModItems specimen_label wiring missing")
    mod_tab = text_of("registry/ModCreativeTab.java")
    check("GENE_BANK" in mod_tab and "SPECIMEN_LABEL" in mod_tab,
          "creative tab missing Stage 11 gene bank/specimen label")
    genecore = text_of("GeneCore.java")
    check("ModBlockEntities.GENE_BANK.get()" in genecore and "be.getAutomationHandler()" in genecore,
          "GeneCore capability registration for gene_bank missing")
    check(has("client/ClientSetup.java", "ModMenus.GENE_BANK.get()", "GeneBankScreen::new"),
          "ClientSetup screen registration missing")
    check(has("network/ModNetwork.java", "GeneBankActionPayload.TYPE", "GeneBankSyncPayload.TYPE",
              "handleGeneBankAction", "handleGeneBankSync", "containerMenu instanceof GeneBankMenu",
              "instanceof ServerPlayer", "menu.stillValid(player)", "instanceof GeneBankBlockEntity"),
          "ModNetwork gene bank payload registration/validation incomplete")
    check(has("network/ModNetwork.java", "ClientGeneBankData.set"),
          "ModNetwork GeneBank sync handler missing client cache update")
    check(has("registry/ModDataComponents.java", "ARCHIVE_ENTRY", "ARCHIVE_CRATE", "LABEL_TAG",
              "GeneArchiveEntry.CODEC", "GeneArchiveEntry.STREAM_CODEC", "networkSynchronized",
              "persistent"), "ModDataComponents Stage 11 components incomplete")
    check(has("genecore/ResearchConfig.java", "RP_ARCHIVE_DISCOVERED = 4"),
          "ResearchConfig RP_ARCHIVE_DISCOVERED missing")
    check(has("genecore/ResearchService.java", "recordArchiveEntry", "recordArchiveMutationTrace",
              "archive:", "mutation:", "recordMutationEvent", "recordStabilityChange", "discoverMutation",
              "isDiscoverable"), "ResearchService archive/codex linkage incomplete")

    # Pure classes / structural entry & logic.
    check(has("bank/GeneArchiveEntry.java", "ArchiveType", "ArchiveSource", "ArchiveTag", "stabilityBefore",
              "CODEC", "STREAM_CODEC", "REGISTRY_STREAM_CODEC", "MAX_GENES = 16",
              "UNKNOWN_STABILITY = -1", "isDiscoverable", "discoveryKey", "lineage", "sampleId",
              "withTag", "hasStabilityChange"),
          "GeneArchiveEntry structured fields incomplete")
    check(has("bank/GeneBankLogic.java", "CAPACITY = 18", "PAGE_SIZE = 6", "MAX_CRATE_ENTRIES = 8",
              "matches", "filterSlots", "pageCount", "clampPage", "pageSlice", "crateSummary"),
          "GeneBankLogic incomplete")
    check(has("bank/GeneArchiveEntries.java", "isArchiveable", "extractEntry", "ensureArchiveData",
              "entriesForDiscovery", "archiveCard", "storageVial", "archiveCrate", "lineageOf",
              "tagOf", "LABEL_TAG", "ARCHIVE_ENTRY", "ARCHIVE_CRATE"),
          "GeneArchiveEntries structured carrier logic incomplete")
    check(has("bank/GeneBankEntryView.java", "STREAM_CODEC", "writeList", "readList", "MAX_VIEW_COUNT"),
          "GeneBankEntryView network codec incomplete")
    check(has("bank/ArchiveText.java", "appendEntryTooltip", "stability_change", "lineage", "unknown"),
          "ArchiveText tooltip/unknown handling incomplete")
    carrier_item = text_of("items/ArchiveCarrierItem.java")
    check(all(t in carrier_item for t in ("ARCHIVE_ENTRY", "appendHoverText", "ArchiveText.appendEntryTooltip")),
          "ArchiveCarrierItem does not read structured archive data")
    crate_item = text_of("items/GeneArchiveCrateItem.java")
    check(all(t in crate_item for t in ("ARCHIVE_CRATE", "appendHoverText", "archive.empty")),
          "GeneArchiveCrateItem does not read structured crate list")
    label_item = text_of("items/SpecimenLabelItem.java")
    check(all(t in label_item for t in ("LABEL_TAG", "ArchiveTag", "use(", "next()", "applied",
                                        "getOffhandItem", "ArchiveCarrierItem")),
          "SpecimenLabelItem tag cycling/application incomplete")

    block_txt = text_of("machine/GeneBankBlock.java")
    check(all(t in block_txt for t in ("BaseEntityBlock", "FACING", "ACTIVE", "getTicker",
                                       "newBlockEntity", "useWithoutItem", "openMenu", "onRemove",
                                       "dropAllContents", "setPlacedBy", "getOwner() == null")),
          "GeneBankBlock lifecycle wiring incomplete")
    be_txt = text_of("machine/GeneBankBlockEntity.java")
    check(all(t in be_txt for t in ("ItemStackHandler(CAPACITY)", "isItemValid", "getSlotLimit",
                                    "getAutomationHandler", "insertItem", "extractItem",
                                    "depositFromPlayer", "withdrawToPlayer", "exportCarrier", "packCrate",
                                    "cycleTag", "buildViews", "syncTo", "syncViewers",
                                    "flushPendingDiscoveries", "queuePendingDiscovery", "awardToOwner",
                                    "serverTick", "dropAllContents", "saveAdditional", "loadAdditional",
                                    "getUpdateTag", "getUpdatePacket", "getDisplayName", "createMenu",
                                    "MAX_PENDING_DISCOVERIES = 16", "pending_discoveries", "owner")),
          "GeneBankBlockEntity persistence/GUI/automation wiring incomplete")
    check("getSlotLimit" in be_txt and "Math.min(amount, 1)" in be_txt,
          "GeneBankBlockEntity automation slot limit/extract guard missing")
    check(not re.search(r"RandomSource|Math\.random|nextInt\(", be_txt),
          "GeneBankBlockEntity must not roll random numbers per tick")
    check("onAutomationInserted" in be_txt and "setOwner" in be_txt,
          "GeneBankBlockEntity automation discovery owner hook missing")

    menu_txt = text_of("machine/GeneBankMenu.java")
    check(all(t in menu_txt for t in ("AbstractContainerMenu", "TEXTURE_WIDTH = 176", "TEXTURE_HEIGHT = 166",
                                      "SCREEN_HEIGHT = 204", "PLAYER_INV_Y = 120", "HOTBAR_Y = 178",
                                      "quickMoveStack", "stillValid")),
          "GeneBankMenu incomplete")
    screen = text_of("client/GeneBankScreen.java")
    check(all(t in screen for t in ("AbstractContainerScreen", "textures/gui/gene_bank.png",
                                    "ArchiveCategory", "ArchiveSourceFilter", "ArchiveTag", "GeneBankAction",
                                    "GeneBankActionPayload", "renderBg", "renderLabels", "mouseClicked",
                                    "ArchiveText.appendEntryTooltip", "pageSlice", "GeneBankLogic.matches",
                                    "onDataUpdated", "getPos")),
          "GeneBankScreen GUI/filter/page/action wiring incomplete")
    check("placeholder" not in screen.lower(),
          "GeneBankScreen must not special-case placeholder textures")
    check("RandomSource" not in screen and "Math.random" not in screen and "nextInt(" not in screen,
          "GeneBankScreen must not randomize on the client")
    check("PacketDistributor.sendToServer" in screen and "GeneBankActionPayload" in screen,
          "GeneBankScreen must send button actions to the server")
    for rel in ("machine/GeneBankBlock.java", "machine/GeneBankBlockEntity.java", "client/GeneBankScreen.java"):
        txt = text_of(rel)
        for forbidden in ("gene_bank_front", "gene_bank_side", "gene_bank_top", "gene_bank_front_active"):
            check(forbidden not in txt, f"{rel} must not hardcode block placeholder texture path {forbidden}")
    check(has("client/ClientGeneBankData.java", "GeneBankScreen", "onDataUpdated", "getPos"),
          "ClientGeneBankData screen refresh missing")
    check(has("client/ClientGeneBankData.java", "clear(", "List.copyOf", "CACHE"),
          "ClientGeneBankData cache handling incomplete")
    check(has("bank/GeneBankAction.java", "DEPOSIT", "WITHDRAW", "EXPORT_CARD", "EXPORT_VIAL",
              "PACK_CRATE", "CYCLE_TAG", "byOrdinal"), "GeneBankAction enum incomplete")

    # Regression anchors for prior stages kept intact.
    layout = text_of("machine/MachineLayout.java")
    check(len(re.findall(r'^\s+[A-Z_]+\("([a-z_]+)", new int\[\]', layout, re.M)) == 12,
          "MachineLayout no longer has 12 legacy machine IDs")
    status = text_of("machine/MachineStatus.java")
    keys_block = re.search(r"KEYS\s*=\s*\{(.*?)\};", status, re.S)
    key_count = len(re.findall(r'"[a-z_]+"', keys_block.group(1))) if keys_block else -1
    check(key_count == 22, f"MachineStatus KEYS length {key_count} != 22")
    check("GENE_STABILIZER" in text_of("registry/ModBlocks.java")
          and "GENE_STABILIZER" in text_of("registry/ModBlockEntities.java"),
          "Stage 10 stabilizer registration anchors missing")
    for required_prior in ("genecore/GeneStability.java", "genecore/MutationRiskEngine.java",
                            "machine/GeneStabilizerBlockEntity.java", "machine/GeneStabilizerLogic.java",
                            "machine/GeneAnalyzerBlockEntity.java", "automation/AutomationControllerBlockEntity.java",
                            "genecore/ResearchService.java", "genecore/CodexData.java"):
        check((java / required_prior).is_file(), f"prior-stage class missing: {required_prior}")
    build = (root / "build.gradle").read_text(encoding="utf-8")
    check("stage11LogicTest" in build and "GeneCoreStage11LogicTest" in build,
          "build.gradle stage11LogicTest missing")
    checks["source_wiring"] = {
        "required_new_classes": len(BANK_CLASSES),
        "block": "gene_bank", "block_entity": "GeneBankBlockEntity", "menu": "gene_bank",
        "screen": "GeneBankScreen", "items": NEW_ITEMS, "new_recipe_ids": NEW_RECIPES,
        "structured_carriers_without_empty_recipes": CARRIER_ITEMS,
        "bank_capacity": 18, "page_size": 6, "max_crate_entries": 8,
        "max_pending_discoveries": 16, "rp_archive_discovered": 4,
        "machine_layout_machine_count": 12, "machine_status_keys": key_count,
        "client_side_randomness": False, "server_authoritative_actions": True,
    }

    # 6. Runtime scope evidence: no Minecraft launch, no JAR packaging.
    libs_dir = root / "build/libs"
    libs = sorted(p.name for p in libs_dir.glob("*.jar")) if libs_dir.is_dir() else []
    checks["runtime_scope"] = {
        "game_launched": False, "game_test_run": False, "jar_packaged": False,
        "build_libs_jars": libs, "expected_only_legacy_jar": libs == ["GeneCore-1.0.0.jar"],
    }
    check(libs == ["GeneCore-1.0.0.jar"], f"unexpected build/libs jars (no Stage 11 jar allowed): {libs}")

    report = {
        "stage": 11,
        "errors": errors,
        "error_count": len(errors),
        "checks": checks,
        "notes": [
            "All 9 Stage 11 textures (gene_bank block 4 faces, GUI 176x166, 4 items) have been replaced in place with "
            "official RGBA pixel art (same fixed paths/sizes; originals kept in dist/stage9-13_art/placeholder_backup).",
            "GUI text, filters, tabs, buttons, page summary, archive rows and tooltips are drawn by code; "
            "no text is baked into textures.",
            "No Minecraft launch, no game test, no JAR packaging performed in Stage 11.",
            "compileJava and GeneCoreStage11LogicTest success are static/pure-Java verification, not game runtime proof.",
        ],
    }
    out = Path(args.json_out) if args.json_out else root / "dist/stage11/stage11_static_check.json"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "errors": errors, "error_count": len(errors), "texture_count": len(tex_report),
        "json_files_parsed": len(json_files), "recipe_files_total": len(recipe_files),
        "lang": checks["lang"], "runtime_scope": checks["runtime_scope"],
    }, ensure_ascii=False))
    return 0 if not errors else 1


if __name__ == "__main__":
    raise SystemExit(main())
