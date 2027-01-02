package com.semmelzahntiger.arms.core.simulate;

import com.semmelzahntiger.arms.core.simulate.chunks.ChunkLoader;
import com.semmelzahntiger.arms.core.simulate.chunks.SimulatedCollisionResult;
import com.semmelzahntiger.arms.core.simulate.chunks.SimulationCollisionSystem;
import com.semmelzahntiger.arms.helper.TraversalHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import util.WorkInProgress;

import java.util.Set;

/**
 * Generic Base Class for any Simulated Projectile
 */
@WorkInProgress
public class SimulatedProjectile implements INBTSerializable<CompoundTag> {
    private int loadRadius = 2;
    private boolean reassemble = false;
    // Block the Projectile is about to hit, null while it's flying. Not saved, it finds the same hit again after loading
    @Nullable
    private BlockPos hitPosition = null;
    private CompoundTag tag;
    private Vec3 currentSimulatedPosition;
    private Vec3 deltaMovement;
    private double gravity;
    private double drag;
    // Used for Registration
    public SimulatedProjectile() {}
    public SimulatedProjectile(CompoundTag tag, Vec3 lastPosition, Vec3 initialDeltaMovement, double gravity, double dragModifier, int loadRadius) {
        this.loadRadius = loadRadius;
        this.tag = tag;
        this.currentSimulatedPosition = lastPosition;
        this.deltaMovement = initialDeltaMovement;
        this.gravity = gravity;
        this.drag = dragModifier;
    }

    /**
     * Ticks the simulated Projectile. Base Class simulates flight path with standard values.
     * @param level Level the original Projectile belonged to
     */
    public void onSimulationTick(ServerLevel level) {
        if(shouldLoadChunks()) {
            if(ChunkLoader.isLineReady(level, currentSimulatedPosition, getNextPosition()) && ChunkLoader.isReady(level, Vec3.atCenterOf(hitPosition), getLoadRadius())) {
                signalReassemble();
            }
            return;
        }
        Vec3 nextPosition = getNextPosition();
        Set<BlockPos> testingPositions = TraversalHelper.performRayVoxelTraversal(currentSimulatedPosition, nextPosition);
        SimulatedCollisionResult result;
        for (BlockPos testingPosition : testingPositions) {
            result = SimulationCollisionSystem.simulateCollision(testingPosition, level);
            if(result == SimulatedCollisionResult.UNKNOWN) {
                return;
            }
            else if(result == SimulatedCollisionResult.HIT) {
                signalChunkLoad(testingPosition);
                return;
            }
        }
        currentSimulatedPosition = nextPosition;
        deltaMovement = deltaMovement.scale(drag).add(0, -gravity, 0);
        if(level.isPositionEntityTicking(BlockPos.containing(currentSimulatedPosition))) {
            signalReassemble();
        }

    }

    /**
     * @return Position where the reassembled Entity will appear
     */
    public Vec3 getReassemblyPosition() {
        return currentSimulatedPosition;
    }

    /**
     * @return Position after the next movement, ignoring any collision
     */
    public Vec3 getNextPosition() {
        return currentSimulatedPosition.add(deltaMovement);
    }

    /**
     * @return deltaMovement of the reassembled Entity
     */
    public Vec3 getDeltaMovement() {
        return deltaMovement;
    }

    /**
     * @return NBT Data of the actual Projectile
     */
    public CompoundTag getProjectileTag() {
        return tag;
    }

    /**
     * Marks projectile for reassembly
     */
    protected void signalReassemble() {
        reassemble = true;
    }

    /**
     * Stops the Projectile until the Chunks up to and around the hit are loaded
     */
    protected void signalChunkLoad(BlockPos hitPosition) {
        this.hitPosition = hitPosition;
    }

    public boolean shouldReassemble() {
        return reassemble;
    }
    public boolean shouldLoadChunks() {
        return hitPosition != null;
    }

    /**
     * @return Block the Projectile is about to hit, null while it's flying
     */
    @Nullable
    public BlockPos getHitPosition() {
        return hitPosition;
    }


    /**
     * @return The Chunk Radius to be loaded at the impact location
     */
    public int getLoadRadius() {
        return loadRadius;
    }




    @Override
    public final CompoundTag serializeNBT(HolderLookup.@NotNull Provider provider) {
        CompoundTag compoundTag = new CompoundTag();
        compoundTag.put("projectile_tag", tag);
        compoundTag.putDouble("simulated_x", currentSimulatedPosition.x);
        compoundTag.putDouble("simulated_y", currentSimulatedPosition.y);
        compoundTag.putDouble("simulated_z", currentSimulatedPosition.z);
        compoundTag.putDouble("delta_x", deltaMovement.x);
        compoundTag.putDouble("delta_y", deltaMovement.y);
        compoundTag.putDouble("delta_z", deltaMovement.z);
        compoundTag.putDouble("gravity", gravity);
        compoundTag.putDouble("drag", drag);
        compoundTag.putInt("load_radius", loadRadius);
        saveAdditional(compoundTag, provider);
        return compoundTag;
    }
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {

    }

    @Override
    public final void deserializeNBT(HolderLookup.@NotNull Provider provider, CompoundTag compoundTag) {
        this.tag = compoundTag.getCompound("projectile_tag");
        double x = compoundTag.getDouble("simulated_x");
        double y = compoundTag.getDouble("simulated_y");
        double z = compoundTag.getDouble("simulated_z");
        this.currentSimulatedPosition = new Vec3(x,y,z);
        double delta_x = compoundTag.getDouble("delta_x");
        double delta_y = compoundTag.getDouble("delta_y");
        double delta_z = compoundTag.getDouble("delta_z");
        this.deltaMovement = new Vec3(delta_x, delta_y, delta_z);
        this.gravity = compoundTag.getDouble("gravity");
        this.drag = compoundTag.getDouble("drag");
        this.loadRadius = compoundTag.getInt("load_radius");
        loadAdditional(provider, compoundTag);
    }
    public void loadAdditional(HolderLookup.Provider provider, CompoundTag compoundTag) {

    }
}
