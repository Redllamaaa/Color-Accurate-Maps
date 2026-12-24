package mod.syconn.accuratemaps.platform.fabric;

import io.netty.buffer.Unpooled;
import mod.syconn.accuratemaps.util.AdditionalMapColor;
import mod.syconn.accuratemaps.util.AdditionalMapData;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.maps.MapId;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ReceiveMapTest {
    @Test
    void fullyExploredMapSurvivesTheNetworkCodec() {
        var data = new AdditionalMapData();
        for (int i = 0; i < 16384; i++)
            data.setBlock(i % 128, i / 128, new AdditionalMapColor(30000 + i, Long.MAX_VALUE - i), Identifier.fromNamespaceAndPath("test", "biome_" + i % 255));

        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        FabricAccurateMaps.ReceiveMap.CODEC.encode(buf, new FabricAccurateMaps.ReceiveMap(new MapId(7), data));
        var copy = FabricAccurateMaps.ReceiveMap.CODEC.decode(buf);

        assertEquals(new MapId(7), copy.id());
        assertArrayEquals(data.getStates(), copy.data().getStates());
        assertArrayEquals(data.getPositions(), copy.data().getPositions());
        for (int i = 0; i < 16384; i++) assertEquals(data.getBiome(i), copy.data().getBiome(i));
        assertEquals(0, buf.readableBytes());
    }
}
