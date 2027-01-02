package com.semmelzahntiger.arms.common.register;

import com.semmelzahntiger.arms.Arms;
import com.semmelzahntiger.arms.common.TestEntity;
import com.semmelzahntiger.arms.common.entities.MG08;
import com.semmelzahntiger.arms.common.entities.Mortar;
import com.semmelzahntiger.arms.common.entities.TestSimulatableProjectile;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class EntityRegister {
    public static final DeferredRegister<EntityType<?>> ENTITY_REGISTER = DeferredRegister.create(
            BuiltInRegistries.ENTITY_TYPE,
            Arms.MODID
    );
    public static final DeferredHolder<EntityType<?>, EntityType<TestEntity>> TEST_ENTITY = ENTITY_REGISTER.register(
            "test_entity",
            () -> EntityType.Builder.of(TestEntity::new, MobCategory.MISC)
                    .eyeHeight(0.0f)
                    .build("test_entity")
    );
    public static final DeferredHolder<EntityType<?>, EntityType<MG08>> MG08_GUN = ENTITY_REGISTER.register(
            "mg_08",
            () -> EntityType.Builder.of(MG08::new, MobCategory.MISC)
                    .build("mg_08")
    );
    public static final DeferredHolder<EntityType<?>, EntityType<Mortar>> MORTAR = ENTITY_REGISTER.register(
            "mortar",
            () -> EntityType.Builder.of(Mortar::new, MobCategory.MISC)
                    .build("mortar")
    );
    public static final DeferredHolder<EntityType<?>, EntityType<TestSimulatableProjectile>> TEST_SIMULATABLE_PROJECTILE = ENTITY_REGISTER.register(
            "test_simulatable_projectile",
            () -> EntityType.Builder.<TestSimulatableProjectile>of(TestSimulatableProjectile::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .build("test_simulatable_projectile")
    );
}
