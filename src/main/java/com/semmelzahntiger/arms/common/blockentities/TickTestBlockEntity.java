package com.semmelzahntiger.arms.common.blockentities;

import com.semmelzahntiger.arms.common.register.BlockEntityRegister;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import util.LogUtil;
import util.Temporary;

@Temporary
public class TickTestBlockEntity extends BlockEntity {
    private static final int PRINT_INTERVAL = 2 * 20;

    public TickTestBlockEntity(BlockPos pos, BlockState blockState) {
        super(BlockEntityRegister.TICK_TEST_BE.get(), pos, blockState);
    }

    @Temporary
    public static void tick(Level level, BlockPos pos, BlockState state, BlockEntity blockEntity) {
        if(level.getGameTime() % PRINT_INTERVAL == 0) {
            LogUtil.getLogger().info("Im ticking!");
        }
    }
}
