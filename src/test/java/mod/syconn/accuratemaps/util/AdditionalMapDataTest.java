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
    void viewersGetEveryChangeAtMostOnceASecond() {
        var data = new AdditionalMapData();
        Object first = new Object(), second = new Object();
        assertFalse(data.hasNewsFor(first, 100)); // nothing recorded yet

        data.markChanged();
        assertTrue(data.hasNewsFor(first, 100)); // stays pending until it has really been sent
        data.markSent(first, 100);
        assertFalse(data.hasNewsFor(first, 200));

        data.markChanged();
        data.markSent(first, 200);
        data.markChanged(); // right after sending: waits, but isn't dropped
        assertFalse(data.hasNewsFor(first, 205));
        assertTrue(data.hasNewsFor(first, 220));

        assertTrue(data.hasNewsFor(second, 205)); // someone else's first look doesn't wait
    }

    @Test
    void loadedAndCopiedDataReachesViewers() {
        var viewer = new Object();
        var json = AdditionalMapData.CODEC.encodeStart(JsonOps.INSTANCE, new AdditionalMapData()).getOrThrow();
        assertTrue(AdditionalMapData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().hasNewsFor(viewer, 0)); // after a server restart

        var data = new AdditionalMapData();
        data.markChanged();
        data.markSent(viewer, 0);
        data.copyFrom(new AdditionalMapData()); // locking a map, or restoring a backup
        assertTrue(data.hasNewsFor(viewer, 20));
    }

    @Test
    void vanillaSwitchIsSavedAndOffByDefault() {
        var data = new AdditionalMapData();
        data.setBlock(1, 2, new AdditionalMapColor(7, 99L), PLAINS);
        data.setVanilla(true);
        var json = AdditionalMapData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow().getAsJsonObject();
        var copy = AdditionalMapData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertTrue(copy.isVanilla());
        assertEquals(7, copy.getStates()[1 + 2 * 128]); // what was recorded stays, for switching back

        json.remove("vanilla"); // saved before the switch existed
        assertFalse(AdditionalMapData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().isVanilla());
    }

    @Test
    void viewersHearAboutTheVanillaSwitchButNotAboutChangesBehindIt() {
        var viewer = new Object();
        var data = new AdditionalMapData();
        data.markChanged();
        data.markSent(viewer, 0);

        data.setVanilla(true);
        assertTrue(data.hasNewsFor(viewer, 20));
        data.markSent(viewer, 20);
        data.markChanged(); // still recording, but nothing of it shows
        data.setVanilla(true);
        assertFalse(data.hasNewsFor(viewer, 40));

        data.setVanilla(false);
        assertTrue(data.hasNewsFor(viewer, 40));
    }

    @Test
    void copyingDataLeavesTheVanillaSwitchAlone() {
        var data = new AdditionalMapData();
        data.setVanilla(true);
        data.copyFrom(new AdditionalMapData()); // restoring a backup
        assertTrue(data.isVanilla());
    }
}
