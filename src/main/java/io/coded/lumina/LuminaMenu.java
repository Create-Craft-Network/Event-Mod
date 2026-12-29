package io.coded.lumina;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class LuminaMenu extends AbstractContainerMenu {
   public static final int BUTTON_OFF = 100;
   public static final int INV_X = 30;
   public static final int INV_Y = 152;

   private final ItemStack core;     // EMPTY on the client
   private final Inventory inventory;
   private final Container box = new SimpleContainer(1) {
      @Override
      public void setChanged() {
         super.setChanged();
         store();
      }
   };
   private final ContainerData data;
   private boolean loading;

   /** Client side. */
   public LuminaMenu(int id, Inventory inv) {
      this(id, inv, ItemStack.EMPTY);
   }

   LuminaMenu(int id, Inventory inv, ItemStack core) {
      super(LuminaMod.MENU.get(), id);
      this.core = core;
      this.inventory = inv;

      if (core.isEmpty()) {
         this.data = new SimpleContainerData(4);
      } else {
         this.loading = true;
         int n = LuminaCore.uranium(core);
         if (n > 0) {
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM
                  .get(net.minecraft.resources.ResourceLocation.parse(LuminaCore.FUEL_ID));
            this.box.setItem(0, new ItemStack(item, n));
         }
         this.loading = false;
         this.data = serverData();
      }

      this.addSlot(new Slot(this.box, 0, 18, 119) {
         @Override
         public boolean mayPlace(ItemStack s) {
            return LuminaCore.isFuel(s) || (!upgraded() && LuminaCore.isUpgrader(s));
         }

         @Override
         public int getMaxStackSize(ItemStack s) {
            return LuminaCore.isUpgrader(s) ? 1 : super.getMaxStackSize(s);
         }
      });
      for (int r = 0; r < 3; r++) {
         for (int c = 0; c < 9; c++) {
            this.addSlot(new Slot(inv, c + r * 9 + 9, INV_X + c * 18, INV_Y + r * 18));
         }
      }
      for (int c = 0; c < 9; c++) {
         this.addSlot(new Slot(inv, c, INV_X + c * 18, INV_Y + 58));
      }
      this.addDataSlots(this.data);
   }

   private ContainerData serverData() {
      return new ContainerData() {
         public int get(int i) {
            return switch (i) {
               case 0 -> LuminaCore.effect(core);
               case 1 -> LuminaCore.fuel(core);
               case 2 -> LuminaCore.upgraded(core) ? 1 : 0;
               default -> otherCoreActive() ? 1 : 0;
            };
         }

         public void set(int i, int v) {
         }

         public int getCount() {
            return 4;
         }
      };
   }

   public int effect() {
      return this.data.get(0);
   }

   public int fuel() {
      return this.data.get(1);
   }

   public boolean upgraded() {
      return this.data.get(2) == 1;
   }

   public boolean blocked() {
      return this.data.get(3) == 1;
   }

   private boolean otherCoreActive() {
      for (int i = 0; i < this.inventory.getContainerSize(); i++) {
         ItemStack s = this.inventory.getItem(i);
         if (s != this.core && LuminaCore.isCore(s) && LuminaCore.effect(s) >= 0) {
            return true;
         }
      }
      return false;
   }

   /** Writes the slot back to the item. An upgrader is consumed and installed for good. */
   private void store() {
      if (this.loading || this.core == null || this.core.isEmpty()) {
         return;
      }
      ItemStack s = this.box.getItem(0);
      if (LuminaCore.isUpgrader(s) && !LuminaCore.upgraded(this.core)) {
         LuminaCore.setUpgraded(this.core);
         this.loading = true;
         this.box.setItem(0, ItemStack.EMPTY);
         this.loading = false;
         s = ItemStack.EMPTY;
      }
      LuminaCore.setUranium(this.core, LuminaCore.isFuel(s) ? s.getCount() : 0);
   }

   boolean holds(ItemStack stack) {
      return this.core == stack;
   }

   int slotUranium() {
      ItemStack s = this.box.getItem(0);
      return LuminaCore.isFuel(s) ? s.getCount() : 0;
   }

   boolean burnOne() {
      ItemStack s = this.box.getItem(0);
      if (!LuminaCore.isFuel(s)) {
         return false;
      }
      s.shrink(1);
      this.box.setChanged();
      return true;
   }

   @Override
   public boolean clickMenuButton(Player player, int id) {
      if (!(player instanceof ServerPlayer p) || !stillValid(player)) {
         return false;
      }
      if (id == BUTTON_OFF) {
         LuminaCore.setEffect(this.core, -1);
         LuminaTicker.dropOtherGrant(p, null);
         return true;
      }
      // Server-side check, so a modified client cannot stack effects.
      if (id < 0 || id >= LuminaCore.EFFECTS.size()
            || LuminaCore.effect(this.core) >= 0 || otherCoreActive()) {
         return false;
      }
      LuminaCore.setEffect(this.core, id);
      return true;
   }

   /** The open core is locked in place: moving it would let the slot contents be duplicated. */
   @Override
   public void clicked(int slotId, int button, ClickType type, Player player) {
      if (slotId >= 0 && slotId < this.slots.size() && isCoreSlot(this.slots.get(slotId))) {
         return;
      }
      if (type == ClickType.SWAP && LuminaCore.isCore(this.inventory.getItem(button))) {
         return;
      }
      super.clicked(slotId, button, type, player);
   }

   private boolean isCoreSlot(Slot s) {
      // The client has no reference to the core, so it locks every core in the inventory.
      return s.container == this.inventory
            && (this.core.isEmpty() ? LuminaCore.isCore(s.getItem()) : s.getItem() == this.core);
   }

   @Override
   public ItemStack quickMoveStack(Player player, int index) {
      Slot slot = this.slots.get(index);
      if (!slot.hasItem() || isCoreSlot(slot)) {
         return ItemStack.EMPTY;
      }
      ItemStack stack = slot.getItem();
      ItemStack copy = stack.copy();
      boolean moved = index == 0
            ? this.moveItemStackTo(stack, 1, this.slots.size(), true)
            : this.slots.get(0).mayPlace(stack) && this.moveItemStackTo(stack, 0, 1, false);
      if (!moved) {
         return ItemStack.EMPTY;
      }
      if (stack.isEmpty()) {
         slot.setByPlayer(ItemStack.EMPTY);
      } else {
         slot.setChanged();
      }
      return copy;
   }

   @Override
   public boolean stillValid(Player player) {
      if (this.core.isEmpty()) {
         return true;
      }
      for (int i = 0; i < this.inventory.getContainerSize(); i++) {
         if (this.inventory.getItem(i) == this.core) {
            return true;
         }
      }
      return false;
   }
}
