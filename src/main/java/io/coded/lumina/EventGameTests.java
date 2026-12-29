package io.coded.lumina;

import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Development tests. Excluded from the release JAR. */
@GameTestHolder(LuminaMod.ID)
@PrefixGameTestTemplate(false)
public final class EventGameTests {
    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    @GameTest(template = "event_test_empty")
    public static void weeklySchedule(GameTestHelper helper) {
        var root = com.google.gson.JsonParser.parseString("{\"events\":[{},{}]}").getAsJsonObject();
        var now = java.time.Instant.parse("2026-01-01T00:00:00Z");
        check(EventCatalog.assignDates(root, now), "Dates were not assigned");
        var first = root.getAsJsonArray("events").get(0).getAsJsonObject();
        var second = root.getAsJsonArray("events").get(1).getAsJsonObject();
        check(first.get("endsAt").getAsString().equals("2026-01-08T00:00:00Z"), "Week duration is wrong");
        check(second.get("startsAt").equals(first.get("endsAt")), "Queued event has a gap");
        check(!EventCatalog.assignDates(root, now.plusSeconds(100)), "Persisted dates changed");
        var zone = java.time.ZoneId.of("Europe/Warsaw");
        check(EventCatalog.parseEnd("15.29.12", now, zone).equals(java.time.Instant.parse("2026-12-29T14:00:00Z")),
                "Local event end time is incorrect");
        check(EventCatalog.parseEnd("15.29.12", java.time.Instant.parse("2026-12-30T00:00:00Z"), zone)
                .equals(java.time.Instant.parse("2027-12-29T14:00:00Z")), "Year rollover failed");
        helper.succeed();
    }

    @GameTest(template = "event_test_empty")
    public static void luminaData(GameTestHelper helper) {
        ItemStack core = new ItemStack(LuminaMod.CORE.get());
        check(core.getMaxStackSize() == 1, "Core must not stack");
        check(LuminaCore.effect(core) == -1, "New core must be disabled");
        LuminaCore.setEffect(core, 2);
        LuminaCore.setUranium(core, 12);
        LuminaCore.setFuel(core, 800);
        LuminaCore.setUpgraded(core);
        ItemStack copy = core.copy();
        check(LuminaCore.effect(copy) == 2 && LuminaCore.uranium(copy) == 12, "Core data lost");
        check(LuminaCore.fuel(copy) == 800 && LuminaCore.upgraded(copy), "Fuel or upgrade lost");
        check(new ItemStack(LuminaMod.UPGRADER.get()).getMaxStackSize() == 1, "Upgrader must not stack");
        check(new ItemStack(LuminaMod.KEY.get()).getMaxStackSize() == 1, "Key must not stack");
        helper.succeed();
    }

    @GameTest(template = "event_test_empty")
    public static void missionsAndStatistics(GameTestHelper helper) {
        var player = FakePlayerFactory.getMinecraft(helper.getLevel());
        EventCatalog.Mission mission = new EventCatalog.Mission();
        mission.title = "Test mission";
        mission.kind = "deliver";
        mission.target = "minecraft:diamond";
        mission.description = "Test description";
        mission.amount = 2;
        EventCatalog.Event event = new EventCatalog.Event();
        event.id = "test";
        event.crate = "event";
        EventCatalog.Mission other = new EventCatalog.Mission();
        other.title = "Other mission"; other.kind = "mine"; other.target = "minecraft:stone";
        other.amount = 1; other.description = "Other";
        event.available = List.of(mission, other);
        EventData data = new EventData();
        CompoundTag first = data.player(player, event);
        long nonce = first.getCompound("current").getLong("nonce");
        check(data.reroll(player, event, nonce), "First event reroll failed");
        check(!data.reroll(player, event, first.getCompound("current").getLong("nonce")), "Extra reroll allowed");
        for (int i = 0; i < EventData.DAILY_LIMIT; i++) {
            CompoundTag state = data.player(player, event);
            check(state.contains("current"), "Mission should be available");
            data.complete(state, event.crate);
        }
        CompoundTag state = data.player(player, event);
        check(state.getInt("completed") == 8 && !state.contains("current"), "Daily limit not enforced");
        check(state.getCompound("pendingKeys").getInt("event") == 8, "Pending keys lost");
        data.recordOpen(player, "event");
        data.recordOpen(player, "event");
        data.recordOpen(player, "event_other");
        EventData restored = EventData.load(data.save(new CompoundTag(), helper.getLevel().registryAccess()),
                helper.getLevel().registryAccess());
        check(restored.totals().get("event") == 2L, "Crate totals not persisted");
        check(restored.totals().get("event_other") == 1L, "Crate totals not persisted");
        check(restored.existing(player.getUUID()).getInt("completed") == 8, "Mission progress not persisted");
        helper.succeed();
    }

    @GameTest(template = "event_test_empty")
    public static void playerUtilsIntegration(GameTestHelper helper) {
        check(PlayerText.text("<#83E568>&lEVENT").getString().equals("EVENT"), "Player Utils formatter unavailable");
        check(!EventCatalog.all().isEmpty(), "Event configuration failed to load");
        if (Boolean.getBoolean("createcraft.test.fullpack")) {
            check(EventCatalog.active() != null, "Astronomy must be active with the supplied pack");
            check(EventCatalog.active().available.size() == 16, "Some mission IDs are missing");
        }
        helper.succeed();
    }

    @GameTest(template = "event_test_empty")
    public static void coreFuelAndUpgrade(GameTestHelper helper) {
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "LuminaTest");
        var player = FakePlayerFactory.get(helper.getLevel(), profile);
        ItemStack core = new ItemStack(LuminaMod.CORE.get());
        player.getInventory().setItem(0, core);
        LuminaCore.setEffect(core, 0);
        LuminaMenu menu = new LuminaMenu(1, player.getInventory(), core);
        menu.getSlot(0).set(new ItemStack(LuminaMod.UPGRADER.get()));
        check(LuminaCore.upgraded(core), "Upgrader was not installed");
        check(!menu.getSlot(0).mayPlace(new ItemStack(LuminaMod.UPGRADER.get())), "Second upgrader accepted");
        LuminaCore.setUranium(core, 2);
        player.tickCount = 20;
        LuminaTicker.onTick(new PlayerTickEvent.Post(player));
        check(LuminaCore.fuel(core) == 1180 && LuminaCore.uranium(core) == 1, "Fuel not consumed");
        var effect = player.getEffect(LuminaCore.EFFECTS.getFirst());
        check(effect != null && effect.getAmplifier() == 1 && effect.getDuration() <= 300, "Level II effect missing");
        player.getInventory().setItem(0, ItemStack.EMPTY);
        player.tickCount = 40;
        LuminaTicker.onTick(new PlayerTickEvent.Post(player));
        check(LuminaCore.fuel(core) == 1180, "Removed core consumed fuel");
        helper.succeed();
    }
}
