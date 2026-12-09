package com.semmelzahntiger.arms.helper;

import net.minecraft.core.BlockPos;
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
    public static Set<ChunkPos> performChunkTraversal(Vec3 origin, Vec3 dest) {
        Set<ChunkPos> visited = new LinkedHashSet<>();
        ChunkPos originChunk = new ChunkPos(MiscUtil.toBlockPos(origin));
        ChunkPos destChunk = new ChunkPos(MiscUtil.toBlockPos(dest));
        visited.add(originChunk);

        int origX = originChunk.x;
        int origZ = originChunk.z;
        int destX = destChunk.x;
        int destZ = destChunk.z;

        int nx = Math.abs(destX - origX);
        int nz = Math.abs(destZ - origZ);
        int stepX = Integer.signum(destX - origX);
        int stepZ = Integer.signum(destZ - origZ);

        int x = origX, z = origZ;
        visited.add(new ChunkPos(x, z));

        for (int ix = 0, iz = 0; ix < nx || iz < nz; ) {
            long decision = (1L + 2L * ix) * nz - (1L + 2L * iz) * nx;
            if (decision < 0) {
                x += stepX; ix++;
            } else if (decision > 0) {
                z += stepZ; iz++;
            } else {
                x += stepX; z += stepZ; ix++; iz++;
            }
            visited.add(new ChunkPos(x, z));
        }
        visited.add(destChunk);

        return visited;
    }
}
