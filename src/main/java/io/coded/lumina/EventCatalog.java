package io.coded.lumina;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.DateTimeException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Server-side schedule and Player Utils crate configuration. */
public final class EventCatalog {
    public static final Logger LOG = LoggerFactory.getLogger("CreateCraft Events");
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static volatile List<Event> events = List.of();
    private static volatile Spawn spawn;
    private static volatile boolean loaded;
    private static volatile int broadcastMinutes = 10;
    private static volatile boolean broadcastEnabled = true;

    public static final class Spawn {
        public String dimension;
        public int x, y, z;
        public Spawn() {}
        public Spawn(String dimension, int x, int y, int z) {
            this.dimension = dimension;
            this.x = x; this.y = y; this.z = z;
        }
    }

    public static final class Prize {
        public String item;
        public int count = 1;
        public int weight;
        public boolean announce;
        public boolean exclusive;
    }

    public static final class Mission {
        public String title, kind, target, description;
        public int amount;
        public List<Requirement> requirements = new ArrayList<>();

        public List<Requirement> needs() {
            if (!requirements.isEmpty()) return requirements;
            Requirement single = new Requirement();
            single.target = target;
            single.amount = amount;
            return List.of(single);
        }
    }
    public static final class Requirement {
        public String target;
        public int amount;
    }

    public static final class Event {
        public String id, crate, name, color, startsAt, endsAt;
        public List<Prize> prizes = new ArrayList<>();
        public List<Mission> missions = new ArrayList<>();
        public transient Instant start, end;
        public transient boolean ready;
        public transient List<Mission> available = List.of();
        public boolean active(Instant now) {
            return ready && !now.isBefore(start) && now.isBefore(end);
        }
    }

    private static final class Config {
        public int broadcastMinutes = 10;
        public boolean broadcastEnabled = true;
        Spawn spawn;
        List<Event> events = new ArrayList<>();
    }
    private EventCatalog() {}

    public static boolean managed(String crate) {
        return "event".equals(crate) || (crate != null && crate.matches("event_[a-z0-9_]+"));
    }

    public static Event active() {
        Instant now = Instant.now();
        return events.stream().filter(e -> e.active(now)).findFirst().orElse(null);
    }

    public static Event activeCrate(String crate) {
        Event current = active();
        return current != null && current.crate.equals(crate) ? current : null;
    }

    public static List<Event> all() { return events; }
    public static Spawn spawn() { return spawn; }
    public static boolean loaded() { return loaded; }
    public static int broadcastMinutes() { return broadcastMinutes; }
    public static boolean broadcastEnabled() { return broadcastEnabled; }

    public static void setBroadcast(Boolean enabled, Integer minutes) throws IOException {
        Path file = FMLPaths.CONFIGDIR.get().resolve("createcraft-events.json");
        JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        if (enabled != null) root.addProperty("broadcastEnabled", enabled);
        if (minutes != null) root.addProperty("broadcastMinutes", minutes);
        write(file, JSON.toJson(root) + "\n");
        if (enabled != null) broadcastEnabled = enabled;
        if (minutes != null) broadcastMinutes = minutes;
    }

    public static void setSpawn(Spawn position) throws IOException {
        Path file = FMLPaths.CONFIGDIR.get().resolve("createcraft-events.json");
        JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        root.add("spawn", JSON.toJsonTree(position));
        write(file, JSON.toJson(root) + "\n");
        spawn = position;
    }

    public static long counterEnd() {
        return events.stream().filter(e -> e.ready)
                .min(java.util.Comparator.comparing(e -> e.start))
                .map(e -> e.end.toEpochMilli()).orElse(0L);
    }

    public static Instant adjustCounter(MinecraftServer server, String operation, long amount) throws Exception {
        Instant now = Instant.now();
        Event selected = events.stream().filter(e -> e.ready && e.end.isAfter(now))
                .min(java.util.Comparator.comparing(e -> e.start)).orElseGet(
                        () -> events.stream().filter(e -> e.ready)
                                .max(java.util.Comparator.comparing(e -> e.end))
                                .orElseThrow(() -> new IllegalArgumentException("No available event schedule")));
        Instant end = switch (operation) {
            case "set" -> now.plusMillis(amount);
            case "add" -> selected.end.plusMillis(amount);
            default -> selected.end.minusMillis(amount).isBefore(now) ? now : selected.end.minusMillis(amount);
        };
        Path file = FMLPaths.CONFIGDIR.get().resolve("createcraft-events.json");
        String previous = Files.readString(file);
        JsonObject root = JsonParser.parseString(previous).getAsJsonObject();
        for (JsonElement element : root.getAsJsonArray("events")) {
            JsonObject entry = element.getAsJsonObject();
            if (selected.id.equals(entry.get("id").getAsString())) {
                entry.addProperty("endsAt", end.toString());
            }
        }
        validate(JSON.fromJson(root, Config.class).events);
        write(file, JSON.toJson(root) + "\n");
        if (!reload(server)) {
            write(file, previous);
            reload(server);
            throw new IOException("Could not reload the schedule");
        }
        return end;
    }

