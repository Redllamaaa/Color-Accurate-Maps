/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Based on Accurate Maps by D4rkness_King / lucaargolo
 * (https://github.com/lucaargolo/accurate-maps), MPL-2.0.
 * Rewritten in Java for Minecraft 1.20+ using Stonecutter.
 */

package mod.syconn.accuratemaps.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.saveddata.maps.MapId;

import java.util.Arrays;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

public class AdditionalMapData extends SavedData {

    private long[] positions = new long[16384];
    private int[] states = new int[16384];

    public static final Codec<AdditionalMapData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG_STREAM.xmap(LongStream::toArray, Arrays::stream).fieldOf("positions").forGetter(data -> data.positions),
            Codec.INT_STREAM.xmap(IntStream::toArray, Arrays::stream).fieldOf("states").forGetter(data -> data.states)
    ).apply(instance, AdditionalMapData::new));

    public static SavedDataType<AdditionalMapData> type(MapId id) {
        return type("accurate_map_" + id.key());
    }

    /** Snapshot taken before the rescan command first rewrites a map's data. */
    public static SavedDataType<AdditionalMapData> backupType(MapId id) {
        return type("accurate_map_" + id.key() + "_backup");
    }

    private static SavedDataType<AdditionalMapData> type(String path) {
        return new SavedDataType<>(
                Identifier.fromNamespaceAndPath("accuratemaps", path),
                AdditionalMapData::new,
                CODEC,
                DataFixTypes.SAVED_DATA_FORCED_CHUNKS
        );
    }

    public AdditionalMapData() {
    }

    public AdditionalMapData(long[] positions, int[] states) {
        this.positions = positions;
        this.states = states;
    }

    public void setBlock(int x, int z, AdditionalMapColor color) {
        int pixel = x + z * 128;
        if (positions[pixel] != color.pos() || states[pixel] != color.blockState()) {
            positions[pixel] = color.pos();
            states[pixel] = color.blockState();
            setDirty();
        }
    }

    public void copyFrom(AdditionalMapData other) {
        System.arraycopy(other.positions, 0, positions, 0, positions.length);
        System.arraycopy(other.states, 0, states, 0, states.length);
        setDirty();
    }

    public int[] getStates() {
        return states;
    }

    public long[] getPositions() {
        return positions;
    }
}
