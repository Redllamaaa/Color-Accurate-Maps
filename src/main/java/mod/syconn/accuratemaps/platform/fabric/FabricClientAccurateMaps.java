/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Based on Accurate Maps by D4rkness_King / lucaargolo
 * (https://github.com/lucaargolo/accurate-maps), MPL-2.0.
 * Rewritten in Java for Minecraft 26.3 Fabric.
 */

package mod.syconn.accuratemaps.platform.fabric;

import mod.syconn.accuratemaps.client.ClientAccurateMaps;
import mod.syconn.accuratemaps.util.AdditionalMapData;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;

public class FabricClientAccurateMaps implements ClientModInitializer {

    public static void onMapUpdate(ClientboundMapItemDataPacket packet) {
        if (ClientPlayNetworking.canSend(FabricAccurateMaps.RequestMap.TYPE)) ClientPlayNetworking.send(new FabricAccurateMaps.RequestMap(packet.mapId()));
    }

    @Override
    public void onInitializeClient() {
        ClientPlayConnectionEvents.JOIN.register(((handler, sender, client) -> {
            if(ClientAccurateMaps.isStateColorMapEmpty()) ClientAccurateMaps.paintBlockColorMap(client);
            ClientAccurateMaps.clearMapData();
        }));

        ClientPlayNetworking.registerGlobalReceiver(FabricAccurateMaps.ReceiveMap.TYPE, ((payload, context) -> context.client().execute(() -> {
            ClientAccurateMaps.putMapData(payload.id().id(), AdditionalMapData.clientRead(payload.nbt()));
            var client = context.client();
            if (client.level != null) {
                var mapData = client.level.getMapData(payload.id());
                if (mapData != null) client.getMapTextureManager().update(payload.id(), mapData);
            }
        })));
    }
}
