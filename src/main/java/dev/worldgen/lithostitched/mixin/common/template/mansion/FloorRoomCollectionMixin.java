package dev.worldgen.lithostitched.mixin.common.template.mansion;

import dev.worldgen.lithostitched.impl.duck.RegistryHolder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.levelgen.structure.structures.WoodlandMansionPieces;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(WoodlandMansionPieces.FloorRoomCollection.class)
public abstract class FloorRoomCollectionMixin implements RegistryHolder {
    @Override
    public HolderGetter.Provider getRegistries() {
        return this.registries;
    }
	
	private HolderGetter.Provider registries;

    @Override
    public void setRegistries(HolderGetter.Provider registries) {
        this.registries = registries;
    }
}
