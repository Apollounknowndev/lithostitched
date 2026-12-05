package dev.worldgen.lithostitched.impl.client;

import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal.InjectorBiomeSource;
import dev.worldgen.lithostitched.impl.worldgen.structure.StructureAttributeHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugGroup;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public class LithostitchedDebugScreenEntries {
	private static final DebugGroup GROUP = DebugGroup.Builder.titled("Lithostitched").withAccentColor(0x637963).build();
	
	public static DebugScreenEntry REGION = ((displayer, serverOrClientLevel, _, _) -> {
		Minecraft minecraft = Minecraft.getInstance();
		Entity entity = minecraft.getCameraEntity();
		if (minecraft.level == null || entity == null) return;
		BlockPos pos = entity.blockPosition();
		
		if (serverOrClientLevel instanceof ServerLevel serverLevel) {
			ServerChunkCache source = serverLevel.getChunkSource();
			if (source.getGenerator().getBiomeSource() instanceof InjectorBiomeSource injector) {
				RandomState randomState = source.randomState();
				SamplerContext context = SamplerContext.builder().enableCaches().build();
				displayer.addToGroup(GROUP, injector.getRegionLine(randomState.samplersWithContext(context), randomState.createClimateSampler(context), pos));
			}
		}
	});
	
	public static DebugScreenEntry STRUCTURE = ((displayer, serverOrClientLevel, _, _) -> {
		Minecraft minecraft = Minecraft.getInstance();
		Entity entity = minecraft.getCameraEntity();
		if (minecraft.level == null || entity == null) return;
		
		if (serverOrClientLevel instanceof ServerLevel serverLevel && entity instanceof Player player) {
			String structureName = "(None)";
			
			var structure = StructureAttributeHandler.getStructure(player.getUUID());
			if (structure != null) {
				var id = serverLevel.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(structure);
				if (id != null) {
					structureName = id.toString();
				}
			}
			
			displayer.addToGroup(GROUP, "Structure: " + structureName);
		}
	});
}
