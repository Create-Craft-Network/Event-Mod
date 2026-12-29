package io.coded.lumina;

import io.coded.lumina.client.LuminaClient;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(LuminaMod.ID)
public final class LuminaMod {
    public static final String ID = "createcraft_lumina";
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredHolder<Item, LuminaCoreItem> CORE = ITEMS.register("lumina_core",
            () -> new LuminaCoreItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, EventItem> UPGRADER = ITEMS.register("lumina_upgrader",
            () -> new EventItem(new Item.Properties().stacksTo(1), EventItem.Kind.UPGRADER));
    public static final DeferredHolder<Item, EventItem> KEY = ITEMS.register("event_crate_key",
            () -> new EventItem(new Item.Properties().stacksTo(1), EventItem.Kind.KEY));
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);
    public static final DeferredHolder<MenuType<?>, MenuType<LuminaMenu>> MENU =
            MENUS.register("lumina_core", () -> new MenuType<>(LuminaMenu::new, FeatureFlags.VANILLA_SET));

    public LuminaMod(IEventBus modBus) {
        ITEMS.register(modBus);
        MENUS.register(modBus);
        modBus.addListener(LuminaMod::creativeTab);
        if (FMLEnvironment.dist.isClient()) LuminaClient.init(modBus);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickItem.class, LuminaMod::onUse);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, LuminaTicker::onTick);
        NeoForge.EVENT_BUS.register(new EventRuntime());
        NeoForge.EVENT_BUS.register(new EventSpawner());
    }

    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(CORE.get());
            event.accept(UPGRADER.get());
        }
    }

    private static void onUse(PlayerInteractEvent.RightClickItem event) {
        ItemStack stack = event.getItemStack();
        if (!LuminaCore.isCore(stack)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player) {
            player.openMenu(new SimpleMenuProvider((id, inv, p) -> new LuminaMenu(id, inv, stack),
                    Component.literal("Lumina Core")));
        }
    }
}
