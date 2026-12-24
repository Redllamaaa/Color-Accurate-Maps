/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Based on Accurate Maps by D4rkness_King / lucaargolo
 * (https://github.com/lucaargolo/accurate-maps), MPL-2.0.
 * Rewritten in Java for Minecraft 1.20+ using Stonecutter.
 */

package mod.syconn.accuratemaps.client;

import mod.syconn.accuratemaps.util.AdditionalMapData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.HashMap;
import java.util.Map;

public class ClientAccurateMaps {

    private static final Map<Integer, AdditionalMapData> mapData = new HashMap<>();

    public static void updateTexture(DynamicTexture texture, MapItemSavedData data, AdditionalMapData additionalData) {
        var pixels = texture.getPixels();
        if (pixels == null) return;

        var level = Minecraft.getInstance().level;
        var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        var plains = new FixedBiomeTintGetter(biomes.getValueOrThrow(Biomes.PLAINS));

        for (int k = 0; k < data.colors.length; k++) {
            int packed = data.colors[k] & 255;
            var vanilla = MapColor.byId(packed >> 2);
            var state = Block.stateById(additionalData.getStates()[k]);
            var pos = BlockPos.of(additionalData.getPositions()[k]);

            int argb = MapColor.getColorFromPackedId(packed);
            // Unrecorded pixels, and ones recorded for a block the map no longer shows, stay vanilla.
            if ((vanilla == MapColor.GRASS || vanilla == MapColor.PLANT || vanilla == MapColor.WATER) && state.getMapColor(level, pos) == vanilla) {
                var biomeId = additionalData.getBiome(k);
                var biome = biomeId == null ? null : biomes.getValue(biomeId);
                // The recorded biome keeps tints right when the mapped chunks aren't loaded; unknown biomes use the live world.
                var color = biomeColor(vanilla, state, pos, biome != null ? new FixedBiomeTintGetter(biome) : level, plains);
                argb = ARGB.scaleRGB(ARGB.opaque(color), MapColor.Brightness.byId(packed & 3).modifier);
            }
            pixels.setPixel(k % 128, k / 128, argb);
        }
        texture.upload();
    }

    private static int biomeColor(MapColor vanilla, BlockState state, BlockPos pos, BlockAndTintGetter tints, BlockAndTintGetter plains) {
        // Water's own tint source only tints particles, so ask for the biome's water color directly.
        if (vanilla == MapColor.WATER)
            return water(vanilla.col, BiomeColors.getAverageWaterColor(tints, pos), BiomeColors.getAverageWaterColor(plains, pos));

        var sources = Minecraft.getInstance().getBlockColors().getTintSources(state);
        if (sources.isEmpty()) return vanilla.col;
        var source = sources.getFirst();
        return shift(vanilla.col, source.colorInWorld(state, tints, pos), source.colorInWorld(state, plains, pos));
    }

    /** Moves a vanilla map color by however far a tint is from the same tint in plains, so plains looks exactly like vanilla. */
    static int shift(int mapColor, int tint, int plainsTint) {
        int result = 0;
        for (int bits = 16; bits >= 0; bits -= 8)
            result |= Math.clamp((mapColor >> bits & 255) + (tint >> bits & 255) - (plainsTint >> bits & 255), 0, 255) << bits;
        return result;
    }

    /** Ordinary water keeps the vanilla map color. Shifting that purplish blue turns swamps purple, so other water shows as it is. */
    static int water(int mapColor, int tint, int plainsTint) {
        return (tint & 0xFFFFFF) == (plainsTint & 0xFFFFFF) ? mapColor : tint & 0xFFFFFF;
    }

    public static AdditionalMapData getMapData(int id) {
        return mapData.get(id);
    }

    public static void putMapData(int id, AdditionalMapData data) {
        mapData.put(id, data);
    }

    public static void clearMapData() {
        mapData.clear();
    }
}
