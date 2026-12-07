#!/usr/bin/env python3
"""Adapt the packaged single-Newton patch to the app strings produced by the runtime adapter."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: newton-single-plugin-compat.py path/to/newton-single-plugin-fixes.py")

path = Path(sys.argv[1])
source = path.read_text(encoding="utf-8")

# native-runtime-batch.py normalizes the UI-facing strings to Newton before this
# consolidation pass. Only the plugin metadata ID remains on its legacy value.
# Retarget the packaged patch's expected inputs to that actual post-adapter source.
replacements = [
    (
        'TextView meta=label("ID  newton-4     HOST API  1.0",10,0xff8f9db0);',
        'TextView meta=label("ID  matter-motion     HOST API  1.0",10,0xff8f9db0);',
        "Newton metadata ID",
    ),
    (
        'toggle.setText("Newton 4 engine enabled")',
        'toggle.setText("Newton engine enabled")',
        "Newton switch label",
    ),
    (
        'Button open=action("Open Newton 4  ›",this::physics);',
        'Button open=action("Open Newton  ›",this::physics);',
        "Newton open action",
    ),
]

for old, new, label in replacements:
    count = source.count(old)
    if count == 0 and new in source:
        continue
    if count != 1:
        raise SystemExit(f"{label}: expected one packaged patch anchor, found {count}")
    source = source.replace(old, new, 1)

path.write_text(source, encoding="utf-8")
print("Newton single-plugin adapter compatibility: PASS")
