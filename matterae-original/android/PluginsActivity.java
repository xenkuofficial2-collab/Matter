package com.ryn.keyflaw.plugins;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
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
import java.util.ArrayList;
import java.util.List;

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
    private Button action(String s, Runnable r) {
        Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setOnClickListener(v -> r.run()); return b;
    }
    private void page(String title, String subtitle) {
        root = new LinearLayout(this); root.setOrientation(1); root.setPadding(dp(18),dp(14),dp(18),dp(20)); root.setBackgroundColor(0xff10151d);
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.addView(root,new ScrollView.LayoutParams(-1,-2)); setContentView(scroll);
        TextView h=label(title,26,0xfff3f6fb); h.setTypeface(null,1); root.addView(h);
        TextView sub=label(subtitle,13,0xffaab6c5); LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(16);root.addView(sub,p);
    }
    private void section(String s) {
        TextView v=label(s,14,0xffdce5ef);v.setTypeface(null,1);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(14);p.bottomMargin=dp(6);root.addView(v,p);
    }
    @Override public void onCreate(Bundle b) { super.onCreate(b);getWindow().setStatusBarColor(0xff10151d);getWindow().setNavigationBarColor(0xff10151d);home(); }
    private void home() {
        editor=false;page("Plugins","Native extensions that run inside Keyflaw. Existing editor tools and Effect Suites remain unchanged.");
        section("INSTALLED");
        LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(14),dp(12),dp(14),dp(12));card.setBackgroundColor(0xff1b2532);
        TextView name=label("Matter Motion",19,0xffffffff);name.setTypeface(null,1);card.addView(name);
        card.addView(label("Physics editor · live preview · collision controls · native timeline bake + undo · streamed export",13,0xffbac6d4));
        TextView meta=label("BUILT-IN  ·  v0.1.0  ·  ENABLED",11,0xff77d6ad);LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);mp.topMargin=dp(8);card.addView(meta,mp);
        android.content.SharedPreferences prefs=getSharedPreferences("plugin-registry",MODE_PRIVATE);
        boolean enabled=prefs.getBoolean("matter-motion.enabled",true);
        Switch toggle=new Switch(this);toggle.setText("Matter Motion enabled");toggle.setTextColor(0xffe6edf5);toggle.setChecked(enabled);
        card.addView(label("ID: matter-motion  ·  Host API: 1.0  ·  Preview / sensors / constraints / keyframe export",11,0xff8fa2b7));
        card.addView(toggle);
        Button open=action("Open physics editor",this::physics);open.setEnabled(enabled);
        toggle.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("matter-motion.enabled",on).apply();open.setEnabled(on);});
        card.addView(open);root.addView(card);
        section("EXPORT QUALITY");
        android.content.SharedPreferences exportPrefs=getSharedPreferences("plugin-registry",MODE_PRIVATE);
        Switch qualitySwitch=new Switch(this);
        qualitySwitch.setText("High-quality video export");
        qualitySwitch.setTextColor(0xffe6edf5);
        qualitySwitch.setChecked(exportPrefs.getBoolean("export.high_quality",false));
        qualitySwitch.setOnCheckedChangeListener((v,on)->exportPrefs.edit().putBoolean("export.high_quality",on).apply());
        root.addView(qualitySwitch);
        root.addView(label("Raises H.264 export bitrate without changing composition resolution or frame rate. Files will be larger; encoder limits still apply.",12,0xffaab6c5));
        section("LIVE KEYFLAW PROJECT");
        root.addView(label(MatterMotionBridge.compositionSummary(),13,0xffaab6c5));
        root.addView(label(MatterMotionBridge.selectionSummary(),13,0xffaab6c5));
        section("PLUGIN HOST");root.addView(label("Built-in plugins use a versioned host bridge. External code packages are not executed automatically. Uses Keyflaw's existing keyframe importer; a plugin-level rollback is available for the latest bake.",13,0xffaab6c5));
        root.addView(action("Back to Keyflaw",this::finish));
    }
    private void physics() {
        editor=true;page("Matter Motion","Live 2D preview · fixed 60 Hz simulation · adjustable body modes and collision groups.");
        world=new PhysicsView(this);world.bindSelectedLayers(MatterMotionBridge.selectedLayerIds());world.setMinimumHeight(dp(270));root.addView(world,new LinearLayout.LayoutParams(-1,dp(290)));
        status=label("Ready · 60 Hz fixed timestep",12,0xffaab6c5);root.addView(status);
        section("PHYSICS TIMELINE · 60 FPS");
        TextView timelineLabel=label("Frame 0 · 0.00 s",12,0xffaab6c5);root.addView(timelineLabel);
        SeekBar timeline=new SeekBar(this);timeline.setMax(600);timeline.setProgress(0);
        timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean u){if(u){world.previewAtFrame(n);timelineLabel.setText("Frame "+n+" · "+String.format(java.util.Locale.US,"%.2f s",n/60.0));}}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
        root.addView(timeline);
        root.addView(action("Bake into Keyflaw native timeline",this::bakeNative));
        undoNativeButton=action("Undo last plugin bake",this::undoNative);undoNativeButton.setEnabled(MatterMotionBridge.hasNativeUndo());root.addView(undoNativeButton);
        LinearLayout row=new LinearLayout(this);row.setOrientation(0);
        row.addView(action("Play / pause",()->{world.running=!world.running;status.setText(world.running?"Simulating":"Paused");world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));
        row.addView(action("Reset",()->{world.reset();status.setText("Reset");}),new LinearLayout.LayoutParams(0,-2,1));root.addView(row);
        row=new LinearLayout(this);row.setOrientation(0);
        row.addView(action("+ Ball",()->world.add(false)),new LinearLayout.LayoutParams(0,-2,1));
        row.addView(action("+ Box",()->world.add(true)),new LinearLayout.LayoutParams(0,-2,1));root.addView(row);
        row=new LinearLayout(this);row.setOrientation(0);
        row.addView(action("Toggle sensor",()->{world.toggleSelectedSensor();status.setText(world.selectedSummary());}),new LinearLayout.LayoutParams(0,-2,1));
        row.addView(action("Distance link",()->{world.toggleLink();status.setText(world.linkEnabled?"Distance link enabled":"Distance link disabled");}),new LinearLayout.LayoutParams(0,-2,1));
        row.addView(action("Markers",()->{world.showMarkers=!world.showMarkers;world.invalidate();}),new LinearLayout.LayoutParams(0,-2,1));root.addView(row);
        root.addView(action("Bind selected Keyflaw layers to bodies",()->{int count=world.bindSelectedLayers(MatterMotionBridge.selectedLayerIds());status.setText("Bound "+count+" selected Keyflaw layer(s) to physics bodies");}));
        section("ANIMATOR STACK");
        root.addView(label("Select a body, then stack procedural motion layers. These modifiers are deterministic and are included in preview and bake.",12,0xffaab6c5));
        LinearLayout animatorRow=new LinearLayout(this);animatorRow.setOrientation(0);
        animatorRow.addView(action("Float",()->{if(world.selected>=0){world.toggleAnimator(1);status.setText(world.animatorSummary());}}),new LinearLayout.LayoutParams(0,-2,1));
        animatorRow.addView(action("Wiggle",()->{if(world.selected>=0){world.toggleAnimator(2);status.setText(world.animatorSummary());}}),new LinearLayout.LayoutParams(0,-2,1));
        animatorRow.addView(action("Orbit",()->{if(world.selected>=0){world.toggleAnimator(4);status.setText(world.animatorSummary());}}),new LinearLayout.LayoutParams(0,-2,1));root.addView(animatorRow);
        root.addView(label("Tap a body to select it. Animator buttons toggle layers on that body; multiple layers can be combined.",11,0xff8fa2b7));
        section("GRAVITY");SeekBar g=new SeekBar(this);g.setMax(200);g.setProgress(100);g.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean u){world.gravity=n*9.8f;}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});root.addView(g);
        section("BOUNCE");SeekBar e=new SeekBar(this);e.setMax(100);e.setProgress(65);e.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean u){world.bounce=n/100f;}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});root.addView(e);
        row=new LinearLayout(this);row.setOrientation(0);
        Spinner modes=new Spinner(this);modes.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Dynamic","Static","Sleeping","Kinematic","Inactive"}));modes.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){world.mode=p;}});row.addView(modes,new LinearLayout.LayoutParams(0,-2,1));
        Spinner groups=new Spinner(this);String[] gs={"Group 1","Group 2","Group 3","Group 4","Group 5","Group 6","Group 7","Group 8"};groups.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,gs));groups.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){world.group=p+1;}});row.addView(groups,new LinearLayout.LayoutParams(0,-2,1));root.addView(row);
        section("BAKE RANGE");duration=new EditText(this);duration.setSingleLine(true);duration.setText("10");duration.setTextColor(0xffffffff);duration.setHint("Duration in seconds — no fixed frame cap");duration.setInputType(8194);root.addView(duration);
        LinearLayout exportRow=new LinearLayout(this);exportRow.setOrientation(0);
        exportRow.addView(action("Export keyframes",this::export),new LinearLayout.LayoutParams(0,-2,1));
        exportRow.addView(action("Cancel bake",this::cancelBake),new LinearLayout.LayoutParams(0,-2,1));root.addView(exportRow);
        root.addView(action("Back to plugins",this::home));
        root.addView(action("Return to Keyflaw editor",this::finish));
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
        if(exportThread!=null&&exportThread.isAlive()){status.setText("Wait for the interchange export to finish");return;}
        if(nativeBakeThread!=null&&nativeBakeThread.isAlive()){status.setText("A native bake is already running");return;}
        if(MatterMotionBridge.hasNativeUndo()){status.setText("Undo the previous native bake before creating another");return;}
        try {
            final List<String> selected=MatterMotionBridge.selectedLayerIds();
            final int count=Math.min(selected.size(),world.bodies.size());
            if(count==0)throw new IllegalStateException("Select one or more Keyflaw layers before baking");
            final int compWidth=MatterMotionBridge.compositionWidth(),compHeight=MatterMotionBridge.compositionHeight();
            if(compWidth<=0||compHeight<=0)throw new IllegalStateException("The active composition dimensions are unavailable");
            final double seconds=Double.parseDouble(duration.getText().toString().trim());
            if(!(seconds>0)||Double.isInfinite(seconds)||Double.isNaN(seconds)||seconds*60.0>Integer.MAX_VALUE)throw new IllegalArgumentException("Enter a valid positive duration");
            final int frames=(int)Math.ceil(seconds*60.0),samples=frames+1;
            long estimate=(long)samples*count*512L;
            Runtime runtime=Runtime.getRuntime();
            long available=runtime.maxMemory()-runtime.totalMemory()+runtime.freeMemory();
            if(estimate>available/2L)throw new IllegalStateException("This native bake needs more memory than is safely available. Use the streaming JSON export for this duration.");
            world.reset();world.running=false;
            final List<Body> initial=world.copyBodies();
            final int width=Math.max(1,world.getWidth()),height=Math.max(1,world.getHeight());
            final float floor=height-dp(22),g=world.gravity,e=world.bounce,linkDistance=world.linkDistance;
            final boolean linked=world.linkEnabled;
            final String[] layerIds=selected.subList(0,count).toArray(new String[0]);
            cancelExport=false;status.setText("Simulating "+samples+" native keyframes for "+count+" layer(s)");
            nativeBakeThread=new Thread(()->{
                try {
                    long[] times=new long[samples];float[][] xs=new float[count][samples],ys=new float[count][samples];
                    List<Body> state=new ArrayList<>();for(Body b:initial)state.add(b.copy());
                    for(int frame=0;frame<samples;frame++){
                        if(cancelExport)throw new Exception("Bake cancelled");
                        times[frame]=Math.round(frame*1000.0/60.0);
                        for(int body=0;body<count;body++){xs[body][frame]=state.get(body).x*compWidth;ys[body][frame]=state.get(body).y*compHeight;}
                        if(frame<frames)world.simulateStep(state,1f/60f,width,height,floor,g,e,linked,linkDistance);
                        if(frame%120==0){final int current=frame;runOnUiThread(()->{if(!cancelExport)status.setText("Preparing native keyframes "+current+" / "+frames);});}
                    }
                    if(cancelExport)throw new Exception("Bake cancelled");
                    runOnUiThread(()->{
                        if(cancelExport){status.setText("Native bake cancelled");return;}
                        try {
                            int baked=MatterMotionBridge.bakeNative(layerIds,times,xs,ys);
                            status.setText("Baked native position/rotation tracks to "+baked+" Keyflaw layer(s)");
                            if(undoNativeButton!=null)undoNativeButton.setEnabled(true);
                            Toast.makeText(this,"Native Keyflaw timeline updated. Plugin-level undo is available here.",Toast.LENGTH_LONG).show();
                        } catch(Exception ex) { status.setText("Native bake failed: "+ex.getMessage()); }
                    });
                } catch(Exception ex) {
                    runOnUiThread(()->status.setText(cancelExport?"Native bake cancelled":"Native bake failed: "+ex.getMessage()));
                }
            },"MatterMotionNativeBake");
            nativeBakeThread.start();
        } catch(Exception ex) { status.setText("Native bake unavailable: "+ex.getMessage()); }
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
        float x,y,vx,vy,r,sx,sy,animatorTime;boolean box,sensor,collided;int mode,group,animatorMask;String targetLayerId;
        Body(float x,float y,float r,boolean box,int mode,int group){this.x=x;this.y=y;this.r=r;this.box=box;this.mode=mode;this.group=group;sx=x;sy=y;}
        Body copy(){Body b=new Body(x,y,r,box,mode,group);b.vx=vx;b.vy=vy;b.sx=sx;b.sy=sy;b.sensor=sensor;b.targetLayerId=targetLayerId;b.animatorMask=animatorMask;b.animatorTime=animatorTime;return b;}
    }
    private final class PhysicsView extends View {
        final Paint p=new Paint(3);final List<Body> bodies=new ArrayList<>();
        boolean running=true,showMarkers=true,linkEnabled=false,dragging=false;
        float gravity=980,bounce=.65f,linkDistance,dragLastX,dragLastY;int mode=0,group=1,selected=-1;long last,dragLastTime;double acc,time;
        PhysicsView(Context c){super(c);setBackgroundColor(0xff151e29);bodies.add(new Body(.28f,.25f,dp(18),false,0,1));bodies.add(new Body(.58f,.12f,dp(24),true,0,1));bodies.add(new Body(.72f,.38f,dp(15),false,0,2));}
        void add(boolean box){bodies.add(new Body(.2f+(bodies.size()%5)*.12f,.12f,dp(box?23:17),box,mode,group));invalidate();}
        void reset(){for(Body b:bodies){b.x=b.sx;b.y=b.sy;b.vx=0;b.vy=0;b.collided=false;}time=0;acc=0;last=0;invalidate();}
        void previewAtFrame(int frame){reset();running=false;int w=Math.max(1,getWidth()),h=Math.max(1,getHeight());float floor=h-dp(22);for(int i=0;i<frame;i++)simulateStep(bodies,1f/60f,w,h,floor,gravity,bounce,linkEnabled,linkDistance);time=frame/60.0;invalidate();}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight(),floor=h-dp(22);p.setColor(0xff526174);p.setStrokeWidth(dp(2));c.drawLine(dp(8),floor,w-dp(8),floor,p);
            if(running){long now=System.nanoTime();if(last!=0)acc+=Math.min(.05,(now-last)/1e9);last=now;int n=0;while(acc>=1.0/60&&n++<5){step(1f/60,w,floor);acc-=1.0/60;}postInvalidateOnAnimation();}else last=0;
            for(int i=0;i<bodies.size();i++){Body b=bodies.get(i);float x=b.x*w,y=b.y*h;p.setStyle(Paint.Style.FILL);p.setColor(b.sensor?0xffaa83e8:(b.mode==1?0xff8292a5:(b.group==1?0xff58b8ee:b.group==2?0xffd39a61:0xff9c8be8)));if(b.box)c.drawRoundRect(new RectF(x-b.r,y-b.r,x+b.r,y+b.r),dp(5),dp(5),p);else c.drawCircle(x,y,b.r,p);p.setTextSize(dp(9));p.setColor(0xff10202d);c.drawText("G"+b.group,x-b.r/2,y+dp(3),p);if(i==selected){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(0xffffffff);c.drawCircle(x,y,b.r+dp(5),p);p.setStyle(Paint.Style.FILL);}if(showMarkers&&b.collided){p.setColor(0xffffd166);p.setStrokeWidth(dp(2));c.drawLine(x-dp(7),y-dp(7),x+dp(7),y+dp(7),p);c.drawLine(x-dp(7),y+dp(7),x+dp(7),y-dp(7),p);}}
            if(linkEnabled&&bodies.size()>1){Body a=bodies.get(0),b=bodies.get(1);p.setColor(0xff7ce0b2);p.setStrokeWidth(dp(2));p.setStyle(Paint.Style.STROKE);c.drawLine(a.x*w,a.y*h,b.x*w,b.y*h,p);p.setStyle(Paint.Style.FILL);}
            p.setColor(0xffb9c6d5);p.setTextSize(dp(10));c.drawText(String.format(java.util.Locale.US,"%.2f s · %d bodies",time,bodies.size()),dp(10),dp(18),p);
        }
        int bindSelectedLayers(List<String> ids){int bound=0;for(int i=0;i<bodies.size();i++){Body b=bodies.get(i);b.targetLayerId=i<ids.size()?ids.get(i):null;if(b.targetLayerId!=null)bound++;}invalidate();return bound;}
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