package com.pixy.bot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Stage 8, pure Java: hands every bot ONE slot, shortest trips first (greedy nearest pairs), so crowds do not cross over. */
public final class FormationAssign {
    private FormationAssign() { }

    /** @return slotOfBot[i] = slot index for bot i, or -1 when there are more bots than slots */
    public static int[] assign(List<double[]> bots, List<double[]> slots) {
        int nb = bots.size(), ns = slots.size();
        int[] res = new int[nb];
        Arrays.fill(res, -1);
        List<double[]> pairs = new ArrayList<>(nb * ns);          // {dist2, bot, slot}
        for (int b = 0; b < nb; b++)
            for (int s = 0; s < ns; s++) {
                double dx = bots.get(b)[0] - slots.get(s)[0], dz = bots.get(b)[1] - slots.get(s)[1];
                pairs.add(new double[] { dx * dx + dz * dz, b, s });
            }
        pairs.sort((p, q) -> { int c = Double.compare(p[0], q[0]); if (c != 0) return c; c = Double.compare(p[1], q[1]); return c != 0 ? c : Double.compare(p[2], q[2]); });
        boolean[] slotUsed = new boolean[ns];
        int left = Math.min(nb, ns);
        for (double[] p : pairs) {
            if (left == 0) break;
            int b = (int) p[1], s = (int) p[2];
            if (res[b] >= 0 || slotUsed[s]) continue;
            res[b] = s; slotUsed[s] = true; left--;
        }
        return res;
    }
}
