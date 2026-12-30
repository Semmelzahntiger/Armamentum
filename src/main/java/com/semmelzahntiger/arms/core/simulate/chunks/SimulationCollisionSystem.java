package com.semmelzahntiger.arms.core.simulate.chunks;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import util.LogUtil;

public class SimulationCollisionSystem {

    /**
     * Main thread only. Returns UNKNOWN while the chunk is being read from disk, just call it again next tick.
     * If the chunk was never generated, the result is an estimate that knows the terrain, but no trees or structures.
     */
    public static SimulatedCollisionResult simulateCollision(Vec3 position, ServerLevel level) {
        ChunkPos chunkPos = new ChunkPos(Mth.floor(position.x) >> 4, Mth.floor(position.z) >> 4);
        ChunkDiskReader diskReader = ChunkDiskReader.getReader(level);
        if(diskReader.isInFlight(chunkPos)) {
            return SimulatedCollisionResult.UNKNOWN;
        }
        SimulatedCollisionResult result = queryCaches(position, level);
        if(result != SimulatedCollisionResult.UNKNOWN) {
            return result;
        }
        LevelChunk loadedChunk = level.getChunkSource().getChunkNow(chunkPos.x, chunkPos.z);
        if(loadedChunk != null) {
            ChunkMaxHeightCache.getCache(level).cacheFromLoadedChunk(loadedChunk);
            ChunkBlockHeightCache.getCache(level).cacheFromLoadedChunk(loadedChunk);
            ChunkBlockCache.getCache(level).cacheFromLoadedChunk(loadedChunk);
            return queryCaches(position, level);
        }
        SimulatedCollisionResult estimate = diskReader.testEstimate(position);
        if(estimate == SimulatedCollisionResult.UNKNOWN) {
            diskReader.requestRead(chunkPos);
        }
        return estimate;
    }

    private static SimulatedCollisionResult queryCaches(Vec3 position, ServerLevel level) {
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
