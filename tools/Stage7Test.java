import com.pixy.bot.*;
import java.util.*;

/** Plain-Java checks of the Stage 7 rules (crowd layout, unique names, follow, go, look animation). No Minecraft needed. */
public class Stage7Test {
    static int checks = 0;
    static void ok(boolean c, String what) { checks++; if (!c) throw new AssertionError("FAILED: " + what); System.out.println("ok  " + what); }

    public static void main(String[] a) {
        layout();
        names();
        follow();
        go();
        look();
        System.out.println("ALL STAGE 7 LOGIC TESTS PASSED (" + checks + " checks)");
    }

    // ---------------------------------------------------------------- spawn layout
    static void layout() {
        for (int n : new int[] { 1, 10, 20, 30, 40, 50, 137, 200 }) {
            List<double[]> o = SpawnLayout.offsets(n, 1.6, false);
            double min = Double.MAX_VALUE, minCentre = Double.MAX_VALUE;
            for (int i = 0; i < o.size(); i++) {
                minCentre = Math.min(minCentre, Math.hypot(o.get(i)[0], o.get(i)[1]));
                for (int j = i + 1; j < o.size(); j++) min = Math.min(min, Math.hypot(o.get(i)[0] - o.get(j)[0], o.get(i)[1] - o.get(j)[1]));
            }
            ok(o.size() == n && (n == 1 || min >= 1.6 * 0.9) && minCentre >= 1.6 - 1e-9,
               "spawn layout for " + n + " bots: exact count, nobody on the player's spot, spacing >= " + String.format("%.2f", n == 1 ? 1.6 : min));
        }
        List<double[]> g = SpawnLayout.offsets(12, 1.6, true);
        ok(g.get(0)[0] == 0 && g.get(0)[1] == 0 && g.size() == 12, "go layout: first bot takes the exact goal, others ring around it");
        ok(SpawnLayout.offsets(0, 1.6, true).isEmpty(), "zero bots: nothing");
    }

    // ---------------------------------------------------------------- unique names
    static void names() {
        List<String> bases = new ArrayList<>();
        for (IdentityEntry e : DefaultIdentities.list()) bases.add(e.name);
        for (int total : new int[] { 10, 50, 120, 500 }) {
            Set<String> used = new HashSet<>();
            int forged = 0; boolean allValid = true;
            Random rnd = new Random(total);
            // same flow as BotManager.spawnUnique: free identity first, else forge
            for (int i = 0; i < total; i++) {
                String name = null;
                List<String> freeIds = new ArrayList<>();
                for (String b : bases) if (!used.contains(b.toLowerCase())) freeIds.add(b);
                if (!freeIds.isEmpty()) name = freeIds.get(rnd.nextInt(freeIds.size()));
                else { name = NameForge.make(bases, n -> !used.contains(n.toLowerCase()), rnd); forged++; }
                allValid &= name != null && name.matches("[A-Za-z0-9_]{3,16}");
                ok0(used.add(name.toLowerCase()), "duplicate name " + name);
            }
            ok(used.size() == total && allValid, total + " spawned bots: " + total + " unique, valid names (" + (total - forged) + " identities + " + forged + " forged)");
        }
        Set<String> taken = new HashSet<>();
        int made = 0; String n;
        while ((n = NameForge.make(bases, s -> !taken.contains(s.toLowerCase()), new Random(1))) != null) { taken.add(n.toLowerCase()); made++; }
        ok(made >= 2000, "name forge can make " + made + " distinct names before it runs out (then the caller falls back to Bot<n>)");
        ok(NameForge.make(bases, s -> false, new Random(1)) == null, "everything taken: returns null instead of a duplicate");
    }
    static void ok0(boolean c, String w) { if (!c) throw new AssertionError("FAILED: " + w); }

