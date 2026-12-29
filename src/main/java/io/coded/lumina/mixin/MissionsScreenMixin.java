package io.coded.lumina.mixin;

import com.armadillo122.ccplayer.client.CcScreen;
import com.armadillo122.ccplayer.client.Draw;
import com.armadillo122.ccplayer.client.MissionsScreen;
import io.coded.lumina.client.EventMissionOverlay;
import io.coded.lumina.client.Lux;
import java.time.Instant;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MissionsScreen.class, remap = false)
public abstract class MissionsScreenMixin extends CcScreen implements EventMissionOverlay {
    @Unique private int createcraftEvents$shift;

    protected MissionsScreenMixin(String id, Component title, CompoundTag data) { super(id, title, data); }

    @Override public void createcraftEvents$update(CompoundTag snapshot) {
        data.put("createcraftEvent", snapshot);
    }

    @Inject(method = "prefH", at = @At("RETURN"), cancellable = true)
    private void createcraftEvents$height(CallbackInfoReturnable<Integer> cir) {
        if (data.getCompound("createcraftEvent").getBoolean("active")) cir.setReturnValue(380);
    }

    @Inject(method = "renderBody", at = @At("HEAD"))
    private void createcraftEvents$draw(GuiGraphics g, int mx, int my, float partial, CallbackInfo ci) {
        CompoundTag event = data.getCompound("createcraftEvent");
        createcraftEvents$shift = 0;
        if (!event.getBoolean("active")) return;
        CompoundTag current = event.getCompound("current");
        var needs = current.getList("needs", 10);
        int extra = Math.max(0, needs.size() - 1) * 10;
        int x = bodyX, y = bodyY, w = bodyW, h = 132 + extra;
        Lux.box(g, x, y, w, h, 0xFF151537, 0xFF7773EF);
        g.fill(x + 1, y + 1, x + w - 1, y + 17, 0xFF262556);
        g.drawString(font, Component.literal("EVENT MISSION").withStyle(s -> s.withBold(true)), x + 7, y + 5, Lux.TEXT, false);
        if (!current.isEmpty()) {
            long nonce = current.getLong("nonce");
            button(g, x + w - 54, y + 2, 50, 13, Component.literal("Reroll"), Draw.Style.GREY,
                    event.getInt("rerolls") > 0, () -> {
                        CompoundTag args = new CompoundTag();
                        args.putLong("nonce", nonce);
                        send("event_reroll", args);
                    });
            var icon = stack(current.getCompound("icon"));
            itemSlot(g, x + 6, y + 23, icon);
            g.drawString(font, Component.literal(current.getString("title")).withStyle(s -> s.withBold(true)), x + 29, y + 24, Lux.TEXT, false);
            String kind = current.getString("kind");
            String verb = switch (kind) { case "deliver" -> "Hand in"; case "craft" -> "Craft"; case "place" -> "Place"; case "mine" -> "Mine"; default -> "Catch"; };
            String target = icon.isEmpty() ? current.getString("target") : icon.getHoverName().getString();
            var first = current.getList("needs", 10).getCompound(0);
            int firstAmount = first.isEmpty() ? current.getInt("amount") : first.getInt("amount");
            g.drawString(font, verb + " " + firstAmount + "x " + target, x + 29, y + 36, Lux.DIM, false);
            for (int i = 1; i < needs.size(); i++) {
                var need = needs.getCompound(i);
                var id = net.minecraft.resources.ResourceLocation.tryParse(need.getString("target"));
                String name = need.getString("target");
                if (id != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id))
                    name = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id)).getHoverName().getString();
                g.drawString(font, "+ " + need.getInt("amount") + "x " + name, x + 29, y + 36 + i * 10, Lux.DIM, false);
            }
            int ty = y + 48 + extra;
            for (var line : font.split(Component.literal(current.getString("description")), Math.max(30, w - 14))) {
                if (ty > y + 77 + extra) break;
                g.drawString(font, line, x + 7, ty, Lux.TEXT, false);
                ty += 10;
            }
            int barW = Math.max(30, w - ("deliver".equals(kind) ? 127 : 72));
            int amount = Math.max(1, current.getInt("amount")), progress = current.getInt("progress");
            Lux.bar(g, x + 7, y + 96 + extra, barW, 8, progress / (double) amount);
            g.drawString(font, progress + "/" + amount, x + 12 + barW, y + 96 + extra, Lux.TEXT, false);
            if ("deliver".equals(kind) || current.getBoolean("ready")) {
                button(g, x + w - 54, y + 92 + extra, 48, 15, Component.literal(current.getBoolean("ready") ? "Claim" : "Hand in"), Draw.Style.BRASS,
                        current.getBoolean("ready") || current.getInt("have") > 0, () -> {
                            CompoundTag args = new CompoundTag();
                            args.putLong("nonce", nonce);
                            send("event_deliver", args);
                        });
            }
        } else {
            g.drawString(font, "Daily limit reached.", x + 7, y + 35, Lux.DIM, false);
        }
        long seconds = Math.max(0, event.getLong("endsAt") - Instant.now().getEpochSecond());
        String remaining = "Remaining " + seconds / 86400 + "d " + seconds % 86400 / 3600 + "h "
                + seconds % 3600 / 60 + "m " + seconds % 60 + "s";
        g.drawString(font, "Finished " + event.getInt("completed") + "/" + event.getInt("limit"), x + 7, y + 116 + extra, Lux.TEXT, false);
        g.drawString(font, remaining, x + w - 7 - font.width(remaining), y + 116 + extra, Lux.DIM, false);
        createcraftEvents$shift = h + 5;
        bodyY += createcraftEvents$shift;
        bodyH -= createcraftEvents$shift;
    }

    @Inject(method = "renderBody", at = @At("RETURN"))
    private void createcraftEvents$restore(GuiGraphics g, int mx, int my, float partial, CallbackInfo ci) {
        bodyY -= createcraftEvents$shift;
        bodyH += createcraftEvents$shift;
        createcraftEvents$shift = 0;
    }
}
