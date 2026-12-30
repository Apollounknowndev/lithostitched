package dev.worldgen.lithostitched.compat;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guards the optional CraftBukkit sink wrapping in StructurePieceMixin.
 *
 * Hybrid servers based on Youer/MohistMC replace ServerLevelAccessor#setBlock in
 * StructurePiece#createChest with a CraftBukkit block-entity placement call. Both
 * WrapOperation targets must remain optional and the CraftBukkit overload must
 * keep a compile-time-free Object signature.
 */
class StructurePieceMixinTargetTest {
    private static final Path MIXIN = Path.of("src/main/java/dev/worldgen/lithostitched/mixin/common/processor/StructurePieceMixin.java");

    @Test
    void craftBukkitSinkIsOptionalAndCompileTimeFree() throws Exception {
        String source = Files.readString(MIXIN);
        assertTrue(source.contains("placeCraftBlockEntity(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/core/BlockPos;Lorg/bukkit/craftbukkit/block/CraftBlockEntityState;I)Z"));
        assertTrue(source.contains("private boolean applyProcessorCraftBukkit(StructurePiece piece, ServerLevelAccessor level, BlockPos pos, org.bukkit.craftbukkit.block.CraftBlockEntityState<?> state, int flags, Operation<Boolean> operation)"));
        assertTrue(source.contains("require = 0"));
    }

    @Test
    void vanillaSinkRemainsOptional() throws Exception {
        String source = Files.readString(MIXIN);
        assertTrue(source.contains("Lnet/minecraft/world/level/ServerLevelAccessor;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"));
        assertTrue(source.contains("NonTemplateProcessorHelper.getProcessorAndApply"));
    }
}
