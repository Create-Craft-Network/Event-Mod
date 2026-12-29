package io.coded.lumina;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Item ids, the effect list and the data stored on a Lumina Core stack. */
public final class LuminaCore {
   public static final String CORE_ID = "createcraft_lumina:lumina_core";
   public static final String UPGRADER_ID = "createcraft_lumina:lumina_upgrader";
   public static final String FUEL_ID = "minecraft:amethyst_shard";

   public static final int TICKS_PER_URANIUM = 2400;
   public static final int LINGER_TICKS = 300;

   private static final String EFFECT = "lumina_effect";
   private static final String FUEL = "lumina_fuel";
   private static final String URANIUM = "lumina_uranium";
   private static final String UPGRADED = "lumina_upgraded";

   /** Beacon effects only. The order is the button id. */
   public static final List<Holder<MobEffect>> EFFECTS = List.of(
         MobEffects.MOVEMENT_SPEED, MobEffects.DIG_SPEED,
         MobEffects.DAMAGE_RESISTANCE, MobEffects.JUMP,
         MobEffects.DAMAGE_BOOST, MobEffects.REGENERATION);

   private LuminaCore() {
   }

   private static boolean is(ItemStack s, String id) {
      return !s.isEmpty() && BuiltInRegistries.ITEM.getKey(s.getItem()).toString().equals(id);
   }

   public static boolean isCore(ItemStack s) {
      return is(s, CORE_ID);
   }

   public static boolean isFuel(ItemStack s) {
      return is(s, FUEL_ID);
   }

   public static boolean isUpgrader(ItemStack s) {
      return is(s, UPGRADER_ID);
   }

   private static CompoundTag tag(ItemStack s) {
      return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
   }

   private static void edit(ItemStack s, Consumer<CompoundTag> change) {
      CustomData.update(DataComponents.CUSTOM_DATA, s, change);
   }

   /** Index into EFFECTS, or -1 when the core is off. */
   public static int effect(ItemStack s) {
      CompoundTag t = tag(s);
      int i = t.contains(EFFECT) ? t.getInt(EFFECT) : -1;
      return i >= 0 && i < EFFECTS.size() ? i : -1;
   }

   public static void setEffect(ItemStack s, int i) {
      edit(s, t -> t.putInt(EFFECT, i));
   }

   // Fuel belongs to the core and travels with it.
   public static int fuel(ItemStack s) {
      return Math.max(0, Math.min(TICKS_PER_URANIUM, tag(s).getInt(FUEL)));
   }

   public static void setFuel(ItemStack s, int ticks) {
      edit(s, t -> t.putInt(FUEL, Math.max(0, Math.min(TICKS_PER_URANIUM, ticks))));
   }

   public static int uranium(ItemStack s) {
      return tag(s).getInt(URANIUM);
   }

   public static void setUranium(ItemStack s, int count) {
      edit(s, t -> t.putInt(URANIUM, count));
   }

   public static boolean upgraded(ItemStack s) {
      return tag(s).getBoolean(UPGRADED);
   }

   public static void setUpgraded(ItemStack s) {
      edit(s, t -> t.putBoolean(UPGRADED, true));
   }
}
