package io.coded.lumina;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.time.Instant;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import com.armadillo122.ccplayer.Ui;
import net.neoforged.neoforge.network.PacketDistributor;

public final class EventRuntime {
    private static EventData data;
    private static String broadcastEvent = "";
    private static long nextBroadcast;
    private static final String GOOD = "&7";
    private static final String BAD = "<#8B1E1E>[<#FF4343>&l!<#8B1E1E>] &7";

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void started(ServerStartedEvent event) {
        data = EventData.get(event.getServer());
        if (EventCatalog.reload(event.getServer())) EventSpawner.reconcile(event.getServer());
    }

    @SubscribeEvent public void stopping(ServerStoppingEvent event) {
        data = null;
        broadcastEvent = "";
        nextBroadcast = 0;
        EventSpawner.reset();
    }

    public static void recordOpen(ServerPlayer player, String crate) {
        if (data != null) data.recordOpen(player, crate);
    }

    public static long counterEnd() { return EventCatalog.counterEnd(); }

    private static void message(ServerPlayer player, String text) {
        player.sendSystemMessage(PlayerText.message(text));
    }

    private static void advance(ServerPlayer player, String kind, String target, int amount) {
        EventCatalog.Event event = EventCatalog.active();
        if (data == null || event == null || amount <= 0 || player.isSpectator() || player.isCreative()) return;
        CompoundTag state = data.player(player, event);
        if (!state.contains("current")) return;
        CompoundTag current = state.getCompound("current");
        if (current.getBoolean("ready")) return;
        if (!kind.equals(current.getString("kind")) || !target.equals(current.getString("target"))) return;
        int progress = Math.min(current.getInt("amount"), current.getInt("progress") + amount);
        current.putInt("progress", progress);
        data.setDirty();
        finishProgress(player, event, state, current, progress);
    }

    private static void finishProgress(ServerPlayer player, EventCatalog.Event event, CompoundTag state,
                                       CompoundTag current, int progress) {
        if (progress >= current.getInt("amount")) {
            String title = current.getString("title");
            data.complete(state, event.crate);
            int paid = payPending(player, state);
            message(player, "<#83E568>&lEVENT MISSION COMPLETE &8» &f" + title
                    + " &7- " + (paid > 0 ? "&fYou received 1 Event Crate Key. Open it at /spawn." : "key pending"));
            player.playNotifySound(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.2F);
            data.player(player, event);
        }
        view(player, true);
    }

    private static net.minecraft.nbt.ListTag needs(CompoundTag current) {
        var list = current.getList("needs", 10);
        if (!list.isEmpty()) return list;
        var single = new CompoundTag();
        single.putString("target", current.getString("target"));
        single.putInt("amount", current.getInt("amount"));
        var result = new net.minecraft.nbt.ListTag();
        result.add(single);
        return result;
    }

    private static void creditCraft(ServerPlayer player, String target, int count) {
        var event = EventCatalog.active();
        if (data == null || event == null || player.isCreative() || player.isSpectator()) return;
        var state = data.player(player, event);
        var current = state.getCompound("current");
        if (!"craft".equals(current.getString("kind")) || current.getBoolean("ready")) return;
        var credits = current.getCompound("credits");
        for (var tag : needs(current)) {
            var need = (CompoundTag) tag;
            if (!target.equals(need.getString("target"))) continue;
            int old = credits.getInt(target);
            int add = Math.min(count, need.getInt("amount") - old);
            if (add <= 0) return;
            credits.putInt(target, old + add);
            current.put("credits", credits);
            int progress = current.getInt("progress") + add;
            current.putInt("progress", progress);
            data.setDirty();
            finishProgress(player, event, state, current, progress);
            return;
        }
    }

