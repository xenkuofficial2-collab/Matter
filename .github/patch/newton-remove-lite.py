#!/usr/bin/env python3
"""Remove the obsolete Newton Lite sidecar; keep only the integrated Newton workspace."""
from pathlib import Path
import shutil

p=Path("keyflow-original/android/PluginsActivity.java")
s=p.read_text(encoding="utf-8")

call="        ensureBundledNewtonLite();"
if call in s:
    if s.count(call)!=1:
        raise SystemExit("Newton Lite auto-install call is ambiguous")
    s=s.replace(call,"",1)

signature="    private void ensureBundledNewtonLite() {"
start=s.find(signature)
if start>=0:
    brace=s.find("{",start)
    depth=0
    end=-1
    for i in range(brace,len(s)):
        if s[i]=="{": depth+=1
        elif s[i]=="}":
            depth-=1
            if depth==0:
                end=i+1
                break
    if end<0: raise SystemExit("Could not find end of Newton Lite auto-install method")
    s=s[:start]+s[end:]
if "ensureBundledNewtonLite" in s or "newton-lite-plugin.zip" in s or "Newton Lite setup failed" in s:
    raise SystemExit("Newton Lite installer code remains in the integrated plugin source")

# The remaining user-visible Matter Motion labels are legacy branding, not feature names.
replacements={
    "Classic mode preserves existing Matter Motion settings.":"Classic mode preserves legacy layer settings.",
    "All Matter Motion joints cleared":"All Newton joints cleared",
    "Matter Motion renders the stage itself; this canvas never calls into":"Newton renders the simulation stage independently; this canvas never calls into",
    "NATIVE PHYSICS ENGINE  ·  ENABLED":"NEWTON PHYSICS STUDIO  ·  ENABLED",
}
for old,new in replacements.items():
    s=s.replace(old,new)
if "Matter Motion" in s or "MatterAE" in s:
    # Internal compatibility identifiers are allowed; visible strings are not.
    visible=[line.strip() for line in s.splitlines() if "Matter Motion" in line and
             ('label("' in line or 'setText("' in line or 'Toast.makeText' in line)]
    if visible: raise SystemExit("Legacy physics branding remains visible: "+repr(visible[:5]))
p.write_text(s,encoding="utf-8")

lite=Path("plugins/newton-lite")
if lite.exists(): shutil.rmtree(lite)
asset=Path("recovered-apk/assets/newton-lite-plugin.zip")
if asset.exists(): asset.unlink()
print("Single integrated Newton plugin: PASS (Newton Lite auto-install and bundled web sidecar removed)")
