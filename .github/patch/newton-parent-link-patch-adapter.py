#!/usr/bin/env python3
"""Match the parent-link patch to the recovered archive's startup method name."""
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

# The Newton feature-batch raises the default Bounciness control from 55 to 100.
# Match the unified-diff context to that intentional value without changing it.
old_bounce='         layerBounceControl=layerPropertySlider(layerPhysicalRow,"Bounciness",100,55,n->updateSelectedBody(body->body.bounciness=n/100f));'
new_bounce='         layerBounceControl=layerPropertySlider(layerPhysicalRow,"Bounciness",100,100,n->updateSelectedBody(body->body.bounciness=n/100f));'
if new_bounce not in source:
    count=source.count(old_bounce)
    if count!=1:
        raise SystemExit(f"Expected one old Bounciness context line in parent patch, found {count}")
    source=source.replace(old_bounce,new_bounce,1)
old_bounce='layerBounceControl=layerPropertySlider(layerPhysicalRow,"Bounciness",100,55,'
new_bounce='layerBounceControl=layerPropertySlider(layerPhysicalRow,"Bounciness",100,100,'
if new_bounce not in source:
    count=source.count(old_bounce)
    if count!=1:
        raise SystemExit(f"Expected one stale Bounciness default in parent patch, found {count}")
    source=source.replace(old_bounce,new_bounce,1)
patch_path.write_text(source,encoding="utf-8")
print("Parent-link onCreate context matched to ensureBundledNewtonLite: PASS")
