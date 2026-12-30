package com.semmelzahntiger.arms.common.commands;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.semmelzahntiger.arms.core.simulate.chunks.ChunkBlockCache;
import com.semmelzahntiger.arms.core.simulate.chunks.ChunkBlockHeightCache;
import com.semmelzahntiger.arms.core.simulate.chunks.ChunkDiskReader;
import com.semmelzahntiger.arms.core.simulate.chunks.ChunkMaxHeightCache;
import com.semmelzahntiger.arms.core.simulate.chunks.SimulatedCollisionResult;
import com.semmelzahntiger.arms.core.simulate.chunks.SimulationCollisionSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import util.Temporary;

/**
 * Queries the collision caches once for a single position. The three booleans additionally print what L1, L2 and L3
 * hold for the chunk of that position after the query.
 */
public class CheckCollision implements Command {
    @Override
    public String getCommandName() {
        return "checkcollision";
    }

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> buildCommand(LiteralArgumentBuilder<CommandSourceStack> builder) {
        return builder.requires(source -> source.hasPermission(2))
                // false: use the position exactly as typed instead of moving whole numbers to the block center
                .then(Commands.argument("position", Vec3Argument.vec3(false))
                        .executes(ctx -> check(ctx.getSource(), Vec3Argument.getVec3(ctx, "position")))
                        .then(Commands.argument("printL1", BoolArgumentType.bool())
                                .then(Commands.argument("printL2", BoolArgumentType.bool())
                                        .then(Commands.argument("printL3", BoolArgumentType.bool())
                                                .executes(ctx -> {
                                                    Vec3 position = Vec3Argument.getVec3(ctx, "position");
                                                    int result = check(ctx.getSource(), position);
                                                    printCaches(ctx.getSource(), position,
                                                            BoolArgumentType.getBool(ctx, "printL1"),
                                                            BoolArgumentType.getBool(ctx, "printL2"),
                                                            BoolArgumentType.getBool(ctx, "printL3"));
                                                    return result;
                                                })))));
    }

    private static int check(CommandSourceStack source, Vec3 position) {
        ServerLevel level = source.getLevel();
        BlockPos blockPos = BlockPos.containing(position);
        ChunkPos chunkPos = new ChunkPos(blockPos);

        SimulatedCollisionResult result = SimulationCollisionSystem.simulateCollision(position, level);
        source.sendSuccess(() -> Component.literal(result + " at " + blockPos.toShortString() + " in chunk " + chunkPos), false);

        if(level.getChunkSource().getChunkNow(chunkPos.x, chunkPos.z) != null) {
            source.sendSuccess(() -> Component.literal("Note: This chunk is loaded. The caches don't follow block changes in loaded chunks, so the result might be invalid.")
                    .withStyle(ChatFormatting.YELLOW), false);
        }
        else if(result == SimulatedCollisionResult.UNKNOWN) {
            source.sendSuccess(() -> Component.literal("The chunk is being read from disk, run the command again. If it stays UNKNOWN, the read failed (see log).")
                    .withStyle(ChatFormatting.GRAY), false);
        }
        else if(ChunkDiskReader.getReader(level).testEstimate(position) != SimulatedCollisionResult.UNKNOWN) {
            source.sendSuccess(() -> Component.literal("This chunk was never generated, the result is a terrain estimate.")
                    .withStyle(ChatFormatting.GRAY), false);
        }
        return 1;
    }

    @Temporary
    private static void printCaches(CommandSourceStack source, Vec3 position, boolean printL1, boolean printL2, boolean printL3) {
        ServerLevel level = source.getLevel();
        BlockPos blockPos = BlockPos.containing(position);
        if(printL1) {
            String l1 = ChunkMaxHeightCache.getCache(level).describe(new ChunkPos(blockPos));
            source.sendSuccess(() -> Component.literal("L1: " + l1), false);
        }
        if(printL2) {
            String l2 = ChunkBlockHeightCache.getCache(level).describe(blockPos);
            source.sendSuccess(() -> Component.literal("L2: " + l2), false);
            // Never generated chunks aren't in L1-L3, their estimated heights are stored separately
            if(ChunkDiskReader.getReader(level).testEstimate(position) != SimulatedCollisionResult.UNKNOWN) {
                String estimate = ChunkDiskReader.getReader(level).describeEstimate(blockPos);
                source.sendSuccess(() -> Component.literal("Estimate: " + estimate), false);
            }
        }
        if(printL3) {
            String l3 = ChunkBlockCache.getCache(level).describe(blockPos);
            source.sendSuccess(() -> Component.literal("L3: " + l3), false);
        }
    }
}
