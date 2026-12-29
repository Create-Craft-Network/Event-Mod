package io.coded.lumina.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.coded.lumina.EventCatalog;
import io.coded.lumina.EventRewards;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.armadillo122.ccplayer.Crates", remap = false)
public abstract class EventCrateRewardMixin {
    @Inject(method = "open", at = @At("HEAD"))
    private static void createcraftEvents$opened(ServerPlayer player, @Coerce Object spot, CallbackInfo ci) {
        if (EventCatalog.managed(((CrateSpotAccess) spot).createcraftEvents$crate()))
            EventRewards.opened(player);
    }

    @WrapOperation(method = "open", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/armadillo122/ccplayer/Crates;give(Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/server/level/ServerPlayer;Lcom/armadillo122/ccplayer/Crates$Prize;)V"))
    private static void createcraftEvents$delay(MinecraftServer server, ServerPlayer player, @Coerce Object prize,
            Operation<Void> original, ServerPlayer opener, @Coerce Object spot) {
        String crate = ((CrateSpotAccess) spot).createcraftEvents$crate();
        if (!EventCatalog.managed(crate)) {
            original.call(server, player, prize);
            return;
        }
        EventRewards.enqueue(server, player, (CratePrizeAccess) prize);
    }
}
