package io.coded.lumina.mixin;

import com.armadillo122.ccplayer.Ui;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = Ui.class, remap = false)
public interface UiAccess {
    @Invoker("on")
    static void createcraftEvents$on(String screen, Ui.Handler handler) { throw new AssertionError(); }

    @Invoker("handle")
    static void createcraftEvents$handle(Ui.Act action, IPayloadContext context) { throw new AssertionError(); }
}
