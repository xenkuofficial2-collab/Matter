#!/usr/bin/env python3
"""Apply the Newton geometry/body-property batch to the reconstructed native source bundle."""
from pathlib import Path
import re

ROOT = Path("matterae-original/android")

def replace_once(source: str, old: str, new: str, label: str) -> str:
    if new in source and old not in source:
        return source
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"{label}: expected one source anchor, found {count}")
    return source.replace(old, new, 1)

def replace_twice(source: str, old: str, new: str, label: str) -> str:
    count = source.count(old)
    if count == 0 and new in source:
        return source
    if count != 2:
        raise SystemExit(f"{label}: expected two source anchors, found {count}")
    return source.replace(old, new)

def add_import(source: str, imp: str, after: str) -> str:
    if imp not in source:
        if after not in source:
            raise SystemExit(f"Missing import anchor: {after}")
        source = source.replace(after, after + "\n" + imp, 1)
    return source

# Keyflow bridge: discover custom paths from more source-model variants and create
# glyph-outline Paths for text instead of using the text layer's rectangular bounds.
path = ROOT / "MatterMotionBridge.java"
source = path.read_text(encoding="utf-8")
for imp, after in [
    ("import android.graphics.Typeface;", "import android.graphics.Path;"),
    ("import android.graphics.Paint;", "import android.graphics.Typeface;"),
    ("import android.graphics.Matrix;", "import android.graphics.Paint;"),
    ("import java.lang.reflect.Modifier;", "import java.lang.reflect.Field;"),
    ("import java.lang.reflect.Array;", "import java.lang.reflect.Modifier;"),
    ("import java.util.IdentityHashMap;", "import java.util.HashSet;"),
]:
    source = add_import(source, imp, after)

path_pattern = re.compile(
    r"(?m)^([ \t]*)(?:final[ \t]+)?Path[ \t]+shapePath[ \t]*=[ \t]*"
    r"buildNativeShapePath\([ \t]*source[ \t]*,[ \t]*sourceClass[ \t]*,"
    r"[ \t]*width[ \t]*,[ \t]*height[ \t]*\)[ \t]*;[ \t]*$"
)
path_matches = list(path_pattern.finditer(source))
if len(path_matches) == 1:
    match = path_matches[0]
    indent = match.group(1)
    insertion = (
        indent + "Path shapePath=buildNativeShapePath(source,sourceClass,width,height);\n"
        + indent + "// Newton treats text as glyph contours, not as a text-layer rectangle.\n"
        + indent + "if(shapePath==null&&!text.trim().isEmpty())\n"
        + indent + "    shapePath=buildNativeTextPath(text,width,height,source);"
    )
    source = source[:match.start()] + insertion + source[match.end():]
elif len(path_matches) == 0 and "buildNativeTextPath(text,width,height,source)" in source:
    pass
else:
    raise SystemExit(f"Text path anchor expected once, found {len(path_matches)}")

