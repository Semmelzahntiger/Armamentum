package com.semmelzahntiger.arms.core.simulate.chunks;

import com.semmelzahntiger.arms.helper.Constants;
import it.unimi.dsi.fastutil.longs.Long2ShortOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import util.Temporary;
import util.WorkInProgress;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import static com.semmelzahntiger.arms.helper.Constants.UNINITIALIZED;

// Level 1 Cache of the Simulation System. Checks if the Shell is below the highest point in the Chunk
@WorkInProgress
public class ChunkMaxHeightCache {
    private static final Map<ServerLevel, ChunkMaxHeightCache> SERVER_CACHE = new HashMap<>();
    private final ServerLevel level;
    private final Long2ShortOpenHashMap sectionHeights = new Long2ShortOpenHashMap();
    
    public ChunkMaxHeightCache(ServerLevel level) {
        this.level = level;
        sectionHeights.defaultReturnValue(UNINITIALIZED);
    }
    public short getHighestSectionCoordinateOfChunk(int chunkX, int chunkZ) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
        // Is chunk in mem or not?
        if(chunk == null) {
            return sectionHeights.get(ChunkPos.asLong(chunkX, chunkZ));
        }
        int idx = chunk.getHighestFilledSectionIndex();
        int height = chunk.getSectionYFromSectionIndex(idx);
        return (short) (SectionPos.sectionToBlockCoord(height) + 16);
    }
    public void cacheFromLoadedChunk(LevelChunk chunk) {
        Heightmap heightmap = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE);
        int maxHeight = chunk.getMinBuildHeight();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                maxHeight = Math.max(maxHeight, heightmap.getFirstAvailable(x, z));
            }
        }
        sectionHeights.put(chunk.getPos().toLong(), (short) maxHeight);
    }
    /**
     * @param maxHeight Exclusive upper bound of the chunk (highest block + 1)
     */
    public void cacheMaxHeight(ChunkPos pos, int maxHeight) {
        sectionHeights.put(pos.toLong(), (short) maxHeight);
    }
    public static @NotNull ChunkMaxHeightCache getCache(ServerLevel level) {
        return SERVER_CACHE.computeIfAbsent(level, k -> new ChunkMaxHeightCache(level));
    }
    public static Collection<ChunkMaxHeightCache> getCaches() {
        return SERVER_CACHE.values();
    }
    public static void clearCache() {
        SERVER_CACHE.clear();
    }
    public SimulatedCollisionResult testForCollision(Vec3 position) {
        return testForCollision(BlockPos.containing(position));
    }
    public SimulatedCollisionResult testForCollision(BlockPos pos) {
        ChunkPos chunkPos = new ChunkPos(pos);
        short highestSectionHeight = getHighestSectionCoordinateOfChunk(chunkPos.x, chunkPos.z);
        SimulatedCollisionResult collisionResult;
        if(highestSectionHeight == Constants.UNINITIALIZED) {
            collisionResult = SimulatedCollisionResult.UNKNOWN;
        }
        else if(pos.getY() < highestSectionHeight) {
            collisionResult = SimulatedCollisionResult.HIT;
        }
        else {
            collisionResult = SimulatedCollisionResult.MISS;
        }
        return collisionResult;
    }
    public Long2ShortOpenHashMap getSectionHeights() {
        return sectionHeights;
    }
    @Temporary
    public String describe(ChunkPos pos) {
        short cached = sectionHeights.get(pos.toLong());
        String text = cached == UNINITIALIZED ? "not cached" : "max height " + cached;
        // Loaded chunks don't use the cached value, see getHighestSectionCoordinateOfChunk
        if(level.getChunkSource().getChunkNow(pos.x, pos.z) != null) {
            text += ", but the chunk is loaded, so the query used the live value " + getHighestSectionCoordinateOfChunk(pos.x, pos.z);
        }
        return text;
    }
}
