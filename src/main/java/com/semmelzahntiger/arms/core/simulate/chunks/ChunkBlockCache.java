package com.semmelzahntiger.arms.core.simulate.chunks;

import com.semmelzahntiger.arms.helper.LRUCappedMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import util.Temporary;
import util.WorkInProgress;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

// Level 3 Cache for the Simulation System. Checks the individual blocks of a section
@WorkInProgress
public class ChunkBlockCache {
    private static final Map<ServerLevel, ChunkBlockCache> cacheMap = new HashMap<>();

    private final LRUCappedMap<ChunkPos, CachedChunk> cache = new LRUCappedMap<>(512);

    public boolean cacheFromLoadedChunk(ServerLevel level, ChunkPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (chunk == null) return false;
        cacheFromLoadedChunk(chunk);
        return true;
    }
    public void cacheFromLoadedChunk(LevelChunk chunk) {
        cache.put(chunk.getPos(), CachedChunk.of(chunk));
    }

    public void cacheChunk(ChunkPos pos, CachedChunk chunk) {
        cache.put(pos, chunk);
    }

    @Nullable
    public CachedChunk get(ChunkPos pos) {
        return cache.get(pos);
    }

    public SimulatedCollisionResult testForCollision(Vec3 position) {
        int bx = Mth.floor(position.x), by = Mth.floor(position.y), bz = Mth.floor(position.z);
        CachedChunk chunk = cache.get(new ChunkPos(SectionPos.blockToSectionCoord(bx), SectionPos.blockToSectionCoord(bz)));
        if (chunk == null) return SimulatedCollisionResult.UNKNOWN;
        return chunk.isSolid(bx, by, bz) ? SimulatedCollisionResult.HIT : SimulatedCollisionResult.MISS;
    }

    /**
     * All sections of the chunk, and the block layer at the height of the position as seen from above: x to the right,
     * z downwards
     */
    @Temporary
    public String describe(BlockPos pos) {
        CachedChunk chunk = cache.get(new ChunkPos(pos));
        if (chunk == null) return "not cached";

        StringBuilder text = new StringBuilder("solid blocks per section (bottom to top):\n");
        for (int i = 0; i < chunk.sections.length; i++) {
            CachedSection section = chunk.sections[i];
            text.append("[Y ").append(chunk.minSectionY + i).append(": ")
                    .append(section.isEmpty() ? "EMPTY" : section.isFull() ? "FULL" : section.solidCount()).append("] ");
        }
        text.append("\nLayer y ").append(pos.getY()).append(" (# solid, - not solid, this block: X solid, O not solid):");
        for (int z = 0; z < 16; z++) {
            text.append('\n');
            for (int x = 0; x < 16; x++) {
                boolean solid = chunk.isSolid(x, pos.getY(), z);
                boolean isPosition = x == (pos.getX() & 15) && z == (pos.getZ() & 15);
                text.append(isPosition ? (solid ? 'X' : 'O') : (solid ? '#' : '-'));
            }
            text.append(" | z ").append((pos.getZ() & ~15) + z);
        }
        return text.toString();
    }

    public Collection<Map.Entry<ChunkPos, CachedChunk>> getCacheEntries() {
        return cache.entrySet();
    }
    public static ChunkBlockCache getCache(ServerLevel level) {
        return cacheMap.computeIfAbsent(level, l -> new ChunkBlockCache());
    }

    public static Collection<ChunkBlockCache> getCaches() {
        return cacheMap.values();
    }

    public static void clearCache() {
        cacheMap.clear();
    }
    public static final class CachedChunk {
        private final int minSectionY;
        private final CachedSection[] sections;

        private CachedChunk(int minSectionY, CachedSection[] sections) {
            this.minSectionY = minSectionY;
            this.sections = sections;
        }
        public static CachedChunk of(LevelChunk chunk) {
            LevelChunkSection[] live = chunk.getSections();
            CachedSection[] cached = new CachedSection[live.length];
            for (int i = 0; i < live.length; i++) {
                cached[i] = CachedSection.of(live[i]);
            }
            return new CachedChunk(chunk.getMinSection(), cached);
        }
        /**
         * @param sections One entry per section, bottom to top. The chunk takes ownership of the array.
         */
        public static CachedChunk of(int minSectionY, CachedSection[] sections) {
            return new CachedChunk(minSectionY, sections);
        }
        public boolean isSolid(int x, int y, int z) {
            int index = (y >> 4) - minSectionY;
            if (index < 0 || index >= sections.length) return false;
            return sections[index].isSolid(x & 15, y & 15, z & 15);
        }

