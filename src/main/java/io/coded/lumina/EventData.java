package io.coded.lumina;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** Persistent world data for event missions and crate openings. */
public final class EventData extends SavedData {
    public static final int DAILY_LIMIT = 8;
    private CompoundTag players = new CompoundTag();
    private CompoundTag openings = new CompoundTag();
    private CompoundTag deliveries = new CompoundTag();
    private long counterEnd;

    public static EventData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(EventData::new, EventData::load, null), "createcraft_event_data");
    }

    static EventData load(CompoundTag tag, HolderLookup.Provider lookup) {
        EventData data = new EventData();
        data.players = tag.getCompound("players");
        data.openings = tag.getCompound("openings");
        data.deliveries = tag.getCompound("deliveries");
        data.counterEnd = tag.getLong("counterEnd");
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.put("players", players);
        tag.put("openings", openings);
        tag.put("deliveries", deliveries);
        tag.putLong("counterEnd", counterEnd);
        return tag;
    }

    public CompoundTag player(ServerPlayer player, EventCatalog.Event event) {
        String id = player.getUUID().toString();
        if (!players.contains(id)) {
            players.put(id, new CompoundTag());
            setDirty();
        }
        CompoundTag state = players.getCompound(id);
        long today = LocalDate.now(ZoneOffset.UTC).toEpochDay();
        if (state.getLong("day") != today) {
            state.putLong("day", today);
            state.putInt("completed", 0);
            state.putInt("eventRerolls", 0);
            state.remove("current");
            setDirty();
        }
        if (event != null && !event.id.equals(state.getString("event"))) {
            state.putString("event", event.id);
            state.remove("current");
            state.remove("last");
            setDirty();
        }
        if (event != null && state.contains("current")) {
            CompoundTag current = state.getCompound("current");
            boolean present = event.available.stream().anyMatch(m -> m.title.equals(current.getString("title"))
                    && m.kind.equals(current.getString("kind")) && m.target.equals(current.getString("target"))
                    && m.needs().stream().mapToInt(n -> n.amount).sum() == current.getInt("amount"));
            if (!present) {
                state.remove("current");
                setDirty();
            }
        }
        if (event != null && state.getInt("completed") < DAILY_LIMIT && !state.contains("current")) {
            List<EventCatalog.Mission> choices = new ArrayList<>(event.available);
            if (choices.size() > 1) choices.removeIf(m -> m.title.equals(state.getString("last")));
            EventCatalog.Mission mission = choices.get(ThreadLocalRandom.current().nextInt(choices.size()));
            CompoundTag current = new CompoundTag();
            current.putString("title", mission.title);
            current.putString("kind", mission.kind);
            current.putString("target", mission.target);
            current.putString("description", mission.description);
            current.putInt("amount", mission.needs().stream().mapToInt(n -> n.amount).sum());
            var needs = new net.minecraft.nbt.ListTag();
            for (var need : mission.needs()) {
                var entry = new CompoundTag();
                entry.putString("target", need.target);
                entry.putInt("amount", need.amount);
                needs.add(entry);
            }
            current.put("needs", needs);
            current.putInt("progress", 0);
            long nonce = state.getLong("nonce") + 1;
            state.putLong("nonce", nonce);
            current.putLong("nonce", nonce);
            state.put("current", current);
            setDirty();
        }
        return state;
    }

    public void complete(CompoundTag state, String crate) {
        state.putString("last", state.getCompound("current").getString("title"));
        state.remove("current");
        state.putInt("completed", Math.min(DAILY_LIMIT, state.getInt("completed") + 1));
        CompoundTag pending = state.getCompound("pendingKeys");
        pending.putInt(crate, pending.getInt(crate) + 1);
        state.put("pendingKeys", pending);
        setDirty();
    }

    public boolean reroll(ServerPlayer player, EventCatalog.Event event, long nonce) {
        CompoundTag state = player(player, event);
        if (!state.contains("current") || state.getInt("eventRerolls") >= 1) return false;
        CompoundTag current = state.getCompound("current");
        String old = current.getString("title");
        if (current.getLong("nonce") != nonce || event.available.stream().noneMatch(m -> !m.title.equals(old))) return false;
        state.putString("last", old);
        state.remove("current");
        state.putInt("eventRerolls", 1);
        player(player, event);
        setDirty();
        return true;
    }

    public CompoundTag existing(UUID id) {
        return players.getCompound(id.toString());
    }

    public void recordOpen(ServerPlayer player, String crate) {
        CompoundTag type = openings.getCompound(crate);
        type.putLong("total", type.getLong("total") + 1);
        openings.put(crate, type);
        setDirty();
    }

    public Map<String, Long> totals() {
        Map<String, Long> result = new LinkedHashMap<>();
        for (String crate : openings.getAllKeys()) result.put(crate, openings.getCompound(crate).getLong("total"));
        return result;
    }

    public CompoundTag deliveries() { return deliveries; }
    public long counterEnd() { return counterEnd; }
    public void counterEnd(long value) { counterEnd = value; setDirty(); }

}
