import com.pixy.bot.*;
import java.util.*;

/** Plain-Java checks of the Stage 8 formations (layout, equal spacing, assignment, orientation). No Minecraft needed. */
public class Stage8Test {
    static int checks = 0;
    static void ok(boolean c, String what) { checks++; if (!c) throw new AssertionError("FAILED: " + what); System.out.println("ok  " + what); }
    static void ok0(boolean c, String what) { if (!c) throw new AssertionError("FAILED: " + what); }

    static double minDist(List<double[]> p) {
        double m = Double.MAX_VALUE;
        for (int i = 0; i < p.size(); i++) for (int j = i + 1; j < p.size(); j++) m = Math.min(m, Math.hypot(p.get(i)[0] - p.get(j)[0], p.get(i)[1] - p.get(j)[1]));
        return m;
    }
    /** largest distance from a point to its nearest neighbour */
    static double maxNearest(List<double[]> p) {
        double worst = 0;
        for (int i = 0; i < p.size(); i++) {
            double m = Double.MAX_VALUE;
            for (int j = 0; j < p.size(); j++) if (i != j) m = Math.min(m, Math.hypot(p.get(i)[0] - p.get(j)[0], p.get(i)[1] - p.get(j)[1]));
            worst = Math.max(worst, m);
        }
        return worst;
    }
    static boolean mirrorSymmetric(List<double[]> p) {
        for (double[] a : p) { boolean f = false; for (double[] b : p) if (Math.abs(a[0] + b[0]) < 1e-6 && Math.abs(a[1] - b[1]) < 1e-6) { f = true; break; } if (!f) return false; }
        return true;
    }

