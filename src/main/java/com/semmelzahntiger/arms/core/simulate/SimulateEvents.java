package com.semmelzahntiger.arms.core.simulate;

import com.semmelzahntiger.arms.core.simulate.chunks.ChunkBlockCache;
import com.semmelzahntiger.arms.core.simulate.chunks.ChunkBlockHeightCache;
import com.semmelzahntiger.arms.core.simulate.chunks.ChunkCacheRefresher;
import com.semmelzahntiger.arms.core.simulate.chunks.ChunkDiskReader;
import com.semmelzahntiger.arms.core.simulate.chunks.ChunkMaxHeightCache;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkTicketLevelUpdatedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import util.LogUtil;

import java.util.UUID;

public class SimulateEvents {

    /**
     * Traces if an Entity is simulatable and under the right conditions, transfers to simulation mode
     */
    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();
        if(!(entity instanceof SimulatableProjectile) || !((SimulatableProjectile<?>) entity).shouldSimulate() || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 nextPos = entity.position().add(entity.getDeltaMovement());
        if(level.isPositionEntityTicking(BlockPos.containing(nextPos))) {
            return;
        }
        CompoundTag tag = new CompoundTag();
        boolean simulatable = entity.save(tag);
        if(!simulatable) {
            return;
        }
        SimulatedProjectile simulatedProjectile = ((SimulatableProjectile) entity).getSimulatedProjectile(entity, tag);
        UUID entityUUID = entity.getUUID();
        entity.discard();
        event.setCanceled(true);
        SimulationManager manager = SimulationManager.get(level);
        manager.addSimulatedProjectile(entityUUID, simulatedProjectile);
        level.getServer().getPlayerList().broadcastSystemMessage(Component.literal("Projectile dematerialized into Simulation"), false);
    }
    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        ChunkAccess chunk = event.getChunk();
        if(!(chunk.getLevel() instanceof ServerLevel serverLevel) || !(chunk instanceof LevelChunk levelChunk)) {
            return;
        }
        ChunkDiskReader.getReader(serverLevel).onChunkChanged(levelChunk.getPos());
    }
    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        ChunkAccess chunk = event.getChunk();
        Level level = chunk.getLevel();
        if(!(level instanceof ServerLevel serverLevel) || !(chunk instanceof LevelChunk levelChunk)) {
            return;
        }
        // Only copies it if the queue didn't get to it yet
        ChunkCacheRefresher.getRefresher(serverLevel).refreshIfPending(levelChunk.getPos());
        ChunkDiskReader.getReader(serverLevel).onChunkChanged(levelChunk.getPos());
    }
    @SubscribeEvent
    public static void onChunkTicketLevelUpdated(ChunkTicketLevelUpdatedEvent event) {
        boolean wasLoaded = ChunkLevel.fullStatus(event.getOldTicketLevel()).isOrAfter(FullChunkStatus.FULL);
        boolean isLoaded = ChunkLevel.fullStatus(event.getNewTicketLevel()).isOrAfter(FullChunkStatus.FULL);
        if(!wasLoaded || isLoaded || event.getChunkHolder() == null) {
            return;
        }
        if(event.getChunkHolder().getChunkIfPresentUnchecked(ChunkStatus.FULL) instanceof LevelChunk levelChunk) {
            ChunkCacheRefresher.getRefresher(event.getLevel()).refreshLater(levelChunk);
        }
    }
    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Pre event) {
        Level level = event.getLevel();
        if(!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ChunkDiskReader.getReader(serverLevel).tickProcessQueue();
        ChunkCacheRefresher.getRefresher(serverLevel).tick();
        SimulationManager manager = SimulationManager.get(serverLevel);
        manager.simulateTick(serverLevel);
    }
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ChunkBlockHeightCache.clearCache();
        ChunkMaxHeightCache.clearCache();
        ChunkBlockCache.clearCache();
        ChunkDiskReader.clearReaders();
        ChunkCacheRefresher.clearRefreshers();
        LogUtil.getLogger().info("Server Stopped! Clearing Chunk Caches...");
    }
}
