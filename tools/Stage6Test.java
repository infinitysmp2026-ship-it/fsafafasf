import com.pixy.bot.*;
import java.util.*;

/** Plain-Java checks of the Stage 6 rules (acting gate / script / controller, automatic horn). No Minecraft needed. */
public class Stage6Test {
    static int checks = 0;
    static void ok(boolean c, String what) { checks++; if (!c) throw new AssertionError("FAILED: " + what); System.out.println("ok  " + what); }
    static ActingGate.Candidate cand(UUID id, double d, boolean look) { return new ActingGate.Candidate(id, d, look); }

    public static void main(String[] a) {
        gate();
        script();
        controllerResume();
        multiPlayer();
        autoHorn();
        autoHornWithBots();
        System.out.println("ALL STAGE 6 LOGIC TESTS PASSED (" + checks + " checks)");
    }

    // ------------------------------------------------------------------ 1. attention gate
    static void gate() {
        UUID p = UUID.randomUUID();
        ActingGate g = new ActingGate(8, 11);
        long first = -1;
        for (long t = 0; t < 200; t++) { if (g.update(t, List.of(cand(p, 5, true))) != null) { first = t; break; } }
        ok(first >= 40 && first <= 48, "player in range and looking: bot reacts after ~2 s (first reaction at tick " + first + ")");

        g = new ActingGate(8, 11);
        boolean any = false;
        for (long t = 0; t < 400; t++) any |= g.update(t, List.of(cand(p, 5, false))) != null;
        ok(!any, "player in range but NOT looking for 20 s: bot never reacts");

        g = new ActingGate(8, 11);
        any = false;
        for (long t = 0; t < 100; t++) any |= g.update(t, List.of(cand(p, 5, t % 4 < 3 && t % 8 < 3))) != null;
        ok(!any, "quick mouse sweeps across the bot (3 ticks) do not count as looking");

        g = new ActingGate(8, 11);
        first = -1;
        for (long t = 0; t < 300; t++) { if (g.update(t, List.of(cand(p, 5, t >= 100))) != null) { first = t; break; } }
        ok(first >= 106 && first <= 108, "player waits 5 s then looks at the bot: reacts as soon as the look is steady (tick " + first + ")");

        g = new ActingGate(8, 11);
        first = -1;
        for (long t = 0; t < 300; t++) { if (g.update(t, List.of(cand(p, 20, true))) != null) { first = t; break; } }
        ok(first < 0, "player 20 blocks away looking at the bot: nothing");

        g = new ActingGate(8, 11);
        for (long t = 0; t < 60; t++) g.update(t, List.of(cand(p, 5, true)));
        ok(g.locked() != null, "locked on the player");
        ok(g.update(60, List.of(cand(p, 10, true))) != null, "player steps back to 10 blocks (inside leave range 11): still acting, no flicker");
        ok(g.update(61, List.of(cand(p, 12, true))) == null, "player moves beyond leave range: acting ends");
        // returns: dwell must be collected again
        first = -1;
        for (long t = 62; t < 300; t++) { if (g.update(t, List.of(cand(p, 4, true))) != null) { first = t; break; } }
        ok(first >= 62 + 40, "player comes back: a fresh 2 s wait first (tick " + first + ")");

        g = new ActingGate(8, 11);
        any = false;
        for (long t = 0; t < 400; t++) any |= g.update(t, List.of(cand(p, t % 30 < 25 ? 9.5 : 6, true))) != null;
        ok(!any, "player hovering at the edge (never 2 s inside the range): no reaction");

        g = new ActingGate(8, 11);
        for (long t = 0; t < 60; t++) g.update(t, List.of(cand(p, 5, true)));
        ok(g.update(60, List.of()) == null, "player disconnects / dies / teleports away: acting ends");
    }

