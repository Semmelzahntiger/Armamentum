package com.semmelzahntiger.arms.core.simulate.chunks;

import com.semmelzahntiger.arms.core.simulate.chunks.ChunkBlockCache.CachedChunk;
import com.semmelzahntiger.arms.core.simulate.chunks.DecodedChunk.Outcome;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.phys.Vec3;
import util.LogUtil;
import util.Temporary;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Fills the collision caches of one level from disk, without loading or generating any chunks. Chunks that don't exist
 * yet get estimated from the world generator's noise.
 * Everything here is main thread only, except for the result queue and the closed flag.
 */
public class ChunkDiskReader {
    /** Logs every step of a read: requested -> decoded -> applied / discarded */
    public static boolean DEBUG = false;

    private static final int MAX_CONCURRENT_READS = 16;

    private static final Map<ServerLevel, ChunkDiskReader> readerMap = new HashMap<>();

    private final ServerLevel level;
    private final LongSet inFlight = new LongOpenHashSet();
    // Counts the loads and unloads of each chunk, to detect results that got outdated while being read
    private final Long2IntOpenHashMap epochs = new Long2IntOpenHashMap();
    // Estimated heights of chunks that aren't generated yet. Kept apart from the real caches, so an estimate can never
    // be mistaken for real data
    private final ChunkBlockHeightCache estimatedHeights;
    // Chunks that can't be read from disk (FAILED), so they aren't requested again every tick
    private final Long2ObjectOpenHashMap<Outcome> unavailable = new Long2ObjectOpenHashMap<>();

    private final ConcurrentLinkedQueue<DecodedChunk> resultQueue = new ConcurrentLinkedQueue<>();
    private volatile boolean closed = false;

    private ChunkDiskReader(ServerLevel level) {
        this.level = level;
        this.estimatedHeights = new ChunkBlockHeightCache(level);
    }

    public boolean isInFlight(ChunkPos pos) {
        return inFlight.contains(pos.toLong());
    }

    /**
     * Collision with the estimated terrain. UNKNOWN if there is no estimate for the chunk.
     */
    public SimulatedCollisionResult testEstimate(Vec3 position) {
        return estimatedHeights.testForCollision(position);
    }

    @Temporary
    public String describeEstimate(BlockPos pos) {
        return estimatedHeights.describe(pos);
    }

    /**
     * Requests a disk read. Does nothing if the chunk is already being read, is known to be unavailable, or too many
     * reads are running. Safe to call every tick.
     */
    public void requestRead(ChunkPos pos) {
        long key = pos.toLong();
        if (inFlight.contains(key)) return;
        // TODO: Decide what happens to projectiles in FAILED chunks. Until then the query stays UNKNOWN for them, until
        //  the chunk gets loaded by something else.
        if (unavailable.containsKey(key)) return;
        if (inFlight.size() >= MAX_CONCURRENT_READS) return;

        // Copied here because the background thread must not touch the level
        final int epoch = epochs.get(key);
        final int minBuildHeight = level.getMinBuildHeight();
        final int height = level.getHeight();
        final ChunkGenerator generator = level.getChunkSource().getGenerator();
        final RandomState randomState = level.getChunkSource().randomState();

        inFlight.add(key);
        if (DEBUG) LogUtil.getLogger().info("[ChunkDiskReader] {} requested (epoch {}, {} in flight)", pos, epoch, inFlight.size());

        CompletableFuture<Optional<CompoundTag>> read;
        try {
            read = level.getChunkSource().chunkMap.read(pos);
        } catch (Exception e) {
            read = CompletableFuture.failedFuture(e);
        }
        read.thenApplyAsync(chunk -> {
                    DecodedChunk decoded = DecodedChunk.decode(pos, epoch, chunk, minBuildHeight, height);
                    if (decoded.outcome() != Outcome.NOT_GENERATED) return decoded;
                    return DecodedChunk.estimate(pos, epoch, generator, randomState, minBuildHeight, height);
                }, Util.backgroundExecutor())
                .whenComplete((result, error) -> {
                    if (closed) return;
                    if (error != null) {
                        LogUtil.getLogger().error("Disk read failed for chunk {}", pos, error);
                        result = DecodedChunk.withoutData(pos, epoch, Outcome.FAILED);
                    }
                    if (DEBUG) LogUtil.getLogger().info("[ChunkDiskReader] {} decoded: {}", pos, result.outcome());
                    // Errors are queued too, otherwise the chunk would stay in flight forever
                    resultQueue.add(result);
                });
    }

    /**
     * Has to be called whenever the chunk was loaded or unloaded. Outdates running reads and allows new ones, and drops
     * the estimate, because the real chunk exists now.
     */
    public void onChunkChanged(ChunkPos pos) {
        epochs.addTo(pos.toLong(), 1);
        unavailable.remove(pos.toLong());
        estimatedHeights.remove(pos);
    }

    public void tickProcessQueue() {
        DecodedChunk result;
        while ((result = resultQueue.poll()) != null) {
            applyResult(result);
        }
    }

    private void applyResult(DecodedChunk result) {
        ChunkPos pos = result.pos();
        long key = pos.toLong();
        inFlight.remove(key);

        int currentEpoch = epochs.get(key);
        if (currentEpoch != result.epoch()) {
            if (DEBUG) LogUtil.getLogger().info("[ChunkDiskReader] {} discarded: stale (epoch {} -> {})", pos, result.epoch(), currentEpoch);
            return;
        }
        if (level.getChunkSource().getChunkNow(pos.x, pos.z) != null) {
            if (DEBUG) LogUtil.getLogger().info("[ChunkDiskReader] {} discarded: chunk is loaded", pos);
            return;
        }
        if (result.outcome() == Outcome.NOT_GENERATED) {
            estimatedHeights.cacheHeights(pos, result.columns());
            if (DEBUG) LogUtil.getLogger().info("[ChunkDiskReader] {} applied as estimate (max height {})", pos, result.maxY());
            return;
        }
        if (result.outcome() != Outcome.READY) {
            unavailable.put(key, result.outcome());
            // Only reached once per chunk, because it isn't requested again
            LogUtil.getLogger().warn("Chunk {} in {} can't be read from disk ({}), its collision stays unknown",
                    pos, level.dimension().location(), result.outcome());
            return;
        }

        ChunkMaxHeightCache.getCache(level).cacheMaxHeight(pos, result.maxY());
        ChunkBlockHeightCache.getCache(level).cacheHeights(pos, result.columns());
        ChunkBlockCache.getCache(level).cacheChunk(pos, CachedChunk.of(result.minSectionY(), result.sections()));
        if (DEBUG) LogUtil.getLogger().info("[ChunkDiskReader] {} applied (max height {})", pos, result.maxY());
    }

    public static ChunkDiskReader getReader(ServerLevel level) {
        return readerMap.computeIfAbsent(level, ChunkDiskReader::new);
    }

    /**
     * Drops all readers with their state. Reads that are still running finish without any effect.
     */
    public static void clearReaders() {
        readerMap.values().forEach(reader -> reader.closed = true);
        readerMap.clear();
    }
}
