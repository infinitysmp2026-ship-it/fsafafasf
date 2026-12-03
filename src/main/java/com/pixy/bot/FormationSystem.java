package com.pixy.bot;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stage 8: formations. Computes the slots (FormationLayout), gives every bot one slot (FormationAssign) and sends the bot
 * there with the EXISTING go order (OrderSystem.go) - no movement code of its own. Runs on the server thread (command).
 */
final class FormationSystem {
    enum Type { CIRCLE, SQUARE, TRIANGLE, GRID, CUBE }

    /** Bots that were sent by the last formation (so "stop" / a new formation only touches those). */
    private static final Set<UUID> MEMBERS = ConcurrentHashMap.newKeySet();

    private FormationSystem() { }

    static int apply(CommandSourceStack src, Type type, int rows, int cols, double spacing) {
        ServerPlayer p = src.getPlayer();
        if (p == null) { src.sendFailure(Component.literal("Run this as a player.")); return 0; }
        PixyConfig cfg = PixyConfig.I;
        double s = spacing > 0 ? spacing : cfg.formationSpacing;

        release();                                              // changing formation: the old trips end first

        List<PixyBotPlayer> bots = new ArrayList<>();
        int hunting = 0, elsewhere = 0;
        for (PixyBotPlayer b : BotManager.all()) {
            if (!b.isAlive()) continue;
            if (b.isHunting()) { hunting++; continue; }          // a hunting bot ignores orders anyway
            if (b.level() != p.level()) { elsewhere++; continue; }
            bots.add(b);
        }
        if (bots.isEmpty()) {
            src.sendFailure(Component.literal("No bots available for a formation. Spawn some with /pixybot spawn <count>."));
            return 0;
        }

        int n = bots.size();
        FormationLayout.Shape shape = switch (type) {
            case CIRCLE -> FormationLayout.circle(n, s);
            case SQUARE -> FormationLayout.square(n, s);
            case TRIANGLE -> FormationLayout.triangle(n, s);
            case GRID -> FormationLayout.grid(n, rows, cols, s);
            case CUBE -> FormationLayout.cube(n, s);
        };
        List<double[]> slots = FormationLayout.place(shape, p.getX(), p.getZ(), p.getYRot(), cfg.formationGap);

        List<double[]> botXZ = new ArrayList<>(n);
        for (PixyBotPlayer b : bots) botXZ.add(new double[] { b.getX(), b.getZ() });
        int[] slotOf = FormationAssign.assign(botXZ, slots);

        int sent = 0, noGround = 0, left = 0;
        for (int i = 0; i < n; i++) {
            if (slotOf[i] < 0) { left++; continue; }
            PixyBotPlayer b = bots.get(i);
            double[] q = slots.get(slotOf[i]);
            int y = WorldSpots.standY(b.level(), Mth.floor(q[0]), Mth.floor(p.getY()), Mth.floor(q[1]));
            if (y == Integer.MIN_VALUE) noGround++;
            b.brain().orders().go(new Vec3(q[0], y == Integer.MIN_VALUE ? p.getY() : y, q[1]));   // the existing movement
            MEMBERS.add(b.getUUID());
            sent++;
        }
        final int fSent = sent, fLeft = left, fNg = noGround, fHunt = hunting, fElse = elsewhere;
        src.sendSuccess(() -> Component.literal(type.name().toLowerCase() + " formation (" + shape.info + ", spacing "
            + String.format(java.util.Locale.ROOT, "%.1f", s) + "): " + fSent + " bot(s) moving to their places"
            + (fLeft > 0 ? "; " + fLeft + " bot(s) have no slot (grid too small), they keep what they were doing" : "")
            + (fNg > 0 ? "; " + fNg + " slot(s) had no solid ground nearby" : "")
            + (fHunt > 0 ? "; " + fHunt + " hunting bot(s) skipped" : "")
            + (fElse > 0 ? "; " + fElse + " bot(s) in another dimension skipped" : "")
            + ". Stop with /pixybot formation stop"), true);
        return sent;
    }

    static int stop(CommandSourceStack src) {
        int n = release();
        src.sendSuccess(() -> Component.literal(n > 0 ? "Formation stopped for " + n + " bot(s)." : "No formation is active."), true);
        return n;
    }

    /** Ends the "go" trips of the formation's bots. A bot whose order was changed meanwhile (follow, look...) is left alone. */
    private static int release() {
        int n = 0;
        for (PixyBotPlayer b : BotManager.all())
            if (MEMBERS.contains(b.getUUID()) && b.brain().orders().clear(OrderSystem.Kind.GO)) n++;
        MEMBERS.clear();
        return n;
    }
}
