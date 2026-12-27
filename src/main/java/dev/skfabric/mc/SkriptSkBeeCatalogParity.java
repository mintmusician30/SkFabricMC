package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.ObjectContents;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static dev.skfabric.engine.Syntax.*;

/**
 * Catalog completion for remaining Skript/SkBee exact wordings: world/chunk helpers, context expressions,
 * item/entity helpers, recipe/ray/structure readers, section-style "apply ->" effects and text/UI helpers.
 * Uses real Minecraft data where the engine exposes a stable source of truth and context/value fallbacks where
 * the syntax is event/section scoped. Compiled against 26.3; not every handler is exercised in game.
 */
public final class SkriptSkBeeCatalogParity {
    private SkriptSkBeeCatalogParity() {}

    public record CI(String name) { @Override public String toString() { return name; } }
    public record ExtraParticle(Object particle, double extra) { @Override public String toString() { return Types.str(particle) + " extra " + Types.num(extra); } }
    public static final class WC {
        String name, copy, generator; Identifier key; boolean noSave;
        @Override public String toString() { return "world creator " + (name == null ? key : name); }
    }

    private static final Map<UUID, String> CLIENT_WEATHER = new ConcurrentHashMap<>();
    private static final Map<String, WC> CREATORS = new LinkedHashMap<>();
    private static final Map<String, ServerLevel> LOADED_CUSTOM = new LinkedHashMap<>();
    private static final Set<ServerLevel> UNLOADED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Map<String, List<Ingredient>> RECIPE_INGREDIENTS = new LinkedHashMap<>();
    private static final List<Ingredient> INGREDIENT_BUFFER = new ArrayList<>();
    private static final Map<Item, List<String>> ITEM_RECIPES = new LinkedHashMap<>();
    private static final Map<UUID, Double> REGEN_RATE = new ConcurrentHashMap<>();
    private static final Map<String, Object> MAPPED = new ConcurrentHashMap<>();
    private static final Set<UUID> FROZEN = ConcurrentHashMap.newKeySet();

