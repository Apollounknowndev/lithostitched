package dev.worldgen.lithostitched.impl.worldgen.densityfunction;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.*;

public record Atan2Function(DensityFunction left, DensityFunction right) implements DensityFunction {
    public static final MapCodec<Atan2Function> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
	    DensityFunction.CODEC.fieldOf("left").forGetter(Atan2Function::left),
	    DensityFunction.CODEC.fieldOf("right").forGetter(Atan2Function::right)
    ).apply(i, Atan2Function::new));
    
    @Override
    public DensitySampler compileSampler(CompileContext context) {
        return new Atan2Sampler(this.left.compileSampler(context), this.right.compileSampler(context));
    }
    
    @Override
    public DensityFunction rewriteChildren(DfRewriteRule rule) {
        DensityFunction left = rule.rewrite(this.left);
        DensityFunction right = rule.rewrite(this.right);
        return left == this.left && right == this.right ? this : new Atan2Function(left, right);
    }
    
    @Override
    public Interval range() {
        return Interval.of((float) -Math.PI, (float) Math.PI);
    }
    
    @Override
    public @Axes int domainAxes() {
        return this.left.domainAxes() | this.right.domainAxes();
    }
    
    @Override
    public MapCodec<? extends DensityFunction> codec() {
        return CODEC;
    }
    
    public record Atan2Sampler(DensitySampler left, DensitySampler right) implements DensitySampler {
	    @Override
	    public void sampleVolume(SamplerContext context, DensityBuffer leftBuffer, DensityVolume volume) {
		    this.left.sampleVolume(context, leftBuffer, volume);
		    try (ScopedDensityBuffer rightBuffer = context.acquireBuffer(volume);){
			    this.right.sampleVolume(context, rightBuffer, volume);
			    for (int i = 0; i < leftBuffer.size(); ++i) {
				    leftBuffer.set(i, (float) Math.atan2(leftBuffer.get(i), rightBuffer.get(i)));
			    }
		    }
	    }
	    
	    @Override
	    public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
		    float left = this.left.sampleValue(context, blockX, blockY, blockZ);
			float right = this.right.sampleValue(context, blockX, blockY, blockZ);
		    return (float) Math.atan2(left, right);
	    }
    }
}
