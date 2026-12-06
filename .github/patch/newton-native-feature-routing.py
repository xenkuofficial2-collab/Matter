#!/usr/bin/env python3
"""Remove stale native fallback gates for sensor and animator bodies."""
from pathlib import Path
p=Path("matterae-original/android/PluginsActivity.java")
s=p.read_text(encoding="utf-8")
pairs=[
("||target.sensor||target.sleeping||target.waterlike","||target.sleeping||target.waterlike","sensor body fallback gate"),
("||target.teleportable||target.animatorMask!=0||target.exportContacts","||target.teleportable||target.exportContacts","animator body fallback gate"),
]
for old,new,label in pairs:
    if old in s:
        if s.count(old)!=1: raise SystemExit(label+": ambiguous")
        s=s.replace(old,new,1)
    if old in s: raise SystemExit(label+": gate still active")
if "||target.sleeping||target.waterlike" not in s: raise SystemExit("sensor route predicate missing")
if "||target.teleportable||target.exportContacts" not in s: raise SystemExit("animator route predicate missing")
p.write_text(s,encoding="utf-8")
print("Native sensor and animator route gates: PASS")
