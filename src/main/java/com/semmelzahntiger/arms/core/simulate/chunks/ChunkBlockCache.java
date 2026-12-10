package com.semmelzahntiger.arms.core.simulate.chunks;

import com.semmelzahntiger.arms.helper.LRUCappedMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import util.WorkInProgress;

import java.util.HashMap;
import java.util.Map;

import static net.minecraft.world.level.levelgen.blockpredicates.BlockPredicateType.SOLID;

// Level 3 Cache for the Simulation System. Checks the individual blocks of a section
@WorkInProgress
public class ChunkBlockCache {
    private static final Map<ServerLevel, ChunkBlockHeightCache> cacheMap = new HashMap<>();

    private final LRUCappedMap<ChunkPos, short[]> cache = new LRUCappedMap<>(512);
    public void cacheFromLoadedChunk(ChunkPos pos) {

    }
    public static class CachedSection {
        private final long[] blockCache = new long[64];
        public final boolean isAir;

        public CachedSection(LevelChunkSection section) {
            if(section.hasOnlyAir()) {
                isAir = true;
            }

        }

        public void cachePosition(BlockPos pos) {
            int x = pos.getX() % 16;
            int y = pos.getY() % 16;
            int z = pos.getZ() % 16;
            int shift = x + y * 16 + z * 16 * 16;
            int idx = shift / 64;
            shift = shift % 64;
            blockCache[idx] |= (1L << shift);

            LevelChunkSection section = null;

        }
    }
}
