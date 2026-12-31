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
import util.WorkInProgress;

import java.util.UUID;

@WorkInProgress
public class SimulateEvents {
    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();
        if(!(entity instanceof SimulatableProjectile) || !(entity.level() instanceof ServerLevel level)) {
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
        ChunkBlockHeightCache chunkBlockHeightCache = ChunkBlockHeightCache.getCache(serverLevel);
        chunkBlockHeightCache.tickProcessQueue();
        ChunkDiskReader.getReader(serverLevel).tickProcessQueue();
        ChunkCacheRefresher.getRefresher(serverLevel).tick();
        SimulationManager manager = serverLevel.getDataStorage().get(SimulationManager.FACTORY, SimulationManager.SAVED_DATA_ID);
        if(manager != null) {
            manager.simulateTick(serverLevel);
        }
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