    public static void main(String[] x) {
        int[] counts = { 1, 2, 3, 4, 5, 7, 8, 10, 16, 20, 24, 25, 36, 50, 99, 200 };
        double s = 2.5;
        // ---- circle
        for (int n : counts) {
            var sh = FormationLayout.circle(n, s);
            double r = Math.hypot(sh.pts.get(0)[0], sh.pts.get(0)[1]);
            boolean sameR = true; for (double[] q : sh.pts) sameR &= Math.abs(Math.hypot(q[0], q[1]) - r) < 1e-9;
            boolean equalGaps = true;
            if (n >= 3) { double g0 = Math.hypot(sh.pts.get(0)[0] - sh.pts.get(1)[0], sh.pts.get(0)[1] - sh.pts.get(1)[1]);
                for (int i = 0; i < n; i++) { double[] a = sh.pts.get(i), b = sh.pts.get((i + 1) % n); equalGaps &= Math.abs(Math.hypot(a[0] - b[0], a[1] - b[1]) - g0) < 1e-9; } }
            ok(sh.pts.size() == n && sameR && equalGaps && (n < 2 || minDist(sh.pts) >= s - 1e-9) && sh.centered,
               "circle " + n + ": all on one ring, equal gaps, spacing " + (n < 2 ? "-" : String.format("%.2f", minDist(sh.pts))) + " >= " + s);
        }
        // ---- square
        for (int n : counts) {
            var sh = FormationLayout.square(n, s);
            ok(sh.pts.size() == n && (n < 2 || minDist(sh.pts) >= s - 1e-9), "square " + n + ": exact count, nobody closer than the spacing (" + (n < 2 ? "-" : String.format("%.2f", minDist(sh.pts))) + ")");
        }
        for (int n : new int[] { 4, 8, 12, 16, 24, 40, 100 }) {
            var sh = FormationLayout.square(n, s);
            ok(Math.abs(minDist(sh.pts) - s) < 1e-9 && Math.abs(maxNearest(sh.pts) - s) < 1e-9 && mirrorSymmetric(sh.pts),
               "square " + n + " (multiple of 4): complete outline, every gap exactly " + s + ", mirror symmetric, corners filled");
        }
        { var sh = FormationLayout.square(16, s); double mx = 0, mn = 0; for (double[] q : sh.pts) { mx = Math.max(mx, Math.abs(q[0])); mn = Math.max(mn, Math.abs(q[1])); }
          ok(Math.abs(mx - mn) < 1e-9 && Math.abs(mx - 5.0) < 1e-9, "square 16: a true square (half-width " + mx + " both ways)"); }
        // ---- triangle
        for (int n : counts) {
            var sh = FormationLayout.triangle(n, s);
            ok(sh.pts.size() == n && (n < 2 || minDist(sh.pts) >= s - 1e-9), "triangle " + n + ": exact count, nobody closer than " + s + " (" + (n < 2 ? "-" : String.format("%.2f", minDist(sh.pts))) + ")");
        }
        for (int n : new int[] { 3, 6, 10, 15, 21, 28 }) {
            var sh = FormationLayout.triangle(n, s);
            ok(Math.abs(minDist(sh.pts) - s) < 1e-9 && Math.abs(maxNearest(sh.pts) - s) < 1e-9 && mirrorSymmetric(sh.pts), "triangle " + n + " (full): equilateral, every neighbour exactly " + s + " apart, left/right symmetric");
        }
        // ---- grid
        int[][] grids = { { 4, 4 }, { 4, 6 }, { 6, 6 }, { 1, 5 }, { 3, 1 } };
        for (int[] g : grids) {
            int cells = g[0] * g[1];
            var sh = FormationLayout.grid(cells, g[0], g[1], s);
            Set<Double> xs = new TreeSet<>(), zs = new TreeSet<>(); for (double[] q : sh.pts) { xs.add(Math.round(q[0] * 1e6) / 1e6); zs.add(Math.round(q[1] * 1e6) / 1e6); }
            ok(sh.pts.size() == cells && xs.size() == g[1] && zs.size() == g[0] && (cells < 2 || Math.abs(minDist(sh.pts) - s) < 1e-9) && mirrorSymmetric(sh.pts),
               "grid " + g[0] + " x " + g[1] + " (" + cells + " bots): " + g[0] + " rows, " + g[1] + " columns, spacing exactly " + s + ", symmetric");
        }
        ok(FormationLayout.grid(10, 4, 6, s).pts.size() == 10 && FormationLayout.grid(10, 4, 6, s).slots == 24, "grid 4x6 with only 10 bots: fills from the front, no gaps");
        ok(FormationLayout.grid(30, 4, 6, s).pts.size() == 24, "grid 4x6 with 30 bots: 24 slots, the 6 extra bots get none (reported)");
        ok(FormationLayout.grid(10, 4, 6, s).pts.stream().allMatch(q -> q[1] <= 2 * s + 1e-9), "grid with few bots uses only the front rows (4 + 4 + 2)");
        // ---- cube
        for (int k = 1; k <= 8; k++) {
            int n = 9 * k - 2;
            var sh = FormationLayout.cube(n, s);
            ok(sh.pts.size() == n && Math.abs(minDist(sh.pts) - s) < 1e-6 && mirrorSymmetric(sh.pts),
               "cube " + n + " bots (edge " + k + "): complete isometric cube, every neighbour exactly " + s + " apart, symmetric");
        }
        for (int n : counts) { var sh = FormationLayout.cube(n, s); ok(sh.pts.size() == n && (n < 2 || minDist(sh.pts) >= s - 1e-6), "cube " + n + ": exact count, spacing >= " + s); }
        // ---- placing in the world
        double[] w = FormationLayout.toWorld(100, 200, 0, 0, 5);      // yaw 0 faces +Z
        ok(Math.abs(w[0] - 100) < 1e-9 && Math.abs(w[1] - 205) < 1e-9, "yaw 0 (south): 5 ahead = z+5");
        w = FormationLayout.toWorld(100, 200, 90, 0, 5);               // yaw 90 faces -X
        ok(Math.abs(w[0] - 95) < 1e-9 && Math.abs(w[1] - 200) < 1e-9, "yaw 90 (west): 5 ahead = x-5");
        w = FormationLayout.toWorld(100, 200, 0, 3, 0);                // right of a south-facing player is -X
        ok(Math.abs(w[0] - 97) < 1e-9 && Math.abs(w[1] - 200) < 1e-9, "facing south, 3 to the right = x-3");
        w = FormationLayout.toWorld(0, 0, 180, 0, 5);
        ok(Math.abs(w[0]) < 1e-9 && Math.abs(w[1] + 5) < 1e-9, "yaw 180 (north): 5 ahead = z-5");
        for (double yaw : new double[] { 0, 37, 90, 200, -45 }) {
            var sh = FormationLayout.grid(24, 4, 6, s);
            var pl = FormationLayout.place(sh, 10, 20, yaw, 3.0);
            ok0(Math.abs(minDist(pl) - s) < 1e-9, "rotation keeps spacing");
            double a = Math.toRadians(yaw), fx = -Math.sin(a), fz = Math.cos(a), nearest = Double.MAX_VALUE;
            for (double[] q : pl) nearest = Math.min(nearest, (q[0] - 10) * fx + (q[1] - 20) * fz);
            ok0(Math.abs(nearest - 3.0) < 1e-9, "nearest slot is `gap` in front");
        }
        System.out.println("ok  rotation: for 5 player yaws the spacing is unchanged and the nearest bot is exactly `gap` in front");
        var circ = FormationLayout.place(FormationLayout.circle(12, s), 10, 20, 33, 3.0);
        double cx = 0, cz = 0; for (double[] q : circ) { cx += q[0]; cz += q[1]; }
        ok(Math.abs(cx / 12 - 10) < 1e-9 && Math.abs(cz / 12 - 20) < 1e-9, "circle is centred on the player");
        // ---- assignment
        Random rnd = new Random(7);
        for (int n : new int[] { 1, 10, 24, 50, 100 }) {
            List<double[]> bots = new ArrayList<>();
            for (int i = 0; i < n; i++) bots.add(new double[] { rnd.nextDouble() * 60 - 30, rnd.nextDouble() * 60 - 30 });
            var slots = FormationLayout.place(FormationLayout.circle(n, s), 0, 0, 0, 3);
            int[] a = FormationAssign.assign(bots, slots);
            Set<Integer> used = new HashSet<>(); boolean valid = true;
            for (int v : a) { valid &= v >= 0 && v < n && used.add(v); }
            int[] naive = new int[n]; double naiveSum = 0, sum = 0;
            for (int i = 0; i < n; i++) { naiveSum += Math.hypot(bots.get(i)[0] - slots.get(i)[0], bots.get(i)[1] - slots.get(i)[1]); sum += Math.hypot(bots.get(i)[0] - slots.get(a[i])[0], bots.get(i)[1] - slots.get(a[i])[1]); }
            ok(valid && (n < 10 || sum < naiveSum), "assignment " + n + " bots: every bot one slot, no slot twice, total walking " + String.format("%.0f", sum) + " vs " + String.format("%.0f", naiveSum) + " blocks for arbitrary order");
        }
        { List<double[]> bots = new ArrayList<>(); for (int i = 0; i < 30; i++) bots.add(new double[] { i, 0 });
          var slots = FormationLayout.place(FormationLayout.grid(30, 4, 6, s), 0, 0, 0, 3);
          int[] a = FormationAssign.assign(bots, slots); int none = 0; Set<Integer> u = new HashSet<>(); boolean uniq = true;
          for (int v : a) { if (v < 0) none++; else uniq &= u.add(v); }
          ok(none == 6 && uniq, "30 bots, 24 slots: 24 placed, 6 without a slot, nobody shares a slot"); }
        { List<double[]> bots = new ArrayList<>(); for (int i = 0; i < 5; i++) bots.add(new double[] { i, 0 });
          int[] a = FormationAssign.assign(bots, FormationLayout.place(FormationLayout.square(5, s), 0, 0, 0, 3));
          ok(Arrays.stream(a).distinct().count() == 5 && Arrays.stream(a).allMatch(v -> v >= 0), "5 bots square: all placed"); }
        ok(FormationAssign.assign(new ArrayList<>(), FormationLayout.place(FormationLayout.circle(5, s), 0, 0, 0, 3)).length == 0, "no bots: nothing");
        System.out.println("ALL STAGE 8 LOGIC TESTS PASSED (" + checks + " checks)");
    }
}
