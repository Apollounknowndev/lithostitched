package dev.worldgen.lithostitched.mixin.common.timeline;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.worldgen.lithostitched.impl.duck.BiomeWeightingDuck;
import it.unimi.dsi.fastutil.objects.Reference2DoubleArrayMap;
import net.minecraft.core.Holder;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.attribute.SpatialAttributeInterpolator;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpatialAttributeInterpolator.class)
public class SpatialAttributeInterpolatorMixin implements BiomeWeightingDuck {
	@Unique
	private final Reference2DoubleArrayMap<Holder<Biome>> weightsByBiome = new Reference2DoubleArrayMap<>();
	
	@Override
	public void lithostitched$clear() {
		this.weightsByBiome.clear();
	}
	
	@Override
	public void lithostitched$accumulate(double weight, Holder<Biome> biome) {
		this.weightsByBiome.mergeDouble(biome, weight, Double::sum);
	}
	
	@Override
	public Reference2DoubleArrayMap<Holder<Biome>> lithostitched$getWeights() {
		return this.weightsByBiome;
	}
	
	@WrapOperation(
		method = "lambda$sampleBiomes$0",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/attribute/SpatialAttributeInterpolator;accumulate(DLnet/minecraft/world/attribute/EnvironmentAttributeMap;)Lnet/minecraft/world/attribute/SpatialAttributeInterpolator;"
		)
	)
	private SpatialAttributeInterpolator collectTimelineWeights(SpatialAttributeInterpolator instance, double weight, EnvironmentAttributeMap attributes, Operation<SpatialAttributeInterpolator> operation, @Local(ordinal = 0) Holder<Biome> biome) {
		this.lithostitched$accumulate(weight, biome);
		return operation.call(instance, weight, attributes);
	}
}
