package com.pixy.bot;

import java.util.Random;

/**
 * Stage 6, feature 1 (pure Java): the random "body language" played while a bot acts for a real player.
 * Produces, every tick, a small head offset (relative to looking straight at the player) plus one-shot requests
 * (arm swing, hop, sidestep) and a crouch flag. Moves are picked at random with per-bot preferences, never the same
 * one twice in a row, always separated by a stretch of plain eye contact with tiny random head jitter, so it does not
 * look like a repeating loop. Every move ends with crouch released and the head offset heading back to zero.
 */
public final class ActingScript {
    public enum Move { EYE_CONTACT, LOOK_AROUND, NOD, HEAD_SHAKE, GESTURE, CROUCH_PLAY, HOP, SIDESTEP }

    // ---- outputs, valid after tick()
    public float yawOff, pitchOff;     // head offset in degrees, relative to facing the player
    public boolean crouch;             // hold sneak
    public boolean swing;              // swing the arm once this tick (talking gesture)
    public boolean hop;                // jump once this tick
    public int step;                   // -1 / 0 / +1: sideways step requested this tick
    public final float turnRate;       // degrees per tick when turning to face the player

    private final Random rnd;
    private final double[] weight = new double[Move.values().length];
    private final int[] used = new int[Move.values().length];
    private Move cur = Move.EYE_CONTACT, last = Move.EYE_CONTACT;
    private int left, sub, count, stepDir, stepLen;
    private float tYaw, tPitch;

    /** Stage 7 crowd styles: how a bot behaves while it only LOOKS at someone (look orders, standing followers). */
    public enum Role { STILL, FIDGET, JUMPY }

    private final int minBreath, spanBreath;   // ticks of plain eye contact between two moves

    public ActingScript(long seed) {
        this(seed, new double[] { 0, 3.0, 2.0, 1.5, 3.0, 1.5, 0.7, 1.5 }, 20, 60);
    }

    /** Crowd member: mostly standing, long pauses; only JUMPY bots hop (rarely), no gestures / crouching. */
    public ActingScript(long seed, Role role) {
        this(seed,
            switch (role) {
                case STILL  -> new double[] { 0, 0.6, 0.5, 0.1, 0, 0, 0,   0 };
                case FIDGET -> new double[] { 0, 1.2, 0.6, 0.3, 0, 0, 0,   1.0 };
                case JUMPY  -> new double[] { 0, 1.0, 0.4, 0.2, 0, 0, 1.0, 0.8 };
            },
            role == Role.STILL ? 80 : 50, role == Role.STILL ? 260 : 190);
    }

    /** About 55 % of a crowd stand still, 30 % fidget, 15 % are jumpy - fixed per bot by its seed. */
    public static Role roleFor(long seed) {
        double r = new Random(seed * 0x9E3779B97F4A7C15L ^ 0xC0FFEEL).nextDouble();
        return r < 0.55 ? Role.STILL : r < 0.85 ? Role.FIDGET : Role.JUMPY;
    }

    private ActingScript(long seed, double[] base, int minBreath, int spanBreath) {
        rnd = new Random(seed ^ 0x5DEECE66DL);
        turnRate = 5f + rnd.nextFloat() * 5f;
        this.minBreath = minBreath; this.spanBreath = spanBreath;
        for (int i = 0; i < weight.length; i++) weight[i] = base[i] * (0.5 + rnd.nextDouble());   // personal taste
        reset();
    }

    public void reset() {
        cur = Move.EYE_CONTACT; last = Move.EYE_CONTACT;
        left = 8 + rnd.nextInt(30);        // look at the player for a moment before the first move
        sub = 0; count = 0; tYaw = 0; tPitch = 0;
        yawOff = 0; pitchOff = 0; crouch = false; swing = false; hop = false; step = 0;
    }

    /** Leaving the acting state: nothing may stay pressed. */
    public void finish() { crouch = false; swing = false; hop = false; step = 0; tYaw = 0; tPitch = 0; }

    public int movesUsed(Move m) { return used[m.ordinal()]; }
    public Move current() { return cur; }

