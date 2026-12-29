import com.semmelzahntiger.arms.core.simulate.chunks.ChunkBlockCache.CachedChunk;
import com.semmelzahntiger.arms.core.simulate.chunks.ChunkBlockCache.CachedSection;
import com.semmelzahntiger.arms.core.simulate.chunks.DecodedChunk;
import com.semmelzahntiger.arms.core.simulate.chunks.DecodedChunk.Outcome;
import com.semmelzahntiger.arms.core.simulate.chunks.SolidTable;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

/**
 * Saves sections with the vanilla codec and checks that the decoder reads the same blocks back.
 */
public class DecodedChunkTest {
    private static final int MIN_Y = -64;
    private static final int HEIGHT = 384;
    private static final ChunkPos POS = new ChunkPos(-3, 7);

    @BeforeClass
    public static void bootstrap() {
        // NeoForge needs a mod list to bootstrap, there is none in plain JUnit 4 tests
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // Normally filled by NeoForge's registry callbacks while loading mods
        for (Block block : BuiltInRegistries.BLOCK) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                Block.BLOCK_STATE_REGISTRY.add(state);
                state.initCache();
            }
        }
        SolidTable.build();
    }

    // Palette sizes around every change of the bits per entry
    @Test
    public void testMixedSections() {
        Random random = new Random(42);
        for (int paletteSize : new int[]{2, 3, 15, 16, 17, 32, 33, 64, 65, 256, 257, 700}) {
            List<BlockState> states = randomStates(random, paletteSize);
            LevelChunkSection section = section((x, y, z) -> states.get(random.nextInt(paletteSize)));

            CachedSection decoded = decode(chunk(sectionTag(section, -2))).sections()[2];
            assertMatches(section, decoded);
            assertMatches(section, CachedSection.of(section));
        }
    }

    @Test
    public void testUniformSections() {
        CompoundTag air = sectionTag(section((x, y, z) -> Blocks.AIR.defaultBlockState()), 0);
        CompoundTag stone = sectionTag(section((x, y, z) -> Blocks.STONE.defaultBlockState()), 1);
        Assert.assertFalse(stone.getCompound("block_states").contains("data"));
        CompoundTag allSolid = sectionTag(section((x, y, z) -> (x + y + z) % 2 == 0
                ? Blocks.STONE.defaultBlockState() : Blocks.DIRT.defaultBlockState()), 2);

        CachedSection[] sections = decode(chunk(air, stone, allSolid)).sections();
        Assert.assertSame(CachedSection.EMPTY, sections[4]);
        Assert.assertSame(CachedSection.FULL, sections[5]);
        Assert.assertSame(CachedSection.FULL, sections[6]);
    }

    @Test
    public void testSectionsMatchedByY() {
        CompoundTag lightOnlyBelow = new CompoundTag();
        lightOnlyBelow.putByte("Y", (byte) -5);
        CompoundTag stone = sectionTag(section((x, y, z) -> Blocks.STONE.defaultBlockState()), 3);

        DecodedChunk decoded = decode(chunk(stone, lightOnlyBelow));
        CachedChunk chunk = CachedChunk.of(decoded.minSectionY(), decoded.sections());
        Assert.assertEquals(24, decoded.sections().length);
        Assert.assertTrue(chunk.isSolid(5, 48, 5));
        Assert.assertTrue(chunk.isSolid(-1, 63, -1));
        Assert.assertFalse(chunk.isSolid(5, 47, 5));
        Assert.assertFalse(chunk.isSolid(5, 64, 5));
    }

    @Test
    public void testColumns() {
        DecodedChunk decoded = decode(chunk());
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                Assert.assertEquals(MIN_Y + x + z * 16, decoded.columns()[x + z * 16]);
            }
        }
        Assert.assertEquals(MIN_Y + 255, decoded.maxY());
    }

    @Test
    public void testOutcomes() {
        Assert.assertEquals(Outcome.READY, decode(chunk()).outcome());
        Assert.assertEquals(Outcome.NOT_GENERATED, DecodedChunk.decode(POS, 0, Optional.empty(), MIN_Y, HEIGHT).outcome());

        CompoundTag proto = chunk();
        proto.putString("Status", "minecraft:features");
        Assert.assertEquals(Outcome.NOT_GENERATED, decode(proto).outcome());

        CompoundTag oldVersion = chunk();
        oldVersion.putInt("DataVersion", 100);
        Assert.assertEquals(Outcome.FAILED, decode(oldVersion).outcome());

        CompoundTag noHeightmap = chunk();
        noHeightmap.remove("Heightmaps");
        Assert.assertThrows(SimpleBitStorage.InitializationException.class, () -> decode(noHeightmap));
    }

    private interface StateGetter {
        BlockState get(int x, int y, int z);
    }

    private static LevelChunkSection section(StateGetter getter) {
        PalettedContainer<BlockState> states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY,
                Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    states.set(x, y, z, getter.get(x, y, z));
                }
            }
        }
        return new LevelChunkSection(states, null);
    }

    private static List<BlockState> randomStates(Random random, int count) {
        List<BlockState> states = new ArrayList<>();
        states.add(Blocks.AIR.defaultBlockState());
        states.add(Blocks.STONE.defaultBlockState());
        while (states.size() < count) {
            BlockState state = Block.BLOCK_STATE_REGISTRY.byId(random.nextInt(Block.BLOCK_STATE_REGISTRY.size()));
            if (!states.contains(state)) states.add(state);
        }
        return states;
    }

    private static CompoundTag sectionTag(LevelChunkSection section, int sectionY) {
        CompoundTag tag = new CompoundTag();
        tag.putByte("Y", (byte) sectionY);
        tag.put("block_states", PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY, BlockState.CODEC,
                        PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState())
                .encodeStart(NbtOps.INSTANCE, section.getStates()).getOrThrow());
        return tag;
    }

    private static CompoundTag chunk(CompoundTag... sections) {
        CompoundTag tag = NbtUtils.addCurrentDataVersion(new CompoundTag());
        tag.putString("Status", "minecraft:full");
        ListTag list = new ListTag();
        list.addAll(List.of(sections));
        tag.put("sections", list);

        SimpleBitStorage heights = new SimpleBitStorage(9, 256);
        for (int i = 0; i < 256; i++) heights.set(i, i);
        CompoundTag heightmaps = new CompoundTag();
        heightmaps.putLongArray("WORLD_SURFACE", heights.getRaw());
        tag.put("Heightmaps", heightmaps);
        return tag;
    }

    private static DecodedChunk decode(CompoundTag tag) {
        return DecodedChunk.decode(POS, 0, Optional.of(tag), MIN_Y, HEIGHT);
    }

    private static void assertMatches(LevelChunkSection expected, CachedSection actual) {
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    BlockState state = expected.getBlockState(x, y, z);
                    Assert.assertEquals(state + " at " + x + " " + y + " " + z, SolidTable.isSolid(state), actual.isSolid(x, y, z));
                }
            }
        }
    }
}
