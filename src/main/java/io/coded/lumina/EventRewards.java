package io.coded.lumina;

import io.coded.lumina.mixin.CratePrizeAccess;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Persistent delayed deliveries for event crates. Offline players receive them on return. */
public final class EventRewards {
    public static final long DELAY_MS = 5000;
    private static final java.util.concurrent.ConcurrentHashMap<UUID, Long> OPENED = new java.util.concurrent.ConcurrentHashMap<>();
    private EventRewards() {}

    public static void enqueue(MinecraftServer server, ServerPlayer player, CratePrizeAccess prize) {
        Long timestamp = OPENED.remove(player.getUUID());
        long opened = timestamp == null ? System.currentTimeMillis() : timestamp;
        enqueue(server, player, prize, opened + DELAY_MS);
    }

    public static void opened(ServerPlayer player) {
        OPENED.put(player.getUUID(), System.currentTimeMillis());
    }

    private static void enqueue(MinecraftServer server, ServerPlayer player, CratePrizeAccess prize, long due) {
        EventData data = EventData.get(server);
        CompoundTag delivery = new CompoundTag();
        delivery.putString("player", player.getUUID().toString());
        delivery.putLong("due", due);
        if (prize.createcraftEvents$item() != null) delivery.putString("item", prize.createcraftEvents$item());
        delivery.putInt("count", prize.createcraftEvents$count());
        delivery.putBoolean("announce", prize.createcraftEvents$announce());
        ListTag commands = new ListTag();
        if (prize.createcraftEvents$commands() != null)
            for (String command : prize.createcraftEvents$commands()) commands.add(StringTag.valueOf(command));
        delivery.put("commands", commands);
        data.deliveries().put(UUID.randomUUID().toString(), delivery);
        data.setDirty();
    }

    public static void tick(MinecraftServer server, EventData data, long now) {
        tick(server, data, now, server.getPlayerList()::getPlayer);
    }

    static void tick(MinecraftServer server, EventData data, long now,
                     java.util.function.Function<UUID, ServerPlayer> players) {
        var queue = data.deliveries();
        for (String key : java.util.List.copyOf(queue.getAllKeys())) {
            CompoundTag delivery = queue.getCompound(key);
            if (delivery.getLong("due") > now) continue;
            ServerPlayer player = players.apply(UUID.fromString(delivery.getString("player")));
            if (player == null) continue;
            String item = delivery.getString("item");
            ResourceLocation id = item.isEmpty() ? null : ResourceLocation.tryParse(item);
            if (!item.isEmpty() && (id == null || !BuiltInRegistries.ITEM.containsKey(id))) continue;
            if (id != null) {
                var type = BuiltInRegistries.ITEM.get(id);
                for (int left = delivery.getInt("count"); left > 0;) {
                    int count = Math.min(left, type.getDefaultMaxStackSize());
                    ItemStack stack = new ItemStack(type, count);
                    if (!player.getInventory().add(stack) || !stack.isEmpty()) player.drop(stack, false);
                    left -= count;
                }
            }
            if (delivery.getBoolean("announce") && id != null) {
                var won = new ItemStack(BuiltInRegistries.ITEM.get(id), Math.max(1, delivery.getInt("count")));
                server.getPlayerList().broadcastSystemMessage(PlayerText.crateMessage(
                        "<#FFD35C>&l" + player.getGameProfile().getName() + " &7won &f" +
                                won.getHoverName().getString() + " &7from the Event Crate!"), false);
            }
            var commands = delivery.getList("commands", 8);
            for (int i = 0; i < commands.size(); i++) {
                String command = commands.getString(i).replace("{player}", player.getGameProfile().getName());
                if (command.startsWith("/")) command = command.substring(1);
                try {
                    server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack().withSuppressedOutput());
                } catch (Exception ex) {
                    EventCatalog.LOG.warn("Could not run event prize command", ex);
                }
            }
            queue.remove(key);
            data.setDirty();
        }
    }
}
