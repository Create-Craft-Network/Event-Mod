package io.coded.lumina.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.coded.lumina.EventRuntime;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.armadillo122.ccplayer.Missions", remap = false)
public abstract class MissionsMixin {
    @Shadow private void open(ServerPlayer player, Component message) { throw new AssertionError(); }

    @WrapOperation(method = "open(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/Component;)V",
            at = @At(value = "INVOKE", target = "Lcom/armadillo122/ccplayer/Ui;open(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/network/chat/Component;)V"))
    private void createcraftEvents$embed(ServerPlayer player, String screen, CompoundTag view, Component message,
                                          Operation<Void> original) {
        view.put("createcraftEvent", EventRuntime.snapshot(player));
        original.call(player, screen, view, message);
    }

    @Inject(method = "act", at = @At("HEAD"), cancellable = true)
    private void createcraftEvents$action(ServerPlayer player, String action, CompoundTag args, CallbackInfo ci) {
        if (!action.equals("event_deliver") && !action.equals("event_reroll")) return;
        EventRuntime.handleEmbedded(player, action, args);
        open(player, null);
        ci.cancel();
    }
}