start = source.find("    private static Path buildNativeShapePath(")
end = source.find("    private static int readNativeFillColor(", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate native shape path helper boundaries")
if "private static Path findEmbeddedPath(" not in source:
    methods = r'''    private static Path buildNativeShapePath(Object source,String sourceClass,float width,float height) {
        if(source==null)return null;
        try {
            Object wrapper=null;
            if("sqNQyj4".equals(sourceClass)) {
                Class<?> util=Class.forName("IX6a3BN");
                Class<?> sourceClassType=Class.forName("sqNQyj4");
                Object paths=util.getMethod("vrK4gU",sourceClassType).invoke(null,source);
                Object fillRule=field(source,"vrK4gU");
                if(paths instanceof List&&fillRule!=null)
                    wrapper=util.getMethod("HIaYuaO",List.class,fillRule.getClass()).invoke(null,paths,fillRule);
            } else if("U1bO46f".equals(sourceClass)) {
                wrapper=Class.forName("RWPvQzx")
                        .getMethod("vrK4gU",Class.forName("U1bO46f"),float.class,float.class)
                        .invoke(null,source,width,height);
            }
            Object nativePath=field(wrapper,"fzZ6OQ2f");
            if(nativePath instanceof Path) {
                Path copy=new Path();copy.set((Path)nativePath);return copy;
            }
            Path wrapped=findEmbeddedPath(wrapper,0,new IdentityHashMap<Object,Boolean>());
            if(wrapped!=null)return wrapped;
        } catch(Throwable ignored) {}
        // Different Keyflaw shape tools use different internal model classes.
        // Search a bounded set of path/geometry members rather than treating an
        // unrecognised custom shape as a rectangle.
        return findEmbeddedPath(source,0,new IdentityHashMap<Object,Boolean>());
    }

    private static Path findEmbeddedPath(Object value,int depth,IdentityHashMap<Object,Boolean> visited) {
        if(value==null||depth>5)return null;
        if(value instanceof Path) {
            Path copy=new Path();copy.set((Path)value);return copy;
        }
        Class<?> type=value.getClass();
        if(type.isPrimitive()||type.isEnum()||value instanceof Number||value instanceof CharSequence
                ||value instanceof Boolean||value instanceof Character||value instanceof Class
                ||value instanceof android.graphics.Bitmap
                ||type.getName().startsWith("android.content.")
                ||type.getName().startsWith("android.view."))return null;
        if(visited.put(value,Boolean.TRUE)!=null)return null;

        if(value instanceof Iterable) {
            Path combined=null;int count=0;
            for(Object item:(Iterable<?>)value) {
                if(count++>=128)break;
                Path found=findEmbeddedPath(item,depth+1,visited);
                if(found!=null) {
                    if(combined==null)combined=new Path();
                    combined.addPath(found);
                }
            }
            if(combined!=null)return combined;
        }
        if(type.isArray()&&!type.getComponentType().isPrimitive()) {
            Path combined=null;int count=Math.min(128,Array.getLength(value));
            for(int i=0;i<count;i++) {
                Path found=findEmbeddedPath(Array.get(value,i),depth+1,visited);
                if(found!=null) {
                    if(combined==null)combined=new Path();
                    combined.addPath(found);
                }
            }
            if(combined!=null)return combined;
        }

        String[] pathMethods={"getPath","getShapePath","getOutline","getNativePath","toPath","path"};
        for(String methodName:pathMethods) {
            try {
                Method method=type.getMethod(methodName);
                if(method.getParameterTypes().length!=0||Modifier.isStatic(method.getModifiers()))continue;
                Object nested=method.invoke(value);
                Path found=findEmbeddedPath(nested,depth+1,visited);
                if(found!=null)return found;
            } catch(Throwable ignored) {}
        }

        int inspected=0;
        for(Class<?> cls=type;cls!=null&&cls!=Object.class&&inspected<64;cls=cls.getSuperclass()) {
            Field[] fields;
            try{fields=cls.getDeclaredFields();}catch(Throwable ignored){continue;}
            for(Field member:fields) {
                if(inspected++>=64)break;
                if(Modifier.isStatic(member.getModifiers())||member.getType().isPrimitive())continue;
                String fieldName=member.getName().toLowerCase(java.util.Locale.US);
                boolean geometryMember=fieldName.contains("path")||fieldName.contains("shape")
                        ||fieldName.contains("geometry")||fieldName.contains("outline")
                        ||fieldName.contains("contour")||fieldName.contains("vector");
                if(!geometryMember && !Path.class.isAssignableFrom(member.getType())
                        && !Iterable.class.isAssignableFrom(member.getType())
                        && !member.getType().isArray())continue;
                try {
                    member.setAccessible(true);
                    Path found=findEmbeddedPath(member.get(value),depth+1,visited);
                    if(found!=null)return found;
                } catch(Throwable ignored) {}
            }
        }
        return null;
    }

    private static Typeface findNativeTextTypeface(Object source) {
        if(source==null)return Typeface.create("sans-serif",Typeface.NORMAL);
        IdentityHashMap<Object,Boolean> seen=new IdentityHashMap<>();
        List<Object> pending=new ArrayList<>();pending.add(source);
        int visited=0;
        while(!pending.isEmpty()&&visited++<96) {
            Object current=pending.remove(pending.size()-1);
            if(current==null||seen.put(current,Boolean.TRUE)!=null)continue;
            if(current instanceof Typeface)return (Typeface)current;
            Class<?> cls=current.getClass();
            if(cls.isPrimitive()||current instanceof Number||current instanceof Boolean
                    ||current instanceof CharSequence||cls.isEnum()
                    ||cls.getName().startsWith("android."))continue;
            for(Class<?> c=cls;c!=null&&c!=Object.class;c=c.getSuperclass()) {
                Field[] fields;
                try{fields=c.getDeclaredFields();}catch(Throwable ignored){continue;}
                for(Field member:fields) {
                    if(Modifier.isStatic(member.getModifiers())||member.getType().isPrimitive())continue;
                    String name=member.getName().toLowerCase(java.util.Locale.US);
                    if(!name.contains("font")&&!name.contains("typeface"))continue;
                    try {
                        member.setAccessible(true);
                        Object candidate=member.get(current);
                        if(candidate instanceof Typeface)return (Typeface)candidate;
                        if(candidate instanceof String&&!((String)candidate).trim().isEmpty())
                            return Typeface.create((String)candidate,Typeface.NORMAL);
                        if(candidate!=null)pending.add(candidate);
                    } catch(Throwable ignored) {}
                }
            }
        }
        return Typeface.create("sans-serif",Typeface.NORMAL);
    }

    private static Path buildNativeTextPath(String text,float targetWidth,float targetHeight,Object source) {
        if(text==null||text.trim().isEmpty()||targetWidth<=1f||targetHeight<=1f)return null;
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(findNativeTextTypeface(source));
        paint.setTextSize(1000f);
        Paint.FontMetrics metrics=paint.getFontMetrics();
        String normalized=text.replace("\r\n","\n").replace('\r','\n');
        String[] lines=normalized.split("\n",-1);
        float lineAdvance=Math.max(1f,(metrics.descent-metrics.ascent+metrics.leading)*1.12f);
        Path outline=new Path();
        float baseline=-metrics.ascent;
        for(String line:lines) {
            if(!line.isEmpty())paint.getTextPath(line,0,line.length(),0f,baseline,outline);
            baseline+=lineAdvance;
        }
        RectF bounds=new RectF();outline.computeBounds(bounds,true);
        if(bounds.width()<.01f||bounds.height()<.01f)return null;
        Matrix fit=new Matrix();
        fit.setRectToRect(bounds,new RectF(0f,0f,targetWidth,targetHeight),Matrix.ScaleToFit.CENTER);
        outline.transform(fit);
        return outline;
    }

'''
    source = source[:start] + methods + source[end:]
bad_text_call = "paint.getTextPath(line,0,line.length,0f,baseline,outline);"
good_text_call = "paint.getTextPath(line,0,line.length(),0f,baseline,outline);"
if bad_text_call in source:
    source = replace_once(source, bad_text_call, good_text_call, "Text glyph String.length call")
elif good_text_call not in source and "buildNativeTextPath" in source:
    raise SystemExit("Text glyph outline helper found but getTextPath call was not recognized")
path.write_text(source, encoding="utf-8")

# Newton body controls: density label, named mesh precision, higher collider sampling.
path = ROOT / "PluginsActivity.java"
source = path.read_text(encoding="utf-8")
source = replace_once(
    source,
    'body.colliderDetail=Math.max(32,Math.min(128,p.getInt(key+"colliderDetail",body.colliderDetail)));',
    'body.colliderDetail=Math.max(32,Math.min(256,p.getInt(key+"colliderDetail",body.colliderDetail)));',
    "Collider precision restore cap",
)
source = replace_once(
    source,
    'layerWeightControl=layerPropertySlider(layerPhysicalRow,"Weight",400,100,',
    'layerWeightControl=layerPropertySlider(layerPhysicalRow,"Density",400,100,',
    "Newton density label",
)
source = replace_once(
    source,
    'layerSimplifyControl=layerPropertySlider(simplifyRow,"Simplification",100,25,n->{\n            updateSelectedBody(body->body.colliderDetail=128-Math.round(n*.96f));',
    'layerSimplifyControl=layerPropertySlider(simplifyRow,"Mesh precision",100,0,n->{\n            updateSelectedBody(body->body.colliderDetail=32+Math.round(n*2.24f));',
    "Newton mesh precision control",
)
source = replace_once(
    source,
    'layerSimplifyControl.setEnabled(true);layerSimplifyControl.setProgress(Math.max(0,Math.min(100,Math.round((128-body.colliderDetail)/.96f))));',
    'layerSimplifyControl.setEnabled(true);layerSimplifyControl.setProgress(Math.max(0,Math.min(100,Math.round((body.colliderDetail-32)/2.24f))));',
    "Mesh precision control sync",
)
source = replace_twice(
    source,
    'int detail=Math.max(32,Math.min(128,body.colliderDetail));',
    'int detail=Math.max(32,Math.min(256,body.colliderDetail));',
    "Path and bitmap collider detail caps",
)
source = replace_once(
    source,
    'MatterMotionEngine.decomposeAlphaMask(mask,gridW,gridH,targetWidth,targetHeight,160)',
    'MatterMotionEngine.decomposeAlphaMask(mask,gridW,gridH,targetWidth,targetHeight,512)',
    "Compound collider piece budget",
)
path.write_text(source, encoding="utf-8")

# Keep decomposition limits bounded for mobile even if future callers pass a larger value.
path = ROOT / "MatterMotionEngine.java"
source = path.read_text(encoding="utf-8")
source = replace_once(
    source,
    "int width=columns,height=rows,budget=Math.max(16,maxParts);",
    "int width=columns,height=rows,budget=Math.max(16,Math.min(512,maxParts));",
    "Collider decomposition budget",
)
path.write_text(source, encoding="utf-8")

# A real solver regression: a body inside a triangle's AABB but outside its contour
# must not collide, which catches an accidental rectangular proxy.
path = ROOT / "MatterMotionEngineSelfTest.java"
source = path.read_text(encoding="utf-8")
anchor = '        check(islandCovered,"disconnected opaque island was lost");'
if "triangle collision was replaced by its rectangular bounding box" not in source:
    source = replace_once(
        source,
        anchor,
        anchor + """
        // Real-shape regression: the body overlaps the triangle's AABB but is
        // outside the triangle contour and therefore must not register a contact.
        MatterMotionEngine.World triangleWorld=new MatterMotionEngine.World(240f,200f)
                .settings(0f,0f,1f,0f,0f,0f,0f).bounds(false,false,false,false);
        float[] triangleVertices={-30f,-30f,30f,-30f,0f,30f};
        MatterMotionEngine.Body triangleBody=body("custom-triangle",120f,100f,30f,30f,1);
        triangleBody.newtonType=MatterMotionEngine.NEWTON_STATIC;
        triangleBody.setPolygon(triangleVertices,new float[][]{triangleVertices});
        MatterMotionEngine.Body outsideTriangle=body("outside-triangle",95f,125f,3f,3f,0);
        triangleWorld.addBody(triangleBody).addBody(outsideTriangle);
        triangleWorld.stepFrame(1f/60f);
        check(!outsideTriangle.collided,
                "triangle collision was replaced by its rectangular bounding box");
""",
        "Triangle-vs-AABB collision regression",
    )
path.write_text(source, encoding="utf-8")

# Post-conditions make partial/incorrect patching fail early in CI.

# Newton settings use a compressed, versioned .nwt container. Version-1 JSON exports
# from earlier plugin builds remain importable.
activity_path = ROOT / "PluginsActivity.java"
activity = activity_path.read_text(encoding="utf-8")

activity = replace_once(
    activity,
    '            Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)\n                    .setType("application/json").putExtra(Intent.EXTRA_TITLE,"newton-settings.json");',
    '            Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)\n                    .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"Newton-Settings.nwt");',
    "NWT save picker",
)
activity = replace_once(
    activity,
    '            Intent load=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)\n                    .setType("application/json");',
    '            Intent load=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)\n                    .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/octet-stream","application/json"});',
    "NWT load picker",
)
activity = replace_once(
    activity,
    '        rootJson.put("format","keyflaw.newton.settings");rootJson.put("version",1);',
    '        rootJson.put("format","keyflaw.newton.settings");rootJson.put("version",2);',
    "NWT settings version",
)
activity = replace_once(
    activity,
    '''        try(java.io.OutputStream output=getContentResolver().openOutputStream(uri,"w")){
            if(output==null)throw new java.io.IOException("Cannot open the selected destination");
            output.write(rootJson.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));output.flush();
        }''',
    '''        byte[] json=rootJson.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        java.io.ByteArrayOutputStream fileBytes=new java.io.ByteArrayOutputStream();
        fileBytes.write(new byte[]{'N','W','T','4'});
        try(java.util.zip.DeflaterOutputStream compressed=new java.util.zip.DeflaterOutputStream(fileBytes)){
            compressed.write(json);compressed.finish();
        }
        try(java.io.OutputStream output=getContentResolver().openOutputStream(uri,"w")){
            if(output==null)throw new java.io.IOException("Cannot open the selected destination");
            output.write(fileBytes.toByteArray());output.flush();
        }''',
    "NWT compression writer",
)
anchor='''        // Decode only after the complete byte stream has been read; UTF-8 characters
        // can span InputStream read buffers and must not be decoded chunk-by-chunk.
        String raw=new String(settingsBytes,java.nio.charset.StandardCharsets.UTF_8);'''
expanded='''        // NWT4 is this plugin's compressed settings container. Older plugin JSON
        // files remain accepted for backwards compatibility.
        if(settingsBytes.length>=4&&settingsBytes[0]=='N'&&settingsBytes[1]=='W'
                &&settingsBytes[2]=='T'&&settingsBytes[3]=='4'){
            try(java.util.zip.InflaterInputStream inflated=new java.util.zip.InflaterInputStream(
                    new java.io.ByteArrayInputStream(settingsBytes,4,settingsBytes.length-4));
                java.io.ByteArrayOutputStream decoded=new java.io.ByteArrayOutputStream()){
                byte[] buffer=new byte[8192];int n;long total=0L;
                while((n=inflated.read(buffer))!=-1){
                    if(n==0)continue;
                    total+=n;
                    if(total>2L*1024L*1024L)throw new java.io.IOException("Decompressed settings exceed 2 MB");
                    decoded.write(buffer,0,n);
                }
                settingsBytes=decoded.toByteArray();
            } catch(java.io.IOException failure){
                throw new java.io.IOException("The .nwt settings file is damaged or uses an unsupported version",failure);
            }
        }
        // Decode only after the complete byte stream has been read.
        String raw=new String(settingsBytes,java.nio.charset.StandardCharsets.UTF_8);'''
activity = replace_once(activity, anchor, expanded, "NWT compressed settings reader")
activity = replace_once(
    activity,
    '        if(!"keyflaw.newton.settings".equals(rootJson.optString("format"))||rootJson.optInt("version",0)!=1)',
    '        int settingsVersion=rootJson.optInt("version",0);\n        if(!"keyflaw.newton.settings".equals(rootJson.optString("format"))||(settingsVersion!=1&&settingsVersion!=2))',
    "NWT settings version reader",
)
activity = replace_once(
    activity,
    '        replacePreferences("matter-motion.world-settings",rootJson.getJSONObject("world"));',
    '        recordNewtonAction("Load Newton settings");\n        replacePreferences("matter-motion.world-settings",rootJson.getJSONObject("world"));',
    "Record settings import in history",
)
activity = replace_once(
    activity,
    'settingsFiles.addView(action("Save Newton settings (.json)",this::pickSettingsExport)',
    'settingsFiles.addView(action("Save Newton settings (.nwt)",this::pickSettingsExport)',
    "NWT save label",
)
activity = replace_once(
    activity,
    'settingsFiles.addView(action("Load Newton settings (.json)",this::pickSettingsImport)',
    'settingsFiles.addView(action("Load Newton settings (.nwt / JSON)",this::pickSettingsImport)',
    "NWT load label",
)
activity_path.write_text(activity, encoding="utf-8")



# Multi-level Newton Actions History and in-memory Scene Snapshots.
activity_path = ROOT / "PluginsActivity.java"
activity = activity_path.read_text(encoding="utf-8")

def act_replace(old, new, label):
    global activity
    if new in activity and old not in activity:
        return
    count = activity.count(old)
    if count != 1:
        raise SystemExit(f"{label}: expected one source anchor, found {count}")
    activity = activity.replace(old, new, 1)

act_replace(
    "    private Button undoNativeButton;",
    """    private Button undoNativeButton;
    private final List<NewtonSceneState> sceneSnapshots=new ArrayList<>();
    private final List<NewtonSceneState> actionUndo=new ArrayList<>();
    private final List<NewtonSceneState> actionRedo=new ArrayList<>();
    private boolean restoringNewtonState;""",
    "Newton history fields",
)

scene_model = r'''    private static final class NewtonSceneState {
        final String label;
        final List<Body> bodies=new ArrayList<>();
        final List<MatterMotionEngine.Constraint> joints=new ArrayList<>();
        final List<MatterMotionEngine.SensorZone> zones=new ArrayList<>();
        final Set<String> sensorPairs=new HashSet<>();
        final Set<String> activeIds=new LinkedHashSet<>();
        final JSONObject worldSettings;
        final int selected;
        final double time;
        NewtonSceneState(String label,JSONObject settings,int selected,double time){
            this.label=label;this.worldSettings=settings;this.selected=selected;this.time=time;
        }
    }

'''
act_replace("    private static final class Body {", scene_model+"    private static final class Body {", "Newton scene state model")

history_methods = r'''    private NewtonSceneState captureNewtonScene(String label){
        JSONObject settings=new JSONObject(getSharedPreferences("matter-motion.world-settings",MODE_PRIVATE).getAll());
        NewtonSceneState snapshot=new NewtonSceneState(label,settings,
                world==null?-1:world.selected,world==null?0d:world.time);
        if(world!=null){
            for(Body body:world.bodies)snapshot.bodies.add(body.copy());
            snapshot.joints.addAll(world.constraints);
            snapshot.zones.addAll(world.sensorZones);
            snapshot.sensorPairs.addAll(world.copySensorPairs());
        }
        snapshot.activeIds.addAll(activeLayerIds);
        return snapshot;
    }
    private void applyNewtonScene(NewtonSceneState snapshot){
        if(snapshot==null||world==null)return;
        restoringNewtonState=true;
        try{
            world.bodies.clear();
            for(Body body:snapshot.bodies){
                Body copy=body.copy();world.bodies.add(copy);persistLayerPhysics(copy);
            }
            world.constraints.clear();world.constraints.addAll(snapshot.joints);
            world.sensorZones.clear();world.sensorZones.addAll(snapshot.zones);
            synchronized(world.sensorPairs){world.sensorPairs.clear();world.sensorPairs.addAll(snapshot.sensorPairs);}
            activeLayerIds.clear();activeLayerIds.addAll(snapshot.activeIds);
            replacePreferences("matter-motion.world-settings",snapshot.worldSettings);
            restoreWorldSettings();
            world.selected=snapshot.selected>=0&&snapshot.selected<world.bodies.size()?snapshot.selected:-1;
            world.time=snapshot.time;world.acc=0d;world.last=0L;world.running=false;
            world.liveSession=null;world.setActiveLayerIds(activeLayerIds);world.invalidate();
            refreshProjectLayerRows();syncLayerSettings();syncWorldSettings();
        }catch(Exception failure){
            if(status!=null)status.setText("Could not restore Newton scene state: "+failure.getMessage());
        }finally{restoringNewtonState=false;}
    }
    private void recordNewtonAction(String label){
        if(restoringNewtonState||world==null)return;
        actionUndo.add(captureNewtonScene(label));
        while(actionUndo.size()>40)actionUndo.remove(0);
        actionRedo.clear();
    }
    private void undoNewtonAction(){
        if(actionUndo.isEmpty()){status.setText("Actions History is empty");return;}
        actionRedo.add(captureNewtonScene("Redo"));
        NewtonSceneState previous=actionUndo.remove(actionUndo.size()-1);
        applyNewtonScene(previous);status.setText("Undo · "+previous.label);
    }
    private void redoNewtonAction(){
        if(actionRedo.isEmpty()){status.setText("Nothing to redo");return;}
        actionUndo.add(captureNewtonScene("Undo"));
        NewtonSceneState next=actionRedo.remove(actionRedo.size()-1);
        applyNewtonScene(next);status.setText("Redo · "+next.label);
    }
    private void clearNewtonActionHistory(){actionUndo.clear();actionRedo.clear();status.setText("Actions History cleared");}
    private void showNewtonActionsHistory(){
        if(actionUndo.isEmpty()){
            new AlertDialog.Builder(this).setTitle("Actions History")
                    .setMessage("No recorded scene operations yet. Body edits, world controls, joints and settings imports appear here.")
                    .setPositiveButton("OK",null).show();return;
        }
        String[] labels=new String[actionUndo.size()];
        for(int i=0;i<labels.length;i++)labels[i]=(i+1)+". "+actionUndo.get(i).label;
        new AlertDialog.Builder(this).setTitle("Actions History").setItems(labels,(dialog,which)->{
            if(which<0||which>=actionUndo.size())return;
            actionRedo.add(captureNewtonScene("Redo"));
            NewtonSceneState target=actionUndo.get(which);
            while(actionUndo.size()>which)actionUndo.remove(actionUndo.size()-1);
            applyNewtonScene(target);status.setText("Restored history state · "+target.label);
        }).setNeutralButton("Clear",(dialog,which)->clearNewtonActionHistory())
          .setNegativeButton("Close",null).show();
    }
    private void saveNewtonSceneSnapshot(){
        NewtonSceneState snapshot=captureNewtonScene("Snapshot "+(sceneSnapshots.size()+1));
        sceneSnapshots.add(snapshot);while(sceneSnapshots.size()>12)sceneSnapshots.remove(0);
        status.setText("Saved scene snapshot · "+snapshot.label);
    }
    private void showNewtonSceneSnapshots(){
        if(sceneSnapshots.isEmpty()){
            new AlertDialog.Builder(this).setTitle("Scene Snapshots")
                    .setMessage("No snapshots saved. Save one to capture bodies, joints, sensors and world settings.")
                    .setPositiveButton("OK",null).show();return;
        }
        String[] labels=new String[sceneSnapshots.size()];
        for(int i=0;i<labels.length;i++)labels[i]=(i+1)+". "+sceneSnapshots.get(i).label;
        new AlertDialog.Builder(this).setTitle("Restore Scene Snapshot").setItems(labels,(dialog,which)->{
            if(which<0||which>=sceneSnapshots.size())return;
            recordNewtonAction("Before snapshot restore");
            NewtonSceneState target=sceneSnapshots.get(which);
            applyNewtonScene(target);status.setText("Restored "+target.label);
        }).setNegativeButton("Cancel",null).show();
    }

'''
act_replace("    private void copySelectedBodySettings(){", history_methods+"    private void copySelectedBodySettings(){", "Newton scene/action history methods")

act_replace(
    '        physics.addView(label("Settings files save world controls and per-layer Newton body settings. Timeline keyframes are not included.",9,0xff9eacbd));',
    '''        physics.addView(label("Compressed .nwt settings save world controls and per-layer body properties. Earlier plugin JSON settings can still be imported; timeline keyframes are not included.",9,0xff9eacbd));
        TextView sceneHistoryTitle=label("SCENE SNAPSHOTS / ACTIONS HISTORY",10,0xffd2a18e);sceneHistoryTitle.setTypeface(null,1);
        LinearLayout.LayoutParams historyTitleP=new LinearLayout.LayoutParams(-1,-2);historyTitleP.topMargin=dp(12);physics.addView(sceneHistoryTitle,historyTitleP);
        LinearLayout sceneHistoryRow=new LinearLayout(this);sceneHistoryRow.setOrientation(0);
        sceneHistoryRow.addView(action("Save snapshot",this::saveNewtonSceneSnapshot),new LinearLayout.LayoutParams(0,-2,1));
        sceneHistoryRow.addView(action("Snapshots",this::showNewtonSceneSnapshots),new LinearLayout.LayoutParams(0,-2,1));
        sceneHistoryRow.addView(action("History",this::showNewtonActionsHistory),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(sceneHistoryRow);physics.addView(sceneHistoryRow);
        LinearLayout historyUndoRow=new LinearLayout(this);historyUndoRow.setOrientation(0);
        historyUndoRow.addView(action("Undo action",this::undoNewtonAction),new LinearLayout.LayoutParams(0,-2,1));
        historyUndoRow.addView(action("Redo action",this::redoNewtonAction),new LinearLayout.LayoutParams(0,-2,1));
        historyUndoRow.addView(action("Clear history",this::clearNewtonActionHistory),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(historyUndoRow);physics.addView(historyUndoRow);''',
    "Scene snapshots and Actions History UI",
)

act_replace(
    "        update.apply(body);persistLayerPhysics(body);",
    '        recordNewtonAction("Edit "+(body.targetLayerName==null?"body":body.targetLayerName));\n        update.apply(body);persistLayerPhysics(body);',
    "Record body property changes",
)
act_replace(
    '            public void onProgressChanged(SeekBar b,int n,boolean user){if(user)listener.changed(n);}',
    '            public void onProgressChanged(SeekBar b,int n,boolean user){if(user){recordNewtonAction("Change "+title);listener.changed(n);}}',
    "Record global sliders",
)
act_replace(
    "    private void resetWorldSettings() {\n        if(world==null)return;",
    '    private void resetWorldSettings() {\n        if(world==null)return;\n        recordNewtonAction("Reset world settings");',
    "Record world reset",
)
act_replace(
    "    private void applyWorldPreset(String name) {\n        if(world==null)return;",
    '    private void applyWorldPreset(String name) {\n        if(world==null)return;\n        recordNewtonAction("World preset "+name);',
    "Record world preset",
)
act_replace(
    """        if(copiedBodySettings==null){status.setText("Copy a body's settings first");return;}
        int count=0;""",
    """        if(copiedBodySettings==null){status.setText("Copy a body's settings first");return;}
        recordNewtonAction("Paste body settings");
        int count=0;""",
    "Record body paste",
)
act_replace(
    "int selectedProperty=property.getSelectedItemPosition();java.util.Random random=new java.util.Random();",
    'int selectedProperty=property.getSelectedItemPosition();java.util.Random random=new java.util.Random();\n                         recordNewtonAction("Randomize body properties");',
    "Record randomizer",
)
act_replace(
    "            constraints.add(joint);liveSession=null;pendingConstraintType=null;pendingConstraintFirst=null;",
    '            recordNewtonAction("Create "+joint.type.name().toLowerCase(java.util.Locale.US)+" joint");\n            constraints.add(joint);liveSession=null;pendingConstraintType=null;pendingConstraintFirst=null;',
    "Record create joint",
)
act_replace(
    "            int added=0;\n            for(int i=0;i<selectedBodies.size();i++){",
    '            recordNewtonAction("Create Blob joint");\n            int added=0;\n            for(int i=0;i<selectedBodies.size();i++){',
    "Record Blob joint",
)
act_replace(
    '        void clearConstraints(){constraints.clear();liveSession=null;pendingConstraintType=null;pendingConstraintFirst=null;invalidate();}',
    '        void clearConstraints(){recordNewtonAction("Clear joints");constraints.clear();liveSession=null;pendingConstraintType=null;pendingConstraintFirst=null;invalidate();}',
    "Record clear joints",
)
act_replace(
    '            sensorZones.add(zone);liveSession=null;status.setText("Sensor zone created around "+b.targetLayerName);invalidate();',
    '            recordNewtonAction("Create sensor zone");sensorZones.add(zone);liveSession=null;status.setText("Sensor zone created around "+b.targetLayerName);invalidate();',
    "Record sensor zone create",
)
act_replace(
    '        void clearSensorZones(){sensorZones.clear();sensorPairs.clear();lastSensorEvent="";liveSession=null;invalidate();}',
    '        void clearSensorZones(){recordNewtonAction("Clear sensor zones");sensorZones.clear();sensorPairs.clear();lastSensorEvent="";liveSession=null;invalidate();}',
    "Record sensor zone clear",
)
for old,new,label in [
    ('if(!syncingWorldControls){world.teleportWalls=value;', 'if(!syncingWorldControls){recordNewtonAction("Toggle wall portals");world.teleportWalls=value;', "Record wall portals"),
    ('if(!syncingWorldControls){world.wallLeft=value;', 'if(!syncingWorldControls){recordNewtonAction("Toggle left wall");world.wallLeft=value;', "Record left wall"),
    ('if(!syncingWorldControls){world.wallTop=value;', 'if(!syncingWorldControls){recordNewtonAction("Toggle top wall");world.wallTop=value;', "Record top wall"),
    ('if(!syncingWorldControls){world.wallRight=value;', 'if(!syncingWorldControls){recordNewtonAction("Toggle right wall");world.wallRight=value;', "Record right wall"),
    ('if(!syncingWorldControls){world.wallBottom=value;', 'if(!syncingWorldControls){recordNewtonAction("Toggle bottom wall");world.wallBottom=value;', "Record bottom wall"),
    ('if(!syncingWorldControls){world.showOutsideComp=value;', 'if(!syncingWorldControls){recordNewtonAction("Toggle outside composition");world.showOutsideComp=value;', "Record outside preview"),
]:
    if old in activity:
        act_replace(old,new,label)

activity_path.write_text(activity,encoding="utf-8")


# The Newton 4 Teleportable flag controls body-to-body portal acceptance too,
# not only composition-wall wrapping.
const_dummy = None
engine_path = ROOT / "MatterMotionEngine.java"
engine = engine_path.read_text(encoding="utf-8")
engine = replace_once(
    engine,
    "||traveler.portalCooldown>0f||traveler.inverseMass()<=0f",
    "||!traveler.teleportable||traveler.portalCooldown>0f||traveler.inverseMass()<=0f",
    "Respect Teleportable on body portal contacts",
)
engine_path.write_text(engine, encoding="utf-8")

test_path = ROOT / "MatterMotionEngineSelfTest.java"
test = test_path.read_text(encoding="utf-8")
test = replace_once(
    test,
    '        MatterMotionEngine.Body traveler=body("traveler",80f,40f,5f,5f,0);traveler.vy=100f;',
    '        MatterMotionEngine.Body traveler=body("traveler",80f,40f,5f,5f,0);traveler.vy=100f;traveler.teleportable=true;',
    "Enable teleportable flag for portal traveler test",
)
anchor = """        check(traveler.vy>0f,"portal did not preserve the traveler's current velocity mode");"""
if "non-teleportable body incorrectly passed through a body-to-body portal" not in test:
    test = replace_once(
        test,
        anchor,
        anchor + """
        MatterMotionEngine.Body blockedTraveler=body("non-teleportable",80f,40f,5f,5f,0);
        blockedTraveler.vy=100f;blockedTraveler.teleportable=false;
        portals.addBody(blockedTraveler);
        for(int i=0;i<30;i++)portals.stepFrame(1f/60f);
        check(blockedTraveler.x<120f,
                "non-teleportable body incorrectly passed through a body-to-body portal");
""",
        "Reject non-teleportable portal traveler regression",
    )
test_path.write_text(test, encoding="utf-8")



# Match the Newton 4 Actions History sample: viewport move and type edits are actions too.
act_replace(
    "                Body body=world.bodies.get(world.selected);\n                int[] types={-1,MatterMotionEngine.NEWTON_DYNAMIC",
    '                Body body=world.bodies.get(world.selected);\n                recordNewtonAction("Change Type");\n                int[] types={-1,MatterMotionEngine.NEWTON_DYNAMIC',
    "Record body type changes",
)
act_replace(
    "Body body=world.bodies.get(world.selected);body.group=p;persistLayerPhysics(body);",
    'Body body=world.bodies.get(world.selected);recordNewtonAction("Change Collision Group");body.group=p;persistLayerPhysics(body);',
    "Record collision group changes",
)
act_replace(
    '                    if(handToolEnabled){Body picked=bodies.get(selected);dragOriginalMode=picked.mode;',
    '                    if(handToolEnabled){Body picked=bodies.get(selected);recordNewtonAction("Move Body");dragOriginalMode=picked.mode;',
    "Record viewport body drag",
)
activity_path.write_text(activity,encoding="utf-8")



# Position is already the layer's anchor-point location in Keyflaw. Convert only
# the local anchor-to-centre vector; do not add the anchor's pixel coordinate.
engine_path = ROOT / "MatterMotionEngine.java"
engine = engine_path.read_text(encoding="utf-8")
helper_anchor = "    public static int effectiveLayerMode(boolean selectedForSimulation,int configuredMode) {"
helper = """    /**
     * Offset from Keyflaw's animated anchor-point position to the visual centre.
     * Scale is applied in local space before rotation, matching the canvas transform.
     */
    public static float[] anchorToVisualCenterOffset(float width,float height,
            float scaleX,float scaleY,float anchorX,float anchorY,float rotationDegrees) {
        if(!Float.isFinite(width)||width<0f)width=0f;
        if(!Float.isFinite(height)||height<0f)height=0f;
        if(!Float.isFinite(scaleX))scaleX=1f;
        if(!Float.isFinite(scaleY))scaleY=1f;
        if(!Float.isFinite(anchorX))anchorX=.5f;
        if(!Float.isFinite(anchorY))anchorY=.5f;
        if(!Float.isFinite(rotationDegrees))rotationDegrees=0f;
        float dx=(.5f-anchorX)*width*scaleX;
        float dy=(.5f-anchorY)*height*scaleY;
        double radians=Math.toRadians(rotationDegrees);
        float cosine=(float)Math.cos(radians),sine=(float)Math.sin(radians);
        return new float[]{cosine*dx-sine*dy,sine*dx+cosine*dy};
    }

"""
if "anchorToVisualCenterOffset(" not in engine:
    if helper_anchor not in engine:
        raise SystemExit("Anchor helper insertion point missing")
    engine=engine.replace(helper_anchor,helper+helper_anchor,1)
engine=replace_once(engine,
    "private float timeScale = 1f, airFriction = .01f, restitution = .65f;",
    "private float timeScale = 1f, airFriction = .01f, restitution = .08f;",
    "Low-bounce world default")
engine_path.write_text(engine,encoding="utf-8")

activity_path=ROOT / "PluginsActivity.java"
activity=activity_path.read_text(encoding="utf-8")
activity=replace_once(activity,
"""                float dx=(.5f-anchorX)*sourceW*sx,dy=(.5f-anchorY)*sourceH*sy;
                double rad=Math.toRadians(layer.rotation);
                float cos=(float)Math.cos(rad),sin=(float)Math.sin(rad);
                // Convert native layer-origin coordinates into the plugin's visual-centre model.
                float offsetX=anchorX*sourceW+cos*dx-sin*dy;
                float offsetY=anchorY*sourceH+sin*dx+cos*dy;""",
"""                // Position is the anchor point, not the layer's top-left corner.
                float[] anchorOffset=MatterMotionEngine.anchorToVisualCenterOffset(
                        sourceW,sourceH,sx,sy,anchorX,anchorY,layer.rotation);
                float offsetX=anchorOffset[0],offsetY=anchorOffset[1];""",
"Initial Keyflow anchor-to-centre conversion")
activity=replace_once(activity,
"""            float dx=(.5f-body.nativeAnchorX)*body.nativeWidth*body.nativeScaleX;
            float dy=(.5f-body.nativeAnchorY)*body.nativeHeight*body.nativeScaleY;
            double rad=Math.toRadians(rotation);
            float c=(float)Math.cos(rad),sn=(float)Math.sin(rad);
            body.nativeOffsetX=body.nativeAnchorX*body.nativeWidth+c*dx-sn*dy;
            body.nativeOffsetY=body.nativeAnchorY*body.nativeHeight+sn*dx+c*dy;""",
"""            float[] offset=MatterMotionEngine.anchorToVisualCenterOffset(
                    body.nativeWidth,body.nativeHeight,body.nativeScaleX,body.nativeScaleY,
                    body.nativeAnchorX,body.nativeAnchorY,rotation);
            body.nativeOffsetX=offset[0];body.nativeOffsetY=offset[1];""",
"Animated Keyflow anchor-to-centre conversion")
activity=replace_once(activity,
    "float gravity=980f,gravityX=0f,gravityScale=1f,windX=0f,windY=0f,bounce=.65f,friction=.30f,staticFriction=.50f,airFriction=.01f,timeScale=1f,sleepThreshold=.8f,linkDistance,dragLastX,dragLastY;",
    "float gravity=980f,gravityX=0f,gravityScale=1f,windX=0f,windY=0f,bounce=.08f,friction=.30f,staticFriction=.50f,airFriction=.01f,timeScale=1f,sleepThreshold=.8f,linkDistance,dragLastX,dragLastY;",
    "Low-bounce Newton workspace default")
activity=replace_once(activity,
"""        world.bounce=p.getFloat("bounce",world.bounce);world.friction=p.getFloat("friction",world.friction);""",
"""        float storedBounce=p.getFloat("bounce",world.bounce);
        // .65 was the old unintended default. Migrate it once to the non-bouncy default.
        if(Math.abs(storedBounce-.65f)<.0001f) {
            storedBounce=.08f;p.edit().putFloat("bounce",storedBounce).apply();
        }
        world.bounce=storedBounce;world.friction=p.getFloat("friction",world.friction);""",
"Persisted world bounce default migration")
activity=replace_once(activity,
"""                bounce=.65f;friction=.30f;staticFriction=.50f;airFriction=.01f;timeScale=1f;sleepThreshold=.8f;""",
"""                bounce=.08f;friction=.30f;staticFriction=.50f;airFriction=.01f;timeScale=1f;sleepThreshold=.8f;""",
"Reset Newton world bounce default")
activity_path.write_text(activity,encoding="utf-8")

test_path=ROOT / "MatterMotionEngineSelfTest.java"
test=test_path.read_text(encoding="utf-8")
anchor="""        check(Math.abs(MatterMotionEngine.centeredPositionToCompositionPixel(-100f, 1920f) - 860f) < .001f,
                "Keyflaw negative X did not map to the correct composition pixel");"""
if "centered anchor introduced a half-layer offset" not in test:
    test=replace_once(test,anchor,anchor+"""
        float[] centredAnchor=MatterMotionEngine.anchorToVisualCenterOffset(200f,100f,1f,1f,.5f,.5f,0f);
        check(Math.abs(centredAnchor[0])<.001f&&Math.abs(centredAnchor[1])<.001f,
                "centred anchor introduced a half-layer offset");
        float[] topLeftAnchor=MatterMotionEngine.anchorToVisualCenterOffset(200f,100f,1f,1f,0f,0f,0f);
        check(Math.abs(topLeftAnchor[0]-100f)<.001f&&Math.abs(topLeftAnchor[1]-50f)<.001f,
                "top-left anchor did not map to the visual centre");
        float[] rotatedAnchor=MatterMotionEngine.anchorToVisualCenterOffset(200f,100f,1f,1f,0f,0f,90f);
        check(Math.abs(rotatedAnchor[0]+50f)<.001f&&Math.abs(rotatedAnchor[1]-100f)<.001f,
                "rotated anchor offset did not follow the layer rotation");
        float[] scaledAnchor=MatterMotionEngine.anchorToVisualCenterOffset(200f,100f,2f,.5f,0f,0f,0f);
        check(Math.abs(scaledAnchor[0]-200f)<.001f&&Math.abs(scaledAnchor[1]-25f)<.001f,
                "anchor offset did not apply non-uniform scale before rotation");""",
        "Anchor-point transform regressions")
test_path.write_text(test,encoding="utf-8")


checks = {
    "Bridge glyph outlines": "buildNativeTextPath(text,width,height,source)" in (ROOT / "MatterMotionBridge.java").read_text(encoding="utf-8"),
    "Bridge generic vectors": "findEmbeddedPath(source,0,new IdentityHashMap<Object,Boolean>())" in (ROOT / "MatterMotionBridge.java").read_text(encoding="utf-8"),
    "UI mesh precision": '"Mesh precision"' in (ROOT / "PluginsActivity.java").read_text(encoding="utf-8"),
    "Higher detail": "Math.min(256,body.colliderDetail)" in (ROOT / "PluginsActivity.java").read_text(encoding="utf-8"),
    "Triangle regression": "triangle collision was replaced by its rectangular bounding box" in (ROOT / "MatterMotionEngineSelfTest.java").read_text(encoding="utf-8"),
    "NWT settings": "NWT4" in (ROOT / "PluginsActivity.java").read_text(encoding="utf-8"),
    "Scene snapshots": "saveNewtonSceneSnapshot" in (ROOT / "PluginsActivity.java").read_text(encoding="utf-8"),
    "Actions History": "undoNewtonAction" in (ROOT / "PluginsActivity.java").read_text(encoding="utf-8"),
    "Teleportable body portal rule": "!traveler.teleportable||traveler.portalCooldown" in (ROOT / "MatterMotionEngine.java").read_text(encoding="utf-8"),
    "Non-teleportable portal regression": "non-teleportable body incorrectly passed through a body-to-body portal" in (ROOT / "MatterMotionEngineSelfTest.java").read_text(encoding="utf-8"),
    "History Move Body": 'recordNewtonAction("Move Body")' in (ROOT / "PluginsActivity.java").read_text(encoding="utf-8"),
    "History Change Type": 'recordNewtonAction("Change Type")' in (ROOT / "PluginsActivity.java").read_text(encoding="utf-8"),
}
for name, ok in checks.items():
    print(f"{name}: {'PASS' if ok else 'FAIL'}")
    if not ok:
        raise SystemExit(name + " failed")