    // ---------------------------------------------------------------- follow
    static int flips;
    /** One bot following a player on a straight line. Speeds in blocks/tick (walk 0.215, sprint 0.28). Returns final gap. */
    static double followRun(double startGap, double desired, int[] playerPlan, double[] outMaxGap) {
        double player = startGap, bot = 0, maxGap = 0;
        boolean moving = false, sprinting = false; flips = 0;
        FollowPolicy.Move prev = FollowPolicy.Move.HOLD;
        for (int t = 0; t < playerPlan.length; t++) {
            player += playerPlan[t] * 0.215;
            double gap = player - bot;
            maxGap = Math.max(maxGap, gap);
            FollowPolicy.Move m = FollowPolicy.decide(gap, desired, moving, sprinting);
            moving = m != FollowPolicy.Move.HOLD; sprinting = m == FollowPolicy.Move.SPRINT;
            if (moving != (prev != FollowPolicy.Move.HOLD)) flips++;
            prev = m;
            bot += m == FollowPolicy.Move.SPRINT ? 0.28 : m == FollowPolicy.Move.WALK ? 0.215 : 0;
        }
        outMaxGap[0] = maxGap;
        return player - bot;
    }
    static void follow() {
        int[] plan = new int[1200];
        for (int t = 100; t < 700; t++) plan[t] = 1;            // player walks 500 ticks, then stops
        double[] mg = new double[1];
        double gap = followRun(3.5, 3.5, plan, mg);
        ok(gap >= 3.5 - 0.3 && gap <= 5.1, "player walks away then stops: bot ends " + String.format("%.2f", gap) + " blocks behind (wanted 3.5, never inside the player)");
        ok(flips <= 6, "walking/standing changes " + flips + " times only (no twitching)");
        int[] still = new int[1000];
        followRun(3.0, 3.0, still, mg);
        ok(flips == 0, "player standing still at the right distance: bot never moves");
        int[] far = new int[1500];
        gap = followRun(45, 3.5, far, mg);
        ok(gap <= 5.1, "player 45 blocks away: bot catches up (sprinting) and stops at " + String.format("%.2f", gap));
        int[] fast = new int[1500];
        for (int t = 0; t < 1500; t++) fast[t] = 1;              // player never stops, walking speed
        gap = followRun(3.5, 3.5, fast, mg);
        ok(gap < 6, "player walks non-stop: bot keeps the gap at " + String.format("%.2f", gap));
        ok(FollowPolicy.decide(3.0, 3.0, false, false) == FollowPolicy.Move.HOLD && FollowPolicy.decide(4.4, 3.0, false, false) == FollowPolicy.Move.HOLD
           && FollowPolicy.decide(4.6, 3.0, false, false) == FollowPolicy.Move.WALK && FollowPolicy.decide(3.5, 3.0, true, false) == FollowPolicy.Move.WALK
           && FollowPolicy.decide(2.9, 3.0, true, false) == FollowPolicy.Move.HOLD, "hysteresis: starts at desired+1.5, stops at desired");
        ok(FollowPolicy.decide(12.5, 3, false, false) == FollowPolicy.Move.SPRINT && FollowPolicy.decide(8, 3, false, false) == FollowPolicy.Move.WALK
           && FollowPolicy.decide(8, 3, true, true) == FollowPolicy.Move.SPRINT && FollowPolicy.decide(6.5, 3, true, true) == FollowPolicy.Move.WALK,
           "sprints only to catch up far away (>9), stops sprinting once within 4 of its spot");
    }

    // ---------------------------------------------------------------- go
    static void go() {
        GoTracker t = new GoTracker(100);
        GoTracker.State s = GoTracker.State.GOING;
        double d = 100; int ticks = 0;
        while (s == GoTracker.State.GOING && ticks < 3000) { d = Math.max(0, d - 0.215); s = t.update(d <= 1.5, false, d); ticks++; }
        ok(s == GoTracker.State.ARRIVED && ticks < 600, "walking 100 blocks: ARRIVED after " + ticks + " ticks");
        t = new GoTracker(50); s = GoTracker.State.GOING; ticks = 0;
        while (s == GoTracker.State.GOING) { s = t.update(false, false, 50); ticks++; }
        ok(s == GoTracker.State.GAVE_UP && ticks <= 401, "bot that never gets closer gives up after " + ticks + " ticks (20 s) instead of looping forever");
        t = new GoTracker(50); s = GoTracker.State.GOING; ticks = 0; d = 50;
        while (s == GoTracker.State.GOING) { d -= 0.01; s = t.update(false, true, d); ticks++; }
        ok(s == GoTracker.State.GAVE_UP && ticks <= 301, "no walking route for 15 s: gives up after " + ticks + " ticks");
        t = new GoTracker(30); s = GoTracker.State.GOING; ticks = 0; d = 30;
        for (int i = 0; i < 200; i++) s = t.update(false, true, d);       // 10 s of no route (budget starvation)...
        for (int i = 0; i < 50; i++) { d -= 0.2; s = t.update(false, false, d); }
        ok(s == GoTracker.State.GOING, "a short 'no route' spell (path budget shared by 50 bots) does not make it give up");
        t = new GoTracker(20); ticks = 0; s = GoTracker.State.GOING;
        double dd = 20;
        while (s == GoTracker.State.GOING) { dd = 20 + 0.5 * Math.sin(ticks / 5.0); s = t.update(false, false, dd); ticks++; }
        ok(s == GoTracker.State.GAVE_UP, "oscillating in place (stuck, repeating the same movement) ends");
    }

