package com.ryn.keyflaw.plugins;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.media.MediaMetadataRetriever;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.BufferedWriter;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Built-in plugin hub and first native plugin. */
public final class PluginsActivity extends Activity {
    private LinearLayout root;
    private PhysicsView world;
    private TextView status;
    private boolean editor;
    private volatile Thread exportThread;
    private volatile Thread nativeBakeThread;
    private volatile boolean cancelExport;
    private Button undoNativeButton;
    private SeekBar gravityYControl,gravityXControl,bounceControl,frictionControl,airControl,timeScaleControl;
    private SeekBar gravityScaleControl,staticFrictionControl,windStrengthControl,sleepThresholdControl;
    private WindDialView windDialControl;
    private Spinner solverQualityControl;
    private LinearLayout layerRows,layerSettingsPanel;
    private TextView layerCountLabel;
    private Button layerCollapseButton;
    private boolean layerRowsExpanded=true;
    private TextView layerSettingsSummary;
    private SeekBar layerWeightControl, layerBounceControl, layerAirControl, layerFrictionControl;
    private SeekBar layerPaddingControl, layerRoundingControl, layerSimplifyControl;
    private SeekBar animatorStrengthControl, animatorSpeedControl;
    private Spinner layerHitboxControl, layerModeControl, layerGroupControl, layerColorControl;
    private Spinner layerNewtonTypeControl, layerTriggerSensorControl, layerTriggerLoopControl;
    private Spinner layerMagnetismTypeControl, layerNewtonCollisionGroupControl;
    private SeekBar layerNewtonGravityControl, layerAngularDampingControl, layerAematicTensionControl, layerAematicDampingControl;
    private SeekBar layerVelocityXControl,layerVelocityYControl,layerAngularVelocityControl;
    private SeekBar layerMagnetismIntensityControl, layerMagnetismDistanceControl;
    private SeekBar layerWaterDensityControl, layerWaterDragControl, layerWaterLiftControl;
    private SeekBar layerGrenadeFuseControl, layerGrenadeRadiusControl, layerGrenadeIntensityControl, layerGrenadeRaysControl;
    private CheckBox layerFixedRotationControl, layerExportContactsControl, layerTeleportableControl,layerHiddenControl;
    private CheckBox layerAcceptsMagnetismControl, layerWaterlikeControl, layerGrenadeEnabledControl;
    private CheckBox[] layerNewtonCollideWithControls=new CheckBox[5];
    private LinearLayout solverSubstepsControl, timeDividerControl, collisionToleranceControl;
    private boolean syncingLayerControls,syncingWorldControls;
    private CheckBox wallLeftControl,wallTopControl,wallRightControl,wallBottomControl,showOutsideCompControl;
    private List<MatterMotionBridge.ProjectLayer> projectLayers = new ArrayList<>();
    private final Set<String> activeLayerIds = new LinkedHashSet<>();
    private final Map<String,Bitmap> artworkCache = new HashMap<>();
    private volatile Thread artworkThread;
    private volatile String artworkWarning="";

    public static void launch(Context c) {
        if (c == null) return;
        Intent i = new Intent(c, PluginsActivity.class);
        if (!(c instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
    }
    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }

    private static int[] newtonBodyColors() {
        return new int[]{0xffa46bca,0xff4f86d8,0xff36b7c8,0xff4fa879,
                0xffe6c14d,0xffe78d42,0xffd95858,0xfff1f3f7};
    }
    private static int nearestNewtonColor(int color) {
        int[] palette=newtonBodyColors();long best=Long.MAX_VALUE;int selected=0;
        for(int i=0;i<palette.length;i++) {
            int a=palette[i],dr=((a>>16)&255)-((color>>16)&255);
            int dg=((a>>8)&255)-((color>>8)&255),db=(a&255)-(color&255);
            long distance=(long)dr*dr+(long)dg*dg+(long)db*db;
            if(distance<best){best=distance;selected=i;}
        }
        return selected;
    }

    private TextView label(String s, int size, int color) {
        TextView v = new TextView(this); v.setText(s); v.setTextSize(size); v.setTextColor(color); return v;
    }
    private GradientDrawable rounded(int color, int radiusDp, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) d.setStroke(dp(1), strokeColor);
        return d;
    }
    private LinearLayout panel() {
        LinearLayout p = new LinearLayout(this); p.setOrientation(1);
        p.setPadding(dp(13), dp(11), dp(13), dp(11));
        p.setBackground(rounded(0xff171f2b, 18, 0xff273448));
        return p;
    }
    private Button action(String s, Runnable r) {
        Button b = new Button(this); b.setText(s); b.setAllCaps(false);
        b.setTextColor(0xfff7f4f1); b.setTextSize(12); b.setPadding(dp(10), dp(4), dp(10), dp(4));
        b.setMinHeight(dp(38)); b.setBackground(rounded(0xff34445c, 13, 0xff536681));
        b.setGravity(android.view.Gravity.CENTER);
        b.setStateListAnimator(null); b.setOnClickListener(v -> r.run()); return b;
    }
    private void spaceButtons(LinearLayout row) {
        for(int i=0;i<row.getChildCount();i++) {
            View child=row.getChildAt(i);
            ViewGroup.LayoutParams raw=child.getLayoutParams();
            LinearLayout.LayoutParams lp=raw instanceof LinearLayout.LayoutParams
                    ?(LinearLayout.LayoutParams)raw:new LinearLayout.LayoutParams(0,-2,1);
            lp.leftMargin=i==0?0:dp(4);
            lp.rightMargin=i==row.getChildCount()-1?0:dp(4);
            child.setLayoutParams(lp);
        }
    }
    private void restoreWorldSettings() {
        if(world==null)return;
        android.content.SharedPreferences p=getSharedPreferences("matter-motion.world-settings",MODE_PRIVATE);
        world.gravity=p.getFloat("gravityY",world.gravity);
        world.gravityX=p.getFloat("gravityX",world.gravityX);
        world.gravityScale=p.getFloat("gravityScale",world.gravityScale);
        world.windX=p.getFloat("windX",world.windX);world.windY=p.getFloat("windY",world.windY);
        world.bounce=p.getFloat("bounce",world.bounce);world.friction=p.getFloat("friction",world.friction);
        world.staticFriction=p.getFloat("staticFriction",world.staticFriction);
        world.airFriction=p.getFloat("airFriction",world.airFriction);
        world.timeScale=p.getFloat("timeScale",world.timeScale);
        world.sleepThreshold=p.getFloat("sleepThreshold",world.sleepThreshold);
        world.solverIterations=p.getInt("solverIterations",world.solverIterations);
        world.solverSubsteps=p.getInt("solverSubsteps",world.solverSubsteps);
        world.timeDivider=p.getFloat("timeDivider",world.timeDivider);
        world.collisionTolerance=p.getFloat("collisionTolerance",world.collisionTolerance);
        world.teleportWalls=p.getBoolean("teleportWalls",world.teleportWalls);
        world.wallLeft=p.getBoolean("wallLeft",world.wallLeft);
        world.wallTop=p.getBoolean("wallTop",world.wallTop);
        world.wallRight=p.getBoolean("wallRight",world.wallRight);
        world.wallBottom=p.getBoolean("wallBottom",world.wallBottom);
        world.showOutsideComp=p.getBoolean("showOutsideComp",world.showOutsideComp);
    }
    private void persistWorldSettings() {
        if(world==null)return;
        getSharedPreferences("matter-motion.world-settings",MODE_PRIVATE).edit()
                .putFloat("gravityY",world.gravity).putFloat("gravityX",world.gravityX)
                .putFloat("gravityScale",world.gravityScale).putFloat("windX",world.windX).putFloat("windY",world.windY)
                .putFloat("bounce",world.bounce).putFloat("friction",world.friction)
                .putFloat("staticFriction",world.staticFriction).putFloat("airFriction",world.airFriction)
                .putFloat("timeScale",world.timeScale).putFloat("sleepThreshold",world.sleepThreshold)
                .putInt("solverIterations",world.solverIterations)
                .putInt("solverSubsteps",world.solverSubsteps)
                .putFloat("timeDivider",world.timeDivider)
                .putFloat("collisionTolerance",world.collisionTolerance)
                .putBoolean("teleportWalls",world.teleportWalls)
                .putBoolean("wallLeft",world.wallLeft).putBoolean("wallTop",world.wallTop)
                .putBoolean("wallRight",world.wallRight).putBoolean("wallBottom",world.wallBottom)
                .putBoolean("showOutsideComp",world.showOutsideComp).apply();
    }
    private void resetWorldSettings() {
        if(world==null)return;
        world.applyPreset("default");world.solverIterations=6;world.solverSubsteps=2;world.timeDivider=1f;world.collisionTolerance=50f;
        world.teleportWalls=false;world.wallLeft=true;world.wallTop=true;world.wallRight=true;world.wallBottom=true;
        world.showOutsideComp=false;world.liveSession=null;
        persistWorldSettings();syncWorldSettings();world.invalidate();
    }
    private void applyWorldPreset(String name) {
        if(world==null)return;
        world.applyPreset(name);persistWorldSettings();syncWorldSettings();
    }
    private void restoreLayerPhysics(Body body) {
        if(body==null||body.targetLayerId==null)return;
        android.content.SharedPreferences p=getSharedPreferences("matter-motion.layer-physics",MODE_PRIVATE);
        String key="layer."+body.targetLayerId+".";
        body.weight=p.getFloat(key+"weight",body.weight);
        body.bounciness=p.getFloat(key+"bounciness",body.bounciness);
        body.frictionFactor=p.getFloat(key+"friction",body.frictionFactor);
        body.airResistance=p.getFloat(key+"airResistance",body.airResistance);
        body.mode=p.getInt(key+"mode",body.mode);
        body.newtonType=p.getInt(key+"newtonType",body.newtonType);
        body.gravityScale=p.getFloat(key+"gravityScale",body.gravityScale);
        body.angularDamping=p.getFloat(key+"angularDamping",body.angularDamping);
        body.aematicTension=p.getFloat(key+"aematicTension",body.aematicTension);
        body.aematicDamping=p.getFloat(key+"aematicDamping",body.aematicDamping);
        body.fixedRotation=p.getBoolean(key+"fixedRotation",body.fixedRotation);
        body.triggerSensorId=p.getString(key+"triggerSensorId",body.triggerSensorId);
        body.triggerLoopType=p.getInt(key+"triggerLoopType",body.triggerLoopType);
        body.exportContacts=p.getBoolean(key+"exportContacts",body.exportContacts);
        body.teleportable=p.getBoolean(key+"teleportable",body.teleportable);
        body.magnetismType=Math.max(0,Math.min(2,p.getInt(key+"magnetismType",body.magnetismType)));
        body.magnetismIntensity=p.getFloat(key+"magnetismIntensity",body.magnetismIntensity);
        body.magnetismDistance=p.getFloat(key+"magnetismDistance",body.magnetismDistance);
        body.acceptsMagnetism=p.getBoolean(key+"acceptsMagnetism",body.acceptsMagnetism);
        body.waterlike=p.getBoolean(key+"waterlike",body.waterlike);
        body.waterDensity=p.getFloat(key+"waterDensity",body.waterDensity);
        body.waterDrag=p.getFloat(key+"waterDrag",body.waterDrag);
        body.waterLift=p.getFloat(key+"waterLift",body.waterLift);
        body.grenadeEnabled=p.getBoolean(key+"grenadeEnabled",body.grenadeEnabled);
        body.grenadeFuseSeconds=p.getFloat(key+"grenadeFuseSeconds",body.grenadeFuseSeconds);
        body.grenadeRadius=p.getFloat(key+"grenadeRadius",body.grenadeRadius);
        body.grenadeIntensity=p.getFloat(key+"grenadeIntensity",body.grenadeIntensity);
        body.grenadeRays=p.getInt(key+"grenadeRays",body.grenadeRays);
        body.newtonCollisionCategory=Math.max(1,Math.min(16,p.getInt(key+"newtonCollisionCategory",body.newtonCollisionCategory)));
        body.newtonCollideWithMask=p.getInt(key+"newtonCollideWithMask",body.newtonCollideWithMask);
        body.group=p.getInt(key+"group",body.group);
        body.hitboxType=Math.max(0,Math.min(4,p.getInt(key+"hitboxType",body.hitboxType)));
        body.hitboxPadding=Math.max(-50f,Math.min(50f,p.getFloat(key+"hitboxPadding",body.hitboxPadding)));
        body.cornerRounding=Math.max(0f,Math.min(30f,p.getFloat(key+"cornerRounding",body.cornerRounding)));
        body.colliderDetail=Math.max(32,Math.min(256,p.getInt(key+"colliderDetail",body.colliderDetail)));
        body.vx=p.getFloat(key+"velocityX",body.vx);
        body.vy=p.getFloat(key+"velocityY",body.vy);
        body.angularVelocity=p.getFloat(key+"angularVelocity",body.angularVelocity);
        body.fillColor=p.getInt(key+"fillColor",body.fillColor);
        body.hidden=p.getBoolean(key+"hidden",body.hidden);
        body.sensor=p.getBoolean(key+"sensor",body.sensor);
        body.animatorMask=p.getInt(key+"animatorMask",body.animatorMask);
        body.animatorAmplitude=p.getFloat(key+"animatorAmplitude",body.animatorAmplitude);
        body.animatorFrequency=p.getFloat(key+"animatorFrequency",body.animatorFrequency);
        body.sleeping=body.mode==2||p.getBoolean(key+"sleeping",body.sleeping);
    }
    private void persistLayerPhysics(Body body) {
        if(body==null||body.targetLayerId==null)return;
        String key="layer."+body.targetLayerId+".";
        getSharedPreferences("matter-motion.layer-physics",MODE_PRIVATE).edit()
                .putFloat(key+"weight",body.weight).putFloat(key+"bounciness",body.bounciness)
                .putFloat(key+"friction",body.frictionFactor).putFloat(key+"airResistance",body.airResistance)
                .putInt(key+"mode",body.mode).putInt(key+"newtonType",body.newtonType)
                .putFloat(key+"gravityScale",body.gravityScale).putFloat(key+"angularDamping",body.angularDamping)
                .putFloat(key+"aematicTension",body.aematicTension).putFloat(key+"aematicDamping",body.aematicDamping)
                .putBoolean(key+"fixedRotation",body.fixedRotation)
                .putString(key+"triggerSensorId",body.triggerSensorId==null?"":body.triggerSensorId)
                .putInt(key+"triggerLoopType",body.triggerLoopType)
                .putBoolean(key+"exportContacts",body.exportContacts).putBoolean(key+"teleportable",body.teleportable)
                .putInt(key+"magnetismType",body.magnetismType)
                .putFloat(key+"magnetismIntensity",body.magnetismIntensity).putFloat(key+"magnetismDistance",body.magnetismDistance)
                .putBoolean(key+"acceptsMagnetism",body.acceptsMagnetism)
                .putBoolean(key+"waterlike",body.waterlike).putFloat(key+"waterDensity",body.waterDensity)
                .putFloat(key+"waterDrag",body.waterDrag).putFloat(key+"waterLift",body.waterLift)
                .putBoolean(key+"grenadeEnabled",body.grenadeEnabled)
                .putFloat(key+"grenadeFuseSeconds",body.grenadeFuseSeconds).putFloat(key+"grenadeRadius",body.grenadeRadius)
                .putFloat(key+"grenadeIntensity",body.grenadeIntensity).putInt(key+"grenadeRays",body.grenadeRays)
                .putInt(key+"newtonCollisionCategory",body.newtonCollisionCategory)
                .putInt(key+"newtonCollideWithMask",body.newtonCollideWithMask)
                .putInt(key+"group",body.group).putInt(key+"hitboxType",body.hitboxType)
                .putFloat(key+"hitboxPadding",body.hitboxPadding).putFloat(key+"cornerRounding",body.cornerRounding)
                .putInt(key+"colliderDetail",body.colliderDetail)
                .putFloat(key+"velocityX",body.vx).putFloat(key+"velocityY",body.vy)
                .putFloat(key+"angularVelocity",body.angularVelocity).putInt(key+"fillColor",body.fillColor)
                .putBoolean(key+"hidden",body.hidden)
                .putBoolean(key+"sensor",body.sensor).putInt(key+"animatorMask",body.animatorMask)
                .putFloat(key+"animatorAmplitude",body.animatorAmplitude)
                .putFloat(key+"animatorFrequency",body.animatorFrequency)
                .putBoolean(key+"sleeping",body.sleeping).apply();
    }

