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
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;
import net.minecraft.world.level.saveddata.maps.MapId;

import java.util.HashMap;
import java.util.Map;

public class FabricClientAccurateMaps implements ClientModInitializer {
    private static final Map<MapId, Long> lastRequestedMapTicks = new HashMap<>();

    public static void onMapUpdate(ClientboundMapItemDataPacket packet) {
        // Frames and held maps get decoration-only packets every few seconds; only a color patch means pixels changed.
        if (packet.colorPatch().isPresent()) requestMapData(packet.mapId());
    }

    public static void onMapDisplayed(int id) {
        requestMapData(new MapId(id));
    }

    private static void requestMapData(MapId id) {
        var level = Minecraft.getInstance().level;
        if (level == null || !ClientPlayNetworking.canSend(FabricAccurateMaps.RequestMap.TYPE)) return;

        long now = level.getGameTime();
        Long lastRequest = lastRequestedMapTicks.get(id);
        if (lastRequest == null || now - lastRequest >= 20) {
            // shortcut: refreshes full snapshots once per second; switch to deltas if bandwidth becomes costly.
            lastRequestedMapTicks.put(id, now);
            ClientPlayNetworking.send(new FabricAccurateMaps.RequestMap(id));
        }
    }

    @Override
    public void onInitializeClient() {
        ClientPlayConnectionEvents.JOIN.register(((handler, sender, client) -> {
            ClientAccurateMaps.clearMapData();
            lastRequestedMapTicks.clear();
        }));

        ClientPlayNetworking.registerGlobalReceiver(FabricAccurateMaps.ReceiveMap.TYPE, ((payload, context) -> context.client().execute(() -> {
            ClientAccurateMaps.putMapData(payload.id().id(), payload.data());
            var client = context.client();
            if (client.level != null) {
                // Data the server sent by itself also counts, so exploring doesn't fetch the same map twice.
                lastRequestedMapTicks.put(payload.id(), client.level.getGameTime());
                var mapData = client.level.getMapData(payload.id());
                if (mapData != null) client.getMapTextureManager().update(payload.id(), mapData);
            }
        })));
    }
}