    // ---------------------------------------------------------------- look
    static void look() {
        int still = 0, subtle = 0, lively = 0, everHopped = 0, stillHops = 0, subtleHops = 0, livelyHops = 0;
        int maxHopsPerMin = 0, minGapSeen = Integer.MAX_VALUE;
        boolean stepsBalanced = true, bounded = true;
        int N = 400, T = 20 * 60 * 5;                          // 400 bots, 5 minutes
        int[] hopsThisTick = new int[T];
        for (int s = 1; s <= N; s++) {
            LookAnimator an = new LookAnimator(s);
            int lastHop = -10000, stepSum = 0, hops = 0;
            int[] perMin = new int[5];
            for (int t = 0; t < T; t++) {
                an.tick();
                bounded &= Math.abs(an.yawOff) <= 45 && Math.abs(an.pitchOff) <= 20;
                stepSum += an.step;
                if (an.hop) { hops++; hopsThisTick[t]++; perMin[t / 1200]++; if (t - lastHop < minGapSeen) minGapSeen = t - lastHop; lastHop = t; }
            }
            stepsBalanced &= Math.abs(stepSum) <= 6;           // every step goes out and back
            for (int m : perMin) maxHopsPerMin = Math.max(maxHopsPerMin, m);
            switch (an.role) {
                case STILL -> { still++; stillHops += hops; }
                case SUBTLE -> { subtle++; subtleHops += hops; }
                default -> { lively++; livelyHops += hops; }
            }
            if (hops > 0) everHopped++;
        }
        ok(stillHops == 0, "STILL bots (" + still + " of " + N + ") never jump: they just stand and breathe");
        ok(lively > 0 && subtle > 0 && still > 0 && Math.abs(still - 160) < 45 && Math.abs(lively - 80) < 35,
           "crowd mix is varied: " + still + " still / " + subtle + " subtle / " + lively + " lively");
        ok(minGapSeen >= LookAnimator.MIN_HOP_GAP, "no bot ever hops twice within " + LookAnimator.MIN_HOP_GAP / 20 + " s (shortest gap " + minGapSeen / 20.0 + " s)");
        ok(maxHopsPerMin <= 8, "busiest bot hops at most " + maxHopsPerMin + " times per minute - nobody jumps continuously");
        int peak = 0; for (int h : hopsThisTick) peak = Math.max(peak, h);
        ok(peak <= N * 0.06, "at no single tick do more than " + peak + " of " + N + " bots hop together (no synchronized crowd jump)");
        ok(everHopped < N * 0.5, "only " + everHopped + " of " + N + " bots jump at all in 5 minutes; most just stand");
        ok(stepsBalanced && bounded, "weight shifts go out and back; head offsets stay small and natural");
        LookAnimator an = new LookAnimator(5); float lo = 99, hi = -99;
        for (int t = 0; t < 2400; t++) { an.tick(); lo = Math.min(lo, an.yawOff); hi = Math.max(hi, an.yawOff); }
        ok(hi - lo > 2.0, "even a standing bot's head is never frozen (yaw range " + String.format("%.1f", hi - lo) + " deg)");
        Set<String> sig = new HashSet<>();
        for (int s = 1; s <= 50; s++) { LookAnimator b = new LookAnimator(s); StringBuilder sb = new StringBuilder(); for (int t = 0; t < 600; t++) { b.tick(); if (b.hop || b.step != 0) sb.append(t).append(','); if (t % 10 == 0) sb.append(Math.round(b.yawOff * 10)).append(';'); } sig.add(b.role + sb.toString()); }
        ok(sig.size() >= 40, "50 bots move on 50 different schedules (" + sig.size() + " distinct)");
    }
}
