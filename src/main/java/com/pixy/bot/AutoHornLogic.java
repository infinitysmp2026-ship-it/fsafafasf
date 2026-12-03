package com.pixy.bot;

/**
 * Stage 6, feature 2 (pure Java): should being hit make a bot blow the horn by itself?
 * It only DECIDES; the actual arming is done by the existing HunterMode.onHorn() / HornLogic.blow().
 */
public final class AutoHornLogic {
    public enum Verdict { TRIGGER, DISABLED, VICTIM_NOT_BOT, ATTACKER_NOT_REAL_PLAYER, NO_DAMAGE, NO_HORN, COOLDOWN, NOBODY_WAITING }

    /** Hits that land within this window (one swing hitting several bots, a sweep, multi-hit) count as one. */
    public static final int COOLDOWN_TICKS = 40;

    private long lastTrigger = Long.MIN_VALUE / 2;

    public Verdict decide(boolean enabled, boolean victimIsBot, boolean attackerIsRealPlayer, boolean damaged,
                          boolean victimHasHorn, int botsWaiting, long tick) {
        if (!enabled) return Verdict.DISABLED;
        if (!victimIsBot) return Verdict.VICTIM_NOT_BOT;
        if (!attackerIsRealPlayer) return Verdict.ATTACKER_NOT_REAL_PLAYER;   // bots / mobs / fall damage never trigger
        if (!damaged) return Verdict.NO_DAMAGE;
        if (!victimHasHorn) return Verdict.NO_HORN;
        if (tick - lastTrigger < COOLDOWN_TICKS) return Verdict.COOLDOWN;
        if (botsWaiting <= 0) return Verdict.NOBODY_WAITING;                   // already all hunting: no second horn
        lastTrigger = tick;
        return Verdict.TRIGGER;
    }
}
