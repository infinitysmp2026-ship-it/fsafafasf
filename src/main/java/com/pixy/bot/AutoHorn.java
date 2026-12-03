package com.pixy.bot;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;

/**
 * Stage 6, feature 2: a bot that holds a goat horn and is hurt by a REAL player blows it by itself.
 * Only observes damage (never cancels it). Arming, targeting and fighting are the existing Stage 5 systems:
 * HunterMode.onHorn() -> HornLogic.blow() -> PixyBotPlayer.activate() -> BotBrain hunt().
 */
public final class AutoHorn {
    private static final long PRIORITY_TICKS = 20L * 60;   // the attacker stays the preferred target for 60 s
    private static final AutoHornLogic LOGIC = new AutoHornLogic();
    private static boolean warned;

    private AutoHorn() { }

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            try { onDamage(entity, source, amount); }
            catch (RuntimeException e) {
                if (!warned) { warned = true; PixyBotMod.LOGGER.error("AutoHorn error (reported once)", e); }
            }
            return true;                                   // never veto: this listener only watches
        });
    }

    private static void onDamage(LivingEntity entity, DamageSource source, float amount) {
        if (!(entity instanceof PixyBotPlayer victim)) return;
        Entity atk = source.getEntity();                    // for arrows/tridents this is the shooter
        ServerPlayer attacker = atk instanceof ServerPlayer sp && !BotManager.isBot(sp) ? sp : null;
        PixyConfig cfg = PixyConfig.I;
        long tick = victim.botServer().getTickCount();

        int waiting = 0;
        for (PixyBotPlayer b : BotManager.all()) if (b.isAlive() && !b.isHunting()) waiting++;

        AutoHornLogic.Verdict v = LOGIC.decide(
            cfg.autoHornOnAttack && cfg.hornActivation && cfg.hunterEnabled,   // same master switches as a real horn
            true, attacker != null, amount > 0f,
            BotEquipment.count(victim, Items.GOAT_HORN) > 0, waiting, tick);
        if (v != AutoHornLogic.Verdict.TRIGGER) return;

        for (PixyBotPlayer b : BotManager.all()) b.brain().setPriorityTarget(attacker, tick + PRIORITY_TICKS);
        int armed = HunterMode.onHorn();                    // the existing horn: arms every waiting bot that exists now
        PixyBotMod.LOGGER.info("{} blew the horn after being attacked by {}: {} bot(s) armed",
            victim.getGameProfile().name(), attacker.getGameProfile().name(), armed);
    }
}
