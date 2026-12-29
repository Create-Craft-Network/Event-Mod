package io.coded.lumina.client;

import com.armadillo122.ccplayer.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Component.Serializer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Event crate screen in the Lumina Core look. It speaks the same data protocol as the Player Utils
 * CrateScreen (see Crates.view / Crates.open), so the server side needs no change.
 */
public final class EventCrateScreen extends Screen {
   /** Crate ids (keys of "crates" in the Player Utils crate config) that use this screen. */
   public static final Set<String> CRATE_IDS = Set.of("event");

   private static final ResourceLocation BG =
         ResourceLocation.fromNamespaceAndPath("createcraft_lumina", "textures/gui/event_crate.png");
   private static final int TEX_W = 336;
   private static final int TEX_H = 270;
   private static final int TEX_OX = 18;
   private static final int TEX_OY = 20;
   private static final int GUI_W = 300;
   private static final int GUI_H = 236;

   private static final int STRIDE = 46;
   private static final int CARD = 40;
   private static final int REEL_H = 50;
   private static final int REEL_LEN = 64;
   private static final int WIN_AT = 56;
   private static final long SPIN_MS = 5000L;
   private static final int WELL = 0xFF0C0C26;
   private static final int CYAN = 0xFF8FF0FF;

   private CompoundTag data;
   private int colour;
   private final List<CompoundTag> prizes = new ArrayList<>();
   private final List<ItemStack> icons = new ArrayList<>();
   private int[] reel = new int[0];
   private double offset;
   private long spinStart = -1L;
   private double spinTo;
   private int lastTick = -1;
   private boolean landed;
   private int won = -1;
   private final long opened = System.currentTimeMillis();
   private final List<Spark> sparks = new ArrayList<>();
   private final Random fx = new Random();
   private long lastFx = System.currentTimeMillis();
   private long nextTwinkle;
   private boolean burstPending;
   private ItemStack box = ItemStack.EMPTY;
   private Component status;
   private long statusUntil;
   private int scroll;
   private int left;
   private int top;
   private int mx;
   private int my;
   private final List<Hit> hits = new ArrayList<>();
   private final List<Hit> nextHits = new ArrayList<>();
   private List<Component> tip;

   public static boolean handles(String crateId) {
      return CRATE_IDS.contains(crateId) || (crateId != null && crateId.matches("event_[a-z0-9_]+"));
   }

   public EventCrateScreen(CompoundTag data) {
      super(Component.literal(data.getString("name")));
      take(data);
      idleReel();
   }

   public void update(CompoundTag fresh) {
      take(fresh);
      if (fresh.contains("spin")) {
         startSpin(fresh.getInt("spin"), fresh.getLong("seed"));
      }
   }

   // ---- data ---------------------------------------------------------------------------------

   private void take(CompoundTag d) {
      this.data = d;
      this.colour = 0xFF000000 | d.getInt("color");
      this.prizes.clear();
      this.icons.clear();
      ResourceLocation bid = ResourceLocation.tryParse(d.getString("block"));
      this.box = bid == null ? ItemStack.EMPTY : new ItemStack((ItemLike) BuiltInRegistries.ITEM.get(bid));
      ListTag l = d.getList("prizes", 10);
      for (int i = 0; i < l.size(); i++) {
         CompoundTag p = l.getCompound(i);
         this.prizes.add(p);
         this.icons.add(ItemStack.parseOptional(registries(), p.getCompound("item")));
      }
      if (d.contains("msg")) {
         try {
            this.status = Serializer.fromJson(d.getString("msg"), registries());
         } catch (Exception e) {
            this.status = Component.literal(d.getString("msg"));
         }
         this.statusUntil = System.currentTimeMillis() + 6000L;
      }
   }

   private static HolderLookup.Provider registries() {
      Minecraft mc = Minecraft.getInstance();
      return mc.level != null ? mc.level.registryAccess() : RegistryAccess.EMPTY;
   }

   // ---- reel ---------------------------------------------------------------------------------

