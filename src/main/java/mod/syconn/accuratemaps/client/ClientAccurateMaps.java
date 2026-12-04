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

import com.mojang.blaze3d.platform.NativeImage;
import mod.syconn.accuratemaps.mixin.BrightnessInvoker;
import mod.syconn.accuratemaps.mixin.MapColorInvoker;
import mod.syconn.accuratemaps.util.AdditionalMapData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public class ClientAccurateMaps {

    private static final Map<Integer, AdditionalMapData> mapData = new HashMap<>();
    private static final Map<BlockState, Integer> stateColorMap = new HashMap<>();

    public static void paintBlockColorMap(Minecraft client) {
        var modelSet = client.getModelManager().getBlockStateModelSet();
        var resources = client.getResourceManager();
        var textureColors = new HashMap<Identifier, Integer>();
        var parts = new ArrayList<BlockStateModelPart>();
        var random = RandomSource.create(42L);

        for (var block : BuiltInRegistries.BLOCK) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                var model = modelSet.get(state);

                // Prefer the sprite on the top face, fall back to the particle sprite
                parts.clear();
                model.collectParts(random, parts);

                TextureAtlasSprite sprite = null;
                for (var part : parts) {
                    var quads = part.getQuads(Direction.UP);
                    if (!quads.isEmpty()) {
                        sprite = quads.get(0).materialInfo().sprite();
                        break;
                    }
                }
                if (sprite == null) sprite = model.particleMaterial().sprite();

                var contents = sprite.contents();
                var texId = contents.name().withPath(p -> "textures/" + p + ".png");

                var rgb = textureColors.computeIfAbsent(texId, id -> averageTextureColor(resources, id, contents.width(), contents.height()));
                if (rgb != null) stateColorMap.put(state, rgb);
            }
        }
    }

    private static Integer averageTextureColor(ResourceManager resources, Identifier id, int width, int height) {
        try (var in = resources.getResourceOrThrow(id).open(); var image = NativeImage.read(in)) {
            // Animated textures are a vertical strip, so only sample the first frame.
            int w = Math.min(width, image.getWidth());
            int h = Math.min(height, image.getHeight());
            long sumR = 0, sumG = 0, sumB = 0;
            int count = 0;
            for (int x = 0; x < w; x++) {
                for (int y = 0; y < h; y++) {
                    int px = image.getPixel(x, y);
                    if ((px >>> 24) != 0) {
                        count++;
                        sumR += (px >> 16) & 0xFF;
                        sumG += (px >> 8) & 0xFF;
                        sumB += px & 0xFF;
                    }
                }
            }
            if (count == 0) return null;
            return (int) (sumB / count) | ((int) (sumG / count) << 8) | ((int) (sumR / count) << 16);
        } catch (Exception e) {
            return null;
        }
    }

    public static void updateTexture(DynamicTexture texture, MapItemSavedData data, AdditionalMapData additionalData) {
        if (texture.getPixels() != null) {
            var mc = Minecraft.getInstance();
            for (int i = 0; i < 128; ++i) {
                for (int j = 0; j < 128; ++j) {
                    int k = i + j * 128;

                    var unShifted = data.colors[k] & 255;
                    var originalColor = MapColorInvoker.invokeByIdUnsafe(unShifted >> 2);
                    var brightness = BrightnessInvoker.invokeByIdUnsafe(unShifted & 3);
                    var blockState = Block.stateById(additionalData.getStates()[k]);
                    var blockPos = BlockPos.of(additionalData.getPositions()[k]);

                    int pixel;
                    // States without a sampled texture color (fully transparent, failed to load) fall back to the vanilla color.
                    var savedColor = stateColorMap.get(blockState);
                    if (!blockState.isAir() && savedColor != null) {
                        var sources = mc.getBlockColors().getTintSources(blockState);
                        var biomeId = additionalData.getBiome(k);
                        var biome = biomeId == null || mc.level == null ? null : mc.level.registryAccess().lookupOrThrow(Registries.BIOME).getValue(biomeId);
                        // The recorded biome keeps tints right when the mapped chunks aren't loaded; unknown biomes use the live world.
                        BlockAndTintGetter tintLevel = biome != null ? new FixedBiomeTintGetter(biome) : mc.level;
                        var tintColor = sources.isEmpty() ? 0xFFFFFF : sources.get(0).colorInWorld(blockState, tintLevel, blockPos) & 0xFFFFFF;

                        if (blockState.is(Blocks.WATER)) {
                            if (tintColor == 0xFFFFFF && !sources.isEmpty()) tintColor = sources.get(0).color(blockState) & 0xFFFFFF;
                            if (tintColor == 0xFFFFFF) tintColor = 0x3F76E4;
                        }
                        var multipliedColor = getMultipliedColor(tintColor, savedColor);
                        pixel = getRenderColor(multipliedColor, brightness);
                    }
                    else pixel = originalColor.calculateARGBColor(brightness);
                    texture.getPixels().setPixel(i, j, pixel);
                }
            }
            texture.upload();
        }
    }

    private static int getRenderColor(int color, MapColor.Brightness brightness) {
        int i = brightness.modifier;
        int r = (color >> 16 & 255) * i / 255;
        int g = (color >> 8 & 255) * i / 255;
        int b = (color & 255) * i / 255;
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static int getMultipliedColor(int tintColor, int savedColor) {
        int result = 0;
        for (int shift = 16; shift >= 0; shift -= 8)
            result |= Math.round(Math.min(255.0F, ((tintColor >> shift & 0xFF) * (savedColor >> shift & 0xFF)) / 255.0F * 1.2F)) << shift;
        return result;
    }

    public static boolean isStateColorMapEmpty() {
        return stateColorMap.isEmpty();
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
