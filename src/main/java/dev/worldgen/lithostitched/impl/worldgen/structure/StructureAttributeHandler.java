package dev.worldgen.lithostitched.impl.worldgen.structure;

import com.mojang.serialization.DynamicOps;
import dev.worldgen.lithostitched.impl.network.ApplyStructureAttributesPacket;
//? if fabric {
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
 //? } else {
/*import net.neoforged.neoforge.network.PacketDistributor;
*///? }

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.structure.Structure;import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.HashMap;
import java.util.Map;import java.util.UUID;

public class StructureAttributeHandler {
	public static final int DELAY_BETWEEN_STRUCTURE_CHECKS = 5;
	public static final int STRUCTURE_ATTRIBUTE_LERP = 40;
	
	private static final Map<UUID, Structure> playersToStructures = new HashMap<>();
	private static int delay = DELAY_BETWEEN_STRUCTURE_CHECKS;
	
	public static Structure getStructure(UUID uuid) {
		return playersToStructures.get(uuid);
	}
	
	public static void tick(ServerLevel level) {
		delay--;
		if (delay > 0) return;
		
		delay = DELAY_BETWEEN_STRUCTURE_CHECKS;
		DynamicOps<Tag> ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		StructureManager manager = level.structureManager();
		for (ServerPlayer player : level.players()) {
			BlockPos pos = player.blockPosition();
			if (!level.isLoaded(pos)) continue;
			
			StructureStart start = manager.getStructureWithPieceAt(pos, holder -> true);
			Structure structure = start == null ? null : start.getStructure();
			
   			if (hasStructureNotChanged(player, structure)) continue;
			
			if (structure == null) {
				updateAttributes(player, ops, null);
				continue;
			}
			if (structure instanceof DelegatingStructure delegating) {
				EnvironmentAttributeMap attributes = delegating.config().attributes();
				if (!attributes.keySet().isEmpty()) {
					updateAttributes(player, ops, structure);
				}
			}
		}
	}
	
	public static void disconnect(ServerPlayer player) {
		playersToStructures.remove(player.getUUID());
	}
	
	private static boolean hasStructureNotChanged(ServerPlayer player, Structure structure) {
		return structure == playersToStructures.getOrDefault(player.getUUID(), null);
	}
	
	private static void updateAttributes(ServerPlayer player, DynamicOps<Tag> ops, Structure structure) {
		playersToStructures.put(player.getUUID(), structure);
		if (structure == null) {
			sendPacket(player, ApplyStructureAttributesPacket.createEmpty());
		}
		if (structure instanceof DelegatingStructure delegating) {
			sendPacket(player, ApplyStructureAttributesPacket.create(ops, delegating.config().attributes()));
		}
	}
	
	private static void sendPacket(ServerPlayer player, ApplyStructureAttributesPacket packet) {
		//? if fabric {
		if (ServerPlayNetworking.canSend(player, packet.type())) {
			ServerPlayNetworking.send(player, packet);
		}//? } else {
		/*PacketDistributor.sendToPlayer(player, packet);
		*///? }
		
	}
}
