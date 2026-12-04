package mod.syconn.accuratemaps.util;

import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdditionalMapDataTest {
    @Test
    void sampledBlockSurvivesCodecRoundTrip() {
        var pos = new BlockPos(12, 64, -7);
        var data = new AdditionalMapData();

        data.setBlock(7, 9, new AdditionalMapColor(42, pos.asLong()));
        assertTrue(data.isDirty());
        var json = AdditionalMapData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
        var copy = AdditionalMapData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        int pixel = 7 + 9 * 128;

        assertEquals(42, copy.getStates()[pixel]);
        assertEquals(pos, BlockPos.of(copy.getPositions()[pixel]));
    }

    @Test
    void copyFromDuplicatesSamples() {
        var src = new AdditionalMapData();
        src.setBlock(1, 2, new AdditionalMapColor(7, 99L));
        var dst = new AdditionalMapData();
        dst.copyFrom(src);

        assertEquals(7, dst.getStates()[1 + 2 * 128]);
        assertEquals(99L, dst.getPositions()[1 + 2 * 128]);
        assertTrue(dst.isDirty());
    }
}
