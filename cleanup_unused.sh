#!/bin/sh
# Edits the current files in place, so nothing added by other patches is replaced.
set -e
python3 - <<'PY'
import pathlib, re, sys

root = pathlib.Path('android/app/src/main/java/com/biasnil/audioforge')

def load(p):
    raw = p.read_bytes().decode('utf-8')
    return raw.replace('\r\n', '\n'), '\r\n' in raw

def save(p, s, crlf):
    p.write_bytes((s.replace('\n', '\r\n') if crlf else s).encode('utf-8'))

# 1. The 3D glass setting: add whichever of field, load and save is missing.
p = root / 'data/AppStore.kt'
s, crlf = load(p)
parts = [
    (r'\bval glass3d\b', r'^([ \t]*)val rayQuality\b.*\n', 'val glass3d: Boolean = false,'),
    (r'\bglass3d = root\.', r'^([ \t]*)rayQuality = root\..*\n', 'glass3d = root.optBoolean("glass3d", false),'),
    (r'put\("glass3d"', r'^([ \t]*)\.put\("rayQuality".*\n', '.put("glass3d", settings.glass3d)'),
]
for present, anchor, line in parts:
    if re.search(present, s):
        continue
    s, n = re.subn(anchor, lambda m: m.group(0) + m.group(1) + line + '\n', s, flags=re.M)
    if n != 1:
        sys.exit('AppStore.kt: could not place: ' + line)
    print('AppStore.kt: added', line)
save(p, s, crlf)

# 2. The settings restyle: only swaps blocks that match the old style exactly.
p = root / 'ui/SettingsControls.kt'
s, crlf = load(p)
pairs = [
    ('internal fun settingsSurface(): Modifier {\n    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f\n    val shape = RoundedCornerShape(22.dp)\n    val glassFill = Brush.verticalGradient(\n        listOf(\n            Color.White.copy(alpha = if (dark) 0.10f else 0.28f),\n            Color.White.copy(alpha = if (dark) 0.035f else 0.12f),\n        ),\n    )\n    val glassRim = Brush.linearGradient(\n        0f to Color.White.copy(alpha = if (dark) 0.34f else 0.62f),\n        0.52f to Color.White.copy(alpha = if (dark) 0.10f else 0.24f),\n        1f to Color.White.copy(alpha = if (dark) 0.22f else 0.44f),\n    )\n    return Modifier\n        .padding(horizontal = 12.dp, vertical = 5.dp)\n        .clip(shape)\n        .background(glassFill)\n        .crystalReflection(22.dp, if (dark) 0.58f else 0.42f)\n        .border(0.9.dp, glassRim, shape)\n}\n',
     'internal fun settingsSurface(): Modifier =\n    Modifier.padding(horizontal = 12.dp, vertical = 5.dp).crystalCard(RoundedCornerShape(22.dp))\n'),
    ('            Text(\n                text = title,\n                style = MaterialTheme.typography.titleSmall,\n                fontWeight = FontWeight.SemiBold,\n                color = MaterialTheme.colorScheme.onSurfaceVariant,\n                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),\n            )\n',
     '            SectionHeader(title)\n'),
    ('internal fun SettingsGroupLabel(text: String) {\n    val scheme = MaterialTheme.colorScheme\n    Text(\n        text = text,\n        style = MaterialTheme.typography.titleSmall,\n        color = scheme.onSurface,\n        maxLines = 1,\n        modifier = Modifier\n            .padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 3.dp)\n            .clip(RoundedCornerShape(50))\n            .background(panelFill(scheme.surface))\n            .padding(horizontal = 12.dp, vertical = 5.dp),\n    )\n}\n',
     'internal fun SettingsGroupLabel(text: String) = SectionHeader(text)\n'),
    ('.background(scheme.surfaceVariant.copy(alpha = 0.94f))',
     '.background(scheme.surfaceVariant.copy(alpha = 0.40f))'),
]
for i, (old, new) in enumerate(pairs, 1):
    if s.count(old) == 1:
        s = s.replace(old, new)
        print('SettingsControls.kt: restored style part', i)
    else:
        print('SettingsControls.kt: style part', i, 'left as it is')
save(p, s, crlf)
PY