   private int pick(Random r) {
      double total = 0;
      for (CompoundTag p : this.prizes) {
         total += p.getDouble("chance");
      }
      double x = r.nextDouble() * total;
      for (int i = 0; i < this.prizes.size(); i++) {
         x -= this.prizes.get(i).getDouble("chance");
         if (x < 0) {
            return i;
         }
      }
      return Math.max(0, this.prizes.size() - 1);
   }

   private void idleReel() {
      if (this.prizes.isEmpty()) {
         return;
      }
      Random r = new Random(this.data.getString("crate").hashCode());
      this.reel = new int[REEL_LEN];
      for (int i = 0; i < REEL_LEN; i++) {
         this.reel[i] = pick(r);
      }
   }

   private void startSpin(int winner, long seed) {
      if (this.prizes.isEmpty() || winner < 0 || winner >= this.prizes.size()) {
         return;
      }
      Random r = new Random(seed);
      this.reel = new int[REEL_LEN];
      for (int i = 0; i < REEL_LEN; i++) {
         this.reel[i] = pick(r);
      }
      this.reel[WIN_AT] = winner;
      for (int k : new int[] {WIN_AT - 1, WIN_AT + 1}) {
         int rare = rarest();
         if (rare >= 0 && r.nextInt(3) == 0) {
            this.reel[k] = rare;
         }
      }
      this.won = winner;
      this.landed = false;
      double jitter = (r.nextDouble() - 0.5) * 26.0;
      this.spinTo = (WIN_AT * STRIDE + CARD / 2 + 2) - reelW() / 2.0 + jitter;
      this.spinStart = System.currentTimeMillis();
      this.lastTick = -1;
      this.offset = 0;
   }

   private int rarest() {
      int best = -1;
      double lo = Double.MAX_VALUE;
      for (int i = 0; i < this.prizes.size(); i++) {
         double c = this.prizes.get(i).getDouble("chance");
         if (c < lo) {
            lo = c;
            best = i;
         }
      }
      return best;
   }

   private boolean spinning() {
      return this.spinStart >= 0L && !this.landed;
   }

