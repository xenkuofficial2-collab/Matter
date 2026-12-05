package com.ryn.keyflaw.plugins;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.BufferedWriter;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Built-in plugin hub and first native plugin. */
public final class PluginsActivity extends Activity {
    private LinearLayout root;
    private PhysicsView world;
    private TextView status;
    private EditText duration;
    private boolean editor;
    private volatile Thread exportThread;
    private volatile Thread nativeBakeThread;
    private volatile boolean cancelExport;
    private Button undoNativeButton;
    private LinearLayout layerRows;
    private TextView layerCountLabel;
    private List<MatterMotionBridge.ProjectLayer> projectLayers = new ArrayList<>();
    private final Set<String> activeLayerIds = new LinkedHashSet<>();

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
        p.setPadding(dp(15), dp(13), dp(15), dp(13));
        p.setBackground(rounded(0xff171f2b, 22, 0xff273448));
        return p;
    }
    private Button action(String s, Runnable r) {
        Button b = new Button(this); b.setText(s); b.setAllCaps(false);
        b.setTextColor(0xfff7f4f1); b.setTextSize(13); b.setPadding(dp(16), dp(7), dp(16), dp(7));
        b.setMinHeight(dp(44)); b.setBackground(rounded(0xff34445c, 28, 0xff536681));
        b.setStateListAnimator(null); b.setOnClickListener(v -> r.run()); return b;
    }
    private void page(String title, String subtitle) {
        root = new LinearLayout(this); root.setOrientation(1);
        root.setPadding(dp(18),dp(18),dp(18),dp(24)); root.setBackgroundColor(0xff0b0f16);
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        scroll.setClipToPadding(false); scroll.addView(root,new ScrollView.LayoutParams(-1,-2)); setContentView(scroll);
        TextView h=label(title,27,0xfff7e8de); h.setTypeface(null,1); root.addView(h);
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
    private void home() {
        editor=false;
        page("Plugins","Tools that connect directly to your open Keyflaw project.");
        LinearLayout card=panel();
        TextView eyebrow=label("BUILT-IN PLUGIN  ·  ENABLED",10,0xffe3b9a7);eyebrow.setTypeface(null,1);card.addView(eyebrow);
        TextView name=label("Matter Motion",22,0xfffff7f1);name.setTypeface(null,1);
        LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.topMargin=dp(5);card.addView(name,np);
        card.addView(label("2D physics for the layers in your active composition. Select layers, preview motion, then bake a simplified animation back into Keyflaw.",13,0xffb7c2d0));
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
        editor=true;
        projectLayers=MatterMotionBridge.projectLayers();
        activeLayerIds.clear();
        for(String id: MatterMotionBridge.selectedLayerIds()) activeLayerIds.add(id);
        if(activeLayerIds.isEmpty() && projectLayers.size()==1) activeLayerIds.add(projectLayers.get(0).id);

        page("Matter Motion","Select real project layers. The preview starts empty when no project layers are connected.");
        LinearLayout stage=panel();
        TextView stageTitle=label("LIVE MOTION PREVIEW",10,0xffd2a18e);stageTitle.setTypeface(null,1);stageTitle.setLetterSpacing(.12f);stage.addView(stageTitle);
        world=new PhysicsView(this);
        world.setProjectLayers(activeProjectLayers());
        LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(-1,dp(250));wp.topMargin=dp(10);
        stage.addView(world,wp);
        root.addView(stage);

        section("YOUR PROJECT LAYERS");
        LinearLayout layersPanel=panel();
        layerCountLabel=label("",12,0xffbec8d5);layersPanel.addView(layerCountLabel);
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
        SeekBar timeline=new SeekBar(this);timeline.setMax(360);timeline.setProgress(0);
        timeline.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffd6a38d));
        timeline.setThumbTintList(android.content.res.ColorStateList.valueOf(0xfff2d6c6));
        timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int n,boolean u){if(u){world.previewAtFrame(n);timelineLabel.setText(String.format(java.util.Locale.US,"Preview  %.2f s",n/60.0));}}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        playback.addView(timeline);
        LinearLayout playRow=new LinearLayout(this);playRow.setOrientation(0);
        playRow.addView(action("Play / pause",()->{world.running=!world.running;status.setText(world.running?"Playing":"Paused");world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        playRow.addView(action("Reset",()->{world.reset();status.setText("Preview reset");}),new LinearLayout.LayoutParams(0,-2,1));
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
        modifiers.addView(animatorRow);
        LinearLayout options=new LinearLayout(this);options.setOrientation(0);
        options.addView(action("Toggle sensor",()->{world.toggleSelectedSensor();status.setText(world.selectedSummary());}),new LinearLayout.LayoutParams(0,-2,1));
        options.addView(action("Link bodies",()->{world.toggleLink();status.setText(world.linkEnabled?"Link enabled":"Link disabled");}),new LinearLayout.LayoutParams(0,-2,1));
        modifiers.addView(options);
        root.addView(modifiers);

        section("PHYSICS");
        LinearLayout physics=panel();
        SeekBar g=new SeekBar(this);g.setMax(200);g.setProgress(100);
        g.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffd6a38d));
        g.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean u){world.gravity=n*9.8f;}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
        physics.addView(label("Gravity",12,0xffdce4ed));physics.addView(g);
        SeekBar e=new SeekBar(this);e.setMax(100);e.setProgress(65);
        e.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffd6a38d));
        e.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean u){world.bounce=n/100f;}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
        physics.addView(label("Bounce",12,0xffdce4ed));physics.addView(e);
        LinearLayout selectors=new LinearLayout(this);selectors.setOrientation(0);
        Spinner modes=new Spinner(this);modes.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Dynamic","Static","Sleeping","Kinematic","Inactive"}));
        modes.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){world.mode=p;if(world.selected>=0)world.bodies.get(world.selected).mode=p;}});
        selectors.addView(modes,new LinearLayout.LayoutParams(0,-2,1));
        Spinner groups=new Spinner(this);String[] gs={"Group 1","Group 2","Group 3","Group 4","Group 5","Group 6","Group 7","Group 8"};
        groups.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,gs));
        groups.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){world.group=p+1;if(world.selected>=0)world.bodies.get(world.selected).group=p+1;}});
        selectors.addView(groups,new LinearLayout.LayoutParams(0,-2,1));physics.addView(selectors);
        root.addView(physics);

        section("SMART BAKE");
        LinearLayout bake=panel();
        bake.addView(label("Only meaningful motion changes become native keys. Straight sections are simplified instead of creating a key on every frame.",12,0xffb8c3d1));
        duration=new EditText(this);duration.setSingleLine(true);duration.setText("3");
        duration.setTextColor(0xffffffff);duration.setHint("Duration in seconds");duration.setInputType(8194);
        duration.setBackground(rounded(0xff101722,18,0xff38475d));duration.setPadding(dp(14),dp(10),dp(14),dp(10));
        LinearLayout.LayoutParams dpParams=new LinearLayout.LayoutParams(-1,dp(48));dpParams.topMargin=dp(10);bake.addView(duration,dpParams);
        TextView smart=label("SMART REDUCTION  ·  ON",10,0xffffd9c8);smart.setTypeface(null,1);
        smart.setPadding(dp(12),dp(8),dp(12),dp(8));smart.setBackground(rounded(0xff3d2d31,20,0xff805a51));
        LinearLayout.LayoutParams smartP=new LinearLayout.LayoutParams(-2,-2);smartP.topMargin=dp(9);bake.addView(smart,smartP);
        undoNativeButton=action("Undo last bake",this::undoNative);undoNativeButton.setEnabled(MatterMotionBridge.hasNativeUndo());
        LinearLayout bakeRow=new LinearLayout(this);bakeRow.setOrientation(0);
        bakeRow.addView(action("Bake to selected layers",this::bakeNative),new LinearLayout.LayoutParams(0,-2,1));
        bakeRow.addView(action("Cancel",this::cancelBake),new LinearLayout.LayoutParams(0,-2,1));
        bake.addView(bakeRow);bake.addView(undoNativeButton);
        root.addView(bake);
        root.addView(action("Back to plugins",this::home));
        root.addView(action("Return to Keyflaw editor",this::finish));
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
            layerCountLabel.setText("0 project layers connected");
            TextView none=label("No visible project layers detected. Reopen this panel after loading a composition.",12,0xffabb8c7);
            none.setPadding(dp(8),dp(12),dp(8),dp(12));layerRows.addView(none);
            world.setProjectLayers(new ArrayList<>());
            return;
        }
        layerCountLabel.setText(activeLayerIds.size()+" of "+projectLayers.size()+" layers active");
        for(MatterMotionBridge.ProjectLayer layer:projectLayers) {
            boolean active=activeLayerIds.contains(layer.id);
            LinearLayout row=new LinearLayout(this);row.setOrientation(0);row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12),dp(9),dp(10),dp(9));row.setBackground(rounded(active?0xff283344:0xff111925,18,active?0xff806253:0xff263448));
            LinearLayout textCol=new LinearLayout(this);textCol.setOrientation(1);
            TextView title=label(layer.name,14,active?0xfffff4ed:0xffd3dbe5);title.setTypeface(null,1);
            TextView id=label(layer.id,9,0xff8292a6);textCol.addView(title);textCol.addView(id);
            row.addView(textCol,new LinearLayout.LayoutParams(0,-2,1));
            TextView mark=label(active?"✓":"+",18,active?0xfff6d8c8:0xffaab8c8);mark.setGravity(android.view.Gravity.CENTER);
            mark.setBackground(rounded(active?0xffa46f5d:0xff29384b,24,0xff6e7e91));
            LinearLayout.LayoutParams markP=new LinearLayout.LayoutParams(dp(34),dp(34));row.addView(mark,markP);
            row.setOnClickListener(v->{if(activeLayerIds.contains(layer.id))activeLayerIds.remove(layer.id);else activeLayerIds.add(layer.id);refreshProjectLayerRows();});
            LinearLayout.LayoutParams rowP=new LinearLayout.LayoutParams(-1,-2);rowP.bottomMargin=dp(7);layerRows.addView(row,rowP);
        }
        world.setProjectLayers(activeProjectLayers());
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
            final double seconds=Double.parseDouble(duration.getText().toString().trim());
            if(!(seconds>0)||Double.isInfinite(seconds)||Double.isNaN(seconds)||seconds*60.0>Integer.MAX_VALUE)throw new IllegalArgumentException("Enter a valid positive duration");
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
        if(nativeBakeThread!=null&&nativeBakeThread.isAlive()){status.setText("A native bake is already running");return;}
        if(MatterMotionBridge.hasNativeUndo()){status.setText("Undo the previous bake before creating another");return;}
        try {
            final List<String> selected=world.targetLayerIds();
            final int count=selected.size();
            if(count==0)throw new IllegalStateException("Choose one or more real project layers above before baking");
            final int compWidth=MatterMotionBridge.compositionWidth(),compHeight=MatterMotionBridge.compositionHeight();
            if(compWidth<=0||compHeight<=0)throw new IllegalStateException("The active composition dimensions are unavailable");
            final double seconds=Double.parseDouble(duration.getText().toString().trim());
            if(!(seconds>0)||Double.isInfinite(seconds)||Double.isNaN(seconds)||seconds*60.0>Integer.MAX_VALUE)throw new IllegalArgumentException("Enter a valid positive duration");
            final int frames=(int)Math.ceil(seconds*60.0),samples=frames+1;
            long estimate=(long)samples*count*12L;
            Runtime runtime=Runtime.getRuntime();
            long available=runtime.maxMemory()-runtime.totalMemory()+runtime.freeMemory();
            if(estimate>available/2L)throw new IllegalStateException("This bake needs more memory than is safely available. Try a shorter duration or fewer layers.");
            world.reset();world.running=false;
            final List<Body> initial=world.copyBodies();
            final int width=Math.max(1,world.getWidth()),height=Math.max(1,world.getHeight());
            final float floor=height-dp(22),g=world.gravity,e=world.bounce,linkDistance=world.linkDistance;
            final boolean linked=world.linkEnabled;
            final String[] layerIds=selected.toArray(new String[0]);
            cancelExport=false;
            status.setText("Simulating motion · "+count+" layers");
            nativeBakeThread=new Thread(()->{
                try {
                    long[] rawTimes=new long[samples];
                    float[][] rawX=new float[count][samples],rawY=new float[count][samples];
                    List<Body> state=new ArrayList<>();for(Body body:initial)state.add(body.copy());
                    for(int frame=0;frame<samples;frame++){
                        if(cancelExport)throw new Exception("Bake cancelled");
                        rawTimes[frame]=Math.round(frame*1000.0/60.0);
                        for(int body=0;body<count;body++){
                            rawX[body][frame]=state.get(body).x*compWidth;
                            rawY[body][frame]=state.get(body).y*compHeight;
                        }
                        if(frame<frames)world.simulateStep(state,1f/60f,width,height,floor,g,e,linked,linkDistance);
                        if(frame%120==0){final int current=frame;runOnUiThread(()->{if(!cancelExport)status.setText("Simulating motion · "+current+" / "+frames);});}
                    }
                    if(cancelExport)throw new Exception("Bake cancelled");
                    float tolerance=Math.max(2.0f,Math.max(compWidth,compHeight)*0.0012f);
                    int[] keep=reduceKeyframes(rawTimes,rawX,rawY,tolerance);
                    long[] times=new long[keep.length];
                    float[][] xs=new float[count][keep.length],ys=new float[count][keep.length];
                    for(int k=0;k<keep.length;k++){
                        int source=keep[k];times[k]=rawTimes[source];
                        for(int body=0;body<count;body++){xs[body][k]=rawX[body][source];ys[body][k]=rawY[body][source];}
                    }
                    final int reducedCount=keep.length;
                    runOnUiThread(()->{
                        if(cancelExport){status.setText("Bake cancelled");return;}
                        status.setText("Writing "+reducedCount+" smart keys per layer · from "+samples+" samples");
                    });
                    if(cancelExport)throw new Exception("Bake cancelled");
                    runOnUiThread(()->{
                        if(cancelExport){status.setText("Bake cancelled");return;}
                        try {
                            int baked=MatterMotionBridge.bakeNative(layerIds,times,xs,ys);
                            status.setText("Baked "+baked+" layer(s) with "+reducedCount+" smart keys each (from "+samples+" samples)");
                            if(undoNativeButton!=null)undoNativeButton.setEnabled(true);
                            Toast.makeText(this,"Motion baked to the selected layers with redundant keys removed. Undo is available here.",Toast.LENGTH_LONG).show();
                        } catch(Exception ex) { status.setText("Native bake failed: "+ex.getMessage()); }
                    });
                } catch(Exception ex) {
                    runOnUiThread(()->status.setText(cancelExport?"Bake cancelled":"Native bake failed: "+ex.getMessage()));
                }
            },"MatterMotionNativeBake");
            nativeBakeThread.start();
        } catch(Exception ex) { status.setText("Native bake unavailable: "+ex.getMessage()); }
    }

    /** Ramer-Douglas-Peucker simplification measured across every selected layer. */
    private int[] reduceKeyframes(long[] times,float[][] xs,float[][] ys,float tolerance) {
        int n=times.length;
        if(n<=2)return n==1?new int[]{0}:new int[]{0,n-1};
        boolean[] keep=new boolean[n];keep[0]=true;keep[n-1]=true;
        ArrayDeque<int[]> work=new ArrayDeque<>();work.push(new int[]{0,n-1});
        while(!work.isEmpty()){
            int[] segment=work.pop();int start=segment[0],end=segment[1];
            long span=times[end]-times[start];if(span<=0)continue;
            float maxError=tolerance;int split=-1;
            for(int frame=start+1;frame<end;frame++){
                float t=(times[frame]-times[start])/(float)span;
                float error=0f;
                for(int body=0;body<xs.length;body++){
                    float px=xs[body][start]+(xs[body][end]-xs[body][start])*t;
                    float py=ys[body][start]+(ys[body][end]-ys[body][start])*t;
                    float dx=xs[body][frame]-px,dy=ys[body][frame]-py;
                    error=Math.max(error,(float)Math.sqrt(dx*dx+dy*dy));
                    if(error>maxError)break;
                }
                if(error>maxError){maxError=error;split=frame;}
            }
            if(split>start&&split<end){keep[split]=true;work.push(new int[]{start,split});work.push(new int[]{split,end});}
        }
        int count=0;for(boolean value:keep)if(value)count++;
        int[] indexes=new int[count];int out=0;
        for(int i=0;i<n;i++)if(keep[i])indexes[out++]=i;
        return indexes;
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
        float x,y,vx,vy,r,sx,sy,animatorTime;boolean box,sensor,collided;int mode,group,animatorMask;String targetLayerId,targetLayerName;
        Body(float x,float y,float r,boolean box,int mode,int group){this.x=x;this.y=y;this.r=r;this.box=box;this.mode=mode;this.group=group;sx=x;sy=y;}
        Body copy(){Body b=new Body(x,y,r,box,mode,group);b.vx=vx;b.vy=vy;b.sx=sx;b.sy=sy;b.sensor=sensor;b.targetLayerId=targetLayerId;b.targetLayerName=targetLayerName;b.animatorMask=animatorMask;b.animatorTime=animatorTime;return b;}
    }
    private final class PhysicsView extends View {
        final Paint p=new Paint(3);final List<Body> bodies=new ArrayList<>();
        boolean running=true,showMarkers=true,linkEnabled=false,dragging=false;
        float gravity=980,bounce=.65f,linkDistance,dragLastX,dragLastY;int mode=0,group=1,selected=-1;long last,dragLastTime;double acc,time;
        PhysicsView(Context c){super(c);setBackgroundColor(0xff121a26);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        void setProjectLayers(List<MatterMotionBridge.ProjectLayer> layers){
            bodies.clear();selected=-1;time=0;acc=0;last=0;
            int cw=Math.max(1,MatterMotionBridge.compositionWidth()),ch=Math.max(1,MatterMotionBridge.compositionHeight());
            int index=0;
            for(MatterMotionBridge.ProjectLayer layer:layers){
                float x=layer.x>=0f&&layer.x<=1f?layer.x:layer.x/cw;
                float y=layer.y>=0f&&layer.y<=1f?layer.y:layer.y/ch;
                if(Math.abs(layer.x)<.001f&&Math.abs(layer.y)<.001f){x=.5f+(index%3)*.08f;y=.45f+(index/3)*.08f;}
                x=Math.max(.08f,Math.min(.92f,x));y=Math.max(.10f,Math.min(.78f,y));
                Body body=new Body(x,y,dp(19),false,0,1+(index%3));
                body.targetLayerId=layer.id;body.targetLayerName=layer.name;body.sx=x;body.sy=y;
                bodies.add(body);index++;
            }
            running=true;invalidate();
        }
        List<String> targetLayerIds(){
            List<String> ids=new ArrayList<>();
            for(Body body:bodies)if(body.targetLayerId!=null&&!ids.contains(body.targetLayerId))ids.add(body.targetLayerId);
            return ids;
        }
        void add(boolean box){bodies.add(new Body(.2f+(bodies.size()%5)*.12f,.12f,dp(box?23:17),box,mode,group));invalidate();}
        void reset(){for(Body b:bodies){b.x=b.sx;b.y=b.sy;b.vx=0;b.vy=0;b.collided=false;}time=0;acc=0;last=0;invalidate();}
        void previewAtFrame(int frame){reset();running=false;int w=Math.max(1,getWidth()),h=Math.max(1,getHeight());float floor=h-dp(22);for(int i=0;i<frame;i++)simulateStep(bodies,1f/60f,w,h,floor,gravity,bounce,linkEnabled,linkDistance);time=frame/60.0;invalidate();}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight(),floor=h-dp(22);p.setColor(0xff526174);p.setStrokeWidth(dp(2));c.drawLine(dp(8),floor,w-dp(8),floor,p);
            if(running){long now=System.nanoTime();if(last!=0)acc+=Math.min(.05,(now-last)/1e9);last=now;int n=0;while(acc>=1.0/60&&n++<5){step(1f/60,w,floor);acc-=1.0/60;}postInvalidateOnAnimation();}else last=0;
            if(bodies.isEmpty()){
                p.setColor(0xff9eabbc);p.setTextSize(dp(13));p.setTextAlign(Paint.Align.CENTER);
                c.drawText("Select project layers below",w/2f,h/2f,p);p.setTextAlign(Paint.Align.LEFT);
            }
            for(int i=0;i<bodies.size();i++){
                Body b=bodies.get(i);float x=b.x*w,y=b.y*h;
                p.setStyle(Paint.Style.FILL);
                p.setColor(b.sensor?0xffc28add:(b.group==1?0xffd5a18a:b.group==2?0xff9bb9cf:0xffb5a4d8));
                if(b.box)c.drawRoundRect(new RectF(x-b.r,y-b.r,x+b.r,y+b.r),dp(10),dp(10),p);
                else c.drawCircle(x,y,b.r,p);
                p.setTextSize(dp(10));p.setTextAlign(Paint.Align.CENTER);p.setColor(0xff18202b);
                c.drawText("L"+(i+1),x,y+dp(4),p);
                if(b.targetLayerName!=null&&!b.targetLayerName.isEmpty()){
                    p.setTextSize(dp(10));p.setColor(0xffe3e8ef);
                    String display=b.targetLayerName.length()>18?b.targetLayerName.substring(0,17)+"…":b.targetLayerName;
                    c.drawText(display,x,Math.min(h-dp(6),y+b.r+dp(16)),p);
                }
                p.setTextAlign(Paint.Align.LEFT);
                if(i==selected){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(0xffffe3d5);c.drawCircle(x,y,b.r+dp(6),p);p.setStyle(Paint.Style.FILL);}
                if(showMarkers&&b.collided){p.setColor(0xffffd166);p.setStrokeWidth(dp(2));c.drawLine(x-dp(7),y-dp(7),x+dp(7),y+dp(7),p);c.drawLine(x-dp(7),y+dp(7),x+dp(7),y-dp(7),p);}
            }
            if(linkEnabled&&bodies.size()>1){Body a=bodies.get(0),b=bodies.get(1);p.setColor(0xff7ce0b2);p.setStrokeWidth(dp(2));p.setStyle(Paint.Style.STROKE);c.drawLine(a.x*w,a.y*h,b.x*w,b.y*h,p);p.setStyle(Paint.Style.FILL);}
            p.setColor(0xffb9c6d5);p.setTextSize(dp(10));c.drawText(String.format(java.util.Locale.US,"%.2f s · %d project layers",time,bodies.size()),dp(12),dp(20),p);
        }
        void toggleSelectedSensor(){if(selected>=0&&selected<bodies.size()){bodies.get(selected).sensor=!bodies.get(selected).sensor;invalidate();}}
        void toggleLink(){linkEnabled=!linkEnabled;if(linkEnabled&&bodies.size()>1){Body a=bodies.get(0),b=bodies.get(1);float dx=(b.x-a.x)*getWidth(),dy=(b.y-a.y)*getHeight();linkDistance=(float)Math.sqrt(dx*dx+dy*dy);}invalidate();}
        String selectedSummary(){return selected<0?"Tap a body to select it":"Selected body "+(selected+1)+(bodies.get(selected).sensor?" · sensor":"");}
        void toggleAnimator(int bit){if(selected>=0&&selected<bodies.size()){Body b=bodies.get(selected);b.animatorMask^=bit;invalidate();}}
        String animatorSummary(){if(selected<0)return "Select a body first";int m=bodies.get(selected).animatorMask;StringBuilder out=new StringBuilder("Animator stack: ");if(m==0)return out.append("none").toString();if((m&1)!=0)out.append("Float ");if((m&2)!=0)out.append("Wiggle ");if((m&4)!=0)out.append("Orbit ");return out.toString().trim();}
        void step(float dt,float w,float floor){simulateStep(bodies,dt,w,Math.max(1,getHeight()),floor,gravity,bounce,linkEnabled,linkDistance);time+=dt;}
        List<Body> copyBodies(){List<Body> out=new ArrayList<>();for(Body b:bodies)out.add(b.copy());return out;}
        void writeBake(File file,double seconds,List<Body> state,int width,int height,float floor,float gravity,float bounce,boolean linked,float linkDistance,List<String> targets,int compWidth,int compHeight,int compFps,Progress progress,CancelCheck cancel)throws Exception{
            int frames=(int)Math.ceil(seconds*60.0);
            long estimated=(long)frames*Math.max(1,state.size())*150L+8192L;
            if(estimated>file.getParentFile().getUsableSpace())throw new Exception("Not enough free storage for this bake");
            try(BufferedWriter out=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file),StandardCharsets.UTF_8),65536)){
                out.write("{\"format\":\"keyflaw.physics.keyframes\",\"version\":2,\"fps\":60,\"durationSeconds\":");out.write(Double.toString(seconds));
                out.write(",\"composition\":{\"width\":"+compWidth+",\"height\":"+compHeight+",\"fps\":"+compFps+"},\"coordinateSpace\":\"composition-pixels\",\"nativeProjectBake\":false,\"selectedKeyflawLayers\":[");
                for(int i=0;i<targets.size();i++){if(i>0)out.write(",");out.write(JSONObject.quote(targets.get(i)));}
                out.write("],\"bodies\":[");
                for(int i=0;i<state.size();i++){if(i>0)out.write(",");Body b=state.get(i);out.write("{\"id\":\"body-"+(i+1)+"\",\"targetLayerId\":"+(b.targetLayerId==null?"null":JSONObject.quote(b.targetLayerId))+",\"shape\":\""+(b.box?"box":"circle")+"\",\"mode\":\""+new String[]{"dynamic","static","sleeping","kinematic","inactive"}[Math.max(0,Math.min(4,b.mode))]+"\",\"collisionGroup\":"+b.group+",\"sensor\":"+b.sensor+",\"animatorMask\":"+b.animatorMask+"}");}
                out.write("],\"frames\":[");
                for(int frame=0;frame<=frames;frame++){
                    if(cancel.cancelled())throw new Exception("Bake cancelled");
                    if(frame>0)out.write(",");
                    out.write("{\"frame\":"+frame+",\"timeMs\":"+Math.round(frame*1000.0/60.0)+",\"bodies\":[");
                    for(int i=0;i<state.size();i++){if(i>0)out.write(",");Body b=state.get(i);out.write("{\"id\":\"body-"+(i+1)+"\",\"targetLayerId\":"+(b.targetLayerId==null?"null":JSONObject.quote(b.targetLayerId))+",\"x\":"+Float.toString(b.x)+",\"y\":"+Float.toString(b.y)+",\"xPixels\":"+Float.toString(b.x*compWidth)+",\"yPixels\":"+Float.toString(b.y*compHeight)+",\"vx\":"+Float.toString(b.vx)+",\"vy\":"+Float.toString(b.vy)+",\"collision\":"+b.collided+"}");}
                    out.write("]}");
                    if(frame<frames)simulateStep(state,1f/60f,width,height,floor,gravity,bounce,linked,linkDistance);
                    if(frame%120==0){out.flush();progress.update(frame,frames);}
                }
                out.write("]}");out.flush();
            }
        }
        boolean immovable(Body b){return b.mode==1||b.mode==2||b.mode==3||b.mode==4;}
        void simulateStep(List<Body> state,float dt,float w,float h,float floor,float gravity,float bounce,boolean linked,float linkDistance){
            for(Body b:state){b.collided=false;b.animatorTime+=dt;if(b.mode==1||b.mode==2||b.mode==4)continue;if((b.animatorMask&1)!=0)b.vy+=(float)Math.sin(b.animatorTime*2.4f)*gravity*.20f*dt;if((b.animatorMask&2)!=0)b.vx+=(float)Math.sin(b.animatorTime*7.5f)*gravity*.08f*dt;if((b.animatorMask&4)!=0){float phase=b.animatorTime*1.6f;b.vx+=(float)Math.cos(phase)*gravity*.12f*dt;b.vy+=(float)Math.sin(phase)*gravity*.12f*dt;}if(b.mode==3){b.x+=b.vx*dt/Math.max(1,w);b.y+=b.vy*dt/Math.max(1,h);continue;}b.vy+=gravity*dt;b.x+=b.vx*dt/Math.max(1,w);b.y+=b.vy*dt/Math.max(1,h);float x=b.x*w,y=b.y*h;if(y+b.r>floor){y=floor-b.r;b.y=y/Math.max(1,h);b.vy=-Math.abs(b.vy)*bounce;b.vx*=.992f;}if(x<b.r){b.x=b.r/Math.max(1,w);b.vx=Math.abs(b.vx)*bounce;}if(x>w-b.r){b.x=(w-b.r)/Math.max(1,w);b.vx=-Math.abs(b.vx)*bounce;}}
            for(int i=0;i<state.size();i++)for(int j=i+1;j<state.size();j++){Body a=state.get(i),b=state.get(j);if(a.group!=b.group||a.mode==4||b.mode==4)continue;float dx=(b.x-a.x)*w,dy=(b.y-a.y)*h,ox,oy,nx,ny,penetration;
                if(a.box&&b.box){ox=a.r+b.r-Math.abs(dx);oy=a.r+b.r-Math.abs(dy);if(ox<=0||oy<=0)continue;if(ox<oy){nx=dx>=0?1:-1;ny=0;penetration=ox;}else{nx=0;ny=dy>=0?1:-1;penetration=oy;}}
                else{float d=(float)Math.sqrt(dx*dx+dy*dy),min=a.r+b.r;if(d<=0||d>=min)continue;nx=dx/d;ny=dy/d;penetration=min-d;}
                a.collided=true;b.collided=true;if(a.sensor||b.sensor)continue;boolean ma=!immovable(a),mb=!immovable(b);if(!ma&&!mb)continue;float push=penetration/(ma&&mb?2f:1f);if(ma){a.x-=nx*push/Math.max(1,w);a.y-=ny*push/Math.max(1,h);a.vx-=nx*2f*(1f+bounce);a.vy-=ny*2f*(1f+bounce);}if(mb){b.x+=nx*push/Math.max(1,w);b.y+=ny*push/Math.max(1,h);b.vx+=nx*2f*(1f+bounce);b.vy+=ny*2f*(1f+bounce);}}
            if(linked&&state.size()>1){Body a=state.get(0),b=state.get(1);float dx=(b.x-a.x)*w,dy=(b.y-a.y)*h,d=(float)Math.sqrt(dx*dx+dy*dy);if(d>0){float error=d-linkDistance,nx=dx/d,ny=dy/d,correction=error*.5f;if(!immovable(a)){a.x+=nx*correction/Math.max(1,w);a.y+=ny*correction/Math.max(1,h);}if(!immovable(b)){b.x-=nx*correction/Math.max(1,w);b.y-=ny*correction/Math.max(1,h);}}}
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e){float x=e.getX(),y=e.getY(),w=Math.max(1,getWidth()),h=Math.max(1,getHeight());if(e.getAction()==android.view.MotionEvent.ACTION_DOWN){float best=Float.MAX_VALUE;selected=-1;for(int i=0;i<bodies.size();i++){Body b=bodies.get(i);float dx=b.x*w-x,dy=b.y*h-y,d=(float)Math.sqrt(dx*dx+dy*dy);if(d<best&&d<b.r+dp(14)){best=d;selected=i;}}if(selected>=0){Body b=bodies.get(selected);b.mode=3;dragging=true;dragLastX=x;dragLastY=y;dragLastTime=System.nanoTime();status.setText(selectedSummary());invalidate();}return true;}if(e.getAction()==android.view.MotionEvent.ACTION_MOVE&&dragging&&selected>=0){Body b=bodies.get(selected);long now=System.nanoTime();float dt=Math.max(.001f,(now-dragLastTime)/1e9f);b.vx=(x-dragLastX)/dt;b.vy=(y-dragLastY)/dt;b.x=Math.max(b.r/w,Math.min((w-b.r)/w,x/w));b.y=Math.max(b.r/h,Math.min((h-b.r)/h,y/h));dragLastX=x;dragLastY=y;dragLastTime=now;invalidate();return true;}if(e.getAction()==android.view.MotionEvent.ACTION_UP&&dragging&&selected>=0){Body b=bodies.get(selected);b.mode=0;b.sx=b.x;b.sy=b.y;dragging=false;invalidate();return true;}return true;}
    }
}