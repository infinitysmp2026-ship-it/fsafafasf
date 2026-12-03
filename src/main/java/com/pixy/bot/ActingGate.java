package com.pixy.bot;

import java.util.*;

/**
 * Stage 6, feature 1 (pure Java, no Minecraft types): decides WHEN a passive bot should start reacting to a real player.
 *
 * A player must stay within startRange for DWELL ticks (~2 s, during which the bot just keeps doing what it was doing)
 * AND have been looking at the bot for the last LOOK ticks. Several players: the nearest qualifying one is chosen and
 * the bot stays locked to it until it leaves (leaveRange > startRange gives hysteresis so it does not flicker).
 */
public final class ActingGate {
    public static final int DWELL_TICKS = 40;   // ~2 s
    public static final int LOOK_TICKS = 6;     // looking must be steady for 0.3 s (a quick mouse sweep does not count)

    public record Candidate(UUID id, double dist, boolean looking) { }

    private static final class Seen { long first; long lookSince = -1; }

    private final Map<UUID, Seen> seen = new HashMap<>();
    private final double startRange, leaveRange;
    private UUID locked;

    public ActingGate(double startRange, double leaveRange) {
        this.startRange = startRange;
        this.leaveRange = Math.max(leaveRange, startRange);
    }

    /** @param cands every real player within leaveRange (others must simply be left out). @return locked player or null */
    public UUID update(long now, List<Candidate> cands) {
        if (locked != null) {
            for (Candidate c : cands) if (c.id().equals(locked) && c.dist() <= leaveRange) return locked;
            locked = null;                  // moved away / left the server / died
            seen.clear();
            return null;
        }
        Set<UUID> present = new HashSet<>();
        for (Candidate c : cands) {
            if (c.dist() > startRange) continue;          // in the outer band: not approaching, no dwell time collected
            present.add(c.id());
            Seen s = seen.computeIfAbsent(c.id(), k -> { Seen n = new Seen(); n.first = now; return n; });
            if (c.looking()) { if (s.lookSince < 0) s.lookSince = now; } else s.lookSince = -1;
        }
        seen.keySet().retainAll(present);
        Candidate best = null;
        for (Candidate c : cands) {
            Seen s = seen.get(c.id());
            if (s == null) continue;
            boolean q = now - s.first >= DWELL_TICKS && s.lookSince >= 0 && now - s.lookSince >= LOOK_TICKS;
            if (q && (best == null || c.dist() < best.dist())) best = c;
        }
        if (best != null) { locked = best.id(); seen.clear(); }
        return locked;
    }

    public UUID locked() { return locked; }
    public void reset() { locked = null; seen.clear(); }
}