   private void tickReel() {
      long now = System.currentTimeMillis();
      if (this.spinStart < 0L) {
         this.offset = (now - this.opened) * 0.018 % (REEL_LEN * STRIDE / 2.0);
         return;
      }
      double t = Math.min(1.0, (now - this.spinStart) / (double) SPIN_MS);
      double eased = 1.0 - Math.pow(1.0 - t, 4.0);
      this.offset = this.spinTo * eased;
      int under = (int) Math.floor((this.offset + reelW() / 2.0) / STRIDE);
      if (under != this.lastTick && !this.landed) {
         if (this.lastTick >= 0) {
            sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.4F + (float) t * 0.5F, 0.5F);
         }
         this.lastTick = under;
      }
      if (t >= 1.0 && !this.landed) {
         this.landed = true;
         this.burstPending = true;
         boolean rare = this.prizes.get(this.won).getBoolean("rare");
         sound(rare ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 1.0F, 0.7F);
      }
   }

   private static void sound(SoundEvent e, float pitch, float vol) {
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, vol));
   }

   private int reelW() {
      return GUI_W - 28;
   }

   // ---- layout -------------------------------------------------------------------------------

   @Override
   protected void init() {
      this.left = (this.width - GUI_W) / 2;
      this.top = (this.height - GUI_H) / 2;
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   @Override
   public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
      g.fillGradient(0, 0, this.width, this.height, 0xA0080818, 0xC0080818);
   }

   @Override
   public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
      this.mx = mouseX;
      this.my = mouseY;
      this.tip = null;
      this.nextHits.clear();
      renderBackground(g, mouseX, mouseY, pt);
      tickReel();
      g.blit(BG, this.left - TEX_OX, this.top - TEX_OY, 0, 0, TEX_W, TEX_H, TEX_W, TEX_H);

      int keys = this.data.getInt("keys");
      // title plaque
      Component title = Component.literal("EVENT CRATE").withStyle(s -> s.withBold(true));
      g.drawString(this.font, title, this.left + 12, this.top + 5, 0xFFE8E2FF, false);
      String kt = keys == 1 ? "1 key" : keys + " keys";
      g.drawString(this.font, kt, this.left + GUI_W - 12 - this.font.width(kt), this.top + 5, keys > 0 ? CYAN : Lux.DIM, false);

      // crate line
      int lx = this.left + 14;
      if (!this.box.isEmpty()) {
         g.renderItem(this.box, lx, this.top + 17);
         lx += 19;
      }
      g.drawString(this.font, Component.literal("CRATE").withStyle(s -> s.withBold(true)), lx, this.top + 22, Lux.DIM, false);

      // reel
      int rx = this.left + 14;
      int ry = this.top + 36;
      int rw = reelW();
      Lux.box(g, rx - 2, ry - 2, rw + 4, 54, WELL, 0xFF3F3B90);
      g.enableScissor(rx, ry, rx + rw, ry + REEL_H);
      int first = (int) Math.floor(this.offset / STRIDE) - 1;
      for (int i = Math.max(0, first); i < this.reel.length && i <= first + rw / STRIDE + 3; i++) {
         int cx = rx + (int) Math.round(i * STRIDE - this.offset) + 2;
         card(g, cx, ry + 5, this.reel[i], this.landed && i == WIN_AT);
      }
      g.disableScissor();
      for (int k = 0; k < 8; k++) {
         int a = 200 - k * 24;
         g.fill(rx + k * 3, ry, rx + k * 3 + 3, ry + REEL_H, alpha(WELL, a));
         g.fill(rx + rw - k * 3 - 3, ry, rx + rw - k * 3, ry + REEL_H, alpha(WELL, a));
      }
      marker(g, rx + rw / 2, ry);

      if (this.burstPending) {
         this.burstPending = false;
         int wx = rx + (int) Math.round(WIN_AT * STRIDE - this.offset) + 2 + CARD / 2;
         boolean rare = this.won >= 0 && this.prizes.get(this.won).getBoolean("rare");
         int rc = this.won >= 0 ? rarity(this.prizes.get(this.won).getDouble("chance")) : this.colour;
         burst(wx, ry + 25, rare ? 90 : 45, rc);
      }
      if (spinning() && this.fx.nextInt(3) == 0) {
         spark(rx + rw / 2.0F, ry + this.fx.nextInt(REEL_H), (this.fx.nextFloat() - 0.5F) * 60.0F,
               -20.0F - this.fx.nextFloat() * 30.0F, 120.0F, -1, 1, 500L);
      }

      // hint line
      int y = ry + REEL_H + 8;
      String s;
      if (spinning()) {
         s = "Rolling...";
      } else {
         s = keys > 0 ? "Press Open to use a key." : this.data.getString("how");
         if (s.isEmpty()) {
            s = "You don't have a key for this crate.";
         }
      }
      s = fit(s, GUI_W - 28);
      g.drawString(this.font, s, this.left + (GUI_W - this.font.width(s)) / 2, y, keys > 0 || spinning() ? Lux.FOOT : Lux.DIM, false);

      // rewards
      int hy = this.top + 108;
      Component head = Component.literal("POSSIBLE REWARDS").withStyle(s2 -> s2.withBold(true));
      g.drawString(this.font, head, this.left + 14, hy, Lux.FOOT, false);
      g.fill(this.left + 18 + this.font.width(head), hy + 4, this.left + GUI_W - 14, hy + 5, 0xFF4F4BA8);
      rewards(g, this.top + 121, this.top + 191);

      // buttons
      int by = this.top + 195;
      boolean canOpen = keys > 0 && !spinning();
      String label = spinning() ? "ROLLING" : (this.landed && keys > 0 ? "OPEN AGAIN" : "OPEN");
      int ow = Math.max(70, this.font.width(label) + 24);
      int ox = this.left + GUI_W - 14 - ow;
      button(g, ox, by, ow, 16, label, canOpen ? 1 : 2, canOpen ? (Runnable) this::pressOpen : null);
      button(g, ox - 4 - 50, by, 50, 16, "CLOSE", 0, this::onClose);

      // footer plaque
      Component foot = this.status != null && System.currentTimeMillis() < this.statusUntil ? this.status
            : Component.literal(keys > 0 ? "Enter opens the crate." : "No key - get one first.");
      g.drawString(this.font, this.font.plainSubstrByWidth(foot.getString(), GUI_W - 60), this.left + 14, this.top + GUI_H - 14, Lux.FOOT, false);

      effects(g);
      this.hits.clear();
      this.hits.addAll(this.nextHits);
      if (this.tip != null) {
         g.renderComponentTooltip(this.font, this.tip, mouseX, mouseY);
      }
   }

   private String fit(String s, int max) {
      return this.font.width(s) > max ? this.font.plainSubstrByWidth(s, max - this.font.width("..")) + ".." : s;
   }

   private static void marker(GuiGraphics g, int x, int ry) {
      g.pose().pushPose();
      g.pose().translate(0.0F, 0.0F, 400.0F);
      g.fill(x - 1, ry - 4, x + 2, ry + REEL_H + 4, 0x70000020);
      g.fill(x, ry - 4, x + 1, ry + REEL_H + 4, CYAN);
      g.fill(x - 3, ry - 5, x + 4, ry - 4, CYAN);
      g.fill(x - 2, ry - 4, x + 3, ry - 3, CYAN);
      g.fill(x - 3, ry + REEL_H + 4, x + 4, ry + REEL_H + 5, CYAN);
      g.fill(x - 2, ry + REEL_H + 3, x + 3, ry + REEL_H + 4, CYAN);
      g.pose().popPose();
   }

   private void card(GuiGraphics g, int x, int y, int idx, boolean win) {
      if (idx < 0 || idx >= this.prizes.size()) {
         return;
      }
      CompoundTag p = this.prizes.get(idx);
      int rc = rarity(p.getDouble("chance"));
      if (win) {
         g.fill(x - 2, y - 2, x + CARD + 2, y + CARD + 2, CYAN);
         g.fill(x - 1, y - 1, x + CARD + 1, y + CARD + 1, 0xFF2C4498);
      }
      Lux.box(g, x, y, CARD, CARD, 0xFF14143A, 0xFF4F4BA8);
      g.fill(x + 1, y + 1, x + CARD - 1, y + 2, 0xFF2A2866);
      g.fill(x + 1, y + CARD - 4, x + CARD - 1, y + CARD - 1, rc);
      ItemStack s = this.icons.get(idx);
      g.pose().pushPose();
      g.pose().translate(x + 20.0F - 16.0F, y + 20.0F - 18.0F, 0.0F);
      g.pose().scale(2.0F, 2.0F, 1.0F);
      g.renderItem(s, 0, 0);
      g.pose().popPose();
      int n = s.getCount();
      if (n > 1) {
         String c = String.valueOf(n);
         g.pose().pushPose();
         g.pose().translate(0.0F, 0.0F, 250.0F);
         g.drawString(this.font, c, x + CARD - 3 - this.font.width(c), y + CARD - 14, -1, true);
         g.pose().popPose();
      }
   }

   // ---- rewards list (scrolls when there are more than three rows) ---------------------------

   private void rewards(GuiGraphics g, int y0, int y1) {
      int cols = 2;
      int gap = 6;
      int areaW = GUI_W - 30;
      int cw = (areaW - gap) / cols;
      int rowH = 23;
      int rows = (this.prizes.size() + cols - 1) / cols;
      int contentH = rows * rowH - 3;
      int max = Math.max(0, contentH - (y1 - y0));
      this.scroll = Math.max(0, Math.min(max, this.scroll));
      g.enableScissor(this.left + 14, y0, this.left + 14 + areaW, y1);
      boolean inArea = this.my >= y0 && this.my < y1;
      for (int i = 0; i < this.prizes.size(); i++) {
         int cx = this.left + 14 + i % cols * (cw + gap);
         int cy = y0 + i / cols * rowH - this.scroll;
         if (cy + 20 < y0 || cy > y1) {
            continue;
         }
         prizeRow(g, cx, cy, cw, 20, i, inArea);
      }
      g.disableScissor();
      if (max > 0) {
         int tx = this.left + 14 + areaW + 3;
         int barH = Math.max(12, (y1 - y0) * (y1 - y0) / contentH);
         int barY = y0 + (y1 - y0 - barH) * this.scroll / max;
         g.fill(tx, y0, tx + 3, y1, 0xFF14143A);
         g.fill(tx, barY, tx + 3, barY + barH, 0xFF8FF0FF);
      }
   }

   private void prizeRow(GuiGraphics g, int x, int y, int cw, int ch, int i, boolean inArea) {
      CompoundTag p = this.prizes.get(i);
      double chance = p.getDouble("chance");
      int rc = rarity(chance);
      boolean over = inArea && in(x, y, cw, ch);
      Lux.card(g, x, y, cw, ch, 0, over);
      Lux.slot(g, x + 1, y + 1);
      g.renderItem(this.icons.get(i), x + 2, y + 2);
      g.drawString(this.font, fit(p.getString("name"), cw - 26), x + 23, y + 2, Lux.TEXT, false);
      String c = chance >= 1.0 ? Math.round(chance) + "%" : String.format(Locale.ROOT, "%.2f%%", chance);
      g.drawString(this.font, c, x + 23, y + 11, rc, false);
      g.drawString(this.font, rarityName(chance), x + 27 + this.font.width(c), y + 11, Lux.DIM, false);
      if (over) {
         List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(Minecraft.getInstance(), this.icons.get(i)));
         lines.add(0, Component.literal(p.getString("name")).withStyle(s -> s.withColor(0x8FF0FF).withBold(true)));
         lines.add(1, Component.literal(c + " chance  ·  " + rarityName(chance)).withStyle(s -> s.withColor(rc & 0xFFFFFF)));
         if (p.getBoolean("rare")) {
            lines.add(2, Component.literal("The whole server hears when you win this").withStyle(s -> s.withColor(0xFFD35C)));
         }
         this.tip = lines;
      }
   }

   // ---- buttons / input ----------------------------------------------------------------------

   private void button(GuiGraphics g, int x, int y, int bw, int bh, String label, int style, Runnable run) {
      Lux.button(g, this.font, x, y, bw, bh, label, style, style != 2 && in(x, y, bw, bh));
      if (run != null) {
         this.nextHits.add(new Hit(x, y, bw, bh, run));
      }
   }

   public void pressOpen() {
      if (spinning() || this.data.getInt("keys") <= 0) {
         return;
      }
      sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 0.5F);
      CompoundTag a = new CompoundTag();
      a.putString("crate", this.data.getString("crate"));
      a.putInt("x", this.data.getInt("x"));
      a.putInt("y", this.data.getInt("y"));
      a.putInt("z", this.data.getInt("z"));
      PacketDistributor.sendToServer(new Ui.Act("crate", "open", a), new CustomPacketPayload[0]);
      this.spinStart = -1L;
      this.landed = false;
   }

   @Override
   public boolean mouseClicked(double x, double y, int button) {
      if (button == 0) {
         for (Hit hit : this.hits) {
            if (x >= hit.x && x < hit.x + hit.w && y >= hit.y && y < hit.y + hit.h) {
               sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 0.4F);
               hit.run.run();
               return true;
            }
         }
      }
      return super.mouseClicked(x, y, button);
   }

   @Override
   public boolean mouseScrolled(double x, double y, double sx, double sy) {
      if (y >= this.top + 121 && y < this.top + 191) {
         this.scroll -= (int) (sy * 14.0);
         return true;
      }
      return super.mouseScrolled(x, y, sx, sy);
   }

   @Override
   public boolean keyPressed(int key, int scan, int mods) {
      if ((key == 257 || key == 335) && !spinning()) {
         pressOpen();
         return true;
      }
      return super.keyPressed(key, scan, mods);
   }

   private boolean in(int x, int y, int w, int h) {
      return this.mx >= x && this.mx < x + w && this.my >= y && this.my < y + h;
   }

   // ---- sparks -------------------------------------------------------------------------------

   private void spark(float x, float y, float vx, float vy, float grav, int col, int size, long life) {
      Spark k = new Spark();
      k.x = x;
      k.y = y;
      k.vx = vx;
      k.vy = vy;
      k.grav = grav;
      k.col = col;
      k.size = size;
      k.born = System.currentTimeMillis();
      k.life = life;
      this.sparks.add(k);
   }

   private void burst(float x, float y, int n, int col) {
      for (int i = 0; i < n; i++) {
         double a = this.fx.nextDouble() * Math.PI * 2.0;
         double v = 40.0 + this.fx.nextDouble() * (n > 60 ? 170 : 120);
         int c = this.fx.nextInt(4) == 0 ? -1 : (this.fx.nextBoolean() ? col : CYAN);
         spark(x, y, (float) (Math.cos(a) * v), (float) (Math.sin(a) * v) - 40.0F, 160.0F, c,
               1 + this.fx.nextInt(2), 700 + this.fx.nextInt(700));
      }
   }

   private void effects(GuiGraphics g) {
      long now = System.currentTimeMillis();
      float dt = Math.min(0.05F, (now - this.lastFx) / 1000.0F);
      this.lastFx = now;
      if (now >= this.nextTwinkle) {
         this.nextTwinkle = now + 70L + this.fx.nextInt(90);
         int side = this.fx.nextInt(4);
         float x;
         float y;
         if (side < 2) {
            x = this.left + this.fx.nextInt(GUI_W);
            y = side == 0 ? this.top - 4 - this.fx.nextInt(12) : this.top + GUI_H + 3 + this.fx.nextInt(10);
         } else {
            x = side == 2 ? this.left - 4 - this.fx.nextInt(12) : this.left + GUI_W + 3 + this.fx.nextInt(12);
            y = this.top + this.fx.nextInt(GUI_H);
         }
         spark(x, y, (this.fx.nextFloat() - 0.5F) * 6.0F, -6.0F - this.fx.nextFloat() * 10.0F, 0.0F,
               this.fx.nextInt(3) == 0 ? -1 : CYAN, 1, 900 + this.fx.nextInt(700));
      }
      g.pose().pushPose();
      g.pose().translate(0.0F, 0.0F, 450.0F);
      this.sparks.removeIf(k -> now - k.born > k.life);
      for (Spark k : this.sparks) {
         k.vy += k.grav * dt;
         k.x += k.vx * dt;
         k.y += k.vy * dt;
         float life = (float) (now - k.born) / (float) k.life;
         int a = (int) (255.0F * Math.min(1.0F, (1.0F - life) * 1.6F * Math.min(1.0F, life * 8.0F)));
         if (a > 0) {
            int c = alpha(k.col, a);
            int x = Math.round(k.x);
            int y = Math.round(k.y);
            if (k.size < 2 && !(life < 0.3F)) {
               g.fill(x, y, x + 1, y + 1, c);
            } else {
               g.fill(x - 1, y, x + 2, y + 1, c);
               g.fill(x, y - 1, x + 1, y + 2, c);
            }
         }
      }
      g.pose().popPose();
   }

   private static int alpha(int rgb, int a) {
      return a << 24 | rgb & 0xFFFFFF;
   }

   static int rarity(double chance) {
      if (chance <= 5.0) {
         return -22016;
      } else if (chance <= 10.0) {
         return -4169217;
      } else {
         return chance <= 20.0 ? -11884289 : -6642766;
      }
   }

   static String rarityName(double chance) {
      if (chance <= 5.0) {
         return "Legendary";
      } else if (chance <= 10.0) {
         return "Epic";
      } else {
         return chance <= 20.0 ? "Rare" : "Common";
      }
   }

   private static final class Spark {
      float x;
      float y;
      float vx;
      float vy;
      float grav;
      int col;
      int size;
      long born;
      long life;
   }

   private record Hit(int x, int y, int w, int h, Runnable run) {
   }
}
