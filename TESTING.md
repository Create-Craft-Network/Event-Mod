# Verification

The project was built with Java 21, NeoForge 21.1.265 and Player Utils 2.0.0.

## Passed

- Five NeoForge GameTests covering item data, core fuel and upgrading, mission limits and persistence, Player Utils initialization and weekly date assignment.
- A dedicated server with the selected event-related mods from the supplied archive. The test confirmed all 16 Astronomy mission targets, the managed spawn crate, commands, virtual mission keys, rejection of legacy physical keys, delayed reward delivery, embedded reroll, opening statistics and rejection after expiration.
- The release JAR was checked for the mod metadata, mixins, textures and item tags. Development test classes and structures are excluded.

## Limitations

The complete 204-JAR archive was also attempted in the isolated development server. Startup stopped in Create with `Found unused register callbacks` before the event server could be verified. The selected-mod test passed. Compatibility with every mod and the production server configuration remains unverified.

A separate development client started and loaded an integrated world. Computer Use was stopped before the mission and crate screens could be inspected. Check the GUI layout and audio in a matching Minecraft client before production deployment.
