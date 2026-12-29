package com.semmelzahntiger.arms.common.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.semmelzahntiger.arms.helper.TraversalHelper;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Prints the chunks between two positions in flight order. Doesn't check for collision.
 */
public class PrintChunkTraversal implements Command {
    @Override
    public String getCommandName() {
        return "printchunktraversal";
    }

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> buildCommand(LiteralArgumentBuilder<CommandSourceStack> builder) {
        return builder.requires(source -> source.hasPermission(2))
                .then(Commands.argument("from", Vec3Argument.vec3(false))
                        .then(Commands.argument("to", Vec3Argument.vec3(false))
                                .executes(ctx -> print(ctx.getSource(), Vec3Argument.getVec3(ctx, "from"), Vec3Argument.getVec3(ctx, "to")))));
    }

    private static int print(CommandSourceStack source, Vec3 from, Vec3 to) {
        if(from.distanceTo(to) > CheckRayCollision.MAX_LENGTH) {
            source.sendFailure(Component.literal("The ray can't be longer than " + CheckRayCollision.MAX_LENGTH + " blocks."));
            return 0;
        }
        Set<ChunkPos> chunks = TraversalHelper.performChunkTraversal(from, to);
        String list = chunks.stream().map(ChunkPos::toString).collect(Collectors.joining(" -> "));
        source.sendSuccess(() -> Component.literal(chunks.size() + " chunks: " + list), false);
        return chunks.size();
    }
}
