package io.coded.lumina.mixin;

import io.coded.lumina.EventCatalog;
import io.coded.lumina.EventRuntime;
import io.coded.lumina.PlayerText;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Extends the Player Utils key count and records successful event openings. */
@Mixin(targets = "com.armadillo122.ccplayer.Crates", remap = false)
public abstract class EventCrateRulesMixin {
    @Inject(method = "act", at = @At("HEAD"), cancellable = true)
    private static void createcraftEvents$guard(ServerPlayer player, String action, CompoundTag args, CallbackInfo ci) {
        String crate = args.getString("crate");
        if ("open".equals(action) && EventCatalog.managed(crate) && EventCatalog.activeCrate(crate) == null) {
            player.sendSystemMessage(PlayerText.crateMessage("<#8B1E1E>[<#FF4343>&l!<#8B1E1E>] &7This event crate is unavailable."));
            ci.cancel();
        }
    }

    @Inject(method = "takeKey", at = @At("HEAD"), cancellable = true)
    private static void createcraftEvents$expiredKey(ServerPlayer player, String crate, CallbackInfoReturnable<Boolean> cir) {
        if (!EventCatalog.managed(crate)) return;
        if (EventCatalog.activeCrate(crate) == null) cir.setReturnValue(false);
    }

    @Inject(method = "takeKey", at = @At("RETURN"))
    private static void createcraftEvents$bankedKey(ServerPlayer player, String crate, CallbackInfoReturnable<Boolean> cir) {
        if (EventCatalog.managed(crate) && cir.getReturnValue()) EventRuntime.recordOpen(player, crate);
    }
}

