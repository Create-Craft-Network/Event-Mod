package io.coded.lumina.client;

import io.coded.lumina.LuminaCore;
import io.coded.lumina.LuminaMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Inventory;

/** Crystal-and-moon Lumina Core screen. The frame is a texture, everything else is drawn with Lux. */
public final class LuminaScreen extends AbstractContainerScreen<LuminaMenu> {
   private static final ResourceLocation BG =
         ResourceLocation.fromNamespaceAndPath("createcraft_lumina", "textures/gui/lumina_core.png");
   private static final int TEX_W = 256;
   private static final int TEX_H = 288;
   private static final int TEX_OX = 18; // where the 220x254 gui starts inside the texture
   private static final int TEX_OY = 20;
   private static final int CARD_W = 98;
   private static final int CARD_H = 22;

   public LuminaScreen(LuminaMenu menu, Inventory inv, Component title) {
      super(menu, inv, title);
      this.imageWidth = 220;
      this.imageHeight = 254;
   }

   private int cardX(int i) {
      return this.leftPos + 10 + i % 2 * 102;
   }

   private int cardY(int i) {
      return this.topPos + 34 + i / 2 * 26;
   }

   private boolean canPick() {
      return this.menu.effect() < 0 && !this.menu.blocked();
   }

   private static boolean over(double mx, double my, int x, int y, int w, int h) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   @Override
   protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
      int x = this.leftPos;
      int y = this.topPos;
      g.blit(BG, x - TEX_OX, y - TEX_OY, 0, 0, TEX_W, TEX_H, TEX_W, TEX_H);

      g.drawString(this.font, this.title, x + 12, y + 5, 0xFFE8E2FF, false);
      boolean overClose = over(mx, my, x + this.imageWidth - 16, y + 3, 11, 11);
      g.drawString(this.font, "x", x + this.imageWidth - 13, y + 5, overClose ? -1 : Lux.FOOT, false);

      int active = this.menu.effect();
      g.drawString(this.font, "Active", x + 14, y + 21, Lux.TEXT, false);
      String name = active < 0 ? "none"
            : LuminaCore.EFFECTS.get(active).value().getDisplayName().getString()
                  + (this.menu.upgraded() ? " II" : " I");
      g.drawString(this.font, name, x + 52, y + 21, active < 0 ? Lux.DIM : Lux.GOOD, false);

      for (int i = 0; i < LuminaCore.EFFECTS.size(); i++) {
         Holder<MobEffect> effect = LuminaCore.EFFECTS.get(i);
         int cx = cardX(i);
         int cy = cardY(i);
         boolean on = i == active;
         boolean enabled = on || (active < 0 && canPick());
         boolean hover = enabled && over(mx, my, cx, cy, CARD_W, CARD_H);
         Lux.card(g, cx, cy, CARD_W, CARD_H, on ? 1 : enabled ? 0 : 2, hover);
         g.blit(cx + 4, cy + 2, 0, 18, 18, this.minecraft.getMobEffectTextures().get(effect));
         String label = effect.value().getDisplayName().getString();
         g.drawString(this.font, this.font.plainSubstrByWidth(label, CARD_W - 32), cx + 26, cy + 7,
               !enabled ? Lux.OFF : Lux.TEXT, false);
      }

      int fuel = this.menu.fuel();
      boolean up = this.menu.upgraded();
      g.drawString(this.font, "Amethyst", x + 42, y + 113, Lux.TEXT, false);
      Lux.bar(g, x + 42, y + 126, 100, 8, fuel / (double) LuminaCore.TICKS_PER_URANIUM);
      int seconds = (fuel + 19) / 20;
      g.drawString(this.font, String.format("%d:%02d", seconds / 60, seconds % 60), x + 148, y + 126, Lux.DIM, false);
      Lux.chip(g, this.font, x + 168, y + 112, this.menu.upgraded() ? "LVL II" : "LVL I", this.menu.upgraded());

      g.fill(x + 10, y + 144, x + this.imageWidth - 10, y + 145, 0xFF4F4BA8);
      for (var slot : this.menu.slots) {
         Lux.slot(g, x + slot.x - 1, y + slot.y - 1);
      }
      g.drawString(this.font, this.font.plainSubstrByWidth(footer(), this.imageWidth - 28),
            x + 14, y + this.imageHeight - 15, Lux.FOOT, false);
   }

   private String footer() {
      if (this.menu.blocked() && this.menu.effect() < 0) {
         return "Another core is already active.";
      }
      if (this.menu.effect() < 0) {
         return this.menu.upgraded() ? "Pick one effect (level II)." : "Pick one beacon effect.";
      }
      if (this.menu.fuel() <= 0 && !this.menu.getSlot(0).hasItem()) {
         return "Out of amethyst - feed the core.";
      }
      return "1 amethyst per 2 minutes. Click to turn off.";
   }

   @Override
   protected void renderLabels(GuiGraphics g, int mx, int my) {
   }

   @Override
   public void render(GuiGraphics g, int mx, int my, float pt) {
      super.render(g, mx, my, pt);
      this.renderTooltip(g, mx, my);
      if (this.menu.getCarried().isEmpty() && over(mx, my, this.leftPos + 17, this.topPos + 118, 18, 18)
            && !this.menu.getSlot(0).hasItem()) {
         g.renderComponentTooltip(this.font, List.of(
               Component.literal("Amethyst shard or a Lumina upgrader").withColor(0xFF8FF0FF),
               Component.literal("The upgrader is used up and stays installed.")), mx, my);
      }
   }

   @Override
   public boolean mouseClicked(double mx, double my, int button) {
      if (button == 0) {
         if (over(mx, my, this.leftPos + this.imageWidth - 16, this.topPos + 3, 11, 11)) {
            click();
            this.onClose();
            return true;
         }
         for (int i = 0; i < LuminaCore.EFFECTS.size(); i++) {
            if (over(mx, my, cardX(i), cardY(i), CARD_W, CARD_H)) {
               boolean on = i == this.menu.effect();
               if (on || canPick()) {
                  click();
                  this.minecraft.gameMode.handleInventoryButtonClick(
                        this.menu.containerId, on ? LuminaMenu.BUTTON_OFF : i);
               }
               return true;
            }
         }
      }
      return super.mouseClicked(mx, my, button);
   }

   private void click() {
      this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
   }
}
