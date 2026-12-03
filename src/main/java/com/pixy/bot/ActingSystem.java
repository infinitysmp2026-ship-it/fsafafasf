package com.pixy.bot;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Stage 6, feature 1: Minecraft glue for one bot's acting. An ADD-ON to the passive routine: it never touches the
 * idle routine's state. While it is in control, BotBrain simply does not call the idle routine that tick; when it
 * lets go, idle continues exactly where it was (same state, same goal, same timers).
 */
final class ActingSystem {
    private static final double LOOK_COS = 0.94;     // ~20 degrees: "the player is looking at me"

    private final PixyBotPlayer bot;
    private final BotNavigator nav;
    private final ActingController ctl;
    private float savedYaw, savedPitch;
    private Vec3 anchor = Vec3.ZERO;
    private boolean lastRealigned;

    ActingSystem(PixyBotPlayer bot, BotNavigator nav, long seed) {
        this.bot = bot;
        this.nav = nav;
        double r = PixyConfig.I.actingRange;
        this.ctl = new ActingController(r, r + 3.0, seed * 31 + 7);
    }

    /** @return true while acting owns the bot this tick (BotBrain then skips loot + idle, but does not reset them) */
    boolean tick(PixyConfig cfg) {
        if (!bot.isAlive()) { if (ctl.controlling()) abort(); return false; }

        // Nothing is scanned unless a real player is close, so 50 idle bots cost almost nothing.
        List<ActingGate.Candidate> cands = candidates(cfg.actingRange + 3.0);
        ActingController.Phase before = ctl.phase();
        if (before == ActingController.Phase.OFF && (cands.isEmpty() || bot.isUsingItem())) return false;

        long now = bot.botServer().getTickCount();
        if (before == ActingController.Phase.OFF) { savedYaw = bot.getYRot(); savedPitch = bot.getXRot(); }
        ActingController.Phase ph = ctl.update(now, cands, lastRealigned);

        if (ctl.consumeStarted()) anchor = bot.position();
        switch (ph) {
            case OFF -> {
                if (before != ActingController.Phase.OFF) bot.setShiftKeyDown(false);
                lastRealigned = false;
                return false;
            }
            case ACTING -> { lastRealigned = false; act(cands); return true; }
            case RELEASING -> {
                bot.setShiftKeyDown(false);
                nav.turnToward(savedYaw, savedPitch, ctl.script().turnRate);
                lastRealigned = Math.abs(Mth.wrapDegrees(savedYaw - bot.getYRot())) < 3f;
                return true;
            }
        }
        return false;
    }

    void abort() {
        if (ctl.controlling()) { ctl.abort(); bot.setShiftKeyDown(false); }
        lastRealigned = false;
    }

    // ------------------------------------------------------------------ acting
    private void act(List<ActingGate.Candidate> cands) {
        ServerPlayer p = find(ctl.target());
        if (p == null) return;
        ActingScript s = ctl.script();
        s.tick();

        // face the player (smooth), then lay the head offset of the current move on top
        Vec3 eye = bot.getEyePosition(), pe = p.getEyePosition();
        double dx = pe.x - eye.x, dy = pe.y - eye.y, dz = pe.z - eye.z;
        float yaw = BotNavigator.yawTo(dx, dz);
        float pitch = Mth.clamp((float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))), -60f, 60f);
        nav.turnToward(yaw, Mth.clamp(pitch + s.pitchOff, -75f, 75f), s.turnRate);
        bot.setYHeadRot(bot.getYRot() + s.yawOff);

        bot.setShiftKeyDown(s.crouch);
        if (s.swing && !bot.isUsingItem()) bot.swing(InteractionHand.MAIN_HAND);     // talking gesture, no attack
        if (s.hop && bot.onGround()) bot.jumpFromGround();
        if (s.step != 0 && bot.position().distanceToSqr(anchor) < 1.5 * 1.5) {
            double a = Math.toRadians(bot.getYRot());
            double lx = Math.cos(a) * s.step, lz = Math.sin(a) * s.step;
            if (nav.hasGroundAt(bot.getX() + lx * 0.9, bot.getZ() + lz * 0.9)) bot.xxa = s.step * 0.3f;   // never off an edge
        }
    }

    // ------------------------------------------------------------------ player scan
    private List<ActingGate.Candidate> candidates(double maxDist) {
        List<ActingGate.Candidate> out = new ArrayList<>(2);
        double m2 = maxDist * maxDist;
        for (ServerPlayer p : bot.botServer().getPlayerList().getPlayers()) {
            if (BotManager.isBot(p) || !p.isAlive() || p.isRemoved() || p.isSpectator() || p.level() != bot.level()) continue;
            double d2 = bot.distanceToSqr(p);
            if (d2 > m2) continue;
            double d = Math.sqrt(d2);
            out.add(new ActingGate.Candidate(p.getUUID(), d, d <= PixyConfig.I.actingRange && looksAtMe(p)));
        }
        return out;
    }

    private boolean looksAtMe(ServerPlayer p) {
        Vec3 to = bot.getBoundingBox().getCenter().subtract(p.getEyePosition());
        double len = to.length();
        if (len < 0.01) return true;
        if (p.getViewVector(1.0f).dot(to) / len < LOOK_COS) return false;       // cheap test first
        return p.hasLineOfSight(bot);                                            // then the ray test
    }

    private ServerPlayer find(java.util.UUID id) {
        if (id == null) return null;
        for (ServerPlayer p : bot.botServer().getPlayerList().getPlayers()) if (p.getUUID().equals(id)) return p;
        return null;
    }
}
