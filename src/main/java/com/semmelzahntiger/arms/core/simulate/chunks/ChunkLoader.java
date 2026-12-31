package com.semmelzahntiger.arms.core.simulate.chunks;

import com.semmelzahntiger.arms.helper.TraversalHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/**
 * Loads the chunks around a position or along a line for a limited time and makes them tick. Main thread only.
 * There is nothing to clean up: Vanilla removes the tickets by itself once their time is over.
 */
public class ChunkLoader {
    public static final int DEFAULT_TICKS = 10 * 20;
    // Vanilla ticket levels can't go below 0
    public static final int MAX_RADIUS = 31;

    // Tickets with a radius of 0 only load the chunk, entities start ticking two levels further
    private static final int ENTITY_TICKING_DISTANCE = 2;

    // Vanilla defines the timeout per type and not per ticket, so there is one type for each duration
    private static final Map<Integer, TicketType<ChunkPos>> ticketTypes = new HashMap<>();

    /**
     * Same as {@link #load(ServerLevel, Vec3, int, int)} with {@link #DEFAULT_TICKS}
     */
    public static void load(ServerLevel level, Vec3 position, int radius) {
        load(level, position, radius, DEFAULT_TICKS);
    }

    /**
     * Requests the chunks and returns immediately, they need at least one tick to load. See {@link #isReady}.
     * Calling it again with the same values restarts the time, so it's safe to call every tick.
     * The time already runs while the chunks are loading, and generating new ones can take longer than the default. So
     * call it every tick until they are ready, the full time then starts with the last call.
     *
     * @param radius Chunks in each direction around the chunk of the position. 0 is only that chunk, 1 is 3x3, 2 is 5x5
     * @param ticks  How long the chunks stay loaded after the last call
     */
    public static void load(ServerLevel level, Vec3 position, int radius, int ticks) {
        load(level, new ChunkPos(BlockPos.containing(position)), radius, ticks);
    }

    /**
     * Same as {@link #loadLine(ServerLevel, Vec3, Vec3, int)} with {@link #DEFAULT_TICKS}
     */
    public static void loadLine(ServerLevel level, Vec3 from, Vec3 to) {
        loadLine(level, from, to, DEFAULT_TICKS);
    }

    /**
     * Loads every chunk between two positions, without the ones around them. Otherwise the same as
     * {@link #load(ServerLevel, Vec3, int, int)}. See {@link #isLineReady}.
     */
    public static void loadLine(ServerLevel level, Vec3 from, Vec3 to, int ticks) {
        for (ChunkPos chunkPos : TraversalHelper.performChunkTraversal(from, to)) {
            load(level, chunkPos, 0, ticks);
        }
    }

    private static void load(ServerLevel level, ChunkPos chunkPos, int radius, int ticks) {
        if(radius < 0 || radius > MAX_RADIUS) {
            throw new IllegalArgumentException("Radius has to be between 0 and " + MAX_RADIUS + ", but is " + radius);
        }
        // Vanilla would keep a ticket with a timeout of 0 forever
        if(ticks < 1) {
            throw new IllegalArgumentException("Chunks have to be loaded for at least 1 tick, but got " + ticks);
        }
        level.getChunkSource().addRegionTicket(getTicketType(ticks), chunkPos, radius + ENTITY_TICKING_DISTANCE, chunkPos);
        // Entities stop ticking after 300 ticks without players in the level, even in loaded chunks
        level.resetEmptyTime();
    }

    /**
     * @return true if all chunks in the radius are loaded and tick entities
     */
    public static boolean isReady(ServerLevel level, Vec3 position, int radius) {
        ChunkPos center = new ChunkPos(BlockPos.containing(position));
        for (int x = center.x - radius; x <= center.x + radius; x++) {
            for (int z = center.z - radius; z <= center.z + radius; z++) {
                if(!level.isPositionEntityTicking(new ChunkPos(x, z).getWorldPosition())) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * @return true if all chunks between the two positions are loaded and tick entities
     */
    public static boolean isLineReady(ServerLevel level, Vec3 from, Vec3 to) {
        for (ChunkPos chunkPos : TraversalHelper.performChunkTraversal(from, to)) {
            if(!level.isPositionEntityTicking(chunkPos.getWorldPosition())) {
                return false;
            }
        }
        return true;
    }

    private static TicketType<ChunkPos> getTicketType(int ticks) {
        return ticketTypes.computeIfAbsent(ticks, t -> TicketType.create("arms_chunk_loader", Comparator.comparingLong(ChunkPos::toLong), t));
    }
}
