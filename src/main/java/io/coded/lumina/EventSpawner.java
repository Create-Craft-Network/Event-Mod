package io.coded.lumina;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Keeps one event crate at the configured spawn using Player Utils' block registry. */
public final class EventSpawner {
    private static String lastSchedule;
    private static boolean refreshLabel = true;
    private static boolean needsReload;
    private static long lastCounterSecond = Long.MIN_VALUE;

    private static Path blocksFile() {
        return FMLPaths.CONFIGDIR.get().resolve("createcraft-player-utils").resolve("crate-blocks.json");
    }

    private static JsonArray readSpots() throws IOException {
        Path file = blocksFile();
        return Files.exists(file) ? JsonParser.parseString(Files.readString(file)).getAsJsonArray() : new JsonArray();
    }

    private static boolean at(JsonElement element, EventCatalog.Spawn p) {
        if (!element.isJsonObject()) return false;
        var spot = element.getAsJsonObject();
        try {
            return spot.has("dim") && spot.has("x") && spot.has("y") && spot.has("z")
                    && p.dimension.equals(spot.get("dim").getAsString())
                    && p.x == spot.get("x").getAsInt() && p.y == spot.get("y").getAsInt()
                    && p.z == spot.get("z").getAsInt();
        } catch (RuntimeException ex) { return false; }
    }

    private static ServerLevel level(MinecraftServer server, EventCatalog.Spawn p) {
        ResourceLocation id = ResourceLocation.tryParse(p.dimension);
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    private static BlockPos pos(EventCatalog.Spawn p) { return new BlockPos(p.x, p.y, p.z); }
    private static String labelTag(EventCatalog.Spawn p) {
        return "cc_event_spawn_" + p.x + "_" + p.y + "_" + p.z;
    }

    private static void command(MinecraftServer server, String command) throws Exception {
        server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack().withSuppressedOutput());
    }

    private static void reloadSpots(MinecraftServer server) throws Exception {
        if (needsReload) {
            command(server, "crate reload");
            needsReload = false;
        }
    }

    private static void saveSpots(JsonArray spots) throws IOException {
        Path file = blocksFile();
        Files.createDirectories(file.getParent());
        needsReload = true;
        EventCatalog.write(file, new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(spots) + "\n");
    }

    private static EventCatalog.Spawn defaultSpawn(MinecraftServer server) throws IOException {
        ServerLevel level = server.overworld();
        BlockPos center = level.getSharedSpawnPos();
        JsonArray spots = readSpots();
        int[][] offsets = {{3, 0}, {-3, 0}, {0, 3}, {0, -3}, {3, 3}, {-3, -3}, {3, -3}, {-3, 3}};
        for (int[] offset : offsets) {
            int x = center.getX() + offset[0], z = center.getZ() + offset[1];
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos pos = new BlockPos(x, y, z);
            var candidate = new EventCatalog.Spawn(level.dimension().location().toString(), x, y, z);
            if (level.isOutsideBuildHeight(pos) || !level.getBlockState(pos).isAir()
                    || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) continue;
            boolean occupied = false;
            for (JsonElement spot : spots) if (at(spot, candidate)) occupied = true;
            if (!occupied) return candidate;
        }
        return null;
    }

    private static void label(MinecraftServer server, EventCatalog.Spawn p, EventCatalog.Event event) throws Exception {
        String prefix = "execute in " + p.dimension + " run ";
        String selector = "@e[type=minecraft:text_display,tag=" + labelTag(p) + "]";
        ServerLevel level = level(server, p);
        if (event == null) {
            command(server, "execute in " + p.dimension + " if entity " + selector + " run kill " + selector);
            return;
        }
        long remaining = Math.max(0, event.end.getEpochSecond() - Instant.now().getEpochSecond());
        String timer = "Remaining " + remaining / 86400 + "d " + (remaining % 86400) / 3600 + "h "
                + (remaining % 3600) / 60 + "m " + remaining % 60 + "s";
        var title = Component.literal(event.name).withStyle(style ->
                style.withColor(Integer.parseInt(event.color.substring(1), 16)).withBold(true))
                .append(Component.literal("\n" + timer).withStyle(style -> style.withColor(0xB88CFF).withBold(true)))
                .append(Component.literal("\nRight-click to open").withStyle(ChatFormatting.GRAY));
        String json = Component.Serializer.toJson(title, server.registryAccess());
        var existing = level.getEntitiesOfClass(Display.TextDisplay.class,
                new AABB(p.x - 2, p.y, p.z - 2, p.x + 3, p.y + 5, p.z + 3),
                entity -> entity.getTags().contains(labelTag(p)));
        if (!existing.isEmpty()) {
            command(server, prefix + "data merge entity " + selector + " {text:" + StringTag.valueOf(json) + "}");
            return;
        }
        command(server, prefix + "summon minecraft:text_display " + (p.x + 0.5) + " " + (p.y + 1.45)
                + " " + (p.z + 0.5) + " {billboard:\"center\",background:0,shadow:1b,Tags:[\""
                + labelTag(p) + "\"],text:" + StringTag.valueOf(json) + "}");
    }

