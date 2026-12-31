package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.util.*;
import java.util.regex.*;

/**
 * Everything that touches Minecraft internals goes through here or through the mc/* syntax files.
 * If a Minecraft update renames something, the fix is almost always in this file.
 */
public final class Mc {
    private Mc() {}

    public static MinecraftServer server;
    /** Sentinel for the server console as a message/command target. */
    public static final Object CONSOLE = new Object() { @Override public String toString() { return "console"; } };

    // ---------------------------------------------------------------- value types
    public record Loc(ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        public Vec3 vec() { return new Vec3(x, y, z); }
        public BlockPos pos() { return BlockPos.containing(x, y, z); }
        public Loc add(double dx, double dy, double dz) { return new Loc(level, x + dx, y + dy, z + dz, yaw, pitch); }
        @Override public String toString() { return String.format(Locale.ROOT, "%.1f, %.1f, %.1f in %s", x, y, z, worldName(level)); }
    }

    public record Blk(ServerLevel level, BlockPos pos) {
        public BlockState state() { return level.getBlockState(pos); }
        @Override public String toString() { return state().getBlock().getName().getString(); }
    }

    // ---------------------------------------------------------------- worlds / locations
    /** Converts a timespan, or a number of seconds, to ticks. */
    public static long ticksOf(Object o, long def) {
        if (o instanceof Types.Timespan t) return t.ticks();
        if (o == null) return def;
        try { return (long) (Types.toNum(o) * 20); } catch (RuntimeException e) { return def; }
    }
    public static ServerLevel lvl(Entity e) { return e != null && e.level() instanceof ServerLevel s ? s : null; }
    public static Loc loc(Entity e) { return new Loc(lvl(e), e.getX(), e.getY(), e.getZ(), e.getYRot(), e.getXRot()); }

    /** "overworld" from "ResourceKey[minecraft:dimension / minecraft:overworld]" - avoids relying on accessor names. */
    public static String worldName(ServerLevel l) {
        if (l == null) return "unknown";
        Matcher m = Pattern.compile("/\\s*(?:[\\w.-]+:)?([^\\]\\s]+)\\]").matcher(String.valueOf(l.dimension()));
        return m.find() ? m.group(1) : "unknown";
    }

    public static ServerLevel world(String name) {
        if (server == null) return null;
        String n = name.toLowerCase(Locale.ROOT).trim().replace(' ', '_');
        if (n.startsWith("minecraft:")) n = n.substring(10);
        if (n.equals("world") || n.equals("overworld")) n = "overworld";
        if (n.equals("nether")) n = "the_nether";
        if (n.equals("end")) n = "the_end";
        for (ServerLevel l : server.getAllLevels()) if (worldName(l).equals(n)) return l;
        return null;
    }
    public static ServerLevel overworld() { return world("overworld"); }

    /** Current total ticks of the world's default clock. 26.3 moved world time to the clock API (getDayTime is gone). */
    public static long dayTime(ServerLevel l) {
        if (l == null) return 0L;
        Object t = tryInvoke(l, "getDefaultClockTime");
        if (!(t instanceof Number)) t = tryInvoke(l, "getOverworldClockTime");
        return t instanceof Number n ? n.longValue() : 0L;
    }

    /** Sets the world's default clock to the given total ticks. */
    public static void setDayTime(ServerLevel l, long ticks) {
        if (l == null) throw new SkriptException("No such world");
        if (server == null) throw new SkriptException("No server");
        var clock = l.dimensionType().defaultClock().orElseThrow(() -> new SkriptException("That world has no clock"));
        server.clockManager().setTotalTicks(clock, ticks);
    }

    // ---------------------------------------------------------------- players / messaging
    public static List<ServerPlayer> online() { return server == null ? List.of() : new ArrayList<>(server.getPlayerList().getPlayers()); }
    public static ServerPlayer player(String name) {
        if (server == null) return null;
        ServerPlayer p = server.getPlayerList().getPlayerByName(name);
        if (p != null) return p;
        for (ServerPlayer o : online()) if (o.getName().getString().equalsIgnoreCase(name)) return o;
        return null;
    }
    public static String name(Entity e) { return e.getName().getString(); }

