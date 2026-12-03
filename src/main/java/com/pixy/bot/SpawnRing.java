package com.pixy.bot;

/**
 * Stage 7 (pure Java): the i-th spot of a hexagonal crowd layout around a centre. Every spot is at least `spacing`
 * from every other, so bots never stack. Used for mass spawns and for `go @all`.
 */
public final class SpawnRing {
    private SpawnRing() { }

    private static final int[][] DIR = { {1, 0}, {1, -1}, {0, -1}, {-1, 0}, {-1, 1}, {0, 1} };   // axial hex directions

    /** @return {dx, dz} in blocks. includeCenter: index 0 is the centre itself; otherwise index 0 is the first ring. */
    public static double[] spot(int i, double spacing, boolean includeCenter) {
        int k = includeCenter ? i : i + 1;
        if (k == 0) return new double[] { 0, 0 };
        int r = 1;
        while (3 * r * (r + 1) < k) r++;                 // ring r holds 6r spots; rings 1..r hold 3r(r+1)
        int idx = k - 1 - 3 * (r - 1) * r;
        int q = DIR[4][0] * r, s = DIR[4][1] * r;        // start at a corner of the hexagon
        for (int side = 0; side < 6; side++) {
            for (int step = 0; step < r; step++) {
                if (idx == 0) return cart(q, s, spacing);
                idx--;
                q += DIR[side][0]; s += DIR[side][1];
            }
        }
        return cart(q, s, spacing);
    }

    private static double[] cart(int q, int s, double spacing) {
        return new double[] { spacing * (q + s / 2.0), spacing * (Math.sqrt(3) / 2.0 * s) };
    }
}
