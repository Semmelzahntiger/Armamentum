package com.semmelzahntiger.arms.core.simulate.chunks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.checkerframework.common.reflection.qual.UnknownMethod;

public class SimulationCollisionSystem {


    public static SimulatedCollisionResult simulateCollision(Vec3 position, ServerLevel level) {
        // Stage 1
        ChunkMaxHeightCache maxHeightCache = ChunkMaxHeightCache.getCache(level);
        SimulatedCollisionResult stage1Result = maxHeightCache.testForCollision(position);
        if(stage1Result == SimulatedCollisionResult.UNKNOWN) {
            //Enqueue Disk Read
            return SimulatedCollisionResult.UNKNOWN;
        }
        else if(stage1Result == SimulatedCollisionResult.MISS) {
            return SimulatedCollisionResult.MISS;
        }
        // Stage 2
        ChunkBlockHeightCache chunkBlockHeightCache = ChunkBlockHeightCache.getCache(level);
        SimulatedCollisionResult stage2Result = chunkBlockHeightCache.testForCollision(position);
        if(stage2Result == SimulatedCollisionResult.UNKNOWN) {
            // Enqueue Disk Read
            return SimulatedCollisionResult.UNKNOWN;
        }
        else if(stage2Result == SimulatedCollisionResult.MISS) {
            return SimulatedCollisionResult.MISS;
        }
        ChunkBlockCache chunkBlockCache = ChunkBlockCache.getCache(level);
        SimulatedCollisionResult stage3Result = chunkBlockCache.testForCollision(position);
        if(stage3Result == SimulatedCollisionResult.UNKNOWN) {
            // Enqueue Disk Read
            return SimulatedCollisionResult.UNKNOWN;
        }
        return stage3Result;
    }
}
