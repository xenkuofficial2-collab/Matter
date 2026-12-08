package com.ryn.keyflaw.plugins;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Native layer picker opened from the existing Puppet inspector's Link layer row. */
public final class PuppetLayerLinkActivity extends Activity {
    private String sourceId;
    private Spinner targetSpinner;
    private final ArrayList<String> targetIds = new ArrayList<String>();

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sourceId = getIntent().getStringExtra("puppet_source_id");
        String sourceName = getIntent().getStringExtra("puppet_source_name");
        if (sourceId == null || sourceId.trim().isEmpty()) {
            finish();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(0xff111722);

        TextView title = new TextView(this);
        title.setText("Link layer");
        title.setTextColor(0xfff1f4fa);
        title.setTextSize(20f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title);

        TextView source = new TextView(this);
        source.setText("Puppet source: " + (sourceName == null ? sourceId : sourceName));
        source.setTextColor(0xffaab5c8);
        source.setTextSize(13f);
        source.setPadding(0, dp(8), 0, dp(12));
        root.addView(source);

        TextView help = new TextView(this);
        help.setText("The linked layer joins this source's Puppet mesh and Sway. Pins and bounce deform both layers together while their layer transforms stay independent.");
        help.setTextColor(0xffaab5c8);
        help.setTextSize(13f);
        help.setPadding(0, 0, 0, dp(12));
        root.addView(help);

        targetSpinner = new Spinner(this);
        ArrayList<String> labels = new ArrayList<String>();
        List<?> layers = PuppetGroupMeshBridge.frameLayers();
        for (Object layer : layers) {
            String id = PuppetGroupMeshBridge.layerId(layer);
            if (id == null || id.equals(sourceId)) continue;
            targetIds.add(id);
            String currentSource = PuppetLayerLinkBridge.sourceForTarget(id);
            String label = PuppetGroupMeshBridge.layerName(layer);
            if (sourceId.equals(currentSource)) label += "  · linked";
            else if (currentSource != null) label += "  · linked elsewhere";
            labels.add(label);
        }
        if (labels.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No other layers are available in the current composition.");
            empty.setTextColor(0xfff0c878);
            root.addView(empty);
        } else {
            ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                    android.R.layout.simple_spinner_item, labels);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            targetSpinner.setAdapter(adapter);
            root.addView(targetSpinner);
        }

        Button link = button("Link selected layer");
        link.setEnabled(!targetIds.isEmpty());
        link.setOnClickListener(v -> {
            int index = targetSpinner.getSelectedItemPosition();
            if (index < 0 || index >= targetIds.size()) return;
            String targetId = targetIds.get(index);
            if (PuppetLayerLinkBridge.linkTarget(sourceId, targetId)) {
                Toast.makeText(this, "Layer linked to Puppet mesh and Sway", Toast.LENGTH_SHORT).show();
                finish();
            } else {
                Toast.makeText(this, "Link rejected (cycle or invalid layer)", Toast.LENGTH_LONG).show();
            }
        });
        root.addView(link);

        Button unlink = button("Unlink selected layer");
        unlink.setEnabled(!targetIds.isEmpty());
        unlink.setOnClickListener(v -> {
            int index = targetSpinner.getSelectedItemPosition();
            if (index < 0 || index >= targetIds.size()) return;
            if (PuppetLayerLinkBridge.unlinkTarget(targetIds.get(index), sourceId)) {
                Toast.makeText(this, "Layer unlinked", Toast.LENGTH_SHORT).show();
                finish();
            } else {
                Toast.makeText(this, "Selected layer is not linked to this source", Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(unlink);

        Button close = button("Close");
        close.setOnClickListener(v -> finish());
        root.addView(close);

        setContentView(root);
    }

    private Button button(String value) {
        Button button = new Button(this);
        button.setText(value);
        button.setAllCaps(false);
        button.setTextColor(0xfff1f4fa);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff263349));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(48));
        params.topMargin = dp(8);
        button.setLayoutParams(params);
        return button;
    }

    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
