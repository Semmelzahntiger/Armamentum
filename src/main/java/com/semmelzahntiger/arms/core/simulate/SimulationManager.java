package com.semmelzahntiger.arms.core.simulate;

import com.semmelzahntiger.arms.core.simulate.chunks.ChunkLoader;
import com.semmelzahntiger.arms.helper.Constants;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import util.LogUtil;
import util.WorkInProgress;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages Projectile Simulation so they still fly outside loaded Chunks.
 */
@WorkInProgress
public class SimulationManager extends SavedData {
    public static final String SAVED_DATA_ID = "simulation_manager";
    private static final int REMOVAL_DEPTH = 64;

    public static final SavedData.Factory<SimulationManager> FACTORY =
            new SavedData.Factory<>(SimulationManager::new, SimulationManager::load, null);
    private final ConcurrentHashMap<UUID, SimulatedProjectile> simulatedProjectiles = new ConcurrentHashMap<>();

    public void simulateTick(ServerLevel level) {
        if(simulatedProjectiles.isEmpty()) {
            return;
        }
        setDirty();
        Iterator<SimulatedProjectile> iterator = simulatedProjectiles.values().iterator();
        while(iterator.hasNext()) {
            SimulatedProjectile projectile = iterator.next();
            projectile.onSimulationTick(level);
            if(projectile.getReassemblyPosition().y < level.getMinBuildHeight() - REMOVAL_DEPTH) {
                iterator.remove();
                continue;
            }
            if(projectile.shouldLoadChunks()) {
                ChunkLoader.loadLine(level, projectile.getReassemblyPosition(), projectile.getNextPosition());
                ChunkLoader.load(level, Vec3.atCenterOf(projectile.getHitPosition()), projectile.getLoadRadius());
                level.getServer().getPlayerList().broadcastSystemMessage(Component.literal("Simulated Projectile Hit detected, loading chunks"), false);
            }
            if(projectile.shouldReassemble()) {
                level.getServer().getPlayerList().broadcastSystemMessage(Component.literal("Simulated Projectile ready for reassembly."), false);
                iterator.remove();
                reassembleEntity(level, projectile);
            }
        }
    }
    private void reassembleEntity(ServerLevel level, SimulatedProjectile projectile) {
        CompoundTag tag = projectile.getProjectileTag();
        Vec3 reassemblyPosition = projectile.getReassemblyPosition();
        Vec3 reassemblyDeltaMovement = projectile.getDeltaMovement();
        level.getServer().getPlayerList().broadcastSystemMessage(Component.literal("Reassembly Speed is: " + projectile.getDeltaMovement().toString()), false);
        Entity reassembledEntity = EntityType.loadEntityRecursive(tag, level, entity -> {
            entity.setPos(reassemblyPosition);
            entity.setDeltaMovement(reassemblyDeltaMovement);
            return entity;
        });
        if(reassembledEntity == null) {
            LogUtil.getLogger().error("Couldn't properly reassemble Entity");
            return;
        }
        if(!level.tryAddFreshEntityWithPassengers(reassembledEntity)) {
            LogUtil.getLogger().error("Couldn't add reassembled Entity to Level");
        }
        Vec3 pos = reassembledEntity.position();
        level.getServer().getPlayerList().broadcastSystemMessage(Component.literal("Reassembled Entity at: " + pos.x() + " " + pos.y() + " " + pos.z()), false);
    }
    public void addSimulatedProjectile(UUID uuid, SimulatedProjectile simulatedProjectile) {
        simulatedProjectiles.put(uuid, simulatedProjectile);
        setDirty();
    }
    public static SimulationManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, SAVED_DATA_ID);
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag compoundTag, HolderLookup.@NotNull Provider provider) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, SimulatedProjectile> entry : simulatedProjectiles.entrySet()) {
            SimulatedProjectile value = entry.getValue();
            if(!SimulationRegistry.isRegistered(value.getClass())) {
                LogUtil.getLogger().error("Couldn't save simulated Projectile {}: {} isn't registered in the SimulationRegistry", entry.getKey(), value.getClass().getName());
                continue;
            }
            CompoundTag simulationTag = value.serializeNBT(provider);
            ResourceLocation location = SimulationRegistry.getRegistryLocation(value.getClass());
            simulationTag.putString("simulation_type", location.toString());
            simulationTag.putUUID("simulation_uuid", entry.getKey());
            list.add(simulationTag);
        }
        compoundTag.put("simulated_projectiles", list);
        return compoundTag;
    }
    public static SimulationManager load(CompoundTag compoundTag, HolderLookup.Provider provider) {
        SimulationManager manager = new SimulationManager();
        ListTag list = (ListTag) compoundTag.get("simulated_projectiles");
        if(list == null) {
            return manager;
        }
        for (Tag tag : list) {
            CompoundTag simulationTag = (CompoundTag) tag;
            String stringLocation = simulationTag.getString("simulation_type");
            UUID simulationUUID = simulationTag.getUUID("simulation_uuid");
            ResourceLocation resourceLocation = ResourceLocation.tryParse(stringLocation);
            if(!SimulationRegistry.isRegistered(resourceLocation)) {
                LogUtil.getLogger().error("Couldn't load simulated Projectile {}: Unknown Simulation Type {}", simulationUUID, stringLocation);
                continue;
            }
            SimulatedProjectile projectile = SimulationRegistry.getSimulationInstance(resourceLocation);
            projectile.deserializeNBT(provider, simulationTag);
            manager.addSimulatedProjectile(simulationUUID, projectile);
        }
        return manager;
    }
}
