"""Appends the Stage 21 sample tube language keys to both lang files (idempotent)."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LANG = ROOT / "src/main/resources/assets/genecore/lang"
TOOLS = ROOT / "tools"

for code, add_file in [("en_us", "stage21_sample_tubes_lang_en.json"),
                       ("zh_cn", "stage21_sample_tubes_lang_zh.json")]:
    target = LANG / f"{code}.json"
    with target.open("r", encoding="utf-8") as f:
        data = json.load(f)
    with (TOOLS / add_file).open("r", encoding="utf-8") as f:
        add = json.load(f)
    before = len(data)
    data.update(add)
    with target.open("w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print(code, before, "->", len(data), "(+%d)" % (len(data) - before))
