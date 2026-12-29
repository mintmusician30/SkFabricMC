package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class McEvents {
    private McEvents() {}

    // ===================================================================== syntax
    public static void registerSyntax() {
        String[][] plain = {
                {"load", "load"}, {"unload", "unload"}, {"server start", "server (start|load)"}, {"server stop", "server (stop|unload)"},
                {"join", "(join|connect)"}, {"first join", "first join"}, {"quit", "(quit|disconnect|leave)"},
                {"chat", "chat"}, {"move", "(move|walk)"}, {"teleport", "teleport"}, {"jump", "jump"},
                {"toggle sneak", "(toggle sneak|sneak toggle|sneak)"}, {"toggle sprint", "(toggle sprint|sprint toggle|sprint)"},
                {"toggle flight", "(toggle flight|flight toggle)"}, {"respawn", "respawn"},
                {"bed enter", "bed enter"}, {"bed leave", "bed leave"}, {"fishing", "fish[ing]"},
                {"xp change", "(xp|experience) change"}, {"level up", "level[ ]up"}, {"game mode change", "(game mode|gamemode) change"},
                {"world change", "world change"}, {"item drop", "(item drop|drop)"},
                {"inventory click", "inventory click"}, {"inventory item move", "inventory item move"}, {"inventory close", "inventory close"},
                {"weather change", "weather change"}, {"thunder change", "thunder change"},
                {"chunk load", "chunk load"}, {"chunk unload", "chunk unload"}, {"shoot", "shoot"},
                {"vehicle enter", "vehicle enter"}, {"vehicle exit", "vehicle exit"}};
        for (String[] e : plain) Syntax.event(e[0], e[1], null);

        Syntax.event("command", "command[ %string%]", a -> a[0] == null ? null :
                c -> normCommand(Mc.str(a[0], c)).equalsIgnoreCase(normCommand(Types.str(c.get("command")))));
        Syntax.event("break", "(break|mine)[ of %itemtype%]", a -> item(a[0], "block"));
        Syntax.alias("event", "(break|mine)[ of %itemtype%]", "break[ of %itemtype%]", false);
        Syntax.alias("event", "(break|mine)[ of %itemtype%]", "mine[ of %itemtype%]", false);
        Syntax.event("place", "(place|build)[ of %itemtype%]", a -> item(a[0], "block"));
        Syntax.event("consume", "(consume|eat|drink)[ of %itemtype%]", a -> item(a[0], "item"));
        Syntax.event("right click", "(right click|rightclick|interact)[ on %itemtype/entitytype%]", a -> click(a[0]));
        Syntax.event("left click", "(left click|leftclick)[ on %itemtype/entitytype%]", a -> click(a[0]));
        Syntax.event("damage", "(damage|hurt)[ of %entitytype%][ by %entitytype%]", a -> {
            if (a[0] == null && a[1] == null) return null;
            return c -> (a[0] == null || Mc.entityMatches(c.get("victim"), a[0].all(c))) && (a[1] == null || Mc.entityMatches(c.get("attacker"), a[1].all(c)));
        });
        Syntax.event("death", "(death|die)[ of %entitytype%]", a -> a[0] == null ? null : c -> Mc.entityMatches(c.get("victim"), a[0].all(c)));
        Syntax.event("spawn", "spawn[ of %entitytype%]", a -> a[0] == null ? null : c -> Mc.entityMatches(c.get("entity"), a[0].all(c)));
    }

    private static String strip(String s) { return s.startsWith("/") ? s.substring(1) : s; }
    private static String normCommand(String s) {
        s = strip(s.trim());
        if (s.length() >= 2 && ((s.charAt(0) == '"' && s.endsWith("\"")) || (s.charAt(0) == '\'' && s.endsWith("'")))) s = s.substring(1, s.length() - 1);
        return strip(s.trim());
    }
    private static Predicate<Ctx> item(Expr spec, String key) { return spec == null ? null : c -> Mc.itemMatches(c.get(key), spec.all(c)); }
    private static Predicate<Ctx> click(Expr spec) {
        if (spec == null) return null;
        return c -> {
            List<Object> sp = spec.all(c);
            if (c.get("entity") != null && Mc.entityMatches(c.get("entity"), sp)) return true;
            return c.get("block") != null && Mc.itemMatches(c.get("block"), sp) || c.get("item") != null && Mc.itemMatches(c.get("item"), sp);
        };
    }

    // ===================================================================== firing helpers
    private static boolean cancelled(String ev, Consumer<Ctx> fill) {
        boolean r = Bus.has(ev) && Bus.fire(ev, fill).cancelled;
        // Pumpkin record 524: the generic `click` event fires for both mouse buttons.
        if ((ev.equals("right click") || ev.equals("left click")) && Bus.has("click")) r |= Bus.fire("click", fill).cancelled;
        return r;
    }
    private static void fire(String ev, Consumer<Ctx> fill) { if (Bus.has(ev)) Bus.fire(ev, fill); }

    // ===================================================================== Fabric hooks
    public static void registerHooks() {
        ServerLifecycleEvents.SERVER_STARTED.register(s -> fire("server start", c -> {}));
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> fire("server stop", c -> {}));

        ServerPlayConnectionEvents.JOIN.register((h, sender, server) -> {
            ServerPlayer p = h.getPlayer();
            String k = "__seen::" + p.getUUID();
            boolean first = Vars.GLOBAL.get(k) == null;
            Vars.GLOBAL.set(k, true);
            STATE.put(p.getUUID(), snapshot(p));
            Ctx jc = Bus.fire("join", c -> c.set("player", p).set("world", Mc.lvl(p)));
            if (first) {
                Ctx fc = Bus.fire("first join", c -> c.set("player", p).set("world", Mc.lvl(p)));
                if (fc.get("join-message") != null) jc.ev.put("join-message", fc.get("join-message"));
            }
            String nm = p.getDisplayName().getString();
            Component pend = PENDING_JOIN.remove(nm);
            Object jm = jc.get("join-message");
            Component out = jm != null ? Mc.text(Types.str(jm)) : pend;
            if (out != null) deliverJoin(p, out);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((h, server) -> {
            ServerPlayer p = h.getPlayer();
            Ctx qc = Bus.fire("quit", c -> c.set("player", p).set("world", Mc.lvl(p)));
            STATE.remove(p.getUUID());
            Mc.clearScriptPermissions(p);
            String nm = p.getDisplayName().getString();
            Object qm = qc.get("quit-message");
            String qs = qm == null ? null : Types.str(qm);
            Component pend = PENDING_QUIT.remove(nm);
            if (qs != null) {
                CUSTOM_QUIT.put(nm, qs);
                if (pend != null) { CUSTOM_QUIT.remove(nm); broadcastRaw(Mc.text(qs)); }
            } else if (pend != null) broadcastRaw(pend);
        });

        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((msg, sender, params) -> {
            if (!Bus.has("chat")) return true;
            String text = msg.signedContent();
            Ctx r = Bus.fire("chat", c -> c.set("player", sender).set("message", text).set("world", Mc.lvl(sender)));
            if (r.cancelled) return false;
            String newText = Types.str(r.get("message")), fmt = r.get("format") == null ? null : Types.str(r.get("format"));
            if (fmt == null && newText.equals(text)) return true;           // untouched: let vanilla broadcast it
            if (fmt == null) fmt = "<%player%> %message%";
            Mc.server.getPlayerList().broadcastSystemMessage(Mc.text(fmt.replace("%player%", Mc.name(sender)).replace("%message%", newText)), false);
            return false;                                                      // we sent our own version
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((old, nw, alive) -> fire("respawn", c -> c.set("player", nw).set("world", Mc.lvl(nw))));
        EntitySleepEvents.START_SLEEPING.register((e, pos) -> { if (e instanceof ServerPlayer p) fire("bed enter", c -> c.set("player", p).set("block", new Blk(Mc.lvl(p), pos))); });
        EntitySleepEvents.STOP_SLEEPING.register((e, pos) -> { if (e instanceof ServerPlayer p) fire("bed leave", c -> c.set("player", p).set("block", new Blk(Mc.lvl(p), pos))); });
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((p, from, to) ->
                fire("world change", c -> c.set("player", p).set("from", from).set("to", to).set("world", to)));

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(player instanceof ServerPlayer p) || !(level instanceof ServerLevel sl) || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            Blk b = new Blk(sl, hit.getBlockPos());
            ItemStack held = p.getMainHandItem();
            boolean cancel = cancelled("right click", c -> c.set("player", p).set("block", b).set("item", held).set("world", sl).set("click-action", "right click block"));
            if (!cancel && held.getItem() instanceof BlockItem && Bus.has("place")) {
                Blk placed = new Blk(sl, hit.getBlockPos().relative(hit.getDirection()));
                cancel = cancelled("place", c -> c.set("player", p).set("block", placed).set("item", held).set("world", sl));
            }
            return cancel ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(player instanceof ServerPlayer p) || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            ItemStack held = p.getMainHandItem();
            boolean cancel = cancelled("right click", c -> c.set("player", p).set("item", held).set("world", Mc.lvl(p)).set("click-action", "right click air"));
            return cancel ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayer p) || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            boolean cancel = cancelled("right click", c -> c.set("player", p).set("entity", entity).set("item", p.getMainHandItem()).set("world", Mc.lvl(p)).set("click-action", "right click entity"));
            return cancel ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        AttackBlockCallback.EVENT.register((player, level, hand, pos, dir) -> {
            if (!(player instanceof ServerPlayer p) || !(level instanceof ServerLevel sl)) return InteractionResult.PASS;
            boolean cancel = cancelled("left click", c -> c.set("player", p).set("block", new Blk(sl, pos)).set("item", p.getMainHandItem()).set("world", sl).set("click-action", "left click block"));
            // Pumpkin record 409: block damage = the player starts hitting a block.
            cancel |= cancelled("block damage", c -> c.set("player", p).set("block", new Blk(sl, pos)).set("item", p.getMainHandItem()).set("world", sl));
            return cancel ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            boolean cancel = cancelled("left click", c -> c.set("player", p).set("entity", entity).set("item", p.getMainHandItem()).set("world", Mc.lvl(p)).set("click-action", "left click entity"));
            cancel |= cancelled("attack attempt", c -> c.set("player", p).set("entity", entity).set("item", p.getMainHandItem()).set("world", Mc.lvl(p)));   // record 390-02
            return cancel ? InteractionResult.FAIL : InteractionResult.PASS;
        });

        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
            if (!(player instanceof ServerPlayer p) || !(level instanceof ServerLevel sl) || !Bus.has("break")) return true;
            List<Object> drops = new ArrayList<>(Block.getDrops(state, sl, pos, be, p, p.getMainHandItem()));
            return !cancelled("break", c -> c.set("player", p).set("block", new Blk(sl, pos)).set("item", p.getMainHandItem()).set("world", sl).set("drops", drops));
        });

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!Bus.has("damage")) return true;
            Ctx r = Bus.fire("damage", c -> {
                c.set("victim", entity).set("attacker", source.getEntity()).set("damage", (double) amount)
                        .set("cause", source.getMsgId()).set("world", Mc.lvl(entity));
                if (entity instanceof ServerPlayer p) c.set("player", p);
            });
            return !r.cancelled && Types.toNum(r.get("damage")) > 0;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            // players already fired "death" from GenPlayerDeathMixin (before the drops); fall back here if that hook is not active
            if (entity instanceof ServerPlayer sp && EARLY_DEATH.remove(sp.getUUID())) return;
            fire("death", c -> {
                c.set("victim", entity).set("attacker", source.getEntity()).set("cause", source.getMsgId()).set("world", Mc.lvl(entity));
                if (entity instanceof ServerPlayer p) c.set("player", p);
            });
        });

        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity.tickCount > 0 || entity instanceof Player) return;       // only brand-new entities, not chunk reloads
            if (entity instanceof Projectile pr) {
                PumpkinFinalMinecraft.lastShot = pr;
                fire("shoot", c -> c.set("shooter", pr.getOwner()).set("projectile", pr).set("entity", pr).set("world", world));
            } else if (entity instanceof ItemEntity ie && Mc.tryInvoke(ie, "getOwner") instanceof ServerPlayer thrower) {
                if (cancelled("item drop", c -> c.set("player", thrower).set("item", ie.getItem()).set("entity", ie).set("world", world))) world.getServer().execute(entity::discard);
            }
            if (Bus.has("spawn") && cancelled("spawn", c -> c.set("entity", entity).set("world", world))) world.getServer().execute(entity::discard);
        });
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk, generated) -> { if (Bus.has("chunk load")) fire("chunk load", c -> c.set("world", world).set("location", chunkLoc(world, chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ()))); });
        ServerChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> { if (Bus.has("chunk unload")) fire("chunk unload", c -> c.set("world", world).set("location", chunkLoc(world, chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ()))); });

        ServerTickEvents.END_SERVER_TICK.register(McEvents::tick);
    }


    private static final java.util.Set<java.util.UUID> EARLY_DEATH = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Fires `on death` for a player before the inventory is dropped, so `keep the inventory [and experience]` can still take effect. */
    public static void firePlayerDeath(ServerPlayer p, net.minecraft.world.damagesource.DamageSource source) {
        if (!Bus.has("death")) return;
        EARLY_DEATH.add(p.getUUID());
        Ctx r;
        try {
            r = Bus.fire("death", c -> c.set("victim", p).set("attacker", source.getEntity()).set("cause", source.getMsgId()).set("world", Mc.lvl(p)).set("player", p));
        } catch (RuntimeException e) { Bus.error("[hooks] death: " + e, e); return; }
        if (Boolean.TRUE.equals(r.get("keep-inventory"))) McHooks.KEEP_INVENTORY.add(p.getUUID());
        if (Boolean.TRUE.equals(r.get("keep-xp"))) McHooks.KEEP_XP.add(p.getUUID());
    }
    private static Loc chunkLoc(ServerLevel w, int x, int z) { return new Loc(w, x, 64, z, 0, 0); }

    // ===================================================================== hooks used by mixins
    public static void onConsume(LivingEntity e, ItemStack s) {
        if (e instanceof ServerPlayer p) fire("consume", c -> c.set("player", p).set("item", s.copy()).set("world", Mc.lvl(p)));
    }
    /** Returns true to cancel the click. */
    public static boolean onClick(AbstractContainerMenu menu, int slot, int button, ContainerInput type, Player pl) {
        if (type == ContainerInput.QUICK_CRAFT && pl instanceof ServerPlayer dp && Bus.has("inventory drag")) {
            boolean cancel = cancelled("inventory drag", c -> c.set("player", dp).set("slot", (double) slot).set("inventory", menu).set("button", (double) button)
                    .set("title", McEffects.GUI.getOrDefault(dp.getUUID(), "")).set("world", Mc.lvl(dp)));
            if (cancel) menu.sendAllDataToRemote();
            return cancel;
        }
        if (!(pl instanceof ServerPlayer p)) return false;
        if (SkriptGuiSyntax.handleClick(menu, slot, p)) { menu.sendAllDataToRemote(); return true; }
        ItemStack clicked = slot >= 0 && slot < menu.slots.size() ? menu.slots.get(slot).getItem() : ItemStack.EMPTY;
        if (slot == 0 && type == ContainerInput.PICKUP && McEffects.tryCustomCraft(menu, p)) return true;
        String action = type.name().toLowerCase(Locale.ROOT);
        String title = McEffects.GUI.getOrDefault(p.getUUID(), "");
        // This is a cancellable *attempt* event. Vanilla applies the actual slot mutation
        // after clicked() returns, so scripts can reliably veto movement here.
        boolean moveAttempt = type == ContainerInput.PICKUP || type == ContainerInput.QUICK_MOVE
                || type == ContainerInput.SWAP || type == ContainerInput.THROW || type == ContainerInput.PICKUP_ALL;
        if (moveAttempt && Bus.has("inventory item move")) {
            boolean cancelMove = cancelled("inventory item move", c -> c.set("player", p)
                    .set("slot", (double) slot).set("inventory", menu).set("item", clicked.copy())
                    .set("click-action", action).set("button", (double) button)
                    .set("title", title).set("world", Mc.lvl(p)));
            if (cancelMove) { menu.sendAllDataToRemote(); return true; }
        }
        if (!Bus.has("inventory click")) return false;
        boolean cancel = cancelled("inventory click", c -> c.set("player", p).set("slot", (double) slot).set("inventory", menu)
                .set("item", clicked.copy()).set("click-action", action).set("button", (double) button).set("title", title).set("world", Mc.lvl(p)));
        if (cancel) menu.sendAllDataToRemote();
        return cancel;
    }
    public static void onClose(ServerPlayer p) {
        fire("inventory close", c -> c.set("player", p).set("inventory-close-reason", McProducers.takeCloseReason()).set("title", McEffects.GUI.getOrDefault(p.getUUID(), "")).set("world", Mc.lvl(p)));
        McEffects.GUI.remove(p.getUUID());
        McEffects.GUI_PAGE.remove(p.getUUID());
    }
    // ------------------------------------------------------------------ join/quit messages
    private static final Map<String, Component> PENDING_JOIN = new HashMap<>(), PENDING_QUIT = new HashMap<>();
    private static final Map<String, String> CUSTOM_QUIT = new HashMap<>();

    private static void broadcastRaw(Component msg) {
        if (Mc.server == null) return;
        for (ServerPlayer q : Mc.server.getPlayerList().getPlayers()) q.sendSystemMessage(msg);
        Mc.server.sendSystemMessage(msg);
    }

    /** Sends a join message to everyone, including the joining player (not yet in the player list during the JOIN event). */
    private static void deliverJoin(ServerPlayer joining, Component msg) {
        if (Mc.server == null) return;
        for (ServerPlayer q : Mc.server.getPlayerList().getPlayers()) if (q != joining) q.sendSystemMessage(msg);
        joining.sendSystemMessage(msg);
        Mc.server.sendSystemMessage(msg);
    }

    /** Suppresses vanilla join/quit broadcasts so the script event can replace them. */
    public static boolean interceptSystemMessage(Component message) {
        if (!(message.getContents() instanceof TranslatableContents tc)) return false;
        String key = tc.getKey();
        boolean join = key.equals("multiplayer.player.joined") || key.equals("multiplayer.player.joined.renamed");
        boolean quit = key.equals("multiplayer.player.left");
        if (!join && !quit) return false;
        Object[] args = tc.getArgs();
        String name = args.length == 0 ? "" : args[0] instanceof Component c ? c.getString() : String.valueOf(args[0]);
        if (join) {
            if (!Bus.has("join") && !Bus.has("first join")) return false;
            PENDING_JOIN.put(name, message);
            return true;
        }
        if (!Bus.has("quit")) return false;
        String custom = CUSTOM_QUIT.remove(name);
        if (custom != null) { broadcastRaw(Mc.text(custom)); return true; }
        PENDING_QUIT.put(name, message);
        return true;
    }

    /** Returns true to cancel the command. */
    public static boolean onCommand(CommandSourceStack src, String cmd) {
        String rawLine = strip(cmd.trim());
        final String line = rawLine.startsWith("/") ? rawLine.substring(1) : rawLine;
        String[] parts = line.split("\\s+");
        List<Object> args = new ArrayList<>(Arrays.asList(parts).subList(Math.min(1, parts.length), parts.length));
        Entity ent = src.getEntity();
        if (Bus.has("command")) {
            boolean cancel = cancelled("command", c -> {
                c.set("command", parts[0].toLowerCase(Locale.ROOT)).set("arguments", args).set("message", "/" + line);
                if (ent instanceof ServerPlayer p) c.set("player", p).set("sender", p).set("world", Mc.lvl(p)); else c.set("sender", Mc.CONSOLE);
            });
            if (cancel) return true;
        }
        String label = parts[0].toLowerCase(Locale.ROOT);
        if (Bus.command(label) != null) {
            String raw = line.length() > parts[0].length() ? line.substring(parts[0].length()).trim() : "";
            SkMod.dispatchScriptCommand(src, label, raw);
            return true;
        }
        // A matching `on command "/x"` trigger handles this command; hide vanilla's unknown-command reply.
        // Only when no vanilla/registered command has this label, so an unfiltered `on command:` trigger
        // never blocks real commands such as /sk, /gamemode or /list.
        boolean known = Mc.server != null && Mc.server.getCommands().getDispatcher().getRoot().getChild(label) != null;
        if (!known && Bus.has("command") && Bus.anyCommandTriggerMatches(label)) return true;
        return false;
    }

    // ===================================================================== tick polling
    private static final class PS {
        double x, y, z; float yaw, pitch; boolean sneak, sprint, fly, fishing; int xp, lvl, jumps; GameType gm; Entity vehicle; ServerLevel level;
    }
    private static final Map<UUID, PS> STATE = new HashMap<>();
    private static boolean rain, thunder, weatherInit;

    private static PS snapshot(ServerPlayer p) {
        PS s = new PS();
        s.x = p.getX(); s.y = p.getY(); s.z = p.getZ(); s.yaw = p.getYRot(); s.pitch = p.getXRot();
        s.sneak = p.isShiftKeyDown(); s.sprint = p.isSprinting(); s.fly = p.getAbilities().flying;
        s.xp = p.totalExperience; s.lvl = p.experienceLevel; s.gm = p.gameMode.getGameModeForPlayer();
        s.jumps = p.getStats().getValue(Stats.CUSTOM.get(Stats.JUMP)); s.vehicle = p.getVehicle(); s.fishing = p.fishing != null; s.level = Mc.lvl(p);
        return s;
    }

    private static void tick(net.minecraft.server.MinecraftServer server) {
        Bus.tick();                                                    // timers + wait() continuations
        if (server.getTickCount() % 20 == 0) McEffects.checkTempBans();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            PS s = STATE.computeIfAbsent(p.getUUID(), k -> snapshot(p));
            try { poll(p, s); } catch (RuntimeException e) { Bus.error("[events] " + e, e); }
        }
        ServerLevel ow = Mc.overworld();
        if (ow != null) {
            boolean r = ow.isRaining(), t = ow.isThundering();
            if (weatherInit) {
                if (r != rain) fire("weather change", c -> c.set("world", ow).set("weather", r ? "rain" : "clear"));
                if (t != thunder) fire("thunder change", c -> c.set("world", ow).set("weather", t ? "thunder" : "clear"));
            }
            rain = r; thunder = t; weatherInit = true;
        }
    }

    private static void poll(ServerPlayer p, PS s) {
        ServerLevel lvl = Mc.lvl(p);
        double dx = p.getX() - s.x, dy = p.getY() - s.y, dz = p.getZ() - s.z, d2 = dx * dx + dy * dy + dz * dz;
        boolean rotated = Math.abs(p.getYRot() - s.yaw) > 0.5f || Math.abs(p.getXRot() - s.pitch) > 0.5f;
        Loc from = new Loc(s.level, s.x, s.y, s.z, s.yaw, s.pitch), to = Mc.loc(p);
        boolean sameWorld = lvl == s.level;

        boolean revert = false;
        if (sameWorld && d2 > 100 && Bus.has("teleport")) revert |= cancelled("teleport", c -> c.set("player", p).set("from", from).set("to", to).set("world", lvl));
        if (!revert && sameWorld && (d2 > 1e-4 || rotated) && Bus.has("move")) revert |= cancelled("move", c -> c.set("player", p).set("from", from).set("to", to).set("world", lvl));
        if (revert) { p.connection.teleport(s.x, s.y, s.z, s.yaw, s.pitch); }
        else { s.x = p.getX(); s.y = p.getY(); s.z = p.getZ(); s.yaw = p.getYRot(); s.pitch = p.getXRot(); }
        s.level = lvl;

        int j = p.getStats().getValue(Stats.CUSTOM.get(Stats.JUMP));
        if (j > s.jumps) fire("jump", c -> c.set("player", p).set("world", lvl));
        s.jumps = j;

        boolean sn = p.isShiftKeyDown(), sp = p.isSprinting(), fl = p.getAbilities().flying;
        if (sn != s.sneak) fire("toggle sneak", c -> c.set("player", p).set("state", sn));
        if (sp != s.sprint) fire("toggle sprint", c -> c.set("player", p).set("state", sp));
        if (fl != s.fly) fire("toggle flight", c -> c.set("player", p).set("state", fl));
        s.sneak = sn; s.sprint = sp; s.fly = fl;

        int xp = p.totalExperience, lv = p.experienceLevel;
        if (xp != s.xp) { int o = s.xp; fire("xp change", c -> c.set("player", p).set("xp", (double) xp).set("old-level", (double) o)); }
        if (lv > s.lvl) { int o = s.lvl; fire("level up", c -> c.set("player", p).set("level", (double) lv).set("old-level", (double) o).set("new-level", (double) lv)); }
        s.xp = xp; s.lvl = lv;

        GameType gm = p.gameMode.getGameModeForPlayer();
        if (gm != s.gm) { GameType o = s.gm; fire("game mode change", c -> c.set("player", p).set("old-gamemode", o).set("new-gamemode", gm)); }
        s.gm = gm;

        Entity veh = p.getVehicle();
        if (veh != s.vehicle) {
            if (s.vehicle != null) { Entity old = s.vehicle; fire("vehicle exit", c -> c.set("player", p).set("vehicle", old)); }
            if (veh != null) fire("vehicle enter", c -> c.set("player", p).set("vehicle", veh));
            s.vehicle = veh;
        }

        boolean fish = p.fishing != null;
        if (fish != s.fishing) fire("fishing", c -> c.set("player", p).set("state", fish ? "cast" : "reel in").set("bobber", p.fishing));
        s.fishing = fish;
    }
}
