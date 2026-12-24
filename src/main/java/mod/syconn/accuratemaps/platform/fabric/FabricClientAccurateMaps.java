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

import mod.syconn.accuratemaps.client.ClientAccurateMaps;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public class FabricClientAccurateMaps implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> ClientAccurateMaps.clearMapData());

        ClientPlayNetworking.registerGlobalReceiver(FabricAccurateMaps.ReceiveMap.TYPE, ((payload, context) -> context.client().execute(() -> {
            ClientAccurateMaps.putMapData(payload.id().id(), payload.data());
            var client = context.client();
            if (client.level != null) {
                var mapData = client.level.getMapData(payload.id());
                if (mapData != null) client.getMapTextureManager().update(payload.id(), mapData);
            }
        })));
    }
}
