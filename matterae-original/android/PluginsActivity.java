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
    private SeekBar gravityScaleControl,staticFrictionControl,windXControl,windYControl;
    private LinearLayout layerRows;
    private TextView layerCountLabel;
    private List<MatterMotionBridge.ProjectLayer> projectLayers = new ArrayList<>();
    private final Set<String> activeLayerIds = new LinkedHashSet<>();
    private final Map<String,Bitmap> artworkCache = new HashMap<>();
    private volatile Thread artworkThread;
    private static volatile PluginsActivity nativePreviewHost;
    private Bitmap nativePreviewBitmap;

    public static void launch(Context c) {
        if (c == null) return;
        Intent i = new Intent(c, PluginsActivity.class);
        if (!(c instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
    }
    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }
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
    private void syncWorldSettings() {
        if(world==null)return;
        if(gravityYControl!=null)gravityYControl.setProgress(Math.max(0,Math.min(200,Math.round(world.gravity/9.8f))));
        if(gravityXControl!=null)gravityXControl.setProgress(Math.max(0,Math.min(200,100+Math.round(world.gravityX/9.8f))));
        if(bounceControl!=null)bounceControl.setProgress(Math.max(0,Math.min(100,Math.round(world.bounce*100f))));
        if(frictionControl!=null)frictionControl.setProgress(Math.max(0,Math.min(100,Math.round(world.friction*100f))));
        if(airControl!=null)airControl.setProgress(Math.max(0,Math.min(100,Math.round(world.airFriction*1000f))));
        if(timeScaleControl!=null)timeScaleControl.setProgress(Math.max(0,Math.min(200,Math.round(world.timeScale*100f))));
        if(gravityScaleControl!=null)gravityScaleControl.setProgress(Math.max(0,Math.min(200,Math.round(world.gravityScale*100f))));
        if(staticFrictionControl!=null)staticFrictionControl.setProgress(Math.max(0,Math.min(100,Math.round(world.staticFriction*100f))));
        if(windXControl!=null)windXControl.setProgress(Math.max(0,Math.min(200,100+Math.round(world.windX/5f))));
        if(windYControl!=null)windYControl.setProgress(Math.max(0,Math.min(200,100+Math.round(world.windY/5f))));
    }
    private interface SettingValue { void changed(int value); }
    private LinearLayout settingSlider(String title,int max,int initial,SettingValue listener) {
        LinearLayout column=new LinearLayout(this);column.setOrientation(1);
        TextView caption=label(title,11,0xffdce4ed);column.addView(caption);
        SeekBar seek=new SeekBar(this);seek.setMax(max);seek.setProgress(initial);
        seek.setPadding(dp(1),0,dp(5),0);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffd6a38d));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(0xfff0d1c2));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int n,boolean user){listener.changed(n);}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        if("Gravity Y".equals(title))gravityYControl=seek;
        else if("Gravity X".equals(title))gravityXControl=seek;
        else if("Bounce".equals(title))bounceControl=seek;
        else if("Friction".equals(title))frictionControl=seek;
        else if("Air resistance".equals(title))airControl=seek;
        else if("Time scale".equals(title))timeScaleControl=seek;
        else if("Gravity scale".equals(title))gravityScaleControl=seek;
        else if("Static friction".equals(title))staticFrictionControl=seek;
        else if("Wind X".equals(title))windXControl=seek;
        else if("Wind Y".equals(title))windYControl=seek;
        column.addView(seek,new LinearLayout.LayoutParams(-1,dp(27)));
        return column;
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
    @Override public void onCreate(Bundle b) { super.onCreate(b);getWindow().setStatusBarColor(0xff10151d);getWindow().setNavigationBarColor(0xff10151d);home(); }

    static void acceptNativePreview(Bitmap bitmap) {
        if(bitmap==null)return;
        PluginsActivity host=nativePreviewHost;
        if(host==null||host.isFinishing()||host.isDestroyed()) {
            if(!bitmap.isRecycled())bitmap.recycle();
            return;
        }
        host.runOnUiThread(()->{
            if(host.isFinishing()||host.isDestroyed()||host.world==null) {
                if(!bitmap.isRecycled())bitmap.recycle();
                return;
            }
            Bitmap old=host.nativePreviewBitmap;
            host.nativePreviewBitmap=bitmap;
            host.world.setNativePreviewBitmap(bitmap);
            if(old!=null&&old!=bitmap&&!old.isRecycled())old.recycle();
        });
    }

    private void clearNativePreview() {
        MatterMotionBridge.clearNativePreviewRequest();
        if(nativePreviewHost==this)nativePreviewHost=null;
        Bitmap old=nativePreviewBitmap;
        nativePreviewBitmap=null;
        if(world!=null)world.setNativePreviewBitmap(null);
        if(old!=null&&!old.isRecycled())old.recycle();
    }
    private void home() {
        clearNativePreview();
        editor=false;
        page("Plugins","Tools that connect directly to your open Keyflaw project.");
        LinearLayout card=panel();
        TextView eyebrow=label("BUILT-IN PLUGIN  ·  ENABLED",10,0xffe3b9a7);eyebrow.setTypeface(null,1);card.addView(eyebrow);
        TextView name=label("Matter Motion",22,0xfffff7f1);name.setTypeface(null,1);
        LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.topMargin=dp(5);card.addView(name,np);
        card.addView(label("2D physics for your active composition. Preview actual image/video layers and bake every composition frame into a collapsed native group.",13,0xffb7c2d0));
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

        section("VIDEO EXPORT");
        LinearLayout exportCard=panel();
        TextView exportTitle=label("High-quality video export",16,0xfff4f0eb);exportTitle.setTypeface(null,1);exportCard.addView(exportTitle);
        Switch qualitySwitch=new Switch(this);qualitySwitch.setText("Use higher H.264 bitrate");qualitySwitch.setTextColor(0xffe6edf5);
        qualitySwitch.setChecked(getSharedPreferences("plugin-registry",MODE_PRIVATE).getBoolean("export.high_quality",false));
        qualitySwitch.setOnCheckedChangeListener((v,on)->getSharedPreferences("plugin-registry",MODE_PRIVATE).edit().putBoolean("export.high_quality",on).apply());
        exportCard.addView(qualitySwitch);
        exportCard.addView(label("Raises bitrate in the current H.264 export path. It does not upscale footage or restore detail already lost before encoding.",12,0xffaeb9c8));
        root.addView(exportCard);

        section("CONNECTED PROJECT");
        LinearLayout projectCard=panel();
        projectCard.addView(label(MatterMotionBridge.compositionSummary(),14,0xffeef1f5));
        projectCard.addView(label(MatterMotionBridge.selectionSummary(),12,0xffaeb9c8));
        root.addView(projectCard);
        root.addView(action("Back to Keyflaw",this::finish));
    }

    private void physics() {
        clearNativePreview();
        editor=true;
        projectLayers=MatterMotionBridge.projectLayers();
        activeLayerIds.clear();
        Set<String> rootIds=new HashSet<>();
        for(MatterMotionBridge.ProjectLayer layer:projectLayers) rootIds.add(layer.id);
        for(String id: MatterMotionBridge.selectedLayerIds()) if(rootIds.contains(id)) activeLayerIds.add(id);
        // Never turn an empty selection into an all-layer simulation. Enable only
        // layers that were selected in Keyflaw or explicitly toggled in this panel.

        page("Matter Motion","Physics viewport · select real composition layers to simulate.");
        LinearLayout stage=panel();
        TextView stageTitle=label("PHYSICS VIEWPORT",10,0xffd2a18e);stageTitle.setTypeface(null,1);stageTitle.setLetterSpacing(.12f);stage.addView(stageTitle);
        TextView viewportNote=label("Live Keyflaw compositor feed · uses the native render thread for masks, effects, blend modes, text and media. Geometry fallback appears only until the first native frame arrives.",10,0xffaeb9c8);
        LinearLayout.LayoutParams viewportNoteP=new LinearLayout.LayoutParams(-1,-2);viewportNoteP.topMargin=dp(4);stage.addView(viewportNote,viewportNoteP);
        world=new PhysicsView(this);
        nativePreviewHost=this;
        // The preview is a mirror of the full composition. Layer toggles control
        // physics participation, not whether the original artwork is visible.
        world.setProjectLayers(projectLayers);
        world.setActiveLayerIds(activeLayerIds);
        loadProjectArtwork(projectLayers);
        float screenDp=getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density;
        int previewWidth=Math.max(dp(200),(int)(screenDp-dp(58)));
        int previewHeight=Math.max(dp(220),Math.min(dp(430),(int)(previewWidth*(world.compH/(float)Math.max(1,world.compW)))));
        LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(-1,previewHeight);wp.topMargin=dp(10);
        stage.addView(world,wp);
        root.addView(stage);

        section("YOUR PROJECT LAYERS");
        LinearLayout layersPanel=panel();
        LinearLayout layerHeader=new LinearLayout(this);layerHeader.setOrientation(0);
        layerHeader.setGravity(android.view.Gravity.CENTER_VERTICAL);
        layerCountLabel=label("",12,0xffbec8d5);
        layerHeader.addView(layerCountLabel,new LinearLayout.LayoutParams(0,-2,1));
        Button refreshLayers=action("Refresh",this::refreshFromEditor);
        layerHeader.addView(refreshLayers,new LinearLayout.LayoutParams(-2,dp(34)));
        layersPanel.addView(layerHeader);
        layerRows=new LinearLayout(this);layerRows.setOrientation(1);
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(8);layersPanel.addView(layerRows,rp);
        if(projectLayers.isEmpty()) {
            TextView empty=label("No project layers were found. Return to the Keyflaw editor, make sure a composition is open, then reopen Matter Motion.",13,0xffb6c2d0);
            empty.setPadding(dp(10),dp(14),dp(10),dp(14));layerRows.addView(empty);
        }
        refreshProjectLayerRows();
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
        playRow.addView(action("Hand tool: off",()->{world.handToolEnabled=!world.handToolEnabled;status.setText(world.handToolEnabled?"Hand tool on · drag selected objects":"Hand tool off · tap to select layers");}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(playRow);
        playback.addView(playRow);
        status=label("Ready · select one or more project layers",12,0xffb8c3d1);
        LinearLayout.LayoutParams st=new LinearLayout.LayoutParams(-1,-2);st.topMargin=dp(7);playback.addView(status,st);
        root.addView(playback);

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
        root.addView(modifiers);

        section("WORLD SETTINGS");
        LinearLayout physics=panel();
        LinearLayout gravityRow=new LinearLayout(this);gravityRow.setOrientation(0);
        gravityRow.addView(settingSlider("Gravity Y",200,100,n->{world.gravity=n*9.8f;world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        gravityRow.addView(settingSlider("Gravity X",200,100,n->{world.gravityX=(n-100)*9.8f;world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(gravityRow);physics.addView(gravityRow);
        LinearLayout contactRow=new LinearLayout(this);contactRow.setOrientation(0);
        contactRow.addView(settingSlider("Bounce",100,65,n->{world.bounce=n/100f;world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        contactRow.addView(settingSlider("Friction",100,30,n->{world.friction=n/100f;world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(contactRow);physics.addView(contactRow);
        LinearLayout motionRow=new LinearLayout(this);motionRow.setOrientation(0);
        motionRow.addView(settingSlider("Air resistance",100,10,n->{world.airFriction=n/1000f;world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        motionRow.addView(settingSlider("Time scale",200,100,n->{world.timeScale=n/100f;world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(motionRow);physics.addView(motionRow);
        TextView advancedToggle=label("ADVANCED PHYSICS  +",11,0xffe2baa8);
        advancedToggle.setTypeface(null,1);advancedToggle.setPadding(dp(4),dp(10),dp(4),dp(7));
        LinearLayout advanced=new LinearLayout(this);advanced.setOrientation(1);
        LinearLayout extraRow1=new LinearLayout(this);extraRow1.setOrientation(0);
        extraRow1.addView(settingSlider("Gravity scale",200,100,n->{world.gravityScale=n/100f;world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        extraRow1.addView(settingSlider("Static friction",100,50,n->{world.staticFriction=n/100f;world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(extraRow1);advanced.addView(extraRow1);
        LinearLayout extraRow2=new LinearLayout(this);extraRow2.setOrientation(0);
        extraRow2.addView(settingSlider("Wind X",200,100,n->{world.windX=(n-100)*5f;world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        extraRow2.addView(settingSlider("Wind Y",200,100,n->{world.windY=(n-100)*5f;world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(extraRow2);advanced.addView(extraRow2);
        advanced.setVisibility(View.GONE);
        advancedToggle.setOnClickListener(v->{boolean open=advanced.getVisibility()!=View.VISIBLE;advanced.setVisibility(open?View.VISIBLE:View.GONE);advancedToggle.setText(open?"ADVANCED PHYSICS  −":"ADVANCED PHYSICS  +");});
        physics.addView(advancedToggle);physics.addView(advanced);
        LinearLayout presets=new LinearLayout(this);presets.setOrientation(0);
        presets.addView(action("Default",()->world.applyPreset("default")),new LinearLayout.LayoutParams(0,-2,1));
        presets.addView(action("Bouncy",()->world.applyPreset("bouncy")),new LinearLayout.LayoutParams(0,-2,1));
        presets.addView(action("Ice",()->world.applyPreset("ice")),new LinearLayout.LayoutParams(0,-2,1));
        presets.addView(action("Moon",()->world.applyPreset("moon")),new LinearLayout.LayoutParams(0,-2,1));
        spaceButtons(presets);LinearLayout.LayoutParams presetP=new LinearLayout.LayoutParams(-1,-2);presetP.topMargin=dp(7);physics.addView(presets,presetP);
        LinearLayout selectors=new LinearLayout(this);selectors.setOrientation(0);
        Spinner modes=new Spinner(this);modes.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Dynamic","Static","Sleeping","Kinematic","Inactive"}));
        modes.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){world.mode=p;if(world.selected>=0)world.bodies.get(world.selected).mode=p;}});
        selectors.addView(modes,new LinearLayout.LayoutParams(0,-2,1));
        Spinner groups=new Spinner(this);String[] gs={"Group 1","Group 2","Group 3","Group 4","Group 5","Group 6","Group 7","Group 8"};
        groups.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,gs));
        groups.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){world.group=p+1;if(world.selected>=0)world.bodies.get(world.selected).group=p+1;}});
        selectors.addView(groups,new LinearLayout.LayoutParams(0,-2,1));physics.addView(selectors);
        root.addView(physics);

        section("BAKE MOTION");
        LinearLayout bake=panel();
        double inferredDuration=MatterMotionBridge.compositionDurationSeconds();
        int bakeFps=Math.max(1,MatterMotionBridge.compositionFps());
        int bakeFrames=Math.max(1,(int)Math.ceil(inferredDuration*bakeFps));
        bake.addView(label("Bake simulated X/Y motion onto the original selected layers. The range is automatic; no manual seconds field and no fake Scene pre-compose.",12,0xffb8c3d1));
        bake.addView(label("Frame 0–"+bakeFrames+" · "+bakeFps+" fps · estimated from layer out-points",10,0xffd2a18e));
        undoNativeButton=action("Undo last bake",this::undoNative);undoNativeButton.setEnabled(MatterMotionBridge.hasNativeUndo());
        LinearLayout bakeRow=new LinearLayout(this);bakeRow.setOrientation(0);
        bakeRow.addView(action("Bake motion",this::bakeNative),new LinearLayout.LayoutParams(0,-2,1));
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
            LinearLayout row=new LinearLayout(this);row.setOrientation(0);row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12),dp(9),dp(10),dp(9));row.setBackground(rounded(active?0xff283344:0xff111925,18,active?0xff806253:0xff263448));
            LinearLayout textCol=new LinearLayout(this);textCol.setOrientation(1);
            TextView title=label(layer.name,14,active?0xfffff4ed:0xffd3dbe5);title.setTypeface(null,1);
            String kind=layer.layerType==null||layer.layerType.isEmpty()?"LAYER":layer.layerType;
            String preview=layer.shapePath!=null?"NATIVE SHAPE PATH"
                    :(!layer.sourcePath.isEmpty()?"MEDIA SOURCE"
                    :(!layer.textContent.isEmpty()?"TEXT SOURCE"
                    :(layer.previewSupported?"NATIVE SOURCE":"BOUNDS UNAVAILABLE")));
            String bounds=layer.width>0&&layer.height>0
                    ?String.format(java.util.Locale.US,"%.0f × %.0f px",layer.width,layer.height)
                    :"size unknown";
            TextView id=label(kind+"  ·  "+preview+"  ·  "+bounds,9,layer.previewSupported?0xffb3c4d5:0xffd1a58f);
            textCol.addView(title);textCol.addView(id);
            row.addView(textCol,new LinearLayout.LayoutParams(0,-2,1));
            TextView mark=label(active?"✓":"+",18,active?0xfff6d8c8:0xffaab8c8);mark.setGravity(android.view.Gravity.CENTER);
            mark.setBackground(rounded(active?0xffa46f5d:0xff29384b,24,0xff6e7e91));
            LinearLayout.LayoutParams markP=new LinearLayout.LayoutParams(dp(34),dp(34));row.addView(mark,markP);
            row.setOnClickListener(v->{if(activeLayerIds.contains(layer.id))activeLayerIds.remove(layer.id);else activeLayerIds.add(layer.id);refreshProjectLayerRows();});
            LinearLayout.LayoutParams rowP=new LinearLayout.LayoutParams(-1,-2);rowP.bottomMargin=dp(7);layerRows.addView(row,rowP);
        }
        world.setActiveLayerIds(activeLayerIds);
        loadProjectArtwork(projectLayers);
    }

    private void loadProjectArtwork(List<MatterMotionBridge.ProjectLayer> layers) {
        final PhysicsView target=world;
        if(target==null)return;
        for(MatterMotionBridge.ProjectLayer layer:layers) {
            Bitmap cached=artworkCache.get(layer.id);
            if(cached!=null)target.setLayerBitmap(layer.id,cached);
        }
        if(artworkThread!=null&&artworkThread.isAlive())return;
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
            } catch(Throwable ignored) { return null; }
            finally { try{retriever.release();}catch(Throwable ignored){} }
        }
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
        try(InputStream in=openLayerArtwork(path)){if(in!=null)BitmapFactory.decodeStream(in,null,bounds);}catch(Throwable ignored){}
        if(bounds.outWidth<=0||bounds.outHeight<=0)return null;
        int sample=1;
        while(Math.max(bounds.outWidth/sample,bounds.outHeight/sample)>1024)sample*=2;
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inSampleSize=sample;options.inPreferredConfig=Bitmap.Config.ARGB_8888;
        try(InputStream in=openLayerArtwork(path)){return in==null?null:BitmapFactory.decodeStream(in,null,options);}
        catch(Throwable ignored){return null;}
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
        if(MatterMotionBridge.hasNativeUndo()){status.setText("Undo the previous bake before creating another");return;}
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
            long estimate;
            try { estimate=Math.multiplyExact(Math.multiplyExact((long)samples,(long)count),320L); }
            catch(ArithmeticException overflow){throw new IllegalStateException("Bake is too large for this device's memory limit");}
            Runtime runtime=Runtime.getRuntime();
            long available=runtime.maxMemory()-runtime.totalMemory()+runtime.freeMemory();
            if(estimate>available/3L)throw new IllegalStateException("Bake needs more memory than is safely available. Reduce the number of selected layers.");
            world.reset();world.running=false;
            final List<Body> initial=world.copyActiveBodies();
            final float g=world.gravity,e=world.bounce,linkDistance=world.linkDistance;
            final boolean linked=world.linkEnabled;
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
                    float[][] xs=new float[count][samples],ys=new float[count][samples];
                    List<Body> state=new ArrayList<>();for(Body body:initial)state.add(body.copy());
                    for(int frame=0;frame<samples;frame++) {
                        if(cancelExport)throw new Exception("Bake cancelled");
                        long atMs=Math.round(frame*1000.0/fps);
                        times[frame]=atMs;
                        for(int body=0;body<count;body++) {
                            Body sample=state.get(body);
                            xs[body][frame]=sample.x-sample.nativeOffsetX;
                            ys[body][frame]=sample.y-sample.nativeOffsetY;
                        }
                        if(frame<frames)world.simulateStep(state,1f/fps,compWidth,compHeight,compHeight,g,e,linked,linkDistance,atMs);
                        if(frame%Math.max(1,fps*2)==0){
                            final int current=frame;
                            runOnUiThread(()->{if(!cancelExport)status.setText("Simulating frame "+current+" / "+frames);});
                        }
                    }
                    if(cancelExport)throw new Exception("Bake cancelled");
                    runOnUiThread(()->{
                        if(cancelExport){status.setText("Bake cancelled");return;}
                        try {
                            int baked=MatterMotionBridge.bakeNative(layerIds,times,xs,ys,inPoints,outPoints);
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

    @Override protected void onDestroy(){cancelExport=true;clearNativePreview();super.onDestroy();}
    @Override public void onBackPressed(){if(editor){cancelExport=true;home();}else super.onBackPressed();}

    private static final class Body {
        float x,y,vx,vy,halfW,halfH,r,sx,sy,rotation,animatorTime;
        // Offset between Keyflaw's native top-left/anchor translation and the
        // visual centre used by the physics solver.
        float nativeOffsetX,nativeOffsetY;
        long inPointMs,outPointMs;
        float[] localPolygon;
        float[][] localConvexParts;
        boolean box=true,sensor,collided,outlineOnly,flipX,flipY,solidLayer,physicsEnabled=true;
        int mode=0,group=1,animatorMask,fillColor=0xffa46bca;
        String targetLayerId,targetLayerName,displayText;
        Bitmap bitmap;
        Path shapePath;
        Body(float x,float y,float halfW,float halfH,int group) {
            this.x=x;this.y=y;this.halfW=halfW;this.halfH=halfH;this.r=Math.max(halfW,halfH);this.group=group;sx=x;sy=y;
        }
        Body copy() {
            Body b=new Body(x,y,halfW,halfH,group);
            b.vx=vx;b.vy=vy;b.r=r;b.sx=sx;b.sy=sy;b.rotation=rotation;b.mode=mode;
            b.nativeOffsetX=nativeOffsetX;b.nativeOffsetY=nativeOffsetY;b.inPointMs=inPointMs;b.outPointMs=outPointMs;
            b.box=box;b.sensor=sensor;b.collided=collided;b.outlineOnly=outlineOnly;b.flipX=flipX;b.flipY=flipY;b.solidLayer=solidLayer;b.physicsEnabled=physicsEnabled;
            b.fillColor=fillColor;b.targetLayerId=targetLayerId;
            b.targetLayerName=targetLayerName;b.displayText=displayText;b.animatorMask=animatorMask;b.animatorTime=animatorTime;
            b.bitmap=bitmap;b.shapePath=shapePath==null?null:new Path(shapePath);
            b.localPolygon=localPolygon==null?null:localPolygon.clone();
            if(localConvexParts!=null){b.localConvexParts=new float[localConvexParts.length][];for(int i=0;i<localConvexParts.length;i++)b.localConvexParts[i]=localConvexParts[i]==null?null:localConvexParts[i].clone();}
            return b;
        }
    }

    private final class PhysicsView extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        final List<Body> bodies=new ArrayList<>();
        final int compW=Math.max(1,MatterMotionBridge.compositionWidth());
        final int compH=Math.max(1,MatterMotionBridge.compositionHeight());
        final int fps=Math.max(1,MatterMotionBridge.compositionFps());
        boolean running=true,linkEnabled=false,dragging=false,handToolEnabled=false;
        float gravity=980f,gravityX=0f,gravityScale=1f,windX=0f,windY=0f,bounce=.65f,friction=.30f,staticFriction=.50f,airFriction=.01f,timeScale=1f,linkDistance,dragLastX,dragLastY;
        boolean showMarkers=true;
        int mode=0,group=1,selected=-1;
        long last,dragLastTime;
        double acc,time;
        float fitScale=1f,fitLeft,fitTop,fitWidth,fitHeight;
        Bitmap nativeFrame;

        PhysicsView(Context c){super(c);setBackgroundColor(0xff101620);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}

        void setNativePreviewBitmap(Bitmap bitmap) {
            nativeFrame=bitmap;
            invalidate();
        }

        private void publishNativePreviewRequest() {
            int count=0;
            for(Body body:bodies)if(body.physicsEnabled&&body.targetLayerId!=null)count++;
            String[] ids=new String[count];
            float[] xs=new float[count],ys=new float[count];
            int at=0;
            for(Body body:bodies) {
                if(!body.physicsEnabled||body.targetLayerId==null)continue;
                ids[at]=body.targetLayerId;
                xs[at]=body.x-body.nativeOffsetX;
                ys[at]=body.y-body.nativeOffsetY;
                at++;
            }
            int frameIndex=(int)Math.max(1L,Math.floor(time*fps)+1L);
            MatterMotionBridge.requestNativePreviewFrame(frameIndex,ids,xs,ys);
        }

        void setProjectLayers(List<MatterMotionBridge.ProjectLayer> layers) {
            bodies.clear();selected=-1;time=0;acc=0;last=0;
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
                // Match Keyflaw's native klpKJ.EXi3D placement:
                // centre = position + anchorPoint + R * S * (centre - anchorPoint).
                // The position field is the layer's top-left origin, not its anchor.
                float offsetX=anchorX*sourceW+cos*dx-sin*dy;
                float offsetY=anchorY*sourceH+sin*dx+cos*dy;
                float originX=Float.isNaN(layer.x)?compW*.5f:layer.x;
                float originY=Float.isNaN(layer.y)?compH*.5f:layer.y;
                float centerX=originX+offsetX,centerY=originY+offsetY;
                Body body=new Body(centerX,centerY,width*.5f,height*.5f,1);
                body.targetLayerId=layer.id;body.targetLayerName=layer.name;body.displayText=layer.textContent;body.rotation=layer.rotation;
                body.nativeOffsetX=offsetX;body.nativeOffsetY=offsetY;body.inPointMs=Math.max(0L,layer.inPointMs);body.outPointMs=Math.max(0L,layer.outPointMs);body.sx=centerX;body.sy=centerY;
                body.flipX=sx<0f;body.flipY=sy<0f;body.fillColor=layer.fillColor;
                body.solidLayer="SOLID".equalsIgnoreCase(layer.layerType);
                body.shapePath=layer.shapePath==null?null:new Path(layer.shapePath);
                body.localPolygon=buildLocalCollisionPolygon(body.shapePath,width,height);
                body.localConvexParts=decomposeToConvexParts(body.localPolygon);
                body.outlineOnly=!layer.previewSupported;
                bodies.add(body);
            }
            // Preserve the authored composition pose until the user explicitly presses Play.
            running=false;invalidate();
        }

        void setActiveLayerIds(Set<String> activeIds) {
            for(Body body:bodies)body.physicsEnabled=activeIds!=null&&activeIds.contains(body.targetLayerId);
            invalidate();
        }

        private float[] buildLocalCollisionPolygon(Path path,float targetWidth,float targetHeight) {
            if(path!=null) {
                RectF bounds=new RectF();path.computeBounds(bounds,true);
                if(bounds.width()>0.01f&&bounds.height()>0.01f) {
                    PathMeasure measure=new PathMeasure(path,true);
                    float length=measure.getLength();
                    if(length>0.01f) {
                        int samples=Math.max(16,Math.min(96,(int)Math.ceil(length/10f)));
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
            if(bitmap==null)return;
            for(Body b:bodies)if(id.equals(b.targetLayerId)){b.bitmap=bitmap;break;}
        }

        List<String> targetLayerIds() {
            List<String> ids=new ArrayList<>();
            for(Body b:bodies)if(b.physicsEnabled&&b.targetLayerId!=null&&!ids.contains(b.targetLayerId))ids.add(b.targetLayerId);
            return ids;
        }
        List<Body> copyActiveBodies() {
            List<Body> out=new ArrayList<>();
            for(Body b:bodies)if(b.physicsEnabled)out.add(b.copy());
            return out;
        }

        void reset() {
            for(Body b:bodies){b.x=b.sx;b.y=b.sy;b.vx=0;b.vy=0;b.collided=false;b.animatorTime=0;}
            time=0;acc=0;last=0;invalidate();
        }

        void fitComposition() {
            float availableW=Math.max(1,getWidth()-dp(24)),availableH=Math.max(1,getHeight()-dp(24));
            fitScale=Math.min(availableW/compW,availableH/compH);
            fitWidth=compW*fitScale;fitHeight=compH*fitScale;
            fitLeft=(getWidth()-fitWidth)*.5f;fitTop=(getHeight()-fitHeight)*.5f;
        }

        void previewAtFrame(int frame) {
            reset();running=false;
            for(int i=0;i<frame;i++)simulateStep(bodies,1f/fps,compW,compH,compH,gravity,bounce,linkEnabled,linkDistance,Math.round(i*1000.0/fps));
            time=frame/(double)fps;invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);fitComposition();
            p.setStyle(Paint.Style.FILL);p.setColor(0xff080c12);canvas.drawRect(0,0,getWidth(),getHeight(),p);
            RectF compRect=new RectF(fitLeft,fitTop,fitLeft+fitWidth,fitTop+fitHeight);
            // Match Keyflaw's default composition canvas instead of showing a made-up navy fill.
            if(nativeFrame!=null&&!nativeFrame.isRecycled()) {
                p.setAlpha(255);
                canvas.drawBitmap(nativeFrame,null,compRect,p);
            } else {
                p.setColor(0xff000000);canvas.drawRect(compRect,p);
            }
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor(0xff66778c);canvas.drawRoundRect(compRect,dp(8),dp(8),p);p.setStyle(Paint.Style.FILL);
            float groundY=fitTop+compH*fitScale;
            if(nativeFrame==null||nativeFrame.isRecycled()) {
                p.setColor(0xffd29e88);p.setStrokeWidth(dp(2));canvas.drawLine(fitLeft,groundY,fitLeft+fitWidth,groundY,p);
            }
            if(running) {
                long now=System.nanoTime();if(last!=0)acc+=Math.min(.05,(now-last)/1e9);last=now;int steps=0;
                while(acc>=1.0/fps&&steps++<8){simulateStep(bodies,1f/fps,compW,compH,compH,gravity,bounce,linkEnabled,linkDistance,Math.round(time*1000.0));time+=1.0/fps;acc-=1.0/fps;}
                postInvalidateOnAnimation();
            } else last=0;

            publishNativePreviewRequest();
            canvas.save();canvas.clipRect(compRect);
            long previewTimeMs=Math.round(time*1000.0);
            for(int i=0;i<bodies.size();i++) {
                Body b=bodies.get(i);
                if(!layerActiveAt(b,previewTimeMs))continue;
                float cx=fitLeft+b.x*fitScale,cy=fitTop+b.y*fitScale;
                float hw=b.halfW*fitScale,hh=b.halfH*fitScale;
                RectF rect=new RectF(cx-hw,cy-hh,cx+hw,cy+hh);
                canvas.save();canvas.rotate(b.rotation,cx,cy);canvas.scale(b.flipX?-1f:1f,b.flipY?-1f:1f,cx,cy);
                if(nativeFrame!=null&&!nativeFrame.isRecycled()) {
                    if(showMarkers&&b.collided) {
                        p.setStyle(Paint.Style.STROKE);p.setPathEffect(null);p.setStrokeWidth(dp(2));p.setColor(0xffffcc72);
                        canvas.drawRoundRect(rect,dp(5),dp(5),p);p.setStyle(Paint.Style.FILL);
                    }
                    if(i==selected) {
                        p.setStyle(Paint.Style.STROKE);p.setPathEffect(null);p.setStrokeWidth(dp(2));p.setColor(0xffffd8c5);
                        canvas.drawRoundRect(rect,dp(4),dp(4),p);p.setStyle(Paint.Style.FILL);
                    }
                    canvas.restore();
                    continue;
                }
                boolean drewSource=false;
                if(b.bitmap!=null&&!b.bitmap.isRecycled()) {
                    p.setAlpha(255);p.setStyle(Paint.Style.FILL);p.setColor(0xffffffff);
                    canvas.drawBitmap(b.bitmap,null,rect,p);drewSource=true;
                } else if(b.shapePath!=null) {
                    Path nativePath=new Path(b.shapePath);
                    RectF pathBounds=new RectF();nativePath.computeBounds(pathBounds,true);
                    if(pathBounds.width()>0&&pathBounds.height()>0) {
                        Matrix map=new Matrix();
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
            canvas.restore();
            p.setColor(0xffced7e2);p.setTextSize(dp(10));p.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(compW+" × "+compH+" · "+fps+" fps · "+String.format(java.util.Locale.US,"%.2f s",time),dp(10),dp(17),p);
        }

        void applyPreset(String name) {
            if("bouncy".equals(name)){gravity=980f;gravityX=0f;gravityScale=1f;windX=0f;windY=0f;bounce=.95f;friction=.10f;staticFriction=.20f;airFriction=.005f;timeScale=1f;}
            else if("ice".equals(name)){gravity=980f;gravityX=0f;gravityScale=1f;windX=0f;windY=0f;bounce=.05f;friction=0f;staticFriction=.01f;airFriction=.002f;timeScale=1f;}
            else if("moon".equals(name)){gravity=156.8f;gravityX=0f;gravityScale=1f;windX=0f;windY=0f;bounce=.40f;friction=.30f;staticFriction=.50f;airFriction=.005f;timeScale=1f;}
            else {gravity=980f;gravityX=0f;gravityScale=1f;windX=0f;windY=0f;bounce=.65f;friction=.30f;staticFriction=.50f;airFriction=.01f;timeScale=1f;}
            invalidate();syncWorldSettings();status.setText("World preset: "+name);
        }
        void toggleSelectedSensor(){if(selected>=0&&selected<bodies.size()){bodies.get(selected).sensor=!bodies.get(selected).sensor;invalidate();}}
        void toggleCollisionMarkers(){showMarkers=!showMarkers;invalidate();}
        void toggleLink(){linkEnabled=!linkEnabled;if(linkEnabled&&bodies.size()>1){Body a=bodies.get(0),b=bodies.get(1);float dx=b.x-a.x,dy=b.y-a.y;linkDistance=(float)Math.sqrt(dx*dx+dy*dy);}invalidate();}
        String selectedSummary(){return selected<0?"Tap a real project-layer shape or outline":"Selected: "+bodies.get(selected).targetLayerName+(bodies.get(selected).sensor?" · sensor":"");}
        void toggleAnimator(int bit){if(selected>=0&&selected<bodies.size()){Body b=bodies.get(selected);b.animatorMask^=bit;invalidate();}}
        String animatorSummary(){if(selected<0)return "Select a layer first";int m=bodies.get(selected).animatorMask;StringBuilder out=new StringBuilder("Animator stack: ");if(m==0)return out.append("none").toString();if((m&1)!=0)out.append("Float ");if((m&2)!=0)out.append("Wiggle ");if((m&4)!=0)out.append("Orbit ");return out.toString().trim();}

        private boolean layerActiveAt(Body body,long atMs) {
            if(atMs<Math.max(0L,body.inPointMs))return false;
            return body.outPointMs<=0L||atMs<=body.outPointMs;
        }

        void simulateStep(List<Body> state,float dt,float width,float height,float floor,float gravity,float bounce,boolean linked,float linkDistance) {
            simulateStep(state,dt,width,height,floor,gravity,bounce,linked,linkDistance,Math.round(time*1000.0));
        }

        void simulateStep(List<Body> state,float dt,float width,float height,float floor,float gravity,float bounce,boolean linked,float linkDistance,long atMs) {
            float scaledDt=dt*Math.max(.05f,Math.min(3f,timeScale));
            float drag=(float)Math.pow(Math.max(.001f,1f-airFriction),scaledDt*60f);
            float gx=(gravityX+windX)*gravityScale,gy=(gravity+windY)*gravityScale;
            for(Body b:state) {
                b.collided=false;
                if(!b.physicsEnabled||!layerActiveAt(b,atMs))continue;
                b.animatorTime+=scaledDt;
                if(b.mode==1||b.mode==2||b.mode==4)continue;
                float animatorStrength=Math.max(Math.abs(gx),Math.abs(gy));
                if((b.animatorMask&1)!=0)b.vy+=(float)Math.sin(b.animatorTime*2.4f)*gy*.20f*scaledDt;
                if((b.animatorMask&2)!=0)b.vx+=(float)Math.sin(b.animatorTime*7.5f)*animatorStrength*.08f*scaledDt;
                if((b.animatorMask&4)!=0){float phase=b.animatorTime*1.6f;b.vx+=(float)Math.cos(phase)*animatorStrength*.12f*scaledDt;b.vy+=(float)Math.sin(phase)*animatorStrength*.12f*scaledDt;}
                if(b.mode==3){b.x+=b.vx*scaledDt;b.y+=b.vy*scaledDt;}
                else {b.vx+=gx*scaledDt;b.vy+=gy*scaledDt;b.x+=b.vx*scaledDt;b.y+=b.vy*scaledDt;}
                b.vx*=drag;b.vy*=drag;
                float extentX=rotatedExtentX(b),extentY=rotatedExtentY(b);
                if(b.y+extentY>floor){b.y=floor-extentY;b.vy=-Math.abs(b.vy)*bounce;b.vx*=Math.max(0f,1f-friction*scaledDt*6f);}
                if(b.x-extentX<0){b.x=extentX;b.vx=Math.abs(b.vx)*bounce;}
                if(b.x+extentX>width){b.x=width-extentX;b.vx=-Math.abs(b.vx)*bounce;}
            }
            // Separate collision correction from the integration pass and iterate
            // contacts so stacks and multi-body impacts settle instead of tunnelling.
            for(int pass=0;pass<4;pass++) {
            for(int i=0;i<state.size();i++)for(int j=i+1;j<state.size();j++) {
                Body a=state.get(i),b=state.get(j);
                if(!a.physicsEnabled||!b.physicsEnabled||!layerActiveAt(a,atMs)||!layerActiveAt(b,atMs)||a.group!=b.group||a.mode==4||b.mode==4)continue;
                float[] manifold=satCollision(a,b);
                if(manifold==null)continue;
                a.collided=true;b.collided=true;
                if(a.sensor||b.sensor)continue;
                boolean moveA=!(a.mode==1||a.mode==2||a.mode==4),moveB=!(b.mode==1||b.mode==2||b.mode==4);
                float invA=moveA?1f:0f,invB=moveB?1f:0f,total=invA+invB;
                if(total<=0f)continue;
                float nx=manifold[0],ny=manifold[1],depth=manifold[2];
                float correction=Math.max(0f,depth-.05f)/total;
                if(moveA){a.x-=nx*correction;a.y-=ny*correction;}
                if(moveB){b.x+=nx*correction;b.y+=ny*correction;}

                float rvx=b.vx-a.vx,rvy=b.vy-a.vy;
                float along=rvx*nx+rvy*ny;
                if(along<0f) {
                    float impulse=-(1f+bounce)*along/total;
                    float ix=impulse*nx,iy=impulse*ny;
                    if(moveA){a.vx-=ix;a.vy-=iy;}
                    if(moveB){b.vx+=ix;b.vy+=iy;}
                    float tx=rvx-along*nx,ty=rvy-along*ny;
                    float tangentLength=(float)Math.sqrt(tx*tx+ty*ty);
                    if(tangentLength>.0001f) {
                        tx/=tangentLength;ty/=tangentLength;
                        float jt=-(rvx*tx+rvy*ty)/total;
                        float dynamicLimit=impulse*friction;
                        float staticLimit=impulse*staticFriction;
                        if(Math.abs(jt)>staticLimit)jt=Math.max(-dynamicLimit,Math.min(dynamicLimit,jt));
                        float fx=jt*tx,fy=jt*ty;
                        if(moveA){a.vx-=fx;a.vy-=fy;}
                        if(moveB){b.vx+=fx;b.vy+=fy;}
                    }
                }
            }
            for(Body body:state)if(body.physicsEnabled&&layerActiveAt(body,atMs)) {
                float ex=rotatedExtentX(body),ey=rotatedExtentY(body);
                float minX=Math.min(ex,width*.5f),maxX=Math.max(width-ex,width*.5f);
                float minY=Math.min(ey,height*.5f),maxY=Math.max(height-ey,height*.5f);
                body.x=Math.max(minX,Math.min(maxX,body.x));
                body.y=Math.max(minY,Math.min(maxY,body.y));
            }
            }
            if(linked&&state.size()>1){
                Body a=state.get(0),b=state.get(1);
                if(layerActiveAt(a,atMs)&&layerActiveAt(b,atMs)) {
                    float dx=b.x-a.x,dy=b.y-a.y,d=(float)Math.sqrt(dx*dx+dy*dy);
                    if(d>0){float error=d-linkDistance,nx=dx/d,ny=dy/d,correction=error*.5f;
                        if(!(a.mode==1||a.mode==2||a.mode==4)){a.x+=nx*correction;a.y+=ny*correction;}
                        if(!(b.mode==1||b.mode==2||b.mode==4)){b.x-=nx*correction;b.y-=ny*correction;}
                    }
                }
            }
            // Collision correction and distance constraints can push a body back
            // through an edge after the first wall pass. Clamp once more at the end
            // of every solver step so no baked sample can leave composition bounds.
            for(Body b:state) {
                if(!b.physicsEnabled||!layerActiveAt(b,atMs)||b.mode==4)continue;
                float ex=rotatedExtentX(b),ey=rotatedExtentY(b);
                float minX=Math.min(ex,width*.5f),maxX=Math.max(width-ex,width*.5f);
                float minY=Math.min(ey,height*.5f),maxY=Math.max(height-ey,height*.5f);
                if(b.x<minX){b.x=minX;if(b.vx<0)b.vx=Math.abs(b.vx)*bounce;}
                if(b.x>maxX){b.x=maxX;if(b.vx>0)b.vx=-Math.abs(b.vx)*bounce;}
                if(b.y<minY){b.y=minY;if(b.vy<0)b.vy=Math.abs(b.vy)*bounce;}
                if(b.y>maxY){b.y=maxY;if(b.vy>0)b.vy=-Math.abs(b.vy)*bounce;}
            }
        }

        void step(float dt,float width,float floor){simulateStep(bodies,dt,width,compH,floor,gravity,bounce,linkEnabled,linkDistance);time+=dt;}
        List<Body> copyBodies(){List<Body> out=new ArrayList<>();for(Body b:bodies)out.add(b.copy());return out;}

        void writeBake(File file,double seconds,List<Body> state,int width,int height,float floor,float gravity,float bounce,boolean linked,float linkDistance,List<String> targets,int compositionWidth,int compositionHeight,int compositionFps,Progress progress,CancelCheck cancel)throws Exception {
            int fps=Math.max(1,compositionFps),frames=(int)Math.ceil(seconds*fps);
            try(BufferedWriter out=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file),StandardCharsets.UTF_8),65536)) {
                out.write("{\"format\":\"keyflaw.physics.keyframes\",\"version\":2,\"fps\":"+fps+",\"durationSeconds\":"+Double.toString(seconds));
                out.write(",\"coordinateSpace\":\"composition-pixels\",\"nativeProjectBake\":false,\"frames\":[");
                for(int frame=0;frame<=frames;frame++) {
                    if(cancel.cancelled())throw new Exception("Bake cancelled");
                    if(frame>0)out.write(",");
                    out.write("{\"frame\":"+frame+",\"timeMs\":"+Math.round(frame*1000.0/fps)+",\"bodies\":[");
                    for(int i=0;i<state.size();i++){if(i>0)out.write(",");Body b=state.get(i);out.write("{\"id\":"+JSONObject.quote(b.targetLayerId==null?"":b.targetLayerId)+",\"x\":"+b.x+",\"y\":"+b.y+"}");}
                    out.write("]}");
                    if(frame<frames)simulateStep(state,1f/fps,compositionWidth,compositionHeight,compositionHeight,gravity,bounce,linked,linkDistance);
                    if(frame%Math.max(1,fps*2)==0){out.flush();progress.update(frame,frames);}
                }
                out.write("]}");out.flush();
            }
        }

        private boolean pointInsideBody(Body body,float x,float y) {
            float[] polygon=worldPolygon(body);
            if(polygon==null||polygon.length<6)return false;
            boolean inside=false;
            int count=polygon.length/2;
            for(int i=0,j=count-1;i<count;j=i++) {
                float xi=polygon[i*2],yi=polygon[i*2+1],xj=polygon[j*2],yj=polygon[j*2+1];
                boolean crosses=(yi>y)!=(yj>y);
                if(crosses&&x<(xj-xi)*(y-yi)/(yj-yi+0.000001f)+xi)inside=!inside;
            }
            return inside;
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
                    if(handToolEnabled){dragging=true;dragLastX=px;dragLastY=py;dragLastTime=System.nanoTime();}
                    status.setText(selectedSummary());invalidate();
                }
                return true;
            }
            if(e.getAction()==android.view.MotionEvent.ACTION_MOVE&&dragging&&selected>=0){
                Body b=bodies.get(selected);float px=(sx-fitLeft)/Math.max(.0001f,fitScale),py=(sy-fitTop)/Math.max(.0001f,fitScale);
                b.x=Math.max(b.halfW,Math.min(compW-b.halfW,px));b.y=Math.max(b.halfH,Math.min(compH-b.halfH,py));
                long now=System.nanoTime();float dt=Math.max(.001f,(now-dragLastTime)/1e9f);b.vx=(b.x-dragLastX)/dt;b.vy=(b.y-dragLastY)/dt;dragLastX=b.x;dragLastY=b.y;dragLastTime=now;invalidate();return true;
            }
            if(e.getAction()==android.view.MotionEvent.ACTION_UP&&dragging){dragging=false;invalidate();return true;}
            return true;
        }
    }

}