package com.semmelzahntiger.arms.common.commands;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.semmelzahntiger.arms.core.simulate.chunks.ChunkLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * Loads the chunks around a position for some seconds.
 */
public class ChunkLoad implements Command {
    // There is no way to stop it early, so a typo shouldn't keep chunks loaded for days
    private static final int MAX_SECONDS = 60 * 60;

    @Override
    public String getCommandName() {
        return "chunkload";
    }

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> buildCommand(LiteralArgumentBuilder<CommandSourceStack> builder) {
        return builder.requires(source -> source.hasPermission(2))
                .then(Commands.argument("position", Vec3Argument.vec3(false))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, ChunkLoader.MAX_RADIUS))
                                .then(Commands.argument("seconds", IntegerArgumentType.integer(1, MAX_SECONDS))
                                        .executes(ctx -> load(ctx.getSource(),
                                                Vec3Argument.getVec3(ctx, "position"),
                                                IntegerArgumentType.getInteger(ctx, "radius"),
                                                IntegerArgumentType.getInteger(ctx, "seconds"))))));
    }

    private static int load(CommandSourceStack source, Vec3 position, int radius, int seconds) {
        ChunkLoader.load(source.getLevel(), position, radius, seconds * 20);

        ChunkPos chunkPos = new ChunkPos(BlockPos.containing(position));
        int width = radius * 2 + 1;
        source.sendSuccess(() -> Component.literal("Loading " + width + "x" + width + " chunks around chunk " + chunkPos
                + " for " + seconds + " seconds"), false);
        return 1;
    }
}
