package com.pixy.bot;

import java.util.ArrayList;
import java.util.List;

/** Pure Java: spiral of ring offsets (x,z) around a centre, used to spread a crowd (spawn, go) without stacking bots. */
public final class SpawnLayout {
    private SpawnLayout() { }

    /** @param includeCenter true: first slot is the centre itself (go-to point); false: nobody stands on the centre (spawn) */
    public static List<double[]> offsets(int n, double spacing, boolean includeCenter) {
        List<double[]> out = new ArrayList<>(Math.max(0, n));
        if (n <= 0) return out;
        if (includeCenter) out.add(new double[] { 0, 0 });
        for (int ring = 1; out.size() < n; ring++) {
            double r = ring * spacing;
            int cap = Math.max(1, (int) Math.floor(2 * Math.PI * r / spacing));
            double phase = (ring % 2) * Math.PI / cap;                 // stagger neighbouring rings
            for (int i = 0; i < cap && out.size() < n; i++) {
                double a = phase + 2 * Math.PI * i / cap;
                out.add(new double[] { Math.cos(a) * r, Math.sin(a) * r });
            }
        }
        return out;
    }
}
