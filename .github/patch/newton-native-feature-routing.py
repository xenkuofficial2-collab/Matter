#!/usr/bin/env python3
"""Assert the native route admits sensor, animator and AEmatic-compatible bodies."""
from pathlib import Path
p=Path("matterae-original/android/PluginsActivity.java")
s=p.read_text(encoding="utf-8")
pairs=[
("||target.sensor||target.sleeping||target.waterlike","||target.sleeping","sensor and Waterlike fallback gate"),
("||target.teleportable||target.animatorMask!=0||target.exportContacts","||target.teleportable||target.exportContacts","animator body fallback gate"),
("if(type< MatterMotionEngine.NEWTON_DYNAMIC||type>MatterMotionEngine.NEWTON_KINEMATIC",
 "if(type< MatterMotionEngine.NEWTON_DYNAMIC||(type>MatterMotionEngine.NEWTON_KINEMATIC&&type!=MatterMotionEngine.NEWTON_AEMATIC)",
 "AEmatic type gate"),
("||target.hasAematicTarget||","||","AEmatic target fallback gate"),
]
for old,new,label in pairs:
    if old in s:
        if s.count(old)!=1: raise SystemExit(label+": ambiguous")
        s=s.replace(old,new,1)
    if old in s: raise SystemExit(label+": gate still active")
if "(type>MatterMotionEngine.NEWTON_KINEMATIC&&type!=MatterMotionEngine.NEWTON_AEMATIC)" not in s:
    raise SystemExit("native route still excludes AEmatic body type")
if "||target.hasAematicTarget" in s:
    raise SystemExit("native route still excludes sampled AEmatic targets")
if "||target.sleeping" not in s:
    raise SystemExit("sensor native route predicate missing")
if "||target.waterlike" in s:
    raise SystemExit("Waterlike body still forces the Java fallback")
if "||target.grenadeEnabled" in s:
    raise SystemExit("grenade-enabled body still forces the Java fallback")
for field in ("grenadeEnabled","grenadeFuseSeconds","grenadeRadius","grenadeIntensity","grenadeRays"):
    if f"definition.{field}=target.{field}" not in s:
        raise SystemExit("native grenade setting is not mapped: "+field)
if "||target.teleportable||target.exportContacts" not in s:
    raise SystemExit("animator native route predicate missing")
p.write_text(s,encoding="utf-8")
print("Native sensor, animator and AEmatic route gates: PASS")
