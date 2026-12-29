# CreateCraft Events

NeoForge 1.21.1 addon for CreateCraft Player Utils 2.0.0. The first scheduled event is **Astronomy**. The mod provides virtual event keys, rotating missions, a spawn crate, persistent opening totals and the Lumina equipment.

## Installation

Use Java 21, Minecraft 1.21.1 and NeoForge 21.1.265 or a later 21.1 release. Install **CreateCraft Player Utils 2.0.0** and the mods that supply the configured rewards and mission targets. Install the same event mod on the server and clients.

Replace the previous CreateCraft Events or Lumina JAR with `createcraft-event-1.3.0.jar`. These versions share the mod ID `createcraft_lumina`. Keep Player Utils installed. The event JAR does not include Player Utils.

Back up the world and configuration before installing on a production server. The first start creates `config/createcraft-events.json` and schedules Astronomy for seven days from that start. Existing schedules are retained on subsequent starts.

## Playing

Use `/missions`, `/event` or `/event missions` to open Player Utils' Daily Missions window. The event mission appears above the regular missions. Each player receives one random event mission at a time. Completing it credits one virtual Event Crate Key through Player Utils and immediately selects the next mission. The limit is eight completions per UTC day. One event reroll is available per UTC day. Deliver missions use the **Hand in** button. Mining, placing and fishing missions progress through the corresponding in-game actions. Creative and spectator players do not earn progress.

Event crate rewards are delivered five seconds after opening. Pending rewards are saved and delivered when an offline player returns. Event missions award virtual keys only. Legacy physical keys cannot open event crates.

Right-click a Lumina Core to choose a beacon effect and insert raw uranium. One uranium supplies 60 seconds of operation. The core stores its fuel and can maintain one selected effect at a time. Only one core can grant an effect to a player at a time. The effect lasts up to 15 seconds after the core is removed. It stops being refreshed when fuel runs out.

Insert a Lumina Upgrader into the same slot to install it permanently. It raises the chosen effect to level II. The core still consumes uranium. Each core accepts one upgrader. The supplied blue sprite is used for the core, and a violet variant distinguishes the upgrader.

## Administration

| Command | Purpose |
| --- | --- |
| `/event status` | Show schedules, availability and mission counts. |
| `/event set time <hour.day.month>` | Set the current or next event to run from now until the next occurrence of that local date and hour. Example `/event set time 15.29.12`. |
| `/event setspawn` | Look at a block face to select the adjacent empty space for the managed crate. |
| `/event reload` | Reload the event configuration and update Player Utils' crate definitions. |
| `/crate stats` | Show total openings and counts by crate. |
| `/crate set event` | Place an additional Astronomy crate using the native Player Utils command. |
| `/crate give <player> event [amount]` | Grant native virtual event keys using Player Utils. |

The managed crate is placed near the world spawn on first activation. Its position is saved in the event configuration. Choose a suitable location with `/event setspawn` if the default is unsuitable. The mod will not overwrite an occupied block or another crate. When a scheduled event ends, the managed crate is removed and event crates are closed. Extra crates placed with `/crate set` remain in the world and cannot be opened after the event ends.

Opening totals, mission state and pending rewards are stored in the world's `data/createcraft_event_data.dat`. Player Utils retains its own crate configuration and virtual key files. Back up these files with the world. The time command uses the server's local time zone and chooses the next occurrence if the date has already passed this year. It rejects schedules that overlap.

## Scheduling and rewards

The server reads `config/createcraft-events.json`. Every event requires a unique `id`, a unique crate ID of `event` or `event_<name>`, a name, a hex color, prizes and missions. Schedules cannot overlap. Add the next event before the current one ends, then run `/event reload`. Omit `startsAt` and `endsAt` to queue a seven-day event immediately after the preceding definition. The assigned UTC dates are saved on reload. Explicit ISO-8601 UTC times can also be used. A new theme and its unique items must be supplied in the next definition. Astronomy does not automatically repeat.

Prize weights must total 100. Astronomy uses 1% Lumina Core, 2% Lumina Upgrader, 5% netherite ingot, 10% raw uranium, 3% jetpack, 20% diamonds, 19% amethyst shards and 40% titanium ingots. Player Utils determines rarity labels and colors from the weights. Mark unique prizes with `"exclusive": true` to prevent their reuse in later definitions. Keep past definitions in the file to preserve that check. The Lumina Core and Upgrader are always treated as exclusive. Custom event items have stack size one and are included in both `#minecraft:event_item` and `#createcraft_lumina:event_item`. No crafting recipes for these items are provided.

Each mission has a `title`, `kind`, `target`, `amount` and `description`. Supported kinds are `deliver`, `place`, `mine` and `fish`. A missing mission target is logged and skipped. A missing prize disables that event until the required mod or item is available. Event definitions must use distinct crate IDs. Keep exclusive items out of later prize pools to preserve their limited availability.

## Building

The project includes the Gradle wrapper and the provided Player Utils 2.0.0 JAR in `libs` for compilation. The dependency is compile-only and is never embedded in the output.

On Windows run

```powershell
./gradlew.bat build
```

The release JAR is written to `build/libs/createcraft-event-1.3.0.jar`. The first build needs internet access to obtain Gradle and NeoForge dependencies.

Run the development GameTests with

```powershell
./gradlew.bat runGameTestServer
```

The base test environment does not contain the full modpack. Missing event reward IDs are therefore expected in its log. The tests cover item data, fuel and upgrading, daily mission limits, persistent statistics and Player Utils loading.

For a dedicated-server test with the event's required mods, stage a separate copy and provide a legally accepted Minecraft EULA in `run-pack-server/eula.txt`. The test uses an isolated world. The following commands do not change the production server.

```powershell
./tools/stage-pack-test.ps1 -ModsZip 'C:/path/to/mods.zip' -Dedicated
./gradlew.bat -PpackTest -PpackServer runServer
```

The dedicated test checks the 16 Astronomy missions, spawn block, commands, delayed reward, embedded reroll and expiration, then shuts down. Review the log for `PACK VERIFICATION PASSED`. The test class and GameTest structures are excluded from the release JAR. A GameTest server with the selected pack may fail in Rocketnautics because that test harness lacks its deep-space dimension.

An optional full-pack test uses `tools/stage-full-pack-test.ps1` and `-PfullPack runServer`. Provide the accepted EULA in `run-full/eula.txt`. This starts all supplied mods except the replaced Lumina JAR, including any services those mods start by default.

Client GUI rendering, textures and sound should also be checked in a Minecraft client before production deployment.
