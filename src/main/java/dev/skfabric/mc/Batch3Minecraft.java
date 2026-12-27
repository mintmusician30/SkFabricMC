package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.GapListSyntaxPart2.GameFx;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import java.util.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import static dev.skfabric.engine.Syntax.*;

/**
 * Batch 3, Minecraft layer: extra game effects (level events 1010, 2015-2020) and entity properties
 * (size, XP pickup cooldown, item use time). Compiled against the 26.3 server jar; not run in game.
 */
public final class Batch3Minecraft {
    private Batch3Minecraft() {}

    private static void fx(String pattern, int id, int data) { expr(pattern, a -> Expr.fn(c -> new GameFx(id, data))); }

    private static int dirOrdinal(Object o) {
        return switch (Types.str(o).toLowerCase(java.util.Locale.ROOT)) {
            case "down" -> 0; case "up" -> 1; case "north" -> 2; case "south" -> 3; case "west" -> 4; case "east" -> 5;
            default -> throw new SkriptException("Unknown direction '" + Types.str(o) + "'");
        };
    }

    private static boolean all(Expr e, Ctx c, java.util.function.Predicate<Object> p) {
        List<Object> l = e.all(c);
        if (l.isEmpty()) return false;
        for (Object o : l) if (!p.test(o)) return false;
        return true;
    }

    private static String layerText(BannerPatternLayers.Layer l) {
        String pat = l.pattern().unwrapKey().map(k -> k.identifier().getPath()).orElse("unknown");
        return l.color().getName() + " " + pat.replace('_', ' ');
    }
    private static List<BannerPatternLayers.Layer> layers(Object o) {
        if (o instanceof Mc.Blk b) {
            if (b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.BannerBlockEntity be)
                return be.getPatterns().layers();
            return null;
        }
        ItemStack st = o instanceof ItemStack i ? i : null;
        if (st == null) return null;
        BannerPatternLayers l = st.get(DataComponents.BANNER_PATTERNS);
        return l == null ? List.of() : l.layers();
    }
    private static int packOffset(double offset, int radius) { return (int) Math.max(-radius, Math.min(radius, Math.floor(offset))) + radius; }
    private static void teleportFx(String pattern, int id, int rx, int ry, int rz) {
        expr(pattern, a -> Expr.fn(c -> {
            Types.Vector v = a.length > 0 && a[0] != null && a[0].one(c) instanceof Types.Vector tv ? tv : new Types.Vector(0, 0, 0);
            return new GameFx(id, packOffset(v.x(), rx) << 16 | packOffset(v.y(), ry) << 8 | packOffset(v.z(), rz));
        }));
    }
    private static void addCustomKeys(Object o, List<Object> out) {
        CompoundTag tag = null;
        if (o instanceof ItemStack st) { CustomData d = st.get(DataComponents.CUSTOM_DATA); if (d != null) tag = d.copyTag(); }
        else if (o instanceof net.minecraft.world.entity.Entity e) tag = NbtExtra.entityCustom(e);
        else if (o instanceof Mc.Blk b) { var be = b.level().getBlockEntity(b.pos()); if (be != null) tag = NbtExtra.blockCustom(be); }
        if (tag != null) out.addAll(tag.keySet());
    }
    private static final Map<String, Registry<?>> REGS = new HashMap<>();
    private static Registry<?> registryOf(Object o) {
        String t = Types.str(o).toLowerCase(Locale.ROOT).trim();
        if (t.startsWith("minecraft:")) t = t.substring(10);
        t = t.replace(' ', '_');
        var id = Mc.id(t);
        if (id == null) return null;
        for (var r : BuiltInRegistries.REGISTRY) if (r.key().identifier().equals(id)) return r;
        return null;
    }

