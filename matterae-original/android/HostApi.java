package com.ryn.keyflaw.plugins;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;

/** Narrow, permission-checked JavaScript API exposed to offline plugins as window.Keyflaw. */
public final class HostApi {
    private static final int MAX_BAKE_SAMPLES=20000;
    private static final float MAX_COORDINATE=10000000f;

    private final Activity activity;
    private final Set<String> permissions;
    private final Handler main=new Handler(Looper.getMainLooper());

    public HostApi(Activity activity,Set<String> permissions) {
        this.activity=activity;
        this.permissions=permissions;
    }

    private String fail(String message) {
        try { return new JSONObject().put("ok",false).put("error",message==null?"Unknown error":message).toString(); }
        catch(Exception ignored) { return "{\"ok\":false,\"error\":\"Unknown error\"}"; }
    }

    private boolean allowed(String permission) { return permissions.contains(permission); }

    private <T> T onMain(Callable<T> task) throws Exception {
        if(Looper.myLooper()==Looper.getMainLooper())return task.call();
        FutureTask<T> future=new FutureTask<>(task);
        if(!main.post(future))throw new IllegalStateException("The editor thread is unavailable");
        return future.get(20,TimeUnit.SECONDS);
    }

    @JavascriptInterface public String getInfo() {
        try {
            return onMain(()->{
                int width=MatterMotionBridge.compositionWidth();
                int height=MatterMotionBridge.compositionHeight();
                if(width<=0||height<=0)return fail("No composition is currently open");
                return new JSONObject().put("ok",true).put("hostApi",PluginRegistry.HOST_API)
                        .put("width",width).put("height",height)
                        .put("fps",Math.max(1,MatterMotionBridge.compositionFps()))
                        .put("durationSeconds",MatterMotionBridge.compositionDurationSeconds())
                        .put("editorBound",MatterMotionBridge.isEditorBound()).toString();
            });
        } catch(Exception e) { return fail(String.valueOf(e.getMessage())); }
    }

    @JavascriptInterface public String getLayers() {
        if(!allowed("layers.read"))return fail("permission layers.read not granted");
        try {
            return onMain(()->{
                int compWidth=Math.max(1,MatterMotionBridge.compositionWidth());
                int compHeight=Math.max(1,MatterMotionBridge.compositionHeight());
                JSONArray layers=new JSONArray(),selected=new JSONArray();
                for(String id:MatterMotionBridge.selectedLayerIds())selected.put(id);
                for(MatterMotionBridge.ProjectLayer layer:MatterMotionBridge.projectLayers()) {
                    float width=layer.width*Math.abs(layer.scaleX);
                    float height=layer.height*Math.abs(layer.scaleY);
                    float anchorX=Float.isNaN(layer.anchorX)?.5f:layer.anchorX;
                    float anchorY=Float.isNaN(layer.anchorY)?.5f:layer.anchorY;
                    float dx=(.5f-anchorX)*layer.width*layer.scaleX;
                    float dy=(.5f-anchorY)*layer.height*layer.scaleY;
                    double angle=Math.toRadians(layer.rotation);
                    float offsetX=(float)(Math.cos(angle)*dx-Math.sin(angle)*dy);
                    float offsetY=(float)(Math.sin(angle)*dx+Math.cos(angle)*dy);
                    float nativeX=Float.isNaN(layer.x)||Float.isInfinite(layer.x)?0f:layer.x;
                    float nativeY=Float.isNaN(layer.y)||Float.isInfinite(layer.y)?0f:layer.y;
                    float centerX=compWidth*.5f+nativeX+offsetX;
                    float centerY=compHeight*.5f+nativeY+offsetY;
                    layers.put(new JSONObject().put("id",layer.id).put("name",layer.name)
                            .put("type",layer.layerType==null?"":layer.layerType)
                            .put("width",width).put("height",height).put("rotation",layer.rotation)
                            .put("centerX",centerX).put("centerY",centerY)
                            .put("offsetX",offsetX).put("offsetY",offsetY)
                            .put("flipX",layer.scaleX<0f).put("flipY",layer.scaleY<0f)
                            .put("inPointMs",Math.max(0L,layer.inPointMs)).put("outPointMs",Math.max(0L,layer.outPointMs))
                            .put("hasImage",layer.sourcePath!=null&&!layer.sourcePath.isEmpty())
                            .put("fill",layer.fillColor).put("text",layer.textContent==null?"":layer.textContent)
                            .put("usable",width>=2f&&height>=2f));
                }
                return new JSONObject().put("ok",true).put("layers",layers).put("selected",selected).toString();
            });
        } catch(Exception e) { return fail(String.valueOf(e.getMessage())); }
    }

