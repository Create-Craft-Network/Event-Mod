package io.coded.lumina.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Crystal / moon palette used by the Lumina Core screen. */
public final class Lux {
   public static final int TEXT = 0xFFE6E0FF;
   public static final int DIM = 0xFF8D86C8;
   static final int GOOD = 0xFF8FF0FF;
   static final int OFF = 0xFF6A66A0;
   static final int FOOT = 0xFFB9B0F5;

   private Lux() {
   }

   public static void box(GuiGraphics g, int x, int y, int w, int h, int face, int border) {
      g.fill(x, y, x + w, y + h, border);
      g.fill(x + 1, y + 1, x + w - 1, y + h - 1, face);
   }

   /** state: 0 normal, 1 selected, 2 disabled. */
   static void card(GuiGraphics g, int x, int y, int w, int h, int state, boolean hover) {
      int face = switch (state) {
         case 1 -> 0xFF2C4498;
         case 2 -> 0xFF171638;
         default -> hover ? 0xFF2A2866 : 0xFF1D1C4A;
      };
      int border = switch (state) {
         case 1 -> 0xFF8FF0FF;
         case 2 -> 0xFF3C3A78;
         default -> hover ? 0xFFA8B0FF : 0xFF7A76F0;
      };
      box(g, x, y, w, h, face, border);
      if (state != 2) {
         g.fill(x + 1, y + 1, x + w - 1, y + 2, state == 1 ? 0xFF5E86E0 : 0xFF3F3C8C);
      }
   }

   static void slot(GuiGraphics g, int x, int y) {
      box(g, x, y, 18, 18, 0xFF10102B, 0xFF4F4BA8);
   }

   public static void bar(GuiGraphics g, int x, int y, int w, int h, double pct) {
      box(g, x, y, w, h, 0xFF0C0C26, 0xFF3F3B90);
      int fill = (int) Math.round((w - 2) * Math.max(0, Math.min(1, pct)));
      if (fill > 0) {
         g.fill(x + 1, y + 1, x + 1 + fill, y + h - 1, 0xFF4FD8FF);
         g.fill(x + 1, y + 1, x + 1 + fill, y + 2, 0xFFB8F4FF);
      }
   }

   static int chip(GuiGraphics g, Font font, int x, int y, String text, boolean lit) {
      int w = font.width(text) + 8;
      box(g, x, y, w, 11, 0xFF24235A, lit ? 0xFF8FF0FF : 0xFF8F8BFF);
      g.drawString(font, Component.literal(text), x + 4, y + 2, lit ? GOOD : TEXT, false);
      return w;
   }

   /** style: 0 normal, 1 primary (cyan), 2 disabled. */
   static void button(GuiGraphics g, Font font, int x, int y, int w, int h, String label, int style, boolean hover) {
      int face = style == 2 ? 0xFF171638 : style == 1 ? (hover ? 0xFF3A58B8 : 0xFF2C4498) : (hover ? 0xFF2A2866 : 0xFF1D1C4A);
      int border = style == 2 ? 0xFF3C3A78 : style == 1 ? 0xFF8FF0FF : (hover ? 0xFFA8B0FF : 0xFF7A76F0);
      box(g, x, y, w, h, face, border);
      if (style != 2) {
         g.fill(x + 1, y + 1, x + w - 1, y + 2, style == 1 ? 0xFF5E86E0 : 0xFF3F3C8C);
      }
      Component t = Component.literal(label).withStyle(st -> st.withBold(true));
      g.drawString(font, t, x + (w - font.width(t)) / 2, y + (h - 8) / 2 + 1, style == 2 ? OFF : TEXT, false);
   }
}
