#!/usr/bin/env python3
"""Newton workspace UI refresh: compact dock-style navigation and a clearer studio hierarchy."""
from pathlib import Path
import re

path = Path("keyflow-original/android/PluginsActivity.java")
source = path.read_text(encoding="utf-8")

def replace_once(old: str, new: str, label: str) -> None:
    global source
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"{label}: expected one anchor, found {count}")
    source = source.replace(old, new, 1)

def style_method(start_marker: str, end_marker: str, pattern: str, replacement: str, label: str) -> None:
    global source
    start = source.find(start_marker)
    end = source.find(end_marker, start + len(start_marker))
    if start < 0 or end < 0:
        raise SystemExit(label + ": method boundaries not found")
    block = source[start:end]
    regex = re.compile(pattern, re.MULTILINE)
    matches = list(regex.finditer(block))
    if len(matches) == 1:
        block = regex.sub(replacement, block, count=1)
    elif replacement.strip() not in block:
        raise SystemExit(f"{label}: expected one style declaration, found {len(matches)}")
    source = source[:start] + block + source[end:]

# Keep one Newton product identity; never create or advertise a Lite fork.
source = source.replace('label("Matter Motion",22,0xfffff7f1)', 'label("Newton",22,0xfffff7f1)')
source = source.replace('"Matter Motion enabled"', '"Newton enabled"')
source = source.replace('"Open Matter Motion  ›"', '"Open Newton  ›"')

tabs = re.compile(r'final String\[\] workspaceNames=\{[^}]+\};')
source, count = tabs.subn('final String[] workspaceNames={"BODIES","SIMULATION","PROPS","JOINTS","WORLD","EXPORT"};', source, count=1)
if count != 1:
    raise SystemExit("Newton workspace navigation array was not found exactly once")

page_call = re.compile(r'page\("(?:Matter Motion|Newton)","[^"]*"\);')
source, count = page_call.subn('page("Newton","2D rigid-body simulation · scene, bodies, joints and world controls.");', source, count=1)
if count != 1:
    raise SystemExit("Newton workspace page title was not found exactly once")

brand_anchor = '        final LinearLayout workspaceShell=root;\n'
brand = '''        final LinearLayout workspaceShell=root;
        LinearLayout newtonBrandBar=panel();
        newtonBrandBar.setOrientation(0);
        newtonBrandBar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        newtonBrandBar.setPadding(dp(11),dp(9),dp(11),dp(9));
        TextView newtonMark=label("N",20,0xff66c7d6);
        newtonMark.setTypeface(null,1);
        newtonMark.setGravity(android.view.Gravity.CENTER);
        newtonMark.setBackground(rounded(0xff172d35,10,0xff315d68));
        newtonBrandBar.addView(newtonMark,new LinearLayout.LayoutParams(dp(38),dp(38)));
        LinearLayout newtonBrandCopy=new LinearLayout(this);
        newtonBrandCopy.setOrientation(1);
        newtonBrandCopy.setPadding(dp(10),0,0,0);
        TextView newtonBrandTitle=label("NEWTON",15,0xfff4f6f8);
        newtonBrandTitle.setTypeface(null,1);
        newtonBrandCopy.addView(newtonBrandTitle);
        newtonBrandCopy.addView(label("2D PHYSICS STUDIO  ·  KEYFLOW",9,0xff8fa4b7));
        newtonBrandBar.addView(newtonBrandCopy,new LinearLayout.LayoutParams(0,-2,1));
        TextView newtonSceneCount=label(projectLayers.size()+" LAYERS",9,0xff72c5d2);
        newtonSceneCount.setTypeface(null,1);
        newtonSceneCount.setPadding(dp(9),dp(6),dp(9),dp(6));
        newtonSceneCount.setBackground(rounded(0xff1a3038,9,0xff315d68));
        newtonBrandBar.addView(newtonSceneCount);
        LinearLayout.LayoutParams newtonBrandP=new LinearLayout.LayoutParams(-1,-2);
        newtonBrandP.bottomMargin=dp(8);
        workspaceShell.addView(newtonBrandBar,0,newtonBrandP);
'''
replace_once(brand_anchor, brand, "Newton studio header")