    // ------------------------------------------------------------------ 2. acting script
    static void script() {
        Map<ActingScript.Move, Integer> total = new EnumMap<>(ActingScript.Move.class);
        Set<String> sequences = new HashSet<>();
        boolean bounded = true, neverRepeats = true, crouchOk = true, stepsNetZero = true, swingsOk = true;
        int maxCrouchRun = 0;
        for (long seed = 1; seed <= 200; seed++) {
            ActingScript s = new ActingScript(seed);
            List<ActingScript.Move> seq = new ArrayList<>();
            ActingScript.Move prev = ActingScript.Move.EYE_CONTACT, lastNonEye = null;
            int crouchRun = 0, stepSum = 0, swings = 0;
            for (int t = 0; t < 4000; t++) {
                s.tick();
                bounded &= Math.abs(s.yawOff) <= 50 && Math.abs(s.pitchOff) <= 25;
                crouchRun = s.crouch ? crouchRun + 1 : 0;
                maxCrouchRun = Math.max(maxCrouchRun, crouchRun);
                ActingScript.Move cur = s.current();
                if (cur == ActingScript.Move.SIDESTEP) stepSum += s.step;
                if (cur == ActingScript.Move.GESTURE && s.swing) swings++;
                if (cur != prev) {
                    if (prev == ActingScript.Move.SIDESTEP) { stepsNetZero &= stepSum == 0; stepSum = 0; }
                    if (prev == ActingScript.Move.GESTURE) { swingsOk &= swings >= 1 && swings <= 4; swings = 0; }
                    if (cur != ActingScript.Move.EYE_CONTACT) {
                        neverRepeats &= cur != lastNonEye; lastNonEye = cur; seq.add(cur);
                    }
                    prev = cur;
                }
            }
            s.finish();
            crouchOk &= !s.crouch;
            sequences.add(seq.toString());
            for (ActingScript.Move m : ActingScript.Move.values()) total.merge(m, s.movesUsed(m), Integer::sum);
        }
        ok(bounded, "head offsets always stay within +-50 yaw / +-25 pitch");
        ok(maxCrouchRun <= 12, "crouch is only ever tapped briefly (longest hold " + maxCrouchRun + " ticks)");
        ok(crouchOk, "finish() always releases crouch");
        ok(neverRepeats, "the same move is never played twice in a row");
        ok(stepsNetZero, "every sidestep goes out and comes back (bot does not drift away)");
        ok(swingsOk, "a gesture is 1-4 arm swings");
        boolean all = true; for (ActingScript.Move m : ActingScript.Move.values()) if (m != ActingScript.Move.EYE_CONTACT) all &= total.get(m) > 0;
        ok(all, "all moves occur (head movement, look around, nod, shake, gesture, crouch/stand, hop, sidestep): " + total);
        ok(sequences.size() >= 195, "200 bots play 200 different sequences (" + sequences.size() + " distinct)");
        // durations are not a fixed loop
        ActingScript s = new ActingScript(42);
        List<Integer> gaps = new ArrayList<>(); int run = 0;
        for (int t = 0; t < 6000; t++) { s.tick(); if (s.current() == ActingScript.Move.EYE_CONTACT) run++; else if (run > 0) { gaps.add(run); run = 0; } }
        ok(new HashSet<>(gaps).size() >= 8, "pauses between moves vary (" + new HashSet<>(gaps).size() + " different lengths) - no repeating loop");
    }