    /** Skript rich text: legacy &-codes and <> tags (colour, decoration, hex, link, tooltip, insertion). */
    public static Component rich(String s) { return SkriptTextExtraParity.parseMini(s); }

    /** Legacy &-codes to a styled Component. */
    public static Component text(String s) {
        MutableComponent out = Component.empty();
        StringBuilder cur = new StringBuilder();
        Style st = Style.EMPTY;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            ChatFormatting f = (ch == '&' && i + 1 < s.length()) ? ChatFormatting.getByCode(Character.toLowerCase(s.charAt(i + 1))) : null;
            if (f == null) { cur.append(ch); continue; }
            if (cur.length() > 0) { out.append(Component.literal(cur.toString()).setStyle(st)); cur.setLength(0); }
            st = f == ChatFormatting.RESET ? Style.EMPTY : ((f.ordinal() <= ChatFormatting.WHITE.ordinal()) ? Style.EMPTY.applyFormat(f) : st.applyFormat(f));
            i++;
        }
        if (cur.length() > 0) out.append(Component.literal(cur.toString()).setStyle(st));
        return out;
    }

    public static void send(Object target, Component msg) {
        if (target instanceof ServerPlayer p) p.sendSystemMessage(msg);
        else if (target == CONSOLE && server != null) server.sendSystemMessage(msg);
    }

    public static void runCommand(Object who, String cmd) {
        if (server == null) return;
        if (cmd.startsWith("/")) cmd = cmd.substring(1);
        var src = who instanceof ServerPlayer p ? p.createCommandSourceStack() : server.createCommandSourceStack();
        server.getCommands().performPrefixedCommand(src, cmd);
    }

    /** Runs a server command without broadcasting its feedback text to chat. */
    public static void runSilentCommand(String cmd) {
        if (server == null) return;
        if (cmd.startsWith("/")) cmd = cmd.substring(1);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
    }

    // ---------------------------------------------------------------- argument helpers
    public static List<Object> all(Expr e, Ctx c) { return e == null ? List.of() : e.all(c); }

    public static <T> List<T> of(Expr e, Ctx c, Class<T> k) {
        List<T> out = new ArrayList<>();
        for (Object o : all(e, c)) {
            if (k.isInstance(o)) out.add(k.cast(o));
            else if (o instanceof String s && k == ServerPlayer.class) { ServerPlayer p = player(s); if (p != null) out.add(k.cast(p)); }
            else if (o instanceof McTypes.Off f && k == ServerPlayer.class && server != null) { ServerPlayer p = server.getPlayerList().getPlayer(f.id()); if (p != null) out.add(k.cast(p)); }
        }
        return out;
    }
    public static List<ServerPlayer> players(Expr e, Ctx c) { return of(e, c, ServerPlayer.class); }
    public static List<Entity> entities(Expr e, Ctx c) { return of(e, c, Entity.class); }
    public static ServerPlayer eventPlayer(Ctx c) { return c.get("player") instanceof ServerPlayer p ? p : null; }
    public static double num(Expr e, Ctx c, double def) { if (e == null) return def; Object v = e.one(c); return v == null ? def : Types.toNum(v); }
    public static String str(Expr e, Ctx c) { return e == null ? null : Types.str(e.one(c)); }

    /** Default recipients: the explicit expression, or the event player. */
    public static List<Object> targets(Expr e, Ctx c) {
        if (e != null) return e.all(c);
        Object p = c.get("player"); if (p == null) p = c.get("sender");
        return p == null ? List.of() : List.of(p);
    }

    public static Loc locOf(Object o) {
        if (o instanceof Loc l) return l;
        if (o instanceof dev.skfabric.engine.Types.Vector v) return new Loc(server == null ? null : server.overworld(), v.x(), v.y(), v.z(), 0, 0);
        if (o instanceof Blk b) return new Loc(b.level(), b.pos().getX() + .5, b.pos().getY(), b.pos().getZ() + .5, 0, 0);
        if (o instanceof Entity e) return loc(e);
        return null;
    }
    public static Loc needLoc(Expr e, Ctx c) {
        Loc l = locOf(e.one(c));
        if (l == null) throw new SkriptException("Expected a location");
        return l;
    }

    // ---------------------------------------------------------------- registries
    private static List<String> candidates(String name) {
        String n = name.toLowerCase(Locale.ROOT).trim().replace(' ', '_');
        List<String> out = new ArrayList<>(List.of(n));
        if (n.endsWith("ies")) out.add(n.substring(0, n.length() - 3) + "y");
        if (n.endsWith("es")) out.add(n.substring(0, n.length() - 2));
        if (n.endsWith("s")) out.add(n.substring(0, n.length() - 1));
        return out;
    }
    public static Identifier id(String s) { return Identifier.tryParse(s.contains(":") ? s : "minecraft:" + s); }

    /** Creates an entity ignoring difficulty/spawn checks, like vanilla /summon. */
    public static Entity createEntity(EntityType<?> type, ServerLevel level, EntitySpawnReason reason) {
        Entity e = type.create(level, new net.minecraft.world.entity.EntitySpawnRequest(reason, true));
        return e;
    }

    public static <T> T val(Registry<T> r, String name) {
        for (String cand : candidates(name)) { Identifier id = id(cand); if (id != null) { var o = r.getOptional(id); if (o.isPresent()) return o.get(); } }
        return null;
    }
    public static <T> Holder<T> holder(Registry<T> r, String name) {
        for (String cand : candidates(name)) {
            Identifier id = id(cand);
            if (id != null) { Optional<Holder.Reference<T>> h = r.get(id); if (h.isPresent()) return h.get(); }
        }
        return null;
    }

    // ---------------------------------------------------------------- items
    private static final Pattern ITEM = Pattern.compile("^(?:(\\d+)\\s*(?:x|of)?\\s+)?(.+)$", Pattern.CASE_INSENSITIVE);

    private static final Map<String, ItemStack> CUSTOM_ITEM_TEMPLATES = new HashMap<>();

    public static void registerCustomItem(String key, ItemStack base, String displayName) {
        String id = normalizeCustomId(key);
        if (id.isEmpty() || id.length() > 96) throw new SkriptException("Custom item id must contain 1-96 characters");
        if (base == null || base.isEmpty()) throw new SkriptException("Custom item base cannot be empty");
        ItemStack template = base.copy();
        template.set(DataComponents.CUSTOM_NAME, text(displayName));
        CustomData.update(DataComponents.CUSTOM_DATA, template, tag -> tag.putString("skfabric:custom_item", id));
        CUSTOM_ITEM_TEMPLATES.put(id, template);
    }
    public static void unregisterCustomItem(String key) { CUSTOM_ITEM_TEMPLATES.remove(normalizeCustomId(key)); }
    public static boolean hasCustomItem(String key) { return CUSTOM_ITEM_TEMPLATES.containsKey(normalizeCustomId(key)); }
    public static ItemStack customItem(String key) {
        ItemStack template = CUSTOM_ITEM_TEMPLATES.get(normalizeCustomId(key));
        return template == null ? ItemStack.EMPTY : template.copy();
    }
    public static String customItemId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : data.copyTag().getString("skfabric:custom_item").orElse(null);
    }
    private static String normalizeCustomId(String key) { return key == null ? "" : key.trim().toLowerCase(Locale.ROOT).replace(' ', '_'); }

    public static ItemStack parseItem(String t) {
        String custom = normalizeCustomId(t.trim().replaceFirst("(?i)^custom item\\s+", ""));
        if (t.trim().toLowerCase(Locale.ROOT).startsWith("custom item ")) {
            ItemStack registered = customItem(custom);
            if (!registered.isEmpty()) return registered;
        }
        Matcher m = ITEM.matcher(t.trim());
        if (!m.matches()) return null;
        int n = m.group(1) == null ? 1 : Integer.parseInt(m.group(1));
        String name = m.group(2).trim().replaceFirst("(?i)^(an?|the|any)\\s+", "");
        List<String> aliasTargets = Aliases.resolveItem(name);
        if (!aliasTargets.isEmpty()) {
            for (String target : aliasTargets) {
                Item it = val(BuiltInRegistries.ITEM, target);
                if (it == null || (it == Items.AIR && !target.equalsIgnoreCase("air"))) continue;
                ItemStack st = new ItemStack(it, n);
                ALIAS_STACKS.put(st, name.toLowerCase(Locale.ROOT));
                return st;
            }
            return null;
        }
        Item it = val(BuiltInRegistries.ITEM, name);
        // Skript accepts `<block> block` as an item alias (stone block, dirt block ...), so retry without the suffix.
        if (it == null && name.toLowerCase(Locale.ROOT).endsWith(" block")) it = val(BuiltInRegistries.ITEM, name.substring(0, name.length() - 6).trim());
        if (it == null || (it == Items.AIR && !name.equalsIgnoreCase("air"))) return null;
        return new ItemStack(it, n);
    }

    private static final Map<ItemStack, String> ALIAS_STACKS = Collections.synchronizedMap(new IdentityHashMap<>());
    private static final Map<BlockState, String> ALIAS_BLOCKSTATES = Collections.synchronizedMap(new IdentityHashMap<>());
    public static void noteBlockAlias(BlockState state, String alias) { if (state != null && alias != null) ALIAS_BLOCKSTATES.put(state, alias.toLowerCase(Locale.ROOT)); }

    public static Item itemOf(Object o) {
        if (o instanceof ItemStack s) return s.getItem();
        if (o instanceof Item i) return i;
        if (o instanceof Blk b) return b.state().getBlock().asItem();
        if (o instanceof BlockState st) return st.getBlock().asItem();
        if (o instanceof net.minecraft.world.entity.item.ItemEntity ie) return ie.getItem().getItem();
        return null;
    }
    public static ItemStack stackOf(Object o) {
        if (o instanceof ItemStack s) return s.copy();
        if (o instanceof Item i) return new ItemStack(i);
        if (o instanceof Blk b) return new ItemStack(b.state().getBlock().asItem());
        if (o instanceof BlockState st) return new ItemStack(st.getBlock().asItem());
        return ItemStack.EMPTY;
    }
    /**
     * The real stack for effects that modify an item in place. {@link #stackOf} returns a COPY (right for reading and giving),
     * so an effect that edited that copy changed nothing. Item types and blocks have no stack to edit, so those fail loudly.
     */
    public static ItemStack liveStack(Object o, String what) {
        if (o instanceof ItemStack s && !s.isEmpty()) return s;
        throw new SkriptException(what + " needs an actual item (for example the player's tool or an item held in a variable), not just an item type");
    }
    /** Most recent entity created by the `spawn` effect (for `last spawned <entity>`). */
    public static volatile Entity lastSpawned;

    /** Does the subject (item, block, item entity) match any of the item-type specs? */
    public static boolean itemMatches(Object subject, List<Object> specs) {
        Item it = itemOf(subject);
        if (it == null) return false;
        for (Object sp : specs) {
            String alias = ALIAS_STACKS.get(sp);
            if (alias != null) {
                for (String target : Aliases.resolveItem(alias)) {
                    Item t = val(BuiltInRegistries.ITEM, target);
                    if (t == it) return true;
                }
                continue;
            }
            if (sp instanceof BlockState bs) {
                String ba = ALIAS_BLOCKSTATES.get(bs);
                if (ba != null) {
                    for (String target : Aliases.resolveBlock(ba)) {
                        net.minecraft.world.level.block.Block b = val(BuiltInRegistries.BLOCK, target);
                        if (b != null && b.asItem() == it) return true;
                    }
                    continue;
                }
            }
            if (itemOf(sp) == it) return true;
        }
        return false;
    }
    public static boolean entityMatches(Object subject, List<Object> specs) {
        if (!(subject instanceof Entity e)) return false;
        for (Object sp : specs) if (sp instanceof net.minecraft.world.entity.EntityType<?> t && e.getType() == t) return true;
        return false;
    }

    // ---------------------------------------------------------------- reflection escape hatch
    /** Calls the first public method with this name and matching arity/arg types. Used for APIs that moved between 26.x snapshots. */
    public static Object invoke(Object target, String name, Object... args) {
        if (target == null) throw new SkriptException("Cannot call Minecraft API '" + name + "' on nothing");
        for (Method m : target.getClass().getMethods()) {
            if (!m.getName().equals(name) || m.getParameterCount() != args.length) continue;
            Class<?>[] pt = m.getParameterTypes();
            Object[] conv = new Object[args.length];
            boolean ok = true;
            for (int i = 0; i < args.length && ok; i++) {
                Object a = args[i];
                Class<?> p = pt[i];
                if (a instanceof Number n && (p == float.class || p == Float.class)) conv[i] = n.floatValue();
                else if (a instanceof Number n && (p == int.class || p == Integer.class)) conv[i] = n.intValue();
                else if (a instanceof Number n && (p == long.class || p == Long.class)) conv[i] = n.longValue();
                else if (a instanceof Number n && (p == double.class || p == Double.class)) conv[i] = n.doubleValue();
                else if (a instanceof Boolean && (p == boolean.class || p == Boolean.class)) conv[i] = a;
                else if (a == null ? !p.isPrimitive() : p.isInstance(a)) conv[i] = a;
                else ok = false;
            }
            if (!ok) continue;
            try { return m.invoke(target, conv); }
            catch (ReflectiveOperationException e) { throw new SkriptException(name + " failed: " + e.getCause()); }
        }
        throw new SkriptException("Minecraft API '" + name + "' wasn't found on " + target.getClass().getSimpleName() + " - this Minecraft version moved it; fix in Mc.java/McEffects.java");
    }
    public static Object tryInvoke(Object target, String name, Object... args) {
        try { return invoke(target, name, args); } catch (SkriptException e) { return null; }
    }

    private static final Map<UUID, Set<String>> SCRIPT_PERMISSIONS = new HashMap<>();

    /** Script-managed permission grants. Exact nodes and hierarchical wildcards are supported. */
    public static void grantPermission(ServerPlayer p, String node) {
        String n = normalizePermission(node);
        if (!n.isEmpty()) SCRIPT_PERMISSIONS.computeIfAbsent(p.getUUID(), k -> new HashSet<>()).add(n);
    }
    public static void revokePermission(ServerPlayer p, String node) {
        String n = normalizePermission(node);
        Set<String> grants = SCRIPT_PERMISSIONS.get(p.getUUID());
        if (grants != null) { grants.remove(n); if (grants.isEmpty()) SCRIPT_PERMISSIONS.remove(p.getUUID()); }
    }
    public static void clearScriptPermissions(ServerPlayer p) { SCRIPT_PERMISSIONS.remove(p.getUUID()); }
    private static String normalizePermission(String node) { return node == null ? "" : node.trim().toLowerCase(Locale.ROOT); }
    private static boolean hasScriptPermission(ServerPlayer p, String node) {
        Set<String> grants = SCRIPT_PERMISSIONS.get(p.getUUID());
        if (grants == null) return false;
        String n = normalizePermission(node);
        if (grants.contains("*") || grants.contains(n)) return true;
        int dot = n.length();
        while ((dot = n.lastIndexOf('.', dot - 1)) >= 0) if (grants.contains(n.substring(0, dot) + ".*")) return true;
        return false;
    }

    public static boolean hasPerm(ServerPlayer p, String node) {
        if (hasScriptPermission(p, node)) return true;
        try {   // fabric-permissions-api / LuckPerms if present
            Class<?> k = Class.forName("me.lucko.fabric.api.permissions.v0.Permissions");
            Method m = k.getMethod("check", net.minecraft.commands.CommandSource.class, String.class, int.class);
            return (boolean) m.invoke(null, p, node, 2);
        } catch (ReflectiveOperationException | LinkageError ignored) { /* fall through to op check */ }
        return isOp(p);
    }
    public static boolean isOp(ServerPlayer p) {
        if (p == null) return false;
        try {
            net.minecraft.server.permissions.PermissionSet perms = p.permissions();
            if (perms != null && perms.hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) return true;
        } catch (Throwable ignored) { /* fall through */ }
        try {
            Object src = tryInvoke(p, "createCommandSourceStack");
            if (src != null) {
                Object ps = tryInvoke(src, "permissions");
                if (ps != null) {
                    Object r = tryInvoke(ps, "hasPermission", net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
                    if (r instanceof Boolean b) return b;
                }
            }
        } catch (Throwable ignored) { /* fall through */ }
        return false;
    }

    // ---- 26.3 compatibility helpers -------------------------------------------------
    /** Sets a private field by name (26.x is unobfuscated, so names are stable). */
    public static boolean setField(Object target, Class<?> owner, String name, Object value) {
        try { var f = owner.getDeclaredField(name); f.setAccessible(true); f.set(target, value); return true; }
        catch (ReflectiveOperationException | RuntimeException e) { return false; }
    }
    public static Object getField(Object target, Class<?> owner, String name) {
        try { var f = owner.getDeclaredField(name); f.setAccessible(true); return f.get(target); }
        catch (ReflectiveOperationException | RuntimeException e) { return null; }
    }
    /** Gives the stack to the player, dropping what does not fit. */
    public static void giveOrDrop(ServerPlayer p, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        if (!p.getInventory().add(stack) && !stack.isEmpty()) p.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
    }
    /** True when the stack could be added to the inventory in full. */
    public static boolean canFit(net.minecraft.world.entity.player.Inventory inv, ItemStack stack) {
        if (stack.isEmpty()) return false;
        int remaining = stack.getCount();
        for (int i = 0; i < inv.getContainerSize() && remaining > 0; i++) {
            ItemStack in = inv.getItem(i);
            if (in.isEmpty()) return true;
            if (ItemStack.isSameItemSameComponents(in, stack)) remaining -= Math.max(0, in.getMaxStackSize() - in.getCount());
        }
        return remaining <= 0;
    }

    // ---- item components (tooltip display / damage resistance) ----------------------
    /** Hides or shows an item's tooltip. "additional" hides every data component line instead of the whole tooltip. */
    public static void setTooltipHidden(ItemStack st, boolean hide, boolean additional) {
        var cur = st.getOrDefault(DataComponents.TOOLTIP_DISPLAY, net.minecraft.world.item.component.TooltipDisplay.DEFAULT);
        if (!additional) {
            st.set(DataComponents.TOOLTIP_DISPLAY, new net.minecraft.world.item.component.TooltipDisplay(hide, cur.hiddenComponents()));
            return;
        }
        var next = cur;
        for (var type : st.getComponents().keySet()) next = next.withHidden(type, hide);
        st.set(DataComponents.TOOLTIP_DISPLAY, next);
    }
    public static boolean tooltipHidden(ItemStack st, boolean additional) {
        var cur = st.get(DataComponents.TOOLTIP_DISPLAY);
        if (cur == null) return false;
        if (!additional) return cur.hideTooltip();
        if (cur.hiddenComponents().isEmpty()) return false;
        for (var type : st.getComponents().keySet()) if (!cur.shows(type)) return true;
        return false;
    }
    public static void setFireResistant(ItemStack st, boolean on) {
        if (!on) { st.remove(DataComponents.DAMAGE_RESISTANT); return; }
        if (server == null) throw new SkriptException("Fire resistance needs a running server (damage type registry)");
        var types = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                .getOrThrow(net.minecraft.tags.DamageTypeTags.IS_FIRE);
        st.set(DataComponents.DAMAGE_RESISTANT, new net.minecraft.world.item.component.DamageResistant(types));
    }
    public static boolean isFireResistant(ItemStack st) { return st.has(DataComponents.DAMAGE_RESISTANT); }
}