    static Instant parseEnd(String value, Instant now, ZoneId zone) {
        String[] parts = value.split("\\.", -1);
        if (parts.length != 3) throw new IllegalArgumentException("Use hour.day.month");
        int hour = Integer.parseInt(parts[0]), day = Integer.parseInt(parts[1]), month = Integer.parseInt(parts[2]);
        if (hour < 0 || hour > 23) throw new IllegalArgumentException("Invalid hour");
        int year = now.atZone(zone).getYear();
        for (int y = year; y <= year + 8; y++) {
            try {
                Instant candidate = LocalDate.of(y, month, day).atTime(hour, 0).atZone(zone).toInstant();
                if (candidate.isAfter(now)) return candidate;
            } catch (DateTimeException ignored) { }
        }
        throw new IllegalArgumentException("Invalid date");
    }

    public static boolean reload(MinecraftServer server) {
        events = List.of();
        spawn = null;
        loaded = false;
        try {
            Path dir = FMLPaths.CONFIGDIR.get();
            Files.createDirectories(dir);
            Path file = dir.resolve("createcraft-events.json");
            if (Files.notExists(file)) {
                try (var stream = EventCatalog.class.getResourceAsStream("/default-events.json")) {
                    if (stream == null) throw new IOException("Missing default event configuration");
                    JsonObject root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                    JsonObject first = root.getAsJsonArray("events").get(0).getAsJsonObject();
                    Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
                    first.addProperty("startsAt", now.toString());
                    first.addProperty("endsAt", now.plus(7, ChronoUnit.DAYS).toString());
                    write(file, JSON.toJson(root) + "\n");
                }
            }
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (updateAstronomyMissions(root)) write(file, JSON.toJson(root) + "\n");
            if (updateAstronomyRewards(root)) write(file, JSON.toJson(root) + "\n");
            if (updateMissionKinds(root)) write(file, JSON.toJson(root) + "\n");
            boolean datesAssigned = assignDates(root, Instant.now().truncatedTo(ChronoUnit.SECONDS));
            Config config = JSON.fromJson(root, Config.class);
            if (config == null || config.events == null) throw new IllegalArgumentException("Missing events");
            broadcastMinutes = Math.max(1, config.broadcastMinutes);
            broadcastEnabled = config.broadcastEnabled;
            if (config.spawn != null) id(config.spawn.dimension);
            validate(config.events);
            if (datesAssigned) write(file, JSON.toJson(root) + "\n");
            installCrates(dir, config.events);
            int result = server.getCommands().getDispatcher().execute("crate reload",
                    server.createCommandSourceStack().withSuppressedOutput());
            if (result != 1) throw new IOException("Player Utils could not reload crates");
            events = List.copyOf(config.events);
            spawn = config.spawn;
            loaded = true;
            LOG.info("Loaded {} event schedules", events.size());
            return true;
        } catch (Exception ex) {
            LOG.error("Event schedules could not be loaded. Event crates remain closed.", ex);
            return false;
        }
    }

    private static boolean updateMissionKinds(JsonObject root) {
        if (root.has("astronomyMissionKindRevision")) return false;
        for (var element : root.getAsJsonArray("events")) {
            var event = element.getAsJsonObject();
            if (!event.get("id").getAsString().equals("astronomy")) continue;
            for (var mission : event.getAsJsonArray("missions")) {
                var m = mission.getAsJsonObject();
                String title = m.get("title").getAsString();
                if (title.equals("Zero-G Hydraulics")) m.addProperty("kind", "deliver");
                if (title.equals("Deep Core Drilling")) m.addProperty("kind", "place");
            }
        }
        root.addProperty("astronomyMissionKindRevision", 1);
        return true;
    }

