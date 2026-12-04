package mod.syconn.accuratemaps.platform.fabric;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import mod.syconn.accuratemaps.util.AdditionalMapColor;
import mod.syconn.accuratemaps.util.AdditionalMapData;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * /accuratemaps upgrade|restore: gives an already-locked map its accurate colors by rescanning the
 * loaded terrain under it. Only this mod's data is written, never the vanilla map colors, and a pixel is
 * only filled when the block found still has the map color the locked map recorded.
 */
public class MapUpgrade {

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(
                Commands.literal("accuratemaps").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("upgrade").executes(MapUpgrade::upgrade))
                        .then(Commands.literal("restore").executes(MapUpgrade::restore))));
    }

    /** World X/Z of a map pixel's first block; plain int division, exactly as vanilla MapItem.update does it. */
    static int blockOrigin(int center, int pixel, int scale) {
        int blocksPerPixel = 1 << scale;
        return (center / blocksPerPixel + pixel - 64) * blocksPerPixel;
    }

    /** MapColor id a locked map recorded for a pixel; 0 means unexplored. */
    static int recordedColorId(byte stored) {
        return (stored & 0xFF) >> 2;
    }

    private static MapId heldMap(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var stack = player.getMainHandItem().is(Items.FILLED_MAP) ? player.getMainHandItem() : player.getOffhandItem();
        return stack.get(DataComponents.MAP_ID);
    }

    private static int restore(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var source = ctx.getSource();
        var id = heldMap(source);
        if (id == null) return fail(source, "Hold a filled map.");
        var storage = source.getServer().overworld().getDataStorage();
        var backup = storage.get(AdditionalMapData.backupType(id));
        if (backup == null) return fail(source, "No backup exists for this map.");
        var current = storage.computeIfAbsent(AdditionalMapData.type(id));
        current.copyFrom(backup);
        push(source, id, current);
        return ok(source, "Restored the backup for map " + id.key() + ".");
    }

    private static int upgrade(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var source = ctx.getSource();
        var id = heldMap(source);
        if (id == null) return fail(source, "Hold a filled map.");
        var server = source.getServer();
        var data = server.overworld().getMapData(id);
        if (data == null) return fail(source, "Map data not found.");
        var storage = server.overworld().getDataStorage();
        var current = storage.computeIfAbsent(AdditionalMapData.type(id));

        if (!data.locked) return fail(source, "Only locked maps need this; hold an unlocked map and it updates itself.");
        var level = server.getLevel(data.dimension);
        if (level == null || level.dimensionType().hasCeiling()) return fail(source, "This map's dimension can't be rescanned.");

        // Keep the first snapshot only, so running upgrade again can't overwrite the original state.
        var backupType = AdditionalMapData.backupType(id);
        if (storage.get(backupType) == null) storage.computeIfAbsent(backupType).copyFrom(current);

        int filled = 0, unloaded = 0, mismatched = 0;
        for (int pz = 0; pz < 128; pz++) {
            for (int px = 0; px < 128; px++) {
                int expected = recordedColorId(data.colors[px + pz * 128]);
                if (expected == 0) continue;
                if (!isLoaded(level, data.centerX, data.centerZ, data.scale, px, pz)) { unloaded++; continue; }
                var result = sample(level, data.centerX, data.centerZ, data.scale, px, pz, expected);
                if (result == null) mismatched++;
                else { current.setBlock(px, pz, result); filled++; }
            }
        }
        push(source, id, current);
        return ok(source, "Map " + id.key() + ": " + filled + " pixels filled, " + unloaded + " in unloaded chunks, " + mismatched
                + " changed since the map was made. Re-run near the unloaded parts; '/accuratemaps restore' undoes it.");
    }

    private static boolean isLoaded(ServerLevel level, int centerX, int centerZ, int scale, int px, int pz) {
        var chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(blockOrigin(centerX, px, scale)), SectionPos.blockToSectionCoord(blockOrigin(centerZ, pz, scale)));
        return chunk != null && !chunk.isEmpty();
    }

    /** Mirrors vanilla's per-pixel scan (chunk must be loaded); null if the block found no longer has the recorded color. */
    private static AdditionalMapColor sample(ServerLevel level, int centerX, int centerZ, int scale, int px, int pz, int expected) {
        int blocksPerPixel = 1 << scale;
        int x0 = blockOrigin(centerX, px, scale), z0 = blockOrigin(centerZ, pz, scale);
        var chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(x0), SectionPos.blockToSectionCoord(z0));

        var counts = new LinkedHashMap<Integer, Integer>();
        var samples = new LinkedHashMap<Integer, AdditionalMapColor>();
        var pos = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < blocksPerPixel; dx++) {
            for (int dz = 0; dz < blocksPerPixel; dz++) {
                pos.set(x0 + dx, 0, z0 + dz);
                int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) + 1;
                BlockState state;
                do {
                    pos.setY(--y);
                    state = chunk.getBlockState(pos);
                } while (state.getMapColor(level, pos) == MapColor.NONE && y > level.getMinY());
                var fluid = state.getFluidState();
                if (!fluid.isEmpty() && !state.isFaceSturdy(level, pos, Direction.UP)) state = fluid.createLegacyBlock();
                int colorId = state.getMapColor(level, pos).id;
                counts.merge(colorId, 1, Integer::sum);
                samples.put(colorId, new AdditionalMapColor(Block.getId(state), pos.asLong()));
            }
        }
        int best = Collections.max(counts.entrySet(), Map.Entry.comparingByValue()).getKey();
        return best == expected ? samples.get(best) : null;
    }

    // Locked maps never send map packets, so push the new data to everyone who can receive it.
    private static void push(CommandSourceStack source, MapId id, AdditionalMapData data) {
        for (var p : source.getServer().getPlayerList().getPlayers())
            if (ServerPlayNetworking.canSend(p, FabricAccurateMaps.ReceiveMap.TYPE))
                ServerPlayNetworking.send(p, new FabricAccurateMaps.ReceiveMap(id, data));
    }

    private static int ok(CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal(message), true);
        return 1;
    }

    private static int fail(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal(message));
        return 0;
    }
}
