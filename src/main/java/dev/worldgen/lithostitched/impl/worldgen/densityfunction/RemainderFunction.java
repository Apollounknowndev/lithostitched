package dev.worldgen.lithostitched.impl.worldgen.densityfunction;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.*;
import net.minecraft.world.level.levelgen.densityfunction.generator.ConstantFunction;

public record RemainderFunction(DensityFunction left, DensityFunction right) implements DensityFunction {
    public static final MapCodec<RemainderFunction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
	    DensityFunction.CODEC.fieldOf("left").forGetter(RemainderFunction::left),
	    DensityFunction.CODEC.fieldOf("right").forGetter(RemainderFunction::right)
    ).apply(i, RemainderFunction::new));
    
    @Override
    public DensitySampler compileSampler(CompileContext context) {
		DensitySampler left = this.left.compileSampler(context);
		DensitySampler right = this.right.compileSampler(context);
		if (this.right instanceof ConstantFunction(float rightValue)) {
			return new ConstRemainderSampler(left, rightValue);
		}
        return new RemainderSampler(left, right);
    }
    
    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction left = rule.rewrite(this.left);
        DensityFunction right = rule.rewrite(this.right);
        return left == this.left && right == this.right ? this : new RemainderFunction(left, right);
    }
    
    @Override
    public Interval range() {
        return Interval.of(0f, this.right.range().max());
    }
    
    @Override
    public @Axes int domainAxes() {
        return this.left.domainAxes() | this.right.domainAxes();
    }
    
    @Override
    public MapCodec<? extends DensityFunction> codec() {
        return CODEC;
    }
	
	public record ConstRemainderSampler(DensitySampler left, float right) implements DensitySampler {
		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer leftBuffer, DensityVolume volume) {
			this.left.sampleVolume(context, leftBuffer, volume);
			for (int i = 0; i < leftBuffer.size(); ++i) {
				leftBuffer.set(i, leftBuffer.get(i) % this.right);
			}
		}
		
		@Override
		public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
			return this.left.sampleValue(context, blockX, blockY, blockZ) % this.right;
		}
	}
    
    public record RemainderSampler(DensitySampler left, DensitySampler right) implements DensitySampler {
	    @Override
	    public void sampleVolume(SamplerContext context, DensityBuffer leftBuffer, DensityVolume volume) {
		    this.left.sampleVolume(context, leftBuffer, volume);
		    try (ScopedDensityBuffer rightBuffer = context.acquireBuffer(volume);){
			    this.right.sampleVolume(context, rightBuffer, volume);
			    for (int i = 0; i < leftBuffer.size(); ++i) {
				    leftBuffer.set(i, leftBuffer.get(i) % rightBuffer.get(i));
			    }
		    }
	    }
	    
	    @Override
	    public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
		    float left = this.left.sampleValue(context, blockX, blockY, blockZ);
			float right = this.right.sampleValue(context, blockX, blockY, blockZ);
		    return left % right;
	    }
    }
}