replace_once(
    '            tab.setAllCaps(false);tab.setTextSize(10);tab.setMinHeight(dp(36));tab.setPadding(dp(2),0,dp(2),0);',
    '            tab.setAllCaps(false);tab.setTextSize(9);tab.setMinHeight(dp(38));tab.setPadding(dp(5),0,dp(5),0);tab.setLetterSpacing(.025f);',
    "workspace tab typography")
replace_once(
    '            LinearLayout.LayoutParams tabParams=new LinearLayout.LayoutParams(0,dp(38),1f);',
    '            LinearLayout.LayoutParams tabParams=new LinearLayout.LayoutParams(dp(82),dp(38));',
    "workspace tab sizing")
replace_once(
    '        workspaceShell.addView(workspaceNav,new LinearLayout.LayoutParams(-1,-2));',
    '''        HorizontalScrollView workspaceNavScroll=new HorizontalScrollView(this);
        workspaceNavScroll.setHorizontalScrollBarEnabled(false);
        workspaceNavScroll.setFillViewport(false);
        workspaceNavScroll.addView(workspaceNav,new HorizontalScrollView.LayoutParams(-2,-2));
        workspaceShell.addView(workspaceNavScroll,new LinearLayout.LayoutParams(-1,-2));''',
    "scrollable workspace navigation")

# Rebuild the wide-screen docks after the six Newton workspaces are finalized.
# Centre owns the live viewport, body list and timeline; side docks own body/world
# properties and joints, matching Newton's panel-first workflow.
dock_start = source.find("            LinearLayout leftDock=new LinearLayout(this);")
dock_end = source.find("        }else{", dock_start)
if dock_start < 0 or dock_end < 0:
    raise SystemExit("Newton dock layout block was not found")
dock_block = '''            LinearLayout leftDock=new LinearLayout(this);leftDock.setOrientation(1);
            LinearLayout centreDock=new LinearLayout(this);centreDock.setOrientation(1);
            LinearLayout rightDock=new LinearLayout(this);rightDock.setOrientation(1);
            for(ScrollView scroll:workspaceScrolls)scroll.setVisibility(View.VISIBLE);
            // Top Newton dock: Body Properties | Simulation viewport + Playback | Global Properties.
            leftDock.addView(workspaceScrolls[2],new LinearLayout.LayoutParams(-1,-1));
            centreDock.addView(stage,new LinearLayout.LayoutParams(-1,0,2.25f));
            centreDock.addView(workspaceScrolls[1],new LinearLayout.LayoutParams(-1,0,.65f));
            rightDock.addView(workspaceScrolls[4],new LinearLayout.LayoutParams(-1,-1));
            LinearLayout dockTop=new LinearLayout(this);dockTop.setOrientation(0);
            dockTop.setGravity(android.view.Gravity.TOP);
            LinearLayout.LayoutParams leftP=new LinearLayout.LayoutParams(0,-1,1.0f);leftP.rightMargin=dp(4);
            LinearLayout.LayoutParams centreP=new LinearLayout.LayoutParams(0,-1,2.2f);centreP.leftMargin=dp(2);centreP.rightMargin=dp(2);
            LinearLayout.LayoutParams rightP=new LinearLayout.LayoutParams(0,-1,1.0f);rightP.leftMargin=dp(4);
            dockTop.addView(leftDock,leftP);dockTop.addView(centreDock,centreP);dockTop.addView(rightDock,rightP);
            // Bottom Newton dock mirrors the native Bodies / Joints / Export panel row.
            LinearLayout bottomDock=new LinearLayout(this);bottomDock.setOrientation(0);
            LinearLayout.LayoutParams bottomBodiesP=new LinearLayout.LayoutParams(0,-1,1.20f);bottomBodiesP.rightMargin=dp(4);
            LinearLayout.LayoutParams bottomJointsP=new LinearLayout.LayoutParams(0,-1,1.0f);
            LinearLayout.LayoutParams bottomExportP=new LinearLayout.LayoutParams(0,-1,1.0f);bottomExportP.leftMargin=dp(4);
            bottomDock.addView(workspaceScrolls[0],bottomBodiesP);
            bottomDock.addView(workspaceScrolls[3],bottomJointsP);
            bottomDock.addView(workspaceScrolls[5],bottomExportP);
            LinearLayout dockStack=new LinearLayout(this);dockStack.setOrientation(1);
            dockStack.addView(dockTop,new LinearLayout.LayoutParams(-1,0,2.05f));
            dockStack.addView(bottomDock,new LinearLayout.LayoutParams(-1,0,.95f));
            workspaceShell.addView(status,globalStatusP);
            int workspaceHeight=Math.max(dp(420),getResources().getDisplayMetrics().heightPixels-dp(180));
            workspaceShell.addView(dockStack,new LinearLayout.LayoutParams(-1,workspaceHeight));

'''
source = source[:dock_start] + dock_block + source[dock_end:]

