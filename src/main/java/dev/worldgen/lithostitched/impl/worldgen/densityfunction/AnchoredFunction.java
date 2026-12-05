package dev.worldgen.lithostitched.impl.worldgen.densityfunction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.worldgen.lithostitched.impl.Lithostitched;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Interval;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.context.ContextKey;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.level.levelgen.densityfunction.*;

public record AnchoredFunction(Anchor anchor, boolean sampleOnce, DensityFunction input) implements DensityFunction {
	private static final int ONE_MILLION = 1000000;
	
	public static final ContextKey<Vec3i> ABSOLUTE_POS = new ContextKey<>(Lithostitched.id("absolute_pos"));
	public static final ContextKey<Vec3i> RELATIVE_POS = new ContextKey<>(Lithostitched.id("relative_pos"));
	public static final ContextKey<Vec3i> RANDOM_SALTED_POS = new ContextKey<>(Lithostitched.id("random_salted_pos"));
	
	public static final MapCodec<AnchoredFunction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		Anchor.CODEC.fieldOf("anchor").forGetter(AnchoredFunction::anchor),
		Codec.BOOL.optionalFieldOf("sample_once", false).forGetter(AnchoredFunction::sampleOnce),
		DensityFunction.CODEC.fieldOf("input").forGetter(AnchoredFunction::input)
	).apply(i, AnchoredFunction::new));
	
	public static ContextMap buildContext(Vec3i absolute, Vec3i relative, RandomSource random) {
		return ContextMap.builder()
			.set(AnchoredFunction.ABSOLUTE_POS, absolute)
			.set(AnchoredFunction.RELATIVE_POS, relative)
			.set(RANDOM_SALTED_POS, new Vec3i(
				random.nextIntBetweenInclusive(-ONE_MILLION, ONE_MILLION),
				random.nextIntBetweenInclusive(-ONE_MILLION, ONE_MILLION),
				random.nextIntBetweenInclusive(-ONE_MILLION, ONE_MILLION)
			))
			.build();
	}
	
	@Override
	public DensitySampler compileSampler(CompileContext context) {
		if (this.sampleOnce) {
			return new AnchoredFunction.SingleSampler(this.anchor.key, this.input.compileSampler(context));
		}
		return new AnchoredFunction.FullSampler(this.anchor.key, this.input.compileSampler(context));
	}
	
	@Override
	public DensityFunction rewriteChildren(DfRewriteRule rule) {
		DensityFunction input = rule.rewrite(this.input);
		return input == this.input ? this : new AnchoredFunction(this.anchor, this.sampleOnce, input);
	}
	
	@Override
	public Interval range() {
		return this.input.range();
	}
	
	@Override
	public @Axes int domainAxes() {
		return this.input.domainAxes();
	}
	
	@Override
	public MapCodec<? extends DensityFunction> codec() {
		return CODEC;
	}
	
	public enum Anchor implements StringRepresentable {
		ABSOLUTE("absolute", ABSOLUTE_POS),
		RELATIVE("relative", RELATIVE_POS),
		RANDOM_SALTED("random_salted", RANDOM_SALTED_POS),
		;
		
		public static final Codec<Anchor> CODEC = StringRepresentable.fromValues(Anchor::values);
		
		private final String name;
		private final ContextKey<Vec3i> key;
		
		Anchor(String name, ContextKey<Vec3i> key) {
			this.name = name;
			this.key = key;
		}
		
		@Override
		public String getSerializedName() {
			return this.name;
		}
	}
	
	public record SingleSampler(ContextKey<Vec3i> key, DensitySampler input) implements DensitySampler {
		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) {
			Vec3i pos = context.getField(this.key);
			if (pos != null) {
				outputBuffer.fill(this.input.sampleValue(context, pos.getX(), pos.getY(), pos.getZ()));
			} else {
				this.input.sampleVolume(context, outputBuffer, volume);
			}
		}
		
		@Override
		public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
			Vec3i pos = context.getField(this.key);
			if (pos != null) {
				return this.input.sampleValue(context, pos.getX(), pos.getY(), pos.getZ());
			} else {
				return this.input.sampleValue(context, blockX, blockY, blockZ);
			}
		}
	}
	
	public record FullSampler(ContextKey<Vec3i> key, DensitySampler input) implements DensitySampler {
		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) {
			Vec3i pos = context.getField(this.key);
			if (pos != null) {
				this.input.sampleVolume(context, outputBuffer, new DensityVolume(
					volume.sizeX(), volume.sizeY(), volume.sizeZ(),
					pos.getX(), pos.getY(), pos.getZ(),
					volume.stepBlockX(), volume.stepBlockY(), volume.stepBlockZ()
				));
			} else {
				this.input.sampleVolume(context, outputBuffer, volume);
			}
		}
		
		@Override
		public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
			Vec3i pos = context.getField(this.key);
			if (pos != null) {
				return this.input.sampleValue(context, pos.getX(), pos.getY(), pos.getZ());
			} else {
				return this.input.sampleValue(context, blockX, blockY, blockZ);
			}
		}
	}
}
