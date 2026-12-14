package dev.worldgen.lithostitched.impl.worldgen.modifier;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.worldgen.lithostitched.api.worldgen.modifier.target.HolderTarget;import dev.worldgen.lithostitched.impl.Lithostitched;
import dev.worldgen.lithostitched.api.predicate.LoadPredicate;
import dev.worldgen.lithostitched.api.worldgen.modifier.WorldgenModifier;
import dev.worldgen.lithostitched.mixin.common.BiomeAccessor;
import dev.worldgen.lithostitched.api.worldgen.util.BiomeClimate;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;

import java.util.Optional;

//? if neoforge {
/*import net.neoforged.neoforge.common.world.BiomeModifier;
import dev.worldgen.lithostitched.impl.platform.neoforge.worldgen.LithostitchedNeoforgeBiomeModifiers;
*///? }

public record SetBiomeClimateModifier(Optional<LoadPredicate> predicate, int priority, HolderTarget<Biome> biomes, BiomeClimate climateSettings) implements WorldgenModifier /*? if neoforge{*//*, NeoforgeModifierHolder *//*?}*/ {
    public static final MapCodec<SetBiomeClimateModifier> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        LoadPredicate.FIELD_CODEC.forGetter(WorldgenModifier::predicate),
        PRIORITY_DEFAULT_CODEC.forGetter(SetBiomeClimateModifier::priority),
        HolderTarget.BIOMES.fieldOf("biomes").forGetter(SetBiomeClimateModifier::biomes),
        BiomeClimate.CODEC.fieldOf("climate").forGetter(SetBiomeClimateModifier::climateSettings)
    ).apply(instance, SetBiomeClimateModifier::new));
    
    //? if neoforge {
    /*@Override
    public BiomeModifier createNeoforgeModifier(RegistryAccess registries) {
        return new LithostitchedNeoforgeBiomeModifiers.ReplaceClimateBiomeModifier(biomes.getHoldersAsSet(registries), climateSettings);
    }
    *///? }

    @Override
    public void apply(RegistryAccess registries) {
        //? if neoforge
        //if (true) return;
        
        Registry<Biome> registry = Lithostitched.registry(registries, Registries.BIOME);
        for (Holder<Biome> biome : this.biomes().getHolders(registries)) {
            this.applyModifier(biome.value());
            WorldgenModifier.resetRegistrationInfo(registry, biome);
        }
    }

    public void applyModifier(Biome biome) {
        var originalClimate = ((BiomeAccessor) (Object) biome).lithostitched$getClimateSettings();

        var hasPrecipitation = this.climateSettings.hasPrecipitation().orElse(originalClimate.hasPrecipitation());
        var temperature = this.climateSettings.temperature().orElse(originalClimate.temperature());
        var temperatureModifier = this.climateSettings.temperatureModifier().orElse(originalClimate.temperatureModifier());
        var downfall = this.climateSettings.downfall().orElse(originalClimate.downfall());

        ((BiomeAccessor) (Object) biome).lithostitched$setClimateSettings(new Biome.ClimateSettings(hasPrecipitation, temperature, temperatureModifier, downfall));
    }

    @Override
    public MapCodec<? extends WorldgenModifier> codec() {
        return CODEC;
    }
}
