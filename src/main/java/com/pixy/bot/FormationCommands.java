package com.pixy.bot;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * /pixybot formation circle|square|triangle|cube [spacing]
 * /pixybot formation grid <rows> <cols> [spacing]
 * /pixybot formation stop
 */
final class FormationCommands {
    private FormationCommands() { }

    static ArgumentBuilder<CommandSourceStack, ?> formation() {
        return literal("formation")
            .then(shape("circle", FormationSystem.Type.CIRCLE))
            .then(shape("square", FormationSystem.Type.SQUARE))
            .then(shape("triangle", FormationSystem.Type.TRIANGLE))
            .then(shape("cube", FormationSystem.Type.CUBE))
            .then(literal("grid")
                .then(argument("rows", IntegerArgumentType.integer(1, 100))
                    .then(argument("cols", IntegerArgumentType.integer(1, 100))
                        .executes(c -> FormationSystem.apply(c.getSource(), FormationSystem.Type.GRID,
                            IntegerArgumentType.getInteger(c, "rows"), IntegerArgumentType.getInteger(c, "cols"), 0))
                        .then(argument("spacing", DoubleArgumentType.doubleArg(1.0, 10.0))
                            .executes(c -> FormationSystem.apply(c.getSource(), FormationSystem.Type.GRID,
                                IntegerArgumentType.getInteger(c, "rows"), IntegerArgumentType.getInteger(c, "cols"),
                                DoubleArgumentType.getDouble(c, "spacing")))))))
            .then(literal("stop").executes(c -> FormationSystem.stop(c.getSource())));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> shape(String name, FormationSystem.Type t) {
        return literal(name)
            .executes(c -> FormationSystem.apply(c.getSource(), t, 0, 0, 0))
            .then(argument("spacing", DoubleArgumentType.doubleArg(1.0, 10.0))
                .executes(c -> FormationSystem.apply(c.getSource(), t, 0, 0, DoubleArgumentType.getDouble(c, "spacing"))));
    }
}