    @SubscribeEvent public void crafted(net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.getCrafting().isEmpty())
            creditCraft(player, BuiltInRegistries.ITEM.getKey(event.getCrafting().getItem()).toString(), event.getCrafting().getCount());
    }

    private static int payPending(ServerPlayer player, CompoundTag state) {
        int paid = 0;
        CompoundTag pending = state.getCompound("pendingKeys");
        if (state.getInt("pending") > 0) {
            String crate = EventCatalog.all().stream().filter(e -> e.id.equals(state.getString("event")))
                    .map(e -> e.crate).findFirst().orElse("event");
            pending.putInt(crate, pending.getInt(crate) + state.getInt("pending"));
            state.remove("pending");
            state.put("pendingKeys", pending);
            data.setDirty();
        }
        for (String crate : java.util.List.copyOf(pending.getAllKeys())) {
            while (pending.getInt(crate) > 0) {
                try {
                    int result = player.getServer().getCommands().getDispatcher().execute(
                            "crate give " + player.getGameProfile().getName() + " " + crate + " 1",
                            player.getServer().createCommandSourceStack().withSuppressedOutput());
                    if (result != 1) break;
                } catch (Exception ex) {
                    EventCatalog.LOG.warn("Could not credit event key", ex);
                    break;
                }
                pending.putInt(crate, pending.getInt(crate) - 1);
                paid++;
                data.setDirty();
            }
            if (pending.getInt(crate) == 0) pending.remove(crate);
        }
        if (pending.isEmpty() && state.contains("pendingKeys")) {
            state.remove("pendingKeys");
            data.setDirty();
        }
        return paid;
    }

    @SubscribeEvent public void tick(PlayerTickEvent.Post event) {
        if (data == null || !(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0) return;
        CompoundTag state = data.existing(player.getUUID());
        if ((state.getInt("pending") > 0 || state.contains("pendingKeys")) && payPending(player, state) > 0)
            message(player, GOOD + "Your pending Event Crate Key has been credited.");
    }

    @SubscribeEvent public void deliveries(ServerTickEvent.Post event) {
        if (data != null && !data.deliveries().isEmpty())
            EventRewards.tick(event.getServer(), data, System.currentTimeMillis());
        if (!EventCatalog.broadcastEnabled()) {
            broadcastEvent = "";
            return;
        }
        var active = EventCatalog.active();
        if (active == null) {
            broadcastEvent = "";
            return;
        }
        long now = System.currentTimeMillis();
        if (!active.id.equals(broadcastEvent)) {
            broadcastEvent = active.id;
            nextBroadcast = now;
        }
        if (now >= nextBroadcast) {
            broadcast(event.getServer(), active);
            nextBroadcast = now + EventCatalog.broadcastMinutes() * 60_000L;
        }
    }

    private static void broadcast(net.minecraft.server.MinecraftServer server, EventCatalog.Event event) {
        var msg = io.coded.lumina.mixin.PlayerStyleAccess.createcraftEvents$spot("CREATE CRAFT", 0xA98BFF)
                .append(net.minecraft.network.chat.Component.literal(" >> ").withColor(0x777399));
        String name = event.name.replaceFirst("(?i) event crate$", "");
        msg.append(PlayerText.text("<#A98BFF>" + name + " &7event is now live! Complete event "));
        msg.append(net.minecraft.network.chat.Component.literal("/missions").withStyle(s -> s.withColor(0xBCA8FF)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent(
                        net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, "/missions"))));
        msg.append(PlayerText.text("&7, open "));
        msg.append(net.minecraft.network.chat.Component.literal("crates").withStyle(s -> s.withColor(0xBCA8FF)
                .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                        PlayerText.text("&7The Event Crate is located at spawn.")))));
        msg.append(PlayerText.text("&7 and unlock "));
        var items = PlayerText.text("<#A98BFF>1% &fLumina Core\n<#A98BFF>2% &fLumina Upgrader");
        msg.append(net.minecraft.network.chat.Component.literal("LIMITED ITEMS!").withStyle(s -> s.withColor(0xFFD66B).withBold(true)
                .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, items))));
        server.getPlayerList().broadcastSystemMessage(msg, false);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void mine(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && !event.isCanceled())
            advance(player, "mine", BuiltInRegistries.BLOCK.getKey(event.getState().getBlock()).toString(), 1);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void place(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.isCanceled())
            advance(player, "place", BuiltInRegistries.BLOCK.getKey(event.getPlacedBlock().getBlock()).toString(), 1);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void fish(ItemFishedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.isCanceled()) {
            for (ItemStack stack : event.getDrops()) {
                if (!stack.isEmpty()) advance(player, "fish", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount());
            }
        }
    }

    private static int have(ServerPlayer player, String target) {
        ResourceLocation id = ResourceLocation.tryParse(target);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return 0;
        var item = BuiltInRegistries.ITEM.get(id);
        int total = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    private static void deliver(ServerPlayer player, long nonce) {
        EventCatalog.Event event = EventCatalog.active();
        if (data == null || event == null || player.isSpectator()) return;
        CompoundTag state = data.player(player, event);
        if (!state.contains("current")) return;
        CompoundTag current = state.getCompound("current");
        if (current.getLong("nonce") != nonce) return;
        if (current.getBoolean("ready")) {
            finishProgress(player, event, state, current, current.getInt("amount"));
            return;
        }
        if (!"deliver".equals(current.getString("kind")) || player.isCreative()) return;
        var credits = current.getCompound("credits");
        int taken = 0;
        for (var tag : needs(current)) {
            var need = (CompoundTag) tag;
            String target = need.getString("target");
            ResourceLocation id = ResourceLocation.tryParse(target);
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) continue;
            var item = BuiltInRegistries.ITEM.get(id);
            int remaining = need.getInt("amount") - credits.getInt(target);
            for (int i = 0; i < player.getInventory().getContainerSize() && remaining > 0; i++) {
                ItemStack stack = player.getInventory().getItem(i);
                if (stack.is(item)) {
                    int n = Math.min(stack.getCount(), remaining);
                    stack.shrink(n);
                    remaining -= n;
                    taken += n;
                    credits.putInt(target, credits.getInt(target) + n);
                }
            }
        }
        if (taken > 0) {
            player.getInventory().setChanged();
            current.put("credits", credits);
            int progress = current.getInt("progress") + taken;
            current.putInt("progress", progress);
            data.setDirty();
            finishProgress(player, event, state, current, progress);
        }
    }

    public static void handleEmbedded(ServerPlayer player, String action, CompoundTag args) {
        if ("event_deliver".equals(action)) deliver(player, args.getLong("nonce"));
        if ("event_reroll".equals(action) && data != null && !player.isSpectator()) {
            var event = EventCatalog.active();
            if (event != null && data.reroll(player, event, args.getLong("nonce")))
                message(player, GOOD + "Event mission rerolled.");
        }
    }

    private static void view(ServerPlayer player, boolean refreshOnly) {
        if (data == null) return;
        PacketDistributor.sendToPlayer(player, new Ui.Open("event_missions", snapshot(player)));
    }

    public static CompoundTag snapshot(ServerPlayer player) {
        CompoundTag view = new CompoundTag();
        if (data == null) return view;
        EventCatalog.Event event = EventCatalog.active();
        view.putBoolean("active", event != null);
        if (event != null) {
            CompoundTag state = data.player(player, event);
            view.putString("event", event.name);
            view.putLong("endsAt", EventCatalog.counterEnd() / 1000L);
            view.putInt("completed", state.getInt("completed"));
            view.putInt("limit", EventData.DAILY_LIMIT);
            view.putInt("rerolls", Math.max(0, 1 - state.getInt("eventRerolls")));
            ItemStack reward = new ItemStack(LuminaMod.KEY.get());
            view.put("reward", reward.save(player.registryAccess()));
            if (state.contains("current")) {
                CompoundTag current = state.getCompound("current").copy();
                String target = current.getString("target");
                  int available = 0;
                  for (var tag : needs(current)) available += have(player, ((CompoundTag) tag).getString("target"));
                  current.putInt("have", available);
                ResourceLocation id = ResourceLocation.tryParse(target);
                if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                    ItemStack icon = new ItemStack(BuiltInRegistries.ITEM.get(id));
                    current.put("icon", icon.save(player.registryAccess()));
                }
                view.put("current", current);
            }
        }
        return view;
    }

    @SubscribeEvent public void commands(RegisterCommandsEvent event) {
        var dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("event")
                .executes(ctx -> openMissions(ctx.getSource()))
                .then(Commands.literal("debug").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("complete").executes(ctx -> debugComplete(ctx.getSource())))
                        .then(Commands.literal("refresh").executes(ctx -> debugRefresh(ctx.getSource()))))
                .then(Commands.literal("counter").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("set").then(Commands.argument("duration", StringArgumentType.word())
                                .executes(ctx -> counter(ctx.getSource(), "set", StringArgumentType.getString(ctx, "duration")))))
                        .then(Commands.literal("add").then(Commands.argument("duration", StringArgumentType.word())
                                .executes(ctx -> counter(ctx.getSource(), "add", StringArgumentType.getString(ctx, "duration")))))
                        .then(Commands.literal("subtract").then(Commands.argument("duration", StringArgumentType.word())
                                .executes(ctx -> counter(ctx.getSource(), "subtract", StringArgumentType.getString(ctx, "duration"))))))
                .then(Commands.literal("message").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("on").executes(ctx -> setMessage(ctx.getSource(), true, null)))
                        .then(Commands.literal("off").executes(ctx -> setMessage(ctx.getSource(), false, null)))
                        .then(Commands.literal("interval").then(Commands.argument("duration", StringArgumentType.word())
                                .executes(ctx -> setMessageInterval(ctx.getSource(), StringArgumentType.getString(ctx, "duration"))))))
                .then(Commands.literal("missions").executes(ctx -> openMissions(ctx.getSource())))
                .then(Commands.literal("status").requires(s -> s.hasPermission(2)).executes(ctx -> status(ctx.getSource())))
                .then(Commands.literal("setspawn").requires(s -> s.hasPermission(2)).executes(ctx -> setSpawn(ctx.getSource())))
                .then(Commands.literal("reload").requires(s -> s.hasPermission(2)).executes(ctx -> {
                    boolean ok = EventCatalog.reload(ctx.getSource().getServer());
                    if (ok) EventSpawner.reconcile(ctx.getSource().getServer());
                    ctx.getSource().sendSystemMessage(PlayerText.message(ok
                            ? GOOD + "Event schedules reloaded." : BAD + "Could not reload events. See the server log."));
                    return ok ? 1 : 0;
                })));
        dispatcher.register(Commands.literal("crate").requires(s -> s.hasPermission(2))
                .then(Commands.literal("stats").executes(ctx -> stats(ctx))));
    }

    private static int counter(CommandSourceStack source, String operation, String input) {
        var amount = parseDuration(input);
        if (amount == null || data == null) {
            source.sendSystemMessage(PlayerText.message(BAD + "Use a positive duration such as 1s, 1m, 1d or 1w."));
            return 0;
        }
        final long next;
        try {
            next = EventCatalog.adjustCounter(source.getServer(), operation, amount).toEpochMilli();
            EventSpawner.reconcile(source.getServer());
        } catch (Exception ex) {
            source.sendSystemMessage(PlayerText.message(BAD + "Could not update the event schedule."));
            EventCatalog.LOG.warn("Could not update the event counter", ex);
            return 0;
        }
        for (ServerPlayer player : source.getServer().getPlayerList().getPlayers()) {
            view(player, true);
        }
        source.sendSystemMessage(PlayerText.message("&7Event counter updated."));
        return 1;
    }

    private static Long parseDuration(String input) {
        var matcher = java.util.regex.Pattern.compile("([1-9][0-9]*)([smwd])").matcher(input);
        if (!matcher.matches()) return null;
        try {
            long value = Long.parseLong(matcher.group(1));
            long unit = switch (matcher.group(2)) { case "s" -> 1000L; case "m" -> 60_000L; case "d" -> 86_400_000L; default -> 604_800_000L; };
            return Math.multiplyExact(value, unit);
        } catch (ArithmeticException ex) { return null; }
    }

    private static int debugRefresh(CommandSourceStack source) {
        var player = source.getPlayer();
        if (player == null || data == null) return 0;
        var state = data.existing(player.getUUID());
        state.putInt("completed", 0);
        data.setDirty();
        var event = EventCatalog.active();
        if (event != null) data.player(player, event);
        view(player, true);
        source.sendSystemMessage(PlayerText.message("&7Your daily event mission limit has been reset."));
        return 1;
    }

    private static int setMessageInterval(CommandSourceStack source, String value) {
        if (!value.matches("[1-9][0-9]*m")) {
            source.sendSystemMessage(PlayerText.message(BAD + "Use a positive number of minutes, for example 2m."));
            return 0;
        }
        try {
            return setMessage(source, null, Integer.parseInt(value.substring(0, value.length() - 1)));
        } catch (NumberFormatException ex) {
            source.sendSystemMessage(PlayerText.message(BAD + "Minute value is too large."));
            return 0;
        }
    }

    private static int setMessage(CommandSourceStack source, Boolean enabled, Integer minutes) {
        try {
            EventCatalog.setBroadcast(enabled, minutes);
            broadcastEvent = "";
            nextBroadcast = 0;
            source.sendSystemMessage(PlayerText.message(minutes != null
                    ? "&7Event message interval set to &f" + minutes + "m&7."
                    : "&7Event messages are now &f" + (enabled ? "on" : "off") + "&7."));
            return 1;
        } catch (Exception ex) {
            EventCatalog.LOG.warn("Could not save event message settings", ex);
            source.sendSystemMessage(PlayerText.message(BAD + "Could not save message settings."));
            return 0;
        }
    }

    private static int debugComplete(CommandSourceStack source) {
        var player = source.getPlayer();
        var event = EventCatalog.active();
        if (player == null || data == null || event == null) return 0;
        var state = data.player(player, event);
        if (!state.contains("current")) return 0;
        var current = state.getCompound("current");
        current.putInt("progress", current.getInt("amount"));
        current.putBoolean("ready", true);
        data.setDirty();
        view(player, true);
        source.sendSystemMessage(PlayerText.message("&7Event mission completed. Claim the key in Missions."));
        return 1;
    }

    private static int setSpawn(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null || !EventCatalog.loaded()) {
            source.sendSystemMessage(PlayerText.message(BAD + "Run this in game after events have loaded."));
            return 0;
        }
        HitResult hit = player.pick(6.0, 1.0F, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) {
            source.sendSystemMessage(PlayerText.message(BAD + "Look at a block next to the desired empty space."));
            return 0;
        }
        var pos = block.getBlockPos().relative(block.getDirection());
        var next = new EventCatalog.Spawn(player.serverLevel().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ());
        try {
            EventSpawner.setSpawn(source.getServer(), next);
            source.sendSystemMessage(PlayerText.message(GOOD + "Event spawn saved at &f" + pos.toShortString() + "&7."));
            return 1;
        } catch (Exception ex) {
            source.sendSystemMessage(PlayerText.message(BAD + "Could not set event spawn. Check the target and server log."));
            EventCatalog.LOG.warn("Could not set event spawn", ex);
            return 0;
        }
    }

    private static int openMissions(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendSystemMessage(PlayerText.message(BAD + "This menu is available in game."));
            return 0;
        }
        try {
            return source.getServer().getCommands().getDispatcher().execute("missions", source);
        } catch (Exception ex) {
            EventCatalog.LOG.warn("Could not open Player Utils missions", ex);
            return 0;
        }
    }

    private static int status(CommandSourceStack source) {
        source.sendSystemMessage(PlayerText.message("&7Schedule"));
        if (EventCatalog.all().isEmpty())
            source.sendSystemMessage(PlayerText.message(BAD + "No schedules loaded. Check the server log."));
        for (EventCatalog.Event event : EventCatalog.all()) {
            String state = !event.ready ? "Unavailable" : event.active(Instant.now()) ? "Active" : "Scheduled or ended";
            source.sendSystemMessage(PlayerText.message("&f" + event.name + " &7[" + state + "] "
                    + event.start + " - " + event.end + " &8(" + event.available.size() + " missions)"));
        }
        return 1;
    }

    private static int stats(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        if (data == null) return 0;
        Map<String, Long> totals = data.totals();
        long total = totals.values().stream().mapToLong(Long::longValue).sum();
        source.sendSystemMessage(PlayerText.crateMessage("&7Event statistics"));
        source.sendSystemMessage(PlayerText.crateMessage("&7Total openings &f" + total));
        totals.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e ->
                source.sendSystemMessage(PlayerText.crateMessage("&8• &7" + e.getKey() + " &f" + e.getValue())));
        return 1;
    }
}
