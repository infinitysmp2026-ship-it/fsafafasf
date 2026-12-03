package com.pixy.bot;

/** Pure Java: when a following bot walks, sprints or stands still. Hysteresis so it never twitches at the edge. */
public final class FollowPolicy {
    public enum Move { HOLD, WALK, SPRINT }
    private FollowPolicy() { }

    /**
     * @param dist     distance to the target
     * @param desired  the distance this bot likes to keep
     * @param moving   it was walking last tick
     * @param sprinting it was sprinting last tick
     */
    public static Move decide(double dist, double desired, boolean moving, boolean sprinting) {
        boolean sprint = sprinting ? dist > desired + 4.0 : dist > desired + 9.0;   // only to catch up
        if (sprint) return Move.SPRINT;
        boolean walk = moving ? dist > desired : dist > desired + 1.5;                // start 1.5 later than it stops
        return walk ? Move.WALK : Move.HOLD;
    }
}
