package com.semmelzahntiger.arms.core.simulate.chunks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import util.LogUtil;

public class SimulationCollisionSystem {

    public static SimulatedCollisionResult simulateCollision(BlockPos position, ServerLevel level) {
        ChunkPos chunkPos = new ChunkPos(position);
        LevelChunk loadedChunk = level.getChunkSource().getChunkNow(chunkPos.x, chunkPos.z);
        if(loadedChunk != null) {
            return SolidTable.isSolid(loadedChunk.getBlockState(position)) ? SimulatedCollisionResult.HIT : SimulatedCollisionResult.MISS;
        }
        ChunkCacheRefresher.getRefresher(level).refreshIfPending(chunkPos);
        ChunkDiskReader diskReader = ChunkDiskReader.getReader(level);
        if(diskReader.isInFlight(chunkPos)) {
            return SimulatedCollisionResult.UNKNOWN;
        }
        SimulatedCollisionResult result = queryCaches(position, level);
        if(result != SimulatedCollisionResult.UNKNOWN) {
            return result;
        }
        SimulatedCollisionResult estimate = diskReader.testEstimate(position);
        if(estimate == SimulatedCollisionResult.UNKNOWN) {
            diskReader.requestRead(chunkPos);
        }
        return estimate;
    }

    /**
     * Only checks the one block that contains this position.
     */
    public static SimulatedCollisionResult simulateCollision(Vec3 position, ServerLevel level) {
        return simulateCollision(BlockPos.containing(position), level);
    }

    private static SimulatedCollisionResult queryCaches(BlockPos position, ServerLevel level) {
        // Stage 1
        SimulatedCollisionResult stage1Result = ChunkMaxHeightCache.getCache(level).testForCollision(position);
        if(stage1Result != SimulatedCollisionResult.HIT) {
            return stage1Result;
        }
        // Stage 2
        SimulatedCollisionResult stage2Result = ChunkBlockHeightCache.getCache(level).testForCollision(position);
        if(stage2Result != SimulatedCollisionResult.HIT) {
            return stage2Result;
        }
        // Stage 3
        return ChunkBlockCache.getCache(level).testForCollision(position);
    }
}
