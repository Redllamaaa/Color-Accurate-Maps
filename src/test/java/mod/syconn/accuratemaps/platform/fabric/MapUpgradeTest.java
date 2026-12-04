package mod.syconn.accuratemaps.platform.fabric;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MapUpgradeTest {
    @Test
    void blockOriginMatchesVanillaIntDivision() {
        assertEquals(-64, MapUpgrade.blockOrigin(0, 0, 0));
        assertEquals(-64 + 127, MapUpgrade.blockOrigin(0, 127, 0));
        // scale 2 (4 blocks/pixel), negative center: -100 / 4 = -25, (-25 + 5 - 64) * 4
        assertEquals(-336, MapUpgrade.blockOrigin(-100, 5, 2));
        // a center that isn't a multiple truncates toward zero, unlike floorDiv(-101, 4) = -26
        assertEquals(-101 / 4 * 4 - 256, MapUpgrade.blockOrigin(-101, 0, 2));
    }

    @Test
    void recordedColorIdDropsBrightnessBits() {
        assertEquals(0, MapUpgrade.recordedColorId((byte) 3));
        assertEquals(4, MapUpgrade.recordedColorId((byte) 18));
        assertEquals(63, MapUpgrade.recordedColorId((byte) 0xFF));
    }
}
