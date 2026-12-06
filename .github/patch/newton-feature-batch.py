#!/usr/bin/env python3
"""Apply the Newton 4 geometry/body-property batch to the reconstructed native source bundle."""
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
        fit.setRectToRect(bounds,new RectF(0f,0f,targetWidth,targetHeight),Matrix.ScaleToFit.FILL);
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
checks = {
    "Bridge glyph outlines": "buildNativeTextPath(text,width,height,source)" in (ROOT / "MatterMotionBridge.java").read_text(encoding="utf-8"),
    "Bridge generic vectors": "findEmbeddedPath(source,0,new IdentityHashMap<Object,Boolean>())" in (ROOT / "MatterMotionBridge.java").read_text(encoding="utf-8"),
    "UI mesh precision": '"Mesh precision"' in (ROOT / "PluginsActivity.java").read_text(encoding="utf-8"),
    "Higher detail": "Math.min(256,body.colliderDetail)" in (ROOT / "PluginsActivity.java").read_text(encoding="utf-8"),
    "Triangle regression": "triangle collision was replaced by its rectangular bounding box" in (ROOT / "MatterMotionEngineSelfTest.java").read_text(encoding="utf-8"),
}
for name, ok in checks.items():
    print(f"{name}: {'PASS' if ok else 'FAIL'}")
    if not ok:
        raise SystemExit(name + " failed")
