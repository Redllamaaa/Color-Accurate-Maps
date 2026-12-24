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

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

public class AdditionalMapData extends SavedData {

    private long[] positions = new long[16384];
    private int[] states = new int[16384];
    // The biome each sampled block was in, so tints don't depend on which chunks the client has loaded.
    // Stored as ids in a small palette plus one byte per pixel (0 = unknown, else palette index + 1).
    private List<Identifier> biomePalette = new ArrayList<>();
    private byte[] biomes = new byte[16384];
    // Set by command: viewers get blank data, which draws as the plain vanilla map. Recording carries on for switching back.
    private boolean vanilla;
    // Goes up with every change that can show on the map; 0 means nothing was ever recorded. Not saved.
    private int version;
    // What each viewer was last sent. Not saved.
    private final Map<Object, Sent> sent = new WeakHashMap<>();

    public static final Codec<AdditionalMapData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG_STREAM.xmap(LongStream::toArray, Arrays::stream).fieldOf("positions").forGetter(data -> data.positions),
            Codec.INT_STREAM.xmap(IntStream::toArray, Arrays::stream).fieldOf("states").forGetter(data -> data.states),
            Identifier.CODEC.listOf().optionalFieldOf("biome_palette", List.of()).forGetter(data -> data.biomePalette),
            Codec.BYTE_BUFFER.xmap(AdditionalMapData::toArray, ByteBuffer::wrap).optionalFieldOf("biomes").forGetter(data -> Optional.of(data.biomes)),
            Codec.BOOL.optionalFieldOf("vanilla", false).forGetter(data -> data.vanilla)
    ).apply(instance, AdditionalMapData::new));

    private static byte[] toArray(ByteBuffer buffer) {
        var bytes = new byte[buffer.remaining()];
        buffer.get(bytes);
        return bytes;
    }

    public static SavedDataType<AdditionalMapData> type(MapId id) {
        return type(id, "");
    }

    /** Snapshot taken before the rescan command first rewrites a map's data. */
    public static SavedDataType<AdditionalMapData> backupType(MapId id) {
        return type(id, "_backup");
    }

    private static SavedDataType<AdditionalMapData> type(MapId id, String suffix) {
        return new SavedDataType<>(
                Identifier.fromNamespaceAndPath("accuratemaps", "accurate_map_" + id.key() + suffix),
                AdditionalMapData::new,
                CODEC,
                DataFixTypes.SAVED_DATA_FORCED_CHUNKS
        );
    }

    public AdditionalMapData() {
    }

    public AdditionalMapData(long[] positions, int[] states, List<Identifier> biomePalette, Optional<byte[]> biomes, boolean vanilla) {
        this.positions = positions;
        this.states = states;
        this.biomePalette = new ArrayList<>(biomePalette);
        this.vanilla = vanilla;
        this.version = 1;
        this.biomes = biomes.filter(bytes -> bytes.length == 16384).orElseGet(() -> new byte[16384]);
    }

    public void setBlock(int x, int z, AdditionalMapColor color, Identifier biome) {
        int pixel = x + z * 128;
        byte biomeIndex = biomeIndex(biome);
        if (positions[pixel] != color.pos() || states[pixel] != color.blockState() || biomes[pixel] != biomeIndex) {
            positions[pixel] = color.pos();
            states[pixel] = color.blockState();
            biomes[pixel] = biomeIndex;
            setDirty();
        }
    }

    public void markChanged() {
        if (!vanilla) version++; // nothing recorded shows while the map is vanilla
    }

    public boolean isVanilla() {
        return vanilla;
    }

    public void setVanilla(boolean vanilla) {
        if (this.vanilla == vanilla) return;
        this.vanilla = vanilla;
        version++;
        setDirty();
    }

    /** Whether a viewer is missing changes. Each viewer gets them at most once a second; later changes stay pending until then. */
    public boolean hasNewsFor(Object viewer, int serverTick) {
        var last = sent.get(viewer);
        return last == null ? version > 0 : last.version != version && serverTick - last.tick >= 20;
    }

    public void markSent(Object viewer, int serverTick) {
        sent.put(viewer, new Sent(version, serverTick));
    }

    private record Sent(int version, int tick) {
    }

    private byte biomeIndex(Identifier biome) {
        if (biome == null) return 0;
        int index = biomePalette.indexOf(biome);
        if (index < 0) {
            if (biomePalette.size() >= 255) return 0;
            biomePalette.add(biome);
            index = biomePalette.size() - 1;
        }
        return (byte) (index + 1);
    }

    /** The biome recorded for a pixel, or null when unknown (data from before biomes were stored). */
    public Identifier getBiome(int pixel) {
        int index = biomes[pixel] & 0xFF;
        return index == 0 || index > biomePalette.size() ? null : biomePalette.get(index - 1);
    }

    /** Copies what was recorded, but not whether the map is set to vanilla. */
    public void copyFrom(AdditionalMapData other) {
        System.arraycopy(other.positions, 0, positions, 0, positions.length);
        System.arraycopy(other.states, 0, states, 0, states.length);
        System.arraycopy(other.biomes, 0, biomes, 0, biomes.length);
        biomePalette = new ArrayList<>(other.biomePalette);
        markChanged();
        setDirty();
    }

    public int[] getStates() {
        return states;
    }

    public long[] getPositions() {
        return positions;
    }
}
