package io.coded.lumina;

import com.armadillo122.ccplayer.Ui;
import com.mojang.authlib.GameProfile;
import io.coded.lumina.mixin.UiAccess;
import java.lang.reflect.Proxy;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Dedicated development-server checks. Excluded from the release JAR. */
@EventBusSubscriber(modid = LuminaMod.ID)
public final class FullPackVerification {
    private static boolean checked;

    private static IPayloadContext contextFor(net.minecraft.server.level.ServerPlayer player) {
        return (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(),
                new Class<?>[]{IPayloadContext.class}, (proxy, method, args) -> {
                    if (method.getName().equals("player")) return player;
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    @SuppressWarnings("unchecked")
    private static java.util.List<net.minecraft.server.level.ServerPlayer> testPlayers(
            net.minecraft.server.MinecraftServer server) throws ReflectiveOperationException {
        // The public view is immutable. Only the isolated development server uses this fixture.
        var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("players");
        field.setAccessible(true);
        return (java.util.List<net.minecraft.server.level.ServerPlayer>) field.get(server.getPlayerList());
    }

    private static void credit(net.minecraft.server.MinecraftServer server, net.minecraft.server.level.ServerPlayer player,
                               String crate) throws Exception {
        var online = testPlayers(server);
        online.add(player);
        try {
            if (server.getCommands().getDispatcher().execute("crate give " + player.getGameProfile().getName()
                    + " " + crate + " 1", server.createCommandSourceStack().withSuppressedOutput()) != 1)
                throw new IllegalStateException("Could not credit a virtual key");
        } finally {
            online.remove(player);
        }
    }

    @SubscribeEvent public static void verify(ServerTickEvent.Post event) {
        if (!Boolean.getBoolean("createcraft.test.dedicated") || checked || event.getServer().getTickCount() < 100) return;
        checked = true;
        var server = event.getServer();
        try {
            var astronomy = EventCatalog.active();
            if (astronomy == null || astronomy.available.size() != 16)
                throw new IllegalStateException("Astronomy or its 16 missions are unavailable");
            var spawn = EventCatalog.spawn();
            if (spawn == null) throw new IllegalStateException("Event spawn is missing");
            var level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(spawn.dimension)));
            if (level == null || !level.getBlockState(new BlockPos(spawn.x, spawn.y, spawn.z)).is(Blocks.PURPLE_SHULKER_BOX))
                throw new IllegalStateException("Event crate block is missing");
            var source = server.createCommandSourceStack().withSuppressedOutput();
            if (server.getCommands().getDispatcher().execute("crate stats", source) != 1
                    || server.getCommands().getDispatcher().execute("event status", source) != 1)
                throw new IllegalStateException("Event commands did not execute");
            var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "EventTest"));
            player.setPos(spawn.x + 0.5, spawn.y + 0.5, spawn.z + 0.5);
            player.getInventory().setItem(0, new ItemStack(LuminaMod.KEY.get()));
            IPayloadContext context = (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(),
                    new Class<?>[]{IPayloadContext.class}, (proxy, method, args) -> {
                        if (method.getName().equals("player")) return player;
                        throw new UnsupportedOperationException(method.getName());
                    });
            CompoundTag args = new CompoundTag();
            args.putString("crate", astronomy.crate);
            args.putInt("x", spawn.x); args.putInt("y", spawn.y); args.putInt("z", spawn.z);
            var data = EventData.get(server);
            long before = data.totals().getOrDefault(astronomy.crate, 0L);
            int queued = data.deliveries().size();
            UiAccess.createcraftEvents$handle(new Ui.Act("crate", "open", args), context);
            if (data.totals().getOrDefault(astronomy.crate, 0L) != before
                    || !player.getInventory().contains(new ItemStack(LuminaMod.KEY.get())))
                throw new IllegalStateException("A legacy physical key opened the crate");
            player.getInventory().clearContent();
            credit(server, player, astronomy.crate);
            UiAccess.createcraftEvents$handle(new Ui.Act("crate", "open", args), context);
            if (data.totals().getOrDefault(astronomy.crate, 0L) != before + 1
                    || player.getInventory().contains(new ItemStack(LuminaMod.KEY.get())))
                throw new IllegalStateException("Virtual key or opening statistics did not update");
            if (!player.getInventory().isEmpty() || data.deliveries().size() != queued + 1)
                throw new IllegalStateException("Prize was not deferred");
            EventRewards.tick(server, data, System.currentTimeMillis(), id -> id.equals(player.getUUID()) ? player : null);
            if (!player.getInventory().isEmpty()) throw new IllegalStateException("Prize arrived early");
            EventRewards.tick(server, data, Long.MAX_VALUE, id -> id.equals(player.getUUID()) ? player : null);
            if (player.getInventory().isEmpty() || data.deliveries().size() != queued)
                throw new IllegalStateException("Delayed prize was not delivered");
            CompoundTag mission = EventRuntime.snapshot(player).getCompound("current");
            CompoundTag reroll = new CompoundTag();
            reroll.putLong("nonce", mission.getLong("nonce"));
            UiAccess.createcraftEvents$handle(new Ui.Act("missions", "event_reroll", reroll), context);
            CompoundTag afterReroll = EventRuntime.snapshot(player);
            if (afterReroll.getInt("rerolls") != 0
                    || afterReroll.getCompound("current").getLong("nonce") == mission.getLong("nonce"))
                throw new IllegalStateException("Embedded mission reroll failed");
            var latePlayer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "LateEventTest"));
            latePlayer.setPos(spawn.x + 0.5, spawn.y + 0.5, spawn.z + 0.5);
            credit(server, latePlayer, astronomy.crate);
            IPayloadContext lateContext = (IPayloadContext) Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(),
                    new Class<?>[]{IPayloadContext.class}, (proxy, method, ignored) -> {
                        if (method.getName().equals("player")) return latePlayer;
                        throw new UnsupportedOperationException(method.getName());
                    });
            var end = astronomy.end;
            try {
                astronomy.end = java.time.Instant.now().minusSeconds(1);
                UiAccess.createcraftEvents$handle(new Ui.Act("crate", "open", args), lateContext);
                if (data.totals().getOrDefault(astronomy.crate, 0L) != before + 1)
                    throw new IllegalStateException("An expired crate accepted a key");
            } finally {
                astronomy.end = end;
            }
            UiAccess.createcraftEvents$handle(new Ui.Act("crate", "open", args), lateContext);
            if (data.totals().getOrDefault(astronomy.crate, 0L) != before + 2)
                throw new IllegalStateException("Expired crate consumed the virtual key");
            EventRewards.tick(server, data, Long.MAX_VALUE, id -> id.equals(latePlayer.getUUID()) ? latePlayer : null);
            var missionPlayer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "MissionTest"));
            missionPlayer.setPos(spawn.x + 0.5, spawn.y + 0.5, spawn.z + 0.5);
            var definition = astronomy.available.stream().filter(m -> m.kind.equals("deliver")).findFirst().orElseThrow();
            var state = data.player(missionPlayer, astronomy);
            var current = state.getCompound("current");
            current.putString("title", definition.title);
            current.putString("kind", definition.kind);
            current.putString("target", definition.target);
            current.putString("description", definition.description);
            current.putInt("amount", definition.amount);
            current.putInt("progress", definition.amount - 1);
            var target = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.parse(definition.target));
            missionPlayer.getInventory().setItem(0, new ItemStack(target));
            CompoundTag handIn = new CompoundTag();
            handIn.putLong("nonce", current.getLong("nonce"));
            var online = testPlayers(server);
            online.add(missionPlayer);
            try {
                EventRuntime.handleEmbedded(missionPlayer, "event_deliver", handIn);
            } finally {
                online.remove(missionPlayer);
            }
            if (state.getInt("completed") != 1 || missionPlayer.getInventory().contains(new ItemStack(LuminaMod.KEY.get())))
                throw new IllegalStateException("Mission did not complete with a virtual key");
            UiAccess.createcraftEvents$handle(new Ui.Act("crate", "open", args), contextFor(missionPlayer));
            if (data.totals().getOrDefault(astronomy.crate, 0L) != before + 3)
                throw new IllegalStateException("Mission key was not credited to Player Utils");
            EventRewards.tick(server, data, Long.MAX_VALUE, id -> id.equals(missionPlayer.getUUID()) ? missionPlayer : null);
            EventCatalog.LOG.info("PACK VERIFICATION PASSED: missions, spawn, delayed reward, reroll and expiration");
        } catch (Exception ex) {
            EventCatalog.LOG.error("PACK VERIFICATION FAILED", ex);
        } finally {
            server.halt(false);
        }
    }
}
