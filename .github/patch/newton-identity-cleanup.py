#!/usr/bin/env python3
"""Keep the shipped plugin identity focused on Newton, not the legacy Matter Motion label."""
from pathlib import Path

p=Path("keyflow-original/android/PluginsActivity.java")
s=p.read_text(encoding="utf-8")
replacements=[
 ('label("Matter Motion",22,0xfffff7f1)','label("Newton",24,0xfffff7f1)'),
 ('Standalone 2D motion workspace with its own rigid-body solver, hitboxes, joints, sensors, animators and editable native keyframe baking.',
  'Newton 2D rigid-body studio for shape colliders, body properties, joints, forces, simulation and editable timeline export.'),
 ('toggle.setText("Matter Motion enabled")','toggle.setText("Newton enabled")'),
 ('action("Open Matter Motion  ›",this::physics)','action("Open Newton  ›",this::physics)'),
 ('page("Matter Motion","Live 2D scene · select a layer to edit its physics.")',
  'page("Newton","2D rigid-body simulation · select layers to configure bodies and joints.")'),
 ('Classic mode preserves existing Matter Motion settings.','Classic mode preserves legacy per-layer physics settings.'),
 ('These constraints are solved by Matter Motion, not by Keyflow\'s native renderer.',
  'These constraints are solved by Newton, independently of Keyflow\'s layer renderer.'),
 ('status.setText("All Matter Motion joints cleared")','status.setText("All Newton joints cleared")'),
 ('"A native bake is already running"','"A Newton timeline export is already running"'),
 ('"A bake is already running"','"A Newton timeline export is already running"'),
 ('"Bake cancelled"','"Timeline export cancelled"'),
 ('"Bake failed: "','"Timeline export failed: "'),
 ('"Baking "+Math.ceil(seconds*60)+" frames · streaming to disk"',
  '"Simulating "+Math.ceil(seconds*60)+" frames for timeline export"'),
 ('"Baking frame "+frame+" / "+total','"Simulating frame "+frame+" / "+total'),
 ('"MatterMotionArtwork"','"NewtonLayerArtwork"'),
 ('"MatterMotionBake"','"NewtonTimelineExport"'),
]
for old,new in replacements:
    if new in s and old not in s:
        continue
    n=s.count(old)
    if n:
        s=s.replace(old,new)
p.write_text(s,encoding="utf-8")
s=p.read_text(encoding="utf-8")
for visible in ("Matter Motion enabled","Open Matter Motion","Standalone 2D motion workspace","These constraints are solved by Matter Motion"):
    if visible in s: raise SystemExit("Legacy plugin identity remains visible: "+visible)
print("Newton-only visible identity: PASS")
