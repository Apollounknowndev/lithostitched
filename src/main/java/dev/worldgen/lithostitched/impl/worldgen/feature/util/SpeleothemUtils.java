package dev.worldgen.lithostitched.impl.worldgen.feature.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public class SpeleothemUtils {
    public static double getDripstoneHeight(double xzDistanceFromCenter, double speleothemRadius, double scale, double bluntness) {
        if (xzDistanceFromCenter < bluntness) {
            xzDistanceFromCenter = bluntness;
        }

        double cutoff = xzDistanceFromCenter / speleothemRadius * 0.384;
        double r = 0.75 * Math.pow(cutoff, 1.3333333333333333);
        double part1 = Math.pow(cutoff, 0.6666666666666666);
        double part2 = 0.3333333333333333 * Math.log(cutoff);
        double part3 = scale * (r - part1 - part2);
        part3 = Math.max(part3, 0.0);
        return part3 / 0.384 * speleothemRadius;
    }

    public static boolean isCircleMostlyEmbeddedInStone(WorldGenLevel level, BlockPos center, int xzRadius) {
        if (isEmptyOrWaterOrLava(level, center)) {
            return false;
        } else {
            float angleIncrement = 6.0F / (float)xzRadius;

            for (float angle = 0.0F; angle < (float) (Math.PI * 2); angle += angleIncrement) {
                int dx = (int)(Mth.cos(angle) * (float)xzRadius);
                int dz = (int)(Mth.sin(angle) * (float)xzRadius);
                if (isEmptyOrWaterOrLava(level, center.offset(dx, 0, dz))) {
                    return false;
                }
            }

            return true;
        }
    }

    public static boolean isEmptyOrWater(LevelAccessor level, BlockPos pos) {
        return level.isStateAtPosition(pos, SpeleothemUtils::isEmptyOrWater);
    }

    public static boolean isEmptyOrWaterOrLava(LevelAccessor level, BlockPos pos) {
        return level.isStateAtPosition(pos, SpeleothemUtils::isEmptyOrWaterOrLava);
    }

    public static boolean isReplaceableOrLava(BlockState state, HolderSet<Block> replaceable) {
        return isReplaceable(state, replaceable) || state.is(Blocks.LAVA);
    }

    public static boolean isReplaceable(BlockState state, HolderSet<Block> replaceable) {
        return state.is(replaceable);
    }

    public static boolean isEmptyOrWater(BlockState state) {
        return state.isAir() || state.is(Blocks.WATER);
    }

    public static boolean isEmptyOrWaterOrLava(BlockState state) {
        return state.isAir() || state.is(Blocks.WATER) || state.is(Blocks.LAVA);
    }
}
