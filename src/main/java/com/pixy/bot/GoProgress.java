package com.pixy.bot;

/**
 * Stage 7 (pure Java): judges one bot's `go` order. Arrival, time-out and "stuck" detection so a bot never keeps
 * repeating the same movement forever: standing still for 5 s, or making no progress for 20 s, ends the order.
 */
public final class GoProgress {
    public enum Result { MOVING, ARRIVED, STUCK, TIMEOUT }

    public static final double ARRIVE_RADIUS = 1.2;   // horizontal blocks
    public static final double ARRIVE_DY = 3.0;       // vertical tolerance
    public static final int SAMPLE_TICKS = 60;        // position is compared once a second
    public static final int MAX_STILL_SAMPLES = 5;
    public static final int NO_GAIN_TICKS = 400;      // best distance must improve by 2 blocks within this window

    private final long start;
    private final int maxTicks;
    private long lastSample;
    private double lastX, lastZ, best;
    private long bestTick;
    private int still;
    private boolean init;

    public GoProgress(long startTick, double startDist) {
        start = startTick;
        maxTicks = 600 + (int) Math.min(startDist * 30.0, 200000);
        best = Double.MAX_VALUE;
    }

    public Result update(long now, double x, double z, double dist, double dy) {
        if (dist <= ARRIVE_RADIUS && Math.abs(dy) <= ARRIVE_DY) return Result.ARRIVED;
        if (now - start > maxTicks) return Result.TIMEOUT;
        if (!init) { init = true; lastSample = now; lastX = x; lastZ = z; best = dist; bestTick = now; return Result.MOVING; }
        if (dist < best - 2.0) { best = dist; bestTick = now; }
        else if (now - bestTick > NO_GAIN_TICKS) return Result.STUCK;
        if (now - lastSample >= SAMPLE_TICKS) {
            double mx = x - lastX, mz = z - lastZ;
            still = (mx * mx + mz * mz < 1.0) ? still + 1 : 0;
            lastSample = now; lastX = x; lastZ = z;
            if (still >= MAX_STILL_SAMPLES) return Result.STUCK;
        }
        return Result.MOVING;
    }
}
