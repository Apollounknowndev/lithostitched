package dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.worldgen.lithostitched.impl.Lithostitched;
import dev.worldgen.lithostitched.api.worldgen.biomeinjector.BiomeInjector;
import dev.worldgen.lithostitched.impl.platform.LithostitchedPlatform;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.*;
import dev.worldgen.lithostitched.mixin.common.MultiNoiseBiomeSourceAccessor;
import dev.worldgen.lithostitched.mixin.common.mnbs.ParameterListAccessor;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.region.Region;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.region.RegionManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.biome.Climate.Sampler;
import net.minecraft.world.level.biome.Climate.TargetPoint;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.*;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Stream;

public class InjectorBiomeSource extends BiomeSource implements Cloneable {
	// When encoding, store the delegate
	// When decoding, ignore the Lithostitched source and directly return the delegate
	public static final MapCodec<BiomeSource> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		BiomeSource.CODEC.fieldOf("delegate").forGetter(InjectorBiomeSource::getRootSource)
	).apply(i, Function.identity()));
	
	private final BiomeSource directDelegate;
	private final BiomeSource rootDelegate;
	
	private final Map<MapCodec<? extends BiomeInjector>, List<BiomeInjector>> injectorsByType = new HashMap<>();
	private Set<DensityFunction> densityFunctions = new HashSet<>();
	private List<Holder<Biome>> possibleBiomes = new ArrayList<>();
	private List<Holder<Biome>> replacedBiomes = new ArrayList<>();
	private RegionManager regionManager;
	private RandomState randomState;
	
	public InjectorBiomeSource(BiomeSource directDelegate) {
		this.directDelegate = directDelegate;
		this.rootDelegate = getRootSource(directDelegate);
	}
	
	public BiomeSource rootDelegate() {
		return this.rootDelegate;
	}
	
	public BiomeSource directDelegate() {
		return this.directDelegate;
	}
	
	public void applyInjectors(Map<Identifier, BiomeInjector> injectors, Optional<DensityFunction> regionFunction, Map<ResourceKey<Region>, Region> regions, RandomState randomState) {
		this.possibleBiomes = new ArrayList<>();
		this.randomState = randomState;
		
		injectors.values().forEach(injector -> {
			//injector.mapAll(noiseHelper);
			
			List<BiomeInjector> byType = this.injectorsByType.getOrDefault(injector.codec(), new ArrayList<>());
			byType.add(injector);
			this.injectorsByType.put(injector.codec(), byType);
			
			this.possibleBiomes.addAll(injector.possibleBiomes());
			if (injector instanceof ReplaceFully replaceFully) {
				this.replacedBiomes.addAll(replaceFully.targets().stream().toList());
			}
			if (injector instanceof ParameterMapHolder mapHolder) {
				ParameterMap parameters = mapHolder.parameters();
				this.densityFunctions.addAll(parameters.getDensityFunctions());
			}
		});
		
		for (List<BiomeInjector> byType : this.injectorsByType.values()) {
			byType.sort(Comparator.comparingInt(BiomeInjector::priority));
		}
		
		if (!(this.rootDelegate instanceof MultiNoiseBiomeSource multiNoise)) {
			Lithostitched.debug("Biome source is not a MultiNoiseBiomeSource instance, got {}. add_points injectors will not run.", this.rootDelegate.getClass().getSimpleName());
			this.regionManager = new RegionManager(regionFunction, regions, this.directDelegate.possibleBiomes());
			this.regionManager.getRegionFunction().ifPresent(this.densityFunctions::add);
			return;
		}
		
		var accessor = (MultiNoiseBiomeSourceAccessor) multiNoise;
		Optional<Climate.ParameterList<Holder<Biome>>> left = accessor.getParameters().left();
		Optional<Holder<MultiNoiseBiomeSourceParameterList>> right = accessor.getParameters().right();
		
		ArrayList<Pair<Climate.ParameterPoint, Holder<Biome>>> modifiedParameters = new ArrayList<>(left.orElseGet(() -> right.get().value().parameters()).values());
		AddPoints.apply(modifiedParameters, this.injectorsByType.getOrDefault(AddPoints.CODEC, new ArrayList<>()));
		
		if (left.isPresent()) {
			updateParameters(left.get(), modifiedParameters);
		} else {
			updateParameters(right.get().value().parameters(), modifiedParameters);
		}
		
		// Calling `directDelegate.possibleBiomes()` will trigger Biolith's point injection,
		// at which point Lithostitched's point injections won't work.
		this.regionManager = new RegionManager(regionFunction, regions, this.directDelegate.possibleBiomes());
		this.regionManager.getRegionFunction().ifPresent(this.densityFunctions::add);
	}
	
	private static void updateParameters(Climate.ParameterList<Holder<Biome>> original, List<Pair<Climate.ParameterPoint, Holder<Biome>>> modifiedParameters) {
		var parameterListAccessor = (ParameterListAccessor<Holder<Biome>>) original;
		parameterListAccessor.lithostitched$setValues(modifiedParameters);
		var rtree = Climate.RTree.create(modifiedParameters);
		parameterListAccessor.lithostitched$index(rtree);
		
		if (LithostitchedPlatform.isModLoaded("terrablender")) {
			// AI Disclosure: I used AI to write the code in this try/catch block. The rest of the code in this class (and the mod at large) was human-written.
			try {
				Field field1 = original.getClass().getDeclaredField("uniqueTrees");
				field1.setAccessible(true);
				Object[] uniqueTrees = (Object[]) field1.get(original);
				
				Object originalTree = uniqueTrees[0];
				
				Class<?>[] entryComponents = Arrays.stream(originalTree.getClass().getRecordComponents()).map(RecordComponent::getType).toArray(Class<?>[]::new);
				
				Constructor<?> entryConstructor = originalTree.getClass().getDeclaredConstructor(entryComponents);
				entryConstructor.setAccessible(true);

				Object[] entryArguments = Arrays.stream(originalTree.getClass().getRecordComponents()).map(rc -> {
					try {
						Method accessor = rc.getAccessor();
						return rc.getName().equals("tree") ? rtree : accessor.invoke(originalTree);
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
				}).toArray();
				
				uniqueTrees[0] = entryConstructor.newInstance(entryArguments);
				
			} catch (Exception ignored) {
			}
		}
	}
	
	@Override
	public MapCodec<? extends BiomeSource> codec() {
		return CODEC;
	}
	
	@Override
	protected Stream<Holder<Biome>> collectPossibleBiomes() {
		return Stream.concat(this.directDelegate.possibleBiomes().stream(), this.possibleBiomes.stream()).filter(
			biome -> !this.replacedBiomes.contains(biome)
		);
	}
	
	@Override
	public BiomeResolver createResolverForChunk(@Nullable Sampler sampler, int minQuartX, int minQuartY, int minQuartZ, int quartSizeX, int quartSizeY, int quartSizeZ) {
		BiomeResolver baseResolver = this.directDelegate.createResolverForChunk(sampler, minQuartX, minQuartY, minQuartZ, quartSizeX, quartSizeY, quartSizeZ);
		if (this.injectorsByType.isEmpty() || sampler == null) {
			return baseResolver;
		}
		DensitySamplerSet samplers = this.randomState.samplersWithContext(SamplerContext.builder().enableCaches().build());
		DensityVolume volume = new DensityVolume(quartSizeX, quartSizeY, quartSizeZ, QuartPos.toBlock(minQuartX), QuartPos.toBlock(minQuartY), QuartPos.toBlock(minQuartZ), 4, 4, 4);
		Map<DensityFunction, DensityGetter> densities = getDensitiesInChunk(samplers, volume);
		return (quartX, quartY, quartZ) -> this.getNoiseBiome(quartX, quartY, quartZ, baseResolver, sampler, densities);
	}
	
	@Override
	public BiomeResolver createResolver(@Nullable Sampler sampler) {
		BiomeResolver baseResolver = this.directDelegate.createResolver(sampler);
		if (this.injectorsByType.isEmpty() || sampler == null) {
			return baseResolver;
		}
		DensitySamplerSet samplers = this.randomState.samplersWithContext(SamplerContext.builder().enableCaches().build());
		return (x, y, z) -> this.getNoiseBiome(x, y, z, baseResolver, sampler, getDensitiesInChunk(samplers, null));
	}
	
	public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ, BiomeResolver baseResolver, @Nullable Sampler climate, Map<DensityFunction, DensityGetter> densityGetters) {
		if (this.injectorsByType.isEmpty() || climate == null) {
			return baseResolver.getNoiseBiome(quartX, quartY, quartZ);
		}
		
		int blockX = QuartPos.toBlock(quartX);
		int blockY = QuartPos.toBlock(quartY);
		int blockZ = QuartPos.toBlock(quartZ);
		TargetPoint point = climate.sample(quartX, quartY, quartZ);
		
		Holder<Biome> biome = baseResolver.getNoiseBiome(quartX, quartY, quartZ);
		ResourceKey<Region> currentRegion = this.regionManager.getRegion(blockX, blockY, blockZ, densityGetters, biome);
		
		if (this.injectorsByType.containsKey(ForcePlacement.CODEC)) {
			for (BiomeInjector injector : this.injectorsByType.getOrDefault(ForcePlacement.CODEC, List.of())) {
				ForcePlacement forcePlacement = (ForcePlacement) injector;
				if (forcePlacement.matches(blockX, blockY, blockZ, densityGetters, point, currentRegion)) {
					return forcePlacement.biome();
				}
			}
		}
		
		if (this.injectorsByType.containsKey(DispatchAlternateLayout.CODEC)) {
			for (BiomeInjector injector : this.injectorsByType.getOrDefault(DispatchAlternateLayout.CODEC, List.of())) {
				DispatchAlternateLayout alternateLayout = (DispatchAlternateLayout) injector;
				if (alternateLayout.matches(blockX, blockY, blockZ, densityGetters, point, currentRegion)) {
					biome = alternateLayout.points().findValue(point);
					break;
				}
			}
		}
		
		for (BiomeInjector injector : this.injectorsByType.getOrDefault(ReplacePartially.CODEC, List.of())) {
			ReplacePartially replacePartially = (ReplacePartially) injector;
			if (replacePartially.matches(blockX, blockY, blockZ, densityGetters, point, biome, currentRegion)) {
				biome = replacePartially.replacement();
				break;
			}
		}
		
		if (this.replacedBiomes.contains(biome)) {
			for (BiomeInjector injector : this.injectorsByType.getOrDefault(ReplaceFully.CODEC, List.of())) {
				ReplaceFully replaceFully = (ReplaceFully) injector;
				if (replaceFully.targets().contains(biome)) {
					return replaceFully.replacement();
				}
			}
		}
		
		return biome;
	}
	
	public Map<DensityFunction, DensityGetter> getDensitiesInChunk(DensitySamplerSet samplers, @Nullable DensityVolume volume) {
		Map<DensityFunction, DensityGetter> map = new HashMap<>();
		
		for (DensityFunction function : this.densityFunctions) {
			DensitySampler.Bound sampler = samplers.get(function);
			if (volume != null) {
				DensityBuffer buffer = DensityBuffer.createUnpooled(volume.size());
				sampler.sampleVolume(buffer, volume);
				map.put(function, (blockX, blockY, blockZ) -> {
					int index = volume.indexOfBlock(blockX, blockY, blockZ);
					return index == -1 ? sampler.sampleValue(blockX, blockY, blockZ) : buffer.get(index);
				});
			} else {
				map.put(function, sampler::sampleValue);
			}
		}
		
		return map;
	}
	
	public interface DensityGetter {
		float get(int blockX, int blockY, int blockZ);
	}
	
	@Override
	public void addDebugInfo(List<String> lines, BlockPos pos, Sampler sampler) {
		this.directDelegate.addDebugInfo(lines, pos, sampler);
	}
	
	public String getRegionLine(DensitySamplerSet samplers, Sampler climate, BlockPos pos) {
		int quartX = QuartPos.fromBlock(pos.getX());
		int quartY = QuartPos.fromBlock(pos.getY());
		int quartZ = QuartPos.fromBlock(pos.getZ());
		Holder<Biome> biome = this.directDelegate.createResolver(climate).getNoiseBiome(quartX, quartY, quartZ);
		
		var densities = getDensitiesInChunk(samplers, null);
		
		Identifier region = this.regionManager.getRegion(pos.getX(), pos.getY(), pos.getZ(), densities, biome).identifier();
		int rawValue = this.regionManager.getRegionValue(pos.getX(), pos.getY(), pos.getZ(), densities, biome);
		
		return String.format("Region: %s (Raw value: %s)", region, rawValue);
	}
	
	private static BiomeSource getRootSource(BiomeSource currentSource) {
		if (currentSource instanceof InjectorBiomeSource injector) {
			return getRootSource(injector.directDelegate);
		}
		// Blueprint compatibility without Blueprint dependency. Yeah...
		if (instanceOfBlueprintSource(currentSource)) {
			try {
				Field field = currentSource.getClass().getDeclaredField("originalSource");
				field.setAccessible(true);
				BiomeSource delegate = (BiomeSource) field.get(currentSource);
				return getRootSource(delegate);
			} catch (NoSuchFieldException | IllegalAccessException e) {
				throw new RuntimeException(e);
			}
		}
		return currentSource;
	}
	
	private static boolean instanceOfBlueprintSource(BiomeSource source) {
		return source.getClass().getSimpleName().equals("ModdedBiomeSource");
	}
	
	@Override
	public InjectorBiomeSource clone() {
		try {
			return (InjectorBiomeSource) super.clone();
		} catch (CloneNotSupportedException e) {
			throw new AssertionError();
		}
	}
}
