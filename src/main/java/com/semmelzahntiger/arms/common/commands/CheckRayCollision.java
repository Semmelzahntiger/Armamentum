package com.semmelzahntiger.arms.common.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.semmelzahntiger.arms.core.simulate.chunks.ChunkDiskReader;
import com.semmelzahntiger.arms.core.simulate.chunks.SimulatedCollisionResult;
import com.semmelzahntiger.arms.core.simulate.chunks.SimulationCollisionSystem;
import com.semmelzahntiger.arms.helper.TraversalHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import util.LogUtil;
import util.ServerTaskScheduler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Checks every block between two positions for collision, chunk by chunk in flight order. Repeats every tick until all
 * chunks are read from disk, just like a waiting projectile would.
 */
public class CheckRayCollision implements Command {
    // Such a ray crosses fewer chunks than the caches can hold (512). Longer ones would evict their own chunks
    static final int MAX_LENGTH = 4096;
    private static final int MAX_WAIT_TICKS = 200;

    @Override
    public String getCommandName() {
        return "checkraycollision";
    }

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> buildCommand(LiteralArgumentBuilder<CommandSourceStack> builder) {
        return builder.requires(source -> source.hasPermission(2))
                .then(Commands.argument("from", Vec3Argument.vec3(false))
                        .then(Commands.argument("to", Vec3Argument.vec3(false))
                                .executes(ctx -> start(ctx.getSource(), Vec3Argument.getVec3(ctx, "from"), Vec3Argument.getVec3(ctx, "to")))));
    }

    private static int start(CommandSourceStack source, Vec3 from, Vec3 to) {
        if(from.distanceTo(to) > MAX_LENGTH) {
            source.sendFailure(Component.literal("The ray can't be longer than " + MAX_LENGTH + " blocks."));
            return 0;
        }
        Map<ChunkPos, List<BlockPos>> blocksByChunk = new LinkedHashMap<>();
        for (ChunkPos chunkPos : TraversalHelper.performChunkTraversal(from, to)) {
            blocksByChunk.put(chunkPos, new ArrayList<>());
        }
        int blockCount = 0;
        for (BlockPos blockPos : TraversalHelper.performRayVoxelTraversal(from, to)) {
            blocksByChunk.computeIfAbsent(new ChunkPos(blockPos), pos -> new ArrayList<>()).add(blockPos);
            blockCount++;
        }
        String summary = "Checking " + blockCount + " blocks in " + blocksByChunk.size() + " chunks...";
        source.sendSuccess(() -> Component.literal(summary), false);
        check(source, blocksByChunk, 0);
        return 1;
    }

    private static void check(CommandSourceStack source, Map<ChunkPos, List<BlockPos>> blocksByChunk, int waitedTicks) {
        ServerLevel level = source.getLevel();
        // The world might have been closed while waiting
        if(!level.getServer().isRunning()) {
            return;
        }
        List<ChunkPos> unknownChunks = new ArrayList<>();
        BlockPos hit = null;
        for (Map.Entry<ChunkPos, List<BlockPos>> entry : blocksByChunk.entrySet()) {
            SimulatedCollisionResult chunkResult = SimulatedCollisionResult.MISS;
            for (BlockPos blockPos : entry.getValue()) {
                chunkResult = SimulationCollisionSystem.simulateCollision(Vec3.atLowerCornerOf(blockPos), level);
                if(chunkResult == SimulatedCollisionResult.HIT) {
                    hit = blockPos;
                }
                if(chunkResult != SimulatedCollisionResult.MISS) {
                    break;
                }
            }
            if(chunkResult == SimulatedCollisionResult.HIT) {
                break;
            }
            // Keep going after an unknown chunk, so the chunks behind it are requested too
            if(chunkResult == SimulatedCollisionResult.UNKNOWN) {
                unknownChunks.add(entry.getKey());
            }
        }

        // A hit only counts once all chunks before it are known, there might be an earlier one
        if(!unknownChunks.isEmpty() && waitedTicks < MAX_WAIT_TICKS) {
            ServerTaskScheduler.scheduleDelayedSignal(1, level.getServer())
                    .thenRun(() -> check(source, blocksByChunk, waitedTicks + 1))
                    .exceptionally(error -> {
                        LogUtil.getLogger().error("Ray collision check failed", error);
                        return null;
                    });
            return;
        }
        sendResult(source, blocksByChunk, unknownChunks, hit, waitedTicks);
    }

    private static void sendResult(CommandSourceStack source, Map<ChunkPos, List<BlockPos>> blocksByChunk, List<ChunkPos> unknownChunks, BlockPos hit, int waitedTicks) {
        ServerLevel level = source.getLevel();
        String result;
        if(!unknownChunks.isEmpty()) {
            result = "UNKNOWN: Gave up on " + unknownChunks.size() + " chunks, the first one is " + unknownChunks.getFirst() + " (see log)";
        }
        else if(hit != null) {
            boolean estimated = ChunkDiskReader.getReader(level).testEstimate(Vec3.atLowerCornerOf(hit)) != SimulatedCollisionResult.UNKNOWN;
            result = "HIT at " + hit.toShortString() + " in chunk " + new ChunkPos(hit) + (estimated ? " (terrain estimate, never generated)" : "");
        }
        else {
            result = "MISS: No collision on the entire ray";
        }
        source.sendSuccess(() -> Component.literal(result + ", waited " + waitedTicks + " ticks"), false);

        long loadedChunks = blocksByChunk.keySet().stream()
                .filter(pos -> level.getChunkSource().getChunkNow(pos.x, pos.z) != null)
                .count();
        if(loadedChunks > 0) {
            source.sendSuccess(() -> Component.literal("Note: " + loadedChunks + " of the chunks are loaded. The caches don't follow block changes in loaded chunks, so the result might be invalid.")
                    .withStyle(ChatFormatting.YELLOW), false);
        }
    }
}
