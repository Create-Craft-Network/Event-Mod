package io.coded.lumina.client;

import io.coded.lumina.LuminaMod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class LuminaClient {
   private LuminaClient() {
   }

   public static void init(IEventBus modBus) {
      modBus.addListener(RegisterMenuScreensEvent.class,
            e -> e.register(LuminaMod.MENU.get(), LuminaScreen::new));
   }
}
