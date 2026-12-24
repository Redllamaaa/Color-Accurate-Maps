package mod.syconn.accuratemaps.platform.fabric;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import mod.syconn.accuratemaps.util.AdditionalMapColor;
import mod.syconn.accuratemaps.util.AdditionalMapData;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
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
                Commands.literal("accuratemaps").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("upgrade").executes(MapUpgrade::upgrade))
                        .then(Commands.literal("restore").executes(MapUpgrade::restore))
                        .then(Commands.literal("vanilla").executes(ctx -> setVanilla(ctx, true)))
                        .then(Commands.literal("biome").executes(ctx -> setVanilla(ctx, false)))));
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

    /** Only switches what is shown: never scans, so a locked map still needs upgrade to get colors it never recorded. */
    private static int setVanilla(CommandContext<CommandSourceStack> ctx, boolean vanilla) throws CommandSyntaxException {
        var source = ctx.getSource();
        var id = heldMap(source);
        if (id == null) return fail(source, "Hold a filled map.");
        var overworld = source.getServer().overworld();
        if (overworld.getMapData(id) == null) return fail(source, "Map data not found.");
        var data = overworld.getDataStorage().computeIfAbsent(AdditionalMapData.type(id));
        data.setVanilla(vanilla);
        if (!vanilla && Arrays.stream(data.getStates()).allMatch(state -> state == 0))
            return ok(source, "Map " + id.id() + " will show biome colors, but none are recorded yet. Hold it in its area, or run '/accuratemaps upgrade' there if it's locked.");
        return ok(source, "Map " + id.id() + " and all its copies now show " + (vanilla
                ? "vanilla colors. '/accuratemaps biome' switches back." : "biome colors. '/accuratemaps vanilla' switches back."));
    }

    private static String vanillaNote(AdditionalMapData data) {
        return data.isVanilla() ? " It's set to vanilla colors, so this won't show until you run '/accuratemaps biome'." : "";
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
        return ok(source, "Restored the backup for map " + id.id() + "." + vanillaNote(current));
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
                int x0 = blockOrigin(data.centerX, px, data.scale), z0 = blockOrigin(data.centerZ, pz, data.scale);
                var chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(x0), SectionPos.blockToSectionCoord(z0));
                if (chunk == null || chunk.isEmpty()) { unloaded++; continue; }
                var result = sample(level, chunk, x0, z0, data.scale, expected);
                if (result == null) mismatched++;
                else { current.setBlock(px, pz, result, level.getBiome(BlockPos.of(result.pos())).unwrapKey().map(ResourceKey::identifier).orElse(null)); filled++; }
            }
        }
        current.markChanged();
        return ok(source, "Map " + id.id() + ": " + filled + " pixels filled, " + unloaded + " in unloaded chunks, " + mismatched
                + " changed since the map was made. Re-run near the unloaded parts; '/accuratemaps restore' undoes it." + vanillaNote(current));
    }

    /** Mirrors vanilla's per-pixel scan (chunk must be loaded); null if the block found no longer has the recorded color. */
    private static AdditionalMapColor sample(ServerLevel level, LevelChunk chunk, int x0, int z0, int scale, int expected) {
        int blocksPerPixel = 1 << scale;

        var counts = new LinkedHashMap<Integer, Integer>();
        var samples = new HashMap<Integer, AdditionalMapColor>();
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

    private static int ok(CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal(message), true);
        return 1;
    }

    private static int fail(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal(message));
        return 0;
    }
}
