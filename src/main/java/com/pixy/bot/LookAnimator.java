package com.pixy.bot;

import java.util.Random;

/**
 * Pure Java: the "living crowd" body language of a bot that is looking at someone (king scene, group reaction).
 * Every bot gets a role from its seed: STILL (just stands, tiny head drift, rare glance), SUBTLE (glances, weight
 * shifts) or LIVELY (also hops now and then). Nobody hops continuously: hops are 8-35 s apart (LIVELY only, a few
 * SUBTLE bots very rarely), and all timers start at random values so a crowd never moves in sync.
 */
public final class LookAnimator {
    public enum Role { STILL, SUBTLE, LIVELY }

    public static final int MIN_HOP_GAP = 160;           // ticks (8 s)

    public float yawOff, pitchOff;                        // head offset relative to facing the target (degrees)
    public boolean hop;                                   // jump once this tick
    public int step;                                      // -1/0/+1 sideways step this tick (goes out and back)
    public final Role role;
    public final float turnRate;                          // deg/tick used to turn toward the target

    private final Random rnd;
    private final int glanceMin, glanceMax, stepMin, stepMax, hopMin, hopMax;   // 0 = never
    private final float driftYaw, driftPitch;
    private int glanceIn, stepIn, hopIn, glanceLeft, stepPhase, stepLen, stepDir, driftIn;
    private float tYaw, tPitch;
    private int hops;

    public LookAnimator(long seed) {
        rnd = new Random(seed * 0x9E3779B97F4A7C15L + 12345);
        double r = rnd.nextDouble();
        role = r < 0.40 ? Role.STILL : r < 0.80 ? Role.SUBTLE : Role.LIVELY;
        turnRate = 4f + rnd.nextFloat() * 6f;
        switch (role) {
            case STILL -> { glanceMin = 200; glanceMax = 500; stepMin = 0; stepMax = 0; hopMin = 0; hopMax = 0; driftYaw = 2f; driftPitch = 1.5f; }
            case SUBTLE -> {
                glanceMin = 120; glanceMax = 300; stepMin = 250; stepMax = 600; driftYaw = 4f; driftPitch = 3f;
                boolean rareHop = rnd.nextDouble() < 0.25;
                hopMin = rareHop ? 600 : 0; hopMax = rareHop ? 1800 : 0;
            }
            default -> { glanceMin = 80; glanceMax = 200; stepMin = 160; stepMax = 400; hopMin = 160; hopMax = 700; driftYaw = 6f; driftPitch = 4f; }
        }
        glanceIn = between(glanceMin, glanceMax); stepIn = between(stepMin, stepMax); hopIn = between(hopMin, hopMax);
    }

    private int between(int lo, int hi) { return hi <= 0 ? -1 : lo + rnd.nextInt(Math.max(1, hi - lo)); }

    public int hopsSoFar() { return hops; }

    public void tick() {
        hop = false; step = 0;
        if (--driftIn <= 0) {                               // tiny head drift, never frozen
            driftIn = 15 + rnd.nextInt(40);
            if (glanceLeft <= 0) { tYaw = (rnd.nextFloat() - 0.5f) * 2 * driftYaw; tPitch = (rnd.nextFloat() - 0.5f) * 2 * driftPitch; }
        }
        if (glanceLeft > 0) { if (--glanceLeft == 0) { tYaw = 0; tPitch = 0; } }
        else if (glanceIn > 0 && --glanceIn == 0) {          // look away for a moment, then back
            glanceLeft = 20 + rnd.nextInt(26);
            tYaw = (rnd.nextBoolean() ? 1 : -1) * (15f + rnd.nextFloat() * 25f);
            tPitch = -8f + rnd.nextFloat() * 16f;
            glanceIn = between(glanceMin, glanceMax);
        }
        if (stepPhase > 0) {                                 // weight shift: out, then back
            step = stepPhase <= stepLen ? stepDir : -stepDir;
            if (++stepPhase > 2 * stepLen) stepPhase = 0;
        } else if (stepIn > 0 && --stepIn == 0) {
            stepDir = rnd.nextBoolean() ? 1 : -1; stepLen = 3 + rnd.nextInt(3); stepPhase = 1;
            stepIn = between(stepMin, stepMax);
        }
        if (hopIn > 0 && --hopIn == 0) { hop = true; hops++; hopIn = Math.max(MIN_HOP_GAP, between(hopMin, hopMax)); }
        yawOff = approach(yawOff, tYaw, 2.5f);
        pitchOff = approach(pitchOff, tPitch, 2f);
    }

    private static float approach(float v, float t, float m) { float d = t - v; return v + (d > m ? m : d < -m ? -m : d); }
}
