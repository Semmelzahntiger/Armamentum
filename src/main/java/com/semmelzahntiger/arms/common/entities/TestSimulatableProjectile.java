package com.semmelzahntiger.arms.common.entities;

import com.semmelzahntiger.arms.core.simulate.SimulatableProjectile;
import com.semmelzahntiger.arms.core.simulate.SimulatedProjectile;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.NotNull;

public class TestSimulatableProjectile extends ThrowableItemProjectile implements SimulatableProjectile<TestSimulatableProjectile> {
    public TestSimulatableProjectile(EntityType<? extends TestSimulatableProjectile> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    protected @NotNull Item getDefaultItem() {
        return Items.FIRE_CHARGE;
    }

    @Override
    public void tick() {
        super.tick();
    }

    @Override
    protected void onHit(@NotNull HitResult result) {
        super.onHit(result);
        if(level() instanceof ServerLevel serverLevel) {
            BlockPos hitPos = result instanceof BlockHitResult blockHit ? blockHit.getBlockPos() : BlockPos.containing(result.getLocation());
            serverLevel.getServer().getPlayerList().broadcastSystemMessage(Component.literal("Projectile hit something at " + hitPos.toShortString()), false);
            serverLevel.removeBlock(hitPos, false);
            discard();
        }
    }

    @Override
    protected double getDefaultGravity() {
        return 0;
    }

}
