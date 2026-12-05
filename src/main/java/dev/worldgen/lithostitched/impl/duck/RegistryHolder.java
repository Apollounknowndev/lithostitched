package dev.worldgen.lithostitched.impl.duck;

import net.minecraft.core.HolderGetter;

public interface RegistryHolder {
	HolderGetter.Provider getRegistries();
    void setRegistries(HolderGetter.Provider registries);
}