    private static void remove(MinecraftServer server, EventCatalog.Spawn p) throws Exception {
        ServerLevel level = level(server, p);
        if (level == null) return;
        JsonArray spots = readSpots();
        boolean removed = false;
        for (int i = spots.size() - 1; i >= 0; i--) {
            JsonElement spot = spots.get(i);
            if (at(spot, p) && spot.getAsJsonObject().has("crate")
                    && EventCatalog.managed(spot.getAsJsonObject().get("crate").getAsString())) {
                spots.remove(i);
                removed = true;
            }
        }
        if (removed) {
            BlockPos pos = pos(p);
            level.getChunkAt(pos);
            saveSpots(spots);
            if (level.getBlockState(pos).is(Blocks.PURPLE_SHULKER_BOX)) {
                if (level.getBlockEntity(pos) instanceof Container contents && !contents.isEmpty())
                    EventCatalog.LOG.warn("Leaving the occupied shulker box at {} in place.", pos);
                else level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
            label(server, p, null);
            reloadSpots(server);
        }
    }

    public static void setSpawn(MinecraftServer server, EventCatalog.Spawn next) throws Exception {
        ServerLevel level = level(server, next);
        if (level == null || level.isOutsideBuildHeight(pos(next)) || !level.getWorldBorder().isWithinBounds(pos(next)))
            throw new IllegalArgumentException("Invalid spawn position.");
        if (!level.getBlockState(pos(next)).isAir())
            throw new IllegalArgumentException("The selected block must be empty.");
        for (JsonElement spot : readSpots())
            if (at(spot, next)) throw new IllegalArgumentException("A crate already occupies that position.");
        EventCatalog.Spawn old = EventCatalog.spawn();
        EventCatalog.setSpawn(next);
        if (old != null) remove(server, old);
        lastSchedule = null;
        refreshLabel = true;
        reconcile(server);
    }

    public static void reconcile(MinecraftServer server) {
        if (!EventCatalog.loaded()) return;
        try {
            EventCatalog.Event event = EventCatalog.active();
            EventCatalog.Spawn p = EventCatalog.spawn();
            if (p == null && event != null) {
                p = defaultSpawn(server);
                if (p == null) throw new IOException("No free, supported block near world spawn. Use /event setspawn.");
                EventCatalog.setSpawn(p);
            }
            if (p == null) return;
            if (event == null) {
                remove(server, p);
                reloadSpots(server);
                return;
            }
            ServerLevel level = level(server, p);
            if (level == null) throw new IOException("Event spawn dimension is not loaded: " + p.dimension);
            BlockPos pos = pos(p);
            if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos))
                throw new IOException("Event spawn is outside the world.");
            level.getChunkAt(pos);
            JsonArray spots = readSpots();
            JsonElement existing = null;
            for (JsonElement spot : spots) if (at(spot, p)) { existing = spot; break; }
            if (existing != null && (!existing.getAsJsonObject().has("crate")
                    || !EventCatalog.managed(existing.getAsJsonObject().get("crate").getAsString())))
                throw new IOException("Another Player Utils crate occupies the event spawn.");
            if (!level.getBlockState(pos).isAir() && (existing == null || !level.getBlockState(pos).is(Blocks.PURPLE_SHULKER_BOX)))
                throw new IOException("The event spawn is occupied. Use /event setspawn.");
            boolean changed = existing == null || !event.crate.equals(existing.getAsJsonObject().get("crate").getAsString());
            if (changed) {
                if (existing != null) spots.remove(existing);
                var spot = new com.google.gson.JsonObject();
                spot.addProperty("crate", event.crate);
                spot.addProperty("dim", p.dimension);
                spot.addProperty("x", p.x); spot.addProperty("y", p.y); spot.addProperty("z", p.z);
                spots.add(spot);
                saveSpots(spots);
            }
            if (level.getBlockState(pos).isAir()) level.setBlockAndUpdate(pos, Blocks.PURPLE_SHULKER_BOX.defaultBlockState());
            reloadSpots(server);
            if (changed || refreshLabel) {
                refreshLabel = true;
                label(server, p, event);
                refreshLabel = false;
                EventCatalog.LOG.info("Event crate {} is at {} {} {} {}", event.crate, p.dimension, p.x, p.y, p.z);
            }
        } catch (Exception ex) {
            EventCatalog.LOG.warn("Could not reconcile event spawn: {}", ex.toString());
        }
    }

    @SubscribeEvent public void tick(ServerTickEvent.Post event) {
        int tick = event.getServer().getTickCount();
        if (tick % 20 != 0) return;
        var active = EventCatalog.active();
        String schedule = active == null ? "" : active.id;
        long second = EventCatalog.counterEnd() / 1000L;
        if (!Objects.equals(lastSchedule, schedule) || tick % 600 == 0 || second != lastCounterSecond) {
            lastSchedule = schedule;
            lastCounterSecond = second;
            reconcile(event.getServer());
        }
    }

    public static void reset() {
        lastSchedule = null;
        refreshLabel = true;
        needsReload = false;
        lastCounterSecond = Long.MIN_VALUE;
    }
}
