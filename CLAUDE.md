# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

"Color Accurate Maps" (`accuratemaps`): a Minecraft mod that keeps the vanilla `MapColor` look on map items but gives grass, foliage and water their real biome colors. It's a Java port of lucaargolo's Accurate Maps and is MPL-2.0 (keep the license header on files derived from it).

## Build / run / test

The Gradle wrapper isn't executable in this checkout, so run it as `sh ./gradlew …` (or `chmod +x gradlew`). It needs JDK 25 (toolchain).

```bash
sh ./gradlew :26.4-fabric:build
```
```bash
sh ./gradlew :26.4-fabric:test
```
```bash
sh ./gradlew :26.4-fabric:test --tests 'mod.syconn.accuratemaps.util.AdditionalMapDataTest'
```
```bash
sh ./gradlew :26.4-fabric:runClient
```

`runActive`, `runActiveServer`, `chiseledBuild`, `chiseledTest`, and `chiseledPublishMods` (Modrinth/CurseForge) also exist; the `chiseled*` tasks run across every configured version. Tests are JUnit 5 in `src/test` and can only touch classes that don't need a bootstrapped game.

## Multi-version setup (Stonecutter + Stonecraft)

- One shared source tree in `src/`; Stonecutter generates per-version projects under `versions/<mc>-<loader>/` (gitignored). The version list is in `settings.gradle.kts` and currently holds only `26.4-fabric`. Dependency versions come from `versions/dependencies/<mc>.properties`; mod metadata comes from `gradle.properties` (`mod.*`) and is expanded into `fabric.mod.json`.
- The sources contain no `//?` version conditionals now; the older 1.20.1/1.21.1/26.1/26.2/26.3 targets were removed (they're in git history). To re-add a target, restore them from history.
- `stonecutter.gradle.kts` contains `stonecutter active "…" /* [SC] DO NOT EDIT */`. Leave that line alone.

## Architecture (data flow)

The server records which block produced each map pixel. The client fetches that record and recolors the map texture itself.

1. **Server sampling**: `mixin/MapItemMixin` hooks `MapItem.update`. It uses MixinExtras `@WrapOperation`: it captures the `BlockState` and position behind each `getMapColor` call in a thread-local, then writes the matching sample into `AdditionalMapData` when `updateColor` fires. `inventoryTick` loads the per-map `AdditionalMapData` from the overworld's data storage (`accuratemaps:accurate_map_<id>`).
2. **`util/AdditionalMapData`** is a `SavedData` holding two 128×128 arrays: block-state IDs and packed `BlockPos` longs. It also records each pixel's biome (a small palette of biome ids plus one byte per pixel, 0 = unknown) so tints don't depend on which chunks the client has loaded; the client tints through `FixedBiomeTintGetter` and only falls back to the live world when the biome is unknown (data saved before this existed). Its `CODEC` is used both for saving and as the network payload codec.
3. **Networking** (`platform/fabric/FabricAccurateMaps`): the client sends a `RequestMap` payload and the server replies with `ReceiveMap(mapId, data)`. `FabricClientAccurateMaps` sends requests when vanilla map packets arrive (`ClientPacketListenerMixin`) and when a map texture is created (`MapInstanceMixin`), at most once every 20 ticks per map. The server also sends the data by itself, at most once a second, to everyone carrying a map where a pixel's block or biome just changed (`MapItemMixin.accuratemaps$resendChanges`); block-state changes such as growing crops don't count, since they can't show on the map. Without that, a map explored before the mod was installed stays vanilla, because its vanilla colors never change and so the client never asks. Always send through `FabricAccurateMaps.send`, which copies the data first: packets are encoded on the network thread. The mod has to be installed on the server for any of this to work.
4. **Rendering**: vanilla draws and uploads the map itself. When additional data exists for that map, `MapInstanceMixin` passes the finished image to `ClientAccurateMaps.recolor` just before the upload (don't cancel the method: other mods hook the upload). Every pixel starts from its vanilla `MapColor` and brightness. `GRASS` and `PLANT` pixels move by how far the block's tint differs from the same tint in plains, so plains (and constant tints like spruce) look exactly like vanilla. `WATER` pixels show the biome's water color, unless it equals plains' water. Everything else, and any pixel whose recorded block no longer matches the map's color, stays vanilla.
   Water goes through `BiomeColors` directly: the water block's own tint source only tints particles, and its in-world color is always white.

Client-only mixins go in the `client` array of `accuratemaps.mixins.json`. The client mixins currently import the Fabric platform classes directly, so a NeoForge target would need its own platform layer.

Only an unlocked map in a player's hand is ever recorded, because vanilla only calls `MapItem.update` then. Item frames never record, and locked maps must only change through the command below.

`platform/fabric/MapUpgrade` registers `/accuratemaps upgrade|restore` (op-only). It rescans loaded terrain under a held *locked* map and writes only `AdditionalMapData` (never vanilla colors), keeping a pixel only if the block's `MapColor` matches what the map recorded. The first run snapshots the data to `accurate_map_<id>_backup`; `restore` copies it back. Its pixel-to-world math must stay identical to vanilla `MapItem.update` (plain int division).
