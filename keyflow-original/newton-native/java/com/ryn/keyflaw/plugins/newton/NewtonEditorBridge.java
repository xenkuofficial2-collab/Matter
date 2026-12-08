package com.ryn.keyflaw.plugins.newton;

import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import java.lang.reflect.Field;
import java.util.*;

public final class NewtonEditorBridge {
    private static volatile List<?> layers=Collections.emptyList();
    private static volatile Map<?,?> transforms=Collections.emptyMap();
    private static volatile long frameTimeMs;
    private static final Set<String> imported=Collections.synchronizedSet(new HashSet<String>());
    private NewtonEditorBridge() {}

    public static void captureFrame(Object renderer,List<?> frameLayers,Map<?,?> evaluated,long timeMs) {
        layers=frameLayers==null?Collections.emptyList():new ArrayList<Object>(frameLayers);
        transforms=evaluated==null?Collections.emptyMap():evaluated;
        frameTimeMs=timeMs;
    }

    public static final class Item {
        public final String id,name; public final long body;
        Item(String i,String n,long b){id=i;name=n;body=b;}
    }
    public static final class Result {
        public final List<Item> items=new ArrayList<Item>();
        public int unsupported,failed; public String detail=""; public long frameTimeMs;
    }

    public static Result importCurrentFrame(NewtonNative world,float compositionHeight) {
        if(world==null||!Float.isFinite(compositionHeight)||compositionHeight<=0f)
            throw new IllegalArgumentException("Invalid Newton import arguments");
        Result result=new Result();result.frameTimeMs=frameTimeMs;
        if(layers.isEmpty()||transforms.isEmpty()){result.detail="No editor frame captured";return result;}
        for(Object layer:layers){
            if(layer==null)continue;
            String id=str(layer,"fzZ6OQ2f");
            if(id==null||id.isEmpty()||imported.contains(id))continue;
            Path path=pathFor(field(layer,"JRlVn4f"));
            if(path==null){result.unsupported++;continue;}
            RectF bounds=new RectF();path.computeBounds(bounds,true);
            float[] contour=flatten(path);
            if(contour==null||contour.length<6||bounds.width()<1f||bounds.height()<1f){
                result.unsupported++;result.detail="Multi-contour/empty fill skipped: "+id;continue;
            }
            Object t=transforms.get(id);if(t==null)t=field(layer,"l5z18uwsb");
            if(t==null){result.failed++;result.detail="Missing evaluated transform: "+id;continue;}
            float x=num(t,"fzZ6OQ2f",Float.NaN),y=num(t,"v1mQyGQ4",Float.NaN);
            float sx=num(t,"cXGPd",1),sy=num(t,"JRlVn4f",1);
            float rot=num(t,"l5z18uwsb",0),ax=num(t,"URJ8dKDdJ",.5f),ay=num(t,"CndAFIXdM",.5f);
            if(!finite(x,y,sx,sy,rot,ax,ay)||Math.abs(sx)<1e-5f||Math.abs(sy)<1e-5f){
                result.failed++;result.detail="Invalid evaluated transform: "+id;continue;
            }
            // Keep local contour vertices in the body's unrotated local space.
            // Newton applies the evaluated layer rotation once via BodyDesc.angleDegrees.
            float[] local=new float[contour.length];
            for(int i=0;i<contour.length;i+=2){
                local[i]=(contour[i]-bounds.left-ax*bounds.width())*sx;
                local[i+1]=-(contour[i+1]-bounds.top-ay*bounds.height())*sy;
            }
            long body=world.createBody(NewtonNative.BODY_DYNAMIC,x,compositionHeight-y,-rot,
                    1,.3f,.05f,.02f,.02f,1,false,false,true,0,0x001f,0);
            if(body==0||!world.addConcavePolygon(body,local,1,.3f,.05f,false)){
                if(body!=0)world.destroyBody(body);
                result.failed++;result.detail="Fixture creation failed: "+id;continue;
            }
            imported.add(id);String name=str(layer,"SxeTCYIx");
            result.items.add(new Item(id,name==null||name.trim().isEmpty()?id:name,body));
        }
        return result;
    }

    public static void clearImportedIds(){imported.clear();}

    private static Path pathFor(Object source){
        if(source==null)return null;
        try{
            String kind=source.getClass().getSimpleName();Object wrapper;
            if("U1bO46f".equals(kind)){
                float w=num(source,"l5z18uwsb",0),h=num(source,"vrK4gU",0);
                if(w<=0||h<=0)return null;
                wrapper=Class.forName("RWPvQzx").getMethod("vrK4gU",
                    Class.forName("U1bO46f"),Float.TYPE,Float.TYPE).invoke(null,source,w,h);
            }else if("sqNQyj4".equals(kind)){
                Object segments=field(source,"fzZ6OQ2f"),rule=field(source,"vrK4gU");
                if(!(segments instanceof List)||rule==null)return null;
                wrapper=Class.forName("IX6a3BN").getMethod("HIaYuaO",
                    List.class,Class.forName("YG5oJqt")).invoke(null,segments,rule);
            }else return null;
            Object p=field(wrapper,"fzZ6OQ2f");return p instanceof Path?(Path)p:null;
        }catch(Throwable ignored){return null;}
    }
    private static float[] flatten(Path path){
        try{
            PathMeasure m=new PathMeasure(path,true);float len=m.getLength();
            if(!(len>1))return null;
            int n=Math.max(12,Math.min(512,(int)Math.ceil(len/10f)));
            float[] p=new float[2],tan=new float[2],raw=new float[(n+1)*2];int count=0;
            for(int i=0;i<=n;i++){
                if(!m.getPosTan(len*i/n,p,tan))continue;
                if(count>0){float dx=p[0]-raw[(count-1)*2],dy=p[1]-raw[(count-1)*2+1];
                    if(dx*dx+dy*dy<.25f)continue;}
                raw[count*2]=p[0];raw[count*2+1]=p[1];count++;
            }
            if(m.nextContour()||count<3)return null;
            float dx=raw[0]-raw[(count-1)*2],dy=raw[1]-raw[(count-1)*2+1];
            if(dx*dx+dy*dy<.25f)count--;
            return count<3?null:Arrays.copyOf(raw,count*2);
        }catch(Throwable ignored){return null;}
    }
    private static Object field(Object o,String name){
        if(o==null)return null;
        for(Class<?> c=o.getClass();c!=null&&c!=Object.class;c=c.getSuperclass())
            try{Field f=c.getDeclaredField(name);f.setAccessible(true);return f.get(o);}catch(Throwable ignored){}
        return null;
    }
    private static float num(Object o,String n,float d){Object v=field(o,n);return v instanceof Number?((Number)v).floatValue():d;}
    private static String str(Object o,String n){Object v=field(o,n);return v instanceof String?(String)v:null;}
    private static boolean finite(float...v){for(float f:v)if(!Float.isFinite(f))return false;return true;}
}
