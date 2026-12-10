import com.semmelzahntiger.arms.helper.TraversalHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Assert;
import org.junit.Test;

import java.util.Set;

public class MathTest {
    @Test
    public void testVoxelTraversal2D() {
        Vec3 origin = new Vec3(0.5, 0, 0.2);
        Vec3 dest = new Vec3(3.7, 0, 2.6);
        Set<BlockPos> pos = TraversalHelper.performRayVoxelTraversal(origin, dest);
        Assert.assertEquals(Set.of(
                new BlockPos(0,0,0),
                new BlockPos(1,0,0),
                new BlockPos(1,0,1),
                new BlockPos(2,0,1),
                new BlockPos(2,0,2),
                new BlockPos(3,0,2)
        ),pos);
    }
    @Test
    public void testVoxelTraversal3D() {
        Vec3 origin = new Vec3(0.5, 0.2, 0.1);
        Vec3 dest = new Vec3(2.9, 1.8, 3.3);
        Set<BlockPos> pos = TraversalHelper.performRayVoxelTraversal(origin, dest);
        Assert.assertEquals(Set.of(
                new BlockPos(0, 0, 0),
                new BlockPos(1, 0, 0),
                new BlockPos(1, 0, 1),
                new BlockPos(1, 1, 1),
                new BlockPos(1, 1, 2),
                new BlockPos(2, 1, 2),
                new BlockPos(2, 1, 3)
        ), pos);
    }
    @Test
    public void testChunkTraversal() {
        Vec3 origin = new Vec3(0,0,0);
        Vec3 dest = new Vec3(64,10,16);
        Set<ChunkPos> pos = TraversalHelper.performChunkTraversal(origin, dest);
        System.out.println(pos);
    }
}
