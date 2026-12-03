package com.pixy.bot;

import java.util.Random;

/** Stage 7 (pure Java): when a following bot walks and when it stands still. */
public final class FollowLogic {
    public static final double START_SLACK = 1.5;   // the target must get this much farther than the follow distance

    private FollowLogic() { }

    /** Hysteresis: walk once the gap exceeds followDist + slack, keep walking until it is back at followDist. */
    public static boolean shouldMove(boolean moving, double dist, double followDist) {
        return moving ? dist > followDist : dist > followDist + START_SLACK;
    }

    /** Each bot keeps its own distance (base .. base+2) so a following crowd is a loose cluster, not a clump. */
    public static double distanceFor(double base, long seed) {
        return base + new Random(seed).nextDouble() * 2.0;
    }
}
