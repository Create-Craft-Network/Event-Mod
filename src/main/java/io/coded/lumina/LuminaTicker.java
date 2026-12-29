package io.coded.lumina;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class LuminaTicker {
    private static final String GRANTED = "createcraft_lumina_granted";

    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0 || !player.isAlive()) return;
        ItemStack core = activeCore(player);
        if (core.isEmpty()) return;

        int fuel = LuminaCore.fuel(core);
        if (fuel <= 0) {
            if (!takeUranium(player, core)) return;
            fuel = LuminaCore.TICKS_PER_URANIUM;
        }
        Holder<MobEffect> effect = LuminaCore.EFFECTS.get(LuminaCore.effect(core));
        dropOtherGrant(player, effect);
        int amplifier = LuminaCore.upgraded(core) ? 1 : 0;
        int duration = Math.min(LuminaCore.LINGER_TICKS, fuel);
        MobEffectInstance current = player.getEffect(effect);
        if (current == null || current.getAmplifier() < amplifier
                || (current.getAmplifier() == amplifier && current.getDuration() <= duration - 20)) {
            player.addEffect(new MobEffectInstance(effect, duration, amplifier, true, false, true));
            player.getPersistentData().putString(GRANTED, BuiltInRegistries.MOB_EFFECT.getKey(effect.value()).toString());
        }
        LuminaCore.setFuel(core, fuel - 20);
    }

    static ItemStack activeCore(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (LuminaCore.isCore(stack) && LuminaCore.effect(stack) >= 0) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static boolean takeUranium(ServerPlayer player, ItemStack core) {
        if (player.containerMenu instanceof LuminaMenu menu && menu.holds(core)) return menu.burnOne();
        int count = LuminaCore.uranium(core);
        if (count <= 0) return false;
        LuminaCore.setUranium(core, count - 1);
        return true;
    }

    static void dropOtherGrant(ServerPlayer player, Holder<MobEffect> keep) {
        String old = player.getPersistentData().getString(GRANTED);
        if (old.isEmpty()) return;
        for (Holder<MobEffect> effect : LuminaCore.EFFECTS) {
            if (effect != keep && BuiltInRegistries.MOB_EFFECT.getKey(effect.value()).toString().equals(old)) {
                MobEffectInstance instance = player.getEffect(effect);
                if (instance != null && instance.isAmbient() && !instance.isVisible()
                        && instance.getDuration() <= LuminaCore.LINGER_TICKS) player.removeEffect(effect);
                player.getPersistentData().remove(GRANTED);
                return;
            }
        }
    }
}
