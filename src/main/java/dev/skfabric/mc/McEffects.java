package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.*;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.Vec3;

import java.util.*;

import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.effectDetailed;

public final class McEffects {
    private McEffects() {}

    /** Plain title of the script-opened GUI each player currently has open (for `event-title`). */
    static final Map<UUID, String> GUI = new HashMap<>();
    /** One-based page index for the currently open script GUI. */
    static final Map<UUID, Integer> GUI_PAGE = new HashMap<>();
    /** Opens the vanilla crafting table menu (for `open crafting table to player`). */
    private static void openCrafting(List<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new net.minecraft.world.inventory.CraftingMenu(id, inv, net.minecraft.world.inventory.ContainerLevelAccess.NULL), Component.translatable("container.crafting")));
        }
    }

    /** Titles of opened chest menus, so `name of event-inventory` can read them back. */
    static final Map<AbstractContainerMenu, String> MENU_TITLES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    /** Script GUIs (skript-gui style) by open menu, for slot click handlers. */
    static final Map<AbstractContainerMenu, SkriptGuiSyntax.Gui> MENU_GUIS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    /** Named potion presets composed from a vanilla status effect; not a new registry entry. */
    public record PotionPreset(Holder<MobEffect> effect, int durationTicks, int amplifier) {}
    static final Map<String, PotionPreset> POTION_PRESETS = new HashMap<>();
    /** Script-level shapeless recipes. These are intercepted in player crafting menus; they are not registry recipes. */
    public record ScriptRecipe(ItemStack result, List<ItemStack> ingredients) {
        public ScriptRecipe { result = result.copy(); ingredients = ingredients.stream().map(ItemStack::copy).toList(); }
    }
    static final Map<String, ScriptRecipe> SCRIPT_RECIPES = new LinkedHashMap<>();
    static String recipeKey(String key) { return key == null ? "" : key.trim().toLowerCase(Locale.ROOT).replace(' ', '_'); }

    static String potionKey(String key) { return key == null ? "" : key.trim().toLowerCase(Locale.ROOT).replace(' ', '_'); }

    /** Starts riding only when the pair cannot form a cycle; Minecraft hangs on self/cyclic riding. */
    private static void ride(Entity passenger, Entity vehicle) {
        if (passenger == null || vehicle == null || passenger == vehicle || passenger.isPassenger()) return;
        for (Entity v = vehicle; v != null; v = v.getVehicle()) if (v == passenger) return;
        try { passenger.startRiding(vehicle); } catch (RuntimeException ignored) { }
    }

    private static void sendRich(Ctx c, Expr[] a) {
        net.minecraft.network.chat.MutableComponent t = Component.empty();
        for (Object o : a[0].all(c)) t.append(o instanceof Component comp ? comp : Mc.rich(Types.str(o)));
        for (Object o : Mc.targets(a[1], c)) Mc.send(o, t);
    }

    public static void register() {
        // =============================================================== named potion presets (vanilla effect compositions)
        effect("register custom potion %string% with effect %statuseffect% of tier %number% for %timespan%", (c, a) -> {
            Object raw = a[1].one(c);
            if (!(raw instanceof Holder<?> holder)) throw new SkriptException("Unknown status effect");
            int tier = Math.max(1, Math.min(256, (int) Mc.num(a[2], c, 1)));
            int duration = (int) Math.max(1, Math.min(Integer.MAX_VALUE, Mc.ticksOf(a[3].one(c), 0)));
            POTION_PRESETS.put(potionKey(Mc.str(a[0], c)), new PotionPreset((Holder<MobEffect>) holder, duration, tier - 1));
        });
        effect("unregister custom potion %string%", (c, a) -> POTION_PRESETS.remove(potionKey(Mc.str(a[0], c))));
        effect("apply custom potion %string%[ to %livingentities%]", (c, a) -> {
            String key = potionKey(Mc.str(a[0], c)); PotionPreset preset = POTION_PRESETS.get(key);
            if (preset == null) throw new SkriptException("Unknown custom potion: " + key);
            java.util.List<Entity> es;
            if (a[1] == null) { Object d = c.get("player"); if (d == null) d = c.get("sender"); es = (d instanceof LivingEntity l) ? java.util.List.of(l) : java.util.List.of(); }
            else es = Mc.entities(a[1], c);
            for (Entity e : es) if (e instanceof LivingEntity l)
                l.addEffect(new MobEffectInstance(preset.effect(), preset.durationTicks(), preset.amplifier()));
        });

        // =============================================================== script-defined crafting recipes
        effect("register shapeless recipe %string% result %itemstack% ingredients %itemstacks%", (c, a) -> {
            String key = recipeKey(Mc.str(a[0], c));
            ItemStack result = Mc.stackOf(a[1].one(c));
            List<ItemStack> ingredients = new ArrayList<>();
            for (Object value : a[2].all(c)) { ItemStack stack = Mc.stackOf(value); if (!stack.isEmpty()) ingredients.add(stack); }
            if (key.isBlank() || result.isEmpty() || ingredients.isEmpty() || ingredients.size() > 9)
                throw new SkriptException("A shapeless recipe needs an id, a result, and 1-9 non-empty ingredients");
            SCRIPT_RECIPES.put(key, new ScriptRecipe(result, ingredients));
        });
        effect("unregister custom recipe %string%", (c, a) -> SCRIPT_RECIPES.remove(recipeKey(Mc.str(a[0], c))));

        // =============================================================== script-defined item templates
        effect("register custom item %string% based on %itemstack% named %string%", (c, a) -> {
            Object base = a[1].one(c);
            if (!(base instanceof ItemStack stack)) throw new SkriptException("Custom item base must be an item stack");
            Mc.registerCustomItem(Mc.str(a[0], c), stack, Mc.str(a[2], c));
        });
        effect("unregister custom item %string%", (c, a) -> Mc.unregisterCustomItem(Mc.str(a[0], c)));
        effect("give custom item %string%[ to %players%]", (c, a) -> {
            ItemStack template = Mc.customItem(Mc.str(a[0], c));
            if (template.isEmpty()) throw new SkriptException("Unknown custom item: " + Mc.str(a[0], c));
            java.util.List<ServerPlayer> ps = (a[1] == null) ? java.util.List.of() : Mc.players(a[1], c);
            if (ps.isEmpty()) { Object d = c.get("player"); if (d == null) d = c.get("sender"); if (d instanceof ServerPlayer sp) ps = java.util.List.of(sp); }
            for (ServerPlayer p : ps) if (!p.getInventory().add(template.copy()))
                p.drop(template.copy(), false, net.minecraft.util.Prediction.SERVER_ONLY);
        });

        // =============================================================== script permission overrides
        effect("grant permission %string%[ to %players%]", (c, a) -> {
            String node = Mc.str(a[0], c);
            java.util.List<ServerPlayer> ps = (a[1] == null) ? java.util.List.of() : Mc.players(a[1], c);
            if (ps.isEmpty()) { Object d = c.get("player"); if (d == null) d = c.get("sender"); if (d instanceof ServerPlayer sp) ps = java.util.List.of(sp); }
            for (ServerPlayer p : ps) Mc.grantPermission(p, node);
        });
        effect("revoke permission %string% from %players%", (c, a) -> {
            String node = Mc.str(a[0], c);
            for (ServerPlayer p : Mc.players(a[1], c)) Mc.revokePermission(p, node);
        });
        effect("clear script permissions of %players%", (c, a) -> {
            for (ServerPlayer p : Mc.players(a[0], c)) Mc.clearScriptPermissions(p);
        });

        // =============================================================== messaging & UI
        effect("send action bar %string%[ to %players%]", (c, a) -> {
            Component t = Mc.text(Mc.str(a[0], c));
            java.util.List<ServerPlayer> ps = (a[1] == null) ? java.util.List.of() : Mc.players(a[1], c);
            if (ps.isEmpty()) { Object d = c.get("player"); if (d == null) d = c.get("sender"); if (d instanceof ServerPlayer sp) ps = java.util.List.of(sp); }
            for (ServerPlayer p : ps) p.connection.send(new ClientboundSetActionBarTextPacket(t));
        });
        effect("send title %string%[ with subtitle %string%][ to %players%][ for %timespan%][ with fadein %timespan%][ and fadeout %timespan%]", (c, a) -> {
            int stay = a[3] == null ? 70 : (int) Mc.ticksOf(a[3].one(c), 0);
            int in = a[4] == null ? 10 : (int) Mc.ticksOf(a[4].one(c), 0);
            int out = a[5] == null ? 20 : (int) Mc.ticksOf(a[5].one(c), 0);
            java.util.List<ServerPlayer> ps = Mc.players(a[2], c);
            if (ps.isEmpty()) { Object d = c.get("player"); if (d == null) d = c.get("sender"); if (d instanceof ServerPlayer sp) ps = java.util.List.of(sp); }
            for (ServerPlayer p : ps) {
                p.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
                p.connection.send(new ClientboundSetTitleTextPacket(SkriptTextComponentParity.compose(a[0].all(c))));
                if (a[1] != null) p.connection.send(new ClientboundSetSubtitleTextPacket(SkriptTextComponentParity.compose(a[1].all(c))));
            }
        });
        effect("reset title of %players%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) p.connection.send(new ClientboundClearTitlesPacket(true)); });
        effect("send bossbar %string%[ to %players%][ with color %color%][ with progress %number%]", (c, a) -> {
            BossEvent.BossBarColor col = BossEvent.BossBarColor.WHITE;
            if (a[2] != null) col = nearestBarColor(((Number) a[2].one(c)).intValue());
            ServerBossEvent bar = new ServerBossEvent(java.util.UUID.randomUUID(), Mc.text(Mc.str(a[0], c)), col, BossEvent.BossBarOverlay.PROGRESS);
            bar.setProgress((float) Math.max(0, Math.min(1, Mc.num(a[3], c, 1))));
            List<ServerPlayer> ps = Mc.players(a[1], c);
            if (ps.isEmpty()) { Object d = c.get("player"); if (d == null) d = c.get("sender"); if (d instanceof ServerPlayer sp) ps = List.of(sp); }
            for (ServerPlayer p : ps) bar.addPlayer(p);
            Sched.later(100, bar::removeAllPlayers);   // shown for 5 seconds
        });
        effect("broadcast %strings%[ to %world%]", (c, a) -> {
            Component t = Mc.text(Types.join(a[0].all(c)));
            ServerLevel w = a[1] == null ? null : (ServerLevel) a[1].one(c);
            if (w == null) Mc.server.getPlayerList().broadcastSystemMessage(t, false);
            else {
                for (ServerPlayer p : w.players()) p.sendSystemMessage(t);
                Mc.server.sendSystemMessage(t);
            }
        });
        effect("send formatted %strings%[ to %objects%]", (c, a) -> sendRich(c, a));
        effect("send %strings%[ to %objects%]", (c, a) -> sendRich(c, a));
        effect("kick %players%[ due to %string%]", (c, a) -> {
            Component r = Mc.text(a[1] == null ? "Kicked" : Mc.str(a[1], c));
            for (ServerPlayer p : Mc.players(a[0], c)) p.connection.disconnect(r);
        });
        effect("ban ip %string%[ due to %string%]", (c, a) -> Mc.runCommand(Mc.CONSOLE, "ban-ip " + Mc.str(a[0], c) + (a[1] == null ? "" : " " + Mc.str(a[1], c))));
        effect("unban ip %string%", (c, a) -> Mc.runCommand(Mc.CONSOLE, "pardon-ip " + Mc.str(a[0], c)));
        effect("ban %objects%[ due to %string%][ for %timespan%]", (c, a) -> {
            for (Object o : a[0].all(c)) {
                String n = o instanceof Entity e ? Mc.name(e) : Types.str(o);
                Mc.runCommand(Mc.CONSOLE, "ban " + n + (a[1] == null ? "" : " " + Mc.str(a[1], c)));
                if (a[2] != null) Vars.GLOBAL.set("__tempban::" + n, (double) (System.currentTimeMillis() + Mc.ticksOf(a[2].one(c), 0) * 50L));
            }
        });
        effect("unban %strings%", (c, a) -> { for (Object o : a[0].all(c)) { Mc.runCommand(Mc.CONSOLE, "pardon " + Types.str(o)); Vars.GLOBAL.set("__tempban::" + Types.str(o), null); } });

        // =============================================================== inventory & items
        effect("give %number% %itemstack%[ to %objects%]", (c, a) -> {
            int n = (int) Math.max(1, Types.toNum(a[0].one(c)));
            for (Object tgt : Mc.targets(a[2], c)) for (Object it : a[1].all(c)) {
                ItemStack st = Mc.stackOf(it).copy();
                if (st.isEmpty()) continue;
                st.setCount(Math.min(st.getMaxStackSize(), n));
                give(tgt, st);
            }
        });
        effect("give %itemstacks%[ to %objects%]", (c, a) -> {
            for (Object tgt : Mc.targets(a[1], c)) for (Object it : a[0].all(c)) give(tgt, Mc.stackOf(it));
        });
        // Fabric.SK 0.2.5 compatibility forms. These are aliases backed by SkFabric's
        // existing ItemStack/property and inventory implementations, not a second runtime.
        effect("give %objects% %itemstack% named %string%", (c, a) -> {
            for (Object tgt : Mc.targets(a[0], c)) for (Object it : a[1].all(c)) {
                ItemStack stack = Mc.stackOf(it).copy();
                if (!stack.isEmpty()) stack.set(DataComponents.CUSTOM_NAME, Mc.rich(Mc.str(a[2], c)));
                give(tgt, stack);
            }
        });
        effect("give %objects% %itemstacks%", (c, a) -> {
            for (Object tgt : Mc.targets(a[0], c)) for (Object it : a[1].all(c)) give(tgt, Mc.stackOf(it));
        });
        effect("give player %itemstack%", (c, a) -> {
            if (!(c.get("player") instanceof ServerPlayer player)) throw new SkriptException("'give player' requires a player context");
            give(player, Mc.stackOf(a[0].one(c)));
        });
        effect("give player %itemstack% named %string%", (c, a) -> {
            if (!(c.get("player") instanceof ServerPlayer player)) throw new SkriptException("'give player' requires a player context");
            ItemStack stack = Mc.stackOf(a[0].one(c)).copy();
            if (!stack.isEmpty()) stack.set(DataComponents.CUSTOM_NAME, Mc.text(Mc.str(a[1], c)));
            give(player, stack);
        });
        effect("remove all %itemtypes% from %objects%", (c, a) -> {
            if (a[1].changeable()) { a[1].change(c, Expr.Mode.REMOVE, a[0].all(c)); return; }
            for (Container inv : containers(a[1], c)) for (Object spec : a[0].all(c)) removeItems(inv, Mc.itemOf(spec), Integer.MAX_VALUE);
        });
        effect("remove all %itemtypes% from [the] %objects%'[s] inventory", (c, a) -> {
            for (Container inv : containers(a[1], c)) for (Object spec : a[0].all(c)) removeItems(inv, Mc.itemOf(spec), Integer.MAX_VALUE);
        });
        effect("remove all %itemtypes% from [the] inventory of %objects%", (c, a) -> {
            for (Container inv : containers(a[1], c)) for (Object spec : a[0].all(c)) removeItems(inv, Mc.itemOf(spec), Integer.MAX_VALUE);
        });
        effect("remove %itemstacks% from %objects%", (c, a) -> {
            if (a[1].changeable()) { a[1].change(c, Expr.Mode.REMOVE, a[0].all(c)); return; }
            for (Container inv : containers(a[1], c)) for (Object it : a[0].all(c)) { ItemStack s = Mc.stackOf(it); removeItems(inv, s.getItem(), s.getCount()); }
        });
        effect("set slot[s] %numbers% of %objects% to %itemstack%", (c, a) -> {
            ItemStack stack = Mc.stackOf(a[2].one(c));
            for (Container inv : containers(a[1], c)) for (Object so : a[0].all(c)) {
                int slot = (int) Types.toNum(so);
                if (slot >= 0 && slot < inv.getContainerSize()) inv.setItem(slot, stack.copy());
            }
        });
        effect("fill %inventory% with page %number% of %objects% with %number% entries", (c, a) -> {
            Object target = a[0].one(c);
            Container inv = target instanceof Container x ? x : target instanceof ServerPlayer p ? p.getInventory() : null;
            if (inv == null) throw new SkriptException("Expected an inventory");
            List<Object> source = a[2].all(c);
            int pageSize = Math.max(1, Math.min(inv.getContainerSize(), (int) Mc.num(a[3], c, inv.getContainerSize())));
            int pages = Math.max(1, (source.size() + pageSize - 1) / pageSize);
            int page = Math.max(1, Math.min(pages, (int) Mc.num(a[1], c, 1)));
            int from = (page - 1) * pageSize;
            inv.clearContent();
            for (int i = 0; i < pageSize && i < inv.getContainerSize() && from + i < source.size(); i++)
                inv.setItem(i, Mc.stackOf(source.get(from + i)));
            inv.setChanged();
        });
        effect("clear %objects%", (c, a) -> {
            if (a[0].changeable()) { a[0].change(c, Expr.Mode.DELETE, List.of()); return; }
            for (Container inv : containers(a[0], c)) inv.clearContent();
        });
        effect("drop %itemstacks% at %location%[ without velocity]", (c, a) -> {
            Loc l = Mc.needLoc(a[1], c);
            for (Object o : a[0].all(c)) drop(l, Mc.stackOf(o), false);
        });
        effect("equip %livingentities% with %itemstack%", (c, a) -> {
            for (Entity e : Mc.entities(a[0], c)) if (e instanceof LivingEntity l) {
                ItemStack s = Mc.stackOf(a[1].one(c));
                l.setItemSlot(l.getEquipmentSlotForItem(s), s);
            }
        });
        effect("enchant %itemstack% with %enchantment%[ at level %number%]", (c, a) -> {
            Holder<Enchantment> e = (Holder<Enchantment>) a[1].one(c);
            for (Object o : a[0].all(c)) if (o instanceof ItemStack s) s.enchant(e, (int) Mc.num(a[2], c, 1));
        });
        effect("enchant %itemstack% with %enchantment% %number%", (c, a) -> {
            Holder<Enchantment> e = (Holder<Enchantment>) a[1].one(c);
            for (Object o : a[0].all(c)) if (o instanceof ItemStack s) s.enchant(e, (int) Mc.num(a[2], c, 1));
        });
        effect("disenchant %itemstack%", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof ItemStack s) EnchantmentHelper.setEnchantments(s, ItemEnchantments.EMPTY); });
        effect("repair %itemstack%", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof ItemStack s) s.setDamageValue(0); });
        effect("open ender chest of %player% to %player%", (c, a) -> {
            ServerPlayer owner = Mc.players(a[0], c).stream().findFirst().orElse(null);
            for (ServerPlayer p : Mc.players(a[1], c)) if (owner != null) openChest(p, owner.getEnderChestInventory(), 3, Component.literal("Ender Chest"));
        });
        effect("close inventory of %players%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) p.closeContainer(); });
        effect("set GUI page of %players% to %number%", (c, a) -> {
            int page = Math.max(1, Math.min(100000, (int) Mc.num(a[1], c, 1)));
            for (ServerPlayer p : Mc.players(a[0], c)) GUI_PAGE.put(p.getUUID(), page);
        });
        effect("next GUI page of %players%", (c, a) -> {
            for (ServerPlayer p : Mc.players(a[0], c)) GUI_PAGE.compute(p.getUUID(), (id, old) -> Math.min(100000, (old == null ? 1 : old) + 1));
        });
        effect("previous GUI page of %players%", (c, a) -> {
            for (ServerPlayer p : Mc.players(a[0], c)) GUI_PAGE.compute(p.getUUID(), (id, old) -> Math.max(1, (old == null ? 1 : old) - 1));
        });
        effect("reset GUI page of %players%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) GUI_PAGE.remove(p.getUUID()); });
        effect("update inventory of %players%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) p.containerMenu.sendAllDataToRemote(); });
        effect("open crafting table[ to %players%]", (c, a) -> { java.util.List<ServerPlayer> ps = (a[0] == null) ? java.util.List.of() : Mc.players(a[0], c); if (ps.isEmpty()) { Object d = c.get("player"); if (d == null) d = c.get("sender"); if (d instanceof ServerPlayer sp) ps = java.util.List.of(sp); } openCrafting(ps); });
        effect("open %inventory%[ to %players%]", (c, a) -> {
            Object inv = a[0].one(c);
            java.util.List<ServerPlayer> ps = (a[1] == null) ? java.util.List.of() : Mc.players(a[1], c);
            if (ps.isEmpty()) { Object d = c.get("player"); if (d == null) d = c.get("sender"); if (d instanceof ServerPlayer sp) ps = java.util.List.of(sp); }
            if (inv instanceof SkriptGuiSyntax.Gui gui) { SkriptGuiSyntax.open(gui, ps); return; }
            if (inv instanceof ItemStack st && st.is(Items.CRAFTING_TABLE)) { openCrafting(ps); return; }
            Container cont = inv instanceof Container x ? x : inv instanceof ServerPlayer o ? o.getInventory() : null;
            if (cont == null) throw new SkriptException("Expected an inventory");
            for (ServerPlayer p : ps) openChest(p, cont, Math.max(1, Math.min(6, cont.getContainerSize() / 9)), Component.literal("Inventory"));
        });

        // =============================================================== entity & player manipulation
        effect("teleport %entities% to %location%", (c, a) -> { Loc l = Mc.needLoc(a[1], c); for (Entity e : Mc.entities(a[0], c)) teleport(e, l); });
        effect("push %entities% upward at speed %number%", (c, a) -> {
            double speed = Math.max(-20, Math.min(20, Mc.num(a[1], c, 1)));
            for (Entity entity : Mc.entities(a[0], c)) {
                entity.setDeltaMovement(entity.getDeltaMovement().add(0, speed, 0));
                entity.needsSync = true; entity.syncVelocity = true;
            }
        });
        effect("push %entities% %direction%[ at speed %number%]", (c, a) -> {
            String d = Types.str(a[1].one(c)); double sp = Mc.num(a[2], c, 1);
            Vec3 v = switch (d) { case "up" -> new Vec3(0, 1, 0); case "down" -> new Vec3(0, -1, 0); case "north" -> new Vec3(0, 0, -1);
                case "south" -> new Vec3(0, 0, 1); case "east" -> new Vec3(1, 0, 0); default -> new Vec3(-1, 0, 0); };
            for (Entity e : Mc.entities(a[0], c)) { e.setDeltaMovement(e.getDeltaMovement().add(v.scale(sp))); e.needsSync = true; e.syncVelocity = true; }
        });
        // One pattern handles both items (durability) and living entities (hearts). A separate item pattern
        // registered earlier would swallow `damage {entity} by 5` because placeholders parse any variable.
        Syntax.effectDetailed("damage %objects% by %number%[ hearts]", (c, a, source) -> {
            double n = Mc.num(a[1], c, 1);
            // `by 4 hearts` = 8 health points; `by 4` = 4 health points.
            boolean hearts = source.toLowerCase(Locale.ROOT).contains("heart");
            for (Object o : a[0].all(c)) {
                if (o instanceof LivingEntity l && Mc.lvl(l) != null) hurt(l, (float) (n * (hearts ? 2f : 1f)));
                else if (o instanceof ItemStack st) st.setDamageValue(st.getDamageValue() + (int) n);
            }
        });
        effect("heal %livingentities%[ by %number% hearts]", (c, a) -> {
            for (Entity e : Mc.entities(a[0], c)) if (e instanceof LivingEntity l) { if (a[1] == null) l.setHealth(l.getMaxHealth()); else l.heal((float) Mc.num(a[1], c, 1) * 2f); }
        });
        effect("kill %entities%", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) { ServerLevel w = Mc.lvl(e); if (w != null) Mc.invoke(e, "kill", w); } });
        effect("spawn %entitytype%[ at %location%]", (c, a) -> {
            Loc l = a[1] == null ? Mc.locOf(c.get("player")) : Mc.needLoc(a[1], c);
            if (l == null) throw new SkriptException("No location to spawn at");
            EntityType<?> t = (EntityType<?>) a[0].one(c);
            Entity e = Mc.createEntity(t, l.level(), EntitySpawnReason.COMMAND);
            if (e == null) throw new SkriptException("Can't spawn that");
            if (!Limits.allowSpawn()) throw new SkriptException("Too many entities spawned this tick (limit " + Limits.maxSpawnsPerTick + ")");
            e.setPos(l.x(), l.y(), l.z());
            l.level().addFreshEntity(e);
            Mc.lastSpawned = e;
            c.ev.put("entity", e);
        });
        effect("ignite %entities%[ for %timespan%]", (c, a) -> {
            float secs = a[1] == null ? 5 : Mc.ticksOf(a[1].one(c), 0) / 20f;
            for (Entity e : Mc.entities(a[0], c)) Mc.invoke(e, "igniteForSeconds", secs);
        });
        effect("ignite %entities% for %number% seconds", (c, a) -> {
            float seconds = (float) Math.max(0, Math.min(86_400, Mc.num(a[1], c, 5)));
            for (Entity entity : Mc.entities(a[0], c)) Mc.invoke(entity, "igniteForSeconds", seconds);
        });
        effect("extinguish %entities%", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) e.clearFire(); });
        effect("apply[ potion] %statuseffect%[ of tier %number%][ to %livingentities%][ for %timespan%]", (c, a) -> {
            Object o = a[0].one(c);
            Holder<MobEffect> eff = o instanceof Holder<?> h && h.value() instanceof MobEffect ? (Holder<MobEffect>) h : (o instanceof MobEffectInstance inst ? inst.getEffect() : null);
            if (eff == null) throw new SkriptException("Expected a potion effect, got " + Types.str(o));
            int amp = (int) Mc.num(a[1], c, 1) - 1;
            int dur = a[3] == null ? 600 : (int) Mc.ticksOf(a[3].one(c), 0);
            java.util.List<Entity> targets;
            if (a[2] == null) {
                Object d = c.get("player"); if (d == null) d = c.get("sender");
                targets = (d instanceof LivingEntity l) ? java.util.List.of(l) : java.util.List.of();
            } else targets = Mc.entities(a[2], c);
            for (Entity e : targets) if (e instanceof LivingEntity l) l.addEffect(new MobEffectInstance(eff, dur, Math.max(0, amp)));
        });
        effect("apply instant damage %number% to [the ]victim", (c, a) -> {
            Object victim = c.get("victim");
            if (!(victim instanceof LivingEntity living)) throw new SkriptException("Instant damage can only be applied in an entity damage context");
            Holder<MobEffect> instantDamage = Mc.holder(BuiltInRegistries.MOB_EFFECT, "instant_damage");
            if (instantDamage == null) throw new SkriptException("Instant damage effect is unavailable in this registry");
            int tier = Math.max(1, Math.min(256, (int) Mc.num(a[0], c, 1)));
            living.addEffect(new MobEffectInstance(instantDamage, 1, tier - 1));
        });
        effect("set freeze ticks of (victim|player) to %number%", (c, a) -> {
            Object target = c.get("victim");
            if (!(target instanceof LivingEntity)) target = c.get("player");
            if (!(target instanceof LivingEntity living)) throw new SkriptException("Freeze ticks require a living entity context");
            int ticks = Math.max(0, Math.min(20 * 60 * 60, (int) Mc.num(a[1], c, 0)));
            Mc.invoke(living, "setTicksFrozen", ticks);
        });
        effect("clear all potion effects of %livingentities%", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) if (e instanceof LivingEntity l) l.removeAllEffects(); });
        effect("remove[ potion] %statuseffect% from %livingentities%", (c, a) -> {
            Object o = a[0].one(c);
            Holder<MobEffect> eff = o instanceof Holder<?> h && h.value() instanceof MobEffect ? (Holder<MobEffect>) h : (o instanceof MobEffectInstance inst ? inst.getEffect() : null);
            if (eff == null) throw new SkriptException("Expected a potion effect, got " + Types.str(o));
            for (Entity e : Mc.entities(a[1], c)) if (e instanceof LivingEntity l) l.removeEffect(eff);
        });
        effect("make %entities% ride %entity%", (c, a) -> { Entity v = (Entity) a[1].one(c); for (Entity e : Mc.entities(a[0], c)) ride(e, v); });
        // Pumpkin/Skript-compatible forms; all aliases share the same real entity operations.
        effect("(make|let|force) %entities% [to] (ride|mount) [(in|on)] %entity%", (c, a) -> {
            Entity vehicle = (Entity) a[1].one(c);
            for (Entity passenger : Mc.entities(a[0], c)) ride(passenger, vehicle);
        });
        effect("dismount %entities%", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) e.stopRiding(); });
        effect("(make|let|force) %entities% [to] (dismount|leave vehicle)", (c, a) -> {
            for (Entity entity : Mc.entities(a[0], c)) entity.stopRiding();
        });
        effect("strike lightning[ effect] at %location%", (c, a) -> {
            Loc l = Mc.needLoc(a[0], c);
            Entity bolt = Mc.createEntity(net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT, l.level(), EntitySpawnReason.COMMAND);
            if (bolt != null) { bolt.setPos(l.x(), l.y(), l.z()); l.level().addFreshEntity(bolt); }
        });
        effect("lightning at player", (c, a) -> {
            Loc location = Mc.locOf(c.get("player"));
            if (location == null) throw new SkriptException("'lightning at player' requires a player context");
            Entity bolt = Mc.createEntity(net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT, location.level(), EntitySpawnReason.COMMAND);
            if (bolt != null) { bolt.setPos(location.x(), location.y(), location.z()); location.level().addFreshEntity(bolt); }
        });
        effect("set damage to damage * %number%", (c, a) -> {
            Object current = c.get("damage");
            if (!(current instanceof Number amount)) throw new SkriptException("Damage multiplier can only be used in a damage event");
            double multiplier = Math.max(0, Math.min(100, Mc.num(a[0], c, 1)));
            c.set("damage", amount.doubleValue() * multiplier);
        });
        effect("create explosion of force %number% at %location%[ with fire %boolean%]", (c, a) -> {
            Loc l = Mc.needLoc(a[1], c);
            boolean fire = a[2] != null && Types.truthy(a[2].one(c));
            l.level().explode(null, l.x(), l.y(), l.z(), (float) Mc.num(a[0], c, 1), fire, Level.ExplosionInteraction.TNT);
        });
        effect("feed %players%[ by %number%]", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) p.getFoodData().setFoodLevel(Math.min(20, p.getFoodData().getFoodLevel() + (a[1] == null ? 20 : (int) Mc.num(a[1], c, 20)))); });
        effect("starve %players%[ by %number%]", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) p.getFoodData().setFoodLevel(Math.max(0, p.getFoodData().getFoodLevel() - (a[1] == null ? 20 : (int) Mc.num(a[1], c, 20)))); });
        effect("make %players% say %string%", (c, a) -> {
            for (ServerPlayer p : Mc.players(a[0], c)) Mc.server.getPlayerList().broadcastSystemMessage(Mc.text("<" + Mc.name(p) + "> " + Mc.str(a[1], c)), false);
        });
        effect("(make|force) %players% to (say|send [the] message[s]) %strings%", (c, a) -> {
            String message = String.join(" ", a[1].all(c).stream().map(Types::str).toList());
            for (ServerPlayer p : Mc.players(a[0], c))
                Mc.server.getPlayerList().broadcastSystemMessage(Mc.text("<" + Mc.name(p) + "> " + message), false);
        });
        effect("make %players% execute command %string%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) Mc.runCommand(p, Mc.str(a[1], c)); });
        effect("give %number% (xp|experience)[ to %players%]", (c, a) -> {
            java.util.List<ServerPlayer> ps = (a[1] == null) ? java.util.List.of() : Mc.players(a[1], c);
            if (ps.isEmpty()) { Object d = c.get("player"); if (d == null) d = c.get("sender"); if (d instanceof ServerPlayer sp) ps = java.util.List.of(sp); }
            for (ServerPlayer p : ps) p.giveExperiencePoints((int) Mc.num(a[0], c, 0));
        });
        effect("clear chat of %players%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) for (int i = 0; i < 100; i++) p.sendSystemMessage(Component.empty()); });
        effect("op %players%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) Mc.runCommand(Mc.CONSOLE, "op " + Mc.name(p)); });
        effect("deop %players%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) Mc.runCommand(Mc.CONSOLE, "deop " + Mc.name(p)); });
        effect("(op|operator) %players%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) Mc.runCommand(Mc.CONSOLE, "op " + Mc.name(p)); });
        effect("(deop|de-op) %players%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) Mc.runCommand(Mc.CONSOLE, "deop " + Mc.name(p)); });

        // =============================================================== world & blocks
        effect("set blocks within %location% and %location% to %itemtype%", (c, a) -> {
            Loc p1 = Mc.needLoc(a[0], c), p2 = Mc.needLoc(a[1], c);
            BlockState st = blockState(a[2].one(c));
            long vol = (long) (Math.abs(p1.pos().getX() - p2.pos().getX()) + 1) * (Math.abs(p1.pos().getY() - p2.pos().getY()) + 1) * (Math.abs(p1.pos().getZ() - p2.pos().getZ()) + 1);
            if (vol > 1_000_000) throw new SkriptException("Refusing to set " + vol + " blocks in one go (limit 1,000,000)");
            for (BlockPos bp : BlockPos.betweenClosed(p1.pos(), p2.pos())) p1.level().setBlock(bp, st, 3);
        });
        effect("set block at %location% to %itemtype/blockdata%", (c, a) -> { Loc l = Mc.needLoc(a[0], c); l.level().setBlock(l.pos(), blockState(a[1].one(c)), 3); });
        for (String bp : new String[]{"set block[ ](data|state) of %blocks% to %blockdata%", "set %blocks%'[s] block[ ](data|state) to %blockdata%"})
            effect(bp, (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof Blk b) b.level().setBlock(b.pos(), blockState(a[1].one(c)), 3); });
        effect("break block at %location%[ naturally][ using %itemstack%]", (c, a) -> {
            Loc l = Mc.needLoc(a[0], c);
            if (a[1] != null) { BlockState st = l.level().getBlockState(l.pos()); Block.dropResources(st, l.level(), l.pos(), l.level().getBlockEntity(l.pos()), null, Mc.stackOf(a[1].one(c))); l.level().removeBlock(l.pos(), false); }
            else l.level().destroyBlock(l.pos(), true);
        });
        effect("toggle %blocks%", (c, a) -> {
            for (Object o : a[0].all(c)) if (o instanceof Blk b) {
                BlockState st = b.state();
                for (BooleanProperty pr : List.of(BlockStateProperties.OPEN, BlockStateProperties.POWERED))
                    if (st.hasProperty(pr)) { b.level().setBlock(b.pos(), st.setValue(pr, !st.getValue(pr)), 3); break; }
            }
        });
        effect("grow tree of type %treetype% at %location%", (c, a) -> {
            Loc l = Mc.needLoc(a[1], c);
            Item sap = Mc.val(BuiltInRegistries.ITEM, Types.str(a[0].one(c)) + "_sapling");
            if (!(sap instanceof BlockItem bi)) throw new SkriptException("Unknown tree type");
            l.level().setBlock(l.pos(), bi.getBlock().defaultBlockState(), 3);
            for (int i = 0; i < 30 && l.level().getBlockState(l.pos()).getBlock() == bi.getBlock(); i++) BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), l.level(), l.pos());
        });
        effect("generate fake block %itemtype% at %location% for %players%", (c, a) -> {
            Loc l = Mc.needLoc(a[1], c); BlockState st = blockState(a[0].one(c));
            for (ServerPlayer p : Mc.players(a[2], c)) p.connection.send(new ClientboundBlockUpdatePacket(l.pos(), st));
        });
        effect("set weather[ in %world%] to clear", (c, a) -> weather(world(a[0], c), false, false));
        effect("set weather[ in %world%] to rain", (c, a) -> weather(world(a[0], c), true, false));
        effect("set weather[ in %world%] to thunder", (c, a) -> weather(world(a[0], c), true, true));
        effect("set time[ in %world%] to %time%", (c, a) -> {
            Object t = a[1].one(c);
            long ticks = t instanceof Types.Timespan ts ? ts.ticks() : (long) Types.toNum(t);
            Mc.setDayTime(world(a[0], c), ticks);
        });
        effect("save %worlds%", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof ServerLevel w) w.save(null, true, false); });

        // block / container inventory add (before the generic add-to so it wins over generic add)
        for (String ap : new String[]{"add %itemstacks% to [the] inventory of %objects%", "add %itemstacks% to %objects%'[s] inventory"})
            effect(ap, (c, a) -> {
                List<Container> cs = containers(a[1], c);
                for (Object o : a[0].all(c)) {
                    ItemStack st = Mc.stackOf(o); if (st == null || st.isEmpty()) continue;
                    for (Container cont : cs) give((Object) cont, st.copy());
                }
            });

        // =============================================================== audio & visuals
        // Pumpkin record 025: sound categories and both argument orders. Registered before the legacy short form below.
        String cat = "[ (in|from) (master|music|records|weather|blocks|hostile|neutral|players|ambient|voice)]";
        effectDetailed("play sound[s] %strings%" + cat + "[ (at|with) volume %number%][ (and|at|with) pitch %number%] (at|on|from) %location%[ (to|for) %players%]",
                (c, a, src) -> playSounds(c, a, src, true));
        effectDetailed("play sound[s] %strings%" + cat + "[ (at|with) volume %number%][ (and|at|with) pitch %number%][ (to|for) %players%][ (at|on|from) %location%]",
                (c, a, src) -> playSounds(c, a, src, false));
        effect("play sound %string%[ at %location%][ to %players%][ with volume %number%][ and pitch %number%]", (c, a) -> {
            Holder<SoundEvent> holder = soundHolder(Mc.str(a[0], c)); SoundEvent snd = holder.value();
            float vol = (float) Mc.num(a[3], c, 1), pitch = (float) Mc.num(a[4], c, 1);
            if (a[2] != null) {
                for (ServerPlayer p : Mc.players(a[2], c)) {
                    if (p.connection == null) continue;
                    Loc l = a[1] == null ? Mc.loc(p) : Mc.needLoc(a[1], c);
                    p.connection.send(new ClientboundSoundPacket(holder, SoundSource.MASTER, l.x(), l.y(), l.z(), vol, pitch, p.getRandom().nextLong()));
                }
            } else {
                Object _d = c.get("player"); if (_d == null) _d = c.get("sender");
                Loc l = a[1] != null ? Mc.needLoc(a[1], c) : Mc.locOf(_d);
                if (l != null) l.level().playSound(null, l.x(), l.y(), l.z(), snd, SoundSource.MASTER, vol, pitch);
            }
        });
        effect("stop sound %string%[ for %players%]", (c, a) -> {
            for (ServerPlayer p : Mc.players(a[1] == null ? Expr.constant(c.get("player")) : a[1], c))
                if (p.connection != null) p.connection.send(new ClientboundStopSoundPacket(Mc.id(Mc.str(a[0], c)), null));
        });
        for (String pp : new String[]{"(show|draw) %number% [of] %particle% [particle] at %location%[ offset by %number%, %number%, %number%][ with (extra|speed) %-number%][ (to|for) %-players%]",
                "(show|draw) %number% [of] %particle% [particle] %directions% %location%[ offset by %number%, %number%, %number%][ with (extra|speed) %-number%][ (to|for) %-players%]"})
            effect(pp, (c, a) -> {
                Loc l = Mc.needLoc(a[2], c); int count = (int) Mc.num(a[0], c, 1);
                if (!Limits.allowParticles(count)) throw new SkriptException("Too many particles this tick (limit " + Limits.maxParticlesPerTick + ")");
                var opt = McTypes.particle(a[1].one(c));
                double dx = a[3] == null ? 0 : Mc.num(a[3], c, 0), dy = a[4] == null ? 0 : Mc.num(a[4], c, 0), dz = a[5] == null ? 0 : Mc.num(a[5], c, 0);
                double ex = a[6] == null ? 0 : Mc.num(a[6], c, 0);
                if (a[7] != null) { for (ServerPlayer p : Mc.players(a[7], c)) { if (p.connection != null) p.connection.send(new net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket(opt, false, false, l.x(), l.y(), l.z(), (float) dx, (float) dy, (float) dz, (float) ex, count)); } }
                else l.level().sendParticles(opt, l.x(), l.y(), l.z(), count, dx, dy, dz, ex);
            });
        effect("spawn %number% of %particle% at %location%[ offset by %number%, %number%, %number%][ with extra %number%]", (c, a) -> {
            Loc l = Mc.needLoc(a[2], c);
            if (!Limits.allowParticles((long) Mc.num(a[0], c, 1))) throw new SkriptException("Too many particles this tick (limit " + Limits.maxParticlesPerTick + ")");
            l.level().sendParticles(McTypes.particle(a[1].one(c)), l.x(), l.y(), l.z(), (int) Mc.num(a[0], c, 1),
                    Mc.num(a[3], c, 0), Mc.num(a[4], c, 0), Mc.num(a[5], c, 0), Mc.num(a[6], c, 0));
        });
        effect("launch firework at %location%[ with color %color%][ with power %number%]", (c, a) -> {
            Loc l = Mc.needLoc(a[0], c);
            int rgb = a[1] == null ? 0xFF0000 : ((Number) a[1].one(c)).intValue();
            ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
            var boom = new net.minecraft.world.item.component.FireworkExplosion(net.minecraft.world.item.component.FireworkExplosion.Shape.LARGE_BALL,
                    new it.unimi.dsi.fastutil.ints.IntArrayList(new int[]{rgb}), new it.unimi.dsi.fastutil.ints.IntArrayList(), false, false);
            rocket.set(DataComponents.FIREWORKS, new net.minecraft.world.item.component.Fireworks((int) Mc.num(a[2], c, 1), List.of(boom)));
            l.level().addFreshEntity(new net.minecraft.world.entity.projectile.FireworkRocketEntity(l.level(), l.x(), l.y(), l.z(), rocket));
        });

        // =============================================================== flow & system
        // =============================================================== custom item metadata
        effect("rename %itemstack% to %string%", (c, a) -> {
            for (Object value : a[0].all(c)) if (value instanceof ItemStack stack)
                stack.set(DataComponents.CUSTOM_NAME, Mc.text(Mc.str(a[1], c)));
        });
        effect("set persistent data %string% of %itemstack% to %string%", (c, a) -> {
            String key = Mc.str(a[0], c), value = Mc.str(a[2], c);
            if (key.isBlank() || key.length() > 128) throw new SkriptException("Persistent item data key must contain 1-128 characters");
            for (Object item : a[1].all(c)) if (item instanceof ItemStack stack && !stack.isEmpty())
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString("skfabric:" + key, value));
        });
        effect("delete persistent data %string% of %itemstack%", (c, a) -> {
            String key = "skfabric:" + Mc.str(a[0], c);
            for (Object item : a[1].all(c)) if (item instanceof ItemStack stack && !stack.isEmpty())
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(key));
        });

        effect("execute %objects% command %string%", (c, a) -> { for (Object who : a[0].all(c)) Mc.runCommand(who, Mc.str(a[1], c)); });
        effect("execute command %string%", (c, a) -> Mc.runCommand(Mc.CONSOLE, Mc.str(a[0], c)));
    }

    // ------------------------------------------------------------------ helpers
    static void teleport(Entity e, Loc l) {
        e.teleport(new TeleportTransition(l.level(), l.vec(), Vec3.ZERO, l.yaw(), l.pitch(), TeleportTransition.DO_NOTHING));
    }

    static void hurt(LivingEntity l, float amt) {
        ServerLevel w = Mc.lvl(l);
        if (w == null) return;
        var holder = w.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                .get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE, Mc.id("minecraft:generic"))).orElse(null);
        net.minecraft.world.damagesource.DamageSource src = holder != null
                ? new net.minecraft.world.damagesource.DamageSource(holder) : w.damageSources().generic();
        l.hurtServer(w, src, amt);
    }

    static ServerLevel world(Expr e, Ctx c) {
        Object o = e == null ? c.get("world") : e.one(c);
        if (o instanceof ServerLevel w) return w;
        if (o != null) { ServerLevel w = Mc.world(Types.str(o)); if (w != null) return w; }
        ServerPlayer p = Mc.eventPlayer(c);
        return p != null ? Mc.lvl(p) : Mc.overworld();
    }

    static void weather(ServerLevel w, boolean rain, boolean thunder) {
        int dur = 6000;
        if (Mc.server == null) throw new SkriptException("No server");
        Mc.server.setWeatherParameters(rain ? 0 : dur, rain ? dur : 0, rain, thunder);
    }

    static BlockState blockState(Object o) {
        if (o instanceof BlockState bs) return bs;
        if (o instanceof Mc.Blk b) return b.state();
        Item it = Mc.itemOf(o);
        if (it instanceof BlockItem bi) return bi.getBlock().defaultBlockState();
        if (it == Items.AIR) return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        throw new SkriptException("'" + Types.str(o) + "' is not a block");
    }

    /** Handles a registered SkFabric shapeless recipe when the vanilla crafting result slot is clicked. */
    static boolean tryCustomCraft(AbstractContainerMenu menu, ServerPlayer player) {
        if (menu == null || player == null || !menu.getClass().getSimpleName().equals("CraftingMenu")) return false;
        if (menu.slots.size() < 10) return false;
        List<ItemStack> grid = new ArrayList<>(9);
        for (int i = 1; i <= 9; i++) grid.add(menu.slots.get(i).getItem());
        for (ScriptRecipe recipe : SCRIPT_RECIPES.values()) {
            if (!matchesShapeless(grid, recipe.ingredients())) continue;
            // Recheck and consume only after a complete match; preserve unrelated components.
            for (ItemStack ingredient : recipe.ingredients()) {
                int remaining = ingredient.getCount();
                for (ItemStack cell : grid) {
                    if (remaining <= 0) break;
                    if (!cell.isEmpty() && ItemStack.isSameItemSameComponents(cell, ingredient)) {
                        int take = Math.min(remaining, cell.getCount()); cell.shrink(take); remaining -= take;
                    }
                }
            }
            for (int i = 1; i <= 9; i++) menu.slots.get(i).setChanged();
            ItemStack output = recipe.result().copy();
            if (!player.getInventory().add(output) && !output.isEmpty()) player.drop(output, false, net.minecraft.util.Prediction.SERVER_ONLY);
            McExtra.onCraft(player, recipe.result());
            menu.broadcastChanges();
            return true;
        }
        return false;
    }

    private static boolean matchesShapeless(List<ItemStack> grid, List<ItemStack> ingredients) {
        List<ItemStack> remaining = grid.stream().map(ItemStack::copy).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        for (ItemStack need : ingredients) {
            int count = need.getCount();
            for (ItemStack have : remaining) {
                if (count <= 0) break;
                if (!have.isEmpty() && ItemStack.isSameItemSameComponents(have, need)) {
                    int take = Math.min(count, have.getCount());
                    have.shrink(take);
                    count -= take;
                }
            }
            if (count > 0) return false;
        }
        return remaining.stream().allMatch(ItemStack::isEmpty);
    }

    static void give(Object tgt, ItemStack s) {
        if (tgt instanceof ServerPlayer p) { if (!p.getInventory().add(s) && !s.isEmpty()) p.drop(s, false, net.minecraft.util.Prediction.SERVER_ONLY); }
        else if (tgt instanceof Blk b) { var be = b.level().getBlockEntity(b.pos()); if (be instanceof Container bc) give(bc, s); }
        else if (tgt instanceof Container cont) { for (int i = 0; i < cont.getContainerSize() && !s.isEmpty(); i++) {
            ItemStack cur = cont.getItem(i);
            if (cur.isEmpty()) { cont.setItem(i, s.copy()); s.setCount(0); }
            else if (ItemStack.isSameItemSameComponents(cur, s) && cur.getCount() < cur.getMaxStackSize()) { int mv = Math.min(s.getCount(), cur.getMaxStackSize() - cur.getCount()); cur.grow(mv); s.shrink(mv); } } }
    }

    static List<Container> containers(Expr e, Ctx c) {
        List<Container> out = new ArrayList<>();
        for (Object o : Mc.all(e, c)) {
            if (o instanceof ServerPlayer p) out.add(p.getInventory());
            else if (o instanceof Blk b) { var be = b.level().getBlockEntity(b.pos()); if (be instanceof Container bc) out.add(bc); }
            else if (o instanceof Container x) out.add(x);
            else if (o instanceof AbstractContainerMenu menu) out.add(new Container() {
                @Override public int getContainerSize() { return menu.slots.size(); }
                @Override public boolean isEmpty() { for (int i = 0; i < getContainerSize(); i++) if (!getItem(i).isEmpty()) return false; return true; }
                @Override public ItemStack getItem(int i) { return i >= 0 && i < getContainerSize() ? menu.getSlot(i).getItem() : ItemStack.EMPTY; }
                @Override public ItemStack removeItem(int i, int count) { if (i < 0 || i >= getContainerSize()) return ItemStack.EMPTY; var sl = menu.getSlot(i); ItemStack st = sl.getItem(); if (st.isEmpty()) return ItemStack.EMPTY; int take = Math.min(count, st.getCount()); ItemStack res = st.copyWithCount(take); sl.remove(take); return res; }
                @Override public ItemStack removeItemNoUpdate(int i) { return ItemStack.EMPTY; }
                @Override public void setItem(int i, ItemStack st) { if (i >= 0 && i < getContainerSize()) menu.getSlot(i).set(st); }
                @Override public void setChanged() {}
                @Override public boolean stillValid(net.minecraft.world.entity.player.Player player) { return true; }
                @Override public void clearContent() { for (int i = 0; i < getContainerSize(); i++) menu.getSlot(i).set(ItemStack.EMPTY); }
            });
        }
        return out;
    }

    static void removeItems(Container inv, Item item, int max) {
        int left = max;
        for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (s.getItem() != item) continue;
            int take = Math.min(left, s.getCount());
            s.shrink(take); left -= take;
            if (s.isEmpty()) inv.setItem(i, ItemStack.EMPTY);
        }
    }

    static void drop(Loc l, ItemStack s, boolean velocity) {
        ItemEntity ie = new ItemEntity(l.level(), l.x(), l.y(), l.z(), s);
        if (!velocity) ie.setDeltaMovement(Vec3.ZERO);
        l.level().addFreshEntity(ie);
    }

    static void openChest(ServerPlayer p, Container cont, int rows, Component dflt) {
        String named = McExprs.TITLES.get(cont);
        Component title = named != null ? Mc.text(named) : dflt;
        GUI.put(p.getUUID(), named != null ? named : dflt.getString());
        GUI_PAGE.put(p.getUUID(), 1);
        MenuType<ChestMenu> type = switch (rows) { case 1 -> MenuType.GENERIC_9x1; case 2 -> MenuType.GENERIC_9x2; case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4; case 5 -> MenuType.GENERIC_9x5; default -> MenuType.GENERIC_9x6; };
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new ChestMenu(type, id, inv, cont, rows), title));
        AbstractContainerMenu menu = p.containerMenu;
        if (menu != null) MENU_TITLES.put(menu, named != null ? named : dflt.getString());
    }

    /** Pick the closest vanilla boss bar color for an RGB int. */
    static BossEvent.BossBarColor nearestBarColor(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        if (r > 200 && g > 200 && b > 200) return BossEvent.BossBarColor.WHITE;
        if (r > 200 && g < 100 && b > 150) return BossEvent.BossBarColor.PINK;
        if (r > 150 && b > 150) return BossEvent.BossBarColor.PURPLE;
        if (r > 200 && g > 200) return BossEvent.BossBarColor.YELLOW;
        if (r > g && r > b) return BossEvent.BossBarColor.RED;
        if (g > r && g > b) return BossEvent.BossBarColor.GREEN;
        return BossEvent.BossBarColor.BLUE;
    }

    /** Expire temp-bans; call about once a second from the tick hook. */
    static void checkTempBans() {
        long now = System.currentTimeMillis();
        for (String k : Vars.GLOBAL.keys("__tempban::")) {
            Object v = Vars.GLOBAL.get(k);
            if (v instanceof Number n && n.longValue() <= now) { Mc.runCommand(Mc.CONSOLE, "pardon " + k.substring("__tempban::".length())); Vars.GLOBAL.set(k, null); }
        }
    }

    private static final java.util.regex.Pattern SOUND_CAT = java.util.regex.Pattern.compile("(?i)\\b(?:in|from)\\s+(master|music|records|weather|blocks|hostile|neutral|players|ambient|voice)\\b");
    private static SoundSource soundCategory(String source) {
        java.util.regex.Matcher m = SOUND_CAT.matcher(source);
        if (!m.find()) return SoundSource.MASTER;
        try { return SoundSource.valueOf(m.group(1).toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { return SoundSource.MASTER; }
    }
    private static Holder<SoundEvent> soundHolder(String name) {
        net.minecraft.resources.Identifier id = Mc.id(name);
        if (id != null) {
            var ref = BuiltInRegistries.SOUND_EVENT.get(id).orElse(null);
            if (ref != null) return ref;
        }
        return Holder.direct(SoundEvent.createVariableRangeEvent(id == null ? Mc.id("entity.experience_orb.pickup") : id));
    }
    /** Record 025. Argument order: sounds, volume, pitch, then (location, players) or (players, location). */
    private static void playSounds(Ctx c, Expr[] a, String source, boolean locationFirst) {
        SoundSource category = soundCategory(source);
        float vol = (float) Mc.num(a[1], c, 1), pitch = (float) Mc.num(a[2], c, 1);
        Expr locE = locationFirst ? a[3] : a[4], playersE = locationFirst ? a[4] : a[3];
        for (Object name : a[0].all(c)) {
            Holder<SoundEvent> holder = soundHolder(Types.str(name)); SoundEvent snd = holder.value();
            if (playersE != null) {
                for (ServerPlayer p : Mc.players(playersE, c)) {
                    if (p.connection == null) continue;
                    Loc l = locE == null ? Mc.loc(p) : Mc.needLoc(locE, c);
                    p.connection.send(new ClientboundSoundPacket(holder, category, l.x(), l.y(), l.z(), vol, pitch, p.getRandom().nextLong()));
                }
            } else {
                Loc l = locE != null ? Mc.needLoc(locE, c) : Mc.locOf(c.get("player"));
                if (l == null) throw new SkriptException("No location to play the sound at");
                l.level().playSound(null, l.x(), l.y(), l.z(), snd, category, vol, pitch);
            }
        }
    }
}
