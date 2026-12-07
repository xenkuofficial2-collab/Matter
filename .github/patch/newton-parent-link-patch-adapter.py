#!/usr/bin/env python3
"""Retarget the legacy parent-link patch hunk after Newton Lite removal."""
from pathlib import Path
import sys

patch_path=Path(sys.argv[1] if len(sys.argv)>1 else "work/newton-layer-parent-links.patch")
source=patch_path.read_text(encoding="utf-8")
old="""@@ -423,6 +425,7 @@
     }
     @Override public void onCreate(Bundle b) {
         super.onCreate(b);
+        PuppetParentFollowBridge.loadParentLinks(this);
         getWindow().setStatusBarColor(0xff10151d);
         getWindow().setNavigationBarColor(0xff10151d);
         removeBundledNewtonLiteOnce();
"""
new="""@@ -423,5 +425,6 @@
     }
     @Override public void onCreate(Bundle b) {
         super.onCreate(b);
+        PuppetParentFollowBridge.loadParentLinks(this);
         getWindow().setStatusBarColor(0xff10151d);
         getWindow().setNavigationBarColor(0xff10151d);
"""
if new not in source:
    count=source.count(old)
    if count!=1:
        raise SystemExit(f"Expected one stale Newton Lite onCreate context line, found {count}")
    source=source.replace(old,new,1)
patch_path.write_text(source,encoding="utf-8")
print("Removed obsolete Lite-installer context from parent-link patch: PASS")