    private static boolean updateAstronomyRewards(JsonObject root) throws IOException {
        if (root.has("astronomyRewardsRevision")) return false;
        try (var stream = EventCatalog.class.getResourceAsStream("/default-events.json")) {
            if (stream == null) throw new IOException("Missing default events");
            var defaults = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonArray("events").get(0).getAsJsonObject();
            for (var element : root.getAsJsonArray("events")) {
                var event = element.getAsJsonObject();
                if (!event.get("id").getAsString().equals("astronomy")) continue;
                event.add("prizes", defaults.getAsJsonArray("prizes").deepCopy());
                for (var mission : event.getAsJsonArray("missions")) {
                    var m = mission.getAsJsonObject();
                    if (m.get("title").getAsString().equals("Quantum Entanglement"))
                        m.addProperty("kind", "deliver");
                }
            }
        }
        root.addProperty("astronomyRewardsRevision", 1);
        return true;
    }

    private static boolean updateAstronomyMissions(JsonObject root) throws IOException {
        if (root.has("astronomyMissionRevision")) return false;
        try (var stream = EventCatalog.class.getResourceAsStream("/default-events.json")) {
            if (stream == null) throw new IOException("Missing default missions");
            var defaults = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonArray("events").get(0).getAsJsonObject().getAsJsonArray("missions");
            for (var element : root.getAsJsonArray("events")) {
                var event = element.getAsJsonObject();
                if (!event.get("id").getAsString().equals("astronomy")) continue;
                var missions = event.getAsJsonArray("missions");
                var titles = new HashSet<String>();
                for (var mission : missions) {
                    var m = mission.getAsJsonObject();
                    String title = m.get("title").getAsString();
                    titles.add(title);
                    if (title.equals("Void Fisherman") && m.get("amount").getAsInt() == 4)
                        m.addProperty("amount", 2);
                }
                for (var mission : defaults) {
                    var m = mission.getAsJsonObject();
                    if (titles.add(m.get("title").getAsString())) missions.add(m.deepCopy());
                }
            }
        }
        root.addProperty("astronomyMissionRevision", 1);
        return true;
    }

    /** Undated events follow the preceding event for seven days. Dates are persisted on reload. */
    static boolean assignDates(JsonObject root, Instant now) {
        JsonArray definitions = root.getAsJsonArray("events");
        if (definitions == null) throw new IllegalArgumentException("Missing events");
        Instant previousEnd = null;
        boolean changed = false;
        for (JsonElement element : definitions) {
            JsonObject event = element.getAsJsonObject();
            Instant start;
            if (!event.has("startsAt") || event.get("startsAt").isJsonNull()) {
                start = previousEnd == null ? now : previousEnd;
                event.addProperty("startsAt", start.toString());
                changed = true;
            } else start = Instant.parse(event.get("startsAt").getAsString());
            if (!event.has("endsAt") || event.get("endsAt").isJsonNull()) {
                previousEnd = start.plus(7, ChronoUnit.DAYS);
                event.addProperty("endsAt", previousEnd.toString());
                changed = true;
            } else previousEnd = Instant.parse(event.get("endsAt").getAsString());
        }
        return changed;
    }

    private static ResourceLocation id(String value) {
        ResourceLocation id = value == null ? null : ResourceLocation.tryParse(value);
        if (id == null) throw new IllegalArgumentException("Invalid resource ID: " + value);
        return id;
    }

