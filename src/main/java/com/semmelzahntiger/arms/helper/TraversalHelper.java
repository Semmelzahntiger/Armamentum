package com.semmelzahntiger.arms.helper;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashSet;
import java.util.Set;

public class TraversalHelper {
    public static Set<BlockPos> performRayVoxelTraversal(Vec3 origin, Vec3 dest) {
        Set<BlockPos> intersected = new LinkedHashSet<>();

        int x = (int) Math.floor(origin.x);
        int y = (int) Math.floor(origin.y);
        int z = (int) Math.floor(origin.z);
        int endX = (int) Math.floor(dest.x);
        int endY = (int) Math.floor(dest.y);
        int endZ = (int) Math.floor(dest.z);

        double dx = dest.x - origin.x;
        double dy = dest.y - origin.y;
        double dz = dest.z - origin.z;

        int stepX = dx > 0 ? 1 : -1;
        int stepY = dy > 0 ? 1 : -1;
        int stepZ = dz > 0 ? 1 : -1;

        double tDeltaX = dx != 0 ? Math.abs(1.0 / dx) : Double.POSITIVE_INFINITY;
        double tDeltaY = dy != 0 ? Math.abs(1.0 / dy) : Double.POSITIVE_INFINITY;
        double tDeltaZ = dz != 0 ? Math.abs(1.0 / dz) : Double.POSITIVE_INFINITY;

        double tMaxX = dx > 0 ? (x + 1 - origin.x) * tDeltaX
                : dx < 0 ? (origin.x - x) * tDeltaX
                : Double.POSITIVE_INFINITY;
        double tMaxY = dy > 0 ? (y + 1 - origin.y) * tDeltaY
                : dy < 0 ? (origin.y - y) * tDeltaY
                : Double.POSITIVE_INFINITY;
        double tMaxZ = dz > 0 ? (z + 1 - origin.z) * tDeltaZ
                : dz < 0 ? (origin.z - z) * tDeltaZ
                : Double.POSITIVE_INFINITY;

        intersected.add(new BlockPos(x, y, z));

        int steps = Math.abs(endX - x) + Math.abs(endY - y) + Math.abs(endZ - z);
        for (int i = 0; i < steps; i++) {
            if (tMaxX < tMaxY && tMaxX < tMaxZ) {
                x += stepX;
                tMaxX += tDeltaX;
            } else if (tMaxY < tMaxZ) {
                y += stepY;
                tMaxY += tDeltaY;
            } else {
                z += stepZ;
                tMaxZ += tDeltaZ;
            }
            intersected.add(new BlockPos(x, y, z));
        }
        return intersected;
    }
    /**
     * All chunks the path passes through, in flight order. Same principle as the voxel traversal, but in 2D and with
     * chunks as cells: always step over the chunk border that the path reaches first.
     */
    public static Set<ChunkPos> performChunkTraversal(Vec3 origin, Vec3 dest) {
        Set<ChunkPos> visited = new LinkedHashSet<>();

        int x = Mth.floor(origin.x) >> 4;
        int z = Mth.floor(origin.z) >> 4;
        int endX = Mth.floor(dest.x) >> 4;
        int endZ = Mth.floor(dest.z) >> 4;

        double dx = dest.x - origin.x;
        double dz = dest.z - origin.z;

        int stepX = dx > 0 ? 1 : -1;
        int stepZ = dz > 0 ? 1 : -1;

        // Path fraction (0 = origin, 1 = dest) needed to cross one whole chunk
        double tDeltaX = dx != 0 ? Math.abs(16.0 / dx) : Double.POSITIVE_INFINITY;
        double tDeltaZ = dz != 0 ? Math.abs(16.0 / dz) : Double.POSITIVE_INFINITY;

        // Path fraction at which the next chunk border is reached. Depends on where in the chunk the path starts
        double tMaxX = dx > 0 ? ((x + 1) * 16.0 - origin.x) / dx
                : dx < 0 ? (x * 16.0 - origin.x) / dx
                : Double.POSITIVE_INFINITY;
        double tMaxZ = dz > 0 ? ((z + 1) * 16.0 - origin.z) / dz
                : dz < 0 ? (z * 16.0 - origin.z) / dz
                : Double.POSITIVE_INFINITY;

        visited.add(new ChunkPos(x, z));
        while (x != endX || z != endZ) {
            // Never step past the end on one axis, so rounding errors can't make it miss the destination
            if (z == endZ || (x != endX && tMaxX < tMaxZ)) {
                x += stepX;
                tMaxX += tDeltaX;
            } else {
                z += stepZ;
                tMaxZ += tDeltaZ;
            }
            visited.add(new ChunkPos(x, z));
        }
        return visited;
    }
}
