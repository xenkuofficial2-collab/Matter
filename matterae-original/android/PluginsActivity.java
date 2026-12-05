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
        card.addView(label("Physics-based motion editor · live preview · collision controls · keyframe export",13,0xffbac6d4));
        TextView meta=label("BUILT-IN  ·  v0.1.0  ·  ENABLED",11,0xff77d6ad);LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);mp.topMargin=dp(8);card.addView(meta,mp);
        android.content.SharedPreferences prefs=getSharedPreferences("plugin-registry",MODE_PRIVATE);
        boolean enabled=prefs.getBoolean("matter-motion.enabled",true);
        Switch toggle=new Switch(this);toggle.setText("Matter Motion enabled");toggle.setTextColor(0xffe6edf5);toggle.setChecked(enabled);
        toggle.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean("matter-motion.enabled",on).apply());
        card.addView(toggle);
        Button open=action("Open physics editor",this::physics);open.setEnabled(enabled);toggle.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean("matter-motion.enabled",on).apply();open.setEnabled(on);});
        card.addView(open);root.addView(card);
        section("LIVE KEYFLAW PROJECT");
        root.addView(label(MatterMotionBridge.selectionSummary(),13,0xffaab6c5));
        section("PLUGIN HOST");root.addView(label("Built-in plugins use a versioned host bridge. External code packages are not executed automatically. Project selection is detected; native timeline writing is still being completed.",13,0xffaab6c5));
        root.addView(action("Back to Keyflaw",this::finish));
    }
    private void physics() {
        editor=true;page("Matter Motion","Live 2D preview · fixed 60 Hz simulation · adjustable body modes and collision groups.");
        world=new PhysicsView(this);world.setMinimumHeight(dp(270));root.addView(world,new LinearLayout.LayoutParams(-1,dp(290)));
        status=label("Ready · 60 Hz fixed timestep",12,0xffaab6c5);root.addView(status);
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
        section("GRAVITY");SeekBar g=new SeekBar(this);g.setMax(200);g.setProgress(100);g.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean u){world.gravity=n*9.8f;}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});root.addView(g);
        section("BOUNCE");SeekBar e=new SeekBar(this);e.setMax(100);e.setProgress(65);e.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean u){world.bounce=n/100f;}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});root.addView(e);
        row=new LinearLayout(this);row.setOrientation(0);
        Spinner modes=new Spinner(this);modes.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Dynamic","Static","Sleeping","Kinematic","Inactive"}));modes.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){world.mode=p;}});row.addView(modes,new LinearLayout.LayoutParams(0,-2,1));
        Spinner groups=new Spinner(this);String[] gs={"Group 1","Group 2","Group 3","Group 4","Group 5","Group 6","Group 7","Group 8"};groups.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,gs));groups.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int p,long id){world.group=p+1;}});row.addView(groups,new LinearLayout.LayoutParams(0,-2,1));root.addView(row);
        section("BAKE RANGE");duration=new EditText(this);duration.setSingleLine(true);duration.setText("10");duration.setTextColor(0xffffffff);duration.setHint("Duration in seconds — no fixed frame cap");duration.setInputType(8194);root.addView(duration);
        root.addView(action("Export keyframes",this::export));root.addView(action("Back to plugins",this::home));
    }
    private void export() {
        try {
            double seconds=Double.parseDouble(duration.getText().toString().trim());
            if(!(seconds>0)||Double.isInfinite(seconds)||Double.isNaN(seconds))throw new IllegalArgumentException("Enter a positive duration");
            JSONObject data=world.bake(seconds);
            JSONArray selected=new JSONArray();
            for(String layer: MatterMotionBridge.selectedLayerLabels()) selected.put(layer);
            data.put("selectedKeyflawLayers",selected);
            data.put("nativeProjectBake",false);
            File dir=new File(getFilesDir(),"plugins/matter-motion");
            if(!dir.exists()&&!dir.mkdirs())throw new Exception("Cannot create output folder");
            File f=new File(dir,"motion-"+System.currentTimeMillis()+".kfphysics.json");
            FileOutputStream out=new FileOutputStream(f);out.write(data.toString().getBytes(StandardCharsets.UTF_8));out.close();
            status.setText("Exported "+data.getJSONArray("bodies").length()+" body tracks · "+f.getName());
            Toast.makeText(this,"Physics tracks saved. This export is not yet a native timeline bake.",Toast.LENGTH_LONG).show();
        } catch(Exception ex) { status.setText("Export failed: "+ex.getMessage()); }
    }
    @Override public void onBackPressed(){if(editor)home();else super.onBackPressed();}

    private static final class Body {
        float x,y,vx,vy,r,sx,sy;boolean box,sensor,collided;int mode,group;
        Body(float x,float y,float r,boolean box,int mode,int group){this.x=x;this.y=y;this.r=r;this.box=box;this.mode=mode;this.group=group;sx=x;sy=y;}
        Body copy(){Body b=new Body(x,y,r,box,mode,group);b.vx=vx;b.vy=vy;b.sx=sx;b.sy=sy;b.sensor=sensor;return b;}
    }
    private final class PhysicsView extends View {
        final Paint p=new Paint(3);final List<Body> bodies=new ArrayList<>();
        boolean running=true,showMarkers=true,linkEnabled=false,dragging=false;
        float gravity=980,bounce=.65f,linkDistance,dragLastX,dragLastY;int mode=0,group=1,selected=-1;long last,dragLastTime;double acc,time;
        PhysicsView(Context c){super(c);setBackgroundColor(0xff151e29);bodies.add(new Body(.28f,.25f,dp(18),false,0,1));bodies.add(new Body(.58f,.12f,dp(24),true,0,1));bodies.add(new Body(.72f,.38f,dp(15),false,0,2));}
        void add(boolean box){bodies.add(new Body(.2f+(bodies.size()%5)*.12f,.12f,dp(box?23:17),box,mode,group));invalidate();}
        void reset(){for(Body b:bodies){b.x=b.sx;b.y=b.sy;b.vx=0;b.vy=0;}time=0;acc=0;invalidate();}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight(),floor=h-dp(22);p.setColor(0xff526174);p.setStrokeWidth(dp(2));c.drawLine(dp(8),floor,w-dp(8),floor,p);
            if(running){long now=System.nanoTime();if(last!=0)acc+=Math.min(.05,(now-last)/1e9);last=now;int n=0;while(acc>=1.0/60&&n++<5){step(1f/60,w,floor);acc-=1.0/60;}postInvalidateOnAnimation();}else last=0;
            for(int i=0;i<bodies.size();i++){Body b=bodies.get(i);float x=b.x*w,y=b.y*h;p.setStyle(Paint.Style.FILL);p.setColor(b.sensor?0xffaa83e8:(b.mode==1?0xff8292a5:(b.group==1?0xff58b8ee:b.group==2?0xffd39a61:0xff9c8be8)));if(b.box)c.drawRoundRect(new RectF(x-b.r,y-b.r,x+b.r,y+b.r),dp(5),dp(5),p);else c.drawCircle(x,y,b.r,p);p.setTextSize(dp(9));p.setColor(0xff10202d);c.drawText("G"+b.group,x-b.r/2,y+dp(3),p);if(i==selected){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(0xffffffff);c.drawCircle(x,y,b.r+dp(5),p);p.setStyle(Paint.Style.FILL);}if(showMarkers&&b.collided){p.setColor(0xffffd166);p.setStrokeWidth(dp(2));c.drawLine(x-dp(7),y-dp(7),x+dp(7),y+dp(7),p);c.drawLine(x-dp(7),y+dp(7),x+dp(7),y-dp(7),p);}}
            if(linkEnabled&&bodies.size()>1){Body a=bodies.get(0),b=bodies.get(1);p.setColor(0xff7ce0b2);p.setStrokeWidth(dp(2));p.setStyle(Paint.Style.STROKE);c.drawLine(a.x*w,a.y*h,b.x*w,b.y*h,p);p.setStyle(Paint.Style.FILL);}
            p.setColor(0xffb9c6d5);p.setTextSize(dp(10));c.drawText(String.format(java.util.Locale.US,"%.2f s · %d bodies",time,bodies.size()),dp(10),dp(18),p);
        }
        boolean immovable(Body b){return b.mode==1||b.mode==2||b.mode==3||b.mode==4;}
        void toggleSelectedSensor(){if(selected>=0&&selected<bodies.size()){bodies.get(selected).sensor=!bodies.get(selected).sensor;invalidate();}}
        void toggleLink(){linkEnabled=!linkEnabled;if(linkEnabled&&bodies.size()>1){Body a=bodies.get(0),b=bodies.get(1);float dx=(b.x-a.x)*getWidth(),dy=(b.y-a.y)*getHeight();linkDistance=(float)Math.sqrt(dx*dx+dy*dy);}invalidate();}
        String selectedSummary(){return selected<0?"Tap a body to select it":"Selected body "+(selected+1)+(bodies.get(selected).sensor?" · sensor":"");}
        void step(float dt,float w,float floor){
            float h=Math.max(1,getHeight());for(Body b:bodies){b.collided=false;if(b.mode==1||b.mode==2||b.mode==4)continue;if(b.mode==3){b.x+=b.vx*dt/Math.max(1,w);b.y+=b.vy*dt/h;continue;}b.vy+=gravity*dt;b.x+=b.vx*dt/Math.max(1,w);b.y+=b.vy*dt/h;float x=b.x*w,y=b.y*h;if(y+b.r>floor){y=floor-b.r;b.y=y/h;b.vy=-Math.abs(b.vy)*bounce;b.vx*=.992f;}if(x<b.r){b.x=b.r/w;b.vx=Math.abs(b.vx)*bounce;}if(x>w-b.r){b.x=(w-b.r)/w;b.vx=-Math.abs(b.vx)*bounce;}}
            for(int i=0;i<bodies.size();i++)for(int j=i+1;j<bodies.size();j++){Body a=bodies.get(i),b=bodies.get(j);if(a.group!=b.group||a.mode==4||b.mode==4)continue;float dx=(b.x-a.x)*w,dy=(b.y-a.y)*h,overlapX,overlapY,nx,ny,penetration;
                if(a.box&&b.box){overlapX=a.r+b.r-Math.abs(dx);overlapY=a.r+b.r-Math.abs(dy);if(overlapX<=0||overlapY<=0)continue;if(overlapX<overlapY){nx=dx>=0?1:-1;ny=0;penetration=overlapX;}else{nx=0;ny=dy>=0?1:-1;penetration=overlapY;}}
                else{float d=(float)Math.sqrt(dx*dx+dy*dy),min=a.r+b.r;if(d<=0||d>=min)continue;nx=dx/d;ny=dy/d;penetration=min-d;}
                a.collided=true;b.collided=true;if(a.sensor||b.sensor)continue;boolean ma=!immovable(a),mb=!immovable(b);if(!ma&&!mb)continue;float push=penetration/(ma&&mb?2f:1f);if(ma){a.x-=nx*push/w;a.y-=ny*push/h;a.vx-=nx*2f*(1f+bounce);a.vy-=ny*2f*(1f+bounce);}if(mb){b.x+=nx*push/w;b.y+=ny*push/h;b.vx+=nx*2f*(1f+bounce);b.vy+=ny*2f*(1f+bounce);}}
            if(linkEnabled&&bodies.size()>1){Body a=bodies.get(0),b=bodies.get(1);float dx=(b.x-a.x)*w,dy=(b.y-a.y)*h,d=(float)Math.sqrt(dx*dx+dy*dy);if(d>0){float error=d-linkDistance,nx=dx/d,ny=dy/d,correction=error*.5f;if(!immovable(a)){a.x+=nx*correction/w;a.y+=ny*correction/h;}if(!immovable(b)){b.x-=nx*correction/w;b.y-=ny*correction/h;}}}
            time+=dt;
        }
        JSONObject bake(double seconds)throws Exception{
            reset();running=false;int frames=(int)Math.ceil(seconds*60);JSONArray[] keys=new JSONArray[bodies.size()];for(int i=0;i<keys.length;i++)keys[i]=new JSONArray();
            for(int f=0;f<=frames;f++){for(int i=0;i<bodies.size();i++){Body b=bodies.get(i);JSONObject k=new JSONObject();k.put("frame",f);k.put("x",b.x);k.put("y",b.y);k.put("vx",b.vx);k.put("vy",b.vy);keys[i].put(k);}if(f<frames)step(1f/60,Math.max(1,getWidth()),Math.max(1,getHeight())-dp(22));}
            JSONArray tracks=new JSONArray();for(int i=0;i<bodies.size();i++){Body b=bodies.get(i);JSONObject t=new JSONObject();t.put("id","body-"+(i+1));t.put("shape",b.box?"box":"circle");t.put("mode",new String[]{"dynamic","static","sleeping","kinematic","inactive"}[Math.max(0,Math.min(4,b.mode))]);t.put("collisionGroup",b.group);t.put("keyframes",keys[i]);tracks.put(t);}
            JSONObject result=new JSONObject();result.put("format","keyflaw.physics.keyframes");result.put("version",1);result.put("fps",60);result.put("durationSeconds",seconds);result.put("bodies",tracks);return result;
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e){float x=e.getX(),y=e.getY(),w=Math.max(1,getWidth()),h=Math.max(1,getHeight());if(e.getAction()==android.view.MotionEvent.ACTION_DOWN){float best=Float.MAX_VALUE;selected=-1;for(int i=0;i<bodies.size();i++){Body b=bodies.get(i);float dx=b.x*w-x,dy=b.y*h-y,d=(float)Math.sqrt(dx*dx+dy*dy);if(d<best&&d<b.r+dp(14)){best=d;selected=i;}}if(selected>=0){Body b=bodies.get(selected);b.mode=3;dragging=true;dragLastX=x;dragLastY=y;dragLastTime=System.nanoTime();status.setText(selectedSummary());invalidate();}return true;}if(e.getAction()==android.view.MotionEvent.ACTION_MOVE&&dragging&&selected>=0){Body b=bodies.get(selected);long now=System.nanoTime();float dt=Math.max(.001f,(now-dragLastTime)/1e9f);b.vx=(x-dragLastX)/dt;b.vy=(y-dragLastY)/dt;b.x=Math.max(b.r/w,Math.min((w-b.r)/w,x/w));b.y=Math.max(b.r/h,Math.min((h-b.r)/h,y/h));dragLastX=x;dragLastY=y;dragLastTime=now;invalidate();return true;}if(e.getAction()==android.view.MotionEvent.ACTION_UP&&dragging&&selected>=0){bodies.get(selected).mode=0;dragging=false;invalidate();return true;}return true;}
    }
}