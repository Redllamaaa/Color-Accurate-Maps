/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Based on Accurate Maps by D4rkness_King / lucaargolo
 * (https://github.com/lucaargolo/accurate-maps), MPL-2.0.
 * Rewritten in Java for Minecraft 1.20+ using Stonecutter.
 */

package mod.syconn.accuratemaps.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import mod.syconn.accuratemaps.platform.fabric.FabricAccurateMaps;
import mod.syconn.accuratemaps.util.AdditionalMapColor;
import mod.syconn.accuratemaps.util.AdditionalMapData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@Mixin(MapItem.class)
public class MapItemMixin {

    @Unique
    private AdditionalMapData additionalMapData;

    @Unique
    private static final ThreadLocal<Map<Integer, AdditionalMapColor>> accuratemaps$samples = ThreadLocal.withInitial(HashMap::new);

    @Inject(method = "inventoryTick", at = @At("HEAD"))
    private void loadAdditionalMapData(ItemStack itemStack, ServerLevel level, Entity owner, EquipmentSlot slot, CallbackInfo ci) {
        var id = itemStack.get(DataComponents.MAP_ID);
        if (id != null) additionalMapData = level.getServer().overworld().getDataStorage().computeIfAbsent(AdditionalMapData.type(id));
    }

    // Vanilla only resends a map when its own colors change. An old map gains biome data without that, so send it to everyone carrying the map.
    @Inject(method = "inventoryTick", at = @At("TAIL"))
    private void accuratemaps$resendChanges(ItemStack itemStack, ServerLevel level, Entity owner, EquipmentSlot slot, CallbackInfo ci) {
        var id = itemStack.get(DataComponents.MAP_ID);
        if (id != null && owner instanceof ServerPlayer player && additionalMapData.shouldResend(level.getServer().getTickCount()))
            FabricAccurateMaps.send(player, id, additionalMapData);
    }

    // Locking a map copies its colors to a new map id, so carry the block data over too.
    @WrapOperation(method = "lockMap", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setMapData(Lnet/minecraft/world/level/saveddata/maps/MapId;Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;)V"))
    private static void accuratemaps$copyOnLock(ServerLevel level, MapId newId, MapItemSavedData data, Operation<Void> original, @Local(argsOnly = true) ItemStack map) {
        var oldId = map.get(DataComponents.MAP_ID);
        if (oldId != null) {
            var storage = level.getServer().overworld().getDataStorage();
            storage.computeIfAbsent(AdditionalMapData.type(newId)).copyFrom(storage.computeIfAbsent(AdditionalMapData.type(oldId)));
        }
        original.call(level, newId, data);
    }

    @WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getMapColor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/MapColor;"))
    private MapColor accuratemaps$recordSample(BlockState state, BlockGetter level, BlockPos pos, Operation<MapColor> original) {
        var color = original.call(state, level, pos);
        accuratemaps$samples.get().put(color.id, new AdditionalMapColor(Block.getId(state), pos.asLong()));
        return color;
    }

    @WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;updateColor(IIB)Z"))
    private boolean accuratemaps$recordBlock(MapItemSavedData instance, int i, int j, byte b, Operation<Boolean> original, @Local MapColor color, @Local(argsOnly = true) Level level) {
        var samples = accuratemaps$samples.get();
        var sample = samples.get(color.id);
        samples.clear();
        if (sample != null) {
            int pixel = i + j * 128;
            var oldBlock = Block.stateById(additionalMapData.getStates()[pixel]).getBlock();
            var oldBiome = additionalMapData.getBiome(pixel);
            var biome = level.getBiome(BlockPos.of(sample.pos())).unwrapKey().map(ResourceKey::identifier).orElse(null);
            additionalMapData.setBlock(i, j, sample, biome);
            // Crops growing or trapdoors flapping don't change the map, so they aren't worth sending.
            if (!Block.stateById(sample.blockState()).is(oldBlock) || !Objects.equals(oldBiome, biome))
                additionalMapData.markChanged(level.getServer().getTickCount());
        }
        return original.call(instance, i, j, b);
    }
}
