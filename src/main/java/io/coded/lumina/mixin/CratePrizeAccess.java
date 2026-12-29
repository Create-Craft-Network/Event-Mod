package io.coded.lumina.mixin;

import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.armadillo122.ccplayer.Crates$Prize", remap = false)
public interface CratePrizeAccess {
    @Accessor("item") String createcraftEvents$item();
    @Accessor("count") int createcraftEvents$count();
    @Accessor("commands") List<String> createcraftEvents$commands();
    @Accessor("announce") boolean createcraftEvents$announce();
}
