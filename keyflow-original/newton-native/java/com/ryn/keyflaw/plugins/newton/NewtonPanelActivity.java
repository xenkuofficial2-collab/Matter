package com.ryn.keyflaw.plugins.newton;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;

/**
 * First interactive Newton workspace hosted from the real Keyflow editor tool strip.
 * The sandbox proves the native solver and inspectors are live; editor-layer
 * contour import/export is deliberately exposed as a separate integration milestone.
 */
public final class NewtonPanelActivity extends Activity {
    private static final int BG = 0xff111722;
    private static final int PANEL = 0xff1b2533;
    private static final int PANEL2 = 0xff263345;
    private static final int FG = 0xffedf3ff;
    private static final int MUTED = 0xff9eacc0;
    private static final int ACCENT = 0xff9bb6ff;

    private NewtonNative world;
    private final ArrayList<Long> bodies = new ArrayList<Long>();
    private final ArrayList<Integer> bodyTypes = new ArrayList<Integer>();
    private final ArrayList<String> bodyNames = new ArrayList<String>();
    private NewtonPreview preview;
    private LinearLayout bodyList;
    private TextView status;
    private Button playButton;
    private boolean playing;
    private android.os.Handler handler;
    private float gravityX = 0f;
    private float gravityY = -9.81f;
    private float pixelsPerMeter = 100f;
    private float timeDivider = 1f;
    private float collisionTolerance = 50f;
    private int substeps = 2;
    private long selectedBody;
    private int selectedBodyType = NewtonNative.BODY_DYNAMIC;
    private float bodyDensity = 1f;
    private float bodyFriction = 0.3f;
    private float bodyRestitution = 0.12f;
    private float wallFriction = 0.3f;
    private float wallRestitution = 0.0f;
    private float wallWidthPixels = 1920f;
    private float wallHeightPixels = 1080f;
    private long wallBody;
    private EditText compositionWidthInput;
    private EditText compositionHeightInput;
    private CheckBox wallLeftInput;
    private CheckBox wallTopInput;
    private CheckBox wallRightInput;
    private CheckBox wallBottomInput;
    private CheckBox wallOneSidedInput;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!playing || world == null) return;
            try {
                world.step(1f / 60f);
                preview.invalidate();
                updateBodyList();
                handler.postDelayed(this, 16L);
            } catch (Throwable error) {
                playing = false;
                playButton.setText("Play");
                status.setText("Solver stopped: " + error.getClass().getSimpleName());
            }
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handler = new android.os.Handler(getMainLooper());
        try {
            world = new NewtonNative(gravityX, gravityY, pixelsPerMeter,
                    timeDivider, collisionTolerance, substeps);
        } catch (Throwable error) {
            Toast.makeText(this, "Newton native engine failed to load: " +
                    error.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        buildWorkspace();
    }

    private void buildWorkspace() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout header = row();
        TextView title = text("NEWTON", 19, FG, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        Button close = button("Close");
        close.setOnClickListener(v -> finish());
        header.addView(close);
        root.addView(header);

        TextView subtitle = text("PHYSICS WORKSPACE  ·  NATIVE SOLVER", 10, MUTED, true);
        subtitle.setPadding(0, dp(3), 0, dp(9));
        root.addView(subtitle);

        preview = new NewtonPreview();
        preview.setBackgroundColor(0xff0a1019);
        root.addView(preview, new LinearLayout.LayoutParams(-1, dp(215)));
        LinearLayout compositionSize = row();
        compositionWidthInput = new EditText(this);
        compositionWidthInput.setSingleLine(true);
        compositionWidthInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        compositionWidthInput.setText("1920");
        compositionWidthInput.setHint("Width px");
        compositionSize.addView(compositionWidthInput,
                new LinearLayout.LayoutParams(0, dp(42), 1f));
        compositionHeightInput = new EditText(this);
        compositionHeightInput.setSingleLine(true);
        compositionHeightInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        compositionHeightInput.setText("1080");
        compositionHeightInput.setHint("Height px");
        compositionSize.addView(compositionHeightInput,
                new LinearLayout.LayoutParams(0, dp(42), 1f));
        root.addView(compositionSize);
        Button importLayers=button("Import Keyflow Shape/Vector Layers");
        importLayers.setOnClickListener(v->importKeyflowLayers(readCompositionHeight()));
        root.addView(importLayers,new LinearLayout.LayoutParams(-1,dp(42)));

        LinearLayout transport = row();
        Button addDynamic = button("＋ Dynamic");
        addDynamic.setOnClickListener(v -> addBody(NewtonNative.BODY_DYNAMIC));
        Button addStatic = button("＋ Static");
        addStatic.setOnClickListener(v -> addBody(NewtonNative.BODY_STATIC));
        Button addKinematic = button("＋ Kinematic");
        addKinematic.setOnClickListener(v -> addBody(NewtonNative.BODY_KINEMATIC));
        playButton = button("Play");
        playButton.setOnClickListener(v -> togglePlayback());
        Button reset = button("Reset");
        reset.setOnClickListener(v -> resetWorld());
        transport.addView(addDynamic, new LinearLayout.LayoutParams(0, dp(42), 1f));
        transport.addView(addStatic, new LinearLayout.LayoutParams(0, dp(42), 1f));
        transport.addView(addKinematic, new LinearLayout.LayoutParams(0, dp(42), 1f));
        transport.addView(playButton, new LinearLayout.LayoutParams(0, dp(42), 1f));
        transport.addView(reset, new LinearLayout.LayoutParams(0, dp(42), 1f));
        root.addView(transport);

        status = text("Sandbox ready · 100 px / metre · Y-up solver space", 11, MUTED, false);
        status.setPadding(0, dp(7), 0, dp(7));
        root.addView(status);

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(section("COMPOSITION WALLS"));
        content.addView(wallsPanel());
        content.addView(section("GLOBAL PROPERTIES"));
        content.addView(solverPanel());
        content.addView(section("BODY INSPECTOR"));
        content.addView(bodyInspector());
        content.addView(section("JOINTS"));
        content.addView(jointPanel());
        content.addView(section("KEYFLOW INTEGRATION"));
        TextView integration = text(
                "The native Newton solver is running inside the editor. Keyflow layer contour extraction, " +
                "layer-to-body linking, animated property tracks, and Apply Result export are the next " +
                "integration stage; this sandbox does not pretend imported layers are already connected.",
                12, MUTED, false);
        integration.setPadding(dp(12), dp(10), dp(12), dp(12));
        content.addView(integration);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        addBody(NewtonNative.BODY_STATIC);
        addBody(NewtonNative.BODY_DYNAMIC);
        addBody(NewtonNative.BODY_DYNAMIC);
        updateBodyList();
    }

    private View wallsPanel() {
        LinearLayout panel = card();
        panel.addView(text("Static boundaries around the composition frame", 11, MUTED, false));

        LinearLayout firstRow = row();
        wallLeftInput = wallCheckBox("Left", false);
        wallTopInput = wallCheckBox("Top", false);
        firstRow.addView(wallLeftInput, new LinearLayout.LayoutParams(0, dp(40), 1f));
        firstRow.addView(wallTopInput, new LinearLayout.LayoutParams(0, dp(40), 1f));
        panel.addView(firstRow);

        LinearLayout secondRow = row();
        wallRightInput = wallCheckBox("Right", false);
        wallBottomInput = wallCheckBox("Bottom", false);
        secondRow.addView(wallRightInput, new LinearLayout.LayoutParams(0, dp(40), 1f));
        secondRow.addView(wallBottomInput, new LinearLayout.LayoutParams(0, dp(40), 1f));
        panel.addView(secondRow);

        wallOneSidedInput = wallCheckBox("One-sided (enter from outside)", true);
        panel.addView(wallOneSidedInput);
        addValueRow(panel, "Wall friction", wallFriction, 0f, 2f,
                value -> wallFriction = value);
        addValueRow(panel, "Wall bounciness", wallRestitution, 0f, 1f,
                value -> wallRestitution = value);

        LinearLayout actions = row();
        Button apply = button("Apply Walls");
        apply.setOnClickListener(v -> applyCompositionWalls());
        Button clear = button("Clear Walls");
        clear.setOnClickListener(v -> clearCompositionWalls());
        actions.addView(apply, new LinearLayout.LayoutParams(0, dp(42), 1f));
        actions.addView(clear, new LinearLayout.LayoutParams(0, dp(42), 1f));
        panel.addView(actions);
        return panel;
    }

    private CheckBox wallCheckBox(String label, boolean checked) {
        CheckBox box = new CheckBox(this);
        box.setText(label);
        box.setTextSize(11f);
        box.setTextColor(FG);
        box.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        box.setChecked(checked);
        return box;
    }

    private float readCompositionWidth() {
        try {
            return Math.max(1f, Float.parseFloat(compositionWidthInput.getText().toString()));
        } catch (Throwable ignored) {
            return 1920f;
        }
    }

    private float readCompositionHeight() {
        try {
            return Math.max(1f, Float.parseFloat(compositionHeightInput.getText().toString()));
        } catch (Throwable ignored) {
            return 1080f;
        }
    }

    private void applyCompositionWalls() {
        if (world == null || wallLeftInput == null || wallTopInput == null ||
                wallRightInput == null || wallBottomInput == null || wallOneSidedInput == null)
            return;
        final boolean left = wallLeftInput.isChecked();
        final boolean top = wallTopInput.isChecked();
        final boolean right = wallRightInput.isChecked();
        final boolean bottom = wallBottomInput.isChecked();
        if (!left && !top && !right && !bottom) {
            status.setText("Select at least one composition wall");
            return;
        }
        final float width = readCompositionWidth();
        final float height = readCompositionHeight();
        final long next = world.createBoundaryWalls(width, height, left, top, right, bottom,
                wallOneSidedInput.isChecked(), wallFriction, wallRestitution);
        if (next == 0L) {
            status.setText("Composition wall creation failed");
            return;
        }
        if (wallBody != 0L) world.destroyBody(wallBody);
        wallBody = next;
        wallWidthPixels = width;
        wallHeightPixels = height;
        preview.invalidate();
        status.setText(String.format(Locale.US,
                "%s walls applied · %.0f × %.0f px · friction %.2f · bounce %.2f",
                wallOneSidedInput.isChecked() ? "One-sided" : "Two-sided",
                width, height, wallFriction, wallRestitution));
    }

    private void clearCompositionWalls() {
        if (world != null && wallBody != 0L) world.destroyBody(wallBody);
        wallBody = 0L;
        preview.invalidate();
        status.setText("Composition walls cleared");
    }

    private View solverPanel() {
        LinearLayout panel = card();
        addValueRow(panel, "Gravity X", gravityX, -30f, 30f, value -> gravityX = value);
        addValueRow(panel, "Gravity Y", gravityY, -30f, 30f, value -> gravityY = value);
        addValueRow(panel, "Time Divider", timeDivider, 0.1f, 8f, value -> timeDivider = value);
        addValueRow(panel, "Collision Tolerance", collisionTolerance, 0f, 100f, value -> collisionTolerance = value);
        addIntegerRow(panel, "Substeps", substeps, 1, 16, value -> substeps = value);
        Button apply = button("Apply Solver Settings");
        apply.setOnClickListener(v -> {
            world.setSolver(gravityX, gravityY, pixelsPerMeter,
                    timeDivider, collisionTolerance, substeps);
            status.setText(String.format(Locale.US,
                    "Solver applied · gravity %.2f, %.2f · %d substeps",
                    gravityX, gravityY, substeps));
        });
        panel.addView(apply, new LinearLayout.LayoutParams(-1, dp(42)));
        return panel;
    }

    private View bodyInspector() {
        LinearLayout panel = card();
        Spinner type = new Spinner(this);
        String[] types = {"Dynamic", "Static", "Kinematic", "Dormant", "AEmatic",
                "Dead", "TriggerMatic"};
        type.setAdapter(new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_dropdown_item, types));
        type.setSelection(2);
        type.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                                 int position, long id) {
                selectedBodyType = position;
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        panel.addView(labelled("Body Type", type));
        addValueRow(panel, "Density", bodyDensity, 0f, 20f, value -> bodyDensity = value);
        addValueRow(panel, "Friction", bodyFriction, 0f, 2f, value -> bodyFriction = value);
        addValueRow(panel, "Restitution", bodyRestitution, 0f, 1f, value -> bodyRestitution = value);
        LinearLayout actions = row();
        Button create = button("Create Body");
        create.setOnClickListener(v -> addBody(selectedBodyType));
        Button destroy = button("Delete Selected");
        destroy.setOnClickListener(v -> deleteSelected());
        actions.addView(create, new LinearLayout.LayoutParams(0, dp(42), 1f));
        actions.addView(destroy, new LinearLayout.LayoutParams(0, dp(42), 1f));
        panel.addView(actions);
        bodyList = new LinearLayout(this);
        bodyList.setOrientation(LinearLayout.VERTICAL);
        panel.addView(bodyList);
        return panel;
    }

    private View jointPanel() {
        LinearLayout panel = card();
        TextView hint = text("Create a constraint between the two most recently created bodies.", 11, MUTED, false);
        panel.addView(hint);
        Button distance = button("Create Distance Joint");
        distance.setOnClickListener(v -> createDistanceJoint());
        panel.addView(distance, new LinearLayout.LayoutParams(-1, dp(42)));
        return panel;
    }

    private void addBody(int type) {
        if (world == null) return;
        float x = 960f;
        float y = type == NewtonNative.BODY_STATIC ? 130f : 610f - (bodies.size() % 4) * 70f;
        long id = world.createBody(type, x, y, 0f, bodyDensity, bodyFriction,
                bodyRestitution, 0.02f, 0.02f, 1f, false, false,
                true, 0, 0x001f, 0);
        if (id == 0L) {
            status.setText("Could not create body");
            return;
        }
        boolean fixture;
        if (type == NewtonNative.BODY_STATIC && bodyNames.isEmpty()) {
            fixture = world.addPolygon(id,
                    new float[]{-900,-12, 900,-12, 900,12, -900,12},
                    0f, bodyFriction, bodyRestitution, false);
        } else {
            fixture = world.addCircle(id, 34f, 0f, 0f,
                    bodyDensity, bodyFriction, bodyRestitution, type == NewtonNative.BODY_TRIGGERMATIC);
        }
        if (!fixture) {
            world.destroyBody(id);
            status.setText("Body fixture creation failed");
            return;
        }
        bodies.add(id);
        bodyTypes.add(type);
        bodyNames.add(typeName(type) + " " + bodies.size());
        selectedBody = id;
        preview.invalidate();
        updateBodyList();
    }

    private void importKeyflowLayers(float compositionHeight) {
        if(world==null)return;
        NewtonEditorBridge.Result result=NewtonEditorBridge.importCurrentFrame(world,compositionHeight);
        for(NewtonEditorBridge.Item item:result.items){
            bodies.add(item.body);bodyTypes.add(NewtonNative.BODY_DYNAMIC);
            bodyNames.add(item.name);selectedBody=item.body;
        }
        updateBodyList();if(preview!=null)preview.invalidate();
        status.setText("Frame "+result.frameTimeMs+" ms · imported "+result.items.size()+
            " shape/vector · unsupported "+result.unsupported+" · failed "+result.failed+
            (result.detail.isEmpty()?"":" · "+result.detail));
    }

    private void createDistanceJoint() {
        if (bodies.size() < 2) {
            status.setText("Create at least two bodies first");
            return;
        }
        long a = bodies.get(bodies.size() - 2);
        long b = bodies.get(bodies.size() - 1);
        float[] sa = world.bodyState(a), sb = world.bodyState(b);
        if (sa == null || sb == null) return;
        long joint = world.createJoint(NewtonNative.JOINT_DISTANCE, a, b,
                sa[0], sa[1], sb[0], sb[1], 1f, 0f,
                (float)Math.hypot(sb[0] - sa[0], sb[1] - sa[1]),
                0f, 0f, 0f, 0f, false, false,
                0f, 0f, 0f, 0f, false);
        status.setText(joint != 0L ? "Distance joint created" : "Joint creation failed");
        preview.invalidate();
    }

    private void deleteSelected() {
        if (selectedBody == 0L) return;
        int index = bodies.indexOf(selectedBody);
        if (index >= 0) {
            world.destroyBody(selectedBody);
            bodies.remove(index);
            bodyTypes.remove(index);
            bodyNames.remove(index);
        }
        selectedBody = bodies.isEmpty() ? 0L : bodies.get(bodies.size() - 1);
        updateBodyList();
        preview.invalidate();
    }

    private void updateBodyList() {
        if (bodyList == null) return;
        bodyList.removeAllViews();
        for (int i = 0; i < bodies.size(); i++) {
            final long id = bodies.get(i);
            TextView item = text((id == selectedBody ? "●  " : "○  ") +
                    bodyNames.get(i) + "  #" + id, 12, id == selectedBody ? FG : MUTED, id == selectedBody);
            item.setPadding(dp(8), dp(8), dp(8), dp(8));
            item.setBackgroundColor(id == selectedBody ? PANEL2 : PANEL);
            item.setOnClickListener(v -> {
                selectedBody = id;
                updateBodyList();
                preview.invalidate();
            });
            bodyList.addView(item);
        }
    }

    private void resetWorld() {
        stopPlayback();
        world.close();
        world = new NewtonNative(gravityX, gravityY, pixelsPerMeter,
                timeDivider, collisionTolerance, substeps);
        bodies.clear();
        bodyTypes.clear();
        bodyNames.clear();
        selectedBody = 0L;
        wallBody = 0L;
        addBody(NewtonNative.BODY_STATIC);
        addBody(NewtonNative.BODY_DYNAMIC);
        updateBodyList();
        preview.invalidate();
        status.setText("Sandbox reset");
    }

    private void togglePlayback() {
        if (playing) stopPlayback();
        else {
            playing = true;
            playButton.setText("Pause");
            handler.post(tick);
        }
    }

    private void stopPlayback() {
        playing = false;
        if (playButton != null) playButton.setText("Play");
        if (handler != null) handler.removeCallbacks(tick);
    }

    private String typeName(int type) {
        switch (type) {
            case NewtonNative.BODY_STATIC: return "Static";
            case NewtonNative.BODY_KINEMATIC: return "Kinematic";
            case NewtonNative.BODY_DORMANT: return "Dormant";
            case NewtonNative.BODY_AEMATIC: return "AEmatic";
            case NewtonNative.BODY_DEAD: return "Dead";
            case NewtonNative.BODY_TRIGGERMATIC: return "TriggerMatic";
            default: return "Dynamic";
        }
    }

    @Override protected void onDestroy() {
        stopPlayback();
        if (world != null) {
            try { world.close(); } catch (Throwable ignored) { }
            world = null;
        }
        super.onDestroy();
    }

    private LinearLayout solverPanelDummy() { return new LinearLayout(this); }
    private void addValueRow(LinearLayout parent, String name, float initial, float min, float max,
                             FloatSetter setter) {
        LinearLayout row = row();
        TextView title = text(name, 12, FG, false);
        row.addView(title, new LinearLayout.LayoutParams(dp(118), -2));
        SeekBar seek = new SeekBar(this);
        seek.setMax(1000);
        seek.setProgress((int)(((initial - min) / (max - min)) * 1000f));
        TextView value = text(String.format(Locale.US, "%.2f", initial), 11, MUTED, false);
        row.addView(seek, new LinearLayout.LayoutParams(0, dp(38), 1f));
        row.addView(value, new LinearLayout.LayoutParams(dp(58), -2));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                float next = min + (max - min) * progress / 1000f;
                setter.set(next);
                value.setText(String.format(Locale.US, "%.2f", next));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        parent.addView(row);
    }

    private void addIntegerRow(LinearLayout parent, String name, int initial, int min, int max,
                               IntSetter setter) {
        LinearLayout row = row();
        row.addView(text(name, 12, FG, false), new LinearLayout.LayoutParams(dp(118), -2));
        SeekBar seek = new SeekBar(this);
        seek.setMax(max - min);
        seek.setProgress(initial - min);
        TextView value = text(Integer.toString(initial), 11, MUTED, false);
        row.addView(seek, new LinearLayout.LayoutParams(0, dp(38), 1f));
        row.addView(value, new LinearLayout.LayoutParams(dp(58), -2));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int next = min + progress;
                setter.set(next);
                value.setText(Integer.toString(next));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        parent.addView(row);
    }

    private View labelled(String label, View control) {
        LinearLayout row = row();
        row.addView(text(label, 12, FG, false), new LinearLayout.LayoutParams(dp(118), -2));
        row.addView(control, new LinearLayout.LayoutParams(0, dp(44), 1f));
        return row;
    }

    private TextView section(String label) {
        TextView t = text(label, 11, ACCENT, true);
        t.setPadding(0, dp(12), 0, dp(6));
        return t;
    }

    private LinearLayout card() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setPadding(dp(10), dp(9), dp(10), dp(9));
        view.setBackgroundColor(PANEL);
        return view;
    }

    private LinearLayout row() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(11f);
        b.setTextColor(FG);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(PANEL2));
        return b;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(color);
        if (bold) v.setTypeface(null, android.graphics.Typeface.BOLD);
        return v;
    }

    private int dp(float value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private interface FloatSetter { void set(float value); }
    private interface IntSetter { void set(int value); }

    private final class NewtonPreview extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        NewtonPreview() { super(NewtonPanelActivity.this); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (world == null) return;
            float sx = getWidth() / Math.max(wallWidthPixels, 1f);
            float sy = getHeight() / Math.max(wallHeightPixels, 1f);
            paint.setStrokeWidth(dp(2));
            if (wallBody != 0L) {
                paint.setColor(0xfff0c977);
                if (wallLeftInput != null && wallLeftInput.isChecked())
                    canvas.drawLine(0, 0, 0, getHeight(), paint);
                if (wallTopInput != null && wallTopInput.isChecked())
                    canvas.drawLine(0, 0, getWidth(), 0, paint);
                if (wallRightInput != null && wallRightInput.isChecked())
                    canvas.drawLine(getWidth(), 0, getWidth(), getHeight(), paint);
                if (wallBottomInput != null && wallBottomInput.isChecked())
                    canvas.drawLine(0, getHeight(), getWidth(), getHeight(), paint);
            }
            paint.setColor(0xff314156);
            paint.setStrokeWidth(dp(1));
            canvas.drawLine(0, getHeight() * 0.88f, getWidth(), getHeight() * 0.88f, paint);
            for (int i = 0; i < bodies.size(); i++) {
                float[] state = world.bodyState(bodies.get(i));
                if (state == null) continue;
                float x = state[0] * sx;
                float y = getHeight() - state[1] * sy;
                boolean isStatic = bodyTypes.get(i) == NewtonNative.BODY_STATIC;
                paint.setColor(isStatic ? 0xff708198 : 0xff8caaff);
                if (isStatic && i == 0) {
                    canvas.drawRect(x - 900*sx, y - 12*sy, x + 900*sx, y + 12*sy, paint);
                } else {
                    canvas.drawCircle(x, y, 34f * (sx + sy) * 0.5f, paint);
                }
                if (bodies.get(i) == selectedBody) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setColor(0xfff0c977);
                    canvas.drawCircle(x, y, 42f * (sx + sy) * 0.5f, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
            }
        }
    }
}
