package mod.syconn.accuratemaps.client;

import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.Map;

/** Answers every tint lookup with one known biome, so map colors don't depend on which chunks the client has loaded. */
record FixedBiomeTintGetter(Biome biome, Map<ColorResolver, Integer> known) implements BlockAndTintGetter {

    private static final Map<ColorResolver, Integer> VANILLA_PLAINS = Map.of(
            BiomeColors.GRASS_COLOR_RESOLVER, 0x91BD59,
            BiomeColors.FOLIAGE_COLOR_RESOLVER, 0x77AB2F,
            BiomeColors.DRY_FOLIAGE_COLOR_RESOLVER, 0xA37546,
            BiomeColors.WATER_COLOR_RESOLVER, 0x3F76E4);

    FixedBiomeTintGetter(Biome biome) {
        this(biome, Map.of());
    }

    /** Plains as it is without any packs, so packs that recolor plains show on maps. Tints added by mods come from the loaded biome. */
    static FixedBiomeTintGetter vanillaPlains(Biome plains) {
        return new FixedBiomeTintGetter(plains, VANILLA_PLAINS);
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        var color = known.get(resolver);
        return color != null ? color : resolver.getColor(biome, pos.getX(), pos.getZ());
    }

    @Override
    public CardinalLighting cardinalLighting() {
        return CardinalLighting.DEFAULT;
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return LevelLightEngine.EMPTY;
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return null;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return Blocks.AIR.defaultBlockState();
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return Fluids.EMPTY.defaultFluidState();
    }

    @Override
    public int getHeight() {
        return 0;
    }

    @Override
    public int getMinY() {
        return 0;
    }
}
