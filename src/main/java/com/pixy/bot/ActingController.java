package com.pixy.bot;

import java.util.List;
import java.util.UUID;

/**
 * Stage 6, feature 1 (pure Java): the phase machine of one bot's acting. It owns NO movement and no AI state; it only
 * says whether the acting system is in control this tick. While phase == OFF the normal AI runs untouched, so
 * "resume what it was doing" is simply "stop taking control" - the idle routine was never reset or recreated.
 */
public final class ActingController {
    public enum Phase { OFF, ACTING, RELEASING }
    public static final int RELEASE_MAX_TICKS = 40;   // turning back to the pre-acting heading, at most 2 s

    private final ActingGate gate;
    private final ActingScript script;
    private Phase phase = Phase.OFF;
    private int releaseLeft;
    private boolean startedFlag;

    public ActingController(double startRange, double leaveRange, long seed) {
        gate = new ActingGate(startRange, leaveRange);
        script = new ActingScript(seed);
    }

    public Phase phase() { return phase; }
    public boolean controlling() { return phase != Phase.OFF; }
    public ActingScript script() { return script; }
    public UUID target() { return gate.locked(); }

    /** True once right after acting began (caller remembers the heading to restore). */
    public boolean consumeStarted() { boolean s = startedFlag; startedFlag = false; return s; }

    /** @param realigned the bot has turned back to its old heading (only used while RELEASING) */
    public Phase update(long now, List<ActingGate.Candidate> cands, boolean realigned) {
        switch (phase) {
            case OFF -> {
                if (gate.update(now, cands) != null) { phase = Phase.ACTING; script.reset(); startedFlag = true; }
            }
            case ACTING -> {
                if (gate.update(now, cands) == null) { phase = Phase.RELEASING; releaseLeft = RELEASE_MAX_TICKS; script.finish(); }
            }
            case RELEASING -> {
                if (--releaseLeft <= 0 || realigned) { phase = Phase.OFF; gate.reset(); }
            }
        }
        return phase;
    }

    /** Something else takes over (horn / hunting / death): drop everything at once, no turn back. */
    public void abort() { phase = Phase.OFF; gate.reset(); script.finish(); startedFlag = false; }
}
