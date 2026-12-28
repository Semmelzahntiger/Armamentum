package com.semmelzahntiger.arms.core.simulate.chunks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import util.WorkInProgress;

import java.util.BitSet;

@WorkInProgress
public final class SolidTable {
    private static volatile BitSet solid;

    private SolidTable() {}

    public static void build() {
        int size = Block.BLOCK_STATE_REGISTRY.size();
        BitSet table = new BitSet(size);
        for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
            if (computeSolid(state)) {
                table.set(Block.getId(state));
            }
        }
        solid = table;
    }

    public static boolean isSolid(BlockState state) {
        return solid.get(Block.getId(state));
    }

    private static boolean computeSolid(BlockState state) {
        if (state.isAir()) return false;
        return !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }
}
