import com.semmelzahntiger.arms.helper.TraversalHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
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
    @Test
    public void testChunkTraversalFollowsPath() {
        Set<ChunkPos> pos = TraversalHelper.performChunkTraversal(new Vec3(0.5, 0, 0.5), new Vec3(63.5, 0, 16.5));
        Assert.assertEquals(List.of(
                new ChunkPos(0, 0),
                new ChunkPos(1, 0),
                new ChunkPos(2, 0),
                new ChunkPos(3, 0),
                new ChunkPos(3, 1)
        ), new ArrayList<>(pos));
    }
    // The chunks have to be exactly the ones that contain the traversed blocks
    @Test
    public void testChunkTraversalMatchesVoxelTraversal() {
        Random random = new Random(42);
        for (int i = 0; i < 20000; i++) {
            Vec3 origin = randomPosition(random);
            Vec3 dest = randomPosition(random);
            Set<ChunkPos> expected = new LinkedHashSet<>();
            for (BlockPos block : TraversalHelper.performRayVoxelTraversal(origin, dest)) {
                expected.add(new ChunkPos(block));
            }
            Assert.assertEquals(origin + " -> " + dest, new ArrayList<>(expected),
                    new ArrayList<>(TraversalHelper.performChunkTraversal(origin, dest)));
        }
    }
    private static Vec3 randomPosition(Random random) {
        return new Vec3(random.nextDouble(-100, 100), random.nextDouble(-60, 300), random.nextDouble(-100, 100));
    }
}