source = source.replace('label("PHYSICS VIEWPORT",10,0xffd2a18e)', 'label("SIMULATION VIEW",10,0xff72c5d2)')
source = source.replace('COMPOSITION PREVIEW  ·  tap a layer to inspect it · green lines show collision pieces',
                        'COMPOSITION  ·  select bodies, inspect contours and preview contacts')
source = source.replace('action("Hitboxes"', 'action("COLLIDERS"')
source = source.replace('action("Hand tool"', 'action("MOVE"')
source = source.replace('action("Fit view"', 'action("FRAME"')
source = source.replace('section("MOTION MODIFIERS / FORCES")', 'section("FORCES & MOTION")')
source = source.replace('section("WORLD SETTINGS")', 'section("WORLD")')
source = source.replace('section("BAKE MOTION")', 'section("EXPORT TO TIMELINE")')
replace_once(
    '        bakeRow.addView(action("Bake / replace motion",this::bakeNative),new LinearLayout.LayoutParams(0,-2,1));',
    '        bakeRow.addView(action("Apply to Timeline",this::bakeNative),new LinearLayout.LayoutParams(0,-2,1));',
    "Newton timeline apply label")


# Style only the helper methods, so earlier integration patches may change their
# original palette without making this patch brittle.
style_method(
    "    private LinearLayout panel() {", "    private Button action(",
    r"^(\s*)p\.setBackground\(rounded\([^;]+\)\);$",
    r"\1p.setBackground(rounded(0xff191d22, 13, 0xff343c45));",
    "graphite panel styling")
style_method(
    "    private Button action(", "    private void spaceButtons(",
    r"^(\s*)b\.setTextColor\([^;]+\);\s*b\.setTextSize\([^;]+\);\s*b\.setPadding\([^;]+\);$",
    r"\1b.setTextColor(0xffedf3f6); b.setTextSize(11); b.setPadding(dp(9), dp(4), dp(9), dp(4));",
    "button typography")
style_method(
    "    private Button action(", "    private void spaceButtons(",
    r"^(\s*)b\.setMinHeight\([^;]+\);\s*b\.setBackground\(rounded\([^;]+\)\);$",
    r"\1b.setMinHeight(dp(38)); b.setBackground(rounded(0xff2a333c, 10, 0xff46525d));",
    "button surface styling")

source = source.replace('0xffd6a38d', '0xff58b9c9')
source = source.replace('0xfff0d1c2', '0xffdff7fa')

required = [
    'workspaceNames={"BODIES","SIMULATION","PROPS","JOINTS","WORLD","EXPORT"};',
    'bottomDock.addView(workspaceScrolls[0],bottomBodiesP)',
    'bottomDock.addView(workspaceScrolls[3],bottomJointsP)',
    'bottomDock.addView(workspaceScrolls[5],bottomExportP)',
    'newtonBrandTitle=label("NEWTON",15,0xfff4f6f8)',
    'workspaceNavScroll.addView(workspaceNav',
    'label("SIMULATION VIEW",10,0xff72c5d2)',
    'section("EXPORT TO TIMELINE")',
    'action("Apply to Timeline",this::bakeNative)',
    'rounded(0xff191d22, 13, 0xff343c45)',
]
for token in required:
    if token not in source:
        raise SystemExit("Newton UI verification failed: " + token)

path.write_text(source, encoding="utf-8")
print("Newton studio header, scrollable six-workspace navigation and graphite/cyan UI: PASS")
