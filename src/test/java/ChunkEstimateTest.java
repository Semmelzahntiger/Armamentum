import com.semmelzahntiger.arms.core.simulate.chunks.DecodedChunk;
import com.semmelzahntiger.arms.core.simulate.chunks.DecodedChunk.Outcome;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.List;
import java.util.Map;

/**
 * Runs the estimate with the real overworld generator.
 */
public class ChunkEstimateTest {
    private static final int MIN_Y = -64;
    private static final int HEIGHT = 384;

    private static NoiseBasedChunkGenerator generator;
    private static RandomState randomState;

    @BeforeClass
    public static void bootstrap() {
        // NeoForge needs a mod list to bootstrap, there is none in plain JUnit 4 tests
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        HolderLookup.Provider registries = VanillaRegistries.createLookup();
        generator = new NoiseBasedChunkGenerator(
                new FixedBiomeSource(registries.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS)),
                registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD));
        randomState = RandomState.create(registries.asGetterLookup(), NoiseGeneratorSettings.OVERWORLD, 1234L);
    }

    @Test
    public void testEstimateMatchesGenerator() {
        LevelHeightAccessor heightAccessor = LevelHeightAccessor.create(MIN_Y, HEIGHT);
        for (ChunkPos pos : new ChunkPos[]{new ChunkPos(0, 0), new ChunkPos(-1, -1), new ChunkPos(-300, 125)}) {
            DecodedChunk estimate = DecodedChunk.estimate(pos, 7, generator, randomState, MIN_Y, HEIGHT);
            Assert.assertEquals(Outcome.NOT_GENERATED, estimate.outcome());
            Assert.assertEquals(7, estimate.epoch());

            // Every 4th column is computed, the others are interpolated
            for (int x = 0; x < 16; x += 4) {
                for (int z = 0; z < 16; z += 4) {
                    int expected = generator.getBaseHeight(pos.getMinBlockX() + x, pos.getMinBlockZ() + z,
                            Heightmap.Types.OCEAN_FLOOR_WG, heightAccessor, randomState);
                    Assert.assertEquals(expected, estimate.columns()[x + z * 16]);
                }
            }
            int max = MIN_Y;
            for (short column : estimate.columns()) max = Math.max(max, column);
            Assert.assertEquals(max, estimate.maxY());
            Assert.assertTrue("Implausible height " + max, max > 0 && max < 320);
        }
    }
}
