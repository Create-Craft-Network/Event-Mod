package io.coded.lumina.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.armadillo122.ccplayer.Crates$Spot", remap = false)
public interface CrateSpotAccess {
    @Accessor("crate") String createcraftEvents$crate();
}
