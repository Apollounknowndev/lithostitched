package dev.worldgen.lithostitched.api.worldgen.densityfunction;

import dev.worldgen.lithostitched.api.worldgen.densityfunction.cellular.ReturnType;
import dev.worldgen.lithostitched.api.worldgen.densityfunction.fastnoise.FastNoiseConfig;
import dev.worldgen.lithostitched.impl.worldgen.densityfunction.*;
import dev.worldgen.lithostitched.impl.worldgen.densityfunction.CellularDensityFunction.GridDimensions;
import dev.worldgen.lithostitched.impl.worldgen.densityfunction.marker.*;
import net.minecraft.core.Holder;
import net.minecraft.util.InclusiveRange;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.DistanceMetric;

import java.util.Optional;

public interface LithostitchedDensityFunctions {
	static DensityFunction cos(DensityFunction input) {
		return new CosFunction(input);
	}
	
	static DensityFunction shift(DensityFunction input, DensityFunction shiftX, DensityFunction shiftY, DensityFunction shiftZ) {
		return new ShiftFunction(input, shiftX, shiftY, shiftZ);
	}
	
	static DensityFunction sin(DensityFunction input) {
		return new SinFunction(input);
	}
	
	static DensityFunction atan2(DensityFunction left, DensityFunction right) {
		return new Atan2Function(left, right);
	}
	
	static DensityFunction remainder(DensityFunction left, DensityFunction right) {
		return new RemainderFunction(left, right);
	}
	
	static DensityFunction cellular2d(int gridSize, DistanceMetric metric, float jitter, ReturnType returnType, int salt) {
		return new CellularDensityFunction(Optional.empty(), new GridDimensions(gridSize, 0), metric, jitter, returnType, salt);
	}
	
	static DensityFunction cellular2d(DensityFunction condition, float minValue, float maxValue, float fallback, int gridSize, DistanceMetric metric, float jitter, ReturnType returnType, int salt) {
		return new CellularDensityFunction(Optional.of(new CellularDensityFunction.CellCondition(condition, new InclusiveRange<>(minValue, maxValue), fallback)), new GridDimensions(gridSize, 0), metric, jitter, returnType, salt);
	}
	
	static DensityFunction cellular3d(int gridSizeXZ, int gridSizeY, DistanceMetric metric, float jitter, ReturnType returnType, int salt) {
		return new CellularDensityFunction(Optional.empty(), new GridDimensions(gridSizeXZ, gridSizeY), metric, jitter, returnType, salt);
	}
	
	static DensityFunction cellular3d(DensityFunction condition, float minValue, float maxValue, float fallback, int gridSizeXZ, int gridSizeY, DistanceMetric metric, float jitter, ReturnType returnType, int salt) {
		return new CellularDensityFunction(Optional.of(new CellularDensityFunction.CellCondition(condition, new InclusiveRange<>(minValue, maxValue), fallback)), new GridDimensions(gridSizeXZ, gridSizeY), metric, jitter, returnType, salt);
	}
	
	static DensityFunction fastNoise(Holder<FastNoiseConfig> config, double xzScale, double yScale) {
		return new FastNoiseFunction(config, xzScale, yScale, DensityFunctions.zero(), DensityFunctions.zero(), DensityFunctions.zero());
	}
	
	static DensityFunction fastNoise(Holder<FastNoiseConfig> config, double xzScale, double yScale, DensityFunction shiftX, DensityFunction shiftY, DensityFunction shiftZ) {
		return new FastNoiseFunction(config, xzScale, yScale, shiftX, shiftY, shiftZ);
	}
	
	static DensityFunction wrappedMarker() {
		return new WrappedMarkerFunction();
	}
	
	static DensityFunction originalMarker() {
		return new OriginalMarkerFunction();
	}
	
	static DensityFunction absoluteAnchor(DensityFunction input) {
		return new AnchoredFunction(AnchoredFunction.Anchor.ABSOLUTE, false, input);
	}
	
	static DensityFunction relativeAnchor(DensityFunction input) {
		return new AnchoredFunction(AnchoredFunction.Anchor.RELATIVE, false, input);
	}
}