    private static void validate(List<Event> definitions) {
        Set<String> ids = new HashSet<>(), crates = new HashSet<>();
        Set<String> seenPrizes = new HashSet<>(), exclusivePrizes = new HashSet<>();
        for (Event e : definitions) {
            if (e == null || e.id == null || !e.id.matches("[a-z0-9_]+") || !ids.add(e.id)
                    || !managed(e.crate) || !crates.add(e.crate) || e.name == null
                    || e.color == null || !e.color.matches("#[0-9a-fA-F]{6}"))
                throw new IllegalArgumentException("Invalid or duplicate event definition");
            e.start = Instant.parse(e.startsAt);
            e.end = Instant.parse(e.endsAt);
            if (!e.start.isBefore(e.end)) throw new IllegalArgumentException("Invalid schedule: " + e.id);
            int total = 0;
            boolean ready = true;
            if (e.prizes == null || e.prizes.isEmpty()) throw new IllegalArgumentException("No prizes: " + e.id);
            for (Prize p : e.prizes) {
                if (p == null || p.count < 1 || p.count > 4096 || p.weight < 1 || p.weight > 100)
                    throw new IllegalArgumentException("Invalid prize in " + e.id);
                total += p.weight;
                ResourceLocation prizeId = id(p.item);
                String key = prizeId.toString();
                boolean exclusive = p.exclusive || key.equals(LuminaCore.CORE_ID) || key.equals(LuminaCore.UPGRADER_ID);
                if (exclusivePrizes.contains(key) || (exclusive && seenPrizes.contains(key)))
                    throw new IllegalArgumentException("Exclusive prize reused: " + key);
                seenPrizes.add(key);
                if (exclusive) exclusivePrizes.add(key);
                if (!BuiltInRegistries.ITEM.containsKey(prizeId)) {
                    LOG.error("Event {} requires missing item {}", e.id, p.item);
                    ready = false;
                }
            }
            if (total != 100) throw new IllegalArgumentException("Prize weights must total 100: " + e.id);
            List<Mission> available = new ArrayList<>();
            if (e.missions == null) throw new IllegalArgumentException("Missing missions: " + e.id);
            for (Mission m : e.missions) {
                if (m == null || m.title == null || m.description == null || m.amount < 1
                        || !Set.of("deliver", "place", "mine", "fish", "craft").contains(m.kind))
                    throw new IllegalArgumentException("Invalid mission in " + e.id);
                ResourceLocation target = id(m.target);
                boolean exists = switch (m.kind) {
                    case "mine" -> BuiltInRegistries.BLOCK.containsKey(target);
                    case "place" -> BuiltInRegistries.BLOCK.containsKey(target) && BuiltInRegistries.ITEM.containsKey(target);
                    default -> BuiltInRegistries.ITEM.containsKey(target);
                };
                for (Requirement need : m.needs()) {
                    if (need.amount < 1 || !BuiltInRegistries.ITEM.containsKey(id(need.target))) exists = false;
                }
                if (exists) available.add(m);
                else LOG.warn("Event {} cannot offer mission {} because {} is missing", e.id, m.title, m.target);
            }
            e.available = List.copyOf(available);
            e.ready = ready && !available.isEmpty();
        }
        for (int i = 0; i < definitions.size(); i++) {
            for (int j = i + 1; j < definitions.size(); j++) {
                Event a = definitions.get(i), b = definitions.get(j);
                if (a.start.isBefore(b.end) && b.start.isBefore(a.end))
                    throw new IllegalArgumentException("Overlapping event schedules: " + a.id + " and " + b.id);
            }
        }
    }

    private static void installCrates(Path dir, List<Event> definitions) throws IOException {
        Path file = dir.resolve("createcraft-player-utils-crates.json");
        if (!Files.exists(file)) throw new IOException("Player Utils crate configuration was not created");
        JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        JsonObject crates = root.getAsJsonObject("crates");
        if (crates == null) throw new IOException("Player Utils configuration has no crates object");
        boolean changed = false;
        for (Event e : definitions) {
            if (e.id.equals("astronomy")) {
                var order = List.of("createcraft_lumina:lumina_core", "createcraft_lumina:lumina_upgrader",
                        "rocketnautics:jetpack", "minecraft:netherite_ingot", "createnuclear:uranium_rod",
                        "numismatics:sprocket", "minecraft:diamond", "minecraft:amethyst_shard",
                        "rocketnautics:titanium_ingot");
                e.prizes.sort(java.util.Comparator.comparingInt(p -> {
                    int index = order.indexOf(p.item);
                    return index < 0 ? Integer.MAX_VALUE : index;
                }));
            }
            JsonElement old = crates.get(e.crate);
            if (old != null && (!old.isJsonObject() || !old.getAsJsonObject().has("createcraft_event")
                    || !old.getAsJsonObject().get("createcraft_event").getAsBoolean()))
                throw new IOException("Crate ID is already owned by another configuration: " + e.crate);
            JsonObject crate = new JsonObject();
            crate.addProperty("createcraft_event", true);
            crate.addProperty("name", e.name);
            crate.addProperty("color", e.color);
            crate.addProperty("block", "minecraft:purple_shulker_box");
            crate.addProperty("how_to_get", "Complete /event missions to earn Event Crate Keys.");
            crate.add("prizes", JSON.toJsonTree(e.prizes));
            if (!crate.equals(old)) {
                crates.add(e.crate, crate);
                changed = true;
            }
        }
        if (changed) write(file, JSON.toJson(root) + "\n");
    }

    static void write(Path file, String text) throws IOException {
        Path temp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
        Files.writeString(temp, text, StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
