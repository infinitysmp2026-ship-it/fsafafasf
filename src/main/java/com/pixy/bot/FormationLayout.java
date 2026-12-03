package com.pixy.bot;

import java.util.ArrayList;
import java.util.List;

/**
 * Stage 8, pure Java (no Minecraft types): slot positions of the formations.
 * Local coordinates are (x = to the RIGHT, z = FORWARD) in blocks, relative to the formation centre. Slots are never
 * closer than {@code spacing}; circle, square, grid and triangle keep EXACTLY equal spacing between neighbours.
 */
public final class FormationLayout {
    private FormationLayout() { }

    public static final class Shape {
        public final List<double[]> pts;     // {x, z}
        public final boolean centered;       // true: the shape is drawn around the player; false: placed in front of the player
        public final int slots;              // how many slots the formation really has (grid: rows * cols)
        public final String info;
        Shape(List<double[]> pts, boolean centered, int slots, String info) {
            this.pts = pts; this.centered = centered; this.slots = slots; this.info = info;
        }
    }

    // ---------------------------------------------------------------- circle
    /** n bots on one ring, equal angles (so equal spacing). The radius grows with n; never smaller than 2.5 blocks. */
    public static Shape circle(int n, double s) {
        List<double[]> p = new ArrayList<>();
        double r = n <= 1 ? 2.5 : Math.max(2.5, s / (2 * Math.sin(Math.PI / n)));
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;                     // first bot straight ahead
            p.add(new double[] { r * Math.sin(a), r * Math.cos(a) });
        }
        return new Shape(p, true, n, String.format("radius %.1f", r));
    }

    // ---------------------------------------------------------------- square (hollow outline)
    /**
     * Outline of a square whose side is k * spacing (k = ceil(n / 4)), with 4k slots exactly one spacing apart and a slot in
     * every corner. n = 4, 8, 12 ... fill it completely (all gaps exactly equal). Other counts use n of the 4k slots, spread
     * evenly around the square, so no two bots are ever closer than one spacing.
     */
    public static Shape square(int n, double s) {
        List<double[]> p = new ArrayList<>();
        int k = Math.max(1, (n + 3) / 4), cap = 4 * k;
        double side = k * s, h = side / 2;
        for (int i = 0; i < n; i++) {
            int slot = (int) Math.round((double) i * cap / n) % cap;
            double d = slot * s;
            int e = Math.min(3, (int) Math.floor(d / side + 1e-9));
            double t = d - e * side;
            double x, z;
            switch (e) {
                case 0 -> { x = -h + t; z = h; }                 // front edge, left -> right
                case 1 -> { x = h; z = h - t; }                  // right edge, front -> back
                case 2 -> { x = h - t; z = -h; }                 // back edge, right -> left
                default -> { x = -h; z = -h + t; }               // left edge, back -> front
            }
            p.add(new double[] { x, z });
        }
        return new Shape(p, false, n, String.format("side %.1f", side));
    }

    // ---------------------------------------------------------------- triangle (filled, equilateral)
    /** Rows of 1, 2, 3 ... bots, equal spacing inside and between rows (equilateral); apex farthest from the player.
     *  A partly filled last row takes the middle slots of its row (symmetric when the counts allow it). */
    public static Shape triangle(int n, double s) {
        List<double[]> p = new ArrayList<>();
        int rows = 0;
        while (rows * (rows + 1) / 2 < n) rows++;
        double dz = s * Math.sqrt(3) / 2;
        int left = n;
        for (int r = 1; r <= rows && left > 0; r++) {
            int c = Math.min(r, left);
            left -= c;
            int start = (r - c) / 2;                              // a partial last row uses the middle slots of its full row
            for (int j = 0; j < c; j++) p.add(new double[] { (start + j - (r - 1) / 2.0) * s, (rows - r) * dz });
        }
        return new Shape(p, false, n, rows + " rows");
    }

    // ---------------------------------------------------------------- grid
    /** rows x cols slots, row 0 nearest the player. More bots than slots: the extra bots get no slot. */
    public static Shape grid(int n, int rows, int cols, double s) {
        List<double[]> p = new ArrayList<>();
        int used = Math.min(n, rows * cols), left = used;
        for (int r = 0; r < rows && left > 0; r++) {
            int c = Math.min(cols, left);
            left -= c;
            for (int j = 0; j < c; j++) p.add(new double[] { (j - (c - 1) / 2.0) * s, r * s });
        }
        return new Shape(p, false, rows * cols, rows + " x " + cols);
    }

    // ---------------------------------------------------------------- cube
    /**
     * Bots cannot float, so the cube is drawn flat as an isometric cube: the hexagon outline plus the three edges that
     * meet in the middle. Every one of the 9 edges is split into k equal parts of length spacing, so the spacing is equal
     * everywhere (corner neighbours are exactly one spacing apart). A full cube has 9k-2 bots (7, 16, 25, 34, 43, 52 ...);
     * other counts draw the same cube with the last points left out in mirrored pairs.
     */
    public static Shape cube(int n, double s) {
        int k = 1;
        while (9 * k - 2 < n) k++;
        double S = k * s;
        double[][] v = new double[6][];                           // hexagon vertices, angles 90,30,-30,-90,-150,150
        int[] deg = { 90, 30, -30, -90, -150, 150 };
        for (int i = 0; i < 6; i++) v[i] = new double[] { S * Math.cos(Math.toRadians(deg[i])), S * Math.sin(Math.toRadians(deg[i])) };
        List<double[]> order = new ArrayList<>();
        order.add(new double[] { 0, 0 });                         // middle corner
        order.add(v[0]);
        order.add(v[2]); order.add(v[4]);                         // the other two spoke ends
        order.add(v[1]); order.add(v[5]);
        order.add(v[3]);
        // edges in mirror groups: spoke-up | spokes right+left | sides top-right+top-left | right-side + left-side | bottom pair
        double[][][] edges = {
            { { 0, 0 }, v[0] },
            { { 0, 0 }, v[2] }, { { 0, 0 }, v[4] },
            { v[0], v[1] }, { v[5], v[0] },
            { v[1], v[2] }, { v[4], v[5] },
            { v[2], v[3] }, { v[3], v[4] },
        };
        for (int j = 1; j < k; j++)
            for (double[][] e : edges)
                order.add(new double[] { e[0][0] + (e[1][0] - e[0][0]) * j / k, e[0][1] + (e[1][1] - e[0][1]) * j / k });
        List<double[]> p = new ArrayList<>(order.subList(0, Math.min(n, order.size())));
        return new Shape(p, false, n, "isometric cube, edge " + k + " x " + s);
    }

    // ---------------------------------------------------------------- placing in the world
    /** Local (x right, z forward) -> world, for a player at (px, pz) looking along yawDeg (Minecraft yaw: 0 = +Z, 90 = -X). */
    public static double[] toWorld(double px, double pz, double yawDeg, double x, double z) {
        double a = Math.toRadians(yawDeg);
        double fx = -Math.sin(a), fz = Math.cos(a);                // forward
        double rx = -Math.cos(a), rz = -Math.sin(a);               // right
        return new double[] { px + rx * x + fx * z, pz + rz * x + fz * z };
    }

    /** World positions of all slots. Non-centred shapes are moved so the nearest slot is `gap` blocks in front of the player. */
    public static List<double[]> place(Shape sh, double px, double pz, double yawDeg, double gap) {
        double shift = 0;
        if (!sh.centered && !sh.pts.isEmpty()) {
            double minF = Double.MAX_VALUE;
            for (double[] q : sh.pts) minF = Math.min(minF, q[1]);
            shift = gap - minF;
        }
        List<double[]> out = new ArrayList<>(sh.pts.size());
        for (double[] q : sh.pts) out.add(toWorld(px, pz, yawDeg, q[0], q[1] + shift));
        return out;
    }
}
