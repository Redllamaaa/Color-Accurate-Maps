/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Based on Accurate Maps by D4rkness_King / lucaargolo
 * (https://github.com/lucaargolo/accurate-maps), MPL-2.0.
 * Rewritten in Java for Minecraft 26.4 Fabric.
 */

package mod.syconn.accuratemaps.platform.fabric;

import mod.syconn.accuratemaps.util.AdditionalMapData;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.maps.MapId;
import org.jetbrains.annotations.NotNull;

public class FabricAccurateMaps implements ModInitializer {

    @Override
    public void onInitialize() {
        MapUpgrade.register();

        PayloadTypeRegistry.clientboundPlay().register(ReceiveMap.TYPE, ReceiveMap.CODEC);
    }

    /** Sends a player whatever they are missing of a map vanilla is keeping them updated on. Clients can't ask for data themselves. */
    public static void sendNews(ServerPlayer player, MapId id) {
        var server = player.level().getServer();
        var data = server.overworld().getDataStorage().get(AdditionalMapData.type(id));
        int now = server.getTickCount();
        // The connection lives exactly as long as the client keeps its data. Right after joining, canSend can still be false.
        if (data == null || !data.hasNewsFor(player.connection, now) || !ServerPlayNetworking.canSend(player, ReceiveMap.TYPE)) return;

        // Send a copy: packets are encoded on the network thread, while the server may still be recording into the original.
        var copy = new AdditionalMapData();
        if (!data.isVanilla()) copy.copyFrom(data);
        ServerPlayNetworking.send(player, new ReceiveMap(id, copy));
        data.markSent(player.connection, now);
    }

    public record ReceiveMap(MapId id, AdditionalMapData data) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ReceiveMap> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("accuratemaps", "receive_color_accurate_map"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ReceiveMap> CODEC = StreamCodec.composite(MapId.STREAM_CODEC, ReceiveMap::id, ByteBufCodecs.fromCodec(AdditionalMapData.CODEC, NbtAccounter::defaultQuota), ReceiveMap::data, ReceiveMap::new);

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
