//? if fabric {
package dev.worldgen.lithostitched.impl.platform.fabric;

import com.mojang.serialization.DynamicOps;
import dev.worldgen.lithostitched.impl.Lithostitched;
import dev.worldgen.lithostitched.impl.client.LithostitchedDebugScreenEntries;import dev.worldgen.lithostitched.impl.duck.StructureAttributesHolder;
import dev.worldgen.lithostitched.impl.network.ApplyStructureAttributesPacket;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal.InjectorBiomeSource;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public class LithostitchedFabricClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(
			ApplyStructureAttributesPacket.TYPE,
			(payload, context) -> {
				ClientLevel level = context.client().level;
				DynamicOps<Tag> ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
				StructureAttributesHolder.from(level).updateStructureAttributes(payload.getAttributes(ops));
			}
		);
		ClientTickEvents.START_LEVEL_TICK.register(level -> {
			StructureAttributesHolder.from(level).incrementTicksSinceUpdated();
		});
		
		Registry.register(
			BuiltInClientRegistries.DEBUG_SCREEN_ENTRY,
			Lithostitched.id("region"),
			LithostitchedDebugScreenEntries.REGION
		);
		
		Registry.register(
			BuiltInClientRegistries.DEBUG_SCREEN_ENTRY,
			Lithostitched.id("structure"),
			LithostitchedDebugScreenEntries.STRUCTURE
		);
	}
}//? }