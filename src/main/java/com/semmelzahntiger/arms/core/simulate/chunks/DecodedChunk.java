package com.semmelzahntiger.arms.core.simulate.chunks;

import com.semmelzahntiger.arms.core.simulate.chunks.ChunkBlockCache.CachedSection;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

import java.util.Arrays;
import java.util.Optional;

/**
 * Result of a chunk disk read, holding the data for all three caches. Never modified after creation, so it can be
 * handed from the background thread to the main thread. READY has everything set, an estimated NOT_GENERATED only the
 * columns and maxY, everything else nothing.
 *
 * @param epoch       Epoch of the chunk when the read was requested
 * @param columns     256 exclusive column bounds, index x + z * 16
 * @param maxY        Exclusive upper bound of the whole chunk
 * @param sections    One entry per section, bottom to top
 * @param minSectionY Section Y of sections[0]
 */
public record DecodedChunk(ChunkPos pos, int epoch, Outcome outcome, short[] columns, int maxY,
                           CachedSection[] sections, int minSectionY) {
    public enum Outcome {
        READY,
        /** Not on disk or not fully generated yet */
        NOT_GENERATED,
        /** On disk but unusable: other data version, corrupt data or a failed read */
        FAILED,
    }

    public static DecodedChunk withoutData(ChunkPos pos, int epoch, Outcome outcome) {
        return new DecodedChunk(pos, epoch, outcome, null, 0, null, 0);
    }

    /**
     * Decodes saved chunk NBT. Doesn't touch the level, safe on any thread.
     * @throws RuntimeException if the data is corrupt
     */
    public static DecodedChunk decode(ChunkPos pos, int epoch, Optional<CompoundTag> chunkOptional, int minBuildHeight, int height) {
        if (chunkOptional.isEmpty()) return withoutData(pos, epoch, Outcome.NOT_GENERATED);

        CompoundTag chunkTag = chunkOptional.get();
        if (chunkTag.getInt("DataVersion") != ChunkBlockHeightCache.DATA_VER) return withoutData(pos, epoch, Outcome.FAILED);
        if (!"minecraft:full".equals(chunkTag.getString("Status"))) return withoutData(pos, epoch, Outcome.NOT_GENERATED);

        short[] columns = decodeColumns(chunkTag, minBuildHeight, height);
        int minSectionY = SectionPos.blockToSectionCoord(minBuildHeight);
        CachedSection[] sections = decodeSections(chunkTag, minSectionY, height >> 4);
        return new DecodedChunk(pos, epoch, Outcome.READY, columns, maxOf(columns, minBuildHeight), sections, minSectionY);
    }

    /**
     * Estimates the terrain of a chunk that doesn't exist yet from the world generator's noise. Generates nothing.
     * Knows no trees, structures or caves. Safe on any thread, vanilla calls it from its worldgen threads too.
     */
    public static DecodedChunk estimate(ChunkPos pos, int epoch, ChunkGenerator generator, RandomState randomState, int minBuildHeight, int height) {
        LevelHeightAccessor heightAccessor = LevelHeightAccessor.create(minBuildHeight, height);
        // One column takes about 1 ms, so only every 4th one is computed, including the first ones of the next chunks
        int[] samples = new int[25];
        for (int z = 0; z < 5; z++) {
            for (int x = 0; x < 5; x++) {
                // OCEAN_FLOOR ignores water, just like SolidTable does
                samples[x + z * 5] = generator.getBaseHeight(pos.getMinBlockX() + x * 4, pos.getMinBlockZ() + z * 4,
                        Heightmap.Types.OCEAN_FLOOR_WG, heightAccessor, randomState);
            }
        }
        // Interpolate the columns in between
        short[] columns = new short[256];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int i = (x >> 2) + (z >> 2) * 5;
                columns[x + z * 16] = (short) Math.round(Mth.lerp2((x & 3) / 4.0, (z & 3) / 4.0,
                        samples[i], samples[i + 1], samples[i + 5], samples[i + 6]));
            }
        }
        return new DecodedChunk(pos, epoch, Outcome.NOT_GENERATED, columns, maxOf(columns, minBuildHeight), null, 0);
    }

    private static int maxOf(short[] columns, int minBuildHeight) {
        int maxY = minBuildHeight;
        for (short column : columns) {
            maxY = Math.max(maxY, column);
        }
        return maxY;
    }

    private static short[] decodeColumns(CompoundTag chunkTag, int minBuildHeight, int height) {
        // The heightmaps are inside the "Heightmaps" compound, not in the root
        long[] worldSurface = chunkTag.getCompound("Heightmaps").getLongArray("WORLD_SURFACE");
        SimpleBitStorage storage = new SimpleBitStorage(Mth.ceillog2(height + 1), 256, worldSurface);

        short[] columns = new short[256];
        for (int i = 0; i < 256; i++) {
            columns[i] = (short) (storage.get(i) + minBuildHeight);
        }
        return columns;
    }

    private static CachedSection[] decodeSections(CompoundTag chunkTag, int minSectionY, int sectionCount) {
        CachedSection[] sections = new CachedSection[sectionCount];
        Arrays.fill(sections, CachedSection.EMPTY);

        HolderGetter<Block> blocks = BuiltInRegistries.BLOCK.asLookup();
        ListTag sectionTags = chunkTag.getList("sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < sectionTags.size(); i++) {
            CompoundTag sectionTag = sectionTags.getCompound(i);
            int index = sectionTag.getByte("Y") - minSectionY;
            // Vanilla also saves light-only sections, just outside the build height and without block states
            if (index < 0 || index >= sectionCount) continue;
            if (!sectionTag.contains("block_states", Tag.TAG_COMPOUND)) continue;

            sections[index] = decodeSection(sectionTag.getCompound("block_states"), blocks);
        }
        return sections;
    }

    private static CachedSection decodeSection(CompoundTag blockStates, HolderGetter<Block> blocks) {
        ListTag palette = blockStates.getList("palette", Tag.TAG_COMPOUND);
        boolean[] paletteSolid = new boolean[palette.size()];
        for (int i = 0; i < paletteSolid.length; i++) {
            paletteSolid[i] = SolidTable.isSolid(NbtUtils.readBlockState(blocks, palette.getCompound(i)));
        }
        long[] data = blockStates.contains("data", Tag.TAG_LONG_ARRAY) ? blockStates.getLongArray("data") : null;
        return CachedSection.of(paletteSolid, data);
    }
}
