package io.coded.lumina;

import io.coded.lumina.mixin.PlayerStyleAccess;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/** Player Utils' formatting codes, including its legacy colors and hex syntax. */
public final class PlayerText {
    private static final Pattern CODE = Pattern.compile("<#([0-9a-fA-F]{6})>|&#([0-9a-fA-F]{6})|&([0-9a-fA-FlLrR])");
    private static final Map<Character, Integer> LEGACY = Map.ofEntries(
            Map.entry('0', 0x000000), Map.entry('1', 0x0000AA), Map.entry('2', 0x00AA00), Map.entry('3', 0x00AAAA),
            Map.entry('4', 0xAA0000), Map.entry('5', 0xAA00AA), Map.entry('6', 0xFFAA00), Map.entry('7', 0xAAAAAA),
            Map.entry('8', 0x555555), Map.entry('9', 0x5555FF), Map.entry('a', 0x55FF55), Map.entry('b', 0x55FFFF),
            Map.entry('c', 0xFF5555), Map.entry('d', 0xFF55FF), Map.entry('e', 0xFFFF55), Map.entry('f', 0xFFFFFF));
    private PlayerText() {}

    public static MutableComponent message(String template) {
        return badge("EVENTS", 0xA98BFF, template);
    }

    public static MutableComponent crateMessage(String template) {
        return badge("CRATES", 0xA98BFF, template);
    }

    private static MutableComponent badge(String name, int color, String template) {
        return PlayerStyleAccess.createcraftEvents$spot(name, color)
                .append(Component.literal(" » ").withColor(0x555555)).append(text(template));
    }

    public static MutableComponent text(String template) {
        MutableComponent out = Component.empty();
        Matcher matcher = CODE.matcher(template);
        int color = 0xFFFFFF, last = 0;
        boolean bold = false;
        while (matcher.find()) {
            push(out, template.substring(last, matcher.start()), color, bold);
            String hex = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            if (hex != null) {
                color = Integer.parseInt(hex, 16);
                bold = false;
            } else {
                char code = Character.toLowerCase(matcher.group(3).charAt(0));
                if (code == 'l') bold = true;
                else if (code == 'r') { color = 0xFFFFFF; bold = false; }
                else { color = LEGACY.get(code); bold = false; }
            }
            last = matcher.end();
        }
        push(out, template.substring(last), color, bold);
        return out;
    }

    private static void push(MutableComponent out, String text, int color, boolean bold) {
        if (!text.isEmpty()) out.append(Component.literal(text)
                .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(color)).withBold(bold)));
    }
}
