package com.pixy.bot;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Stage 7 commands (all under /pixybot):
 *   look   @all|<bot> <player>      look stop [@all|<bot>]
 *   go     @all|<bot> <x y z>       go stop   [@all|<bot>]
 *   follow @all|<bot> <player>      follow stop [@all|<bot>]
 *   stop   [@all|<bot>]             cancels any order       orders   (summary)
 * "@all" is a literal branch (Brigadier's word() cannot contain '@'); a bot is addressed by name.
 */
final class OrderCommands {
    private OrderCommands() { }

    private static final SuggestionProvider<CommandSourceStack> BOTS = (c, b) ->
        SharedSuggestionProvider.suggest(BotManager.all().stream().map(x -> x.getGameProfile().name()), b);
    private static final SuggestionProvider<CommandSourceStack> PLAYERS = (c, b) ->
        SharedSuggestionProvider.suggest(c.getSource().getServer().getPlayerList().getPlayers().stream()
            .map(p -> p.getGameProfile().name()), b);

    // ================================================================== command trees
    static ArgumentBuilder<CommandSourceStack, ?> look() {
        return literal("look")
            .then(stopBranch(OrderSystem.Kind.LOOK))
            .then(literal("@all").then(argument("player", StringArgumentType.word()).suggests(PLAYERS)
                .executes(c -> look(c.getSource(), null, StringArgumentType.getString(c, "player")))))
            .then(argument("bot", StringArgumentType.word()).suggests(BOTS)
                .then(argument("player", StringArgumentType.word()).suggests(PLAYERS)
                    .executes(c -> look(c.getSource(), StringArgumentType.getString(c, "bot"),
                        StringArgumentType.getString(c, "player")))));
    }

    static ArgumentBuilder<CommandSourceStack, ?> follow() {
        return literal("follow")
            .then(stopBranch(OrderSystem.Kind.FOLLOW))
            .then(literal("@all").then(argument("player", StringArgumentType.word()).suggests(PLAYERS)
                .executes(c -> follow(c.getSource(), null, StringArgumentType.getString(c, "player")))))
            .then(argument("bot", StringArgumentType.word()).suggests(BOTS)
                .then(argument("player", StringArgumentType.word()).suggests(PLAYERS)
                    .executes(c -> follow(c.getSource(), StringArgumentType.getString(c, "bot"),
                        StringArgumentType.getString(c, "player")))));
    }

    static ArgumentBuilder<CommandSourceStack, ?> go() {
        return literal("go")
            .then(stopBranch(OrderSystem.Kind.GO))
            .then(literal("@all").then(argument("pos", Vec3Argument.vec3())
                .executes(c -> go(c.getSource(), null, Vec3Argument.getVec3(c, "pos")))))
            .then(argument("bot", StringArgumentType.word()).suggests(BOTS)
                .then(argument("pos", Vec3Argument.vec3())
                    .executes(c -> go(c.getSource(), StringArgumentType.getString(c, "bot"),
                        Vec3Argument.getVec3(c, "pos")))));
    }

    /** /pixybot stop [@all|bot]  - cancels whatever order the bots have (look, go or follow). */
    static ArgumentBuilder<CommandSourceStack, ?> stop() {
        return stopBranchNamed("stop", null);
    }

    static ArgumentBuilder<CommandSourceStack, ?> orders() {
        return literal("orders").executes(c -> {
            int look = 0, go = 0, follow = 0, free = 0;
            for (PixyBotPlayer b : BotManager.all()) {
                OrderSystem.Kind k = b.brain().orders().kind();
                if (k == null) free++; else if (k == OrderSystem.Kind.LOOK) look++; else if (k == OrderSystem.Kind.GO) go++; else follow++;
            }
            final int l = look, g = go, f = follow, fr = free;
            c.getSource().sendSuccess(() -> Component.literal("Orders: " + l + " looking, " + g + " going, " + f
                + " following, " + fr + " without an order."), false);
            return l + g + f;
        });
    }

    private static ArgumentBuilder<CommandSourceStack, ?> stopBranch(OrderSystem.Kind kind) { return stopBranchNamed("stop", kind); }

    private static ArgumentBuilder<CommandSourceStack, ?> stopBranchNamed(String name, OrderSystem.Kind kind) {
        return literal(name)
            .executes(c -> stop(c.getSource(), null, kind))
            .then(literal("@all").executes(c -> stop(c.getSource(), null, kind)))
            .then(argument("bot", StringArgumentType.word()).suggests(BOTS)
                .executes(c -> stop(c.getSource(), StringArgumentType.getString(c, "bot"), kind)));
    }

    // ================================================================== execution
    /** @return the addressed bots, or null after telling the user why none were found */
    private static List<PixyBotPlayer> select(CommandSourceStack src, String bot) {
        List<PixyBotPlayer> out = new ArrayList<>();
        for (PixyBotPlayer b : BotManager.all()) {
            if (!b.isAlive()) continue;
            if (bot == null || b.getGameProfile().name().equalsIgnoreCase(bot)) out.add(b);
        }
        if (out.isEmpty()) {
            src.sendFailure(Component.literal(bot == null ? "There are no bots. Spawn some with /pixybot spawn <count>."
                : "No bot named " + bot + ". Use @all or a name from /pixybot list."));
            return null;
        }
        return out;
    }

    private static ServerPlayer player(CommandSourceStack src, String name) {
        ServerPlayer p = src.getServer().getPlayerList().getPlayerByName(name);
        if (p == null) src.sendFailure(Component.literal("Player " + name + " is not online."));
        return p;
    }

    private static String who(String bot) { return bot == null ? "all bots" : bot; }

    private static int look(CommandSourceStack src, String bot, String playerName) {
        List<PixyBotPlayer> bots = select(src, bot);
        ServerPlayer p = bots == null ? null : player(src, playerName);
        if (p == null) return 0;
        int n = 0;
        for (PixyBotPlayer b : bots) if (b != p) { b.brain().orders().look(p.getUUID()); n++; }
        final int cnt = n;
        src.sendSuccess(() -> Component.literal(cnt + " bot(s) now look at " + p.getGameProfile().name()
            + ". Stop with /pixybot look stop @all"), true);
        return cnt;
    }

    private static int follow(CommandSourceStack src, String bot, String playerName) {
        List<PixyBotPlayer> bots = select(src, bot);
        ServerPlayer p = bots == null ? null : player(src, playerName);
        if (p == null) return 0;
        int n = 0;
        for (PixyBotPlayer b : bots) if (b != p) { b.brain().orders().follow(p.getUUID()); n++; }
        final int cnt = n;
        src.sendSuccess(() -> Component.literal(cnt + " bot(s) now follow " + p.getGameProfile().name()
            + ". Stop with /pixybot follow stop @all"), true);
        return cnt;
    }

    private static int go(CommandSourceStack src, String bot, Vec3 goal) {
        List<PixyBotPlayer> bots = select(src, bot);
        if (bots == null) return 0;
        bots.sort(Comparator.comparingDouble(b -> b.distanceToSqr(goal)));       // nearest bots take the inner spots
        List<double[]> spots = SpawnLayout.offsets(bots.size(), PixyConfig.I.spawnSpacing, true);
        int noGround = 0;
        for (int i = 0; i < bots.size(); i++) {
            PixyBotPlayer b = bots.get(i);
            double gx = goal.x + spots.get(i)[0], gz = goal.z + spots.get(i)[1];
            int y = WorldSpots.standY(b.level(), Mth.floor(gx), Mth.floor(goal.y), Mth.floor(gz));
            if (y == Integer.MIN_VALUE) noGround++;
            b.brain().orders().go(new Vec3(gx, y == Integer.MIN_VALUE ? goal.y : y, gz));
        }
        final int cnt = bots.size(), ng = noGround;
        src.sendSuccess(() -> Component.literal(cnt + " bot(s) walking to " + Mth.floor(goal.x) + " " + Mth.floor(goal.y)
            + " " + Mth.floor(goal.z) + (ng > 0 ? " (" + ng + " spot(s) had no solid ground nearby or are in unloaded chunks)" : "")), true);
        return cnt;
    }

    private static int stop(CommandSourceStack src, String bot, OrderSystem.Kind kind) {
        List<PixyBotPlayer> bots = select(src, bot);
        if (bots == null) return 0;
        int n = 0;
        for (PixyBotPlayer b : bots) if (b.brain().orders().clear(kind)) n++;
        final int cnt = n;
        src.sendSuccess(() -> Component.literal("Stopped " + (kind == null ? "orders" : kind.name().toLowerCase())
            + " for " + cnt + " bot(s) (" + who(bot) + ")."), true);
        return cnt;
    }
}