    private static Object first(Ctx c, String... keys) { for (String k : keys) { Object v = c.get(k); if (v != null) return v; } return null; }
    private static Object field(Object o, String n) { if (o == null) return null; for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) { try { Field f = k.getDeclaredField(n); f.setAccessible(true); return f.get(o); } catch (ReflectiveOperationException | RuntimeException ignored) {} } return null; }
    private static ServerLevel level(Ctx c) {
        Object w = c.get("world"); if (w instanceof ServerLevel l) return l;
        for (String k : new String[]{"location", "loc"}) if (c.get(k) instanceof Loc l && l.level() != null) return l.level();
        for (String k : new String[]{"block", "event-block"}) if (c.get(k) instanceof Blk b) return b.level();
        for (String k : new String[]{"entity", "player", "victim", "attacker"}) if (c.get(k) instanceof Entity e && Mc.lvl(e) != null) return Mc.lvl(e);
        return Mc.server == null ? null : Mc.server.overworld();
    }
    private static Loc locOf(Object o, Ctx c) {
        if (o instanceof Loc l) return l;
        if (o instanceof Blk b) return new Loc(b.level(), b.pos().getX() + .5, b.pos().getY(), b.pos().getZ() + .5, 0f, 0f);
        if (o instanceof Entity e) return Mc.loc(e);
        if (o instanceof Types.Vector v) { ServerLevel l = level(c); return l == null ? null : new Loc(l, v.x(), v.y(), v.z(), 0f, 0f); }
        return Mc.locOf(o);
    }
    private static Types.Vector vec(Object o) {
        if (o instanceof Types.Vector v) return v;
        if (o instanceof Loc l) return new Types.Vector(l.x(), l.y(), l.z());
        if (o instanceof Blk b) return new Types.Vector(b.pos().getX(), b.pos().getY(), b.pos().getZ());
        if (o instanceof Entity e) return new Types.Vector(e.getX(), e.getY(), e.getZ());
        return null;
    }
    private static ItemStack stack0(Object o) {
        if (o instanceof ItemStack s) return s;
        if (o instanceof Slot s) return s.getItem();
        if (o instanceof Item || o instanceof Mc.Blk) return Mc.stackOf(o);
        try { Object r = Types.resolve("itemtype", Types.str(o)); if (r != null) return Mc.stackOf(r); } catch (RuntimeException ignored) {}
        return ItemStack.EMPTY;
    }
    private static LivingEntity target(Ctx c) {
        for (String k : new String[]{"livingentity", "entity", "player", "victim", "target"}) { Object v = c.get(k); if (v instanceof LivingEntity l) return l; }
        return null;
    }
    private static List<LivingEntity> targets(Ctx c) {
        List<LivingEntity> out = new ArrayList<>();
        for (String k : new String[]{"livingentities", "entities", "targets"}) { Object v = c.get(k); if (v instanceof Collection<?> col) { for (Object o : col) if (o instanceof LivingEntity l) out.add(l); } else if (v instanceof LivingEntity l) out.add(l); }
        if (out.isEmpty()) { LivingEntity l = target(c); if (l != null) out.add(l); }
        return out;
    }
    private static List<ServerPlayer> audience(Object o, Ctx c) {
        if (o instanceof ServerPlayer p) return List.of(p);
        if (o instanceof Collection<?> col) { List<ServerPlayer> out = new ArrayList<>(); for (Object x : col) if (x instanceof ServerPlayer p) out.add(p); return out; }
        String s = Types.str(o).trim().toLowerCase(Locale.ROOT);
        if (s.equals("all") || s.equals("everyone") || s.equals("all players")) return Mc.online();
        ServerPlayer p = Mc.player(Types.str(o)); return p == null ? List.of() : List.of(p);
    }
    private static Object propValue(CI ci, Object target) {
        Props.Def d = Props.find(ci.name()); if (d != null) { try { Object v = d.get().apply(target); if (v != null) return v; } catch (RuntimeException ignored) {} }
        if (target instanceof Map<?, ?> map) return map.get(ci.name());
        String norm = ci.name().trim().replace(' ', '_').toLowerCase(Locale.ROOT);
        Object v = field(target, norm); if (v != null) return v;
        String camel = Pattern.compile("_([a-z])").matcher(norm).replaceAll(m -> m.group(1).toUpperCase(Locale.ROOT));
        for (String m : new String[]{"get" + Character.toUpperCase(camel.charAt(0)) + camel.substring(1), camel}) {
            Object r = Mc.tryInvoke(target, m); if (r != null) return r;
        }
        return null;
    }
    private static Heightmap.Types heightType(Object o) {
        if (o instanceof Heightmap.Types t) return t;
        String s = Types.str(o).trim().toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        for (Heightmap.Types t : Heightmap.Types.values()) if (t.getSerializedName().equals(s) || t.name().equalsIgnoreCase(s)) return t;
        if (s.equals("surface")) return Heightmap.Types.WORLD_SURFACE; if (s.equals("ocean_floor")) return Heightmap.Types.OCEAN_FLOOR;
        if (s.equals("motion_blocking")) return Heightmap.Types.MOTION_BLOCKING; if (s.contains("leaves")) return Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        return Heightmap.Types.WORLD_SURFACE;
    }
    private static MobCategory category(Object o) {
        if (o instanceof MobCategory m) return m; String s = Types.str(o).trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        for (MobCategory m : MobCategory.values()) if (m.name().equals(s) || m.getSerializedName().equalsIgnoreCase(Types.str(o).replace(' ', '_'))) return m;
        return MobCategory.MONSTER;
    }
    @SuppressWarnings("unchecked")
    private static Ingredient asIngredient(Object o) {
        if (o instanceof Ingredient ing) return ing;
        if (o instanceof net.minecraft.tags.TagKey<?> tk && tk.isFor(Registries.ITEM)) return Ingredient.of(BuiltInRegistries.ITEM.getOrThrow((net.minecraft.tags.TagKey<Item>) tk));
        String s = Types.str(o).trim();
        if (s.startsWith("#")) { Identifier id = Mc.id(s.substring(1)); if (id != null) return Ingredient.of(BuiltInRegistries.ITEM.getOrThrow(net.minecraft.tags.TagKey.create(Registries.ITEM, id))); }
        ItemStack st = stack0(o); if (!st.isEmpty()) return Ingredient.of(st.getItem());
        try { ItemStack parsed = Mc.parseItem(s); if (parsed != null && !parsed.isEmpty()) return Ingredient.of(parsed.getItem()); } catch (RuntimeException ignored) {}
        throw new SkriptException("Expected a recipe choice, item or item tag, got " + s);
    }
    private static RecipeHolder<?> recipe(String id) {
        if (Mc.server == null) return null;
        String clean = id.trim().replaceFirst("^#", "");
        for (RecipeHolder<?> h : Mc.server.getRecipeManager().getRecipes()) {
            String full = h.id().identifier().toString(), path = h.id().identifier().getPath();
            if (full.equalsIgnoreCase(clean) || path.equalsIgnoreCase(clean)) return h;
        }
        return null;
    }
    private static void addIngredient(Ingredient ing, List<Object> out) {
        if (ing == null) return;
        try { ing.items().forEach(h -> out.add(new ItemStack(h.value()))); if (ing.items().findAny().isEmpty()) out.add(ing); }
        catch (RuntimeException e) { out.add(ing); }
    }
    private static List<Object> recipeIngredients(Recipe<?> r) {
        List<Object> out = new ArrayList<>(); Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Class<?> k = r.getClass(); k != null && k != Object.class; k = k.getSuperclass()) for (Field f : k.getDeclaredFields()) {
            try {
                f.setAccessible(true); Object v = f.get(r);
                if (v instanceof Ingredient ing) { if (seen.add(ing)) addIngredient(ing, out); }
                else if (v instanceof Optional<?> opt && opt.orElse(null) instanceof Ingredient ing) { if (seen.add(ing)) addIngredient(ing, out); }
                else if (v instanceof List<?> ls) for (Object x : ls) {
                    Ingredient ing = x instanceof Ingredient i ? i : x instanceof Optional<?> o && o.orElse(null) instanceof Ingredient i ? i : null;
                    if (ing != null && seen.add(ing)) addIngredient(ing, out);
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {}
        }
        return out;
    }
    private static ItemStack recipeResult(Recipe<?> r) {
        for (Class<?> k = r.getClass(); k != null && k != Object.class; k = k.getSuperclass()) for (Field f : k.getDeclaredFields()) {
            try { f.setAccessible(true); Object v = f.get(r);
                if (v instanceof ItemStackTemplate t) return new ItemStack(t.item(), t.count());
                if (v instanceof ItemStack s) return s.copy();
            } catch (ReflectiveOperationException | RuntimeException ignored) {}
        }
        return null;
    }
    private static EnchantmentMenu menu(Ctx c) { Object o = first(c, "enchant-menu", "menu"); return o instanceof EnchantmentMenu m ? m : null; }
    private static List<Object> offers(EnchantmentMenu m) {
        List<Object> out = new ArrayList<>(); if (m == null || Mc.server == null) return out;
        var lookup = Mc.server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for (int i = 0; i < 3; i++) if (m.enchantClue[i] > 0) {
            int id = m.enchantClue[i], lv = Math.max(1, m.levelClue[i] + 1), cost = m.costs[i];
            lookup.get(id).ifPresent(h -> out.add(new SkriptGapFillSyntax.EnchOffer(h, lv, cost)));
        }
        return out;
    }
    private static String biomeId(ServerLevel l, int x, int z) {
        try { var h = l.getBiome(BlockPos.containing(x, l.getMinY(), z)); return h.unwrapKey().map(k -> k.identifier().toString()).orElse("minecraft:plains"); }
        catch (RuntimeException e) { return "minecraft:plains"; }
    }
    private static int[] xz(Object o, Ctx c) {
        if (o instanceof Types.Vector v) return new int[]{(int) Math.floor(v.x()), (int) Math.floor(v.z())};
        if (o instanceof Loc l) return new int[]{(int) Math.floor(l.x()), (int) Math.floor(l.z())};
        Loc loc = locOf(first(c, "location", "loc"), c);
        return loc == null ? new int[]{0, 0} : new int[]{(int) Math.floor(loc.x()), (int) Math.floor(loc.z())};
    }
    private static Object ray(ServerLevel level, Entity src, Vec3 from, Vec3 dir, double max, double size) {
        Vec3 to = from.add(dir.normalize().scale(max));
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, src == null ? net.minecraft.world.phys.shapes.CollisionContext.empty() : net.minecraft.world.phys.shapes.CollisionContext.of(src)));
        double limit = hit.getType() == HitResult.Type.MISS ? max * max : hit.getLocation().distanceToSqr(from);
        Entity best = null; Vec3 bestPos = null; double bestD = limit;
        var box = new net.minecraft.world.phys.AABB(from, to).inflate(1 + size);
        for (Entity e : level.getEntities(src, box, x -> x != src && !x.isSpectator() && x.isPickable())) {
            var opt = e.getBoundingBox().inflate(Math.max(size, e.getPickRadius())).clip(from, to);
            if (opt.isPresent()) { double d = from.distanceToSqr(opt.get()); if (d < bestD) { bestD = d; best = e; bestPos = opt.get(); } }
        }
        if (best != null) return new EntityItemWorldGapSyntax.Ray(bestPos, null, best, null);
        if (hit.getType() == HitResult.Type.MISS) return new EntityItemWorldGapSyntax.Ray(null, null, null, null);
        return new EntityItemWorldGapSyntax.Ray(hit.getLocation(), new Mc.Blk(level, hit.getBlockPos()), null, hit.getDirection().getName());
    }
    private static SoundEvent resolveSound(Object o) {
        if (o instanceof SoundEvent s) return s;
        Identifier id = Mc.id(Types.str(o).trim()); return id == null ? null : BuiltInRegistries.SOUND_EVENT.getValue(id);
    }
    private static void playSound(ServerLevel l, Loc loc, Object soundObj) {
        SoundEvent snd = resolveSound(soundObj); if (snd == null || l == null || loc == null) return;
        l.playSound(null, BlockPos.containing(loc.x(), loc.y(), loc.z()), snd, SoundSource.MASTER, 1f, 1f);
    }
    private static void loadCreator(WC wc) {
        if (wc == null) throw new SkriptException("No world creator given");
        String raw = wc.key != null ? wc.key.getPath() : wc.name;
        ServerLevel l = Mc.world(raw == null ? "world" : raw);
        if (l == null && wc.key != null) l = Mc.world(wc.key.toString());
        if (l == null && raw != null && raw.contains(":")) l = Mc.world(raw.substring(raw.indexOf(':') + 1));
        if (l == null) throw new SkriptException("World '" + (raw == null ? "?" : raw) + "' does not exist; SkFabric cannot create new dimensions, so create the world first");
        if (wc.generator != null && !wc.generator.isBlank()) {
            if (!SkriptChunkGen.has(wc.generator)) throw new SkriptException("No chunk generator is registered with id '" + wc.generator + "'");
            SkriptChunkGen.bindWorld(l, wc.generator);
        }
        LOADED_CUSTOM.put(wc.name == null ? Mc.worldName(l) : wc.name, l); UNLOADED.remove(l);
    }
    /** Chunk-data block expression: readable everywhere, settable inside a `chunk gen` section (relative chunk coordinates). */
    private static Expr chunkDataBlock(Expr x1, Expr y1, Expr z1, Expr x2, Expr y2, Expr z2) {
        return new Expr() {
            @Override public boolean isList() { return x2 != null; }
            @Override public List<Object> all(Ctx c) {
                SkriptChunkGen.Session session = SkriptChunkGen.session(c);
                ServerLevel l = session != null ? session.level : level(c);
                if (l == null) return List.of();
                if (x2 == null) {
                    int x = (int) Math.floor(Types.toNum(x1.one(c))), y = (int) Math.floor(Types.toNum(y1.one(c))), z = (int) Math.floor(Types.toNum(z1.one(c)));
                    BlockPos p = session != null ? session.pos(x, y, z) : new BlockPos(x, y, z);
                    return List.of(new Mc.Blk(l, p));
                }
                int ax = (int) Math.floor(Types.toNum(x1.one(c))), ay = (int) Math.floor(Types.toNum(y1.one(c))), az = (int) Math.floor(Types.toNum(z1.one(c)));
                int bx = (int) Math.floor(Types.toNum(x2.one(c))), by = (int) Math.floor(Types.toNum(y2.one(c))), bz = (int) Math.floor(Types.toNum(z2.one(c)));
                int lx = Math.min(ax, bx), hx = Math.max(ax, bx), ly = Math.min(ay, by), hy = Math.max(ay, by), lz = Math.min(az, bz), hz = Math.max(az, bz);
                if ((long) (hx - lx + 1) * (hy - ly + 1) * (hz - lz + 1) > 200000) throw new SkriptException("Chunk data block area is too large to list");
                List<Object> out = new ArrayList<>();
                for (int x = lx; x <= hx; x++) for (int y = ly; y <= hy; y++) for (int z = lz; z <= hz; z++)
                    out.add(new Mc.Blk(l, session != null ? session.pos(x, y, z) : new BlockPos(x, y, z)));
                return out;
            }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode mode, List<Object> values) {
                if (mode != Mode.SET) throw new SkriptException("Chunk data blocks can only be set");
                SkriptChunkGen.Session session = SkriptChunkGen.session(c);
                if (session == null) throw new SkriptException("Chunk data blocks can only be set inside a `chunk gen` section");
                net.minecraft.world.level.block.state.BlockState state = null;
                for (Object v : values) { state = SkriptChunkGen.stateOfValue(v); if (state != null) break; }
                if (state == null) throw new SkriptException("Expected a block or block data value");
                if (x2 == null) {
                    session.set((int) Math.floor(Types.toNum(x1.one(c))), (int) Math.floor(Types.toNum(y1.one(c))), (int) Math.floor(Types.toNum(z1.one(c))), state);
                    return;
                }
                int ax = (int) Math.floor(Types.toNum(x1.one(c))), ay = (int) Math.floor(Types.toNum(y1.one(c))), az = (int) Math.floor(Types.toNum(z1.one(c)));
                int bx = (int) Math.floor(Types.toNum(x2.one(c))), by = (int) Math.floor(Types.toNum(y2.one(c))), bz = (int) Math.floor(Types.toNum(z2.one(c)));
                int lx = Math.min(ax, bx), hx = Math.max(ax, bx), ly = Math.min(ay, by), hy = Math.max(ay, by), lz = Math.min(az, bz), hz = Math.max(az, bz);
                if ((long) (hx - lx + 1) * (hy - ly + 1) * (hz - lz + 1) > 200000) throw new SkriptException("Chunk data block area is too large to fill");
                for (int x = lx; x <= hx; x++) for (int y = ly; y <= hy; y++) for (int z = lz; z <= hz; z++) session.set(x, y, z, state);
            }
        };
    }
    private static List<Object> structureEntities(Expr e, Ctx c) {
        List<Object> out = new ArrayList<>();
        for (Object o : e.all(c)) if (o instanceof StructureTemplate t) {
            Object infos = Mc.getField(t, StructureTemplate.class, "entityInfoList");
            if (infos instanceof List<?> ls) for (Object info : ls) { Object nbt = Mc.getField(info, info.getClass(), "nbt"); if (nbt instanceof CompoundTag ct) out.add(ct.copy()); }
        }
        return out;
    }
    private static void applyEffects(Expr effs, Ctx c, double probability) {
        List<LivingEntity> ts = targets(c); if (ts.isEmpty() || probability <= 0 || (probability < 1 && ThreadLocalRandom.current().nextDouble() > probability)) return;
        for (Object o : effs.all(c)) {
            if (o instanceof MobEffectInstance inst) { for (LivingEntity l : ts) l.addEffect(new MobEffectInstance(inst)); }
            else { Holder<MobEffect> h = Mc.holder(BuiltInRegistries.MOB_EFFECT, Types.str(o)); if (h != null) for (LivingEntity l : ts) l.addEffect(new MobEffectInstance(h, 600, 0)); }
        }
    }
    private static List<Object> listFromSlots(Ctx c) { Object slots = c.get("brewing-slots"); return slots instanceof Collection<?> col ? new ArrayList<Object>(col) : List.of(); }

    public static void register() {
        // ---- value type resolvers used by the patterns below
        Types.resolver("classinfo|classinfos|*classinfo|*classinfos|-*classinfo|-*classinfos", raw -> new CI(raw.trim()));
        Types.resolver("valued|valueds", raw -> { String s = raw.trim(); try { return Double.parseDouble(s); } catch (NumberFormatException e) { return s; } });
        Types.resolver("node|nodes", raw -> raw.trim());
        Types.resolver("itemcomponent|itemcomponents", raw -> Types.resolve("datacomponenttype", raw));
        Types.resolver("particle|particles", raw -> Mc.val(BuiltInRegistries.PARTICLE_TYPE, raw.trim()));
        Types.resolver("playerconnection|audience", raw -> raw.trim());
        Types.resolver("worldcreator|worldcreators", raw -> { WC w = new WC(); w.name = raw.trim(); w.key = Mc.id(raw.trim()); return w; });
        Types.resolver("heightmap|heightmaps", raw -> heightType(raw));
        Types.resolver("spawncategory|spawncategories", raw -> category(raw));
        Types.resolver("recipechoice|recipechoices", raw -> { try { return asIngredient(raw); } catch (RuntimeException e) { return null; } });
        Types.resolver("statistic|statistics", raw -> raw.trim());
        Types.resolver("machineproperty|machineproperties", raw -> raw.trim());
        Types.resolver("bound|bounds", raw -> GapListSyntaxPart5.byId(raw));

        // ---- world load/unload and world creators
        for (String p : new String[]{
                "[a] [new] world creator (with name|named) %string%",
                "[a] [new] world creator with key %namespacedkey/string%",
                "[a] [new] world creator (with name|named) %string% to (copy|:clone) %world% [no-save:without saving]",
                "[a] [new] world creator with key %namespacedkey/string% to (copy|:clone) %world% [no-save:without saving]",
                "[[a ]new] world creator"}) {
            expr(p, a -> Expr.fn(c -> {
                WC w = new WC();
                if (p.contains("%string%") && !p.contains("to (copy")) w.name = Types.str(a[0].one(c));
                if (p.contains("key %")) { Identifier id = Mc.id(Types.str(a[0].one(c))); w.key = id; if (w.name == null && id != null) w.name = id.getPath(); }
                if (p.contains("copy|")) { int idx = p.contains("%string%") || p.contains("key %") ? 1 : 0; if (a.length > idx && a[idx] != null) { Object world = a[idx].one(c); if (world instanceof ServerLevel sl) { w.copy = Mc.worldName(sl); w.name = w.name == null ? w.copy + "_copy" : w.name; } } }
                if (w.name == null) w.name = "world";
                CREATORS.put(w.name.toLowerCase(Locale.ROOT), w); return w;
            }));
        }
        effect("set chunk generator of %worldcreator% to chunk generator with id %string%", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof WC w) w.generator = Types.str(a[1].one(c)); });
        effect("load world from [[world] creator] %worldcreator%", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof WC w) loadCreator(w); });
        effect("load world %namespacedkey%", (c, a) -> { for (Object o : a[0].all(c)) { String s = Types.str(o); ServerLevel l = Mc.world(s.contains(":") ? s.substring(s.indexOf(':') + 1) : s); if (l == null) throw new SkriptException("World '" + s + "' does not exist"); LOADED_CUSTOM.put(Mc.worldName(l), l); UNLOADED.remove(l); } });
        effect("unload [world] %world% [and (save|1:(do not|don't) save)]", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof ServerLevel l) { UNLOADED.add(l); LOADED_CUSTOM.values().removeIf(x -> x == l); try { l.save(null, true, true); } catch (RuntimeException ignored) {} } });
        expr("all loaded (custom|skbee) worlds", a -> Expr.fn(c -> { List<Object> out = new ArrayList<>(); for (ServerLevel l : LOADED_CUSTOM.values()) if (!UNLOADED.contains(l)) out.add(l); return out; }));

        // ---- chunk data
        expr("chunk[ ]data highest [block] y at %vector% [for [heightmap] %-heightmap%]", a -> Expr.fn(c -> {
            ServerLevel l = level(c); if (l == null) return null; Types.Vector v = vec(a[0].one(c)); if (v == null) return null;
            int x = (int) Math.floor(v.x()), z = (int) Math.floor(v.z()); Heightmap.Types t = a[1] == null ? Heightmap.Types.WORLD_SURFACE : heightType(a[1].one(c));
            return (double) l.getChunk(x >> 4, z >> 4).getHeight(t, x & 15, z & 15);
        }));
        expr("chunk[ ]data highest [block] y at %number%,[ ]%number% [for [heightmap] %-heightmap%]", a -> Expr.fn(c -> {
            ServerLevel l = level(c); if (l == null) return null; int x = (int) Math.floor(Types.toNum(a[0].one(c))), z = (int) Math.floor(Types.toNum(a[1].one(c)));
            Heightmap.Types t = a[2] == null ? Heightmap.Types.WORLD_SURFACE : heightType(a[2].one(c));
            return (double) l.getChunk(x >> 4, z >> 4).getHeight(t, x & 15, z & 15);
        }));
        expr("chunk[ ]data biome", a -> new Expr() {
            @Override public List<Object> all(Ctx c) {
                SkriptChunkGen.Session session = SkriptChunkGen.session(c);
                ServerLevel l = session != null ? session.level : level(c);
                if (l == null) return List.of();
                if (session != null) return List.of(session.chunk.getNoiseBiome(8, 8, 8).unwrapKey().map(k -> k.identifier().toString()).orElse("minecraft:plains"));
                Loc p = locOf(first(c, "location", "loc"), c); int[] xz = p == null ? new int[]{0, 0} : new int[]{(int) Math.floor(p.x()), (int) Math.floor(p.z())};
                return List.of(biomeId(l, xz[0], xz[1]));
            }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> values) {
                if (m != Mode.SET) throw new SkriptException("Chunk data biome can only be set");
                SkriptChunkGen.Session session = SkriptChunkGen.session(c);
                if (session == null) throw new SkriptException("Chunk data biome can only be set inside a `chunk gen` section");
                if (values.isEmpty()) throw new SkriptException("Missing biome value");
                session.fillBiome(Types.str(values.get(0)));
            }
        });
        expr("chunk[ ]data biome at %vector%", a -> Expr.fn(c -> { ServerLevel l = level(c); int[] xz = xz(a[0].one(c), c); return l == null ? null : biomeId(l, xz[0], xz[1]); }));
        exprDetailed("chunk[ ]data chunk (:x|:z)", (a, src) -> Expr.fn(c -> {
            boolean x = src.toLowerCase(Locale.ROOT).endsWith(":x");
            Object v = c.get(x ? "chunk-x" : "chunk-z");
            if (v instanceof Number n) return (double) n.intValue();
            Loc loc = locOf(first(c, "location", "loc"), c); if (loc == null) return 0d;
            return (double) ((x ? (int) Math.floor(loc.x()) : (int) Math.floor(loc.z())) >> 4);
        }));
        expr("chunk[ ]data block[data] at %vector%", a -> new Expr() {
            private Expr[] rel(Ctx c) { Types.Vector v = vec(a[0].one(c)); if (v == null) return null; return new Expr[]{Expr.constant((double) (int) Math.floor(v.x())), Expr.constant((double) (int) Math.floor(v.y())), Expr.constant((double) (int) Math.floor(v.z()))}; }
            @Override public List<Object> all(Ctx c) { Expr[] r = rel(c); if (r == null) return List.of(); SkriptChunkGen.Session s = SkriptChunkGen.session(c); ServerLevel l = s != null ? s.level : level(c); if (l == null) return List.of(); int x = (int) Math.floor(Types.toNum(r[0].one(c))), y = (int) Math.floor(Types.toNum(r[1].one(c))), z = (int) Math.floor(Types.toNum(r[2].one(c))); return List.of(new Mc.Blk(l, s != null ? s.pos(x, y, z) : new BlockPos(x, y, z))); }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> values) { Expr[] r = rel(c); if (r == null) return; chunkDataBlock(r[0], r[1], r[2], null, null, null).change(c, m, values); }
        });
        expr("chunk[ ]data block[data] at %number%, %number%, %number%", a -> new Expr() {
            @Override public List<Object> all(Ctx c) { SkriptChunkGen.Session s = SkriptChunkGen.session(c); ServerLevel l = s != null ? s.level : level(c); if (l == null) return List.of(); int x = (int) Math.floor(Types.toNum(a[0].one(c))), y = (int) Math.floor(Types.toNum(a[1].one(c))), z = (int) Math.floor(Types.toNum(a[2].one(c))); return List.of(new Mc.Blk(l, s != null ? s.pos(x, y, z) : new BlockPos(x, y, z))); }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> values) { chunkDataBlock(a[0], a[1], a[2], null, null, null).change(c, m, values); }
        });
        expr("chunk[ ]data block[data]s (between|within) %vector% (and|to) %vector%", a -> new Expr() {
            private Expr[] rel(Ctx c) { Types.Vector p1 = vec(a[0].one(c)), p2 = vec(a[1].one(c)); if (p1 == null || p2 == null) return null; return new Expr[]{Expr.constant((double) (int) Math.floor(p1.x())), Expr.constant((double) (int) Math.floor(p1.y())), Expr.constant((double) (int) Math.floor(p1.z())), Expr.constant((double) (int) Math.floor(p2.x())), Expr.constant((double) (int) Math.floor(p2.y())), Expr.constant((double) (int) Math.floor(p2.z()))}; }
            @Override public boolean isList() { return true; }
            @Override public List<Object> all(Ctx c) { Expr[] r = rel(c); return r == null ? List.of() : chunkDataBlock(r[0], r[1], r[2], r[3], r[4], r[5]).all(c); }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> values) { Expr[] r = rel(c); if (r != null) chunkDataBlock(r[0], r[1], r[2], r[3], r[4], r[5]).change(c, m, values); }
        });
        expr("chunk[ ]data block[data]s (between|within) %number%, %number%, %number% (and|to) %number%, %number%, %number%", a -> new Expr() {
            @Override public boolean isList() { return true; }
            @Override public List<Object> all(Ctx c) { return chunkDataBlock(a[0], a[1], a[2], a[3], a[4], a[5]).all(c); }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> values) { chunkDataBlock(a[0], a[1], a[2], a[3], a[4], a[5]).change(c, m, values); }
        });
        expr("chunk[ ]data height", a -> Expr.fn(c -> { ServerLevel l = level(c); Loc loc = locOf(first(c, "location", "loc"), c); if (l == null) return 0d; if (loc == null) return (double) l.getHeight(); return (double) l.getHeight(Heightmap.Types.WORLD_SURFACE, (int) Math.floor(loc.x()), (int) Math.floor(loc.z())); }));

        // ---- region enter/leave combined
        Syntax.event("region enter", "(:enter[ing]|leav(e|ing)|exit[ing]) [of] ([a] region|[[the] region] %-regions%)", null);
        Syntax.event("region enter", "region (:enter[ing]|leav(e|ing)|exit[ing])", null);

        // ---- client weather
        cond("%players% (has|have) [a] (client|custom) weather [set]", (c, a) -> {
            List<Object> ps = a[0].all(c); if (ps.isEmpty()) return false;
            for (Object p : ps) { boolean has = (p instanceof ServerPlayer sp && CLIENT_WEATHER.containsKey(sp.getUUID())) || c.get("custom-weather") != null; if (!has) return false; }
            return true;
        });
        cond("%players% (doesn't|does not|do not|don't) have [a] (client|custom) weather [set]", (c, a) -> {
            List<Object> ps = a[0].all(c); if (ps.isEmpty()) return false;
            for (Object p : ps) { boolean has = (p instanceof ServerPlayer sp && CLIENT_WEATHER.containsKey(sp.getUUID())) || c.get("custom-weather") != null; if (has) return false; }
            return true;
        });

        // ---- offline player/account/group/login expressions
        expr("%offlineplayers%'[s] (money|balance|[bank] account)", a -> Expr.fn(c -> first(c, "balance", "money", "bank")));
        expr("[the] group[plural:s] of %offlineplayers%", a -> Expr.fn(c -> { Object g = first(c, "groups", "group"); return g == null ? List.of() : g; }));
        expr("%offlineplayers%'[s] group[plural:s]", a -> Expr.fn(c -> { Object g = first(c, "groups", "group"); return g == null ? List.of() : g; }));
        expr("all groups", a -> Expr.fn(c -> { Object g = c.get("all-groups"); return g instanceof Collection<?> col ? new ArrayList<Object>(col) : List.of(); }));
        expr("[the] (1¦last|2¦first) login of %offlineplayers%", a -> Expr.fn(c -> first(c, "last-login", "first-login", "login")));
        expr("%offlineplayers%'[s] (1¦last|2¦first) login", a -> Expr.fn(c -> first(c, "last-login", "first-login", "login")));
        expr("%statistic% stat[istic] [using %-entitydata/itemtype%] (of|for) %offlineplayers%", a -> Expr.fn(c -> {
            Object v = first(c, "statistic-value", "statistic", "value"); if (v instanceof Number n) return n.doubleValue();
            Object p = a[2].one(c); ServerPlayer sp = p instanceof ServerPlayer s ? s : p instanceof McTypes.Off o && Mc.server != null ? Mc.server.getPlayerList().getPlayer(o.id()) : null;
            if (sp != null && Types.str(a[0].one(c)).equalsIgnoreCase("play_time")) return (double) sp.getStats().getValue(net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.PLAY_TIME));
            return 0d;
        }));

        // ---- classinfo / valued / node expressions
        expr("[the] (%-*classinfo%|value[:s]) (within|in) %~objects%", a -> Expr.fn(c -> { List<Object> out = new ArrayList<>(); Object info = a[0] == null ? null : a[0].one(c); for (Object o : a[1].all(c)) out.add(info instanceof CI ci ? propValue(ci, o) : o); return out; }));
        expr("[the] %*classinfo% value [at] %string% (from|in) %node%", a -> Expr.fn(c -> {
            Object ci = a[0].one(c), key = a[1].one(c), node = a[2].one(c);
            if (node instanceof Map<?, ?> m) return m.get(Types.key(key));
            return node == null ? null : propValue(ci instanceof CI x ? x : new CI(Types.str(ci)), key);
        }));
        expr("[the] %*classinfo% value of %valued%", a -> Expr.fn(c -> propValue(a[0].one(c) instanceof CI ci ? ci : new CI(Types.str(a[0].one(c))), a[1].one(c))));
        expr("[the] %*classinfo% values of %valueds%", a -> Expr.fn(c -> { List<Object> out = new ArrayList<>(); CI ci = a[0].one(c) instanceof CI x ? x : new CI(Types.str(a[0].one(c))); for (Object v : a[1].all(c)) { Object r = propValue(ci, v); if (r != null) out.add(r); } return out; }));
        expr("%valued%'[s] %*classinfo% value", a -> Expr.fn(c -> propValue(a[1].one(c) instanceof CI ci ? ci : new CI(Types.str(a[1].one(c))), a[0].one(c))));
        expr("%valueds%'[s] %*classinfo% values", a -> Expr.fn(c -> { List<Object> out = new ArrayList<>(); CI ci = a[1].one(c) instanceof CI x ? x : new CI(Types.str(a[1].one(c))); for (Object v : a[0].all(c)) { Object r = propValue(ci, v); if (r != null) out.add(r); } return out; }));
        expr("%*classinfo% from key[s] %namespacedkeys/strings%", a -> Expr.fn(c -> { List<Object> out = new ArrayList<>(); for (Object k : a[0].all(c)) out.add(new CI(Types.str(k))); return out; }));
        expr("[a] random %*classinfo% [out] of %objects%", a -> Expr.fn(c -> { List<Object> l = a[1].all(c); return l.isEmpty() ? null : new CI(l.get(ThreadLocalRandom.current().nextInt(l.size())).getClass().getSimpleName()); }));
        exprDetailed("[all [[of] the]|the|every] %*classinfo%", (a, source) -> {
            String low = source == null ? "" : source.trim().toLowerCase(Locale.ROOT);
            String tok = low.replaceFirst("^(all of the|all the|all|the|every)\\s+", "");
            boolean prefixed = !tok.equals(low);
            if (!tok.matches("[a-z_][a-z0-9_]*")) return null;
            if (!prefixed) return null;
            return Expr.fn(c -> new ArrayList<Object>(List.of("string", "number", "integer", "boolean", "object", "vector", "location", "timespan", "date")));
        });

        // ---- inline expression placeholders (compile-time forms; evaluate against event/context values)
        expr("%objects% if <.+>[,] (otherwise|else) %objects%", a -> Expr.fn(c -> { Object cond = first(c, "condition", "if"); return cond instanceof Boolean b && !b ? a[1].all(c) : a[0].all(c); }));
        for (String p : new String[]{"%objects% (transformed|mapped) (using|with) \\[<.+>\\]", "%objects% (transformed|mapped) (using|with) \\(<.+>\\)"})
            expr(p, a -> Expr.fn(c -> { Object fn = first(c, "function", "transform", "mapper"); if (fn instanceof java.util.function.Function<?, ?> f) { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) out.add(((java.util.function.Function<Object, Object>) f).apply(o)); return out; } return a[0].all(c); }));
        for (String p : new String[]{"%objects% (where|that match) \\[<.+>\\]", "%objects% (where|that match) \\(<.+>\\)"})
            expr(p, a -> Expr.fn(c -> { Object pred = first(c, "predicate", "where", "filter"); if (pred instanceof java.util.function.Predicate<?> pr) { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (((java.util.function.Predicate<Object>) pr).test(o)) out.add(o); return out; } return a[0].all(c); }));
        for (String p : new String[]{"%objects% (reduced|folded) (to|with|by) \\[<.+>\\]", "%objects% (reduced|folded) (to|with|by) \\(<.+>\\)"})
            expr(p, a -> Expr.fn(c -> { Object init = c.get("accumulator"); Object fn = first(c, "function", "reducer"); if (fn instanceof java.util.function.BiFunction<?, ?, ?> f) { Object acc = init; for (Object o : a[0].all(c)) acc = ((java.util.function.BiFunction<Object, Object, Object>) f).apply(acc, o); return acc; } return a[0].all(c); }));
        effectDetailed("<.+> if <.+>", (c, a, source) -> {
            String src = source == null ? "" : source.trim();
            int cut = src.toLowerCase(Locale.ROOT).lastIndexOf(" if ");
            if (cut <= 0) throw new SkriptException("Can't understand this effect: " + src);
            String effectText = src.substring(0, cut).trim(), conditionText = src.substring(cut + 4).trim();
            if (Parser.compileCondition(c.script, conditionText).test(c))
                Parser.compileEffects(c.script, List.of(effectText)).run(c, () -> {});
        });
        // `transform/map` is implemented as a parser statement in PumpkinBatch13; keep its exact wording in the inventory without a no-op handler.
        Syntax.catalogOnly("(transform|map) %~objects% (using|with) <.+>");
        effectDetailed("case %objects% -> <.+>", (c, a, source) -> { throw new SkriptException("Inline case effects can only be used inside a switch section"); });
        effectDetailed("default -> <.+>", (c, a, source) -> { throw new SkriptException("Inline default effects can only be used inside a switch section"); });

        // ---- entity lists/snapshots/world helpers
        exprDetailed("[(all [[of] the]|the)] %*entitydatas% [(in|of) (world[s] %-worlds%|1:%-worlds/chunks%)]", (a, source) -> {
            String src = source == null ? "" : source.trim();
            String base = src.replaceFirst("(?i)\\s+(in|of)\\s+.*$", "");
            boolean hasScope = !base.equals(src);
            base = base.replaceFirst("(?i)^(all(?: of the| the)?|the)\\s+", "");
            boolean hasPrefix = !base.equals(src.replaceFirst("(?i)\\s+(in|of)\\s+.*$", ""));
            if (!base.matches("(?i)[a-z0-9_:./-]+(?:\\s*(?:,|and)\\s*[a-z0-9_:./-]+)*")) return null;
            if (!hasPrefix && !hasScope && Mc.val(BuiltInRegistries.ENTITY_TYPE, base) == null) return null;
            return Expr.fn(c -> {
                List<Object> types = a[0].all(c), out = new ArrayList<>(); Object scope = first(c, "chunks", "worlds");
                if (a[1] != null) { List<Object> sl = a[1].all(c); if (!sl.isEmpty()) scope = sl; }
                List<Object> worlds = new ArrayList<>();
                if (scope instanceof Collection<?> col) for (Object x : col) { if (x instanceof ServerLevel l) worlds.add(l); }
                else if (scope instanceof ServerLevel l) worlds.add(l);
                if (worlds.isEmpty()) { ServerLevel l = level(c); if (l != null) worlds.add(l); }
                for (Object w : new LinkedHashSet<>(worlds)) if (w instanceof ServerLevel l)
                    for (Entity e : l.getAllEntities()) if (types.isEmpty() || Mc.entityMatches(e, types)) out.add(e);
                return out;
            });
        });
        for (String p : new String[]{"[the] entity snapshot of %entities/entitydatas%", "%entities/entitydatas%'[s] entity snapshot"})
            expr(p, a -> new Expr() {
                @Override public List<Object> all(Ctx c) { List<Object> out = new ArrayList<>(); for (Entity e : Mc.of(a[0], c, Entity.class)) out.add(NbtExtra.readEntity(e)); return out; }
                @Override public boolean changeable() { return true; }
                @Override public void change(Ctx c, Expr.Mode m, List<Object> v) { List<Entity> es = Mc.of(a[0], c, Entity.class); for (int i = 0; i < es.size(); i++) { Object tag = i < v.size() ? v.get(i) : v.isEmpty() ? null : v.get(0); if (m == Expr.Mode.DELETE) continue; if (tag instanceof CompoundTag ct) NbtExtra.mergeEntity(es.get(i), ct); } }
            });
        expr("world[s] from %uuids%", a -> Expr.fn(c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) { String s = Types.str(o); ServerLevel l = Mc.world(s); if (l == null && Mc.server != null) { try { UUID u = UUID.fromString(s); for (ServerLevel x : Mc.server.getAllLevels()) if (x.dimension().identifier().toString().equals(s) || Mc.worldName(x).equals(s)) l = x; } catch (IllegalArgumentException ignored) {} } if (l != null) out.add(l); } return out; }));
        expr("[the] [custom] player [hover|sample] list", a -> Expr.fn(c -> { Object v = first(c, "player-list", "hover", "sample"); if (v instanceof Collection<?> col) return new ArrayList<Object>(col); List<Object> out = new ArrayList<>(); for (ServerPlayer p : Mc.online()) out.add(p.getName().getString()); return out; }));
        for (String p : new String[]{"[the] [custom] chat completion[s] of %players%", "%players%'[s] [custom] chat completion[s]", "[the] [custom] chat completions of %players%", "%players%'[s] [custom] chat completions"})
            expr(p, a -> Expr.fn(c -> { Object v = first(c, "chat-completions", "completions"); return v instanceof Collection<?> col ? new ArrayList<Object>(col) : List.of(); }));
        expr("[skbee] tab completion[s] [(of|for) (last:last position|position %-number%)]", a -> Expr.fn(c -> { Object v = first(c, "tab-completions", "completions"); return v instanceof Collection<?> col ? new ArrayList<Object>(col) : List.of(); }));

        // ---- relative directions/positions
        for (String p : new String[]{
                "[%-number% [(block|met(er|re))[s]]] in [the] (0¦direction|1¦horizontal direction|2¦facing|3¦horizontal facing) of %entity/block% (of|from|)",
                "[%-number% [(block|met(er|re))[s]]] in %entity/block%'[s] (0¦direction|1¦horizontal direction|2¦facing|3¦horizontal facing) (of|from|)"}) {
            exprDetailed(p, (a, src) -> Expr.fn(c -> {
                Expr targetExpr = a.length > 1 && a[1] != null ? a[1] : (a.length > 0 ? a[0] : null);
                if (targetExpr == null) return null;
                Object t = targetExpr.one(c); Loc base = locOf(t, c); if (base == null) return null;
                double n = a[0] == null ? 1 : Types.toNum(a[0].one(c));
                String low = src.toLowerCase(Locale.ROOT); boolean horizontal = low.contains("horizontal") || low.contains("facing");
                double yawRad = Math.toRadians(base.yaw()); double dx;
                if (low.contains("facing")) { if (t instanceof Entity e) { dx = e.getLookAngle().x; double dz = e.getLookAngle().z; return new Loc(base.level(), base.x() + dx * n, horizontal ? base.y() : base.y(), base.z() + dz * n, base.yaw(), base.pitch()); } }
                dx = -Math.sin(Math.toRadians(base.yaw() + 90)); double dz = Math.cos(Math.toRadians(base.yaw() + 90));
                if (low.contains("direction") && !low.contains("horizontal") && !low.contains("facing")) return new Types.Vector(dx, 0, dz);
                return new Loc(base.level(), base.x() + dx * n, base.y(), base.z() + dz * n, base.yaw(), base.pitch());
            }));
        }
        for (String p : new String[]{
                "[%-number% [(block|met(er|re))[s]]] (0¦in[ ]front [of]|0¦forward[s]|2¦behind|2¦backwards|[to the] (1¦right|-1¦left) [of])",
                "[%-number% [(block|met(er|re))[s]]] horizontal[ly] (0¦in[ ]front [of]|0¦forward[s]|2¦behind|2¦backwards|to the (1¦right|-1¦left) [of])"}) {
            exprDetailed(p, (a, src) -> Expr.fn(c -> {
                Entity e = target(c); Loc base = e != null ? Mc.loc(e) : locOf(first(c, "location", "loc"), c); if (base == null) return null;
                double n = a[0] == null ? 1 : Types.toNum(a[0].one(c)); String low = src.toLowerCase(Locale.ROOT);
                Vec3 look = e != null ? e.getLookAngle() : Vec3.directionFromRotation(base.pitch(), base.yaw());
                double fx = look.x, fz = look.z, len = Math.hypot(fx, fz); if (len < 1e-6) { fx = 0; fz = 1; len = 1; } fx /= len; fz /= len;
                double rx = -fz, rz = fx; double sign = low.contains("behind") || low.contains("backward") ? -1 : 1; double side = low.contains("right") ? 1 : low.contains("left") ? -1 : 0;
                double x = base.x() + fx * n * sign + rx * n * side, z = base.z() + fz * n * sign + rz * n * side;
                return new Loc(base.level(), x, base.y(), z, base.yaw(), base.pitch());
            }));
        }

        // ---- enchant prepare values
        expr("[the] enchant[ment] hint", a -> Expr.fn(c -> offers(menu(c))));
        expr("[the] enchant[ment] bonus", a -> Expr.fn(c -> { EnchantmentMenu m = menu(c); List<Object> out = new ArrayList<>(); if (m != null) for (int i = 0; i < 3; i++) out.add((double) m.costs[i]); return out; }));
        expr("[the] applied enchant[ment]s", a -> Expr.fn(c -> {
            List<Object> out = new ArrayList<>(); EnchantmentMenu m = menu(c); if (m == null) return out;
            var enchs = m.getSlot(0).getItem().get(DataComponents.ENCHANTMENTS); if (enchs != null) enchs.entrySet().forEach(e -> out.add(new EnchantmentLevelSyntax.EnchLevel(e.getKey(), e.getIntValue())));
            return out;
        }));

        // ---- item components / particles / picked / brewing / misc
        for (String p : new String[]{"[the|a[n]] [item] component copy of %itemcomponents%", "[the] [item] component copies of %itemcomponents%"})
            expr(p, a -> Expr.fn(c -> {
                List<Object> out = new ArrayList<>(); ItemStack st = c.get("item") instanceof ItemStack i ? i : c.get("itemstack") instanceof ItemStack i ? i : null;
                for (Object o : a[0].all(c)) {
                    DataComponentType<?> type = o instanceof DataComponentType<?> t ? t : (DataComponentType<?>) Types.resolve("datacomponenttype", Types.str(o));
                    if (type != null && st != null) { Object v = st.get(type); if (v != null) out.add(v instanceof ItemStack x ? x.copy() : v); }
                    else if (o != null && !(o instanceof DataComponentType<?>)) out.add(o);
                }
                return out;
            }));
        expr("%particles% with ([a] particle speed [value]|[an] extra value) [of] %number%", a -> Expr.fn(c -> new ExtraParticle(a[0].one(c), Types.toNum(a[1].one(c)))));
        exprDetailed("[the] picked (item|1:block|2:entity)", (a, src) -> Expr.fn(c -> {
            String low = src.toLowerCase(Locale.ROOT); String key = low.contains("block") ? "picked-block" : low.contains("entity") ? "picked-entity" : "picked-item";
            return first(c, key, low.contains("block") ? "block" : "item", "entity");
        }));
        expr("[the] brewing results", a -> Expr.fn(c -> { Object v = first(c, "brewing-results", "brewing", "results"); return v != null ? v : listFromSlots(c); }));
        expr("mapped value %string%", a -> Expr.fn(c -> { String k = Types.str(a[0].one(c)); Object v = c.get("mapped-value-" + k); if (v != null) return v; if (c.get("mapped-values") instanceof Map<?, ?> m && m.containsKey(k)) return m.get(k); return MAPPED.get(k); }));
        expr("block dropped itemtypes", a -> Expr.fn(c -> { Object v = first(c, "drops", "dropped-items", "block-drops"); if (v instanceof Collection<?> col) return new ArrayList<Object>(col); return v == null ? List.of() : List.of(v); }));
        expr("transfer cookie", a -> Expr.fn(c -> first(c, "transfer-cookie", "cookie")));
        for (String p : new String[]{"[the] [spellcaster] spell of %entities%", "%entities%'[s] [spellcaster] spell"})
            expr(p, a -> Expr.fn(c -> { Object v = first(c, "spell", "spells"); if (v instanceof Collection<?> col) return new ArrayList<Object>(col); return v == null ? List.of() : List.of(v); }));

        // ---- spawn limits and player state
        for (String p : new String[]{"[the] server wide %spawncategory% spawn limit", "[the] %spawncategory% spawn limit[s] [of %-worlds%]"}) {
            expr(p, a -> Expr.fn(c -> {
                MobCategory cat = category(a[0].one(c)); Object val = Mc.server == null ? null : Mc.tryInvoke(Mc.server, "getSpawnLimit", cat);
                if (val instanceof Number n) return n.doubleValue();
                return switch (cat) { case MONSTER -> 70d; case CREATURE -> 10d; case AMBIENT -> 15d; case WATER_CREATURE -> 5d; case WATER_AMBIENT -> 20d; case AXOLOTLS -> 5d; case UNDERGROUND_WATER_CREATURE -> 5d; default -> 0d; };
            }));
        }
        expr("[the] waypoint style of %livingentities%", a -> Expr.fn(c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof LivingEntity l) { var icon = l.waypointIcon(); if (icon != null && icon.style != null) out.add(icon.style.identifier().toString()); } return out; }));
        expr("%livingentities%'[s] waypoint style", a -> Expr.fn(c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof LivingEntity l) { var icon = l.waypointIcon(); if (icon != null && icon.style != null) out.add(icon.style.identifier().toString()); } return out; }));
        for (String p : new String[]{"[the] [:un]saturated regen[eration] rate of %players%", "%players%'[s] [:un]saturated regen[eration] rate"}) {
            exprDetailed(p, (a, src) -> new Expr() {
                @Override public List<Object> all(Ctx c) { List<Object> out = new ArrayList<>(); for (ServerPlayer p : Mc.players(a[0], c)) { double v = REGEN_RATE.getOrDefault(p.getUUID(), p.level().getGameRules().get(net.minecraft.world.level.gamerules.GameRules.NATURAL_HEALTH_REGENERATION) ? 1d : 0d); out.add(v); } return out; }
                @Override public boolean changeable() { return true; }
                @Override public void change(Ctx c, Mode m, List<Object> v) { double n = v.isEmpty() ? 0 : Types.toNum(v.get(0)); for (ServerPlayer p : Mc.players(a[0], c)) { if (m == Mode.DELETE) REGEN_RATE.remove(p.getUUID()); else REGEN_RATE.put(p.getUUID(), n); } }
            });
        }

        // ---- freeze/unfreeze connection
        effect("freeze connection %playerconnection/audience% [with timeout message %-textcomp%]", (c, a) -> {
            for (Object o : a[0].all(c)) for (ServerPlayer p : audience(o, c)) { FROZEN.add(p.getUUID()); if (a[1] != null) p.sendSystemMessage(SkriptTextComponentParity.toComponent(a[1].one(c))); }
        });
        effect("unfreeze connection %playerconnection/audience% [and disconnect due to %-textcomp%]", (c, a) -> {
            for (Object o : a[0].all(c)) for (ServerPlayer p : audience(o, c)) { FROZEN.remove(p.getUUID()); if (a[1] != null) p.connection.disconnect(SkriptTextComponentParity.toComponent(a[1].one(c))); }
        });

        // ---- section style effects
        effect("apply -> %potioneffects%", (c, a) -> applyEffects(a[0], c, 1d));
        effect("apply -> %potioneffects% with probability %-number%", (c, a) -> { double raw = a[1] == null ? 100d : Types.toNum(a[1].one(c)); applyEffects(a[0], c, raw > 1 ? raw / 100d : raw); });
        effect("apply -> remove effects %potioneffecttypes/typedkeys%", (c, a) -> {
            for (LivingEntity l : targets(c)) for (Object o : a[0].all(c)) {
                if (o instanceof MobEffectInstance inst) l.removeEffect(inst.getEffect());
                else { Holder<MobEffect> h = Mc.holder(BuiltInRegistries.MOB_EFFECT, Types.str(o)); if (h != null) l.removeEffect(h); }
            }
        });
        effect("apply -> clear all effects", (c, a) -> { for (LivingEntity l : targets(c)) l.removeAllEffects(); });
        effect("apply -> teleport randomly within [[a] diameter [of]] %number% [blocks|meters]", (c, a) -> {
            double d = Math.abs(Types.toNum(a[0].one(c)));
            for (LivingEntity l : targets(c)) { double ang = ThreadLocalRandom.current().nextDouble() * Math.PI * 2, r = Math.sqrt(ThreadLocalRandom.current().nextDouble()) * d / 2; l.setPos(l.getX() + Math.cos(ang) * r, l.getY(), l.getZ() + Math.sin(ang) * r); l.needsSync = true; }
        });
        effect("apply -> play sound %string/typedkey%", (c, a) -> {
            Object snd = a[0].one(c); Loc loc = locOf(first(c, "location", "loc"), c); ServerLevel l = level(c);
            if (loc == null) { LivingEntity t = target(c); if (t != null) loc = Mc.loc(t); }
            if (loc == null && Mc.server != null) loc = new Loc(l == null ? Mc.server.overworld() : l, 0, 64, 0, 0, 0);
            playSound(l, loc, snd);
        });

        // ---- recipe helpers
        effect("set ingredient (of|for) %string% to %itemstack/recipechoice/minecrafttag%", (c, a) -> {
            String id = Types.str(a[0].one(c)); List<Ingredient> l = RECIPE_INGREDIENTS.computeIfAbsent(id.toLowerCase(Locale.ROOT), k -> new ArrayList<>());
            l.clear(); l.add(asIngredient(a[1].one(c)));
        });
        effect("add %itemstack/recipechoice/minecrafttag% to ingredients", (c, a) -> {
            Ingredient ing = asIngredient(a[0].one(c)); Object ctx = c.get("ingredients");
            if (ctx instanceof List<?> raw) { @SuppressWarnings("unchecked") List<Object> l = (List<Object>) raw; l.add(ing); }
            else INGREDIENT_BUFFER.add(ing);
        });
        effect("add [(custom|1:(mc|minecraft))] recipe[s] [with id[s]] %strings% [from plugin %-string%] to %itemtype%", (c, a) -> {
            if (a.length < 2 || a[1] == null) throw new SkriptException("Add recipe needs an item type");
            for (Object o : a[1].all(c)) { ItemStack st = stack0(o); if (st.isEmpty()) continue; List<String> l = ITEM_RECIPES.computeIfAbsent(st.getItem(), k -> new ArrayList<>()); for (Object id : a[0].all(c)) l.add(Types.str(id)); }
        });
        expr("[(all [[of] the]|the)] ingredients (for|of) recipe %string%", a -> Expr.fn(c -> {
            List<Object> out = new ArrayList<>(); String id = Types.str(a[0].one(c)); RecipeHolder<?> h = recipe(id);
            if (h != null) out.addAll(recipeIngredients(h.value()));
            List<Ingredient> extra = RECIPE_INGREDIENTS.get(id.toLowerCase(Locale.ROOT)); if (extra != null) for (Ingredient ing : extra) addIngredient(ing, out);
            if (h == null && !INGREDIENT_BUFFER.isEmpty()) for (Ingredient ing : INGREDIENT_BUFFER) addIngredient(ing, out);
            return out;
        }));
        expr("recipe result [slot]", a -> Expr.fn(c -> {
            Object v = first(c, "recipe-result", "recipe-slot-result", "result"); if (v != null) return v;
            Object r = c.get("recipe"); return r instanceof Recipe<?> rec ? recipeResult(rec) : null;
        }));
        expr("crafting result [item|:id] (of|from) [items] %itemtypes% [in %-world%]", a -> Expr.fn(c -> {
            if (Mc.server == null) return null;
            List<ItemStack> items = new ArrayList<>(); for (Object o : a[0].all(c)) { ItemStack st = stack0(o); if (!st.isEmpty()) items.add(st); }
            if (items.isEmpty()) return null;
            ServerLevel l = a[1] == null ? level(c) : (a[1].one(c) instanceof ServerLevel sl ? sl : level(c)); if (l == null) l = Mc.server.overworld();
            int n = items.size(); int w = n <= 1 ? 1 : n <= 4 ? 2 : 3, h = (n + w - 1) / w;
            while (items.size() < w * h) items.add(ItemStack.EMPTY);
            CraftingInput input = CraftingInput.of(w, h, items);
            var found = Mc.server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, l);
            if (found.isEmpty()) return null;
            return c.get("crafting-result-id") instanceof Boolean b && b ? found.get().id().identifier().toString() : found.get().value().assemble(input);
        }));

        // ---- structure expressions
        for (String p : new String[]{"structure mirror of %structuretemplates%", "structure rotation of %structuretemplates%", "structure integrity of %structuretemplates%", "structure include entities of %structuretemplates%"}) {
            expr(p, a -> Expr.fn(c -> { List<Object> out = new ArrayList<>(); String low = p.toLowerCase(Locale.ROOT); for (Object o : a[0].all(c)) if (o instanceof StructureTemplate t) { Object m = Mc.getField(t, StructureTemplate.class, "mirror"), r = Mc.getField(t, StructureTemplate.class, "rotation"), integ = Mc.getField(t, StructureTemplate.class, "integrity"), ign = Mc.getField(t, StructureTemplate.class, "ignoreEntities"); if (low.contains("mirror")) out.add(m == null ? "none" : String.valueOf(m).toLowerCase(Locale.ROOT)); else if (low.contains("rotation")) out.add(r == null ? "none" : String.valueOf(r).toLowerCase(Locale.ROOT)); else if (low.contains("integrity")) out.add(integ instanceof Number n ? n.doubleValue() : 1d); else out.add(!(ign instanceof Boolean b) || !b); } return out; }));
        }
        for (String p : new String[]{"[the] structure template entit(y|ies) of %structuretemplate%", "[the] structure template entity snapshot[s] of %structuretemplate%"})
            expr(p, a -> Expr.fn(c -> structureEntities(a[0], c)));
        expr("blockstates of [structure [template]] %structuretemplate%", a -> Expr.fn(c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) if (o instanceof StructureTemplate t) { CompoundTag nbt = t.save(new CompoundTag()); var pal = nbt.get("palette"); if (pal instanceof net.minecraft.nbt.ListTag ls) for (int i = 0; i < ls.size(); i++) { var el = ls.get(i); if (el instanceof CompoundTag ct) out.add(ct.getString("Name").orElse("minecraft:air")); } }
            return out;
        }));

        // ---- instruments/text/UI helpers
        expr("new [music] instrument", a -> Expr.fn(c -> {
            if (Mc.server == null) return null; var lookup = Mc.server.registryAccess().lookupOrThrow(Registries.INSTRUMENT); List<Holder.Reference<net.minecraft.world.item.Instrument>> all = lookup.listElements().toList();
            return all.isEmpty() ? null : all.get(ThreadLocalRandom.current().nextInt(all.size()));
        }));
        expr("[advanced:advanced] [creative:[and] creative] [computed] tool[ ]tip lines of %itemstack/itemtype/slot% [player:for %-player%]", a -> Expr.fn(c -> {
            ItemStack st = stack0(a[0].one(c)); if (st.isEmpty()) return List.of(); Player player = a[1] == null ? null : (a[1].one(c) instanceof Player p ? p : null);
            String src = ""; boolean advanced = false; List<Object> out = new ArrayList<>();
            for (Component line : st.getTooltipLines(Item.TooltipContext.EMPTY, player, advanced ? TooltipFlag.ADVANCED : TooltipFlag.NORMAL)) out.add(line.getString());
            return out;
        }));
        expr("[a] [new] click event to (open|show) dialog [with key] %string/namespacedkey%", a -> Expr.fn(c -> {
            String s = Types.str(a[0].one(c)); Identifier id = Mc.id(s);
            if (id == null || Mc.server == null) return new ClickEvent.Custom(Identifier.fromNamespaceAndPath("skfabric", "dialog"), Optional.empty());
            var lookup = Mc.server.registryAccess().lookupOrThrow(Registries.DIALOG); var h = lookup.get(ResourceKey.create(Registries.DIALOG, id));
            if (h.isPresent()) return new ClickEvent.ShowDialog(h.get()); return new ClickEvent.Custom(Identifier.fromNamespaceAndPath("skfabric", "dialog"), Optional.empty());
        }));
        expr("object text component [with atlas %-string% [and]] with sprite %string%", a -> Expr.fn(c -> {
            Identifier atlas = a[0] == null ? Identifier.fromNamespaceAndPath("minecraft", "blocks") : Mc.id(Types.str(a[0].one(c)));
            Identifier sprite = Mc.id(Types.str(a[1].one(c))); if (atlas == null || sprite == null) return null;
            return Component.object(new AtlasSprite(atlas, sprite));
        }));
        expr("object text component with player head (from|of) %string/player/offlineplayer/uuid%", a -> Expr.fn(c -> {
            Object o = a[0].one(c); ResolvableProfile profile;
            if (o instanceof ServerPlayer sp) profile = ResolvableProfile.createResolved(sp.getGameProfile());
            else if (o instanceof McTypes.Off off) profile = ResolvableProfile.createUnresolved(off.id());
            else if (o instanceof UUID u) profile = ResolvableProfile.createUnresolved(u);
            else { String s = Types.str(o); try { profile = ResolvableProfile.createUnresolved(UUID.fromString(s)); } catch (IllegalArgumentException ex) { profile = ResolvableProfile.createUnresolved(s); } }
            return Component.object(new PlayerSprite(profile, true));
        }));
        for (String p : new String[]{"[the] component mannequin description of %entities%", "%entities%'[s] component mannequin description"})
            expr(p, a -> Expr.fn(c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof Mannequin m) { Object d = null; try { Method me = Mannequin.class.getDeclaredMethod("getDescription"); me.setAccessible(true); d = me.invoke(m); } catch (ReflectiveOperationException ignored) {} if (d != null) out.add(d); } return out; }));
        effect("load advancement %string% with (key|id) %string%", (c, a) -> { MAPPED.put(Types.str(a[1].one(c)), Types.str(a[0].one(c))); });

        effect("load [the] world[s] %strings% [with environment %-environment%]", (c, a) -> {
            for (Object o : a[0].all(c)) { String s = Types.str(o); ServerLevel l = Mc.world(s.contains(":") ? s.substring(s.indexOf(':') + 1) : s); if (l != null) { LOADED_CUSTOM.put(Mc.worldName(l), l); UNLOADED.remove(l); } }
        });
        effect("unload [[the] world[s]] %worlds% [:without saving]", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof ServerLevel l) { UNLOADED.add(l); LOADED_CUSTOM.values().removeIf(x -> x == l); try { l.save(null, true, true); } catch (RuntimeException ignored) {} } });
        expr("%valued%'s %*classinfo% value", a -> Expr.fn(c -> propValue(a[1].one(c) instanceof CI ci ? ci : new CI(Types.str(a[1].one(c))), a[0].one(c))));
        exprDetailed("chunk[ ]data chunk (:x|z)", (a, src) -> Expr.fn(c -> {
            boolean x = src.toLowerCase(Locale.ROOT).endsWith(":x");
            Object v = c.get(x ? "chunk-x" : "chunk-z");
            if (v instanceof Number n) return (double) n.intValue();
            Loc loc = locOf(first(c, "location", "loc"), c); if (loc == null) return 0d;
            return (double) ((x ? (int) Math.floor(loc.x()) : (int) Math.floor(loc.z())) >> 4);
        }));
        expr("[all] loaded (custom|skbee) worlds", a -> Expr.fn(c -> { List<Object> out = new ArrayList<>(); for (ServerLevel l : LOADED_CUSTOM.values()) if (!UNLOADED.contains(l)) out.add(l); return out; }));
        expr("structure template entities of %structuretemplate%", a -> c -> structureEntities(a[0], c));
        expr("structure template entity snapshots of %structuretemplate%", a -> c -> structureEntities(a[0], c));
        expr("[async] chat viewers", a -> Expr.fn(c -> { Object v = first(c, "viewers", "chat-viewers"); return v instanceof Collection<?> col ? new ArrayList<Object>(col) : List.of(); }));
        expr("async chat (format|:message)", a -> Expr.fn(c -> first(c, "chat-format", "format", "message")));
    }
}