    @JavascriptInterface public String getLayerImage(String layerId) {
        if(!allowed("media.read"))return fail("permission media.read not granted");
        if(layerId==null||layerId.isEmpty())return fail("layer id is required");
        Bitmap bitmap=null;
        try {
            MatterMotionBridge.ProjectLayer found=onMain(()->{
                for(MatterMotionBridge.ProjectLayer layer:MatterMotionBridge.projectLayers())
                    if(layer.id.equals(layerId))return layer;
                return null;
            });
            if(found==null)return fail("layer not found");
            bitmap=decode(found);
            if(bitmap==null)return fail("no artwork");
            ByteArrayOutputStream output=new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.PNG,100,output);
            return new JSONObject().put("ok",true).put("dataUrl",
                    "data:image/png;base64,"+Base64.encodeToString(output.toByteArray(),Base64.NO_WRAP)).toString();
        } catch(Throwable e) {
            return fail(String.valueOf(e.getMessage()));
        } finally {
            if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();
        }
    }

    private Bitmap decode(MatterMotionBridge.ProjectLayer layer) throws Exception {
        String path=layer.sourcePath;
        if(path==null||path.trim().isEmpty())return null;
        if("icoUM".equals(layer.sourceType)) {
            MediaMetadataRetriever retriever=new MediaMetadataRetriever();
            try {
                if(path.startsWith("content://"))retriever.setDataSource(activity,Uri.parse(path));
                else retriever.setDataSource(resolveFile(path).getAbsolutePath());
                return retriever.getFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            } finally {
                try { retriever.release(); } catch(Throwable ignored) { }
            }
        }
        BitmapFactory.Options bounds=new BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        try(InputStream input=open(path)) {
            if(input!=null)BitmapFactory.decodeStream(input,null,bounds);
        }
        if(bounds.outWidth<=0||bounds.outHeight<=0)return null;
        int sample=1;
        while(Math.max(bounds.outWidth/sample,bounds.outHeight/sample)>512)sample*=2;
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inSampleSize=sample;
        try(InputStream input=open(path)) {
            return input==null?null:BitmapFactory.decodeStream(input,null,options);
        }
    }

    private File resolveFile(String path) {
        File direct=new File(path);
        if(direct.exists())return direct;
        File internal=new File(activity.getFilesDir(),path);
        if(internal.exists())return internal;
        File externalRoot=activity.getExternalFilesDir(null);
        if(externalRoot!=null) {
            File external=new File(externalRoot,path);
            if(external.exists())return external;
        }
        return direct;
    }

    private InputStream open(String path) throws Exception {
        if(path.startsWith("content://"))return activity.getContentResolver().openInputStream(Uri.parse(path));
        return new FileInputStream(resolveFile(path));
    }

    /**
     * Bake native centre-origin X/Y plus rotation tracks. Each target must be a real
     * current project layer. The host derives the original in/out points itself.
     */
    @JavascriptInterface public String bake(String idsJson,String timesJson,String xsJson,String ysJson,String rotationsJson) {
        if(!allowed("keyframes.write"))return fail("permission keyframes.write not granted");
        try {
            JSONArray idsArray=new JSONArray(idsJson);
            JSONArray timesArray=new JSONArray(timesJson);
            JSONArray xArray=new JSONArray(xsJson);
            JSONArray yArray=new JSONArray(ysJson);
            JSONArray rotationArray=new JSONArray(rotationsJson);
            int layerCount=idsArray.length(),sampleCount=timesArray.length();
            if(layerCount==0||sampleCount<2||sampleCount>MAX_BAKE_SAMPLES
                    ||xArray.length()!=layerCount||yArray.length()!=layerCount||rotationArray.length()!=layerCount)
                return fail("invalid bake arrays or sample count");
            String[] ids=new String[layerCount];
            long[] times=new long[sampleCount],inPoints=new long[layerCount],outPoints=new long[layerCount];
            float[][] xs=new float[layerCount][sampleCount],ys=new float[layerCount][sampleCount];
            float[][] rotations=new float[layerCount][sampleCount];

            for(int frame=0;frame<sampleCount;frame++) {
                long time=timesArray.getLong(frame);
                if(time<0L||(frame>0&&time<=times[frame-1]))return fail("bake times must increase and cannot be negative");
                times[frame]=time;
            }

            return onMain(()->{
                Map<String,MatterMotionBridge.ProjectLayer> current=new HashMap<>();
                for(MatterMotionBridge.ProjectLayer layer:MatterMotionBridge.projectLayers())current.put(layer.id,layer);
                Set<String> seen=new HashSet<>();
                for(int layerIndex=0;layerIndex<layerCount;layerIndex++) {
                    String id=idsArray.getString(layerIndex);
                    if(id==null||id.isEmpty()||!seen.add(id))return fail("invalid or duplicate target layer");
                    MatterMotionBridge.ProjectLayer layer=current.get(id);
                    if(layer==null)return fail("target layer is no longer in the project: "+id);
                    ids[layerIndex]=id;
                    inPoints[layerIndex]=Math.max(0L,layer.inPointMs);
                    outPoints[layerIndex]=Math.max(0L,layer.outPointMs);
                    JSONArray layerX=xArray.getJSONArray(layerIndex);
                    JSONArray layerY=yArray.getJSONArray(layerIndex);
                    JSONArray layerRotation=rotationArray.getJSONArray(layerIndex);
                    if(layerX.length()!=sampleCount||layerY.length()!=sampleCount||layerRotation.length()!=sampleCount)
                        return fail("sample count mismatch for "+id);
                    boolean hasTimedSample=false;
                    for(int frame=0;frame<sampleCount;frame++) {
                        float x=(float)layerX.getDouble(frame);
                        float y=(float)layerY.getDouble(frame);
                        float rotation=(float)layerRotation.getDouble(frame);
                        if(!Float.isFinite(x)||!Float.isFinite(y)||!Float.isFinite(rotation)
                                ||Math.abs(x)>MAX_COORDINATE||Math.abs(y)>MAX_COORDINATE||Math.abs(rotation)>360000f)
                            return fail("invalid transform sample for "+id);
                        xs[layerIndex][frame]=x;ys[layerIndex][frame]=y;rotations[layerIndex][frame]=rotation;
                        long end=outPoints[layerIndex]>0L?outPoints[layerIndex]:times[sampleCount-1];
                        if(times[frame]>=inPoints[layerIndex]&&times[frame]<=end)hasTimedSample=true;
                    }
                    if(!hasTimedSample)return fail("no bake samples overlap the timing of "+id);
                }
                int baked=MatterMotionBridge.bakeNative(ids,times,xs,ys,rotations,inPoints,outPoints);
                return success(new JSONObject().put("baked",baked).put("keys",sampleCount));
            });
        } catch(Exception e) {
            return fail(String.valueOf(e.getMessage()));
        }
    }

    @JavascriptInterface public boolean hasUndo() {
        if(!allowed("keyframes.write"))return false;
        try { return onMain(MatterMotionBridge::hasNativeUndo); }
        catch(Exception e) { return false; }
    }

    @JavascriptInterface public String undo() {
        if(!allowed("keyframes.write"))return fail("permission keyframes.write not granted");
        try {
            int restored=onMain(MatterMotionBridge::undoLastNativeBake);
            return success(new JSONObject().put("restored",restored));
        } catch(Exception e) {
            return fail(String.valueOf(e.getMessage()));
        }
    }

    @JavascriptInterface public void close() {
        activity.runOnUiThread(activity::finish);
    }

    private static String success(JSONObject body) throws Exception {
        body.put("ok",true);
        return body.toString();
    }
}
