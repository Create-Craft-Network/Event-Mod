package io.coded.lumina;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public class EventItem extends Item {
    public enum Kind { UPGRADER, KEY }
    private final Kind kind;

    public EventItem(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
    }

    @Override public Component getName(ItemStack stack) {
        return Component.literal(kind == Kind.UPGRADER ? "Lumina Upgrader" : "Event Crate Key")
                .withStyle(s -> s.withColor(kind == Kind.UPGRADER ? 0x78E5FF : 0xC5A1FF).withBold(true));
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.literal("✦ ASTRONOMY EVENT").withStyle(s -> s.withColor(0xB593FF).withBold(true)));
        lines.add((kind == Kind.UPGRADER
                ? Component.literal("Legendary").withColor(0xFFAA00)
                : Component.literal("Event Key").withColor(0xC5A1FF))
                .append(Component.literal("  •  Event Item").withColor(0x85819F)));
        lines.add(Component.literal(""));
        if (kind == Kind.UPGRADER) {
            lines.add(Component.literal("Install in a Lumina Core to raise its effect to level II.").withColor(0xA9A7C9));
            lines.add(Component.literal("One upgrader per core. Installation is permanent.").withColor(0x85819F));
        } else {
            lines.add(Component.literal("Legacy item. Event crates use virtual keys.").withColor(0xA9A7C9));
            lines.add(Component.literal("Earn virtual keys through event missions.").withColor(0x85819F));
        }
    }
}
