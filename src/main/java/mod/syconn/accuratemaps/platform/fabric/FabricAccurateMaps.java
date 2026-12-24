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

        PayloadTypeRegistry.serverboundPlay().register(RequestMap.TYPE, RequestMap.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ReceiveMap.TYPE, ReceiveMap.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(RequestMap.TYPE, ((payload, context) -> {
            var id = payload.id();
            var data = context.server().overworld().getDataStorage().computeIfAbsent(AdditionalMapData.type(id));
            send(context.player(), id, data);
        }));
    }

    /** Sends a copy: packets are encoded on the network thread, while the server may still be recording into the original. */
    public static void send(ServerPlayer player, MapId id, AdditionalMapData data) {
        if (!ServerPlayNetworking.canSend(player, ReceiveMap.TYPE)) return;
        var copy = new AdditionalMapData();
        copy.copyFrom(data);
        ServerPlayNetworking.send(player, new ReceiveMap(id, copy));
    }

    public record ReceiveMap(MapId id, AdditionalMapData data) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ReceiveMap> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("accuratemaps", "receive_color_accurate_map"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ReceiveMap> CODEC = StreamCodec.composite(MapId.STREAM_CODEC, ReceiveMap::id, ByteBufCodecs.fromCodec(AdditionalMapData.CODEC, NbtAccounter::defaultQuota), ReceiveMap::data, ReceiveMap::new);

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record RequestMap(MapId id) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<RequestMap> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("accuratemaps", "request_color_accurate_map"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RequestMap> CODEC = StreamCodec.composite(MapId.STREAM_CODEC, RequestMap::id, RequestMap::new);

        @Override
        public @NotNull Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
