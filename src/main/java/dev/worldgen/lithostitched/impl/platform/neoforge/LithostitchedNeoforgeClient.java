//? if neoforge {
/*package dev.worldgen.lithostitched.impl.platform.neoforge;

import com.mojang.serialization.DynamicOps;
import dev.worldgen.lithostitched.impl.Lithostitched;
import dev.worldgen.lithostitched.impl.client.LithostitchedDebugScreenEntries;
import dev.worldgen.lithostitched.impl.duck.StructureAttributesHolder;
import dev.worldgen.lithostitched.impl.network.ApplyStructureAttributesPacket;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterDebugEntriesEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/^*
 * Mod class for Lithostitched on Forge.
 ^/
@Mod(value = Lithostitched.MOD_ID, dist = Dist.CLIENT)
public final class LithostitchedNeoforgeClient {
	public LithostitchedNeoforgeClient(IEventBus bus) {
		bus.addListener(this::registerPacketHandlers);
		bus.addListener(this::addDebugScreenEntry);
		NeoForge.EVENT_BUS.addListener(this::onLevelTick);
	}
	
	private void registerPacketHandlers(RegisterClientPayloadHandlersEvent event) {
		event.register(
			ApplyStructureAttributesPacket.TYPE,
			(payload, context) -> {
				Level level = context.player().level();
				DynamicOps<Tag> ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
				StructureAttributesHolder.from(level).updateStructureAttributes(payload.getAttributes(ops));
			}
		);
	}
	
	private void addDebugScreenEntry(RegisterDebugEntriesEvent event) {
		event.register(Lithostitched.id("region"), LithostitchedDebugScreenEntries.REGION);
		event.register(Lithostitched.id("structure"), LithostitchedDebugScreenEntries.STRUCTURE);
	}
	
	private void onLevelTick(LevelTickEvent.Pre event) {
		if (event.getLevel() instanceof ClientLevel level) {
			StructureAttributesHolder.from(level).incrementTicksSinceUpdated();
		}
	}
}
*///? }