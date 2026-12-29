package io.coded.lumina.mixin;

import com.armadillo122.ccplayer.Ui;
import com.armadillo122.ccplayer.client.ClientUi;
import io.coded.lumina.client.EventCrateScreen;
import io.coded.lumina.client.EventMissionOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sends the "crate" screen packets of event crates to EventCrateScreen instead of Player Utils' own CrateScreen. */
@Mixin(value = ClientUi.class, remap = false)
public abstract class ClientUiMixin {
   @Inject(method = "open", at = @At("HEAD"), cancellable = true)
   private static void lumina$eventCrate(Ui.Open msg, CallbackInfo ci) {
      if (msg.screen().equals("event_missions")) {
         if (Minecraft.getInstance().screen instanceof EventMissionOverlay overlay)
            overlay.createcraftEvents$update(msg.data());
         ci.cancel();
         return;
      }
      if (!msg.screen().equals("crate") || !EventCrateScreen.handles(msg.data().getString("crate"))) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      CompoundTag data = msg.data();
      if (mc.screen instanceof EventCrateScreen cur) {
         cur.update(data);
      } else if (!data.getBoolean("refreshOnly")) {
         EventCrateScreen s = new EventCrateScreen(data);
         mc.setScreen(s);
         if (data.contains("spin")) {
            s.update(data);
         }
      }
      ci.cancel();
   }
}
