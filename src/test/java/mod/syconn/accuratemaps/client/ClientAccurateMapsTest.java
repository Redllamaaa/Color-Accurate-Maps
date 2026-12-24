package mod.syconn.accuratemaps.client;

import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientAccurateMapsTest {
    // vanilla MapColor values, and the plains tints they are matched to
    private static final int GRASS = 0x7FB238, PLANT = 0x007C00, WATER = 0x4040FF;
    private static final int PLAINS_GRASS = 0x91BD59, PLAINS_FOLIAGE = 0x77AB2F, PLAINS_WATER = 0x3F76E4;

    @Test
    void plainsKeepsTheVanillaMapColors() {
        assertEquals(GRASS, ClientAccurateMaps.shift(GRASS, PLAINS_GRASS, PLAINS_GRASS));
        assertEquals(PLANT, ClientAccurateMaps.shift(PLANT, PLAINS_FOLIAGE, PLAINS_FOLIAGE));
        assertEquals(WATER, ClientAccurateMaps.water(WATER, PLAINS_WATER, PLAINS_WATER));
    }

    @Test
    void otherBiomesShiftTheVanillaColorAndClamp() {
        assertEquals(0xADAC34, ClientAccurateMaps.shift(GRASS, 0xBFB755, PLAINS_GRASS)); // savanna
        assertEquals(0x00410A, ClientAccurateMaps.shift(PLANT, 0x6A7039, PLAINS_FOLIAGE)); // swamp, red clamps at 0
        assertEquals(0xFFB238, ClientAccurateMaps.shift(GRASS, 0xFFBD59, 0x01BD59)); // clamps at 255 without spilling over
    }

    @Test
    void biomesWithTheirOwnWaterShowIt() {
        assertEquals(0x617B64, ClientAccurateMaps.water(WATER, 0x617B64, PLAINS_WATER)); // swamp
    }

    @Test
    void alphaInTintsIsIgnored() {
        assertEquals(0xADAC34, ClientAccurateMaps.shift(GRASS, 0xFFBFB755, PLAINS_GRASS));
        assertEquals(WATER, ClientAccurateMaps.water(WATER, 0xFF000000 | PLAINS_WATER, PLAINS_WATER));
        assertEquals(0x617B64, ClientAccurateMaps.water(WATER, 0xFF617B64, 0xFF000000 | PLAINS_WATER));
    }

    @Test
    void baselineIsVanillaPlainsWhateverPacksChange() {
        var plains = FixedBiomeTintGetter.vanillaPlains(null); // no biome: these must not depend on the loaded one
        assertEquals(PLAINS_GRASS, plains.getBlockTint(BlockPos.ZERO, BiomeColors.GRASS_COLOR_RESOLVER));
        assertEquals(PLAINS_FOLIAGE, plains.getBlockTint(BlockPos.ZERO, BiomeColors.FOLIAGE_COLOR_RESOLVER));
        assertEquals(PLAINS_WATER, plains.getBlockTint(BlockPos.ZERO, BiomeColors.WATER_COLOR_RESOLVER));
    }
}
