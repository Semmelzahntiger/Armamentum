package com.semmelzahntiger.arms.core.simulate.chunks;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import util.LogUtil;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Copies the blocks of a chunk into the caches as soon as it stops being loaded. Until then the real blocks are used,
 * afterwards nobody can change them anymore. Main thread only.
 */
public class ChunkCacheRefresher {
    // One refresh takes up to 0.5 ms, and hundreds of chunks can stop being loaded at once when a player teleports
    private static final int MAX_REFRESHES_PER_TICK = 8;

    private static final Map<ServerLevel, ChunkCacheRefresher> refresherMap = new HashMap<>();

    private final ServerLevel level;
    private final Map<ChunkPos, LevelChunk> pending = new LinkedHashMap<>();

    private ChunkCacheRefresher(ServerLevel level) {
        this.level = level;
    }

    public void refreshLater(LevelChunk chunk) {
        pending.put(chunk.getPos(), chunk);
    }

    /**
     * Has to be called before the caches of a chunk are used, in case its refresh is still waiting
     */
    public void refreshIfPending(ChunkPos pos) {
        LevelChunk chunk = pending.get(pos);
        if(chunk != null) {
            refresh(chunk);
        }
    }

    public void refresh(LevelChunk chunk) {
        LogUtil.getLogger().info("Refreshing chunk {}", chunk.getPos());
        pending.remove(chunk.getPos());
        ChunkMaxHeightCache.getCache(level).cacheFromLoadedChunk(chunk);
        ChunkBlockHeightCache.getCache(level).cacheFromLoadedChunk(chunk);
        ChunkBlockCache.getCache(level).cacheFromLoadedChunk(chunk);
        ChunkDiskReader.getReader(level).onChunkChanged(chunk.getPos());
    }

    public void tick() {
        for (int i = 0; i < MAX_REFRESHES_PER_TICK; i++) {
            LevelChunk chunk = pollUnloaded();
            if(chunk == null) {
                return;
            }
            refresh(chunk);
        }
    }

    // Skips chunks that are loaded again
    private LevelChunk pollUnloaded() {
        Iterator<LevelChunk> iterator = pending.values().iterator();
        while(iterator.hasNext()) {
            LevelChunk chunk = iterator.next();
            iterator.remove();
            if(level.getChunkSource().getChunkNow(chunk.getPos().x, chunk.getPos().z) == null) {
                return chunk;
            }
        }
        return null;
    }

    public static ChunkCacheRefresher getRefresher(ServerLevel level) {
        return refresherMap.computeIfAbsent(level, ChunkCacheRefresher::new);
    }

    public static void clearRefreshers() {
        refresherMap.clear();
    }
}
