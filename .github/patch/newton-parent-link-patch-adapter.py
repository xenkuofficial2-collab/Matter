#!/usr/bin/env python3
"""Retarget the legacy parent-link patch hunk after Newton Lite removal."""
from pathlib import Path
import sys

patch_path=Path(sys.argv[1] if len(sys.argv)>1 else "work/newton-layer-parent-links.patch")
source=patch_path.read_text(encoding="utf-8")
old="         removeBundledNewtonLiteOnce();"
new="         ensureBundledNewtonLite();"
if new not in source:
    count=source.count(old)
    if count!=1:
        raise SystemExit(f"Expected one intermediate Lite cleanup call in parent patch, found {count}")
    source=source.replace(old,new,1)
patch_path.write_text(source,encoding="utf-8")
print("Removed obsolete Lite-installer context from parent-link patch: PASS")
