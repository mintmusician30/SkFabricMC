package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

import static dev.skfabric.engine.Syntax.*;

/**
 * Session-3 events, effects and conditions. EVERYTHING HERE IS UNCOMPILED AND UNTESTED (no JDK 25 / Minecraft jars were
 * available when it was written). The mixin hooks are called from dev.skfabric.mixin.*Mixin classes.
 */
public final class McExtra {
    private McExtra() {}

    private static boolean cancelled(String ev, Consumer<Ctx> fill) { return Bus.has(ev) && Bus.fire(ev, fill).cancelled; }
    private static void fire(String ev, Consumer<Ctx> fill) { if (Bus.has(ev)) Bus.fire(ev, fill); }
    private static ServerLevel sl(Level l) { return l instanceof ServerLevel s ? s : null; }
    private static void who(Ctx c, Entity e) { if (e instanceof ServerPlayer p) c.set("player", p); }

    // ===================================================================== syntax
    public static void registerSyntax() {
        String[][] plain = {
                {"world load", "world load"}, {"world unload", "world unload"}, {"kick", "kick"}, {"item pickup", "(item pickup|pickup)"},
                {"item break", "item break"}, {"item mend", "item mend"}, {"swap hands", "(hand swap|swap hands|swap)"},
                {"held slot change", "held slot change"}, {"inventory open", "inventory open"}, {"inventory drag", "inventory drag"},
                {"craft", "craft[ing]"}, {"smelt", "smelt"}, {"anvil prepare", "anvil prepare"}, {"anvil result", "anvil result"},
                {"grindstone", "grindstone"}, {"smithing", "smithing"}, {"brew", "brew[ing]"}, {"food change", "(food|hunger)[ level] change"},
                {"heal", "heal"}, {"bucket fill", "bucket fill"}, {"bucket empty", "bucket empty"}, {"block physics", "block physics"}, {"redstone", "redstone"}, {"block burn", "block burn"},
                {"block fade", "block fade"}, {"block spread", "block spread"}, {"block grow", "(block grow|grow)"}, {"leaves decay", "leaves decay"},
                {"sign change", "sign change"}, {"piston extend", "piston extend"}, {"piston retract", "piston retract"}, {"fertilize", "fertilize"},
                {"fluid flow", "fluid flow"}, {"hopper transfer", "hopper transfer"}, {"vehicle damage", "vehicle damage"}, {"vehicle destroy", "vehicle destroy"}, {"explosion", "explosion"}, {"explosion prime", "explosion prime"}, {"target", "target"},
                {"tame", "tame"}, {"breed", "breed"}, {"shear", "shear"}, {"combust", "combust"}, {"mount", "mount"}, {"dismount", "dismount"},
                {"projectile hit", "projectile hit"}, {"server list ping", "server list ping"}, {"time change", "(time change|day night change)"}};
        for (String[] e : plain) Syntax.event(e[0], e[1], null);

        // ---- effects: hide / reveal ----
        effect("hide %players% from %players%", (c, a) -> { for (ServerPlayer t : Mc.players(a[0], c)) for (ServerPlayer v : Mc.players(a[1], c)) hide(t, v); });
        effect("hide %players%", (c, a) -> { for (ServerPlayer t : Mc.players(a[0], c)) { VANISHED.add(t.getUUID()); for (ServerPlayer v : Mc.online()) hide(t, v); } });
        effect("reveal %players% to %players%", (c, a) -> { for (ServerPlayer t : Mc.players(a[0], c)) for (ServerPlayer v : Mc.players(a[1], c)) reveal(t, v); });
        effect("reveal %players%", (c, a) -> { for (ServerPlayer t : Mc.players(a[0], c)) { VANISHED.remove(t.getUUID()); for (ServerPlayer v : Mc.online()) reveal(t, v); } });

        // ---- conditions ----
        cond("%players% (is|are) (vanished|hidden)", (c, a) -> { var l = Mc.players(a[0], c); return !l.isEmpty() && l.stream().allMatch(p -> VANISHED.contains(p.getUUID())); });
        cond("%players% (is|are) hidden from %players%", (c, a) -> {
            var t = Mc.players(a[0], c); var v = Mc.players(a[1], c);
            if (t.isEmpty() || v.isEmpty()) return false;
            for (ServerPlayer x : t) for (ServerPlayer y : v) if (!HIDDEN.getOrDefault(y.getUUID(), Set.of()).contains(x.getUUID()) && !VANISHED.contains(x.getUUID())) return false;
            return true;
        });
        cond("%objects% (is|are) banned", (c, a) -> {
            var l = a[0].all(c);
            if (l.isEmpty()) return false;
            for (Object o : l) if (!banned(o instanceof ServerPlayer p ? Mc.name(p) : Types.str(o))) return false;
            return true;
        });
    }