    public void tick() {
        swing = false; hop = false; step = 0;
        if (--left <= 0) next();
        run();
        yawOff = approach(yawOff, tYaw, 3.5f);
        pitchOff = approach(pitchOff, tPitch, 2.5f);
    }

    private static float approach(float v, float t, float max) {
        float d = t - v;
        return v + (d > max ? max : d < -max ? -max : d);
    }

    private void next() {
        if (cur == Move.CROUCH_PLAY) crouch = false;
        if (cur != Move.EYE_CONTACT) {                      // after any move: a breather of plain eye contact
            last = cur; cur = Move.EYE_CONTACT;
            left = minBreath + rnd.nextInt(spanBreath); sub = 0; tYaw = 0; tPitch = 0;
            return;
        }
        double sum = 0;
        for (int i = 1; i < weight.length; i++) if (Move.values()[i] != last) sum += weight[i];
        double r = rnd.nextDouble() * sum;
        Move pick = Move.GESTURE;
        for (int i = 1; i < weight.length; i++) {
            if (Move.values()[i] == last) continue;
            r -= weight[i];
            if (r <= 0) { pick = Move.values()[i]; break; }
        }
        begin(pick);
    }

    private void begin(Move m) {
        cur = m; used[m.ordinal()]++; sub = 0; left = 9999;      // 9999 = "until the move ends itself"
        switch (m) {
            case LOOK_AROUND -> count = 2 + rnd.nextInt(2);
            case NOD -> count = 2 * (2 + rnd.nextInt(2));
            case HEAD_SHAKE -> count = 4 + rnd.nextInt(2);
            case GESTURE -> { count = 1 + rnd.nextInt(4); sub = 2 + rnd.nextInt(6); }
            case CROUCH_PLAY -> { count = 2 * (1 + rnd.nextInt(3)); sub = 1; }   // even: always ends standing
            case HOP -> left = 15 + rnd.nextInt(10);
            case SIDESTEP -> {
                stepDir = rnd.nextBoolean() ? 1 : -1; stepLen = 3 + rnd.nextInt(4);
                left = 2 * stepLen + 10;
            }
            default -> { }
        }
    }

    private void run() {
        switch (cur) {
            case EYE_CONTACT -> {
                if (--sub <= 0) {                            // tiny random drift so the stare is never frozen
                    sub = 12 + rnd.nextInt(40);
                    tYaw = (rnd.nextFloat() - 0.5f) * 8f;
                    tPitch = (rnd.nextFloat() - 0.5f) * 6f;
                }
            }
            case LOOK_AROUND -> {
                if (--sub <= 0) {
                    if (count-- <= 0) { left = 1; tYaw = 0; tPitch = 0; }
                    else {
                        tYaw = (rnd.nextBoolean() ? 1 : -1) * (15f + rnd.nextFloat() * 30f);
                        tPitch = -8f + rnd.nextFloat() * 16f;
                        sub = 12 + rnd.nextInt(20);
                    }
                }
            }
            case NOD -> {
                if (--sub <= 0) {
                    if (count <= 0) { left = 1; tPitch = 0; }
                    else { tPitch = (count % 2 == 0) ? 12f : -3f; count--; sub = 5 + rnd.nextInt(3); }
                }
            }
            case HEAD_SHAKE -> {
                if (--sub <= 0) {
                    if (count <= 0) { left = 1; tYaw = 0; }
                    else { tYaw = (count % 2 == 0) ? 14f : -14f; count--; sub = 5 + rnd.nextInt(3); }
                }
            }
            case GESTURE -> {
                if (--sub <= 0) {
                    if (count <= 0) left = 1;
                    else { swing = true; count--; sub = 6 + rnd.nextInt(14); }
                }
            }
            case CROUCH_PLAY -> {
                if (--sub <= 0) {
                    if (count <= 0) { left = 1; crouch = false; }
                    else { crouch = !crouch; count--; sub = 3 + rnd.nextInt(6); }
                }
            }
            case HOP -> { if (sub++ == 0) hop = true; }
            case SIDESTEP -> {
                if (sub < stepLen) step = stepDir; else if (sub < 2 * stepLen) step = -stepDir;   // out, then back
                sub++;
            }
        }
    }
}
