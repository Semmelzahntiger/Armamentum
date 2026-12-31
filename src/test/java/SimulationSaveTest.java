import com.semmelzahntiger.arms.core.simulate.SimulatedProjectile;
import com.semmelzahntiger.arms.core.simulate.SimulationManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import org.junit.Assert;
import org.junit.Test;

import java.util.UUID;

public class SimulationSaveTest {
    private static final Vec3 POSITION = new Vec3(-1234.5, 80.25, 9876.75);
    private static final Vec3 MOVEMENT = new Vec3(1.5, -0.25, -3);

    @Test
    public void testSaveAndLoad() {
        SimulationManager manager = new SimulationManager();
        manager.addSimulatedProjectile(UUID.randomUUID(), projectile());
        Assert.assertTrue(manager.isDirty());

        // copy() is what the game does before writing to disk, it fails if a tag contains itself
        CompoundTag saved = manager.save(new CompoundTag(), null).copy();
        CompoundTag savedAgain = SimulationManager.load(saved, null).save(new CompoundTag(), null);
        Assert.assertEquals(1, projectiles(saved).size());
        Assert.assertEquals(saved, savedAgain);

        SimulatedProjectile loaded = new SimulatedProjectile();
        loaded.deserializeNBT(null, projectiles(saved).getCompound(0));
        Assert.assertEquals(POSITION, loaded.getReassemblyPosition());
        Assert.assertEquals(MOVEMENT, loaded.getDeltaMovement());
        Assert.assertEquals("arms:test", loaded.getProjectileTag().getString("id"));
    }

    @Test
    public void testUnregisteredTypesAreSkipped() {
        SimulationManager manager = new SimulationManager();
        manager.addSimulatedProjectile(UUID.randomUUID(), projectile());
        manager.addSimulatedProjectile(UUID.randomUUID(), new SimulatedProjectile(new CompoundTag(), POSITION, MOVEMENT, 0, 1,2) {});
        CompoundTag saved = manager.save(new CompoundTag(), null);
        Assert.assertEquals(1, projectiles(saved).size());

        CompoundTag unknown = projectiles(saved).getCompound(0).copy();
        unknown.putString("simulation_type", "arms:does_not_exist");
        projectiles(saved).add(unknown);
        CompoundTag savedAgain = SimulationManager.load(saved, null).save(new CompoundTag(), null);
        Assert.assertEquals(1, projectiles(savedAgain).size());
    }

    private static SimulatedProjectile projectile() {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "arms:test");
        return new SimulatedProjectile(tag, POSITION, MOVEMENT, 0.03, 0.99,2);
    }

    private static ListTag projectiles(CompoundTag saved) {
        return saved.getList("simulated_projectiles", Tag.TAG_COMPOUND);
    }
}
