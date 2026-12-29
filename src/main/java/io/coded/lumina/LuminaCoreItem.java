package io.coded.lumina;

import net.minecraft.network.chat.Component;
import java.util.List;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Lumina Core's purple gradient display name. */
public final class LuminaCoreItem extends Item {
   private static final int[] GRADIENT = {0xC77DFF, 0xA855F7, 0x7E22CE};

   public LuminaCoreItem(Properties properties) { super(properties); }

   @Override
   public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
      return slotChanged || !newStack.is(this);
   }

   @Override
   public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
      super.appendHoverText(stack, context, lines, flag);
      lines.add(Component.literal("✦ ASTRONOMY EVENT").withStyle(s -> s.withColor(0xB593FF).withBold(true)));
      lines.add(Component.literal("Legendary").withColor(0xFFAA00)
            .append(Component.literal("  •  Event Item").withColor(0x85819F)));
      lines.add(Component.literal(""));
      int effect = LuminaCore.effect(stack);
      lines.add(Component.literal("Beacon effect: ").withColor(0xA9A7C9)
            .append(effect < 0 ? Component.literal("Not selected").withColor(0x85819F)
                  : LuminaCore.EFFECTS.get(effect).value().getDisplayName().copy()
                  .append(Component.literal(LuminaCore.upgraded(stack) ? " II" : " I"))));
      lines.add(Component.literal("Fuel: ").withColor(0xA9A7C9)
            .append(Component.literal(LuminaCore.uranium(stack) + " amethyst shards").withColor(0x78E5FF)));
      lines.add(Component.literal("Consumes 1 amethyst shard per 2 minutes.").withColor(0xA9A7C9));
      lines.add(Component.literal(""));
      lines.add(Component.literal("Right-click to configure.").withColor(0x85819F));
   }

   @Override
   public Component getName(ItemStack stack) {
      String text = "Lumina Core";
      Component name = Component.empty();
      for (int i = 0; i < text.length(); i++) {
         double progress = i / (double) Math.max(1, text.length() - 1);
         double scaled = progress * (GRADIENT.length - 1);
         int start = (int) scaled;
         int end = Math.min(start + 1, GRADIENT.length - 1);
         int color = blend(GRADIENT[start], GRADIENT[end], scaled - start);
         name = name.copy().append(Component.literal(String.valueOf(text.charAt(i)))
               .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(color))));
      }
      return name;
   }

   private static int blend(int a, int b, double t) {
      int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
      int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
      int blue = (int) ((a & 255) * (1 - t) + (b & 255) * t);
      return (r << 16) | (g << 8) | blue;
   }
}