    // ------------------------------------------------------------------ 3. take control / give back
    /** Stand-in for the idle routine: a counter that only advances when the acting system is NOT in control. */
    static void controllerResume() {
        UUID p = UUID.randomUUID();
        ActingController c = new ActingController(8, 11, 7);
        int idleProgress = 0, frozenAt = -1, resumedFrom = -1;
        long actStart = -1, actEnd = -1;
        ActingController.Phase last = ActingController.Phase.OFF;
        for (long t = 0; t < 600; t++) {
            boolean near = t >= 10 && t < 250;
            List<ActingGate.Candidate> cands = near ? List.of(cand(p, 4, true)) : List.of();
            ActingController.Phase ph = c.update(t, cands, c.phase() == ActingController.Phase.RELEASING && t > 270);
            if (ph == ActingController.Phase.ACTING && last == ActingController.Phase.OFF) { actStart = t; frozenAt = idleProgress; }
            if (ph == ActingController.Phase.OFF && last == ActingController.Phase.RELEASING) { actEnd = t; }
            if (!c.controlling()) { idleProgress++; if (actEnd == t) resumedFrom = idleProgress - 1; }
            if (ph == ActingController.Phase.ACTING) c.script().tick();
            last = ph;
        }
        ok(actStart >= 50 && actStart <= 58, "bot kept doing its normal activity ~2 s after the player arrived (acting began at tick " + actStart + ")");
        ok(actStart - 10 >= 40 && frozenAt == (int) actStart, "idle progressed every tick until acting began (" + frozenAt + " steps)");
        ok(actEnd > 250, "acting ended after the player left (tick " + actEnd + ")");
        ok(resumedFrom == frozenAt, "idle routine resumed from exactly where it stopped (" + frozenAt + " -> " + resumedFrom + "), never reset");
        ok(!c.controlling() && c.target() == null, "no acting state left behind (no tracking, no control)");

        ActingController d = new ActingController(8, 11, 8);
        for (long t = 0; t < 80; t++) d.update(t, List.of(cand(p, 4, true)), false);
        ok(d.phase() == ActingController.Phase.ACTING, "acting again");
        d.abort();
        ok(d.phase() == ActingController.Phase.OFF && !d.script().crouch, "horn / hunt starts mid-acting: control dropped at once, crouch released");
    }

    // ------------------------------------------------------------------ 4. several real players
    static void multiPlayer() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        ActingController c = new ActingController(8, 11, 3);
        for (long t = 0; t < 70; t++) c.update(t, List.of(cand(a, 6, true), cand(b, 3, false)), false);
        ok(c.phase() == ActingController.Phase.ACTING && a.equals(c.target()),
           "two players: only the one who LOOKS at the bot is acted for (even though the other is closer)");
        for (long t = 70; t < 200; t++) c.update(t, List.of(cand(a, 6, true), cand(b, 2, true)), false);
        ok(a.equals(c.target()), "second player starts looking: bot stays with the first one (no ping-pong)");
        long t = 200, offAt = -1;
        for (; t < 215 && offAt < 0; t++) if (c.update(t, List.of(cand(b, 2, true)), true) == ActingController.Phase.OFF) offAt = t;
        ok(offAt >= 0 && c.target() == null, "first player leaves: bot lets go (tick " + offAt + "); the second must earn its own 2 s");
        long again = -1;
        for (; t < 400; t++) { if (c.update(t, List.of(cand(b, 2, true)), false) == ActingController.Phase.ACTING) { again = t; break; } }
        ok(again >= offAt + 40, "second player then gets the acting after a fresh 2 s (tick " + again + ")");