    public static void register() {
        // ---- `[:un]breakable <items>` filter expression
        exprDetailed("[:un]breakable %itemtypes%", (a, src) -> {
            boolean wantUnbreakable = src.toLowerCase(Locale.ROOT).startsWith("un");
            return c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) { ItemStack st = Mc.stackOf(o); if (st != null && st.has(DataComponents.UNBREAKABLE) == wantUnbreakable) out.add(o); } return out; };
        });

        // ---- entity visibility for players (positive forms; the negated forms live in PumpkinBatch18Minecraft)
        condDetailed("%entities% (is|are) [visible|:invisible] for %players%", (c, a, src) -> {
            boolean invisible = src.toLowerCase(Locale.ROOT).contains("invisible for");
            List<net.minecraft.world.entity.Entity> es = Mc.entities(a[0], c);
            List<net.minecraft.server.level.ServerPlayer> vs = Mc.of(a[1], c, net.minecraft.server.level.ServerPlayer.class);
            if (es.isEmpty() || vs.isEmpty()) return false;
            for (var e : es) for (var v : vs) if (e.isInvisibleTo(v) != invisible) return false;
            return true;
        });

        // ---- damage sources: wording variants of the scales-with-difficulty condition
        for (String p : new String[]{"%damagesources%'[s] damage ((does|do) scale|scales) with difficulty"})
            cond(p, (c, a) -> all(a[0], c, o -> o instanceof DamageSource d && d.scalesWithDifficulty()));
        cond("%damagesources%'[s] damage (do not|don't|does not|doesn't) scale with difficulty",
                (c, a) -> all(a[0], c, o -> o instanceof DamageSource d && !d.scalesWithDifficulty()));

        // ---- allay duplication cooldown (ticks)
        Props.def("duplication cooldown|duplicate cooldown|duplicating cooldown|duplicating cooldown time|duplication cooldown time|clone cooldown|cloning cooldown|clone cooldown time",
                o -> o instanceof Allay al && Mc.getField(al, Allay.class, "duplicationCooldown") instanceof Number n ? (Object) new Types.Timespan(n.longValue()) : null,
                (o, v) -> { if (o instanceof Allay al) Mc.setField(al, Allay.class, "duplicationCooldown", Math.max(0L, v instanceof Types.Timespan t ? t.ticks() : (long) Types.toNum(v))); });

        // ---- skull / head owner of an item (read only: the resolved profile name)
        Props.def("head owner|skull owner", o -> {
            ItemStack st = o instanceof ItemStack i ? i : null;
            var prof = st == null ? null : st.get(DataComponents.PROFILE);
            return prof == null ? null : prof.name().orElse(null);
        }, null);

        // ---- banner pattern layers on items, as "<color> <pattern>" text
        Props.def("banner patterns|banner pattern", o -> { var l = layers(o); if (l == null) return null; List<Object> out = new ArrayList<>(); for (var x : l) out.add(layerText(x)); return out; }, null);
        expr("%itemstacks/itemtypes/slots/blocks%'[s] %integer%[st|nd|rd|th] [banner] pattern", a -> c -> {
            List<Object> out = new ArrayList<>(); int n = (int) Types.toNum(a[1].one(c));
            for (Object o : a[0].all(c)) { var l = layers(o instanceof ItemStack ? o : Mc.stackOf(o)); if (l != null && n >= 1 && n <= l.size()) out.add(layerText(l.get(n - 1))); }
            return out; });
        expr("[the] %integer%[st|nd|rd|th] [banner] pattern of %itemstacks/itemtypes/slots/blocks%", a -> c -> {
            List<Object> out = new ArrayList<>(); int n = (int) Types.toNum(a[0].one(c));
            for (Object o : a[1].all(c)) { var l = layers(o instanceof ItemStack ? o : Mc.stackOf(o)); if (l != null && n >= 1 && n <= l.size()) out.add(layerText(l.get(n - 1))); }
            return out; });

        // ---- book page n of an item
        expr("%itemtypes%'[s] [book] page %integer%", a -> c -> {
            List<Object> out = new ArrayList<>(); int n = (int) Types.toNum(a[1].one(c));
            for (Object o : a[0].all(c)) {
                ItemStack st = Mc.stackOf(o);
                WrittenBookContent w = st.get(DataComponents.WRITTEN_BOOK_CONTENT);
                if (w != null) { var pg = w.getPages(false); if (n >= 1 && n <= pg.size()) out.add(pg.get(n - 1).getString()); continue; }
                WritableBookContent wb = st.get(DataComponents.WRITABLE_BOOK_CONTENT);
                if (wb != null) { var pg = wb.pages().stream().map(x -> x.get(false)).toList(); if (n >= 1 && n <= pg.size()) out.add(pg.get(n - 1)); }
            }
            return out; });

        // ---- persistent data keys of items (custom data), entities (Fabric attachment) and block entities (custom data component)
        expr("[all [[of] the]] [persistent] data [tag] keys of %objects%", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) addCustomKeys(o, out);
            return out; });
        expr("[all of] %objects%'[s] [persistent] data [tag] keys", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) addCustomKeys(o, out);
            return out; });

        // ---- spawner entity type of a spawner block (read only; reads the block entity's saved SpawnData)
        for (String sp : new String[]{"[the] (spawner|entity|creature) type[s] of %blocks%", "%blocks%'[s] (spawner|entity|creature) type[s]"})
            expr(sp, a -> c -> {
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) if (o instanceof Mc.Blk b && b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity be) {
                    CompoundTag tag = be.saveWithoutMetadata(b.level().registryAccess());
                    tag.getCompound("SpawnData").flatMap(d -> d.getCompound("entity")).flatMap(e -> e.getString("id")).ifPresent(out::add);
                }
                return out; });

        // ---- inventory rows
        expr("[the] [amount of] rows of %inventories%", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) if (o instanceof Container k) out.add((double) (k.getContainerSize() / 9));
            return out; });

        // ---- registries (ids as text; registry keys are written like `item`, `minecraft:block` or `entity type`)
        Types.resolver("registrykey|registrykeys", t -> registryOf(t));
        expr("registry values of %registrykey%", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) if (o instanceof Registry<?> r) for (var k : r.keySet()) out.add(k.toString());
            return out; });
        for (String p : new String[]{"value of %string/typedkey/namespacedkey% (in|from) %registrykey%", "%registrykey% value [of] %string/typedkey/namespacedkey%"}) {
            final boolean regFirst = p.startsWith("%registrykey%");
            expr(p, a -> Expr.fn(c -> {
                Object regObj = a[regFirst ? 0 : 1].one(c), keyObj = a[regFirst ? 1 : 0].one(c);
                if (!(regObj instanceof Registry<?> r)) return null;
                Identifier id = keyObj instanceof Identifier i ? i : Mc.id(Types.str(keyObj));
                if (id == null) return null;
                Object v = r.getValue(id);
                return v;
            }));
        }
        for (String p : new String[]{"%registrykey% tag keys", "tag keys (of|from) %registrykey%"})
            expr(p, a -> c -> {
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) if (o instanceof Registry<?> r) r.listTagIds().forEach(k -> out.add(k.location().toString()));
                return out; });
        for (String p : new String[]{"%registrykey% tag key %string%", "tag key %string% from %registrykey%"}) {
            final boolean regFirst = p.startsWith("%registrykey%");
            expr(p, a -> c -> {
                List<Object> out = new ArrayList<>();
                Object reg = a[regFirst ? 0 : 1].one(c); String name = Types.str(a[regFirst ? 1 : 0].one(c));
                if (reg instanceof Registry<?> r) { var id = Mc.id(name); if (id != null) r.listTagIds().filter(k -> k.location().equals(id)).forEach(k -> out.add(k.location().toString())); }
                return out; });
        }

        // ---- game effects: teleport particle bursts (optional packed vector offset) and destroy-progress faces
        teleportFx("ender dragon egg teleport[ing] [to %-vector%] effect", 2015, 16, 8, 16);
        teleportFx("shulker teleport[ing] [to %-vector%] effect", 2016, 8, 8, 8);
        teleportFx("consumable teleport[ing] [to %-vector%] effect", 2017, 127, 127, 127);
        teleportFx("enderman teleport[ing] [to %-vector%] effect", 2018, 127, 127, 127);
        expr("destroy progress effect on the %direction% [side|face]", a -> Expr.fn(c -> new GameFx(2019, dirOrdinal(a[0].one(c)))));
        expr("destroy progress effect on the %direction% [side|face] with sound", a -> Expr.fn(c -> new GameFx(2020, dirOrdinal(a[0].one(c)))));
        expr("[record] song (of|using) %itemtype%", a -> Expr.fn(c -> {
            ItemStack st = Mc.stackOf(a[0].one(c));
            return new GameFx(1010, BuiltInRegistries.ITEM.getId(st.getItem()));
        }));

        // ---- entity properties
        Props.def("entity size", o -> o instanceof Slime s ? (Object) (double) s.getSize() : o instanceof Phantom p ? (Object) (double) p.getPhantomSize() : null,
                (o, v) -> {
                    int n = Math.max(1, (int) Types.toNum(v));
                    if (o instanceof Slime s) s.setSize(n, true);
                    else if (o instanceof Phantom p) p.setPhantomSize(Math.min(64, n));
                });
        Props.def("xp pickup cooldown|exp pickup cooldown|experience pickup cooldown|xp collection cooldown|xp cooldown|experience cooldown",
                o -> o instanceof Player p ? (Object) new Types.Timespan(p.takeXpDelay) : null,
                (o, v) -> { if (o instanceof Player p) p.takeXpDelay = (int) Math.max(0, v instanceof Types.Timespan t ? t.ticks() : (long) Types.toNum(v)); });
        for (String w : new String[]{"item", "tool"}) {
            Props.def("remaining " + w + " use time|remaining " + w + " usage time",
                    o -> o instanceof LivingEntity l && l.isUsingItem() ? (Object) new Types.Timespan(l.getUseItemRemainingTicks()) : null, null);
            Props.def("elapsed " + w + " use time|elapsed " + w + " usage time|" + w + " use time|" + w + " usage time",
                    o -> o instanceof LivingEntity l && l.isUsingItem() ? (Object) new Types.Timespan(l.getTicksUsingItem()) : null, null);
        }
    }
}