        public boolean isSolid(BlockPos pos) {
            return isSolid(pos.getX(), pos.getY(), pos.getZ());
        }
        public void setSolid(int x, int y, int z, boolean solid) {
            int index = (y >> 4) - minSectionY;
            if (index < 0 || index >= sections.length) return;
            sections[index] = sections[index].withSolid(x & 15, y & 15, z & 15, solid);
        }

        public CachedSection getSection(int sectionY) {
            int index = sectionY - minSectionY;
            if (index < 0 || index >= sections.length) return CachedSection.EMPTY;
            return sections[index];
        }

        public int mixedSectionCount() {
            int n = 0;
            for (CachedSection s : sections) if (s.isMixed()) n++;
            return n;
        }
    }
    public static final class CachedSection {
        public static final CachedSection EMPTY = new CachedSection(null);
        public static final CachedSection FULL  = new CachedSection(null);

        private final long[] blockCache;

        private CachedSection(long[] blockCache) {
            this.blockCache = blockCache;
        }

        public static CachedSection of(LevelChunkSection section) {
            if (section.hasOnlyAir()) return EMPTY;
            if (!section.maybeHas(SolidTable::isSolid))        return EMPTY;
            if (!section.maybeHas(s -> !SolidTable.isSolid(s))) return FULL;

            // Not PalettedContainer.getAll: that visits each distinct state once, not each block
            long[] bits = new long[64];
            int solidCount = 0;
            BlockState last = null;
            boolean lastSolid = false;
            for (int i = 0; i < 4096; i++) {
                BlockState state = section.getBlockState(i & 15, i >> 8, (i >> 4) & 15);
                if (state != last) {
                    last = state;
                    lastSolid = SolidTable.isSolid(state);
                }
                if (lastSolid) {
                    bits[i >>> 6] |= 1L << (i & 63);
                    solidCount++;
                }
            }

            if (solidCount == 0)    return EMPTY;
            if (solidCount == 4096) return FULL;
            return new CachedSection(bits);
        }

        /**
         * Builds a section from its saved form. Touches no live data, safe on any thread.
         * @param paletteSolid Solidity of each palette entry
         * @param data Packed palette indices, null if the whole section is a single state
         * @throws RuntimeException if the data doesn't fit the palette
         */
        public static CachedSection of(boolean[] paletteSolid, @Nullable long[] data) {
            if (paletteSolid.length == 0) throw new IllegalArgumentException("Section has an empty palette");
            if (paletteSolid.length == 1) return paletteSolid[0] ? FULL : EMPTY;
            if (data == null) {
                throw new IllegalArgumentException("Section has " + paletteSolid.length + " palette entries but no data");
            }

            int bitsPerEntry = Math.max(4, Mth.ceillog2(paletteSolid.length));
            int[] paletteIndices = new int[4096];
            new SimpleBitStorage(bitsPerEntry, 4096, data).unpack(paletteIndices);

            long[] bits = new long[64];
            int solidCount = 0;
            for (int i = 0; i < 4096; i++) {
                if (paletteSolid[paletteIndices[i]]) {
                    bits[i >>> 6] |= 1L << (i & 63);
                    solidCount++;
                }
            }

            if (solidCount == 0)    return EMPTY;
            if (solidCount == 4096) return FULL;
            return new CachedSection(bits);
        }

        private static int index(int x, int y, int z) {
            return (y << 8) | (z << 4) | x;
        }

        public boolean isSolid(int x, int y, int z) {
            if (this == EMPTY) return false;
            if (this == FULL)  return true;
            int i = index(x, y, z);
            return ((blockCache[i >>> 6] >>> (i & 63)) & 1L) != 0;
        }

        public boolean isSolid(BlockPos pos) {
            return isSolid(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
        }
        public CachedSection withSolid(int x, int y, int z, boolean solid) {
            if (isSolid(x, y, z) == solid) return this;

            long[] bits;
            if (this == EMPTY)     bits = new long[64];
            else if (this == FULL) { bits = new long[64]; java.util.Arrays.fill(bits, -1L); }
            else                   bits = blockCache;

            int i = index(x, y, z);
            if (solid) bits[i >>> 6] |=  (1L << (i & 63));
            else       bits[i >>> 6] &= ~(1L << (i & 63));
            return bits == blockCache ? this : new CachedSection(bits);
        }

        public boolean isEmpty() { return this == EMPTY; }
        public boolean isFull()  { return this == FULL; }
        public boolean isMixed() { return blockCache != null; }

        @Temporary
        public int solidCount() {
            if (this == EMPTY) return 0;
            if (this == FULL)  return 4096;
            int count = 0;
            for (long bits : blockCache) count += Long.bitCount(bits);
            return count;
        }
    }
}
