package dev.worldgen.lithostitched.api.worldgen.placementcondition;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.worldgen.lithostitched.api.registry.LithostitchedRegistries;
import dev.worldgen.lithostitched.impl.worldgen.placementcondition.AllOfPlacementCondition;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.function.Function;

/**
 * The interface used for placement conditions.
 * <p>
 * Placement conditions can be applied to both structures and features, giving them additional conditions such as restricting to biomes and density function outputs.
 */
public interface PlacementCondition {
    @SuppressWarnings("unchecked")
    Codec<PlacementCondition> BASE_CODEC = Codec.lazyInitialized(() -> {
        var registry = BuiltInRegistries.REGISTRY.getOptional(LithostitchedRegistries.PLACEMENT_CONDITION_TYPE.identifier());
        if (registry.isEmpty()) throw new NullPointerException("Placement condition registry does not exist yet!");
        return ((Registry<MapCodec<? extends PlacementCondition>>) registry.get()).byNameCodec();
    }).dispatch(PlacementCondition::codec, Function.identity());

    Codec<PlacementCondition> CODEC = Codec.withAlternative(BASE_CODEC, BASE_CODEC.listOf(), AllOfPlacementCondition::new);

    boolean test(Context context, BlockPos pos);

    default boolean test(Structure.GenerationContext context, BlockPos pos) {
        return this.test(Context.create(context), pos);
    }

    default boolean test(PlacementContext context, BlockPos pos) {
        return this.test(Context.create(context), pos);
    }

    MapCodec<? extends PlacementCondition> codec();

    record Context(HolderGetter.Provider registries, ChunkGenerator generator, LevelHeightAccessor heightAccessor, RandomState randomState, Either<BiomeResolver, NoiseBiomeResolver> biomeResolver, long seed) {
        private static Context create(Structure.GenerationContext context) {
            return new Context(context.registryAccess(), context.chunkGenerator(), context.heightAccessor(), context.randomState(), Either.right(context.noiseBiomeResolver()), context.seed());
        }

        private static Context create(PlacementContext context) {
            WorldGenLevel level = context.level();
	        ServerChunkCache chunkSource = level.getLevel().getChunkSource();
            RandomState randomState = chunkSource.randomState();
            return new Context(level.registryAccess(), context.generator(), level, randomState, Either.left(level.getLevel()), level.getSeed());
        }
		
		public Holder<Biome> getBiome(BlockPos pos) {
			return this.biomeResolver.map(
				resolver -> resolver.getBiome(pos),
				resolver -> resolver.getNoiseBiome(
					SectionPos.blockToSectionCoord(pos.getX()),
					SectionPos.blockToSectionCoord(pos.getY()),
					SectionPos.blockToSectionCoord(pos.getZ())
				)
			);
		}
    }
}
