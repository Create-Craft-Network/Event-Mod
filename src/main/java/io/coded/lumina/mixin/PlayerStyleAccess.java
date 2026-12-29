package io.coded.lumina.mixin;

import com.armadillo122.ccplayer.RanksMenuPlus;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Reuses Player Utils' alternating-color chat badge. */
@Mixin(value = RanksMenuPlus.class, remap = false)
public interface PlayerStyleAccess {
    @Invoker("spot")
    static MutableComponent createcraftEvents$spot(String text, int color) { throw new AssertionError(); }
}
