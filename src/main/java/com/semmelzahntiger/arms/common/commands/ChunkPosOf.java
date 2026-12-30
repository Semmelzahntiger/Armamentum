package com.semmelzahntiger.arms.common.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * Prints the chunk a position is in.
 */
public class ChunkPosOf implements Command {
    @Override
    public String getCommandName() {
        return "chunkposof";
    }

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> buildCommand(LiteralArgumentBuilder<CommandSourceStack> builder) {
        return builder.requires(source -> source.hasPermission(2))
                .then(Commands.argument("position", Vec3Argument.vec3(false))
                        .executes(ctx -> print(ctx.getSource(), Vec3Argument.getVec3(ctx, "position"))));
    }

    private static int print(CommandSourceStack source, Vec3 position) {
        BlockPos blockPos = BlockPos.containing(position);
        ChunkPos chunkPos = new ChunkPos(blockPos);
        source.sendSuccess(() -> Component.literal("Block " + blockPos.toShortString() + " is in chunk " + chunkPos
                + " (x " + chunkPos.getMinBlockX() + " to " + chunkPos.getMaxBlockX()
                + ", z " + chunkPos.getMinBlockZ() + " to " + chunkPos.getMaxBlockZ() + ")"), false);
        return 1;
    }
}
