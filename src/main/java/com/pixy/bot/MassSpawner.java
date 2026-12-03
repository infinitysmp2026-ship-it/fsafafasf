package com.pixy.bot;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * /pixybot spawn <count>: spawns a crowd in small batches (cfg.spawnPerTick bots per server tick) so a 50-bot spawn
 * never freezes the server. Bots are spread on rings around the player, each gets its own unique name, and ONE summary
 * line reports how many were really created. Runs on the server thread (tick event).
 */
final class MassSpawner {
    private static final class Batch {
        CommandSourceStack src; ServerLevel level; Vec3 center; BotManager.Rot rot;
        List<double[]> offsets; int total, issued, ok, failed, idleTicks;
        boolean reported;
    }

    private static final ArrayDeque<Batch> QUEUE = new ArrayDeque<>();

    private MassSpawner() { }

    static int start(CommandSourceStack src, int count) {
        var p = src.getPlayer();
        if (p == null) { src.sendFailure(Component.literal("Run this as a player.")); return 0; }
        int max = PixyConfig.I.maxBotsPerSpawn;
        if (count < 1 || count > max) {
            src.sendFailure(Component.literal("Spawn amount must be 1-" + max + " (raise maxBotsPerSpawn in config/pixybot.json)."));
            return 0;
        }
        Batch b = new Batch();
        b.src = src; b.level = (ServerLevel) p.level(); b.center = p.position(); b.total = count;
        b.rot = new BotManager.Rot(p.getYRot(), p.getYHeadRot(), p.yBodyRot, p.getXRot());
        b.offsets = SpawnLayout.offsets(count, PixyConfig.I.spawnSpacing, false);
        QUEUE.add(b);
        src.sendSuccess(() -> Component.literal("Spawning " + count + " bots in batches of "
            + PixyConfig.I.spawnPerTick + " per tick..."), false);
        return count;
    }

    static void clear() { QUEUE.clear(); }

    /** Called every server tick. */
    static void tick(MinecraftServer server) {
        if (QUEUE.isEmpty()) return;
        int quota = PixyConfig.I.spawnPerTick;
        for (Batch b : new ArrayList<>(QUEUE)) {
            while (quota > 0 && b.issued < b.total) {
                quota--;
                issue(server, b, b.issued++);
            }
            if (b.issued >= b.total) {
                b.idleTicks++;
                boolean all = b.ok + b.failed >= b.total;
                if (all || b.idleTicks > 400) { report(b); QUEUE.remove(b); }   // 20 s: do not wait forever for a lost bot
            }
        }
    }

    private static void issue(MinecraftServer server, Batch b, int i) {
        double[] o = b.offsets.get(i);
        double x = b.center.x + o[0], z = b.center.z + o[1];
        int y = WorldSpots.standY(b.level, Mth.floor(x), Mth.floor(b.center.y), Mth.floor(z));
        Vec3 pos = y == Integer.MIN_VALUE ? b.center : new Vec3(x, y, z);     // wall / void: fall back to the player's spot
        BotManager.spawnUnique(server, b.level, pos, b.rot, msg -> {
            if (msg.getString().startsWith("Spawned bot")) b.ok++; else b.failed++;
        });
    }

    private static void report(Batch b) {
        if (b.reported) return;
        b.reported = true;
        int lost = b.total - b.ok - b.failed;
        b.src.sendSuccess(() -> Component.literal("Spawned " + b.ok + "/" + b.total + " bots"
            + (b.failed > 0 ? ", " + b.failed + " failed" : "") + (lost > 0 ? ", " + lost + " did not finish" : "") + "."), true);
    }
}