    private void syncWorldSettings() {
        if(world==null)return;
        syncingWorldControls=true;
        if(gravityYControl!=null)gravityYControl.setProgress(Math.max(0,Math.min(200,Math.round(world.gravity/9.8f))));
        if(gravityXControl!=null)gravityXControl.setProgress(Math.max(0,Math.min(200,100+Math.round(world.gravityX/9.8f))));
        if(bounceControl!=null)bounceControl.setProgress(Math.max(0,Math.min(100,Math.round(world.bounce*100f))));
        if(frictionControl!=null)frictionControl.setProgress(Math.max(0,Math.min(100,Math.round(world.friction*100f))));
        if(airControl!=null)airControl.setProgress(Math.max(0,Math.min(100,Math.round(world.airFriction*1000f))));
        if(timeScaleControl!=null)timeScaleControl.setProgress(Math.max(0,Math.min(200,Math.round(world.timeScale*100f))));
        if(gravityScaleControl!=null)gravityScaleControl.setProgress(Math.max(0,Math.min(200,Math.round(world.gravityScale*100f))));
        if(staticFrictionControl!=null)staticFrictionControl.setProgress(Math.max(0,Math.min(100,Math.round(world.staticFriction*100f))));
        float windStrength=(float)Math.sqrt(world.windX*world.windX+world.windY*world.windY);
        float windAngle=(float)Math.toDegrees(Math.atan2(world.windY,world.windX));
        if(windAngle<0f)windAngle+=360f;
        if(windDialControl!=null)windDialControl.setDirection(windAngle);
        if(windStrengthControl!=null)windStrengthControl.setProgress(Math.max(0,Math.min(500,Math.round(windStrength))));
        if(sleepThresholdControl!=null)sleepThresholdControl.setProgress(Math.max(0,Math.min(50,Math.round(world.sleepThreshold*10f))));
        if(solverQualityControl!=null)solverQualityControl.setSelection(world.solverIterations<=4?0:(world.solverIterations<=8?1:2));
        if(solverSubstepsControl!=null)((SeekBar)solverSubstepsControl.getChildAt(1)).setProgress(Math.max(1,Math.min(8,world.solverSubsteps)));
        if(timeDividerControl!=null)((SeekBar)timeDividerControl.getChildAt(1)).setProgress(Math.max(0,Math.min(100,Math.round((world.timeDivider-.1f)/4.9f*100f))));
        if(collisionToleranceControl!=null)((SeekBar)collisionToleranceControl.getChildAt(1)).setProgress(Math.max(1,Math.min(100,Math.round(world.collisionTolerance))));
        if(wallLeftControl!=null)wallLeftControl.setChecked(world.wallLeft);
        if(wallTopControl!=null)wallTopControl.setChecked(world.wallTop);
        if(wallRightControl!=null)wallRightControl.setChecked(world.wallRight);
        if(wallBottomControl!=null)wallBottomControl.setChecked(world.wallBottom);
        if(showOutsideCompControl!=null)showOutsideCompControl.setChecked(world.showOutsideComp);
        syncingWorldControls=false;
    }
    private interface SettingValue { void changed(int value); }
    private SeekBar layerPropertySlider(LinearLayout parent,String title,int max,int initial,SettingValue listener) {
        LinearLayout column=new LinearLayout(this);column.setOrientation(1);
        TextView caption=label(title,11,0xffdce4ed);column.addView(caption);
        SeekBar seek=new SeekBar(this);seek.setMax(max);seek.setProgress(initial);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffd6a38d));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(0xfff0d1c2));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int n,boolean user){if(!syncingLayerControls&&user)listener.changed(n);}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        column.addView(seek,new LinearLayout.LayoutParams(-1,dp(28)));
        parent.addView(column,new LinearLayout.LayoutParams(0,-2,1));
        return seek;
    }
    private CheckBox worldCheck(String title,boolean checked,CompoundButton.OnCheckedChangeListener listener) {
        CheckBox box=new CheckBox(this);
        box.setText(title);box.setTextColor(0xffcdd7e3);box.setTextSize(11);
        box.setButtonTintList(android.content.res.ColorStateList.valueOf(0xffd6a38d));
        box.setChecked(checked);box.setOnCheckedChangeListener(listener);
        return box;
    }

    private LinearLayout settingSlider(String title,int max,int initial,SettingValue listener) {
        LinearLayout column=new LinearLayout(this);column.setOrientation(1);
        TextView caption=label(title,11,0xffdce4ed);column.addView(caption);
        SeekBar seek=new SeekBar(this);seek.setMax(max);seek.setProgress(initial);
        seek.setPadding(dp(1),0,dp(5),0);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffd6a38d));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(0xfff0d1c2));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int n,boolean user){if(user)listener.changed(n);}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        if("Animator strength".equals(title))animatorStrengthControl=seek;
        else if("Animator speed".equals(title))animatorSpeedControl=seek;
        else if("Gravity Y".equals(title))gravityYControl=seek;
        else if("Gravity X".equals(title))gravityXControl=seek;
        else if("Bounce".equals(title))bounceControl=seek;
        else if("Friction".equals(title))frictionControl=seek;
        else if("Air resistance".equals(title))airControl=seek;
        else if("Time scale".equals(title))timeScaleControl=seek;
        else if("Gravity scale".equals(title))gravityScaleControl=seek;
        else if("Static friction".equals(title))staticFrictionControl=seek;
        else if("Wind strength".equals(title))windStrengthControl=seek;
        else if("Sleep threshold".equals(title))sleepThresholdControl=seek;
        column.addView(seek,new LinearLayout.LayoutParams(-1,dp(27)));
        return column;
    }
    private interface WindDirectionChanged { void changed(float degrees); }
    private final class WindDialView extends View {
        private final Paint dialPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private float directionDegrees;
        private WindDirectionChanged listener;
        WindDialView(Context context){super(context);setMinimumWidth(dp(88));setMinimumHeight(dp(88));}
        void setDirection(float degrees){directionDegrees=(degrees%360f+360f)%360f;invalidate();}
        void setOnDirectionChanged(WindDirectionChanged callback){listener=callback;}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float cx=getWidth()*.5f,cy=getHeight()*.5f,r=Math.max(dp(25),Math.min(getWidth(),getHeight())*.38f);
            dialPaint.setStyle(Paint.Style.FILL);dialPaint.setColor(0xff111a26);canvas.drawCircle(cx,cy,r+dp(5),dialPaint);
            dialPaint.setStyle(Paint.Style.STROKE);dialPaint.setStrokeWidth(dp(1.5f));dialPaint.setColor(0xff65768e);canvas.drawCircle(cx,cy,r,dialPaint);
            dialPaint.setStrokeWidth(dp(1));dialPaint.setColor(0xff35445a);
            canvas.drawLine(cx-r,cy,cx+r,cy,dialPaint);canvas.drawLine(cx,cy-r,cx,cy+r,dialPaint);
            float rad=(float)Math.toRadians(directionDegrees);
            float ex=cx+(float)Math.cos(rad)*r*.82f,ey=cy+(float)Math.sin(rad)*r*.82f;
            dialPaint.setStrokeWidth(dp(3));dialPaint.setStrokeCap(Paint.Cap.ROUND);dialPaint.setColor(0xffd6a38d);canvas.drawLine(cx,cy,ex,ey,dialPaint);
            dialPaint.setStyle(Paint.Style.FILL);canvas.drawCircle(ex,ey,dp(4),dialPaint);canvas.drawCircle(cx,cy,dp(4),dialPaint);
            dialPaint.setTextSize(dp(8));dialPaint.setTextAlign(Paint.Align.CENTER);dialPaint.setColor(0xff9baabd);
            canvas.drawText("N",cx,cy-r-dp(5),dialPaint);canvas.drawText("E",cx+r+dp(6),cy+dp(3),dialPaint);
            canvas.drawText("S",cx,cy+r+dp(12),dialPaint);canvas.drawText("W",cx-r-dp(6),cy+dp(3),dialPaint);
            dialPaint.setTextSize(dp(8));dialPaint.setColor(0xffe4c5b6);
            canvas.drawText(Math.round(directionDegrees)+"°",cx,cy+r+dp(22),dialPaint);
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent event){
            if(event.getAction()!=android.view.MotionEvent.ACTION_DOWN&&event.getAction()!=android.view.MotionEvent.ACTION_MOVE)return true;
            float dx=event.getX()-getWidth()*.5f,dy=event.getY()-getHeight()*.5f;
            if(dx*dx+dy*dy<dp(8)*dp(8))return true;
            float degrees=(float)Math.toDegrees(Math.atan2(dy,dx));
            if(degrees<0f)degrees+=360f;
            setDirection(degrees);if(listener!=null)listener.changed(directionDegrees);
            return true;
        }
    }
    private void setWindDirection(float degrees){
        if(world==null)return;
        float strength=(float)Math.sqrt(world.windX*world.windX+world.windY*world.windY);
        float rad=(float)Math.toRadians(degrees);
        world.windX=(float)Math.cos(rad)*strength;world.windY=(float)Math.sin(rad)*strength;
        world.invalidate();persistWorldSettings();
    }
    private void setWindStrength(float strength){
        if(world==null)return;
        float angle=(float)Math.atan2(world.windY,world.windX);
        world.windX=(float)Math.cos(angle)*strength;world.windY=(float)Math.sin(angle)*strength;
        world.invalidate();persistWorldSettings();
    }

    private void page(String title, String subtitle) {
        root = new LinearLayout(this); root.setOrientation(1);
        root.setPadding(dp(18),dp(18),dp(18),dp(24)); root.setBackgroundColor(0xff0b0f16);
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        scroll.setClipToPadding(false); scroll.addView(root,new ScrollView.LayoutParams(-1,-2)); setContentView(scroll);
        TextView h=label(title,24,0xfff7e8de); h.setTypeface(null,1); root.addView(h);
        TextView sub=label(subtitle,13,0xffaeb9c8);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(13);root.addView(sub,p);
    }
    private void section(String s) {
        TextView v=label(s.toUpperCase(java.util.Locale.US),11,0xffc99f8e);
        v.setTypeface(null,1); v.setLetterSpacing(.11f);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(15);p.bottomMargin=dp(8);root.addView(v,p);
    }
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xff10151d);
        getWindow().setNavigationBarColor(0xff10151d);
        ensureBundledNewtonLite();
        home();
    }

    private void ensureBundledNewtonLite() {
        android.content.SharedPreferences prefs=getSharedPreferences("plugin-registry",MODE_PRIVATE);
        if(prefs.getBoolean("newton-lite.bundled-checked",false))return;
        try {
            if(PluginRegistry.find(this,"newton-lite")==null) {
                try(java.io.InputStream input=getAssets().open("newton-lite-plugin.zip")) {
                    PluginRegistry.installZip(this,input);
                }
            }
            prefs.edit().putBoolean("newton-lite.bundled-checked",true).apply();
        } catch(Exception e) {
            Toast.makeText(this,"Newton Lite setup failed: "+e.getMessage(),Toast.LENGTH_LONG).show();
        }
    }

    private void home() {
        editor=false;
        page("Plugins","Tools that connect directly to your open Keyflaw project.");
        LinearLayout card=panel();
        TextView eyebrow=label("BUILT-IN PLUGIN  ·  ENABLED",10,0xffe3b9a7);eyebrow.setTypeface(null,1);card.addView(eyebrow);
        TextView name=label("Matter Motion",22,0xfffff7f1);name.setTypeface(null,1);
        LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.topMargin=dp(5);card.addView(name,np);
        card.addView(label("Standalone 2D motion workspace with its own rigid-body solver, hitboxes, joints, sensors, animators and editable native keyframe baking.",13,0xffb7c2d0));
        TextView meta=label("ID  matter-motion     HOST API  1.0",10,0xff8f9db0);
        LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);mp.topMargin=dp(11);card.addView(meta,mp);
        android.content.SharedPreferences prefs=getSharedPreferences("plugin-registry",MODE_PRIVATE);
        boolean enabled=prefs.getBoolean("matter-motion.enabled",true);
        Switch toggle=new Switch(this);toggle.setText("Matter Motion enabled");toggle.setTextColor(0xfff0e9e4);toggle.setChecked(enabled);
        LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,-2);tp.topMargin=dp(7);card.addView(toggle,tp);
        Button open=action("Open Matter Motion  ›",this::physics);open.setEnabled(enabled);
        LinearLayout.LayoutParams op=new LinearLayout.LayoutParams(-1,-2);op.topMargin=dp(8);card.addView(open,op);
        toggle.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("matter-motion.enabled",on).apply();open.setEnabled(on);});
        root.addView(card);

        section("WEB PLUGINS");
        List<PluginRegistry.Plugin> installedWebPlugins=PluginRegistry.scan(this);
        if(installedWebPlugins.isEmpty()) {
            root.addView(label("No web plugins installed. Install a ZIP package to add one here.",12,0xffaeb9c8));
        }
        for(PluginRegistry.Plugin webPlugin:installedWebPlugins) {
            LinearLayout webCard=panel();
            TextView webName=label(webPlugin.name+"  v"+webPlugin.version,16,0xfff4f0eb);
            webName.setTypeface(null,1);webCard.addView(webName);
            webCard.addView(label(webPlugin.description,12,0xffaeb9c8));
            LinearLayout webActions=new LinearLayout(this);webActions.setOrientation(0);
            webActions.addView(action("Open",()->PluginWebActivity.launch(this,webPlugin.id)),
                    new LinearLayout.LayoutParams(0,-2,1));
            webActions.addView(action("Remove",()->{
                PluginRegistry.uninstall(this,webPlugin.id);
                Toast.makeText(this,"Removed "+webPlugin.name,Toast.LENGTH_SHORT).show();
                home();
            }),new LinearLayout.LayoutParams(0,-2,1));
            spaceButtons(webActions);webCard.addView(webActions);root.addView(webCard);
        }
        root.addView(action("Install plugin (.zip)",this::pickWebPlugin));

        section("VIDEO EXPORT");
        LinearLayout exportCard=panel();
        TextView exportTitle=label("High-quality video export",16,0xfff4f0eb);exportTitle.setTypeface(null,1);exportCard.addView(exportTitle);
        Switch qualitySwitch=new Switch(this);qualitySwitch.setText("Boost export quality (H.264 / HEVC)");qualitySwitch.setTextColor(0xffe6edf5);
        qualitySwitch.setChecked(getSharedPreferences("plugin-registry",MODE_PRIVATE).getBoolean("export.high_quality",false));
        qualitySwitch.setOnCheckedChangeListener((v,on)->ExportQualityBridge.setHighQuality(this,on));
        exportCard.addView(qualitySwitch);
        exportCard.addView(label("Raises the encoder bitrate for new H.264 / HEVC exports. Changing this option clears only Keyflaw's cached MP4 results so an older export cannot be reused. It does not upscale the composition or restore detail already lost in source media.",12,0xffaeb9c8));
        root.addView(exportCard);

        section("CONNECTED PROJECT");
        LinearLayout projectCard=panel();
        projectCard.addView(label(MatterMotionBridge.compositionSummary(),14,0xffeef1f5));
        projectCard.addView(label(MatterMotionBridge.selectionSummary(),12,0xffaeb9c8));
        root.addView(projectCard);
        root.addView(action("Back to Keyflaw",this::finish));
    }

    private static final int REQUEST_INSTALL_WEB_PLUGIN=4201;

    private void pickWebPlugin() {
        try {
            Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{
                            "application/zip","application/x-zip-compressed","application/octet-stream"
                    });
            startActivityForResult(pick,REQUEST_INSTALL_WEB_PLUGIN);
        } catch(Exception e) {
            Toast.makeText(this,"Could not open the file picker: "+e.getMessage(),Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=REQUEST_INSTALL_WEB_PLUGIN||resultCode!=RESULT_OK||data==null||data.getData()==null)return;
        try(InputStream input=getContentResolver().openInputStream(data.getData())) {
            if(input==null)throw new java.io.IOException("The selected ZIP could not be opened");
            String id=PluginRegistry.installZip(this,input);
            Toast.makeText(this,"Installed plugin: "+id,Toast.LENGTH_LONG).show();
            home();
        } catch(Exception e) {
            Toast.makeText(this,"Plugin install failed: "+e.getMessage(),Toast.LENGTH_LONG).show();
            home();
        }
    }

    private void physics() {
        editor=true;
        projectLayers=MatterMotionBridge.projectLayers();
        activeLayerIds.clear();
        Set<String> rootIds=new HashSet<>();
        for(MatterMotionBridge.ProjectLayer layer:projectLayers) rootIds.add(layer.id);
        for(String id: MatterMotionBridge.selectedLayerIds()) if(rootIds.contains(id)) activeLayerIds.add(id);
        // Selected layers are dynamic candidates. All other visible layers remain
        // in the world as static blockers; only explicit Inactive mode removes them.

        page("Matter Motion","Live 2D scene · select a layer to edit its physics.");
        final LinearLayout workspaceShell=root;
        final String[] workspaceNames={"VIEW","LAYERS","MOTION","WORLD","BAKE"};
        final LinearLayout[] workspacePages=new LinearLayout[workspaceNames.length];
        final ScrollView[] workspaceScrolls=new ScrollView[workspaceNames.length];
        final Button[] workspaceTabs=new Button[workspaceNames.length];
        LinearLayout workspaceNav=new LinearLayout(this);workspaceNav.setOrientation(0);
        workspaceNav.setPadding(0,0,0,dp(7));
        for(int i=0;i<workspaceNames.length;i++){
            final int tabIndex=i;
            ScrollView tabScroll=new ScrollView(this);tabScroll.setFillViewport(true);tabScroll.setClipToPadding(false);
            LinearLayout tabPage=new LinearLayout(this);tabPage.setOrientation(1);
            tabPage.setPadding(dp(5),dp(7),dp(5),dp(14));
            tabScroll.addView(tabPage,new ScrollView.LayoutParams(-1,-2));
            workspaceScrolls[i]=tabScroll;workspacePages[i]=tabPage;
            Button tab=action(workspaceNames[i],()->{
                for(int j=0;j<workspacePages.length;j++){
                    workspaceScrolls[j].setVisibility(j==tabIndex?View.VISIBLE:View.GONE);
                    boolean selected=j==tabIndex;
                    workspaceTabs[j].setBackground(rounded(selected?0xff3b4658:0xff151d29,8,selected?0xffd6a38d:0xff2b394b));
                    workspaceTabs[j].setTextColor(selected?0xffffe8dc:0xffaab7c7);
                }
            });
            tab.setAllCaps(false);tab.setTextSize(10);tab.setMinHeight(dp(36));tab.setPadding(dp(2),0,dp(2),0);
            tab.setBackground(rounded(i==0?0xff3b4658:0xff151d29,8,i==0?0xffd6a38d:0xff2b394b));
            tab.setTextColor(i==0?0xffffe8dc:0xffaab7c7);
            workspaceTabs[i]=tab;
            LinearLayout.LayoutParams tabParams=new LinearLayout.LayoutParams(0,dp(38),1f);
            if(i>0)tabParams.leftMargin=dp(4);
            workspaceNav.addView(tab,tabParams);
        }
        FrameLayout workspaceHost=new FrameLayout(this);
        for(int i=0;i<workspaceScrolls.length;i++){
            workspaceHost.addView(workspaceScrolls[i],new FrameLayout.LayoutParams(-1,-1));
            workspaceScrolls[i].setVisibility(i==0?View.VISIBLE:View.GONE);
        }
        workspaceShell.addView(workspaceNav,new LinearLayout.LayoutParams(-1,-2));
        status=label("Ready · unselected layers remain static blockers",11,0xffb8c3d1);
        LinearLayout.LayoutParams globalStatusP=new LinearLayout.LayoutParams(-1,-2);
        globalStatusP.bottomMargin=dp(6);workspaceShell.addView(status,globalStatusP);
        int workspaceHeight=Math.max(dp(420),getResources().getDisplayMetrics().heightPixels-dp(250));
        workspaceShell.addView(workspaceHost,new LinearLayout.LayoutParams(-1,workspaceHeight));
        root=workspacePages[0];
        LinearLayout stage=panel();
        TextView stageTitle=label("PHYSICS VIEWPORT",10,0xffd2a18e);stageTitle.setTypeface(null,1);stageTitle.setLetterSpacing(.12f);stage.addView(stageTitle);
        TextView viewportNote=label("COMPOSITION PREVIEW  ·  tap a layer to inspect it · green lines show collision pieces",10,0xffaeb9c8);
        LinearLayout.LayoutParams viewportNoteP=new LinearLayout.LayoutParams(-1,-2);viewportNoteP.topMargin=dp(4);stage.addView(viewportNote,viewportNoteP);
        world=new PhysicsView(this);
        restoreWorldSettings();
        world.selectionChanged=()->{syncLayerSettings();refreshProjectLayerRows();};
        // This is a plugin-owned composition workspace. All source layers remain
        // visible and collide. Layer toggles choose which layers move and get baked.
        world.setProjectLayers(projectLayers);
        world.setActiveLayerIds(activeLayerIds);
        loadProjectArtwork(projectLayers);
        float screenDp=getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density;
        int previewWidth=Math.max(dp(200),(int)(screenDp-dp(58)));
        int previewHeight=Math.max(dp(220),Math.min(dp(430),(int)(previewWidth*(world.compH/(float)Math.max(1,world.compW)))));
        LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(-1,previewHeight);wp.topMargin=dp(10);
        stage.addView(world,wp);
        LinearLayout viewportTools=new LinearLayout(this);viewportTools.setOrientation(0);
        viewportTools.setPadding(0,dp(6),0,0);
        viewportTools.addView(action("Hitboxes",()->{
            world.toggleHitboxOverlay();
            status.setText(world.showHitboxes?"Collider overlay enabled":"Collider overlay hidden");
        }),new LinearLayout.LayoutParams(0,dp(34),1));
        viewportTools.addView(action("Hand tool",()->{
            world.handToolEnabled=!world.handToolEnabled;
            status.setText(world.handToolEnabled?"Drag selected objects":"Tap objects to select");
        }),new LinearLayout.LayoutParams(0,dp(34),1));
        viewportTools.addView(action("Fit view",()->{world.fitComposition();world.invalidate();}),new LinearLayout.LayoutParams(0,dp(34),1));
        spaceButtons(viewportTools);stage.addView(viewportTools);
        root.addView(stage);

        root=workspacePages[1];
        LinearLayout layerSectionHeader=new LinearLayout(this);layerSectionHeader.setOrientation(0);
        layerSectionHeader.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView layerSectionTitle=label("LAYERS",11,0xffc99f8e);layerSectionTitle.setTypeface(null,1);layerSectionTitle.setLetterSpacing(.11f);
        layerSectionHeader.addView(layerSectionTitle,new LinearLayout.LayoutParams(0,-2,1));
        layerCollapseButton=action("Hide  −",()->{
            layerRowsExpanded=!layerRowsExpanded;
            layersPanelVisibility(layerRowsExpanded);
            layerCollapseButton.setText(layerRowsExpanded?"Hide  −":"Show  +");
        });
        layerSectionHeader.addView(layerCollapseButton,new LinearLayout.LayoutParams(-2,dp(30)));
        LinearLayout.LayoutParams sectionHeaderP=new LinearLayout.LayoutParams(-1,-2);
        sectionHeaderP.topMargin=dp(14);sectionHeaderP.bottomMargin=dp(6);root.addView(layerSectionHeader,sectionHeaderP);
        LinearLayout layersPanel=panel();
        LinearLayout layerHeader=new LinearLayout(this);layerHeader.setOrientation(0);
        layerHeader.setGravity(android.view.Gravity.CENTER_VERTICAL);
        layerCountLabel=label("",10,0xffaeb9c8);
        layerHeader.addView(layerCountLabel,new LinearLayout.LayoutParams(0,-2,1));
        layersPanel.addView(layerHeader);
        LinearLayout layerToolbar=new LinearLayout(this);layerToolbar.setOrientation(0);
        layerToolbar.addView(action("Selected",this::useKeyflawSelection),new LinearLayout.LayoutParams(0,dp(32),1));
        layerToolbar.addView(action("All",this::enableAllProjectLayers),new LinearLayout.LayoutParams(0,dp(32),1));
        layerToolbar.addView(action("None",this::disableAllProjectLayers),new LinearLayout.LayoutParams(0,dp(32),1));
        layerToolbar.addView(action("Refresh",this::refreshFromEditor),new LinearLayout.LayoutParams(0,dp(32),1));
        spaceButtons(layerToolbar);
        LinearLayout.LayoutParams toolbarP=new LinearLayout.LayoutParams(-1,-2);toolbarP.topMargin=dp(5);layersPanel.addView(layerToolbar,toolbarP);
        layerRows=new LinearLayout(this);layerRows.setOrientation(1);
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(6);layersPanel.addView(layerRows,rp);
        if(projectLayers.isEmpty()) {
            TextView empty=label("No project layers found. Open a composition in Keyflaw and refresh the layer list.",11,0xffb6c2d0);
            empty.setPadding(dp(8),dp(10),dp(8),dp(10));layerRows.addView(empty);
        }
        refreshProjectLayerRows();
        currentLayersPanel=layersPanel;
        root.addView(layersPanel);

        section("PLAYBACK");
        LinearLayout playback=panel();
        TextView timelineLabel=label("Preview  0.00 s",12,0xffe6e9ef);playback.addView(timelineLabel);
        SeekBar timeline=new SeekBar(this);timeline.setMax(Math.max(1,(int)Math.ceil(MatterMotionBridge.compositionDurationSeconds()*Math.max(1,MatterMotionBridge.compositionFps()))));timeline.setProgress(0);
        timeline.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffd6a38d));
        timeline.setThumbTintList(android.content.res.ColorStateList.valueOf(0xfff2d6c6));
        timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int n,boolean u){if(u){world.previewAtFrame(n);timelineLabel.setText(String.format(java.util.Locale.US,"Preview  %.2f s",n/(double)Math.max(1,MatterMotionBridge.compositionFps())));}}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        playback.addView(timeline);
        LinearLayout playRow=new LinearLayout(this);playRow.setOrientation(0);
        playRow.addView(action("Play / pause",()->{world.running=!world.running;status.setText(world.running?"Playing":"Paused");world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        playRow.addView(action("Reset",()->{world.reset();status.setText("Physics reset");}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(playRow);
        playback.addView(playRow);
        status.setText("Ready · selected layers move; unselected layers block");
        root.addView(playback);

        section("LAYER SETTINGS");
        LinearLayout inspector=panel();layerSettingsPanel=inspector;inspector.setVisibility(View.GONE);
        layerSettingsSummary=label("Select a layer row or a shape in the preview to edit its physics.",12,0xffb8c3d1);
        inspector.addView(layerSettingsSummary);
        LinearLayout layerPhysicalRow=new LinearLayout(this);layerPhysicalRow.setOrientation(0);
        layerWeightControl=layerPropertySlider(layerPhysicalRow,"Density",400,100,n->updateSelectedBody(body->body.weight=Math.max(.1f,n/100f)));
        layerBounceControl=layerPropertySlider(layerPhysicalRow,"Bounciness",100,100,n->updateSelectedBody(body->body.bounciness=n/100f));
        spaceButtons(layerPhysicalRow);inspector.addView(layerPhysicalRow);
        LinearLayout layerAirRow=new LinearLayout(this);layerAirRow.setOrientation(0);
        layerAirControl=layerPropertySlider(layerAirRow,"Linear damping",200,0,n->updateSelectedBody(body->body.airResistance=n/100f));
        layerFrictionControl=layerPropertySlider(layerAirRow,"Friction",100,100,n->updateSelectedBody(body->body.frictionFactor=n/100f));
        spaceButtons(layerAirRow);inspector.addView(layerAirRow);
        Spinner hitboxSpinner=new Spinner(this);layerHitboxControl=hitboxSpinner;
        hitboxSpinner.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Exact shape","Rectangle","Ellipse","Circle","Convex hull"}));
        hitboxSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> a){}
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){
                if(!syncingLayerControls&&world!=null&&world.selected>=0)world.setSelectedHitbox(p);
            }
        });
        inspector.addView(hitboxSpinner);

        TextView colliderAdvancedToggle=label("COLLIDER ADVANCED  +",10,0xffc99f8e);
        colliderAdvancedToggle.setTypeface(null,1);
        colliderAdvancedToggle.setPadding(dp(3),dp(8),dp(3),dp(5));
        LinearLayout colliderAdvanced=new LinearLayout(this);colliderAdvanced.setOrientation(1);
        colliderAdvanced.setVisibility(View.GONE);
        LinearLayout paddingRow=new LinearLayout(this);paddingRow.setOrientation(0);
        layerPaddingControl=layerPropertySlider(paddingRow,"Padding (−50…+50 px)",100,50,n->{
            updateSelectedBody(body->body.hitboxPadding=n-50f);
            if(world!=null)world.rebuildSelectedHitbox();
        });
        layerRoundingControl=layerPropertySlider(paddingRow,"Corner radius",30,0,n->{
            updateSelectedBody(body->body.cornerRounding=n);
            if(world!=null)world.rebuildSelectedHitbox();
        });
        spaceButtons(paddingRow);colliderAdvanced.addView(paddingRow);
        LinearLayout simplifyRow=new LinearLayout(this);simplifyRow.setOrientation(0);
        layerSimplifyControl=layerPropertySlider(simplifyRow,"Mesh precision",100,32,n->{
            updateSelectedBody(body->body.colliderDetail=32+Math.round(n*2.24f));
            if(world!=null)world.rebuildSelectedHitbox();
        });
        spaceButtons(simplifyRow);colliderAdvanced.addView(simplifyRow);
        colliderAdvancedToggle.setOnClickListener(v->{
            boolean open=colliderAdvanced.getVisibility()!=View.VISIBLE;
            colliderAdvanced.setVisibility(open?View.VISIBLE:View.GONE);
            colliderAdvancedToggle.setText(open?"COLLIDER ADVANCED  −":"COLLIDER ADVANCED  +");
        });
        inspector.addView(colliderAdvancedToggle);inspector.addView(colliderAdvanced);

        TextView modeGroupTitle=label("MODE  ·  COLLISION GROUP",10,0xffc99f8e);
        modeGroupTitle.setTypeface(null,1);
        LinearLayout.LayoutParams modeGroupTitleP=new LinearLayout.LayoutParams(-1,-2);
        modeGroupTitleP.topMargin=dp(8);inspector.addView(modeGroupTitle,modeGroupTitleP);
        LinearLayout layerSelectors=new LinearLayout(this);layerSelectors.setOrientation(0);
        Spinner modes=new Spinner(this);layerModeControl=modes;
        modes.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Dynamic","Static","Sleeping","Kinematic","Inactive"}));
        modes.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> a){}
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){
                if(!syncingLayerControls&&world!=null&&world.selected>=0){
                    Body body=world.bodies.get(world.selected);body.mode=p;body.newtonType=-1;
                    body.sleeping=(p==2);if(p==0)body.sleeping=false;
                    if(p==3){body.sleeping=false;body.kinematicReleased=false;}
                    persistLayerPhysics(body);world.liveSession=null;world.invalidate();
                }
            }
        });
        layerSelectors.addView(modes,new LinearLayout.LayoutParams(0,-2,1));
        Spinner groups=new Spinner(this);layerGroupControl=groups;
        String[] gs={"No group","Group 1","Group 2","Group 3","Group 4","Group 5","Group 6","Group 7","Group 8"};
        groups.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,gs));
        groups.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> a){}
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){
                if(!syncingLayerControls&&world!=null&&world.selected>=0){
                    Body body=world.bodies.get(world.selected);body.group=p;persistLayerPhysics(body);
                    world.liveSession=null;world.invalidate();
                }
            }
        });
        layerSelectors.addView(groups,new LinearLayout.LayoutParams(0,-2,1));
        inspector.addView(layerSelectors);
        TextView newtonToggle=label("NEWTON BODY PROPERTIES  +",11,0xffe2baa8);
        newtonToggle.setTypeface(null,1);newtonToggle.setPadding(dp(4),dp(10),dp(4),dp(7));
        LinearLayout newtonPanel=new LinearLayout(this);newtonPanel.setOrientation(1);newtonPanel.setVisibility(View.GONE);
        newtonPanel.addView(label("Newton body types and physical controls. Classic mode preserves existing Matter Motion settings.",10,0xffaeb9c8));
        layerNewtonTypeControl=new Spinner(this);
        layerNewtonTypeControl.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Classic mode","Dynamic","Static","Kinematic","Dormant","AEmatic","Dead","Triggermatic"}));
        layerNewtonTypeControl.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> a){}
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){
                if(syncingLayerControls||world==null||world.selected<0)return;
                Body body=world.bodies.get(world.selected);
                int[] types={-1,MatterMotionEngine.NEWTON_DYNAMIC,MatterMotionEngine.NEWTON_STATIC,
                    MatterMotionEngine.NEWTON_KINEMATIC,MatterMotionEngine.NEWTON_DORMANT,
                    MatterMotionEngine.NEWTON_AEMATIC,MatterMotionEngine.NEWTON_DEAD,MatterMotionEngine.NEWTON_TRIGGERMATIC};
                body.newtonType=types[Math.max(0,Math.min(types.length-1,p))];
                body.dormantAwake=false;body.triggerActive=false;body.kinematicReleased=false;
                persistLayerPhysics(body);world.liveSession=null;world.invalidate();
            }
        });
        newtonPanel.addView(layerNewtonTypeControl,new LinearLayout.LayoutParams(-1,dp(40)));
        LinearLayout newtonRowA=new LinearLayout(this);newtonRowA.setOrientation(0);
        layerNewtonGravityControl=layerPropertySlider(newtonRowA,"Body gravity scale",400,300,
            n->updateSelectedBody(body->body.gravityScale=(n-200)/100f));
        layerAngularDampingControl=layerPropertySlider(newtonRowA,"Angular damping",100,0,
            n->updateSelectedBody(body->body.angularDamping=n/100f));
        spaceButtons(newtonRowA);newtonPanel.addView(newtonRowA);
        TextView initialMotionTitle=label("INITIAL VELOCITY  ·  LINEAR / ANGULAR",10,0xffc99f8e);
        initialMotionTitle.setTypeface(null,1);initialMotionTitle.setPadding(dp(3),dp(8),dp(3),dp(3));
        newtonPanel.addView(initialMotionTitle);
        LinearLayout velocityRow=new LinearLayout(this);velocityRow.setOrientation(0);
        layerVelocityXControl=layerPropertySlider(velocityRow,"Velocity X",3000,1500,
                n->updateSelectedBody(body->body.vx=n-1500f));
        layerVelocityYControl=layerPropertySlider(velocityRow,"Velocity Y",3000,1500,
                n->updateSelectedBody(body->body.vy=n-1500f));
        spaceButtons(velocityRow);newtonPanel.addView(velocityRow);
        LinearLayout angularVelocityRow=new LinearLayout(this);angularVelocityRow.setOrientation(0);
        layerAngularVelocityControl=layerPropertySlider(angularVelocityRow,"Angular velocity (rad/s)",240,120,
                n->updateSelectedBody(body->body.angularVelocity=(n-120)/20f));
        spaceButtons(angularVelocityRow);newtonPanel.addView(angularVelocityRow);
        TextView colorTitle=label("PREVIEW COLOR",10,0xffc99f8e);
        colorTitle.setTypeface(null,1);colorTitle.setPadding(dp(3),dp(8),dp(3),dp(3));
        newtonPanel.addView(colorTitle);
        layerColorControl=new Spinner(this);
        layerColorControl.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Violet","Blue","Cyan","Green","Yellow","Orange","Red","White"}));
        layerColorControl.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> a){}
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){
                if(!syncingLayerControls&&world!=null&&world.selected>=0)
                    updateSelectedBody(body->body.fillColor=newtonBodyColors()[Math.max(0,Math.min(7,p))]);
            }
        });
        newtonPanel.addView(layerColorControl,new LinearLayout.LayoutParams(-1,dp(38)));
        layerHiddenControl=worldCheck("Hide body in Newton preview (still collides)",false,(button,value)->{
            if(!syncingLayerControls)updateSelectedBody(body->body.hidden=value);
        });
        newtonPanel.addView(layerHiddenControl);

        LinearLayout newtonRowB=new LinearLayout(this);newtonRowB.setOrientation(0);
        layerAematicTensionControl=layerPropertySlider(newtonRowB,"AEmatic tension",200,130,
            n->updateSelectedBody(body->body.aematicTension=n/100f));
        layerAematicDampingControl=layerPropertySlider(newtonRowB,"AEmatic damping",200,30,
            n->updateSelectedBody(body->body.aematicDamping=n/100f));
        spaceButtons(newtonRowB);newtonPanel.addView(newtonRowB);
        layerFixedRotationControl=worldCheck("Fixed rotation",false,(button,value)->{
            if(!syncingLayerControls)updateSelectedBody(body->body.fixedRotation=value);
        });
        layerExportContactsControl=worldCheck("Export contacts",false,(button,value)->{
            if(!syncingLayerControls)updateSelectedBody(body->body.exportContacts=value);
        });
        layerTeleportableControl=worldCheck("Teleportable",false,(button,value)->{
            if(!syncingLayerControls)updateSelectedBody(body->body.teleportable=value);
        });
        newtonPanel.addView(layerFixedRotationControl);newtonPanel.addView(layerExportContactsControl);newtonPanel.addView(layerTeleportableControl);
        newtonPanel.addView(label("TRIGGER SENSOR  ·  LOOP TYPE",10,0xffc99f8e));
        LinearLayout triggerRow=new LinearLayout(this);triggerRow.setOrientation(0);
        layerTriggerSensorControl=new Spinner(this);
        layerTriggerSensorControl.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,triggerSensorLabels()));
        layerTriggerSensorControl.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> a){}
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){
                if(!syncingLayerControls&&world!=null&&world.selected>=0){
                    Body body=world.bodies.get(world.selected);
                    List<Body> sensors=availableTriggerSensors();
                    body.triggerSensorId=p<=0||p>sensors.size()?"":sensors.get(p-1).targetLayerId;
                    persistLayerPhysics(body);world.liveSession=null;world.invalidate();
                }
            }
        });
        layerTriggerLoopControl=new Spinner(this);
        layerTriggerLoopControl.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Cycle","Pingpong","Offset","Continue"}));
        layerTriggerLoopControl.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> a){}
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){
                if(!syncingLayerControls&&world!=null&&world.selected>=0)
                    updateSelectedBody(body->body.triggerLoopType=p);
            }
        });
        triggerRow.addView(layerTriggerSensorControl,new LinearLayout.LayoutParams(0,dp(40),1));
        triggerRow.addView(layerTriggerLoopControl,new LinearLayout.LayoutParams(0,dp(40),1));
        newtonPanel.addView(triggerRow);

        TextView advancedBodyToggle=label("ADVANCED BODY PROPERTIES  +",10,0xffc99f8e);
        advancedBodyToggle.setTypeface(null,1);advancedBodyToggle.setPadding(dp(3),dp(9),dp(3),dp(5));
        LinearLayout advancedBodyPanel=new LinearLayout(this);advancedBodyPanel.setOrientation(1);
        advancedBodyPanel.setVisibility(View.GONE);
        advancedBodyToggle.setOnClickListener(v->{
            boolean open=advancedBodyPanel.getVisibility()!=View.VISIBLE;
            advancedBodyPanel.setVisibility(open?View.VISIBLE:View.GONE);
            advancedBodyToggle.setText(open?"ADVANCED BODY PROPERTIES  −":"ADVANCED BODY PROPERTIES  +");
        });
        advancedBodyPanel.addView(label("MAGNETISM",10,0xffc99f8e));
        layerMagnetismTypeControl=new Spinner(this);
        layerMagnetismTypeControl.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"No magnetism","Attract","Repel"}));
        layerMagnetismTypeControl.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> a){}
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){
                if(!syncingLayerControls&&world!=null&&world.selected>=0)updateSelectedBody(body->body.magnetismType=p);
            }
        });
        advancedBodyPanel.addView(layerMagnetismTypeControl,new LinearLayout.LayoutParams(-1,dp(38)));
        LinearLayout magnetRow=new LinearLayout(this);magnetRow.setOrientation(0);
        layerMagnetismIntensityControl=layerPropertySlider(magnetRow,"Magnetism intensity",5000,300,n->updateSelectedBody(body->body.magnetismIntensity=n));
        layerMagnetismDistanceControl=layerPropertySlider(magnetRow,"Magnetism distance",2000,300,n->updateSelectedBody(body->body.magnetismDistance=n));
        spaceButtons(magnetRow);advancedBodyPanel.addView(magnetRow);
        layerAcceptsMagnetismControl=worldCheck("Accept magnetism from other bodies",true,(button,value)->{
            if(!syncingLayerControls)updateSelectedBody(body->body.acceptsMagnetism=value);
        });
        advancedBodyPanel.addView(layerAcceptsMagnetismControl);

        advancedBodyPanel.addView(label("WATERLIKE / BUOYANCY",10,0xffc99f8e));
        layerWaterlikeControl=worldCheck("Enable waterlike body",false,(button,value)->{
            if(!syncingLayerControls)updateSelectedBody(body->body.waterlike=value);
        });
        advancedBodyPanel.addView(layerWaterlikeControl);
        LinearLayout waterRow=new LinearLayout(this);waterRow.setOrientation(0);
        layerWaterDensityControl=layerPropertySlider(waterRow,"Water density",500,100,n->updateSelectedBody(body->body.waterDensity=n/100f));
        layerWaterDragControl=layerPropertySlider(waterRow,"Drag factor",1000,100,n->updateSelectedBody(body->body.waterDrag=n/100f));
        spaceButtons(waterRow);advancedBodyPanel.addView(waterRow);
        layerWaterLiftControl=layerPropertySlider(advancedBodyPanel,"Lift factor",1000,0,n->updateSelectedBody(body->body.waterLift=n/100f));

        advancedBodyPanel.addView(label("GRENADE",10,0xffc99f8e));
        layerGrenadeEnabledControl=worldCheck("Enable explosion after fuse",false,(button,value)->{
            if(!syncingLayerControls)updateSelectedBody(body->body.grenadeEnabled=value);
        });
        advancedBodyPanel.addView(layerGrenadeEnabledControl);
        LinearLayout grenadeRowA=new LinearLayout(this);grenadeRowA.setOrientation(0);
        layerGrenadeFuseControl=layerPropertySlider(grenadeRowA,"Blast time (seconds)",1000,100,n->updateSelectedBody(body->body.grenadeFuseSeconds=n/100f));
        layerGrenadeRadiusControl=layerPropertySlider(grenadeRowA,"Blast radius",2000,120,n->updateSelectedBody(body->body.grenadeRadius=n));
        spaceButtons(grenadeRowA);advancedBodyPanel.addView(grenadeRowA);
        LinearLayout grenadeRowB=new LinearLayout(this);grenadeRowB.setOrientation(0);
        layerGrenadeIntensityControl=layerPropertySlider(grenadeRowB,"Blast intensity",5000,800,n->updateSelectedBody(body->body.grenadeIntensity=n));
        layerGrenadeRaysControl=layerPropertySlider(grenadeRowB,"Explosion rays",64,16,n->updateSelectedBody(body->body.grenadeRays=Math.max(1,n)));
        spaceButtons(grenadeRowB);advancedBodyPanel.addView(grenadeRowB);

        advancedBodyPanel.addView(label("COLLISION FILTERING",10,0xffc99f8e));
        layerNewtonCollisionGroupControl=new Spinner(this);
        layerNewtonCollisionGroupControl.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Newton group 1","Newton group 2","Newton group 3","Newton group 4","Newton group 5"}));
        layerNewtonCollisionGroupControl.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> a){}
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){
                if(!syncingLayerControls&&world!=null&&world.selected>=0)
                    updateSelectedBody(body->body.newtonCollisionCategory=1<<p);
            }
        });
        advancedBodyPanel.addView(layerNewtonCollisionGroupControl,new LinearLayout.LayoutParams(-1,dp(38)));
        advancedBodyPanel.addView(label("Collide with:",10,0xffaeb9c8));
        for(int i=0;i<5;i++){
            final int groupBit=1<<i;
            layerNewtonCollideWithControls[i]=worldCheck("Group "+(i+1),true,(button,value)->{
                if(!syncingLayerControls&&world!=null&&world.selected>=0)
                    updateSelectedBody(body->body.newtonCollideWithMask=value
                            ?(body.newtonCollideWithMask|groupBit):(body.newtonCollideWithMask&~groupBit));
            });
            advancedBodyPanel.addView(layerNewtonCollideWithControls[i]);
        }
        newtonPanel.addView(advancedBodyToggle);newtonPanel.addView(advancedBodyPanel);
        newtonToggle.setOnClickListener(v->{
            boolean open=newtonPanel.getVisibility()!=View.VISIBLE;
            newtonPanel.setVisibility(open?View.VISIBLE:View.GONE);
            newtonToggle.setText(open?"NEWTON BODY PROPERTIES  −":"NEWTON BODY PROPERTIES  +");
        });
        inspector.addView(newtonToggle);inspector.addView(newtonPanel);
        root.addView(inspector);
        syncLayerSettings();

        root=workspacePages[2];
        section("MOTION MODIFIERS");
        LinearLayout modifiers=panel();
        modifiers.addView(label("Choose a layer in the preview, then combine simple motion modifiers.",12,0xffaeb9c8));
        LinearLayout animatorRow=new LinearLayout(this);animatorRow.setOrientation(0);
        animatorRow.addView(action("Float",()->toggleAnimator(1)),new LinearLayout.LayoutParams(0,-2,1));
        animatorRow.addView(action("Wiggle",()->toggleAnimator(2)),new LinearLayout.LayoutParams(0,-2,1));
        animatorRow.addView(action("Orbit",()->toggleAnimator(4)),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(animatorRow);
        modifiers.addView(animatorRow);
        LinearLayout options=new LinearLayout(this);options.setOrientation(0);
        options.addView(action("Toggle sensor",()->{world.toggleSelectedSensor();status.setText(world.selectedSummary());}),new LinearLayout.LayoutParams(0,-2,1));
        options.addView(action("Link bodies",()->{world.toggleLink();status.setText(world.linkEnabled?"Link enabled":"Link disabled");}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(options);
        modifiers.addView(options);
        LinearLayout markerRow=new LinearLayout(this);markerRow.setOrientation(0);
        markerRow.addView(action("Collision markers",()->{world.toggleCollisionMarkers();status.setText(world.showMarkers?"Collision markers on":"Collision markers off");}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(markerRow);LinearLayout.LayoutParams markerP=new LinearLayout.LayoutParams(-1,-2);markerP.topMargin=dp(6);modifiers.addView(markerRow,markerP);
        LinearLayout animatorTuning=new LinearLayout(this);animatorTuning.setOrientation(0);
        animatorTuning.addView(settingSlider("Animator strength",200,100,n->{world.setSelectedAnimatorAmplitude(n/100f);world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        animatorTuning.addView(settingSlider("Animator speed",300,100,n->{world.setSelectedAnimatorFrequency(n/100f);world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(animatorTuning);modifiers.addView(animatorTuning);
        root.addView(modifiers);

        TextView constraintsHeader=label("CONSTRAINTS  +",11,0xffc99f8e);
        constraintsHeader.setTypeface(null,1);constraintsHeader.setLetterSpacing(.11f);
        LinearLayout.LayoutParams constraintsHeaderP=new LinearLayout.LayoutParams(-1,-2);
        constraintsHeaderP.topMargin=dp(14);constraintsHeaderP.bottomMargin=dp(6);root.addView(constraintsHeader,constraintsHeaderP);
        LinearLayout tools=panel();tools.setVisibility(View.GONE);
        constraintsHeader.setOnClickListener(v->{boolean open=tools.getVisibility()!=View.VISIBLE;tools.setVisibility(open?View.VISIBLE:View.GONE);constraintsHeader.setText(open?"CONSTRAINTS  −":"CONSTRAINTS  +");});
        tools.addView(label("Choose a joint, then tap two objects in the viewport. These constraints are solved by Matter Motion, not by Keyflaw's native renderer.",12,0xffb8c3d1));
        LinearLayout jointRow1=new LinearLayout(this);jointRow1.setOrientation(0);
        jointRow1.addView(action("Distance",()->world.armConstraint(MatterMotionEngine.ConstraintType.DISTANCE)),new LinearLayout.LayoutParams(0,-2,1));
        jointRow1.addView(action("Spring",()->world.armConstraint(MatterMotionEngine.ConstraintType.SPRING)),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(jointRow1);tools.addView(jointRow1);
        LinearLayout jointRow2=new LinearLayout(this);jointRow2.setOrientation(0);
        jointRow2.addView(action("Rope",()->world.armConstraint(MatterMotionEngine.ConstraintType.ROPE)),new LinearLayout.LayoutParams(0,-2,1));
        jointRow2.addView(action("Pin",()->world.armConstraint(MatterMotionEngine.ConstraintType.PIN)),new LinearLayout.LayoutParams(0,-2,1));
        jointRow2.addView(action("Weld",()->world.armConstraint(MatterMotionEngine.ConstraintType.WELD)),new LinearLayout.LayoutParams(0,-2,1));
        jointRow2.addView(action("Piston",()->world.armConstraint(MatterMotionEngine.ConstraintType.PISTON)),new LinearLayout.LayoutParams(0,-2,1));
        jointRow2.addView(action("Pivot",()->world.armConstraint(MatterMotionEngine.ConstraintType.PIVOT)),new LinearLayout.LayoutParams(0,-2,1));
        jointRow2.addView(action("Wheel",()->world.armConstraint(MatterMotionEngine.ConstraintType.WHEEL)),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(jointRow2);tools.addView(jointRow2);
        LinearLayout jointRow3=new LinearLayout(this);jointRow3.setOrientation(0);
        jointRow3.addView(action("Remove selected joints",()->{world.removeSelectedConstraints();status.setText("Selected layer joints removed");}),new LinearLayout.LayoutParams(0,-2,1));
        jointRow3.addView(action("Clear all joints",()->{world.clearConstraints();status.setText("All Matter Motion joints cleared");}),new LinearLayout.LayoutParams(0,-2,1));
        jointRow3.addView(action("Hitbox overlay",()->{world.toggleHitboxOverlay();status.setText(world.showHitboxes?"Hitbox overlay on":"Hitbox overlay off");}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(jointRow3);tools.addView(jointRow3);
        LinearLayout sensorZoneRow=new LinearLayout(this);sensorZoneRow.setOrientation(0);
        sensorZoneRow.addView(action("Create sensor zone",()->{world.addSensorZoneForSelected();}),new LinearLayout.LayoutParams(0,-2,1));
        sensorZoneRow.addView(action("Clear sensor zones",()->{world.clearSensorZones();status.setText("Sensor zones cleared");}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(sensorZoneRow);tools.addView(sensorZoneRow);
        root.addView(tools);

        root=workspacePages[3];
        section("WORLD SETTINGS");
        LinearLayout physics=panel();
        LinearLayout gravityRow=new LinearLayout(this);gravityRow.setOrientation(0);
        gravityRow.addView(settingSlider("Gravity Y",200,100,n->{world.gravity=n*9.8f;world.invalidate();persistWorldSettings();}),new LinearLayout.LayoutParams(0,-2,1));
        gravityRow.addView(settingSlider("Gravity X",200,100,n->{world.gravityX=(n-100)*9.8f;world.invalidate();persistWorldSettings();}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(gravityRow);physics.addView(gravityRow);
        LinearLayout contactRow=new LinearLayout(this);contactRow.setOrientation(0);
        contactRow.addView(settingSlider("Bounce",100,65,n->{world.bounce=n/100f;world.invalidate();persistWorldSettings();}),new LinearLayout.LayoutParams(0,-2,1));
        contactRow.addView(settingSlider("Friction",100,30,n->{world.friction=n/100f;world.invalidate();persistWorldSettings();}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(contactRow);physics.addView(contactRow);
        LinearLayout motionRow=new LinearLayout(this);motionRow.setOrientation(0);
        motionRow.addView(settingSlider("Air resistance",100,10,n->{world.airFriction=n/1000f;world.invalidate();persistWorldSettings();}),new LinearLayout.LayoutParams(0,-2,1));
        motionRow.addView(settingSlider("Time scale",200,100,n->{world.timeScale=n/100f;world.invalidate();persistWorldSettings();}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(motionRow);physics.addView(motionRow);
        TextView advancedToggle=label("ADVANCED PHYSICS  +",11,0xffe2baa8);
        advancedToggle.setTypeface(null,1);advancedToggle.setPadding(dp(4),dp(10),dp(4),dp(7));
        LinearLayout advanced=new LinearLayout(this);advanced.setOrientation(1);
        LinearLayout extraRow1=new LinearLayout(this);extraRow1.setOrientation(0);
        extraRow1.addView(settingSlider("Gravity scale",200,100,n->{world.gravityScale=n/100f;world.invalidate();persistWorldSettings();}),new LinearLayout.LayoutParams(0,-2,1));
        extraRow1.addView(settingSlider("Static friction",100,50,n->{world.staticFriction=n/100f;world.invalidate();persistWorldSettings();}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(extraRow1);advanced.addView(extraRow1);
        LinearLayout extraRow2=new LinearLayout(this);extraRow2.setOrientation(0);
        LinearLayout windDialColumn=new LinearLayout(this);windDialColumn.setOrientation(1);
        windDialColumn.addView(label("Wind direction",11,0xffdce4ed));
        windDialControl=new WindDialView(this);
        windDialControl.setOnDirectionChanged(this::setWindDirection);
        windDialColumn.addView(windDialControl,new LinearLayout.LayoutParams(dp(94),dp(108)));
        extraRow2.addView(windDialColumn,new LinearLayout.LayoutParams(dp(104),-2));
        extraRow2.addView(settingSlider("Wind strength",500,0,n->setWindStrength(n)),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(extraRow2);advanced.addView(extraRow2);
        LinearLayout extraRow3=new LinearLayout(this);extraRow3.setOrientation(0);
        extraRow3.addView(settingSlider("Sleep threshold",50,8,n->{world.sleepThreshold=n/10f;world.invalidate();persistWorldSettings();}),new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout solverColumn=new LinearLayout(this);solverColumn.setOrientation(1);
        solverColumn.addView(label("Solver quality",11,0xffdce4ed));
        solverQualityControl=new Spinner(this);
        solverQualityControl.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Fast","Optimal","Quality"}));
        solverQualityControl.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> a){}
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){
                if(!syncingWorldControls){world.solverIterations=p==0?3:(p==1?6:12);world.liveSession=null;persistWorldSettings();}
            }
        });
        solverColumn.addView(solverQualityControl,new LinearLayout.LayoutParams(-1,dp(38)));
        extraRow3.addView(solverColumn,new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(extraRow3);advanced.addView(extraRow3);
        LinearLayout newtonSolverRow=new LinearLayout(this);newtonSolverRow.setOrientation(0);
        solverSubstepsControl=settingSlider("Newton substeps",8,2,n->{world.solverSubsteps=Math.max(1,n);world.liveSession=null;persistWorldSettings();});
        timeDividerControl=settingSlider("Time divider",100,18,n->{world.timeDivider=.1f+n*4.9f/100f;world.liveSession=null;persistWorldSettings();});
        newtonSolverRow.addView(solverSubstepsControl,new LinearLayout.LayoutParams(0,-2,1));
        newtonSolverRow.addView(timeDividerControl,new LinearLayout.LayoutParams(0,-2,1));
        advanced.addView(newtonSolverRow);
        collisionToleranceControl=settingSlider("Collision tolerance",100,50,n->{world.collisionTolerance=Math.max(1,n);world.liveSession=null;persistWorldSettings();});
        advanced.addView(collisionToleranceControl);
        CheckBox teleportWalls=worldCheck("Teleportation portals at composition walls",world.teleportWalls,(button,value)->{
            if(!syncingWorldControls){world.teleportWalls=value;world.liveSession=null;persistWorldSettings();}
        });
        advanced.addView(teleportWalls);
        advanced.setVisibility(View.GONE);
        advancedToggle.setOnClickListener(v->{boolean open=advanced.getVisibility()!=View.VISIBLE;advanced.setVisibility(open?View.VISIBLE:View.GONE);advancedToggle.setText(open?"ADVANCED PHYSICS  −":"ADVANCED PHYSICS  +");});
        physics.addView(advancedToggle);physics.addView(advanced);
        LinearLayout presets=new LinearLayout(this);presets.setOrientation(1);
        LinearLayout presetRow1=new LinearLayout(this);presetRow1.setOrientation(0);
        presetRow1.addView(action("Default",()->applyWorldPreset("default")),new LinearLayout.LayoutParams(0,-2,1));
        presetRow1.addView(action("Bouncy Castle",()->applyWorldPreset("bouncy")),new LinearLayout.LayoutParams(0,-2,1));
        presetRow1.addView(action("Slippery Ice",()->applyWorldPreset("ice")),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(presetRow1);presets.addView(presetRow1);
        LinearLayout presetRow2=new LinearLayout(this);presetRow2.setOrientation(0);
        presetRow2.addView(action("Moon Gravity",()->applyWorldPreset("moon")),new LinearLayout.LayoutParams(0,-2,1));
        presetRow2.addView(action("Heavy Sludge",()->applyWorldPreset("heavy")),new LinearLayout.LayoutParams(0,-2,1));
        presetRow2.addView(action("Zero-G",()->applyWorldPreset("zero-g")),new LinearLayout.LayoutParams(0,-2,1));
        presetRow2.addView(action("Reset defaults",this::resetWorldSettings),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(presetRow2);presets.addView(presetRow2);
        LinearLayout.LayoutParams presetP=new LinearLayout.LayoutParams(-1,-2);presetP.topMargin=dp(7);physics.addView(presets,presetP);

        TextView boundsTitle=label("COMPOSITION WALLS",10,0xffd2a18e);boundsTitle.setTypeface(null,1);
        LinearLayout.LayoutParams boundsTitleP=new LinearLayout.LayoutParams(-1,-2);boundsTitleP.topMargin=dp(10);physics.addView(boundsTitle,boundsTitleP);
        LinearLayout wallsRow=new LinearLayout(this);wallsRow.setOrientation(0);
        wallLeftControl=worldCheck("Left",world.wallLeft,(button,value)->{if(!syncingWorldControls){world.wallLeft=value;world.liveSession=null;persistWorldSettings();}});
        wallTopControl=worldCheck("Top",world.wallTop,(button,value)->{if(!syncingWorldControls){world.wallTop=value;world.liveSession=null;persistWorldSettings();}});
        wallRightControl=worldCheck("Right",world.wallRight,(button,value)->{if(!syncingWorldControls){world.wallRight=value;world.liveSession=null;persistWorldSettings();}});
        wallBottomControl=worldCheck("Bottom",world.wallBottom,(button,value)->{if(!syncingWorldControls){world.wallBottom=value;world.liveSession=null;persistWorldSettings();}});
        wallsRow.addView(wallLeftControl,new LinearLayout.LayoutParams(0,-2,1));
        wallsRow.addView(wallTopControl,new LinearLayout.LayoutParams(0,-2,1));
        wallsRow.addView(wallRightControl,new LinearLayout.LayoutParams(0,-2,1));
        wallsRow.addView(wallBottomControl,new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(wallsRow);physics.addView(wallsRow);
        showOutsideCompControl=worldCheck("Show outside comp",world.showOutsideComp,(button,value)->{
            if(!syncingWorldControls){world.showOutsideComp=value;world.invalidate();persistWorldSettings();}
        });
        physics.addView(showOutsideCompControl);
        root.addView(physics);
        syncWorldSettings();

        root=workspacePages[4];
        section("BAKE MOTION");
        LinearLayout bake=panel();
        double inferredDuration=MatterMotionBridge.compositionDurationSeconds();
        int bakeFps=Math.max(1,MatterMotionBridge.compositionFps());
        int bakeFrames=Math.max(1,(int)Math.ceil(inferredDuration*bakeFps));
        bake.addView(label("Bake simulated X/Y position and rotation onto selected layers. A new bake replaces the previous baked keys in the selected time range; Undo restores the state immediately before the latest bake.",12,0xffb8c3d1));
        bake.addView(label("Frame 0–"+bakeFrames+" · "+bakeFps+" fps · estimated from layer out-points",10,0xffd2a18e));
        undoNativeButton=action("Undo last bake",this::undoNative);undoNativeButton.setEnabled(MatterMotionBridge.hasNativeUndo());
        LinearLayout bakeRow=new LinearLayout(this);bakeRow.setOrientation(0);
        bakeRow.addView(action("Bake / replace motion",this::bakeNative),new LinearLayout.LayoutParams(0,-2,1));
        bakeRow.addView(action("Cancel",this::cancelBake),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(bakeRow);
        bake.addView(bakeRow);
        LinearLayout.LayoutParams undoP=new LinearLayout.LayoutParams(-1,-2);undoP.topMargin=dp(7);
        bake.addView(undoNativeButton,undoP);
        root.addView(bake);
        LinearLayout.LayoutParams backP=new LinearLayout.LayoutParams(-1,-2);backP.topMargin=dp(8);
        root.addView(action("Back to plugins",this::home),backP);
        LinearLayout.LayoutParams editorP=new LinearLayout.LayoutParams(-1,-2);editorP.topMargin=dp(6);
        root.addView(action("Return to Keyflaw editor",this::finish),editorP);
    }

    private void refreshFromEditor() {
        if(nativeBakeThread!=null&&nativeBakeThread.isAlive()) {
            status.setText("Wait for the current pre-compose to finish before refreshing layers");return;
        }
        projectLayers=MatterMotionBridge.projectLayers();
        activeLayerIds.clear();
        Set<String> valid=new HashSet<>();
        for(MatterMotionBridge.ProjectLayer layer:projectLayers)valid.add(layer.id);
        for(String id:MatterMotionBridge.selectedLayerIds())if(valid.contains(id))activeLayerIds.add(id);
        // An empty selection intentionally leaves every body static.
        refreshProjectLayerRows();
        loadProjectArtwork(projectLayers);
        status.setText("Refreshed · "+projectLayers.size()+" real composition layer(s)");
    }

    private List<MatterMotionBridge.ProjectLayer> activeProjectLayers() {
        List<MatterMotionBridge.ProjectLayer> chosen=new ArrayList<>();
        for(MatterMotionBridge.ProjectLayer layer:projectLayers) if(activeLayerIds.contains(layer.id)) chosen.add(layer);
        return chosen;
    }

    private Body bodyForLayer(String id) {
        if(world==null||id==null)return null;
        for(Body body:world.bodies)if(id.equals(body.targetLayerId))return body;
        return null;
    }
    private int layerModeColor(int mode) {
        switch(mode) {
            case 1:return 0xff7894ba; // Static
            case 2:return 0xffa58ac5; // Sleeping
            case 3:return 0xff61bba6; // Kinematic
            case 4:return 0xff687487; // Inactive
            default:return 0xffe2a36d; // Dynamic
        }
    }
    private String layerModeName(int mode) {
        String[] names={"Dynamic","Static","Sleeping","Kinematic","Inactive"};
        return names[Math.max(0,Math.min(names.length-1,mode))];
    }
    private void useKeyflawSelection() {
        Set<String> picked=new HashSet<>(MatterMotionBridge.selectedLayerIds());
        if(picked.isEmpty()) {
            if(status!=null)status.setText("Keyflaw has no selected layers. Select layers in the editor first.");
            return;
        }
        activeLayerIds.clear();
        for(MatterMotionBridge.ProjectLayer layer:projectLayers)if(picked.contains(layer.id))activeLayerIds.add(layer.id);
        refreshProjectLayerRows();
        if(status!=null)status.setText(activeLayerIds.size()+" selected project layers enabled");
    }
    private void enableAllProjectLayers() {
        activeLayerIds.clear();
        for(MatterMotionBridge.ProjectLayer layer:projectLayers)activeLayerIds.add(layer.id);
        refreshProjectLayerRows();
        if(status!=null)status.setText("All "+activeLayerIds.size()+" project layers enabled");
    }
    private void disableAllProjectLayers() {
        activeLayerIds.clear();refreshProjectLayerRows();
        if(status!=null)status.setText("All project-layer physics disabled");
    }

    private LinearLayout currentLayersPanel;
    private void layersPanelVisibility(boolean visible) {
        if(currentLayersPanel!=null)currentLayersPanel.setVisibility(visible?View.VISIBLE:View.GONE);
    }

    private void refreshProjectLayerRows() {
        if(layerRows==null)return;
        layerRows.removeAllViews();
        if(projectLayers.isEmpty()) {
            layerCountLabel.setText(MatterMotionBridge.layerConnectionSummary());
            TextView none=label("Keyflaw's active timeline list is not returning readable layer models. Tap Refresh after the project timeline is visible. If this remains empty, send us this connection status.",12,0xffabb8c7);
            none.setPadding(dp(8),dp(12),dp(8),dp(12));layerRows.addView(none);
            world.setProjectLayers(projectLayers);
            world.setActiveLayerIds(activeLayerIds);
            loadProjectArtwork(projectLayers);
            return;
        }
        layerCountLabel.setText(activeLayerIds.size()+" of "+projectLayers.size()+" layers active");
        for(MatterMotionBridge.ProjectLayer layer:projectLayers) {
            boolean active=activeLayerIds.contains(layer.id);
            Body layerBody=bodyForLayer(layer.id);
            int mode=layerBody==null?4:MatterMotionEngine.effectiveLayerMode(active,layerBody.mode);
            int modeColor=layerModeColor(mode);
            LinearLayout row=new LinearLayout(this);row.setOrientation(0);row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8),dp(4),dp(7),dp(4));
            boolean selectedRow=world!=null&&world.isSelectedLayer(layer.id);
            row.setBackground(rounded(selectedRow?0xff303b4d:(active?0xff171f2a:0xff101721),8,
                    selectedRow?0xffd6a38d:(active?0xff35475c:0xff222d3b)));
            View modeDot=new View(this);
            GradientDrawable dotDrawable=new GradientDrawable();dotDrawable.setShape(GradientDrawable.OVAL);dotDrawable.setColor(modeColor);
            modeDot.setBackground(dotDrawable);
            LinearLayout.LayoutParams dotP=new LinearLayout.LayoutParams(dp(8),dp(8));dotP.rightMargin=dp(9);row.addView(modeDot,dotP);
            LinearLayout textCol=new LinearLayout(this);textCol.setOrientation(1);
            TextView title=label(layer.name,12,active?0xfffff4ed:0xffd3dbe5);title.setTypeface(null,1);
            String kind=layer.layerType==null||layer.layerType.isEmpty()?"LAYER":layer.layerType;
            String bounds=layer.width>0&&layer.height>0
                    ?String.format(java.util.Locale.US,"%.0f × %.0f px",layer.width,layer.height)
                    :"size unknown";
            String groupMeta=layerBody==null||layerBody.group==0?"No group":"Group "+layerBody.group;
            String hitboxMeta=layerBody==null?"":(layerBody.alphaSilhouette
                    ?"Alpha "+layerBody.alphaPieceCount+" parts"
                    :new String[]{"Exact","Rectangle","Ellipse","Circle","Hull"}[Math.max(0,Math.min(4,layerBody.hitboxType))]);
            String roleMeta=!active&&mode!=4?"Static blocker":layerModeName(mode);
            String meta=roleMeta+"  ·  "+groupMeta+"  ·  "+kind+"  ·  "+bounds
                    +(hitboxMeta.isEmpty()?"":"  ·  "+hitboxMeta);
            TextView subtitle=label(meta,9,0xff9eacbd);
            textCol.addView(title);textCol.addView(subtitle);
            row.addView(textCol,new LinearLayout.LayoutParams(0,-2,1));
            String roleTag=mode==4?"OFF":(mode==3?"KIN":(mode==2?"SLP":(mode==1?"FIX":"DYN")));
            int roleFill=mode==4?0xff202a37:(mode==1?0xff263448:(mode==2?0xff44335f:(mode==3?0xff214b49:0xff945f51)));
            int roleStroke=mode==4?0xff39485b:(mode==1?0xff43556c:(mode==2?0xff7968a0:(mode==3?0xff4c9c90:0xffbd8976)));
            int roleText=mode==4?0xff8492a5:(mode==1?0xffc6d5e5:(mode==2?0xffe1d5ff:(mode==3?0xffc9fff5:0xffffe7dc)));
            TextView mark=label(roleTag,9,roleText);mark.setTypeface(null,1);
            mark.setGravity(android.view.Gravity.CENTER);
            mark.setBackground(rounded(roleFill,7,roleStroke));
            LinearLayout.LayoutParams markP=new LinearLayout.LayoutParams(dp(42),dp(25));row.addView(mark,markP);
            row.setOnClickListener(v->{world.selectBodyById(layer.id);syncLayerSettings();refreshProjectLayerRows();});
            mark.setOnClickListener(v->{if(activeLayerIds.contains(layer.id))activeLayerIds.remove(layer.id);else activeLayerIds.add(layer.id);refreshProjectLayerRows();});
            LinearLayout.LayoutParams rowP=new LinearLayout.LayoutParams(-1,-2);rowP.bottomMargin=dp(3);layerRows.addView(row,rowP);
        }
        world.setActiveLayerIds(activeLayerIds);
        syncLayerSettings();
        loadProjectArtwork(projectLayers);
    }

    private List<Body> availableTriggerSensors() {
        List<Body> sensors=new ArrayList<>();
        if(world==null)return sensors;
        for(Body candidate:world.bodies) {
            if(candidate==null||!candidate.sensor||candidate== (world.selected>=0&&world.selected<world.bodies.size()
                    ?world.bodies.get(world.selected):null))continue;
            if(candidate.targetLayerId!=null)sensors.add(candidate);
        }
        return sensors;
    }

    private String[] triggerSensorLabels() {
        List<Body> sensors=availableTriggerSensors();
        String[] labels=new String[sensors.size()+1];
        labels[0]="Any sensor";
        for(int i=0;i<sensors.size();i++)labels[i+1]=sensors.get(i).targetLayerName;
        return labels;
    }

    private interface BodyUpdate { void apply(Body body); }
    private void updateSelectedBody(BodyUpdate update) {
        if(world==null||world.selected<0||world.selected>=world.bodies.size())return;
        Body body=world.bodies.get(world.selected);
        update.apply(body);persistLayerPhysics(body);
        world.liveSession=null;
        world.invalidate();
    }
    private void syncLayerSettings() {
        if(world==null||layerSettingsSummary==null)return;
        boolean has=world.selected>=0&&world.selected<world.bodies.size();
        if(layerSettingsPanel!=null)layerSettingsPanel.setVisibility(has?View.VISIBLE:View.GONE);
        syncingLayerControls=true;
        try {
            if(!has) {
                layerSettingsSummary.setText("Select a layer row or a shape in the preview to edit its physics.");
                if(layerWeightControl!=null)layerWeightControl.setEnabled(false);
                if(layerBounceControl!=null)layerBounceControl.setEnabled(false);
                if(layerAirControl!=null)layerAirControl.setEnabled(false);
                if(layerFrictionControl!=null)layerFrictionControl.setEnabled(false);
                if(layerPaddingControl!=null)layerPaddingControl.setEnabled(false);
                if(layerRoundingControl!=null)layerRoundingControl.setEnabled(false);
                if(layerSimplifyControl!=null)layerSimplifyControl.setEnabled(false);
                if(animatorStrengthControl!=null)animatorStrengthControl.setEnabled(false);
                if(animatorSpeedControl!=null)animatorSpeedControl.setEnabled(false);
                if(layerHitboxControl!=null)layerHitboxControl.setEnabled(false);
                if(layerModeControl!=null)layerModeControl.setEnabled(false);
                if(layerGroupControl!=null)layerGroupControl.setEnabled(false);
                if(layerNewtonTypeControl!=null)layerNewtonTypeControl.setEnabled(false);
                if(layerNewtonGravityControl!=null)layerNewtonGravityControl.setEnabled(false);
                if(layerAngularDampingControl!=null)layerAngularDampingControl.setEnabled(false);
                if(layerAematicTensionControl!=null)layerAematicTensionControl.setEnabled(false);
                if(layerAematicDampingControl!=null)layerAematicDampingControl.setEnabled(false);
                if(layerFixedRotationControl!=null)layerFixedRotationControl.setEnabled(false);
                if(layerVelocityXControl!=null)layerVelocityXControl.setEnabled(false);
                if(layerVelocityYControl!=null)layerVelocityYControl.setEnabled(false);
                if(layerAngularVelocityControl!=null)layerAngularVelocityControl.setEnabled(false);
                if(layerColorControl!=null)layerColorControl.setEnabled(false);
                if(layerHiddenControl!=null)layerHiddenControl.setEnabled(false);
                if(layerExportContactsControl!=null)layerExportContactsControl.setEnabled(false);
                if(layerTeleportableControl!=null)layerTeleportableControl.setEnabled(false);
                if(layerTriggerSensorControl!=null)layerTriggerSensorControl.setEnabled(false);
                if(layerTriggerLoopControl!=null)layerTriggerLoopControl.setEnabled(false);
                if(layerMagnetismTypeControl!=null)layerMagnetismTypeControl.setEnabled(false);
                if(layerMagnetismIntensityControl!=null)layerMagnetismIntensityControl.setEnabled(false);
                if(layerMagnetismDistanceControl!=null)layerMagnetismDistanceControl.setEnabled(false);
                if(layerAcceptsMagnetismControl!=null)layerAcceptsMagnetismControl.setEnabled(false);
                if(layerWaterlikeControl!=null)layerWaterlikeControl.setEnabled(false);
                if(layerWaterDensityControl!=null)layerWaterDensityControl.setEnabled(false);
                if(layerWaterDragControl!=null)layerWaterDragControl.setEnabled(false);
                if(layerWaterLiftControl!=null)layerWaterLiftControl.setEnabled(false);
                if(layerGrenadeEnabledControl!=null)layerGrenadeEnabledControl.setEnabled(false);
                if(layerGrenadeFuseControl!=null)layerGrenadeFuseControl.setEnabled(false);
                if(layerGrenadeRadiusControl!=null)layerGrenadeRadiusControl.setEnabled(false);
                if(layerGrenadeIntensityControl!=null)layerGrenadeIntensityControl.setEnabled(false);
                if(layerGrenadeRaysControl!=null)layerGrenadeRaysControl.setEnabled(false);
                if(layerNewtonCollisionGroupControl!=null)layerNewtonCollisionGroupControl.setEnabled(false);
                if(layerNewtonCollideWithControls!=null)for(CheckBox cb:layerNewtonCollideWithControls)if(cb!=null)cb.setEnabled(false);
                return;
            }
            Body body=world.bodies.get(world.selected);
            String colliderInfo=body.alphaSilhouette
                    ?"Alpha silhouette · "+body.alphaPieceCount+" convex pieces"
                    :body.hitboxType==0&&body.shapePath!=null?"Native vector outline"
                    :"Hitbox: "+new String[]{"Exact/alpha","Rectangle","Ellipse","Circle","Convex hull"}[Math.max(0,Math.min(4,body.hitboxType))];
            int effectiveMode=MatterMotionEngine.effectiveLayerMode(body.simulationSelected,body.mode);
            String roleLabel=body.mode==4?"Inactive":(body.simulationSelected?layerModeName(effectiveMode):"Static blocker");
            layerSettingsSummary.setText(body.targetLayerName+"  ·  "+roleLabel+"  ·  "+colliderInfo);
            layerWeightControl.setEnabled(true);layerWeightControl.setProgress(Math.max(10,Math.min(400,Math.round(body.weight*100f))));
            layerBounceControl.setEnabled(true);layerBounceControl.setProgress(Math.max(0,Math.min(100,Math.round(body.bounciness*100f))));
            layerAirControl.setEnabled(true);layerAirControl.setProgress(Math.max(0,Math.min(200,Math.round(body.airResistance*100f))));
            layerFrictionControl.setEnabled(true);layerFrictionControl.setProgress(Math.max(0,Math.min(100,Math.round(body.frictionFactor*100f))));
            layerPaddingControl.setEnabled(true);layerPaddingControl.setProgress(Math.max(0,Math.min(100,Math.round(body.hitboxPadding+50f))));
            layerRoundingControl.setEnabled(true);layerRoundingControl.setProgress(Math.max(0,Math.min(30,Math.round(body.cornerRounding))));
            layerSimplifyControl.setEnabled(true);layerSimplifyControl.setProgress(Math.max(0,Math.min(100,Math.round((body.colliderDetail-32)/2.24f))));
            animatorStrengthControl.setEnabled(true);animatorStrengthControl.setProgress(Math.max(0,Math.min(200,Math.round(body.animatorAmplitude*100f))));
            animatorSpeedControl.setEnabled(true);animatorSpeedControl.setProgress(Math.max(10,Math.min(300,Math.round(body.animatorFrequency*100f))));
            layerHitboxControl.setEnabled(true);layerHitboxControl.setSelection(Math.max(0,Math.min(4,body.hitboxType)));
            layerModeControl.setEnabled(true);layerModeControl.setSelection(Math.max(0,Math.min(4,body.mode)));
            layerGroupControl.setEnabled(true);layerGroupControl.setSelection(Math.max(0,Math.min(8,body.group)));
            int[] newtonUiTypes={-1,MatterMotionEngine.NEWTON_DYNAMIC,MatterMotionEngine.NEWTON_STATIC,
                MatterMotionEngine.NEWTON_KINEMATIC,MatterMotionEngine.NEWTON_DORMANT,
                MatterMotionEngine.NEWTON_AEMATIC,MatterMotionEngine.NEWTON_DEAD,MatterMotionEngine.NEWTON_TRIGGERMATIC};
            if(layerNewtonTypeControl!=null){
                layerNewtonTypeControl.setEnabled(true);
                int newtonUiIndex=0;for(int i=0;i<newtonUiTypes.length;i++)if(newtonUiTypes[i]==body.newtonType){newtonUiIndex=i;break;}
                layerNewtonTypeControl.setSelection(newtonUiIndex);
            }
            if(layerNewtonGravityControl!=null){layerNewtonGravityControl.setEnabled(true);layerNewtonGravityControl.setProgress(Math.max(0,Math.min(400,Math.round(200+body.gravityScale*100f))));}
            if(layerAngularDampingControl!=null){layerAngularDampingControl.setEnabled(true);layerAngularDampingControl.setProgress(Math.max(0,Math.min(100,Math.round(body.angularDamping*100f))));}
            if(layerAematicTensionControl!=null){layerAematicTensionControl.setEnabled(true);layerAematicTensionControl.setProgress(Math.max(0,Math.min(200,Math.round(body.aematicTension*100f))));}
            if(layerAematicDampingControl!=null){layerAematicDampingControl.setEnabled(true);layerAematicDampingControl.setProgress(Math.max(0,Math.min(200,Math.round(body.aematicDamping*100f))));}
            if(layerVelocityXControl!=null){layerVelocityXControl.setEnabled(true);layerVelocityXControl.setProgress(Math.max(0,Math.min(3000,Math.round(body.vx+1500f))));}
            if(layerVelocityYControl!=null){layerVelocityYControl.setEnabled(true);layerVelocityYControl.setProgress(Math.max(0,Math.min(3000,Math.round(body.vy+1500f))));}
            if(layerAngularVelocityControl!=null){layerAngularVelocityControl.setEnabled(true);layerAngularVelocityControl.setProgress(Math.max(0,Math.min(240,Math.round(body.angularVelocity*20f+120f))));}
            if(layerColorControl!=null){layerColorControl.setEnabled(true);layerColorControl.setSelection(nearestNewtonColor(body.fillColor));}
            if(layerHiddenControl!=null){layerHiddenControl.setEnabled(true);layerHiddenControl.setChecked(body.hidden);}

            if(layerFixedRotationControl!=null){layerFixedRotationControl.setEnabled(true);layerFixedRotationControl.setChecked(body.fixedRotation);}
            if(layerExportContactsControl!=null){layerExportContactsControl.setEnabled(true);layerExportContactsControl.setChecked(body.exportContacts);}
            if(layerTeleportableControl!=null){layerTeleportableControl.setEnabled(true);layerTeleportableControl.setChecked(body.teleportable);}
            if(layerMagnetismTypeControl!=null){layerMagnetismTypeControl.setEnabled(true);layerMagnetismTypeControl.setSelection(Math.max(0,Math.min(2,body.magnetismType)));}
            if(layerMagnetismIntensityControl!=null){layerMagnetismIntensityControl.setEnabled(true);layerMagnetismIntensityControl.setProgress(Math.max(0,Math.min(5000,Math.round(body.magnetismIntensity))));}
            if(layerMagnetismDistanceControl!=null){layerMagnetismDistanceControl.setEnabled(true);layerMagnetismDistanceControl.setProgress(Math.max(0,Math.min(2000,Math.round(body.magnetismDistance))));}
            if(layerAcceptsMagnetismControl!=null){layerAcceptsMagnetismControl.setEnabled(true);layerAcceptsMagnetismControl.setChecked(body.acceptsMagnetism);}
            if(layerWaterlikeControl!=null){layerWaterlikeControl.setEnabled(true);layerWaterlikeControl.setChecked(body.waterlike);}
            if(layerWaterDensityControl!=null){layerWaterDensityControl.setEnabled(true);layerWaterDensityControl.setProgress(Math.max(0,Math.min(500,Math.round(body.waterDensity*100f))));}
            if(layerWaterDragControl!=null){layerWaterDragControl.setEnabled(true);layerWaterDragControl.setProgress(Math.max(0,Math.min(1000,Math.round(body.waterDrag*100f))));}
            if(layerWaterLiftControl!=null){layerWaterLiftControl.setEnabled(true);layerWaterLiftControl.setProgress(Math.max(0,Math.min(1000,Math.round(body.waterLift*100f))));}
            if(layerGrenadeEnabledControl!=null){layerGrenadeEnabledControl.setEnabled(true);layerGrenadeEnabledControl.setChecked(body.grenadeEnabled);}
            if(layerGrenadeFuseControl!=null){layerGrenadeFuseControl.setEnabled(true);layerGrenadeFuseControl.setProgress(Math.max(0,Math.min(1000,Math.round(body.grenadeFuseSeconds*100f))));}
            if(layerGrenadeRadiusControl!=null){layerGrenadeRadiusControl.setEnabled(true);layerGrenadeRadiusControl.setProgress(Math.max(0,Math.min(2000,Math.round(body.grenadeRadius))));}
            if(layerGrenadeIntensityControl!=null){layerGrenadeIntensityControl.setEnabled(true);layerGrenadeIntensityControl.setProgress(Math.max(0,Math.min(5000,Math.round(body.grenadeIntensity))));}
            if(layerGrenadeRaysControl!=null){layerGrenadeRaysControl.setEnabled(true);layerGrenadeRaysControl.setProgress(Math.max(1,Math.min(64,body.grenadeRays)));}
            if(layerNewtonCollisionGroupControl!=null){
                layerNewtonCollisionGroupControl.setEnabled(true);
                layerNewtonCollisionGroupControl.setSelection(Math.max(0,Math.min(4,Integer.numberOfTrailingZeros(Math.max(1,body.newtonCollisionCategory)))));
            }
            if(layerNewtonCollideWithControls!=null)for(int i=0;i<5;i++)if(layerNewtonCollideWithControls[i]!=null){
                layerNewtonCollideWithControls[i].setEnabled(true);
                layerNewtonCollideWithControls[i].setChecked((body.newtonCollideWithMask&(1<<i))!=0);
            }
            if(layerTriggerSensorControl!=null){
                layerTriggerSensorControl.setEnabled(true);
                layerTriggerSensorControl.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,triggerSensorLabels()));
                int triggerIndex=0;List<Body> sensors=availableTriggerSensors();
                if(body.triggerSensorId!=null)for(int i=0;i<sensors.size();i++)if(body.triggerSensorId.equals(sensors.get(i).targetLayerId)){triggerIndex=i+1;break;}
                layerTriggerSensorControl.setSelection(triggerIndex);
            }
            if(layerTriggerLoopControl!=null){layerTriggerLoopControl.setEnabled(true);layerTriggerLoopControl.setSelection(Math.max(0,Math.min(3,body.triggerLoopType)));}
        } finally { syncingLayerControls=false; }
    }

    private void loadProjectArtwork(List<MatterMotionBridge.ProjectLayer> layers) {
        final PhysicsView target=world;
        if(target==null)return;
        for(MatterMotionBridge.ProjectLayer layer:layers) {
            Bitmap cached=artworkCache.get(layer.id);
            if(cached!=null)target.setLayerBitmap(layer.id,cached);
        }
        if(artworkThread!=null&&artworkThread.isAlive())return;
        artworkWarning="";
        artworkThread=new Thread(()->{
            for(MatterMotionBridge.ProjectLayer layer:layers) {
                if(isFinishing()||isDestroyed())return;
                if(layer.sourcePath==null||layer.sourcePath.isEmpty()||artworkCache.containsKey(layer.id))continue;
                Bitmap bitmap=decodeLayerArtwork(layer);
                if(bitmap!=null) {
                    artworkCache.put(layer.id,bitmap);
                    runOnUiThread(()->{if(!isFinishing()&&world==target){target.setLayerBitmap(layer.id,bitmap);target.invalidate();}});
                }
            }
            final String warning=artworkWarning;
            if(!warning.isEmpty())runOnUiThread(()->{if(!isFinishing()&&world==target&&status!=null)status.setText("Preview warning: "+warning);});
        },"MatterMotionArtwork");
        artworkThread.start();
    }

    private Bitmap decodeLayerArtwork(MatterMotionBridge.ProjectLayer layer) {
        String path=layer.sourcePath;
        if(path==null||path.trim().isEmpty())return null;
        if("icoUM".equals(layer.sourceType)) {
            MediaMetadataRetriever retriever=new MediaMetadataRetriever();
            try {
                if(path.startsWith("content://"))retriever.setDataSource(this,Uri.parse(path));
                else retriever.setDataSource(resolveLayerFile(path).getAbsolutePath());
                return retriever.getFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            } catch(Throwable failure) { recordArtworkFailure(layer,failure); return null; }
            finally { try{retriever.release();}catch(Throwable ignored){} }
        }
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
        try(InputStream in=openLayerArtwork(path)){if(in!=null)BitmapFactory.decodeStream(in,null,bounds);}catch(Throwable failure){recordArtworkFailure(layer,failure);return null;}
        if(bounds.outWidth<=0||bounds.outHeight<=0){recordArtworkFailure(layer,new IllegalStateException("image bounds could not be decoded"));return null;}
        int sample=1;
        while(Math.max(bounds.outWidth/sample,bounds.outHeight/sample)>1024)sample*=2;
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inSampleSize=sample;options.inPreferredConfig=Bitmap.Config.ARGB_8888;
        try(InputStream in=openLayerArtwork(path)){return in==null?null:BitmapFactory.decodeStream(in,null,options);}
        catch(Throwable failure){recordArtworkFailure(layer,failure);return null;}
    }

    private void recordArtworkFailure(MatterMotionBridge.ProjectLayer layer,Throwable failure){
        if(artworkWarning.isEmpty()){
            String name=layer==null||layer.name==null?"layer":layer.name;
            String detail=failure==null?"unknown source error":failure.getClass().getSimpleName()+": "+String.valueOf(failure.getMessage());
            artworkWarning=name+" — "+detail;
        }
    }

    private File resolveLayerFile(String path) {
        File direct=new File(path);
        if(direct.exists())return direct;
        File internal=new File(getFilesDir(),path);
        if(internal.exists())return internal;
        File external=getExternalFilesDir(null);
        if(external!=null){File candidate=new File(external,path);if(candidate.exists())return candidate;}
        return direct;
    }

    private InputStream openLayerArtwork(String path) throws Exception {
        if(path.startsWith("content://"))return getContentResolver().openInputStream(Uri.parse(path));
        return new FileInputStream(resolveLayerFile(path));
    }

    private void toggleAnimator(int bit) {
        if(world==null)return;
        if(world.selected<0||world.selected>=world.bodies.size()){status.setText("Tap a project layer in the preview first");return;}
        world.toggleAnimator(bit);status.setText(world.animatorSummary());
    }

    private void export() {
        if(nativeBakeThread!=null&&nativeBakeThread.isAlive()){status.setText("A native bake is already running");return;}
        if(exportThread!=null&&exportThread.isAlive()){status.setText("A bake is already running");return;}
        try {
            final double seconds=MatterMotionBridge.compositionDurationSeconds();
            if(!(seconds>0)||Double.isInfinite(seconds)||Double.isNaN(seconds)||seconds*60.0>Integer.MAX_VALUE)throw new IllegalArgumentException("Composition duration could not be estimated safely");
            final File dir=new File(getFilesDir(),"plugins/matter-motion");
            if(!dir.exists()&&!dir.mkdirs())throw new Exception("Cannot create output folder");
            final String stamp=String.valueOf(System.currentTimeMillis());
            final File temp=new File(dir,"motion-"+stamp+".tmp");
            final File target=new File(dir,"motion-"+stamp+".kfphysics.json");
            world.reset();
            final List<Body> snapshot=world.copyBodies();
            final int width=Math.max(1,world.getWidth()),height=Math.max(1,world.getHeight());
            final float floor=height-dp(22),g=world.gravity,e=world.bounce,linkDistance=world.linkDistance;
            final boolean linked=world.linkEnabled;
            final List<String> targets=MatterMotionBridge.selectedLayerLabels();
            final int compWidth=MatterMotionBridge.compositionWidth(),compHeight=MatterMotionBridge.compositionHeight(),compFps=MatterMotionBridge.compositionFps();
            cancelExport=false;world.running=false;world.invalidate();
            status.setText("Baking "+Math.ceil(seconds*60)+" frames · streaming to disk");
            exportThread=new Thread(()->{
                try {
                    world.writeBake(temp,seconds,snapshot,width,height,floor,g,e,linked,linkDistance,targets,compWidth,compHeight,compFps,
                        (frame,total)->runOnUiThread(()->{if(!cancelExport)status.setText("Baking frame "+frame+" / "+total);}),
                        ()->cancelExport);
                    if(cancelExport){temp.delete();runOnUiThread(()->status.setText("Bake cancelled"));return;}
                    if(!temp.renameTo(target))throw new Exception("Could not finalize export file");
                    runOnUiThread(()->{
                        status.setText("Exported "+snapshot.size()+" body tracks · "+target.getName());
                        Toast.makeText(this,"Physics tracks saved. This is an interchange export, not a native timeline bake.",Toast.LENGTH_LONG).show();
                    });
                } catch(Exception ex) {
                    temp.delete();
                    runOnUiThread(()->status.setText(cancelExport?"Bake cancelled":"Export failed: "+ex.getMessage()));
                }
            },"MatterMotionBake");
            exportThread.start();
        } catch(Exception ex) { status.setText("Export failed: "+ex.getMessage()); }
    }
    private void bakeNative() {
        if(nativeBakeThread!=null&&nativeBakeThread.isAlive()){status.setText("A bake is already running");return;}
        // A new bake snapshots the current tracks and replaces the one-level undo state.
        try {
            final List<String> selected=world.targetLayerIds();
            final int count=selected.size();
            if(count==0)throw new IllegalStateException("Select at least one measurable project layer before baking");
            final int compWidth=MatterMotionBridge.compositionWidth(),compHeight=MatterMotionBridge.compositionHeight();
            final int fps=Math.max(1,MatterMotionBridge.compositionFps());
            if(compWidth<=0||compHeight<=0)throw new IllegalStateException("Active composition dimensions are unavailable");
            final double seconds=MatterMotionBridge.compositionDurationSeconds();
            if(!(seconds>0)||Double.isInfinite(seconds)||Double.isNaN(seconds)||seconds*fps>Integer.MAX_VALUE)
                throw new IllegalArgumentException("Composition frame range could not be estimated safely");
            final int frames=Math.max(1,(int)Math.ceil(seconds*fps)),samples=frames+1;
            final int simulationBodies=world.simulationBodyCount();
            long estimate;
            try {
                long keyData=Math.multiplyExact(Math.multiplyExact((long)samples,(long)count),320L);
                long solverState=Math.multiplyExact((long)simulationBodies,2048L);
                estimate=Math.addExact(keyData,solverState);
            } catch(ArithmeticException overflow){throw new IllegalStateException("Bake is too large for this device's memory limit");}
            Runtime runtime=Runtime.getRuntime();
            long available=runtime.maxMemory()-runtime.totalMemory()+runtime.freeMemory();
            if(estimate>available/3L)throw new IllegalStateException("Bake needs more memory than is safely available. Reduce the number of selected layers.");
            world.reset();world.running=false;
            final List<Body> initial=world.copyBodiesForBake();
            final float g=world.gravity,e=world.bounce,linkDistance=world.linkDistance;
            final boolean linked=world.linkEnabled;
            final List<MatterMotionEngine.Constraint> bakeConstraints=world.copyConstraints();
            final Set<String> bakeSensorPairs=world.copySensorPairs();
            final List<MatterMotionEngine.SensorZone> bakeSensorZones=world.copySensorZones();
            final String[] layerIds=selected.toArray(new String[0]);
            final long[] inPoints=new long[count],outPoints=new long[count];
            Map<String,Body> bodyById=new HashMap<>();
            for(Body body:initial)bodyById.put(body.targetLayerId,body);
            for(int i=0;i<count;i++){
                Body body=bodyById.get(layerIds[i]);
                if(body==null)throw new IllegalStateException("Selected layer has no physics body: "+layerIds[i]);
                inPoints[i]=body.inPointMs;
                outPoints[i]=body.outPointMs;
            }
            cancelExport=false;
            status.setText("Simulating "+samples+" frames at "+fps+" fps");
            nativeBakeThread=new Thread(()->{
                try {
                    long[] times=new long[samples];
                    float[][] xs=new float[count][samples],ys=new float[count][samples],rotations=new float[count][samples];
                    List<Body> state=new ArrayList<>();for(Body body:initial)state.add(body.copy());
                    Map<String,Body> stateById=new HashMap<>();
                    for(Body body:state)if(body.targetLayerId!=null)stateById.put(body.targetLayerId,body);
                    PhysicsView.SimulationSession session=world.createSimulationSession(state,bakeConstraints,bakeSensorZones,bakeSensorPairs,linked,linkDistance);
                    for(int frame=0;frame<samples;frame++) {
                        if(cancelExport)throw new Exception("Bake cancelled");
                        long atMs=Math.round(frame*1000.0/fps);
                        times[frame]=atMs;
                        for(int body=0;body<count;body++) {
                            Body sample=stateById.get(layerIds[body]);
                            if(sample==null)throw new IllegalStateException("Selected bake body disappeared: "+layerIds[body]);
                            // Convert viewport top-left pixels back to Keyflaw's
                            // centre-origin native position coordinates.
                            xs[body][frame]=sample.x-sample.nativeOffsetX-compWidth*.5f;
                            ys[body][frame]=sample.y-sample.nativeOffsetY-compHeight*.5f;
                            rotations[body][frame]=sample.rotation;
                        }
                        if(frame<frames)session.step(1f/fps,atMs);
                        if(frame%Math.max(1,fps*2)==0){
                            final int current=frame;
                            runOnUiThread(()->{if(!cancelExport)status.setText("Simulating frame "+current+" / "+frames);});
                        }
                    }
                    if(cancelExport)throw new Exception("Bake cancelled");
                    runOnUiThread(()->{
                        if(cancelExport){status.setText("Bake cancelled");return;}
                        try {
                            int baked=MatterMotionBridge.bakeNative(layerIds,times,xs,ys,rotations,inPoints,outPoints);
                            status.setText("Baked motion onto "+baked+" original layer(s) · "+fps+" fps");
                            if(undoNativeButton!=null)undoNativeButton.setEnabled(true);
                            Toast.makeText(this,"Motion keys written to the original layers. No Scene/group was created.",Toast.LENGTH_LONG).show();
                        } catch(Exception ex) {
                            status.setText("Bake failed: "+ex.getMessage());
                        }
                    });
                } catch(Throwable ex) {
                    runOnUiThread(()->status.setText(cancelExport?"Bake cancelled":"Bake failed: "+ex.getMessage()));
                }
            },"MatterMotionNativeBake");
            nativeBakeThread.start();
        } catch(Throwable ex) {
            status.setText("Bake unavailable: "+ex.getMessage());
        }
    }

    private void undoNative() {
        try {
            int restored=MatterMotionBridge.undoLastNativeBake();
            status.setText(restored>0?"Restored previous keyframe tracks on "+restored+" layer(s)":"No native bake to undo");
            if(undoNativeButton!=null)undoNativeButton.setEnabled(false);
        } catch(Exception ex) { status.setText("Undo failed: "+ex.getMessage()); }
    }
    private void cancelBake(){cancelExport=true;}
    private interface Progress { void update(int frame,int total); }
    private interface CancelCheck { boolean cancelled(); }

    @Override protected void onDestroy(){cancelExport=true;super.onDestroy();}
    @Override public void onBackPressed(){if(editor){cancelExport=true;home();}else super.onBackPressed();}

    private static final class Body {
        float x,y,vx,vy,halfW,halfH,r,sx,sy,rotation,angularVelocity,animatorTime,animatorAmplitude=1f,animatorFrequency=1f;
        float weight=1f,bounciness=1f,frictionFactor=1f,airResistance=0f;
        float gravityScale=1f,angularDamping=0f,aematicTension=.65f,aematicDamping=.15f;
        float magnetismIntensity=300f,magnetismDistance=300f;
        float waterDensity=1f,waterDrag=1f,waterLift=0f;
        float grenadeFuseSeconds=1f,grenadeRadius=120f,grenadeIntensity=800f;
        float hitboxPadding=0f,cornerRounding=0f;
        String triggerSensorId="";
        int newtonType=-1,triggerLoopType=0,magnetismType,grenadeRays=16;
        int newtonCollisionCategory=1,newtonCollideWithMask=0x1f;
        boolean fixedRotation,exportContacts,teleportable,dormantAwake,triggerActive;
        boolean acceptsMagnetism=true,waterlike,grenadeEnabled;
        int colliderDetail=104;
        boolean hidden;
        boolean alphaSilhouette;
        int alphaPieceCount;
        // Offset between Keyflaw's native top-left/anchor translation and the
        // visual centre used by the physics solver.
        float nativeOffsetX,nativeOffsetY;
        float nativeX,nativeY,nativeWidth,nativeHeight,nativeScaleX=1f,nativeScaleY=1f,nativeAnchorX=.5f,nativeAnchorY=.5f;
        long inPointMs,outPointMs;
        long triggerStartedAtMs=-1L;
        int triggerActivationCount;
        float triggerOffsetX,triggerOffsetY,triggerOffsetRotation;
        boolean triggerWasActive;
        boolean kinematicReleased;
        float[] localPolygon;
        float[][] localConvexParts;
        boolean box=true,sensor,collided,outlineOnly,flipX,flipY,solidLayer;
        boolean physicsEnabled=true,simulationSelected=true,sleeping;
        int mode=0,group=0,animatorMask,hitboxType,fillColor=0xffa46bca;
        String targetLayerId,targetLayerName,displayText;
        Bitmap bitmap;
        Path shapePath;
        Body(float x,float y,float halfW,float halfH,int group) {
            this.x=x;this.y=y;this.halfW=halfW;this.halfH=halfH;this.r=Math.max(halfW,halfH);this.group=group;sx=x;sy=y;
        }
        Body copy() {
            Body b=new Body(x,y,halfW,halfH,group);
            b.vx=vx;b.vy=vy;b.r=r;b.sx=sx;b.sy=sy;b.rotation=rotation;b.angularVelocity=angularVelocity;b.mode=mode;b.sleeping=sleeping;
            b.weight=weight;b.bounciness=bounciness;b.frictionFactor=frictionFactor;b.airResistance=airResistance;
            b.gravityScale=gravityScale;b.angularDamping=angularDamping;b.aematicTension=aematicTension;b.aematicDamping=aematicDamping;
            b.triggerSensorId=triggerSensorId;b.newtonType=newtonType;b.triggerLoopType=triggerLoopType;
            b.magnetismType=magnetismType;b.magnetismIntensity=magnetismIntensity;b.magnetismDistance=magnetismDistance;b.acceptsMagnetism=acceptsMagnetism;
            b.waterlike=waterlike;b.waterDensity=waterDensity;b.waterDrag=waterDrag;b.waterLift=waterLift;
            b.grenadeEnabled=grenadeEnabled;b.grenadeFuseSeconds=grenadeFuseSeconds;b.grenadeRadius=grenadeRadius;
            b.grenadeIntensity=grenadeIntensity;b.grenadeRays=grenadeRays;
            b.newtonCollisionCategory=newtonCollisionCategory;b.newtonCollideWithMask=newtonCollideWithMask;
            b.fixedRotation=fixedRotation;b.exportContacts=exportContacts;b.teleportable=teleportable;
            b.dormantAwake=dormantAwake;b.triggerActive=triggerActive;
            b.hitboxPadding=hitboxPadding;b.cornerRounding=cornerRounding;b.colliderDetail=colliderDetail;
            b.alphaSilhouette=alphaSilhouette;b.alphaPieceCount=alphaPieceCount;b.hidden=hidden;
            b.nativeOffsetX=nativeOffsetX;b.nativeOffsetY=nativeOffsetY;
            b.nativeX=nativeX;b.nativeY=nativeY;b.nativeWidth=nativeWidth;b.nativeHeight=nativeHeight;
            b.nativeScaleX=nativeScaleX;b.nativeScaleY=nativeScaleY;b.nativeAnchorX=nativeAnchorX;b.nativeAnchorY=nativeAnchorY;
            b.inPointMs=inPointMs;b.outPointMs=outPointMs;b.kinematicReleased=kinematicReleased;
            b.triggerStartedAtMs=triggerStartedAtMs;b.triggerActivationCount=triggerActivationCount;
            b.triggerOffsetX=triggerOffsetX;b.triggerOffsetY=triggerOffsetY;
            b.triggerOffsetRotation=triggerOffsetRotation;b.triggerWasActive=triggerWasActive;
            b.box=box;b.sensor=sensor;b.collided=collided;b.outlineOnly=outlineOnly;b.flipX=flipX;b.flipY=flipY;b.solidLayer=solidLayer;
            b.physicsEnabled=physicsEnabled;b.simulationSelected=simulationSelected;
            b.fillColor=fillColor;b.targetLayerId=targetLayerId;b.hitboxType=hitboxType;
            b.targetLayerName=targetLayerName;b.displayText=displayText;b.animatorMask=animatorMask;b.animatorTime=animatorTime;b.animatorAmplitude=animatorAmplitude;b.animatorFrequency=animatorFrequency;
            b.bitmap=bitmap;b.shapePath=shapePath==null?null:new Path(shapePath);
            b.localPolygon=localPolygon==null?null:localPolygon.clone();
            if(localConvexParts!=null){b.localConvexParts=new float[localConvexParts.length][];for(int i=0;i<localConvexParts.length;i++)b.localConvexParts[i]=localConvexParts[i]==null?null:localConvexParts[i].clone();}
            return b;
        }
    }

    private final class PhysicsView extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        final RectF compositionRect=new RectF(),scratchRect=new RectF(),scratchBounds=new RectF();
        final Matrix scratchMatrix=new Matrix();
        final Path scratchPath=new Path();
        final List<Body> bodies=new ArrayList<>();
        final java.util.concurrent.CopyOnWriteArrayList<MatterMotionEngine.Constraint> constraints=new java.util.concurrent.CopyOnWriteArrayList<>();
        final java.util.concurrent.CopyOnWriteArrayList<MatterMotionEngine.SensorZone> sensorZones=new java.util.concurrent.CopyOnWriteArrayList<>();
        final Set<String> sensorPairs=Collections.synchronizedSet(new HashSet<>());
        int sensorZoneCounter=1;
        final int compW=Math.max(1,MatterMotionBridge.compositionWidth());
        final int compH=Math.max(1,MatterMotionBridge.compositionHeight());
        final int fps=Math.max(1,MatterMotionBridge.compositionFps());
        boolean running=true,linkEnabled=false,dragging=false,handToolEnabled=false;
        float gravity=980f,gravityX=0f,gravityScale=1f,windX=0f,windY=0f,bounce=.65f,friction=.30f,staticFriction=.50f,airFriction=.01f,timeScale=1f,sleepThreshold=.8f,linkDistance,dragLastX,dragLastY;
        int solverIterations=6,solverSubsteps=2;
        float timeDivider=1f,collisionTolerance=50f;
        boolean teleportWalls=false;
        boolean showMarkers=true,showHitboxes=false;
        boolean wallLeft=true,wallTop=true,wallRight=true,wallBottom=true,showOutsideComp=false;
        int mode=0,group=0,selected=-1;
        Runnable selectionChanged;
        long last,dragLastTime;
        double acc,time;
        float fitScale=1f,fitLeft,fitTop,fitWidth,fitHeight;
        MatterMotionEngine.ConstraintType pendingConstraintType;
        String pendingConstraintFirst;
        int dragOriginalMode=-1;
        volatile String lastSensorEvent="";
        SimulationSession liveSession;

        PhysicsView(Context c){super(c);setBackgroundColor(0xff101620);}

        void setProjectLayers(List<MatterMotionBridge.ProjectLayer> layers) {
            bodies.clear();constraints.clear();sensorZones.clear();sensorPairs.clear();pendingConstraintType=null;pendingConstraintFirst=null;liveSession=null;selected=-1;time=0;acc=0;last=0;
            for(MatterMotionBridge.ProjectLayer layer:layers) {
                if(layer==null||layer.id==null)continue;
                float sourceW=Math.max(0f,layer.width),sourceH=Math.max(0f,layer.height);
                float sx=layer.scaleX,sy=layer.scaleY;
                float width=sourceW*Math.abs(sx),height=sourceH*Math.abs(sy);
                if(width<2f||height<2f) {
                    // No fake 8%-of-comp bodies: layers without known visual bounds stay
                    // in the layer list but aren't sent into the physics solver.
                    continue;
                }
                width=Math.max(2f,width);height=Math.max(2f,height);
                float anchorX=layer.anchorX,anchorY=layer.anchorY;
                if(Float.isNaN(anchorX)||Float.isInfinite(anchorX))anchorX=.5f;
                if(Float.isNaN(anchorY)||Float.isInfinite(anchorY))anchorY=.5f;
                float dx=(.5f-anchorX)*sourceW*sx,dy=(.5f-anchorY)*sourceH*sy;
                double rad=Math.toRadians(layer.rotation);
                float cos=(float)Math.cos(rad),sin=(float)Math.sin(rad);
                // Convert native layer-origin coordinates into the plugin's visual-centre model.
                float offsetX=anchorX*sourceW+cos*dx-sin*dy;
                float offsetY=anchorY*sourceH+sin*dx+cos*dy;
                // Keyflaw POSITION_X/Y are composition-centred coordinates:
                // (0,0) is the centre of a 1920×1080 comp, not its top-left.
                // Convert to the viewport's top-left pixel space before adding the
                // native anchor-to-visual-centre offset.
                float nativeX=Float.isNaN(layer.x)||Float.isInfinite(layer.x)?0f:layer.x;
                float nativeY=Float.isNaN(layer.y)||Float.isInfinite(layer.y)?0f:layer.y;
                float originX=MatterMotionEngine.centeredPositionToCompositionPixel(nativeX,compW);
                float originY=MatterMotionEngine.centeredPositionToCompositionPixel(nativeY,compH);
                float centerX=originX+offsetX,centerY=originY+offsetY;
                Body body=new Body(centerX,centerY,width*.5f,height*.5f,0);
                body.targetLayerId=layer.id;body.targetLayerName=layer.name;body.displayText=layer.textContent;body.rotation=layer.rotation;
                body.nativeOffsetX=offsetX;body.nativeOffsetY=offsetY;
                body.nativeX=nativeX;body.nativeY=nativeY;body.nativeWidth=sourceW;body.nativeHeight=sourceH;
                body.nativeScaleX=sx;body.nativeScaleY=sy;body.nativeAnchorX=anchorX;body.nativeAnchorY=anchorY;
                body.inPointMs=Math.max(0L,layer.inPointMs);body.outPointMs=Math.max(0L,layer.outPointMs);
                body.sx=centerX;body.sy=centerY;
                body.flipX=sx<0f;body.flipY=sy<0f;body.fillColor=layer.fillColor;
                body.solidLayer="SOLID".equalsIgnoreCase(layer.layerType);
                body.shapePath=layer.shapePath==null?null:new Path(layer.shapePath);
                body.hitboxType=(body.shapePath!=null||"IMAGE".equalsIgnoreCase(layer.layerType))?0:1;
                body.localPolygon=buildLocalCollisionPolygon(body.shapePath,width,height);
                body.localConvexParts=buildLocalCollisionParts(body.shapePath,width,height);
                body.outlineOnly=!layer.previewSupported;
                restoreLayerPhysics(body);
                applyHitboxGeometry(body);
                bodies.add(body);
            }
            // Preserve the authored composition pose until the user explicitly presses Play.
            running=false;invalidate();
        }

        void selectBodyById(String id) {
            selected=-1;
            if(id!=null)for(int i=0;i<bodies.size();i++)if(id.equals(bodies.get(i).targetLayerId)){selected=i;break;}
            invalidate();
            if(selectionChanged!=null)post(selectionChanged);
        }
        boolean isSelectedLayer(String id) {
            return selected>=0&&selected<bodies.size()&&id!=null&&id.equals(bodies.get(selected).targetLayerId);
        }
        void setSelectedHitbox(int type) {
            if(selected<0||selected>=bodies.size())return;
            Body b=bodies.get(selected);
            b.hitboxType=Math.max(0,Math.min(4,type));
            rebuildSelectedHitbox();persistLayerPhysics(b);
        }

        void setActiveLayerIds(Set<String> activeIds) {
            for(Body body:bodies) {
                body.simulationSelected=activeIds!=null&&activeIds.contains(body.targetLayerId);
                // Deselecting changes the body's role to Static, not collision enabled.
                body.physicsEnabled=true;
            }
            liveSession=null;
            invalidate();
        }

        private void applyKinematicScale(Body body,MatterMotionEngine.Body target,float scaleX,float scaleY) {
            float previousX=body.nativeScaleX,previousY=body.nativeScaleY;
            float ratioX=Math.abs(previousX)<.0001f?1f:Math.abs(scaleX/previousX);
            float ratioY=Math.abs(previousY)<.0001f?1f:Math.abs(scaleY/previousY);
            ratioX=Math.max(.001f,Math.min(100f,ratioX));
            ratioY=Math.max(.001f,Math.min(100f,ratioY));
            if(Math.abs(ratioX-1f)>.0001f||Math.abs(ratioY-1f)>.0001f) {
                if(body.localPolygon!=null)for(int i=0;i<body.localPolygon.length;i+=2) {
                    body.localPolygon[i]*=ratioX;body.localPolygon[i+1]*=ratioY;
                }
                if(body.localConvexParts!=null)for(float[] part:body.localConvexParts) {
                    if(part!=null)for(int i=0;i<part.length;i+=2){part[i]*=ratioX;part[i+1]*=ratioY;}
                }
                body.halfW=Math.max(.5f,body.halfW*ratioX);
                body.halfH=Math.max(.5f,body.halfH*ratioY);
                body.r=Math.max(body.halfW,body.halfH);
                syncEngineGeometry(body,target);
            }
            body.flipX=scaleX<0f;body.flipY=scaleY<0f;
            body.nativeScaleX=scaleX;body.nativeScaleY=scaleY;
        }

        private void updateNativeAnchorOffset(Body body,float rotation) {
            float dx=(.5f-body.nativeAnchorX)*body.nativeWidth*body.nativeScaleX;
            float dy=(.5f-body.nativeAnchorY)*body.nativeHeight*body.nativeScaleY;
            double rad=Math.toRadians(rotation);
            float c=(float)Math.cos(rad),sn=(float)Math.sin(rad);
            body.nativeOffsetX=body.nativeAnchorX*body.nativeWidth+c*dx-sn*dy;
            body.nativeOffsetY=body.nativeAnchorY*body.nativeHeight+sn*dx+c*dy;
        }

        private float[] buildLocalCollisionPolygon(Path path,float targetWidth,float targetHeight) {
            if(path!=null) {
                RectF bounds=new RectF();path.computeBounds(bounds,true);
                if(bounds.width()>0.01f&&bounds.height()>0.01f) {
                    PathMeasure measure=new PathMeasure(path,true);
                    float length=measure.getLength();
                    if(length>0.01f) {
                        int samples=Math.max(24,Math.min(256,(int)Math.ceil(length/4f)));
                        float[] point=new float[2],vertices=new float[samples*2];
                        int used=0;
                        for(int i=0;i<samples;i++) {
                            if(!measure.getPosTan(length*i/samples,point,null))continue;
                            float x=(point[0]-bounds.centerX())*(targetWidth/bounds.width());
                            float y=(point[1]-bounds.centerY())*(targetHeight/bounds.height());
                            if(used==0||Math.abs(vertices[(used-1)*2]-x)+Math.abs(vertices[(used-1)*2+1]-y)>.05f) {
                                vertices[used*2]=x;vertices[used*2+1]=y;used++;
                            }
                        }
                        if(used>=3) {
                            float[] result=new float[used*2];
                            System.arraycopy(vertices,0,result,0,result.length);
                            return result;
                        }
                    }
                }
            }
            float hw=targetWidth*.5f,hh=targetHeight*.5f;
            return new float[]{-hw,-hh,hw,-hh,hw,hh,-hw,hh};
        }

        /**
         * Convert every contour in the Keyflaw path to convex collision pieces.
         * The previous implementation used only PathMeasure's first contour,
         * silently dropping additional vector components from compound shapes.
         */
        private float[][] buildLocalCollisionParts(Path path,float targetWidth,float targetHeight) {
            if(path==null)return new float[][]{new float[]{-targetWidth*.5f,-targetHeight*.5f,
                    targetWidth*.5f,-targetHeight*.5f,targetWidth*.5f,targetHeight*.5f,
                    -targetWidth*.5f,targetHeight*.5f}};
            RectF bounds=new RectF();path.computeBounds(bounds,true);
            if(bounds.width()<=.01f||bounds.height()<=.01f)return new float[][]{new float[]{-targetWidth*.5f,-targetHeight*.5f,
                    targetWidth*.5f,-targetHeight*.5f,targetWidth*.5f,targetHeight*.5f,
                    -targetWidth*.5f,targetHeight*.5f}};
            List<float[]> allParts=new ArrayList<>();
            PathMeasure measure=new PathMeasure(path,true);
            do {
                float length=measure.getLength();
                if(length<=.01f)continue;
                int samples=Math.max(24,Math.min(256,(int)Math.ceil(length/4f)));
                float[] point=new float[2],vertices=new float[samples*2];
                int used=0;
                for(int i=0;i<samples;i++) {
                    if(!measure.getPosTan(length*i/samples,point,null))continue;
                    float x=(point[0]-bounds.centerX())*(targetWidth/bounds.width());
                    float y=(point[1]-bounds.centerY())*(targetHeight/bounds.height());
                    if(used==0||Math.abs(vertices[(used-1)*2]-x)+Math.abs(vertices[(used-1)*2+1]-y)>.05f) {
                        vertices[used*2]=x;vertices[used*2+1]=y;used++;
                    }
                }
                if(used>=3) {
                    float[] contour=new float[used*2];
                    System.arraycopy(vertices,0,contour,0,contour.length);
                    float[][] pieces=decomposeToConvexParts(contour);
                    for(float[] piece:pieces)if(piece!=null&&piece.length>=6)allParts.add(piece);
                }
            } while(measure.nextContour());
            if(allParts.isEmpty())return new float[][]{new float[]{-targetWidth*.5f,-targetHeight*.5f,
                    targetWidth*.5f,-targetHeight*.5f,targetWidth*.5f,targetHeight*.5f,
                    -targetWidth*.5f,targetHeight*.5f}};
            return allParts.toArray(new float[0][]);
        }

        /**
         * Trace a transparent bitmap into a compact set of convex alpha regions.
         * A 64×64 sampling grid bounds CPU/memory cost on mobile. Identical opaque
         * runs are merged vertically, preserving transparent gaps and disconnected
         * artwork instead of using the entire image rectangle as a collider.
         */
        private float[] flattenCollisionParts(float[][] parts) {
            if(parts==null)return new float[0];
            List<Float> values=new ArrayList<>();
            for(float[] part:parts)if(part!=null&&part.length>=6)for(float value:part)values.add(value);
            float[] out=new float[values.size()];
            for(int i=0;i<out.length;i++)out[i]=values.get(i);
            return out;
        }

        private float[] radialPadConvexPolygon(float[] polygon,float padding) {
            if(polygon==null||polygon.length<6||Math.abs(padding)<.001f)return polygon;
            double cx=0d,cy=0d;int count=polygon.length/2;
            for(int i=0;i<count;i++){cx+=polygon[i*2];cy+=polygon[i*2+1];}
            cx/=count;cy/=count;
            float[] out=polygon.clone();
            for(int i=0;i<count;i++){
                float dx=(float)(polygon[i*2]-cx),dy=(float)(polygon[i*2+1]-cy);
                float length=(float)Math.sqrt(dx*dx+dy*dy);
                if(length>.001f){
                    float scale=Math.max(.05f,(length+padding)/length);
                    out[i*2]=(float)cx+dx*scale;out[i*2+1]=(float)cy+dy*scale;
                }
            }
            return out;
        }

        private float[][] buildPathCollisionParts(Body body,Path path,float targetWidth,float targetHeight) {
            float[] fallback=new float[]{-targetWidth*.5f,-targetHeight*.5f,targetWidth*.5f,-targetHeight*.5f,
                    targetWidth*.5f,targetHeight*.5f,-targetWidth*.5f,targetHeight*.5f};
            if(path==null)return new float[][]{fallback};
            RectF bounds=new RectF();path.computeBounds(bounds,true);
            if(bounds.width()<=.01f||bounds.height()<=.01f)return new float[][]{fallback};
            int detail=Math.max(32,Math.min(256,body.colliderDetail));
            Bitmap bitmap=null;
            try {
                bitmap=Bitmap.createBitmap(detail,detail,Bitmap.Config.ARGB_8888);
                Canvas raster=new Canvas(bitmap);
                Path normalized=new Path(path);
                Matrix map=new Matrix();
                map.setRectToRect(bounds,new RectF(0f,0f,detail,detail),Matrix.ScaleToFit.FILL);
                normalized.transform(map);
                Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG);
                fill.setStyle(Paint.Style.FILL);fill.setColor(0xffffffff);
                raster.drawPath(normalized,fill);
                return buildMaskCollisionParts(body,bitmap,targetWidth,targetHeight,false);
            } catch(Throwable ignored) {
                return new float[][]{fallback};
            } finally {
                if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();
            }
        }

        private float[][] buildAlphaCollisionParts(Body body,Bitmap bitmap,float targetWidth,float targetHeight) {
            return buildMaskCollisionParts(body,bitmap,targetWidth,targetHeight,true);
        }

        private float[][] buildMaskCollisionParts(Body body,Bitmap bitmap,float targetWidth,float targetHeight,boolean markAlpha) {
            float[] fallback=new float[]{-targetWidth*.5f,-targetHeight*.5f,targetWidth*.5f,-targetHeight*.5f,
                    targetWidth*.5f,targetHeight*.5f,-targetWidth*.5f,targetHeight*.5f};
            if(bitmap==null||bitmap.isRecycled()||bitmap.getWidth()<1||bitmap.getHeight()<1){
                if(markAlpha){body.alphaSilhouette=false;body.alphaPieceCount=0;}
                return new float[][]{fallback};
            }
            int detail=Math.max(32,Math.min(256,body.colliderDetail));
            int gridW=Math.max(1,Math.min(detail,bitmap.getWidth()));
            int gridH=Math.max(1,Math.min(detail,bitmap.getHeight()));
            boolean[] mask=new boolean[gridW*gridH];
            boolean anyOpaque=false,anyTransparent=false;
            int[] row=new int[bitmap.getWidth()];
            for(int gy=0;gy<gridH;gy++){
                int py=Math.min(bitmap.getHeight()-1,(int)((gy+.5f)*bitmap.getHeight()/gridH));
                bitmap.getPixels(row,0,bitmap.getWidth(),0,py,bitmap.getWidth(),1);
                for(int gx=0;gx<gridW;gx++){
                    int px=Math.min(bitmap.getWidth()-1,(int)((gx+.5f)*bitmap.getWidth()/gridW));
                    boolean solid=((row[px]>>>24)&0xff)>=32;
                    mask[gy*gridW+gx]=solid;anyOpaque|=solid;anyTransparent|=!solid;
                }
            }
            if(!anyOpaque||!anyTransparent){
                if(markAlpha){body.alphaSilhouette=false;body.alphaPieceCount=0;}
                return new float[][]{fallback};
            }
            int radiusX=Math.min(16,Math.round(Math.abs(body.hitboxPadding)*gridW/Math.max(1f,targetWidth)));
            int radiusY=Math.min(16,Math.round(Math.abs(body.hitboxPadding)*gridH/Math.max(1f,targetHeight)));
            int signedX=body.hitboxPadding<0f?-radiusX:radiusX;
            int signedY=body.hitboxPadding<0f?-radiusY:radiusY;
            if(signedX!=0||signedY!=0)
                mask=MatterMotionEngine.padAlphaMask(mask,gridW,gridH,signedX,signedY);
            boolean anyAfter=false;
            for(boolean pixel:mask)anyAfter|=pixel;
            if(!anyAfter){
                if(markAlpha){body.alphaSilhouette=false;body.alphaPieceCount=0;}
                return new float[][]{fallback};
            }
            float[][] parts=MatterMotionEngine.decomposeAlphaMask(mask,gridW,gridH,targetWidth,targetHeight,512);
            if(parts==null||parts.length==0){
                if(markAlpha){body.alphaSilhouette=false;body.alphaPieceCount=0;}
                return new float[][]{fallback};
            }
            if(markAlpha){body.alphaSilhouette=true;body.alphaPieceCount=parts.length;}
            return parts;
        }

        private float[] transformPolygon(Body body,float[] local) {
            float[] out=new float[local.length];
            double rad=Math.toRadians(body.rotation);
            float c=(float)Math.cos(rad),sn=(float)Math.sin(rad);
            float flipX=body.flipX?-1f:1f,flipY=body.flipY?-1f:1f;
            for(int i=0;i<local.length;i+=2) {
                float x=local[i]*flipX,y=local[i+1]*flipY;
                out[i]=body.x+x*c-y*sn;
                out[i+1]=body.y+x*sn+y*c;
            }
            return out;
        }

        private float[] worldPolygon(Body body) {
            float[] local=body.localPolygon;
            if(local==null||local.length<6) {
                float hw=body.halfW,hh=body.halfH;
                local=new float[]{-hw,-hh,hw,-hh,hw,hh,-hw,hh};
            }
            return transformPolygon(body,local);
        }

        private float[][] worldCollisionParts(Body body) {
            float[][] local=body.localConvexParts;
            if(local==null||local.length==0) {
                float[] polygon=body.localPolygon;
                if(polygon==null||polygon.length<6) {
                    float hw=body.halfW,hh=body.halfH;
                    polygon=new float[]{-hw,-hh,hw,-hh,hw,hh,-hw,hh};
                }
                local=new float[][]{polygon};
            }
            float[][] world=new float[local.length][];
            for(int i=0;i<local.length;i++)world[i]=transformPolygon(body,local[i]);
            return world;
        }

        private float cross(float ax,float ay,float bx,float by,float cx,float cy) {
            return (bx-ax)*(cy-ay)-(by-ay)*(cx-ax);
        }

        private float polygonArea(float[] polygon) {
            double area=0d;
            int count=polygon.length/2;
            for(int i=0;i<count;i++) {
                int j=(i+1)%count;
                area+=(double)polygon[i*2]*polygon[j*2+1]-(double)polygon[j*2]*polygon[i*2+1];
            }
            return (float)(area*.5d);
        }

        private boolean pointInTriangle(float px,float py,float ax,float ay,float bx,float by,float cx,float cy) {
            float c1=cross(ax,ay,bx,by,px,py),c2=cross(bx,by,cx,cy,px,py),c3=cross(cx,cy,ax,ay,px,py);
            return c1>=-0.001f&&c2>=-0.001f&&c3>=-0.001f;
        }

        private float[] convexHull(float[] polygon) {
            int count=polygon.length/2;
            List<float[]> points=new ArrayList<>(count);
            for(int i=0;i<count;i++)points.add(new float[]{polygon[i*2],polygon[i*2+1]});
            Collections.sort(points,(a,b)->{
                int x=Float.compare(a[0],b[0]);
                return x!=0?x:Float.compare(a[1],b[1]);
            });
            List<float[]> hull=new ArrayList<>();
            for(float[] point:points) {
                while(hull.size()>=2) {
                    float[] a=hull.get(hull.size()-2),b=hull.get(hull.size()-1);
                    if(cross(a[0],a[1],b[0],b[1],point[0],point[1])>0.001f)break;
                    hull.remove(hull.size()-1);
                }
                hull.add(point);
            }
            int lower=hull.size();
            for(int i=points.size()-2;i>=0;i--) {
                float[] point=points.get(i);
                while(hull.size()>lower) {
                    float[] a=hull.get(hull.size()-2),b=hull.get(hull.size()-1);
                    if(cross(a[0],a[1],b[0],b[1],point[0],point[1])>0.001f)break;
                    hull.remove(hull.size()-1);
                }
                hull.add(point);
            }
            if(hull.size()>1)hull.remove(hull.size()-1);
            if(hull.size()<3)return polygon;
            float[] result=new float[hull.size()*2];
            for(int i=0;i<hull.size();i++){result[i*2]=hull.get(i)[0];result[i*2+1]=hull.get(i)[1];}
            return result;
        }

        // SAT requires convex contours. Ear-clip concave native paths into triangles.
        // A convex hull is used only when a malformed path cannot be triangulated.
        private float[][] decomposeToConvexParts(float[] source) {
            if(source==null||source.length<6)return new float[0][];
            List<float[]> points=new ArrayList<>();
            for(int i=0;i<source.length;i+=2) {
                float x=source[i],y=source[i+1];
                if(points.isEmpty())points.add(new float[]{x,y});
                else {
                    float[] last=points.get(points.size()-1);
                    float dx=x-last[0],dy=y-last[1];
                    if(dx*dx+dy*dy>0.0001f)points.add(new float[]{x,y});
                }
            }
            if(points.size()>2) {
                float[] first=points.get(0),last=points.get(points.size()-1);
                float dx=first[0]-last[0],dy=first[1]-last[1];
                if(dx*dx+dy*dy<=0.0001f)points.remove(points.size()-1);
            }
            boolean changed=true;
            while(changed&&points.size()>3) {
                changed=false;
                for(int i=0;i<points.size();i++) {
                    float[] prev=points.get((i+points.size()-1)%points.size());
                    float[] current=points.get(i),next=points.get((i+1)%points.size());
                    if(Math.abs(cross(prev[0],prev[1],current[0],current[1],next[0],next[1]))<0.001f) {
                        points.remove(i);changed=true;break;
                    }
                }
            }
            if(points.size()<3)return new float[][]{source};
            float[] polygon=new float[points.size()*2];
            for(int i=0;i<points.size();i++){polygon[i*2]=points.get(i)[0];polygon[i*2+1]=points.get(i)[1];}
            if(polygonArea(polygon)<0f) {
                for(int i=0,j=points.size()-1;i<j;i++,j--) {
                    float[] temp=points.get(i);points.set(i,points.get(j));points.set(j,temp);
                }
                for(int i=0;i<points.size();i++){polygon[i*2]=points.get(i)[0];polygon[i*2+1]=points.get(i)[1];}
            }
            boolean convex=true;
            for(int i=0;i<points.size();i++) {
                float[] a=points.get(i),b=points.get((i+1)%points.size()),c=points.get((i+2)%points.size());
                if(cross(a[0],a[1],b[0],b[1],c[0],c[1])<-0.001f){convex=false;break;}
            }
            if(convex)return new float[][]{polygon};

            List<Integer> remaining=new ArrayList<>();
            for(int i=0;i<points.size();i++)remaining.add(i);
            List<float[]> triangles=new ArrayList<>();
            int guard=0,maxGuard=points.size()*points.size();
            while(remaining.size()>3&&guard++<maxGuard) {
                boolean clipped=false;
                for(int i=0;i<remaining.size();i++) {
                    int prev=remaining.get((i+remaining.size()-1)%remaining.size());
                    int curr=remaining.get(i),next=remaining.get((i+1)%remaining.size());
                    float[] a=points.get(prev),b=points.get(curr),c=points.get(next);
                    if(cross(a[0],a[1],b[0],b[1],c[0],c[1])<=0.001f)continue;
                    boolean contains=false;
                    for(int k:remaining) {
                        if(k==prev||k==curr||k==next)continue;
                        float[] q=points.get(k);
                        if(pointInTriangle(q[0],q[1],a[0],a[1],b[0],b[1],c[0],c[1])){contains=true;break;}
                    }
                    if(contains)continue;
                    triangles.add(new float[]{a[0],a[1],b[0],b[1],c[0],c[1]});
                    remaining.remove(i);clipped=true;break;
                }
                if(!clipped)break;
            }
            if(remaining.size()==3) {
                float[] a=points.get(remaining.get(0)),b=points.get(remaining.get(1)),c=points.get(remaining.get(2));
                triangles.add(new float[]{a[0],a[1],b[0],b[1],c[0],c[1]});
            }
            if(triangles.size()==points.size()-2)return triangles.toArray(new float[0][]);
            return new float[][]{convexHull(polygon)};
        }

        private boolean projectAxes(float[] axesSource,float[] a,float[] b,float[] best) {
            for(int i=0;i<axesSource.length;i+=2) {
                int next=(i+2)%axesSource.length;
                float ex=axesSource[next]-axesSource[i],ey=axesSource[next+1]-axesSource[i+1];
                float length=(float)Math.sqrt(ex*ex+ey*ey);
                if(length<.0001f)continue;
                float nx=-ey/length,ny=ex/length;
                float minA=Float.POSITIVE_INFINITY,maxA=Float.NEGATIVE_INFINITY;
                float minB=Float.POSITIVE_INFINITY,maxB=Float.NEGATIVE_INFINITY;
                for(int k=0;k<a.length;k+=2){float v=a[k]*nx+a[k+1]*ny;minA=Math.min(minA,v);maxA=Math.max(maxA,v);}
                for(int k=0;k<b.length;k+=2){float v=b[k]*nx+b[k+1]*ny;minB=Math.min(minB,v);maxB=Math.max(maxB,v);}
                float overlap=Math.min(maxA,maxB)-Math.max(minA,minB);
                if(overlap<=0f)return false;
                if(overlap<best[2]){best[0]=nx;best[1]=ny;best[2]=overlap;}
            }
            return true;
        }

        private float[] satCollision(Body a,Body b) {
            float[][] aParts=worldCollisionParts(a),bParts=worldCollisionParts(b);
            float[] bestManifold=null;
            float dx=b.x-a.x,dy=b.y-a.y;
            for(float[] pa:aParts)for(float[] pb:bParts) {
                float[] candidate={0f,0f,Float.POSITIVE_INFINITY};
                if(!projectAxes(pa,pa,pb,candidate)||!projectAxes(pb,pa,pb,candidate)||!Float.isFinite(candidate[2]))continue;
                if(dx*candidate[0]+dy*candidate[1]<0f){candidate[0]=-candidate[0];candidate[1]=-candidate[1];}
                if(bestManifold==null||candidate[2]<bestManifold[2])bestManifold=candidate;
            }
            return bestManifold;
        }

        private float rotatedExtentX(Body b) {
            double r=Math.toRadians(b.rotation);
            return Math.abs((float)Math.cos(r))*b.halfW+Math.abs((float)Math.sin(r))*b.halfH;
        }
        private float rotatedExtentY(Body b) {
            double r=Math.toRadians(b.rotation);
            return Math.abs((float)Math.sin(r))*b.halfW+Math.abs((float)Math.cos(r))*b.halfH;
        }

        void setLayerBitmap(String id,Bitmap bitmap) {
            if(bitmap==null||bitmap.isRecycled())return;
            for(Body b:bodies)if(id.equals(b.targetLayerId)){
                b.bitmap=bitmap;
                if(b.hitboxType==0&&b.shapePath==null){
                    applyHitboxGeometry(b);
                    liveSession=null;
                    if(selected>=0&&selected<bodies.size()&&bodies.get(selected)==b&&status!=null){
                        status.setText(b.alphaSilhouette
                                ?"Alpha silhouette · "+b.alphaPieceCount+" convex pieces · "+b.targetLayerName
                                :"Opaque/unsupported alpha · rectangular fallback · "+b.targetLayerName);
                        syncLayerSettings();
                    }
                }
                invalidate();
                break;
            }
        }

        List<String> targetLayerIds() {
            List<String> ids=new ArrayList<>();
            for(Body b:bodies)if(b.simulationSelected&&b.physicsEnabled&&b.targetLayerId!=null&&!ids.contains(b.targetLayerId))ids.add(b.targetLayerId);
            return ids;
        }
        /** Snapshot all colliders; only targetLayerIds() are written to the project. */
        List<Body> copyBodiesForBake() {
            List<Body> out=new ArrayList<>();
            for(Body b:bodies)if(b.physicsEnabled)out.add(b.copy());
            return out;
        }
        int simulationBodyCount() {
            int count=0;
            for(Body body:bodies)if(body.physicsEnabled)count++;
            return count;
        }

        void reset() {
            for(Body b:bodies){b.x=b.sx;b.y=b.sy;b.vx=0;b.vy=0;b.angularVelocity=0;b.collided=false;b.animatorTime=0;b.sleeping=(b.mode==2);b.kinematicReleased=false;}
            time=0;acc=0;last=0;lastSensorEvent="";sensorPairs.clear();liveSession=null;invalidate();
        }

        void fitComposition() {
            float availableW=Math.max(1,getWidth()-dp(24)),availableH=Math.max(1,getHeight()-dp(24));
            fitScale=Math.min(availableW/compW,availableH/compH);
            fitWidth=compW*fitScale;fitHeight=compH*fitScale;
            fitLeft=(getWidth()-fitWidth)*.5f;fitTop=(getHeight()-fitHeight)*.5f;
        }

        void previewAtFrame(int frame) {
            reset();running=false;
            SimulationSession session=createSimulationSession(bodies,copyConstraints(),copySensorZones(),copySensorPairs(),linkEnabled,linkDistance);
            for(int i=0;i<frame;i++)session.step(1f/fps,Math.round(i*1000.0/fps));
            time=frame/(double)fps;invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);fitComposition();
            p.setStyle(Paint.Style.FILL);p.setColor(0xff080c12);canvas.drawRect(0,0,getWidth(),getHeight(),p);
            RectF compRect=compositionRect;
            compRect.set(fitLeft,fitTop,fitLeft+fitWidth,fitTop+fitHeight);
            // Matter Motion renders the stage itself; this canvas never calls into
            // Keyflaw's EGL renderer or temporarily edits host transform/keyframe state.
            p.setColor(0xff05070b);canvas.drawRect(compRect,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor(0xff66778c);canvas.drawRoundRect(compRect,dp(8),dp(8),p);p.setStyle(Paint.Style.FILL);
            float groundY=fitTop+compH*fitScale;
            p.setColor(0xffd29e88);p.setStrokeWidth(dp(2));canvas.drawLine(fitLeft,groundY,fitLeft+fitWidth,groundY,p);
            if(running) {
                long now=System.nanoTime();if(last!=0)acc+=Math.min(.05,(now-last)/1e9);last=now;int steps=0;
                while(acc>=1.0/fps&&steps++<8){stepLive(1f/fps,Math.round(time*1000.0));time+=1.0/fps;acc-=1.0/fps;}
                postInvalidateOnAnimation();
            } else last=0;
            if(!lastSensorEvent.isEmpty()&&status!=null){status.setText("Sensor event · "+lastSensorEvent);lastSensorEvent="";}

            canvas.save();
            if(!showOutsideComp)canvas.clipRect(compRect);
            long previewTimeMs=Math.round(time*1000.0);
            for(MatterMotionEngine.SensorZone zone:sensorZones){
                RectF zoneRect=scratchRect;
                zoneRect.set(fitLeft+(zone.x-zone.width*.5f)*fitScale,fitTop+(zone.y-zone.height*.5f)*fitScale,
                        fitLeft+(zone.x+zone.width*.5f)*fitScale,fitTop+(zone.y+zone.height*.5f)*fitScale);
                p.setColor(0x2a9d80d0);p.setStyle(Paint.Style.FILL);canvas.drawRect(zoneRect,p);
                p.setColor(0xffbd91d8);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1.5f));
                p.setPathEffect(new android.graphics.DashPathEffect(new float[]{dp(6),dp(4)},0));canvas.drawRect(zoneRect,p);
                p.setPathEffect(null);p.setStyle(Paint.Style.FILL);
            }
            for(int i=0;i<bodies.size();i++) {
                Body b=bodies.get(i);
                if(!layerActiveAt(b,previewTimeMs)||b.hidden)continue;
                float cx=fitLeft+b.x*fitScale,cy=fitTop+b.y*fitScale;
                float hw=b.halfW*fitScale,hh=b.halfH*fitScale;
                RectF rect=scratchRect;
                rect.set(cx-hw,cy-hh,cx+hw,cy+hh);
                canvas.save();canvas.rotate(b.rotation,cx,cy);canvas.scale(b.flipX?-1f:1f,b.flipY?-1f:1f,cx,cy);
                boolean drewSource=false;
                if(b.bitmap!=null&&!b.bitmap.isRecycled()) {
                    p.setAlpha(255);p.setStyle(Paint.Style.FILL);p.setColor(0xffffffff);
                    canvas.drawBitmap(b.bitmap,null,rect,p);drewSource=true;
                } else if(b.shapePath!=null) {
                    Path nativePath=scratchPath;
                    nativePath.set(b.shapePath);
                    RectF pathBounds=scratchBounds;nativePath.computeBounds(pathBounds,true);
                    if(pathBounds.width()>0&&pathBounds.height()>0) {
                        Matrix map=scratchMatrix;map.reset();
                        map.setRectToRect(pathBounds,rect,Matrix.ScaleToFit.FILL);
                        nativePath.transform(map);
                        p.setStyle(Paint.Style.FILL);p.setColor(b.fillColor);p.setAlpha(255);
                        canvas.drawPath(nativePath,p);drewSource=true;
                    }
                } else if(b.displayText!=null&&!b.displayText.isEmpty()) {
                    p.setStyle(Paint.Style.FILL);p.setColor(b.fillColor);p.setTextAlign(Paint.Align.CENTER);
                    p.setTextSize(Math.max(dp(11),Math.min(dp(28),b.halfH*fitScale*1.05f)));
                    String text=b.displayText.replace('\n',' ').trim();
                    if(text.length()>30)text=text.substring(0,29)+"…";
                    Paint.FontMetrics fm=p.getFontMetrics();
                    canvas.drawText(text,cx,cy-(fm.ascent+fm.descent)*.5f,p);drewSource=true;
                } else if(b.solidLayer) {
                    // Only an actual Keyflaw SOLID layer may use a filled rectangle.
                    p.setStyle(Paint.Style.FILL);p.setColor(b.fillColor);
                    canvas.drawRect(rect,p);drewSource=true;
                }

                if(!drewSource) {
                    // Unsupported media is never represented by a fake filled box.
                    // Keep a neutral dashed collider outline so the source layer is
                    // still selectable and its physics bounds remain visible.
                    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1.5f));
                    p.setColor(b.sensor?0xffbd91d8:0xff9cabbc);
                    p.setPathEffect(new android.graphics.DashPathEffect(new float[]{dp(5),dp(4)},0));
                    canvas.drawRect(rect,p);p.setPathEffect(null);
                    p.setStyle(Paint.Style.FILL);p.setTextSize(dp(9));p.setTextAlign(Paint.Align.CENTER);
                    p.setColor(0xffdfe6ee);
                    String title=b.targetLayerName==null?"Layer":b.targetLayerName;
                    if(title.length()>18)title=title.substring(0,17)+"…";
                    canvas.drawText(title,cx,Math.max(fitTop+dp(10),cy),p);
                }
                if(showMarkers&&b.collided) {
                    p.setStyle(Paint.Style.STROKE);p.setPathEffect(null);p.setStrokeWidth(dp(2));p.setColor(0xffffcc72);
                    canvas.drawRoundRect(rect,dp(5),dp(5),p);p.setStyle(Paint.Style.FILL);
                }
                if(showHitboxes&&b.localConvexParts!=null) {
                    p.setStyle(Paint.Style.STROKE);p.setPathEffect(null);
                    p.setStrokeWidth(dp(1.25f));p.setColor(0xff79d9b2);
                    for(float[] part:b.localConvexParts) {
                        if(part==null||part.length<6)continue;
                        Path hitbox=scratchPath;hitbox.reset();
                        for(int vertex=0;vertex<part.length;vertex+=2){
                            float hx=cx+part[vertex]*fitScale;
                            float hy=cy+part[vertex+1]*fitScale;
                            if(vertex==0)hitbox.moveTo(hx,hy);else hitbox.lineTo(hx,hy);
                        }
                        hitbox.close();canvas.drawPath(hitbox,p);
                    }
                    p.setStyle(Paint.Style.FILL);
                }
                if(i==selected) {
                    p.setStyle(Paint.Style.STROKE);p.setPathEffect(null);p.setStrokeWidth(dp(2));p.setColor(0xffffd8c5);
                    canvas.drawRoundRect(rect,dp(4),dp(4),p);p.setStyle(Paint.Style.FILL);
                }
                canvas.restore();
            }
            if(linkEnabled&&bodies.size()>1) {
                Body a=bodies.get(0),b=bodies.get(1);
                if(layerActiveAt(a,previewTimeMs)&&layerActiveAt(b,previewTimeMs)) {
                    p.setColor(0xff79d9b2);p.setStrokeWidth(dp(2));
                    canvas.drawLine(fitLeft+a.x*fitScale,fitTop+a.y*fitScale,fitLeft+b.x*fitScale,fitTop+b.y*fitScale,p);
                }
            }
            for(MatterMotionEngine.Constraint joint:constraints) {
                Body a=findBody(joint.bodyA),b=findBody(joint.bodyB);
                if(a==null||b==null)continue;
                int color=joint.type==MatterMotionEngine.ConstraintType.SPRING?0xffd6a38d:
                        joint.type==MatterMotionEngine.ConstraintType.ROPE?0xffa7c6df:
                        joint.type==MatterMotionEngine.ConstraintType.PIN?0xffc3a6e8:0xff79d9b2;
                p.setColor(color);p.setStrokeWidth(dp(2));p.setStyle(Paint.Style.STROKE);
                canvas.drawLine(fitLeft+a.x*fitScale,fitTop+a.y*fitScale,fitLeft+b.x*fitScale,fitTop+b.y*fitScale,p);
                p.setStyle(Paint.Style.FILL);
            }
            canvas.restore();
            p.setColor(0xffced7e2);p.setTextSize(dp(10));p.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(compW+" × "+compH+" · "+fps+" fps · "+String.format(java.util.Locale.US,"%.2f s",time),dp(10),dp(17),p);
        }

        void applyPreset(String name) {
            if("bouncy".equals(name)){
                gravity=980f;gravityX=0f;gravityScale=1f;windX=0f;windY=0f;
                bounce=.95f;friction=.10f;staticFriction=.20f;airFriction=.005f;timeScale=1f;sleepThreshold=.65f;
            } else if("ice".equals(name)){
                gravity=980f;gravityX=0f;gravityScale=1f;windX=0f;windY=0f;
                bounce=.05f;friction=0f;staticFriction=.01f;airFriction=.002f;timeScale=1f;sleepThreshold=1.1f;
            } else if("moon".equals(name)){
                gravity=156.8f;gravityX=0f;gravityScale=1f;windX=0f;windY=0f;
                bounce=.40f;friction=.30f;staticFriction=.50f;airFriction=.005f;timeScale=1f;sleepThreshold=.9f;
            } else if("heavy".equals(name)){
                gravity=1450f;gravityX=0f;gravityScale=1.15f;windX=0f;windY=0f;
                bounce=.12f;friction=.82f;staticFriction=.95f;airFriction=.035f;timeScale=.82f;sleepThreshold=.55f;
            } else if("zero-g".equals(name)){
                gravity=0f;gravityX=0f;gravityScale=1f;windX=0f;windY=0f;
                bounce=.72f;friction=.12f;staticFriction=.18f;airFriction=.001f;timeScale=1f;sleepThreshold=1.0f;
            } else {
                gravity=980f;gravityX=0f;gravityScale=1f;windX=0f;windY=0f;
                bounce=.65f;friction=.30f;staticFriction=.50f;airFriction=.01f;timeScale=1f;sleepThreshold=.8f;
            }
            liveSession=null;invalidate();syncWorldSettings();
            if(status!=null)status.setText("World preset: "+name);
        }
        void toggleSelectedSensor(){if(selected>=0&&selected<bodies.size()){Body body=bodies.get(selected);body.sensor=!body.sensor;persistLayerPhysics(body);invalidate();}}
        void toggleCollisionMarkers(){showMarkers=!showMarkers;invalidate();}
        void toggleHitboxOverlay(){showHitboxes=!showHitboxes;invalidate();}
        void toggleLink(){linkEnabled=!linkEnabled;liveSession=null;if(linkEnabled&&bodies.size()>1){Body a=bodies.get(0),b=bodies.get(1);float dx=b.x-a.x,dy=b.y-a.y;linkDistance=(float)Math.sqrt(dx*dx+dy*dy);}invalidate();}
        String selectedSummary(){if(selected<0)return "Select a project layer";Body b=bodies.get(selected);String[] hit={"Exact shape","Rectangle","Ellipse","Circle","Convex hull"};return "Selected: "+b.targetLayerName+(b.sensor?" · sensor":"")+" · hitbox: "+hit[Math.max(0,Math.min(4,b.hitboxType))];}
        void toggleAnimator(int bit){if(selected>=0&&selected<bodies.size()){Body b=bodies.get(selected);b.animatorMask^=bit;persistLayerPhysics(b);invalidate();}}
        String animatorSummary(){if(selected<0)return "Select a layer first";int m=bodies.get(selected).animatorMask;StringBuilder out=new StringBuilder("Animator stack: ");if(m==0)return out.append("none").toString();if((m&1)!=0)out.append("Float ");if((m&2)!=0)out.append("Wiggle ");if((m&4)!=0)out.append("Orbit ");return out.toString().trim();}

        private boolean layerActiveAt(Body body,long atMs) {
            if(atMs<Math.max(0L,body.inPointMs))return false;
            return body.outPointMs<=0L||atMs<=body.outPointMs;
        }

        private Body findBody(String id){
            if(id==null)return null;
            for(Body body:bodies)if(id.equals(body.targetLayerId))return body;
            return null;
        }

        private float collisionArea(Body body) {
            double area=0d;
            if(body.localConvexParts!=null&&body.localConvexParts.length>0) {
                for(float[] part:body.localConvexParts)
                    if(part!=null&&part.length>=6)area+=Math.abs(polygonArea(part));
            }
            if(area<1d)area=body.localPolygon==null
                    ?body.halfW*body.halfH*4f:Math.abs(polygonArea(body.localPolygon));
            return (float)Math.max(1d,area);
        }

        private float[] localCenterOfMass(Body body){
            return MatterMotionEngine.compoundCentroid(body.localPolygon,body.localConvexParts);
        }

        private float[] rotateLocal(float x,float y,float radians){
            float c=(float)Math.cos(radians),sn=(float)Math.sin(radians);
            return new float[]{x*c-y*sn,x*sn+y*c};
        }

        private float[] shiftPolygon(float[] polygon,float cx,float cy){
            if(polygon==null)return null;
            float[] shifted=polygon.clone();
            for(int i=0;i<shifted.length;i+=2){shifted[i]-=cx;shifted[i+1]-=cy;}
            return shifted;
        }

        private float[][] shiftParts(float[][] parts,float cx,float cy){
            if(parts==null)return null;
            float[][] shifted=new float[parts.length][];
            for(int i=0;i<parts.length;i++)shifted[i]=shiftPolygon(parts[i],cx,cy);
            return shifted;
        }

        /**
         * The artwork stays centred on its visual bounds; the solver rotates around
         * the filled shape's area centroid. This prevents asymmetric silhouettes
         * from balancing on an arbitrary bounding-box centre.
         */
        private void syncEngineGeometry(Body source,MatterMotionEngine.Body target){
            float[] centroid=localCenterOfMass(source);
            float[] rotated=rotateLocal(centroid[0],centroid[1],target.angle);
            target.x=source.x+rotated[0];target.y=source.y+rotated[1];
            target.halfWidth=source.halfW;target.halfHeight=source.halfH;
            target.flipX=source.flipX;target.flipY=source.flipY;
            target.setPolygon(shiftPolygon(source.localPolygon,centroid[0],centroid[1]),
                    shiftParts(source.localConvexParts,centroid[0],centroid[1]));
        }

        private MatterMotionEngine.Body engineBody(Body b){
            String id=b.targetLayerId==null?"layer-"+System.identityHashCode(b):b.targetLayerId;
            MatterMotionEngine.Body e=new MatterMotionEngine.Body(id,b.x,b.y,b.halfW,b.halfH);
            e.angle=(float)Math.toRadians(b.rotation);
            syncEngineGeometry(b,e);
            e.vx=b.vx;e.vy=b.vy;e.angularVelocity=b.angularVelocity;
            e.mode=MatterMotionEngine.effectiveLayerMode(b.simulationSelected,b.mode);
            e.newtonType=b.simulationSelected?b.newtonType:(b.mode==4?-1:MatterMotionEngine.NEWTON_STATIC);
            e.group=b.group;e.sensor=b.sensor;e.enabled=b.physicsEnabled;
            e.sleeping=b.simulationSelected&&b.sleeping;e.gravityScale=gravityScale*b.gravityScale;
            e.dormantStaticBeforeCollision=b.newtonType==MatterMotionEngine.NEWTON_DORMANT
                    ||b.newtonType==MatterMotionEngine.NEWTON_TRIGGERMATIC;
            e.angularDamping=b.angularDamping;e.fixedRotation=b.fixedRotation;
            e.aematicTension=b.aematicTension;e.aematicDamping=b.aematicDamping;
            e.triggerSensorId=b.triggerSensorId;e.triggerLoopType=b.triggerLoopType;e.exportContacts=b.exportContacts;
            e.teleportable=b.teleportable;e.dormantAwake=b.dormantAwake;e.triggerActive=b.triggerActive;
            e.magnetismType=b.magnetismType;e.magnetismIntensity=b.magnetismIntensity;e.magnetismDistance=b.magnetismDistance;e.acceptsMagnetism=b.acceptsMagnetism;
            e.waterlike=b.waterlike;e.waterDensity=b.waterDensity;e.waterDrag=b.waterDrag;e.waterLift=b.waterLift;
            e.grenadeEnabled=b.grenadeEnabled;e.grenadeFuseSeconds=b.grenadeFuseSeconds;e.grenadeRadius=b.grenadeRadius;
            e.grenadeIntensity=b.grenadeIntensity;e.grenadeRays=b.grenadeRays;
            e.collisionCategory=b.newtonCollisionCategory;e.collisionMask=b.newtonCollideWithMask;
            e.animatorMask=b.animatorMask;e.animatorTime=b.animatorTime;e.animatorAmplitude=b.animatorAmplitude;e.animatorFrequency=b.animatorFrequency;
            e.restitution=b.bounciness;e.friction=b.frictionFactor;e.staticFriction=b.frictionFactor;e.airFriction=b.airResistance;
            float shapeArea=collisionArea(b);
            e.mass=Math.max(.05f,(shapeArea/10000f)*Math.max(.1f,b.weight));
            return e;
        }

        List<MatterMotionEngine.Constraint> copyConstraints(){return new ArrayList<>(constraints);}
        List<MatterMotionEngine.SensorZone> copySensorZones(){return new ArrayList<>(sensorZones);}

        private final class SimulationSession {
            final List<Body> sourceBodies;
            final MatterMotionEngine.World engine;
            final Map<String,MatterMotionEngine.Body> engineBodies=new HashMap<>();
            final Map<Body,String> ids=new IdentityHashMap<>();
            final Set<String> sensorMemory;
            SimulationSession(List<Body> state,float width,float height,List<MatterMotionEngine.Constraint> joints,
                              List<MatterMotionEngine.SensorZone> zones,Set<String> sensorSeed,
                              boolean linked,float linkedDistance) {
                sourceBodies=state;
                sensorMemory=sensorSeed==null?new HashSet<>():sensorSeed;
                engine=new MatterMotionEngine.World(width,height).settings(
                        gravityX+windX,gravity+windY,timeScale,bounce,friction,staticFriction,airFriction)
                        .sleepThreshold(sleepThreshold)
                        .solverIterations(solverIterations)
                        .solverControls(solverSubsteps,timeDivider,collisionTolerance)
                        .bounds(wallLeft,wallTop,wallRight,wallBottom)
                        .teleportationPortals(teleportWalls);
                for(Body body:state){
                    MatterMotionEngine.Body nativeBody=engineBody(body);
                    String id=nativeBody.id;
                    ids.put(body,id);engineBodies.put(id,nativeBody);engine.addBody(nativeBody);
                }
                if(joints!=null)for(MatterMotionEngine.Constraint joint:joints)engine.addConstraint(joint);
                if(zones!=null)for(MatterMotionEngine.SensorZone zone:zones)engine.addSensorZone(zone);
                if(sensorSeed!=null)engine.seedSensorPairs(sensorSeed);
                if(linked&&state.size()>1){
                    Body first=state.get(0),second=state.get(1);
                    MatterMotionEngine.Body a=engineBodies.get(ids.get(first)),b=engineBodies.get(ids.get(second));
                    if(a!=null&&b!=null)engine.addConstraint(MatterMotionEngine.Constraint.between(
                            "legacy-link",a,b,MatterMotionEngine.ConstraintType.DISTANCE));
                }
            }
            private float[] sampleNativeMotion(Body source,long timeMs) {
                return new float[]{
                        MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"S0kCW1EOq",timeMs,source.nativeX),
                        MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"uRBL19FxQ",timeMs,source.nativeY),
                        MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"SZCC6Zxc",timeMs,source.rotation),
                        MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"MT6KOG0",timeMs,source.nativeScaleX*100f)/100f,
                        MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"rdC00KvZj",timeMs,source.nativeScaleY*100f)/100f,
                        MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"iGD7XdLA2",timeMs,source.nativeAnchorX*100f)/100f,
                        MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"dZoFh",timeMs,source.nativeAnchorY*100f)/100f
                };
            }

            private float shortestAngleDelta(float fromDegrees,float toDegrees) {
                float delta=(toDegrees-fromDegrees)%360f;
                if(delta>180f)delta-=360f;
                if(delta< -180f)delta+=360f;
                return delta;
            }

            private void applyNativeMotionTarget(Body source,MatterMotionEngine.Body target,
                    float[] sample,float offsetX,float offsetY,float offsetRotation) {
                float nextRotation=sample[2]+offsetRotation;
                applyKinematicScale(source,target,sample[3],sample[4]);
                source.nativeAnchorX=sample[5];source.nativeAnchorY=sample[6];
                updateNativeAnchorOffset(source,nextRotation);
                float[] centroid=localCenterOfMass(source);
                float[] offset=rotateLocal(centroid[0],centroid[1],(float)Math.toRadians(nextRotation));
                target.aematicTargetX=compW*.5f+sample[0]+offsetX+source.nativeOffsetX+offset[0];
                target.aematicTargetY=compH*.5f+sample[1]+offsetY+source.nativeOffsetY+offset[1];
                target.aematicTargetAngle=(float)Math.toRadians(nextRotation);
                target.hasAematicTarget=true;target.sleeping=false;target.mode=0;
            }

            void step(float dt,long atMs){
                engine.settings(gravityX+windX,gravity+windY,timeScale,bounce,friction,staticFriction,airFriction)
                        .sleepThreshold(sleepThreshold)
                        .solverIterations(solverIterations)
                        .solverControls(solverSubsteps,timeDivider,collisionTolerance)
                        .bounds(wallLeft,wallTop,wallRight,wallBottom)
                        .teleportationPortals(teleportWalls);
                Set<Body> releaseAfterStep=Collections.newSetFromMap(new IdentityHashMap<Body,Boolean>());
                float integrationSeconds=Math.max(.0001f,dt*timeScale);
                for(Body source:sourceBodies){
                    MatterMotionEngine.Body target=engineBodies.get(ids.get(source));
                    if(target==null)continue;
                    target.enabled=source.physicsEnabled&&layerActiveAt(source,atMs);
                    target.mode=MatterMotionEngine.effectiveLayerMode(source.simulationSelected,source.mode);
                    target.newtonType=source.simulationSelected?source.newtonType:(source.mode==4?-1:MatterMotionEngine.NEWTON_STATIC);
                    target.sensor=source.sensor;target.group=source.group;
                    target.animatorMask=source.animatorMask;target.animatorAmplitude=source.animatorAmplitude;
                    target.animatorFrequency=source.animatorFrequency;target.animatorTime=source.animatorTime;
                    target.gravityScale=gravityScale*source.gravityScale;target.restitution=source.bounciness;
                    target.friction=source.frictionFactor;target.staticFriction=source.frictionFactor;
                    target.airFriction=source.airResistance;target.angularDamping=source.angularDamping;
                    target.fixedRotation=source.fixedRotation;target.aematicTension=source.aematicTension;target.aematicDamping=source.aematicDamping;
                    target.triggerSensorId=source.triggerSensorId;target.triggerLoopType=source.triggerLoopType;
                    target.exportContacts=source.exportContacts;target.teleportable=source.teleportable;
                    target.magnetismType=source.magnetismType;target.magnetismIntensity=source.magnetismIntensity;
                    target.magnetismDistance=source.magnetismDistance;target.acceptsMagnetism=source.acceptsMagnetism;
                    target.waterlike=source.waterlike;target.waterDensity=source.waterDensity;
                    target.waterDrag=source.waterDrag;target.waterLift=source.waterLift;
                    target.grenadeEnabled=source.grenadeEnabled;target.grenadeFuseSeconds=source.grenadeFuseSeconds;
                    target.grenadeRadius=source.grenadeRadius;target.grenadeIntensity=source.grenadeIntensity;target.grenadeRays=source.grenadeRays;
                    target.collisionCategory=source.newtonCollisionCategory;target.collisionMask=source.newtonCollideWithMask;
                    target.dormantAwake=source.dormantAwake;target.triggerActive=source.triggerActive;
                    target.dormantStaticBeforeCollision=source.newtonType==MatterMotionEngine.NEWTON_DORMANT
                            ||source.newtonType==MatterMotionEngine.NEWTON_TRIGGERMATIC;
                    target.flipX=source.flipX;target.flipY=source.flipY;
                    float shapeArea=collisionArea(source);
                    target.mass=Math.max(.05f,(shapeArea/10000f)*Math.max(.1f,source.weight));

                    boolean sourceKinematic=source.newtonType==MatterMotionEngine.NEWTON_KINEMATIC
                            ||(source.newtonType<0&&source.mode==3);
                    if(source.simulationSelected&&sourceKinematic&&!source.kinematicReleased) {
                        // Kinematic layers follow their authored Keyflaw transform track
                        // exactly for one composition step. Their inverse mass is zero,
                        // so moving shapes push dynamic bodies without being displaced.
                        long nextTime=Math.round(atMs+dt*1000.0);
                        long endTime=source.outPointMs>0L?source.outPointMs
                                :Math.max(source.inPointMs,Math.round(MatterMotionBridge.compositionDurationSeconds()*1000.0));
                        long sampleTime=endTime>0L?Math.min(nextTime,endTime):nextTime;
                        float nextNativeX=MatterMotionBridge.sampleAnimatedTransform(
                                source.targetLayerId,"S0kCW1EOq",sampleTime,source.nativeX);
                        float nextNativeY=MatterMotionBridge.sampleAnimatedTransform(
                                source.targetLayerId,"uRBL19FxQ",sampleTime,source.nativeY);
                        float nextRotation=MatterMotionBridge.sampleAnimatedTransform(
                                source.targetLayerId,"SZCC6Zxc",sampleTime,source.rotation);
                        float nextScaleX=MatterMotionBridge.sampleAnimatedTransform(
                                source.targetLayerId,"MT6KOG0",sampleTime,source.nativeScaleX*100f)/100f;
                        float nextScaleY=MatterMotionBridge.sampleAnimatedTransform(
                                source.targetLayerId,"rdC00KvZj",sampleTime,source.nativeScaleY*100f)/100f;
                        applyKinematicScale(source,target,nextScaleX,nextScaleY);
                        float nextAnchorX=MatterMotionBridge.sampleAnimatedTransform(
                                source.targetLayerId,"iGD7XdLA2",sampleTime,source.nativeAnchorX*100f)/100f;
                        float nextAnchorY=MatterMotionBridge.sampleAnimatedTransform(
                                source.targetLayerId,"dZoFh",sampleTime,source.nativeAnchorY*100f)/100f;
                        source.nativeAnchorX=nextAnchorX;source.nativeAnchorY=nextAnchorY;
                        updateNativeAnchorOffset(source,nextRotation);
                        float[] nextCentroid=localCenterOfMass(source);
                        float[] nextCentroidOffset=rotateLocal(nextCentroid[0],nextCentroid[1],(float)Math.toRadians(nextRotation));
                        float destinationX=compW*.5f+nextNativeX+source.nativeOffsetX+nextCentroidOffset[0];
                        float destinationY=compH*.5f+nextNativeY+source.nativeOffsetY+nextCentroidOffset[1];
                        target.mode=3;target.sleeping=false;
                        target.vx=(destinationX-target.x)/integrationSeconds;
                        target.vy=(destinationY-target.y)/integrationSeconds;
                        target.angularVelocity=(float)Math.toRadians(nextRotation-source.rotation)/integrationSeconds;
                        if(endTime>0L&&nextTime>=endTime)releaseAfterStep.add(source);
                    } else if(source.simulationSelected&&source.newtonType==MatterMotionEngine.NEWTON_AEMATIC) {
                        long nextTime=Math.round(atMs+dt*1000.0);
                        long sampleTime=source.outPointMs>0L?Math.min(nextTime,source.outPointMs):nextTime;
                        float nextX=MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"S0kCW1EOq",sampleTime,source.nativeX);
                        float nextY=MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"uRBL19FxQ",sampleTime,source.nativeY);
                        float nextRotation=MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"SZCC6Zxc",sampleTime,source.rotation);
                        float nextScaleX=MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"MT6KOG0",sampleTime,source.nativeScaleX*100f)/100f;
                        float nextScaleY=MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"rdC00KvZj",sampleTime,source.nativeScaleY*100f)/100f;
                        applyKinematicScale(source,target,nextScaleX,nextScaleY);
                        source.nativeAnchorX=MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"iGD7XdLA2",sampleTime,source.nativeAnchorX*100f)/100f;
                        source.nativeAnchorY=MatterMotionBridge.sampleAnimatedTransform(source.targetLayerId,"dZoFh",sampleTime,source.nativeAnchorY*100f)/100f;
                        updateNativeAnchorOffset(source,nextRotation);
                        float[] centroid=localCenterOfMass(source);
                        float[] offset=rotateLocal(centroid[0],centroid[1],(float)Math.toRadians(nextRotation));
                        target.aematicTargetX=compW*.5f+nextX+source.nativeOffsetX+offset[0];
                        target.aematicTargetY=compH*.5f+nextY+source.nativeOffsetY+offset[1];
                        target.aematicTargetAngle=(float)Math.toRadians(nextRotation);
                        target.hasAematicTarget=true;target.sleeping=false;target.mode=0;
                        target.newtonType=MatterMotionEngine.NEWTON_AEMATIC;
                    } else if(source.simulationSelected&&source.newtonType==MatterMotionEngine.NEWTON_TRIGGERMATIC
                            &&source.triggerActive) {
                        long startTime=Math.max(0L,source.inPointMs);
                        long endTime=source.outPointMs>startTime?source.outPointMs
                                :Math.max(startTime+1L,Math.round(MatterMotionBridge.compositionDurationSeconds()*1000.0));
                        long frameMs=Math.max(1L,Math.round(1000.0/Math.max(1,MatterMotionBridge.compositionFps())));
                        long duration=Math.max(frameMs,endTime-startTime);
                        if(source.triggerStartedAtMs<0L) {
                            source.triggerStartedAtMs=atMs;
                            if(source.triggerActivationCount<1)source.triggerActivationCount=1;
                        }
                        long elapsed=Math.max(0L,Math.round(atMs+dt*1000.0)-source.triggerStartedAtMs);
                        int loop=Math.max(0,Math.min(3,source.triggerLoopType));
                        boolean reverse=loop==1&&(source.triggerActivationCount%2==0);
                        long boundedElapsed=Math.min(elapsed,duration);
                        long sampleTime=reverse?endTime-boundedElapsed:startTime+boundedElapsed;
                        float[] startSample=sampleNativeMotion(source,startTime);
                        float[] endSample=sampleNativeMotion(source,endTime);
                        float[] sample=sampleNativeMotion(source,sampleTime);
                        float offsetX=source.triggerOffsetX,offsetY=source.triggerOffsetY;
                        float offsetRotation=source.triggerOffsetRotation;

                        if(loop==2) {
                            offsetX+=sample[0]-startSample[0];
                            offsetY+=sample[1]-startSample[1];
                            offsetRotation+=shortestAngleDelta(startSample[2],sample[2]);
                        } else if(loop==3&&elapsed>duration) {
                            float[] previousSample=sampleNativeMotion(source,Math.max(startTime,endTime-frameMs));
                            float extraFrames=(elapsed-duration)/(float)frameMs;
                            sample[0]=endSample[0]+(endSample[0]-previousSample[0])*extraFrames;
                            sample[1]=endSample[1]+(endSample[1]-previousSample[1])*extraFrames;
                            sample[2]=endSample[2]+shortestAngleDelta(previousSample[2],endSample[2])*extraFrames;
                            sample[3]=endSample[3];sample[4]=endSample[4];
                            sample[5]=endSample[5];sample[6]=endSample[6];
                        }

                        applyNativeMotionTarget(source,target,sample,offsetX,offsetY,offsetRotation);
                        target.newtonType=MatterMotionEngine.NEWTON_TRIGGERMATIC;
                        target.triggerActive=true;
                        if(elapsed>=duration&&loop!=3) {
                            if(loop==0) {
                                applyNativeMotionTarget(source,target,startSample,0f,0f,0f);
                            } else if(loop==2) {
                                source.triggerOffsetX+=endSample[0]-startSample[0];
                                source.triggerOffsetY+=endSample[1]-startSample[1];
                                source.triggerOffsetRotation+=shortestAngleDelta(startSample[2],endSample[2]);
                            }
                            // Cycle returns to the initial transform; Pingpong and
                            // Offset stop at their resulting end states.
                            target.x=target.aematicTargetX;target.y=target.aematicTargetY;
                            target.angle=target.aematicTargetAngle;
                            target.vx=0f;target.vy=0f;target.angularVelocity=0f;
                            target.triggerActive=false;target.hasAematicTarget=false;
                            source.triggerActive=false;
                        }
                    } else {
                        target.mode=MatterMotionEngine.effectiveLayerMode(source.simulationSelected,
                                source.mode==3?0:source.mode);
                        if(source.kinematicReleased&&source.newtonType==MatterMotionEngine.NEWTON_KINEMATIC)
                            target.newtonType=MatterMotionEngine.NEWTON_DYNAMIC;
                        target.hasAematicTarget=false;
                        target.sleeping=source.simulationSelected
                                ?(source.kinematicReleased?false:source.sleeping):false;
                        target.vx=source.simulationSelected?source.vx:0f;
                        target.vy=source.simulationSelected?source.vy:0f;
                        target.angularVelocity=source.simulationSelected?source.angularVelocity:0f;
                        target.angle=(float)Math.toRadians(source.rotation);
                    }
                }
                engine.stepFrame(dt);
                for(Body source:sourceBodies){
                    MatterMotionEngine.Body target=engineBodies.get(ids.get(source));
                    if(target==null)continue;
                    float[] centroid=localCenterOfMass(source);
                    float[] centroidOffset=rotateLocal(centroid[0],centroid[1],target.angle);
                    source.x=target.x-centroidOffset[0];source.y=target.y-centroidOffset[1];
                    source.vx=target.vx;source.vy=target.vy;
                    source.angularVelocity=target.angularVelocity;source.rotation=(float)Math.toDegrees(target.angle);
                    source.animatorTime=target.animatorTime;source.collided=target.collided;source.sleeping=target.sleeping;
                    source.dormantAwake=target.dormantAwake;
                    boolean triggerActiveNow=target.triggerActive;
                    if(source.newtonType==MatterMotionEngine.NEWTON_TRIGGERMATIC) {
                        if(triggerActiveNow&&!source.triggerWasActive) {
                            source.triggerActivationCount++;
                            source.triggerStartedAtMs=Math.round(atMs+dt*1000.0);
                            source.triggerWasActive=true;
                        } else if(!triggerActiveNow&&source.triggerWasActive) {
                            source.triggerWasActive=false;
                            source.triggerStartedAtMs=-1L;
                        }
                    }
                    source.triggerActive=triggerActiveNow;
                    if(releaseAfterStep.contains(source)) {
                        source.kinematicReleased=true;
                        target.mode=0;
                        target.sleeping=false;
                    }
                }
                sensorMemory.clear();sensorMemory.addAll(engine.activeSensorPairs());
                if(!engine.sensorEvents().isEmpty())lastSensorEvent=engine.sensorEvents().get(engine.sensorEvents().size()-1).toString();
            }
        }

        private SimulationSession createSimulationSession(List<Body> state,List<MatterMotionEngine.Constraint> joints,
                List<MatterMotionEngine.SensorZone> zones,Set<String> sensorSeed,boolean linked,float linkedDistance){
            return new SimulationSession(state,compW,compH,joints,zones,sensorSeed,linked,linkedDistance);
        }

        private void stepLive(float dt,long atMs){
            if(liveSession==null)liveSession=createSimulationSession(bodies,copyConstraints(),copySensorZones(),copySensorPairs(),linkEnabled,linkDistance);
            liveSession.step(dt,atMs);
            synchronized(sensorPairs){sensorPairs.clear();sensorPairs.addAll(liveSession.sensorMemory);}
        }


        void armConstraint(MatterMotionEngine.ConstraintType type){
            pendingConstraintType=type;pendingConstraintFirst=null;
            status.setText("Joint tool: tap the first layer, then the second layer");
        }

        void completeConstraint(Body a,Body b){
            if(a==null||b==null||a==b||a.targetLayerId==null||b.targetLayerId==null){status.setText("Choose two different project layers for this joint");return;}
            MatterMotionEngine.Constraint joint=MatterMotionEngine.Constraint.between(
                    "mm-"+System.nanoTime(),engineBody(a),engineBody(b),pendingConstraintType);
            constraints.add(joint);liveSession=null;pendingConstraintType=null;pendingConstraintFirst=null;
            status.setText("Created "+joint.type.name().toLowerCase(java.util.Locale.US)+" joint · "+a.targetLayerName+" ↔ "+b.targetLayerName);
            invalidate();
        }

        void removeSelectedConstraints(){
            if(selected<0||selected>=bodies.size())return;
            String id=bodies.get(selected).targetLayerId;
            if(id==null)return;
            for(MatterMotionEngine.Constraint c:constraints)if(c.bodyA.equals(id)||c.bodyB.equals(id))constraints.remove(c);
            liveSession=null;invalidate();
        }
        void clearConstraints(){constraints.clear();liveSession=null;pendingConstraintType=null;pendingConstraintFirst=null;invalidate();}
        Set<String> copySensorPairs(){synchronized(sensorPairs){return new HashSet<>(sensorPairs);}}
        void addSensorZoneForSelected(){
            if(selected<0||selected>=bodies.size()){status.setText("Select a layer to place a sensor zone");return;}
            Body b=bodies.get(selected);
            MatterMotionEngine.SensorZone zone=new MatterMotionEngine.SensorZone("sensor-zone-"+(sensorZoneCounter++),b.x,b.y,
                    Math.max(48f,b.halfW*3.2f),Math.max(48f,b.halfH*3.2f));
            sensorZones.add(zone);liveSession=null;status.setText("Sensor zone created around "+b.targetLayerName);invalidate();
        }
        void clearSensorZones(){sensorZones.clear();sensorPairs.clear();lastSensorEvent="";liveSession=null;invalidate();}

        void cycleSelectedHitbox(){
            if(selected<0||selected>=bodies.size()){status.setText("Select a layer before changing its hitbox");return;}
            setSelectedHitbox((bodies.get(selected).hitboxType+1)%5);
        }
        private void applyHitboxGeometry(Body b) {
            if(b==null)return;
            float width=b.halfW*2f,height=b.halfH*2f;
            b.alphaSilhouette=false;b.alphaPieceCount=0;
            if(b.hitboxType==0) {
                if(b.shapePath!=null) {
                    b.localConvexParts=buildPathCollisionParts(b,b.shapePath,width,height);
                    b.localPolygon=convexHull(flattenCollisionParts(b.localConvexParts));
                } else if(b.bitmap!=null) {
                    b.localConvexParts=buildAlphaCollisionParts(b,b.bitmap,width,height);
                    b.localPolygon=convexHull(flattenCollisionParts(b.localConvexParts));
                } else {
                    b.localPolygon=new float[]{-b.halfW,-b.halfH,b.halfW,-b.halfH,
                            b.halfW,b.halfH,-b.halfW,b.halfH};
                    b.localConvexParts=new float[][]{b.localPolygon};
                }
            } else if(b.hitboxType==1) {
                float paddedWidth=Math.max(2f,width+2f*b.hitboxPadding);
                float paddedHeight=Math.max(2f,height+2f*b.hitboxPadding);
                b.localPolygon=MatterMotionEngine.roundedRectangle(
                        paddedWidth,paddedHeight,b.cornerRounding,6);
                b.localConvexParts=new float[][]{b.localPolygon};
            } else if(b.hitboxType==2||b.hitboxType==3) {
                float rx=Math.max(1f,(b.hitboxType==3?Math.min(b.halfW,b.halfH):b.halfW)+b.hitboxPadding);
                float ry=Math.max(1f,(b.hitboxType==3?Math.min(b.halfW,b.halfH):b.halfH)+b.hitboxPadding);
                int count=Math.max(32,Math.min(128,b.colliderDetail));
                b.localPolygon=new float[count*2];
                for(int i=0;i<count;i++){
                    double a=Math.PI*2d*i/count;
                    b.localPolygon[i*2]=(float)Math.cos(a)*rx;
                    b.localPolygon[i*2+1]=(float)Math.sin(a)*ry;
                }
                b.localConvexParts=new float[][]{b.localPolygon};
            } else {
                float[][] sourceParts;
                if(b.shapePath!=null)sourceParts=buildPathCollisionParts(b,b.shapePath,width,height);
                else if(b.bitmap!=null)sourceParts=buildAlphaCollisionParts(b,b.bitmap,width,height);
                else sourceParts=new float[][]{new float[]{-b.halfW,-b.halfH,b.halfW,-b.halfH,
                        b.halfW,b.halfH,-b.halfW,b.halfH}};
                b.localPolygon=radialPadConvexPolygon(convexHull(flattenCollisionParts(sourceParts)),b.hitboxPadding);
                b.localConvexParts=new float[][]{b.localPolygon};
            }
            if(b.localPolygon==null||b.localPolygon.length<6)
                b.localPolygon=new float[]{-b.halfW,-b.halfH,b.halfW,-b.halfH,
                        b.halfW,b.halfH,-b.halfW,b.halfH};
            if(b.localConvexParts==null||b.localConvexParts.length==0)
                b.localConvexParts=new float[][]{b.localPolygon};
        }

        private void rebuildSelectedHitbox(){
            if(selected<0||selected>=bodies.size())return;
            Body b=bodies.get(selected);applyHitboxGeometry(b);
            liveSession=null;invalidate();
            if(selectionChanged!=null)post(selectionChanged);
        }
        void setSelectedAnimatorAmplitude(float value){if(selected>=0&&selected<bodies.size()){Body b=bodies.get(selected);b.animatorAmplitude=Math.max(0f,Math.min(2f,value));persistLayerPhysics(b);}}
        void setSelectedAnimatorFrequency(float value){if(selected>=0&&selected<bodies.size()){Body b=bodies.get(selected);b.animatorFrequency=Math.max(.1f,Math.min(3f,value));persistLayerPhysics(b);}}
        void step(float dt,float width,float floor){stepLive(dt,Math.round(time*1000.0));time+=dt;}
        List<Body> copyBodies(){List<Body> out=new ArrayList<>();for(Body b:bodies)out.add(b.copy());return out;}

        void writeBake(File file,double seconds,List<Body> state,int width,int height,float floor,float gravity,float bounce,boolean linked,float linkDistance,List<String> targets,int compositionWidth,int compositionHeight,int compositionFps,Progress progress,CancelCheck cancel)throws Exception {
            int fps=Math.max(1,compositionFps),frames=(int)Math.ceil(seconds*fps);
            List<MatterMotionEngine.Constraint> joints=copyConstraints();
            List<MatterMotionEngine.SensorZone> zones=copySensorZones();
            Set<String> sensorSeed=copySensorPairs();
            SimulationSession session=createSimulationSession(state,joints,zones,sensorSeed,linked,linkDistance);
            try(BufferedWriter out=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file),StandardCharsets.UTF_8),65536)) {
                out.write("{\"format\":\"keyflaw.physics.keyframes\",\"version\":3,\"fps\":"+fps+",\"durationSeconds\":"+Double.toString(seconds));
                out.write(",\"coordinateSpace\":\"composition-pixels\",\"nativeProjectBake\":false,\"frames\":[");
                for(int frame=0;frame<=frames;frame++) {
                    if(cancel.cancelled())throw new Exception("Bake cancelled");
                    if(frame>0)out.write(",");
                    out.write("{\"frame\":"+frame+",\"timeMs\":"+Math.round(frame*1000.0/fps)+",\"bodies\":[");
                    for(int i=0;i<state.size();i++){if(i>0)out.write(",");Body b=state.get(i);out.write("{\"id\":"+JSONObject.quote(b.targetLayerId==null?"":b.targetLayerId)+",\"x\":"+b.x+",\"y\":"+b.y+",\"rotationDegrees\":"+b.rotation+"}");}
                    out.write("]}");
                    if(frame<frames)session.step(1f/fps,Math.round((frame+1)*1000.0/fps));
                    if(frame%Math.max(1,fps*2)==0){out.flush();progress.update(frame,frames);}
                }
                out.write("]}");out.flush();
            }
        }

        private boolean pointInsideBody(Body body,float x,float y) {
            for(float[] polygon:worldCollisionParts(body)) {
                if(polygon==null||polygon.length<6)continue;
                boolean inside=false;
                int count=polygon.length/2;
                for(int i=0,j=count-1;i<count;j=i++) {
                    float xi=polygon[i*2],yi=polygon[i*2+1],xj=polygon[j*2],yj=polygon[j*2+1];
                    boolean crosses=(yi>y)!=(yj>y);
                    if(crosses&&x<(xj-xi)*(y-yi)/(yj-yi+0.000001f))inside=!inside;
                }
                if(inside)return true;
            }
            return false;
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            float sx=e.getX(),sy=e.getY();fitComposition();
            if(e.getAction()==android.view.MotionEvent.ACTION_DOWN) {
                float px=(sx-fitLeft)/Math.max(.0001f,fitScale),py=(sy-fitTop)/Math.max(.0001f,fitScale);
                selected=-1;float best=Float.MAX_VALUE;
                for(int i=0;i<bodies.size();i++){
                    Body b=bodies.get(i);float dx=b.x-px,dy=b.y-py;
                    boolean hit=pointInsideBody(b,px,py);
                    if(!hit)hit=Math.abs(dx)<=b.halfW+dp(8)/fitScale&&Math.abs(dy)<=b.halfH+dp(8)/fitScale;
                    if(hit){float d=dx*dx+dy*dy;if(d<best){best=d;selected=i;}}
                }
                if(selected>=0){
                    if(pendingConstraintType!=null){
                        Body picked=bodies.get(selected);
                        if(pendingConstraintFirst==null){pendingConstraintFirst=picked.targetLayerId;status.setText("First joint body: "+picked.targetLayerName+" · tap the second body");}
                        else {Body first=findBody(pendingConstraintFirst);completeConstraint(first,picked);}
                        invalidate();return true;
                    }
                    if(handToolEnabled){Body picked=bodies.get(selected);dragOriginalMode=picked.mode;picked.mode=3;dragging=true;dragLastX=px;dragLastY=py;dragLastTime=System.nanoTime();}
                    status.setText(selectedSummary());invalidate();
                    if(selectionChanged!=null)post(selectionChanged);
                } else if(pendingConstraintType!=null){status.setText("Joint tool is armed · tap a visible layer body");}

                return true;
            }
            if(e.getAction()==android.view.MotionEvent.ACTION_MOVE&&dragging&&selected>=0){
                Body b=bodies.get(selected);float px=(sx-fitLeft)/Math.max(.0001f,fitScale),py=(sy-fitTop)/Math.max(.0001f,fitScale);
                b.x=Math.max(b.halfW,Math.min(compW-b.halfW,px));b.y=Math.max(b.halfH,Math.min(compH-b.halfH,py));
                long now=System.nanoTime();float dt=Math.max(.001f,(now-dragLastTime)/1e9f);b.vx=(b.x-dragLastX)/dt;b.vy=(b.y-dragLastY)/dt;dragLastX=b.x;dragLastY=b.y;dragLastTime=now;invalidate();return true;
            }
            if(e.getAction()==android.view.MotionEvent.ACTION_UP&&dragging){
                dragging=false;
                if(selected>=0&&selected<bodies.size()){
                    Body released=bodies.get(selected);
                    if(dragOriginalMode==0||dragOriginalMode==2){released.mode=0;released.sleeping=false;status.setText("Kinematic drag released · dynamic motion resumed");}
                    else released.mode=dragOriginalMode;
                }
                dragOriginalMode=-1;invalidate();return true;
            }
            return true;
        }
    }

}