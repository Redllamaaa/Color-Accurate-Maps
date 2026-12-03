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
}
