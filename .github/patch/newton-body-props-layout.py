from pathlib import Path

path = Path("keyflow-original/android/PluginsActivity.java")
source = path.read_text(encoding="utf-8")

replacements = [
    (
        'final String[] workspaceNames={"BODIES","MOTION","JOINTS","GLOBAL","EXPORT"};',
        'final String[] workspaceNames={"BODIES","BODY PROPS","JOINTS","WORLD","BAKE"};',
        "Newton-style workspace tabs",
    ),
    (
        '        section("LAYER SETTINGS");\n        LinearLayout inspector=panel();layerSettingsPanel=inspector;inspector.setVisibility(View.GONE);',
        '        LinearLayout inspector=panel();layerSettingsPanel=inspector;inspector.setVisibility(View.GONE);',
        "move body inspector out of body list page",
    ),
    (
        '        root.addView(inspector);\n        syncLayerSettings();\n\n        root=workspacePages[1];',
        '        TextView bodyPropsHeader=label("BODY PROPERTIES",11,0xffc99f8e);\n'
        '        bodyPropsHeader.setTypeface(null,1);bodyPropsHeader.setLetterSpacing(.11f);\n'
        '        LinearLayout.LayoutParams bodyPropsHeaderP=new LinearLayout.LayoutParams(-1,-2);\n'
        '        bodyPropsHeaderP.bottomMargin=dp(6);workspacePages[2].addView(bodyPropsHeader,bodyPropsHeaderP);\n'
        '        workspacePages[2].addView(inspector);\n'
        '        syncLayerSettings();\n\n        root=workspacePages[1];',
        "dedicated body properties workspace",
    ),
    (
        '        section("MOTION MODIFIERS");',
        '        section("MOTION MODIFIERS / FORCES");',
        "body motion controls heading",
    ),
]

for old, new, label in replacements:
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"{label}: expected one source anchor, found {count}")
    source = source.replace(old, new, 1)

if 'workspaceNames={"BODIES","BODY PROPS","JOINTS","WORLD","BAKE"};' not in source:
    raise SystemExit("Body Props workspace tab verification failed")
if "workspacePages[2].addView(inspector)" not in source:
    raise SystemExit("Body inspector was not moved to the dedicated PROPS workspace")

path.write_text(source, encoding="utf-8")
print("Newton Body Props workspace layout: PASS")