        ActingGate g = new ActingGate(8, 11);
        UUID x = UUID.randomUUID(), y = UUID.randomUUID();
        UUID got = null;
        for (long u = 0; u < 60 && got == null; u++) got = g.update(u, List.of(cand(x, 7, true), cand(y, 3, true)));
        ok(y.equals(got), "both looking: the nearest player wins");
    }

    // ------------------------------------------------------------------ 5. automatic horn decision
    static AutoHornLogic.Verdict dec(AutoHornLogic l, boolean en, boolean victimBot, boolean realAtk, boolean dmg, boolean horn, int waiting, long t) {
        return l.decide(en, victimBot, realAtk, dmg, horn, waiting, t);
    }
    static void autoHorn() {
        AutoHornLogic l = new AutoHornLogic();
        ok(dec(l, true, true, true, true, true, 5, 100) == AutoHornLogic.Verdict.TRIGGER, "real player hits a bot that has a horn: TRIGGER");
        l = new AutoHornLogic();
        ok(dec(l, true, true, true, true, false, 5, 100) == AutoHornLogic.Verdict.NO_HORN, "bot WITHOUT a horn: no automatic activation");
        ok(dec(l, false, true, true, true, true, 5, 100) == AutoHornLogic.Verdict.DISABLED, "switched off (config / hunter off / horn off): nothing");
        ok(dec(l, true, true, false, true, true, 5, 100) == AutoHornLogic.Verdict.ATTACKER_NOT_REAL_PLAYER, "hit by a bot / mob / fall: nothing");
        ok(dec(l, true, false, true, true, true, 5, 100) == AutoHornLogic.Verdict.VICTIM_NOT_BOT, "a real player hit by a real player: not our business");
        ok(dec(l, true, true, true, false, true, 5, 100) == AutoHornLogic.Verdict.NO_DAMAGE, "zero damage (snowball): nothing");
        ok(dec(l, true, true, true, true, true, 0, 100) == AutoHornLogic.Verdict.NOBODY_WAITING, "everyone already hunting: no second horn");
        ok(dec(l, true, true, true, true, true, 5, 100) == AutoHornLogic.Verdict.TRIGGER, "trigger");
        for (long t = 101; t < 140; t++)
            if (dec(l, true, true, true, true, true, 5, t) != AutoHornLogic.Verdict.COOLDOWN) throw new AssertionError("FAILED: duplicate trigger at " + t);
        ok(true, "39 further hits in the next 2 s: all absorbed (no duplicate activation)");
        ok(dec(l, true, true, true, true, true, 5, 140) == AutoHornLogic.Verdict.TRIGGER, "later, with new waiting bots: may trigger again");
    }

    // ------------------------------------------------------------------ 6. with the real horn logic
    static class FakeBot implements Armable {
        boolean hunting, horn; long armedBy = -1;
        FakeBot(boolean horn) { this.horn = horn; }
        public boolean isHunting() { return hunting; }
        public void activate(long g) { hunting = true; armedBy = g; }
    }
    static long hornCount = 0;
    static int activations = 0;
    /** The same sequence AutoHorn.onDamage() performs, with FakeBots instead of PixyBotPlayers. */
    static AutoHornLogic.Verdict hit(AutoHornLogic l, List<FakeBot> all, FakeBot victim, boolean real, long tick) {
        int waiting = 0; for (FakeBot b : all) if (!b.hunting) waiting++;
        AutoHornLogic.Verdict v = l.decide(true, true, real, true, victim.horn, waiting, tick);
        if (v == AutoHornLogic.Verdict.TRIGGER) { activations++; HornLogic.blow(all, ++hornCount); }
        return v;
    }
    static void autoHornWithBots() {
        AutoHornLogic l = new AutoHornLogic();
        List<FakeBot> bots = new ArrayList<>();
        for (int i = 0; i < 10; i++) bots.add(new FakeBot(i == 3));
        ok(bots.stream().noneMatch(FakeBot::isHunting), "10 bots, one carries a horn, all passive; nobody touched them");
        ok(hit(l, bots, bots.get(5), true, 100) == AutoHornLogic.Verdict.NO_HORN && bots.stream().noneMatch(FakeBot::isHunting),
           "player hits a bot without a horn: everyone stays passive");
        ok(hit(l, bots, bots.get(3), false, 110) == AutoHornLogic.Verdict.ATTACKER_NOT_REAL_PLAYER && bots.stream().noneMatch(FakeBot::isHunting),
           "a bot hits the horn bot: nothing");
        ok(hit(l, bots, bots.get(3), true, 120) == AutoHornLogic.Verdict.TRIGGER && bots.stream().allMatch(FakeBot::isHunting),
           "player hits the horn bot: ALL 10 bots become active");
        for (long t = 121; t < 160; t += 3) hit(l, bots, bots.get(3), true, t);
        ok(activations == 1 && hornCount == 1, "repeated hits: exactly one horn activation (hornCount=" + hornCount + ")");
        ok(bots.stream().allMatch(b -> b.armedBy == 1), "every bot was armed by that one horn");
        FakeBot late = new FakeBot(false); bots.add(late);
        ok(!late.isHunting(), "bot spawned afterwards stays passive (Stage 5 rule kept)");
        int n = HornLogic.blow(bots, ++hornCount);
        ok(n == 1 && late.isHunting() && bots.get(0).armedBy == 1, "manual horn / Hunter Mode still works and only arms the waiting bot");
    }
}
