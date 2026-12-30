#!/bin/sh
# Remove only the duplicate game_run_keeps_rules entries introduced in the
# general string tables. The dedicated game_balance_strings.xml files remain
# the single source of truth. Safe to run more than once.
set -eu

python3 - <<'PY'
from pathlib import Path
import re
import xml.etree.ElementTree as ET

root = Path("android/app/src/main/res")
remove_from = [
    root / "values" / "strings.xml",
    root / "values-ar" / "strings.xml",
]
key = "game_run_keeps_rules"
pattern = re.compile(
    rf'<string\b(?=[^>]*\bname=["\']{re.escape(key)}["\'])[^>]*>.*?</string>',
    re.DOTALL,
)

for path in remove_from:
    if not path.is_file():
        raise SystemExit(f"Required resource file is missing: {path}")
    original = path.read_text(encoding="utf-8")
    updated, removed = pattern.subn("", original)
    if removed > 1:
        raise SystemExit(f"Refusing ambiguous cleanup: found {removed} copies in {path}")
    if removed == 1:
        ET.fromstring(updated)  # Validate XML before writing it back.
        path.write_text(updated, encoding="utf-8")
        print(f"Removed {key} duplicate from {path}")
    else:
        print(f"Already clean: {path}")

# Confirm the dedicated resource file remains the only definition for each
# language. This also makes the script idempotent and catches partial patches.
for directory in (root / "values", root / "values-ar"):
    definitions = []
    for xml_path in sorted(directory.glob("*.xml")):
        try:
            tree = ET.parse(xml_path)
        except ET.ParseError as exc:
            raise SystemExit(f"Invalid XML in {xml_path}: {exc}")
        for element in tree.getroot():
            if element.tag == "string" and element.attrib.get("name") == key:
                definitions.append(xml_path)
    expected = directory / "game_balance_strings.xml"
    if definitions != [expected]:
        rendered = ", ".join(str(p) for p in definitions) or "none"
        raise SystemExit(
            f"Expected exactly one {key} definition in {expected}; found: {rendered}"
        )
    print(f"Verified unique {key} resource in {directory}")
PY
