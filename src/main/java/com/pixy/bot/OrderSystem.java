package com.pixy.bot;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

import java.util.Random;
import java.util.UUID;

/**
 * Chat-command orders for ONE bot: LOOK at a player, GO to coordinates, FOLLOW a player. An add-on to the passive
 * routine: while an order is active BotBrain runs it instead of loot / acting / idle (those are left untouched and
 * continue when the order ends). A horn (hunt) cancels it. Orders are set and cleared on the server thread only.
 */
final class OrderSystem {
    enum Kind { LOOK, GO, FOLLOW }

    private final PixyBotPlayer bot;
    private final BotNavigator nav;
    private final LookAnimator anim;
    private final Random rnd;

    private Kind kind;
    private UUID target;
    private Vec3 goal;
    private GoTracker tracker;
    private double followDist;
    private int delay, losAge;
    private boolean los, moving, sprinting;

    OrderSystem(PixyBotPlayer bot, BotNavigator nav, long seed) {
        this.bot = bot;
        this.nav = nav;
        this.anim = new LookAnimator(seed);
        this.rnd = new Random(seed ^ 0xC0FFEEL);
    }

    boolean active() { return kind != null; }
    Kind kind() { return kind; }

    // ------------------------------------------------------------------ setting / clearing orders
    void look(UUID player) { begin(Kind.LOOK); target = player; delay = rnd.nextInt(20); }

    void follow(UUID player) {
        begin(Kind.FOLLOW); target = player; delay = rnd.nextInt(20);
        followDist = PixyConfig.I.followDistance + rnd.nextDouble() * 2.0;     // each bot keeps its own spacing
    }

    void go(Vec3 where) {
        begin(Kind.GO); goal = where;
        tracker = new GoTracker(Math.sqrt(bot.distanceToSqr(where)));
    }

    /** @param only null = whatever is active, else only if the active order is of this kind. @return true if cleared */
    boolean clear(Kind only) {
        if (kind == null || (only != null && kind != only)) return false;
        finish();
        return true;
    }

    /** Hunting / horn takes over: drop the order at once without re-homing. */
    void cancel() { kind = null; target = null; goal = null; moving = false; sprinting = false; }

    private void begin(Kind k) {
        nav.reset();
        bot.setShiftKeyDown(false);
        cancel();
        kind = k;
        anim.hop = false; anim.step = 0;
    }

    /** Order over: the idle routine continues, but around where the bot is NOW (not its old spawn point). */
    private void finish() {
        cancel();
        nav.reset();
        bot.setSprinting(false);
        bot.rehome();
    }

    // ------------------------------------------------------------------ per tick
    /** @return true while the order owns the bot this tick */
    boolean tick(PixyConfig cfg) {
        if (kind == null) return false;
        if (!bot.isAlive()) { cancel(); return false; }
        if (bot.isUsingItem()) return true;
        switch (kind) {
            case LOOK -> { return tickLook(); }
            case FOLLOW -> { return tickFollow(cfg); }
            case GO -> { return tickGo(cfg); }
        }
        return false;
    }

    private ServerPlayer resolve() {
        if (target == null) return null;
        ServerPlayer p = bot.botServer().getPlayerList().getPlayer(target);
        return p != null && p.isAlive() && !p.isRemoved() ? p : null;
    }

    private boolean tickLook() {
        ServerPlayer p = resolve();
        if (p == null || p.level() != bot.level()) { if (p == null) finish(); return p != null; }
        if (delay > 0) { delay--; return true; }                // staggered start: the crowd does not turn in unison
        faceHeadOnly(p);
        anim.tick();
        if (anim.hop && bot.onGround()) bot.jumpFromGround();
        if (anim.step != 0) sideStep(anim.step);
        return true;
    }

    private boolean tickFollow(PixyConfig cfg) {
        ServerPlayer p = resolve();
        if (p == null) { finish(); return false; }
        if (p.level() != bot.level()) return true;               // other dimension: just wait
        if (delay > 0) { delay--; return true; }
        double dist = bot.distanceTo(p);
        FollowPolicy.Move m = FollowPolicy.decide(dist, followDist, moving, sprinting);
        moving = m != FollowPolicy.Move.HOLD;
        sprinting = m == FollowPolicy.Move.SPRINT;
        if (moving) {
            if (--losAge <= 0) { losAge = 5; los = bot.hasLineOfSight(p); }
            nav.moveToEntity(p, sprinting, los);
            nav.turnToward(BotNavigator.yawTo(p.getX() - bot.getX(), p.getZ() - bot.getZ()), 0f, anim.turnRate * 1.5f);
        } else {
            faceHeadOnly(p);                                      // arrived: face them, subtle head life, no hopping
            anim.tick();
        }
        return true;
    }

    private boolean tickGo(PixyConfig cfg) {
        if (goal == null) { finish(); return false; }
        double dx = goal.x - bot.getX(), dz = goal.z - bot.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        nav.turnToward(BotNavigator.yawTo(dx, dz), 0f, anim.turnRate * 1.5f);
        BotNavigator.Status st = nav.moveToPoint(goal, cfg.goArriveRadius, dist > 30.0);
        GoTracker.State s = tracker.update(st == BotNavigator.Status.ARRIVED, st == BotNavigator.Status.STRANDED, dist);
        if (s == GoTracker.State.GOING) return true;
        if (s == GoTracker.State.GAVE_UP)
            PixyBotMod.LOGGER.info("{} could not reach ({}, {}, {}) and stopped {} blocks short",
                bot.getGameProfile().name(), Mth.floor(goal.x), Mth.floor(goal.y), Mth.floor(goal.z), Mth.floor(dist));
        finish();
        return false;
    }

    // ------------------------------------------------------------------ helpers
    /** Turn smoothly toward the player's eyes (body and head), then lay the animator's small head offset on top. */
    private void faceHeadOnly(ServerPlayer p) {
        Vec3 eye = bot.getEyePosition(), pe = p.getEyePosition();
        double dx = pe.x - eye.x, dy = pe.y - eye.y, dz = pe.z - eye.z;
        float yaw = BotNavigator.yawTo(dx, dz);
        float pitch = Mth.clamp((float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))), -60f, 60f);
        nav.turnToward(yaw, Mth.clamp(pitch + anim.pitchOff, -75f, 75f), anim.turnRate);
        bot.setYHeadRot(bot.getYRot() + anim.yawOff);
    }

    private void sideStep(int dir) {
        double a = Math.toRadians(bot.getYRot());
        double lx = Math.cos(a) * dir, lz = Math.sin(a) * dir;
        if (nav.hasGroundAt(bot.getX() + lx * 0.9, bot.getZ() + lz * 0.9)) bot.xxa = dir * 0.25f;   // never off an edge
    }
}