    // ===================================================================== hide / reveal  (partial: see IMPLEMENTATION_STATUS)
    static final Set<UUID> VANISHED = new HashSet<>();
    static final Map<UUID, Set<UUID>> HIDDEN = new HashMap<>();      // viewer -> hidden targets

    static void hide(ServerPlayer target, ServerPlayer viewer) {
        if (target == viewer) return;
        HIDDEN.computeIfAbsent(viewer.getUUID(), k -> new HashSet<>()).add(target.getUUID());
        sendHide(target, viewer);
    }
    private static void sendHide(ServerPlayer target, ServerPlayer viewer) {
        if (viewer.connection == null) return;
        viewer.connection.send(new ClientboundRemoveEntitiesPacket(target.getId()));
        viewer.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(target.getUUID())));
    }
    static void reveal(ServerPlayer target, ServerPlayer viewer) {
        Set<UUID> s = HIDDEN.get(viewer.getUUID());
        if (s != null) s.remove(target.getUUID());
        if (viewer.connection == null) return;
        viewer.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(target)));
        ServerLevel w = Mc.lvl(target);
        if (w != null) {                                   // re-track so the entity is sent to viewers again (brief flicker for everyone)
            Object cache = Mc.tryInvoke(w, "getChunkSource");
            if (cache != null) { Mc.tryInvoke(cache, "removeEntity", target); Mc.tryInvoke(cache, "addEntity", target); }
        }
    }
    /** Server tracking re-sends hidden players when they move; re-hide every 10 ticks. */
    private static void maintainHidden(net.minecraft.server.MinecraftServer server) {
        if (server.getTickCount() % 10 != 0 || (HIDDEN.isEmpty() && VANISHED.isEmpty())) return;
        for (ServerPlayer v : server.getPlayerList().getPlayers()) {
            for (UUID id : HIDDEN.getOrDefault(v.getUUID(), Set.of())) { ServerPlayer t = server.getPlayerList().getPlayer(id); if (t != null) sendHide(t, v); }
            for (UUID id : VANISHED) { ServerPlayer t = server.getPlayerList().getPlayer(id); if (t != null && t != v) sendHide(t, v); }
        }
    }

    /** Reads banned-players.json from the server's working directory (no profile API needed). */
    static boolean banned(String name) {
        try {
            Path f = Path.of("banned-players.json");
            if (!Files.exists(f)) return false;
            String json = Files.readString(f).toLowerCase(Locale.ROOT);
            return json.contains("\"name\": \"" + name.toLowerCase(Locale.ROOT) + "\"") || json.contains("\"name\":\"" + name.toLowerCase(Locale.ROOT) + "\"");
        } catch (Exception e) { return false; }
    }

    // ===================================================================== Fabric hooks
    private static final Map<UUID, Integer> FOOD = new HashMap<>();
    private static Boolean wasDay;

    public static void registerHooks() {
        ServerLevelEvents.LOAD.register((server, world) -> fire("world load", c -> c.set("world", world)));
        ServerLevelEvents.UNLOAD.register((server, world) -> fire("world unload", c -> c.set("world", world)));

        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(player instanceof ServerPlayer p) || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            ItemStack held = p.getMainHandItem();
            if (!(held.getItem() instanceof BucketItem)) return InteractionResult.PASS;
            String ev = held.is(Items.BUCKET) ? "bucket fill" : "bucket empty";
            return cancelled(ev, c -> c.set("player", p).set("item", held).set("world", Mc.lvl(p))) ? InteractionResult.FAIL : InteractionResult.PASS;
        });

        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof PrimedTnt && entity.tickCount == 0 && cancelled("explosion prime", c -> c.set("entity", entity).set("world", world)))
                world.getServer().execute(entity::discard);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            maintainHidden(server);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                int f = p.getFoodData().getFoodLevel();
                Integer old = FOOD.put(p.getUUID(), f);
                if (old != null && old != f) fire("food change", c -> c.set("player", p).set("old-food", (double) old).set("food", (double) f).set("world", Mc.lvl(p)));
            }
            ServerLevel ow = Mc.overworld();
            if (ow != null && Mc.tryInvoke(ow, "getDayTime") instanceof Long t) {
                boolean day = t % 24000 < 12000;
                if (wasDay != null && wasDay != day) fire("time change", c -> c.set("world", ow).set("time", day ? "day" : "night"));
                wasDay = day;
            }
        });
    }

    // ===================================================================== mixin hooks (return true = cancel)
    public static boolean onPickup(ItemEntity ie, Player pl) {
        if (!(pl instanceof ServerPlayer p)) return false;
        return cancelled("item pickup", c -> c.set("player", p).set("item", ie.getItem().copy()).set("entity", ie).set("world", Mc.lvl(p)));
    }
    public static boolean onPlayerAction(ServerPlayer p, ServerboundPlayerActionPacket pk) {
        if (pk.getAction() != ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND) return false;
        return cancelled("swap hands", c -> c.set("player", p).set("item", p.getMainHandItem().copy()).set("offhand", p.getOffhandItem().copy()).set("world", Mc.lvl(p)));
    }
    public static boolean onHeldSlot(ServerPlayer p, int slot) {
        Object old = Mc.tryInvoke(p.getInventory(), "getSelectedSlot");
        double o = old instanceof Integer i ? i : -1;
        if (o == slot) return false;
        return cancelled("held slot change", c -> c.set("player", p).set("old-slot", o).set("new-slot", (double) slot).set("world", Mc.lvl(p)));
    }
    public static boolean onSign(ServerPlayer p, BlockPos pos, String[] lines) {
        List<Object> ls = new ArrayList<>(Arrays.asList((Object[]) lines));
        return cancelled("sign change", c -> c.set("player", p).set("block", new Blk(Mc.lvl(p), pos)).set("lines", ls).set("world", Mc.lvl(p)));
    }
    public static void onKick(ServerPlayer p) { if (p != null) fire("kick", c -> c.set("player", p).set("world", Mc.lvl(p))); }
    public static boolean onHeal(LivingEntity e, float amount) {
        return cancelled("heal", c -> { c.set("entity", e).set("amount", (double) amount).set("heal-amount", (double) amount).set("world", Mc.lvl(e)); who(c, e); });
    }
    public static void onItemBreak(LivingEntity e, Item item) {
        fire("item break", c -> { c.set("entity", e).set("item", new ItemStack(item)).set("world", Mc.lvl(e)); who(c, e); });
    }
    public static boolean onTarget(Mob mob, LivingEntity target) {
        if (target == null) return false;
        return cancelled("target", c -> { c.set("entity", mob).set("target", target).set("world", Mc.lvl(mob)); who(c, target); });
    }
    public static boolean onCombust(Entity e, float seconds) {
        return cancelled("combust", c -> { c.set("entity", e).set("seconds", (double) seconds).set("world", Mc.lvl(e)); who(c, e); });
    }
    public static boolean onMount(Entity rider, Entity vehicle) {
        return cancelled("mount", c -> { c.set("entity", rider).set("vehicle", vehicle).set("world", Mc.lvl(rider)); who(c, rider); });
    }
    public static void onDismount(Entity rider) {
        Entity v = rider.getVehicle();
        if (v != null) fire("dismount", c -> { c.set("entity", rider).set("vehicle", v).set("world", Mc.lvl(rider)); who(c, rider); });
    }
    public static boolean onShear(Entity sheep, ItemStack tool) { return cancelled("shear", c -> c.set("entity", sheep).set("item", tool.copy()).set("world", Mc.lvl(sheep))); }
    public static boolean onBreed(Animal a, Animal b) { return cancelled("breed", c -> c.set("entity", a).set("partner", b).set("world", Mc.lvl(a))); }
    public static void onTame(TamableAnimal a, Player owner) {
        fire("tame", c -> { c.set("entity", a).set("world", Mc.lvl(a)); if (owner instanceof ServerPlayer p) c.set("player", p); });
    }
    public static boolean onProjectileHit(Projectile pr, HitResult hit) {
        return cancelled("projectile hit", c -> {
            c.set("projectile", pr).set("entity", pr).set("shooter", pr.getOwner()).set("world", Mc.lvl(pr))
                    .set("location", new Loc(Mc.lvl(pr), hit.getLocation().x, hit.getLocation().y, hit.getLocation().z, 0, 0));
            if (pr instanceof net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg) c.set("egg", pr);
        });
    }
    public static void onMend(ServerPlayer p, int amount) { fire("item mend", c -> c.set("player", p).set("amount", (double) amount).set("repair-amount", (double) amount).set("world", Mc.lvl(p))); }
    public static boolean onOpenMenu(ServerPlayer p, MenuProvider mp) {
        return cancelled("inventory open", c -> c.set("player", p).set("title", mp == null ? "" : mp.getDisplayName().getString()).set("world", Mc.lvl(p)));
    }
    public static void onCraft(Player pl, ItemStack out) { if (pl instanceof ServerPlayer p) fire("craft", c -> c.set("player", p).set("item", out.copy()).set("world", Mc.lvl(p))); }
    public static void onSmelt(Player pl, ItemStack out) { if (pl instanceof ServerPlayer p) fire("smelt", c -> c.set("player", p).set("item", out.copy()).set("world", Mc.lvl(p))); }
    public static void onMenuResult(Player pl, String ev, ItemStack out) { if (pl instanceof ServerPlayer p) fire(ev, c -> c.set("player", p).set("item", out.copy()).set("world", Mc.lvl(p))); }
    public static void onMenuPrepare(AbstractContainerMenu menu, String ev) {
        if (!Bus.has(ev)) return;
        for (ServerPlayer p : Mc.online()) if (p.containerMenu == menu) {
            ItemStack res = menu.slots.isEmpty() ? ItemStack.EMPTY : menu.slots.get(Math.max(0, menu.slots.size() - 37 - 1)).getItem();   // result slot sits right before the 36 player slots (+1)
            fire(ev, c -> c.set("player", p).set("item", res.copy()).set("inventory", menu).set("world", Mc.lvl(p)));
            return;
        }
    }
    /** Preflight event for hopper transfers. The transfer is vetoed before vanilla mutates either inventory. */
    public static boolean onHopperTransfer(net.minecraft.world.level.block.entity.HopperBlockEntity hopper) {
        if (!Bus.has("hopper transfer") || hopper == null || !(hopper.getLevel() instanceof ServerLevel world)) return false;
        BlockPos pos = hopper.getBlockPos();
        net.minecraft.world.Container source = null;
        net.minecraft.world.Container destination = hopper;
        // A hopper may pull from the container above or push into the container it faces.
        BlockPos above = pos.above();
        Object aboveEntity = world.getBlockEntity(above);
        if (aboveEntity instanceof net.minecraft.world.Container c) source = c;
        ItemStack candidate = ItemStack.EMPTY;
        net.minecraft.world.Container inspect = source != null ? source : hopper;
        for (int i = 0; i < inspect.getContainerSize(); i++) {
            ItemStack stack = inspect.getItem(i);
            if (stack != null && !stack.isEmpty()) { candidate = stack.copy(); break; }
        }
        final ItemStack item = candidate;
        final net.minecraft.world.Container src = source;
        return cancelled("hopper transfer", c -> c.set("block", new Blk(world, pos)).set("hopper", hopper)
                .set("source", src).set("destination", destination).set("item", item)
                .set("world", world).set("transfer-direction", src == null ? "out" : "in"));
    }

    /** Vehicle-only damage veto. Generic entity damage remains handled by the living-entity event. */
    public static boolean onVehicleDamage(Entity entity, net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!(entity instanceof net.minecraft.world.entity.vehicle.minecart.AbstractMinecart)
                && !(entity instanceof net.minecraft.world.entity.vehicle.boat.Boat)) return false;
        return cancelled("vehicle damage", c -> c.set("entity", entity).set("vehicle", entity)
                .set("attacker", source.getEntity()).set("damage", (double) amount)
                .set("cause", source.getMsgId()).set("world", Mc.lvl(entity)));
    }
    public static void onVehicleDamageResult(Entity entity) {
        if (entity.isRemoved() && (entity instanceof net.minecraft.world.entity.vehicle.minecart.AbstractMinecart
                || entity instanceof net.minecraft.world.entity.vehicle.boat.Boat))
            fire("vehicle destroy", c -> c.set("entity", entity).set("vehicle", entity).set("world", Mc.lvl(entity)));
    }

    public static boolean onBlockPhysics(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState state) {
        return level instanceof ServerLevel world && cancelled("block physics", c -> c.set("block", new Blk(world, pos))
                .set("old-state", state).set("world", world));
    }
    public static boolean onRedstone(Level level, BlockPos pos) {
        return level instanceof ServerLevel world && cancelled("redstone", c -> c.set("block", new Blk(world, pos)).set("world", world));
    }
    public static boolean onPiston(Level lvl, BlockPos pos, boolean extending) {
        ServerLevel w = sl(lvl);
        return w != null && cancelled(extending ? "piston extend" : "piston retract", c -> c.set("block", new Blk(w, pos)).set("world", w));
    }
    /** As above with `moved blocks` (and `destroyed blocks`) from vanilla's PistonStructureResolver, evaluated before the move. */
    public static boolean onPiston(Level lvl, BlockPos pos, net.minecraft.core.Direction dir, boolean extending) {
        ServerLevel w = sl(lvl);
        String ev = extending ? "piston extend" : "piston retract";
        if (w == null || !Bus.has(ev)) return false;
        List<Object> destroyed = new ArrayList<>();
        List<Object> moved = McProducers.pistonMoved(lvl, pos, dir, extending, destroyed);
        return cancelled(ev, c -> { c.set("block", new Blk(w, pos)).set("world", w); if (moved != null) c.set("moved-blocks", moved).set("destroyed-blocks", destroyed); });
    }
    public static boolean blockEvent(String ev, Level lvl, BlockPos pos) {
        ServerLevel w = sl(lvl);
        return w != null && cancelled(ev, c -> {
            c.set("block", new Blk(w, pos)).set("world", w);
            if (ev.equals("fertilize")) c.set("fertilized-blocks", new ArrayList<Object>(List.of(new Blk(w, pos))));
        });
    }
    public static boolean onLeavesTick(BlockState st, ServerLevel w, BlockPos pos) {
        if (!Bus.has("leaves decay")) return false;
        boolean decaying = st.getValue(LeavesBlock.DISTANCE) == 7 && !st.getValue(LeavesBlock.PERSISTENT);
        return decaying && cancelled("leaves decay", c -> c.set("block", new Blk(w, pos)).set("world", w));
    }
    public static boolean onFluidFlow(LevelAccessor la, BlockPos pos) {
        return la instanceof ServerLevel w && cancelled("fluid flow", c -> c.set("block", new Blk(w, pos)).set("world", w));
    }
    public static boolean onExplosion(Object explosion) {
        if (!Bus.has("explosion")) return false;
        Object center = Mc.tryInvoke(explosion, "center"), lvl = Mc.tryInvoke(explosion, "level");
        if (!(center instanceof net.minecraft.world.phys.Vec3 v) || !(lvl instanceof ServerLevel w)) return false;
        return cancelled("explosion", c -> c.set("location", new Loc(w, v.x, v.y, v.z, 0, 0)).set("world", w));
    }
    /** Explosion hook with an editable `incendiary` flag (`make the event-explosion incendiary`); fire[0] carries the explosion's current value in and out. */
    public static boolean onExplosion(Object explosion, boolean[] fire) { return onExplosion(explosion, fire, null); }
    /** As above, plus `exploded blocks`: {@code blocks} is the block list vanilla computed; blocks a script removes from the event's list are removed from it. */
    public static boolean onExplosion(Object explosion, boolean[] fire, List<BlockPos> blocks) {
        Object src = Mc.tryInvoke(explosion, "getDirectSourceEntity");
        if (src instanceof net.minecraft.world.entity.Entity e && e.entityTags().contains(PumpkinFinalMinecraft.INCENDIARY_TAG)) fire[0] = true;
        if (!Bus.has("explosion")) return false;
        Object center = Mc.tryInvoke(explosion, "center"), lvl = Mc.tryInvoke(explosion, "level");
        if (!(center instanceof net.minecraft.world.phys.Vec3 v) || !(lvl instanceof ServerLevel w)) return false;
        Ctx r;
        List<Object> exploded = null;
        if (blocks != null) { exploded = new ArrayList<>(); for (BlockPos p : blocks) exploded.add(new Blk(w, p)); }
        final List<Object> exFinal = exploded;
        try {
            r = Bus.fire("explosion", c -> { c.set("location", new Loc(w, v.x, v.y, v.z, 0, 0)).set("world", w).set("entity", src).set("incendiary", fire[0]).set("explosion-radius", explosionRadius(explosion)).set("explosion-yield", explosionYield(explosion)); if (exFinal != null) c.set("exploded-blocks", exFinal); });
        } catch (RuntimeException ex) { Bus.error("[hooks] explosion: " + ex, ex); return false; }
        if (r.get("incendiary") instanceof Boolean b) fire[0] = b;
        if (blocks != null && !r.cancelled && r.get("exploded-blocks") instanceof Collection<?> kept) {
            Set<BlockPos> keep = new HashSet<>(); for (Object o : kept) if (o instanceof Blk b) keep.add(b.pos());
            blocks.removeIf(p -> !keep.contains(p));
        }
        return r.cancelled;
    }
    static Double explosionRadius(Object explosion) { return Mc.tryInvoke(explosion, "radius") instanceof Float f ? (Double) (double) f : null; }
    /** Fraction of destroyed blocks that drop: 1/radius when the explosion decays (TNT, creepers), 1 when it destroys fully, 0 when it keeps or only triggers blocks. */
    static Double explosionYield(Object explosion) {
        Object bi = Mc.tryInvoke(explosion, "getBlockInteraction"); Double r = explosionRadius(explosion);
        if (bi == null || r == null) return null;
        return switch (String.valueOf(bi)) { case "DESTROY_WITH_DECAY" -> r <= 0 ? 0.0 : 1.0 / r; case "DESTROY" -> 1.0; default -> 0.0; };
    }
    public static void onPing() { fire("server list ping", c -> c.set("protocol-version", (double) net.minecraft.SharedConstants.getCurrentVersion().protocolVersion()).set("server-icon", McProducers.serverIcon())); }
}
