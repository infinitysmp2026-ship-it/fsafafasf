package com.pixy.bot;

/** Pure Java: watches one "go to coordinates" trip. Gives up instead of looping forever when there is no progress. */
public final class GoTracker {
    public enum State { GOING, ARRIVED, GAVE_UP }

    private static final int NO_PROGRESS_TICKS = 400;   // 20 s without getting 1 block closer
    private static final int STRANDED_TICKS = 300;      // 15 s of "no route"

    private double best;
    private int sinceProgress, total, stranded;
    private final int maxTicks;

    public GoTracker(double startDist) {
        best = startDist;
        maxTicks = (int) Math.min(6000, 400 + startDist * 30);
    }

    public State update(boolean arrived, boolean noRoute, double dist) {
        if (arrived) return State.ARRIVED;
        total++;
        if (dist < best - 1.0) { best = dist; sinceProgress = 0; } else sinceProgress++;
        stranded = noRoute ? stranded + 1 : 0;
        if (sinceProgress > NO_PROGRESS_TICKS || stranded > STRANDED_TICKS || total > maxTicks) return State.GAVE_UP;
        return State.GOING;
    }
}
