package com.ryn.keyflaw.plugins;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** JVM-only regression tests for whole-layer Puppet Link lookup and chain safety. */
public final class PuppetLayerLinkBridgeSelfTest {
    private static void check(String name, boolean condition) {
        if (!condition) throw new AssertionError(name);
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) {
        Map<String, String> chain = new HashMap<String, String>();
        chain.put("hand", "body");
        chain.put("body", "character");
        check("Link resolves target through chained source layers",
                "character".equals(PuppetLayerLinkBridge.resolveSourceId("hand", chain)));
        check("Link direct source resolves",
                "body".equals(PuppetLayerLinkBridge.resolveSourceId("hand",
                        Collections.singletonMap("hand", "body"))));
        check("unlinked target remains local",
                PuppetLayerLinkBridge.resolveSourceId("hand", Collections.<String, String>emptyMap()) == null);

        chain.put("character", "hand");
        check("cyclic Link source chain is rejected",
                PuppetLayerLinkBridge.resolveSourceId("hand", chain) == null);
        check("null target is rejected",
                PuppetLayerLinkBridge.resolveSourceId(null, chain) == null);

        List<LayerStub> composition = new ArrayList<LayerStub>();
        composition.add(new LayerStub("body", "Body"));
        composition.add(new LayerStub("eye", "Eye"));
        PuppetLayerLinkBridge.captureLayers(composition);
        check("Link picker captures all current layers",
                PuppetLayerLinkBridge.frameLayers().size() == 2);
        composition.clear();
        check("Link picker snapshot is not mutated by renderer list reuse",
                PuppetLayerLinkBridge.frameLayers().size() == 2);
        Object first = PuppetLayerLinkBridge.frameLayers().get(0);
        check("Link resolves layer identity", "body".equals(PuppetLayerLinkBridge.layerId(first)));
        check("Link obtains readable layer label", "Body".equals(PuppetLayerLinkBridge.layerName(first)));

        System.out.println("Puppet Link bridge tests passed.");
    }

    public static final class LayerStub {
        public final String fzZ6OQ2f;
        public final String v1mQyGQ4;
        LayerStub(String id, String name) {
            this.fzZ6OQ2f = id;
            this.v1mQyGQ4 = name;
        }
    }
}
