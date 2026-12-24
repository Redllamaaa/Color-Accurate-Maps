package mod.syconn.accuratemaps.util;

import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdditionalMapDataTest {
    private static final Identifier PLAINS = Identifier.fromNamespaceAndPath("minecraft", "plains");

    @Test
    void dataSavedBeforeBiomesWereStoredDecodesWithUnknownBiomesAndOwnArrays() {
        // what a save from before biomes were stored looks like: the same data without the two biome fields
        var json = AdditionalMapData.CODEC.encodeStart(JsonOps.INSTANCE, new AdditionalMapData()).getOrThrow().getAsJsonObject();
        json.remove("biome_palette");
        json.remove("biomes");
        var a = AdditionalMapData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        var b = AdditionalMapData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();

        assertNull(a.getBiome(0));
        a.setBlock(0, 0, new AdditionalMapColor(1, 2L), PLAINS);
        assertNull(b.getBiome(0));
    }
    @Test
    void sampledBlockSurvivesCodecRoundTrip() {
        var pos = new BlockPos(12, 64, -7);
        var data = new AdditionalMapData();

        data.setBlock(7, 9, new AdditionalMapColor(42, pos.asLong()), PLAINS);
        assertTrue(data.isDirty());
        var json = AdditionalMapData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
        var copy = AdditionalMapData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        int pixel = 7 + 9 * 128;

        assertEquals(42, copy.getStates()[pixel]);
        assertEquals(pos, BlockPos.of(copy.getPositions()[pixel]));
        assertEquals(PLAINS, copy.getBiome(pixel));
    }

    @Test
    void copyFromDuplicatesSamples() {
        var src = new AdditionalMapData();
        src.setBlock(1, 2, new AdditionalMapColor(7, 99L), PLAINS);
        var dst = new AdditionalMapData();
        dst.copyFrom(src);

        assertEquals(7, dst.getStates()[1 + 2 * 128]);
        assertEquals(99L, dst.getPositions()[1 + 2 * 128]);
        assertEquals(PLAINS, dst.getBiome(1 + 2 * 128));
        assertTrue(dst.isDirty());
    }

    @Test
    void changesAreResentOnceASecondUntilTheyStop() {
        var data = new AdditionalMapData();
        assertFalse(data.shouldResend(0)); // nothing recorded yet, even right after the server starts

        data.markChanged(105);
        assertFalse(data.shouldResend(106)); // waits for the next full second
        assertTrue(data.shouldResend(120));
        assertFalse(data.shouldResend(140)); // no change since, so nothing more is sent

        data.markChanged(160); // recorded by one carrier after another was already checked in the same tick
        assertTrue(data.shouldResend(180));
        assertFalse(data.shouldResend(200));
    }
}
